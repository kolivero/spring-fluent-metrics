package io.github.kolivero.fluentmetrics;

/** Told whenever a tag is dropped, so the drop can be made visible (for example as a metric). */
@FunctionalInterface
interface TagDropListener {

  /** A listener that ignores every drop. */
  TagDropListener IGNORE = (key, reason) -> {};

  void onDropped(String key, DropReason reason);
}
