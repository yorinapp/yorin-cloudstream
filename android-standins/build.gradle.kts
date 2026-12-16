plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
}

// Stand-ins for the android.* and androidx.* classes extensions link against, shared by the CloudStream engine
// (through android-compat) and the Mihon extension host. Plain JVM, Java 17 bytecode and no dependency besides
// kotlinx.serialization, so the extension host can run them on the iOS runtime too.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
}
