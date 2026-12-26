# One credit rule in one JVM or two

[Türkçe](README.tr.md) · [Observed results](observations/README.md) · [AppRook EventBus](https://approok.com/docs/0.2.0/topics/eventbus/)

A branch manager and the end-of-day report both need the customers who have used **at least 90%** of their credit limit. Should a customer who has drawn exactly 900,000 lira against a 1,000,000 lira limit appear? Try it with the handler in the web process, then in a second process.

## Run both tests

Use **JDK 21** and **Maven 3.9**. Run this beside [pom.xml](pom.xml).

```sh
mvn test
```

The first run downloads dependencies from Maven Central and the [AppRook releases repository](https://maven.approok.com/releases/). The project pins AppRook Web 0.2.0, which brings in Core. Allow child Java processes and ephemeral loopback ports on 127.0.0.1. The test starts and stops the processes automatically. No database, broker or container is required.

Look for `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0`. Compare the files in `target/evidence/local/` and `target/evidence/split/`.

| File | What to check |
|---|---|
| `screen.json` | HTTP 200 response body from a real AppRook `GET /watchlist`. C102 and C103 should appear in this order. |
| `report.csv` | A second EventBus request feeds a separate CSV writer. Both rows should match the expected amounts. |
| `processes.txt` | In local mode all three IDs match. In split mode both handler IDs equal the child PID and differ from the caller PID. |
| `split/worker.log` under `target/evidence` | The calculation process's log, including registration of `credit.watchlist`. |

## What moves?

```text
local   JVM A   GET /watchlist ─┐
                                ├─ EventBus ── credit.watchlist
                CSV writer ─────┘

split   JVM A   GET /watchlist ─┐              JVM B
                                ├─ EventBus ── credit.watchlist
                CSV writer ─────┘       TCP
                HTTP Discovery
```

- [Watchlist.java](src/main/java/com/approok/examples/watchlist/Watchlist.java) owns the snapshot, the single comparison and the handler. The inputs are whole lira. Widening to `long` before multiplication keeps this comparison exact for the declared integer inputs.
- [BankApp.java](src/main/java/com/approok/examples/watchlist/BankApp.java) supplies the HTTP route and the CSV writer. Both callers use the same address in both tests.
- [Nodes.java](src/test/java/com/approok/examples/watchlist/Nodes.java) starts one standalone runtime or three AppRook runtimes across two application JVMs. In split mode JVM A hosts both the web node and a separate Discovery runtime. JVM B alone registers the calculation handler. The test waits for membership and handler registration. Maven itself is outside this count.
- [WatchlistTest.java](src/test/java/com/approok/examples/watchlist/WatchlistTest.java) reads both outputs and verifies the reported PIDs against the actual process handles. The test has an explicit expected list independent of the predicate.

## Break it on purpose

In a copy, change `10L * drawn >= 9L * limit` to `10L * drawn > 9L * limit` in `Watchlist.java`. Run `mvn test` again. Both tests should fail. Both outputs still agree, but C102 is missing. Restore `>=` and repeat.

| ID | Limit | Drawn | Expected with `>=` | With `>` |
|---|---:|---:|---|---|
| C101 | 1,000,000 | 899,999 | Out | Out |
| **C102** | **1,000,000** | **900,000** | **In** | **Out** |
| C103 | 1,000,000 | 900,001 | In | In |

To run only one layout, use `mvn test "-Dtest=WatchlistTest#oneJvm"` or `mvn test "-Dtest=WatchlistTest#twoJvms"`. Only the selected directory is refreshed. If startup fails, check the Maven summary and the worker log before relying on files from an earlier run.

## Scope and shutdown

The data is synthetic and fixed. The example exercises the HTTP response behind a screen and invokes the CSV writer directly. It does not render a UI, schedule a job, access a bank database or exercise the article’s other integrations. It measures neither throughput nor fault tolerance.

This is a loopback-only fixture with plain HTTP and TCP. The example exposes a process ID for testing. Keep it local and use synthetic data. In our runs AppRook warned about legacy peers and logged `Communication socket connection was closed` at ERROR level during teardown. Those entries were visible after the output checks. Confirm the JUnit result and child exit status. Treat unexpected errors during processing as separate findings.

[Apache License 2.0](../LICENSE) · [Attribution](../NOTICE) · [Third-party notices](../THIRD_PARTY_NOTICES.md)
