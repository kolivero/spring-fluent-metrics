package io.github.kolivero.fluentmetrics.test;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MetricsAssertCounterTest {

  private SimpleMeterRegistry registry;
  private FluentMetrics metrics;

  @BeforeEach
  void setUp() {
    registry = new SimpleMeterRegistry();
    metrics = FluentMetrics.create(registry);
  }

  // --- passing cases ---

  @Test
  void hasCounter_withTagAndCount_passes() {
    metrics.counter("orders.placed", "region", "eu").increment(3);

    assertThat(registry).hasCounter("orders.placed").withTag("region", "eu").withCount(3);
  }

  @Test
  void withCountAtLeast_passesWhenCountIsEqualOrHigher() {
    metrics.counter("orders.placed").increment(3);

    assertThat(registry).hasCounter("orders.placed").withCountAtLeast(3).withCountAtLeast(1);
  }

  @Test
  void hasNoTag_passesWhenTheSeriesLacksTheKey() {
    metrics.counter("orders.placed", "region", "eu").increment();

    assertThat(registry).hasCounter("orders.placed").hasNoTag("channel");
  }

  @Test
  void withTag_narrowsAcrossSeveralSeries() {
    metrics.counter("orders.placed", "region", "eu").increment(2);
    metrics.counter("orders.placed", "region", "us").increment(5);

    assertThat(registry).hasCounter("orders.placed").withTag("region", "us").withCount(5);
    assertThat(registry).hasCounter("orders.placed").withTag("region", "eu").withCount(2);
  }

  @Test
  void doesNotHaveMeter_passesWhenAbsent() {
    metrics.counter("orders.placed").increment();

    assertThat(registry).doesNotHaveMeter("orders.cancelled");
  }

  // --- failing cases: the messages are the product ---

  @Test
  void hasCounter_missingName_listsExistingMetersAndTheClosestMatch() {
    metrics.counter("orders.placed").increment();
    metrics.timer("payment.latency").record(Duration.ofMillis(1));

    assertThatThrownBy(() -> assertThat(registry).hasCounter("orders.plcaed"))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining("Expected a counter named \"orders.plcaed\"")
        .hasMessageContaining("orders.placed (counter)")
        .hasMessageContaining("payment.latency (timer)")
        .hasMessageContaining("Closest match: \"orders.placed\"");
  }

  @Test
  void hasCounter_emptyRegistry_saysThereAreNoMeters() {
    assertThatThrownBy(() -> assertThat(registry).hasCounter("orders.placed"))
        .hasMessageContaining("the registry has no meters");
  }

  @Test
  void hasCounter_nameBelongsToAnotherMeterType_saysSo() {
    metrics.timer("payment.latency").record(Duration.ofMillis(1));

    assertThatThrownBy(() -> assertThat(registry).hasCounter("payment.latency"))
        .hasMessageContaining("is a timer, not a counter");
  }

  @Test
  void withTag_wrongValue_showsExpectedTagsAndTheActualTagSets() {
    metrics.counter("orders.placed", "region", "eu").increment();
    metrics.counter("orders.placed", "region", "us").increment();

    assertThatThrownBy(
            () -> assertThat(registry).hasCounter("orders.placed").withTag("region", "ap"))
        .hasMessageContaining("with tags {region=ap}")
        .hasMessageContaining("{region=eu}")
        .hasMessageContaining("{region=us}");
  }

  @Test
  void withCount_wrongCount_showsExpectedAndActual() {
    metrics.counter("orders.placed", "region", "eu").increment(2);

    assertThatThrownBy(() ->
            assertThat(registry).hasCounter("orders.placed").withTag("region", "eu").withCount(3))
        .hasMessageContaining("count 3.0")
        .hasMessageContaining("but was 2.0");
  }

  @Test
  void withCount_severalSeriesStillMatch_asksToNarrowWithTags() {
    metrics.counter("orders.placed", "region", "eu").increment();
    metrics.counter("orders.placed", "region", "us").increment();

    assertThatThrownBy(() -> assertThat(registry).hasCounter("orders.placed").withCount(1))
        .hasMessageContaining("2 series match")
        .hasMessageContaining("withTag")
        .hasMessageContaining("{region=eu}")
        .hasMessageContaining("{region=us}");
  }

  @Test
  void withCountAtLeast_tooLow_showsExpectedAndActual() {
    metrics.counter("orders.placed").increment(2);

    assertThatThrownBy(() -> assertThat(registry).hasCounter("orders.placed").withCountAtLeast(5))
        .hasMessageContaining("at least 5.0")
        .hasMessageContaining("but was 2.0");
  }

  @Test
  void hasNoTag_whenTheTagIsPresent_fails() {
    metrics.counter("orders.placed", "region", "eu").increment();

    assertThatThrownBy(() -> assertThat(registry).hasCounter("orders.placed").hasNoTag("region"))
        .hasMessageContaining("without the tag \"region\"")
        .hasMessageContaining("{region=eu}");
  }

  @Test
  void doesNotHaveMeter_whenPresent_namesTheMeter() {
    metrics.counter("orders.placed").increment();

    assertThatThrownBy(() -> assertThat(registry).doesNotHaveMeter("orders.placed"))
        .hasMessageContaining("Expected no meter named \"orders.placed\"")
        .hasMessageContaining("counter");
  }
}
