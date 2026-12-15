package io.github.kolivero.fluentmetrics.autoconfigure;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.util.TestPropertyValues;

class FluentMetricsCommonTagsAndLimitTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(FluentMetricsAutoConfiguration.class))
          .withBean(MeterRegistry.class, SimpleMeterRegistry::new);

  @Test
  void commonTags_appearOnFluentCounterAndOnMeterCreatedDirectlyOnRegistry() {
    runner
        .withPropertyValues("spring.fluent-metrics.common-tags.service=order-service")
        .run(context -> {
          MeterRegistry registry = context.getBean(MeterRegistry.class);

          context.getBean(FluentMetrics.class).counter("fluent.count").increment();
          registry.counter("raw.count").increment();

          assertThat(registry).hasCounter("fluent.count").withTag("service", "order-service");
          assertThat(registry).hasCounter("raw.count").withTag("service", "order-service");
        });
  }

  @Test
  void commonTags_doNotReachMetersRegisteredBeforeTheBeanExists() {
    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(FluentMetricsAutoConfiguration.class))
        .withBean(
            MeterRegistry.class,
            () -> {
              SimpleMeterRegistry registry = new SimpleMeterRegistry();
              registry.counter("early.count").increment();
              return registry;
            })
        .withPropertyValues("spring.fluent-metrics.common-tags.service=order-service")
        .run(context ->
            assertThat(context.getBean(MeterRegistry.class))
                .hasCounter("early.count")
                .hasNoTag("service"));
  }

  @Test
  void emptyCommonTags_addNothing() {
    runner.run(context -> {
      MeterRegistry registry = context.getBean(MeterRegistry.class);

      registry.counter("raw.count").increment();

      assertThat(registry).hasCounter("raw.count").hasNoTag("service");
    });
  }

  @Test
  void commonTag_loses_toTheMetersOwnTagWithTheSameKey() {
    runner
        .withPropertyValues("spring.fluent-metrics.common-tags.region=default")
        .run(context -> {
          MeterRegistry registry = context.getBean(MeterRegistry.class);

          context.getBean(FluentMetrics.class).counter("orders", "region", "eu").increment();

          // A series has one value per key, so finding region=eu means "default" lost.
          assertThat(registry).hasCounter("orders").withTag("region", "eu");
        });
  }

  @Test
  void cardinalityLimit_dropsSeriesPastTheLimitAndCountsThem() {
    runner
        .withPropertyValues("spring.fluent-metrics.cardinality-limit=2")
        .run(context -> {
          MeterRegistry registry = context.getBean(MeterRegistry.class);
          FluentMetrics metrics = context.getBean(FluentMetrics.class);

          for (String region : new String[] {"eu", "us", "ap"}) {
            metrics.counter("orders", "region", region).increment();
          }

          assertThat(registry.find("orders").counters()).hasSize(2);
          assertThat(registry)
              .hasCounter("fluent.metrics.series.dropped")
              .withTag("meter", "orders")
              .withCount(1);
        });
  }

  @Test
  void relaxedBinding_acceptsKebabCamelAndEnvironmentVariableNames() {
    runner
        .withPropertyValues(
            "spring.fluent-metrics.common-tags.kebab=1", "spring.fluentMetrics.commonTags.camel=2")
        .withInitializer(context ->
            TestPropertyValues.of(
                    "SPRING_FLUENTMETRICS_COMMONTAGS_ENV=3",
                    "SPRING_FLUENTMETRICS_CARDINALITYLIMIT=7")
                .applyTo(context.getEnvironment(), TestPropertyValues.Type.SYSTEM_ENVIRONMENT))
        .run(context -> {
          FluentMetricsProperties properties = context.getBean(FluentMetricsProperties.class);

          assertThat(properties.getCommonTags())
              .containsEntry("kebab", "1")
              .containsEntry("camel", "2")
              .containsEntry("env", "3");
          assertThat(properties.getCardinalityLimit()).isEqualTo(7);
        });
  }
}
