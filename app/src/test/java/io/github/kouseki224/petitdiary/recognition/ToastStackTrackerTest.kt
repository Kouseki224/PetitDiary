package io.github.kouseki224.petitdiary.recognition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ToastStackTrackerTest {
    private fun row(key: String) = RowMatch(
        key = key,
        displayText = key,
        species = null,
        fuzzy = false,
        candidates = emptyList(),
        toastLike = true,
        ocrTexts = listOf(key),
    )

    @Test
    fun emitsOnlyWhenCountIncreases() {
        val t = ToastStackTracker()
        assertEquals(1, t.update(1_000, listOf(row("鳀鱼"))).size)
        assertTrue(t.update(1_500, listOf(row("鳀鱼"))).isEmpty())
        assertEquals(1, t.update(2_000, listOf(row("鳀鱼"), row("鳀鱼"))).size)
        assertTrue(t.update(2_500, listOf(row("鳀鱼"), row("鳀鱼"))).isEmpty())
    }

    @Test
    fun emitsAgainAfterGapClearsCounts() {
        val t = ToastStackTracker()
        assertEquals(1, t.update(1_000, listOf(row("鳀鱼"))).size)
        assertTrue(t.update(1_500, emptyList()).isEmpty())
        assertEquals(1, t.update(2_000, listOf(row("鲑鱼"))).size)
        assertEquals(1, t.update(2_500, listOf(row("鳀鱼"))).size)
    }

    @Test
    fun shortEmptyFrameWithinGraceDoesNotResetCounts() {
        val t = ToastStackTracker()
        assertEquals(1, t.update(1_000, listOf(row("鳀鱼"))).size)
        assertTrue(t.update(1_200, emptyList()).isEmpty())
        assertTrue(t.update(1_300, listOf(row("鳀鱼"))).isEmpty())
        assertTrue(t.update(1_800, emptyList()).isEmpty())
        assertEquals(1, t.update(2_300, listOf(row("鳀鱼"))).size)
    }
}
