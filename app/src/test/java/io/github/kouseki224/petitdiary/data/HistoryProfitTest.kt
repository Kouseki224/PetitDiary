package io.github.kouseki224.petitdiary.data

import java.util.Calendar
import java.util.TimeZone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HistoryProfitTest {
    private val prices = mapOf(
        "游鱼" to PriceEntry("游鱼", intArrayOf(10, 12, 15), true),
        "金鱼" to PriceEntry("金鱼", intArrayOf(10, 12, 15), true),
        "甲虫" to PriceEntry("甲虫", intArrayOf(40, 50, 60), false),
        "贝壳" to PriceEntry("贝壳", intArrayOf(15, 18, 20), false),
    )

    private fun sp(
        name: String,
        category: String,
        count: Int = 1,
        unit: Double,
        quality: String = Quality.GRAY,
        radiant: Int = 0,
        linked: Boolean = true,
        soupEligible: Boolean = false,
    ): SpeciesStat {
        val entry = prices[name]
        return SpeciesStat(
            name = name,
            category = category,
            quality = quality,
            count = count,
            unitWeighted = unit,
            p1 = entry?.sellPrices?.get(0) ?: 0,
            p2 = entry?.sellPrices?.get(1) ?: 0,
            p3 = entry?.sellPrices?.get(2) ?: 0,
            soupEligible = soupEligible || entry?.soupEligible == true,
            catalogLinked = linked,
            radiantCount = radiant,
        )
    }

    private fun calc(
        species: List<SpeciesStat>,
        soupMultiplier: Double = 1.2,
        soupScope: String = "normal_only",
        radiantSell: Boolean = false,
    ): ProfitResult = computeProfit(
        species = species,
        prices = prices,
        durationSecs = 0L,
        soupMultiplier = soupMultiplier,
        soupScope = soupScope,
        radiantSell = radiantSell,
    )

    private fun assertApprox(expected: Double, actual: Double) {
        assertEquals(expected, actual, 1e-6)
    }

    private fun ts(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    @Test
    fun crossSixSlicesCountTowardTheirOwnGameDays() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
            val ranges = SessionGameDay.ranges(
                ts(2026, 12, 30, 5, 30),
                ts(2026, 12, 30, 6, 30),
            )
            assertEquals(2, ranges.size)
            val slices = listOf(
                HistoryProfitSlice(1, ranges[0].dayKey, listOf(sp("游鱼", Category.FISH, count = 1, unit = 10.0))),
                HistoryProfitSlice(1, ranges[1].dayKey, listOf(sp("游鱼", Category.FISH, count = 3, unit = 10.0))),
            )
            val firstDayRange = HistoryDateRange(HistoryRangeMode.CUSTOM, ranges[0].dayKey, ranges[0].dayKey)
            val secondDayRange = HistoryDateRange(HistoryRangeMode.CUSTOM, ranges[1].dayKey, ranges[1].dayKey)
            val first = HistoryProfit.summarize(slices, firstDayRange, ranges[1].dayKey, ::calc)
            val second = HistoryProfit.summarize(slices, secondDayRange, ranges[1].dayKey, ::calc)
            assertEquals(1, first.totalCount)
            assertApprox(10.0, first.total)
            assertEquals(3, second.totalCount)
            assertApprox(34.0, second.total)
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun summaryAggregatesCategoriesAndLeaderTags() {
        val slices = listOf(
            HistoryProfitSlice(1, "2026-12-07", listOf(sp("游鱼", Category.FISH, count = 10, unit = 10.0))),
            HistoryProfitSlice(2, "2026-12-08", listOf(sp("甲虫", Category.INSECT, count = 1, unit = 50.0))),
            HistoryProfitSlice(3, "2026-12-08", listOf(sp("贝壳", Category.SHORE, count = 1, unit = 20.0))),
        )
        val summary = HistoryProfit.summarize(slices, HistoryDateRange(), "2026-12-08", ::calc)

        assertEquals(listOf(Category.FISH, Category.INSECT, Category.SHORE), summary.categories.map { it.category })
        assertApprox(120.0, summary.category(Category.FISH)!!.profit)
        assertApprox(50.0, summary.category(Category.INSECT)!!.profit)
        assertApprox(20.0, summary.category(Category.SHORE)!!.profit)
        assertEquals(10, summary.category(Category.FISH)!!.count)
        assertApprox(12.0, summary.category(Category.FISH)!!.average)
        assertApprox(50.0, summary.category(Category.INSECT)!!.average)
        assertApprox(190.0, summary.total)
        assertEquals(12, summary.totalCount)
        assertEquals(Category.FISH, summary.topTotalCategory)
        assertEquals(Category.INSECT, summary.topAverageCategory)
        assertEquals(0, summary.unpricedCount)

        val combined = calc(slices.flatMap { it.species })
        assertApprox(summary.total, combined.strategy)
    }

    @Test
    fun rangeFiltersGameDays() {
        val slices = listOf(
            HistoryProfitSlice(1, "2026-11-30", listOf(sp("贝壳", Category.SHORE, unit = 20.0))),
            HistoryProfitSlice(2, "2026-12-01", listOf(sp("贝壳", Category.SHORE, unit = 20.0))),
            HistoryProfitSlice(3, "2026-12-07", listOf(sp("贝壳", Category.SHORE, unit = 20.0))),
            HistoryProfitSlice(4, "2026-12-08", listOf(sp("贝壳", Category.SHORE, unit = 20.0))),
        )
        val today = "2026-12-08"

        assertEquals(4, HistoryProfit.summarize(slices, HistoryDateRange(HistoryRangeMode.ALL), today, ::calc).totalCount)
        assertEquals(3, HistoryProfit.summarize(slices, HistoryDateRange(HistoryRangeMode.MONTH), today, ::calc).totalCount)
        assertEquals(2, HistoryProfit.summarize(slices, HistoryDateRange(HistoryRangeMode.WEEK), today, ::calc).totalCount)

        val custom = HistoryDateRange(HistoryRangeMode.CUSTOM, "2026-12-01", "2026-12-07")
        val customSummary = HistoryProfit.summarize(slices, custom, today, ::calc)
        assertEquals(2, customSummary.totalCount)
        assertApprox(40.0, customSummary.total)

        val reversed = HistoryDateRange(HistoryRangeMode.CUSTOM, "2026-12-07", "2026-12-01")
        assertEquals(2, HistoryProfit.summarize(slices, reversed, today, ::calc).totalCount)
    }

    @Test
    fun customRangeNormalizesOrderAndClampsFuture() {
        val normalized = HistoryDateRange(HistoryRangeMode.CUSTOM, "2026-12-10", "2026-12-01")
            .normalized("2026-12-08")
        assertEquals("2026-12-01", normalized.customStart)
        assertEquals("2026-12-08", normalized.customEnd)
        assertTrue(normalized.contains("2026-12-08", "2026-12-08"))
        assertFalse(normalized.contains("2026-12-09", "2026-12-08"))

        val future = HistoryDateRange(HistoryRangeMode.CUSTOM, "2026-12-10", "2026-12-12")
            .normalized("2026-12-08")
        assertFalse(future.contains("2026-12-08", "2026-12-08"))
        assertFalse(future.contains("2026-12-10", "2026-12-08"))
    }

    @Test
    fun unpricedItemsExcludedAndCounted() {
        val slice = HistoryProfitSlice(
            1,
            "2026-12-08",
            listOf(
                sp("游鱼", Category.FISH, count = 2, unit = 10.0),
                sp("神秘", Category.FISH, count = 3, unit = 0.0, linked = false),
                sp("无价鱼", Category.FISH, count = 1, unit = 99.0, linked = true),
            ),
        )
        val summary = HistoryProfit.summarize(listOf(slice), HistoryDateRange(), "2026-12-08", ::calc)
        assertEquals(6, summary.totalCount)
        assertEquals(4, summary.unpricedCount)
        assertApprox(24.0, summary.total)
        assertEquals(2, summary.category(Category.FISH)!!.pricedCount)
        assertEquals(4, summary.category(Category.FISH)!!.unpricedCount)
        assertApprox(12.0, summary.category(Category.FISH)!!.average)

        val filtered = HistoryProfit.sliceProfit(slice, Category.FISH, ::calc)!!
        assertEquals(6, filtered.count)
        assertEquals(4, filtered.unpricedCount)
        assertApprox(24.0, filtered.profit)

        val onlyUnpriced = HistoryProfitSlice(
            2,
            "2026-12-08",
            listOf(sp("神秘", Category.SHORE, count = 2, unit = 0.0, linked = false)),
        )
        val emptySummary = HistoryProfit.summarize(listOf(onlyUnpriced), HistoryDateRange(), "2026-12-08", ::calc)
        assertApprox(0.0, emptySummary.total)
        assertEquals(2, emptySummary.unpricedCount)
        assertNull(emptySummary.topTotalCategory)
        assertNull(emptySummary.topAverageCategory)
        assertNull(HistoryProfit.sliceProfit(null, null, ::calc))
    }

    @Test
    fun monthTotalsAggregateWithCategoryFilter() {
        val slices = listOf(
            HistoryProfitSlice(
                1,
                "2026-11-30",
                listOf(
                    sp("游鱼", Category.FISH, count = 2, unit = 10.0),
                    sp("甲虫", Category.INSECT, unit = 50.0),
                ),
            ),
            HistoryProfitSlice(
                2,
                "2026-12-01",
                listOf(
                    sp("游鱼", Category.FISH, count = 2, unit = 10.0),
                    sp("贝壳", Category.SHORE, unit = 20.0),
                ),
            ),
        )
        val all = HistoryProfit.monthTotals(slices, null, ::calc)
        assertEquals(setOf("2026-11", "2026-12"), all.keys)
        assertApprox(74.0, all["2026-11"]!!.profit)
        assertEquals(3, all["2026-11"]!!.count)
        assertApprox(44.0, all["2026-12"]!!.profit)
        assertEquals(3, all["2026-12"]!!.count)

        val fish = HistoryProfit.monthTotals(slices, Category.FISH, ::calc)
        assertApprox(24.0, fish["2026-11"]!!.profit)
        assertEquals(2, fish["2026-11"]!!.count)
        assertApprox(24.0, fish["2026-12"]!!.profit)

        val insect = HistoryProfit.monthTotals(slices, Category.INSECT, ::calc)
        assertApprox(50.0, insect["2026-11"]!!.profit)
        assertApprox(0.0, insect["2026-12"]!!.profit)
    }

    @Test
    fun sliceProfitFilterIncludesSoupOnlyForFish() {
        val slice = HistoryProfitSlice(
            1,
            "2026-12-08",
            listOf(
                sp("游鱼", Category.FISH, count = 2, unit = 10.0),
                sp("甲虫", Category.INSECT, unit = 50.0),
                sp("贝壳", Category.SHORE, unit = 20.0),
            ),
        )
        assertApprox(94.0, HistoryProfit.sliceProfit(slice, null, ::calc)!!.profit)
        assertEquals(4, HistoryProfit.sliceProfit(slice, null, ::calc)!!.count)
        assertApprox(24.0, HistoryProfit.sliceProfit(slice, Category.FISH, ::calc)!!.profit)
        assertApprox(50.0, HistoryProfit.sliceProfit(slice, Category.INSECT, ::calc)!!.profit)
        assertApprox(20.0, HistoryProfit.sliceProfit(slice, Category.SHORE, ::calc)!!.profit)
    }

    @Test
    fun profitCalculatorCategoryTotalsMatchCombinedAndRespectSettings() {
        val grayFish = sp("游鱼", Category.FISH, count = 2, unit = 10.0)
        val goldFish = sp("金鱼", Category.FISH, count = 2, unit = 10.0, quality = Quality.GOLD)
        val bug = sp("甲虫", Category.INSECT, unit = 50.0, soupEligible = true)

        val combinedNormal = calc(listOf(grayFish, goldFish, bug))
        assertApprox(94.0, combinedNormal.strategy)
        assertApprox(
            combinedNormal.strategy,
            calc(listOf(grayFish, goldFish)).strategy + calc(listOf(bug)).strategy,
        )

        val combinedAllEligible = calc(listOf(grayFish, goldFish, bug), soupScope = "all_eligible")
        assertApprox(98.0, combinedAllEligible.strategy)
        assertApprox(
            combinedAllEligible.strategy,
            calc(listOf(grayFish, goldFish), soupScope = "all_eligible").strategy +
                calc(listOf(bug), soupScope = "all_eligible").strategy,
        )

        val radiantFish = sp("游鱼", Category.FISH, count = 2, unit = 10.0, radiant = 1)
        val keepRadiant = calc(listOf(radiantFish))
        assertApprox(10.0, keepRadiant.strategy)
        assertEquals(1, keepRadiant.pricedCount)

        val sellRadiant = calc(listOf(radiantFish), radiantSell = true)
        assertApprox(25.0, sellRadiant.strategy)
        assertEquals(2, sellRadiant.pricedCount)
    }
}
