package io.github.kouseki224.petitdiary.ui.theme

import kotlin.math.pow
import kotlin.math.roundToInt

enum class UiStyle(val key: String, val label: String, val tagline: String) {
    BENTO("bento", "禾夏浮岛", "浮岛便当 · 花瓣圆角"),
    PLANET("planet", "塔法漫游", "星球漫游 · 日轮切角");

    companion object {
        fun fromKey(key: String?): UiStyle = entries.firstOrNull { it.key == key?.lowercase() } ?: BENTO
    }
}

enum class ThemeAccent(
    val key: String,
    val label: String,
    val title: String,
    val rabbitName: String,
) {
    HEXIA("hexia", "禾夏", "禾夏 · 浮岛原色", "草木绿与珊瑚橙"),
    TAFA("tafa", "塔法", "塔法 · 枫黄日落", "枫黄、麦金与橄榄绿"),
    YUNGUO("yunguo", "云果", "云果 · 果园丰收", "南瓜橙与浓叶绿"),
    MIANDUOLI("mianduoli", "绵朵莉", "绵朵莉 · 手作玩偶", "奶油粉与奶粉蓝"),
    AISHASHANI("aishashani", "艾莎莎尼", "艾莎莎尼 · 星海飞车", "樱桃红与暖星黄"),
    SAFEILI("safeili", "萨飞里", "萨飞里 · 金穗探险", "橄榄绿与提灯橙"),
    QUEKE("queke", "鹊可", "鹊可 · 蓝羽花信", "长春花蓝与藕荷紫");

    val isPlanetColor: Boolean get() = this == HEXIA || this == TAFA
    val isFriend: Boolean get() = !isPlanetColor

    val assetPath: String
        get() = when (this) {
            HEXIA -> "theme/tree_hexia.webp"
            TAFA -> "theme/tree_tafa.webp"
            YUNGUO -> "theme/avatar_yunguo.webp"
            MIANDUOLI -> "theme/avatar_mianduoli.webp"
            AISHASHANI -> "theme/avatar_aishashani.webp"
            SAFEILI -> "theme/avatar_safeili.webp"
            QUEKE -> "theme/avatar_queke.webp"
        }

    companion object {
        val planetColors: List<ThemeAccent> = listOf(HEXIA, TAFA)
        val friendThemes: List<ThemeAccent> = listOf(YUNGUO, MIANDUOLI, AISHASHANI, SAFEILI, QUEKE)

        fun fromKey(key: String?): ThemeAccent = when (key?.lowercase()) {
            "morning", "hexia" -> HEXIA
            "sunset", "tafa" -> TAFA
            "yunguo" -> YUNGUO
            "mianduoli" -> MIANDUOLI
            "aishashani" -> AISHASHANI
            "safeili" -> SAFEILI
            "queke" -> QUEKE
            else -> HEXIA
        }

        fun defaultForStyle(styleKey: String): ThemeAccent =
            if (UiStyle.fromKey(styleKey) == UiStyle.PLANET) TAFA else HEXIA
    }
}

data class ThemeBase(
    val bg: Int, val surface: Int, val ink: Int, val muted: Int,
    val primary: Int, val accent: Int, val mint: Int, val sky: Int, val butter: Int,
    val lilac: Int, val pink: Int, val gold: Int, val purple: Int,
    val heroA: Int, val heroB: Int, val heroC: Int, val heroHi: Int,
    val orbA: Int, val orbB: Int, val orbC: Int,
)

data class DiaryPalette(
    val accent: ThemeAccent,
    val style: UiStyle,
    val dark: Boolean,
    val bg: Int, val surface: Int, val surface2: Int, val ink: Int, val muted: Int,
    val line: Int, val lineStrong: Int,
    val primary: Int, val primaryInk: Int, val accentColor: Int, val accentInk: Int, val accentSoft: Int,
    val mint: Int, val mintSoft: Int, val sky: Int, val skySoft: Int,
    val butter: Int, val butterSoft: Int, val lilac: Int, val lilacSoft: Int,
    val pink: Int, val pinkSoft: Int, val gold: Int, val goldSoft: Int,
    val purple: Int, val purpleSoft: Int,
    val heroA: Int, val heroB: Int, val heroC: Int, val heroHi: Int, val heroGlow: Int, val heroInk: Int,
    val stopBg: Int, val stopInk: Int, val deep: Int, val statusBorder: Int?,
    val danger: Int, val onDanger: Int, val errorSoft: Int, val onErrorSoft: Int,
    val orbA: Int, val orbB: Int, val orbC: Int,
    val primarySoft: Int,
)

object ThemePaletteResolver {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
    private const val DARK_ANCHOR_BG = 0xFF111317.toInt()
    private const val DARK_ANCHOR_SURFACE = 0xFF1B1D22.toInt()
    private const val DARK_ANCHOR_SOFT = 0xFF191C21.toInt()

    fun baseOf(accent: ThemeAccent): ThemeBase = when (accent) {
        ThemeAccent.HEXIA -> ThemeBase(
            bg = 0xFFEFF8F2.toInt(), surface = 0xFFFFFFFF.toInt(), ink = 0xFF173229.toInt(), muted = 0xFF688177.toInt(),
            primary = 0xFF1F825C.toInt(), accent = 0xFFFF7D48.toInt(), mint = 0xFF6FD6AA.toInt(), sky = 0xFF54B4F0.toInt(),
            butter = 0xFFFFD166.toInt(), lilac = 0xFF8B7BEF.toInt(), pink = 0xFFFF8FA3.toInt(), gold = 0xFFC18A1E.toInt(),
            purple = 0xFF765DC6.toInt(), heroA = 0xFF20946B.toInt(), heroB = 0xFF187C5C.toInt(), heroC = 0xFF0F6550.toInt(),
            heroHi = 0xFFFFE08A.toInt(), orbA = 0xFF8FE3BE.toInt(), orbB = 0xFF39B185.toInt(), orbC = 0xFF1A7E5E.toInt(),
        )
        ThemeAccent.TAFA -> ThemeBase(
            bg = 0xFFFFF9EC.toInt(), surface = 0xFFFFFEF9.toInt(), ink = 0xFF3A2C1D.toInt(), muted = 0xFF85735D.toInt(),
            primary = 0xFFA36A17.toInt(), accent = 0xFFD65E29.toInt(), mint = 0xFF8EAA61.toInt(), sky = 0xFF7BAEB8.toInt(),
            butter = 0xFFFFCB5C.toInt(), lilac = 0xFFB7956A.toInt(), pink = 0xFFE59A82.toInt(), gold = 0xFFB47E1F.toInt(),
            purple = 0xFF8A6A8E.toInt(), heroA = 0xFFBE7E1C.toInt(), heroB = 0xFFA26A16.toInt(), heroC = 0xFF7E4E0F.toInt(),
            heroHi = 0xFFFFE79C.toInt(), orbA = 0xFFFFD66E.toInt(), orbB = 0xFFF0B23C.toInt(), orbC = 0xFFC07F1E.toInt(),
        )
        ThemeAccent.YUNGUO -> ThemeBase(
            bg = 0xFFFFF8ED.toInt(), surface = 0xFFFFFEFB.toInt(), ink = 0xFF3A281F.toInt(), muted = 0xFF876A5A.toInt(),
            primary = 0xFFBC4B1D.toInt(), accent = 0xFF2B8370.toInt(), mint = 0xFF9CD9C8.toInt(), sky = 0xFF7FBCC9.toInt(),
            butter = 0xFFFFC85C.toInt(), lilac = 0xFFD7A17A.toInt(), pink = 0xFFFF9A7A.toInt(), gold = 0xFFB98520.toInt(),
            purple = 0xFF8A5A62.toInt(), heroA = 0xFFD96528.toInt(), heroB = 0xFFBD4F1C.toInt(), heroC = 0xFF913511.toInt(),
            heroHi = 0xFFFFE08C.toInt(), orbA = 0xFFFFBA7E.toInt(), orbB = 0xFFEE8140.toInt(), orbC = 0xFFBB4E1F.toInt(),
        )
        ThemeAccent.MIANDUOLI -> ThemeBase(
            bg = 0xFFFFF7F8.toInt(), surface = 0xFFFFFEFE.toInt(), ink = 0xFF3B2A34.toInt(), muted = 0xFF876C7A.toInt(),
            primary = 0xFFB65673.toInt(), accent = 0xFF4F7FBE.toInt(), mint = 0xFF9ED9C5.toInt(), sky = 0xFF9BC6EE.toInt(),
            butter = 0xFFFFD982.toInt(), lilac = 0xFFB49BE8.toInt(), pink = 0xFFF3A5BA.toInt(), gold = 0xFFC4923A.toInt(),
            purple = 0xFF8B73C9.toInt(), heroA = 0xFFC96D88.toInt(), heroB = 0xFFB45672.toInt(), heroC = 0xFF913F59.toInt(),
            heroHi = 0xFFFFE8AE.toInt(), orbA = 0xFFFFC8D8.toInt(), orbB = 0xFFF093B1.toInt(), orbC = 0xFFC16488.toInt(),
        )
        ThemeAccent.AISHASHANI -> ThemeBase(
            bg = 0xFFFFF5F4.toInt(), surface = 0xFFFFFFFF.toInt(), ink = 0xFF34282B.toInt(), muted = 0xFF826B70.toInt(),
            primary = 0xFFC73854.toInt(), accent = 0xFFE0A22B.toInt(), mint = 0xFF8FD6C7.toInt(), sky = 0xFF7CB8E8.toInt(),
            butter = 0xFFFFD166.toInt(), lilac = 0xFFB59AE8.toInt(), pink = 0xFFFF7A98.toInt(), gold = 0xFFC38A24.toInt(),
            purple = 0xFF8556B8.toInt(), heroA = 0xFFDA4D67.toInt(), heroB = 0xFFC43552.toInt(), heroC = 0xFF99203A.toInt(),
            heroHi = 0xFFFFE08E.toInt(), orbA = 0xFFFFA8B8.toInt(), orbB = 0xFFEE6B85.toInt(), orbC = 0xFFBD3E5C.toInt(),
        )
        ThemeAccent.SAFEILI -> ThemeBase(
            bg = 0xFFFFF9EC.toInt(), surface = 0xFFFFFEF8.toInt(), ink = 0xFF372C1F.toInt(), muted = 0xFF806D58.toInt(),
            primary = 0xFF6E7D46.toInt(), accent = 0xFFC8842F.toInt(), mint = 0xFFB6CF9D.toInt(), sky = 0xFF8FB4B8.toInt(),
            butter = 0xFFFFD07A.toInt(), lilac = 0xFFC6AA7C.toInt(), pink = 0xFFE9B08F.toInt(), gold = 0xFFB27C27.toInt(),
            purple = 0xFF8A6B5E.toInt(), heroA = 0xFF8A7632.toInt(), heroB = 0xFF6F6530.toInt(), heroC = 0xFF574F27.toInt(),
            heroHi = 0xFFFFE390.toInt(), orbA = 0xFFF4D68B.toInt(), orbB = 0xFFC79B4B.toInt(), orbC = 0xFF8E6B2E.toInt(),
        )
        ThemeAccent.QUEKE -> ThemeBase(
            bg = 0xFFF5F8FC.toInt(), surface = 0xFFFFFFFF.toInt(), ink = 0xFF2B3448.toInt(), muted = 0xFF6D7C94.toInt(),
            primary = 0xFF5273BF.toInt(), accent = 0xFF7D64BC.toInt(), mint = 0xFF97D7D2.toInt(), sky = 0xFF8DBAEC.toInt(),
            butter = 0xFFFFE3A0.toInt(), lilac = 0xFFA995E0.toInt(), pink = 0xFFE8A4C0.toInt(), gold = 0xFFC99A44.toInt(),
            purple = 0xFF7862BA.toInt(), heroA = 0xFF5F80CC.toInt(), heroB = 0xFF4B6AB2.toInt(), heroC = 0xFF384F8F.toInt(),
            heroHi = 0xFFFFE8B4.toInt(), orbA = 0xFFB3CCFF.toInt(), orbB = 0xFF7D9BE5.toInt(), orbC = 0xFF4B69B6.toInt(),
        )
    }

    fun resolve(accent: ThemeAccent, style: UiStyle, dark: Boolean): DiaryPalette {
        val b = baseOf(accent)
        val bg = if (!dark) b.bg else mix(DARK_ANCHOR_BG, b.bg, 0.18f)
        val surface = if (!dark) b.surface else mix(DARK_ANCHOR_SURFACE, b.bg, 0.16f)
        val surface2 = if (!dark) mix(surface, bg, 0.42f) else mix(surface, WHITE, 0.055f)
        val ink = if (!dark) b.ink else mix(b.ink, WHITE, 0.90f)
        val muted = if (!dark) b.muted else mix(b.muted, WHITE, 0.34f)
        val line = if (!dark) mix(b.ink, b.bg, 0.86f) else mix(ink, bg, 0.80f)
        val lineStrong = if (!dark) mix(b.ink, b.bg, 0.74f) else mix(ink, bg, 0.68f)
        val primary = if (!dark) b.primary else mix(b.primary, WHITE, 0.28f)
        val primaryInk = if (!dark) WHITE else mix(b.primary, 0xFF0B0C0E.toInt(), 0.78f)
        val accentColor = if (!dark) b.accent else mix(b.accent, WHITE, 0.24f)
        val accentInk = contrastInk(accentColor)
        val mint = if (!dark) b.mint else mix(b.mint, WHITE, 0.20f)
        val sky = if (!dark) b.sky else mix(b.sky, WHITE, 0.20f)
        val butter = if (!dark) b.butter else mix(b.butter, WHITE, 0.18f)
        val lilac = if (!dark) b.lilac else mix(b.lilac, WHITE, 0.22f)
        val pink = if (!dark) b.pink else mix(b.pink, WHITE, 0.18f)
        val gold = if (!dark) b.gold else mix(b.gold, WHITE, 0.24f)
        val purple = if (!dark) b.purple else mix(b.purple, WHITE, 0.22f)
        fun soft(c: Int): Int = if (!dark) mix(c, WHITE, 0.82f) else mix(c, DARK_ANCHOR_SOFT, 0.80f)
        val accentSoft = soft(accentColor)
        val mintSoft = soft(mint)
        val skySoft = soft(sky)
        val butterSoft = soft(butter)
        val lilacSoft = soft(lilac)
        val pinkSoft = soft(pink)
        val goldSoft = soft(gold)
        val purpleSoft = soft(purple)
        val primarySoft = soft(primary)
        val heroA = if (!dark) b.heroA else mix(b.heroA, BLACK, 0.16f)
        val heroB = if (!dark) b.heroB else mix(b.heroB, BLACK, 0.18f)
        val heroC = if (!dark) b.heroC else mix(b.heroC, BLACK, 0.22f)
        val heroHi = if (!dark) b.heroHi else mix(b.heroHi, WHITE, 0.06f)
        val heroGlow = withAlpha(heroHi, if (!dark) 0.42f else 0.24f)
        val stopBg = if (!dark) mix(b.heroHi, WHITE, 0.62f) else mix(b.heroHi, WHITE, 0.58f)
        val stopInk = if (!dark) mix(b.heroC, BLACK, 0.10f) else mix(b.heroC, BLACK, 0.28f)
        val deep = mix(b.heroC, BLACK, if (!dark) 0.08f else 0.25f)
        val orbA = if (!dark) b.orbA else mix(b.orbA, BLACK, 0.20f)
        val orbB = if (!dark) b.orbB else mix(b.orbB, BLACK, 0.22f)
        val orbC = if (!dark) b.orbC else mix(b.orbC, BLACK, 0.28f)
        val danger = if (!dark) 0xFFCF5B47.toInt() else 0xFFFF7A6B.toInt()
        val statusBorder = if (dark || style == UiStyle.PLANET) withAlpha(primary, if (dark) 0.36f else 0.22f) else null
        return DiaryPalette(
            accent = accent, style = style, dark = dark,
            bg = bg, surface = surface, surface2 = surface2, ink = ink, muted = muted,
            line = line, lineStrong = lineStrong,
            primary = primary, primaryInk = primaryInk, accentColor = accentColor, accentInk = accentInk,
            accentSoft = accentSoft, mint = mint, mintSoft = mintSoft, sky = sky, skySoft = skySoft,
            butter = butter, butterSoft = butterSoft, lilac = lilac, lilacSoft = lilacSoft,
            pink = pink, pinkSoft = pinkSoft, gold = gold, goldSoft = goldSoft,
            purple = purple, purpleSoft = purpleSoft,
            heroA = heroA, heroB = heroB, heroC = heroC, heroHi = heroHi, heroGlow = heroGlow, heroInk = WHITE,
            stopBg = stopBg, stopInk = stopInk, deep = deep, statusBorder = statusBorder,
            danger = danger, onDanger = WHITE,
            errorSoft = if (!dark) 0xFFFBDBD4.toInt() else 0xFF4A1712.toInt(),
            onErrorSoft = if (!dark) 0xFF5C1D12.toInt() else 0xFFFFDAD4.toInt(),
            orbA = orbA, orbB = orbB, orbC = orbC, primarySoft = primarySoft,
        )
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val ar = (a ushr 16) and 0xFF; val ag = (a ushr 8) and 0xFF; val ab = a and 0xFF
        val br = (b ushr 16) and 0xFF; val bg = (b ushr 8) and 0xFF; val bb = b and 0xFF
        val r = (ar + (br - ar) * k).roundToInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * k).roundToInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * k).roundToInt().coerceIn(0, 255)
        return 0xFF000000.toInt() or (r shl 16) or (g shl 8) or bl
    }

    fun withAlpha(c: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt() and 0xFF
        return (c and 0x00FFFFFF) or (a shl 24)
    }

    fun contrastInk(bg: Int): Int {
        val r = ((bg ushr 16) and 0xFF) / 255.0
        val g = ((bg ushr 8) and 0xFF) / 255.0
        val b = (bg and 0xFF) / 255.0
        fun f(v: Double) = if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        val lum = 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)
        return if (lum > 0.52) 0xFF2A1F16.toInt() else WHITE
    }
}
