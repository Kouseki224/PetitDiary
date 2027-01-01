package io.github.kouseki224.petitdiary.data

import io.github.kouseki224.petitdiary.util.TextNormalizer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CatalogNameResolverTest {
    private data class Sp(val id: String, val name: String)

    private val entries = listOf(
        Sp("43064", "招潮蟹"),
        Sp("43095", "清白招潮蟹"),
        Sp("43113", "丑招潮蟹"),
        Sp("41264", "花鮨"),
        Sp("41290", "香拟花鮨"),
        Sp("44055", "螳螂"),
        Sp("44056", "兰花螳螂"),
        Sp("43014", "海胆"),
        Sp("43023", "蓝礼服海胆"),
        Sp("43114", "斑蘑海胆"),
        Sp("43007", "寄居蟹"),
        Sp("43037", "红纹寄居蟹"),
        Sp("43080", "海螯虾"),
        Sp("43030", "海神后海螯虾"),
        Sp("43118", "拟海螯虾"),
        Sp("43065", "梭子蟹"),
        Sp("43090", "红星梭子蟹"),
        Sp("43116", "拥剑梭子蟹"),
        Sp("43031", "蜜蜂虾"),
        Sp("44058", "蜜蜂"),
        Sp("44089", "海角蜜蜂"),
        Sp("44061", "蚕蛾"),
        Sp("44077", "长尾大蚕蛾"),
        Sp("44107", "豹纹守宫"),
        Sp("44164", "暴风雪豹纹守宫"),
    ).map { TextNormalizer.normalize(it.name) to it }

    @Test
    fun marksOnlyShortNamesThatAreContainedInLongerSpecies() {
        val variants = CatalogNameResolver.ambiguousVariantMap(entries, { it.id })
        assertEquals(listOf("清白招潮蟹", "丑招潮蟹"), variants.getValue("43064").map { it.name })
        assertEquals(listOf("香拟花鮨"), variants.getValue("41264").map { it.name })
        assertEquals(listOf("兰花螳螂"), variants.getValue("44055").map { it.name })
        assertEquals(setOf("蓝礼服海胆", "斑蘑海胆"), variants.getValue("43014").map { it.name }.toSet())
        assertEquals(listOf("红纹寄居蟹"), variants.getValue("43007").map { it.name })
        assertEquals(setOf("海神后海螯虾", "拟海螯虾"), variants.getValue("43080").map { it.name }.toSet())
        assertFalse(variants.containsKey("43095"))
        assertFalse(variants.containsKey("43113"))
        assertFalse(variants.containsKey("41290"))
    }

    @Test
    fun allCatalogShortNamesContainedInLongerNamesAreMarked() {
        val variants = CatalogNameResolver.ambiguousVariantMap(entries, { it.id })
        assertEquals(
            setOf("43064", "43007", "43014", "43065", "43080", "44055", "44058", "44061", "44107", "41264"),
            variants.keys,
        )
    }

    @Test
    fun longestContainedPrefersFullVariantOverShortBase() {
        val raw = TextNormalizer.normalize("获得了清白招潮蟹×4")
        assertEquals("43095", CatalogNameResolver.longestContained(raw, entries)?.id)
        val baseRaw = TextNormalizer.normalize("目标招潮蟹")
        assertEquals("43064", CatalogNameResolver.longestContained(baseRaw, entries)?.id)
        assertTrue(entries.any { it.second.id == "43064" })
    }
}
