plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.yorin.cloudstream.compat"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        minSdk = 23
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        optIn.add("com.lagradost.cloudstream3.InternalAPI")
        optIn.add("com.lagradost.cloudstream3.Prerelease")
    }
}

dependencies {
    // The classes extensions link against (MainAPI, APIHolder, ExtractorApi, app, AppUtils, WebViewResolver ...).
    api(libs.cloudstream.library.android)
    api(libs.nicehttp)
    api(libs.jackson.module.kotlin)
    api(libs.kotlinx.coroutines.core)
    api(libs.core.ktx)
    api(libs.appcompat)
    api(libs.fragment.ktx)
    api(libs.material)
    api(libs.recyclerview)
    api(libs.constraintlayout)
    api(libs.preference.ktx)
    api(libs.conscrypt.android)

    testImplementation(libs.junit)
}
