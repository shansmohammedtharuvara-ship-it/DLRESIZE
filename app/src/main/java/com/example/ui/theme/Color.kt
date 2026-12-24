package com.example.ui.theme

import androidx.compose.ui.graphics.Color

data class PaletteOption(
    val id: String,
    val label: String,
    val seed: Color,
    val secondary: Color,
    val tertiary: Color
)

val PresetPalettes: List<PaletteOption> = listOf(
    PaletteOption("lime", "Lime Leaf", Color(0xFF9EE83B), Color(0xFF6B8BFF), Color(0xFF3FD0B0)),
    PaletteOption("indigo", "Royal Cobalt", Color(0xFF7B9BFF), Color(0xFFB99BFF), Color(0xFF4CC9F0)),
    PaletteOption("red", "Signal Red", Color(0xFFFF453A), Color(0xFFFFB4A2), Color(0xFFF6C28B)),
    PaletteOption("crimson", "Crimson", Color(0xFFB52232), Color(0xFFD97C86), Color(0xFFE5C199)),
    PaletteOption("amber", "Warm Amber", Color(0xFFC26A18), Color(0xFFE6A96E), Color(0xFFD7C8A3)),
    PaletteOption("orange", "Citrus", Color(0xFFFF881B), Color(0xFFFFBD72), Color(0xFFBDE076)),
    PaletteOption("yellow", "Sunbeam", Color(0xFFF2DE3E), Color(0xFF6FD3C4), Color(0xFFB6C67C)),
    PaletteOption("teal", "Deep Teal", Color(0xFF2EC4B6), Color(0xFF6BA6FF), Color(0xFFA0E870)),
    PaletteOption("violet", "Soft Violet", Color(0xFFB69DF8), Color(0xFF79A6FF), Color(0xFF7BE3C7))
)

val EmojiColorMap: Map<String, Color> = linkedMapOf(
    "🌿" to Color(0xFF9EE83B),
    "💎" to Color(0xFF5D9BFF),
    "🔥" to Color(0xFFFF7A2F),
    "🌸" to Color(0xFFF083B8),
    "🌊" to Color(0xFF28B8C8),
    "⚡" to Color(0xFFEAD43A),
    "🍇" to Color(0xFFB084F5),
    "🍒" to Color(0xFFE04858)
)

// Core semantic status & studio colors
val StandardRoyalBlueColor = Color(0xFF0047AB)
val VividRoyalBlueColor = Color(0xFF1D56C9)
val VerifiedGreen = Color(0xFF6CE065)
val WarningAmber = Color(0xFFFFB74D)
val ErrorTerracotta = Color(0xFFA64112)
val SparkleGold = Color(0xFFFFCE3B)

// Neutral base tones matching the dark charcoal screenshots
val DarkBgBase = Color(0xFF141512)
val DarkSurfaceBase = Color(0xFF1A1B18)
val DarkCardBase = Color(0xFF222420)
val DarkCardHighBase = Color(0xFF2B2E29)
val DarkHeaderBase = Color(0xFF272926)
val AmoledBlack = Color(0xFF000000)
val AmoledCard = Color(0xFF101110)
val AmoledCardHigh = Color(0xFF181A18)

val CharcoalTextPrimary = Color(0xFFECEFE8)
val CharcoalTextMuted = Color(0xFF9AA195)
