package io.github.kolivero.fluentmetrics.test;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Collects every finished trace so a test can assert on it:
 *
 * <pre>{@code
 * RecordingObservationHandler handler = new RecordingObservationHandler();
 * observationRegistry.observationConfig().observationHandler(handler);
 * // ... run the code under test ...
 * handler.named("checkout.submit").hasLowCardinalityTag("outcome", "success");
 * }</pre>
 *
 * The timer a trace records comes from the application's metrics handler, not from this class:
 * assert it with {@code assertThat(registry).hasTimer("checkout.submit")}.
 */
public final class RecordingObservationHandler implements ObservationHandler<Observation.Context> {

  private final List<Observation.Context> finished = new CopyOnWriteArrayList<>();

  @Override
  public boolean supportsContext(Observation.Context context) {
    return true;
  }

  @Override
  public void onStop(Observation.Context context) {
    finished.add(context);
  }

  /** Every finished trace, oldest first. */
  public List<Observation.Context> contexts() {
    return List.copyOf(finished);
  }

  /**
   * Asserts a trace with this name has finished and returns assertions on the most recent one. Use
   * {@link #contexts()} to look at earlier ones.
   */
  public TraceAssert named(String name) {
    List<Observation.Context> snapshot = contexts();
    for (int i = snapshot.size() - 1; i >= 0; i--) {
      if (name.equals(snapshot.get(i).getName())) {
        return new TraceAssert(snapshot.get(i));
      }
    }
    if (snapshot.isEmpty()) {
      throw new AssertionError(
          "Expected a finished trace named \"" + name + "\" but there are no finished traces.");
    }
    throw new AssertionError(
        "Expected a finished trace named \""
            + name
            + "\" but there is none.\nFinished traces: "
            + String.join(
                ", ", snapshot.stream().map(Observation.Context::getName).distinct().toList()));
  }
}
