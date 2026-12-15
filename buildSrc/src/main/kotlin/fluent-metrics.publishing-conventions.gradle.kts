// Makes a module installable into the local Maven repository (~/.m2) with
// `./gradlew publishToMavenLocal`, so other projects on this machine can depend on it.
// There is deliberately no remote repository and no signing: nothing here publishes publicly.

plugins {
    `java-library`
    `maven-publish`
}

java {
    withSourcesJar()
    withJavadocJar()
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])

            // Dependencies come from the Spring Boot BOM without a version. Write the resolved versions
            // into the POM so Maven projects (and anything that ignores Gradle metadata) can use it.
            versionMapping {
                usage("java-api") { fromResolutionResult() }
                usage("java-runtime") { fromResolutionResult() }
            }

            pom {
                name = project.name
                description = project.description ?: "A fluent API for Micrometer metrics and traces."
                licenses {
                    license {
                        name = "MIT License"
                        url = "https://opensource.org/licenses/MIT"
                    }
                }
            }
        }
    }
}
