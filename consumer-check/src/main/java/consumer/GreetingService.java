package consumer;

import io.github.kolivero.fluentmetrics.FluentCounter;
import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.github.kolivero.fluentmetrics.Metric;
import org.springframework.stereotype.Service;

/** Uses both styles: an injected {@code @Metric} instrument and inline {@code FluentMetrics}. */
@Service
public class GreetingService {

  private final FluentCounter greetings;
  private final FluentMetrics metrics;

  public GreetingService(@Metric("greetings.sent") FluentCounter greetings, FluentMetrics metrics) {
    this.greetings = greetings;
    this.metrics = metrics;
  }

  public String greet(String language) {
    greetings.increment();
    return metrics.timer("greetings.latency", "language", language).time(() -> "hello");
  }
}
