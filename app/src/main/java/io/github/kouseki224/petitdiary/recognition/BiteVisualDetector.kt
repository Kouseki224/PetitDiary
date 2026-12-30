package io.github.kouseki224.petitdiary.recognition

import android.media.Image
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

// 鱼漂咬钩黄钩气泡视觉检测（网格连通域 + 暖棕钩核/亮金包络形态校验）。
// 只用于钓鱼/自动模式下的等咬提示与提高收线后采集帧率，未命中或模型不可用时完全回落原链路。
data class BiteVisualResult(
    val detected: Boolean,
    val confidence: Float,
)

object BiteVisualDetector {
    private const val MIN_BRIGHT_CELLS_BASE = 4
    private const val MIN_DIM_CELLS_BASE = 2.5

    private fun isBrightGold(r: Int, g: Int, b: Int): Boolean =
        r >= 198 && g >= 150 && (r - b) >= 62 && (g - b) >= 34 && (r - g) <= 78 && (g - r) <= 20

    private fun isDimGold(r: Int, g: Int, b: Int): Boolean =
        r >= 142 && g >= 105 && (r - b) >= 44 && (g - b) >= 20 && (r - g) <= 72 && (g - r) <= 20

    private fun isGlareGold(r: Int, g: Int, b: Int): Boolean =
        r >= 205 && g >= 180 && (r - b) >= 34 && (g - b) >= 20 && (r - g) <= 55 && (g - r) <= 18

    private fun isSplash(r: Int, g: Int, b: Int): Boolean {
        val mn = minOf(r, g, b)
        val mx = maxOf(r, g, b)
        if (mn >= 205 && mx - mn <= 45) return true
        return b >= 210 && g >= 215 && r >= 200 && (b - r) >= -15 && mx - mn <= 60
    }

    private fun isDarkHookCore(r: Int, g: Int, b: Int): Boolean {
        val luma = (77 * r + 150 * g + 29 * b) shr 8
        return luma < 165 && (r - b) >= 16 && (r - g) >= 4
    }

    private fun isNeutralCharcoal(r: Int, g: Int, b: Int): Boolean {
        val luma = (77 * r + 150 * g + 29 * b) shr 8
        return luma in 25..115 && abs(r - b) <= 12 && abs(g - b) <= 12
    }

    private data class Blob(val gx0: Int, val gy0: Int, val gx1: Int, val gy1: Int)

    private class PixelReader(
        private val buffer: java.nio.ByteBuffer,
        private val limit: Int,
        private val rowStride: Int,
        private val pixelStride: Int,
    ) {
        // 返回 0xRRGGBB；越界返回 -1，避免逐像素分配 Triple 对象
        fun rgbPacked(x: Int, y: Int): Int {
            val idx = y * rowStride + x * pixelStride
            if (idx < 0 || idx + 2 >= limit) return -1
            val r = buffer.get(idx + 2).toInt() and 0xFF
            val g = buffer.get(idx + 1).toInt() and 0xFF
            val b = buffer.get(idx).toInt() and 0xFF
            return (r shl 16) or (g shl 8) or b
        }
    }

    fun detect(image: Image, screenW: Int, screenH: Int): BiteVisualResult? {
        if (screenW < 320 || screenH < 240) return null
        val plane = image.planes.firstOrNull() ?: return null
        if (plane.pixelStride < 3) return null
        val buffer = plane.buffer
        val limit = buffer.limit()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val reader = PixelReader(buffer, limit, rowStride, pixelStride)
        val s = max(0.3f, screenH / 720f)
        // bite_search 基准 (80,40,1120,620) @1280x720，中心锚定外扩
        val roiW = (1120f * s).roundToInt().coerceIn(64, screenW)
        val roiH = (620f * s).roundToInt().coerceIn(64, screenH)
        val roiX = ((screenW - roiW) * 0.5f).roundToInt().coerceIn(0, screenW - roiW)
        val roiY = ((screenH - roiH) * 0.5f).roundToInt().coerceIn(0, screenH - roiH)
        val step = max(2, (3f * s).roundToInt())
        val gw = ceil(roiW / step.toDouble()).toInt().coerceAtLeast(1)
        val gh = ceil(roiH / step.toDouble()).toInt().coerceAtLeast(1)
        val goldGrid = ByteArray(gw * gh)
        var brightCells = 0
        var dimCells = 0
        for (gy in 0 until gh) {
            val py = (roiY + gy * step + step / 2).coerceIn(0, screenH - 1)
            for (gx in 0 until gw) {
                val px = (roiX + gx * step + step / 2).coerceIn(0, screenW - 1)
                val packed = reader.rgbPacked(px, py)
                if (packed < 0) continue
                val r = (packed shr 16) and 0xFF
                val g = (packed shr 8) and 0xFF
                val b = packed and 0xFF
                val idx = gy * gw + gx
                when {
                    isBrightGold(r, g, b) -> {
                        goldGrid[idx] = 2
                        brightCells++
                    }
                    isDimGold(r, g, b) -> {
                        goldGrid[idx] = 1
                        dimCells++
                    }
                }
            }
        }
        val gridTotal = gw * gh
        val brightRatio = brightCells.toFloat() / gridTotal
        // 大面积金色铺屏（日落/沙滩反光）不使用简化启发式，避免误报
        if (brightRatio > 0.18f) return null
        val minBright = max(3, (MIN_BRIGHT_CELLS_BASE * s * s).roundToInt())
        val minDim = max(2, (MIN_DIM_CELLS_BASE * s * s).roundToInt())
        val dimOnly: Boolean
        val minVal: Byte
        val minCells: Int
        if (brightCells < minBright) {
            val warm = brightCells + dimCells
            if (warm < minDim || warm.toFloat() / gridTotal > 0.06f) return null
            dimOnly = true
            minVal = 1
            minCells = minDim
        } else {
            dimOnly = false
            minVal = 2
            minCells = minBright
        }
        val blobs = extractBlobs(goldGrid, gw, gh, minVal, minCells)
        val minW = max(8, (10f * s).roundToInt())
        val minH = max(8, (12f * s).roundToInt())
        val maxW = max(60, (155f * s).roundToInt())
        val maxH = max(60, (165f * s).roundToInt())
        var best: BiteVisualResult? = null
        var bestScore = -1f
        for (blob in blobs.take(12)) {
            val rx0 = roiX + blob.gx0 * step
            val ry0 = roiY + blob.gy0 * step
            val rx1 = minOf(screenW, roiX + (blob.gx1 + 1) * step)
            val ry1 = minOf(screenH, roiY + (blob.gy1 + 1) * step)
            val bw = rx1 - rx0
            val bh = ry1 - ry0
            if (bw < minW || bh < minH || bw > maxW || bh > maxH) continue
            val aspect = bw.toFloat() / max(1, bh)
            if (aspect < 0.38f || aspect > 2.05f) continue
            val cx = (rx0 + rx1) * 0.5f
            val cy = (ry0 + ry1) * 0.5f
            if (inHudCornerExclusion(cx, cy, screenW, screenH, s)) continue
            val confidence = validateHookMorphology(reader, rx0, ry0, rx1, ry1, dimOnly) ?: continue
            val ideal = 48f * s
            val score = confidence - (abs(bw - ideal) + abs(bh - ideal)) * 0.002f
            if (score > bestScore) {
                bestScore = score
                best = BiteVisualResult(true, confidence)
            }
        }
        return best
    }

    private fun inHudCornerExclusion(cx: Float, cy: Float, w: Int, h: Int, s: Float): Boolean {
        if (cx < 230f * s && cy < 145f * s) return true
        if (cx >= w - 250f * s && cy < 125f * s) return true
        if (cx < 260f * s && cy >= h - 220f * s) return true
        if (cx >= w - 270f * s && cy >= h - 240f * s) return true
        return false
    }

    private fun validateHookMorphology(
        reader: PixelReader,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        dimOnly: Boolean,
    ): Float? {
        val w = x1 - x0
        val h = y1 - y0
        if (w < 8 || h < 8) return null
        val total = w * h
        val midY0 = (h * 18) / 100
        val midY1 = max(midY0 + 1, (h * 78) / 100)
        var unmasked = 0
        var warm = 0
        var gold = 0
        var charcoal = 0
        var midTotal = 0
        var midFg = 0
        for (dy in 0 until h) {
            for (dx in 0 until w) {
                val packed = reader.rgbPacked(x0 + dx, y0 + dy)
                if (packed < 0) return null
                val r = (packed shr 16) and 0xFF
                val g = (packed shr 8) and 0xFF
                val b = packed and 0xFF
                val splash = isSplash(r, g, b)
                val isWarm = !splash && isDarkHookCore(r, g, b)
                val isGold = !splash && !isWarm && (
                    isBrightGold(r, g, b) ||
                        (dimOnly && isDimGold(r, g, b)) ||
                        isGlareGold(r, g, b)
                    )
                val isCharcoal = !splash && !isWarm && !isGold && isNeutralCharcoal(r, g, b)
                if (dy in midY0 until midY1) {
                    midTotal++
                    if (splash || isWarm || isGold) midFg++
                }
                if (isCharcoal) charcoal++
                if (splash) continue
                unmasked++
                if (isWarm) warm++
                if (isGold) gold++
            }
        }
        if (unmasked * 100 < total * 58) return null
        if (charcoal * 100 > total * 8 || warm < charcoal * 2 + 4) return null
        val inv = 1f / unmasked
        val warmRatio = warm * inv
        val goldRatio = gold * inv
        if (warmRatio < 0.08f || warmRatio > 0.58f) return null
        if (goldRatio < 0.36f || warmRatio + goldRatio < 0.60f) return null
        if (midTotal <= 0 || midFg.toFloat() / midTotal < 0.65f) return null
        val conf = minOf(1f, goldRatio / 0.50f) * 0.6f + minOf(1f, (warmRatio + goldRatio) / 0.78f) * 0.4f
        return conf.coerceIn(0f, 1f)
    }

    private fun extractBlobs(grid: ByteArray, gw: Int, gh: Int, minVal: Byte, minCells: Int): List<Blob> {
        val visited = BooleanArray(gw * gh)
        val out = ArrayList<Blob>()
        val stack = IntArray(gw * gh)
        for (start in grid.indices) {
            if (visited[start] || grid[start] < minVal) continue
            var sp = 0
            stack[sp++] = start
            visited[start] = true
            var gx0 = gw; var gy0 = gh; var gx1 = -1; var gy1 = -1; var cells = 0
            while (sp > 0) {
                val idx = stack[--sp]
                val x = idx % gw
                val y = idx / gw
                cells++
                if (x < gx0) gx0 = x
                if (x > gx1) gx1 = x
                if (y < gy0) gy0 = y
                if (y > gy1) gy1 = y
                if (x > 0 && !visited[idx - 1] && grid[idx - 1] >= minVal) {
                    visited[idx - 1] = true; stack[sp++] = idx - 1
                }
                if (x + 1 < gw && !visited[idx + 1] && grid[idx + 1] >= minVal) {
                    visited[idx + 1] = true; stack[sp++] = idx + 1
                }
                if (y > 0 && !visited[idx - gw] && grid[idx - gw] >= minVal) {
                    visited[idx - gw] = true; stack[sp++] = idx - gw
                }
                if (y + 1 < gh && !visited[idx + gw] && grid[idx + gw] >= minVal) {
                    visited[idx + gw] = true; stack[sp++] = idx + gw
                }
            }
            if (cells >= minCells) out.add(Blob(gx0, gy0, gx1, gy1))
        }
        return out
    }
}
