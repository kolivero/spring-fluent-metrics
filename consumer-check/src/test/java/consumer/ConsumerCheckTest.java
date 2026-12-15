package consumer;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Proves the locally installed artifacts work in a project that only knows their coordinates. */
@SpringBootTest(properties = "spring.fluent-metrics.common-tags.service=consumer-check")
class ConsumerCheckTest {

  @Autowired private GreetingService greetings;
  @Autowired private MeterRegistry registry;

  @Test
  void autoConfiguration_injectsFluentMetricsAndMetricInstruments() {
    greetings.greet("en");

    assertThat(registry)
        .hasCounter("greetings.sent")
        .withTag("service", "consumer-check")
        .withCount(1);
    assertThat(registry).hasTimer("greetings.latency").withTag("language", "en").withCount(1);
  }

  @Test
  void jars_containTheConfigurationMetadataAndTheAutoConfigurationImports() throws Exception {
    var loader = getClass().getClassLoader();

    try (var metadata = loader.getResourceAsStream("META-INF/spring-configuration-metadata.json");
        var imports =
            loader.getResourceAsStream(
                "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")) {
      assertThat(metadata).isNotNull();
      assertThat(new String(metadata.readAllBytes()))
          .contains("spring.fluent-metrics.enabled")
          .contains("spring.fluent-metrics.prefix")
          .contains("spring.fluent-metrics.common-tags")
          .contains("spring.fluent-metrics.cardinality-limit");
      assertThat(imports).isNotNull();
      assertThat(new String(imports.readAllBytes())).contains("FluentMetricsAutoConfiguration");
    }
  }
}
