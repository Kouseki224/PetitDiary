package io.github.kouseki224.petitdiary.data

internal fun computeProfit(
    species: List<SpeciesStat>,
    prices: Map<String, PriceEntry>,
    durationSecs: Long,
    soupMultiplier: Double,
    soupScope: String,
    radiantSell: Boolean,
): ProfitResult {
    var direct = 0.0
    var min = 0.0
    var max = 0.0
    var priced = 0
    var unpriced = 0
    val cookable = mutableListOf<Pair<Double, Int>>()
    for (s in species) {
        if (!s.catalogLinked) { unpriced += s.count; continue }
        val entry = prices[s.name]
        if (entry == null) { unpriced += s.count; continue }
        val radiant = s.radiantCount.coerceIn(0, s.count)
        val normal = s.count - radiant
        if (normal > 0) {
            direct += s.unitWeighted * normal
            min += entry.sellPrices[0].toDouble() * normal
            max += entry.sellPrices[2].toDouble() * normal
            priced += normal
            val inScope = when (soupScope) {
                "all_eligible" -> true
                else -> s.quality != Quality.GOLD && s.quality != Quality.PURPLE
            }
            if (inScope && s.soupEligible && s.category == "fish") {
                cookable.add(s.unitWeighted to normal)
            }
        }
        if (radiant > 0 && radiantSell) {
            val p3 = entry.sellPrices[2].toDouble()
            direct += p3 * radiant
            min += p3 * radiant
            max += p3 * radiant
            priced += radiant
        }
    }
    // 时鱼汤净收益 = base*(倍率-1)，选单价最高的合规鱼入锅收益最大
    // 按物种聚合数量后再取最高价，避免为每条鱼创建 Pair 和排序
    cookable.sortByDescending { it.first }
    val totalCookable = cookable.sumOf { it.second }
    val pots = totalCookable / 2
    var need = pots * 2
    var cookedCount = 0
    var base = 0.0
    for ((unit, qty) in cookable) {
        if (need <= 0) break
        val take = minOf(qty, need)
        base += unit * take
        cookedCount += take
        need -= take
    }
    val soup = base * soupMultiplier
    val strategy = direct + base * (soupMultiplier - 1)
    val cph = if (durationSecs >= 30) strategy / (durationSecs / 3600.0) else 0.0
    return ProfitResult(
        direct, min, max, strategy, soup, strategy - direct,
        pots, cookedCount, priced, unpriced, cph,
    )
}
