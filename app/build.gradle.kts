import java.util.Properties
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// The release key is kept outside git; README.md says how to describe it here.
val releaseKey = rootProject.file("signing.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use { load(it) } }
}

// So are the app's own keys for Last.fm. Without them the app does not offer it.
val lastFmKeys = Properties().apply {
    rootProject.file("lastfm.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "io.github.testertanim.pulsewave"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.testertanim.pulsewave"
        minSdk = 26
        targetSdk = 36
        // Version 1.2.3 has the code 10203. The update check compares both.
        versionCode = 10200
        versionName = "1.2.0"
        buildConfigField("String", "LASTFM_KEY", "\"${lastFmKeys.getProperty("key", "")}\"")
        buildConfigField("String", "LASTFM_SECRET", "\"${lastFmKeys.getProperty("secret", "")}\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Shared on purpose, so debug builds from any machine or CI update each other.
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseKey != null) {
            create("release") {
                storeFile = rootProject.file(releaseKey.getProperty("storeFile"))
                storePassword = releaseKey.getProperty("storePassword")
                keyAlias = releaseKey.getProperty("keyAlias")
                keyPassword = releaseKey.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Without the key the release builds unsigned, as it does on GitHub.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    testOptions { unitTests.isReturnDefaultValues = true }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:database"))
    implementation(project(":lyrics"))
    implementation(project(":playback"))
    implementation(project(":source:jellyfin"))
    implementation(project(":source:local"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.coil.compose)
    // Covers from the listener's own server.
    implementation(libs.coil.network.ktor)
    // Sends plays to Last.fm once there is a connection.
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.coroutines.android)
    // Writes and reads backup files.
    implementation(libs.serialization.json)
    implementation(libs.ktor.client.android)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.ktor.client.mock)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

// Writes every library that ships inside the app, for tools/check_licences.py.
tasks.register("listRuntimeLibraries") {
    val roots = listOf("debugRuntimeClasspath", "releaseRuntimeClasspath").map { name ->
        configurations.named(name).flatMap { it.incoming.resolutionResult.rootComponent }
    }
    val output = layout.buildDirectory.file("licences/runtime-libraries.txt")
    outputs.upToDateWhen { false }
    doLast {
        val seen = mutableSetOf<ResolvedComponentResult>()
        val libraries = sortedSetOf<String>()
        fun walk(component: ResolvedComponentResult) {
            if (!seen.add(component)) return
            (component.id as? ModuleComponentIdentifier)?.let {
                libraries += "${it.group}:${it.module}:${it.version}"
            }
            component.dependencies.filterIsInstance<ResolvedDependencyResult>()
                .forEach { walk(it.selected) }
        }
        roots.forEach { walk(it.get()) }
        output.get().asFile.apply {
            parentFile.mkdirs()
            writeText(libraries.joinToString("\n", postfix = "\n"))
        }
    }
}
