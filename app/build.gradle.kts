plugins {
    id("com.android.application")
    alias(libs.plugins.kotlin.compose)
    id("com.google.devtools.ksp")
    alias(libs.plugins.jetbrains.kotlin.plugin.serialization)
    id("de.mannodermaus.android-junit5")
    alias(libs.plugins.kover)
}

android {
    namespace = "com.swayway"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.swayway"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            enableAndroidTestCoverage = project.findProperty("enableAndroidTestCoverage") == "true"
        }

        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        animationsDisabled = true
        unitTests.all { test ->
            test.useJUnitPlatform()
        }
        managedDevices {
            localDevices {
                create("pixelDevice") {
                    device = "Pixel 8"
                    apiLevel = 36
                    systemImageSource = "aosp"
                }
            }
        }
    }

    packaging {
        resources {
            // Multiple JUnit 5 jars ship the same META-INF metadata; exclude
            // them all rather than picking one arbitrarily.
            excludes +=
                listOf(
                    "META-INF/LICENSE.md",
                    "META-INF/LICENSE-notice.md",
                    "META-INF/AL2.0",
                    "META-INF/LGPL2.1",
                )
        }
    }
}

kover {
    reports {
        filters {
            excludes {
                androidGeneratedClasses()
                classes("*_Impl", "*_Impl\$*", "*ComposableSingletons*")
                annotatedBy("androidx.compose.runtime.Composable", "androidx.compose.ui.tooling.preview.Preview")
            }
        }
    }
}

tasks.register("emulatorSmokeTest") {
    group = "verification"
    description = "Runs Android instrumentation smoke tests on a managed emulator."
    dependsOn("pixelDeviceDebugAndroidTest")
}

dependencies {
    implementation(project(":common"))
    implementation(platform("androidx.compose:compose-bom:2026.05.01"))

    implementation("androidx.activity:activity:1.12.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.foundation:foundation-layout")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-adaptive-navigation-suite:1.3.0")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.runtime:runtime-saveable")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-geometry")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-text")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.ui:ui-unit")
    implementation("androidx.core:core:1.16.0")
    implementation("androidx.datastore:datastore-core:1.1.7")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("androidx.datastore:datastore-preferences-core:1.1.7")
    implementation("androidx.lifecycle:lifecycle-common:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.10.0")
    implementation("androidx.navigation3:navigation3-runtime:1.0.1")
    implementation("androidx.room:room-common:2.8.4")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.sqlite:sqlite:2.5.0")
    implementation("androidx.work:work-runtime:2.11.2")
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.okhttp)
    implementation("com.google.android.gms:play-services-location:21.3.0")

    runtimeOnly(libs.kotlinx.coroutines.android)

    "ksp"("androidx.room:room-compiler:2.8.4")

    testImplementation(platform(libs.junit.bom))
    testImplementation(kotlin("test"))
    testImplementation(libs.junit.jupiter.api)
    testImplementation(libs.junit.jupiter.params)
    testImplementation(libs.kotlinx.coroutines.test)

    testRuntimeOnly(kotlin("test-junit5"))
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.platform.launcher)

    androidTestImplementation(platform("androidx.compose:compose-bom:2026.05.01"))
    androidTestImplementation(platform(libs.junit.bom))
    androidTestImplementation(kotlin("test"))
    androidTestImplementation("androidx.test:monitor:1.7.2")
    androidTestImplementation(libs.junit.jupiter.api)
    androidTestImplementation(libs.junit.jupiter.params)
    androidTestImplementation(libs.kotlinx.coroutines.test)

    androidTestRuntimeOnly(kotlin("test-junit5"))
    androidTestRuntimeOnly("androidx.test:core:1.6.1")
    androidTestRuntimeOnly("androidx.test:runner:1.6.2")
    androidTestRuntimeOnly(libs.junit.jupiter.engine)
    androidTestRuntimeOnly(libs.junit.platform.launcher)
    androidTestRuntimeOnly("de.mannodermaus.junit5:android-test-core:1.8.0")
    androidTestRuntimeOnly("de.mannodermaus.junit5:android-test-runner:1.8.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    debugRuntimeOnly("androidx.compose.ui:ui-test-manifest")
}
