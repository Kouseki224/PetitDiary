package io.github.kouseki224.petitdiary.recognition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OcrRoiFingerprintTest {
    private fun gray(v: Int): Int = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    @Test
    fun fingerprintIgnoresUnchangedImage() {
        val w = 64
        val h = 32
        val px = IntArray(w * h) { gray(40) }
        for (y in 8 until 24) for (x in 12 until 48) px[y * w + x] = gray(230)
        val a = computeOcrRoiFingerprint(px, w, h)
        val b = computeOcrRoiFingerprint(px.copyOf(), w, h)
        assertTrue(a.valid)
        val diff = compareOcrRoiFingerprints(a, b)
        assertEquals(0f, diff.mad)
        assertEquals(0f, diff.maxCellDiff)
        assertEquals(0, diff.maxSpanDiff)
    }

    @Test
    fun fingerprintToleratesTinyNoiseButDetectsTextChange() {
        val w = 64
        val h = 32
        val base = IntArray(w * h) { gray(80) }
        val noise = IntArray(w * h) { i -> gray(if (i % 2 == 0) 81 else 80) }
        val changed = base.copyOf()
        for (y in 10 until 22) for (x in 14 until 20) changed[y * w + x] = gray(250)

        val fp = computeOcrRoiFingerprint(base, w, h)
        val fpNoise = computeOcrRoiFingerprint(noise, w, h)
        val fpChanged = computeOcrRoiFingerprint(changed, w, h)

        val noiseDiff = compareOcrRoiFingerprints(fp, fpNoise)
        assertTrue(noiseDiff.mad <= 1.2f)
        assertTrue(noiseDiff.maxCellDiff <= 6f)
        assertTrue(noiseDiff.maxSpanDiff <= 18)

        val changedDiff = compareOcrRoiFingerprints(fp, fpChanged)
        assertTrue(changedDiff.mad > 1.2f || changedDiff.maxCellDiff > 6f || changedDiff.maxSpanDiff > 18)
    }

    @Test
    fun cacheReturnsValueWithinTtlAndStrictDiffOnly() {
        val w = 32
        val h = 16
        val base = IntArray(w * h) { gray(60) }
        val fp = computeOcrRoiFingerprint(base, w, h)
        val cache = OcrRoiFingerprintCache<List<String>>(ttlMs = 2500L)
        cache.store("dialogue", fp, listOf("捕获了鳀鱼"), 1000L)

        assertNotNull(cache.lookup("dialogue", fp, 3500L))
        assertNull(cache.lookup("dialogue", fp, 3501L))
        assertNull(cache.lookup("profile", fp, 1500L))

        cache.store("dialogue", fp, listOf("捕获了鲑鱼"), 4000L)
        val changed = base.copyOf()
        for (i in 0 until 64) changed[i] = gray(250)
        val fpChanged = computeOcrRoiFingerprint(changed, w, h)
        assertNull(cache.lookup("dialogue", fpChanged, 4500L))
        assertEquals(listOf("捕获了鲑鱼"), cache.lookup("dialogue", fp, 4500L))
    }
}
