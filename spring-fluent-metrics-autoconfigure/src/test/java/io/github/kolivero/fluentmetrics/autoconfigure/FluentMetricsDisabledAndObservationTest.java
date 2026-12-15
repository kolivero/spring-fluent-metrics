package io.github.kolivero.fluentmetrics.autoconfigure;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class FluentMetricsDisabledAndObservationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(FluentMetricsAutoConfiguration.class));

  private final Logger logger =
      (Logger) LoggerFactory.getLogger(FluentMetricsAutoConfiguration.class);
  private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

  @BeforeEach
  void captureLogs() {
    logs.start();
    logger.addAppender(logs);
  }

  @AfterEach
  void releaseLogs() {
    logger.detachAppender(logs);
  }

  @Test
  void disabled_registersNoopAndLeavesRegistryUntouched() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .withPropertyValues(
            "spring.fluent-metrics.enabled=false",
            "spring.fluent-metrics.common-tags.service=x",
            "spring.fluent-metrics.cardinality-limit=1")
        .run(context -> {
          MeterRegistry registry = context.getBean(MeterRegistry.class);
          FluentMetrics metrics = context.getBean(FluentMetrics.class);

          assertThat(metrics).isSameAs(FluentMetrics.noop());
          metrics.counter("orders").increment();
          registry.counter("raw").increment();

          assertThat(registry).doesNotHaveMeter("orders");
          assertThat(registry).hasCounter("raw").hasNoTag("service");
        });
  }

  @Test
  void disabledWithoutMeterRegistry_stillRegistersABean() {
    runner
        .withPropertyValues("spring.fluent-metrics.enabled=false")
        .run(context -> assertThat(context).hasSingleBean(FluentMetrics.class));
  }

  @Test
  void applicationObservationRegistryWithMeterHandler_givesExactlyOneTimerCountPerTrace() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .withUserConfiguration(AppObservations.class)
        .run(context -> {
          context.getBean(FluentMetrics.class).trace("checkout").run(() -> {});

          assertThat(context.getBean(MeterRegistry.class)).hasTimer("checkout").withCount(1);
          assertThat(logs.list).isEmpty();
        });
  }

  @Test
  void withoutObservationRegistryBean_traceStillRecordsATimer() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .run(context -> {
          context.getBean(FluentMetrics.class).trace("checkout").run(() -> {});

          assertThat(context.getBean(MeterRegistry.class)).hasTimer("checkout").withCount(1);
        });
  }

  @Test
  void applicationHandler_seesTheTrace() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .withUserConfiguration(AppObservations.class, RecordingHandlerConfiguration.class)
        .run(context -> {
          context.getBean(FluentMetrics.class).trace("checkout").run(() -> {});

          assertThat(context.getBean(RecordingHandler.class).stopped).containsExactly("checkout");
        });
  }

  @Test
  void applicationObservationRegistryWithoutMeterHandler_logsOneInfoLine() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .withBean(ObservationRegistry.class, ObservationRegistry::create)
        .run(context -> {
          assertThat(logs.list).hasSize(1);
          assertThat(logs.list.get(0).getLevel()).isEqualTo(Level.INFO);
          assertThat(logs.list.get(0).getFormattedMessage())
              .contains("DefaultMeterObservationHandler");
        });
  }

  @Test
  void userDefinedFluentMetrics_overridesEnabledAndDisabledVariants() {
    FluentMetrics custom = FluentMetrics.create(new SimpleMeterRegistry());
    for (String enabled : new String[] {"true", "false"}) {
      runner
          .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
          .withBean(FluentMetrics.class, () -> custom)
          .withPropertyValues("spring.fluent-metrics.enabled=" + enabled)
          .run(context -> assertThat(context.getBean(FluentMetrics.class)).isSameAs(custom));
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class AppObservations {
    @Bean
    ObservationRegistry observationRegistry(MeterRegistry meterRegistry) {
      ObservationRegistry registry = ObservationRegistry.create();
      registry
          .observationConfig()
          .observationHandler(new DefaultMeterObservationHandler(meterRegistry));
      return registry;
    }

    @Bean
    DefaultMeterObservationHandler meterObservationHandler(MeterRegistry meterRegistry) {
      return new DefaultMeterObservationHandler(meterRegistry);
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class RecordingHandlerConfiguration {
    @Bean
    RecordingHandler recordingHandler(ObservationRegistry registry) {
      RecordingHandler handler = new RecordingHandler();
      registry.observationConfig().observationHandler(handler);
      return handler;
    }
  }

  static class RecordingHandler implements ObservationHandler<Observation.Context> {
    final List<String> stopped = new ArrayList<>();

    @Override
    public boolean supportsContext(Observation.Context context) {
      return true;
    }

    @Override
    public void onStop(Observation.Context context) {
      stopped.add(context.getName());
    }
  }
}
