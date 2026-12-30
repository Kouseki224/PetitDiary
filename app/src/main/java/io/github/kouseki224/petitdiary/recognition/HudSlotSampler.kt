package io.github.kouseki224.petitdiary.recognition

import android.media.Image
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// 从 MediaProjection 整屏 Image 中抽取 1280x720 基准的三个 HUD 槽位，
// 每个槽位按盒式面积降采样为 32x32 RGB 供 HUD 小模型推理（避免整屏拷贝）。
object HudSlotSampler {
    data class SlotSpec(val cx: Float, val cy: Float, val radius: Float)

    data class TopSlots(val phone: SlotSpec, val backpack: SlotSpec)

    fun slots(screenW: Int, screenH: Int): Triple<SlotSpec, SlotSpec, SlotSpec> {
        val scale = screenH / 720f
        val rawV = 720.0 * screenW / (1280.0 * screenH)
        val vertical = if (rawV >= 0.9999) 1.0 else rawV.coerceIn(0.5, 1.0)
        val castY = screenH - 174f * scale
        val wheelBaseY = screenH - 360f * scale
        val wheelY = if (vertical < 0.9999) {
            (screenH - (screenH - wheelBaseY) * vertical).toFloat()
        } else wheelBaseY
        val cast = SlotSpec(screenW - 144f * scale, castY, 90f * scale)
        val wheel = SlotSpec(screenW - 115f * scale, wheelY, 52f * scale)
        val sprint = SlotSpec(screenW - 320f * scale, screenH - 145f * scale, 52f * scale)
        return Triple(cast, wheel, sprint)
    }

    fun topSlots(screenW: Int, screenH: Int): TopSlots {
        val s = minOf(screenW / 1280f, screenH / 720f)
        return TopSlots(
            phone = SlotSpec(61f * s, 48f * s, 35f * s),
            backpack = SlotSpec(screenW - 53f * s, 49f * s, 35f * s),
        )
    }

    fun sample(image: Image, screenW: Int, screenH: Int): HudFrameInput? {
        if (screenW < 320 || screenH < 240) return null
        val planes = image.planes
        if (planes.isEmpty()) return null
        val plane = planes[0]
        if (plane.pixelStride < 3) return null
        val buffer = plane.buffer
        val bufLimit = buffer.limit()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val (castSpec, wheelSpec, sprintSpec) = slots(screenW, screenH)
        val top = topSlots(screenW, screenH)
        fun sampleSlot(spec: SlotSpec): ByteArray? {
            val l = (spec.cx - spec.radius).roundToInt().coerceIn(0, screenW - 1)
            val r = (spec.cx + spec.radius).roundToInt().coerceIn(l + 1, screenW)
            val t = (spec.cy - spec.radius).roundToInt().coerceIn(0, screenH - 1)
            val b = (spec.cy + spec.radius).roundToInt().coerceIn(t + 1, screenH)
            val rw = r - l
            val rh = b - t
            if (rw < 4 || rh < 4) return null
            val out = ByteArray(32 * 32 * 3)
            for (dy in 0 until 32) {
                val fy0 = dy * rh / 32.0
                val fy1 = (dy + 1) * rh / 32.0
                val iy0 = floor(fy0).toInt().coerceIn(0, rh - 1)
                val iy1 = ceil(fy1).toInt().coerceIn(iy0 + 1, rh)
                for (dx in 0 until 32) {
                    val fx0 = dx * rw / 32.0
                    val fx1 = (dx + 1) * rw / 32.0
                    val ix0 = floor(fx0).toInt().coerceIn(0, rw - 1)
                    val ix1 = ceil(fx1).toInt().coerceIn(ix0 + 1, rw)
                    var sr = 0
                    var sg = 0
                    var sb = 0
                    var n = 0
                    for (y in iy0 until iy1) {
                        val rowBase = (t + y) * rowStride
                        for (x in ix0 until ix1) {
                            val idx = rowBase + (l + x) * pixelStride
                            if (idx + 2 >= bufLimit) continue
                            sr += buffer.get(idx).toInt() and 0xFF
                            sg += buffer.get(idx + 1).toInt() and 0xFF
                            sb += buffer.get(idx + 2).toInt() and 0xFF
                            n++
                        }
                    }
                    if (n == 0) return null
                    val base = (dy * 32 + dx) * 3
                    out[base] = (sr / n).toByte()
                    out[base + 1] = (sg / n).toByte()
                    out[base + 2] = (sb / n).toByte()
                }
            }
            return out
        }
        val cast = sampleSlot(castSpec) ?: return null
        val wheel = sampleSlot(wheelSpec) ?: return null
        val sprint = sampleSlot(sprintSpec) ?: return null
        return HudFrameInput(
            cast = cast,
            wheel = wheel,
            sprint = sprint,
            topPhone = runCatching { sampleSlot(top.phone) }.getOrNull(),
            topBackpack = runCatching { sampleSlot(top.backpack) }.getOrNull(),
        )
    }
}
