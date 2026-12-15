package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.Test;

class MetricAnnotationTest {

  @Test
  void metric_isVisibleAtRuntimeOnParametersAndFields() {
    assertThat(Metric.class.getAnnotation(Retention.class).value())
        .isEqualTo(RetentionPolicy.RUNTIME);
    assertThat(Metric.class.getAnnotation(Target.class).value())
        .containsExactlyInAnyOrder(ElementType.PARAMETER, ElementType.FIELD);
  }

  @Test
  void tags_defaultToNone() throws NoSuchMethodException {
    assertThat(Metric.class.getMethod("tags").getDefaultValue()).isEqualTo(new String[0]);
  }
}
