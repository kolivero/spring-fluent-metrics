package io.github.kolivero.fluentmetrics.test;

import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Assertions on the timer series with one name. See {@link CounterAssert} for how narrowing works.
 */
public final class TimerAssert extends SeriesAssert<TimerAssert, Timer> {

  TimerAssert(String name, List<Timer> series, List<String> constraints) {
    super(TimerAssert.class, "timer", name, series, constraints);
  }

  @Override
  TimerAssert narrowedTo(List<Timer> series, List<String> constraints) {
    return new TimerAssert(name(), series, constraints);
  }

  /** Asserts the one remaining series recorded exactly this many events. */
  public TimerAssert withCount(long expected) {
    long count = single().count();
    if (count != expected) {
      throw failure("to have count " + expected + " but was " + count);
    }
    return this;
  }

  /** Asserts the one remaining series has recorded at least this much time in total. */
  public TimerAssert withTotalTimeAtLeast(Duration minimum) {
    Duration total = nanos(single().totalTime(TimeUnit.NANOSECONDS));
    if (total.compareTo(minimum) < 0) {
      throw failure("to have a total time of at least " + minimum + " but was " + total);
    }
    return this;
  }

  /** Asserts the longest single recording of the one remaining series is at most this long. */
  public TimerAssert withMaxAtMost(Duration maximum) {
    Duration max = nanos(single().max(TimeUnit.NANOSECONDS));
    if (max.compareTo(maximum) > 0) {
      throw failure("to have a max of at most " + maximum + " but was " + max);
    }
    return this;
  }

  private static Duration nanos(double nanoseconds) {
    return Duration.ofNanos(Math.round(nanoseconds));
  }
}
