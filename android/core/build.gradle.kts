import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin (no Android) port of ios/Packages/MyPBKit: API models, client,
// search parameters, Italian formatting. Keep it UI-free so a future Wear OS
// app and widgets can link it too.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions.jvmTarget = JvmTarget.JVM_17
}

sourceSets {
    // the iOS package's fixtures (real production responses) are the single copy
    test.get().resources.srcDir("../../ios/Packages/MyPBKit/Tests/MyPBKitTests/Fixtures")
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
