import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    // For the API types in core/api (kotlinx.serialization generates their JSON code at build time).
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}

tasks.test {
    // The same JSON fixtures the server tests read.
    val fixtures = rootProject.file("../shared/fixtures")
    inputs.dir(fixtures).withPropertyName("fixtures").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("fixtures", fixtures.absolutePath)
    // The server's recorded requests and responses, which the API types must read.
    val examples = rootProject.file("../shared/api/examples")
    inputs.dir(examples).withPropertyName("apiExamples").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("apiExamples", examples.absolutePath)
}
