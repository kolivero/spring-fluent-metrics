package io.github.kolivero.fluentmetrics.sample;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Exposes {@code POST /orders}. */
@RestController
public class OrderController {

  private final OrderService orders;

  public OrderController(OrderService orders) {
    this.orders = orders;
  }

  @PostMapping("/orders")
  public Receipt place(@RequestBody Order order) {
    return orders.place(order);
  }
}
