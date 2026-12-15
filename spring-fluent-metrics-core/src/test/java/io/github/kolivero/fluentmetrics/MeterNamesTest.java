package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MeterNamesTest {

  @ParameterizedTest
  @ValueSource(strings = {"orders", "orders.placed", "payment.latency-p99", "a_b-c.D1"})
  void resolve_withValidName_returnsNameUnchanged(String name) {
    assertThat(new MeterNames(null).resolve(name)).isEqualTo(name);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   ", "bad name", "bad/name", "9starts.with.digit", "naïve", "_x", ".x"})
  void resolve_withInvalidName_throwsAndNamesTheOffender(String name) {
    var names = new MeterNames(null);

    assertThatThrownBy(() -> names.resolve(name))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("'" + name + "'");
  }

  @Test
  void resolve_withPrefix_joinsWithASingleDot() {
    assertThat(new MeterNames("sales").resolve("orders.placed")).isEqualTo("sales.orders.placed");
    assertThat(new MeterNames("sales.").resolve("orders.placed")).isEqualTo("sales.orders.placed");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   "})
  void constructor_withNullOrBlankPrefix_meansNoPrefix(String prefix) {
    assertThat(new MeterNames(prefix).resolve("orders")).isEqualTo("orders");
  }

  @Test
  void constructor_withInvalidPrefix_throwsImmediately() {
    assertThatThrownBy(() -> new MeterNames("bad prefix"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("prefix")
        .hasMessageContaining("'bad prefix'");
  }

  @Test
  void resolve_calledTwiceForTheSameName_returnsTheMemoizedInstance() {
    var names = new MeterNames("sales");

    String first = names.resolve("orders");
    String second = names.resolve("orders");

    assertThat(second).isSameAs(first);
  }

  @Test
  void resolve_withMoreDistinctNamesThanTheMemoLimit_stillResolvesAndStaysBounded() {
    var names = new MeterNames("sales");

    for (int i = 0; i < MeterNames.MEMO_LIMIT + 50; i++) {
      assertThat(names.resolve("dynamic" + i)).isEqualTo("sales.dynamic" + i);
    }

    assertThat(names.memoizedCount()).isLessThanOrEqualTo(MeterNames.MEMO_LIMIT);
    assertThat(names.resolve("dynamic" + (MeterNames.MEMO_LIMIT + 10)))
        .isEqualTo("sales.dynamic" + (MeterNames.MEMO_LIMIT + 10));
  }

  @Test
  void resolve_fromManyThreads_alwaysReturnsTheCorrectName() throws Exception {
    var names = new MeterNames("sales");
    int threads = 8;
    ExecutorService executor = Executors.newFixedThreadPool(threads);
    var start = new CountDownLatch(1);
    try {
      List<Future<Boolean>> results = new ArrayList<>();
      for (int t = 0; t < threads; t++) {
        results.add(
            executor.submit(() -> {
              start.await();
              for (int i = 0; i < 2_000; i++) {
                if (!names.resolve("meter" + (i % 50)).equals("sales.meter" + (i % 50))) {
                  return false;
                }
              }
              return true;
            }));
      }
      start.countDown();
      for (Future<Boolean> result : results) {
        assertThat(result.get(10, TimeUnit.SECONDS)).isTrue();
      }
    } finally {
      executor.shutdownNow();
    }
  }
}
