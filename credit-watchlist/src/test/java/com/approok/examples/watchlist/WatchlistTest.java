package com.approok.examples.watchlist;

import com.approok.core.json.JsonObject;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WatchlistTest {
    // Independent expectations. Reusing the production predicate would hide a shared bug.
    private static final List<String> EXPECTED = List.of(
            "C102,1000000,900000",
            "C103,1000000,900001");

    @Test void oneJvm() throws Exception { check(false); }
    @Test void twoJvms() throws Exception { check(true); }

    private void check(boolean split) throws Exception {
        String mode = split ? "split" : "local";
        var dir = Files.createDirectories(Path.of("target", "evidence", mode));
        try (var nodes = new Nodes(split)) {
            long caller = ProcessHandle.current().pid();
            long handler = split ? nodes.startSplit() : nodes.startLocal();
            if (split) assertNotEquals(caller, handler);
            else assertEquals(caller, handler);

            var uri = URI.create("http://127.0.0.1:" + nodes.httpPort() + "/watchlist");
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15)).GET().build();
            String body;
            try (var http = HttpClient.newHttpClient()) {
                var reply = http.send(request, HttpResponse.BodyHandlers.ofString());
                assertEquals(200, reply.statusCode(), reply::body);
                body = reply.body();
            }
            Files.writeString(dir.resolve("screen.json"), body);
            var screen = new JsonObject(body);
            var rows = screen.getJsonArray("customers");
            var displayed = new ArrayList<String>();
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.getJsonObject(i);
                displayed.add(row.getString("id") + "," + row.getInteger("limit") + "," + row.getInteger("drawn"));
            }

            Path file = dir.resolve("report.csv");
            long reportPid = nodes.app.writeReport(file);
            var report = Files.readAllLines(file);
            String evidence = "%s caller=%d screenHandler=%d reportHandler=%d%n".formatted(
                    mode, caller, screen.getLong("handlerPid"), reportPid);
            System.out.print(evidence);
            Files.writeString(dir.resolve("processes.txt"), evidence);
            assertAll(mode,
                    () -> assertEquals("screen", screen.getString("source")),
                    () -> assertEquals(handler, screen.getLong("handlerPid")),
                    () -> assertEquals(handler, reportPid),
                    () -> assertEquals(EXPECTED, displayed, "GET /watchlist"),
                    () -> assertEquals("id,limit,drawn", report.getFirst()),
                    () -> assertEquals(EXPECTED, report.subList(1, report.size()), "report.csv"));
            System.out.println(mode + " GET /watchlist and report.csv verified: " + displayed);
        }
    }
}
