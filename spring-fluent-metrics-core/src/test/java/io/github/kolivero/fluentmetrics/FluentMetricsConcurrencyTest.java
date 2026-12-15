package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;
import org.junit.jupiter.api.Test;

/** Many threads sharing one {@link FluentMetrics} must neither lose updates nor mix up state. */
class FluentMetricsConcurrencyTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final FluentMetrics metrics = FluentMetrics.create(registry);

  /** Starts all tasks at the same moment and fails the test if any throws or hangs. */
  private static void runConcurrently(int threads, IntConsumer task) throws Exception {
    ExecutorService executor = Executors.newFixedThreadPool(threads);
    var start = new CountDownLatch(1);
    try {
      List<Future<?>> futures = new ArrayList<>();
      for (int t = 0; t < threads; t++) {
        int threadIndex = t;
        futures.add(
            executor.submit(() -> {
              start.await();
              task.accept(threadIndex);
              return null;
            }));
      }
      start.countDown();
      for (Future<?> future : futures) {
        future.get(30, TimeUnit.SECONDS);
      }
    } finally {
      executor.shutdownNow();
    }
  }

  @Test
  void increment_onOneHeldCounterFromManyThreads_producesTheExactTotal() throws Exception {
    FluentCounter held = metrics.counter("orders.placed");

    runConcurrently(
        32,
        thread -> {
          for (int i = 0; i < 10_000; i++) {
            held.increment();
          }
        });

    assertThat(registry.get("orders.placed").counter().count()).isEqualTo(320_000.0);
  }

  @Test
  void increment_onACounterCreatedFreshOnEveryCall_producesTheExactTotal() throws Exception {
    runConcurrently(
        16,
        thread -> {
          for (int i = 0; i < 2_000; i++) {
            metrics.counter("orders.placed", "region", "eu").increment();
          }
        });

    assertThat(registry.get("orders.placed").counter().count()).isEqualTo(32_000.0);
  }

  @Test
  void tag_withDifferentChainsOnOneSharedFluentMetrics_neverLeaksBetweenThreads() throws Exception {
    runConcurrently(
        32,
        thread -> {
          FluentCounter mine = metrics.counter("orders.placed").tag("thread", "t" + thread);
          for (int i = 0; i < 1_000; i++) {
            mine.increment();
          }
        });

    List<Counter> series = new ArrayList<>(registry.find("orders.placed").counters());
    assertThat(series).hasSize(32);
    assertThat(series).allSatisfy(counter -> assertThat(counter.count()).isEqualTo(1_000.0));
    assertThat(series).allSatisfy(counter -> assertThat(counter.getId().getTags()).hasSize(1));
  }

  @Test
  void time_onOneHeldTimerFromManyThreads_countsEveryCall() throws Exception {
    FluentTimer held = metrics.timer("report.build");

    runConcurrently(
        16,
        thread -> {
          for (int i = 0; i < 1_000; i++) {
            held.time(() -> {});
            held.record(Duration.ofMillis(1));
          }
        });

    assertThat(registry.get("report.build").timer().count()).isEqualTo(32_000);
  }

  @Test
  void summary_onOneHeldSummaryFromManyThreads_countsEveryValue() throws Exception {
    FluentSummary held = metrics.summary("payload.bytes");

    runConcurrently(
        16,
        thread -> {
          for (int i = 0; i < 1_000; i++) {
            held.record(2);
          }
        });

    assertThat(registry.get("payload.bytes").summary().count()).isEqualTo(16_000);
    assertThat(registry.get("payload.bytes").summary().totalAmount()).isEqualTo(32_000.0);
  }

  @Test
  void gauge_registeredForTheSameIdFromManyThreads_yieldsOneGaugeAndNoErrors() throws Exception {
    List<String> shared = new ArrayList<>();

    runConcurrently(32, thread -> metrics.gauge("queue.depth", shared, List::size, "queue", "q"));

    assertThat(registry.find("queue.depth").gauges()).hasSize(1);
  }

  @Test
  void noop_usedFromManyThreads_neverFails() throws Exception {
    FluentMetrics noop = FluentMetrics.noop();

    runConcurrently(
        16,
        thread -> {
          for (int i = 0; i < 1_000; i++) {
            noop.counter("orders.placed", "region", "eu").increment();
            noop.timer("report.build").time(() -> {});
            noop.summary("payload.bytes").record(1);
          }
        });
  }
}
