package io.github.kouseki224.petitdiary.util

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.toArgb
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.ui.theme.DiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import kotlin.math.roundToInt

@Immutable
data class RadiantAccent(
    val accent: Int,
    val accent2: Int,
    val soft: Int,
    val glow: Int,
    val rim: Int,
)

@Immutable
data class RadiantCardPalette(
    val dark: Boolean,
    val surface: Int,
    val surface2: Int,
    val ink: Int,
    val muted: Int,
    val line: Int,
    val pinkSoft: Int,
    val lilacSoft: Int,
    val skySoft: Int,
    val bento: Boolean,
)

fun radiantAccent(quality: String?, dark: Boolean): RadiantAccent {
    return when (quality) {
        Quality.GOLD -> if (dark) {
            RadiantAccent(0xFFF3C762.toInt(), 0xFFE0B14A.toInt(), 0xFF3D321B.toInt(), 0x42F3C762, 0x70F3C762)
        } else {
            RadiantAccent(0xFF9A6410.toInt(), 0xFFD9A33A.toInt(), 0xFFFFF0CC.toInt(), 0x57FFC450, 0x85C18A1E.toInt())
        }
        Quality.PURPLE -> if (dark) {
            RadiantAccent(0xFFCAB8FF.toInt(), 0xFFA590E8.toInt(), 0xFF2E2947.toInt(), 0x38B4A0FF, 0x6BCAB8FF)
        } else {
            RadiantAccent(0xFF6E55BC.toInt(), 0xFFA590E8.toInt(), 0xFFEEE8FC.toInt(), 0x3D7359C2, 0x707359C2)
        }
        else -> if (dark) {
            RadiantAccent(0xFF7ED9C2.toInt(), 0xFF5FB39F.toInt(), 0xFF1E3A34.toInt(), 0x337ED9C2, 0x667ED9C2)
        } else {
            RadiantAccent(0xFF2A8370.toInt(), 0xFF5FB39F.toInt(), 0xFFE4F4EF.toInt(), 0x3848AA96, 0x6B2E8C78)
        }
    }
}

fun mixArgb(first: Int, second: Int, firstWeight: Float): Int {
    val w = firstWeight.coerceIn(0f, 1f)
    val inv = 1f - w
    val a = (((first ushr 24) and 0xFF) * w + ((second ushr 24) and 0xFF) * inv).roundToInt()
    val r = (((first shr 16) and 0xFF) * w + ((second shr 16) and 0xFF) * inv).roundToInt()
    val g = (((first shr 8) and 0xFF) * w + ((second shr 8) and 0xFF) * inv).roundToInt()
    val b = ((first and 0xFF) * w + (second and 0xFF) * inv).roundToInt()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

fun RadiantAccent.softFoil(surface: Int): Int = mixArgb(soft, surface, 0.74f)

fun RadiantCardPalette.accentFor(species: Species): RadiantAccent =
    radiantAccent(species.quality, dark)

// 对低分辨率环境氛围图做可分离盒式模糊（3 次近似高斯），避免直接放大出块状锯齿
fun boxBlurArgb(pixels: IntArray, w: Int, h: Int, radius: Int) {
    if (radius <= 0 || w <= 0 || h <= 0 || pixels.size < w * h) return
    val temp = IntArray(w * h)
    val win = radius * 2 + 1
    for (y in 0 until h) {
        val row = y * w
        var sa = 0
        var sr = 0
        var sg = 0
        var sb = 0
        for (i in -radius..radius) {
            val p = pixels[row + i.coerceIn(0, w - 1)]
            sa += (p ushr 24) and 0xFF
            sr += (p shr 16) and 0xFF
            sg += (p shr 8) and 0xFF
            sb += p and 0xFF
        }
        for (x in 0 until w) {
            temp[row + x] = ((sa / win) shl 24) or ((sr / win) shl 16) or ((sg / win) shl 8) or (sb / win)
            val pOut = pixels[row + (x - radius).coerceIn(0, w - 1)]
            val pIn = pixels[row + (x + radius + 1).coerceIn(0, w - 1)]
            sa += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
            sr += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
            sg += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
            sb += (pIn and 0xFF) - (pOut and 0xFF)
        }
    }
    for (x in 0 until w) {
        var sa = 0
        var sr = 0
        var sg = 0
        var sb = 0
        for (i in -radius..radius) {
            val p = temp[i.coerceIn(0, h - 1) * w + x]
            sa += (p ushr 24) and 0xFF
            sr += (p shr 16) and 0xFF
            sg += (p shr 8) and 0xFF
            sb += p and 0xFF
        }
        for (y in 0 until h) {
            pixels[y * w + x] = ((sa / win) shl 24) or ((sr / win) shl 16) or ((sg / win) shl 8) or (sb / win)
            val pOut = temp[(y - radius).coerceIn(0, h - 1) * w + x]
            val pIn = temp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
            sa += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
            sr += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
            sg += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
            sb += (pIn and 0xFF) - (pOut and 0xFF)
        }
    }
}

fun radiantQualityLabel(species: Species): String =
    "${Quality.label(species.quality ?: Quality.UNKNOWN)}品质"

fun radiantSerial(species: Species): String =
    "NO.${species.id.takeLast(3).padStart(3, '0')}"

fun DiaryTokens.toRadiantCardPalette(): RadiantCardPalette = RadiantCardPalette(
    dark = dark,
    surface = surface.toArgb(),
    surface2 = surface2.toArgb(),
    ink = ink.toArgb(),
    muted = muted.toArgb(),
    line = line.toArgb(),
    pinkSoft = pinkSoft.toArgb(),
    lilacSoft = lilacSoft.toArgb(),
    skySoft = skySoft.toArgb(),
    bento = style == UiStyle.BENTO,
)
