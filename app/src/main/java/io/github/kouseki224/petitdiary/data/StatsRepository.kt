package io.github.kouseki224.petitdiary.data

import android.content.Context
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.util.TimeUtil
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.roundToInt

data class PriceEntry(val name: String, val sellPrices: IntArray, val soupEligible: Boolean)

data class SpeciesStat(
    val name: String,
    val category: String,
    val quality: String,
    val count: Int,
    val unitWeighted: Double,
    val p1: Int,
    val p2: Int,
    val p3: Int,
    val soupEligible: Boolean,
    val iconPath: String? = null,
    val catalogLinked: Boolean = true,
    val radiantCount: Int = 0,
    val lastCapturedAt: Long? = null,
    val firstDayKey: String? = null,
) {
    val totalCoins get() = unitWeighted * count
}

data class HourBucket(val hour: Int, val count: Int)

data class ProfitResult(
    val direct: Double,
    val directMin: Double,
    val directMax: Double,
    val strategy: Double,
    val soupOnly: Double,
    val soupNetGain: Double,
    val pots: Int,
    val cookedCount: Int,
    val pricedCount: Int,
    val unpricedCount: Int,
    val coinsPerHour: Double,
)

data class DayStat(
    val dayKey: String,
    val count: Int,
    val species: List<SpeciesStat>,
    val profit: ProfitResult,
    val gold: Int,
    val purple: Int,
    val normal: Int,
    val radiant: Int = 0,
    val durationSecs: Long = 0L,
    val hourly: List<HourBucket> = emptyList(),
    val hourlyByCategory: Map<String, List<HourBucket>> = emptyMap(),
)

data class SessionStat(
    val sessionId: Long,
    val startedAt: Long,
    val endedAt: Long?,
    val count: Int,
    val durationSecs: Long,
    val ratePerHour: Double,
    val profit: ProfitResult,
    val status: String = "finished",
    val species: List<SpeciesStat> = emptyList(),
)

data class OverlaySnapshot(
    val todayCount: Int,
    val fish: Int,
    val insect: Int,
    val shore: Int,
    val durationSecs: Long,
    val hourly: Double,
    val profit: Double,
    val pending: Int,
    val latestName: String?,
    val latestIconPath: String?,
    val latestQty: Int,
    val latestTime: String?,
    val radiant: Int = 0,
)

class StatsRepository private constructor(context: Context) {
    private val harvest = HarvestRepository.get(context)
    private val catalog = CatalogRepository.get(context)
    private val prices: Map<String, PriceEntry>

    init {
        val json = context.assets.open("catalog/prices.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(json).getJSONArray("items")
        prices = (0 until arr.length()).associate { i ->
            val o = arr.getJSONObject(i)
            val p = o.getJSONArray("sellPrices")
            val tags = o.optJSONArray("cookingTags")
            val eligible = (0 until (tags?.length() ?: 0)).any { tags!!.getString(it) == "any_fish" }
            o.getString("name") to PriceEntry(
                o.getString("name"),
                intArrayOf(p.getInt(0), p.getInt(1), p.getInt(2)),
                eligible,
            )
        }
    }

    fun soupMultiplier(): Double = when (ServiceLocator.settings.soupTier) {
        "beginner" -> 1.0
        "proficient" -> 1.10
        "skilled" -> 1.15
        else -> 1.20
    }

    private fun starWeights(): DoubleArray {
        val raw = ServiceLocator.settings.starWeights.split(',').mapNotNull { it.toDoubleOrNull() }
        if (raw.size != 3 || raw.sum() <= 0.0) return doubleArrayOf(0.65, 0.30, 0.05)
        val sum = raw.sum()
        return doubleArrayOf(raw[0] / sum, raw[1] / sum, raw[2] / sum)
    }

    private fun weighted(e: PriceEntry): Double {
        val w = starWeights()
        return w[0] * e.sellPrices[0] + w[1] * e.sellPrices[1] + w[2] * e.sellPrices[2]
    }

    fun calcProfit(species: List<SpeciesStat>, durationSecs: Long): ProfitResult = computeProfit(
        species = species,
        prices = prices,
        durationSecs = durationSecs,
        soupMultiplier = soupMultiplier(),
        soupScope = ServiceLocator.settings.soupScope,
        radiantSell = ServiceLocator.settings.radiantSell,
    )

    private fun qty(e: HarvestEventEntity): Int = e.quantity.coerceAtLeast(1)

    private data class SpeciesLine(
        val speciesId: String?,
        val nameSnapshot: String,
        val category: String,
        val quality: String,
        val count: Int,
        val radiantCount: Int,
        val firstAt: Long?,
        val lastAt: Long?,
    )

    private fun HarvestEventEntity.toSpeciesLine(): SpeciesLine {
        val n = qty(this)
        return SpeciesLine(
            speciesId = speciesId,
            nameSnapshot = nameSnapshot,
            category = category,
            quality = quality,
            count = n,
            radiantCount = if (isRadiant) n else 0,
            firstAt = capturedAt,
            lastAt = capturedAt,
        )
    }

    private fun SessionSpeciesRow.toSpeciesLine(): SpeciesLine {
        val n = n.coerceAtLeast(0)
        return SpeciesLine(
            speciesId = speciesId,
            nameSnapshot = nameSnapshot,
            category = category,
            quality = quality,
            count = n,
            radiantCount = radiant.coerceIn(0, n),
            firstAt = firstAt,
            lastAt = lastAt,
        )
    }

    private fun resolveSpecies(line: SpeciesLine, speciesMap: Map<String, Species>): Species? {
        val byId = line.speciesId?.let { speciesMap[it] }
        val rawName = line.nameSnapshot.trim()
        val byName = rawName.takeIf { it.isNotEmpty() }?.let { catalog.exactMatch(it) }
        return when {
            byName != null && (byId == null || byName.id != byId.id) -> byName
            byId != null -> byId
            else -> byName
        }
    }

    private fun toSpeciesStats(
        events: List<HarvestEventEntity>,
        speciesMap: Map<String, Species>,
    ): List<SpeciesStat> = toSpeciesStatsFromLines(events.map { it.toSpeciesLine() }, speciesMap)

    private fun toSpeciesStatsFromLines(
        lines: List<SpeciesLine>,
        speciesMap: Map<String, Species>,
    ): List<SpeciesStat> {
        val out = mutableListOf<SpeciesStat>()
        val resolved = lines.map { it to resolveSpecies(it, speciesMap) }
        val linked = resolved.filter { it.second != null }
        linked.groupBy { it.second!!.id }.forEach { (_, pairs) ->
            val sp = pairs.first().second ?: return@forEach
            val ls = pairs.map { it.first }
            val pe = prices[sp.name]
            val q = sp.quality?.takeIf { it in Quality.ALL && it != Quality.UNKNOWN }
                ?: ls.firstOrNull { it.quality != Quality.UNKNOWN }?.quality
                ?: Quality.UNKNOWN
            val firstAt = ls.mapNotNull { it.firstAt }.minOrNull()
            out += SpeciesStat(
                name = sp.name, category = sp.category, quality = q, count = ls.sumOf { it.count },
                unitWeighted = pe?.let { weighted(it) } ?: 0.0,
                p1 = pe?.sellPrices?.get(0) ?: 0,
                p2 = pe?.sellPrices?.get(1) ?: 0,
                p3 = pe?.sellPrices?.get(2) ?: 0,
                soupEligible = pe?.soupEligible == true,
                iconPath = sp.iconPath,
                radiantCount = ls.sumOf { it.radiantCount },
                lastCapturedAt = ls.mapNotNull { it.lastAt }.maxOrNull(),
                firstDayKey = firstAt?.let { gameDay(it) },
            )
        }
        // 未关联图鉴的已确认记录（待确认页「确认记录」或图鉴更新后找不到物种）也计入排行，但不估价
        val unlinked = resolved.filter { it.second == null }.map { it.first }
        unlinked.groupBy { it.nameSnapshot.trim().ifEmpty { "未识别记录" } }.forEach { (name, ls) ->
            val q = ls.firstOrNull { it.quality != Quality.UNKNOWN }?.quality
                ?: speciesMap.values.firstOrNull { it.name == name }?.quality
                ?: Quality.UNKNOWN
            val firstAt = ls.mapNotNull { it.firstAt }.minOrNull()
            out += SpeciesStat(
                name = name, category = ls.firstOrNull()?.category ?: "", quality = q,
                count = ls.sumOf { it.count },
                unitWeighted = 0.0, p1 = 0, p2 = 0, p3 = 0,
                soupEligible = false, iconPath = null, catalogLinked = false,
                radiantCount = ls.sumOf { it.radiantCount },
                lastCapturedAt = ls.mapNotNull { it.lastAt }.maxOrNull(),
                firstDayKey = firstAt?.let { gameDay(it) },
            )
        }
        return out.sortedByDescending { it.count }
    }

    suspend fun buildHistoryProfitSlices(rows: List<SessionSpeciesRow>): List<HistoryProfitSlice> {
        if (rows.isEmpty()) return emptyList()
        catalog.awaitReady()
        val speciesMap = catalog.all().associateBy { it.id }
        return rows.groupBy { it.sessionId to it.dayKey }.map { (key, items) ->
            HistoryProfitSlice(
                sessionId = key.first,
                dayKey = key.second,
                species = toSpeciesStatsFromLines(items.map { it.toSpeciesLine() }, speciesMap),
            )
        }
    }

    // 悬浮窗轻量汇总：只查今日已确认事件 + 今日会话时长，避免加载全量历史
    suspend fun overlaySnapshot(now: Long = System.currentTimeMillis()): OverlaySnapshot {
        catalog.awaitReady()
        val todayKey = gameDay(now)
        val startOfGameDay = currentGameDayStartTs(now)
        val events = harvest.confirmedSince(startOfGameDay)
        val speciesMap = catalog.all().associateBy { it.id }
        val list = toSpeciesStats(events, speciesMap)
        // 与统计页口径一致：只统计当日且确实有已确认收获的会话时长
        val eventSessionIds = events.mapNotNull { it.sessionId }.toSet()
        val sessions = harvest.sessionsSince(startOfGameDay)
            .filter { gameDay(it.startedAt) == todayKey && it.id in eventSessionIds }
        val duration = sessions.sumOf { s ->
            io.github.kouseki224.petitdiary.util.TimeUtil.effectiveDurationMs(
                s.startedAt, s.endedAt ?: now, s.interruptionRanges,
            ) / 1000L
        }
        val count = events.sumOf(::qty)
        val rate = if (duration >= 30) count / (duration / 3600.0) else 0.0
        val profit = calcProfit(list, duration).strategy
        val latest = events.firstOrNull()
        val latestSpecies = latest?.speciesId?.let { speciesMap[it] }
        val timeFmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA)
        return OverlaySnapshot(
            todayCount = count,
            fish = events.filter { it.category == Category.FISH }.sumOf(::qty),
            insect = events.filter { it.category == Category.INSECT }.sumOf(::qty),
            shore = events.filter { it.category == Category.SHORE }.sumOf(::qty),
            durationSecs = duration,
            hourly = rate,
            profit = profit,
            pending = harvest.pendingCountNow(),
            latestName = latestSpecies?.name ?: latest?.nameSnapshot,
            latestIconPath = latestSpecies?.iconPath,
            latestQty = latest?.quantity ?: 0,
            latestTime = latest?.let { timeFmt.format(java.util.Date(it.capturedAt)) },
            radiant = events.filter { it.isRadiant }.sumOf(::qty),
        )
    }

    private fun currentGameDayStartTs(now: Long): Long = TimeUtil.gameDayStartTs(now)

    private fun hourOf(ts: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        return c.get(Calendar.HOUR_OF_DAY)
    }

    suspend fun summary(fromTs: Long = 0L): StatsBundle {
        catalog.awaitReady()
        val events = harvest.allForExport().filter { it.status == "confirmed" && it.capturedAt >= fromTs }
        val eventsBySession = events.filter { it.sessionId != null }.groupBy { it.sessionId }
        val speciesMap = catalog.all().associateBy { it.id }
        val stats = toSpeciesStats(events, speciesMap)

        val rawSessions = harvest.allSessions()
        val now = System.currentTimeMillis()
        val dayDurations = mutableMapOf<String, Long>()
        val sessions = rawSessions.mapNotNull { s ->
            val evs = eventsBySession[s.id] ?: return@mapNotNull null
            val list = toSpeciesStats(evs, speciesMap)
            val end = s.endedAt ?: now
            val durSecs = TimeUtil.effectiveDurationMs(
                s.startedAt, end, s.interruptionRanges,
            ) / 1000
            if (end > s.startedAt) {
                for (dayKey in evs.map { gameDay(it.capturedAt) }.distinct()) {
                    val dayStart = TimeUtil.gameDayStartTsForKey(dayKey)
                    val dayEnd = TimeUtil.nextGameDayStartTsForKey(dayKey)
                    if (dayStart <= 0L || dayEnd <= dayStart) continue
                    val sliceStart = maxOf(s.startedAt, dayStart)
                    val sliceEnd = minOf(end, dayEnd)
                    val sliceSecs = if (sliceEnd > sliceStart) {
                        TimeUtil.effectiveDurationMs(sliceStart, sliceEnd, s.interruptionRanges) / 1000
                    } else 0L
                    dayDurations[dayKey] = (dayDurations[dayKey] ?: 0L) + sliceSecs
                }
            }
            val prof = calcProfit(list, durSecs)
            val sessionCount = evs.sumOf(::qty)
            SessionStat(
                s.id, s.startedAt, s.endedAt, sessionCount, durSecs,
                if (durSecs >= 30) sessionCount / (durSecs / 3600.0) else 0.0, prof,
                status = s.status, species = list,
            )
        }.sortedByDescending { it.startedAt }

        val days = events.groupBy { gameDay(it.capturedAt) }.map { (key, evs) ->
            val list = toSpeciesStats(evs, speciesMap)
            val durSecs = dayDurations[key] ?: 0L
            val hourly = evs.groupBy { hourOf(it.capturedAt) }
                .map { (h, e) -> HourBucket(h, e.sumOf(::qty)) }
                .sortedBy { (it.hour - 6 + 24) % 24 }
            val hourlyByCategory = evs.groupBy { it.category }.mapValues { (_, catEvents) ->
                catEvents.groupBy { hourOf(it.capturedAt) }
                    .map { (h, e) -> HourBucket(h, e.sumOf(::qty)) }
                    .sortedBy { (it.hour - 6 + 24) % 24 }
            }
            val gold = list.filter { it.quality == Quality.GOLD }.sumOf { it.count }
            val purple = list.filter { it.quality == Quality.PURPLE }.sumOf { it.count }
            val total = list.sumOf { it.count }
            val radiant = list.sumOf { it.radiantCount }
            DayStat(
                key, total, list, calcProfit(list, durSecs), gold, purple,
                total - gold - purple, radiant, durSecs, hourly, hourlyByCategory,
            )
        }.sortedByDescending { it.dayKey }

        val todayKey = gameDay(now)
        val duration = dayDurations[todayKey] ?: 0L
        val todayCount = days.firstOrNull { it.dayKey == todayKey }?.count ?: 0
        val rate = if (duration >= 30) todayCount / (duration / 3600.0) else 0.0
        return StatsBundle(
            days, sessions, stats, events.sumOf(::qty), duration, rate,
            totalDurationSecs = sessions.sumOf { it.durationSecs },
            totalSessions = sessions.size,
            firstDayKey = days.minOfOrNull { it.dayKey },
        )
    }

    fun gameDay(ts: Long): String = TimeUtil.gameDayKey(ts)

    fun todayKey(): String = TimeUtil.gameDayTodayKey()

    data class StatsBundle(
        val days: List<DayStat>,
        val sessions: List<SessionStat>,
        val species: List<SpeciesStat>,
        val totalCount: Int,
        val durationSecs: Long = 0L,
        val ratePerHour: Double = 0.0,
        val totalDurationSecs: Long = 0L,
        val totalSessions: Int = 0,
        val firstDayKey: String? = null,
    )

    companion object {
        @Volatile private var instance: StatsRepository? = null
        fun get(context: Context): StatsRepository = instance ?: synchronized(this) {
            instance ?: StatsRepository(context).also { instance = it }
        }
    }
}
