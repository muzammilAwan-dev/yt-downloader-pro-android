plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.detekt)
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    // Findings that existed on 2026-12-18 (slice P0-3). New findings fail the build.
    baseline = file("detekt-baseline.xml")
}

// Robolectric would download its Android image at test run time. Resolving it through Gradle puts it in
// the dependency cache, so tests also run offline.
val robolectricImage = configurations.create("robolectricImage") { isTransitive = false }
val robolectricJars = tasks.register<Sync>("robolectricJars") {
    from(robolectricImage)
    into(layout.buildDirectory.dir("robolectric-jars"))
}
// Copies the host screenshots to the evidence folder for owner review (run after testDebugUnitTest).
tasks.register<Sync>("screenEvidence") {
    from(layout.buildDirectory.dir("screens"))
    into(rootProject.layout.projectDirectory.dir("docs/evidence/screens"))
}
tasks.withType<Test>().configureEach {
    dependsOn(robolectricJars)
    maxHeapSize = "1g"
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric-jars").get().asFile.path)
    systemProperty("roborazzi.test.record", "true")
}

room { schemaDirectory("$projectDir/schemas") }

android {
    namespace = "io.github.muzammilawan.clipharbor"

    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.muzammilawan.clipharbor"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 2
        versionName = "0.1.0-phase1-preview"

        buildConfigField("String", "GIT_SHA", "\"${(findProperty("gitSha") as String?) ?: "unknown"}\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The engine ships native payloads for arm64-v8a, armeabi-v7a, x86 and x86_64; the Phase 0 phone is arm64,
        // and shipping one ABI keeps the APK near 50 MB instead of ~200 MB (docs/RESEARCH-LOG.md R14).
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    packaging {
        // youtubedl-android reads libpython.zip.so / libffmpeg.zip.so by path from nativeLibraryDir, so the native
        // libraries must stay extracted (docs/RESEARCH-LOG.md R20).
        jniLibs {
            useLegacyPackaging = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true // keep rules: proguard-rules.pro. No resource shrinking: the engine reads res/raw/ytdlp.
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

    implementation(libs.youtubedl.android.library)
    implementation(libs.youtubedl.android.ffmpeg)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    debugImplementation(libs.androidx.compose.ui.tooling)

    debugImplementation(libs.androidx.compose.ui.test.manifest)

    "robolectricImage"(libs.robolectric.android.all)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
