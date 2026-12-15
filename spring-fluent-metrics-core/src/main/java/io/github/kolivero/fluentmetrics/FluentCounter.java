package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.Counter;
import java.util.Map;

/**
 * Counts events. Create one with {@link FluentMetrics#counter(String)}.
 *
 * <pre>{@code
 * metrics.counter("orders.placed").increment();
 * metrics.counter("orders.placed", "region", "eu").increment();
 * metrics.counter("orders.failed").tag("reason", reason).increment();
 * }</pre>
 *
 * <p>Instances are immutable: {@link #tag}, {@link #tags} and {@link #description} return a new
 * counter and never change the receiver, so a counter can be kept in a field and shared between
 * threads. A kept counter looks up its Micrometer meter once, on first use, so later calls cost the
 * same as holding a raw Micrometer {@link Counter}.
 *
 * <p>The cached meter is tied to the registry it was created in. If meters are removed from the
 * registry while a counter is held, the held counter keeps incrementing the removed meter.
 */
public final class FluentCounter {

  private static final String INCREMENT = "counter.increment";

  private final MeterSpec spec;

  // Written without locking. Two threads may both look the meter up on first use, but the registry
  // returns the same meter to both, so the race is harmless.
  private volatile Counter meter;

  FluentCounter(MeterSpec spec) {
    this.spec = spec;
  }

  /**
   * Returns a counter with the extra tag. A null or blank value leaves the tag off (and is counted
   * in {@code fluent.metrics.tags.dropped}). A later value for the same key replaces an earlier
   * one.
   *
   * @throws IllegalArgumentException if the key is null or blank
   */
  public FluentCounter tag(String key, String value) {
    return new FluentCounter(spec.withTag(key, value));
  }

  /** Returns a counter with all the given tags added, as for {@link #tag}. */
  public FluentCounter tags(Map<String, String> tags) {
    return new FluentCounter(spec.withTags(tags));
  }

  /** Returns a counter with the given description, shown by some monitoring systems. */
  public FluentCounter description(String description) {
    return new FluentCounter(spec.withDescription(description));
  }

  /** Adds one to the counter. */
  public void increment() {
    increment(1.0);
  }

  /**
   * Adds {@code amount} to the counter. Counters only go up, so a negative, NaN or infinite amount
   * is ignored (and reported once in the log) rather than corrupting the count.
   */
  public void increment(double amount) {
    if (!isValidAmount(amount)) {
      spec.context()
          .safely()
          .handle(
              INCREMENT,
              new IllegalArgumentException(
                  "Ignored counter '%s' increment of %s: must be finite and not negative"
                      .formatted(spec.name(), amount)));
      return;
    }
    try {
      meter().increment(amount);
    } catch (RuntimeException | Error failure) {
      spec.context().safely().handle(INCREMENT, failure);
    }
  }

  private static boolean isValidAmount(double amount) {
    return amount >= 0 && Double.isFinite(amount);
  }

  private Counter meter() {
    Counter resolved = meter;
    if (resolved == null) {
      resolved =
          Counter.builder(spec.name())
              .tags(spec.tags())
              .description(spec.description())
              .register(spec.context().registry());
      meter = resolved;
    }
    return resolved;
  }
}
