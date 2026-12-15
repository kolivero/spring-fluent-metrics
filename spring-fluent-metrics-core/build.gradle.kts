plugins {
    id("fluent-metrics.java-conventions")
    id("fluent-metrics.publishing-conventions")
}

dependencies {
    api(libs.micrometer.core)
    implementation(libs.slf4j.api)

    testImplementation(libs.logback.classic)
}

// Fails `check` below the line and branch minimums in buildSrc/CoverageThresholds.kt.
enforceCoverage()
