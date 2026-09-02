rootProject.name = "arkhamhorror"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    // Auto-provisions the JDK matching the toolchain (see build.gradle.kts) so the
    // build is reproducible regardless of the JDK installed locally.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include(
    "engine",
    "contracts",
    "app",
)
