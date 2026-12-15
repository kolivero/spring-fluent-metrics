package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import ch.qos.logback.classic.Level;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

/** Instrumentation problems must be visible, but must never reach business code. */
class FluentMetricsSafetyTest {

  private double droppedCount(SimpleMeterRegistry registry, String reason) {
    Counter dropped = registry.find("fluent.metrics.tags.dropped").tag("reason", reason).counter();
    return dropped == null ? 0.0 : dropped.count();
  }

  @Test
  void tag_withNullValue_countsTheDropWithReasonNullValue() {
    var registry = new SimpleMeterRegistry();
    var metrics = FluentMetrics.create(registry);

    metrics.counter("orders.placed").tag("region", null).increment();

    assertThat(droppedCount(registry, "null_value")).isEqualTo(1.0);
  }

  @Test
  void tag_withBlankValue_countsTheDropWithReasonBlankValue() {
    var registry = new SimpleMeterRegistry();
    var metrics = FluentMetrics.create(registry);

    metrics.counter("orders.placed", "region", "  ", "channel", "web").increment();

    assertThat(droppedCount(registry, "blank_value")).isEqualTo(1.0);
    assertThat(registry.get("orders.placed").tag("channel", "web").counter().count())
        .isEqualTo(1.0);
  }

  @Test
  void droppedTagsCounter_ignoresThePrefix() {
    var registry = new SimpleMeterRegistry();
    var metrics = FluentMetrics.builder(registry).prefix("sales").build();

    metrics.counter("orders.placed").tag("region", null).increment();

    assertThat(droppedCount(registry, "null_value")).isEqualTo(1.0);
    assertThat(registry.find("sales.fluent.metrics.tags.dropped").counter()).isNull();
  }

  @Test
  void increment_whenTheRegistryFails_doesNotThrowAndLogsOneWarning() {
    var registry = new FlakyMeterRegistry();
    var metrics = FluentMetrics.create(registry);
    FluentCounter counter = metrics.counter("orders.placed");

    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      assertThatCode(counter::increment).doesNotThrowAnyException();
      assertThatCode(counter::increment).doesNotThrowAnyException();

      assertThat(logs.events(Level.WARN)).hasSize(1);
      assertThat(logs.events(Level.DEBUG)).hasSize(1);
    }
  }

  @Test
  void increment_afterTheRegistryRecovers_succeeds() {
    var registry = new FlakyMeterRegistry();
    FluentCounter counter = FluentMetrics.create(registry).counter("orders.placed");
    counter.increment();

    registry.recover();
    counter.increment();

    assertThat(registry.get("orders.placed").counter().count()).isEqualTo(1.0);
  }

  @Test
  void tag_withNullValueWhileTheRegistryFails_doesNotThrow() {
    var metrics = FluentMetrics.create(new FlakyMeterRegistry());

    assertThatCode(() -> metrics.counter("orders.placed").tag("region", null))
        .doesNotThrowAnyException();
  }

  @Test
  void increment_withNegativeNaNOrInfiniteAmount_isIgnoredAndReportedOnce() {
    var registry = new SimpleMeterRegistry();
    FluentCounter counter = FluentMetrics.create(registry).counter("odd.amounts");

    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      counter.increment(-1);
      counter.increment(Double.NaN);
      counter.increment(Double.POSITIVE_INFINITY);
      counter.increment(2);

      assertThat(registry.get("odd.amounts").counter().count()).isEqualTo(2.0);
      assertThat(logs.events(Level.WARN)).hasSize(1);
      assertThat(logs.events(Level.DEBUG)).hasSize(2);
    }
  }

  @Test
  void increment_onTheSuccessPath_logsNothing() {
    var registry = new SimpleMeterRegistry();
    var metrics = FluentMetrics.create(registry);

    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      metrics.counter("orders.placed", "region", "eu").increment();

      assertThat(logs.events()).isEmpty();
    }
  }
}
