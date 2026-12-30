package io.github.kolivero.fluentmetrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;

/**
 * The collaborators every instrument needs, bundled so instrument constructors stay small.
 *
 * @param registry where meters are registered
 * @param names validates names and applies the prefix
 * @param owned told the name of every meter the library creates
 * @param safely decides what happens to failures inside instrumentation
 * @param tagDrops told whenever a tag value is dropped
 * @param observations where traces are observed
 */
record MetricsContext(
    MeterRegistry registry,
    MeterNames names,
    OwnedMeterNames owned,
    Safely safely,
    TagDropListener tagDrops,
    ObservationRegistry observations) {}
