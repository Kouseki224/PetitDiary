package io.github.kouseki224.petitdiary.data

import java.time.LocalDate

enum class HistoryRangeMode(val key: String, val label: String) {
    ALL("all", "全部"),
    MONTH("month", "本月"),
    WEEK("week", "近7日"),
    CUSTOM("custom", "自定义"),
}

data class HistoryDateRange(
    val mode: HistoryRangeMode = HistoryRangeMode.ALL,
    val customStart: String? = null,
    val customEnd: String? = null,
) {
    fun normalized(todayKey: String): HistoryDateRange {
        if (mode != HistoryRangeMode.CUSTOM) return HistoryDateRange(mode)
        val start = customStart?.takeIf(::isDayKey) ?: return HistoryDateRange(HistoryRangeMode.ALL)
        val end = customEnd?.takeIf(::isDayKey) ?: return HistoryDateRange(HistoryRangeMode.ALL)
        val lo = minOf(start, end)
        val hi = maxOf(start, end)
        if (lo > todayKey) return HistoryDateRange(HistoryRangeMode.CUSTOM, lo, hi)
        return HistoryDateRange(HistoryRangeMode.CUSTOM, lo, minOf(hi, todayKey))
    }

    fun contains(dayKey: String, todayKey: String): Boolean {
        if (!isDayKey(dayKey)) return false
        return when (mode) {
            HistoryRangeMode.ALL -> true
            HistoryRangeMode.MONTH -> dayKey.startsWith(todayKey.take(7))
            HistoryRangeMode.WEEK -> {
                val from = runCatching { LocalDate.parse(todayKey).minusDays(6).toString() }.getOrNull()
                if (from == null) dayKey == todayKey else dayKey in from..todayKey
            }
            HistoryRangeMode.CUSTOM -> {
                val start = customStart?.takeIf(::isDayKey) ?: return false
                val end = customEnd?.takeIf(::isDayKey) ?: return false
                val lo = minOf(start, end)
                val hi = maxOf(start, end)
                if (lo > todayKey) return false
                dayKey in lo..minOf(hi, todayKey)
            }
        }
    }
}

data class HistoryProfitSlice(
    val sessionId: Long,
    val dayKey: String,
    val species: List<SpeciesStat>,
)

data class HistoryCategoryProfit(
    val category: String,
    val count: Int,
    val profit: Double,
    val average: Double,
    val pricedCount: Int,
    val unpricedCount: Int,
)

data class HistoryProfitSummary(
    val total: Double,
    val totalCount: Int,
    val categories: List<HistoryCategoryProfit>,
    val unpricedCount: Int,
    val topTotalCategory: String?,
    val topAverageCategory: String?,
) {
    fun category(category: String): HistoryCategoryProfit? =
        categories.firstOrNull { it.category == category }
}

data class HistorySliceProfit(
    val profit: Double,
    val count: Int,
    val pricedCount: Int,
    val unpricedCount: Int,
)

data class HistoryMonthProfit(
    val monthKey: String,
    val profit: Double,
    val count: Int,
    val pricedCount: Int,
    val unpricedCount: Int,
)

fun mergeSpeciesStats(list: List<SpeciesStat>): List<SpeciesStat> {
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

private fun isDayKey(value: String): Boolean =
    value.length == 10 && value[4] == '-' && value[7] == '-' &&
        value.substring(0, 4).all { it.isDigit() } &&
        value.substring(5, 7).all { it.isDigit() } &&
        value.substring(8, 10).all { it.isDigit() }

object HistoryProfit {
    val categoryOrder = listOf(Category.FISH, Category.INSECT, Category.SHORE)

    fun summarize(
        slices: List<HistoryProfitSlice>,
        range: HistoryDateRange,
        todayKey: String,
        calcProfit: (List<SpeciesStat>) -> ProfitResult,
    ): HistoryProfitSummary {
        val active = slices.filter { range.contains(it.dayKey, todayKey) }
        val byCategory = active.flatMap { it.species }.groupBy { it.category }
        val categories = categoryOrder.map { category ->
            val merged = mergeSpeciesStats(byCategory[category].orEmpty())
            val count = merged.sumOf { it.count }
            val result = calcProfit(merged)
            HistoryCategoryProfit(
                category = category,
                count = count,
                profit = result.strategy,
                average = if (result.pricedCount > 0) result.strategy / result.pricedCount else 0.0,
                pricedCount = result.pricedCount,
                unpricedCount = result.unpricedCount,
            )
        }
        val total = categories.sumOf { it.profit }
        val topTotal = categories.filter { it.profit > 0.0 }.maxByOrNull { it.profit }?.category
        val topAverage = categories.filter { it.pricedCount > 0 && it.average > 0.0 }
            .maxByOrNull { it.average }?.category
        return HistoryProfitSummary(
            total = total,
            totalCount = categories.sumOf { it.count },
            categories = categories,
            unpricedCount = categories.sumOf { it.unpricedCount },
            topTotalCategory = topTotal,
            topAverageCategory = topAverage,
        )
    }

    fun sliceProfit(
        slice: HistoryProfitSlice?,
        filter: String?,
        calcProfit: (List<SpeciesStat>) -> ProfitResult,
    ): HistorySliceProfit? {
        if (slice == null) return null
        val species = if (filter == null) slice.species else slice.species.filter { it.category == filter }
        val result = calcProfit(species)
        return HistorySliceProfit(
            profit = result.strategy,
            count = species.sumOf { it.count },
            pricedCount = result.pricedCount,
            unpricedCount = result.unpricedCount,
        )
    }

    fun monthTotals(
        slices: List<HistoryProfitSlice>,
        filter: String?,
        calcProfit: (List<SpeciesStat>) -> ProfitResult,
    ): Map<String, HistoryMonthProfit> {
        return slices.groupBy { it.dayKey.take(7) }.mapValues { (month, monthSlices) ->
            val species = monthSlices.flatMap { slice ->
                if (filter == null) slice.species else slice.species.filter { it.category == filter }
            }
            val merged = mergeSpeciesStats(species)
            val result = calcProfit(merged)
            HistoryMonthProfit(
                monthKey = month,
                profit = result.strategy,
                count = merged.sumOf { it.count },
                pricedCount = result.pricedCount,
                unpricedCount = result.unpricedCount,
            )
        }
    }
}
