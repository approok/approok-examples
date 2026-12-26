package com.approok.examples.watchlist;

import com.approok.core.app.EventBusApplication;
import com.approok.core.json.JsonArray;
import com.approok.core.json.JsonObject;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Whole lira and one unchanging snapshot keep the boundary test unambiguous. */
final class Watchlist {
    static final String ADDRESS = "credit.watchlist";

    record Credit(String id, int limit, int drawn) {
        Credit {
            if (limit <= 0 || drawn < 0) throw new IllegalArgumentException("Invalid credit figures");
        }

        boolean onWatchlist() {
            // Compare exact integers. Widen before multiplying.
            return 10L * drawn >= 9L * limit;
        }
    }

    static final List<Credit> SNAPSHOT = List.of(
            new Credit("C101", 1_000_000, 899_999),
            new Credit("C102", 1_000_000, 900_000),
            new Credit("C103", 1_000_000, 900_001));

    static void register(EventBusApplication app) {
        app.eventBus().consumer(ADDRESS, message -> {
            var rows = new JsonArray();
            for (var credit : SNAPSHOT) {
                if (credit.onWatchlist()) {
                    rows.add(new JsonObject().put("id", credit.id())
                            .put("limit", credit.limit()).put("drawn", credit.drawn()));
                }
            }
            // Expose the process ID only in this local example, to prove placement.
            message.replySuccess(new JsonObject()
                    .put("handlerPid", ProcessHandle.current().pid())
                    .put("source", message.getBodyAsJsonObject().getString("source"))
                    .put("customers", rows));
        });
    }

    static CompletableFuture<JsonObject> request(EventBusApplication app, String source) {
        var result = new CompletableFuture<JsonObject>();
        app.eventBus().request(ADDRESS, new JsonObject().put("source", source), reply -> {
            if (reply.failed()) result.completeExceptionally(reply.cause());
            else result.complete(reply.getBodyAsJsonObject());
        });
        return result.orTimeout(10, TimeUnit.SECONDS);
    }
}
