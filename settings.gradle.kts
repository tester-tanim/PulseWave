pluginManagement {
    buildscript {
        repositories {
            google()
            mavenCentral()
        }
        dependencies {
            // The R8 that comes with this Android plugin cannot read Kotlin 2.3:
            // https://developer.android.com/build/kotlin-support
            classpath("com.android.tools:r8:8.13.19")
        }
    }
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PulseWave"

include(":app")
include(":core:model")
include(":core:database")
include(":lyrics")
include(":playback")
include(":source:jellyfin")
include(":source:local")
