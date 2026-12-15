# Contributing

These standards apply to every change, human or generated. The code is meant to be read and reviewed by people, so clarity wins over cleverness.

## Readability

- Small `final` classes and records with one responsibility. Methods of about 20 lines or fewer. No deep nesting; prefer early returns.
- Descriptive names, no abbreviations. No clever generics or self-types unless they clearly remove duplication.
- Comments explain *why*, not *what*. Every public type and method has Javadoc, with a short usage example where it helps. A one-line summary is the rule; `@param` and `@return` tags are only added when they say something the name does not. `./gradlew javadoc` must finish with no warnings.
- Package-private by default. The public API is only what the README documents.

## API design

- The common case is one line. Optional things are optional.
- Immutable builders. No mutable static state. Use `Objects.requireNonNull(x, "x")` at public boundaries.
- Programmer errors (invalid meter name, odd number of tag arguments, null tag key) throw `IllegalArgumentException` at the call site. Runtime failures inside instrumentation never propagate into business code.

## Logging

- SLF4J only: `private static final Logger log = LoggerFactory.getLogger(X.class);`
- Parameterized messages, never string concatenation.
- The first failure of a kind logs at WARN, repeats log at DEBUG.
- No logging on the success path.

## Performance

- The happy path must not allocate more than the equivalent raw Micrometer call, must not take locks, must not use reflection, and must not log.
- Resolve a meter once and reuse it. Do no work in a hot method that could be done at construction.
- Any performance claim is backed by a JMH benchmark in `spring-fluent-metrics-benchmarks`. Run it with `./gradlew :spring-fluent-metrics-benchmarks:jmh` (it takes a few minutes and is not part of `build`). The gc profiler is always on, so allocation per operation is reported next to time. Results are summarized in `docs/performance.md`.

## Tests

- JUnit 5 and AssertJ. Prefer a real `SimpleMeterRegistry` over mocks; use Mockito only when nothing else works.
- In `autoconfigure` and `sample` tests, assert on the registry with `MetricsAssert` from `spring-fluent-metrics-test`. Keep a raw `registry.find(...)` only where it is clearer (for example counting series). `core` tests cannot use it: the test module depends on core, so that would be a dependency cycle.
- Test names state the behavior, for example `increment_withNullTagValue_dropsTagAndCountsDrop`. Use given/when/then comments in longer tests.
- No `Thread.sleep`: use Awaitility or latches. Every concurrent test has a timeout.
- Test first. Keep each test about one behavior.
- The `core` module cannot use `spring-fluent-metrics-test` (it depends on core, so that would be a cycle).

## Build

- Java 21, Gradle with the wrapper (`./gradlew`).
- `./gradlew build` runs compilation with `-Xlint:all -Werror`, the tests, JaCoCo reports and `spotlessCheck`.
- Format code with `./gradlew spotlessApply` (google-java-format).
- Coverage targets (80% line, 75% branch on core and autoconfigure) are defined in `buildSrc/src/main/kotlin/CoverageThresholds.kt` and enforced by `./gradlew check`. They are a floor, not a goal.
