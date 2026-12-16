plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    // Declared here so the Android modules (android-addon/, only with an SDK) and the Kotlin plugin share one class
    // loader; nothing Android is configured unless those modules are included.
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
}

subprojects {
    tasks.withType<Test>().configureEach {
        useJUnit()
        testLogging {
            events("failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}
