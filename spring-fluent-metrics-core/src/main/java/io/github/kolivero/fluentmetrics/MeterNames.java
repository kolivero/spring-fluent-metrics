package io.github.kolivero.fluentmetrics;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Validates meter names and applies the optional prefix.
 *
 * <p>Invalid names are programmer errors, so they fail fast with an {@link
 * IllegalArgumentException} at the call site. Results are memoized so the common case (the same
 * names used over and over) costs one hash lookup and allocates nothing. The memo is bounded so a
 * caller that builds names dynamically cannot grow it without limit.
 */
final class MeterNames {

  /** Upper bound (approximate under concurrency) on memoized names. */
  static final int MEMO_LIMIT = 1_000;

  private static final String RULES =
      "must start with a letter and contain only letters, digits, '.', '_' or '-'";

  /** Either empty or a prefix that already ends with a dot, such as {@code "sales."}. */
  private final String prefix;

  private final ConcurrentMap<String, String> memo = new ConcurrentHashMap<>();

  /**
   * @param prefix prepended to every name; {@code null} or blank means no prefix
   * @throws IllegalArgumentException if the prefix is not a valid name
   */
  MeterNames(String prefix) {
    this.prefix = normalize(prefix);
  }

  /**
   * Returns the final meter name: the validated name with the prefix applied.
   *
   * @throws IllegalArgumentException if the name is null, empty, or contains invalid characters
   */
  String resolve(String name) {
    if (name == null) {
      throw invalid("meter name", null);
    }
    String memoized = memo.get(name);
    if (memoized != null) {
      return memoized;
    }
    requireValid(name, "meter name");
    String resolved = prefix.isEmpty() ? name : prefix + name;
    return memoize(name, resolved);
  }

  int memoizedCount() {
    return memo.size();
  }

  private String memoize(String name, String resolved) {
    if (memo.size() >= MEMO_LIMIT) {
      return resolved;
    }
    String existing = memo.putIfAbsent(name, resolved);
    return existing != null ? existing : resolved;
  }

  private static String normalize(String prefix) {
    if (prefix == null || prefix.isBlank()) {
      return "";
    }
    requireValid(prefix, "meter name prefix");
    return prefix.endsWith(".") ? prefix : prefix + ".";
  }

  private static void requireValid(String value, String what) {
    if (!isValid(value)) {
      throw invalid(what, value);
    }
  }

  private static IllegalArgumentException invalid(String what, String value) {
    return new IllegalArgumentException("Invalid %s '%s': %s".formatted(what, value, RULES));
  }

  // A plain loop instead of a regex keeps validation cheap on the first use of each name.
  private static boolean isValid(String value) {
    if (value.isEmpty() || !isAsciiLetter(value.charAt(0))) {
      return false;
    }
    for (int i = 1; i < value.length(); i++) {
      if (!isAllowed(value.charAt(i))) {
        return false;
      }
    }
    return true;
  }

  private static boolean isAllowed(char c) {
    return isAsciiLetter(c) || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-';
  }

  private static boolean isAsciiLetter(char c) {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
  }
}
