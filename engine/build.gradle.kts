plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
    `java-test-fixtures`
}

// The CloudStream engine shared by Yorin Server and the Android add-on (android-addon/): repositories, installed
// state, the Stremio mapping, the Bridge v1 admin API and router. No Android classes: plugin loading is behind
// PluginLoader. Java 11 bytecode, as the Android add-on (minSdk 23) builds it; the add-on swaps CloudStream's
// library-jvm for library-android, the same API.
java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        optIn.add("com.lagradost.cloudstream3.InternalAPI")
        optIn.add("com.lagradost.cloudstream3.Prerelease")
    }
}

// src/testFixtures: FakeService and FakeApi, used by these tests and by the Android add-on's.
dependencies {
    api(libs.cloudstream.library)
    api(libs.nicehttp)
    api(libs.jackson.module.kotlin)
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
}
