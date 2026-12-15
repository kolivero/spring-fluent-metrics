package io.github.kolivero.fluentmetrics.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Proves the module compiles and a Spring application context can start in tests. */
class AutoconfigureSmokeTest {

  @Test
  void applicationContextRunner_startsAnEmptyContext() {
    new ApplicationContextRunner().run(context -> assertThat(context).hasNotFailed());
  }
}
