package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

/** Proves the module compiles, JUnit runs and Micrometer is on the classpath. */
class CoreSmokeTest {

  @Test
  void simpleMeterRegistry_isAvailable() {
    var registry = new SimpleMeterRegistry();

    registry.counter("smoke").increment();

    assertThat(registry.get("smoke").counter().count()).isEqualTo(1.0);
  }
}
