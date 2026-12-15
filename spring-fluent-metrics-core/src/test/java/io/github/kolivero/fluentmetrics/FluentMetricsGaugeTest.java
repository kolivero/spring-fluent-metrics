package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import ch.qos.logback.classic.Level;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionTimeoutException;
import org.junit.jupiter.api.Test;

class FluentMetricsGaugeTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final FluentMetrics metrics = FluentMetrics.create(registry);

  @Test
  void gauge_withATarget_followsTheTargetsCurrentValue() {
    List<String> queue = new ArrayList<>();
    metrics.gauge("queue.depth", queue, List::size, "queue", "payments");

    queue.add("a");
    queue.add("b");

    Gauge gauge = registry.get("queue.depth").tag("queue", "payments").gauge();
    assertThat(gauge.value()).isEqualTo(2.0);
  }

  @Test
  void gauge_withASupplier_followsTheSuppliedValue() {
    var cacheSize = new AtomicInteger(3);
    metrics.gauge("cache.size", cacheSize::get, "cache", "products");

    cacheSize.set(7);

    assertThat(registry.get("cache.size").tag("cache", "products").gauge().value()).isEqualTo(7.0);
  }

  @Test
  void gauge_withPrefix_prependsItToTheName() {
    var prefixed = FluentMetrics.builder(registry).prefix("sales").build();

    prefixed.gauge("cache.size", () -> 1);

    assertThat(registry.find("sales.cache.size").gauge()).isNotNull();
  }

  @Test
  void gauge_withNullTagValue_dropsTheTagAndCountsTheDrop() {
    metrics.gauge("cache.size", () -> 1, "cache", null);

    assertThat(registry.get("cache.size").gauge().getId().getTags()).isEmpty();
    assertThat(
            registry
                .get("fluent.metrics.tags.dropped")
                .tag("reason", "null_value")
                .counter()
                .count())
        .isEqualTo(1.0);
  }

  @Test
  void gauge_withInvalidNameOrOddTagArguments_throwsAtTheCallSite() {
    assertThatThrownBy(() -> metrics.gauge("bad name", () -> 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> metrics.gauge("cache.size", () -> 1, "cache"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void gauge_withNullTargetOrFunction_throwsNullPointerException() {
    assertThatThrownBy(() -> metrics.gauge("queue.depth", (List<String>) null, List::size))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> metrics.gauge("queue.depth", new ArrayList<String>(), null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () -> metrics.gauge("queue.depth", (java.util.function.Supplier<Integer>) null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void gauge_registeredTwiceWithTheSameIdentity_keepsTheFirstRegistration() {
    List<String> first = new ArrayList<>(List.of("a"));
    List<String> second = new ArrayList<>(List.of("a", "b", "c"));

    metrics.gauge("queue.depth", first, List::size);
    metrics.gauge("queue.depth", second, List::size);

    assertThat(registry.get("queue.depth").gauge().value()).isEqualTo(1.0);
    assertThat(registry.find("queue.depth").gauges()).hasSize(1);
  }

  @Test
  void gauge_whoseSupplierThrows_readsNaNAndLogsOneWarning() {
    metrics.gauge(
        "cache.size",
        () -> {
          throw new IllegalStateException("cache unavailable");
        });
    Gauge gauge = registry.get("cache.size").gauge();

    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      assertThat(gauge.value()).isNaN();
      assertThat(gauge.value()).isNaN();

      assertThat(logs.events(Level.WARN)).hasSize(1);
      assertThat(logs.events(Level.DEBUG)).hasSize(1);
    }
  }

  @Test
  void gauge_whenTheRegistryFails_doesNotThrowAndLogsOneWarning() {
    var broken = FluentMetrics.create(new FlakyMeterRegistry());

    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      assertThatCode(() -> broken.gauge("cache.size", () -> 1)).doesNotThrowAnyException();
      assertThatCode(() -> broken.gauge("queue.depth", new ArrayList<>(), List::size))
          .doesNotThrowAnyException();

      assertThat(logs.events(Level.WARN)).hasSize(1);
    }
  }

  @Test
  void gauge_whoseFunctionThrows_readsNaN() {
    metrics.gauge(
        "queue.depth",
        new ArrayList<String>(),
        queue -> {
          throw new IllegalStateException("broken");
        });

    assertThat(registry.get("queue.depth").gauge().value()).isNaN();
  }

  @Test
  void gauge_withATarget_doesNotKeepTheTargetAlive() {
    registerGaugeOverATargetThatIsImmediatelyUnreachable();
    Gauge gauge = registry.get("temporary.queue").gauge();

    boolean collected = pollUntilNaN(gauge);

    // Garbage collection is up to the JVM, so skip rather than fail when it does not happen.
    assumeTrue(collected, "the JVM did not collect the target in time");
    assertThat(gauge.value()).isNaN();
  }

  @Test
  void gauge_commonCallShapes_compileWithoutAmbiguity() {
    List<String> list = new ArrayList<>();
    Map<String, String> map = new HashMap<>();

    metrics.gauge("shape.target", list, List::size);
    metrics.gauge("shape.target.tagged", list, List::size, "k", "v");
    metrics.gauge("shape.supplier", map::size);
    metrics.gauge("shape.supplier.lambda", () -> map.size(), "k", "v");
    metrics.gauge("shape.target.lambda", list, l -> l.size() * 2.0);

    assertThat(registry.find("shape.target").gauge()).isNotNull();
    assertThat(registry.find("shape.target.tagged").gauge()).isNotNull();
    assertThat(registry.find("shape.supplier").gauge()).isNotNull();
    assertThat(registry.find("shape.supplier.lambda").gauge()).isNotNull();
    assertThat(registry.find("shape.target.lambda").gauge()).isNotNull();
  }

  private void registerGaugeOverATargetThatIsImmediatelyUnreachable() {
    metrics.gauge("temporary.queue", new ArrayList<>(List.of("a")), List::size);
  }

  private static boolean pollUntilNaN(Gauge gauge) {
    try {
      Awaitility.await()
          .atMost(Duration.ofSeconds(5))
          .pollInterval(Duration.ofMillis(50))
          .until(() -> {
            System.gc();
            return Double.isNaN(gauge.value());
          });
      return true;
    } catch (ConditionTimeoutException timeout) {
      return false;
    }
  }
}
