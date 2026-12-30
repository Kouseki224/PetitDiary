package io.github.kouseki224.petitdiary.recognition

import kotlin.math.max
import kotlin.math.min

data class ToastVisualMetrics(
    val score: Float,
    val whitePx: Int,
    val darkRatio: Float,
    val likelyToast: Boolean,
)

// 被动吐司视觉评估：只看裁剪区左侧弹窗槽位内的亮字/暗底比例，<0.2ms。
// 仅作为候选帧质量与调试参考，不作为硬门禁，避免非常规分辨率/背景导致漏识别。
fun analyzeToastVisual(pixels: IntArray, w: Int, h: Int): ToastVisualMetrics {
    if (w <= 0 || h <= 0 || pixels.size < w * h) return ToastVisualMetrics(0f, 0, 0f, false)
    val xEnd = (w * 0.58f).toInt().coerceIn(1, w)
    val yStart = (h * 0.16f).toInt().coerceIn(0, h - 1)
    val yEnd = (h * 0.84f).toInt().coerceIn(yStart + 1, h)
    val step = max(2, min(w, h) / 140)
    var whitePx = 0
    var darkPx = 0
    var total = 0
    var y = yStart
    while (y < yEnd) {
        val rowBase = y * w
        var x = 0
        while (x < xEnd) {
            val p = pixels[rowBase + x]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val sat = if (mx == 0) 0 else (mx - mn) * 255 / mx
            if (mx >= 200 && sat <= 65) whitePx++
            else if (mx <= 125) darkPx++
            total++
            x += step
        }
        y += step
    }
    if (total <= 0) return ToastVisualMetrics(0f, 0, 0f, false)
    val whiteRatio = whitePx.toFloat() / total
    val darkRatio = darkPx.toFloat() / total
    val likely = whitePx >= 10 && whiteRatio >= 0.001f && whiteRatio <= 0.45f && darkRatio >= 0.10f
    val score = if (whitePx >= 8 && whiteRatio <= 0.5f && darkRatio >= 0.06f) {
        min(whitePx, 260).toFloat() * (1f + darkRatio)
    } else 0f
    return ToastVisualMetrics(score, whitePx, darkRatio, likely)
}

data class RowToastVisual(
    val badgeContrast: Float,
    val badgeOk: Boolean,
    val darkRatio: Float,
    val whiteRatio: Float,
    val strong: Boolean,
)

// 行级吐司视觉证据：左侧圆形徽章对比 + 文本/徽章区域的暗底胶囊占比 + 亮字占比。
// 仅用于待确认准入与好友播报辅助判断；背景场景文字缺少圆形徽章/暗底胶囊组合。
fun analyzeRowToastVisual(pixels: IntArray, w: Int, h: Int, row: List<LineBox>?): RowToastVisual {
    if (row.isNullOrEmpty() || w <= 0 || h <= 0 || pixels.size < w * h) {
        return RowToastVisual(-999f, false, 0f, 0f, false)
    }
    val rh = row.map { it.height }.average().let { if (it.isNaN()) 0.0 else it }.toFloat().coerceAtLeast(4f)
    val left = row.minOf { it.left }
    val right = row.maxOf { it.right }
    val cy = row.map { it.cy }.average().let { if (it.isNaN()) 0.0 else it }.toFloat()
    var bestContrast = -999f
    val offsets = floatArrayOf(0f, -0.20f, 0.20f)
    // OCR 行框高度在不同引擎下可能略小/略大，按徽章尺度容差搜索
    for (fs in floatArrayOf(0.85f, 1.0f, 1.2f)) {
        val br = rh * fs
        val cx = left - 1.19f * br
        val icy = cy - 0.10f * br
        for (dx in offsets) {
            for (dy in offsets) {
                val c = badgeContrastAt(pixels, w, h, cx + dx * br, icy + dy * br, br, 120f)
                if (c > bestContrast) bestContrast = c
            }
        }
    }
    val badgeOk = bestContrast >= 36f
    val x0 = (left - 2.45f * rh).toInt().coerceIn(0, w - 1)
    val x1 = (right + 0.6f * rh).toInt().coerceIn(x0 + 1, w)
    val y0 = (cy - 0.95f * rh).toInt().coerceIn(0, h - 1)
    val y1 = (cy + 0.95f * rh).toInt().coerceIn(y0 + 1, h)
    val step = max(1, (min(w, h) / 260).coerceAtLeast(1))
    var total = 0
    var dark = 0
    var white = 0
    var y = y0
    while (y < y1) {
        val rowBase = y * w
        var x = x0
        while (x < x1) {
            val p = pixels[rowBase + x]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val sat = if (mx == 0) 0 else (mx - mn) * 255 / mx
            if (mx >= 200 && sat <= 65) white++
            if (mx <= 135) dark++
            total++
            x += step
        }
        y += step
    }
    if (total <= 0) return RowToastVisual(bestContrast, badgeOk, 0f, 0f, false)
    val darkRatio = dark.toFloat() / total
    val whiteRatio = white.toFloat() / total
    val strong = badgeOk && darkRatio >= 0.32f && whiteRatio >= 0.022f
    return RowToastVisual(bestContrast, badgeOk, darkRatio, whiteRatio, strong)
}

// 好友吐司像素特征：
// 主行白字整体上移、下方白字很少，同时下方左侧存在较暗的灰色昵称副行像素。
fun rowLooksLikeFriendToast(pixels: IntArray, w: Int, h: Int, row: List<LineBox>?): Boolean {
    if (row.isNullOrEmpty() || w <= 0 || h <= 0 || pixels.size < w * h) return false
    val rh = row.map { it.height }.average().let { if (it.isNaN()) 0.0 else it }.toFloat().coerceAtLeast(4f)
    val left = row.minOf { it.left }
    val right = row.maxOf { it.right }
    val cy = row.map { it.cy }.average().let { if (it.isNaN()) 0.0 else it }.toFloat()
    val x0 = (left - 0.6f * rh).toInt().coerceIn(0, w - 1)
    val x1 = (right + 0.6f * rh).toInt().coerceIn(x0 + 1, w)
    val y0 = (cy - 1.3f * rh).toInt().coerceIn(0, h - 1)
    val y1 = (cy + 2.0f * rh).toInt().coerceIn(y0 + 1, h)
    val subY0 = (cy + 0.28f * rh).toInt()
    val subY1 = (cy + 1.05f * rh).toInt().coerceIn(subY0, h)
    var white = 0
    var whiteSumY = 0
    var upperWhite = 0
    var lowerWhite = 0
    var graySub = 0
    var grayTotal = 0
    val lowerThreshold = cy + 0.22f * rh
    val upperThreshold = cy - 0.20f * rh
    for (y in y0 until y1) {
        val rowBase = y * w
        for (x in x0 until x1) {
            val p = pixels[rowBase + x]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val sat = if (mx == 0) 0 else (mx - mn) * 255 / mx
            if (mx >= 205 && sat <= 55) {
                white++
                whiteSumY += y
                if (y <= upperThreshold) upperWhite++
                if (y >= lowerThreshold) lowerWhite++
            }
            if (y in subY0 until subY1) {
                grayTotal++
                if (sat <= 65 && mx in 95..215) graySub++
            }
        }
    }
    if (white < max(10, (rh * rh * 0.10f).toInt())) return false
    val meanY = whiteSumY.toFloat() / white
    val shiftedUp = meanY <= cy - 0.12f * rh
    if (!shiftedUp) return false
    if (upperWhite < white * 0.42f) return false
    if (lowerWhite > max(rh * 0.8f, white * 0.10f)) return false
    if (grayTotal <= 0) return false
    val grayRatio = graySub.toFloat() / grayTotal
    return grayRatio >= 0.035f && graySub >= max(6, (rh * 0.6f).toInt())
}

private fun badgeContrastAt(
    pixels: IntArray,
    w: Int,
    h: Int,
    cx: Float,
    cy: Float,
    rh: Float,
    minInnerLuma: Float = 110f,
): Float {
    val innerR = rh * 0.45f
    val ringR0 = rh * 0.62f
    val ringR1 = rh * 1.0f
    val x0 = (cx - ringR1).toInt().coerceIn(0, w - 1)
    val x1 = (cx + ringR1).toInt().coerceIn(0, w - 1)
    val y0 = (cy - ringR1).toInt().coerceIn(0, h - 1)
    val y1 = (cy + ringR1).toInt().coerceIn(0, h - 1)
    if (x1 - x0 < 3 || y1 - y0 < 3) return -999f
    var innerSum = 0f
    var innerN = 0
    var ringSum = 0f
    var ringN = 0
    for (y in y0..y1) {
        val rowBase = y * w
        val dy = y - cy
        for (x in x0..x1) {
            val dx = x - cx
            val d = kotlin.math.sqrt(dx * dx + dy * dy)
            if (d <= ringR1) {
                val p = pixels[rowBase + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val luma = max(r, max(g, b)).toFloat()
                if (d < innerR) {
                    innerSum += luma
                    innerN++
                } else if (d in ringR0..ringR1) {
                    ringSum += luma
                    ringN++
                }
            }
        }
    }
    if (innerN < 4 || ringN < 8) return -999f
    val innerMean = innerSum / innerN
    val ringMean = ringSum / ringN
    if (innerMean < minInnerLuma) return -999f
    return innerMean - ringMean
}
