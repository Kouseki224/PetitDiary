package io.github.kouseki224.petitdiary.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PendingGateTest {
    @Test
    fun defaultIsHighAndInvalidFallsBackToDefault() {
        assertEquals(PendingGate.HIGH, PendingGate.DEFAULT)
        assertEquals(PendingGate.HIGH, PendingGate.normalize(null))
        assertEquals(PendingGate.HIGH, PendingGate.normalize("unknown"))
        assertEquals(PendingGate.MEDIUM_LOW, PendingGate.normalize("MEDIUM_LOW"))
    }

    @Test
    fun higherLevelsAreMonotonicallyStricter() {
        val levels = PendingGate.LEVELS.map { PendingGate.thresholds(it) }
        for (i in 0 until levels.size - 1) {
            val strict = levels[i + 1]
            val loose = levels[i]
            assertTrue(strict.minRowConfidence > loose.minRowConfidence)
            assertTrue(strict.minBadgeContrast > loose.minBadgeContrast)
            assertTrue(strict.minDarkRatio > loose.minDarkRatio)
            assertTrue(strict.minWhiteRatio > loose.minWhiteRatio)
            assertTrue(strict.minConflictScore > loose.minConflictScore)
            assertTrue(strict.minConflictMargin > loose.minConflictMargin)
            assertTrue(strict.minCandidateScore > loose.minCandidateScore)
        }
        assertFalse(PendingGate.thresholds(PendingGate.HIGH).allowTextClose)
        assertFalse(PendingGate.thresholds(PendingGate.HIGH).allowDialogueNewCue)
        assertTrue(PendingGate.thresholds(PendingGate.MEDIUM_LOW).allowTextClose)
        assertTrue(PendingGate.thresholds(PendingGate.MEDIUM_LOW).allowDialogueNewCue)
    }

    @Test
    fun labelsAreDistinctAndDescriptionsNonEmpty() {
        val labels = PendingGate.LEVELS.map { PendingGate.label(it) }
        assertEquals(labels.size, labels.toSet().size)
        assertTrue(PendingGate.LEVELS.all { PendingGate.description(it).isNotBlank() })
    }
}
