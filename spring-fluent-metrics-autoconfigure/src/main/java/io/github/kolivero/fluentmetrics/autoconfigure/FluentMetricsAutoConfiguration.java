package io.github.kolivero.fluentmetrics.autoconfigure;

import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Registers a {@link FluentMetrics} bean on top of the application's {@link MeterRegistry}.
 *
 * <p>Ordered by class name, not class reference, so Spring Boot Actuator stays an optional
 * dependency. Define your own {@code FluentMetrics} bean to replace this one.
 */
@AutoConfiguration(
    afterName = {
      "org.springframework.boot.actuate.autoconfigure.metrics.MetricsAutoConfiguration",
      "org.springframework.boot.actuate.autoconfigure.metrics.CompositeMeterRegistryAutoConfiguration",
      "org.springframework.boot.actuate.autoconfigure.observation.ObservationAutoConfiguration"
    })
@ConditionalOnClass(MeterRegistry.class)
@EnableConfigurationProperties(FluentMetricsProperties.class)
public class FluentMetricsAutoConfiguration {

  private static final Logger log = LoggerFactory.getLogger(FluentMetricsAutoConfiguration.class);

  /**
   * The disabled variant: a no-op, so injection points never get null. It needs no {@code
   * MeterRegistry} and leaves the registry untouched (no common tags, no cardinality filter).
   */
  @Bean
  @ConditionalOnProperty(prefix = "spring.fluent-metrics", name = "enabled", havingValue = "false")
  @ConditionalOnMissingBean
  FluentMetrics noopFluentMetrics() {
    return FluentMetrics.noop();
  }

  @Bean
  @ConditionalOnProperty(
      prefix = "spring.fluent-metrics",
      name = "enabled",
      havingValue = "true",
      matchIfMissing = true)
  @ConditionalOnBean(MeterRegistry.class)
  @ConditionalOnMissingBean
  FluentMetrics fluentMetrics(
      MeterRegistry registry,
      FluentMetricsProperties properties,
      ObjectProvider<ObservationRegistry> observationRegistry,
      ObjectProvider<ObservationHandler<?>> observationHandlers) {
    applyCommonTags(registry, properties);
    FluentMetrics.Builder builder =
        FluentMetrics.builder(registry)
            .prefix(properties.getPrefix())
            .cardinalityLimit(properties.getCardinalityLimit());
    ObservationRegistry applicationRegistry = observationRegistry.getIfAvailable();
    if (applicationRegistry != null) {
      // The application owns this registry and its handlers, so we never add one to it.
      builder.observationRegistry(applicationRegistry);
      warnIfNoMeterHandler(observationHandlers);
    }
    return builder.build();
  }

  /**
   * Micrometer does not let us list the handlers on a registry, so we look for a meter handler
   * among the handler beans, which is where Spring Boot gets the ones it registers. This is a hint
   * only: a handler added to the registry by hand is not a bean, so the line can be a false alarm.
   */
  private static void warnIfNoMeterHandler(ObjectProvider<ObservationHandler<?>> handlers) {
    boolean found =
        handlers.stream()
            .anyMatch(
                handler -> handler.getClass().getSimpleName().contains("MeterObservationHandler"));
    if (!found) {
      log.info(
          "No DefaultMeterObservationHandler bean was found for the application's"
              + " ObservationRegistry. If trace() calls record no timer, register one on it;"
              + " FluentMetrics does not add handlers to a registry it does not own.");
    }
  }

  /**
   * Adds the common tags as a registry-wide filter, so they cover meters created directly on the
   * registry too. This runs once when the bean is created instead of through a Spring Boot Actuator
   * {@code MeterRegistryCustomizer}, which keeps actuator optional. The limitation: a meter
   * registered before this bean exists does not get the tags (Micrometer applies filters at
   * registration).
   */
  private static void applyCommonTags(MeterRegistry registry, FluentMetricsProperties properties) {
    if (properties.getCommonTags().isEmpty()) {
      return;
    }
    Tags tags = Tags.empty();
    for (Map.Entry<String, String> entry : properties.getCommonTags().entrySet()) {
      tags = tags.and(entry.getKey(), entry.getValue());
    }
    registry.config().commonTags(tags);
  }
}
