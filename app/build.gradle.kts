plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    jacoco
}

android {
    namespace = "ru.volk.gallerymobile"
    compileSdk = 34

    defaultConfig {
        applicationId = "ru.volk.gallerymobile"
        minSdk = 21
        targetSdk = 34
        versionCode = 207
        versionName = "1.50.5"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            isMinifyEnabled = false
            // Замер покрытия именно на debug-варианте: тесты гоняют его.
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
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    testOptions {
        // Логика в тестах не должна зависеть от заглушек android.jar:
        // возвращаем нули вместо "not mocked" исключений.
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // фоновая заливка переживает закрытие приложения и блокировку экрана
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Тесты: только JUnit, без Robolectric — вся проверяемая логика вынесена
    // в чистые функции пакета logic. Интеграционные тесты поднимают настоящий
    // HTTP-сервер на голых сокетах JDK, поэтому MockWebServer не нужен.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}

// --- покрытие ---
//
// Порог висит только на пакете logic: он и есть «мозги» без Android, его
// реально покрыть. Экранный код (Compose) в цифры не входит — врать графиком
// покрытия хуже, чем честно ограничить область.
val logicClasses = fileTree("$buildDir/tmp/kotlin-classes/debug") {
    include("ru/volk/gallerymobile/logic/**")
    exclude("**/R.class", "**/R$*.class", "**/BuildConfig.*")
}
val coverageExec = fileTree(buildDir) {
    include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec")
    include("jacoco/testDebugUnitTest.exec")
}

val jacocoTestReport by tasks.registering(JacocoReport::class) {
    group = "verification"
    description = "Покрытие пакета logic юнит-тестами"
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
                "Нет данных покрытия: сначала прогоните ./gradlew testDebugUnitTest"
            )
        }
    }
}

val jacocoTestCoverageVerification by tasks.registering(JacocoCoverageVerification::class) {
    group = "verification"
    description = "Порог покрытия пакета logic"
    dependsOn("testDebugUnitTest")

    classDirectories.setFrom(logicClasses)
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(coverageExec)

    violationRules {
        rule {
            element = "PACKAGE"
            // 85% инструкций — нижняя граница, ниже которой появляется
            // неисполненная ветка, о которой никто не знает.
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
