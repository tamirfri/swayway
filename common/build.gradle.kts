import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.jetbrains.kotlin.plugin.serialization)
    alias(libs.plugins.kover)
}

// :common is pure Kotlin — no .java sources — so jvmToolchain alone drives
// both the Kotlin and (latent) Java compilers. No separate `java {}` block.
kotlin {
    jvmToolchain(25)
}

val secretsProperties =
    Properties().apply {
        val file = rootProject.file("secrets.properties")
        if (file.exists()) {
            file.inputStream().use { load(it) }
        }
    }

tasks.withType<Test> {
    useJUnitPlatform()
    environment("SWAYWAY_RUN_NETWORK_TESTS", secretsProperties.getProperty("SWAYWAY_RUN_NETWORK_TESTS", "false"))
    environment("SWAYWAY_GOOGLE_ROUTES_API_KEY", secretsProperties.getProperty("SWAYWAY_GOOGLE_ROUTES_API_KEY", ""))
    environment("SWAYWAY_TELEGRAM_BOT_TOKEN", secretsProperties.getProperty("SWAYWAY_TELEGRAM_BOT_TOKEN", ""))
    environment("SWAYWAY_TELEGRAM_CHAT_ID", secretsProperties.getProperty("SWAYWAY_TELEGRAM_CHAT_ID", ""))
}

kover {
    reports {
        verify {
            rule {
                minBound(80)
            }
        }
    }
}

dependencies {
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    api(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    api(libs.okhttp)
    // kotlin-test exposes the kotlin.test.* asserter API; kotlin-test-junit5
    // is the runtime glue that routes those asserters through JUnit 5
    // (Jupiter). The unsuffixed kotlin("test") variant ships with the
    // kotlin-test-junit (4) glue by default — switching to the explicit pair
    // ensures useJUnitPlatform() actually sees Jupiter and avoids silently
    // dragging junit:junit:4.13 onto the classpath.
    testImplementation(platform(libs.junit.bom))
    testImplementation(kotlin("test"))
    testRuntimeOnly(kotlin("test-junit5"))
    testImplementation(libs.junit.jupiter.api)
    testImplementation(libs.junit.jupiter.params)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}
