package io.github.kouseki224.petitdiary.recognition

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import io.github.kouseki224.petitdiary.vision.applyLowSpinDefaults
import io.github.kouseki224.petitdiary.data.CatalogRepository
import io.github.kouseki224.petitdiary.data.Species
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

// OCR 未命中/低置信时的图标兜底：图标 embedding 模型 + 原型库。
// 只在识别到收获弹窗时调用；非目标物品原型参与全局否决，避免把场景图标误认成生物。
class IconFallbackRecognizer(
    private val context: Context,
    private val catalog: CatalogRepository,
) {
    data class CropRect(val cx: Float, val cy: Float, val side: Float)

    // 与图标模型的 quality[5]/state[4] 输出头对应
    enum class IconQuality(val label: String) {
        Normal("普通"),
        Blue("蓝"),
        Purple("紫"),
        Gold("金"),
        Radiant("焕彩"),
    }

    data class IconQualityResult(
        val quality: IconQuality,
        val confidence: Float,
        val probs: FloatArray,
        val selectedProb: Float,
        val cooldownProb: Float,
        val newBadgeProb: Float,
        val specialBadgeProb: Float,
    )

    data class IconResult(
        val species: Species?,
        val cosine: Float,
        val margin: Float,
        val vetoed: Boolean,
        val confident: Boolean,
        val strict: Boolean,
        val quality: IconQualityResult? = null,
    )
    data class Outcome(val available: Boolean, val result: IconResult?)

    private companion object {
        const val TAG = "IconFallback"
        const val INPUT_SIZE = 96
        const val EMBED_DIM = 128
        const val BANK_HEADER_BYTES = 20
        const val BANK_MAGIC = "BPBK"
        const val MIN_COS = 0.72f
        const val MIN_MARGIN = 0.06f
        const val STRICT_COS = 0.80f
        const val STRICT_MARGIN = 0.10f
        const val MAX_PROBES = 9
    }

    private var loadAttempted = false
    private var ready = false
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var inputName: String = "input"
    private var numClasses = 0
    private var prototypes: FloatArray = FloatArray(0)
    private var targetSpecies: Array<Species?> = emptyArray()
    private val inputScratch = FloatArray(3 * INPUT_SIZE * INPUT_SIZE)

    @Synchronized
    private fun ensureLoaded(): Boolean {
        if (loadAttempted) return ready
        loadAttempted = true
        return try {
            val ourById = catalog.all().associateBy { it.id }
            if (ourById.isEmpty()) throw IllegalStateException("catalog empty")
            val bankBytes = context.assets.open("model/icon/backpack_item_bank.bin").use { it.readBytes() }
            val buf = ByteBuffer.wrap(bankBytes).order(ByteOrder.LITTLE_ENDIAN)
            val magic = ByteArray(4)
            buf.get(magic)
            if (String(magic, Charsets.US_ASCII) != BANK_MAGIC) throw IllegalStateException("bad bank magic")
            val version = buf.int
            val classes = buf.int
            val embedDim = buf.int
            val metaLen = buf.int
            if (version != 1 || embedDim != EMBED_DIM || classes !in 1..200000) {
                throw IllegalStateException("unsupported bank version=$version classes=$classes dim=$embedDim")
            }
            if (metaLen < 0 || BANK_HEADER_BYTES + metaLen > bankBytes.size) {
                throw IllegalStateException("bad bank metadata length")
            }
            val metaBytes = ByteArray(metaLen)
            buf.get(metaBytes)
            val meta = JSONObject(String(metaBytes, Charsets.UTF_8))
            val itemIdsArr = meta.optJSONArray("item_ids")
                ?: throw IllegalStateException("bank meta missing item_ids")
            if (itemIdsArr.length() != classes) throw IllegalStateException("item_ids size mismatch")
            val payloadStart = BANK_HEADER_BYTES + metaLen
            val expectedPayload = classes * embedDim * 2
            if (bankBytes.size - payloadStart != expectedPayload) {
                throw IllegalStateException("bank payload size mismatch")
            }
            val targets = arrayOfNulls<Species>(classes)
            var targetCount = 0
            for (i in 0 until classes) {
                val itemId = itemIdsArr.optInt(i, 0)
                val sp = ourById[itemId.toString()]
                if (sp != null) {
                    targets[i] = sp
                    targetCount++
                }
            }
            if (targetCount == 0) throw IllegalStateException("no target species mapped in bank")

            val protos = FloatArray(classes * embedDim)
            var pos = payloadStart
            for (i in 0 until classes) {
                val base = i * embedDim
                var normSq = 0.0
                for (d in 0 until embedDim) {
                    val lo = bankBytes[pos++].toInt() and 0xFF
                    val hi = bankBytes[pos++].toInt() and 0xFF
                    val v = halfToFloat(lo or (hi shl 8))
                    protos[base + d] = v
                    normSq += v.toDouble() * v.toDouble()
                }
                val norm = sqrt(normSq).toFloat()
                if (!norm.isFinite() || norm < 1e-6f) {
                    throw IllegalStateException("degenerate prototype row $i")
                }
                val inv = 1f / norm
                for (d in 0 until embedDim) protos[base + d] *= inv
            }

            val modelBytes = context.assets.open("model/icon/backpack_item_int8.onnx").use { it.readBytes() }
            val ortEnv = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply { applyLowSpinDefaults(1) }
            val sess = try {
                ortEnv.createSession(modelBytes, opts)
            } finally {
                runCatching { opts.close() }
            }
            val inName = sess.inputNames.firstOrNull() ?: "input"

            env = ortEnv
            session = sess
            inputName = inName
            numClasses = classes
            prototypes = protos
            targetSpecies = targets
            ready = true
            true
        } catch (t: Throwable) {
            Log.w(TAG, "icon fallback load failed", t)
            ready = false
            false
        }
    }

    fun recognize(
        pixels: IntArray,
        width: Int,
        height: Int,
        row: List<LineBox>?,
        categoryHint: String? = null,
        maxProbes: Int = MAX_PROBES,
    ): Outcome {
        if (!ensureLoaded()) return Outcome(available = false, result = null)
        val crops = buildCrops(width, height, row)
        var best: IconResult? = null
        var probes = 0
        var inferred = 0
        val probeLimit = maxProbes.coerceIn(1, MAX_PROBES)
        for (crop in crops) {
            if (probes >= probeLimit) break
            probes++
            val r = runCrop(pixels, width, height, crop, categoryHint) ?: continue
            inferred++
            if (best == null || isBetter(r, best)) best = r
            if (r.confident) break
        }
        if (inferred == 0) return Outcome(available = false, result = best)
        return Outcome(available = true, result = best)
    }

    private fun isBetter(a: IconResult, b: IconResult): Boolean {
        val aValid = a.species != null && !a.vetoed
        val bValid = b.species != null && !b.vetoed
        if (aValid != bValid) return aValid
        if (aValid) {
            if (a.confident != b.confident) return a.confident
            val delta = a.cosine - b.cosine
            // 分数接近时用品质头与图鉴品质的一致度做软加权，避免相近物种裁剪帧抖动
            if (kotlin.math.abs(delta) > 0.02f) return delta > 0f
            val fitA = qualityFit(a)
            val fitB = qualityFit(b)
            if (fitA != fitB) return fitA > fitB
            if (delta != 0f) return delta > 0f
            return a.margin > b.margin
        }
        return a.cosine > b.cosine
    }

    private fun qualityFit(r: IconResult): Float {
        val q = r.quality ?: return 0f
        val idx = when (r.species?.quality) {
            "gray" -> 0
            "purple" -> 2
            "gold" -> 3
            else -> -1
        }
        return if (idx in q.probs.indices) q.probs[idx] else q.confidence
    }

    private fun buildCrops(width: Int, height: Int, row: List<LineBox>?): List<CropRect> {
        val out = ArrayList<CropRect>()
        fun add(cx: Float, cy: Float, side: Float) {
            if (!cx.isFinite() || !cy.isFinite() || !side.isFinite()) return
            val s = side.coerceIn(10f, max(10f, minOf(width, height).toFloat() * 0.9f))
            val r = CropRect(
                cx = cx.coerceIn(0f, width.toFloat()),
                cy = cy.coerceIn(0f, height.toFloat()),
                side = s,
            )
            if (out.none { kotlin.math.abs(it.cx - r.cx) < 0.5f && kotlin.math.abs(it.cy - r.cy) < 0.5f && kotlin.math.abs(it.side - r.side) < 0.5f }) {
                out.add(r)
            }
        }
        if (!row.isNullOrEmpty()) {
            val rh = row.map { it.height }.average().let { if (it.isNaN()) 0.0 else it }.toFloat().coerceAtLeast(4f)
            val left = row.minOf { it.left }
            val cy = row.map { it.cy }.average().let { if (it.isNaN()) 0.0 else it }.toFloat()
            val cx = left - 1.19f * rh
            val icy = cy - 0.10f * rh
            val side = 1.35f * rh
            add(cx, icy, side)
            add(cx, icy, side * 0.84f)
            add(cx, icy, side * 1.15f)
            add(cx - 0.15f * rh, icy, side)
            add(cx + 0.15f * rh, icy, side)
            add(cx, icy - 0.15f * rh, side)
            add(cx, icy + 0.15f * rh, side)
        }
        // OCR 行框缺失/偏差时，按默认裁剪区域的相对位置补几组候选
        // 默认区域(0.48-0.72H)中吐司图标中心约在 0.38H、0.11W，边长约 0.24H
        val fx = width * 0.11f
        val fy = height * 0.38f
        val fside = height * 0.24f
        add(fx, fy, fside)
        add(fx, fy, fside * 0.84f)
        add(fx, fy, fside * 1.18f)
        add(fx + width * 0.04f, fy, fside)
        add(fx - width * 0.04f, fy, fside)
        add(fx, fy - height * 0.06f, fside)
        add(fx, fy + height * 0.06f, fside)
        add(width * 0.16f, fy, fside)
        add(width * 0.22f, fy, fside)
        return out
    }

    private fun runCrop(
        pixels: IntArray,
        width: Int,
        height: Int,
        crop: CropRect,
        categoryHint: String?,
    ): IconResult? {
        val ortEnv = env ?: return null
        val ortSession = session ?: return null
        val plane = INPUT_SIZE * INPUT_SIZE
        val halfSide = crop.side * 0.5f
        val step = crop.side / INPUT_SIZE
        for (y in 0 until INPUT_SIZE) {
            val iy = (crop.cy - halfSide + (y + 0.5f) * step - 0.5f).roundToInt().coerceIn(0, height - 1)
            val rowBase = iy * width
            val outBase = y * INPUT_SIZE
            for (x in 0 until INPUT_SIZE) {
                val ix = (crop.cx - halfSide + (x + 0.5f) * step - 0.5f).roundToInt().coerceIn(0, width - 1)
                val p = pixels[rowBase + ix]
                val idx = outBase + x
                inputScratch[idx] = ((p shr 16) and 0xFF) / 255f
                inputScratch[plane + idx] = ((p shr 8) and 0xFF) / 255f
                inputScratch[2 * plane + idx] = (p and 0xFF) / 255f
            }
        }
        return try {
            OnnxTensor.createTensor(
                ortEnv,
                FloatBuffer.wrap(inputScratch),
                longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong()),
            ).use { tensor ->
                ortSession.run(mapOf(inputName to tensor)).use { results ->
                    var embRaw: FloatArray? = null
                    var qualityRaw: FloatArray? = null
                    var stateRaw: FloatArray? = null
                    val unknown = ArrayList<FloatArray>()
                    for (entry in results) {
                        when (entry.key) {
                            "emb" -> embRaw = flattenFloats(entry.value.value)
                            "quality" -> qualityRaw = flattenFloats(entry.value.value)
                            "state" -> stateRaw = flattenFloats(entry.value.value)
                            else -> flattenFloats(entry.value.value)?.let { unknown.add(it) }
                        }
                    }
                    if (embRaw == null) embRaw = unknown.getOrNull(0)
                    if (qualityRaw == null) qualityRaw = unknown.getOrNull(1)
                    if (stateRaw == null) stateRaw = unknown.getOrNull(2)
                    val raw = embRaw ?: return@use null
                    if (raw.size < EMBED_DIM) return@use null
                    var normSq = 0.0
                    for (i in 0 until EMBED_DIM) {
                        val v = raw[i]
                        if (!v.isFinite()) return@use null
                        normSq += v.toDouble() * v.toDouble()
                    }
                    val norm = sqrt(normSq).toFloat()
                    if (!norm.isFinite() || norm < 1e-6f) return@use null
                    val emb = FloatArray(EMBED_DIM) { raw[it] / norm }

                    var top1 = -2f
                    var top2 = -2f
                    var top1Sp: Species? = null
                    var catTop1 = -2f
                    var catTop2 = -2f
                    var catTop1Sp: Species? = null
                    var bestOther = -2f
                    val n = numClasses
                    val dim = EMBED_DIM
                    val protos = prototypes
                    for (i in 0 until n) {
                        val base = i * dim
                        var s0 = 0f; var s1 = 0f; var s2 = 0f; var s3 = 0f
                        var d = 0
                        while (d + 3 < dim) {
                            s0 += emb[d] * protos[base + d]
                            s1 += emb[d + 1] * protos[base + d + 1]
                            s2 += emb[d + 2] * protos[base + d + 2]
                            s3 += emb[d + 3] * protos[base + d + 3]
                            d += 4
                        }
                        while (d < dim) {
                            s0 += emb[d] * protos[base + d]
                            d++
                        }
                        val dot = (s0 + s1) + (s2 + s3)
                        val sp = targetSpecies[i]
                        if (sp != null) {
                            // 类别提示只做近似并列时的软加权，不再硬裁剪其他类别物种，避免类别误判导致永远识别不到
                            if (dot > top1) {
                                top2 = top1
                                top1 = dot
                                top1Sp = sp
                            } else if (dot > top2) {
                                top2 = dot
                            }
                            if (categoryHint != null && sp.category == categoryHint) {
                                if (dot > catTop1) {
                                    catTop2 = catTop1
                                    catTop1 = dot
                                    catTop1Sp = sp
                                } else if (dot > catTop2) {
                                    catTop2 = dot
                                }
                            }
                        } else if (dot > bestOther) {
                            bestOther = dot
                        }
                    }
                    if (top1Sp == null) return@use null
                    var chosenSp = top1Sp
                    var chosenCos = top1
                    var chosenMargin = if (top2 > -1.5f) top1 - top2 else top1
                    if (categoryHint != null && catTop1Sp != null && chosenSp.category != categoryHint) {
                        val catMargin = if (catTop2 > -1.5f) catTop1 - catTop2 else catTop1
                        val nearTie = kotlin.math.abs(catTop1 - top1) <= 0.015f
                        if (nearTie && catTop1 >= MIN_COS && catMargin >= MIN_MARGIN) {
                            chosenSp = catTop1Sp
                            chosenCos = catTop1
                            chosenMargin = catMargin
                        }
                    }
                    val veto = bestOther > chosenCos + 0.02f
                    val confident = !veto && chosenCos >= MIN_COS && chosenMargin >= MIN_MARGIN
                    val strict = !veto && chosenCos >= STRICT_COS && chosenMargin >= STRICT_MARGIN
                    IconResult(
                        species = chosenSp,
                        cosine = chosenCos,
                        margin = chosenMargin,
                        vetoed = veto,
                        confident = confident,
                        strict = strict,
                        quality = parseQuality(qualityRaw, stateRaw),
                    )
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "icon infer failed", t)
            null
        }
    }

    private fun parseQuality(qualityLogits: FloatArray?, stateLogits: FloatArray?): IconQualityResult? {
        val q = qualityLogits
        if (q == null || q.size < 5 || q.take(5).any { !it.isFinite() }) return null
        var maxLogit = q[0]
        for (i in 1 until 5) if (q[i] > maxLogit) maxLogit = q[i]
        var sum = 0.0
        val exps = FloatArray(5)
        for (i in 0 until 5) {
            val e = kotlin.math.exp((q[i] - maxLogit).toDouble())
            exps[i] = e.toFloat()
            sum += e
        }
        if (!sum.isFinite() || sum <= 1e-12) return null
        var best = 0
        var bestProb = -1f
        val probs = FloatArray(5)
        for (i in 0 until 5) {
            val p = (exps[i] / sum).toFloat()
            probs[i] = p
            if (p > bestProb) {
                bestProb = p
                best = i
            }
        }
        fun sigmoid(v: Float): Float = 1f / (1f + kotlin.math.exp(-v.toDouble()).toFloat())
        val s = stateLogits
        val selected = if (s != null && s.size > 0 && s[0].isFinite()) sigmoid(s[0]) else 0f
        val cooldown = if (s != null && s.size > 1 && s[1].isFinite()) sigmoid(s[1]) else 0f
        val newBadge = if (s != null && s.size > 2 && s[2].isFinite()) sigmoid(s[2]) else 0f
        val special = if (s != null && s.size > 3 && s[3].isFinite()) sigmoid(s[3]) else 0f
        return IconQualityResult(
            quality = IconQuality.values()[best],
            confidence = bestProb,
            probs = probs,
            selectedProb = selected,
            cooldownProb = cooldown,
            newBadgeProb = newBadge,
            specialBadgeProb = special,
        )
    }

    private fun flattenFloats(value: Any?): FloatArray? {
        if (value is FloatArray) return value
        if (value is Array<*>) {
            val list = ArrayList<Float>()
            fun add(v: Any?) {
                when (v) {
                    is FloatArray -> for (f in v) list.add(f)
                    is Array<*> -> for (x in v) add(x)
                }
            }
            add(value)
            return list.toFloatArray()
        }
        return null
    }
}

internal fun halfToFloat(h: Int): Float {
    val sign = (h shr 15) and 1
    val exp = (h shr 10) and 0x1F
    val mant = h and 0x3FF
    val value = when (exp) {
        0 -> if (mant == 0) 0f else Math.scalb(mant.toFloat(), -24)
        31 -> if (mant == 0) Float.POSITIVE_INFINITY else Float.NaN
        else -> Math.scalb(1f + mant / 1024f, exp - 15)
    }
    return if (sign == 1) -value else value
}
