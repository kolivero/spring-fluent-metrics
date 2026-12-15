package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Exercises several instruments together, the way application code uses them. */
class FluentMetricsTest {

  @Test
  void instruments_createdFromOnePrefixedFluentMetrics_allRecordOnTheSameRegistry() {
    var registry = new SimpleMeterRegistry();
    var metrics = FluentMetrics.builder(registry).prefix("sales").build();

    metrics.counter("orders.placed", "region", "eu").increment();
    metrics.timer("payment.latency", "provider", "stripe").record(Duration.ofMillis(80));
    metrics.summary("payload.bytes", "topic", "orders").record(512);

    assertThat(registry.get("sales.orders.placed").tag("region", "eu").counter().count())
        .isEqualTo(1.0);
    assertThat(
            registry
                .get("sales.payment.latency")
                .tag("provider", "stripe")
                .timer()
                .totalTime(TimeUnit.MILLISECONDS))
        .isEqualTo(80.0);
    assertThat(registry.get("sales.payload.bytes").tag("topic", "orders").summary().totalAmount())
        .isEqualTo(512.0);
  }
}
