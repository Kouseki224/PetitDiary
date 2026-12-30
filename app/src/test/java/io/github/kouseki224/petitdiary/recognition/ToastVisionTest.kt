package io.github.kouseki224.petitdiary.recognition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ToastVisionTest {
    private fun box(text: String, left: Float, top: Float, right: Float, bottom: Float) =
        LineBox(text, 0.9f, left, top, right, bottom)

    @Test
    fun sanityFilterRejectsTopTinyHugeAndWideLines() {
        val cropW = 200
        val cropH = 100
        val ok = box("鳀鱼", 20f, 20f, 70f, 40f)
        val tooHigh = box("备忘", 20f, 5f, 70f, 25f)
        val tooSmall = box("小字", 20f, 20f, 70f, 21f)
        val tooWide = box("很长", 0f, 20f, 195f, 40f)
        val tooTall = box("超高", 20f, 10f, 70f, 70f)
        val kept = sanityFilter(listOf(ok, tooHigh, tooSmall, tooWide, tooTall), cropW, cropH, 0.1f)
        assertEquals(listOf(ok), kept)
    }

    @Test
    fun clusterRowsGroupsByCenterYTolerance() {
        val a1 = box("鳀", 10f, 20f, 20f, 32f)
        val a2 = box("鱼", 22f, 21f, 34f, 33f)
        val b = box("鲑鱼", 12f, 80f, 50f, 92f)
        val rows = clusterRows(listOf(b, a2, a1))
        assertEquals(2, rows.size)
        assertEquals(listOf(a1, a2), rows[0])
        assertEquals(listOf(b), rows[1])
    }

    @Test
    fun glyphMaskDetectsWhiteTextContentChanges() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        val full = IntArray(16 * 8) { white }
        val half = IntArray(16 * 8) { i -> if (i % 16 < 8) white else black }
        val dark = IntArray(16 * 8) { black }

        val fullMask = extractGlyphMask(full, 16, 8)
        val halfMask = extractGlyphMask(half, 16, 8)
        val darkMask = extractGlyphMask(dark, 16, 8)

        assertEquals(32, fullMask.ones)
        assertEquals(16, halfMask.ones)
        assertEquals(0, darkMask.ones)
        assertTrue(fullMask.sameContentAs(extractGlyphMask(full, 16, 8)))
        assertFalse(fullMask.sameContentAs(halfMask))
        assertEquals(0.5f, fullMask.diffRatio(halfMask))
        assertEquals(0f, darkMask.diffRatio(darkMask))
    }
}
