package io.github.kouseki224.petitdiary.recognition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ToastVisualGateTest {
    private fun canvas(w: Int, h: Int, bg: Int) = IntArray(w * h) { bg }

    @Test
    fun blankDarkFrameHasNoToastVisual() {
        val px = canvas(120, 60, 0xFF202020.toInt())
        val m = analyzeToastVisual(px, 120, 60)
        assertEquals(0, m.whitePx)
        assertFalse(m.likelyToast)
        assertEquals(0f, m.score)
    }

    @Test
    fun darkPillWithWhiteTextLooksLikeToast() {
        val w = 120
        val h = 60
        val px = canvas(w, h, 0xFF202020.toInt())
        // dark translucent pill
        for (y in 18 until 42) for (x in 8 until 70) px[y * w + x] = 0xFF30362C.toInt()
        // white text pixels inside pill
        for (y in 24 until 36) for (x in 20 until 26) px[y * w + x] = 0xFFFFFFFF.toInt()
        val m = analyzeToastVisual(px, w, h)
        assertTrue(m.whitePx >= 10)
        assertTrue(m.likelyToast)
        assertTrue(m.score > 0f)
    }

    @Test
    fun toastVisualRequiresBadgeAndDarkPill() {
        val w = 240
        val h = 120
        val rh = 24f
        val left = 90f
        val cy = 60f
        val cx = left - 1.19f * rh
        val px = canvas(w, h, 0xFF8FA84A.toInt())
        for (y in 32 until 88) for (x in 20 until 200) px[y * w + x] = 0xFF27361F.toInt()
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - cx
            val dy = y - cy
            if (dx * dx + dy * dy <= (rh * 0.86f) * (rh * 0.86f)) px[y * w + x] = 0xFFC8BFA0.toInt()
        }
        for (y in 50 until 72) for (x in 90 until 96) px[y * w + x] = 0xFFFFFFFF.toInt()
        for (y in 50 until 72) for (x in 106 until 112) px[y * w + x] = 0xFFFFFFFF.toInt()
        val row = listOf(LineBox("测试", 0.9f, left, cy - rh / 2, left + 50f, cy + rh / 2))
        assertTrue(analyzeRowToastVisual(px, w, h, row).strong)
        val empty = canvas(w, h, 0xFF202020.toInt())
        assertFalse(analyzeRowToastVisual(empty, w, h, row).strong)
    }
}
