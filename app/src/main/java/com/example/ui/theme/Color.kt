package com.example.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

enum class PandaThemeMode(val label: String) {
    CLARO("Claro"),
    OSCURO("Oscuro"),
    LOGO("Defecto"),
}

// Colores de la interfaz respaldados por estado: al cambiar el modo
// se reasignan y Compose recompone las pantallas que los leen.
var SlateNavyTopBar by mutableStateOf(Color(0xFF38527D))
    private set
var SlateNavyDark by mutableStateOf(Color(0xFF283C5E))
    private set
var PureWhiteBg by mutableStateOf(Color(0xFFFFFFFF))
    private set
var SoftGridSurface by mutableStateOf(Color(0xFFF8FAFC))
    private set
var HairlineGridBorder by mutableStateOf(Color(0xFFEEF1F6))
    private set
var DividerSlate by mutableStateOf(Color(0xFFE2E8F0))
    private set
var InkPrimary by mutableStateOf(Color(0xFF1E293B))
    private set
var InkSecondary by mutableStateOf(Color(0xFF64748B))
    private set
var PandaBlueAccent by mutableStateOf(Color(0xFF2563EB))
    private set

val PandaCyanAccent = Color(0xFF22D3EE)
val PandaAmberAccent = Color(0xFFF59E0B)
val PandaCoralAccent = Color(0xFFF43F5E)
val PandaJadeAccent = Color(0xFF10B981)

fun applyPandaThemeMode(mode: PandaThemeMode) {
    when (mode) {
        PandaThemeMode.CLARO -> {
            SlateNavyTopBar = Color(0xFF38527D)
            SlateNavyDark = Color(0xFF283C5E)
            PureWhiteBg = Color(0xFFFFFFFF)
            SoftGridSurface = Color(0xFFF8FAFC)
            HairlineGridBorder = Color(0xFFEEF1F6)
            DividerSlate = Color(0xFFE2E8F0)
            InkPrimary = Color(0xFF1E293B)
            InkSecondary = Color(0xFF64748B)
            PandaBlueAccent = Color(0xFF2563EB)
        }
        PandaThemeMode.OSCURO -> {
            SlateNavyTopBar = Color(0xFF1E293B)
            SlateNavyDark = Color(0xFF0F172A)
            PureWhiteBg = Color(0xFF111827)
            SoftGridSurface = Color(0xFF1F2937)
            HairlineGridBorder = Color(0xFF273449)
            DividerSlate = Color(0xFF334155)
            InkPrimary = Color(0xFFF1F5F9)
            InkSecondary = Color(0xFF94A3B8)
            PandaBlueAccent = Color(0xFF60A5FA)
        }
        PandaThemeMode.LOGO -> {
            // Colores del logo oficial: negro azulado/morado, morado
            // neon y cian.
            SlateNavyTopBar = Color(0xFF150A2E)
            SlateNavyDark = Color(0xFF0B0618)
            PureWhiteBg = Color(0xFF0B0618)
            SoftGridSurface = Color(0xFF1B0F38)
            HairlineGridBorder = Color(0xFF2E1A5E)
            DividerSlate = Color(0xFF3B2178)
            InkPrimary = Color(0xFFF5F0FF)
            InkSecondary = Color(0xFFB9A8E8)
            PandaBlueAccent = Color(0xFFB400FF)
        }
    }
}

val CloneBadgePalette: List<Long> = listOf(
    0xFF22D3EE, // Cyan
    0xFFF59E0B, // Amber
    0xFF10B981, // Emerald
    0xFF2563EB, // Royal Blue
    0xFFA855F7, // Violet
    0xFFF43F5E, // Coral
)
