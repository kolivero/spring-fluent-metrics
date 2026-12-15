package io.github.kolivero.fluentmetrics.autoconfigure;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.kolivero.fluentmetrics.FluentCounter;
import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.github.kolivero.fluentmetrics.FluentSummary;
import io.github.kolivero.fluentmetrics.FluentTimer;
import io.github.kolivero.fluentmetrics.Metric;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class MetricInjectionTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  FluentMetricsAutoConfiguration.class,
                  FluentMetricsInjectionAutoConfiguration.class))
          .withBean(MeterRegistry.class, SimpleMeterRegistry::new);

  @Test
  void constructorInjection_givesCounterTimerAndSummaryWithPrefixTagsAndCommonTags() {
    runner
        .withPropertyValues(
            "spring.fluent-metrics.prefix=sales", "spring.fluent-metrics.common-tags.service=shop")
        .withUserConfiguration(ConstructorConsumer.class)
        .run(context -> {
          ConstructorConsumer consumer = context.getBean(ConstructorConsumer.class);

          consumer.placed.increment();
          consumer.latency.record(Duration.ofMillis(5));
          consumer.bytes.record(10);

          MeterRegistry registry = context.getBean(MeterRegistry.class);
          assertThat(registry)
              .hasCounter("sales.orders.placed")
              .withTag("service", "shop")
              .withTag("region", "eu")
              .withCount(1);
          assertThat(registry).hasTimer("sales.payment.latency").withCount(1);
          assertThat(registry)
              .hasSummary("sales.payload.bytes")
              .withTag("topic", "orders")
              .withCount(1);
        });
  }

  @Test
  void fieldInjection_works() {
    runner
        .withUserConfiguration(FieldConsumer.class)
        .run(context -> {
          context.getBean(FieldConsumer.class).placed.increment();

          assertThat(context.getBean(MeterRegistry.class)).hasCounter("orders.placed").withCount(1);
        });
  }

  @Test
  void autowiredSetterInjection_works() {
    runner
        .withUserConfiguration(SetterConsumer.class)
        .run(context -> {
          context.getBean(SetterConsumer.class).placed.increment();

          assertThat(context.getBean(MeterRegistry.class)).hasCounter("orders.placed").withCount(1);
        });
  }

  @Test
  void sameNameInTwoBeans_recordsIntoOneSeries() {
    runner
        .withUserConfiguration(FieldConsumer.class, SetterConsumer.class)
        .run(context -> {
          context.getBean(FieldConsumer.class).placed.increment();
          context.getBean(SetterConsumer.class).placed.increment();

          MeterRegistry registry = context.getBean(MeterRegistry.class);
          // withCount only works with one series left, so this also proves there is just one.
          assertThat(registry).hasCounter("orders.placed").withCount(2);
        });
  }

  @Test
  void missingMetricAnnotation_failsStartupWithHelpfulMessage() {
    runner
        .withUserConfiguration(UnannotatedConsumer.class)
        .run(context ->
            assertThat(context.getStartupFailure())
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Inject FluentCounter with @Metric(\"meter.name\")")
                .hasMessageContaining("UnannotatedConsumer"));
  }

  @Test
  void invalidMetricName_failsStartupNamingTheClass() {
    runner
        .withUserConfiguration(InvalidNameConsumer.class)
        .run(context ->
            assertThat(context.getStartupFailure())
                .hasStackTraceContaining("InvalidNameConsumer")
                .hasStackTraceContaining("bad name"));
  }

  @Test
  void oddTagsArray_failsStartupNamingTheClass() {
    runner
        .withUserConfiguration(OddTagsConsumer.class)
        .run(context ->
            assertThat(context.getStartupFailure())
                .hasStackTraceContaining("OddTagsConsumer")
                .hasStackTraceContaining("IllegalArgumentException"));
  }

  @Test
  void disabledMode_injectsInstrumentsThatRecordNothing() {
    runner
        .withPropertyValues("spring.fluent-metrics.enabled=false")
        .withUserConfiguration(FieldConsumer.class)
        .run(context -> {
          context.getBean(FieldConsumer.class).placed.increment();

          assertThat(context.getBean(MeterRegistry.class)).doesNotHaveMeter("orders.placed");
        });
  }

  @Test
  void userDefinedInstrumentBean_winsOverTheFallback() {
    runner
        .withUserConfiguration(FieldConsumer.class, UserCounter.class)
        .run(context -> {
          assertThat(context.getBean(FieldConsumer.class).placed)
              .isSameAs(UserCounter.USER_COUNTER);
        });
  }

  @Test
  void withoutFluentMetricsBean_noInstrumentBeansAreRegistered() {
    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(FluentMetricsInjectionAutoConfiguration.class))
        .run(context -> assertThat(context).doesNotHaveBean(FluentCounter.class));
  }

  static class ConstructorConsumer {
    final FluentCounter placed;
    final FluentTimer latency;
    final FluentSummary bytes;

    ConstructorConsumer(
        @Metric(
                value = "orders.placed",
                tags = {"region", "eu"})
            FluentCounter placed,
        @Metric("payment.latency") FluentTimer latency,
        @Metric(
                value = "payload.bytes",
                tags = {"topic", "orders"})
            FluentSummary bytes) {
      this.placed = placed;
      this.latency = latency;
      this.bytes = bytes;
    }
  }

  static class FieldConsumer {
    @Autowired
    @Metric("orders.placed")
    FluentCounter placed;
  }

  static class SetterConsumer {
    FluentCounter placed;

    @Autowired
    void setPlaced(@Metric("orders.placed") FluentCounter placed) {
      this.placed = placed;
    }
  }

  static class UnannotatedConsumer {
    UnannotatedConsumer(FluentCounter counter) {}
  }

  static class InvalidNameConsumer {
    InvalidNameConsumer(@Metric("bad name") FluentCounter counter) {}
  }

  static class OddTagsConsumer {
    OddTagsConsumer(
        @Metric(
                value = "orders",
                tags = {"region"})
            FluentCounter counter) {}
  }

  @Configuration(proxyBeanMethods = false)
  static class UserCounter {
    static final FluentCounter USER_COUNTER = FluentMetrics.noop().counter("user.counter");

    @Bean
    FluentCounter userCounter() {
      return USER_COUNTER;
    }
  }
}
