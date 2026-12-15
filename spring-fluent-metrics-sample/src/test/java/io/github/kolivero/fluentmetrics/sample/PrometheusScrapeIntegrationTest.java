package io.github.kolivero.fluentmetrics.sample;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kolivero.fluentmetrics.FluentMetrics;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Scrapes the real Prometheus endpoint. The expected strings are constants so a Micrometer or
 * Prometheus upgrade that renames something shows up as one clear diff.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "management.endpoints.web.exposure.include=health,metrics,prometheus")
// @SpringBootTest turns metrics exporters off by default, so this test switches them back on.
@AutoConfigureObservability
class PrometheusScrapeIntegrationTest {

  private static final String ORDERS_PLACED_EU =
      "orders_placed_total{region=\"eu\",service=\"order-service\"}";
  private static final String ORDERS_PLACED_US =
      "orders_placed_total{region=\"us\",service=\"order-service\"}";
  private static final String PAYMENT_LATENCY_COUNT = "payment_latency_seconds_count{";
  private static final String PAYLOAD_BYTES_COUNT = "payload_bytes_count{";
  private static final String QUEUE_DEPTH = "queue_depth{";
  private static final String CHECKOUT_COUNT = "checkout_submit_seconds_count{";
  private static final String CHECKOUT_SUCCESS = "outcome=\"success\"";
  private static final String COMMON_TAG = "service=\"order-service\"";
  private static final String TAGS_DROPPED =
      "fluent_metrics_tags_dropped_total{reason=\"null_value\",service=\"order-service\"}";

  @Autowired private TestRestTemplate rest;
  @Autowired private FluentMetrics metrics;

  @Test
  void scrape_exposesEveryInstrumentWithTheCommonTag() {
    post(new Order("eu", 2));
    post(new Order("eu", 1));
    post(new Order("us", 4));
    metrics.counter("scrape.probe").tag("reason", null).increment();

    String body = scrape();

    assertThat(body)
        .contains(ORDERS_PLACED_EU + " 2.0")
        .contains(ORDERS_PLACED_US + " 1.0")
        .contains(PAYMENT_LATENCY_COUNT)
        .contains(PAYLOAD_BYTES_COUNT)
        .contains(QUEUE_DEPTH)
        .contains(CHECKOUT_COUNT)
        .contains(CHECKOUT_SUCCESS)
        .contains(COMMON_TAG)
        .contains(TAGS_DROPPED);
  }

  private void post(Order order) {
    ResponseEntity<Receipt> response = rest.postForEntity("/orders", order, Receipt.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
  }

  private String scrape() {
    HttpHeaders headers = new HttpHeaders();
    headers.setAccept(List.of(MediaType.TEXT_PLAIN));
    ResponseEntity<String> response =
        rest.exchange(
            "/actuator/prometheus", HttpMethod.GET, new HttpEntity<>(headers), String.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    return response.getBody();
  }
}
