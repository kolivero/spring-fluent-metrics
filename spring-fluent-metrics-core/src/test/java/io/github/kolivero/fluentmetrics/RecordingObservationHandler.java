package io.github.kolivero.fluentmetrics;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Records what the Observation API tells a handler, and can be told to fail on demand. */
final class RecordingObservationHandler implements ObservationHandler<Observation.Context> {

  private final List<String> events = Collections.synchronizedList(new ArrayList<>());
  private final List<Observation.Context> contexts =
      Collections.synchronizedList(new ArrayList<>());
  private final List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());
  private volatile boolean failOnStart;
  private volatile boolean failOnStop;
  private volatile boolean failOnScopeOpened;
  private volatile boolean failOnScopeClosed;
  private volatile boolean failOnError;

  RecordingObservationHandler failOnStart() {
    failOnStart = true;
    return this;
  }

  RecordingObservationHandler failOnStop() {
    failOnStop = true;
    return this;
  }

  RecordingObservationHandler failOnScopeOpened() {
    failOnScopeOpened = true;
    return this;
  }

  RecordingObservationHandler failOnScopeClosed() {
    failOnScopeClosed = true;
    return this;
  }

  RecordingObservationHandler failOnError() {
    failOnError = true;
    return this;
  }

  List<String> events() {
    return List.copyOf(events);
  }

  List<Observation.Context> contexts() {
    return List.copyOf(contexts);
  }

  List<Throwable> errors() {
    return List.copyOf(errors);
  }

  @Override
  public boolean supportsContext(Observation.Context context) {
    return true;
  }

  @Override
  public void onStart(Observation.Context context) {
    if (failOnStart) {
      throw new IllegalStateException("handler failed on start");
    }
    contexts.add(context);
    events.add("start");
  }

  @Override
  public void onScopeOpened(Observation.Context context) {
    if (failOnScopeOpened) {
      throw new IllegalStateException("handler failed on scope opened");
    }
    events.add("scopeOpened");
  }

  @Override
  public void onScopeClosed(Observation.Context context) {
    if (failOnScopeClosed) {
      throw new IllegalStateException("handler failed on scope closed");
    }
    events.add("scopeClosed");
  }

  @Override
  public void onError(Observation.Context context) {
    if (failOnError) {
      throw new IllegalStateException("handler failed on error");
    }
    errors.add(context.getError());
    events.add("error");
  }

  @Override
  public void onStop(Observation.Context context) {
    if (failOnStop) {
      throw new IllegalStateException("handler failed on stop");
    }
    events.add("stop");
  }
}
