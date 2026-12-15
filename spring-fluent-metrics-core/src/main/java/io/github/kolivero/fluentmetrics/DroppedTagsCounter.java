package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.Locale;

/**
 * Makes dropped tags visible by counting them in {@code fluent.metrics.tags.dropped}, tagged with
 * the reason. The meter deliberately ignores the configured prefix.
 */
final class DroppedTagsCounter implements TagDropListener {

  private final MeterRegistry registry;
  private final Safely safely;

  DroppedTagsCounter(MeterRegistry registry, Safely safely) {
    this.registry = registry;
    this.safely = safely;
  }

  @Override
  public void onDropped(String key, DropReason reason) {
    try {
      registry
          .counter(InternalMeters.TAGS_DROPPED, "reason", reason.name().toLowerCase(Locale.ROOT))
          .increment();
    } catch (RuntimeException | Error failure) {
      safely.handle("tags.dropped", failure);
    }
  }
}
