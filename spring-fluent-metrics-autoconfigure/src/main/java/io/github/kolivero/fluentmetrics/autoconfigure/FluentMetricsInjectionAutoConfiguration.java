package io.github.kolivero.fluentmetrics.autoconfigure;

import io.github.kolivero.fluentmetrics.FluentCounter;
import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.github.kolivero.fluentmetrics.FluentSummary;
import io.github.kolivero.fluentmetrics.FluentTimer;
import io.github.kolivero.fluentmetrics.Metric;
import java.lang.reflect.Constructor;
import java.lang.reflect.Member;
import java.util.function.BiFunction;
import org.springframework.beans.factory.InjectionPoint;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Fallback;
import org.springframework.context.annotation.Scope;

/**
 * Lets {@code @Metric("orders.placed") FluentCounter} be injected by name.
 *
 * <p>This is a separate auto-configuration, ordered after {@link FluentMetricsAutoConfiguration},
 * because {@code @ConditionalOnBean(FluentMetrics.class)} only sees that bean once the other class
 * has registered it. Spring itself rejects a plain {@code getBean(FluentCounter.class)} lookup,
 * because these beans need an injection point. The beans are prototypes, so each injection point
 * gets an instrument built from its own annotation, and {@code @Fallback}, so a bean you define
 * yourself wins.
 */
@AutoConfiguration(after = FluentMetricsAutoConfiguration.class)
@ConditionalOnBean(FluentMetrics.class)
public class FluentMetricsInjectionAutoConfiguration {

  @Bean
  @Scope("prototype")
  @Fallback
  FluentCounter metricCounter(InjectionPoint point, FluentMetrics metrics) {
    return create(FluentCounter.class, point, metrics::counter);
  }

  @Bean
  @Scope("prototype")
  @Fallback
  FluentTimer metricTimer(InjectionPoint point, FluentMetrics metrics) {
    return create(FluentTimer.class, point, metrics::timer);
  }

  @Bean
  @Scope("prototype")
  @Fallback
  FluentSummary metricSummary(InjectionPoint point, FluentMetrics metrics) {
    return create(FluentSummary.class, point, metrics::summary);
  }

  private static <T> T create(
      Class<T> type, InjectionPoint point, BiFunction<String, String[], T> factory) {
    Metric metric = point.getAnnotation(Metric.class);
    if (metric == null) {
      throw new IllegalStateException(
          "Inject "
              + type.getSimpleName()
              + " with @Metric(\"meter.name\") on "
              + describe(point)
              + ", or define your own "
              + type.getSimpleName()
              + " bean.");
    }
    try {
      return factory.apply(metric.value(), metric.tags());
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException(
          "Invalid @Metric on " + describe(point) + ": " + e.getMessage(), e);
    }
  }

  private static String describe(InjectionPoint point) {
    Member member = point.getMember();
    String owner = member.getDeclaringClass().getName();
    return member instanceof Constructor
        ? owner + " (constructor)"
        : owner + "." + member.getName();
  }
}
