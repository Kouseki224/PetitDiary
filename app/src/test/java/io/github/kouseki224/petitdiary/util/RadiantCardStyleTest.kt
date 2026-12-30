package io.github.kouseki224.petitdiary.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RadiantCardStyleTest {
    @Test
    fun uniformBufferStaysUniform() {
        val pixels = IntArray(16) { 0xFF123456.toInt() }
        repeat(3) { boxBlurArgb(pixels, 4, 4, 2) }
        assertTrue(pixels.all { it == 0xFF123456.toInt() })
    }

    @Test
    fun blurSpreadsImpulseAndPreservesAlpha() {
        val w = 9
        val h = 9
        val pixels = IntArray(w * h) { 0xFF000000.toInt() }
        pixels[4 * w + 4] = 0xFFFFFFFF.toInt()
        repeat(3) { boxBlurArgb(pixels, w, h, 2) }
        assertTrue((pixels[4 * w + 4] shr 16 and 0xFF) in 1..254)
        assertTrue((pixels[4 * w + 3] shr 16 and 0xFF) > 0)
        assertTrue(pixels.all { ((it ushr 24) and 0xFF) == 0xFF })
    }

    @Test
    fun invalidInputsAreIgnored() {
        val pixels = IntArray(4) { 0xFF010203.toInt() }
        boxBlurArgb(pixels, 4, 4, 0)
        boxBlurArgb(pixels, 3, 2, 1)
        assertEquals(0xFF010203.toInt(), pixels[0])
        assertEquals(4, pixels.size)
    }
}
