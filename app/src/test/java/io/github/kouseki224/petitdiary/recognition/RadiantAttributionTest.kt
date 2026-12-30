package io.github.kouseki224.petitdiary.recognition

import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.Species
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RadiantAttributionTest {
    private fun species(id: String, name: String) = Species(
        id = id,
        name = name,
        category = Category.FISH,
        aliases = emptyList(),
        iconPath = null,
        quality = Quality.GRAY,
        location = null,
        season = null,
        time = null,
        weather = null,
        collection = null,
        source = "test",
    )

    private fun row(text: String, top: Float, left: Float = 100f, height: Float = 30f): List<LineBox> =
        listOf(LineBox(text, 0.95f, left, top, left + 300f, top + height))

    private fun match(sp: Species?, toastLike: Boolean = true) = RowMatch(
        key = sp?.id ?: "pending",
        displayText = sp?.name ?: "",
        species = sp,
        fuzzy = false,
        candidates = emptyList(),
        toastLike = toastLike,
        ocrTexts = emptyList(),
    )

    @Test
    fun radiantRowDoesNotBleedIntoAdjacentStackedRows() {
        val a = species("1", "甲鱼")
        val b = species("2", "乙鱼")
        val c = species("3", "丙鱼")
        val rows = listOf(
            row("获得了 甲鱼", 10f),
            row("获得了 乙鱼 焕彩个体", 50f),
            row("获得了 丙鱼", 90f),
        )
        val result = attributeRadiantRows(rows, listOf(match(a), match(b), match(c)))
        assertEquals(listOf(false, true, false), result)
    }

    @Test
    fun radiantSubtitleAttachesToNearestMainRowOnly() {
        val a = species("1", "甲鱼")
        val b = species("2", "乙鱼")
        val rows = listOf(
            row("获得了 甲鱼", 10f),
            row("更好的生态让生物焕发了新光彩！", 48f),
            row("获得了 乙鱼", 100f),
        )
        val result = attributeRadiantRows(rows, listOf(match(a), match(null, toastLike = false), match(b)))
        assertTrue(result[0])
        assertFalse(result[1])
        assertFalse(result[2])
    }

    @Test
    fun radiantSubtitleNextToAlreadyRadiantMainDoesNotSpillToOtherRows() {
        val a = species("1", "甲鱼")
        val b = species("2", "乙鱼")
        val rows = listOf(
            row("获得了 甲鱼", 10f),
            row("获得了 乙鱼 焕彩个体", 50f),
            row("更好的生态让生物焕发了新光彩！", 88f),
        )
        val result = attributeRadiantRows(rows, listOf(match(a), match(b), match(null, toastLike = false)))
        assertFalse(result[0])
        assertTrue(result[1])
        assertFalse(result[2])
    }

    @Test
    fun uiRadiantLabelDoesNotMarkNearbyToast() {
        val a = species("1", "甲鱼")
        val rows = listOf(
            row("获得了 甲鱼", 10f),
            row("焕彩", 50f),
        )
        val result = attributeRadiantRows(rows, listOf(match(a), match(null, toastLike = false)))
        assertFalse(result[0])
        assertFalse(result[1])
    }
}
