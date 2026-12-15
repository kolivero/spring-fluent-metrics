package io.github.kolivero.fluentmetrics.test;

import io.micrometer.core.instrument.Meter;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.AbstractAssert;

/**
 * What every meter assertion shares: a list of series with one name that {@code withTag} and {@code
 * hasNoTag} narrow, and a rule that a value is only read when exactly one series is left.
 *
 * <p>The self type is the one use of generics here, and it earns its place: it lets four assertion
 * classes share this code while each narrowing call still returns its own type.
 *
 * @param <S> the concrete assertion type, returned from each narrowing call
 * @param <M> the kind of meter being asserted
 */
abstract class SeriesAssert<S extends SeriesAssert<S, M>, M extends Meter>
    extends AbstractAssert<S, List<M>> {

  private final String kind;
  private final String name;
  private final List<String> constraints;

  SeriesAssert(
      Class<S> selfType, String kind, String name, List<M> series, List<String> constraints) {
    super(series, selfType);
    this.kind = kind;
    this.name = name;
    this.constraints = constraints;
  }

  /** Creates the same kind of assertion over fewer series. */
  abstract S narrowedTo(List<M> series, List<String> constraints);

  /** Keeps only the series that have this tag value. */
  public S withTag(String key, String value) {
    List<M> kept = actual.stream().filter(m -> value.equals(m.getId().getTag(key))).toList();
    return narrow(kept, "tag " + key + "=" + value, "with tags {" + key + "=" + value + "}");
  }

  /** Keeps only the series that do not have this tag. */
  public S hasNoTag(String key) {
    List<M> kept = actual.stream().filter(m -> m.getId().getTag(key) == null).toList();
    return narrow(kept, "no tag " + key, "without the tag \"" + key + "\"");
  }

  final String name() {
    return name;
  }

  /** Fails with "Expected counter "name" (tag a=b) " followed by what was wrong. */
  final AssertionError failure(String problem) {
    String suffix = constraints.isEmpty() ? "" : " (" + String.join(", ", constraints) + ")";
    return new AssertionError("Expected " + kind + " \"" + name + "\"" + suffix + " " + problem);
  }

  /** The one series left, or a failure that asks you to narrow with {@code withTag}. */
  final M single() {
    if (actual.size() > 1) {
      throw failure(
          "but "
              + actual.size()
              + " series match: "
              + MeterMessages.tagSets(actual)
              + "\nNarrow it with withTag(key, value) before asserting a value.");
    }
    return actual.get(0);
  }

  private S narrow(List<M> kept, String constraint, String clause) {
    if (kept.isEmpty()) {
      throw new AssertionError(
          "Expected "
              + kind
              + " \""
              + name
              + "\" "
              + clause
              + " but no series matches.\nSeries found: "
              + MeterMessages.tagSets(actual));
    }
    List<String> all = new ArrayList<>(constraints);
    all.add(constraint);
    return narrowedTo(kept, List.copyOf(all));
  }
}
