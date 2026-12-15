rootProject.name = "consumer-check"

dependencyResolutionManagement {
    repositories {
        // Only our own artifacts come from the local Maven repository, so this proves what
        // `./gradlew publishToMavenLocal` installed (and nothing from the source tree).
        mavenLocal {
            content { includeGroup("io.github.kolivero") }
        }
        mavenCentral()
    }
}
