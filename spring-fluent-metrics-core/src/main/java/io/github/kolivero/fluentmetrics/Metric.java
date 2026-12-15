package io.github.kolivero.fluentmetrics;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Names the meter for an injected {@link FluentCounter}, {@link FluentTimer} or {@link
 * FluentSummary}, so Spring can hand over a ready-made instrument:
 *
 * <pre>{@code
 * OrderService(@Metric("orders.placed") FluentCounter placed,
 *              @Metric(value = "payload.bytes", tags = {"topic", "orders"}) FluentSummary bytes) {
 *   ...
 * }
 * }</pre>
 *
 * It also works on fields and on {@code @Autowired} setter parameters. The instrument holds its
 * meter after the first use, which makes it the cheapest style for hot paths. A bean of the same
 * type that you define yourself takes precedence over the injected instrument.
 *
 * <p>Gauges and traces cannot be injected. A gauge needs the object it observes, which only your
 * code has, and a trace wraps one piece of work, so it is created per call with {@link
 * FluentMetrics#gauge} and {@link FluentMetrics#trace}.
 *
 * <p>This annotation is plain Java and has no effect without the auto-configuration module.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.PARAMETER, ElementType.FIELD})
public @interface Metric {

  /** The meter name, for example {@code "orders.placed"}. The configured prefix is added to it. */
  String value();

  /** Tags as key/value pairs, for example {@code {"region", "eu"}}. Must have an even length. */
  String[] tags() default {};
}
