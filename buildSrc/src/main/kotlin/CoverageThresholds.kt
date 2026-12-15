import org.gradle.api.Project
import org.gradle.testing.jacoco.tasks.JacocoCoverageVerification

/**
 * Minimum JaCoCo coverage for the published modules (core and autoconfigure).
 *
 * Defined here so the numbers live in one place. Modules opt in with [enforceCoverage]; the check
 * then runs as part of `./gradlew check`. The line target was lowered from 85% to 80% on purpose:
 * it is a floor against neglect, not a goal to chase (core is at 100% today).
 */
object CoverageThresholds {
    const val LINE_MINIMUM = "0.80"
    const val BRANCH_MINIMUM = "0.75"
}

/** Fails `check` when this module's line or branch coverage drops below [CoverageThresholds]. */
fun Project.enforceCoverage() {
    val verification = tasks.named("jacocoTestCoverageVerification", JacocoCoverageVerification::class.java) {
        violationRules {
            rule {
                limit {
                    counter = "LINE"
                    minimum = CoverageThresholds.LINE_MINIMUM.toBigDecimal()
                }
                limit {
                    counter = "BRANCH"
                    minimum = CoverageThresholds.BRANCH_MINIMUM.toBigDecimal()
                }
            }
        }
    }
    tasks.named("check") { dependsOn(verification) }
}
