// A stand-in for "another project on this machine" that depends on spring-fluent-metrics the way a
// real consumer would. It is not part of the main build. Run it from the repository root with:
//
//   ./gradlew publishToMavenLocal
//   ./gradlew -p consumer-check test
//
// Use -PfluentMetricsVersion=<version> to check a version other than the default.
plugins {
    java
}

val fluentMetricsVersion = providers.gradleProperty("fluentMetricsVersion").orElse("0.1.0-SNAPSHOT").get()

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

dependencies {
    // Same Spring Boot line the library is built against.
    implementation(platform("org.springframework.boot:spring-boot-dependencies:3.5.16"))

    implementation("io.github.kolivero:spring-fluent-metrics-spring-boot-starter:$fluentMetricsVersion")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    testImplementation("io.github.kolivero:spring-fluent-metrics-test:$fluentMetricsVersion")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
