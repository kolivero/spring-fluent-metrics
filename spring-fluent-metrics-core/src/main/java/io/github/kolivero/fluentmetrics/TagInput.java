package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.Tags;
import java.util.Map;
import java.util.Objects;

/**
 * Turns user-supplied tag input into Micrometer {@link Tags}.
 *
 * <p>Micrometer's {@code Tags} is already immutable, sorted and de-duplicated (the later value for
 * a key wins), so it is used directly instead of a custom collection.
 *
 * <p>A bad key is a programmer error and throws. A null or blank value is common at runtime (for
 * example an optional field), so it is dropped and reported to a {@link TagDropListener} instead.
 */
final class TagInput {

  private TagInput() {}

  /** Returns {@code base} plus the tag, or {@code base} itself if the value is dropped. */
  static Tags add(Tags base, String key, String value, TagDropListener listener) {
    requireKey(key);
    if (value == null) {
      listener.onDropped(key, DropReason.NULL_VALUE);
      return base;
    }
    if (value.isBlank()) {
      listener.onDropped(key, DropReason.BLANK_VALUE);
      return base;
    }
    return base.and(key, value);
  }

  static Tags addAll(Tags base, Map<String, String> tags, TagDropListener listener) {
    Objects.requireNonNull(tags, "tags");
    Tags result = base;
    for (Map.Entry<String, String> tag : tags.entrySet()) {
      result = add(result, tag.getKey(), tag.getValue(), listener);
    }
    return result;
  }

  /**
   * Adds tags given as alternating keys and values, such as {@code "region", "eu", "channel",
   * "web"}. A null or empty array adds nothing and returns {@code base} itself.
   */
  static Tags addPairs(Tags base, String[] keyValuePairs, TagDropListener listener) {
    if (keyValuePairs == null || keyValuePairs.length == 0) {
      return base;
    }
    if (keyValuePairs.length % 2 != 0) {
      throw new IllegalArgumentException(
          "Tags must be given as key/value pairs, but got %d argument(s)"
              .formatted(keyValuePairs.length));
    }
    Tags result = base;
    for (int i = 0; i < keyValuePairs.length; i += 2) {
      result = add(result, keyValuePairs[i], keyValuePairs[i + 1], listener);
    }
    return result;
  }

  /** Fails fast on a null or blank key, which is always a programmer error. */
  static void requireKey(String key) {
    if (key == null || key.isBlank()) {
      throw new IllegalArgumentException("Tag key must not be null or blank");
    }
  }
}
