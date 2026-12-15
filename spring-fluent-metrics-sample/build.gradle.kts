// A small Spring Boot application that uses the starter the way a consuming team would.
// Not published. The integration tests in this module exercise the whole library end to end.
plugins {
    id("fluent-metrics.java-conventions")
}

dependencies {
    implementation(project(":spring-fluent-metrics-spring-boot-starter"))
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.actuator)
    // Only here so the Prometheus scrape test has a real exporter. The library never depends on it.
    runtimeOnly(libs.micrometer.registry.prometheus)

    // Our own assertions, used the way a consuming team would. Never added to core: the test module
    // depends on core, so that would be a cycle.
    testImplementation(project(":spring-fluent-metrics-test"))
    testImplementation(libs.spring.boot.starter.test)
}

// Not published, so it has no public API to document.
tasks.withType<Javadoc>().configureEach { enabled = false }
