package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.Meter;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The names of the meters created through the library, so the cardinality limit can leave every
 * other meter in the registry alone. A Micrometer filter cannot tell who created a meter, so each
 * name is claimed before its meter is registered.
 */
final class OwnedMeterNames {

  // Micrometer's observation handler adds this to the trace name for its in-progress timer.
  private static final String ACTIVE_SUFFIX = ".active";

  private final Set<String> names = ConcurrentHashMap.newKeySet();

  void claim(String name) {
    // Checking first keeps the usual case, a name seen before, free of locks.
    if (!names.contains(name)) {
      names.add(name);
    }
  }

  boolean isEmpty() {
    return names.isEmpty();
  }

  boolean owns(Meter.Id id) {
    String name = id.getName();
    return names.contains(name) || isActiveTimerOfOwnedName(name, id.getType());
  }

  private boolean isActiveTimerOfOwnedName(String name, Meter.Type type) {
    return type == Meter.Type.LONG_TASK_TIMER
        && name.endsWith(ACTIVE_SUFFIX)
        && names.contains(name.substring(0, name.length() - ACTIVE_SUFFIX.length()));
  }
}
