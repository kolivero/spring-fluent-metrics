plugins {
    id("fluent-metrics.java-conventions")
    id("fluent-metrics.publishing-conventions")
}

dependencies {
    api(project(":spring-fluent-metrics-core"))
    api(libs.assertj.core)
}

// ReadmeExamplesTest checks README.md against the tested code, so a README edit must rerun it.
tasks.test {
    inputs.file(rootProject.file("README.md")).withPropertyName("readme")
}
