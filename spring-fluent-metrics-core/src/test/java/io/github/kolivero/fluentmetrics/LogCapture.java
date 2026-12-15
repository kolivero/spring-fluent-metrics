package io.github.kolivero.fluentmetrics;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import org.slf4j.LoggerFactory;

/** Captures the log events of one class for the duration of a test. Use in try-with-resources. */
final class LogCapture implements AutoCloseable {

  private final Logger logger;
  private final Level originalLevel;
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

  private LogCapture(Class<?> type) {
    this.logger = (Logger) LoggerFactory.getLogger(type);
    this.originalLevel = logger.getLevel();
    logger.setLevel(Level.DEBUG);
    appender.start();
    logger.addAppender(appender);
  }

  static LogCapture of(Class<?> type) {
    return new LogCapture(type);
  }

  List<ILoggingEvent> events() {
    return List.copyOf(appender.list);
  }

  List<ILoggingEvent> events(Level level) {
    return events().stream().filter(event -> event.getLevel() == level).toList();
  }

  @Override
  public void close() {
    logger.detachAppender(appender);
    logger.setLevel(originalLevel);
    appender.stop();
  }
}
