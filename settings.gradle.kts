rootProject.name = "spring-fluent-metrics"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include(
    "spring-fluent-metrics-core",
    "spring-fluent-metrics-autoconfigure",
    "spring-fluent-metrics-spring-boot-starter",
    "spring-fluent-metrics-test",
    "spring-fluent-metrics-sample",
    "spring-fluent-metrics-benchmarks",
)
