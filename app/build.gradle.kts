plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.rafi.cyroplayer"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.rafi.cyroplayer"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
            "-opt-in=androidx.media3.common.util.UnstableApi"
        )
    }
}

dependencies {
    // Core / Compose
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")

    // Media3 (ExoPlayer) — playback engine
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-session:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")
    // Real-time video color adjustment (brightness/contrast/saturation/hue) during playback
    implementation("androidx.media3:media3-effect:1.3.1")
    // Streaming protocols — HLS (.m3u8), DASH (.mpd), and RTSP. Plain HTTP(S)/WebDAV is
    // already covered by media3-exoplayer's built-in DefaultHttpDataSource.
    implementation("androidx.media3:media3-exoplayer-hls:1.3.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.3.1")
    implementation("androidx.media3:media3-exoplayer-rtsp:1.3.1")
    implementation("androidx.media3:media3-datasource:1.3.1")

    // SMB/CIFS network shares — no official Media3 module, jcifs-ng is the standard
    // maintained client for this on Android.
    implementation("eu.agno3.jcifs:jcifs-ng:2.1.10")

    // DLNA/UPnP ContentDirectory Browse (SOAP-over-HTTP) requests.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Room — local DB
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Hilt — DI
    implementation("com.google.dagger:hilt-android:2.51.1")
    ksp("com.google.dagger:hilt-compiler:2.51.1")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    // Biometric — App Lock (fingerprint/face unlock alongside PIN)
    implementation("androidx.biometric:biometric:1.2.0-alpha05")
    // BiometricPrompt requires a FragmentActivity — MainActivity extends it for this reason.
    implementation("androidx.fragment:fragment-ktx:1.8.1")

    // Coil — image/thumbnail loading (coil-video adds video-frame decoding for video thumbnails)
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("io.coil-kt:coil-video:2.6.0")

    // ---- Phase 5 — UI polish & extra features ----

    // DataStore (Preferences) — theme/customization/notification settings. Chosen over
    // SharedPreferences for the new settings surface so reads are Flow-based and observed
    // reactively by Compose (theme changes apply instantly, no restart needed).
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Media3 Transformer — trim & format-convert audio/video natively (hardware-accelerated,
    // actively maintained by Google). Deliberately NOT using ffmpeg-kit: that project was
    // archived/discontinued and is no longer a safe dependency to build on in 2026.
    implementation("androidx.media3:media3-transformer:1.3.1")
    implementation("androidx.media3:media3-muxer:1.3.1")

    // Glance — Jetpack Compose-style API for the home screen widget (play/pause/next/prev).
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")

    // WorkManager — used by the widget action bridge to talk to PlaybackService reliably
    // even if the process hosting the widget click is short-lived.
    implementation("androidx.work:work-runtime-ktx:2.9.1")
}
