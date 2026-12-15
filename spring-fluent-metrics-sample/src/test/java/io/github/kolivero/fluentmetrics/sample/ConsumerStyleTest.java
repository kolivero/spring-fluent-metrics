package io.github.kolivero.fluentmetrics.sample;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

/**
 * A usage example: this is what a team consuming spring-fluent-metrics would write. Start the
 * application, call your own service, and assert on the registry with {@code MetricsAssert}.
 *
 * <p>The test dependency is {@code io.github.kolivero:spring-fluent-metrics-test}.
 */
// Tests with the same configuration share one application context, and so one registry. A fresh
// context keeps these counts from depending on which test ran first.
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class ConsumerStyleTest {

  @Autowired private OrderService orders; // your own code
  @Autowired private MeterRegistry registry; // provided by Spring Boot

  @Test
  void placingAnOrder_recordsWhatTheServiceDocuments() {
    orders.place(new Order("us", 2));

    assertThat(registry).hasCounter("orders.placed").withTag("region", "us").withCount(1);
    assertThat(registry).hasTimer("payment.latency").withTag("provider", "stripe").withCount(1);
    assertThat(registry).hasSummary("payload.bytes").withCount(1).withTotalAmount(256);
    assertThat(registry).hasTimer("checkout.submit").withTag("outcome", "success").withCount(1);
    assertThat(registry).doesNotHaveMeter("orders.cancelled");
  }
}
