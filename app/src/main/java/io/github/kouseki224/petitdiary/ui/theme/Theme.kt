package io.github.kouseki224.petitdiary.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ThemeMode { SYSTEM, LIGHT, DARK }

val LocalDarkTheme = staticCompositionLocalOf { false }
val LocalThemeAccent = staticCompositionLocalOf { ThemeAccent.HEXIA }
val LocalUiStyle = staticCompositionLocalOf { UiStyle.BENTO }

@Immutable
data class DiaryTokens(
    val dark: Boolean,
    val style: UiStyle,
    val accent: ThemeAccent,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val lineStrong: Color,
    val primary: Color,
    val onPrimary: Color,
    val accentColor: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val primarySoft: Color,
    val mint: Color,
    val mintSoft: Color,
    val sky: Color,
    val skySoft: Color,
    val butter: Color,
    val butterSoft: Color,
    val lilac: Color,
    val lilacSoft: Color,
    val pink: Color,
    val pinkSoft: Color,
    val gold: Color,
    val goldSoft: Color,
    val purple: Color,
    val purpleSoft: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
    val heroHi: Color,
    val heroGlow: Color,
    val heroInk: Color,
    val stopBg: Color,
    val stopInk: Color,
    val deep: Color,
    val border: Color?,
    val danger: Color,
    val onDanger: Color,
    val errorSoft: Color,
    val onErrorSoft: Color,
    val orbA: Color,
    val orbB: Color,
    val orbC: Color,
    val titleFont: FontFamily,
    val numberFont: FontFamily,
)

private fun tokensFrom(palette: DiaryPalette): DiaryTokens {
    // 字体只跟随界面样式，友邻主题不覆盖：禾夏浮岛衬线，塔法漫游无衬线粗体
    val titleFont = if (palette.style == UiStyle.BENTO) FontFamily.Serif else FontFamily.SansSerif
    val numberFont = titleFont
    return DiaryTokens(
        dark = palette.dark,
        style = palette.style,
        accent = palette.accent,
        bg = Color(palette.bg), surface = Color(palette.surface), surface2 = Color(palette.surface2),
        ink = Color(palette.ink), muted = Color(palette.muted), line = Color(palette.line), lineStrong = Color(palette.lineStrong),
        primary = Color(palette.primary), onPrimary = Color(palette.primaryInk), onAccent = Color(palette.accentInk),
        accentColor = Color(palette.accentColor), accentSoft = Color(palette.accentSoft), primarySoft = Color(palette.primarySoft),
        mint = Color(palette.mint), mintSoft = Color(palette.mintSoft),
        sky = Color(palette.sky), skySoft = Color(palette.skySoft),
        butter = Color(palette.butter), butterSoft = Color(palette.butterSoft),
        lilac = Color(palette.lilac), lilacSoft = Color(palette.lilacSoft),
        pink = Color(palette.pink), pinkSoft = Color(palette.pinkSoft),
        gold = Color(palette.gold), goldSoft = Color(palette.goldSoft),
        purple = Color(palette.purple), purpleSoft = Color(palette.purpleSoft),
        heroStart = Color(palette.heroA), heroMid = Color(palette.heroB), heroEnd = Color(palette.heroC),
        heroHi = Color(palette.heroHi), heroGlow = Color(palette.heroGlow), heroInk = Color(palette.heroInk),
        stopBg = Color(palette.stopBg), stopInk = Color(palette.stopInk), deep = Color(palette.deep),
        border = palette.statusBorder?.let { Color(it) },
        danger = Color(palette.danger), onDanger = Color(palette.onDanger),
        errorSoft = Color(palette.errorSoft), onErrorSoft = Color(palette.onErrorSoft),
        orbA = Color(palette.orbA), orbB = Color(palette.orbB), orbC = Color(palette.orbC),
        titleFont = titleFont, numberFont = numberFont,
    )
}

private val DefaultTokens = tokensFrom(ThemePaletteResolver.resolve(ThemeAccent.HEXIA, UiStyle.BENTO, false))

val LocalDiaryTokens = staticCompositionLocalOf { DefaultTokens }

// ---------- shape language: 界面样式负责造型，友邻主题会做轻微覆盖 ----------
@Composable
fun heroShape(): RoundedCornerShape {
    val style = LocalUiStyle.current
    val accent = LocalThemeAccent.current
    return when {
        accent == ThemeAccent.MIANDUOLI -> RoundedCornerShape(26.dp)
        accent == ThemeAccent.YUNGUO -> RoundedCornerShape(if (style == UiStyle.BENTO) 30.dp else 26.dp)
        accent == ThemeAccent.AISHASHANI -> RoundedCornerShape(20.dp, 23.dp, 23.dp, 7.dp)
        accent == ThemeAccent.SAFEILI -> RoundedCornerShape(20.dp, 20.dp, 22.dp, 6.dp)
        accent == ThemeAccent.QUEKE -> RoundedCornerShape(18.dp)
        style == UiStyle.BENTO -> RoundedCornerShape(32.dp, 32.dp, 36.dp, 36.dp)
        else -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomEnd = 29.dp, bottomStart = 9.dp)
    }
}

@Composable
fun cardShape(): RoundedCornerShape {
    val style = LocalUiStyle.current
    val accent = LocalThemeAccent.current
    return when {
        accent == ThemeAccent.MIANDUOLI -> RoundedCornerShape(24.dp)
        accent == ThemeAccent.YUNGUO -> RoundedCornerShape(if (style == UiStyle.BENTO) 26.dp else 24.dp)
        accent == ThemeAccent.AISHASHANI -> RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
        accent == ThemeAccent.SAFEILI -> RoundedCornerShape(16.dp, 16.dp, 16.dp, 5.dp)
        accent == ThemeAccent.QUEKE -> RoundedCornerShape(18.dp)
        style == UiStyle.BENTO -> RoundedCornerShape(26.dp)
        else -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 22.dp, bottomStart = 6.dp)
    }
}

@Composable
fun tileShape(): RoundedCornerShape {
    val style = LocalUiStyle.current
    val accent = LocalThemeAccent.current
    return when {
        accent == ThemeAccent.MIANDUOLI -> RoundedCornerShape(22.dp)
        accent == ThemeAccent.YUNGUO -> RoundedCornerShape(24.dp)
        accent == ThemeAccent.AISHASHANI -> RoundedCornerShape(17.dp, 17.dp, 17.dp, 5.dp)
        accent == ThemeAccent.SAFEILI -> RoundedCornerShape(16.dp, 16.dp, 16.dp, 5.dp)
        accent == ThemeAccent.QUEKE -> RoundedCornerShape(16.dp)
        style == UiStyle.BENTO -> RoundedCornerShape(24.dp)
        else -> RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp, bottomEnd = 18.dp, bottomStart = 5.dp)
    }
}

@Composable
fun buttonShape(): RoundedCornerShape {
    val style = LocalUiStyle.current
    return when (style) {
        UiStyle.BENTO -> RoundedCornerShape(16.dp)
        UiStyle.PLANET -> RoundedCornerShape(12.dp)
    }
}

@Composable
fun pillShape(): RoundedCornerShape = RoundedCornerShape(50)

@Composable
fun sheetShape(): RoundedCornerShape {
    val style = LocalUiStyle.current
    return if (style == UiStyle.BENTO) RoundedCornerShape(28.dp) else RoundedCornerShape(22.dp, 22.dp, 22.dp, 10.dp)
}

@Composable
fun fieldShape(): RoundedCornerShape {
    val style = LocalUiStyle.current
    return when (style) {
        UiStyle.BENTO -> RoundedCornerShape(15.dp)
        UiStyle.PLANET -> RoundedCornerShape(12.dp, 12.dp, 12.dp, 4.dp)
    }
}

fun shapeCornerRadiusDp(style: UiStyle, hero: Boolean = false): Dp = when (style) {
    UiStyle.BENTO -> if (hero) 30.dp else 24.dp
    UiStyle.PLANET -> if (hero) 24.dp else 18.dp
}

@Composable
fun statusGradient(): Brush {
    val t = LocalDiaryTokens.current
    return Brush.linearGradient(listOf(t.heroStart, t.heroMid, t.heroEnd))
}

@Composable
fun accentDeep(): Color = LocalDiaryTokens.current.deep

@Composable
fun statusBorder(): Color? = LocalDiaryTokens.current.border

/** 供设置页与主题面板展示的主题主色（不改当前主题） */
fun accentSwatch(accent: ThemeAccent, dark: Boolean, style: UiStyle = UiStyle.BENTO): Color =
    Color(ThemePaletteResolver.resolve(accent, style, dark).primary)

@Composable
fun DiaryTheme(
    mode: ThemeMode,
    style: UiStyle = UiStyle.BENTO,
    accent: ThemeAccent = ThemeAccent.HEXIA,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = ThemePaletteResolver.resolve(accent, style, dark)
    val tokens = tokensFrom(palette)
    val scheme = if (dark) darkColorScheme(
        primary = tokens.primary, onPrimary = tokens.onPrimary,
        primaryContainer = tokens.mintSoft, onPrimaryContainer = tokens.ink,
        secondary = tokens.accentColor, onSecondary = tokens.onAccent,
        secondaryContainer = tokens.accentSoft, onSecondaryContainer = tokens.ink,
        tertiary = tokens.butter, onTertiary = Color(ThemePaletteResolver.contrastInk(palette.butter)),
        tertiaryContainer = tokens.butterSoft, onTertiaryContainer = tokens.ink,
        background = tokens.bg, onBackground = tokens.ink,
        surface = tokens.surface, onSurface = tokens.ink,
        surfaceVariant = tokens.surface2, onSurfaceVariant = tokens.muted,
        outline = tokens.line, outlineVariant = tokens.lineStrong,
        error = tokens.danger, onError = tokens.onDanger,
        errorContainer = tokens.errorSoft, onErrorContainer = tokens.onErrorSoft,
        surfaceContainer = tokens.surface, surfaceContainerHigh = tokens.surface,
        surfaceContainerHighest = tokens.surface2,
    ) else lightColorScheme(
        primary = tokens.primary, onPrimary = tokens.onPrimary,
        primaryContainer = tokens.mintSoft, onPrimaryContainer = tokens.ink,
        secondary = tokens.accentColor, onSecondary = tokens.onAccent,
        secondaryContainer = tokens.accentSoft, onSecondaryContainer = tokens.ink,
        tertiary = tokens.butter, onTertiary = Color(ThemePaletteResolver.contrastInk(palette.butter)),
        tertiaryContainer = tokens.butterSoft, onTertiaryContainer = tokens.ink,
        background = tokens.bg, onBackground = tokens.ink,
        surface = tokens.surface, onSurface = tokens.ink,
        surfaceVariant = tokens.surface2, onSurfaceVariant = tokens.muted,
        outline = tokens.line, outlineVariant = tokens.lineStrong,
        error = tokens.danger, onError = tokens.onDanger,
        errorContainer = tokens.errorSoft, onErrorContainer = tokens.onErrorSoft,
        surfaceContainer = tokens.surface, surfaceContainerHigh = tokens.surface,
        surfaceContainerHighest = tokens.surface2,
    )
    val typography = Typography(
        headlineLarge = TextStyle(fontFamily = tokens.titleFont, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold),
        headlineMedium = TextStyle(fontFamily = tokens.titleFont, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold),
        titleLarge = TextStyle(fontFamily = tokens.titleFont, fontSize = 20.sp, fontWeight = FontWeight.Bold),
        titleMedium = TextStyle(fontFamily = tokens.titleFont, fontSize = 15.sp, fontWeight = FontWeight.Bold),
        titleSmall = TextStyle(fontFamily = tokens.titleFont, fontSize = 13.sp, fontWeight = FontWeight.Bold),
        bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
        bodyMedium = TextStyle(fontSize = 13.sp),
        bodySmall = TextStyle(fontSize = 11.5.sp),
        labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
        labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold),
        labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold),
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = scheme, typography = typography) {
        CompositionLocalProvider(
            LocalDarkTheme provides dark,
            LocalThemeAccent provides accent,
            LocalUiStyle provides style,
            LocalDiaryTokens provides tokens,
            content = content,
        )
    }
}

val QualityGray = Color(0xFF98A293)
val QualityGold = Color(0xFFDD9A2B)
val QualityPurple = Color(0xFF9B6FD0)
val QualityUnknown = Color(0xFF8A9179)
