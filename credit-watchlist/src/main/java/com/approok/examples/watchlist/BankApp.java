// REST route setup adapted from the AppRook 0.2.0 quick start. See NOTICE.
package com.approok.examples.watchlist;

import com.approok.core.app.AppRookConfig;
import com.approok.core.json.JsonObject;
import com.approok.web.HttpUtil;
import com.approok.web.app.RestAPIApplication;
import com.approok.web.config.HttpServerConfig;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Both callers use the same address regardless of where the handler runs. */
final class BankApp extends RestAPIApplication {
    BankApp(AppRookConfig config, int port) {
        super("branch", config);
        var http = HttpServerConfig.of("127.0.0.1", port, "/");
        http.setWorkerThreads(1);
        setEndPointConfig(http);
    }

    @Override
    protected void configureRoutes() throws IOException {
        super.configureRoutes();
        getRouter().route(HttpMethod.GET, "/watchlist").handler(ctx ->
            Watchlist.request(this, "screen").whenComplete((response, error) -> {
                if (error != null) {
                    HttpUtil.endResponse(ctx.response(), HttpResponseStatus.SERVICE_UNAVAILABLE,
                            new JsonObject().put("error", "Watchlist unavailable"));
                } else {
                    HttpUtil.endResponse(ctx.response(), HttpResponseStatus.OK, response);
                }
            }));
    }

    // Invoked from the test thread, outside the HTTP event loop.
    long writeReport(Path file) throws Exception {
        var response = Watchlist.request(this, "report").get(12, TimeUnit.SECONDS);
        if (!"report".equals(response.getString("source"))) {
            throw new IllegalStateException("Unexpected report reply");
        }
        var rows = response.getJsonArray("customers");
        var csv = new StringBuilder("id,limit,drawn\n");
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getJsonObject(i);
            csv.append(row.getString("id")).append(',')
                    .append(row.getInteger("limit")).append(',')
                    .append(row.getInteger("drawn")).append('\n');
        }
        Files.writeString(file, csv);
        return response.getLong("handlerPid");
    }
}
