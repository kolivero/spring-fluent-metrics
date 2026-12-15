package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.config.MeterFilterReply;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class CardinalityLimitMeterFilterTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

  private CardinalityLimitMeterFilter installFilter(int limit) {
    var filter = new CardinalityLimitMeterFilter(limit, registry, safely());
    registry.config().meterFilter(filter);
    return filter;
  }

  private static Safely safely() {
    return new Safely(new FailureReporter());
  }

  private static Meter.Id counterId(String region) {
    return new Meter.Id("orders", Tags.of("region", region), null, null, Meter.Type.COUNTER);
  }

  private double seriesDropped(String meterName) {
    Counter dropped =
        registry.find("fluent.metrics.series.dropped").tag("meter", meterName).counter();
    return dropped == null ? 0.0 : dropped.count();
  }

  // --- Characterization of Micrometer: the filter design depends on this behavior. ---

  @Test
  void micrometer_asksAFilterToAcceptAMeterOnlyWhenItIsCreated() {
    var accepts = new AtomicInteger();
    registry
        .config()
        .meterFilter(
            new MeterFilter() {
              @Override
              public MeterFilterReply accept(Meter.Id id) {
                if (id.getName().equals("probe")) {
                  accepts.incrementAndGet();
                }
                return MeterFilterReply.NEUTRAL;
              }
            });

    registry.counter("probe", "k", "v");
    registry.counter("probe", "k", "v");
    registry.counter("probe", "k", "v");

    assertThat(accepts).hasValue(1);
  }

  @Test
  void micrometer_asksAgainEveryTimeADeniedMeterIsRequested() {
    var accepts = new AtomicInteger();
    registry
        .config()
        .meterFilter(
            new MeterFilter() {
              @Override
              public MeterFilterReply accept(Meter.Id id) {
                if (id.getName().equals("probe")) {
                  accepts.incrementAndGet();
                  return MeterFilterReply.DENY;
                }
                return MeterFilterReply.NEUTRAL;
              }
            });

    registry.counter("probe", "k", "v");
    registry.counter("probe", "k", "v");

    assertThat(accepts).hasValue(2);
  }

  // --- The filter itself. ---

  @Test
  void accept_belowTheLimit_allowsEveryNewTagCombination() {
    installFilter(3);

    registry.counter("orders", "region", "r1").increment();
    registry.counter("orders", "region", "r2").increment();
    registry.counter("orders", "region", "r3").increment();

    assertThat(registry.find("orders").counters()).hasSize(3);
    assertThat(seriesDropped("orders")).isZero();
  }

  @Test
  void accept_pastTheLimit_deniesNewCombinationsButKeepsExistingOnes() {
    installFilter(3);
    for (int i = 1; i <= 3; i++) {
      registry.counter("orders", "region", "r" + i).increment();
    }

    registry.counter("orders", "region", "r4").increment();
    registry.counter("orders", "region", "r1").increment();

    assertThat(registry.find("orders").counters()).hasSize(3);
    assertThat(registry.find("orders").tag("region", "r4").counter()).isNull();
    assertThat(registry.get("orders").tag("region", "r1").counter().count()).isEqualTo(2.0);
  }

  @Test
  void accept_pastTheLimit_logsOneWarningNoMatterHowManyAreDenied() {
    installFilter(1);
    registry.counter("orders", "region", "r1");

    try (LogCapture logs = LogCapture.of(CardinalityLimitMeterFilter.class)) {
      for (int i = 2; i <= 20; i++) {
        registry.counter("orders", "region", "r" + i);
      }

      assertThat(logs.events(Level.WARN)).hasSize(1);
      assertThat(logs.events(Level.WARN).get(0).getFormattedMessage())
          .contains("orders")
          .contains("1");
    }
  }

  @Test
  void accept_pastTheLimit_countsEveryDeniedSeries() {
    installFilter(1);
    registry.counter("orders", "region", "r1");

    registry.counter("orders", "region", "r2");
    registry.counter("orders", "region", "r3");

    assertThat(seriesDropped("orders")).isEqualTo(2.0);
  }

  @Test
  void accept_forACombinationAlreadyAccepted_acceptsItAgainEvenAtTheLimit() {
    var filter = new CardinalityLimitMeterFilter(1, registry, safely());

    assertThat(filter.accept(counterId("r1"))).isEqualTo(MeterFilterReply.NEUTRAL);
    // Micrometer asks again if a meter was removed and is created anew.
    assertThat(filter.accept(counterId("r1"))).isEqualTo(MeterFilterReply.NEUTRAL);
    assertThat(filter.accept(counterId("r2"))).isEqualTo(MeterFilterReply.DENY);
  }

  @Test
  void accept_tracksEachMeterNameIndependently() {
    installFilter(1);

    registry.counter("orders", "region", "r1");
    registry.counter("payments", "provider", "p1");
    registry.counter("orders", "region", "r2");

    assertThat(registry.find("orders").counters()).hasSize(1);
    assertThat(registry.find("payments").counters()).hasSize(1);
    assertThat(seriesDropped("orders")).isEqualTo(1.0);
    assertThat(seriesDropped("payments")).isZero();
  }

  @Test
  void accept_neverLimitsTheLibrarysOwnMeters() {
    installFilter(1);

    for (int i = 0; i < 5; i++) {
      registry.counter("fluent.metrics.tags.dropped", "reason", "reason" + i);
    }

    assertThat(registry.find("fluent.metrics.tags.dropped").counters()).hasSize(5);
  }

  @Test
  void accept_whenTheRegistryCannotRecordTheDrop_stillDeniesWithoutThrowing() {
    var filter = new CardinalityLimitMeterFilter(1, new FlakyMeterRegistry(), safely());

    assertThat(filter.accept(counterId("r1"))).isEqualTo(MeterFilterReply.NEUTRAL);
    assertThat(filter.accept(counterId("r2"))).isEqualTo(MeterFilterReply.DENY);
  }

  @Test
  void accept_fromManyThreads_neverExceedsTheLimit() throws Exception {
    installFilter(100);
    int threads = 16;
    ExecutorService executor = Executors.newFixedThreadPool(threads);
    var start = new CountDownLatch(1);
    try {
      List<Future<?>> futures = new ArrayList<>();
      for (int t = 0; t < threads; t++) {
        futures.add(
            executor.submit(() -> {
              start.await();
              for (int i = 0; i < 1_000; i++) {
                registry.counter("orders", "region", "r" + i).increment();
              }
              return null;
            }));
      }
      start.countDown();
      for (Future<?> future : futures) {
        future.get(30, TimeUnit.SECONDS);
      }
    } finally {
      executor.shutdownNow();
    }

    assertThat(registry.find("orders").counters()).hasSize(100);
  }

  @Test
  void constructor_withALimitBelowOne_throws() {
    assertThatThrownBy(
            () -> new CardinalityLimitMeterFilter(0, registry, new Safely(new FailureReporter())))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("0");
  }

  // --- Wiring through FluentMetrics. ---

  @Test
  void fluentMetrics_withACardinalityLimit_dropsExtraSeriesWithoutAffectingBusinessCode() {
    var metrics = FluentMetrics.builder(registry).cardinalityLimit(2).build();

    for (int i = 1; i <= 5; i++) {
      metrics.counter("orders.placed").tag("region", "r" + i).increment();
    }
    // A kept counter for a dropped series is simply a no-op.
    FluentCounter dropped = metrics.counter("orders.placed", "region", "r5");
    dropped.increment();
    dropped.increment();

    assertThat(registry.find("orders.placed").counters()).hasSize(2);
    assertThat(seriesDropped("orders.placed")).isGreaterThanOrEqualTo(3.0);
  }

  @Test
  void fluentMetrics_withoutACardinalityLimit_doesNotLimitAnything() {
    var metrics = FluentMetrics.create(registry);

    for (int i = 1; i <= 300; i++) {
      metrics.counter("orders.placed").tag("region", "r" + i).increment();
    }

    assertThat(registry.find("orders.placed").counters()).hasSize(300);
  }

  @Test
  void builder_builtTwice_keepsEnforcingTheLimit() {
    var builder = FluentMetrics.builder(registry).cardinalityLimit(1);
    builder.build();
    var metrics = builder.build();

    metrics.counter("orders.placed", "region", "r1").increment();
    metrics.counter("orders.placed", "region", "r2").increment();

    assertThat(registry.find("orders.placed").counters()).hasSize(1);
    assertThat(seriesDropped("orders.placed")).isEqualTo(1.0);
  }

  @Test
  void builder_withALimitBelowOne_throwsAtTheCallSite() {
    assertThatThrownBy(() -> FluentMetrics.builder(registry).cardinalityLimit(0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
