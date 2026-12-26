# Captured results

Two runs on one Linux x86-64 host, OpenJDK 21.0.13, Maven 3.9.11, AppRook 0.2.0. Each run executes two JUnit tests. The HTTP response and the CSV are produced by separate calls to `credit.watchlist`. Only the comparison changes between runs. Process IDs are specific to this host and run.

| Rule | App JVMs | Caller → handler | HTTP response | Report | Test |
|---|---:|---|---|---|---|
| `>=` | 1 | [28490 → 28490](inclusive/local/processes.txt) | [C102, C103](inclusive/local/screen.json) | [C102, C103](inclusive/local/report.csv) | Pass |
| `>=` | 2 | [28490 → 28536](inclusive/split/processes.txt) | [C102, C103](inclusive/split/screen.json) | [C102, C103](inclusive/split/report.csv) | Pass |
| `>` | 1 | [28246 → 28246](strict/local/processes.txt) | [C103](strict/local/screen.json) | [C103](strict/local/report.csv) | Expected failure |
| `>` | 2 | [28246 → 28292](strict/split/processes.txt) | [C103](strict/split/screen.json) | [C103](strict/split/report.csv) | Expected failure |

[Passing run, selected lines](inclusive/selected-output.txt) · [Deliberate regression, selected lines](strict/selected-output.txt)

The passing run started from an empty Maven repository. For the negative control we edited a separate copy of [Watchlist.java](../src/main/java/com/approok/examples/watchlist/Watchlist.java). Switching the comparison to `>` excluded C102, even though the two outputs agreed. Each test independently asserted the two expected rows in each output. The code shipped here uses `>=`.

Both runs emitted messages about closed sockets at ERROR level during shutdown. The cause was not investigated independently. The negative run failed on the missing customer assertions. The network was loopback only. No throughput, durability or customer deployment conclusions follow from these results.

[Run it yourself](../README.md) · [Türkçe](../README.tr.md)
