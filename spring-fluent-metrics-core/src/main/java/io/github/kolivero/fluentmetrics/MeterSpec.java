package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.Tags;
import java.util.Map;

/**
 * What every instrument knows before it touches the registry: its resolved name, tags and
 * description. Immutable, so deriving a variant never affects the original.
 *
 * @param context shared collaborators
 * @param name the final meter name, already validated and prefixed
 * @param tags the tags so far
 * @param description optional human-readable description, may be null
 */
record MeterSpec(MetricsContext context, String name, Tags tags, String description) {

  MeterSpec withTag(String key, String value) {
    return withTags(TagInput.add(tags, key, value, context.tagDrops()));
  }

  MeterSpec withTags(Map<String, String> additional) {
    return withTags(TagInput.addAll(tags, additional, context.tagDrops()));
  }

  MeterSpec withDescription(String newDescription) {
    return new MeterSpec(context, name, tags, newDescription);
  }

  private MeterSpec withTags(Tags newTags) {
    return new MeterSpec(context, name, newTags, description);
  }
}
