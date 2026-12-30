package io.github.kouseki224.petitdiary.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QualityOrderTest {
    @Test
    fun radiantRanksAboveGold() {
        val ranks = listOf(
            QualityOrder.rank(Quality.GOLD, radiant = true),
            QualityOrder.rank(Quality.GOLD, radiant = false),
            QualityOrder.rank(Quality.PURPLE, radiant = false),
            QualityOrder.rank(Quality.GRAY, radiant = false),
            QualityOrder.rank(Quality.UNKNOWN, radiant = false),
        )
        assertEquals(ranks.sorted(), ranks)
        assertTrue(ranks.first() < ranks[1])
    }

    @Test
    fun radiantQualityOrderStillPrioritizesGoldThenPurpleThenNormal() {
        val order = listOf(
            QualityOrder.rank(Quality.GOLD, radiant = true),
            QualityOrder.rank(Quality.PURPLE, radiant = true),
            QualityOrder.rank(Quality.GRAY, radiant = true),
            QualityOrder.rank(Quality.GOLD, radiant = false),
            QualityOrder.rank(Quality.PURPLE, radiant = false),
            QualityOrder.rank(Quality.GRAY, radiant = false),
            QualityOrder.rank(Quality.UNKNOWN, radiant = false),
        )
        assertEquals(order.sorted(), order)
        assertTrue(order.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun unknownRadiantStillBeatsNonRadiantGold() {
        assertTrue(
            QualityOrder.rank(Quality.UNKNOWN, radiant = true) <
                QualityOrder.rank(Quality.GOLD, radiant = false)
        )
    }

    @Test
    fun radiantAlwaysDisplaysAsTopQuality() {
        assertEquals("焕彩", QualityOrder.label(Quality.GRAY, radiant = true))
        assertEquals("焕彩", QualityOrder.label(Quality.GOLD, radiant = true))
        assertEquals("焕", QualityOrder.shortLabel(Quality.GOLD, radiant = true))
        assertEquals("金", QualityOrder.shortLabel(Quality.GOLD, radiant = false))
    }
}
