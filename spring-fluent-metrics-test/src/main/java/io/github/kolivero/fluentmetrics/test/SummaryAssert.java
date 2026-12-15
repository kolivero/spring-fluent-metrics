package io.github.kolivero.fluentmetrics.test;

import io.micrometer.core.instrument.DistributionSummary;
import java.util.List;

/** Assertions on the summary series with one name. See {@link CounterAssert} for narrowing. */
public final class SummaryAssert extends SeriesAssert<SummaryAssert, DistributionSummary> {

  SummaryAssert(String name, List<DistributionSummary> series, List<String> constraints) {
    super(SummaryAssert.class, "summary", name, series, constraints);
  }

  @Override
  SummaryAssert narrowedTo(List<DistributionSummary> series, List<String> constraints) {
    return new SummaryAssert(name(), series, constraints);
  }

  /** Asserts the one remaining series recorded exactly this many values. */
  public SummaryAssert withCount(long expected) {
    long count = single().count();
    if (count != expected) {
      throw failure("to have count " + expected + " but was " + count);
    }
    return this;
  }

  /** Asserts the recorded values add up to exactly this amount. */
  public SummaryAssert withTotalAmount(double expected) {
    double total = single().totalAmount();
    if (total != expected) {
      throw failure("to have total amount " + expected + " but was " + total);
    }
    return this;
  }

  /** Asserts the largest recorded value is exactly this. */
  public SummaryAssert withMax(double expected) {
    double max = single().max();
    if (max != expected) {
      throw failure("to have max " + expected + " but was " + max);
    }
    return this;
  }
}
