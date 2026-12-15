package io.github.kolivero.fluentmetrics.benchmarks;

import io.github.kolivero.fluentmetrics.FluentCounter;
import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.github.kolivero.fluentmetrics.FluentSummary;
import io.github.kolivero.fluentmetrics.FluentTimer;
import io.micrometer.common.KeyValue;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * Each pair measures the raw Micrometer idiom and the fluent equivalent doing the same work, so the
 * difference is the cost of the fluent layer. Benchmarks are named {@code <case>Raw} and {@code
 * <case>Fluent}.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class MetricsBenchmarks {

  private static final KeyValue OUTCOME_SUCCESS = KeyValue.of("outcome", "success");

  private static final String[] REGIONS = {"r0", "r1", "r2", "r3"};
  private static final Duration DURATION = Duration.ofMillis(5);

  private SimpleMeterRegistry registry;
  private FluentMetrics metrics;

  private Counter rawCounter;
  private FluentCounter fluentCounter;
  private Timer rawTimer;
  private FluentTimer fluentTimer;
  private DistributionSummary rawSummary;
  private FluentSummary fluentSummary;

  private ObservationRegistry observations;

  private int next;

  @Setup
  public void setUp() {
    registry = new SimpleMeterRegistry();
    metrics = FluentMetrics.create(registry);

    rawCounter = registry.counter("orders.held");
    fluentCounter = metrics.counter("orders.held");
    rawTimer = registry.timer("payment.latency");
    fluentTimer = metrics.timer("payment.latency");
    rawSummary = registry.summary("payload.bytes");
    fluentSummary = metrics.summary("payload.bytes");
    observations = ObservationRegistry.create();
    observations
        .observationConfig()
        .observationHandler(new DefaultMeterObservationHandler(registry));
    // Create every series up front so the benchmarks measure steady state, not first registration.
    for (String region : REGIONS) {
      registry.counter("orders.dynamic", "region", region);
    }
    registry.counter("orders.fixed", "region", "eu");
  }

  private String nextRegion() {
    next = (next + 1) & 3;
    return REGIONS[next];
  }

  // 1. A counter held in a field.

  @Benchmark
  public void heldCounterRaw() {
    rawCounter.increment();
  }

  @Benchmark
  public void heldCounterFluent() {
    fluentCounter.increment();
  }

  // 2. A counter looked up on every call with fixed tags.

  @Benchmark
  public void fixedTagsPerCallRaw() {
    registry.counter("orders.fixed", "region", "eu").increment();
  }

  @Benchmark
  public void fixedTagsPerCallFluent() {
    metrics.counter("orders.fixed", "region", "eu").increment();
  }

  // 3. A counter looked up on every call with a tag value that changes.

  @Benchmark
  public void dynamicTagPerCallRaw() {
    registry.counter("orders.dynamic", "region", nextRegion()).increment();
  }

  @Benchmark
  public void dynamicTagPerCallFluent() {
    metrics.counter("orders.dynamic").tag("region", nextRegion()).increment();
  }

  // 4. Timers.

  @Benchmark
  public void timerRecordRaw() {
    rawTimer.record(DURATION);
  }

  @Benchmark
  public void timerRecordFluent() {
    fluentTimer.record(DURATION);
  }

  @Benchmark
  public int timerTimeSupplierRaw() {
    return rawTimer.record(() -> 42);
  }

  @Benchmark
  public int timerTimeSupplierFluent() {
    return fluentTimer.time(() -> 42);
  }

  // 5. Distribution summaries.

  @Benchmark
  public void summaryRecordRaw() {
    rawSummary.record(512);
  }

  @Benchmark
  public void summaryRecordFluent() {
    fluentSummary.record(512);
  }

  // 6. Traces. Both record a timer through the same kind of handler.

  // Raw trace plus the same "outcome" tag the fluent trace always adds, so the pair is comparable.
  @Benchmark
  public int traceRaw() {
    Observation observation =
        Observation.createNotStarted("raw.checkout", observations)
            .lowCardinalityKeyValue(OUTCOME_SUCCESS)
            .start();
    Observation.Scope scope = observation.openScope();
    try {
      return 42;
    } finally {
      scope.close();
      observation.stop();
    }
  }

  @Benchmark
  public int traceFluent() {
    return metrics.trace("fluent.checkout").call(() -> 42);
  }

  // 7. Diagnostics: where does the per-call cost of the fluent form come from?

  @Benchmark
  public Object diagnosticCreateWithoutTags() {
    return metrics.counter("orders.fixed");
  }

  @Benchmark
  public Object diagnosticCreateWithFixedTags() {
    return metrics.counter("orders.fixed", "region", "eu");
  }

  @Benchmark
  public Object diagnosticRawTagsOf() {
    return Tags.of("region", "eu");
  }

  // 8. The no-op instance, to show what "disabled" costs.

  @Benchmark
  public void noopCounterPerCall() {
    FluentMetrics.noop().counter("orders.fixed", "region", "eu").increment();
  }
}
