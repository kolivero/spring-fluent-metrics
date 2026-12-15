package io.github.kolivero.fluentmetrics.sample;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "management.endpoints.web.exposure.include=metrics")
@AutoConfigureMockMvc
class ActuatorIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private OrderService orders;

  @Test
  void metricsEndpoint_showsTheMeterWithItsTags() throws Exception {
    orders.place(new Order("eu", 3));

    mvc.perform(get("/actuator/metrics/orders.placed"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("orders.placed"))
        .andExpect(jsonPath("$.measurements[0].value").value(1.0))
        .andExpect(jsonPath("$.availableTags[?(@.tag=='region')].values[0]").value("eu"))
        .andExpect(
            jsonPath("$.availableTags[?(@.tag=='service')].values[0]").value("order-service"));
  }
}
