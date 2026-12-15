package io.github.kolivero.fluentmetrics;

/** Names of the meters the library records about itself. They ignore the configured prefix. */
final class InternalMeters {

  private static final String PREFIX = "fluent.metrics.";

  /** Counts tag values that were dropped because they were null or blank, tagged by reason. */
  static final String TAGS_DROPPED = PREFIX + "tags.dropped";

  /** Counts series refused by the cardinality limit, tagged by meter name. */
  static final String SERIES_DROPPED = PREFIX + "series.dropped";

  private InternalMeters() {}

  static boolean isInternal(String meterName) {
    return meterName.startsWith(PREFIX);
  }
}
