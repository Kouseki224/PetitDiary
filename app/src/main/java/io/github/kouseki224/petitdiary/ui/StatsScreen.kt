package io.github.kouseki224.petitdiary.ui

import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Date
import java.util.Locale
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import io.github.kouseki224.petitdiary.ui.components.pressClickable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.kouseki224.petitdiary.AppNav
import io.github.kouseki224.petitdiary.LocalTabVisible
import io.github.kouseki224.petitdiary.Screen
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.QualityOrder
import io.github.kouseki224.petitdiary.data.SessionStat
import io.github.kouseki224.petitdiary.data.SpeciesStat
import io.github.kouseki224.petitdiary.data.StatsRepository
import io.github.kouseki224.petitdiary.data.UiStateCache
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.AppTabBar
import io.github.kouseki224.petitdiary.ui.components.CatalogIcon
import io.github.kouseki224.petitdiary.ui.components.DiaryCard
import io.github.kouseki224.petitdiary.ui.components.ThemeMark
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.fieldShape
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

private val CoinColor = Color(0xFFDD9A2B)

@Composable
private fun <T> rememberVisibleFlow(flow: StateFlow<T>, visible: Boolean, initial: T): androidx.compose.runtime.State<T> {
    val state = remember(flow) { mutableStateOf(initial) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(flow, visible, owner) {
        if (!visible) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            flow.collect { state.value = it }
        }
    }
    return state
}

@Composable
fun StatsScreen(nav: AppNav) {
    val stats = remember { StatsRepository.get(ServiceLocator.appContext) }
    val tabVisible = LocalTabVisible.current
    val bundle by rememberVisibleFlow(UiStateCache.statsBundle, tabVisible, null)
    var detailed by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf<String?>(null) }
    var statsRange by remember { mutableStateOf(StatsRange.ALL) }
    var statsDayKey by remember { mutableStateOf(stats.todayKey()) }
    var statsSessionId by remember { mutableStateOf<Long?>(null) }
    var simpleSort by remember { mutableStateOf("rarity") }
    var soupTier by remember { mutableStateOf(ServiceLocator.settings.soupTier) }
    var starWeights by remember { mutableStateOf(ServiceLocator.settings.starWeights) }
    var soupScope by remember { mutableStateOf(ServiceLocator.settings.soupScope) }
    var radiantSell by remember { mutableStateOf(ServiceLocator.settings.radiantSell) }
    val activeAccount by rememberVisibleFlow(ServiceLocator.accounts.activeAccountFlow, tabVisible, ServiceLocator.accounts.activeAccountFlow.value)
    LaunchedEffect(soupTier, starWeights, soupScope, radiantSell, activeAccount) {
        UiStateCache.ensureStatsConfig()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { AppTabBar(Screen.Stats) { nav.toTab(it) } },
    ) { padding ->
        val b = bundle
        val effectiveSessionId = b?.let { data ->
            statsSessionId?.takeIf { id -> data.sessions.any { it.sessionId == id } } ?: data.sessions.firstOrNull()?.sessionId
        }
        val scoped = if (b != null) {
            remember(b, statsRange, effectiveSessionId, statsDayKey) {
                scopeStatsBundle(stats, b, statsRange, effectiveSessionId, stats.todayKey(), statsDayKey)
            }
        } else null
        val scopeBar: @Composable () -> Unit = {
            if (b != null && scoped != null) {
                val filteredSpecies = scoped.bundle.species.filter { category == null || it.category == category }
                val filteredCount = filteredSpecies.sumOf { it.count }
                val filteredSessions = scoped.bundle.sessions.count { s ->
                    category == null || s.species.any { it.category == category }
                }
                StatsScopeBar(
                    selected = statsRange,
                    onSelect = { statsRange = it },
                    sessions = b.sessions,
                    selectedSessionId = effectiveSessionId,
                    onSelectSession = { statsSessionId = it },
                    selectedDayKey = statsDayKey,
                    onSelectDay = { statsDayKey = it },
                    availableDays = remember(b) { b.days.map { it.dayKey }.toSet() },
                    summary = "$filteredCount ${unitOf(category)} · ${filteredSpecies.size} 种 · $filteredSessions 场",
                )
            }
        }
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            val mode = when {
                b == null -> 0
                !detailed -> 1
                else -> 2
            }
            StatsRadiantShimmerHost(enabled = b != null && b.species.any { it.radiantCount > 0 }) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    val forward = targetState > initialState
                    (
                        fadeIn(tween(180)) +
                            slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { if (forward) it / 8 else -it / 8 }
                        ) togetherWith (
                        fadeOut(tween(120)) +
                            slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { if (forward) -it / 10 else it / 10 }
                        )
                },
                label = "statsMode",
                modifier = Modifier.fillMaxSize(),
            ) { targetMode ->
                if (targetMode == 0) {
                Column(Modifier.fillMaxSize().padding(horizontal = 15.dp)) {
                    Spacer(Modifier.height(8.dp))
                    StatsHeader(detailed) { detailed = it }
                    Spacer(Modifier.height(9.dp))
                    CategoryAndFloatRow(category, { category = it })
                    Spacer(Modifier.height(10.dp))
                    CardBox { Text("正在统计…", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                } else if (targetMode == 1 && b != null && scoped != null) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 15.dp),
                ) {
                    Spacer(Modifier.height(8.dp))
                    StatsHeader(false) { detailed = it }
                    Spacer(Modifier.height(9.dp))
                    CategoryAndFloatRow(category, { category = it })
                    Spacer(Modifier.height(9.dp))
                    scopeBar()
                    Spacer(Modifier.height(10.dp))
                    SimpleOverview(stats, scoped.bundle, category, simpleSort, statsRange, statsDayKey) { simpleSort = it }
                    Spacer(Modifier.height(12.dp))
                }
                } else if (b != null && scoped != null) {
                    DetailedStatsF2(
                        stats = stats,
                        bundle = scoped.bundle,
                        detailed = true,
                        onDetailedChange = { detailed = it },
                        category = category,
                        onCategory = { category = it },
                        soupTier = soupTier,
                        starWeights = starWeights,
                        soupScope = soupScope,
                        radiantSell = radiantSell,
                        onParamsChange = { tier, weights, scope, sell ->
                            soupTier = tier
                            starWeights = weights
                            soupScope = scope
                            radiantSell = sell
                            ServiceLocator.settings.soupTier = tier
                            ServiceLocator.settings.starWeights = weights
                            ServiceLocator.settings.soupScope = scope
                            ServiceLocator.settings.radiantSell = sell
                        },
                        range = statsRange,
                        scopedDay = scoped.day,
                        periodLabel = scoped.periodLabel,
                        onPickDay = { statsDayKey = it },
                        scopeBar = scopeBar,
                    )
                }
            }
            }
        }
    }
}

@Composable
internal fun StatsHeader(detailed: Boolean, onDetailedChange: (Boolean) -> Unit) {
    val tokens = LocalDiaryTokens.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("收获统计", fontSize = 23.sp, fontWeight = FontWeight.W800, fontFamily = tokens.titleFont)
                Spacer(Modifier.width(7.dp))
                ThemeMark()
            }
            Text("按本地时间 06:00 切日 · 自动与手动汇总", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SegRow(listOf("简化", "详细"), if (detailed) 1 else 0, Modifier.width(110.dp)) { onDetailedChange(it == 1) }
    }
}

@Composable
internal fun CategoryAndFloatRow(
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CategoryBar(selected, onSelect, Modifier.weight(1f))
    }
}

private fun filterCat(list: List<SpeciesStat>, cat: String?): List<SpeciesStat> =
    if (cat == null) list else list.filter { it.category == cat }

private fun unitOf(cat: String?): String = when (cat) {
    Category.FISH -> "条"
    Category.INSECT, Category.SHORE -> "只"
    else -> "个"
}

@Composable
private fun SimpleOverview(
    stats: StatsRepository,
    b: StatsRepository.StatsBundle,
    category: String?,
    sort: String,
    range: StatsRange,
    dayKey: String = "",
    onSort: (String) -> Unit,
) {
    val shown = remember(b.species, category) { filterCat(b.species, category) }
    val count = remember(shown) { shown.sumOf { it.count } }
    val radiantCount = remember(shown) { shown.sumOf { it.radiantCount } }
    val goldCount = remember(shown) { shown.filter { effectiveQualityOf(it) == Quality.GOLD }.sumOf { it.count } }
    val purpleCount = remember(shown) { shown.filter { effectiveQualityOf(it) == Quality.PURPLE }.sumOf { it.count } }
    val normalCount = remember(shown) {
        shown.filter {
            val q = effectiveQualityOf(it)
            q != Quality.GOLD && q != Quality.PURPLE
        }.sumOf { it.count }
    }
    val sessions = remember(b.sessions, category) {
        b.sessions.count { s ->
            category == null || s.species.any { it.category == category }
        }
    }
    val profit = remember(shown, b.totalDurationSecs, stats) {
        stats.calcProfit(shown, b.totalDurationSecs)
    }
    val duration = b.totalDurationSecs
    val rate = if (duration >= 30) count / (duration / 3600.0) else 0.0
    val unit = unitOf(category)
    val hm = duration / 3600
    val mm = (duration % 3600) / 60
    val durationText = if (hm > 0) "${hm}时${"%02d".format(mm)}分" else "${mm}分钟"
    val durationUnit = if (hm > 0) "时:分 · $sessions 场" else "分钟 · $sessions 场"
    val qualitySummary = "${shown.size} 种" +
        (if (radiantCount > 0) " · 焕彩 $radiantCount" else "") +
        " · 金 $goldCount 紫 $purpleCount 普通 $normalCount"
    val coin = LocalDiaryTokens.current.gold
    val dayLabel = statsDateLabel(dayKey.ifBlank { stats.todayKey() })
    val periodTitle = when (range) {
        StatsRange.ALL -> "全部收获"
        StatsRange.MONTH -> "本月收获"
        StatsRange.WEEK -> "近7日收获"
        StatsRange.TODAY -> "今日收获"
        StatsRange.DAY -> "${dayLabel}收获"
        StatsRange.SESSION -> "本场收获"
    }
    val listTitle = when (range) {
        StatsRange.ALL -> "全部主角"
        StatsRange.MONTH -> "本月主角"
        StatsRange.WEEK -> "近7日主角"
        StatsRange.TODAY -> "今日主角"
        StatsRange.DAY -> "${dayLabel}主角"
        StatsRange.SESSION -> "本场主角"
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiCard(
            periodTitle, "$count", unit,
            qualitySummary,
            Modifier.weight(1f), hero = true,
        )
        KpiCard(
            "游玩时长", durationText, "", durationUnit,
            Modifier.weight(1f),
        )
    }
    Spacer(Modifier.height(9.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiCard(
            "每小时收获", "%.1f".format(rate), "$unit/时", "活跃时段均值",
            Modifier.weight(1f),
        )
        KpiCard(
            "预计收益（估算）", "${profit.strategy.roundToInt()}", "碎钱",
            "直卖 ${profit.direct.roundToInt()} · 汤 +${profit.soupNetGain.roundToInt()}",
            Modifier.weight(1f), valueColor = coin, borderColor = coin,
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 3.dp, top = 13.dp, bottom = 7.dp)) {
        Text(listTitle, fontSize = 13.sp, fontWeight = FontWeight.W800, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        SimpleSortMenu(sort, onSort)
    }
    val sortedShown = remember(shown, sort) { shown.sortedWith(simpleComparator(sort)) }
    if (shown.isEmpty()) EmptyBox("当前筛选下还没有已确认的收获") else CardBox {
        sortedShown.forEach { SpeciesRow(it) }
    }
    Text(
        "切「详细」可查看日历联动、趋势、物种筛选、场次对比与累计统计。",
        fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 3.dp, top = 8.dp),
    )
}

@Composable
private fun CategoryBar(selected: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    StatsFilterRow(
        label = "类别",
        options = listOf(null to "全部", Category.FISH to "鱼类", Category.INSECT to "昆虫", Category.SHORE to "海岸"),
        selected = selected,
        onSelect = onSelect,
        modifier = modifier,
    )
}

// 类别 / 范围共用的对齐筛选行：固定标签列宽 + 一致胶囊高度与字重，窄屏可横向滚动
@Composable
private fun <T> StatsFilterRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDiaryTokens.current
    val chipShape = RoundedCornerShape(50)
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.muted,
            modifier = Modifier.width(32.dp).padding(start = 2.dp),
        )
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (value, text) ->
                val on = value == selected
                Box(
                    Modifier
                        .pressClickable(pressedScale = 0.94f) { onSelect(value) }
                        .clip(chipShape)
                        .background(if (on) tokens.primary else tokens.surface)
                        .border(1.dp, if (on) tokens.primary else tokens.line, chipShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (on) tokens.onPrimary else tokens.muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SegRow(labels: List<String>, selected: Int, modifier: Modifier, onPick: (Int) -> Unit) {
    val tokens = LocalDiaryTokens.current
    val outerShape = fieldShape()
    val innerShape = tileShape()
    Row(
        modifier
            .clip(outerShape)
            .background(tokens.surface2)
            .border(1.dp, tokens.line, outerShape)
            .padding(3.dp),
    ) {
        labels.forEachIndexed { i, l ->
            val on = i == selected
            val bg by animateColorAsState(
                targetValue = if (on) tokens.primary else Color.Transparent,
                animationSpec = tween(160),
                label = "segBg",
            )
            val fg by animateColorAsState(
                targetValue = if (on) tokens.onPrimary else tokens.muted,
                animationSpec = tween(160),
                label = "segFg",
            )
            Box(
                Modifier
                    .weight(1f)
                    .pressClickable(pressedScale = 0.95f) { onPick(i) }
                    .clip(innerShape)
                    .background(bg)
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    l, fontSize = 10.sp, fontWeight = FontWeight.W700,
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, fontSize = 13.sp, fontWeight = FontWeight.W800,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 3.dp, top = 13.dp, bottom = 7.dp),
    )
}

@Composable
private fun CardBox(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    DiaryCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) { content() }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    unit: String,
    sub: String,
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = MaterialTheme.colorScheme.primary,
) {
    val tokens = LocalDiaryTokens.current
    val shape = cardShape()
    val base = if (hero) {
        Modifier.background(
            Brush.linearGradient(listOf(tokens.heroStart, tokens.heroMid, tokens.heroEnd)),
        )
    } else {
        Modifier.background(tokens.surface)
            .border(1.dp, tokens.line.copy(alpha = 0.6f), shape)
    }
    Row(
        modifier
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
            .clip(shape)
            .then(base),
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(if (hero) Color.Transparent else borderColor))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 11.dp)) {
            Text(label, fontSize = 10.5.sp, color = if (hero) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 2.dp)) {
                Text(
                    value, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    fontFamily = tokens.numberFont,
                    color = if (hero) Color.White else valueColor, lineHeight = 29.sp,
                )
                if (unit.isNotEmpty()) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        unit, fontSize = 11.5.sp, fontWeight = FontWeight.W700,
                        color = if (hero) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
            Text(
                sub, fontSize = 9.5.sp,
                color = if (hero) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp), maxLines = 2,
            )
        }
    }
}

private fun effectiveQualityOf(s: SpeciesStat): String =
    if (s.quality != Quality.UNKNOWN) s.quality
    else ServiceLocator.catalog.all().firstOrNull { it.name == s.name }?.quality ?: Quality.UNKNOWN

private fun simpleQualityRank(s: SpeciesStat): Int =
    QualityOrder.rank(effectiveQualityOf(s), s.radiantCount > 0)

private val SimpleSortOptions = listOf(
    "rarity" to "按品质",
    "count" to "按数量",
    "coins" to "按收益",
    "recent" to "按最近",
)

private fun simpleComparator(sort: String): Comparator<SpeciesStat> = when (sort) {
    "count" -> compareByDescending<SpeciesStat> { it.count }.thenBy { it.name }
    "coins" -> compareByDescending<SpeciesStat> { it.totalCoins }.thenByDescending { it.count }
    "recent" -> compareByDescending<SpeciesStat> { it.lastCapturedAt ?: Long.MIN_VALUE }.thenByDescending { it.count }
    else -> compareBy<SpeciesStat>({ simpleQualityRank(it) }, { -it.count }, { it.name })
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPickerSheet(
    selectedDayKey: String,
    availableDays: Set<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { LocalDate.now() }
    val todayKey = remember(today) { today.toString() }
    val selectedDate = remember(selectedDayKey) {
        runCatching { LocalDate.parse(selectedDayKey) }.getOrNull() ?: today
    }
    val currentMonth = remember(today) { YearMonth.from(today) }
    var month by remember(selectedDayKey) { mutableStateOf(YearMonth.from(selectedDate)) }
    val offset = month.atDay(1).dayOfWeek.value - 1
    val cells: List<LocalDate?> = List(offset) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    val weekdays = listOf("一", "二", "三", "四", "五", "六", "日")
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tokens.lineStrong),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 2.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "选择日期",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = tokens.titleFont,
                        color = tokens.ink,
                    )
                    Text("按游戏日 06:00 切日 · 仅可选择今天及以前", fontSize = 10.5.sp, color = tokens.muted)
                }
                Box(
                    Modifier
                        .size(30.dp)
                        .pressClickable(pressedScale = 0.92f, onClick = onDismiss)
                        .clip(CircleShape)
                        .background(tokens.surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Close, null, Modifier.size(14.dp), tint = tokens.muted)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DayMonthArrow("‹", enabled = true) { month = month.minusMonths(1) }
                Text(
                    "${month.year}年${month.monthValue}月",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                DayMonthArrow("›", enabled = month < currentMonth) {
                    if (month < currentMonth) month = month.plusMonths(1)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                weekdays.forEach { label ->
                    Text(
                        label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        Box(Modifier.weight(1f).height(46.dp).padding(3.dp)) {
                            if (date != null) {
                                val dateKey = date.toString()
                                val isFuture = date.isAfter(today)
                                val isSelected = dateKey == selectedDayKey
                                val isToday = dateKey == todayKey
                                val hasData = dateKey in availableDays
                                val shape = RoundedCornerShape(13.dp)
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .clickable(enabled = !isFuture) { onSelect(dateKey) }
                                        .clip(shape)
                                        .background(
                                            when {
                                                isSelected -> tokens.primary
                                                isToday -> tokens.primarySoft
                                                hasData -> tokens.surface2.copy(alpha = 0.75f)
                                                else -> Color.Transparent
                                            },
                                        )
                                        .border(
                                            if (isToday && !isSelected) 1.dp else 0.dp,
                                            if (isToday) tokens.primary.copy(alpha = 0.55f) else Color.Transparent,
                                            shape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            date.dayOfMonth.toString(),
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected || isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = when {
                                                isFuture -> tokens.muted.copy(alpha = 0.35f)
                                                isSelected -> tokens.onPrimary
                                                isToday -> tokens.primary
                                                else -> tokens.ink
                                            },
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Box(
                                            Modifier
                                                .size(3.5.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isFuture || !hasData -> Color.Transparent
                                                        isSelected -> tokens.onPrimary
                                                        else -> tokens.primary
                                                    },
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    repeat((7 - week.size).coerceAtLeast(0)) {
                        Spacer(Modifier.weight(1f).height(46.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "已选 ${statsDateLabel(selectedDayKey)} · 有记录日期带圆点",
                    fontSize = 10.sp,
                    color = tokens.muted,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .pressClickable(pressedScale = 0.94f) { onSelect(todayKey) }
                        .clip(pillShape())
                        .background(tokens.primarySoft)
                        .border(1.dp, tokens.primary.copy(alpha = 0.25f), pillShape())
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text("回到今天", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
                }
            }
        }
    }
}

@Composable
private fun DayMonthArrow(label: String, enabled: Boolean, onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .size(32.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .clip(RoundedCornerShape(11.dp))
            .background(tokens.surface2)
            .border(1.dp, tokens.line.copy(alpha = if (enabled) 0.85f else 0.35f), RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = if (enabled) tokens.ink else tokens.muted.copy(alpha = 0.35f),
            lineHeight = 18.sp,
        )
    }
}

private data class SessionDayGroup(
    val dayKey: String,
    val label: String,
    val sessions: List<SessionStat>,
)

private fun sessionDayLabel(dayKey: String): String {
    val date = runCatching { LocalDate.parse(dayKey) }.getOrNull() ?: return statsDateLabel(dayKey)
    val week = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[date.dayOfWeek.value - 1]
    val year = if (date.year == LocalDate.now().year) "" else "${date.year}年"
    return "${year}${date.monthValue}月${date.dayOfMonth}日 $week"
}

private fun groupSessionsByDay(sessions: List<SessionStat>, stats: StatsRepository): List<SessionDayGroup> {
    val grouped = LinkedHashMap<String, MutableList<SessionStat>>()
    for (session in sessions) {
        val day = stats.gameDay(session.startedAt)
        grouped.getOrPut(day) { mutableListOf() }.add(session)
    }
    return grouped.map { (day, list) -> SessionDayGroup(day, sessionDayLabel(day), list) }
}

private fun sessionTimeRange(session: SessionStat): String {
    val fmt = SimpleDateFormat("HH:mm", Locale.CHINA)
    val start = fmt.format(Date(session.startedAt))
    val end = session.endedAt?.let { fmt.format(Date(it)) }
    return if (end == null) "$start–进行中" else "$start–$end"
}

private fun sessionDurationText(seconds: Long): String {
    val mins = (seconds / 60).coerceAtLeast(0)
    return if (mins >= 60) "${mins / 60}时${(mins % 60).toString().padStart(2, '0')}分" else "${mins}分钟"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionPickerSheet(
    sessions: List<SessionStat>,
    selectedSessionId: Long?,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val stats = ServiceLocator.stats
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val groups = remember(sessions) { groupSessionsByDay(sessions, stats) }
    val listState = rememberLazyListState()
    val selectedIndex = remember(groups, selectedSessionId) {
        var idx = 0
        var found = -1
        outer@ for (group in groups) {
            idx++
            for (session in group.sessions) {
                if (session.sessionId == selectedSessionId) {
                    found = idx
                    break@outer
                }
                idx++
            }
        }
        found
    }
    LaunchedEffect(Unit) {
        // 滚动到当前场次所在游戏日的分组标题，避免默认选中第一条时把日期标题顶出可视区
        if (selectedIndex > 0) listState.scrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tokens.lineStrong),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 2.dp, bottom = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "选择场次",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = tokens.titleFont,
                        color = tokens.ink,
                    )
                    Text("共 ${sessions.size} 场 · 按游戏日分组", fontSize = 9.5.sp, color = tokens.muted)
                }
                Box(
                    Modifier
                        .size(30.dp)
                        .pressClickable(pressedScale = 0.92f, onClick = onDismiss)
                        .clip(CircleShape)
                        .background(tokens.surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Close, null, Modifier.size(14.dp), tint = tokens.muted)
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                groups.forEach { group ->
                    item(key = "day_${group.dayKey}") {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                group.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.muted,
                                modifier = Modifier.weight(1f),
                            )
                            Text("${group.sessions.size} 场", fontSize = 9.sp, color = tokens.muted)
                        }
                    }
                    items(group.sessions, key = { "session_${it.sessionId}" }) { session ->
                        SessionPickerRow(
                            session = session,
                            selected = session.sessionId == selectedSessionId,
                            onClick = { onSelect(session.sessionId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionPickerRow(
    session: SessionStat,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(pressedScale = 0.985f, onClick = onClick)
            .clip(shape)
            .background(if (selected) tokens.primarySoft.copy(alpha = 0.46f) else tokens.surface2.copy(alpha = 0.42f))
            .border(1.dp, if (selected) tokens.primary.copy(alpha = 0.38f) else tokens.line.copy(alpha = 0.8f), shape)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) tokens.primary else tokens.surface)
                .border(1.dp, if (selected) tokens.primary else tokens.line, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Flag,
                null,
                Modifier.size(15.dp),
                tint = if (selected) tokens.onPrimary else tokens.muted,
            )
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sessionTimeRange(session),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (selected) tokens.primary else tokens.ink,
                )
                if (session.endedAt == null) {
                    Spacer(Modifier.width(5.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(tokens.butterSoft)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text("进行中", fontSize = 7.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.gold)
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "${session.count} 个 · ${sessionDurationText(session.durationSecs)} · ${session.species.size} 种",
                fontSize = 8.5.sp,
                color = tokens.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (selected) {
            Box(
                Modifier.size(20.dp).clip(CircleShape).background(tokens.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
            }
        } else {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .border(1.dp, tokens.lineStrong, CircleShape),
            )
        }
    }
}

@Composable
private fun SimpleSortMenu(sort: String, onSort: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = SimpleSortOptions.firstOrNull { it.first == sort }?.second ?: "按品质"
    Box {
        Row(
            Modifier
                .pressClickable(pressedScale = 0.95f) { open = true }
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(3.dp))
            Text("⌄", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SimpleSortOptions.forEach { (value, text) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text,
                            fontSize = 10.sp,
                            fontWeight = if (value == sort) FontWeight.ExtraBold else FontWeight.Normal,
                            color = if (value == sort) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    onClick = { onSort(value); open = false },
                )
            }
        }
    }
}

@Composable
private fun SpeciesRow(s: SpeciesStat) {
    val tokens = LocalDiaryTokens.current
    val coin = tokens.gold
    val effectiveQuality = effectiveQualityOf(s)
    val radiant = s.radiantCount > 0
    val qColor = when (effectiveQuality) {
        Quality.GOLD -> Color(0xFFE8A317)
        Quality.PURPLE -> Color(0xFF8B6FE8)
        else -> Color(0xFF8E9BAA)
    }
    val qLabel = QualityOrder.label(effectiveQuality, radiant = false)
    val qStyle = remember(effectiveQuality, tokens) { qualityCardStyle(effectiveQuality, tokens) }
    val iconShape = RoundedCornerShape(10.dp)
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(34.dp)
                .clip(iconShape)
                .background(qStyle.bg)
                .border(1.dp, qStyle.border, iconShape),
            contentAlignment = Alignment.Center,
        ) { CatalogIcon(s.iconPath, 28.dp, bare = true) }
        Spacer(Modifier.size(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.name, fontSize = 12.sp, fontWeight = FontWeight.W700)
                Spacer(Modifier.width(5.dp))
                if (radiant) {
                    StatsRadiantMark()
                } else {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(qColor.copy(alpha = 0.16f))
                            .border(1.dp, qColor.copy(alpha = 0.65f), RoundedCornerShape(50))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(qColor))
                        Spacer(Modifier.width(3.dp))
                        Text(qLabel, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            if (!s.catalogLinked) {
                Text("未关联图鉴 · 不计入收益估算", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (s.p1 > 0) {
                Text("1★${s.p1} / 2★${s.p2} / 3★${s.p3} 碎钱", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (s.radiantCount > 0) {
                Text("其中焕彩 ${s.radiantCount} 条", fontSize = 9.sp, color = coin)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("×${s.count} ${unitOf(s.category)}", fontSize = 12.sp, fontWeight = FontWeight.W800)
            if (s.p1 > 0) Text("≈ ${s.totalCoins.roundToInt()} 碎钱", fontSize = 9.sp, color = coin)
        }
    }
}

@Composable
private fun EmptyBox(text: String) {
    CardBox { Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
internal fun StatsScopeBar(
    selected: StatsRange,
    onSelect: (StatsRange) -> Unit,
    sessions: List<SessionStat>,
    selectedSessionId: Long?,
    onSelectSession: (Long) -> Unit,
    selectedDayKey: String = "",
    onSelectDay: (String) -> Unit = {},
    availableDays: Set<String> = emptySet(),
    summary: String,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDiaryTokens.current
    Column(modifier) {
        StatsFilterRow(
            label = "范围",
            options = StatsRange.entries.map { it to it.label },
            selected = selected,
            onSelect = onSelect,
        )
        if (selected == StatsRange.SESSION) {
            Spacer(Modifier.height(7.dp))
            val current = sessions.firstOrNull { it.sessionId == selectedSessionId } ?: sessions.firstOrNull()
            if (current == null) {
                Text("暂无可用场次", fontSize = 9.5.sp, color = tokens.muted, modifier = Modifier.padding(horizontal = 2.dp))
            } else {
                var showPicker by remember { mutableStateOf(false) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressClickable(pressedScale = 0.97f) { showPicker = true }
                        .clip(tileShape())
                        .background(tokens.surface2)
                        .border(1.dp, tokens.line, tileShape())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("当前场次", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${sessionDisplayLabel(ServiceLocator.stats, current)} · ${current.count} 个",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("切换 ⌄", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
                }
                if (showPicker) {
                    SessionPickerSheet(
                        sessions = sessions,
                        selectedSessionId = current.sessionId,
                        onSelect = { id ->
                            onSelectSession(id)
                            showPicker = false
                        },
                        onDismiss = { showPicker = false },
                    )
                }
            }
        }
        if (selected == StatsRange.DAY) {
            Spacer(Modifier.height(7.dp))
            val key = selectedDayKey.ifBlank { ServiceLocator.stats.todayKey() }
            var showDayPicker by remember { mutableStateOf(false) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressClickable(pressedScale = 0.97f) { showDayPicker = true }
                    .clip(tileShape())
                    .background(tokens.surface2)
                    .border(1.dp, tokens.line, tileShape())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("当前日期", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                Spacer(Modifier.width(6.dp))
                Text(
                    "${statsDateLabel(key)} · 单日",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text("选择日期 ⌄", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
            }
            if (showDayPicker) {
                DayPickerSheet(
                    selectedDayKey = key,
                    availableDays = availableDays,
                    onSelect = { selected ->
                        onSelectDay(selected)
                        showDayPicker = false
                    },
                    onDismiss = { showDayPicker = false },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            summary,
            fontSize = 9.sp,
            color = tokens.muted,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}
