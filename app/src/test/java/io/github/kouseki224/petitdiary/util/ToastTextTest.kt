package io.github.kouseki224.petitdiary.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ToastTextTest {
    @Test
    fun cleansPrefixQuantityAndTraditionalGlyphs() {
        assertEquals("鳀鱼", ToastText.clean("恭喜获得了鳀鱼×2"))
        assertEquals("鳀鱼", ToastText.clean("钓到了鯷鱼×1"))
        assertEquals("鳀鱼", ToastText.clean("鳀鱼 2条"))
        assertEquals("鳀鱼", ToastText.clean("鳀鱼"))
        assertEquals("青带凤蝶", ToastText.clean("网到了青带凤蝶的焕彩个体"))
    }

    @Test
    fun stripsRadiantSuffix() {
        assertEquals("鳀鱼", ToastText.clean("鳀鱼(焕彩)"))
        assertEquals("鳀鱼", ToastText.clean("鳀鱼的焕彩个体"))
        assertEquals("鳀鱼", ToastText.clean("鳀鱼焕彩"))
    }

    @Test
    fun rejectsTaskTextWithDigitsOrPercent() {
        assertEquals("", ToastText.clean("捕获鲑鱼0/3"))
        assertEquals("", ToastText.clean("鳀鱼 50%"))
    }

    @Test
    fun repairsRareRayOcrTypos() {
        assertEquals("赤魟", ToastText.fixOcrTypos("赤虹"))
        assertEquals("赤魟", ToastText.fixOcrTypos("赤缸"))
        assertEquals("赤魟", ToastText.fixOcrTypos("赤红"))
        assertEquals("黑斑条尾魟", ToastText.fixOcrTypos("黑斑条尾虹"))
        assertEquals("赤魟", ToastText.clean("恭喜获得 赤魟 ×1"))
    }

    @Test
    fun detectsNewCatchAndMoreRadiantVariants() {
        assertTrue(ToastText.isNewCatch("第一次获得虹鳟"))
        assertTrue(ToastText.isNewCatch("新图鉴收录"))
        assertFalse(ToastText.isNewCatch("虹鳟"))
        assertTrue(ToastText.isRadiant("的换彩"))
        assertTrue(ToastText.isRadiant("【烧彩"))
        assertTrue(ToastText.isRadiant("焕发了新光彩"))
    }

    @Test
    fun detectsRadiantAndGainMarkers() {
        assertTrue(ToastText.isRadiant("焕发了新光彩"))
        assertTrue(ToastText.isRadiant("焕彩鳀鱼"))
        assertTrue(ToastText.isRadiant("Radiant fish"))
        assertFalse(ToastText.isRadiant("鳀鱼"))

        assertFalse(ToastText.hasGainMarkers("鳀鱼"))
        assertTrue(ToastText.hasGainMarkers("鳀鱼×2"))
        assertTrue(ToastText.hasGainMarkers("恭喜获得鳀鱼"))
        assertTrue(ToastText.hasGainMarkers("网到了青带凤蝶"))
    }
}
