package io.github.kolivero.fluentmetrics.test;

import static io.github.kolivero.fluentmetrics.test.MetricsAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.micrometer.core.instrument.MockClock;
import io.micrometer.core.instrument.simple.SimpleConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MetricsAssertTimerTest {

  private final MockClock clock = new MockClock();
  private SimpleMeterRegistry registry;
  private FluentMetrics metrics;

  @BeforeEach
  void setUp() {
    registry = new SimpleMeterRegistry(SimpleConfig.DEFAULT, clock);
    metrics = FluentMetrics.create(registry);
  }

  @Test
  void hasTimer_withTagCountTotalAndMax_passes() {
    metrics.timer("payment.latency", "provider", "stripe").record(Duration.ofMillis(100));
    metrics.timer("payment.latency", "provider", "stripe").record(Duration.ofMillis(300));
    metrics.timer("payment.latency", "provider", "paypal").record(Duration.ofMillis(900));

    assertThat(registry)
        .hasTimer("payment.latency")
        .withTag("provider", "stripe")
        .withCount(2)
        .withTotalTimeAtLeast(Duration.ofMillis(400))
        .withMaxAtMost(Duration.ofMillis(300));
  }

  @Test
  void timeThroughTheClock_isSeenByTheAssertion() {
    metrics.timer("work").time(() -> clock.add(Duration.ofSeconds(2)));

    assertThat(registry).hasTimer("work").withTotalTimeAtLeast(Duration.ofSeconds(2));
  }

  @Test
  void hasTimer_missing_listsExistingMetersAndClosestMatch() {
    metrics.timer("payment.latency").record(Duration.ofMillis(1));

    assertThatThrownBy(() -> assertThat(registry).hasTimer("payment.latensy"))
        .hasMessageContaining("Expected a timer named \"payment.latensy\"")
        .hasMessageContaining("payment.latency (timer)")
        .hasMessageContaining("Closest match: \"payment.latency\"");
  }

  @Test
  void hasTimer_nameIsACounter_saysSo() {
    metrics.counter("orders.placed").increment();

    assertThatThrownBy(() -> assertThat(registry).hasTimer("orders.placed"))
        .hasMessageContaining("is a counter, not a timer");
  }

  @Test
  void withCount_wrong_showsExpectedAndActual() {
    metrics.timer("payment.latency").record(Duration.ofMillis(1));

    assertThatThrownBy(() -> assertThat(registry).hasTimer("payment.latency").withCount(3))
        .hasMessageContaining("to have count 3")
        .hasMessageContaining("but was 1");
  }

  @Test
  void withTotalTimeAtLeast_tooLow_showsBothDurations() {
    metrics.timer("payment.latency").record(Duration.ofMillis(100));

    assertThatThrownBy(() ->
            assertThat(registry)
                .hasTimer("payment.latency")
                .withTotalTimeAtLeast(Duration.ofSeconds(1)))
        .hasMessageContaining("total time of at least PT1S")
        .hasMessageContaining("but was PT0.1S");
  }

  @Test
  void withMaxAtMost_tooHigh_showsBothDurations() {
    metrics.timer("payment.latency").record(Duration.ofSeconds(2));

    assertThatThrownBy(() ->
            assertThat(registry).hasTimer("payment.latency").withMaxAtMost(Duration.ofSeconds(1)))
        .hasMessageContaining("max of at most PT1S")
        .hasMessageContaining("but was PT2S");
  }

  @Test
  void withTag_noSeriesMatches_showsActualTagSets() {
    metrics.timer("payment.latency", "provider", "stripe").record(Duration.ofMillis(1));

    assertThatThrownBy(
            () -> assertThat(registry).hasTimer("payment.latency").withTag("provider", "adyen"))
        .hasMessageContaining("Expected timer \"payment.latency\" with tags {provider=adyen}")
        .hasMessageContaining("{provider=stripe}");
  }
}
