package io.github.kouseki224.petitdiary.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OverlayTextTest {
    @Test
    fun catchUnitFollowsTodayCategoryMix() {
        assertEquals("个", OverlayText.catchUnit(0, 0, 0))
        assertEquals("条", OverlayText.catchUnit(3, 0, 0))
        assertEquals("只", OverlayText.catchUnit(0, 2, 0))
        assertEquals("只", OverlayText.catchUnit(0, 0, 4))
        assertEquals("只", OverlayText.catchUnit(0, 2, 1))
        assertEquals("个", OverlayText.catchUnit(3, 1, 0))
        assertEquals("个", OverlayText.catchUnit(1, 0, 1))
    }

    @Test
    fun tickerLabelShowsSpeciesCountAndRadiantMark() {
        assertEquals("鳀鱼 +1", OverlayText.tickerLabel("鳀鱼", 1, false))
        assertEquals("鳀鱼 ×3", OverlayText.tickerLabel("鳀鱼", 3, false))
        assertEquals("✦ 鳀鱼 +1", OverlayText.tickerLabel("鳀鱼", 1, true))
    }
}
