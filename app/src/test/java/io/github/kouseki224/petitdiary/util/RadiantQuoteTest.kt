package io.github.kouseki224.petitdiary.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RadiantQuoteTest {
    @Test
    fun picksSpeciesAndRadiantSentenceFromDialogueOcr() {
        val lines = listOf(
            "欢迎来到星布谷地",
            "抓到了喜欢在海床刨坑的天使红虾的焕彩个体。",
            "已收录到图鉴",
        )
        assertEquals(
            "“抓到了喜欢在海床刨坑的天使红虾的焕彩个体。”",
            RadiantQuote.fromOcr("天使红虾", lines),
        )
    }

    @Test
    fun joinsSplitOcrLinesBeforeMatching() {
        val lines = listOf("抓到了喜欢在海床刨坑的", "天使红虾的焕彩个体。")
        assertEquals(
            "“抓到了喜欢在海床刨坑的天使红虾的焕彩个体。”",
            RadiantQuote.fromOcr("天使红虾", lines),
        )
    }

    @Test
    fun ignoresOldGenericSloganWhenSpeciesLineExists() {
        val lines = listOf(
            "更好的生态让生物焕发了新的光彩！",
            "抓到了喜欢在海床刨坑的天使红虾的焕彩个体。",
        )
        assertEquals(
            "“抓到了喜欢在海床刨坑的天使红虾的焕彩个体。”",
            RadiantQuote.fromOcr("天使红虾", lines),
        )
    }

    @Test
    fun ignoresSentenceWithoutSpeciesName() {
        val lines = listOf("更好的生态让生物焕发了新的光彩！")
        assertNull(RadiantQuote.fromOcr("天使红虾", lines))
        assertEquals("“抓到了天使红虾的焕彩个体。”", RadiantQuote.resolve("天使红虾", lines))
    }

    @Test
    fun fallsBackWhenOcrEmptyUnrelatedOrMissingIndividual() {
        assertEquals("“抓到了鳀鱼的焕彩个体。”", RadiantQuote.resolve("鳀鱼", emptyList()))
        assertEquals("“抓到了鳀鱼的焕彩个体。”", RadiantQuote.resolve("鳀鱼", listOf("捕获成功 鳀鱼×1")))
        assertEquals("“抓到了鳀鱼的焕彩个体。”", RadiantQuote.resolve("鳀鱼", listOf("鳀鱼焕彩了")))
    }

    @Test
    fun supportsTraditionalAndRecognizedName() {
        val lines = listOf("獲得了天使紅蝦的煥彩個體。")
        assertEquals(
            "“獲得了天使紅蝦的煥彩個體。”",
            RadiantQuote.fromOcr("天使红虾", lines, recognizedName = "天使紅蝦"),
        )
    }
}
