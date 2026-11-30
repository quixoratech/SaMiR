package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Obsidian Glass Dark Palette
val ObsidianCanvas = Color(0xFF090C10)
val ObsidianSurface = Color(0xFF10151C)
val ObsidianGlass = Color(0xD1121820)
val ObsidianCard = Color(0xFF19222D)
val ObsidianCardElevated = Color(0xFF212C3A)
val ObsidianStroke = Color(0xFF263342)
val ObsidianTextPrimary = Color(0xFFF1F5F9)
val ObsidianTextSecondary = Color(0xFF94A3B8)
val ObsidianTextMuted = Color(0xFF64748B)

// Electric Emerald Accents (Default)
val EmeraldPrimary = Color(0xFF10B981)
val EmeraldGlow = Color(0xFF00E5A3)
val EmeraldContainer = Color(0xFF064E3B)
val EmeraldOnContainer = Color(0xFFA7F3D0)

// Secondary & Semantic Accents
val CyanPulse = Color(0xFF06B6D4)
val CyanContainer = Color(0xFF164E63)
val AmberGold = Color(0xFFF59E0B)
val CoralRed = Color(0xFFEF4444)
val RoyalIndigo = Color(0xFF6366F1)

// Light Mode Pearl Glass Palette
val PearlCanvas = Color(0xFFF4F7F9)
val PearlSurface = Color(0xFFFFFFFF)
val PearlCard = Color(0xFFEDF2F7)
val PearlStroke = Color(0xFFD5E0EA)
val PearlTextPrimary = Color(0xFF0F172A)
val PearlTextSecondary = Color(0xFF475569)

enum class AccentPreset(val label: String, val primary: Color, val glow: Color, val containerDark: Color) {
    EMERALD("Electric Emerald", EmeraldPrimary, EmeraldGlow, EmeraldContainer),
    CYAN("Cyan Pulse", CyanPulse, Color(0xFF22D3EE), CyanContainer),
    INDIGO("Royal Indigo", RoyalIndigo, Color(0xFF818CF8), Color(0xFF312E81)),
    AMBER("Amber Gold", AmberGold, Color(0xFFFBBF24), Color(0xFF78350F))
}

val AvatarPalette = listOf(
    Color(0xFF10B981),
    Color(0xFF06B6D4),
    Color(0xFF6366F1),
    Color(0xFFF59E0B),
    Color(0xFFEC4899),
    Color(0xFF14B8A6),
    Color(0xFF8B5CF6),
    Color(0xFF3B82F6)
)
