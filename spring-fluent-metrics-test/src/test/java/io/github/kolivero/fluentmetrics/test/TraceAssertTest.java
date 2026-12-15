package io.github.kolivero.fluentmetrics.test;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TraceAssertTest {

  private SimpleMeterRegistry registry;
  private RecordingObservationHandler handler;
  private FluentMetrics metrics;

  @BeforeEach
  void setUp() {
    registry = new SimpleMeterRegistry();
    handler = new RecordingObservationHandler();
    ObservationRegistry observations = ObservationRegistry.create();
    observations.observationConfig().observationHandler(handler);
    observations
        .observationConfig()
        .observationHandler(new DefaultMeterObservationHandler(registry));
    metrics = FluentMetrics.builder(registry).observationRegistry(observations).build();
  }

  @Test
  void trace_isSeenThroughTraceAssertAndItsTimerThroughHasTimer() {
    metrics.trace("checkout.submit").tag("channel", "web").attribute("cart.items", 3).run(() -> {});

    handler
        .named("checkout.submit")
        .hasLowCardinalityTag("channel", "web")
        .hasLowCardinalityTag("outcome", "success")
        .hasHighCardinalityAttribute("cart.items", "3");
    assertThat(registry).hasTimer("checkout.submit").withTag("channel", "web").withCount(1);
  }

  @Test
  void hasError_passesForTheThrownTypeAndItsSubtypes() {
    assertThatThrownBy(() ->
            metrics
                .trace("checkout.submit")
                .run(() -> {
                  throw new IllegalStateException("boom");
                }))
        .isInstanceOf(IllegalStateException.class);

    handler
        .named("checkout.submit")
        .hasError(RuntimeException.class)
        .hasError(IllegalStateException.class);
  }

  @Test
  void contexts_listsEveryFinishedTrace() {
    metrics.trace("a").run(() -> {});
    metrics.trace("b").run(() -> {});

    assertThat(handler.contexts()).extracting(c -> c.getName()).containsExactly("a", "b");
  }

  @Test
  void named_unknownTrace_listsTheRecordedNames() {
    metrics.trace("checkout.submit").run(() -> {});

    assertThatThrownBy(() -> handler.named("checkout.sumbit"))
        .hasMessageContaining("Expected a finished trace named \"checkout.sumbit\"")
        .hasMessageContaining("checkout.submit");
  }

  @Test
  void named_nothingRecorded_saysSo() {
    assertThatThrownBy(() -> handler.named("x")).hasMessageContaining("no finished traces");
  }

  @Test
  void hasLowCardinalityTag_wrongValue_showsActualTags() {
    metrics.trace("checkout.submit").tag("channel", "web").run(() -> {});

    assertThatThrownBy(
            () -> handler.named("checkout.submit").hasLowCardinalityTag("channel", "app"))
        .hasMessageContaining("tag channel=app")
        .hasMessageContaining("channel=web")
        .hasMessageContaining("outcome=success");
  }

  @Test
  void hasHighCardinalityAttribute_missing_showsActualAttributes() {
    metrics.trace("checkout.submit").attribute("cart.items", 3).run(() -> {});

    assertThatThrownBy(
            () -> handler.named("checkout.submit").hasHighCardinalityAttribute("cart.size", "3"))
        .hasMessageContaining("attribute cart.size=3")
        .hasMessageContaining("cart.items=3");
  }

  @Test
  void hasError_whenNoError_saysSo() {
    metrics.trace("checkout.submit").run(() -> {});

    assertThatThrownBy(() -> handler.named("checkout.submit").hasError(IllegalStateException.class))
        .hasMessageContaining("to have failed with IllegalStateException")
        .hasMessageContaining("had no error");
  }

  @Test
  void hasError_wrongType_showsTheActualError() {
    assertThatThrownBy(() ->
            metrics
                .trace("checkout.submit")
                .run(() -> {
                  throw new IllegalStateException("boom");
                }))
        .isInstanceOf(IllegalStateException.class);

    assertThatThrownBy(
            () -> handler.named("checkout.submit").hasError(IllegalArgumentException.class))
        .hasMessageContaining("IllegalArgumentException")
        .hasMessageContaining("but it failed with java.lang.IllegalStateException: boom");
  }
}
