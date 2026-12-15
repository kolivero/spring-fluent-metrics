package io.github.kolivero.fluentmetrics.test;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Builds the failure messages: what exists, what was close, and which tags each series has. */
final class MeterMessages {

  private MeterMessages() {}

  static String missing(MeterRegistry registry, String name, String wantedType) {
    List<Meter> meters = registry.getMeters();
    String intro = "Expected a " + wantedType + " named \"" + name + "\" ";
    if (meters.isEmpty()) {
      return intro + "but the registry has no meters.";
    }
    Meter sameName = findByName(meters, name);
    if (sameName != null) {
      return intro + "but it is a " + typeOf(sameName) + ", not a " + wantedType + ".";
    }
    String message = intro + "but there is none.\nExisting meters: " + describeAll(meters);
    String closest = closestName(meters, name);
    return closest == null ? message : message + "\nClosest match: \"" + closest + "\"";
  }

  private static Meter findByName(List<Meter> meters, String name) {
    return meters.stream().filter(m -> m.getId().getName().equals(name)).findFirst().orElse(null);
  }

  private static String describeAll(List<Meter> meters) {
    return meters.stream()
        .map(m -> m.getId().getName() + " (" + typeOf(m) + ")")
        .distinct()
        .sorted()
        .collect(Collectors.joining(", "));
  }

  static String typeOf(Meter meter) {
    return switch (meter.getId().getType()) {
      case COUNTER -> "counter";
      case TIMER -> "timer";
      case DISTRIBUTION_SUMMARY -> "summary";
      case GAUGE -> "gauge";
      default -> meter.getId().getType().name().toLowerCase(Locale.ROOT);
    };
  }

  static String tagSets(Collection<? extends Meter> meters) {
    return meters.stream()
        .map(meter -> tags(meter.getId().getTags()))
        .collect(Collectors.joining(", "));
  }

  private static String tags(List<Tag> tags) {
    return tags.stream()
        .map(tag -> tag.getKey() + "=" + tag.getValue())
        .collect(Collectors.joining(", ", "{", "}"));
  }

  /** The existing name with the smallest edit distance, if it is close enough to be a typo. */
  private static String closestName(List<Meter> meters, String name) {
    return meters.stream()
        .map(m -> m.getId().getName())
        .distinct()
        .min(Comparator.comparingInt(candidate -> distance(candidate, name)))
        .filter(candidate -> distance(candidate, name) <= Math.max(2, name.length() / 3))
        .orElse(null);
  }

  private static int distance(String a, String b) {
    int[] previous = new int[b.length() + 1];
    for (int j = 0; j <= b.length(); j++) {
      previous[j] = j;
    }
    for (int i = 1; i <= a.length(); i++) {
      int[] current = new int[b.length() + 1];
      current[0] = i;
      for (int j = 1; j <= b.length(); j++) {
        int substitution = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
        current[j] = Math.min(substitution, Math.min(previous[j] + 1, current[j - 1] + 1));
      }
      previous = current;
    }
    return previous[b.length()];
  }
}
