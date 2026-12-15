package io.github.kolivero.fluentmetrics.test;

import io.micrometer.core.instrument.Counter;
import java.util.List;

/**
 * Assertions on the counter series with one name. Each {@code withTag} or {@code hasNoTag} narrows
 * the series, and a count needs exactly one series left, so it is never read from the wrong series
 * by accident.
 */
public final class CounterAssert extends SeriesAssert<CounterAssert, Counter> {

  CounterAssert(String name, List<Counter> series, List<String> constraints) {
    super(CounterAssert.class, "counter", name, series, constraints);
  }

  @Override
  CounterAssert narrowedTo(List<Counter> series, List<String> constraints) {
    return new CounterAssert(name(), series, constraints);
  }

  /** Asserts the one remaining series has exactly this count. */
  public CounterAssert withCount(double expected) {
    double count = single().count();
    if (count != expected) {
      throw failure("to have count " + expected + " but was " + count);
    }
    return this;
  }

  /** Asserts the one remaining series has at least this count. */
  public CounterAssert withCountAtLeast(double minimum) {
    double count = single().count();
    if (count < minimum) {
      throw failure("to have a count of at least " + minimum + " but was " + count);
    }
    return this;
  }
}
