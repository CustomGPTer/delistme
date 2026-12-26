// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import uk.jj.removal.R

val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal), Font(R.font.manrope_medium, FontWeight.Medium), Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold), Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

/** Midnight blue and soft mint, with periwinkle as the quiet second colour. */
@Immutable
data class Palette(
    val dark: Boolean, val bg: Color, val bgDeep: Color, val surface: Color, val solid: Color, val border: Color,
    val text: Color, val muted: Color, val faint: Color, val mint: Color, val mintDeep: Color, val peri: Color, val onMint: Color,
    val danger: Color, val warn: Color, val glowA: Color, val glowB: Color, val bar: Color,
) { val accent: Brush get() = Brush.linearGradient(listOf(mint, mintDeep)) }

val DarkPalette = Palette(
    dark = true, bg = Color(0xFF0C1538), bgDeep = Color(0xFF060A1E), surface = Color(0x12FFFFFF), solid = Color(0xFF16204C), border = Color(0x1FFFFFFF),
    text = Color(0xFFEDF2FF), muted = Color(0xFFA6B3D8), faint = Color(0xFF8593BD), mint = Color(0xFF9FF5DA), mintDeep = Color(0xFF5CD6B5), peri = Color(0xFF93A8FF), onMint = Color(0xFF052019),
    danger = Color(0xFFFF8597), warn = Color(0xFFFFC877), glowA = Color(0x385CD6B5), glowB = Color(0x3D5B74FF), bar = Color(0xFF0A1130),
)
val LightPalette = Palette(
    dark = false, bg = Color(0xFFF5F8FE), bgDeep = Color(0xFFE7EDF9), surface = Color(0xFFFFFFFF), solid = Color(0xFFFFFFFF), border = Color(0x1A0E1A45),
    text = Color(0xFF0E1A45), muted = Color(0xFF4C5A86), faint = Color(0xFF5D6A94), mint = Color(0xFF0B7A5C), mintDeep = Color(0xFF096B63), peri = Color(0xFF4256C8), onMint = Color.White,
    danger = Color(0xFFBE2B45), warn = Color(0xFF8A5200), glowA = Color(0x2E5CD6B5), glowB = Color(0x245B74FF), bar = Color(0xFFFFFFFF),
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }
val P: Palette @Composable get() = LocalPalette.current

private fun type(p: Palette): Typography {
    fun s(w: FontWeight, size: Int, line: Int, c: Color, spacing: Double = 0.0) = TextStyle(fontFamily = Manrope, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp, color = c)
    return Typography(
        displaySmall = s(FontWeight.ExtraBold, 34, 40, p.text, -0.6), headlineMedium = s(FontWeight.ExtraBold, 28, 34, p.text, -0.5), headlineSmall = s(FontWeight.Bold, 22, 28, p.text, -0.3),
        titleLarge = s(FontWeight.Bold, 19, 25, p.text, -0.1), titleMedium = s(FontWeight.SemiBold, 16, 22, p.text), titleSmall = s(FontWeight.SemiBold, 14, 19, p.text),
        bodyLarge = s(FontWeight.Medium, 16, 24, p.text), bodyMedium = s(FontWeight.Medium, 14, 21, p.muted), bodySmall = s(FontWeight.Medium, 13, 18, p.muted),
        labelLarge = s(FontWeight.Bold, 15, 20, p.text, 0.1), labelMedium = s(FontWeight.SemiBold, 12, 16, p.text, 0.1), labelSmall = s(FontWeight.Bold, 11, 14, p.faint, 1.1),
    )
}

@Composable
fun RemovalTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = p.mint, onPrimary = p.onMint, secondary = p.peri, background = p.bg, onBackground = p.text, surface = p.solid, onSurface = p.text, surfaceVariant = p.solid, onSurfaceVariant = p.muted,
        outline = p.border, error = p.danger, surfaceContainer = p.solid, surfaceContainerHigh = p.solid, surfaceContainerHighest = p.solid, surfaceContainerLow = p.solid,
    )
    CompositionLocalProvider(LocalPalette provides p) { MaterialTheme(colorScheme = scheme, typography = type(p), content = content) }
}

/** The app's background: midnight blue with a mint and a periwinkle glow. */
@Composable
fun Backdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = P
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.bg, p.bgDeep))).drawBehind {
        fun glow(c: Color, x: Float, y: Float, r: Float) { val o = Offset(size.width * x, size.height * y); val rad = size.maxDimension * r; drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), o, rad), rad, o) }
        glow(p.glowB, 0.95f, 0.02f, 0.55f); glow(p.glowA, 0.0f, 0.42f, 0.5f)
    }, content = content)
}
