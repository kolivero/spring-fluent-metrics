package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import org.junit.jupiter.api.Test;

class SafelyTest {

  private final Safely safely = new Safely(new FailureReporter());

  @Test
  void handle_withARuntimeException_swallowsItAndLogsAWarning() {
    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      assertThatCode(() -> safely.handle("counter.increment", new IllegalStateException("boom")))
          .doesNotThrowAnyException();

      assertThat(logs.events(Level.WARN)).hasSize(1);
      assertThat(logs.events(Level.WARN).get(0).getFormattedMessage())
          .contains("counter.increment");
      assertThat(logs.events(Level.WARN).get(0).getThrowableProxy().getMessage()).isEqualTo("boom");
    }
  }

  @Test
  void handle_withTheSameKindAgain_logsAtDebugInstead() {
    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      safely.handle("counter.increment", new IllegalStateException("first"));
      safely.handle("counter.increment", new IllegalStateException("second"));

      assertThat(logs.events(Level.WARN)).hasSize(1);
      assertThat(logs.events(Level.DEBUG)).hasSize(1);
    }
  }

  @Test
  void handle_withADifferentKind_logsAWarningForThatKindToo() {
    try (LogCapture logs = LogCapture.of(FailureReporter.class)) {
      safely.handle("counter.increment", new IllegalStateException("a"));
      safely.handle("timer.record", new IllegalStateException("b"));

      assertThat(logs.events(Level.WARN)).hasSize(2);
    }
  }

  @Test
  void handle_withAVirtualMachineError_rethrowsIt() {
    assertThatThrownBy(() -> safely.handle("counter.increment", new OutOfMemoryError("oom")))
        .isInstanceOf(OutOfMemoryError.class);
  }

  @Test
  void handle_withALinkageError_rethrowsIt() {
    assertThatThrownBy(() -> safely.handle("counter.increment", new NoClassDefFoundError("x")))
        .isInstanceOf(LinkageError.class);
  }

  @Test
  void handle_withAnOrdinaryError_swallowsIt() {
    assertThatCode(() -> safely.handle("counter.increment", new AssertionError("odd")))
        .doesNotThrowAnyException();
  }
}
