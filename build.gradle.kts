plugins {
    // Declared here (apply false) so plugin versions resolve once; modules opt in.
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.spring) apply false
    alias(libs.plugins.kotlin.jpa) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.spring.dependency.management) apply false
}

// Java 25 (LTS). Kotlin 2.3 targets at most JVM 25; keeping Java and Kotlin on the
// same target avoids the JVM-target-consistency check. Auto-provisioned via the
// foojay resolver declared in settings.gradle.kts.
val javaToolchainVersion = 25
val junitBomVersion = libs.versions.junit.get()

subprojects {
    group = "org.klavertje4.arkham"
    version = "0.1.0-SNAPSHOT"

    repositories {
        mavenCentral()
    }

    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
            jvmToolchain(javaToolchainVersion)
            compilerOptions {
                freeCompilerArgs.add("-Xjsr305=strict")
            }
        }

        dependencies {
            "testImplementation"(kotlin("test-junit5"))
            "testImplementation"(platform("org.junit:junit-bom:$junitBomVersion"))
            "testImplementation"("org.junit.jupiter:junit-jupiter")
            "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
        }

        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
            testLogging { events("passed", "skipped", "failed") }
        }
    }
}
