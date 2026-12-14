plugins {
    alias(libs.plugins.android.application)
}

val nightly = providers.gradleProperty("yorin.nightly").orNull == "true"

android {
    namespace = "app.yorin.cloudstream"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "app.yorin.cloudstream" + if (nightly) ".nightly" else ""
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0" + if (nightly) "-nightly" else ""
        buildConfigField("boolean", "NIGHTLY", nightly.toString())
    }

    buildFeatures {
        buildConfig = true
    }

    // Release signing comes from the environment or Gradle properties; the values are never in the repository.
    // Without them the release APK is left unsigned (debug builds use the debug key).
    val signingStore = providers.environmentVariable("YORIN_SIGNING_STORE_FILE")
        .orElse(providers.gradleProperty("YORIN_SIGNING_STORE_FILE")).orNull
    signingConfigs {
        if (signingStore != null) {
            create("release") {
                storeFile = file(signingStore)
                storePassword = providers.environmentVariable("YORIN_SIGNING_STORE_PASSWORD")
                    .orElse(providers.gradleProperty("YORIN_SIGNING_STORE_PASSWORD")).orNull
                keyAlias = providers.environmentVariable("YORIN_SIGNING_KEY_ALIAS")
                    .orElse(providers.gradleProperty("YORIN_SIGNING_KEY_ALIAS")).orNull
                keyPassword = providers.environmentVariable("YORIN_SIGNING_KEY_PASSWORD")
                    .orElse(providers.gradleProperty("YORIN_SIGNING_KEY_PASSWORD")).orNull
            }
        }
    }

    buildTypes {
        release {
            // Extensions link against CloudStream's classes by name: nothing may be renamed or removed.
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/INDEX.LIST",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/*.kotlin_module",
                "DebugProbesKt.bin",
            )
        }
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
    implementation(project(":compat"))
    implementation(libs.nanohttpd)

    testImplementation(libs.junit)
}
