package io.github.kouseki224.petitdiary.recognition

import io.github.kouseki224.petitdiary.vision.LexiconCandidate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// 识别链路的纯几何/图像层：全部用相对比例，不依赖具体分辨率。
// 坐标一律是裁剪图内的像素（仅用于行聚类，阈值按行高比例计算）。
data class LineBox(
    val text: String,
    val confidence: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val lexicon: List<LexiconCandidate> = emptyList(),
) {
    val height: Float get() = bottom - top
    val cy: Float get() = (top + bottom) / 2f
}

// 顶部任务文本过滤 + 行高合理性：比例阈值，适配任意分辨率
fun sanityFilter(lines: List<LineBox>, cropW: Int, cropH: Int, ignoreTop: Float): List<LineBox> {
    if (cropW <= 0 || cropH <= 0) return emptyList()
    return lines.filter { l ->
        l.top / cropH >= ignoreTop &&
                l.height / cropH in 0.03f..0.45f &&
                (l.right - l.left) < cropW * 0.9f
    }
}

// 按 cy 把 OCR 行聚成弹窗行：容差 = 行高的 0.45 倍（随分辨率缩放，无固定像素下限）
fun clusterRows(lines: List<LineBox>): List<List<LineBox>> {
    if (lines.isEmpty()) return emptyList()
    val sorted = lines.sortedBy { it.cy }
    val rows = mutableListOf<MutableList<LineBox>>()
    for (l in sorted) {
        val last = rows.lastOrNull()
        if (last != null) {
            val anchor = last.map { it.cy }.average().toFloat()
            val minH = last.minOf { it.height }.coerceAtMost(l.height)
            if (abs(l.cy - anchor) <= minH * 0.45f) {
                last.add(l)
                continue
            }
        }
        rows.add(mutableListOf(l))
    }
    return rows.map { it.sortedBy { x -> x.left } }
}

// 白字像素掩码（HSV: S<55, V>205），用于弹窗内容变化检测。
// 按步长采样成位图，内存与比较耗时都不随全分辨率线性增长。
class GlyphMask(val gridW: Int, val gridH: Int, private val bits: LongArray, val ones: Int = 0) {

    fun sameContentAs(other: GlyphMask): Boolean {
        if (gridW != other.gridW || gridH != other.gridH) return false
        var xor = 0
        var union = 0
        for (i in bits.indices) {
            val a = bits[i]
            val b = other.bits[i]
            xor += (a xor b).countOneBits()
            union += (a or b).countOneBits()
        }
        if (xor == 0) return true
        // 差异预算 = max(8, union 的 10%)：绝对下限 8 只在极小掩码时生效
        val budget = max(8, (union * 0.10f).toInt())
        return xor <= budget
    }

    fun diffRatio(other: GlyphMask): Float {
        if (gridW != other.gridW || gridH != other.gridH) return 1f
        var xor = 0
        var union = 0
        for (i in bits.indices) {
            xor += (bits[i] xor other.bits[i]).countOneBits()
            union += (bits[i] or other.bits[i]).countOneBits()
        }
        return if (union == 0) 0f else xor.toFloat() / union
    }
}

fun extractGlyphMask(pixels: IntArray, w: Int, h: Int, stride: Int = 2): GlyphMask {
    val gw = (w + stride - 1) / stride
    val gh = (h + stride - 1) / stride
    val bits = LongArray((gw * gh + 63) / 64)
    var ones = 0
    for (gy in 0 until gh) {
        val y = min(gy * stride, h - 1)
        for (gx in 0 until gw) {
            val x = min(gx * stride, w - 1)
            val p = pixels[y * w + x]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val v = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val s = if (v == 0) 0 else (v - minC) * 255 / v
            if (v > 205 && s < 55) {
                val idx = gy * gw + gx
                bits[idx shr 6] = bits[idx shr 6] or (1L shl (idx and 63))
                ones++
            }
        }
    }
    return GlyphMask(gw, gh, bits, ones)
}
