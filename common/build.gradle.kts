import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

kotlin {
    jvmToolchain(27)
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25) }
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
    constraints {
        api("com.squareup.okio:okio:3.18.2")
    }

    api(libs.serialization.core)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.core)
    api(libs.retrofit)
    implementation(libs.retrofit.converter.serialization)
    implementation(libs.okhttp)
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
