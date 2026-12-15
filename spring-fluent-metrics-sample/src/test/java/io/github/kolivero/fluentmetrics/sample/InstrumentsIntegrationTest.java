package io.github.kolivero.fluentmetrics.sample;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;

import io.github.kolivero.fluentmetrics.FluentCounter;
import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.github.kolivero.fluentmetrics.Metric;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Every instrument type through the real starter, with the common tag from application.yml. */
@SpringBootTest
class InstrumentsIntegrationTest {

  @Autowired private FluentMetrics metrics;
  @Autowired private MeterRegistry registry;

  @Autowired
  @Metric("it.injected")
  private FluentCounter injected;

  @Test
  void counter_recordsNameTypeValueAndCommonTag() {
    metrics.counter("it.counter", "region", "eu").increment(2);

    assertThat(registry)
        .hasCounter("it.counter")
        .withTag("region", "eu")
        .withTag("service", "order-service")
        .withCount(2);
  }

  @Test
  void timer_recordsCountTotalAndCommonTag() {
    metrics.timer("it.timer").record(Duration.ofMillis(50));

    assertThat(registry)
        .hasTimer("it.timer")
        .withTag("service", "order-service")
        .withCount(1)
        .withTotalTimeAtLeast(Duration.ofMillis(50));
  }

  @Test
  void summary_recordsCountTotalAndCommonTag() {
    metrics.summary("it.summary").record(300);

    assertThat(registry)
        .hasSummary("it.summary")
        .withTag("service", "order-service")
        .withCount(1)
        .withTotalAmount(300);
  }

  @Test
  void gauge_followsTheTargetAndHasTheCommonTag() {
    List<String> queue = new ArrayList<>();
    metrics.gauge("it.gauge", queue, List::size, "queue", "payments");

    queue.add("a");
    queue.add("b");

    assertThat(registry)
        .hasGauge("it.gauge")
        .withTag("queue", "payments")
        .withTag("service", "order-service")
        .withValue(2);
  }

  @Test
  void injectedMetricCounter_recordsLikeTheInlineStyle() {
    injected.increment();

    assertThat(registry).hasCounter("it.injected").withTag("service", "order-service").withCount(1);
  }
}
