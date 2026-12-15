package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Measures how long things take. Create one with {@link FluentMetrics#timer(String)}.
 *
 * <pre>{@code
 * metrics.timer("payment.latency").record(duration);
 * Receipt receipt = metrics.timer("payment.latency", "provider", "stripe").time(() -> pay(order));
 * metrics.timer("report.build").time(() -> buildReport());
 * }</pre>
 *
 * <p>Like {@link FluentCounter}, a timer is immutable, can be kept in a field, and looks up its
 * Micrometer meter once.
 *
 * <p>The work passed to {@code time} always runs exactly once and its result (or exception) is
 * passed through untouched. Time is recorded even when the work throws. A problem inside the
 * metrics code is logged and swallowed; it never replaces the result or the work's own exception.
 */
public final class FluentTimer {

  private static final String RECORD = "timer.record";

  private final MeterSpec spec;

  // See FluentCounter: a benign, lock-free cache of the registered meter.
  private volatile Timer meter;

  FluentTimer(MeterSpec spec) {
    this.spec = spec;
  }

  /** Returns a timer with the extra tag; see {@link FluentCounter#tag(String, String)}. */
  public FluentTimer tag(String key, String value) {
    return new FluentTimer(spec.withTag(key, value));
  }

  /** Returns a timer with all the given tags added. */
  public FluentTimer tags(Map<String, String> tags) {
    return new FluentTimer(spec.withTags(tags));
  }

  /** Returns a timer with the given description. */
  public FluentTimer description(String description) {
    return new FluentTimer(spec.withDescription(description));
  }

  /** Records a duration that was measured elsewhere. Null or negative durations are ignored. */
  public void record(Duration duration) {
    if (duration == null || duration.isNegative()) {
      spec.context()
          .safely()
          .handle(
              RECORD,
              new IllegalArgumentException(
                  "Ignored timer '%s' duration of %s: must not be null or negative"
                      .formatted(spec.name(), duration)));
      return;
    }
    try {
      meter().record(duration);
    } catch (RuntimeException | Error failure) {
      spec.context().safely().handle(RECORD, failure);
    }
  }

  /** Runs the work and records how long it took. */
  public void time(Runnable work) {
    Objects.requireNonNull(work, "work");
    Timer.Sample sample = Timer.start(spec.context().registry());
    try {
      work.run();
    } finally {
      stop(sample);
    }
  }

  /** Runs the work, records how long it took, and returns its result. */
  public <T> T time(Supplier<T> work) {
    Objects.requireNonNull(work, "work");
    Timer.Sample sample = Timer.start(spec.context().registry());
    try {
      return work.get();
    } finally {
      stop(sample);
    }
  }

  private void stop(Timer.Sample sample) {
    try {
      sample.stop(meter());
    } catch (RuntimeException | Error failure) {
      spec.context().safely().handle(RECORD, failure);
    }
  }

  private Timer meter() {
    Timer resolved = meter;
    if (resolved == null) {
      resolved =
          Timer.builder(spec.name())
              .tags(spec.tags())
              .description(spec.description())
              .register(spec.context().registry());
      meter = resolved;
    }
    return resolved;
  }
}
