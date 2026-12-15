package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MockClock;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.simple.SimpleConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FluentMetricsTimerTest {

  private final MockClock clock = new MockClock();
  private final SimpleMeterRegistry registry = new SimpleMeterRegistry(SimpleConfig.DEFAULT, clock);
  private final FluentMetrics metrics = FluentMetrics.create(registry);

  @Test
  void record_withADuration_countsOneSampleWithThatTime() {
    metrics.timer("payment.latency").record(Duration.ofMillis(120));

    Timer timer = registry.get("payment.latency").timer();
    assertThat(timer.count()).isEqualTo(1);
    assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(120.0);
  }

  @Test
  void time_withASupplier_returnsTheResultAndRecordsTheElapsedTime() {
    String result =
        metrics
            .timer("inventory.sync", "source", "sterling")
            .time(() -> {
              clock.add(Duration.ofMillis(250));
              return "synced";
            });

    assertThat(result).isEqualTo("synced");
    Timer timer = registry.get("inventory.sync").tag("source", "sterling").timer();
    assertThat(timer.count()).isEqualTo(1);
    assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(250.0);
  }

  @Test
  void time_withARunnable_runsTheWorkOnceAndRecordsOnce() {
    var runs = new AtomicInteger();

    metrics.timer("report.build").time(() -> runs.incrementAndGet());

    assertThat(runs).hasValue(1);
    assertThat(registry.get("report.build").timer().count()).isEqualTo(1);
  }

  @Test
  void time_withABlockLambda_runsAsARunnable() {
    var runs = new AtomicInteger();

    metrics
        .timer("report.build")
        .time(() -> {
          runs.incrementAndGet();
        });

    assertThat(runs).hasValue(1);
  }

  @Test
  void time_whenTheWorkThrows_rethrowsTheSameExceptionAndStillRecordsTheTime() {
    var failure = new IllegalStateException("business failure");

    assertThatThrownBy(() ->
            metrics
                .timer("report.build")
                .time(() -> {
                  clock.add(Duration.ofMillis(40));
                  throw failure;
                }))
        .isSameAs(failure);

    Timer timer = registry.get("report.build").timer();
    assertThat(timer.count()).isEqualTo(1);
    assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(40.0);
  }

  @Test
  void time_whenTheRegistryFails_stillRunsTheWorkAndReturnsItsResult() {
    var broken = FluentMetrics.create(new FlakyMeterRegistry());

    Integer result = broken.timer("report.build").time(() -> 42);

    assertThat(result).isEqualTo(42);
  }

  @Test
  void time_whenTheRegistryFailsAndTheWorkThrows_theBusinessExceptionWins() {
    var broken = FluentMetrics.create(new FlakyMeterRegistry());
    var failure = new IllegalStateException("business failure");

    assertThatThrownBy(() ->
            broken
                .timer("report.build")
                .time(() -> {
                  throw failure;
                }))
        .isSameAs(failure);
  }

  @Test
  void record_whenTheRegistryFails_doesNotThrow() {
    var broken = FluentMetrics.create(new FlakyMeterRegistry());

    assertThatCode(() -> broken.timer("report.build").record(Duration.ofSeconds(1)))
        .doesNotThrowAnyException();
  }

  @Test
  void record_withNullOrNegativeDuration_isIgnoredAndReportedOnce() {
    FluentTimer timer = metrics.timer("report.build");

    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      timer.record(null);
      timer.record(Duration.ofSeconds(-1));
      timer.record(Duration.ofSeconds(1));

      assertThat(registry.get("report.build").timer().count()).isEqualTo(1);
      assertThat(logs.events(Level.WARN)).hasSize(1);
      assertThat(logs.events(Level.DEBUG)).hasSize(1);
    }
  }

  @Test
  void time_withNullWork_throwsNullPointerException() {
    FluentTimer timer = metrics.timer("report.build");

    assertThatThrownBy(() -> timer.time((Runnable) null)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> timer.time((java.util.function.Supplier<String>) null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void timer_withFluentTagsAndDescription_appliesThem() {
    metrics
        .timer("payment.latency")
        .tag("provider", "stripe")
        .tags(java.util.Map.of("region", "eu"))
        .description("Time to authorize")
        .record(Duration.ofMillis(5));

    Timer timer =
        registry.get("payment.latency").tags("provider", "stripe", "region", "eu").timer();
    assertThat(timer.getId().getDescription()).isEqualTo("Time to authorize");
  }

  @Test
  void timer_withPrefix_prependsItToTheName() {
    FluentMetrics.builder(registry)
        .prefix("sales")
        .build()
        .timer("payment.latency")
        .record(Duration.ofMillis(5));

    assertThat(registry.find("sales.payment.latency").timer()).isNotNull();
  }

  @Test
  void timer_withInvalidNameOrOddTagArguments_throwsAtTheCallSite() {
    assertThatThrownBy(() -> metrics.timer("bad name"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> metrics.timer("payment.latency", "provider"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void record_onAHeldTimer_resolvesTheMeterOnlyOnce() {
    var lookups = new AtomicInteger();
    registry
        .config()
        .meterFilter(
            new MeterFilter() {
              @Override
              public Meter.Id map(Meter.Id id) {
                if (id.getName().equals("payment.latency")) {
                  lookups.incrementAndGet();
                }
                return id;
              }
            });
    FluentTimer held = metrics.timer("payment.latency");

    for (int i = 0; i < 500; i++) {
      held.record(Duration.ofMillis(1));
      held.time(() -> {});
    }

    assertThat(registry.get("payment.latency").timer().count()).isEqualTo(1_000);
    assertThat(lookups).hasValue(1);
  }
}
