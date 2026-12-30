package io.github.kouseki224.petitdiary.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class OcrLine(
    val text: String,
    val confidence: Float,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val lexicon: List<LexiconScore> = emptyList(),
)

data class LexiconScore(val text: String, val score: Float)

// PP-OCRv6 small det+rec 推理（ONNX Runtime，纯 JVM，可复用于 PC 端）。
// det: DBNet 概率图 → 连通域 → 行聚类 → 外扩裁剪；rec: CRNN + CTC 贪心解码。
// 输入像素为 ARGB IntArray（Bitmap.getPixels / BufferedImage.getRGB 均可直接给）。
class PpOcrCore(detModel: ByteArray, recModel: ByteArray, dict: List<String>) : AutoCloseable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val detSession: OrtSession
    private val recSession: OrtSession
    private val dict: List<String>
    private data class Scratch(
        var crop: IntArray = IntArray(0),
        var resized: IntArray = IntArray(0),
        var input: FloatArray = FloatArray(0),
    )
    private val scratchLocal = ThreadLocal.withInitial { Scratch() }
    private var cachedLexiconSource: List<String>? = null
    private var cachedLexicon: LexiconCache? = null
    private val dictIndex: Map<String, Int> = HashMap<String, Int>(dict.size * 2).apply {
        for (i in dict.indices) {
            val token = dict[i]
            if (token.isNotEmpty()) putIfAbsent(token, i + 1)
        }
    }

    init {
        // 关闭 ORT 线程池忙等并限制 inter-op 并发，减少前台游戏时的争核与积热
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
            setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
            addConfigEntry("session.intra_op.allow_spinning", "0")
            addConfigEntry("session.inter_op.allow_spinning", "0")
            addConfigEntry("session.set_denormal_as_zero", "1")
        }
        var det: OrtSession? = null
        try {
            det = env.createSession(detModel, opts)
            detSession = det
            recSession = env.createSession(recModel, opts)
        } catch (t: Throwable) {
            runCatching { det?.close() }
            throw t
        } finally {
            runCatching { opts.close() }
        }
        this.dict = dict
    }

    fun recognize(pixels: IntArray, width: Int, height: Int): List<OcrLine> =
        recognize(pixels, width, height, emptyList())

    // lexicon 非空时额外用 CTC 前向概率对图鉴候选名重打分（闭集识别）
    fun recognize(
        pixels: IntArray,
        width: Int,
        height: Int,
        lexicon: List<String>,
    ): List<OcrLine> {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return emptyList()
        val out = mutableListOf<OcrLine>()
        for (box in detectLines(pixels, width, height)) {
            recognizeCrop(pixels, width, height, box, lexicon)?.let { out.add(it) }
        }
        return out
    }

    // ---- det ----

    private fun detectLines(pixels: IntArray, w: Int, h: Int): List<IntArray> {
        val scale = DET_MAX_SIDE.toFloat() / max(w, h)
        var nw = (w * scale).roundToInt().coerceAtLeast(32)
        var nh = (h * scale).roundToInt().coerceAtLeast(32)
        nw = ((nw + 31) / 32) * 32
        nh = ((nh + 31) / 32) * 32
        val scratch = scratchLocal.get()
        val resized = resizeBilinear(pixels, w, h, nw, nh, scratch)
        val input = normalizeChw(resized, nw, nh, scratch)
        OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(input, 0, 3 * nw * nh),
            longArrayOf(1, 3, nh.toLong(), nw.toLong()),
        ).use { tensor ->
            detSession.run(mapOf(detSession.inputNames.first() to tensor)).use { results ->
                @Suppress("UNCHECKED_CAST")
                val prob = (results[0].value as Array<Array<Array<FloatArray>>>)[0][0]
                return postprocessDet(prob, w, h, nw, nh)
            }
        }
    }

    private fun postprocessDet(prob: Array<FloatArray>, origW: Int, origH: Int, detW: Int, detH: Int): List<IntArray> {
        val ph = prob.size
        val pw = if (ph > 0) prob[0].size else 0
        if (ph == 0 || pw == 0) return emptyList()
        val bin = Array(ph) { y -> BooleanArray(pw) { x -> prob[y][x] > DET_BIN_THRESHOLD } }
        val visited = Array(ph) { BooleanArray(pw) }
        val comps = mutableListOf<IntArray>()
        val stack = IntArray(ph * pw)
        for (y0 in 0 until ph) {
            for (x0 in 0 until pw) {
                if (!bin[y0][x0] || visited[y0][x0]) continue
                var sp = 0
                stack[sp++] = y0 * pw + x0
                visited[y0][x0] = true
                var l = x0; var r = x0; var t = y0; var b = y0; var area = 0
                while (sp > 0) {
                    val idx = stack[--sp]
                    val y = idx / pw
                    val x = idx % pw
                    area++
                    if (x < l) l = x
                    if (x > r) r = x
                    if (y < t) t = y
                    if (y > b) b = y
                    if (x > 0 && bin[y][x - 1] && !visited[y][x - 1]) { visited[y][x - 1] = true; stack[sp++] = y * pw + x - 1 }
                    if (x + 1 < pw && bin[y][x + 1] && !visited[y][x + 1]) { visited[y][x + 1] = true; stack[sp++] = y * pw + x + 1 }
                    if (y > 0 && bin[y - 1][x] && !visited[y - 1][x]) { visited[y - 1][x] = true; stack[sp++] = (y - 1) * pw + x }
                    if (y + 1 < ph && bin[y + 1][x] && !visited[y + 1][x]) { visited[y + 1][x] = true; stack[sp++] = (y + 1) * pw + x }
                }
                if (r - l >= 2 && b - t >= 1 && area >= 6) comps.add(intArrayOf(l, t, r, b))
            }
        }
        if (comps.isEmpty()) return emptyList()
        // 行聚类：同一文本行的字符 cy 接近，容差按行高比例
        comps.sortBy { (it[1] + it[3]) / 2f }
        val rows = mutableListOf<MutableList<IntArray>>()
        for (c in comps) {
            val last = rows.lastOrNull()
            if (last != null) {
                val anchor = last.map { (it[1] + it[3]) / 2f }.average().toFloat()
                val minH = last.minOf { it[3] - it[1] }.coerceAtMost(c[3] - c[1])
                val cy = (c[1] + c[3]) / 2f
                if (kotlin.math.abs(cy - anchor) <= minH * 0.55f) {
                    last.add(c)
                    continue
                }
            }
            rows.add(mutableListOf(c))
        }
        val sx = origW.toFloat() / detW
        val sy = origH.toFloat() / detH
        val boxes = mutableListOf<IntArray>()
        for (row in rows) {
            var l = row.minOf { it[0] }
            var t = row.minOf { it[1] }
            var r = row.maxOf { it[2] }
            var b = row.maxOf { it[3] }
            val rh = b - t
            // 近似 DB unclip：按行高比例外扩，避免文字被 det 收缩框裁掉
            val padX = (rh * UNCLIP_X).roundToInt()
            val padY = (rh * UNCLIP_Y).roundToInt()
            l = (l - padX).coerceAtLeast(0); t = (t - padY).coerceAtLeast(0)
            r = (r + padX).coerceAtMost(pw - 1); b = (b + padY).coerceAtMost(ph - 1)
            val ol = (l * sx).roundToInt().coerceAtLeast(0)
            val ot = (t * sy).roundToInt().coerceAtLeast(0)
            val orr = ((r + 1) * sx).roundToInt().coerceAtMost(origW)
            val ob = ((b + 1) * sy).roundToInt().coerceAtMost(origH)
            val oh = ob - ot
            val ow = orr - ol
            if (oh < MIN_LINE_HEIGHT || ow < MIN_LINE_HEIGHT) continue
            if (ow / oh.toFloat() > MAX_ASPECT || oh / ow.toFloat() > MAX_ASPECT) continue
            if (ow >= origW * 0.97f && oh >= origH * 0.97f) continue
            boxes.add(intArrayOf(ol, ot, orr, ob))
        }
        return boxes
    }

    // ---- rec ----

    private fun recognizeCrop(
        pixels: IntArray,
        w: Int,
        h: Int,
        box: IntArray,
        lexicon: List<String>,
    ): OcrLine? {
        val cw = box[2] - box[0]
        val ch = box[3] - box[1]
        if (cw < 8 || ch < 8) return null
        val scratch = scratchLocal.get()
        val cropped = cropPixels(pixels, w, h, box, scratch)
        val rw = (REC_HEIGHT.toDouble() * cw / ch).roundToInt().coerceIn(8, REC_MAX_WIDTH)
        val resized = resizeBilinear(cropped, cw, ch, rw, REC_HEIGHT, scratch)
        val input = normalizeChw(resized, rw, REC_HEIGHT, scratch)
        OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(input, 0, 3 * rw * REC_HEIGHT),
            longArrayOf(1, 3, REC_HEIGHT.toLong(), rw.toLong()),
        ).use { tensor ->
            recSession.run(mapOf(recSession.inputNames.first() to tensor)).use { results ->
                @Suppress("UNCHECKED_CAST")
                val logits = (results[0].value as Array<Array<FloatArray>>)[0]
                return decodeCtc(logits, box, lexicon)
            }
        }
    }

    private class LexiconEntry(val text: String, val ids: IntArray)

    private class LexiconCache(
        val entries: List<LexiconEntry>,
        val usedIds: IntArray,
        val kIndex: IntArray,
    )

    private fun lexiconCache(lexicon: List<String>): LexiconCache {
        if (lexicon.isEmpty()) return LexiconCache(emptyList(), IntArray(0), IntArray(0))
        val cached = cachedLexicon
        if (cached != null && (cachedLexiconSource === lexicon || cachedLexiconSource == lexicon)) {
            cachedLexiconSource = lexicon
            return cached
        }
        val entries = ArrayList<LexiconEntry>(lexicon.size)
        for (text in lexicon) {
            val trimmed = text.trim()
            if (trimmed.length < 2) continue
            val ids = IntArray(trimmed.length)
            var ok = true
            for (i in trimmed.indices) {
                val idx = dictIndex[trimmed[i].toString()]
                if (idx == null) {
                    ok = false
                    break
                }
                ids[i] = idx
            }
            if (ok) entries.add(LexiconEntry(trimmed, ids))
        }
        val used = LinkedHashSet<Int>()
        if (entries.isNotEmpty()) {
            used.add(0)
            for (e in entries) for (id in e.ids) used.add(id)
        }
        val usedIds = used.toIntArray()
        val kIndex = if (entries.isEmpty()) IntArray(0) else {
            IntArray(dict.size + 1) { -1 }.also { arr ->
                for (k in usedIds.indices) arr[usedIds[k]] = k
            }
        }
        return LexiconCache(entries, usedIds, kIndex).also {
            cachedLexiconSource = lexicon
            cachedLexicon = it
        }
    }

    private fun decodeCtc(
        logits: Array<FloatArray>,
        box: IntArray,
        lexicon: List<String>,
    ): OcrLine? {
        val cache = lexiconCache(lexicon)
        val entries = cache.entries
        val usedIds = cache.usedIds
        val kIndex = cache.kIndex
        val logProb = if (entries.isEmpty()) emptyArray() else Array(logits.size) { FloatArray(usedIds.size) }

        val sb = StringBuilder()
        var prev = -1
        var probSum = 0f
        var n = 0
        for (t in logits.indices) {
            val dist = logits[t]
            var best = 0
            var bestV = -Float.MAX_VALUE
            var minV = Float.MAX_VALUE
            for (i in dist.indices) {
                val v = dist[i]
                if (v > bestV) { bestV = v; best = i }
                if (v < minV) minV = v
            }
            val isProb = bestV <= 1f && minV >= 0f
            var logSum = 0f
            if (isProb) {
                probSum += bestV
            } else {
                var sum = 0f
                for (v in dist) sum += exp(v - bestV)
                logSum = kotlin.math.ln(sum) + bestV
                probSum += if (sum > 0f) 1f / sum else 0f
            }
            if (entries.isNotEmpty()) {
                val row = logProb[t]
                if (isProb) {
                    for (k in usedIds.indices) {
                        row[k] = kotlin.math.ln(dist[usedIds[k]].coerceAtLeast(1e-9f))
                    }
                } else {
                    for (k in usedIds.indices) {
                        row[k] = dist[usedIds[k]] - logSum
                    }
                }
            }
            n++
            if (best != CTC_BLANK && best != prev) {
                dict.getOrNull(best - 1)?.let { if (it.isNotEmpty()) sb.append(it) }
            }
            prev = best
        }
        val text = sb.toString().trim()
        val lexiconScores = if (entries.isNotEmpty() && n > 0) {
            scoreLexicon(logProb, kIndex, usedIds, entries)
        } else emptyList()
        if (text.isEmpty() && lexiconScores.isEmpty()) return null
        return OcrLine(
            text = text,
            confidence = if (n > 0) probSum / n else 0f,
            left = box[0], top = box[1], right = box[2], bottom = box[3],
            lexicon = lexiconScores,
        )
    }

    private fun scoreLexicon(
        logProb: Array<FloatArray>,
        kIndex: IntArray,
        usedIds: IntArray,
        entries: List<LexiconEntry>,
    ): List<LexiconScore> {
        val blankK = kIndex[0]
        val scored = ArrayList<LexiconScore>(entries.size)
        val negInf = -1e30f
        for (entry in entries) {
            val labelIds = entry.ids
            val len = labelIds.size
            val sLen = 2 * len + 1
            val labels = IntArray(sLen) { if (it and 1 == 0) 0 else labelIds[it / 2] }
            var prev = FloatArray(sLen) { negInf }
            var cur = FloatArray(sLen) { negInf }
            prev[0] = logProb[0][blankK]
            prev[1] = logProb[0][kIndex[labelIds[0]]]
            for (t in 1 until logProb.size) {
                val row = logProb[t]
                for (s in 0 until sLen) {
                    var acc = prev[s]
                    if (s >= 1) acc = logAdd(acc, prev[s - 1])
                    if (s >= 2 && labels[s] != 0 && labels[s] != labels[s - 2]) {
                        acc = logAdd(acc, prev[s - 2])
                    }
                    cur[s] = if (acc <= negInf / 2f) negInf else acc + row[kIndex[labels[s]]]
                }
                val tmp = prev
                prev = cur
                cur = tmp
            }
            val total = logAdd(prev[sLen - 1], prev[sLen - 2])
            if (total <= negInf / 2f) continue
            scored.add(LexiconScore(entry.text, total / len))
        }
        scored.sortByDescending { it.score }
        return scored.take(5)
    }

    private fun logAdd(a: Float, b: Float): Float {
        if (a <= -1e29f) return b
        if (b <= -1e29f) return a
        val hi = max(a, b)
        val lo = min(a, b)
        return hi + kotlin.math.ln(1f + exp(lo - hi))
    }

    // ---- 像素工具 ----

    private fun normalizeChw(pixels: IntArray, w: Int, h: Int, scratch: Scratch): FloatArray {
        val plane = w * h
        val size = 3 * plane
        val out = if (scratch.input.size >= size) scratch.input else FloatArray(size).also { scratch.input = it }
        for (i in 0 until plane) {
            val p = pixels[i]
            out[i] = ((p shr 16 and 0xFF) / 255f - 0.5f) / 0.5f
            out[plane + i] = ((p shr 8 and 0xFF) / 255f - 0.5f) / 0.5f
            out[2 * plane + i] = ((p and 0xFF) / 255f - 0.5f) / 0.5f
        }
        return out
    }

    private fun cropPixels(pixels: IntArray, w: Int, h: Int, box: IntArray, scratch: Scratch): IntArray {
        val l = box[0].coerceIn(0, w - 1)
        val t = box[1].coerceIn(0, h - 1)
        val r = box[2].coerceIn(l + 1, w)
        val b = box[3].coerceIn(t + 1, h)
        val cw = r - l
        val ch = b - t
        val size = cw * ch
        val out = if (scratch.crop.size >= size) scratch.crop else IntArray(size).also { scratch.crop = it }
        for (y in 0 until ch) {
            System.arraycopy(pixels, (t + y) * w + l, out, y * cw, cw)
        }
        return out
    }

    private fun resizeBilinear(pixels: IntArray, sw: Int, sh: Int, dw: Int, dh: Int, scratch: Scratch): IntArray {
        val size = dw * dh
        val out = if (scratch.resized.size >= size) scratch.resized else IntArray(size).also { scratch.resized = it }
        if (sw == dw && sh == dh) {
            System.arraycopy(pixels, 0, out, 0, size)
            return out
        }
        val xr = sw.toFloat() / dw
        val yr = sh.toFloat() / dh
        for (y in 0 until dh) {
            val fy = (y + 0.5f) * yr - 0.5f
            val y0 = fy.toInt().coerceIn(0, sh - 1)
            val y1 = (y0 + 1).coerceIn(0, sh - 1)
            val wy = (fy - y0).coerceIn(0f, 1f)
            for (x in 0 until dw) {
                val fx = (x + 0.5f) * xr - 0.5f
                val x0 = fx.toInt().coerceIn(0, sw - 1)
                val x1 = (x0 + 1).coerceIn(0, sw - 1)
                val wx = (fx - x0).coerceIn(0f, 1f)
                val p00 = pixels[y0 * sw + x0]
                val p01 = pixels[y0 * sw + x1]
                val p10 = pixels[y1 * sw + x0]
                val p11 = pixels[y1 * sw + x1]
                var r = (p00 shr 16 and 0xFF) * (1 - wx) * (1 - wy) + (p01 shr 16 and 0xFF) * wx * (1 - wy) +
                        (p10 shr 16 and 0xFF) * (1 - wx) * wy + (p11 shr 16 and 0xFF) * wx * wy
                var g = (p00 shr 8 and 0xFF) * (1 - wx) * (1 - wy) + (p01 shr 8 and 0xFF) * wx * (1 - wy) +
                        (p10 shr 8 and 0xFF) * (1 - wx) * wy + (p11 shr 8 and 0xFF) * wx * wy
                var b = (p00 and 0xFF) * (1 - wx) * (1 - wy) + (p01 and 0xFF) * wx * (1 - wy) +
                        (p10 and 0xFF) * (1 - wx) * wy + (p11 and 0xFF) * wx * wy
                val ri = r.roundToInt().coerceIn(0, 255)
                val gi = g.roundToInt().coerceIn(0, 255)
                val bi = b.roundToInt().coerceIn(0, 255)
                out[y * dw + x] = (ri shl 16) or (gi shl 8) or bi or (-0x1000000)
            }
        }
        return out
    }

    override fun close() {
        detSession.close()
        recSession.close()
    }

    private companion object {
        const val DET_MAX_SIDE = 720
        const val DET_BIN_THRESHOLD = 0.3f
        const val UNCLIP_X = 0.6f
        const val UNCLIP_Y = 0.4f
        const val MIN_LINE_HEIGHT = 10
        const val MAX_ASPECT = 120f
        const val REC_HEIGHT = 48
        const val REC_MAX_WIDTH = 960
        const val CTC_BLANK = 0
    }
}
