package io.github.kouseki224.petitdiary.recognition

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.media.Image
import android.util.Log
import io.github.kouseki224.petitdiary.vision.applyLowSpinDefaults
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// 赶海目标检测：YOLO15 轻量检测模型（0..9 为可采集目标，10..14 忽略）。
// 只在赶海/自动模式且 HUD/历史提示为赶海时低频运行，结果仅作类别提示与目标消失后的采集提速，失败完全回落。
data class BeachThumb(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
)

data class BeachTarget(
    val classId: Int,
    val confidence: Float,
    val cxNorm: Float,
    val cyNorm: Float,
)

data class BeachScanResult(
    val available: Boolean,
    val targets: List<BeachTarget>,
) {
    val targetCount: Int get() = targets.size
    val warning: Boolean get() = targets.any { it.classId == 9 }
}

object BeachSampler {
    fun sample(image: Image, screenW: Int, screenH: Int, maxWidth: Int = 640): BeachThumb? {
        if (screenW < 160 || screenH < 120) return null
        val plane = image.planes.firstOrNull() ?: return null
        if (plane.pixelStride < 3) return null
        val buffer = plane.buffer
        val limit = buffer.limit()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val outW = min(maxWidth, screenW)
        val outH = max(96, (screenH.toLong() * outW / screenW).toInt().coerceAtMost(720))
        val pixels = IntArray(outW * outH)
        val sxStep = screenW.toFloat() / outW
        val syStep = screenH.toFloat() / outH
        for (y in 0 until outH) {
            val sy = ((y + 0.5f) * syStep).toInt().coerceIn(0, screenH - 1)
            val rowBase = sy * rowStride
            val dstBase = y * outW
            for (x in 0 until outW) {
                val sx = ((x + 0.5f) * sxStep).toInt().coerceIn(0, screenW - 1)
                val idx = rowBase + sx * pixelStride
                if (idx + 2 >= limit) {
                    pixels[dstBase + x] = 0xFF000000.toInt()
                    continue
                }
                val r = buffer.get(idx + 2).toInt() and 0xFF
                val g = buffer.get(idx + 1).toInt() and 0xFF
                val b = buffer.get(idx).toInt() and 0xFF
                pixels[dstBase + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return BeachThumb(outW, outH, pixels)
    }
}

class BeachTargetDetector(private val context: Context) {
    private companion object {
        const val TAG = "BeachDetector"
        const val MODEL_ASSET = "model/beach/beachcombing_det_int8.onnx"
        const val NUM_CLASSES = 15
        const val ATTRS = 4 + NUM_CLASSES
        const val DEFAULT_W = 640
        const val DEFAULT_H = 384
        const val NMS_IOU = 0.45f
    }

    private var loadAttempted = false
    private var ready = false
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var inputName = "images"
    private var outputName = "output0"
    private var inputW = DEFAULT_W
    private var inputH = DEFAULT_H
    private var scratch = FloatArray(0)

    @Synchronized
    private fun ensureLoaded(): Boolean {
        if (loadAttempted) return ready
        loadAttempted = true
        return try {
            val modelBytes = context.assets.open(MODEL_ASSET).use { it.readBytes() }
            val ortEnv = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply { applyLowSpinDefaults(1) }
            val sess = try {
                ortEnv.createSession(modelBytes, opts)
            } finally {
                runCatching { opts.close() }
            }
            val inN = sess.inputNames.firstOrNull() ?: "images"
            val outN = sess.outputNames.firstOrNull() ?: "output0"
            var iw = DEFAULT_W
            var ih = DEFAULT_H
            val info = sess.inputInfo[inN]?.info as? TensorInfo
            val shape = info?.shape
            if (shape != null && shape.size == 4) {
                if (shape[2] > 0) ih = shape[2].toInt()
                if (shape[3] > 0) iw = shape[3].toInt()
                // 动态尺寸时限制默认分辨率，避免中端机单帧推理过重
                if (iw <= 0 || iw > 1280) iw = DEFAULT_W
                if (ih <= 0 || ih > 768) ih = DEFAULT_H
            }
            env = ortEnv
            session = sess
            inputName = inN
            outputName = outN
            inputW = iw
            inputH = ih
            scratch = FloatArray(3 * iw * ih)
            ready = true
            true
        } catch (t: Throwable) {
            Log.w(TAG, "beach detector load failed", t)
            ready = false
            false
        }
    }

    fun detect(thumb: BeachThumb): BeachScanResult {
        if (!ensureLoaded()) return BeachScanResult(false, emptyList())
        val ortEnv = env ?: return BeachScanResult(false, emptyList())
        val ortSess = session ?: return BeachScanResult(false, emptyList())
        val iw = inputW
        val ih = inputH
        val plane = iw * ih
        if (scratch.size < 3 * plane) scratch = FloatArray(3 * plane)
        val scale = min(iw.toFloat() / thumb.width, ih.toFloat() / thumb.height)
        val nw = (thumb.width * scale).roundToInt().coerceIn(1, iw)
        val nh = (thumb.height * scale).roundToInt().coerceIn(1, ih)
        val padX = (iw - nw) / 2
        val padY = (ih - nh) / 2
        val pad = 114f / 255f
        java.util.Arrays.fill(scratch, 0, 3 * plane, pad)
        for (y in 0 until nh) {
            val sy = ((y + 0.5f) / scale).toInt().coerceIn(0, thumb.height - 1)
            val srcBase = sy * thumb.width
            val dstRow = (padY + y) * iw + padX
            for (x in 0 until nw) {
                val sx = ((x + 0.5f) / scale).toInt().coerceIn(0, thumb.width - 1)
                val p = thumb.pixels[srcBase + sx]
                val idx = dstRow + x
                scratch[idx] = ((p shr 16) and 0xFF) / 255f
                scratch[plane + idx] = ((p shr 8) and 0xFF) / 255f
                scratch[2 * plane + idx] = (p and 0xFF) / 255f
            }
        }
        return try {
            OnnxTensor.createTensor(
                ortEnv,
                FloatBuffer.wrap(scratch),
                longArrayOf(1, 3, ih.toLong(), iw.toLong()),
            ).use { input ->
                ortSess.run(mapOf(inputName to input)).use { results ->
                    val entry = results.firstOrNull { it.key == outputName } ?: results.iterator().next()
                    val raw = flattenFloats(entry.value.value) ?: return@use BeachScanResult(true, emptyList())
                    val shape = (entry.value as? OnnxTensor)?.info?.shape
                    val boxes = decode(raw, shape, scale, padX, padY, thumb.width, thumb.height)
                    val kept = nms(boxes)
                    BeachScanResult(true, kept.map {
                        BeachTarget(
                            classId = it.cls,
                            confidence = it.score,
                            cxNorm = ((it.x1 + it.x2) * 0.5f) / thumb.width,
                            cyNorm = ((it.y1 + it.y2) * 0.5f) / thumb.height,
                        )
                    }.sortedByDescending { it.confidence })
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "beach infer failed", t)
            BeachScanResult(false, emptyList())
        }
    }

    private data class Box(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val score: Float, val cls: Int)

    private fun classThreshold(cls: Int): Float = when (cls) {
        0, 1, 2, 3 -> 0.45f
        4 -> 0.55f
        5, 6 -> 0.30f
        7, 8, 9 -> 0.30f
        else -> 2f
    }

    private fun decode(
        raw: FloatArray,
        shape: LongArray?,
        scale: Float,
        padX: Int,
        padY: Int,
        srcW: Int,
        srcH: Int,
    ): List<Box> {
        var channelsFirst = true
        var anchors = 0
        if (shape != null && shape.size >= 3 && shape[shape.size - 2] * shape[shape.size - 1] <= raw.size * 2L) {
            val d0 = shape[shape.size - 2].toInt()
            val d1 = shape[shape.size - 1].toInt()
            if (d0 == ATTRS && d1 != ATTRS) {
                channelsFirst = true
                anchors = d1
            } else if (d1 == ATTRS && d0 != ATTRS) {
                channelsFirst = false
                anchors = d0
            } else {
                channelsFirst = d0 <= d1
                anchors = if (channelsFirst) d1 else d0
            }
        }
        if (anchors <= 0 || anchors.toLong() * ATTRS > raw.size) {
            if (raw.size % ATTRS != 0) return emptyList()
            anchors = raw.size / ATTRS
            channelsFirst = true
        }
        if (anchors <= 0 || anchors.toLong() * ATTRS > raw.size) return emptyList()
        val inv = 1f / scale
        val out = ArrayList<Box>()
        for (i in 0 until anchors) {
            var bestCls = -1
            var bestScore = -1f
            for (c in 0 until 10) {
                val s = if (channelsFirst) raw[(4 + c) * anchors + i] else raw[i * ATTRS + 4 + c]
                if (!s.isFinite()) continue
                val thr = classThreshold(c)
                if (s >= thr && s > bestScore) {
                    bestScore = s
                    bestCls = c
                }
            }
            if (bestCls < 0) continue
            val cx = if (channelsFirst) raw[i] else raw[i * ATTRS]
            val cy = if (channelsFirst) raw[anchors + i] else raw[i * ATTRS + 1]
            val bw = if (channelsFirst) raw[2 * anchors + i] else raw[i * ATTRS + 2]
            val bh = if (channelsFirst) raw[3 * anchors + i] else raw[i * ATTRS + 3]
            if (!cx.isFinite() || !cy.isFinite() || !bw.isFinite() || !bh.isFinite() || bw <= 0f || bh <= 0f) continue
            val ox = (cx - padX) * inv
            val oy = (cy - padY) * inv
            val ow = bw * inv
            val oh = bh * inv
            val x1 = (ox - ow * 0.5f).coerceIn(0f, srcW.toFloat())
            val y1 = (oy - oh * 0.5f).coerceIn(0f, srcH.toFloat())
            val x2 = (ox + ow * 0.5f).coerceIn(0f, srcW.toFloat())
            val y2 = (oy + oh * 0.5f).coerceIn(0f, srcH.toFloat())
            if (x2 <= x1 || y2 <= y1) continue
            out.add(Box(x1, y1, x2, y2, bestScore, bestCls))
        }
        return out
    }

    private fun nms(boxes: List<Box>): List<Box> {
        val kept = ArrayList<Box>()
        val byClass = boxes.groupBy { it.cls }
        for ((_, group) in byClass) {
            val sorted = group.sortedByDescending { it.score }.toMutableList()
            while (sorted.isNotEmpty()) {
                val a = sorted.removeAt(0)
                kept.add(a)
                sorted.removeAll { b -> iou(a, b) > NMS_IOU }
            }
        }
        return kept
    }

    private fun iou(a: Box, b: Box): Float {
        val ix1 = max(a.x1, b.x1)
        val iy1 = max(a.y1, b.y1)
        val ix2 = min(a.x2, b.x2)
        val iy2 = min(a.y2, b.y2)
        val iw = max(0f, ix2 - ix1)
        val ih = max(0f, iy2 - iy1)
        val inter = iw * ih
        val ua = (a.x2 - a.x1) * (a.y2 - a.y1) + (b.x2 - b.x1) * (b.y2 - b.y1) - inter
        return if (ua <= 1e-6f) 0f else inter / ua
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
