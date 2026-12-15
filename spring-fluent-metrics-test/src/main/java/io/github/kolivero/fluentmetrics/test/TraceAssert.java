package io.github.kolivero.fluentmetrics.test;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.micrometer.observation.Observation;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.assertj.core.api.AbstractAssert;

/** Assertions on one finished trace, from {@link RecordingObservationHandler#named(String)}. */
public final class TraceAssert extends AbstractAssert<TraceAssert, Observation.Context> {

  TraceAssert(Observation.Context context) {
    super(context, TraceAssert.class);
  }

  /** Asserts a low-cardinality tag, such as {@code outcome=success}, was set. */
  public TraceAssert hasLowCardinalityTag(String key, String value) {
    KeyValue found = actual.getLowCardinalityKeyValue(key);
    if (found == null || !value.equals(found.getValue())) {
      throw failure(
          "tag "
              + key
              + "="
              + value
              + " but its tags are "
              + format(actual.getLowCardinalityKeyValues()));
    }
    return this;
  }

  /** Asserts a high-cardinality attribute, set with {@code attribute(key, value)}, was set. */
  public TraceAssert hasHighCardinalityAttribute(String key, String value) {
    KeyValue found = actual.getHighCardinalityKeyValue(key);
    if (found == null || !value.equals(found.getValue())) {
      throw failure(
          "attribute "
              + key
              + "="
              + value
              + " but its attributes are "
              + format(actual.getHighCardinalityKeyValues()));
    }
    return this;
  }

  /** Asserts the work failed with this exception type or a subtype. */
  public TraceAssert hasError(Class<? extends Throwable> type) {
    Throwable error = actual.getError();
    if (error == null) {
      throw new AssertionError(
          "Expected trace \""
              + actual.getName()
              + "\" to have failed with "
              + type.getSimpleName()
              + " but it had no error.");
    }
    if (!type.isInstance(error)) {
      throw new AssertionError(
          "Expected trace \""
              + actual.getName()
              + "\" to have failed with "
              + type.getSimpleName()
              + " but it failed with "
              + error);
    }
    return this;
  }

  private AssertionError failure(String problem) {
    return new AssertionError("Expected trace \"" + actual.getName() + "\" to have " + problem);
  }

  private static String format(KeyValues keyValues) {
    return StreamSupport.stream(keyValues.spliterator(), false)
        .map(keyValue -> keyValue.getKey() + "=" + keyValue.getValue())
        .collect(Collectors.joining(", ", "{", "}"));
  }
}
