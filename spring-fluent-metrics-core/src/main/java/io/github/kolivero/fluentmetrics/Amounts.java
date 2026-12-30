package io.github.kolivero.fluentmetrics;

/** The rule for amounts given to counters and summaries. */
final class Amounts {

  private Amounts() {}

  /** True if the amount can be recorded: finite and not negative. */
  static boolean isValid(double amount) {
    return amount >= 0 && Double.isFinite(amount);
  }
}
