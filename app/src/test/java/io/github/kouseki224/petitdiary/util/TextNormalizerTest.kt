package io.github.kouseki224.petitdiary.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TextNormalizerTest {
    @Test
    fun normalizesTraditionalToSimplified() {
        assertEquals("鳀鱼", TextNormalizer.normalize("鯷魚"))
        assertEquals("红衫鱼", TextNormalizer.normalize("紅衫魚！"))
        assertEquals("鳀鱼焕彩", TextNormalizer.normalize(" 鳀鱼·焕彩 "))
    }
}
