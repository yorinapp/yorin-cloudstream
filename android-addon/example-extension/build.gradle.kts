import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
}

// A CloudStream extension in the shape of CloudStream's plugin template, against a fictional site
// (see site/). `buildCs3` packs it as a .cs3 (classes.dex + manifest.json); `exampleRepo` also writes
// a repo.json and plugins.json next to it, ready to be served for a manual check.
android {
    namespace = "com.example.cs3"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "com.example.cs3"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "1"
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
    // Like the plugin template: compile against CloudStream, don't ship it.
    compileOnly(project(":android-addon:compat"))
    compileOnly(libs.jsoup)

    testImplementation(project(":android-addon:compat"))
    testImplementation(libs.jsoup)
    testImplementation(libs.nanohttpd)
    testImplementation(libs.junit)
}

val pluginVersion = 1
val pluginClassName = "com.example.cs3.ExamplePlugin"

val buildCs3 = tasks.register<Zip>("buildCs3") {
    group = "build"
    description = "Packs the example extension as build/cs3/ExampleProvider.cs3."
    dependsOn("assembleDebug")
    from(zipTree(layout.buildDirectory.file("outputs/apk/debug/example-extension-debug.apk"))) {
        include("classes*.dex")
    }
    from(layout.buildDirectory.dir("cs3-manifest")) { include("manifest.json") }
    archiveFileName.set("ExampleProvider.cs3")
    destinationDirectory.set(layout.buildDirectory.dir("cs3"))
    doFirst {
        val dir = layout.buildDirectory.dir("cs3-manifest").get().asFile
        dir.mkdirs()
        File(dir, "manifest.json").writeText(
            """{"name":"ExampleProvider","pluginClassName":"$pluginClassName","requiresResources":false,"version":$pluginVersion}"""
        )
    }
}

// ./gradlew :example-extension:exampleRepo -PrepoBase=http://127.0.0.1:8098
tasks.register("exampleRepo") {
    group = "build"
    description = "Writes build/example-repo/{repo.json,plugins.json,ExampleProvider.cs3}."
    dependsOn(buildCs3)
    val base = providers.gradleProperty("repoBase").orElse("http://127.0.0.1:8098")
    val out = layout.buildDirectory.dir("example-repo")
    val cs3 = buildCs3.flatMap { it.archiveFile }
    doLast {
        val dir = out.get().asFile
        dir.mkdirs()
        val file = cs3.get().asFile
        file.copyTo(File(dir, file.name), overwrite = true)
        val hash = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }
        File(dir, "repo.json").writeText(
            """{"name":"Example repository","description":"Example extension for tests","manifestVersion":1,"pluginLists":["${base.get()}/plugins.json"]}"""
        )
        File(dir, "plugins.json").writeText(
            """[{"name":"Example Site","internalName":"ExampleProvider","url":"${base.get()}/ExampleProvider.cs3","version":$pluginVersion,"apiVersion":1,"status":1,"authors":["example"],"description":"A fictional site for tests","tvTypes":["Movie","TvSeries"],"language":"en","iconUrl":null,"fileSize":${file.length()},"fileHash":"sha256-$hash"}]"""
        )
    }
}
