// Build conventions shared by every module: Java 21, strict compiler lint, JUnit 5, JaCoCo, Spotless.

plugins {
    `java-library`
    jacoco
    id("com.diffplug.spotless")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

dependencies {
    // The Spring Boot BOM pins Micrometer, SLF4J, Logback, JUnit, AssertJ and friends.
    val bom = platform(libs.findLibrary("spring-boot-dependencies").get())
    implementation(bom)
    annotationProcessor(bom)

    testImplementation(libs.findLibrary("junit-jupiter").get())
    testImplementation(libs.findLibrary("assertj-core").get())
    testImplementation(libs.findLibrary("awaitility").get())
    testRuntimeOnly(libs.findLibrary("junit-platform-launcher").get())
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(
        listOf(
            "-parameters",
            "-Xlint:all",
            // Annotation processors (the Spring configuration processor) warn that they do not claim
            // every annotation. That is expected and not actionable, so it is the one lint we skip.
            "-Xlint:-processing",
            "-Werror",
        ),
    )
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).apply {
        // Check everything (broken links, bad HTML, wrong tags) except the "missing" group. That group
        // also demands an @param and @return on every method, which would repeat what the one-line
        // summary and the parameter name already say. The rule that every public type and member has
        // a summary is kept by review (see CONTRIBUTING.md); `javadoc` fails on any other warning.
        addStringOption("Xdoclint:all,-missing", "-quiet")
        addBooleanOption("Werror", true)
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    finalizedBy(tasks.named("jacocoTestReport"))
}

tasks.named<JacocoReport>("jacocoTestReport") {
    reports {
        xml.required = true
        html.required = true
    }
}

spotless {
    java {
        target("src/**/*.java")
        googleJavaFormat(libs.findVersion("google-java-format").get().requiredVersion)
    }
}
