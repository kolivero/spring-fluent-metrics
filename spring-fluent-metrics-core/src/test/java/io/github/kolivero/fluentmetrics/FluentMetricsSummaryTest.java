package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FluentMetricsSummaryTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final FluentMetrics metrics = FluentMetrics.create(registry);

  @Test
  void record_updatesCountTotalAndMax() {
    FluentSummary summary = metrics.summary("payload.bytes");

    summary.record(100);
    summary.record(300);

    DistributionSummary recorded = registry.get("payload.bytes").summary();
    assertThat(recorded.count()).isEqualTo(2);
    assertThat(recorded.totalAmount()).isEqualTo(400.0);
    assertThat(recorded.max()).isEqualTo(300.0);
  }

  @Test
  void summary_withVarargsFluentTagsBaseUnitAndDescription_appliesThemAll() {
    metrics
        .summary("payload.bytes", "topic", "orders")
        .tag("region", "eu")
        .tags(Map.of("tier", "gold"))
        .baseUnit("bytes")
        .description("Size of payloads")
        .record(10);

    DistributionSummary recorded =
        registry
            .get("payload.bytes")
            .tags("topic", "orders", "region", "eu", "tier", "gold")
            .summary();
    assertThat(recorded.getId().getBaseUnit()).isEqualTo("bytes");
    assertThat(recorded.getId().getDescription()).isEqualTo("Size of payloads");
  }

  @Test
  void summary_withPrefix_prependsItToTheName() {
    FluentMetrics.builder(registry).prefix("sales").build().summary("batch.items").record(5);

    assertThat(registry.find("sales.batch.items").summary()).isNotNull();
  }

  @Test
  void summary_withNullTagValue_dropsTheTagAndCountsTheDrop() {
    metrics.summary("payload.bytes").tag("topic", null).record(10);

    assertThat(registry.get("payload.bytes").summary().getId().getTags()).isEmpty();
    assertThat(
            registry
                .get("fluent.metrics.tags.dropped")
                .tag("reason", "null_value")
                .counter()
                .count())
        .isEqualTo(1.0);
  }

  @Test
  void summary_withInvalidNameOrOddTagArguments_throwsAtTheCallSite() {
    assertThatThrownBy(() -> metrics.summary("bad name"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> metrics.summary("payload.bytes", "topic"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void record_withNegativeNaNOrInfiniteAmount_isIgnoredAndReportedOnce() {
    FluentSummary summary = metrics.summary("payload.bytes");

    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      summary.record(-5);
      summary.record(Double.NaN);
      summary.record(Double.POSITIVE_INFINITY);
      summary.record(7);

      DistributionSummary recorded = registry.get("payload.bytes").summary();
      assertThat(recorded.count()).isEqualTo(1);
      assertThat(recorded.totalAmount()).isEqualTo(7.0);
      assertThat(logs.events(Level.WARN)).hasSize(1);
      assertThat(logs.events(Level.DEBUG)).hasSize(2);
    }
  }

  @Test
  void record_whenTheRegistryFails_doesNotThrow() {
    var broken = FluentMetrics.create(new FlakyMeterRegistry());

    assertThatCode(() -> broken.summary("payload.bytes").record(10)).doesNotThrowAnyException();
  }

  @Test
  void record_onAHeldSummary_resolvesTheMeterOnlyOnce() {
    var lookups = new AtomicInteger();
    registry
        .config()
        .meterFilter(
            new MeterFilter() {
              @Override
              public Meter.Id map(Meter.Id id) {
                if (id.getName().equals("payload.bytes")) {
                  lookups.incrementAndGet();
                }
                return id;
              }
            });
    FluentSummary held = metrics.summary("payload.bytes");

    for (int i = 0; i < 1_000; i++) {
      held.record(1);
    }

    assertThat(registry.get("payload.bytes").summary().count()).isEqualTo(1_000);
    assertThat(lookups).hasValue(1);
  }
}
