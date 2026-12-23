buildscript {
    dependencies {
        // Il plugin Android porta con sé un Kotlin più vecchio: questo lo allinea al compilatore Compose.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
}
