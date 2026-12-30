package io.github.kolivero.fluentmetrics;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.micrometer.core.instrument.Tag;
import io.micrometer.observation.Observation;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Wraps a unit of work in a span. Create one with {@link FluentMetrics#trace(String)}.
 *
 * <pre>{@code
 * metrics.trace("checkout.submit").attribute("cart.items", cart.size()).run(() -> checkout(cart));
 *
 * Receipt receipt = metrics.trace("payment.authorize", "provider", "stripe")
 *     .call(() -> authorize(payment));
 * }</pre>
 *
 * <p>This is built on Micrometer's Observation API, so it works with whatever the application has
 * set up: with a tracing bridge (such as OpenTelemetry) each trace becomes a span. The library does
 * not depend on tracing itself.
 *
 * <p>A timer named after the span is recorded automatically by Micrometer's {@code
 * DefaultMeterObservationHandler}, so every traced operation also has latency metrics. This class
 * does not record a second timer, because that would count every call twice.
 *
 * <p>Every trace also carries an {@code outcome} tag: {@code success} by default, {@code failure}
 * if the work throws or, with {@link #call(Supplier, Predicate)}, if the result is judged a
 * failure. Counting transactions by outcome needs no extra counters: the timer's count is the total
 * and the {@code outcome} tag splits it. This tag is set by the library and replaces a tag of the
 * same name.
 *
 * <p>Tags are low-cardinality values (they also tag the timer). Attributes are high-cardinality
 * values such as ids; they are attached to the span but never to metrics.
 *
 * <p>The work always runs exactly once and its result or exception is passed through untouched. An
 * exception from the work is recorded on the span. A problem inside the tracing code is logged and
 * swallowed.
 */
public final class FluentTrace {

  // Shared constants: the outcome is set on every call, so avoid allocating it each time.
  private static final KeyValue OUTCOME_SUCCESS = KeyValue.of("outcome", "success");
  private static final KeyValue OUTCOME_FAILURE = KeyValue.of("outcome", "failure");

  private static final String START = "trace.start";
  private static final String SCOPE = "trace.scope";
  private static final String ERROR = "trace.error";
  private static final String STOP = "trace.stop";
  private static final String CLASSIFY = "trace.classify";

  private final MeterSpec spec;
  private final KeyValues attributes;

  FluentTrace(MeterSpec spec, KeyValues attributes) {
    this.spec = spec;
    this.attributes = attributes;
  }

  /** Returns a trace with the extra low-cardinality tag; see {@link FluentCounter#tag}. */
  public FluentTrace tag(String key, String value) {
    return new FluentTrace(spec.withTag(key, value), attributes);
  }

  /** Returns a trace with all the given tags added. */
  public FluentTrace tags(Map<String, String> tags) {
    return new FluentTrace(spec.withTags(tags), attributes);
  }

  /**
   * Returns a trace with an extra attribute, stored as {@code String.valueOf(value)}. A null value
   * is dropped (and counted in {@code fluent.metrics.tags.dropped}).
   *
   * @throws IllegalArgumentException if the key is null or blank
   */
  public FluentTrace attribute(String key, Object value) {
    TagInput.requireKey(key);
    if (value == null) {
      spec.context().tagDrops().onDropped(key, DropReason.NULL_VALUE);
      return this;
    }
    return new FluentTrace(spec, attributes.and(key, String.valueOf(value)));
  }

  /** Runs the work inside the span. */
  public void run(Runnable work) {
    Objects.requireNonNull(work, "work");
    call(() -> {
      work.run();
      return null;
    });
  }

  /** Runs the work inside the span and returns its result. */
  public <T> T call(Supplier<T> work) {
    return call(work, null);
  }

  /**
   * Runs the work inside the span and returns its result. If {@code succeeded} returns false for
   * the result, the trace is recorded with {@code outcome=failure} even though nothing was thrown;
   * use it for business failures such as a declined payment. The result is returned either way.
   *
   * <p>The predicate runs once, only on a normal return. If it throws, the problem is logged, the
   * outcome stays {@code success} and the result is still returned.
   */
  public <T> T call(Supplier<T> work, Predicate<? super T> succeeded) {
    Objects.requireNonNull(work, "work");
    Observation observation = start();
    if (observation == null) {
      return work.get();
    }
    Observation.Scope previous = spec.context().observations().getCurrentObservationScope();
    Observation.Scope scope = openScope(observation, previous);
    try {
      T result = work.get();
      if (succeeded != null) {
        classify(observation, result, succeeded);
      }
      return result;
    } catch (RuntimeException | Error failure) {
      recordError(observation, failure);
      throw failure;
    } finally {
      closeScope(scope, previous);
      stop(observation);
    }
  }

  private Observation start() {
    try {
      Observation observation =
          Observation.createNotStarted(spec.name(), spec.context().observations());
      for (Tag tag : spec.tags()) {
        observation.lowCardinalityKeyValue(tag.getKey(), tag.getValue());
      }
      observation.lowCardinalityKeyValue(OUTCOME_SUCCESS);
      for (KeyValue attribute : attributes) {
        observation.highCardinalityKeyValue(attribute);
      }
      return observation.start();
    } catch (RuntimeException | Error failure) {
      spec.context().safely().handle(START, failure);
      return null;
    }
  }

  private Observation.Scope openScope(Observation observation, Observation.Scope previous) {
    try {
      return observation.openScope();
    } catch (RuntimeException | Error failure) {
      spec.context().safely().handle(SCOPE, failure);
      // Micrometer makes a new scope current before telling the handlers, so it may be left behind.
      Observation.Scope halfOpened = spec.context().observations().getCurrentObservationScope();
      if (halfOpened != previous) {
        closeScope(halfOpened, previous);
      }
      return null;
    }
  }

  private <T> void classify(Observation observation, T result, Predicate<? super T> succeeded) {
    try {
      if (!succeeded.test(result)) {
        markFailed(observation);
      }
    } catch (RuntimeException | Error failure) {
      spec.context().safely().handle(CLASSIFY, failure);
    }
  }

  private void markFailed(Observation observation) {
    observation.lowCardinalityKeyValue(OUTCOME_FAILURE);
  }

  private void recordError(Observation observation, Throwable businessFailure) {
    try {
      markFailed(observation);
      observation.error(businessFailure);
    } catch (RuntimeException | Error failure) {
      spec.context().safely().handle(ERROR, failure);
    }
  }

  // A scope that fails to close stays current, and later work on this thread would join this
  // trace, so the previous scope is put back by hand.
  private void closeScope(Observation.Scope scope, Observation.Scope previous) {
    if (scope == null) {
      return;
    }
    try {
      scope.close();
    } catch (RuntimeException | Error failure) {
      spec.context().safely().handle(SCOPE, failure);
      spec.context().observations().setCurrentObservationScope(previous);
    }
  }

  private void stop(Observation observation) {
    try {
      observation.stop();
    } catch (RuntimeException | Error failure) {
      spec.context().safely().handle(STOP, failure);
    }
  }
}
