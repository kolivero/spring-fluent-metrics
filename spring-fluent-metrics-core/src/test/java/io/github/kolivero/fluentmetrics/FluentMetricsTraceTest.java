package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import io.micrometer.common.KeyValue;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FluentMetricsTraceTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

  private FluentMetrics withHandler(RecordingObservationHandler handler) {
    ObservationRegistry observations = ObservationRegistry.create();
    observations.observationConfig().observationHandler(handler);
    return FluentMetrics.builder(registry).observationRegistry(observations).build();
  }

  private FluentMetrics tracing(ObservationRegistry observations) {
    return FluentMetrics.builder(registry).observationRegistry(observations).build();
  }

  // --- With the default observation registry (a timer per trace). ---

  @Test
  void run_withTheDefaultRegistry_recordsATimerNamedAfterTheSpan() {
    FluentMetrics metrics = FluentMetrics.create(registry);

    metrics.trace("checkout.submit").tag("channel", "web").run(() -> {});

    Timer timer = registry.get("checkout.submit").tag("channel", "web").timer();
    assertThat(timer.count()).isEqualTo(1);
    // The handler adds an "error" tag that is "none" when the work succeeded.
    assertThat(timer.getId().getTag("error")).isEqualTo("none");
  }

  @Test
  void call_returnsTheResultOfTheWork() {
    FluentMetrics metrics = FluentMetrics.create(registry);

    String receipt = metrics.trace("payment.authorize").call(() -> "receipt-1");

    assertThat(receipt).isEqualTo("receipt-1");
    assertThat(registry.get("payment.authorize").timer().count()).isEqualTo(1);
  }

  @Test
  void trace_withVarargsFluentTagsAndMapTags_putsThemAllOnTheTimer() {
    FluentMetrics metrics = FluentMetrics.create(registry);

    metrics
        .trace("checkout.submit", "channel", "web")
        .tag("region", "eu")
        .tags(Map.of("tier", "gold"))
        .run(() -> {});

    assertThat(
            registry
                .get("checkout.submit")
                .tags("channel", "web", "region", "eu", "tier", "gold")
                .timer()
                .count())
        .isEqualTo(1);
  }

  @Test
  void trace_withPrefix_prependsItToTheName() {
    FluentMetrics.builder(registry).prefix("sales").build().trace("checkout.submit").run(() -> {});

    assertThat(registry.find("sales.checkout.submit").timer()).isNotNull();
  }

  @Test
  void run_whenTheWorkThrows_rethrowsTheSameExceptionAndTagsTheTimerWithTheError() {
    FluentMetrics metrics = FluentMetrics.create(registry);
    var failure = new IllegalStateException("payment declined");

    assertThatThrownBy(() ->
            metrics
                .trace("payment.authorize")
                .run(() -> {
                  throw failure;
                }))
        .isSameAs(failure);

    Timer timer = registry.get("payment.authorize").timer();
    assertThat(timer.count()).isEqualTo(1);
    assertThat(timer.getId().getTag("error")).isEqualTo("IllegalStateException");
  }

  // --- With a handler that records what happens. ---

  @Test
  void run_notifiesTheHandlerInOrderWithNameTagsAndAttributes() {
    var handler = new RecordingObservationHandler();
    FluentMetrics metrics = withHandler(handler);

    metrics
        .trace("checkout.submit")
        .tag("channel", "web")
        .attribute("cart.items", 3)
        .attribute("customer", "c-42")
        .run(() -> {});

    assertThat(handler.events()).containsExactly("start", "scopeOpened", "scopeClosed", "stop");
    Observation.Context context = handler.contexts().get(0);
    assertThat(context.getName()).isEqualTo("checkout.submit");
    assertThat(context.getLowCardinalityKeyValues()).contains(KeyValue.of("channel", "web"));
    assertThat(context.getHighCardinalityKeyValues())
        .contains(KeyValue.of("cart.items", "3"), KeyValue.of("customer", "c-42"));
  }

  @Test
  void run_withAnExplicitObservationRegistry_registersNoHandlersOfItsOwn() {
    var handler = new RecordingObservationHandler();
    FluentMetrics metrics = withHandler(handler);

    metrics.trace("checkout.submit").run(() -> {});

    assertThat(registry.find("checkout.submit").timer()).isNull();
  }

  @Test
  void run_whenTheWorkThrows_tellsTheHandlerAboutTheError() {
    var handler = new RecordingObservationHandler();
    FluentMetrics metrics = withHandler(handler);
    var failure = new IllegalStateException("payment declined");

    assertThatThrownBy(() ->
            metrics
                .trace("payment.authorize")
                .run(() -> {
                  throw failure;
                }))
        .isSameAs(failure);

    assertThat(handler.errors()).containsExactly(failure);
    assertThat(handler.events()).endsWith("stop");
  }

  @Test
  void run_insideAnotherTrace_hasTheOuterTraceAsItsParent() {
    var handler = new RecordingObservationHandler();
    FluentMetrics metrics = withHandler(handler);

    metrics.trace("outer").run(() -> metrics.trace("inner").run(() -> {}));

    Observation.Context outer = handler.contexts().get(0);
    Observation.Context inner = handler.contexts().get(1);
    assertThat(inner.getName()).isEqualTo("inner");
    assertThat(inner.getParentObservation()).isNotNull();
    assertThat(inner.getParentObservation().getContextView()).isSameAs(outer);
  }

  // --- Attributes. ---

  @Test
  void attribute_withNullValue_isDroppedAndCounted() {
    var handler = new RecordingObservationHandler();
    FluentMetrics metrics = withHandler(handler);

    metrics.trace("checkout.submit").attribute("coupon", null).run(() -> {});

    assertThat(handler.contexts().get(0).getHighCardinalityKeyValues()).isEmpty();
    assertThat(
            registry
                .get("fluent.metrics.tags.dropped")
                .tag("reason", "null_value")
                .counter()
                .count())
        .isEqualTo(1.0);
  }

  @Test
  void attribute_withNullOrBlankKey_throws() {
    FluentTrace trace = FluentMetrics.create(registry).trace("checkout.submit");

    assertThatThrownBy(() -> trace.attribute(null, "x"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> trace.attribute(" ", "x"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void attribute_returnsANewTraceAndLeavesTheOriginalUnchanged() {
    var handler = new RecordingObservationHandler();
    FluentMetrics metrics = withHandler(handler);
    FluentTrace base = metrics.trace("checkout.submit");

    base.attribute("extra", "x");
    base.run(() -> {});

    assertThat(handler.contexts().get(0).getHighCardinalityKeyValues()).isEmpty();
  }

  // --- Failures inside instrumentation never reach business code. ---

  @Test
  void run_whenTheHandlerFailsOnStart_stillRunsTheWorkExactlyOnce() {
    FluentMetrics metrics = withHandler(new RecordingObservationHandler().failOnStart());
    var runs = new AtomicInteger();

    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      assertThatCode(() -> metrics.trace("checkout.submit").run(runs::incrementAndGet))
          .doesNotThrowAnyException();

      assertThat(runs).hasValue(1);
      assertThat(logs.events(Level.WARN)).hasSize(1);
    }
  }

  @Test
  void call_whenTheHandlerFailsOnStop_stillReturnsTheResult() {
    FluentMetrics metrics = withHandler(new RecordingObservationHandler().failOnStop());

    String result = metrics.trace("checkout.submit").call(() -> "done");

    assertThat(result).isEqualTo("done");
  }

  @Test
  void call_whenTheHandlerFailsOnStopAndTheWorkThrows_theBusinessExceptionWins() {
    FluentMetrics metrics = withHandler(new RecordingObservationHandler().failOnStop());
    var failure = new IllegalStateException("business failure");

    assertThatThrownBy(() ->
            metrics
                .trace("checkout.submit")
                .call(() -> {
                  throw failure;
                }))
        .isSameAs(failure);
  }

  @Test
  void call_whenTheHandlerFailsToOpenOrCloseAScope_stillReturnsTheResult() {
    FluentMetrics opening = withHandler(new RecordingObservationHandler().failOnScopeOpened());
    FluentMetrics closing = withHandler(new RecordingObservationHandler().failOnScopeClosed());

    assertThat(opening.trace("checkout.submit").call(() -> "done")).isEqualTo("done");
    assertThat(closing.trace("checkout.submit").call(() -> "done")).isEqualTo("done");
  }

  @Test
  void run_whenAHandlerFailsToOpenAScope_leavesNoScopeOnTheThread() {
    ObservationRegistry observations = ObservationRegistry.create();
    var earlier = new RecordingObservationHandler();
    observations
        .observationConfig()
        .observationHandler(earlier)
        .observationHandler(new RecordingObservationHandler().failOnScopeOpened());

    tracing(observations).trace("checkout.submit").run(() -> {});

    assertThat(observations.getCurrentObservationScope()).isNull();
    // The handler that did open the scope is told to close it.
    assertThat(earlier.events()).containsSubsequence("scopeOpened", "scopeClosed", "stop");
  }

  @Test
  void run_whenAScopeFailsToOpenInsideAnotherScope_restoresTheOuterOne() {
    ObservationRegistry observations = ObservationRegistry.create();
    var failing = new RecordingObservationHandler();
    observations.observationConfig().observationHandler(failing);
    Observation outer = Observation.start("outer", observations);

    try (Observation.Scope outerScope = outer.openScope()) {
      failing.failOnScopeOpened();
      tracing(observations).trace("checkout.submit").run(() -> {});

      assertThat(observations.getCurrentObservationScope()).isSameAs(outerScope);
    }
  }

  @Test
  void run_whenAHandlerFailsToCloseAScope_leavesNoScopeOnTheThread() {
    ObservationRegistry observations = ObservationRegistry.create();
    observations
        .observationConfig()
        .observationHandler(new RecordingObservationHandler().failOnScopeClosed());

    tracing(observations).trace("checkout.submit").run(() -> {});

    assertThat(observations.getCurrentObservationScope()).isNull();
  }

  @Test
  void run_whenAScopeFailsToOpenAndToClose_stillLeavesNoScopeOnTheThread() {
    ObservationRegistry observations = ObservationRegistry.create();
    observations
        .observationConfig()
        .observationHandler(
            new RecordingObservationHandler().failOnScopeOpened().failOnScopeClosed());

    tracing(observations).trace("checkout.submit").run(() -> {});

    assertThat(observations.getCurrentObservationScope()).isNull();
  }

  @Test
  void run_whenTheHandlerFailsToRecordTheError_theBusinessExceptionStillWins() {
    FluentMetrics metrics = withHandler(new RecordingObservationHandler().failOnError());
    var failure = new IllegalStateException("business failure");

    assertThatThrownBy(() ->
            metrics
                .trace("checkout.submit")
                .run(() -> {
                  throw failure;
                }))
        .isSameAs(failure);
  }

  // --- Input checks and the no-op instance. ---

  @Test
  void trace_withInvalidNameOrOddTagArguments_throwsAtTheCallSite() {
    FluentMetrics metrics = FluentMetrics.create(registry);

    assertThatThrownBy(() -> metrics.trace("bad name"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> metrics.trace("checkout.submit", "channel"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void run_withNullWork_throwsNullPointerException() {
    FluentTrace trace = FluentMetrics.create(registry).trace("checkout.submit");

    assertThatThrownBy(() -> trace.run(null)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> trace.call(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void noop_runsTheWorkOnceAndRecordsNothing() {
    var runs = new AtomicInteger();
    FluentMetrics noop = FluentMetrics.noop();

    noop.trace("checkout.submit", "channel", "web")
        .attribute("cart.items", 3)
        .run(runs::incrementAndGet);
    String result = noop.trace("payment.authorize").call(() -> "receipt");

    assertThat(runs).hasValue(1);
    assertThat(result).isEqualTo("receipt");
  }

  @Test
  void noop_whenTheWorkThrows_passesTheExceptionThrough() {
    var failure = new IllegalStateException("business failure");

    assertThatThrownBy(() ->
            FluentMetrics.noop()
                .trace("payment.authorize")
                .run(() -> {
                  throw failure;
                }))
        .isSameAs(failure);
  }
}
