package com.raaru.oreticker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ORE Ticker theme — "Obsidian & Ore", the Ore Kingdom app-module token
 * system of record (~/workspace/design-tokens/TOKENS_OF_RECORD.md §1a–1c,
 * extracted from Ore Kingdom's Theme.kt). The ticker is an ORE-family
 * surface funneling into Ore Kingdom, so it carries the same tokens:
 * deep warm-black mineral surfaces, amber as the working accent, the
 * gem cyan reserved for the motherlode moment. System font stack only.
 * No Solana marks or logos anywhere (estate non-endorsement posture).
 */

// --- Colour tokens (TOKENS_OF_RECORD §1a) ----------------------------

val OreBackground = Color(0xFF0B0A08)
val OreSurface = Color(0xFF161310)
val OreSurfaceRaised = Color(0xFF1E1913)
val OreSurfaceVariant = Color(0xFF221D16)
val OreVein = Color(0xFF2A2115)
val OreEdge = Color(0xFF2E2820)
val OreAmber = Color(0xFFF0A832)
val OreAmberBright = Color(0xFFFFB84D)
val OreBronze = Color(0xFF8A5A1B)
val OreGem = Color(0xFF37E0D8)
val OreGemDim = Color(0xFF1B4A47)
val OnOre = Color(0xFFF2EDE4)
val OnOreMuted = Color(0xFFC4BBA9)
val OnOreFaint = Color(0xFF8E8471)
val OnAccent = Color(0xFF1A1206)
val OreError = Color(0xFFFF7A72)
val OreConfirmed = Color(0xFF3ECF8E)

private val OreColors = darkColorScheme(
    primary = OreAmber,
    onPrimary = OnAccent,
    primaryContainer = OreVein,
    onPrimaryContainer = OnOre,
    secondary = OreGem,
    onSecondary = OnAccent,
    secondaryContainer = OreGemDim,
    onSecondaryContainer = OnOre,
    tertiary = OreGem,
    background = OreBackground,
    onBackground = OnOre,
    surface = OreSurface,
    onSurface = OnOre,
    surfaceVariant = OreSurfaceVariant,
    onSurfaceVariant = OnOreMuted,
    surfaceContainerLowest = OreBackground,
    surfaceContainerLow = OreSurface,
    surfaceContainer = OreSurface,
    surfaceContainerHigh = OreSurfaceRaised,
    surfaceContainerHighest = OreSurfaceVariant,
    outline = OreEdge,
    outlineVariant = OreEdge,
    error = OreError
)

// --- Typography (TOKENS_OF_RECORD §1b) -------------------------------

/** Tabular figures for every amount, price, and count (the record's rule). */
fun TextStyle.tnum(): TextStyle = copy(fontFeatureSettings = "tnum")

private val OreTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 32.sp, lineHeight = 38.sp,
        fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(
        fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default, fontSize = 11.sp, lineHeight = 14.sp,
        fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
    )
)

/** The record's labelCaps extension style (11sp bold, 1.2sp tracking). */
val LabelCaps: TextStyle
    @Composable get() = MaterialTheme.typography.labelMedium

// --- Shapes (TOKENS_OF_RECORD §1c) ------------------------------------

private val OreShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun OreTickerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OreColors,
        typography = OreTypography,
        shapes = OreShapes,
        content = content
    )
}
