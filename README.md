# AppRook examples

Runnable Java projects for [AppRook](https://github.com/approok/AppRook). Each example includes a small application, a test you can run locally and the results to look for.

## Credit watchlist

A customer has drawn exactly 900,000 lira against a limit of one million. Will the branch screen and the end-of-day report both include that customer when the calculation moves to a second JVM?

[Read the example](credit-watchlist/README.md) · [Türkçe](credit-watchlist/README.tr.md) · [Compare the captured results](credit-watchlist/observations/README.md)

### Run it

Use JDK 21 and Maven 3.9. From the repository root, run the following command.

```sh
mvn -f credit-watchlist/pom.xml test
```

Both tests use AppRook 0.2.0 and synthetic data on localhost. One test runs the handler inside the web JVM. The other starts a second Java process for the same handler. Check the HTTP response, CSV report and process IDs in `credit-watchlist/target/evidence/`.

To see why two matching outputs can still be wrong, [change one comparison](credit-watchlist/README.md#break-it-on-purpose) and run the tests again.

## More about AppRook

[Documentation](https://approok.com/docs/) · [Framework source](https://github.com/approok/AppRook) · [Technical articles](https://approok.com/blog/)

## License

[Apache License 2.0](LICENSE) · [Notice](NOTICE) · [Third-party notices](THIRD_PARTY_NOTICES.md)
