package io.github.kolivero.fluentmetrics.test;

import io.micrometer.core.instrument.Gauge;
import java.util.List;
import org.assertj.core.data.Offset;

/** Assertions on the gauge series with one name. See {@link CounterAssert} for narrowing. */
public final class GaugeAssert extends SeriesAssert<GaugeAssert, Gauge> {

  GaugeAssert(String name, List<Gauge> series, List<String> constraints) {
    super(GaugeAssert.class, "gauge", name, series, constraints);
  }

  @Override
  GaugeAssert narrowedTo(List<Gauge> series, List<String> constraints) {
    return new GaugeAssert(name(), series, constraints);
  }

  /** Asserts the gauge reads exactly this value right now. */
  public GaugeAssert withValue(double expected) {
    double value = single().value();
    if (value != expected) {
      throw failure("to have value " + expected + " but was " + value);
    }
    return this;
  }

  /** Asserts the gauge reads this value, give or take the offset. */
  public GaugeAssert withValueCloseTo(double expected, Offset<Double> offset) {
    double value = single().value();
    if (Math.abs(value - expected) > offset.value) {
      throw failure(
          "to have a value close to "
              + expected
              + " (within "
              + offset.value
              + ") but was "
              + value);
    }
    return this;
  }
}
