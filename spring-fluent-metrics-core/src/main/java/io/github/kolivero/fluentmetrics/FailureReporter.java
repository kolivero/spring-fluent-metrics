package io.github.kolivero.fluentmetrics;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Logs instrumentation failures without flooding the log.
 *
 * <p>The first failure of each kind is logged at WARN, with the stack trace, so it gets noticed.
 * Repeats of the same kind are logged at DEBUG. A kind is a fixed label such as {@code
 * "counter.increment"}, so the set of kinds is small and bounded by the code.
 */
final class FailureReporter {

  private static final Logger log = LoggerFactory.getLogger(FailureReporter.class);

  private final Set<String> reportedKinds = ConcurrentHashMap.newKeySet();

  void report(String kind, Throwable failure) {
    if (reportedKinds.add(kind)) {
      log.warn(
          "Metrics instrumentation failed ({}); the application is not affected."
              + " Further failures of this kind are logged at DEBUG.",
          kind,
          failure);
    } else {
      log.debug("Metrics instrumentation failed again ({})", kind, failure);
    }
  }
}
