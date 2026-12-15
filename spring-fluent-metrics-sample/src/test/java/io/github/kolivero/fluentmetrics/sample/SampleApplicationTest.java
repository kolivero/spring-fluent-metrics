package io.github.kolivero.fluentmetrics.sample;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class SampleApplicationTest {

  @Autowired private OrderService orders;
  @Autowired private MeterRegistry registry;

  @Test
  void contextStarts_andPlacingAnOrderRecordsOrdersPlacedWithTheCommonTag() {
    orders.place(new Order("eu", 3));

    assertThat(registry)
        .hasCounter("orders.placed")
        .withTag("service", "order-service")
        .withTag("region", "eu")
        .withCount(1);
  }
}
