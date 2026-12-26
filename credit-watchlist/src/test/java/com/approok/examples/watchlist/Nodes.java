package com.approok.examples.watchlist;

// Adapted from AppRook's Apache-2.0 EventBus cluster and REST examples.
// Here Discovery shares the REST process and the worker runs in a child JVM.
import com.approok.core.app.AppRookConfig;
import com.approok.core.app.EventBusApplication;
import com.approok.core.app.WiApplication;
import com.approok.core.async.AsyncResult;
import com.approok.core.async.Handler;
import com.approok.core.cluster.ClusterConfig;
import com.approok.core.cluster.discovery.DiscoveryConfig;
import com.approok.core.socket.SocketAddress;
import com.approok.core.socket.spi.CommunicationSpiConfig;
import com.approok.core.type.DiscoveryType;
import com.approok.web.config.HttpDiscoveryServerConfig;
import com.approok.web.http.discoveryV2.HttpDiscoveryV2;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static java.util.concurrent.TimeUnit.SECONDS;

final class Nodes implements AutoCloseable {
    static final String HOST = "127.0.0.1";
    private final int[] ports;
    final BankApp app;
    private Process worker;
    private EventBusApplication discovery;

    Nodes(boolean split) throws Exception {
        ports = freePorts(split ? 5 : 1);
        app = new BankApp(config(), ports[0]);
    }

    int httpPort() {
        return ports[0];
    }

    long startLocal() throws Exception {
        app.setClusterConfig(new ClusterConfig("local"));
        app.setClustered(false);
        Nodes.<WiApplication>await(app::deploy);
        Watchlist.register(app);
        return ProcessHandle.current().pid();
    }

    long startSplit() throws Exception {
        String cluster = "credit-" + UUID.randomUUID();
        var endpoint = new HttpDiscoveryServerConfig().setHost(HOST).setPort(ports[1]);
        endpoint.setWorkerThreads(1);
        String url = "http://" + HOST + ":" + ports[1] + endpoint.getRootPath() + "/";
        discovery = new EventBusApplication("discovery", config());
        join(discovery, cluster, ports[2], new DiscoveryConfig().setHttpDiscoveryServerConfig(endpoint));
        join(app, cluster, ports[3], new DiscoveryConfig().setDiscoveryServerAddress(url));

        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String cp = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        worker = new ProcessBuilder(java, "-cp", cp, Nodes.class.getName(),
                cluster, url, Integer.toString(ports[4]))
                .redirectErrorStream(true)
                .redirectOutput(Path.of("target", "evidence", "split", "worker.log").toFile()).start();

        var registry = discovery.cluster().getDiscoverySpi().getEventBusRegistryService();
        long deadline = System.nanoTime() + Duration.ofSeconds(25).toNanos();
        while (registry.getAvailableNodes(Watchlist.ADDRESS).size() != 1
                || app.cluster().getAllNodes().size() != 3) {
            if (!worker.isAlive()) {
                throw new IllegalStateException("Worker exited " + worker.exitValue()
                        + ". See target/evidence/split/worker.log");
            }
            if (System.nanoTime() >= deadline) throw new IllegalStateException("Discovery timed out");
            Thread.sleep(50);
        }
        return worker.pid();
    }

    // Entry point for the second JVM. Closing the parent's pipe requests shutdown.
    public static void main(String[] args) {
        try {
            var node = new EventBusApplication("calculations", config());
            try {
                join(node, args[0], Integer.parseInt(args[2]),
                        new DiscoveryConfig().setDiscoveryServerAddress(args[1]));
                Watchlist.register(node);
                System.in.read();
            } finally {
                stop(node);
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
        System.exit(0);
    }

    private static AppRookConfig config() {
        var config = AppRookConfig.defaultConfig();
        config.setContextThreadCount(1);
        config.setWorkerThreadCount(1);
        return config;
    }

    private static void join(EventBusApplication node, String cluster, int port,
                             DiscoveryConfig discovery) throws Exception {
        var tcp = new CommunicationSpiConfig(SocketAddress.inetSocketAddress(port, HOST));
        tcp.getServerConfig().setWorkerThreads(2);
        node.setClusterConfig(new ClusterConfig(cluster)
                .setCommunicationSpiConfig(tcp)
                .setDiscoverySpiConfig(discovery.setDiscoveryType(DiscoveryType.HTTP)));
        Nodes.<WiApplication>await(node::deploy);
    }

    private static <T> void await(Consumer<Handler<AsyncResult<T>>> start) throws Exception {
        var done = new CompletableFuture<T>();
        start.accept(outcome -> {
            if (outcome.succeeded()) done.complete(outcome.result());
            else done.completeExceptionally(outcome.cause());
        });
        done.get(15, SECONDS);
    }

    @Override public void close() throws Exception {
        try {
            if (worker != null) {
                worker.getOutputStream().close();
                if (!worker.waitFor(25, SECONDS)) throw new IllegalStateException("Worker did not stop");
                if (worker.exitValue() != 0) throw new IllegalStateException("Worker failed on exit");
            }
        } finally {
            try {
                if (worker != null && worker.isAlive()) worker.destroyForcibly().waitFor(5, SECONDS);
            } finally {
                closeLocalNodes();
            }
        }
    }

    private void closeLocalNodes() throws Exception {
        try {
            stop(app);
        } finally {
            if (discovery != null) stop(discovery);
        }
    }

    private static void stop(EventBusApplication node) throws Exception {
        try {
            try {
                if (node.cluster() != null
                        && node.cluster().getDiscoverySpi() instanceof HttpDiscoveryV2 discovery
                        && discovery.getHttpServer() != null) {
                    Nodes.<Void>await(discovery.getHttpServer().stopGracefully()::onComplete);
                }
            } finally {
                Nodes.<Void>await(node::stopApplication);
            }
        } finally {
            var contexts = node.getContextEventLoopGroup().shutdownGracefully(0, 10, SECONDS);
            var workers = node.getWorkerEventLoopGroup().shutdownGracefully(0, 10, SECONDS);
            contexts.get(12, SECONDS);
            workers.get(12, SECONDS);
        }
    }

    private static int[] freePorts(int count) throws Exception {
        var sockets = new ArrayList<ServerSocket>();
        try {
            for (int i = 0; i < count; i++) {
                sockets.add(new ServerSocket(0, 1, InetAddress.getByName(HOST)));
            }
            return sockets.stream().mapToInt(ServerSocket::getLocalPort).toArray();
        } finally {
            for (var socket : sockets) socket.close();
        }
    }
}
