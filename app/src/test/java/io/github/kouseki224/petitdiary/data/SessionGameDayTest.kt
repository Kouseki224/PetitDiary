package io.github.kouseki224.petitdiary.data

import java.util.Calendar
import java.util.TimeZone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SessionGameDayTest {
    private fun ts(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    @Test
    fun splitsSessionAcrossSixAmIntoTwoGames() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
            val ranges = SessionGameDay.ranges(
                ts(2026, 12, 30, 5, 30),
                ts(2026, 12, 30, 6, 30),
            )
            assertEquals(2, ranges.size)
            assertEquals("2026-12-29", ranges[0].dayKey)
            assertEquals(ts(2026, 12, 30, 5, 30), ranges[0].startedAt)
            assertEquals(ts(2026, 12, 30, 6, 0), ranges[0].endedAt)
            assertEquals("2026-12-30", ranges[1].dayKey)
            assertEquals(ts(2026, 12, 30, 6, 0), ranges[1].startedAt)
            assertEquals(ts(2026, 12, 30, 6, 30), ranges[1].endedAt)
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun sessionEndingExactlyAtSixStaysOnPreviousGameDay() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
            val ranges = SessionGameDay.ranges(
                ts(2026, 12, 30, 5, 30),
                ts(2026, 12, 30, 6, 0),
            )
            assertEquals(1, ranges.size)
            assertEquals("2026-12-29", ranges[0].dayKey)
            assertEquals(ts(2026, 12, 30, 6, 0), ranges[0].endedAt)
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun sliceForDayClipsSelectedGameDay() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
            val started = ts(2026, 12, 30, 5, 30)
            val ended = ts(2026, 12, 30, 6, 30)
            val first = SessionGameDay.sliceForDay("2026-12-29", started, ended)
            val second = SessionGameDay.sliceForDay("2026-12-30", started, ended)
            assertNotNull(first)
            assertEquals(ts(2026, 12, 30, 5, 30), first!!.startedAt)
            assertEquals(ts(2026, 12, 30, 6, 0), first.endedAt)
            assertNotNull(second)
            assertEquals(ts(2026, 12, 30, 6, 0), second!!.startedAt)
            assertEquals(ts(2026, 12, 30, 6, 30), second.endedAt)
            assertNull(SessionGameDay.sliceForDay("2026-12-28", started, ended))
        } finally {
            TimeZone.setDefault(previous)
        }
    }
}
