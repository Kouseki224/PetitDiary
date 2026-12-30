package io.github.kouseki224.petitdiary.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
import io.github.kouseki224.petitdiary.ui.components.AppTabBar
import io.github.kouseki224.petitdiary.ui.components.CatalogIcon
import io.github.kouseki224.petitdiary.ui.components.DiaryCard
import io.github.kouseki224.petitdiary.ui.components.ThemeMark
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.fieldShape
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
    var statsSessionId by remember { mutableStateOf<Long?>(null) }
    var simpleSort by remember { mutableStateOf("rarity") }
    var soupTier by remember { mutableStateOf(ServiceLocator.settings.soupTier) }
    var starWeights by remember { mutableStateOf(ServiceLocator.settings.starWeights) }
    var soupScope by remember { mutableStateOf(ServiceLocator.settings.soupScope) }
    var radiantSell by remember { mutableStateOf(ServiceLocator.settings.radiantSell) }
    val activeAccount by ServiceLocator.accounts.activeAccountFlow.collectAsStateWithLifecycle()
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
            remember(b, statsRange, effectiveSessionId) {
                scopeStatsBundle(stats, b, statsRange, effectiveSessionId, stats.todayKey())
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
            StatsRadiantShimmerHost {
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
                    SimpleOverview(stats, scoped.bundle, category, simpleSort, statsRange) { simpleSort = it }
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
    onSort: (String) -> Unit,
) {
    val shown = filterCat(b.species, category)
    val count = shown.sumOf { it.count }
    val radiantCount = shown.sumOf { it.radiantCount }
    val goldCount = shown.filter { effectiveQualityOf(it) == Quality.GOLD }.sumOf { it.count }
    val purpleCount = shown.filter { effectiveQualityOf(it) == Quality.PURPLE }.sumOf { it.count }
    val normalCount = shown.filter {
        val q = effectiveQualityOf(it)
        q != Quality.GOLD && q != Quality.PURPLE
    }.sumOf { it.count }
    val sessions = b.sessions.count { s ->
        category == null || s.species.any { it.category == category }
    }
    val profit = stats.calcProfit(shown, b.totalDurationSecs)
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
    val periodTitle = when (range) {
        StatsRange.ALL -> "全部收获"
        StatsRange.MONTH -> "本月收获"
        StatsRange.WEEK -> "近7日收获"
        StatsRange.TODAY -> "今日收获"
        StatsRange.SESSION -> "本场收获"
    }
    val listTitle = when (range) {
        StatsRange.ALL -> "全部主角"
        StatsRange.MONTH -> "本月主角"
        StatsRange.WEEK -> "近7日主角"
        StatsRange.TODAY -> "今日主角"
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
    if (shown.isEmpty()) EmptyBox("当前筛选下还没有已确认的收获") else CardBox {
        shown.sortedWith(simpleComparator(sort)).forEach { SpeciesRow(it) }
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
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) { CatalogIcon(s.iconPath, 27.dp) }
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
                var open by remember { mutableStateOf(false) }
                Box {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pressClickable(pressedScale = 0.97f) { open = true }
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
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        sessions.take(40).forEach { session ->
                            val on = session.sessionId == current.sessionId
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            sessionDisplayLabel(ServiceLocator.stats, session),
                                            fontSize = 10.5.sp,
                                            fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = if (on) tokens.primary else tokens.ink,
                                        )
                                        Text(
                                            "${session.count} 个 · ${(session.durationSecs / 60).coerceAtLeast(0)} 分钟 · ${session.species.size} 种",
                                            fontSize = 8.5.sp,
                                            color = tokens.muted,
                                        )
                                    }
                                },
                                onClick = {
                                    onSelectSession(session.sessionId)
                                    open = false
                                },
                            )
                        }
                    }
                }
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
