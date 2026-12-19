import com.diffplug.spotless.LineEnding

// Root build file. Plugin versions live in gradle/libs.versions.toml.
//
// AGP 9.x compiles Kotlin itself ("built-in Kotlin"), so `org.jetbrains.kotlin.android` must NOT be applied.
// The Compose compiler Gradle plugin is still required, and its version must match the Kotlin version AGP uses.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.spotless)
}

// Formatting gate. Rules come from .editorconfig. Sources are not formatted yet (slice P0-3).
spotless {
    lineEndings = LineEnding.UNIX // .editorconfig says lf; Windows git checkouts would otherwise expect CRLF
    kotlin {
        target("app/src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts")
        ktlint(libs.versions.ktlint.get())
    }
}
