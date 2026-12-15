plugins {
    id("fluent-metrics.java-conventions")
    id("fluent-metrics.publishing-conventions")
}

dependencies {
    api(project(":spring-fluent-metrics-core"))
    api(libs.spring.boot.autoconfigure)
    implementation(libs.slf4j.api)

    annotationProcessor(libs.spring.boot.configuration.processor)

    // Our own assertions, used the way a consuming team would. Never added to core: the test module
    // depends on core, so that would be a cycle.
    testImplementation(project(":spring-fluent-metrics-test"))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.logback.classic)
}

// Fails `check` below the line and branch minimums in buildSrc/CoverageThresholds.kt.
enforceCoverage()
