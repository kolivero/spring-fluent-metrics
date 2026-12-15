package io.github.kolivero.fluentmetrics.sample;

import io.github.kolivero.fluentmetrics.FluentCounter;
import io.github.kolivero.fluentmetrics.FluentMetrics;
import io.github.kolivero.fluentmetrics.Metric;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.springframework.stereotype.Service;

/** Places orders and shows all three ways of using spring-fluent-metrics, on purpose. */
@Service
public class OrderService {

  private static final int BYTES_PER_ITEM = 128;

  // Style 2, an injected instrument: the meter is resolved once and held in this final field.
  private final FluentCounter placed;

  // Style 1, FluentMetrics called inline, for everything that is computed per call.
  private final FluentMetrics metrics;

  private final Queue<Order> awaitingFulfilment = new ConcurrentLinkedQueue<>();

  public OrderService(@Metric("orders.placed") FluentCounter placed, FluentMetrics metrics) {
    this.placed = placed;
    this.metrics = metrics;
    // A gauge registers in one call and reads the queue's size whenever metrics are scraped.
    metrics.gauge("queue.depth", awaitingFulfilment, Queue::size);
  }

  /** Places an order inside one trace, so success and failure are counted by the outcome tag. */
  public Receipt place(Order order) {
    return metrics
        .trace("checkout.submit")
        .attribute("cart.items", order.items())
        .call(() -> submit(order));
  }

  private Receipt submit(Order order) {
    Receipt receipt = pay(order);
    metrics.summary("payload.bytes").record((double) order.items() * BYTES_PER_ITEM);
    awaitingFulfilment.add(order);
    // A tag known only at call time is added to the injected instrument. This returns a new
    // instrument, so the shared field is never changed.
    placed.tag("region", order.region()).increment();
    return receipt;
  }

  private Receipt pay(Order order) {
    return metrics
        .timer("payment.latency", "provider", "stripe")
        .time(() -> new Receipt("stripe", order.items()));
  }
}
