package io.github.kolivero.fluentmetrics;

import io.micrometer.common.KeyValues;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

/**
 * The entry point: a fluent API over a Micrometer {@link MeterRegistry}.
 *
 * <pre>{@code
 * FluentMetrics metrics = FluentMetrics.create(registry);
 * metrics.counter("orders.placed").increment();
 * metrics.counter("orders.placed", "region", "eu").increment();
 * }</pre>
 *
 * <p>An instance is thread-safe and holds no mutable state, so it is normally created once and
 * injected where needed. Meter names are validated when an instrument is created: an invalid name
 * throws {@link IllegalArgumentException} at the call site.
 */
public final class FluentMetrics {

  private static final FluentMetrics NOOP =
      new FluentMetrics(
          newContext(discardingRegistry(), null, ObservationRegistry.NOOP, new OwnedMeterNames()),
          true);

  private final MetricsContext context;
  private final GaugeRegistrar gauges;
  private final boolean noop;

  private FluentMetrics(MetricsContext context, boolean noop) {
    this.context = context;
    this.gauges = new GaugeRegistrar(context);
    this.noop = noop;
  }

  // Denied meters do nothing and are not stored, so the shared no-op instance never grows.
  private static MeterRegistry discardingRegistry() {
    var registry = new CompositeMeterRegistry();
    registry.config().meterFilter(MeterFilter.deny());
    return registry;
  }

  private static MetricsContext newContext(
      MeterRegistry registry,
      String prefix,
      ObservationRegistry observations,
      OwnedMeterNames owned) {
    var safely = new Safely(new FailureReporter());
    var tagDrops = new DroppedTagsCounter(registry, safely);
    var names = new MeterNames(prefix);
    return new MetricsContext(registry, names, owned, safely, tagDrops, observations);
  }

  /** Creates an instance that records on the given registry, with default settings. */
  public static FluentMetrics create(MeterRegistry registry) {
    return builder(registry).build();
  }

  /** Starts configuring an instance that records on the given registry. */
  public static Builder builder(MeterRegistry registry) {
    return new Builder(registry);
  }

  /**
   * Returns an instance that records nothing, for tests or for when metrics are turned off. Every
   * method works and nothing throws, so call sites never need a null check.
   *
   * <p>Names are still validated, so a bad name surfaces in tests even without a real registry.
   * Work passed to {@link FluentTimer#time(Runnable)} still runs, and its result is passed through.
   * The returned instance is shared and safe for concurrent use.
   *
   * <p>It is built on a Micrometer registry that denies every meter, so it hands out meters that do
   * nothing and keeps none of them, however many different tags are used. Gauges are not registered
   * at all.
   */
  public static FluentMetrics noop() {
    return NOOP;
  }

  /**
   * Returns a counter.
   *
   * @throws IllegalArgumentException if the name is invalid
   */
  public FluentCounter counter(String name) {
    return new FluentCounter(spec(name, Tags.empty()));
  }

  /**
   * Returns a counter with tags given as alternating keys and values, the same convention as
   * Micrometer: {@code counter("orders.placed", "region", "eu", "channel", "web")}.
   *
   * @throws IllegalArgumentException if the name is invalid or the tag arguments are not pairs
   */
  public FluentCounter counter(String name, String... tagKeyValues) {
    return new FluentCounter(spec(name, tagKeyValues));
  }

  /**
   * Returns a timer.
   *
   * @throws IllegalArgumentException if the name is invalid
   */
  public FluentTimer timer(String name) {
    return new FluentTimer(spec(name, Tags.empty()));
  }

  /**
   * Returns a timer with tags given as alternating keys and values.
   *
   * @throws IllegalArgumentException if the name is invalid or the tag arguments are not pairs
   */
  public FluentTimer timer(String name, String... tagKeyValues) {
    return new FluentTimer(spec(name, tagKeyValues));
  }

  /**
   * Returns a distribution summary, for values that are not durations (sizes, counts per batch).
   *
   * @throws IllegalArgumentException if the name is invalid
   */
  public FluentSummary summary(String name) {
    return new FluentSummary(spec(name, Tags.empty()), null);
  }

  /**
   * Returns a distribution summary with tags given as alternating keys and values.
   *
   * @throws IllegalArgumentException if the name is invalid or the tag arguments are not pairs
   */
  public FluentSummary summary(String name, String... tagKeyValues) {
    return new FluentSummary(spec(name, tagKeyValues), null);
  }

  /**
   * Registers a gauge that reports {@code value} applied to {@code target}, read whenever the
   * registry is scraped. Registration happens immediately; there is nothing more to call.
   *
   * <pre>{@code
   * metrics.gauge("queue.depth", queue, Queue::size, "queue", "payments");
   * }</pre>
   *
   * <p>The gauge holds the target weakly, so it does not keep the target alive: once the target is
   * garbage collected the gauge reads NaN. Registering the same name and tags again keeps the first
   * registration. If {@code value} throws, the gauge reads NaN and the problem is logged once.
   *
   * @param tagKeyValues tags given as alternating keys and values
   * @throws IllegalArgumentException if the name is invalid or the tag arguments are not pairs
   */
  public <T> void gauge(String name, T target, ToDoubleFunction<T> value, String... tagKeyValues) {
    MeterSpec spec = spec(name, tagKeyValues);
    if (!noop) {
      gauges.registerWeak(spec, target, value);
    }
  }

  /**
   * Registers a gauge that reports the number returned by {@code value}, read whenever the registry
   * is scraped.
   *
   * <pre>{@code
   * metrics.gauge("cache.size", cache::size, "cache", "products");
   * }</pre>
   *
   * <p>Unlike the target form, the supplier is held strongly because it is the only way to read the
   * value. Prefer {@link #gauge(String, Object, ToDoubleFunction, String...)} for an object with a
   * limited lifetime, so the gauge does not keep it alive.
   *
   * @param tagKeyValues tags given as alternating keys and values
   * @throws IllegalArgumentException if the name is invalid or the tag arguments are not pairs
   */
  public void gauge(String name, Supplier<? extends Number> value, String... tagKeyValues) {
    MeterSpec spec = spec(name, tagKeyValues);
    if (!noop) {
      gauges.registerStrong(spec, value);
    }
  }

  /**
   * Returns a trace: a span around a unit of work, which also gets a timer named after it.
   *
   * @throws IllegalArgumentException if the name is invalid
   */
  public FluentTrace trace(String name) {
    return new FluentTrace(spec(name, Tags.empty()), KeyValues.empty());
  }

  /**
   * Returns a trace with low-cardinality tags given as alternating keys and values.
   *
   * @throws IllegalArgumentException if the name is invalid or the tag arguments are not pairs
   */
  public FluentTrace trace(String name, String... tagKeyValues) {
    return new FluentTrace(spec(name, tagKeyValues), KeyValues.empty());
  }

  // For tests: what an instance records on is otherwise invisible from outside.
  MetricsContext context() {
    return context;
  }

  private MeterSpec spec(String name, Tags tags) {
    String resolved = context.names().resolve(name);
    // A no-op instance registers nothing, so it must not remember names either.
    if (!noop) {
      context.owned().claim(resolved);
    }
    return new MeterSpec(context, resolved, tags, null);
  }

  private MeterSpec spec(String name, String[] tagKeyValues) {
    Tags tags = TagInput.addPairs(Tags.empty(), tagKeyValues, context.tagDrops());
    return spec(name, tags);
  }

  /** Configures a {@link FluentMetrics}. */
  public static final class Builder {

    private final MeterRegistry registry;
    // Shared by everything this builder creates, because they share one cardinality filter.
    private final OwnedMeterNames owned = new OwnedMeterNames();
    private String prefix;
    private int cardinalityLimit;
    private ObservationRegistry observationRegistry;
    private CardinalityLimitMeterFilter installedFilter;

    private Builder(MeterRegistry registry) {
      this.registry = Objects.requireNonNull(registry, "registry");
    }

    /**
     * Prepends the prefix and a dot to every meter name. Null or blank means no prefix.
     *
     * @throws IllegalArgumentException when {@link #build()} runs, if the prefix is not a valid
     *     name
     */
    public Builder prefix(String prefix) {
      this.prefix = prefix;
      return this;
    }

    /**
     * Limits how many distinct tag combinations each meter name may have, to protect the monitoring
     * system from tags with unbounded values. It applies only to meters created through the
     * instances this builder creates; other meters in the registry are never limited. A meter
     * removed from the registry no longer counts towards the limit. Combinations beyond the limit
     * are dropped (the call does nothing), a warning is logged once per meter name, and {@code
     * fluent.metrics.series.dropped} counts them. By default there is no limit.
     *
     * <p>The limit is enforced by a Micrometer {@code MeterFilter} installed on the registry, and
     * only counts meters created after {@link #build()}.
     *
     * @throws IllegalArgumentException if the limit is less than 1
     */
    public Builder cardinalityLimit(int limit) {
      if (limit < 1) {
        throw new IllegalArgumentException(
            "The cardinality limit must be at least 1 but was " + limit);
      }
      this.cardinalityLimit = limit;
      return this;
    }

    /**
     * Sets the registry that traces are observed on, normally the application's own, so traces
     * reach its handlers (such as a tracing bridge). When one is given, the caller owns its
     * handlers and nothing is registered on it, so make sure it has a {@code
     * DefaultMeterObservationHandler} if traces should also record a timer.
     *
     * <p>When none is given, a private registry with a {@code DefaultMeterObservationHandler} is
     * used, so each trace still records a timer.
     */
    public Builder observationRegistry(ObservationRegistry observationRegistry) {
      this.observationRegistry = Objects.requireNonNull(observationRegistry, "observationRegistry");
      return this;
    }

    /**
     * Creates the configured instance. If a cardinality limit was set, its filter is installed on
     * the registry (once, even if this method is called again).
     *
     * @throws IllegalArgumentException if the prefix is not a valid name
     */
    public FluentMetrics build() {
      MetricsContext context = newContext(registry, prefix, observations(), owned);
      installCardinalityFilter(context.safely());
      return new FluentMetrics(context, false);
    }

    private ObservationRegistry observations() {
      if (observationRegistry != null) {
        return observationRegistry;
      }
      ObservationRegistry created = ObservationRegistry.create();
      created.observationConfig().observationHandler(new DefaultMeterObservationHandler(registry));
      return created;
    }

    // Installed once per builder, so building twice does not stack two filters on the registry.
    private void installCardinalityFilter(Safely safely) {
      if (cardinalityLimit > 0 && installedFilter == null) {
        installedFilter =
            new CardinalityLimitMeterFilter(cardinalityLimit, registry, safely, owned);
        registry.config().meterFilter(installedFilter);
        registry.config().onMeterRemoved(installedFilter::release);
      }
    }
  }
}
