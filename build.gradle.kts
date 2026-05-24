plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.google.devtools.ksp) apply false
    alias(libs.plugins.jetbrains.kotlin.plugin.serialization) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kover)
    alias(libs.plugins.dependency.analysis)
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
    dependsOn(":common:koverHtmlReport")
    dependsOn(":common:koverVerify")
}
