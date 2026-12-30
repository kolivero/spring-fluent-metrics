package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionTimeoutException;
import org.junit.jupiter.api.Test;

class FluentMetricsNoopTest {

  private final FluentMetrics noop = FluentMetrics.noop();

  @Test
  void noop_returnsTheSameSharedInstance() {
    assertThat(FluentMetrics.noop()).isSameAs(noop);
  }

  @Test
  void everyInstrumentMethod_isCallableAndNeverThrows() {
    assertThatCode(
            () -> {
              noop.counter("orders.placed", "region", "eu")
                  .tag("channel", "web")
                  .tags(Map.of("tier", "gold"))
                  .description("d")
                  .increment(2);
              noop.counter("orders.placed").increment();
              noop.timer("payment.latency", "provider", "stripe")
                  .tag("a", "b")
                  .tags(Map.of("c", "d"))
                  .description("d")
                  .record(Duration.ofMillis(5));
              noop.summary("payload.bytes", "topic", "orders")
                  .tag("a", "b")
                  .tags(Map.of("c", "d"))
                  .baseUnit("bytes")
                  .description("d")
                  .record(10);
              noop.gauge("queue.depth", new ArrayList<String>(), List::size, "queue", "payments");
              noop.gauge("cache.size", () -> 1, "cache", "products");
            })
        .doesNotThrowAnyException();
  }

  @Test
  void noop_usedWithManyDistinctTags_keepsNoMetersOrNames() {
    for (int i = 0; i < 100; i++) {
      noop.counter("retained.counter", "id", "i" + i).increment();
      noop.timer("retained.timer", "id", "i" + i).record(Duration.ofMillis(1));
      noop.summary("retained.summary", "id", "i" + i).record(1);
      noop.counter("retained.tagless").tag("id", null).increment();
      noop.counter("retained.name" + i).increment();
    }

    assertThat(noop.context().registry().getMeters()).isEmpty();
    assertThat(noop.context().owned().isEmpty()).isTrue();
  }

  @Test
  void time_runsTheWorkOnceAndPassesThroughItsResult() {
    var runs = new AtomicInteger();

    String result =
        noop.timer("inventory.sync")
            .time(() -> {
              runs.incrementAndGet();
              return "synced";
            });
    noop.timer("report.build").time(() -> runs.incrementAndGet());

    assertThat(result).isEqualTo("synced");
    assertThat(runs).hasValue(2);
  }

  @Test
  void time_whenTheWorkThrows_passesTheExceptionThrough() {
    var failure = new IllegalStateException("business failure");

    assertThatThrownBy(() ->
            noop.timer("report.build")
                .time(() -> {
                  throw failure;
                }))
        .isSameAs(failure);
  }

  @Test
  void invalidNamesAndTagArguments_stillThrow() {
    assertThatThrownBy(() -> noop.counter("bad name")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> noop.timer("bad name")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> noop.summary("bad name")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> noop.gauge("bad name", () -> 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> noop.counter("orders.placed", "odd"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void gauge_neverCallsTheSupplier() {
    var calls = new AtomicInteger();

    noop.gauge("cache.size", calls::incrementAndGet);

    assertThat(calls).hasValue(0);
  }

  @Test
  void gauge_withATarget_doesNotKeepTheTargetAlive() {
    WeakReference<List<String>> target = registerGaugeOverATemporaryTarget();

    boolean collected = pollUntilCollected(target);

    assumeTrue(collected, "the JVM did not collect the target in time");
    assertThat(target.get()).isNull();
  }

  @Test
  void gauge_withASupplier_doesNotKeepWhatTheSupplierCapturesAlive() {
    WeakReference<List<String>> captured = registerSupplierGaugeOverATemporaryList();

    boolean collected = pollUntilCollected(captured);

    assumeTrue(collected, "the JVM did not collect the captured object in time");
    assertThat(captured.get()).isNull();
  }

  private WeakReference<List<String>> registerGaugeOverATemporaryTarget() {
    List<String> target = new ArrayList<>(List.of("a"));
    noop.gauge("temporary.queue", target, List::size);
    return new WeakReference<>(target);
  }

  private WeakReference<List<String>> registerSupplierGaugeOverATemporaryList() {
    List<String> captured = new ArrayList<>(List.of("a"));
    noop.gauge("temporary.supplier", captured::size);
    return new WeakReference<>(captured);
  }

  private static boolean pollUntilCollected(WeakReference<?> reference) {
    try {
      Awaitility.await()
          .atMost(Duration.ofSeconds(5))
          .pollInterval(Duration.ofMillis(50))
          .until(() -> {
            System.gc();
            return reference.get() == null;
          });
      return true;
    } catch (ConditionTimeoutException timeout) {
      return false;
    }
  }
}
