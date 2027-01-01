package io.github.kouseki224.petitdiary.data

import io.github.kouseki224.petitdiary.util.ToastNoise
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NameFuzzyTest {
    private val entries = listOf(
        NameFuzzy.Entry("虹鳟", "fish"),
        NameFuzzy.Entry("金鳟", "fish"),
        NameFuzzy.Entry("樱鳟", "fish"),
        NameFuzzy.Entry("红鲑", "fish"),
        NameFuzzy.Entry("彩石鳑鲏", "fish"),
        NameFuzzy.Entry("草鱼", "fish"),
        NameFuzzy.Entry("青鱼", "fish"),
        NameFuzzy.Entry("香鱼", "fish"),
        NameFuzzy.Entry("银鱼", "fish"),
        NameFuzzy.Entry("鲫鱼", "fish"),
        NameFuzzy.Entry("黑鱼", "fish"),
        NameFuzzy.Entry("鲑鱼", "fish"),
        NameFuzzy.Entry("鳀鱼", "fish"),
        NameFuzzy.Entry("鳕鱼", "fish"),
        NameFuzzy.Entry("鳇鱼", "fish"),
        NameFuzzy.Entry("马口鱼", "fish"),
        NameFuzzy.Entry("太阳鱼", "fish"),
        NameFuzzy.Entry("蚕蛾", "insect"),
        NameFuzzy.Entry("螳螂", "insect"),
        NameFuzzy.Entry("蜣螂", "insect"),
        NameFuzzy.Entry("太阳蛾", "insect"),
        NameFuzzy.Entry("兰花螳螂", "insect"),
        NameFuzzy.Entry("长尾大蚕蛾", "insect"),
        NameFuzzy.Entry("赤魟", "fish"),
        NameFuzzy.Entry("多鳞沙粒魟", "fish"),
        NameFuzzy.Entry("花尾燕魟", "fish"),
        NameFuzzy.Entry("招潮蟹", "shore"),
        NameFuzzy.Entry("清白招潮蟹", "shore"),
        NameFuzzy.Entry("丑招潮蟹", "shore"),
    )

    private fun fuzzy(text: String) = NameFuzzy.find(text, entries, allowNear = true) as NameFuzzy.Result.Fuzzy
    private fun ambiguous(text: String) = NameFuzzy.find(text, entries, allowNear = true) as NameFuzzy.Result.Ambiguous

    @Test
    fun matchesMultiStrokeNamesWithSingleOcrError() {
        assertEquals(listOf("蚕蛾"), fuzzy("蚕饿").names)
        assertEquals(listOf("螳螂"), fuzzy("螳浪").names)
        assertEquals(listOf("虹鳟"), fuzzy("虹鳝").names)
        assertEquals(listOf("金鳟"), fuzzy("金鳝").names)
        assertEquals(listOf("樱鳟"), fuzzy("樱鳝").names)
    }

    @Test
    fun matchesRareRayNameFromSingleOcrError() {
        assertEquals(listOf("赤魟"), fuzzy("赤红").names)
        assertEquals(listOf("赤魟"), fuzzy("赤缸").names)
        assertEquals(listOf("多鳞沙粒魟"), fuzzy("多鳞沙粒红").names)
    }

    @Test
    fun matchesLongRareNameWithPartialAndTwoCharError() {
        assertEquals(listOf("彩石鳑鲏"), fuzzy("彩石旁皮").names)
        assertEquals(listOf("彩石鳑鲏"), fuzzy("彩石鳑").names)
        assertEquals(listOf("彩石鳑鲏"), fuzzy("彩石鲏").names)
        assertEquals(listOf("彩石鳑鲏"), fuzzy("彩石").names)
    }

    @Test
    fun returnsAmbiguousInsteadOfGuessingOnConflictingCandidates() {
        val names = ambiguous("红鳟").names
        assertTrue(names.containsAll(listOf("虹鳟", "金鳟", "樱鳟", "红鲑")))
        val tang = ambiguous("螗螂").names
        assertTrue(tang.containsAll(listOf("螳螂", "蜣螂")))
        val crab = ambiguous("招潮蟹").names
        assertTrue(crab.containsAll(listOf("清白招潮蟹", "丑招潮蟹")))
    }

    @Test
    fun shortNearGuardedWhenNotInToastContext() {
        assertEquals(NameFuzzy.Result.NotFound, NameFuzzy.find("蚕饿", entries, allowNear = false))
        // 无界面词过滤时“钓鱼”会近似到多种鱼，因此匹配前必须先用 ToastNoise 挡掉
        assertTrue(NameFuzzy.find("钓鱼", entries, allowNear = true) is NameFuzzy.Result.Ambiguous)
    }

    @Test
    fun uiNoiseAndBareNameHeuristics() {
        assertTrue(ToastNoise.isUiText("金色"))
        assertTrue(ToastNoise.isUiText("钓鱼"))
        assertFalse(ToastNoise.isUiText("普通黄道蟹"))
        assertTrue(ToastNoise.looksLikeBareName("蚕饿"))
        assertTrue(ToastNoise.looksLikeBareName("彩石旁皮"))
        assertTrue(ToastNoise.looksLikeBareName("普通黄道虾"))
        assertFalse(ToastNoise.looksLikeBareName("金色"))
        assertFalse(ToastNoise.looksLikeBareName("钓鱼"))
        assertFalse(ToastNoise.looksLikeBareName("普通品质"))
        assertFalse(ToastNoise.looksLikeBareName("查看备忘录"))
        assertFalse(ToastNoise.looksLikeBareName("上钩了"))
        assertFalse(ToastNoise.looksLikeBareName("新图鉴"))
        assertFalse(ToastNoise.looksLikeBareName("蚕蛾的"))
        assertFalse(ToastNoise.looksLikeBareName("一二三四五六七八九"))
    }

    @Test
    fun editDistanceBasic() {
        assertEquals(1, NameFuzzy.editDistance("蚕饿", "蚕蛾"))
        assertEquals(2, NameFuzzy.editDistance("彩石旁皮", "彩石鳑鲏"))
    }
}
