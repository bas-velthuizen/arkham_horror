plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

description = "Wire-format DTOs shared between app and frontend (TypeScript types generated from these)."

dependencies {
    api(project(":engine"))
    implementation(libs.kotlinx.serialization.json)
}
