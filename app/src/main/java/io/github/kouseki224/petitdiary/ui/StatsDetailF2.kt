package io.github.kouseki224.petitdiary.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.DayStat
import io.github.kouseki224.petitdiary.data.HourBucket
import io.github.kouseki224.petitdiary.data.ProfitResult
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.QualityOrder
import io.github.kouseki224.petitdiary.data.SessionStat
import io.github.kouseki224.petitdiary.data.SpeciesStat
import io.github.kouseki224.petitdiary.data.StatsRepository
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.CatalogIcon
import io.github.kouseki224.petitdiary.ui.components.rememberGameDayKey
import io.github.kouseki224.petitdiary.ui.theme.LocalDarkTheme
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val F2CoinLight = Color(0xFFDD9A2B)
private val F2CoinDark = Color(0xFFF2C14E)
private val F2RadiantLight = Color(0xFFE86A92)
private val F2RadiantDark = Color(0xFFFF8FB3)
private val F2InsectsLight = Color(0xFFD9A23A)
private val F2InsectsDark = Color(0xFFFFC96B)
private val F2ShoreLight = Color(0xFF5B8FB9)
private val F2ShoreDark = Color(0xFF78B6E6)
// 品质色负责圆点/描边/环形图，浅色底用明亮饱和色；文字统一用正文色保证可读
private val F2QualityGoldLight = Color(0xFFE8A317)
private val F2QualityGoldDark = Color(0xFFF2C14E)
private val F2QualityPurpleLight = Color(0xFF8B6FE8)
private val F2QualityPurpleDark = Color(0xFFA78BFA)
private val F2QualityGrayLight = Color(0xFF8E9BAA)
private val F2QualityGrayDark = Color(0xFFA7B3C7)
private val F2TagColors = listOf(
    "all" to "全部", "radiant" to "焕彩", "rare" to "紫/金", "gold" to "金",
    "purple" to "紫", "gray" to "普通",
)
private val F2SortOptions = listOf(
    "count" to "按数量", "rarity" to "按品质", "recent" to "按最近", "coins" to "按估算收益",
)
private val F2HourOrder = listOf(6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 0, 1, 2, 3, 4, 5)

@Composable
private fun f2Coin(): Color = LocalDiaryTokens.current.gold

@Composable
private fun f2Radiant(): Color = if (LocalDarkTheme.current) F2RadiantDark else F2RadiantLight

@Composable
private fun f2Quality(q: String): Color = when (q) {
    Quality.GOLD -> if (LocalDarkTheme.current) F2QualityGoldDark else F2QualityGoldLight
    Quality.PURPLE -> if (LocalDarkTheme.current) F2QualityPurpleDark else F2QualityPurpleLight
    else -> if (LocalDarkTheme.current) F2QualityGrayDark else F2QualityGrayLight
}

@Composable
private fun f2CatColor(cat: String): Color = when (cat) {
    Category.FISH -> MaterialTheme.colorScheme.primary
    Category.INSECT -> if (LocalDarkTheme.current) F2InsectsDark else F2InsectsLight
    Category.SHORE -> if (LocalDarkTheme.current) F2ShoreDark else F2ShoreLight
    else -> MaterialTheme.colorScheme.primary
}

private fun f2Tint(base: Color, tint: Color, fraction: Float): Color = lerp(base, tint, fraction)

private fun pad2(v: Int): String = v.toString().padStart(2, '0')
private fun dateLabel(key: String): String = "${key.substring(5, 7).toIntOrNull() ?: 0}月${key.substring(8, 10).toIntOrNull() ?: 0}日"
private fun monthLabel(month: String): String = "${month.substring(0, 4)}年${month.substring(5, 7).toIntOrNull() ?: 0}月"
private fun weekdayLabel(key: String): String {
    val wd = runCatching { LocalDate.parse(key).dayOfWeek.value }.getOrDefault(1)
    return listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[(wd - 1).coerceIn(0, 6)]
}
private fun fmtDuration(sec: Long): String {
    val s = sec.coerceAtLeast(0L)
    val h = (s / 3600).toInt()
    val m = ((s % 3600) / 60).toInt()
    return if (h > 0) "${h}时${pad2(m)}分" else "${m}分"
}
private fun hourLabel(hour: Int): String = "${pad2(hour)}:00–${pad2((hour + 1) % 24)}:00"
private fun sessionTimeLabel(startedAt: Long, endedAt: Long?): String {
    val fmt = SimpleDateFormat("HH:mm", Locale.CHINA)
    val start = fmt.format(Date(startedAt))
    val end = endedAt?.let { fmt.format(Date(it)) } ?: "进行中"
    return "$start–$end（本地时间）"
}
private fun categoryUnit(cat: String): String = if (cat == Category.FISH) "条" else "只"
private fun rarityRank(q: String): Int = when (q) {
    Quality.GOLD -> 0
    Quality.PURPLE -> 1
    else -> 2
}

private fun speciesRarityRank(s: SpeciesStat): Int = QualityOrder.rank(s.quality, s.radiantCount > 0)
private fun filterCat(list: List<SpeciesStat>, category: String?): List<SpeciesStat> =
    if (category == null) list else list.filter { it.category == category }

private fun periodLabelText(range: StatsRange): String = when (range) {
    StatsRange.ALL -> "全部"
    StatsRange.MONTH -> "本月"
    StatsRange.WEEK -> "近7日"
    StatsRange.TODAY -> "今日"
    StatsRange.DAY -> "单日"
    StatsRange.SESSION -> "本场"
}

private fun emptyDay(dayKey: String, stats: StatsRepository): DayStat =
    DayStat(dayKey, 0, emptyList(), stats.calcProfit(emptyList(), 0), 0, 0, 0, 0, 0, emptyList())

private data class QualityCounts(val gold: Int, val purple: Int, val normal: Int, val total: Int, val radiant: Int)

private data class F2CmpSession(
    val raw: SessionStat,
    val count: Int,
    val ratePerHour: Double,
    val profit: ProfitResult,
)

private fun qualityCounts(species: List<SpeciesStat>): QualityCounts {
    var gold = 0
    var purple = 0
    var normal = 0
    var radiant = 0
    for (s in species) {
        when (s.quality) {
            Quality.GOLD -> gold += s.count
            Quality.PURPLE -> purple += s.count
            else -> normal += s.count
        }
        radiant += s.radiantCount
    }
    return QualityCounts(gold, purple, normal, gold + purple + normal, radiant)
}

private fun effectiveBaseCoins(s: SpeciesStat, radiantSell: Boolean): Double {
    if (!s.catalogLinked || s.p1 <= 0) return 0.0
    val radiant = s.radiantCount.coerceIn(0, s.count)
    val normal = s.count - radiant
    val base = s.unitWeighted * normal
    return if (radiantSell) base + s.p3.toDouble() * radiant else base
}

private fun breakdownCoins(species: List<SpeciesStat>, profit: ProfitResult, radiantSell: Boolean): Triple<Double, Double, Double> {
    var gold = 0.0
    var purple = 0.0
    var normal = 0.0
    for (s in species) {
        if (!s.catalogLinked || s.p1 <= 0) continue
        val coins = effectiveBaseCoins(s, radiantSell)
        when (s.quality) {
            Quality.GOLD -> gold += coins
            Quality.PURPLE -> purple += coins
            else -> normal += coins
        }
    }
    val direct = gold + purple + normal
    val soupGain = profit.soupNetGain.coerceAtLeast(0.0)
    if (direct <= 0.0) return Triple(0.0, 0.0, 0.0)
    return Triple(
        gold + soupGain * (gold / direct),
        purple + soupGain * (purple / direct),
        normal + soupGain * (normal / direct),
    )
}

private fun lastCaptureLabel(stats: StatsRepository, s: SpeciesStat): String {
    val ts = s.lastCapturedAt ?: return "最近 —"
    val key = stats.gameDay(ts)
    return "最近 ${key.substring(5, 7).toIntOrNull() ?: 0}/${key.substring(8, 10).toIntOrNull() ?: 0}"
}

private fun sessionsForDay(b: StatsRepository.StatsBundle, stats: StatsRepository, dayKey: String, category: String?): List<SessionStat> =
    b.sessions.filter { s ->
        stats.gameDay(s.startedAt) == dayKey &&
            (category == null || s.species.any { it.category == category })
    }

private fun sessionsForCategory(b: StatsRepository.StatsBundle, category: String?): List<SessionStat> =
    if (category == null) b.sessions else b.sessions.filter { s -> s.species.any { it.category == category } }

@Composable
private fun F2Card(
    modifier: Modifier = Modifier,
    padding: androidx.compose.ui.unit.Dp = 14.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val shape = cardShape()
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, tokens.line.copy(alpha = 0.6f), shape)
            .padding(padding),
        content = content,
    )
}

@Composable
private fun F2Chip(text: String, tint: Color? = null, modifier: Modifier = Modifier) {
    val fg = tint ?: MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(fg.copy(alpha = 0.13f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(text, fontSize = 8.5.sp, fontWeight = FontWeight.W800, color = fg, maxLines = 1)
    }
}

@Composable
private fun F2ChipButton(
    text: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    val bg = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val fg = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, if (active) Color.Transparent else MaterialTheme.colorScheme.outline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(text, fontSize = 8.8.sp, fontWeight = FontWeight.W700, color = fg, maxLines = 1)
    }
}

@Composable
private fun F2Seg(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    fontSize: Float = 8.5f,
    onPick: (Int) -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.surface2)
            .border(1.dp, tokens.line, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (on) tokens.primary else Color.Transparent)
                    .clickable { onPick(i) }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = fontSize.sp,
                    fontWeight = FontWeight.W700,
                    color = if (on) tokens.onPrimary else tokens.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun F2Divider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
    )
}

@Composable
private fun F2FootNote(text: String) {
    Text(
        text,
        fontSize = 8.5.sp,
        lineHeight = 13.5.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 3.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun DetailedStatsF2(
    stats: StatsRepository,
    bundle: StatsRepository.StatsBundle,
    detailed: Boolean,
    onDetailedChange: (Boolean) -> Unit,
    category: String?,
    onCategory: (String?) -> Unit,
    soupTier: String,
    starWeights: String,
    soupScope: String,
    radiantSell: Boolean,
    onParamsChange: (String, String, String, Boolean) -> Unit,
    range: StatsRange,
    scopedDay: DayStat,
    periodLabel: String,
    todayKey: String,
    onPickDay: (String) -> Unit = {},
    scopeBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedDay by remember { mutableStateOf(todayKey) }
    var month by remember { mutableStateOf(todayKey.take(7)) }
    var lastTodayKey by remember { mutableStateOf(todayKey) }
    LaunchedEffect(todayKey) {
        if (selectedDay == lastTodayKey) {
            selectedDay = todayKey
            month = todayKey.take(7)
        }
        lastTodayKey = todayKey
    }
    var calOpen by remember { mutableStateOf(false) }
    var calSpecies by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(0) }
    var qmode by remember { mutableStateOf(0) }
    var trendMetric by remember { mutableStateOf(0) }
    var speciesScope by remember { mutableStateOf(0) }
    var speciesQuery by remember { mutableStateOf("") }
    var speciesFilter by remember { mutableStateOf("all") }
    var speciesSort by remember { mutableStateOf("count") }
    var speciesExpanded by remember { mutableStateOf(false) }
    val daysMap = remember(bundle.days) { bundle.days.associateBy { it.dayKey } }
    val pickedDay = daysMap[selectedDay] ?: emptyDay(selectedDay, stats)
    val listState = rememberLazyListState()
    var tabInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(tab) {
        if (tabInitialized) listState.scrollToItem(0)
        tabInitialized = true
    }
    LaunchedEffect(range, bundle.sessions.firstOrNull()?.sessionId, scopedDay.dayKey) {
        when (range) {
            StatsRange.SESSION -> {
                val key = bundle.days.firstOrNull()?.dayKey ?: todayKey
                selectedDay = key
                month = key.take(7)
            }
            StatsRange.TODAY -> {
                selectedDay = todayKey
                month = todayKey.take(7)
            }
            StatsRange.DAY -> {
                selectedDay = scopedDay.dayKey
                month = scopedDay.dayKey.take(7)
            }
            StatsRange.MONTH -> {
                month = todayKey.take(7)
                if (!selectedDay.startsWith(todayKey.take(7))) selectedDay = todayKey
            }
            StatsRange.WEEK -> {
                val weekStart = runCatching { LocalDate.parse(todayKey).minusDays(6).toString() }.getOrDefault(todayKey)
                if (selectedDay !in weekStart..todayKey) selectedDay = todayKey
                month = selectedDay.take(7)
            }
            StatsRange.ALL -> Unit
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = 8.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "top") {
            Column {
                StatsHeader(detailed, onDetailedChange)
                Spacer(Modifier.height(9.dp))
                CategoryAndFloatRow(category, onCategory)
                Spacer(Modifier.height(9.dp))
                scopeBar()
            }
        }
        item(key = "hero") {
            F2Hero(
                stats = stats,
                day = scopedDay,
                dayKey = selectedDay,
                todayKey = todayKey,
                category = category,
                onToday = { selectedDay = todayKey; month = todayKey.take(7); if (range == StatsRange.DAY) onPickDay(todayKey) },
                periodLabel = periodLabel,
            )
        }
        item(key = "cats") {
            F2CategoryGrid(
                species = scopedDay.species,
                selectedCategory = category,
                onCategory = onCategory,
            )
        }
        stickyHeader(key = "tabs") {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(top = 2.dp, bottom = 4.dp),
            ) {
                F2TabBar(tab) { tab = it }
            }
        }
        item(key = "content") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (tab) {
                    1 -> F2TrendTab(stats, bundle, category, trendMetric, range, selectedDay) { trendMetric = it }
                    2 -> F2SpeciesTab(
                        stats = stats,
                        bundle = bundle,
                        category = category,
                        selectedDay = selectedDay,
                        dayOverride = if (range == StatsRange.ALL) null else scopedDay,
                        range = range,
                        scope = speciesScope,
                        onScope = { speciesScope = it },
                        query = speciesQuery,
                        onQuery = { speciesQuery = it },
                        filter = speciesFilter,
                        onFilter = { speciesFilter = it },
                        sort = speciesSort,
                        onSort = { speciesSort = it },
                        expanded = speciesExpanded,
                        onExpanded = { speciesExpanded = it },
                        radiantSell = radiantSell,
                    )
                    3 -> F2CompareTab(
                        stats = stats,
                        bundle = bundle,
                        category = category,
                        soupTier = soupTier,
                        starWeights = starWeights,
                        soupScope = soupScope,
                        radiantSell = radiantSell,
                        onParamsChange = onParamsChange,
                    )
                    4 -> F2CumulativeTab(
                        stats = stats,
                        bundle = bundle,
                        category = category,
                        onCategory = onCategory,
                        qmode = qmode,
                        onQmode = { qmode = it },
                        radiantSell = radiantSell,
                        range = range,
                    )
                    else -> {
                        F2CalendarCard(
                            stats = stats,
                            bundle = bundle,
                            category = category,
                            month = month,
                            open = calOpen,
                            calSpecies = calSpecies,
                            selectedDay = selectedDay,
                            todayKey = todayKey,
                            range = range,
                            onToggleOpen = { calOpen = !calOpen },
                            onMonthChange = { month = it },
                            onCalSpecies = { calSpecies = it },
                            onSelectDay = { key ->
                                selectedDay = key
                                if (key.take(7) != month) month = key.take(7)
                                if (range == StatsRange.DAY) onPickDay(key)
                            },
                            onToday = {
                                selectedDay = todayKey
                                month = todayKey.take(7)
                                if (range == StatsRange.DAY) onPickDay(todayKey)
                            },
                            onLatest = {
                                val latest = bundle.days.firstOrNull()?.dayKey ?: todayKey
                                selectedDay = latest
                                month = latest.take(7)
                                if (range == StatsRange.DAY) onPickDay(latest)
                            },
                        )
                        F2InlineDayCard(
                            stats = stats,
                            bundle = bundle,
                            day = pickedDay,
                            dayKey = selectedDay,
                            todayKey = todayKey,
                            category = category,
                            onToday = { selectedDay = todayKey; month = todayKey.take(7); if (range == StatsRange.DAY) onPickDay(todayKey) },
                        )
                        F2ProfitCard(
                            stats = stats,
                            species = filterCat(scopedDay.species, category),
                            durationSecs = scopedDay.durationSecs,
                            title = "${periodLabel} · 收益估算",
                            radiantSell = radiantSell,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun F2Hero(
    stats: StatsRepository,
    day: DayStat,
    dayKey: String,
    todayKey: String,
    category: String?,
    onToday: () -> Unit,
    periodLabel: String? = null,
) {
    val species = filterCat(day.species, category)
    val count = species.sumOf { it.count }
    val q = qualityCounts(species)
    val profit = stats.calcProfit(species, day.durationSecs)
    val duration = day.durationSecs
    val rate = if (duration >= 30) count / (duration / 3600.0) else 0.0
    val tokens = LocalDiaryTokens.current
    val raw = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        periodLabel ?: "${dateLabel(dayKey)} · 当日收获",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = muted,
                    )
                    if (periodLabel == null && dayKey != todayKey) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "回到今天",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onToday),
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        count.toString(),
                        fontSize = 39.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = tokens.numberFont,
                        color = raw,
                        lineHeight = 40.sp,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("个", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = muted, modifier = Modifier.padding(bottom = 5.dp))
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    "${species.size} 种 · 焕彩 ${q.radiant} · 金 ${q.gold} 紫 ${q.purple}",
                    fontSize = 9.sp,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(top = 3.dp)) {
                Text("预计收益", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = muted)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        profit.strategy.roundToInt().toString(),
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = tokens.numberFont,
                        color = f2Coin(),
                        lineHeight = 23.sp,
                    )
                    Spacer(Modifier.width(2.dp))
                    Text("碎钱", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = muted, modifier = Modifier.padding(bottom = 2.dp))
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("游玩 ${fmtDuration(duration)}", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = muted)
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("%.1f 个/时".format(rate), fontSize = 8.sp, fontWeight = FontWeight.Bold, color = muted)
                    }
                }
            }
        }
        Spacer(Modifier.height(11.dp))
        F2Divider()
    }
}

@Composable
private fun F2CategoryGrid(
    species: List<SpeciesStat>,
    selectedCategory: String?,
    onCategory: (String?) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        listOf(Category.FISH, Category.INSECT, Category.SHORE).forEach { cat ->
            val total = species.sumOf { it.count }.coerceAtLeast(1)
            val count = species.filter { it.category == cat }.sumOf { it.count }
            val tint = f2CatColor(cat)
            val surface = MaterialTheme.colorScheme.surface
            val selected = selectedCategory == cat
            val shape = tileShape()
            Column(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(f2Tint(surface, tint, if (selected) 0.19f else 0.12f))
                    .border(1.dp, f2Tint(MaterialTheme.colorScheme.outline, tint, 0.18f), shape)
                    .clickable { onCategory(if (selected) null else cat) }
                    .padding(11.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val sampleId = when (cat) {
                        Category.FISH -> "41061"
                        Category.INSECT -> "44124"
                        else -> "43018"
                    }
                    CatalogIcon("catalog/icons/$sampleId.webp", 24.dp)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        when (cat) {
                            Category.FISH -> "鱼"
                            Category.INSECT -> "虫"
                            else -> "岸"
                        },
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(count.toString(), fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, lineHeight = 24.sp)
                    Spacer(Modifier.width(2.dp))
                    Text(categoryUnit(cat), fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp))
                }
                Spacer(Modifier.height(2.dp))
                Text("占 ${count * 100 / total}%", fontSize = 8.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun F2TabBar(tab: Int, onTab: (Int) -> Unit) {
    val tabs = listOf(
        Triple("总览", AppIcons.Grid, 0),
        Triple("趋势", AppIcons.Trend, 1),
        Triple("物种", AppIcons.Fish, 2),
        Triple("场次", AppIcons.Flag, 3),
        Triple("累计", AppIcons.Star, 4),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tabs.forEach { (label, icon, index) ->
            val active = tab == index
            val shape = RoundedCornerShape(50)
            Row(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                    .border(1.dp, if (active) Color.Transparent else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), shape)
                    .clickable { onTab(index) }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, Modifier.size(13.dp), tint = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                Text(
                    label,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun F2CalendarCard(
    stats: StatsRepository,
    bundle: StatsRepository.StatsBundle,
    category: String?,
    month: String,
    open: Boolean,
    calSpecies: String?,
    selectedDay: String,
    todayKey: String,
    range: StatsRange,
    onToggleOpen: () -> Unit,
    onMonthChange: (String) -> Unit,
    onCalSpecies: (String?) -> Unit,
    onSelectDay: (String) -> Unit,
    onToday: () -> Unit,
    onLatest: () -> Unit,
) {
    val daysMap = remember(bundle.days) { bundle.days.associateBy { it.dayKey } }
    val ym = remember(month) { runCatching { YearMonth.parse(month) }.getOrDefault(YearMonth.from(LocalDate.parse(todayKey))) }
    val monthKeys = remember(ym) { (1..ym.lengthOfMonth()).map { "$month-${pad2(it)}" } }
    val offset = remember(ym) { ym.atDay(1).dayOfWeek.value - 1 }
    val speciesPool = remember(bundle.species, category) { filterCat(bundle.species, category).sortedByDescending { it.count } }
    val activeCalSpecies = calSpecies?.takeIf { name -> speciesPool.any { it.name == name } }
    LaunchedEffect(category, calSpecies, speciesPool) {
        if (calSpecies != null && activeCalSpecies == null) onCalSpecies(null)
    }
    var speciesMenu by remember { mutableStateOf(false) }
    val surface = MaterialTheme.colorScheme.surface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val gold = f2Coin()

    fun selectedSpecies(dayKey: String): List<SpeciesStat> {
        val day = daysMap[dayKey] ?: return emptyList()
        return day.species.filter { (activeCalSpecies == null || it.name == activeCalSpecies) && (category == null || it.category == category) }
    }
    val vals = remember(daysMap, monthKeys, activeCalSpecies, category) {
        monthKeys.associateWith { key -> selectedSpecies(key).sumOf { it.count } }
    }
    val maxVal = vals.values.maxOrNull() ?: 0
    val activeDays = vals.values.count { it > 0 }
    val monthTotal = vals.values.sum()
    val monthQ = remember(daysMap, monthKeys, activeCalSpecies, category) {
        qualityCounts(monthKeys.flatMap { selectedSpecies(it) })
    }
    val baseUnit = category?.let { categoryUnit(it) } ?: "个"
    val unit = activeCalSpecies?.let { name ->
        speciesPool.firstOrNull { it.name == name }?.let { categoryUnit(it.category) } ?: baseUnit
    } ?: baseUnit
    val periodWord = if (range == StatsRange.ALL) "本月" else periodLabelText(range)
    val summary = if (activeCalSpecies != null) {
        "$activeCalSpecies · $periodWord $monthTotal $unit · 活跃 $activeDays 天 · 最高 $maxVal $unit"
    } else {
        "$periodWord · $activeDays 个活跃日 · 共 $monthTotal $baseUnit · 金 ${monthQ.gold} 紫 ${monthQ.purple} 焕彩 ${monthQ.radiant}"
    }
    val anchorKey = when {
        selectedDay.startsWith("$month-") -> selectedDay
        month == todayKey.take(7) -> todayKey
        else -> "$month-15"
    }
    val anchorDate = runCatching { LocalDate.parse(anchorKey) }.getOrDefault(LocalDate.parse(todayKey))
    val weekStart = anchorDate.minusDays((anchorDate.dayOfWeek.value - 1).toLong())
    val weekKeys = (0..6).map { weekStart.plusDays(it.toLong()).toString() }
    val selectedVal = selectedSpecies(selectedDay).sumOf { it.count }
    val prevMonth = ym.minusMonths(1).toString()
    val nextMonth = ym.plusMonths(1).toString()
    val allowedMonths = when (range) {
        StatsRange.ALL -> null
        StatsRange.DAY -> setOf(selectedDay.take(7))
        else -> (bundle.days.map { it.dayKey.take(7) } + todayKey.take(7)).toSet()
    }
    val prevEnabled = allowedMonths == null || prevMonth in allowedMonths
    val nextEnabled = month < todayKey.take(7) && (allowedMonths == null || nextMonth in allowedMonths)
    val weekdayHeaders = listOf("一", "二", "三", "四", "五", "六", "日")

    F2Card(padding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("渔获日历", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
            if (!open) {
                F2ChipButton("今天", active = selectedDay == todayKey && month == todayKey.take(7), onClick = onToday)
                Spacer(Modifier.width(7.dp))
            }
            Row(Modifier.clickable(onClick = onToggleOpen), verticalAlignment = Alignment.CenterVertically) {
                Text(if (open) "收起月历" else "展开月历", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = primary)
                Spacer(Modifier.width(2.dp))
                Icon(AppIcons.Chev, null, Modifier.size(13.dp).rotate(if (open) -90f else 90f), tint = primary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(summary, fontSize = 8.8.sp, lineHeight = 13.sp, color = muted)
        Spacer(Modifier.height(8.dp))
        if (!open) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                weekKeys.forEachIndexed { idx, key ->
                    val list = selectedSpecies(key)
                    val v = list.sumOf { it.count }
                    val ratio = if (maxVal > 0) v.toFloat() / maxVal else 0f
                    val lv = if (v <= 0) 0 else if (ratio >= 0.7f) 3 else if (ratio >= 0.35f) 2 else 1
                    val dayQ = qualityCounts(list)
                    val selected = key == selectedDay
                    val today = key == todayKey
                    val shape = RoundedCornerShape(9.dp)
                    val bg = f2HeatBg(lv)
                    val fg = if (lv == 3) MaterialTheme.colorScheme.onPrimary else ink
                    val borderColor = when {
                        selected -> gold
                        today -> primary.copy(alpha = 0.7f)
                        lv == 0 -> outline.copy(alpha = 0.55f)
                        else -> Color.Transparent
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(shape)
                            .background(bg)
                            .border(if (selected) 1.6.dp else 1.dp, borderColor, shape)
                            .clickable { onSelectDay(key) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(weekdayHeaders[idx], fontSize = 7.sp, color = if (lv == 3) fg.copy(alpha = 0.85f) else muted, lineHeight = 8.sp)
                        Text(
                            (key.substring(8, 10).toIntOrNull() ?: 0).toString(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = fg,
                            lineHeight = 11.sp,
                        )
                        Text(
                            if (v > 0) v.toString() else "·",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (lv == 3) fg else muted,
                            lineHeight = 9.sp,
                        )
                        if (dayQ.gold > 0 || dayQ.purple > 0 || dayQ.radiant > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (dayQ.gold > 0) Box(Modifier.size(3.5.dp).clip(CircleShape).background(f2Quality(Quality.GOLD)))
                                if (dayQ.purple > 0) Box(Modifier.size(3.5.dp).clip(CircleShape).background(f2Quality(Quality.PURPLE)))
                                if (dayQ.radiant > 0) Box(Modifier.size(3.5.dp).clip(CircleShape).background(f2Radiant()))
                            }
                        } else {
                            Spacer(Modifier.height(3.5.dp))
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                F2ArrowButton("‹", enabled = prevEnabled) { if (prevEnabled) onMonthChange(prevMonth) }
                Text(monthLabel(month), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = ink, textAlign = TextAlign.Center, modifier = Modifier.width(96.dp))
                F2ArrowButton("›", enabled = nextEnabled) { if (nextEnabled) onMonthChange(nextMonth) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f)) {
                    val shape = RoundedCornerShape(9.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(surfaceVariant)
                            .border(1.dp, outline, shape)
                            .clickable { speciesMenu = true }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            activeCalSpecies ?: "全部物种",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text("⌄", fontSize = 10.sp, color = muted)
                    }
                    DropdownMenu(expanded = speciesMenu, onDismissRequest = { speciesMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("全部物种", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                            onClick = { onCalSpecies(null); speciesMenu = false },
                        )
                        speciesPool.forEach { sp ->
                            DropdownMenuItem(
                                text = { Text("${sp.name} (${sp.count})", fontSize = 10.sp) },
                                onClick = { onCalSpecies(sp.name); speciesMenu = false },
                            )
                        }
                    }
                }
                F2ChipButton("今天", active = selectedDay == todayKey, onClick = onToday)
                F2ChipButton("最近记录", onClick = onLatest)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                weekdayHeaders.forEach { h ->
                    Text(h, fontSize = 8.sp, color = muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(4.dp))
            val cells: List<String?> = List(offset) { null } + monthKeys
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { key ->
                        if (key == null) {
                            Spacer(Modifier.weight(1f).height(42.dp))
                        } else {
                            val list = selectedSpecies(key)
                            val v = vals[key] ?: 0
                            val ratio = if (maxVal > 0) v.toFloat() / maxVal else 0f
                            val lv = if (v <= 0) 0 else if (ratio >= 0.7f) 3 else if (ratio >= 0.35f) 2 else 1
                            val dayQ = qualityCounts(list)
                            val selected = key == selectedDay
                            val today = key == todayKey
                            val shape = RoundedCornerShape(9.dp)
                            val fg = if (lv == 3) MaterialTheme.colorScheme.onPrimary else ink
                            val borderColor = when {
                                selected -> gold
                                today -> primary.copy(alpha = 0.7f)
                                lv == 0 -> outline.copy(alpha = 0.55f)
                                else -> Color.Transparent
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(shape)
                                    .background(f2HeatBg(lv))
                                    .border(if (selected) 1.6.dp else 1.dp, borderColor, shape)
                                    .clickable { onSelectDay(key) },
                            ) {
                                Column(
                                    Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        (key.substring(8, 10).toIntOrNull() ?: 0).toString(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = fg,
                                        lineHeight = 10.sp,
                                    )
                                    Text(
                                        if (v > 0) v.toString() else "·",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (lv == 3) fg else muted,
                                        lineHeight = 9.sp,
                                    )
                                }
                                if (dayQ.gold > 0 || dayQ.purple > 0 || dayQ.radiant > 0) {
                                    Row(
                                        Modifier.align(Alignment.TopEnd).padding(3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                                    ) {
                                        if (dayQ.gold > 0) Box(Modifier.size(3.5.dp).clip(CircleShape).background(f2Quality(Quality.GOLD)))
                                        if (dayQ.purple > 0) Box(Modifier.size(3.5.dp).clip(CircleShape).background(f2Quality(Quality.PURPLE)))
                                        if (dayQ.radiant > 0) Box(Modifier.size(3.5.dp).clip(CircleShape).background(f2Radiant()))
                                    }
                                }
                            }
                        }
                    }
                    repeat((7 - week.size).coerceAtLeast(0)) {
                        Spacer(Modifier.weight(1f).height(42.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "选中 ${dateLabel(selectedDay)} · $selectedVal $unit",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ink,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(f2Quality(Quality.GOLD))); Spacer(Modifier.width(3.dp)); Text("金 ", fontSize = 8.5.sp, color = muted)
                Spacer(Modifier.width(3.dp))
                Box(Modifier.size(5.dp).clip(CircleShape).background(f2Quality(Quality.PURPLE))); Spacer(Modifier.width(3.dp)); Text("紫 ", fontSize = 8.5.sp, color = muted)
                Spacer(Modifier.width(3.dp))
                Box(Modifier.size(5.dp).clip(CircleShape).background(f2Radiant())); Spacer(Modifier.width(3.dp)); Text("焕彩", fontSize = 8.5.sp, color = muted)
            }
        }
    }
}

@Composable
private fun f2HeatBg(lv: Int): Color {
    val sv = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    return when (lv) {
        1 -> f2Tint(sv, primary, 0.16f)
        2 -> f2Tint(sv, primary, 0.34f)
        3 -> primary
        else -> Color.Transparent
    }
}

@Composable
private fun F2ArrowButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .size(23.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.35f), lineHeight = 14.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun F2InlineDayCard(
    stats: StatsRepository,
    bundle: StatsRepository.StatsBundle,
    day: DayStat,
    dayKey: String,
    todayKey: String,
    category: String?,
    onToday: () -> Unit,
) {
    val species = filterCat(day.species, category)
    val total = species.sumOf { it.count }
    val q = qualityCounts(species)
    val profit = stats.calcProfit(species, day.durationSecs)
    val isToday = dayKey == todayKey
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val gold = f2Coin()
    val sessions = sessionsForDay(bundle, stats, dayKey, category)
    F2Card(padding = 13.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${dateLabel(dayKey)} · 当日战报", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                    Spacer(Modifier.width(5.dp))
                    F2Chip(if (isToday) "今日" else "回看", MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "06:00 游戏日 · ${species.size} 种 · 焕彩 ${q.radiant} · 金 ${q.gold} 紫 ${q.purple}",
                    fontSize = 8.8.sp,
                    color = muted,
                )
            }
            if (!isToday) {
                F2ChipButton("回到今天", onClick = onToday)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            F2MiniStat("收获", total.toString(), "个", ink, Modifier.weight(1f))
            F2MiniStat("物种", species.size.toString(), "种", ink, Modifier.weight(1f))
            F2MiniStat("时长", fmtDuration(day.durationSecs), "", ink, Modifier.weight(1f))
            F2MiniStat("收益", profit.strategy.roundToInt().toString(), "碎钱", gold, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        F2Card(padding = 12.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("当日物种", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
                F2Chip("${species.size} 种 · $total 个")
            }
            Spacer(Modifier.height(9.dp))
            if (species.isEmpty()) {
                Text("当日暂无物种记录", fontSize = 9.5.sp, color = muted, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), textAlign = TextAlign.Center)
            } else {
                val sorted = remember(species) {
                    species.sortedWith(compareBy({ speciesRarityRank(it) }, { -it.count }, { it.name }))
                }
                val dark = LocalDarkTheme.current
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sorted.forEach { s ->
                        F2DailySpeciesChip(
                            species = s,
                            isNew = s.firstDayKey == dayKey,
                            dark = dark,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val hours = remember(day, category) {
            (if (category == null) day.hourly else day.hourlyByCategory[category].orEmpty())
                .filter { it.count > 0 }
                .sortedBy { (it.hour - 6 + 24) % 24 }
        }
        F2Card(padding = 12.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("06:00 起分时段（本地时间）", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
                F2Chip("${hours.size} 个活跃时段")
            }
            Spacer(Modifier.height(9.dp))
            if (hours.isEmpty()) {
                Text("当日暂无分时段数据", fontSize = 9.5.sp, color = muted, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), textAlign = TextAlign.Center)
            } else {
                val maxH = hours.maxOf { it.count }.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    hours.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { hb ->
                                val shape = RoundedCornerShape(10.dp)
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .clip(shape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), shape)
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                ) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(hourLabel(hb.hour), fontSize = 8.2.sp, fontWeight = FontWeight.Bold, color = muted, modifier = Modifier.weight(1f))
                                        Text("${hb.count} 个", fontSize = 8.2.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth((hb.count.toFloat() / maxH).coerceIn(0.08f, 1f))
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(MaterialTheme.colorScheme.primary),
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        F2Card(padding = 12.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("当日场次", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
                F2Chip("${sessions.size} 场")
            }
            Spacer(Modifier.height(8.dp))
            if (sessions.isEmpty()) {
                Text("当日暂无场次记录", fontSize = 9.5.sp, color = muted, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), textAlign = TextAlign.Center)
            } else {
                val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.CHINA) }
                val topNames = species.sortedByDescending { it.count }.take(3).joinToString(" · ") { "${it.name}×${it.count}" }
                sessions.forEachIndexed { idx, s ->
                    if (idx > 0) {
                        Spacer(Modifier.height(8.dp))
                        F2Divider()
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val active = s.endedAt == null || s.status == "active"
                        F2Chip(if (active) "记录中" else "已完成", MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(sessionTimeLabel(s.startedAt, s.endedAt), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = ink)
                        Spacer(Modifier.weight(1f))
                        Text("${s.count} 个", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("耗时 ${fmtDuration(s.durationSecs)}", fontSize = 8.3.sp, color = muted)
                        Text("效率 %.1f 个/时".format(s.ratePerHour), fontSize = 8.3.sp, color = muted)
                        Text("场次 #${sessions.size - idx}", fontSize = 8.3.sp, color = muted)
                    }
                    if (topNames.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(topNames, fontSize = 8.sp, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}


private val F2SunStarLight = Color(0xFFB87316)
private val F2SunStarDark = Color(0xFFFFD166)

// 品质色渐变描边：颜色在跑马灯上循环流动
private fun radiantMarqueeColors(quality: String): List<Color> = when (quality) {
    Quality.GOLD -> listOf(Color(0xFFF7D77C), Color(0xFFE8A317), Color(0xFFFFF0B8), Color(0xFFC58A16))
    Quality.PURPLE -> listOf(Color(0xFFD9CCFF), Color(0xFF8B6FE8), Color(0xFFEDE4FF), Color(0xFF765DC6))
    else -> listOf(Color(0xFFE7EDF5), Color(0xFF8E9BAA), Color(0xFFC6D1DF), Color(0xFF7D8B9C))
}

@Composable
private fun F2DailySpeciesChip(
    species: SpeciesStat,
    isNew: Boolean,
    dark: Boolean,
) {
    val qc = f2Quality(species.quality)
    if (species.radiantCount > 0) {
        val sweep = LocalStatsRadiantSweep.current
        val marquee = remember(species.quality) { radiantMarqueeColors(species.quality) }
        val shape = RoundedCornerShape(10.dp)
        val tokens = LocalDiaryTokens.current
        val bgBrush = remember(tokens) {
            Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft))
        }
        val inkColor = MaterialTheme.colorScheme.onSurface
        val starColor = if (dark) F2SunStarDark else F2SunStarLight
        Box(
            Modifier
                .shadow(2.dp, shape, ambientColor = tokens.ink.copy(alpha = 0.10f), spotColor = tokens.ink.copy(alpha = 0.10f))
                .clip(shape)
                .background(bgBrush, shape),
        ) {
            StatsRadiantChipOverlay(marquee, qc, Modifier.matchParentSize())
            Row(
                Modifier.padding(start = 7.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.Sparkle,
                    null,
                    Modifier
                        .size(10.dp)
                        .graphicsLayer {
                            val p = sweep?.value ?: -1f
                            if (p >= 0f) {
                                val wave = (sin(p * 4f * PI.toFloat()) + 1f) * 0.5f
                                rotationZ = 18f * wave
                                val sc = 0.86f + 0.28f * wave
                                scaleX = sc
                                scaleY = sc
                                alpha = 0.82f + 0.18f * wave
                            }
                        },
                    tint = starColor,
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(qc)
                        .border(0.6.dp, Color.White.copy(alpha = if (dark) 0.35f else 0.80f), CircleShape),
                )
                Spacer(Modifier.width(4.dp))
                Text(species.name, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = inkColor)
                Spacer(Modifier.width(3.dp))
                Text("×${species.count}", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = inkColor)
                if (isNew) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                    ) {
                        Text("新", fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        return
    }
    val tokens = LocalDiaryTokens.current
    val ink = MaterialTheme.colorScheme.onSurface
    val baseSurface = MaterialTheme.colorScheme.surfaceVariant
    val shape = RoundedCornerShape(9.dp)
    val tint = when {
        species.quality == Quality.GOLD -> if (dark) 0.20f else 0.16f
        species.quality == Quality.PURPLE -> if (dark) 0.18f else 0.14f
        else -> if (dark) 0.14f else 0.11f
    }
    val borderAlpha = if (dark) 0.66f else 0.62f
    Box(
        Modifier
            .clip(shape)
            .background(f2Tint(baseSurface, qc, tint), shape)
            .border(1.dp, qc.copy(alpha = borderAlpha), shape),
    ) {
        Row(
            Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(qc))
            Spacer(Modifier.width(4.dp))
            Text(species.name, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = ink)
            Spacer(Modifier.width(3.dp))
            Text("×${species.count}", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = ink)
            if (isNew) {
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                ) {
                    Text("新", fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun F2MiniStat(label: String, value: String, unit: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(vertical = 8.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = if (value.length > 5) 11.5.sp else 13.5.sp, fontWeight = FontWeight.ExtraBold, color = color, lineHeight = 15.sp)
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(1.dp))
                Text(unit, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 1.dp))
            }
        }
    }
}

@Composable
private fun F2QualityCard(
    species: List<SpeciesStat>,
    title: String,
    qmode: Int,
    onQmode: (Int) -> Unit,
) {
    val q = qualityCounts(species)
    val total = q.total
    val star = qmode == 1
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val gold = f2Quality(Quality.GOLD)
    val purple = f2Quality(Quality.PURPLE)
    val gray = f2Quality(Quality.GRAY)
    val emptyRing = MaterialTheme.colorScheme.surfaceVariant
    val star3 = (total * 0.05f).roundToInt()
    val star2 = (total * 0.30f).roundToInt()
    val star1 = (total - star3 - star2).coerceAtLeast(0)
    val radiantColor = f2Radiant()
    val entries: List<Triple<String, Int, Color>> = buildList {
        if (q.radiant > 0) add(Triple("焕彩品质", q.radiant, radiantColor))
        if (!star) {
            add(Triple("金色品质", q.gold, gold))
            add(Triple("紫色品质", q.purple, purple))
            add(Triple("普通品质", q.normal, gray))
        } else {
            add(Triple("3★ 预估", star3, gold))
            add(Triple("2★ 预估", star2, purple))
            add(Triple("1★ 预估", star1, gray))
        }
    }
    F2Card(padding = 16.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
            F2Seg(listOf("品质", "星级"), qmode, Modifier.width(88.dp), fontSize = 8.5f) { onQmode(it) }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val strokeW = size.minDimension * 0.20f
                    val inset = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    val arcTopLeft = Offset(inset, inset)
                    val stroke = Stroke(width = strokeW, cap = StrokeCap.Round)
                    if (total <= 0) {
                        drawArc(emptyRing, -90f, 360f, false, topLeft = arcTopLeft, size = arcSize, style = stroke)
                    } else {
                        val segs = if (!star) {
                            listOf(q.gold to gold, q.purple to purple, q.normal to gray)
                        } else {
                            listOf(star3 to gold, star2 to purple, star1 to gray)
                        }
                        var start = -90f
                        segs.forEach { (n, c) ->
                            if (n > 0) {
                                val sweep = 360f * n / total
                                drawArc(c, start, sweep, false, topLeft = arcTopLeft, size = arcSize, style = stroke)
                                start += sweep
                            }
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(total.toString(), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = ink, lineHeight = 20.sp)
                    Spacer(Modifier.height(1.dp))
                    Text(if (star) "预估星级" else "累计收获", fontSize = 8.sp, color = muted)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(
                Modifier.weight(1f).height(if (entries.size > 3) 104.dp else 86.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                entries.forEach { (label, count, color) ->
                    val pct = if (total > 0) "%.0f%%".format(count * 100.0 / total) else "0%"
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(color))
                        Spacer(Modifier.width(7.dp))
                        Text(
                            label,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ink,
                            modifier = Modifier.weight(1f),
                        )
                        Text("$count", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            pct,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = muted,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(34.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(13.dp))
        val footerShape = RoundedCornerShape(10.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .clip(footerShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                .padding(horizontal = 11.dp, vertical = 8.dp),
        ) {
            Text(
                if (!star) "焕彩 ${q.radiant} 个（最高品质）· 紫色 + 金色共 ${q.gold + q.purple} 个（${if (total > 0) (q.gold + q.purple) * 100 / total else 0}%）"
                else "焕彩 ${q.radiant} 个（最高品质）· 按 65% : 30% : 5% 星级概率估算",
                fontSize = 8.5.sp,
                lineHeight = 13.sp,
                color = muted,
            )
        }
    }
}

@Composable
private fun F2ProfitCard(
    stats: StatsRepository,
    species: List<SpeciesStat>,
    durationSecs: Long,
    title: String,
    radiantSell: Boolean,
) {
    val p = stats.calcProfit(species, durationSecs)
    val breakdown = breakdownCoins(species, p, radiantSell)
    val qGold = f2Quality(Quality.GOLD)
    val qPurple = f2Quality(Quality.PURPLE)
    val qGray = f2Quality(Quality.GRAY)
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val gold = f2Coin()
    val sumB = (breakdown.first + breakdown.second + breakdown.third).coerceAtLeast(0.001)
    val keepRadiant = species.sumOf { it.radiantCount }
    F2Card(padding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
            F2Chip("自动本地保存", gold)
        }
        Spacer(Modifier.height(10.dp))
        val shape14 = RoundedCornerShape(14.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape14)
                .background(f2Tint(surface, primary, 0.08f))
                .border(1.dp, f2Tint(MaterialTheme.colorScheme.outline, primary, 0.16f), shape14)
                .padding(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("直卖 + 时鱼汤", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = muted, modifier = Modifier.weight(1f))
                F2Chip("65% : 30% : 5%", gold)
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(p.strategy.roundToInt().toString(), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = gold, lineHeight = 26.sp)
                Spacer(Modifier.width(3.dp))
                Text("碎钱", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = muted, modifier = Modifier.padding(bottom = 3.dp))
            }
            Spacer(Modifier.height(3.dp))
            Text(
                "生鱼直卖 ${p.direct.roundToInt()} · 时均约 ${p.coinsPerHour.roundToInt()} 碎钱/时",
                fontSize = 8.5.sp,
                lineHeight = 13.sp,
                color = muted,
            )
        }
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            F2ProfitTile(
                "生鱼直卖", "${p.direct.roundToInt()}", "碎钱",
                "已估价 ${p.pricedCount} 个 · 无价目 ${p.unpricedCount} 个",
                false, Modifier.weight(1f),
            )
            F2ProfitTile(
                "时鱼汤方案", "${p.strategy.roundToInt()}", "碎钱",
                "可煮 ${p.pots} 锅（${p.cookedCount} 入锅）· 增量 +${p.soupNetGain.roundToInt()}",
                true, Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(9.dp))
        F2Divider()
        Spacer(Modifier.height(8.dp))
        Text("收益构成（含煮汤）", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = muted)
        Spacer(Modifier.height(3.dp))
        listOf(
            Triple("金色", breakdown.first, qGold),
            Triple("紫色", breakdown.second, qPurple),
            Triple("普通", breakdown.third, qGray),
        ).forEach { (label, coins, color) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(RoundedCornerShape(2.dp)).background(color))
                Spacer(Modifier.width(5.dp))
                Text(label, fontSize = 8.8.sp, color = muted, modifier = Modifier.weight(1f))
                Text("${coins.roundToInt()} 碎钱", fontSize = 8.8.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                Text(
                    "${(coins * 100 / sumB).roundToInt()}%",
                    fontSize = 8.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = muted,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(36.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "口径：单鱼按星级概率加权，每锅 2 条合规鱼 × 完美 ×1.20；" +
                if (radiantSell) "焕彩按 3★ 直卖计入估算。" else "焕彩保留收藏，不计入变现${if (keepRadiant > 0) "（保留 $keepRadiant 个）" else ""}。",
            fontSize = 8.5.sp,
            lineHeight = 13.sp,
            color = muted,
        )
    }
}

@Composable
private fun F2ProfitTile(label: String, value: String, unit: String, sub: String, highlight: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(11.dp)
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    Column(
        modifier
            .clip(shape)
            .background(if (highlight) f2Tint(surface, primary, 0.10f) else MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(label, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = if (highlight) primary else MaterialTheme.colorScheme.onSurface, lineHeight = 15.sp)
            Spacer(Modifier.width(2.dp))
            Text(unit, fontSize = 8.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 1.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(sub, fontSize = 7.5.sp, lineHeight = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun F2TrendTab(
    stats: StatsRepository,
    bundle: StatsRepository.StatsBundle,
    category: String?,
    metric: Int,
    range: StatsRange,
    selectedDay: String,
    onMetric: (Int) -> Unit,
) {
    val daysMap = remember(bundle.days) { bundle.days.associateBy { it.dayKey } }
    val todayKey = rememberGameDayKey()
    val today = remember(todayKey) { LocalDate.parse(todayKey) }
    val keys = remember(range, todayKey, selectedDay) {
        when (range) {
            StatsRange.ALL -> (13 downTo 0).map { today.minusDays(it.toLong()).toString() }
            StatsRange.WEEK -> (6 downTo 0).map { today.minusDays(it.toLong()).toString() }
            StatsRange.MONTH -> (0 until today.dayOfMonth).map { today.withDayOfMonth(1).plusDays(it.toLong()).toString() }
            StatsRange.TODAY -> listOf(todayKey)
            StatsRange.DAY -> listOf(selectedDay)
            StatsRange.SESSION -> listOf(selectedDay)
        }
    }
    val trendTitle = when (range) {
        StatsRange.ALL -> "近 14 日趋势"
        StatsRange.WEEK -> "近 7 日趋势"
        StatsRange.MONTH -> "本月趋势"
        StatsRange.TODAY -> "今日趋势"
        StatsRange.DAY -> "单日趋势"
        StatsRange.SESSION -> "本场趋势"
    }
    val trendFoot = when (range) {
        StatsRange.ALL -> "近 14 天 · 今日高亮"
        StatsRange.WEEK -> "近 7 天 · 今日高亮"
        StatsRange.MONTH -> "本月 · 今日高亮"
        StatsRange.TODAY -> "今日"
        StatsRange.DAY -> dateLabel(selectedDay)
        StatsRange.SESSION -> "本场"
    }
    val pts = keys.map { key ->
        val day = daysMap[key]
        val species = filterCat(day?.species ?: emptyList(), category)
        val catches = species.sumOf { it.count }
        val q = qualityCounts(species)
        val revenue = stats.calcProfit(species, day?.durationSecs ?: 0L).strategy
        Triple(key, catches, q.gold + q.purple) to revenue
    }
    val labels = listOf("钓获", "紫/金", "收益")
    val units = listOf("个", "个", "碎钱")
    val values = pts.map { triple ->
        when (metric) {
            1 -> triple.first.third.toDouble()
            2 -> triple.second
            else -> triple.first.second.toDouble()
        }
    }
    val maxVal = values.maxOrNull() ?: 0.0
    val peakIdx = values.indexOf(maxVal).coerceAtLeast(0)
    val focusIdx = keys.indexOf(todayKey).takeIf { it >= 0 } ?: values.lastIndex
    val focusLabel = when (range) {
        StatsRange.SESSION -> "本场"
        StatsRange.DAY -> "当日"
        else -> "今日"
    }
    val nz = values.filter { it > 0 }
    val avg = if (nz.isEmpty()) 0.0 else nz.sum() / nz.size
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val gold = f2Coin()
    F2Card(padding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(trendTitle, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
            F2Seg(labels, metric, Modifier.width(128.dp), fontSize = 8.5f) { onMetric(it) }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().height(72.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            values.forEachIndexed { idx, v ->
                val frac = if (maxVal > 0) (v / maxVal).toFloat() else 0f
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((70f * frac).coerceAtLeast(2f).dp)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(if (idx == focusIdx) gold else primary.copy(alpha = 0.78f)),
                    )
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            pts.forEach { triple ->
                val key = triple.first.first
                Text(
                    (key.substring(8, 10).toIntOrNull() ?: 0).toString(),
                    fontSize = 6.8.sp,
                    color = muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            val unit = units[metric]
            Text(
                "活跃日均 %.1f %s · 峰值 %s %s".format(avg, unit, if (maxVal % 1.0 == 0.0) maxVal.toInt().toString() else "%.1f".format(maxVal), unit),
                fontSize = 8.5.sp,
                color = muted,
                modifier = Modifier.weight(1f),
            )
            Text(trendFoot, fontSize = 8.5.sp, color = muted)
        }
    }
    F2Card(padding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("趋势速览", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
            F2Chip("06:00 口径")
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            F2AbBox(
                "峰值日",
                "${if (maxVal % 1.0 == 0.0) maxVal.toInt().toString() else "%.1f".format(maxVal)} ${units[metric]}",
                "${dateLabel(pts[peakIdx].first.first)} · ${weekdayLabel(pts[peakIdx].first.first)}",
                false, Modifier.weight(1f),
            )
            F2AbBox(
                focusLabel,
                "${if (values.getOrElse(focusIdx) { 0.0 } % 1.0 == 0.0) values.getOrElse(focusIdx) { 0.0 }.toInt().toString() else "%.1f".format(values.getOrElse(focusIdx) { 0.0 })} ${units[metric]}",
                "活跃日均 %.1f %s".format(avg, units[metric]),
                true, Modifier.weight(1f),
            )
        }
    }
    F2FootNote("切换指标查看钓获 / 紫/金 / 收益趋势；未识别与无价目不计入收益。")
}

@Composable
private fun F2AbBox(label: String, value: String, sub: String, highlight: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(11.dp)
    val accent = if (highlight) f2Coin() else MaterialTheme.colorScheme.primary
    Column(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(accent.copy(alpha = 0.16f))
                .padding(horizontal = 6.dp, vertical = 1.dp),
        ) {
            Text(label, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = accent)
        }
        Spacer(Modifier.height(5.dp))
        Text(value, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(3.dp))
        Text(sub, fontSize = 7.5.sp, lineHeight = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun F2SpeciesTab(
    stats: StatsRepository,
    bundle: StatsRepository.StatsBundle,
    category: String?,
    selectedDay: String,
    dayOverride: DayStat? = null,
    range: StatsRange = StatsRange.ALL,
    scope: Int,
    onScope: (Int) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    filter: String,
    onFilter: (String) -> Unit,
    sort: String,
    onSort: (String) -> Unit,
    expanded: Boolean,
    onExpanded: (Boolean) -> Unit,
    radiantSell: Boolean,
) {
    val dayMap = remember(bundle.days) { bundle.days.associateBy { it.dayKey } }
    val day = dayOverride ?: dayMap[selectedDay]
    val daySpecies = remember(day, category) { filterCat(day?.species ?: emptyList(), category) }
    val allSpecies = remember(bundle.species, category) { filterCat(bundle.species, category) }
    val scopeSpecies = if (scope == 0) daySpecies else allSpecies
    val scopeDuration = if (scope == 0) (day?.durationSecs ?: 0L) else sessionsForCategory(bundle, category).sumOf { it.durationSecs }
    val scopeProfit = stats.calcProfit(scopeSpecies, scopeDuration)
    val multiplier = if (scopeProfit.direct > 0.0) scopeProfit.strategy / scopeProfit.direct else 1.0
    val scopeTotal = scopeSpecies.sumOf { it.count }.coerceAtLeast(1)
    val filtered = remember(scopeSpecies, query, filter, sort, radiantSell) {
        scopeSpecies.filter { s ->
            val matchQuery = query.isBlank() || s.name.lowercase().contains(query.trim().lowercase())
            val matchFilter = when (filter) {
                "rare" -> s.quality == Quality.GOLD || s.quality == Quality.PURPLE
                "gold" -> s.quality == Quality.GOLD
                "purple" -> s.quality == Quality.PURPLE
                "gray" -> s.quality != Quality.GOLD && s.quality != Quality.PURPLE
                "radiant" -> s.radiantCount > 0
                else -> true
            }
            matchQuery && matchFilter
        }.sortedWith(
            when (sort) {
                "rarity" -> compareBy<SpeciesStat>({ speciesRarityRank(it) }, { -it.count }, { it.name })
                "recent" -> compareByDescending<SpeciesStat> { it.lastCapturedAt ?: Long.MIN_VALUE }.thenByDescending { it.count }
                "coins" -> compareByDescending<SpeciesStat> { effectiveBaseCoins(it, radiantSell) }.thenByDescending { it.count }
                else -> compareByDescending<SpeciesStat> { it.count }.thenBy { it.name }
            },
        )
    }
    val totalCount = filtered.sumOf { it.count }
    val totalCoins = filtered.sumOf { (effectiveBaseCoins(it, radiantSell) * multiplier).roundToInt() }
    val dirty = query.isNotBlank() || filter != "all"
    val dayWord = if (range == StatsRange.ALL) "当日" else "当前范围"
    val scopeLabel = if (scope == 0) {
        if (range == StatsRange.ALL) dateLabel(selectedDay) else periodLabelText(range)
    } else "累计"
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    var sortMenu by remember { mutableStateOf(false) }
    val sortLabel = F2SortOptions.firstOrNull { it.first == sort }?.second ?: "按数量"
    F2Card(padding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("物种 · ${if (scope == 0) dayWord else "累计"}", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
            F2Chip("${filtered.size} / ${scopeSpecies.size} 种")
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            val shape = RoundedCornerShape(10.dp)
            Row(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), shape)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Search, null, Modifier.size(13.dp), tint = muted)
                Spacer(Modifier.width(5.dp))
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = TextStyle(color = ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(primary),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text("搜索物种名称", fontSize = 10.sp, color = muted)
                            inner()
                        }
                    },
                )
            }
            Box {
                val sShape = RoundedCornerShape(10.dp)
                Row(
                    Modifier
                        .clip(sShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, sShape)
                        .clickable { sortMenu = true }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(sortLabel, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1)
                    Spacer(Modifier.width(3.dp))
                    Text("⌄", fontSize = 10.sp, color = muted)
                }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    F2SortOptions.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    label,
                                    fontSize = 10.sp,
                                    fontWeight = if (sort == value) FontWeight.ExtraBold else FontWeight.Normal,
                                    color = if (sort == value) primary else ink,
                                )
                            },
                            onClick = { onSort(value); sortMenu = false },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                F2TagColors.forEach { (value, label) ->
                    val on = filter == value
                    val shape = RoundedCornerShape(50)
                    Box(
                        Modifier
                            .clip(shape)
                            .background(if (on) primary else MaterialTheme.colorScheme.surface)
                            .border(1.dp, if (on) Color.Transparent else MaterialTheme.colorScheme.outline, shape)
                            .clickable { onFilter(value) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = if (on) MaterialTheme.colorScheme.onPrimary else muted)
                    }
                }
            }
            F2Seg(listOf("当日", "累计"), scope, Modifier.width(82.dp), fontSize = 8.2f) { onScope(it) }
        }
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "共 $totalCount 个 · ${filtered.size} 种 · ≈ $totalCoins 碎钱",
                fontSize = 8.5.sp,
                color = muted,
                modifier = Modifier.weight(1f),
            )
            if (dirty) {
                Text(
                    "重置搜索 / 筛选",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                    modifier = Modifier.clickable { onQuery(""); onFilter("all") },
                )
            } else {
                Text(scopeLabel, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = muted)
            }
        }
        Spacer(Modifier.height(9.dp))
        if (filtered.isEmpty()) {
            val shape = RoundedCornerShape(13.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                    .padding(vertical = 16.dp, horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("没有符合条件的物种", fontSize = 10.sp, color = muted)
                Spacer(Modifier.height(3.dp))
                Text("试试清除搜索或切换筛选条件", fontSize = 8.5.sp, color = muted)
                Spacer(Modifier.height(7.dp))
                Text(
                    "重置搜索与筛选",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                    modifier = Modifier.clickable { onQuery(""); onFilter("all") },
                )
            }
        } else {
            val pageSize = 24
            val visible = if (expanded || filtered.size <= pageSize) filtered else filtered.take(pageSize)
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                visible.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        pair.forEach { s ->
                            val coins = (effectiveBaseCoins(s, radiantSell) * multiplier).roundToInt()
                            F2SpeciesCard(
                                stats = stats,
                                s = s,
                                sharePct = s.count * 100 / scopeTotal,
                                coins = coins,
                                newDayKey = if (scope == 0) selectedDay else null,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (filtered.size > pageSize) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        F2ChipButton(
                            if (expanded) "收起，仅看前 $pageSize 种" else "展开全部（共 ${filtered.size} 种）",
                        ) { onExpanded(!expanded) }
                    }
                }
            }
        }
    }
    F2FootNote(
        (if (scope == 0) "当前展示 ${dateLabel(selectedDay)} 的已确认物种；" else "当前展示自首次记录起的累计已确认物种；") +
            "单击物种筛选项可按品质 / 焕彩过滤，焕彩仅作标记，默认保留不计入变现。",
    )
}

@Composable
private fun F2SpeciesCard(
    stats: StatsRepository,
    s: SpeciesStat,
    sharePct: Int,
    coins: Int,
    newDayKey: String?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(15.dp)
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val gold = f2Coin()
    val tokens = LocalDiaryTokens.current
    val effectiveQuality = remember(s.quality, s.name) {
        if (s.quality != Quality.UNKNOWN) s.quality
        else ServiceLocator.catalog.all().firstOrNull { it.name == s.name }?.quality ?: Quality.UNKNOWN
    }
    val qStyle = remember(effectiveQuality, tokens) { qualityCardStyle(effectiveQuality, tokens) }
    val iconShape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), shape)
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(iconShape)
                    .background(qStyle.bg)
                    .border(1.dp, qStyle.border, iconShape),
                contentAlignment = Alignment.Center,
            ) {
                CatalogIcon(s.iconPath, 28.dp, bare = true)
            }
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.name, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (s.radiantCount > 0) {
                        Spacer(Modifier.width(3.dp))
                        StatsRadiantMark()
                    }
                    if (newDayKey != null && s.firstDayKey == newDayKey) {
                        Spacer(Modifier.width(3.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) { Text("新", fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary) }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    if (s.p1 > 0) "1★${s.p1} / 2★${s.p2} / 3★${s.p3} 碎钱" else "未估价",
                    fontSize = 7.5.sp,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("占 $sharePct%", fontSize = 7.8.sp, fontWeight = FontWeight.SemiBold, color = muted, modifier = Modifier.weight(1f))
            Text(lastCaptureLabel(stats, s), fontSize = 7.8.sp, fontWeight = FontWeight.SemiBold, color = muted, maxLines = 1)
        }
        Spacer(Modifier.height(7.dp))
        F2Divider()
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text("×${s.count} ${categoryUnit(s.category)}", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
            Text(if (s.p1 > 0) "≈ $coins 碎钱" else "未估价", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = gold)
        }
    }
}

@Composable
private fun F2CompareTab(
    stats: StatsRepository,
    bundle: StatsRepository.StatsBundle,
    category: String?,
    soupTier: String,
    starWeights: String,
    soupScope: String,
    radiantSell: Boolean,
    onParamsChange: (String, String, String, Boolean) -> Unit,
) {
    val recent = sessionsForCategory(bundle, category).take(8).map { s ->
        if (category == null) {
            F2CmpSession(s, s.count, s.ratePerHour, s.profit)
        } else {
            val sp = filterCat(s.species, category)
            val cnt = sp.sumOf { it.count }
            val dur = s.durationSecs
            F2CmpSession(
                raw = s,
                count = cnt,
                ratePerHour = if (dur >= 30) cnt / (dur / 3600.0) else 0.0,
                profit = stats.calcProfit(sp, dur),
            )
        }
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val gold = f2Coin()
    if (recent.size < 2) {
        F2Card(padding = 14.dp) {
            Text("单次场次对比", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink)
            Spacer(Modifier.height(8.dp))
            Text("完成至少 2 场记录后解锁 A vs B 对比", fontSize = 9.5.sp, color = muted)
        }
    } else {
        val b = recent.first()
        val a = recent[1]
        val maxRate = recent.maxOf { it.ratePerHour }.coerceAtLeast(1.0)
        val ordered = recent.reversed()
        F2Card(padding = 14.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("单次场次对比", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
                F2Chip("近期 ${recent.size} 场")
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().height(86.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ordered.forEach { s ->
                    val isA = s.raw.sessionId == a.raw.sessionId
                    val isB = s.raw.sessionId == b.raw.sessionId
                    val frac = (s.ratePerHour / maxRate).toFloat().coerceIn(0f, 1f)
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.62f)
                                .height((62f * frac).coerceAtLeast(8f).dp)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .background(
                                    when {
                                        isA -> primary
                                        isB -> gold
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text("%.0f".format(s.ratePerHour), fontSize = 7.sp, color = muted, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("A 基准为上一场，B 对比为最近一场；下方参数可调整收益口径。", fontSize = 8.5.sp, color = muted)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                F2AbBox(
                    "基准 A", "%.1f 个/时".format(a.ratePerHour),
                    "${dateLabel(stats.gameDay(a.raw.startedAt))} ${sessionTimeLabel(a.raw.startedAt, a.raw.endedAt)}\n${a.count} 个 · ${a.raw.durationSecs / 60} 分钟",
                    false, Modifier.weight(1f),
                )
                F2AbBox(
                    "对比 B", "%.1f 个/时".format(b.ratePerHour),
                    "${dateLabel(stats.gameDay(b.raw.startedAt))} ${sessionTimeLabel(b.raw.startedAt, b.raw.endedAt)}\n${b.count} 个 · ${b.raw.durationSecs / 60} 分钟",
                    true, Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(9.dp))
            F2KvRow("效率（个/时）", "%.1f → %.1f".format(a.ratePerHour, b.ratePerHour))
            F2KvRow("单场渔获", "${a.count} → ${b.count} 个")
            F2KvRow("单场耗时", "${a.raw.durationSecs / 60} → ${b.raw.durationSecs / 60} 分")
        }
    }
    F2ParamsCard(
        soupTier = soupTier,
        starWeights = starWeights,
        soupScope = soupScope,
        radiantSell = radiantSell,
        onParamsChange = onParamsChange,
    )
    F2FootNote("口径说明：按每日 06:00 游戏日切分；单鱼回收价按 1/2/3 星概率加权；时鱼汤每锅 2 条合规鱼 × 熟练度倍率；未识别/无价目条数不计入估算。数据仅保存在本机。")
}

@Composable
private fun F2KvRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
    F2Divider()
}

@Composable
private fun F2ParamsCard(
    soupTier: String,
    starWeights: String,
    soupScope: String,
    radiantSell: Boolean,
    onParamsChange: (String, String, String, Boolean) -> Unit,
) {
    val weights = listOf("0.65,0.30,0.05", "1,0,0", "0.50,0.35,0.15")
    val tiers = listOf("beginner", "proficient", "skilled", "perfect")
    val tierIndex = tiers.indexOf(soupTier).coerceAtLeast(0)
    val weightIndex = weights.indexOf(starWeights).coerceAtLeast(0)
    val scopeIndex = if (soupScope == "all_eligible") 1 else 0
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    F2Card(padding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("收益估算参数", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
            F2Chip("自动本地保存", f2Coin())
        }
        Spacer(Modifier.height(10.dp))
        Text("1 / 2 / 3 星概率权重", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = ink)
        Spacer(Modifier.height(5.dp))
        F2Seg(listOf("默认 65/30/5", "1★保底", "偏高星"), weightIndex, Modifier.fillMaxWidth()) {
            onParamsChange(tiers[tierIndex], weights[it], soupScope, radiantSell)
        }
        Spacer(Modifier.height(10.dp))
        Text("时鱼汤熟练度倍率", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = ink)
        Spacer(Modifier.height(5.dp))
        F2Seg(listOf("入门", "掌握", "熟练", "完美"), tierIndex, Modifier.fillMaxWidth()) {
            onParamsChange(tiers[it], starWeights, soupScope, radiantSell)
        }
        Spacer(Modifier.height(10.dp))
        Text("入锅范围", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = ink)
        Spacer(Modifier.height(5.dp))
        F2Seg(listOf("仅普通鱼", "全部合规鱼"), scopeIndex, Modifier.fillMaxWidth()) {
            onParamsChange(soupTier, starWeights, if (it == 0) "normal_only" else "all_eligible", radiantSell)
        }
        Spacer(Modifier.height(10.dp))
        Text("焕彩个体处理", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = ink)
        Spacer(Modifier.height(5.dp))
        F2Seg(listOf("保留收藏", "按 3★ 直卖"), if (radiantSell) 1 else 0, Modifier.fillMaxWidth()) {
            onParamsChange(soupTier, starWeights, soupScope, it == 1)
        }
        Spacer(Modifier.height(10.dp))
        Text("未识别/无价目条数不计入估算 · 当前参数仅保存在本机。", fontSize = 8.sp, lineHeight = 12.sp, color = muted)
    }
}

@Composable
private fun F2CumulativeTab(
    stats: StatsRepository,
    bundle: StatsRepository.StatsBundle,
    category: String?,
    onCategory: (String?) -> Unit,
    qmode: Int,
    onQmode: (Int) -> Unit,
    radiantSell: Boolean,
    range: StatsRange = StatsRange.ALL,
) {
    val allSpecies = filterCat(bundle.species, category)
    val allTotal = allSpecies.sumOf { it.count }
    val q = qualityCounts(allSpecies)
    val sessions = sessionsForCategory(bundle, category)
    val totalDuration = sessions.sumOf { it.durationSecs }
    val profit = stats.calcProfit(allSpecies, totalDuration)
    val activeDays = if (category == null) bundle.days.size else bundle.days.count { d -> d.species.any { it.category == category } }
    val firstDay = if (category == null) bundle.firstDayKey else bundle.days.filter { d -> d.species.any { it.category == category } }.minOfOrNull { it.dayKey }
    val todayKey = rememberGameDayKey()
    val endDayKey = if (range == StatsRange.ALL) todayKey else (bundle.days.maxOfOrNull { it.dayKey } ?: todayKey)
    val scopeWord = if (range == StatsRange.ALL) "累计" else periodLabelText(range)
    val companionDays = if (firstDay != null) {
        runCatching { ChronoUnit.DAYS.between(LocalDate.parse(firstDay), LocalDate.parse(endDayKey)) + 1 }.getOrDefault(activeDays.toLong()).toInt()
    } else activeDays
    val dayMap = remember(bundle.days) { bundle.days.associateBy { it.dayKey } }
    val peakDay = dayMap.values.maxByOrNull { d -> filterCat(d.species, category).sumOf { it.count } }
    val peakCount = peakDay?.let { d -> filterCat(d.species, category).sumOf { it.count } } ?: 0
    val topSpecies = allSpecies.maxByOrNull { it.count }
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val gold = f2Coin()
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            F2CumKpi("${scopeWord}收获", allTotal.toString(), "个", "${allSpecies.size} 种 · 金 ${q.gold} 紫 ${q.purple}", ink, Modifier.weight(1f))
            F2CumKpi("${scopeWord}收益估算", profit.strategy.roundToInt().toString(), "碎钱", "直卖 ${profit.direct.roundToInt()} · 时鱼汤 +${profit.soupNetGain.roundToInt()}", gold, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            F2CumKpi("${scopeWord}记录时长", fmtDuration(totalDuration), "", "${sessions.size} 场 · 平均 %.1f 个/时".format(if (totalDuration >= 30) allTotal / (totalDuration / 3600.0) else 0.0), ink, Modifier.weight(1f))
            F2CumKpi("活跃与相伴", activeDays.toString(), "天", "自 ${firstDay?.let { dateLabel(it) } ?: "—"} 起共 $companionDays 天", ink, Modifier.weight(1f))
        }
    }
    F2CategoryGrid(
        species = bundle.species,
        selectedCategory = category,
        onCategory = onCategory,
    )
    F2Card(padding = 14.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${scopeWord}亮点", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
            F2Chip("自 ${firstDay?.let { dateLabel(it) } ?: "—"}")
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            F2AbBox(
                "最高单日", "$peakCount 个",
                peakDay?.let { "${dateLabel(it.dayKey)} · ${weekdayLabel(it.dayKey)}" } ?: "—",
                false, Modifier.weight(1f),
            )
            F2AbBox(
                "最多物种", topSpecies?.name ?: "—",
                topSpecies?.let { "×${it.count} ${categoryUnit(it.category)} · 占 ${it.count * 100 / allTotal.coerceAtLeast(1)}%" } ?: "—",
                true, Modifier.weight(1f),
            )
        }
    }
    F2QualityCard(allSpecies, "累计品质与星级", qmode, onQmode)
    F2ProfitCard(
        stats = stats,
        species = allSpecies,
        durationSecs = totalDuration,
        title = "${scopeWord}收益估算",
        radiantSell = radiantSell,
    )
    F2FootNote("${scopeWord}数据自 ${firstDay?.let { dateLabel(it) } ?: "—"} 起计算；活跃 $activeDays 天 / 共 $companionDays 天。")
}

@Composable
private fun F2CumKpi(label: String, value: String, unit: String, sub: String, color: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(15.dp)
    val ink = MaterialTheme.colorScheme.onSurface
    Column(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), shape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = if (value.length > 6) 16.sp else 20.sp, fontWeight = FontWeight.ExtraBold, color = color, lineHeight = 22.sp)
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(2.dp))
                Text(unit, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(sub, fontSize = 7.8.sp, lineHeight = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
