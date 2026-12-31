plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.dokka")
    id("org.jetbrains.dokka-javadoc")
    jacoco
    id("dev.detekt")
}

// AGP 9 support starts in detekt 2.0.0-alpha.3; retain the built-in Kotlin DSL.
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    failOnSeverity.set(dev.detekt.gradle.extensions.FailOnSeverity.Warning)
}

tasks.named<dev.detekt.gradle.Detekt>("detekt") {
    setSource(fileTree("src") { include("**/*.kt") })
    reports {
        html.required.set(true)
        sarif.required.set(true)
    }
}

tasks.withType<Test>().configureEach {
    inputs.file("src/main/assets/chatter/voice.bin").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(rootProject.fileTree("tools/chatter") { include("*.txt") })
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

tasks.register<JacocoReport>("jacocoDebugUnitTestReport") {
    dependsOn("testDebugUnitTest")
    executionData(layout.buildDirectory.file("jacoco/testDebugUnitTest.exec"))
    sourceDirectories.setFrom(files("src/main/java"))
    classDirectories.setFrom(fileTree(layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes")) {
        exclude("**/R.class", "**/R$*.class", "**/BuildConfig.class", "**/Manifest.class", "**/Manifest$*.class")
    })
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

dokka {
    dokkaPublications.html {
        moduleName.set("Swypent")
    }
    dokkaSourceSets.configureEach {
        documentedVisibilities.set(setOf(
            org.jetbrains.dokka.gradle.engine.parameters.VisibilityModifier.Public,
            org.jetbrains.dokka.gradle.engine.parameters.VisibilityModifier.Protected,
            org.jetbrains.dokka.gradle.engine.parameters.VisibilityModifier.Internal,
            org.jetbrains.dokka.gradle.engine.parameters.VisibilityModifier.Private
        ))
    }
}

android {
    namespace = "ru.itoltec.swypent"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "ru.itoltec.swypent"
        minSdk = 24
        targetSdk = 36
        versionCode = 7
        versionName = providers.gradleProperty("swypentVersion").get()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The in-game language switch must work offline, even on single-language devices.
    bundle {
        language { enableSplit = false }
    }

    val signingFile = System.getenv("SWYPENT_STORE_FILE")
    val signingPassword = System.getenv("SWYPENT_STORE_PASSWORD")
    val signingAlias = System.getenv("SWYPENT_KEY_ALIAS")
    val signingReady = !signingFile.isNullOrBlank() && !signingPassword.isNullOrBlank() && !signingAlias.isNullOrBlank()
    if (gradle.startParameter.taskNames.any { it.endsWith("assembleRelease") || it.endsWith("bundleRelease") } && !signingReady) {
        throw GradleException("Use tools/release/Build-Release.ps1 or supply SWYPENT_STORE_FILE, SWYPENT_STORE_PASSWORD, SWYPENT_KEY_ALIAS")
    }
    signingConfigs {
        if (signingReady) create("distribution") {
            storeFile = file(signingFile!!)
            storePassword = signingPassword
            keyAlias = signingAlias
            keyPassword = signingPassword
            storeType = "PKCS12"
        }
    }
    buildTypes {
        release {
            if (signingReady) signingConfig = signingConfigs.getByName("distribution")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        abortOnError = true
        htmlReport = true
        xmlReport = true
        sarifReport = true
        checkTestSources = true
    }
    testOptions {
        unitTests.all { it.useJUnitPlatform() }
    }
}

dependencies {
    implementation("ru.rustore.sdk:appupdate:10.5.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.6.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.6.1")
    implementation("androidx.core:core-ktx:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.1")
    implementation("androidx.activity:activity-compose:1.8.0")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.zxing:core:3.5.4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("io.kotest:kotest-runner-junit5:5.9.1")
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
