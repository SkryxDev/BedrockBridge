buildscript {
    dependencies {
        // The Android plugin brings an older Kotlin with it: this aligns it with the Compose compiler.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
}
