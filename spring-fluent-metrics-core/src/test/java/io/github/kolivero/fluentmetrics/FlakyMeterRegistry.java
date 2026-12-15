package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.DistributionStatisticConfig;
import io.micrometer.core.instrument.distribution.pause.PauseDetector;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.function.ToDoubleFunction;

/** A registry that fails to create any meter until told to recover, to test error isolation. */
class FlakyMeterRegistry extends SimpleMeterRegistry {

  private volatile boolean failing = true;

  void recover() {
    failing = false;
  }

  private void failIfBroken() {
    if (failing) {
      throw new IllegalStateException("registry is down");
    }
  }

  @Override
  protected Counter newCounter(Meter.Id id) {
    failIfBroken();
    return super.newCounter(id);
  }

  @Override
  protected Timer newTimer(
      Meter.Id id,
      DistributionStatisticConfig distributionStatisticConfig,
      PauseDetector pauseDetector) {
    failIfBroken();
    return super.newTimer(id, distributionStatisticConfig, pauseDetector);
  }

  @Override
  protected DistributionSummary newDistributionSummary(
      Meter.Id id, DistributionStatisticConfig distributionStatisticConfig, double scale) {
    failIfBroken();
    return super.newDistributionSummary(id, distributionStatisticConfig, scale);
  }

  @Override
  protected <T> Gauge newGauge(Meter.Id id, T obj, ToDoubleFunction<T> valueFunction) {
    failIfBroken();
    return super.newGauge(id, obj, valueFunction);
  }
}
