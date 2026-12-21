plugins {
    id("com.android.application")
    alias(libs.plugins.kotlin.compose)
    id("com.google.devtools.ksp")
    alias(libs.plugins.kotlin.serialization)
    id("de.mannodermaus.android-junit")
    alias(libs.plugins.kover)
}

android {
    namespace = "com.swayway"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "com.swayway"
        minSdk = 37
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["package"] = "com.swayway"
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
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            test.jvmArgs("--enable-native-access=ALL-UNNAMED")
            test.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
        }
        managedDevices {
            localDevices {
                create("pixelDevice") {
                    device = "Pixel 8"
                    apiLevel = 37
                    systemImageSource = "google"
                    pageAlignment = com.android.build.api.dsl.ManagedVirtualDevice.PageAlignment.FORCE_16KB_PAGES
                }
            }
        }
    }

    packaging {
        resources {
            // Multiple JUnit Platform jars ship the same META-INF metadata; exclude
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
    val dataStoreVersion = "1.3.0"
    val workVersion = "2.12.0"
    val androidTestCore = "androidx.test:core:1.7.0"
    val androidTestMonitor = "androidx.test:monitor:1.8.0"

    implementation(project(":common"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))

    implementation("androidx.activity:activity:1.13.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.foundation:foundation-layout")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-adaptive-navigation-suite:1.4.0")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.runtime:runtime-saveable")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-geometry")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-text")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.ui:ui-unit")
    implementation("androidx.core:core:1.19.1")
    implementation("androidx.datastore:datastore-core:$dataStoreVersion")
    implementation("androidx.datastore:datastore-preferences:$dataStoreVersion")
    implementation("androidx.datastore:datastore-preferences-core:$dataStoreVersion")
    implementation("androidx.lifecycle:lifecycle-common:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.11.1")
    implementation("androidx.navigation3:navigation3-runtime:1.2.2")
    implementation("androidx.room:room-common:2.8.5")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.sqlite:sqlite:2.7.1")
    implementation("androidx.work:work-runtime:$workVersion")
    implementation(libs.coroutines.core)
    implementation(libs.serialization.core)
    implementation("com.google.android.gms:play-services-location:21.4.0")

    runtimeOnly(libs.coroutines.android)

    "ksp"("androidx.room:room-compiler:2.8.5")

    testImplementation(platform(libs.junit.bom))
    testImplementation(kotlin("test"))
    testImplementation(androidTestCore)
    testImplementation(androidTestMonitor)
    testImplementation("androidx.work:work-testing:$workVersion")
    testImplementation("org.robolectric:junit-platform:4.19-beta-1")
    testImplementation(libs.junit.jupiter.api)
    testImplementation(libs.junit.jupiter.params)
    testImplementation(libs.coroutines.test)

    testRuntimeOnly(kotlin("test-junit5"))
    testRuntimeOnly(libs.junit.jupiter.engine)

    androidTestImplementation(platform(libs.junit.bom))
    androidTestImplementation(kotlin("test"))
    androidTestImplementation(androidTestMonitor)
    androidTestImplementation(libs.junit.jupiter.api)
    androidTestImplementation(libs.junit.jupiter.params)

    androidTestRuntimeOnly(kotlin("test-junit5"))

    debugImplementation("androidx.compose.ui:ui-tooling")

    debugRuntimeOnly("androidx.compose.ui:ui-test-manifest")

    constraints {
        implementation("androidx.annotation:annotation:1.11.0")
        implementation("androidx.concurrent:concurrent-futures-ktx:1.2.0")
        implementation("androidx.core:core-ktx:1.19.1") {
            // https://developer.android.com/jetpack/androidx/releases/core#1.19.0-alpha01
            because("Core includes KTX APIs, so older core-ktx duplicates classes.")
        }
        implementation("androidx.customview:customview:1.2.0")
        implementation("androidx.fragment:fragment:1.9.1")
        implementation("androidx.startup:startup-runtime:1.2.0")
        implementation("androidx.tracing:tracing:2.0.5")
        implementation("androidx.tracing:tracing-ktx:2.0.5")
        implementation(libs.okhttp)
        implementation("org.jspecify:jspecify:1.0.1")

        androidTestImplementation(androidTestCore)
        androidTestImplementation("androidx.test:runner:1.7.0")
    }
}
