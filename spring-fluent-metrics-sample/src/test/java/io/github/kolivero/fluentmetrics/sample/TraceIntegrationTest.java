package io.github.kolivero.fluentmetrics.sample;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;

import io.github.kolivero.fluentmetrics.test.RecordingObservationHandler;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.autoconfigure.observation.ObservationRegistryCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** A trace through the application's own ObservationRegistry, seen by a handler we add. */
@SpringBootTest
@Import(TraceIntegrationTest.RecordingConfiguration.class)
class TraceIntegrationTest {

  @Autowired private OrderService orders;
  @Autowired private MeterRegistry registry;
  @Autowired private RecordingObservationHandler handler;

  @Test
  void place_producesOneContextAndExactlyOneTimerCount() {
    orders.place(new Order("eu", 3));

    handler
        .named("checkout.submit")
        .hasLowCardinalityTag("outcome", "success")
        .hasHighCardinalityAttribute("cart.items", "3");
    assertThat(registry).hasTimer("checkout.submit").withCount(1);
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class RecordingConfiguration {
    @Bean
    RecordingObservationHandler recordingHandler() {
      return new RecordingObservationHandler();
    }

    @Bean
    ObservationRegistryCustomizer<ObservationRegistry> registerRecordingHandler(
        RecordingObservationHandler handler) {
      return registry -> registry.observationConfig().observationHandler(handler);
    }
  }
}
