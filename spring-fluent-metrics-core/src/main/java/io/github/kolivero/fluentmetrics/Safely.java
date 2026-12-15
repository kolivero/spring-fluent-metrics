package io.github.kolivero.fluentmetrics;

/**
 * The policy for failures inside instrumentation code: swallow and log them, so a metrics problem
 * never breaks business code.
 *
 * <p>Instruments call {@link #handle} from a {@code catch} block around their own metric work. It
 * is deliberately not a wrapper that takes a lambda: a plain {@code try/catch} adds nothing to the
 * happy path, while a capturing lambda could allocate on every call.
 *
 * <p>Errors that mean the JVM itself is in trouble ({@link VirtualMachineError}, {@link
 * LinkageError}) are rethrown. ({@code ThreadDeath} is not special-cased: it is deprecated for
 * removal and can no longer be thrown on Java 21.)
 */
final class Safely {

  private final FailureReporter reporter;

  Safely(FailureReporter reporter) {
    this.reporter = reporter;
  }

  /**
   * Logs the failure and returns normally, unless it is fatal, in which case it is rethrown.
   *
   * @param kind a fixed label for where the failure happened, such as {@code "counter.increment"}
   */
  void handle(String kind, Throwable failure) {
    if (failure instanceof VirtualMachineError || failure instanceof LinkageError) {
      throw (Error) failure;
    }
    reporter.report(kind, failure);
  }
}
