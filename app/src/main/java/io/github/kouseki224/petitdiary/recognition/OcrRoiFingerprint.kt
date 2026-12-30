package io.github.kouseki224.petitdiary.recognition

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// 16x16 灰度均值 + 极差跨度缩略指纹，用于静态 ROI 跨帧跳过重复 OCR。
data class OcrRoiFingerprint(
    val width: Int,
    val height: Int,
    val cellsQ4: IntArray,
    val cellSpans: IntArray,
    val valid: Boolean,
)

data class OcrRoiDiff(
    val mad: Float,
    val maxCellDiff: Float,
    val maxSpanDiff: Int,
)

fun computeOcrRoiFingerprint(pixels: IntArray, width: Int, height: Int): OcrRoiFingerprint {
    if (width <= 0 || height <= 0 || pixels.size < width * height) {
        return OcrRoiFingerprint(width, height, IntArray(GRID * GRID), IntArray(GRID * GRID), false)
    }
    val cells = IntArray(GRID * GRID)
    val spans = IntArray(GRID * GRID)
    for (by in 0 until GRID) {
        val y0 = (by * height) / GRID
        val y1 = max(y0 + 1, ((by + 1) * height) / GRID).coerceAtMost(height)
        val stepY = ((y1 - y0) / 8).coerceIn(1, 4)
        for (bx in 0 until GRID) {
            val x0 = (bx * width) / GRID
            val x1 = max(x0 + 1, ((bx + 1) * width) / GRID).coerceAtMost(width)
            val stepX = ((x1 - x0) / 8).coerceIn(1, 4)
            var sum = 0
            var count = 0
            var minLuma = 255
            var maxLuma = 0
            var y = y0
            while (y < y1) {
                val rowBase = y * width
                var x = x0
                while (x < x1) {
                    val p = pixels[rowBase + x]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    val luma = (r + (g shl 1) + b) shr 2
                    sum += luma
                    if (luma < minLuma) minLuma = luma
                    if (luma > maxLuma) maxLuma = luma
                    count++
                    x += stepX
                }
                y += stepY
            }
            val idx = by * GRID + bx
            if (count > 0) {
                val q4 = ((sum shl 4) + (count shr 1)) / count
                cells[idx] = min(q4, 4080)
                spans[idx] = maxLuma - minLuma
            }
        }
    }
    return OcrRoiFingerprint(width, height, cells, spans, true)
}

fun compareOcrRoiFingerprints(a: OcrRoiFingerprint, b: OcrRoiFingerprint): OcrRoiDiff {
    if (!a.valid || !b.valid || a.width != b.width || a.height != b.height) {
        return OcrRoiDiff(255f, 255f, 255)
    }
    var sumDiff = 0
    var maxCellDiff = 0
    var maxSpanDiff = 0
    for (i in a.cellsQ4.indices) {
        val d = abs(a.cellsQ4[i] - b.cellsQ4[i])
        sumDiff += d
        if (d > maxCellDiff) maxCellDiff = d
        val sd = abs(a.cellSpans[i] - b.cellSpans[i])
        if (sd > maxSpanDiff) maxSpanDiff = sd
    }
    return OcrRoiDiff(
        mad = sumDiff / (16f * a.cellsQ4.size),
        maxCellDiff = maxCellDiff / 16f,
        maxSpanDiff = maxSpanDiff,
    )
}

// 有界跨帧 OCR 结果缓存：仅命中同 key、同尺寸且指纹差异低于严格阈值的结果。
class OcrRoiFingerprintCache<T>(
    private val maxSlots: Int = 4,
    private val ttlMs: Long = 2_500L,
    private val maxMad: Float = 1.2f,
    private val maxCellDiff: Float = 6f,
    private val maxSpanDiff: Int = 18,
) {
    private data class Slot<T>(
        val key: String,
        val fingerprint: OcrRoiFingerprint,
        val value: T,
        val storedAt: Long,
    )

    private val slots = ArrayList<Slot<T>>(maxSlots.coerceAtLeast(1))

    fun lookup(key: String, fingerprint: OcrRoiFingerprint, nowMs: Long): T? {
        if (!fingerprint.valid || slots.isEmpty()) return null
        val iterator = slots.iterator()
        while (iterator.hasNext()) {
            val slot = iterator.next()
            if (slot.key != key ||
                slot.fingerprint.width != fingerprint.width ||
                slot.fingerprint.height != fingerprint.height
            ) {
                continue
            }
            val age = nowMs - slot.storedAt
            if (age < 0L || age > ttlMs) {
                iterator.remove()
                continue
            }
            val diff = compareOcrRoiFingerprints(slot.fingerprint, fingerprint)
            if (diff.mad <= maxMad && diff.maxCellDiff <= maxCellDiff && diff.maxSpanDiff <= maxSpanDiff) {
                return slot.value
            }
        }
        return null
    }

    fun store(key: String, fingerprint: OcrRoiFingerprint, value: T, nowMs: Long) {
        if (!fingerprint.valid) return
        slots.removeAll { it.key == key }
        while (slots.size >= maxSlots.coerceAtLeast(1)) {
            slots.removeAt(0)
        }
        slots.add(Slot(key, fingerprint, value, nowMs))
    }

    fun clear() = slots.clear()
}

private const val GRID = 16
