package io.github.kolivero.fluentmetrics.test;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

/** Proves the module compiles and can see core (and through it, Micrometer). */
class TestModuleSmokeTest {

  @Test
  void micrometerRegistry_isVisibleThroughCore() {
    assertThat(new SimpleMeterRegistry().getMeters()).isEmpty();
  }
}
