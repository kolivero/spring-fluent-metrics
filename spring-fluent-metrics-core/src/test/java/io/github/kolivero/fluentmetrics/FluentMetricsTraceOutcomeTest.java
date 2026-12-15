package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FluentMetricsTraceOutcomeTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final FluentMetrics metrics = FluentMetrics.create(registry);

  private long count(String name, String outcome) {
    var search = registry.find(name).tag("outcome", outcome).timer();
    return search == null ? 0 : search.count();
  }

  @Test
  void aTraceThatReturnsNormally_isASuccess() {
    metrics.trace("order.process").run(() -> {});

    assertThat(count("order.process", "success")).isEqualTo(1);
    assertThat(count("order.process", "failure")).isZero();
  }

  @Test
  void aTraceThatThrows_isAFailure_andTheSameExceptionIsRethrown() {
    IllegalStateException boom = new IllegalStateException("boom");

    assertThatThrownBy(() ->
            metrics
                .trace("order.process")
                .run(() -> {
                  throw boom;
                }))
        .isSameAs(boom);

    assertThat(count("order.process", "failure")).isEqualTo(1);
    assertThat(count("order.process", "success")).isZero();
    // The error tag still says what went wrong.
    assertThat(
            registry.get("order.process").tag("outcome", "failure").timer().getId().getTag("error"))
        .isEqualTo("IllegalStateException");
  }

  @Test
  void successesAndFailuresAreCountedTogetherByTheSameTimer() {
    metrics.trace("order.process").run(() -> {});
    metrics.trace("order.process").run(() -> {});
    assertThatThrownBy(() ->
            metrics
                .trace("order.process")
                .run(() -> {
                  throw new IllegalStateException();
                }))
        .isInstanceOf(IllegalStateException.class);

    assertThat(count("order.process", "success")).isEqualTo(2);
    assertThat(count("order.process", "failure")).isEqualTo(1);
    long total = registry.find("order.process").timers().stream().mapToLong(t -> t.count()).sum();
    assertThat(total).isEqualTo(3);
  }

  @Test
  void aPredicateReturningFalse_marksAFailureWithoutThrowing_andReturnsTheResult() {
    String result = metrics.trace("payment.authorize").call(() -> "DECLINED", "OK"::equals);

    assertThat(result).isEqualTo("DECLINED");
    assertThat(count("payment.authorize", "failure")).isEqualTo(1);
    assertThat(count("payment.authorize", "success")).isZero();
    assertThat(
            registry
                .get("payment.authorize")
                .tag("outcome", "failure")
                .timer()
                .getId()
                .getTag("error"))
        .isEqualTo("none");
  }

  @Test
  void aPredicateReturningTrue_isASuccess() {
    metrics.trace("payment.authorize").call(() -> "OK", "OK"::equals);

    assertThat(count("payment.authorize", "success")).isEqualTo(1);
  }

  @Test
  void thePredicateRunsOnceOnANormalReturn_andNeverWhenTheWorkThrows() {
    AtomicInteger calls = new AtomicInteger();

    metrics.trace("t").call(() -> "x", r -> calls.incrementAndGet() > 0);
    assertThatThrownBy(() ->
            metrics
                .trace("t")
                .call(
                    () -> {
                      throw new IllegalStateException();
                    },
                    r -> calls.incrementAndGet() > 0))
        .isInstanceOf(IllegalStateException.class);

    assertThat(calls).hasValue(1);
  }

  @Test
  void aThrowingPredicate_isReportedOnce_keepsSuccess_andStillReturnsTheResult() {
    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      String result =
          metrics
              .trace("payment.authorize")
              .call(
                  () -> "OK",
                  r -> {
                    throw new IllegalStateException("bad predicate");
                  });

      assertThat(result).isEqualTo("OK");
      assertThat(count("payment.authorize", "success")).isEqualTo(1);
      assertThat(logs.events(Level.WARN)).hasSize(1);
    }
  }

  @Test
  void aNullPredicateOrWork_isRejected() {
    assertThatThrownBy(() -> metrics.trace("t").call(null, r -> true))
        .isInstanceOf(NullPointerException.class);
    assertThat(metrics.trace("t").call(() -> "x", null)).isEqualTo("x");
  }

  @Test
  void theOutcomeTagIsPresentOnTheObservationContext() {
    RecordingObservationHandler handler = new RecordingObservationHandler();
    var observations = io.micrometer.observation.ObservationRegistry.create();
    observations.observationConfig().observationHandler(handler);
    FluentMetrics custom =
        FluentMetrics.builder(registry).observationRegistry(observations).build();

    custom.trace("t").call(() -> "x", r -> false);

    assertThat(handler.contexts().get(0).getLowCardinalityKeyValue("outcome").getValue())
        .isEqualTo("failure");
  }

  @Test
  void whenMarkingTheFailureFails_theWorkStillRunsOnceAndTheExceptionPassesThrough() {
    // A handler that fails on error must not stop the outcome or the exception getting through.
    RecordingObservationHandler handler = new RecordingObservationHandler().failOnError();
    var observations = io.micrometer.observation.ObservationRegistry.create();
    observations.observationConfig().observationHandler(handler);
    FluentMetrics custom =
        FluentMetrics.builder(registry).observationRegistry(observations).build();
    IllegalStateException boom = new IllegalStateException("boom");

    assertThatThrownBy(() ->
            custom
                .trace("t")
                .run(() -> {
                  throw boom;
                }))
        .isSameAs(boom);
    assertThat(handler.contexts().get(0).getLowCardinalityKeyValue("outcome").getValue())
        .isEqualTo("failure");
  }

  @Test
  void aNoopInstance_returnsTheResultAndRecordsNothing() {
    FluentMetrics noop = FluentMetrics.noop();

    assertThat(noop.trace("t").call(() -> "x", r -> false)).isEqualTo("x");
  }
}
