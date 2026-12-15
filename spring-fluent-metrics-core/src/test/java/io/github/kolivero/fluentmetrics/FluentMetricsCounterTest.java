package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FluentMetricsCounterTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final FluentMetrics metrics = FluentMetrics.create(registry);

  /** Finds the counter whose tags are exactly the given ones (not merely a superset). */
  private Counter counter(String name, String... tagKeyValues) {
    Tags expected = Tags.of(tagKeyValues);
    return registry.find(name).counters().stream()
        .filter(counter -> Tags.of(counter.getId().getTags()).equals(expected))
        .findFirst()
        .orElseThrow(
            () -> new AssertionError("No counter " + name + " with exactly tags " + expected));
  }

  @Test
  void increment_onTheSimplestForm_recordsOne() {
    metrics.counter("orders.placed").increment();

    assertThat(counter("orders.placed").count()).isEqualTo(1.0);
  }

  @Test
  void increment_withAmount_addsTheAmount() {
    metrics.counter("orders.placed").increment(3);

    assertThat(counter("orders.placed").count()).isEqualTo(3.0);
  }

  @Test
  void counter_withKeyValueVarargs_tagsTheMeter() {
    metrics.counter("orders.placed", "region", "eu", "channel", "web").increment();

    assertThat(counter("orders.placed", "region", "eu", "channel", "web").count()).isEqualTo(1.0);
  }

  @Test
  void counter_withFluentTags_tagsTheMeter() {
    metrics.counter("orders.placed").tag("region", "eu").tag("channel", "web").increment();

    assertThat(counter("orders.placed", "region", "eu", "channel", "web").count()).isEqualTo(1.0);
  }

  @Test
  void counter_withTagsMap_tagsTheMeter() {
    metrics.counter("orders.failed").tags(Map.of("reason", "timeout")).increment();

    assertThat(counter("orders.failed", "reason", "timeout").count()).isEqualTo(1.0);
  }

  @Test
  void counter_combiningVarargsAndFluentTags_appliesBoth() {
    metrics.counter("orders.placed", "region", "eu").tag("channel", "web").increment();

    assertThat(counter("orders.placed", "region", "eu", "channel", "web").count()).isEqualTo(1.0);
  }

  @Test
  void counter_withDescription_setsItOnTheMeter() {
    metrics.counter("orders.placed").description("Orders accepted").increment();

    assertThat(counter("orders.placed").getId().getDescription()).isEqualTo("Orders accepted");
  }

  @Test
  void counter_withPrefix_prependsItToTheName() {
    var prefixed = FluentMetrics.builder(registry).prefix("sales").build();

    prefixed.counter("orders.placed").increment();

    assertThat(counter("sales.orders.placed").count()).isEqualTo(1.0);
  }

  @Test
  void tag_withTheSameKeyTwice_lastValueWinsAndTheOriginalIsUnchanged() {
    FluentCounter eu = metrics.counter("orders.placed").tag("region", "eu");

    FluentCounter us = eu.tag("region", "us");
    eu.increment();
    us.increment();

    assertThat(counter("orders.placed", "region", "eu").count()).isEqualTo(1.0);
    assertThat(counter("orders.placed", "region", "us").count()).isEqualTo(1.0);
  }

  @Test
  void tag_onTheSameBaseCounter_doesNotShareStateBetweenDerivedInstances() {
    FluentCounter base = metrics.counter("orders.placed");

    base.tag("region", "eu").increment();
    base.tag("region", "us").increment(2);
    base.increment(5);

    assertThat(counter("orders.placed", "region", "eu").count()).isEqualTo(1.0);
    assertThat(counter("orders.placed", "region", "us").count()).isEqualTo(2.0);
    assertThat(counter("orders.placed").count()).isEqualTo(5.0);
  }

  @Test
  void tag_withNullValue_leavesTheTagOffButStillCounts() {
    metrics.counter("orders.placed").tag("region", null).increment();

    assertThat(counter("orders.placed").count()).isEqualTo(1.0);
    assertThat(counter("orders.placed").getId().getTags()).isEmpty();
  }

  @Test
  void counter_withInvalidName_throwsAtTheCallSite() {
    assertThatThrownBy(() -> metrics.counter("bad name"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("'bad name'");
    assertThatThrownBy(() -> metrics.counter(null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void counter_withOddNumberOfTagArguments_throwsAtTheCallSite() {
    assertThatThrownBy(() -> metrics.counter("orders.placed", "region"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("key/value pairs");
  }

  @Test
  void increment_onAHeldCounter_resolvesTheMeterOnlyOnce() {
    var lookups = new AtomicInteger();
    registry
        .config()
        .meterFilter(
            new MeterFilter() {
              @Override
              public Meter.Id map(Meter.Id id) {
                if (id.getName().equals("orders.placed")) {
                  lookups.incrementAndGet();
                }
                return id;
              }
            });
    FluentCounter held = metrics.counter("orders.placed", "region", "eu");

    for (int i = 0; i < 1_000; i++) {
      held.increment();
    }

    assertThat(counter("orders.placed", "region", "eu").count()).isEqualTo(1_000.0);
    assertThat(lookups).hasValue(1);
  }

  @Test
  void counter_throughABuilderWithPrefix_recordsOnTheRegistryEndToEnd() {
    var sales = FluentMetrics.builder(registry).prefix("sales").build();

    sales.counter("orders.placed", "region", "eu").tag("channel", "web").increment(2);

    assertThat(counter("sales.orders.placed", "region", "eu", "channel", "web").count())
        .isEqualTo(2.0);
  }
}
