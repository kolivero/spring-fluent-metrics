package io.github.kolivero.fluentmetrics.sample;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.fluent-metrics.cardinality-limit=3")
@AutoConfigureMockMvc
class CardinalityIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private MeterRegistry registry;

  @Test
  void tenRegions_keepOnlyThreeSeriesAndCountSevenDrops() throws Exception {
    for (int region = 1; region <= 10; region++) {
      mvc.perform(
              post("/orders")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"region\":\"region-" + region + "\",\"items\":1}"))
          .andExpect(status().isOk());
    }

    // MetricsAssert reads one series at a time, so counting series stays a plain assertion.
    assertThat(registry.find("orders.placed").counters()).hasSize(3);
    // Each region is posted once, and the 7 that did not fit are each denied once: 10 - 3 = 7.
    // A denial is counted every time a denied series is asked for, so posting the same extra
    // region twice would count 2.
    assertThat(registry)
        .hasCounter("fluent.metrics.series.dropped")
        .withTag("meter", "orders.placed")
        .withCount(7);
  }
}
