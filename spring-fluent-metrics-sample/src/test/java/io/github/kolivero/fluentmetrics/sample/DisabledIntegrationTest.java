package io.github.kolivero.fluentmetrics.sample;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.fluent-metrics.enabled=false")
class DisabledIntegrationTest {

  @Autowired private OrderService orders;
  @Autowired private MeterRegistry registry;

  @Test
  void disabled_serviceStillWorksAndNothingIsRecorded() {
    Receipt receipt = orders.place(new Order("eu", 3));

    assertThat(receipt.items()).isEqualTo(3);
    assertThat(registry)
        .doesNotHaveMeter("orders.placed")
        .doesNotHaveMeter("payment.latency")
        .doesNotHaveMeter("checkout.submit");
  }
}
