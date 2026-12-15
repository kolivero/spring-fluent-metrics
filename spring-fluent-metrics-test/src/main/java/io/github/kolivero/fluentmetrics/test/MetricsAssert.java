package io.github.kolivero.fluentmetrics.test;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.assertj.core.api.AbstractAssert;

/**
 * Assertions on what a {@link MeterRegistry} recorded, written to read like English and to fail
 * with messages that say what to fix:
 *
 * <pre>{@code
 * assertThat(registry).hasCounter("orders.placed").withTag("region", "eu").withCount(3);
 * assertThat(registry).doesNotHaveMeter("orders.cancelled");
 * }</pre>
 *
 * Use the static factory here (not AssertJ's {@code assertThat}) for registries.
 */
public final class MetricsAssert extends AbstractAssert<MetricsAssert, MeterRegistry> {

  private MetricsAssert(MeterRegistry registry) {
    super(registry, MetricsAssert.class);
  }

  /** Starts assertions on the given registry. */
  public static MetricsAssert assertThat(MeterRegistry registry) {
    return new MetricsAssert(Objects.requireNonNull(registry, "registry"));
  }

  /**
   * Asserts the registry has at least one counter with this name (any tags). Narrow it with {@link
   * CounterAssert#withTag}. The name is the final one, so include any configured prefix.
   */
  public CounterAssert hasCounter(String name) {
    return new CounterAssert(
        name, series(name, "counter", actual.find(name).counters()), List.of());
  }

  /** Asserts the registry has at least one timer with this name. A trace's timer is a timer too. */
  public TimerAssert hasTimer(String name) {
    return new TimerAssert(name, series(name, "timer", actual.find(name).timers()), List.of());
  }

  /** Asserts the registry has at least one distribution summary with this name. */
  public SummaryAssert hasSummary(String name) {
    return new SummaryAssert(
        name, series(name, "summary", actual.find(name).summaries()), List.of());
  }

  /** Asserts the registry has at least one gauge with this name. */
  public GaugeAssert hasGauge(String name) {
    return new GaugeAssert(name, series(name, "gauge", actual.find(name).gauges()), List.of());
  }

  /** Asserts the registry has no meter of any type with this name. */
  public MetricsAssert doesNotHaveMeter(String name) {
    List<Meter> found = actual.find(name).meters().stream().toList();
    if (!found.isEmpty()) {
      throw new AssertionError(
          "Expected no meter named \""
              + name
              + "\" but found "
              + MeterMessages.typeOf(found.get(0))
              + " with tags "
              + MeterMessages.tagSets(found));
    }
    return this;
  }

  private <M extends Meter> List<M> series(String name, String kind, Collection<M> found) {
    if (found.isEmpty()) {
      throw new AssertionError(MeterMessages.missing(actual, name, kind));
    }
    return List.copyOf(found);
  }
}
