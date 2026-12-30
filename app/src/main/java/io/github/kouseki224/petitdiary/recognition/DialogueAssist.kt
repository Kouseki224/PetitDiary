package io.github.kouseki224.petitdiary.recognition

import android.graphics.Bitmap
import android.media.Image
import io.github.kouseki224.petitdiary.util.TextNormalizer
import io.github.kouseki224.petitdiary.util.ToastText
import kotlin.math.max
import kotlin.math.roundToInt

// 对话气泡兜底：在整屏底部的奶油气泡区域做颜色/墨迹快筛，命中时裁出对话文字区域交给 OCR。
// 颜色阈值用于识别奶油色对话气泡；模型/模板不可用或未命中时不影响原吐司链路。
object DialogueAssist {
    data class Roi(val x: Int, val y: Int, val w: Int, val h: Int)

    data class BubbleMetrics(
        val creamRatio: Float,
        val inkRatio: Float,
        val hasCreamBubble: Boolean,
    )

    data class ParsedDialogue(
        val raw: String,
        val name: String?,
        val hasCatchCue: Boolean,
        val newCue: Boolean,
        val radiant: Boolean,
    )

    private const val MIN_CREAM_RATIO = 0.62f
    private const val MIN_INK_RATIO = 0.003f
    private val STOPS = charArrayOf('。', '！', '？', '!', '?', '\n')
    private val CATCH_CUES = listOf(
        "第一次钓到了", "钓到了", "钓上了", "捕获了", "竟然是少见的", "是少见的", "……是",
        "获得了", "抓到了", "捉到了", "捕到了", "网到了", "网到", "夹到了", "捡到了", "拾到了",
    )
    private val NON_NAMES = setOf(
        "什么", "哪里", "哪儿", "多少", "怎么", "为什么", "这个", "那个", "这些", "那些",
        "东西", "鱼吗", "是吗", "好的", "没有", "已经", "可以", "今天", "这里", "那里",
    )
    private val BRACKET = Regex("[「『【《]([^」』】》\\s]{2,12})[」』】》]")
    private val RADIANT_MARKERS = listOf(
        "焕彩个体", "焕彩", "焕采", "换彩", "炫彩个体", "焕发了新光彩", "焕发新光彩",
        "更好的生态让生物", "让生物焕发", "让生物换发", "radiant",
    )

    private fun bottomAnchoredRoi(
        screenW: Int,
        screenH: Int,
        baseX: Int,
        baseY: Int,
        baseW: Int,
        baseH: Int,
        padY: Int = 0,
    ): Roi {
        if (screenW < 160 || screenH < 120) return Roi(0, 0, 0, 0)
        val s = screenH / 720f
        val rawV = 720.0 * screenW / (1280.0 * screenH)
        val v = if (rawV >= 0.9999) 1.0 else rawV.coerceIn(0.5, 1.0)
        val rw = (baseW * s).roundToInt().coerceIn(8, screenW)
        val x0 = ((screenW - rw) / 2 + ((baseX + baseW * 0.5f) - 640f) * s).roundToInt().coerceIn(0, screenW - rw)
        val by = screenH.toDouble()
        val y0 = (by - (720.0 - baseY) * s * v).roundToInt() - padY
        val y1 = (by - (720.0 - (baseY + baseH)) * s * v).roundToInt() + padY
        val cy0 = y0.coerceIn(0, screenH - 1)
        val cy1 = y1.coerceIn(cy0 + 1, screenH)
        return Roi(x0, cy0, rw, cy1 - cy0)
    }

    fun bubbleInteriorRoi(screenW: Int, screenH: Int): Roi =
        bottomAnchoredRoi(screenW, screenH, 360, 535, 560, 145, 0)

    fun dialogueTextRoi(screenW: Int, screenH: Int): Roi =
        bottomAnchoredRoi(screenW, screenH, 325, 520, 625, 145, (4f * screenH / 720f).roundToInt())

    // 纯像素判定：供整屏 Image 采样与单测共用
    fun measureBubblePixels(pixels: IntArray, w: Int, h: Int, step: Int = 3): BubbleMetrics {
        if (w <= 0 || h <= 0 || pixels.size < w * h) return BubbleMetrics(0f, 0f, false)
        val st = max(1, step)
        var total = 0
        var cream = 0
        var ink = 0
        var y = 1
        while (y < h - 1) {
            val rowBase = y * w
            var x = 1
            while (x < w - 1) {
                val p = pixels[rowBase + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (b in 190..238 && g in 215..252 && r in 220..254 && r >= b + 10) cream++
                val diff = maxOf(kotlin.math.abs(b - 212), kotlin.math.abs(g - 234), kotlin.math.abs(r - 236))
                if (diff > 35) ink++
                total++
                x += st
            }
            y += st
        }
        if (total <= 0) return BubbleMetrics(0f, 0f, false)
        val creamRatio = cream.toFloat() / total
        val inkRatio = ink.toFloat() / total
        return BubbleMetrics(creamRatio, inkRatio, creamRatio >= MIN_CREAM_RATIO && inkRatio >= MIN_INK_RATIO)
    }

    fun sample(image: Image, screenW: Int, screenH: Int): Bitmap? {
        if (screenW < 320 || screenH < 240) return null
        val planes = image.planes
        if (planes.isEmpty()) return null
        val plane = planes[0]
        if (plane.pixelStride < 3) return null
        val buffer = plane.buffer
        val limit = buffer.limit()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val roi = bubbleInteriorRoi(screenW, screenH)
        if (roi.w < 8 || roi.h < 8) return null
        val step = max(2, (3f * screenH / 720f).roundToInt())
        var total = 0
        var cream = 0
        var ink = 0
        var y = roi.y + step / 2
        while (y < roi.y + roi.h) {
            var x = roi.x + step / 2
            while (x < roi.x + roi.w) {
                val idx = y * rowStride + x * pixelStride
                if (idx + 2 < limit) {
                    val b = buffer.get(idx).toInt() and 0xFF
                    val g = buffer.get(idx + 1).toInt() and 0xFF
                    val r = buffer.get(idx + 2).toInt() and 0xFF
                    if (b in 190..238 && g in 215..252 && r in 220..254 && r >= b + 10) cream++
                    val diff = maxOf(kotlin.math.abs(b - 212), kotlin.math.abs(g - 234), kotlin.math.abs(r - 236))
                    if (diff > 35) ink++
                    total++
                }
                x += step
            }
            y += step
        }
        if (total <= 0) return null
        val creamRatio = cream.toFloat() / total
        val inkRatio = ink.toFloat() / total
        if (creamRatio < MIN_CREAM_RATIO || inkRatio < MIN_INK_RATIO) return null
        val textRoi = dialogueTextRoi(screenW, screenH)
        return cropRgbaToBitmap(buffer, limit, rowStride, pixelStride, textRoi)
    }

    private fun cropRgbaToBitmap(
        src: java.nio.ByteBuffer,
        limit: Int,
        rowStride: Int,
        pixelStride: Int,
        roi: Roi,
    ): Bitmap? {
        if (roi.w < 4 || roi.h < 4) return null
        val rowBytes = roi.w * 4
        val out = java.nio.ByteBuffer.allocate(rowBytes * roi.h)
        val row = ByteArray(rowBytes)
        for (y in 0 until roi.h) {
            val srcBase = (roi.y + y) * rowStride + roi.x * pixelStride
            if (srcBase + (roi.w - 1) * pixelStride + 2 >= limit) return null
            if (pixelStride == 4) {
                val pos = src.position()
                src.position(srcBase)
                src.get(row, 0, rowBytes)
                src.position(pos)
            } else {
                for (x in 0 until roi.w) {
                    val idx = srcBase + x * pixelStride
                    row[x * 4] = src.get(idx)
                    row[x * 4 + 1] = src.get(idx + 1)
                    row[x * 4 + 2] = src.get(idx + 2)
                    row[x * 4 + 3] = 0xFF.toByte()
                }
            }
            out.put(row)
        }
        out.flip()
        return runCatching {
            Bitmap.createBitmap(roi.w, roi.h, Bitmap.Config.ARGB_8888).also { it.copyPixelsFromBuffer(out) }
        }.getOrNull()
    }

    fun parse(lines: List<String>): ParsedDialogue? {
        val parts = lines.map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val raw = parts.joinToString("")
        val norm = TextNormalizer.normalize(raw)
        val lower = raw.lowercase()
        val radiant = RADIANT_MARKERS.any { raw.contains(it, ignoreCase = true) || norm.contains(it) || lower.contains(it) }
        val newCue = norm.contains("第一次") || norm.contains("首次") || norm.contains("初次") ||
            norm.contains("新图鉴") || norm.contains("新圖鑑")
        var cueEnd = -1
        var cueText: String? = null
        for (cue in CATCH_CUES) {
            val p = raw.lastIndexOf(cue)
            if (p >= 0 && p + cue.length > cueEnd) {
                cueEnd = p + cue.length
                cueText = cue
            }
        }
        val hasCatchCue = cueText != null
        if (!hasCatchCue && !newCue && !radiant) return null

        var extracted: String? = null
        BRACKET.find(raw)?.let { extracted = it.groupValues[1] }
        if (extracted == null && cueText != null) {
            var tail = raw.substring(cueEnd).trim()
            val stop = tail.indexOfFirst { it in STOPS }
            if (stop >= 0) tail = tail.substring(0, stop)
            tail = tail.trim()
            // 先剥离焕彩等增益后缀，再处理形容词尾句，避免把「的焕彩个体」误当成物种名
            val cleanedTail0 = ToastText.clean(tail)
            if (cleanedTail0.isNotBlank()) tail = cleanedTail0
            // 形容词/焕彩尾句：取最后一个「的」/「是」后的物种名
            val lastDe = maxOf(tail.lastIndexOf('的'), tail.lastIndexOf('是'))
            if (lastDe >= 0 && lastDe + 1 < tail.length) {
                val after = tail.substring(lastDe + 1).trim()
                if (after.length >= 2) tail = after
            }
            var cleanedTail = tail
            val suffixes = listOf("的个体", "的个休", "的个件", "的个", "个体", "的")
            var changed = true
            while (changed && cleanedTail.isNotEmpty()) {
                changed = false
                for (suf in suffixes) {
                    if (cleanedTail.endsWith(suf)) {
                        cleanedTail = cleanedTail.substring(0, cleanedTail.length - suf.length)
                        changed = true
                        break
                    }
                }
            }
            extracted = cleanedTail
        }
        val name = cleanCandidateName(extracted ?: "")
        return ParsedDialogue(raw, name, hasCatchCue, newCue, radiant)
    }

    // 从描述句原文里取最长命中的图鉴名/别名，供只有描述句没有捕获动词的特写对话兜底
    fun <T> findLongestMention(raw: String, entries: List<Pair<String, T>>): T? {
        var best: T? = null
        var bestLen = 1
        for ((token, value) in entries) {
            val clean = token.trim()
            if (clean.length > bestLen && raw.contains(clean, ignoreCase = true)) {
                best = value
                bestLen = clean.length
            }
        }
        return best
    }

    private fun cleanCandidateName(raw: String): String? {
        if (raw.isBlank()) return null
        val cleaned = ToastText.clean(raw).ifBlank { TextNormalizer.normalize(raw) }
        if (cleaned.length !in 2..8) return null
        if (cleaned.any { it !in '\u4e00'..'\u9fff' }) return null
        if (cleaned in NON_NAMES) return null
        if (cleaned.endsWith("吗") || cleaned.endsWith("呢") || cleaned.endsWith("吧")) return null
        return cleaned
    }
}
