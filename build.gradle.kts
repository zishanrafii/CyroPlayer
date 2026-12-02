// Top-level build file
//
// NOTE (fixed): org.jetbrains.kotlin.plugin.compose does not exist for Kotlin < 2.0.0 —
// the Compose compiler only moved into the Kotlin repo (and got this Gradle plugin) starting
// with Kotlin 2.0.0. Pairing that plugin id with Kotlin 1.9.24 is what caused the
// "Plugin was not found" sync failure. Bumped the whole Kotlin/KSP toolchain to the matching
// 2.0.21 line, which is fully compatible with AGP 8.5.0 and Gradle 8.7 (set in
// gradle/wrapper/gradle-wrapper.properties).
plugins {
    id("com.android.application") version "8.5.0" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("com.google.dagger.hilt.android") version "2.51.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("com.google.devtools.ksp") version "2.0.21-1.0.27" apply false
}
