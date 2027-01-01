package io.github.kouseki224.petitdiary.data

import io.github.kouseki224.petitdiary.util.TimeUtil

data class SessionDayRange(val dayKey: String, val startedAt: Long, val endedAt: Long)

// 场次跨越 06:00 时按游戏日切成连续区间，供历史修复与详情页展示共用
object SessionGameDay {
    fun ranges(startedAt: Long, endedAt: Long): List<SessionDayRange> {
        val safeEnd = endedAt.coerceAtLeast(startedAt)
        val out = ArrayList<SessionDayRange>()
        var key = TimeUtil.gameDayKey(startedAt)
        var guard = 0
        while (guard++ < 400) {
            val dayStart = TimeUtil.gameDayStartTsForKey(key)
            val dayEnd = TimeUtil.nextGameDayStartTsForKey(key)
            if (dayStart <= 0L || dayEnd <= dayStart) break
            val start = maxOf(startedAt, dayStart)
            val end = minOf(safeEnd, dayEnd)
            if (end > start) out.add(SessionDayRange(key, start, end))
            if (safeEnd <= dayEnd) break
            key = TimeUtil.gameDayKey(dayEnd)
        }
        if (out.isEmpty()) {
            out.add(SessionDayRange(TimeUtil.gameDayKey(startedAt), startedAt, safeEnd))
        }
        return out
    }

    fun sliceForDay(dayKey: String, startedAt: Long, endedAt: Long): SessionDayRange? {
        val dayStart = TimeUtil.gameDayStartTsForKey(dayKey)
        val dayEnd = TimeUtil.nextGameDayStartTsForKey(dayKey)
        if (dayStart <= 0L || dayEnd <= dayStart) return null
        val safeEnd = endedAt.coerceAtLeast(startedAt)
        val start = maxOf(startedAt, dayStart)
        val end = minOf(safeEnd, dayEnd)
        if (end < start) return null
        return SessionDayRange(dayKey, start, end)
    }
}
