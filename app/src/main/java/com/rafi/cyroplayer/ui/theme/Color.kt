package com.rafi.cyroplayer.ui.theme

import androidx.compose.ui.graphics.Color

// Core palette ("Dark" theme) — deep ink surfaces with a vivid electric-cyan signature.
// High-contrast controls remain legible without relying on oversized saturated surfaces.
val Charcoal = Color(0xFF0D1118)       // background
val CharcoalElevated = Color(0xFF171F2B) // cards / surfaces
val Amber = Color(0xFF00D9FF)          // signature accent — play button, active states
val AmberDim = Color(0xFF087F98)       // secondary accent / borders
val Cream = Color(0xFFF1F6FA)          // primary text on dark
val CreamMuted = Color(0xFF9AAAB8)     // secondary text
val Rust = Color(0xFFB5533C)           // error / destructive
val Teal = Color(0xFF3A6B69)           // subtle secondary accent (used sparingly, e.g. video tab)

// ---- AMOLED — true black for battery savings on OLED screens + max contrast ----
val AmoledBlack = Color(0xFF000000)
val AmoledSurface = Color(0xFF0A0A0A)
val AmoledOutline = Color(0xFF2A2A2A)

// ---- Gold Luxury — black + metallic gold, high-end "premium" mood ----
val LuxuryBlack = Color(0xFF0B0B0C)
val LuxurySurface = Color(0xFF17140F)
val Gold = Color(0xFFD4AF37)
val GoldDim = Color(0xFF8C7327)
val LuxuryCream = Color(0xFFF3E9CF)

// ---- Glass — translucent surfaces over a soft gradient backdrop ----
// Alpha is baked into these so Material3 surfaces read as frosted panels; paired with
// Modifier.glassPanel() (Theme.kt) which adds a real blur on API 31+.
val GlassBackdropStart = Color(0xFF1B1E2E)
val GlassBackdropEnd = Color(0xFF2E2440)
val GlassSurface = Color(0x33FFFFFF)      // 20% white — frosted card fill
val GlassOutline = Color(0x59FFFFFF)      // 35% white — hairline borders
val GlassAccent = Color(0xFF8FD8FF)       // icy blue accent
val GlassText = Color(0xFFF2F5FF)

// ---- Neon — near-black with vivid magenta/cyan glow, cyberpunk mood ----
val NeonBlack = Color(0xFF0A0014)
val NeonSurface = Color(0xFF160826)
val NeonMagenta = Color(0xFFFF2E9A)
val NeonCyan = Color(0xFF00E5FF)
val NeonText = Color(0xFFEAF0FF)
