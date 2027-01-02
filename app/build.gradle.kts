plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    jacoco
}

android {
    namespace = "ru.vovten.gallery"
    compileSdk = 34

    defaultConfig {
        applicationId = "ru.vovten.gallery"
        minSdk = 21
        targetSdk = 34
        versionCode = 221
        versionName = "1.51.11"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            isMinifyEnabled = false
            // Coverage is measured on the debug variant: the unit tests run against it.
            enableUnitTestCoverage = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = libs.versions.composeCompiler.get()
    }
    testOptions {
        // Keep unit tests independent of the stubbed android.jar: return zero
        // values instead of throwing "not mocked".
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
    lint {
        // Warnings are reported but do not block the build; errors always do.
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = true
        // Results are consumed by CI from this path.
        xmlReport = true
        htmlReport = true
        textReport = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.work.runtime.ktx)
    // Encrypted storage for the password and the session token: the keystore-backed
    // file is the only place on Android where those two do not lie in clear text.
    implementation(libs.androidx.security.crypto)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material)
    implementation(libs.compose.material.icons.core)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)

    implementation(libs.coil.compose)

    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)

    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.compose.ui.tooling)

    // Tests are plain JUnit, no Robolectric: everything worth testing lives in
    // pure functions under `logic`. Integration tests start a real HTTP server
    // on bare JDK sockets, so MockWebServer is not needed either.
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

ktlint {
    version.set("1.2.1")
    android.set(true)
    ignoreFailures.set(false)
    filter {
        exclude { it.file.path.contains("/build/") }
    }
}

detekt {
    // The default rule set with thresholds tuned for a Compose app: screen
    // composables are long by nature, everything else is held to the defaults.
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    source.setFrom(files("src/main/java", "src/test/java"))
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    jvmTarget = "17"
    reports {
        xml.required.set(true)
        html.required.set(true)
        txt.required.set(false)
        sarif.required.set(false)
    }
}

// --- coverage ---
//
// The threshold covers the `logic` package only: it is the "brains" without
// Android, so it can honestly reach a high number. Screen code (Compose) stays
// out of the metric — faking a coverage figure is worse than scoping it.
val logicClasses =
    fileTree("$buildDir/tmp/kotlin-classes/debug") {
        include("ru/vovten/gallery/logic/**")
        exclude("**/R.class", "**/R$*.class", "**/BuildConfig.*")
    }
val coverageExec =
    fileTree(buildDir) {
        include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec")
        include("jacoco/testDebugUnitTest.exec")
    }

val jacocoTestReport by tasks.registering(JacocoReport::class) {
    group = "verification"
    description = "Coverage of the `logic` package by unit tests"
    dependsOn("testDebugUnitTest")

    reports {
        xml.required.set(true)
        html.required.set(true)
    }
    classDirectories.setFrom(logicClasses)
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(coverageExec)

    doFirst {
        if (coverageExec.isEmpty) {
            throw GradleException(
                "No coverage data: run ./gradlew testDebugUnitTest first",
            )
        }
    }
}

val jacocoTestCoverageVerification by tasks.registering(JacocoCoverageVerification::class) {
    group = "verification"
    description = "Coverage gate for the `logic` package"
    dependsOn("testDebugUnitTest")

    classDirectories.setFrom(logicClasses)
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(coverageExec)

    violationRules {
        rule {
            element = "PACKAGE"
            // 85% of instructions is the floor below which an untouched branch
            // shows up that nobody knows about.
            limit {
                counter = "INSTRUCTION"
                value = "COVEREDRATIO"
                minimum = "0.85".toBigDecimal()
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "0.75".toBigDecimal()
            }
        }
    }
}
