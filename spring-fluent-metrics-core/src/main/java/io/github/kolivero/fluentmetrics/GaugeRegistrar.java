package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.Gauge;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

/**
 * Registers gauges. Unlike counters and timers, a gauge is registered once and then read by the
 * registry at scrape time, so there is no per-call work and no instrument object to keep.
 *
 * <p>The function the registry calls later is wrapped so that a failure reads as NaN and is logged
 * once, instead of propagating into the registry's scrape thread.
 */
final class GaugeRegistrar {

  private static final String REGISTER = "gauge.register";
  private static final String READ = "gauge.read";

  private final MetricsContext context;

  GaugeRegistrar(MetricsContext context) {
    this.context = context;
  }

  /** Registers a gauge that holds its target weakly, so it never keeps the target alive. */
  <T> void registerWeak(MeterSpec spec, T target, ToDoubleFunction<T> value) {
    Objects.requireNonNull(target, "target");
    Objects.requireNonNull(value, "value");
    register(Gauge.builder(spec.name(), target, guarded(value)).strongReference(false), spec);
  }

  /** Registers a gauge backed by a supplier, which the registry must hold strongly. */
  void registerStrong(MeterSpec spec, Supplier<? extends Number> value) {
    Objects.requireNonNull(value, "value");
    register(
        Gauge.builder(spec.name(), value, guarded(supplier -> supplier.get().doubleValue()))
            .strongReference(true),
        spec);
  }

  private <T> void register(Gauge.Builder<T> builder, MeterSpec spec) {
    try {
      builder.tags(spec.tags()).register(context.registry());
    } catch (RuntimeException | Error failure) {
      context.safely().handle(REGISTER, failure);
    }
  }

  private <T> ToDoubleFunction<T> guarded(ToDoubleFunction<T> value) {
    return target -> {
      try {
        return value.applyAsDouble(target);
      } catch (RuntimeException | Error failure) {
        context.safely().handle(READ, failure);
        return Double.NaN;
      }
    };
  }
}
