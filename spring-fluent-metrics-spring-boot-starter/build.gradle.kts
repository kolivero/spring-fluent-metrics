// Aggregator only: adding this one dependency gives an application the whole library.
plugins {
    id("fluent-metrics.java-conventions")
    id("fluent-metrics.publishing-conventions")
}

dependencies {
    api(project(":spring-fluent-metrics-core"))
    api(project(":spring-fluent-metrics-autoconfigure"))
}
