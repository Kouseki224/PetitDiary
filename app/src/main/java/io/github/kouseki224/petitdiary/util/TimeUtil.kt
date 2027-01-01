package io.github.kouseki224.petitdiary.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeUtil {
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.CHINA)
    private val dateTimeFormat = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
    const val GAME_DAY_START_HOUR = 6
    private const val GAME_DAY_OFFSET_MS = GAME_DAY_START_HOUR * 60 * 60 * 1000L
    private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    // 游戏日 06:00 切分（0:00–5:59 仍归入前一日）
    fun gameDayStartTs(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.HOUR_OF_DAY, GAME_DAY_START_HOUR)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis > now) cal.add(Calendar.DAY_OF_YEAR, -1)
        return cal.timeInMillis
    }

    fun nextGameDayStartTs(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = gameDayStartTs(now)
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun todayStartTs(): Long = gameDayStartTs()

    fun gameDayKey(ts: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = ts - GAME_DAY_OFFSET_MS
        return "%04d-%02d-%02d".format(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun gameDayTodayKey(now: Long = System.currentTimeMillis()): String = gameDayKey(now)

    fun gameDayStartTsForKey(key: String): Long {
        val parts = key.split("-")
        if (parts.size < 3) return 0L
        val year = parts[0].toIntOrNull() ?: return 0L
        val month = parts[1].toIntOrNull() ?: return 0L
        val day = parts[2].toIntOrNull() ?: return 0L
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(year, month - 1, day, GAME_DAY_START_HOUR, 0, 0)
        return cal.timeInMillis
    }

    fun nextGameDayStartTsForKey(key: String): Long {
        val base = gameDayStartTsForKey(key)
        if (base == 0L) return 0L
        val cal = Calendar.getInstance()
        cal.timeInMillis = base
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun gameDayDateLabel(key: String): String {
        val month = key.substringAfter('-', "").substringBefore('-').toIntOrNull() ?: return key
        val day = key.substringAfterLast('-').toIntOrNull() ?: return key
        return "${month}月${day}日"
    }

    fun gameDayWeekdayLabel(key: String): String {
        val date = runCatching { java.time.LocalDate.parse(key) }.getOrNull() ?: return ""
        return WEEKDAY_LABELS.getOrElse(date.dayOfWeek.value - 1) { "" }
    }

    fun time(ts: Long): String = timeFormat.format(Date(ts))

    fun dateTime(ts: Long): String = dateTimeFormat.format(Date(ts))

    fun exportJsonFileName(now: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date(now))
        return "种星日记-收获记录-$stamp.json"
    }

    fun duration(fromTs: Long, toTs: Long): String {
        val seconds = ((toTs - fromTs) / 1000).coerceAtLeast(0)
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> "%d:%02d:%02d".format(h, m, s)
            else -> "%02d:%02d".format(m, s)
        }
    }

    fun durationText(fromTs: Long, toTs: Long, interruptionRanges: String? = null): String {
        val minutes = (effectiveDurationMs(fromTs, toTs, interruptionRanges) / 60000).coerceAtLeast(0)
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 -> "$h 小时 $m 分"
            else -> "$m 分钟"
        }
    }

    // 有效游玩时长 = 会话总时长 - 暂停/切后台区间（区间合并去重并裁剪到会话范围）
    fun effectiveDurationMs(fromTs: Long, toTs: Long, interruptionRanges: String?): Long {
        val total = (toTs - fromTs).coerceAtLeast(0)
        if (interruptionRanges.isNullOrBlank() || interruptionRanges == "[]") return total
        val ranges = runCatching {
            val arr = org.json.JSONArray(interruptionRanges)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val s = o.optLong("start", -1L)
                val e = o.optLong("end", -1L)
                if (s >= 0L && e > s) {
                    val cs = s.coerceAtLeast(fromTs)
                    val ce = e.coerceAtMost(toTs)
                    if (ce > cs) cs to ce else null
                } else null
            }.sortedBy { it.first }
        }.getOrDefault(emptyList())
        if (ranges.isEmpty()) return total
        var paused = 0L
        var curS = ranges.first().first
        var curE = ranges.first().second
        for (i in 1 until ranges.size) {
            val (s, e) = ranges[i]
            if (s <= curE) {
                if (e > curE) curE = e
            } else {
                paused += curE - curS
                curS = s
                curE = e
            }
        }
        paused += curE - curS
        return (total - paused).coerceAtLeast(0)
    }
}
