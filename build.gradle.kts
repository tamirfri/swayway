plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.google.devtools.ksp) apply false
    alias(libs.plugins.jetbrains.kotlin.plugin.serialization) apply false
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
