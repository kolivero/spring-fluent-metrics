package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Guards the "instruments are immutable and safe to share" promise: any new mutable field must be a
 * deliberate, reviewed decision.
 */
class ImmutabilityTest {

  static Stream<Class<?>> instrumentClasses() {
    return Stream.of(FluentCounter.class, FluentTimer.class, FluentSummary.class);
  }

  private static List<Field> instanceFields(Class<?> type) {
    return Arrays.stream(type.getDeclaredFields())
        .filter(field -> !Modifier.isStatic(field.getModifiers()))
        .toList();
  }

  @ParameterizedTest
  @MethodSource("instrumentClasses")
  void instrument_hasOnlyFinalFieldsExceptItsOneVolatileMeterCache(Class<?> instrument) {
    List<Field> mutable =
        instanceFields(instrument).stream()
            .filter(field -> !Modifier.isFinal(field.getModifiers()))
            .toList();

    assertThat(mutable).hasSize(1);
    assertThat(mutable.get(0).getName()).isEqualTo("meter");
    assertThat(Modifier.isVolatile(mutable.get(0).getModifiers())).isTrue();
  }

  @Test
  void fluentTrace_hasOnlyFinalFields() {
    assertThat(instanceFields(FluentTrace.class))
        .allSatisfy(field -> assertThat(Modifier.isFinal(field.getModifiers())).isTrue());
    assertThat(Modifier.isFinal(FluentTrace.class.getModifiers())).isTrue();
  }

  @Test
  void fluentMetrics_hasOnlyFinalFields() {
    assertThat(instanceFields(FluentMetrics.class))
        .allSatisfy(field -> assertThat(Modifier.isFinal(field.getModifiers())).isTrue());
  }

  @Test
  void instrumentClasses_areFinal() {
    assertThat(instrumentClasses())
        .allSatisfy(type -> assertThat(Modifier.isFinal(type.getModifiers())).isTrue());
    assertThat(Modifier.isFinal(FluentMetrics.class.getModifiers())).isTrue();
  }
}
