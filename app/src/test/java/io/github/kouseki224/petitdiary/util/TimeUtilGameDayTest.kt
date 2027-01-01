package io.github.kouseki224.petitdiary.util

import java.util.Calendar
import java.util.TimeZone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TimeUtilGameDayTest {
    private fun ts(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    @Test
    fun gameDaySwitchesAtSixAm() {
        val previousZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
            val beforeSix = ts(2026, 12, 30, 5, 59)
            val afterSix = ts(2026, 12, 30, 6, 0)
            val justAfterMidnight = ts(2026, 12, 30, 0, 30)

            assertEquals("2026-12-29", TimeUtil.gameDayKey(beforeSix))
            assertEquals("2026-12-29", TimeUtil.gameDayKey(justAfterMidnight))
            assertEquals("2026-12-30", TimeUtil.gameDayKey(afterSix))
            assertEquals(ts(2026, 12, 29, 6, 0), TimeUtil.gameDayStartTs(beforeSix))
            assertEquals(ts(2026, 12, 30, 6, 0), TimeUtil.gameDayStartTs(afterSix))
            assertEquals(ts(2026, 12, 30, 6, 0), TimeUtil.nextGameDayStartTs(beforeSix))
            assertEquals(ts(2026, 12, 30, 6, 0), TimeUtil.gameDayStartTsForKey("2026-12-30"))
            assertEquals(ts(2026, 12, 31, 6, 0), TimeUtil.nextGameDayStartTsForKey("2026-12-30"))
        } finally {
            TimeZone.setDefault(previousZone)
        }
    }

    @Test
    fun gameDayLabelsMatchKey() {
        val previousZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
            assertEquals("12月30日", TimeUtil.gameDayDateLabel("2026-12-30"))
            assertEquals("周三", TimeUtil.gameDayWeekdayLabel("2026-12-30"))
        } finally {
            TimeZone.setDefault(previousZone)
        }
    }
}
