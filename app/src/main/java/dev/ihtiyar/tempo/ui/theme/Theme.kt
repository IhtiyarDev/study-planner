package dev.ihtiyar.tempo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.settings.ThemeMode

object SubjectColors {
    val Kpss = Color(0xFF2B4AD6)
    val English = Color(0xFF0E7C66)
    val Modeling = Color(0xFFBE185D)
    val Project = Color(0xFF6D3FC0)
    val Review = Color(0xFF475569)

    fun of(id: String, dark: Boolean = false): Color = when (id) {
        "kpss" -> if (dark) Color(0xFF6E86F5) else Kpss
        "english" -> if (dark) Color(0xFF2FB394) else English
        "modeling" -> if (dark) Color(0xFFEC5A9A) else Modeling
        "project" -> if (dark) Color(0xFF9F7AEA) else Project
        else -> if (dark) Color(0xFF94A3B8) else Review
    }
}

@Immutable
data class TempoColors(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val line: Color,
    val lineSoft: Color,
    val text: Color,
    val text2: Color,
    val muted: Color,
    val track: Color,
    /** Hero card (active block) — dark in both themes. */
    val hero: Color,
    val heroText: Color,
    val heroText2: Color,
    val heroTrack: Color,
    val heroBorder: Color,
    val accent: Color,
    val accentSoft: Color,
    val inverse: Color,
    val onInverse: Color,
    val warnBg: Color,
    val warnLine: Color,
    val warnText: Color,
    val warnIcon: Color,
    val success: Color,
    val danger: Color,
    val segmentBg: Color,
    val switchOff: Color,
) {
    fun subject(id: String) = SubjectColors.of(id, dark)
}

val LightColors = TempoColors(
    dark = false,
    bg = Color(0xFFF5F4EF), card = Color(0xFFFFFFFF), line = Color(0xFFE3E1D9), lineSoft = Color(0xFFEEEDE7),
    text = Color(0xFF15171C), text2 = Color(0xFF5B6070), muted = Color(0xFF9AA0AE), track = Color(0xFFE9E7E0),
    hero = Color(0xFF15171C), heroText = Color.White, heroText2 = Color(0xFFC9CCD6), heroTrack = Color(0xFF33363F),
    heroBorder = Color(0xFF4A4E59),
    accent = SubjectColors.Kpss, accentSoft = Color(0xFFEEF1FD), inverse = Color(0xFF15171C), onInverse = Color.White,
    warnBg = Color(0xFFFFF4E5), warnLine = Color(0xFFF2D3A8), warnText = Color(0xFF5A2E04), warnIcon = Color(0xFF9A4A06),
    success = Color(0xFF0E7C66), danger = Color(0xFFB42318), segmentBg = Color(0xFFE9E7E0), switchOff = Color(0xFFC9CCD6),
)

val DarkColors = TempoColors(
    dark = true,
    bg = Color(0xFF0F1115), card = Color(0xFF181B21), line = Color(0xFF2A2E37), lineSoft = Color(0xFF22252D),
    text = Color(0xFFF3F2ED), text2 = Color(0xFFA2A7B4), muted = Color(0xFF6B7180), track = Color(0xFF2A2E37),
    hero = Color(0xFF22252D), heroText = Color.White, heroText2 = Color(0xFFC9CCD6), heroTrack = Color(0xFF3A3E48),
    heroBorder = Color(0xFF4A4E59),
    accent = Color(0xFF6E86F5), accentSoft = Color(0xFF1E2645), inverse = Color(0xFFF3F2ED), onInverse = Color(0xFF15171C),
    warnBg = Color(0xFF2A1F12), warnLine = Color(0xFF5A3D17), warnText = Color(0xFFF6D6AE), warnIcon = Color(0xFFF0A65A),
    success = Color(0xFF2FB394), danger = Color(0xFFF97066), segmentBg = Color(0xFF22252D), switchOff = Color(0xFF3A3E48),
)

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

object TempoType {
    val display = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = (-0.5).sp)
    val title = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 26.sp)
    val heading = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    val number = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 30.sp)
    val section = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    val body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp)
    val bodyStrong = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    val label = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    val caption = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp)
    val overline = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.7.sp)
}

val LocalTempoColors = staticCompositionLocalOf { LightColors }

object Tempo {
    val colors: TempoColors @Composable get() = LocalTempoColors.current
}

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun TempoTheme(dark: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.accent, onPrimary = Color.White, background = c.bg, onBackground = c.text,
            surface = c.card, onSurface = c.text, surfaceVariant = c.lineSoft, onSurfaceVariant = c.text2,
            outline = c.line, surfaceContainerHigh = c.card, surfaceContainerHighest = c.card,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = Color.White, background = c.bg, onBackground = c.text,
            surface = c.card, onSurface = c.text, surfaceVariant = c.lineSoft, onSurfaceVariant = c.text2,
            outline = c.line, surfaceContainerHigh = c.card, surfaceContainerHighest = c.card,
        )
    }
    val typography = MaterialTheme.typography.let { t ->
        t.copy(
            bodyLarge = t.bodyLarge.copy(fontFamily = Inter), bodyMedium = t.bodyMedium.copy(fontFamily = Inter),
            bodySmall = t.bodySmall.copy(fontFamily = Inter), labelLarge = t.labelLarge.copy(fontFamily = Inter),
            labelMedium = t.labelMedium.copy(fontFamily = Inter), labelSmall = t.labelSmall.copy(fontFamily = Inter),
            titleLarge = t.titleLarge.copy(fontFamily = SpaceGrotesk), titleMedium = t.titleMedium.copy(fontFamily = Inter),
            headlineSmall = t.headlineSmall.copy(fontFamily = SpaceGrotesk),
        )
    }
    CompositionLocalProvider(LocalTempoColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
