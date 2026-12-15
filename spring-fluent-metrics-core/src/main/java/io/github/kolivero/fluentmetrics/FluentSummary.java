package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.DistributionSummary;
import java.util.Map;

/**
 * Records the distribution of values that are not durations, such as payload sizes or items per
 * batch. Create one with {@link FluentMetrics#summary(String)}.
 *
 * <pre>{@code
 * metrics.summary("payload.bytes").tag("topic", topic).record(payload.length);
 * metrics.summary("batch.items").record(batch.size());
 * }</pre>
 *
 * <p>Like {@link FluentCounter}, a summary is immutable, can be kept in a field, and looks up its
 * Micrometer meter once.
 */
public final class FluentSummary {

  private static final String RECORD = "summary.record";

  private final MeterSpec spec;
  private final String baseUnit;

  // See FluentCounter: a benign, lock-free cache of the registered meter.
  private volatile DistributionSummary meter;

  FluentSummary(MeterSpec spec, String baseUnit) {
    this.spec = spec;
    this.baseUnit = baseUnit;
  }

  /** Returns a summary with the extra tag; see {@link FluentCounter#tag(String, String)}. */
  public FluentSummary tag(String key, String value) {
    return new FluentSummary(spec.withTag(key, value), baseUnit);
  }

  /** Returns a summary with all the given tags added. */
  public FluentSummary tags(Map<String, String> tags) {
    return new FluentSummary(spec.withTags(tags), baseUnit);
  }

  /** Returns a summary with the given description. */
  public FluentSummary description(String description) {
    return new FluentSummary(spec.withDescription(description), baseUnit);
  }

  /** Returns a summary whose values are measured in the given unit, such as {@code "bytes"}. */
  public FluentSummary baseUnit(String baseUnit) {
    return new FluentSummary(spec, baseUnit);
  }

  /**
   * Records a value. A negative, NaN or infinite amount is ignored (and reported once in the log)
   * rather than skewing the statistics.
   */
  public void record(double amount) {
    if (!isValidAmount(amount)) {
      spec.context()
          .safely()
          .handle(
              RECORD,
              new IllegalArgumentException(
                  "Ignored summary '%s' value of %s: must be finite and not negative"
                      .formatted(spec.name(), amount)));
      return;
    }
    try {
      meter().record(amount);
    } catch (RuntimeException | Error failure) {
      spec.context().safely().handle(RECORD, failure);
    }
  }

  private static boolean isValidAmount(double amount) {
    return amount >= 0 && Double.isFinite(amount);
  }

  private DistributionSummary meter() {
    DistributionSummary resolved = meter;
    if (resolved == null) {
      resolved =
          DistributionSummary.builder(spec.name())
              .tags(spec.tags())
              .description(spec.description())
              .baseUnit(baseUnit)
              .register(spec.context().registry());
      meter = resolved;
    }
    return resolved;
  }
}
