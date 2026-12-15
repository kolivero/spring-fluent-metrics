package io.github.kolivero.fluentmetrics.test;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MetricsAssertSummaryAndGaugeTest {

  private SimpleMeterRegistry registry;
  private FluentMetrics metrics;

  @BeforeEach
  void setUp() {
    registry = new SimpleMeterRegistry();
    metrics = FluentMetrics.create(registry);
  }

  // --- summary ---

  @Test
  void hasSummary_withTagCountTotalAndMax_passes() {
    metrics.summary("payload.bytes", "topic", "orders").record(100);
    metrics.summary("payload.bytes", "topic", "orders").record(300);
    metrics.summary("payload.bytes", "topic", "other").record(9);

    assertThat(registry)
        .hasSummary("payload.bytes")
        .withTag("topic", "orders")
        .withCount(2)
        .withTotalAmount(400)
        .withMax(300);
  }

  @Test
  void hasSummary_missing_listsExistingMeters() {
    metrics.summary("payload.bytes").record(1);

    assertThatThrownBy(() -> assertThat(registry).hasSummary("payload.byte"))
        .hasMessageContaining("Expected a summary named \"payload.byte\"")
        .hasMessageContaining("payload.bytes (summary)")
        .hasMessageContaining("Closest match: \"payload.bytes\"");
  }

  @Test
  void withTotalAmount_wrong_showsExpectedAndActual() {
    metrics.summary("payload.bytes").record(100);

    assertThatThrownBy(() -> assertThat(registry).hasSummary("payload.bytes").withTotalAmount(5))
        .hasMessageContaining("total amount 5.0")
        .hasMessageContaining("but was 100.0");
  }

  @Test
  void summaryWithCountAndMax_wrong_showExpectedAndActual() {
    metrics.summary("payload.bytes").record(100);

    assertThatThrownBy(() -> assertThat(registry).hasSummary("payload.bytes").withCount(2))
        .hasMessageContaining("to have count 2")
        .hasMessageContaining("but was 1");
    assertThatThrownBy(() -> assertThat(registry).hasSummary("payload.bytes").withMax(7))
        .hasMessageContaining("max 7.0")
        .hasMessageContaining("but was 100.0");
  }

  // --- gauge ---

  @Test
  void hasGauge_withTagAndValue_passes() {
    List<String> queue = new ArrayList<>(List.of("a", "b"));
    metrics.gauge("queue.depth", queue, List::size, "queue", "payments");

    assertThat(registry)
        .hasGauge("queue.depth")
        .withTag("queue", "payments")
        .withValue(2)
        .withValueCloseTo(2.05, within(0.1));
  }

  @Test
  void hasGauge_missing_listsExistingMeters() {
    metrics.counter("orders.placed").increment();

    assertThatThrownBy(() -> assertThat(registry).hasGauge("queue.depth"))
        .hasMessageContaining("Expected a gauge named \"queue.depth\"")
        .hasMessageContaining("orders.placed (counter)");
  }

  @Test
  void withValue_wrong_showsExpectedAndActual() {
    List<String> queue = List.of("a");
    metrics.gauge("queue.depth", queue, List::size);

    assertThatThrownBy(() -> assertThat(registry).hasGauge("queue.depth").withValue(5))
        .hasMessageContaining("to have value 5.0")
        .hasMessageContaining("but was 1.0");
  }

  @Test
  void withValueCloseTo_outsideOffset_showsExpectedActualAndOffset() {
    List<String> queue = List.of("a");
    metrics.gauge("queue.depth", queue, List::size);

    assertThatThrownBy(
            () -> assertThat(registry).hasGauge("queue.depth").withValueCloseTo(5, within(0.5)))
        .hasMessageContaining("close to 5.0")
        .hasMessageContaining("within 0.5")
        .hasMessageContaining("but was 1.0");
  }
}
