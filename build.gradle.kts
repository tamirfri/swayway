plugins {
    id("com.android.application") version "9.2.1" apply false
    alias(libs.plugins.kotlin.compose) apply false
    id("com.google.devtools.ksp") version "2.3.8" apply false
    alias(libs.plugins.jetbrains.kotlin.plugin.serialization) apply false
    id("de.mannodermaus.android-junit5") version "1.13.1.0" apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kover)
    alias(libs.plugins.dependency.analysis)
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

subprojects {
    pluginManager.apply("com.autonomousapps.dependency-analysis")

    pluginManager.withPlugin("com.android.application") {
        pluginManager.apply("org.jetbrains.kotlinx.kover")
    }
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        pluginManager.apply("org.jetbrains.kotlinx.kover")
    }
}

dependencies {
    kover(project(":app"))
    kover(project(":common"))
}

dependencyAnalysis {
    issues {
        all {
            onAny { severity("fail") }
        }
    }
}

tasks.register("coverage") {
    dependsOn("koverHtmlReport")
    dependsOn("koverVerify")
}
