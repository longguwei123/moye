package cn.moye.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import cn.moye.app.ReaderTheme

@Immutable
data class MoyeExtraColors(
    val paperBg: Color,
    val cardBg: Color,
    val subtleSurface: Color,
    val divider: Color,
    val ink: Color,
    val mutedInk: Color,
    val accent: Color,
    val accentSoft: Color,
    val brass: Color,
    val diffAddedBg: Color,
    val diffAddedText: Color,
    val diffRemovedBg: Color,
    val diffRemovedText: Color,
    val isDark: Boolean
)

val LocalMoyeColors = staticCompositionLocalOf {
    MoyeExtraColors(
        paperBg = Color(0xFFF7F5EF),
        cardBg = Color(0xFFFFFEFA),
        subtleSurface = Color(0xFFECEFE9),
        divider = Color(0xFFE2E5DD),
        ink = Color(0xFF1D2923),
        mutedInk = Color(0xFF637069),
        accent = Color(0xFF235343),
        accentSoft = Color(0xFFE6EFEA),
        brass = Color(0xFF9C7644),
        diffAddedBg = Color(0xFFD9F2E5),
        diffAddedText = Color(0xFF145338),
        diffRemovedBg = Color(0xFFFCE0E0),
        diffRemovedText = Color(0xFF8C1D18),
        isDark = false
    )
}

fun moyePaletteFor(theme: ReaderTheme): Pair<ColorScheme, MoyeExtraColors> = when (theme) {
    ReaderTheme.PAPER -> {
        val extra = MoyeExtraColors(
            paperBg = Color(0xFFF7F5EF),
            cardBg = Color(0xFFFFFEFA),
            subtleSurface = Color(0xFFECEEE8),
            divider = Color(0xFFE1E4DC),
            ink = Color(0xFF1D2923),
            mutedInk = Color(0xFF637069),
            accent = Color(0xFF235343),
            accentSoft = Color(0xFFE5EFEA),
            brass = Color(0xFF9C7644),
            diffAddedBg = Color(0xFFD6F1E3),
            diffAddedText = Color(0xFF124D34),
            diffRemovedBg = Color(0xFFFBE0DF),
            diffRemovedText = Color(0xFF8C1D18),
            isDark = false
        )
        val scheme = lightColorScheme(
            primary = extra.accent,
            onPrimary = Color(0xFFFFFEFA),
            primaryContainer = extra.accentSoft,
            onPrimaryContainer = Color(0xFF113328),
            secondary = extra.brass,
            onSecondary = Color(0xFFFFFEFA),
            secondaryContainer = Color(0xFFF4EAD9),
            onSecondaryContainer = Color(0xFF473116),
            background = extra.paperBg,
            onBackground = extra.ink,
            surface = extra.cardBg,
            onSurface = extra.ink,
            surfaceVariant = extra.subtleSurface,
            onSurfaceVariant = extra.mutedInk,
            outline = extra.divider,
            outlineVariant = Color(0xFFECEFE8),
            error = Color(0xFFB3261E)
        )
        scheme to extra
    }

    ReaderTheme.SEPIA -> {
        val extra = MoyeExtraColors(
            paperBg = Color(0xFFF4ECDC),
            cardBg = Color(0xFFFAF4E6),
            subtleSurface = Color(0xFFEBE0CB),
            divider = Color(0xFFDFD2BA),
            ink = Color(0xFF2C2218),
            mutedInk = Color(0xFF73624F),
            accent = Color(0xFF7A4E27),
            accentSoft = Color(0xFFEDE0CE),
            brass = Color(0xFF9C6932),
            diffAddedBg = Color(0xFFD8EAD2),
            diffAddedText = Color(0xFF1E4D24),
            diffRemovedBg = Color(0xFFF6DAD4),
            diffRemovedText = Color(0xFF8C211A),
            isDark = false
        )
        val scheme = lightColorScheme(
            primary = extra.accent,
            onPrimary = Color(0xFFFFFBF4),
            primaryContainer = extra.accentSoft,
            onPrimaryContainer = Color(0xFF3E240D),
            secondary = extra.brass,
            onSecondary = Color(0xFFFFFBF4),
            secondaryContainer = Color(0xFFF1E2C8),
            onSecondaryContainer = Color(0xFF472C0E),
            background = extra.paperBg,
            onBackground = extra.ink,
            surface = extra.cardBg,
            onSurface = extra.ink,
            surfaceVariant = extra.subtleSurface,
            onSurfaceVariant = extra.mutedInk,
            outline = extra.divider,
            outlineVariant = Color(0xFFE8DCC6),
            error = Color(0xFFB3261E)
        )
        scheme to extra
    }

    ReaderTheme.SAGE -> {
        val extra = MoyeExtraColors(
            paperBg = Color(0xFFE9F0EA),
            cardBg = Color(0xFFF5FAF5),
            subtleSurface = Color(0xFFDDE7DF),
            divider = Color(0xFFCFDCD2),
            ink = Color(0xFF1B2B22),
            mutedInk = Color(0xFF566B5F),
            accent = Color(0xFF1D5C45),
            accentSoft = Color(0xFFD5E9DE),
            brass = Color(0xFF8A6D3B),
            diffAddedBg = Color(0xFFCDEBD9),
            diffAddedText = Color(0xFF0E492D),
            diffRemovedBg = Color(0xFFF8DDDC),
            diffRemovedText = Color(0xFF8C1D18),
            isDark = false
        )
        val scheme = lightColorScheme(
            primary = extra.accent,
            onPrimary = Color(0xFFF7FCF8),
            primaryContainer = extra.accentSoft,
            onPrimaryContainer = Color(0xFF0C3827),
            secondary = extra.brass,
            onSecondary = Color(0xFFF7FCF8),
            secondaryContainer = Color(0xFFECE3CF),
            onSecondaryContainer = Color(0xFF3F2E10),
            background = extra.paperBg,
            onBackground = extra.ink,
            surface = extra.cardBg,
            onSurface = extra.ink,
            surfaceVariant = extra.subtleSurface,
            onSurfaceVariant = extra.mutedInk,
            outline = extra.divider,
            outlineVariant = Color(0xFFD8E4DA),
            error = Color(0xFFB3261E)
        )
        scheme to extra
    }

    ReaderTheme.NIGHT -> {
        val extra = MoyeExtraColors(
            paperBg = Color(0xFF0E1210),
            cardBg = Color(0xFF171D1A),
            subtleSurface = Color(0xFF212925),
            divider = Color(0xFF2B3530),
            ink = Color(0xFFE3E9E5),
            mutedInk = Color(0xFF94A39B),
            accent = Color(0xFF6EC4A4),
            accentSoft = Color(0xFF1D352B),
            brass = Color(0xFFD4AD76),
            diffAddedBg = Color(0xFF1A3C2C),
            diffAddedText = Color(0xFF8EE5BC),
            diffRemovedBg = Color(0xFF421E20),
            diffRemovedText = Color(0xFFFFABA8),
            isDark = true
        )
        val scheme = darkColorScheme(
            primary = extra.accent,
            onPrimary = Color(0xFF08261B),
            primaryContainer = extra.accentSoft,
            onPrimaryContainer = Color(0xFFB7EED8),
            secondary = extra.brass,
            onSecondary = Color(0xFF2E1E06),
            secondaryContainer = Color(0xFF3B2E1B),
            onSecondaryContainer = Color(0xFFF2D8B1),
            background = extra.paperBg,
            onBackground = extra.ink,
            surface = extra.cardBg,
            onSurface = extra.ink,
            surfaceVariant = extra.subtleSurface,
            onSurfaceVariant = extra.mutedInk,
            outline = extra.divider,
            outlineVariant = Color(0xFF232C27),
            error = Color(0xFFF2B8B5)
        )
        scheme to extra
    }
}

private val MoyeTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun MoyeTheme(
    theme: ReaderTheme = ReaderTheme.PAPER,
    content: @Composable () -> Unit
) {
    val (colorScheme, extra) = moyePaletteFor(theme)
    CompositionLocalProvider(LocalMoyeColors provides extra) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MoyeTypography,
            content = content
        )
    }
}
