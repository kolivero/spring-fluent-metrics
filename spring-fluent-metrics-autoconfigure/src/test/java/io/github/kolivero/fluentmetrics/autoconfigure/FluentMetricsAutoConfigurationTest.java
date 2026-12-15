package io.github.kolivero.fluentmetrics.autoconfigure;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class FluentMetricsAutoConfigurationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(FluentMetricsAutoConfiguration.class));

  @Test
  void withMeterRegistry_createsFluentMetricsThatRecordsIntoIt() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .run(context -> {
          assertThat(context).hasSingleBean(FluentMetrics.class);

          context.getBean(FluentMetrics.class).counter("orders.placed").increment();

          assertThat(context.getBean(MeterRegistry.class)).hasCounter("orders.placed").withCount(1);
        });
  }

  @Test
  void withoutMeterRegistry_createsNoBeanAndContextStarts() {
    runner.run(context -> {
      assertThat(context).hasNotFailed();
      assertThat(context).doesNotHaveBean(FluentMetrics.class);
    });
  }

  @Test
  void userDefinedFluentMetrics_wins() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .withUserConfiguration(UserFluentMetrics.class)
        .run(context -> {
          assertThat(context).hasSingleBean(FluentMetrics.class);
          assertThat(context.getBean(FluentMetrics.class))
              .isSameAs(UserFluentMetrics.USER_INSTANCE);
        });
  }

  @Test
  void prefixProperty_isAppliedToRecordedNames() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .withPropertyValues("spring.fluent-metrics.prefix=sales")
        .run(context -> {
          context.getBean(FluentMetrics.class).counter("orders.placed").increment();

          assertThat(context.getBean(MeterRegistry.class)).hasCounter("sales.orders.placed");
        });
  }

  @Test
  void invalidPrefix_failsStartupWithReadableMessage() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .withPropertyValues("spring.fluent-metrics.prefix=bad prefix")
        .run(context ->
            assertThat(context.getStartupFailure())
                .hasRootCauseInstanceOf(IllegalArgumentException.class)
                .rootCause()
                .hasMessageContaining("bad prefix"));
  }

  @Test
  void cardinalityLimitBelowOne_failsStartupWithClearMessage() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .withPropertyValues("spring.fluent-metrics.cardinality-limit=0")
        .run(context ->
            assertThat(context.getStartupFailure())
                .rootCause()
                .hasMessageContaining("cardinality-limit")
                .hasMessageContaining("at least 1"));
  }

  @Test
  void propertiesDefaults_areEnabledWithLimit100() {
    runner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .run(context -> {
          FluentMetricsProperties properties = context.getBean(FluentMetricsProperties.class);

          assertThat(properties.isEnabled()).isTrue();
          assertThat(properties.getPrefix()).isNull();
          assertThat(properties.getCommonTags()).isEmpty();
          assertThat(properties.getCardinalityLimit()).isEqualTo(100);
        });
  }

  @Test
  void importsFile_listsTheAutoConfiguration() throws IOException {
    try (InputStream stream =
        getClass()
            .getClassLoader()
            .getResourceAsStream(
                "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")) {
      assertThat(stream).isNotNull();
      assertThat(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
          .contains(FluentMetricsAutoConfiguration.class.getName());
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class UserFluentMetrics {
    static final FluentMetrics USER_INSTANCE = FluentMetrics.noop();

    @Bean
    FluentMetrics userFluentMetrics() {
      return USER_INSTANCE;
    }
  }
}
