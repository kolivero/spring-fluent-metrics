// JMH benchmarks comparing the fluent API with raw Micrometer. Not published and not part of
// `build` or `check`; run with: ./gradlew :spring-fluent-metrics-benchmarks:jmh
plugins {
    id("fluent-metrics.java-conventions")
    alias(libs.plugins.jmh)
}

dependencies {
    jmh(project(":spring-fluent-metrics-core"))
}

jmh {
    jmhVersion = libs.versions.jmh.core.get()
    fork = 2
    warmupIterations = 3
    iterations = 5
    warmup = "1s"
    timeOnIteration = "1s"
    // Allocation per operation is part of the acceptance criteria, so always profile it.
    profilers = listOf("gc")
    resultFormat = "TEXT"
    resultsFile = layout.buildDirectory.file("results/jmh/results.txt")
}

// Not published, so it has no public API to document.
tasks.withType<Javadoc>().configureEach { enabled = false }
