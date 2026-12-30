# spring-fluent-metrics

A small fluent API for metrics and traces in Spring Boot applications, built on [Micrometer](https://micrometer.io). Counting an event is one line, and it works with whatever monitoring backend you already use (Datadog, Prometheus, and so on).

```groovy
implementation 'io.github.kolivero:spring-fluent-metrics-spring-boot-starter:0.1.0-SNAPSHOT'   // 1. add it
implementation 'org.springframework.boot:spring-boot-starter-actuator'                          //    with Actuator
```
```java
OrderService(FluentMetrics metrics) { this.metrics = metrics; }                        // 2. inject it
```
```java
metrics.counter("orders.placed").increment();
```

> **Requires a `MeterRegistry` bean.** Spring Boot Actuator creates one, and the starter does not bring Actuator with it. Without a registry there is no `FluentMetrics` bean, so the application fails at startup with `No qualifying bean`.

> **Status:** not published anywhere. Build it from source and install it into your local Maven repository (see [Use it from another project on your machine](#use-it-from-another-project-on-your-machine)). The dependency line above shows the coordinates you will use.

## Why this exists

Micrometer is the standard way to measure a JVM application, but using it directly gets in the way:

- **Too much ceremony.** Counting one event means building a meter, adding tags, registering it, and keeping it somewhere.
- **Instrumentation can break the business.** A metrics call that throws, or a tag that is `null`, should never fail an order. Raw Micrometer leaves that to you.
- **Cardinality accidents.** Putting a user id or a request path in a tag can create millions of series and a very large monitoring bill. Nothing warns you.
- **Metrics and traces are separate.** To know "how many orders succeeded versus failed, and how long they took" you wire a counter, a timer and a span by hand.
- **Hard to test.** Code that depends on a registry needs one in every test.

spring-fluent-metrics wraps Micrometer so the common case is a single line and those mistakes are handled for you:

- **A fluent API.** One line per measurement, with tags as plain key/value pairs.
- **Spring defaults.** Add the starter and inject `FluentMetrics`. Settings live under `spring.fluent-metrics.*`.
- **Safety.** Instrumentation failures are logged and swallowed, null tags are dropped and counted, and an optional cardinality limit stops runaway tags.
- **No overhead where it matters.** An instrument you hold in a field costs the same as a raw Micrometer meter and allocates nothing. See [Performance](#performance) and [docs/performance.md](docs/performance.md).

## Three ways to use it from Spring code

```java
// 1. Inject FluentMetrics and call it inline.
OrderService(FluentMetrics metrics) { this.metrics = metrics; }

// 2. Inject ready-made instruments by name.
//    Best for hot paths: the meter is resolved once and held in a final field.
OrderService(@Metric("orders.placed") FluentCounter placed,
             @Metric("payment.latency") FluentTimer paymentLatency,
             @Metric(value = "payload.bytes", tags = {"topic", "orders"}) FluentSummary bytes) { ... }

// 3. Hold an instrument in a field, created from FluentMetrics.
this.placed = metrics.counter("orders.placed");
```

`@Metric` works on constructor parameters, fields and `@Autowired` setters, for counters, timers and summaries. Gauges and traces are not injectable (a gauge needs your object, and a trace wraps one piece of work). The prefix and common tags apply, a bean of the same type that you define yourself wins, and a missing or invalid `@Metric` fails startup with a message naming the class. The [sample application](spring-fluent-metrics-sample/src/main/java/io/github/kolivero/fluentmetrics/sample/OrderService.java) uses all three.

## Instruments

The examples below are compiled and run by `ReadmeExamplesTest`, which fails if the README and the tested code differ.

### Counters

```java
metrics.counter("orders.placed").increment();

// With tags. Keys and values alternate.
metrics.counter("orders.placed", "region", "eu", "channel", "web").increment();

// Fluent tags and a description, and counting more than one at a time.
metrics
    .counter("items.shipped")
    .tag("warehouse", "north")
    .description("Items shipped")
    .increment(3);
```

### Timers

```java
// Time some work. The result (or the exception) passes straight through.
String invoice = metrics.timer("invoice.render").time(() -> "rendered invoice");

// Record a duration you measured yourself.
metrics.timer("queue.wait").record(Duration.ofMillis(40));
```

### Distribution summaries

```java
// Sizes and amounts: payload bytes, basket value, items per order.
metrics.summary("payload.size").baseUnit("bytes").record(2048);
metrics.summary("basket.value", "currency", "EUR").record(59.90);
```

### Gauges

A gauge reports a current value, read when the backend scrapes it. Registration is a single call.

```java
// Tied to an object. It is held weakly, so it never keeps the object alive.
Queue<String> queue = new ArrayDeque<>();
metrics.gauge("queue.depth", queue, Queue::size, "queue", "orders");

// From a supplier. It is held strongly, so use it for things that live as long as the app.
List<String> jobs = new ArrayList<>();
metrics.gauge("jobs.running", jobs::size);
```

## Traces

`trace()` wraps a unit of work in a Micrometer Observation. It records a **timer named after the trace** and tags it with the outcome.

```java
String receipt =
    metrics.trace("payment.authorize", "provider", "stripe").call(() -> "receipt-42");
```

- **Without a tracing bridge** you get the timer only. This library does not depend on `micrometer-tracing`.
- **With a tracing bridge** (OpenTelemetry or Brave on the classpath) the same call is also a **span**. Tags become span tags too, and `attribute(key, value)` adds high-cardinality values such as ids to the span only, never to a metric.

Every trace is tagged `outcome=success` or `outcome=failure`. If the work throws, the outcome is `failure`, the `error` tag holds the exception type, and the **same exception is rethrown unchanged**. A declined payment usually returns a normal value, so give the trace a predicate to say what counts as success:

```java
String result =
    metrics.trace("payment.authorize").call(() -> "DECLINED", r -> r.equals("APPROVED"));
```

If the predicate returns false the outcome is `failure`, nothing is thrown, and you still get the result. The predicate runs once, and only when the work returned normally.

One timer answers "how many, how many succeeded, how many failed". In Datadog, for a trace named `order.process`:

| Question | Query |
|---|---|
| Transactions processed | `sum:order.process.count{*}.as_count()` |
| Succeeded | `sum:order.process.count{outcome:success}.as_count()` |
| Failed | `sum:order.process.count{outcome:failure}.as_count()` |
| Why they failed | the failed query, grouped by `error` |

Prometheus is the same with `order_process_seconds_count{outcome="failure"}`.

## Configuration

| Property | Default | Meaning |
|---|---|---|
| `spring.fluent-metrics.enabled` | `true` | `false` registers `FluentMetrics.noop()`. It works without a `MeterRegistry`, and common tags and the cardinality limit are not applied. |
| `spring.fluent-metrics.prefix` | none | Prefix for every meter name made through `FluentMetrics`, for example `shop` gives `shop.orders.placed`. |
| `spring.fluent-metrics.common-tags.<key>` | none | Tags added to every meter in the registry. A meter's own tag wins over a common tag with the same key. Meters registered before `FluentMetrics` is created do not get them. |
| `spring.fluent-metrics.cardinality-limit` | `100` | Maximum tag combinations per meter name, for meters created through `FluentMetrics` (including `@Metric` and traces). Meters from your own Micrometer calls or other libraries are not limited. Removing a meter from the registry frees its place. Must be at least 1. |

```yaml
spring:
  fluent-metrics:
    prefix: shop
    common-tags:
      service: order-service
    cardinality-limit: 100
```

If the application has an `ObservationRegistry` bean, `trace()` uses it and adds no handlers to it, so make sure it has a `DefaultMeterObservationHandler` (Spring Boot Actuator registers one) if traces should record a timer. Otherwise `FluentMetrics` uses a private registry that does. If you define your own `FluentMetrics` bean it replaces the auto-configured one.

Without Spring Boot, build it yourself:

```java
FluentMetrics shop =
    FluentMetrics.builder(registry)
        .prefix("shop") // every name becomes shop.<name>
        .cardinalityLimit(500) // at most 500 tag combinations per meter name
        .build();
```

## Error behavior

| Situation | What happens |
|---|---|
| Invalid meter name, or an odd number of tag arguments | `IllegalArgumentException` at the call site, in tests and in production. |
| `null` or blank tag value | The tag is dropped and counted in `fluent.metrics.tags.dropped{reason}`. The call still records. |
| Too many tag combinations for one meter name | New combinations are refused and every refusal is counted in `fluent.metrics.series.dropped{meter}`. Series that already exist keep working. |
| The registry or an exporter throws | Swallowed and logged. Your business call runs once and keeps its result or exception. |
| `OutOfMemoryError` and other fatal JVM errors | Never swallowed. |

Logging uses SLF4J. The first failure of a kind logs at WARN, and repeats at DEBUG:

```
WARN  Metrics instrumentation failed (counter.increment); the application is not affected. Further failures of this kind are logged at DEBUG.
WARN  Meter 'orders.placed' reached the cardinality limit of 100 series, so new tag combinations are dropped. Check for a tag with unbounded values such as ids or timestamps.
```

Nothing is logged on the success path.

Use `FluentMetrics.noop()` in unit tests, or whenever metrics are off. Every call works and records nothing, and work passed to `time(...)` and `trace(...)` still runs once.

```java
FluentMetrics quiet = FluentMetrics.noop();
quiet.counter("orders.placed").increment(); // records nothing, throws nothing
```

## Testing your instrumentation

Add `spring-fluent-metrics-test` as a test dependency. It has assertions that read like English and fail with messages that list the meters that do exist, the closest name, and the tags each series has.

```java
metrics.counter("orders.placed", "region", "eu").increment(3);

assertThat(registry).hasCounter("orders.placed").withTag("region", "eu").withCount(3);
assertThat(registry).doesNotHaveMeter("orders.cancelled");
```

It covers counters, timers, summaries and gauges. For traces, add a `RecordingObservationHandler` to your observation registry and assert with `handler.named("checkout.submit").hasLowCardinalityTag("outcome", "success")`. A trace's timer is asserted with `hasTimer("checkout.submit")`.

## Non-goals

- Not a replacement for Micrometer. It is a thin layer over it, and everything you register is a normal Micrometer meter.
- No exporters. Datadog, Prometheus, OpenTelemetry and the rest come from your Micrometer setup.
- No annotations that wrap whole methods in 0.1.0. A method-level trace annotation is planned for later. Micrometer's `@Observed` already covers the basic case.
- Not tied to Spring Boot at the core. `spring-fluent-metrics-core` works without Spring.

## Modules

| Module | Purpose |
|---|---|
| `spring-fluent-metrics-core` | The fluent API. Framework-free, depends only on `micrometer-core` (and SLF4J). |
| `spring-fluent-metrics-autoconfigure` | Spring Boot auto-configuration, properties and `@Metric` injection. |
| `spring-fluent-metrics-spring-boot-starter` | The one dependency applications add. |
| `spring-fluent-metrics-test` | Optional assertions for testing your own instrumentation. |

## Performance

Instruments you keep in a field, or inject with `@Metric`, cost the same as holding a raw Micrometer meter and allocate nothing. Creating an instrument on every call, such as `metrics.counter("x", "k", v).increment()` in a hot loop, adds a few nanoseconds. A trace carries an extra `outcome` tag, which has a small Micrometer cost. See [docs/performance.md](docs/performance.md) for measurements against raw Micrometer.

## Use it from another project on your machine

Nothing here is published to a public repository. To use the library in your other projects, install it into your local Maven repository (`~/.m2`) from a checkout:

```
./gradlew build publishToMavenLocal
```

This installs four artifacts under `io.github.kolivero` at version `0.1.0-SNAPSHOT` (change it in `gradle.properties`): `spring-fluent-metrics-core`, `-autoconfigure`, `-spring-boot-starter` and `-test`, each with sources and Javadoc jars. Run it again after you change the code.

In the other project, add `mavenLocal()` and the starter. For Gradle:

```groovy
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    implementation 'io.github.kolivero:spring-fluent-metrics-spring-boot-starter:0.1.0-SNAPSHOT'
    implementation 'org.springframework.boot:spring-boot-starter-actuator' // provides the MeterRegistry
    testImplementation 'io.github.kolivero:spring-fluent-metrics-test:0.1.0-SNAPSHOT'
}
```

Maven uses your local repository automatically:

```xml
<dependency>
  <groupId>io.github.kolivero</groupId>
  <artifactId>spring-fluent-metrics-spring-boot-starter</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
<!-- Provides the MeterRegistry. The version comes from Spring Boot's dependency management. -->
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

To check the installed artifacts the way a consumer sees them, run the `consumer-check` project. It is a separate small Spring Boot project that resolves the starter from `~/.m2`, boots, and checks that `FluentMetrics`, `@Metric` injection and the packaged configuration metadata work:

```
./gradlew publishToMavenLocal
./gradlew -p consumer-check test
```

## Building

Requires JDK 21.

```
./gradlew build
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for the code standards.

## License

[MIT](LICENSE)
