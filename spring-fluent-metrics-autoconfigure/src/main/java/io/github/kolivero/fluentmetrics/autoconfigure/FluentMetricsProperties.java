package io.github.kolivero.fluentmetrics.autoconfigure;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration for spring-fluent-metrics, bound from {@code spring.fluent-metrics.*}. */
@ConfigurationProperties("spring.fluent-metrics")
public class FluentMetricsProperties {

  /** Whether metrics are recorded. When false, a no-op FluentMetrics is registered instead. */
  private boolean enabled = true;

  /**
   * Optional prefix added to every meter name created through FluentMetrics, for example "sales".
   */
  private String prefix;

  /**
   * Tags added to every meter in the registry. A meter's own tag wins over a common tag with the
   * same key. Meters registered before FluentMetrics is created do not get them.
   */
  private Map<String, String> commonTags = new LinkedHashMap<>();

  /**
   * Maximum number of distinct tag combinations per meter name, for meters created through
   * FluentMetrics. Must be at least 1.
   */
  private int cardinalityLimit = 100;

  /** Returns whether metrics are recorded. */
  public boolean isEnabled() {
    return enabled;
  }

  /** Sets whether metrics are recorded. */
  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  /** Returns the meter name prefix, or null for none. */
  public String getPrefix() {
    return prefix;
  }

  /** Sets the meter name prefix; validated when FluentMetrics is built. */
  public void setPrefix(String prefix) {
    this.prefix = prefix;
  }

  /** Returns the tags added to every meter. */
  public Map<String, String> getCommonTags() {
    return commonTags;
  }

  /** Sets the tags added to every meter. */
  public void setCommonTags(Map<String, String> commonTags) {
    this.commonTags = commonTags;
  }

  /** Returns the maximum distinct tag combinations per meter name. */
  public int getCardinalityLimit() {
    return cardinalityLimit;
  }

  /**
   * Sets the per-meter-name series limit.
   *
   * @throws IllegalArgumentException if the limit is below 1
   */
  public void setCardinalityLimit(int cardinalityLimit) {
    if (cardinalityLimit < 1) {
      throw new IllegalArgumentException(
          "spring.fluent-metrics.cardinality-limit must be at least 1 but was " + cardinalityLimit);
    }
    this.cardinalityLimit = cardinalityLimit;
  }
}
