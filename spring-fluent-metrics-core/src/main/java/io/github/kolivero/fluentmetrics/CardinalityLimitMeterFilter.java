package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.config.MeterFilterReply;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Protects the monitoring system from tags with unbounded values (user ids, timestamps) by limiting
 * how many distinct tag combinations each meter name may have. Only meters created through the
 * library are limited: those of the application and of other libraries in the same registry are
 * left alone.
 *
 * <p>Micrometer asks a filter whether to accept a meter only when the meter is about to be created
 * (a lookup of an existing meter never reaches the filter). So the limit costs nothing on the
 * normal path, and combinations accepted earlier keep working. A denied series gets a meter that
 * does nothing, so business code is unaffected.
 *
 * <p>A meter removed from the registry gives up its place, if {@link #release} is registered as the
 * registry's removal listener.
 *
 * <p>Only meters created after the filter is installed are counted. The library's {@code
 * fluent.metrics.*} meters about itself are never limited.
 */
final class CardinalityLimitMeterFilter implements MeterFilter {

  private static final Logger log = LoggerFactory.getLogger(CardinalityLimitMeterFilter.class);

  private final int maxSeriesPerMeter;
  private final MeterRegistry registry;
  private final Safely safely;
  private final OwnedMeterNames owned;
  private final ConcurrentMap<String, Series> seriesByMeterName = new ConcurrentHashMap<>();

  CardinalityLimitMeterFilter(
      int maxSeriesPerMeter, MeterRegistry registry, Safely safely, OwnedMeterNames owned) {
    if (maxSeriesPerMeter < 1) {
      throw new IllegalArgumentException(
          "The cardinality limit must be at least 1 but was " + maxSeriesPerMeter);
    }
    this.maxSeriesPerMeter = maxSeriesPerMeter;
    this.registry = registry;
    this.safely = safely;
    this.owned = owned;
  }

  @Override
  public MeterFilterReply accept(Meter.Id id) {
    String meterName = id.getName();
    if (InternalMeters.isInternal(meterName) || !owned.owns(id)) {
      return MeterFilterReply.NEUTRAL;
    }
    Series series = seriesByMeterName.computeIfAbsent(meterName, name -> new Series());
    if (series.admit(Tags.of(id.getTagsAsIterable()), maxSeriesPerMeter)) {
      return MeterFilterReply.NEUTRAL;
    }
    reportDropped(meterName, series);
    return MeterFilterReply.DENY;
  }

  /** Frees the place of a meter that was removed, so the limit counts only meters that exist. */
  void release(Meter removed) {
    Series series = seriesByMeterName.get(removed.getId().getName());
    if (series != null) {
      series.remove(Tags.of(removed.getId().getTagsAsIterable()));
    }
  }

  private void reportDropped(String meterName, Series series) {
    if (series.firstDrop()) {
      log.warn(
          "Meter '{}' reached the cardinality limit of {} series, so new tag combinations are"
              + " dropped. Check for a tag with unbounded values such as ids or timestamps.",
          meterName,
          maxSeriesPerMeter);
    }
    try {
      registry.counter(InternalMeters.SERIES_DROPPED, "meter", meterName).increment();
    } catch (RuntimeException | Error failure) {
      safely.handle("cardinality.drop", failure);
    }
  }

  /** The tag combinations accepted so far for one meter name. */
  private static final class Series {

    private final Set<Tags> accepted = new HashSet<>();
    private boolean dropReported;

    /** True if the combination is already accepted or there is still room for it. */
    synchronized boolean admit(Tags tags, int limit) {
      if (accepted.contains(tags)) {
        return true;
      }
      if (accepted.size() >= limit) {
        return false;
      }
      accepted.add(tags);
      return true;
    }

    synchronized void remove(Tags tags) {
      accepted.remove(tags);
    }

    /** True only for the first call, so the warning is logged once per meter name. */
    synchronized boolean firstDrop() {
      boolean first = !dropReported;
      dropReported = true;
      return first;
    }
  }
}
