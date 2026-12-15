package io.github.kolivero.fluentmetrics.test;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The code examples in README.md, compiled and run. Each {@code readme:begin} to {@code readme:end}
 * region must appear in the README exactly (ignoring whitespace), so an example cannot drift from
 * working code: {@link #readmeContainsEveryExample()} fails when one does.
 */
class ReadmeExamplesTest {

  // Split so this file does not match its own markers.
  private static final String BEGIN = "// readme:" + "begin";
  private static final String END = "// readme:" + "end";

  private SimpleMeterRegistry registry;
  private FluentMetrics metrics;

  @BeforeEach
  void setUp() {
    registry = new SimpleMeterRegistry();
    metrics = FluentMetrics.create(registry);
  }

  @Test
  void hello() {
    // readme:begin hello
    metrics.counter("orders.placed").increment();
    // readme:end
    assertThat(registry).hasCounter("orders.placed").withCount(1);
  }

  @Test
  void counters() {
    // readme:begin counters
    metrics.counter("orders.placed").increment();

    // With tags. Keys and values alternate.
    metrics.counter("orders.placed", "region", "eu", "channel", "web").increment();

    // Fluent tags and a description, and counting more than one at a time.
    metrics
        .counter("items.shipped")
        .tag("warehouse", "north")
        .description("Items shipped")
        .increment(3);
    // readme:end
    assertThat(registry).hasCounter("orders.placed").withTag("region", "eu").withCount(1);
    assertThat(registry).hasCounter("items.shipped").withCount(3);
  }

  @Test
  void timers() {
    // readme:begin timers
    // Time some work. The result (or the exception) passes straight through.
    String invoice = metrics.timer("invoice.render").time(() -> "rendered invoice");

    // Record a duration you measured yourself.
    metrics.timer("queue.wait").record(Duration.ofMillis(40));
    // readme:end
    assertThat(invoice).isEqualTo("rendered invoice");
    assertThat(registry).hasTimer("invoice.render").withCount(1);
    assertThat(registry).hasTimer("queue.wait").withCount(1);
  }

  @Test
  void summaries() {
    // readme:begin summaries
    // Sizes and amounts: payload bytes, basket value, items per order.
    metrics.summary("payload.size").baseUnit("bytes").record(2048);
    metrics.summary("basket.value", "currency", "EUR").record(59.90);
    // readme:end
    assertThat(registry).hasSummary("payload.size").withTotalAmount(2048);
    assertThat(registry).hasSummary("basket.value").withTag("currency", "EUR").withCount(1);
  }

  @Test
  void gauges() {
    // readme:begin gauges
    // Tied to an object. It is held weakly, so it never keeps the object alive.
    Queue<String> queue = new ArrayDeque<>();
    metrics.gauge("queue.depth", queue, Queue::size, "queue", "orders");

    // From a supplier. It is held strongly, so use it for things that live as long as the app.
    List<String> jobs = new ArrayList<>();
    metrics.gauge("jobs.running", jobs::size);
    // readme:end
    queue.add("order-1");
    assertThat(registry).hasGauge("queue.depth").withTag("queue", "orders").withValue(1);
    assertThat(registry).hasGauge("jobs.running").withValue(0);
  }

  @Test
  void traces() {
    // readme:begin trace
    String receipt =
        metrics.trace("payment.authorize", "provider", "stripe").call(() -> "receipt-42");
    // readme:end
    assertThat(receipt).isEqualTo("receipt-42");
    assertThat(registry)
        .hasTimer("payment.authorize")
        .withTag("outcome", "success")
        .withTag("provider", "stripe")
        .withCount(1);
  }

  @Test
  void tracePredicate() {
    // readme:begin tracePredicate
    String result =
        metrics.trace("payment.authorize").call(() -> "DECLINED", r -> r.equals("APPROVED"));
    // readme:end
    assertThat(result).isEqualTo("DECLINED");
    assertThat(registry).hasTimer("payment.authorize").withTag("outcome", "failure").withCount(1);
  }

  @Test
  void builderOptions() {
    // readme:begin builder
    FluentMetrics shop =
        FluentMetrics.builder(registry)
            .prefix("shop") // every name becomes shop.<name>
            .cardinalityLimit(500) // at most 500 tag combinations per meter name
            .build();
    // readme:end
    shop.counter("orders.placed").increment();
    assertThat(registry).hasCounter("shop.orders.placed").withCount(1);
  }

  @Test
  void noop() {
    // readme:begin noop
    FluentMetrics quiet = FluentMetrics.noop();
    quiet.counter("orders.placed").increment(); // records nothing, throws nothing
    // readme:end
    assertThat(registry).doesNotHaveMeter("orders.placed");
  }

  @Test
  void metricsAssertExample() {
    // readme:begin metricsAssert
    metrics.counter("orders.placed", "region", "eu").increment(3);

    assertThat(registry).hasCounter("orders.placed").withTag("region", "eu").withCount(3);
    assertThat(registry).doesNotHaveMeter("orders.cancelled");
    // readme:end
  }

  @Test
  void readmeContainsEveryExample() throws Exception {
    String readme = strip(Files.readString(Path.of("../README.md")));
    String source =
        Files.readString(
            Path.of("src/test/java/io/github/kolivero/fluentmetrics/test/ReadmeExamplesTest.java"));
    int found = 0;
    int from = 0;
    while ((from = source.indexOf(BEGIN, from)) >= 0) {
      int bodyStart = source.indexOf('\n', from) + 1;
      int end = source.indexOf(END, bodyStart);
      String example = strip(source.substring(bodyStart, end));
      assertThat(readme)
          .as("README is missing the example starting at: %s", example)
          .contains(example);
      found++;
      from = end;
    }
    assertThat(found).isGreaterThanOrEqualTo(10);
  }

  @Test
  void failFastExampleThrows() {
    assertThatThrownBy(() -> metrics.counter("bad name"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> metrics.counter("orders.placed", "region"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static String strip(String text) {
    return text.replaceAll("\\s+", "");
  }
}
