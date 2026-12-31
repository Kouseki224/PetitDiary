package io.github.kouseki224.petitdiary.ui

import io.github.kouseki224.petitdiary.data.DayStat
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.SessionStat
import io.github.kouseki224.petitdiary.data.SpeciesStat
import io.github.kouseki224.petitdiary.data.StatsRepository
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

internal enum class StatsRange(val key: String, val label: String) {
    ALL("all", "全部"),
    MONTH("month", "本月"),
    WEEK("week", "近7日"),
    TODAY("today", "今日"),
    DAY("day", "单日"),
    SESSION("session", "分次(场次)"),
}

internal data class ScopedStatsBundle(
    val bundle: StatsRepository.StatsBundle,
    val day: DayStat,
    val range: StatsRange,
    val session: SessionStat?,
    val periodLabel: String,
)

private fun mergeSpecies(list: List<SpeciesStat>): List<SpeciesStat> {
    val map = LinkedHashMap<String, SpeciesStat>()
    for (s in list) {
        val old = map[s.name]
        if (old == null) {
            map[s.name] = s
        } else {
            map[s.name] = old.copy(
                count = old.count + s.count,
                radiantCount = old.radiantCount + s.radiantCount,
                lastCapturedAt = maxOfNullable(old.lastCapturedAt, s.lastCapturedAt),
                firstDayKey = minOfNullable(old.firstDayKey, s.firstDayKey),
            )
        }
    }
    return map.values.sortedByDescending { it.count }
}

private fun maxOfNullable(a: Long?, b: Long?): Long? = when {
    a == null -> b
    b == null -> a
    else -> maxOf(a, b)
}

private fun minOfNullable(a: String?, b: String?): String? = when {
    a == null -> b
    b == null -> a
    else -> minOf(a, b)
}

private fun buildDay(
    stats: StatsRepository,
    species: List<SpeciesStat>,
    durationSecs: Long,
    dayKey: String,
): DayStat {
    val count = species.sumOf { it.count }
    val gold = species.filter { it.quality == Quality.GOLD }.sumOf { it.count }
    val purple = species.filter { it.quality == Quality.PURPLE }.sumOf { it.count }
    val radiant = species.sumOf { it.radiantCount }
    return DayStat(
        dayKey = dayKey,
        count = count,
        species = species,
        profit = stats.calcProfit(species, durationSecs),
        gold = gold,
        purple = purple,
        normal = count - gold - purple,
        radiant = radiant,
        durationSecs = durationSecs,
    )
}

internal fun sessionDisplayLabel(stats: StatsRepository, session: SessionStat): String {
    val day = stats.gameDay(session.startedAt).let { "${it.substring(5, 7).toIntOrNull() ?: 0}月${it.substring(8, 10).toIntOrNull() ?: 0}日" }
    val fmt = SimpleDateFormat("HH:mm", Locale.CHINA)
    val start = fmt.format(Date(session.startedAt))
    val end = session.endedAt?.let { fmt.format(Date(it)) } ?: "进行中"
    return "$day $start–$end"
}

internal fun statsDateLabel(key: String): String =
    "${key.substring(5, 7).toIntOrNull() ?: 0}月${key.substring(8, 10).toIntOrNull() ?: 0}日"

internal fun scopeStatsBundle(
    stats: StatsRepository,
    bundle: StatsRepository.StatsBundle,
    range: StatsRange,
    sessionId: Long?,
    todayKey: String,
    dayKey: String? = null,
): ScopedStatsBundle {
    val monthKey = todayKey.take(7)
    return when (range) {
        StatsRange.ALL -> {
            val duration = bundle.totalDurationSecs
            ScopedStatsBundle(
                bundle = bundle,
                day = buildDay(stats, bundle.species, duration, todayKey),
                range = range,
                session = null,
                periodLabel = "全部收获",
            )
        }
        StatsRange.MONTH -> {
            val days = bundle.days.filter { it.dayKey.startsWith(monthKey) }
            val sessions = bundle.sessions.filter { stats.gameDay(it.startedAt).startsWith(monthKey) }
            val species = mergeSpecies(days.flatMap { it.species })
            val duration = sessions.sumOf { it.durationSecs }
            val count = species.sumOf { it.count }
            val filtered = bundle.copy(
                days = days,
                sessions = sessions,
                species = species,
                totalCount = count,
                durationSecs = duration,
                ratePerHour = if (duration >= 30) count / (duration / 3600.0) else 0.0,
                totalDurationSecs = duration,
                totalSessions = sessions.size,
                firstDayKey = days.minOfOrNull { it.dayKey },
            )
            val m = "${todayKey.substring(0, 4)}年${todayKey.substring(5, 7).toIntOrNull() ?: 0}月"
            ScopedStatsBundle(filtered, buildDay(stats, species, duration, todayKey), range, null, "$m · 本月收获")
        }
        StatsRange.WEEK -> {
            val fromKey = runCatching { LocalDate.parse(todayKey).minusDays(6).toString() }.getOrDefault(todayKey)
            val days = bundle.days.filter { it.dayKey in fromKey..todayKey }
            val sessions = bundle.sessions.filter {
                val key = stats.gameDay(it.startedAt)
                key in fromKey..todayKey
            }
            val species = mergeSpecies(days.flatMap { it.species })
            val duration = sessions.sumOf { it.durationSecs }
            val count = species.sumOf { it.count }
            val filtered = bundle.copy(
                days = days,
                sessions = sessions,
                species = species,
                totalCount = count,
                durationSecs = duration,
                ratePerHour = if (duration >= 30) count / (duration / 3600.0) else 0.0,
                totalDurationSecs = duration,
                totalSessions = sessions.size,
                firstDayKey = days.minOfOrNull { it.dayKey },
            )
            ScopedStatsBundle(filtered, buildDay(stats, species, duration, todayKey), range, null, "近7日收获")
        }
        StatsRange.TODAY -> {
            val days = bundle.days.filter { it.dayKey == todayKey }
            val sessions = bundle.sessions.filter { stats.gameDay(it.startedAt) == todayKey }
            val species = mergeSpecies(days.flatMap { it.species })
            val duration = sessions.sumOf { it.durationSecs }
            val count = species.sumOf { it.count }
            val filtered = bundle.copy(
                days = days,
                sessions = sessions,
                species = species,
                totalCount = count,
                durationSecs = duration,
                ratePerHour = if (duration >= 30) count / (duration / 3600.0) else 0.0,
                totalDurationSecs = duration,
                totalSessions = sessions.size,
                firstDayKey = days.minOfOrNull { it.dayKey },
            )
            ScopedStatsBundle(filtered, buildDay(stats, species, duration, todayKey), range, null, "今日收获")
        }
        StatsRange.DAY -> {
            val selectedKey = dayKey?.takeIf { it.length >= 10 } ?: todayKey
            val days = bundle.days.filter { it.dayKey == selectedKey }
            val sessions = bundle.sessions.filter { stats.gameDay(it.startedAt) == selectedKey }
            val species = mergeSpecies(days.flatMap { it.species })
            val duration = sessions.sumOf { it.durationSecs }
            val count = species.sumOf { it.count }
            val filtered = bundle.copy(
                days = days,
                sessions = sessions,
                species = species,
                totalCount = count,
                durationSecs = duration,
                ratePerHour = if (duration >= 30) count / (duration / 3600.0) else 0.0,
                totalDurationSecs = duration,
                totalSessions = sessions.size,
                firstDayKey = days.minOfOrNull { it.dayKey },
            )
            ScopedStatsBundle(
                filtered,
                buildDay(stats, species, duration, selectedKey),
                range,
                null,
                "${statsDateLabel(selectedKey)} · 单日收获",
            )
        }
        StatsRange.SESSION -> {
            val session = sessionId?.let { id -> bundle.sessions.firstOrNull { it.sessionId == id } }
                ?: bundle.sessions.firstOrNull()
            if (session == null) {
                val empty = bundle.copy(
                    days = emptyList(),
                    sessions = emptyList(),
                    species = emptyList(),
                    totalCount = 0,
                    durationSecs = 0L,
                    ratePerHour = 0.0,
                    totalDurationSecs = 0L,
                    totalSessions = 0,
                    firstDayKey = null,
                )
                ScopedStatsBundle(empty, buildDay(stats, emptyList(), 0L, todayKey), range, null, "分次(场次) · 暂无场次")
            } else {
                val dayKey = stats.gameDay(session.startedAt)
                val day = buildDay(stats, session.species, session.durationSecs, dayKey)
                val filtered = StatsRepository.StatsBundle(
                    days = listOf(day),
                    sessions = listOf(session),
                    species = session.species,
                    totalCount = session.count,
                    durationSecs = session.durationSecs,
                    ratePerHour = session.ratePerHour,
                    totalDurationSecs = session.durationSecs,
                    totalSessions = 1,
                    firstDayKey = dayKey,
                )
                ScopedStatsBundle(
                    bundle = filtered,
                    day = day,
                    range = range,
                    session = session,
                    periodLabel = "分次(场次) · ${sessionDisplayLabel(stats, session)}",
                )
            }
        }
    }
}
