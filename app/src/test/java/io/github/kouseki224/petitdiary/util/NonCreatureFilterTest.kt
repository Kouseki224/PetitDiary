package io.github.kouseki224.petitdiary.util

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NonCreatureFilterTest {
    private val names = setOf("草莓", "菠萝", "海胆龙虾汤", "木材")

    @Test
    fun blocksKnownItemsCropGradesAndDishes() {
        assertTrue(NonCreatureFilter.isNonCreature("草莓", names) { false })
        assertTrue(NonCreatureFilter.isNonCreature("丰硕草莓", names) { false })
        assertTrue(NonCreatureFilter.isNonCreature("梦幻果王菠萝", names) { false })
        assertTrue(NonCreatureFilter.isNonCreature("海胆龙虾汤", names) { false })
        assertTrue(NonCreatureFilter.isNonCreature("海胆龙虾汤", emptySet()) { false })
        assertFalse(NonCreatureFilter.isNonCreature("虹鳟", names) { false })
    }

    @Test
    fun realCatalogSpeciesAlwaysWins() {
        assertFalse(NonCreatureFilter.isNonCreature("草莓", names) { true })
    }
}
