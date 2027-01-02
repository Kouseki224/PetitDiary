package io.github.kouseki224.petitdiary.ui

import io.github.kouseki224.petitdiary.ui.components.pressClickable

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import io.github.kouseki224.petitdiary.AppNav
import io.github.kouseki224.petitdiary.Screen
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.HistoryCategoryProfit
import io.github.kouseki224.petitdiary.data.HistoryDateRange
import io.github.kouseki224.petitdiary.data.HistoryMonthProfit
import io.github.kouseki224.petitdiary.data.HistoryProfit
import io.github.kouseki224.petitdiary.data.HistoryProfitSlice
import io.github.kouseki224.petitdiary.data.HistoryProfitSummary
import io.github.kouseki224.petitdiary.data.HistoryRangeMode
import io.github.kouseki224.petitdiary.data.SessionCategoryCount
import io.github.kouseki224.petitdiary.data.SessionEntity
import io.github.kouseki224.petitdiary.data.SessionGameDay
import io.github.kouseki224.petitdiary.data.StatsRepository
import io.github.kouseki224.petitdiary.data.UiStateCache
import io.github.kouseki224.petitdiary.LocalTabVisible
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.AppTabBar
import io.github.kouseki224.petitdiary.ui.components.rememberGameDayKey
import io.github.kouseki224.petitdiary.ui.components.rememberVisibleFlow
import io.github.kouseki224.petitdiary.ui.components.DiaryCard
import io.github.kouseki224.petitdiary.ui.components.EmptyHint
import io.github.kouseki224.petitdiary.ui.components.HeaderBar
import io.github.kouseki224.petitdiary.ui.components.SquareIconButton
import io.github.kouseki224.petitdiary.ui.components.ThemeMark
import io.github.kouseki224.petitdiary.ui.components.RadiantRecordBadge
import io.github.kouseki224.petitdiary.ui.components.ThemeMotif
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.LocalThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.LocalUiStyle
import io.github.kouseki224.petitdiary.ui.theme.ThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.heroShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.TimeUtil
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val FILTER_CHIPS = listOf(null to "全部", Category.FISH to "钓鱼", Category.INSECT to "捕虫", Category.SHORE to "赶海")
private val CN_MONTHS = listOf("一月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "十一月", "十二月")

private data class HistoryEntry(
    val session: SessionEntity,
    val dayKey: String,
    val counts: List<SessionCategoryCount>,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(nav: AppNav) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val harvest = ServiceLocator.harvest
    val stats = remember { ServiceLocator.stats }
    val settings = ServiceLocator.settings
    val tabVisible = LocalTabVisible.current
    val todayKey = rememberGameDayKey()
    val sessions by rememberVisibleFlow(UiStateCache.historySessions, tabVisible, emptyList())
    val catCounts by rememberVisibleFlow(UiStateCache.sessionCategoryCounts, tabVisible, emptyList())
    val profitSlices by rememberVisibleFlow(UiStateCache.historyProfitSlices, tabVisible, emptyList())
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var rangeName by rememberSaveable { mutableStateOf(HistoryRangeMode.ALL.name) }
    var customStart by rememberSaveable { mutableStateOf<String?>(null) }
    var customEnd by rememberSaveable { mutableStateOf<String?>(null) }
    var showRangeSheet by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val json = harvest.exportJson(ServiceLocator.catalog.catalogVersion)
                        val stream = context.contentResolver.openOutputStream(uri) ?: error("无法打开导出文件")
                        stream.use { it.write(json.toByteArray()) }
                    }
                }.onSuccess { android.widget.Toast.makeText(context, "记录已导出", android.widget.Toast.LENGTH_SHORT).show() }
                    .onFailure { android.widget.Toast.makeText(context, "导出失败：${it.message}", android.widget.Toast.LENGTH_LONG).show() }
            }
        }
    }

    val entries = remember(sessions, catCounts) {
        val sessionIds = sessions.map { it.id }.toSet()
        val countsBySession = catCounts
            .filter { it.sessionId != null && it.sessionId in sessionIds }
            .groupBy { it.sessionId!! }
        sessions.flatMap { session ->
            val byDay = countsBySession[session.id].orEmpty().groupBy {
                it.dayKey.ifBlank { TimeUtil.gameDayKey(session.startedAt) }
            }
            if (byDay.isEmpty()) {
                listOf(HistoryEntry(session, TimeUtil.gameDayKey(session.startedAt), emptyList()))
            } else {
                byDay.map { (day, counts) -> HistoryEntry(session, day, counts) }
            }
        }.sortedWith(
            compareByDescending<HistoryEntry> { it.dayKey }
                .thenByDescending { it.session.startedAt }
                .thenByDescending { it.session.id }
        )
    }

    val rangeMode = remember(rangeName) {
        HistoryRangeMode.entries.firstOrNull { it.name == rangeName } ?: HistoryRangeMode.ALL
    }
    val dateRange = remember(rangeMode, customStart, customEnd, todayKey) {
        HistoryDateRange(rangeMode, customStart, customEnd).normalized(todayKey)
    }
    val activeRangeMode = dateRange.mode
    val scopedEntries = remember(entries, dateRange, todayKey) {
        entries.filter { dateRange.contains(it.dayKey, todayKey) }
    }
    val scopedCount = remember(scopedEntries) { scopedEntries.sumOf { e -> e.counts.sumOf { it.n } } }
    val filterCounts = remember(scopedEntries) {
        scopedEntries.flatMap { it.counts }.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.n } }
    }
    val allFilterCount = remember(filterCounts) { filterCounts.values.sum() }
    val activeSessionIds = remember(sessions) {
        sessions.filter { it.status == "active" }.map { it.id }.toSet()
    }
    val visible = remember(scopedEntries, filter) {
        scopedEntries.filter { e ->
            filter == null || e.counts.any { it.category == filter && it.n > 0 }
        }
    }
    // 月份分组标题在列表外预计算，避免 LazyColumn 复用/乱序组合时重复或丢失
    val visibleWithHeader = remember(visible) {
        var prev = ""
        visible.map { e ->
            val key = e.dayKey.take(7)
            e to (key != prev).also { if (key != prev) prev = key }
        }
    }

    val profitParamKey = "${settings.soupTier}|${settings.starWeights}|${settings.soupScope}|${settings.radiantSell}"
    val slicesByKey = remember(profitSlices) { profitSlices.associateBy { it.sessionId to it.dayKey } }
    val summary = remember(profitSlices, dateRange, todayKey, profitParamKey) {
        HistoryProfit.summarize(profitSlices, dateRange, todayKey) { species -> stats.calcProfit(species, 0L) }
    }
    val visibleSlices = remember(visible, slicesByKey) {
        visible.mapNotNull { slicesByKey[it.session.id to it.dayKey] }
    }
    val monthProfits = remember(visibleSlices, filter, profitParamKey) {
        HistoryProfit.monthTotals(visibleSlices, filter) { species -> stats.calcProfit(species, 0L) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { AppTabBar(Screen.History) { nav.toTab(it) } },
    ) { padding ->
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header") {
                Column {
                    HeaderBar(
                        title = "历史记录",
                        subtitle = "共 ${scopedEntries.size} 次游玩 · $scopedCount 条收获",
                        trailing = {
                            SquareIconButton(AppIcons.Download) {
                                exportLauncher.launch(TimeUtil.exportJsonFileName())
                            }
                        },
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "按本地时间 06:00 切日 · 跨日场次自动拆分",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "hero") {
                HistoryHero(
                    sessionCount = scopedEntries.size,
                    confirmedCount = scopedCount,
                    allTime = activeRangeMode == HistoryRangeMode.ALL,
                )
            }
            if (entries.isNotEmpty()) {
                item(key = "profit_overview") {
                    ProfitOverviewCard(
                        summary = summary,
                        rangeMode = activeRangeMode,
                        dateRange = dateRange,
                        todayKey = todayKey,
                        filter = filter,
                        onFilterToggle = { filter = it },
                        onRangeSelect = { rangeName = it.name },
                        onCustomClick = { showRangeSheet = true },
                        onOpenStats = { nav.toTab(Screen.Stats) },
                    )
                }
            }
            item(key = "filters") {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FILTER_CHIPS.forEach { (key, label) ->
                        val n = if (key == null) allFilterCount else filterCounts[key] ?: 0
                        FilterPill(label = if (key == null) label else "$label $n", selected = filter == key) { filter = key }
                    }
                }
            }
            if (selectedIds.isNotEmpty()) {
                stickyHeader(key = "selection_bar") {
                    SelectionBar(
                        count = selectedIds.size,
                        onSelectAll = {
                            selectedIds = visible.map { it.session.id }.distinct()
                                .filterNot { it in activeSessionIds }.toSet()
                        },
                        onClear = { selectedIds = emptySet() },
                        onDelete = { showDeleteConfirm = true },
                    )
                }
            }
            if (visible.isEmpty()) {
                item(key = "empty") {
                    val text = when {
                        sessions.isEmpty() -> "还没有游玩会话\n回首页点「开始记录」试试"
                        scopedEntries.isEmpty() -> "所选时间范围内还没有会话\n可以切换时间段或自定义范围"
                        else -> "这个分类下还没有会话"
                    }
                    EmptyHint(text, Modifier.fillMaxWidth().padding(vertical = 64.dp))
                }
            } else {
                items(
                    count = visibleWithHeader.size,
                    key = { index ->
                        val entry = visibleWithHeader[index].first
                        "${entry.session.id}:${entry.dayKey}"
                    },
                ) { index ->
                    val (entry, showMonth) = visibleWithHeader[index]
                    val session = entry.session
                    Column {
                        if (showMonth) {
                            MonthHeader(
                                dayKey = entry.dayKey,
                                profit = monthProfits[entry.dayKey.take(7)],
                            )
                        }
                        SessionCard(
                            stats = stats,
                            session = session,
                            dayKey = entry.dayKey,
                            allCounts = entry.counts,
                            filter = filter,
                            profitSlice = slicesByKey[session.id to entry.dayKey],
                            profitParamKey = profitParamKey,
                            selected = session.id in selectedIds,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    selectedIds = if (session.id in selectedIds) selectedIds - session.id else selectedIds + session.id
                                } else {
                                    nav.go(Screen.SessionDetail(session.id, entry.dayKey))
                                }
                            },
                            onLongClick = {
                                if (session.status == "active") {
                                    android.widget.Toast.makeText(context, "进行中的记录请先停止记录后再删除", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    selectedIds = if (session.id in selectedIds) selectedIds - session.id else selectedIds + session.id
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showRangeSheet) {
        HistoryRangeSheet(
            initialStart = customStart,
            initialEnd = customEnd,
            todayKey = todayKey,
            onApply = { start, end ->
                customStart = start
                customEnd = end
                rangeName = HistoryRangeMode.CUSTOM.name
                showRangeSheet = false
            },
            onDismiss = { showRangeSheet = false },
        )
    }

    if (showDeleteConfirm) {
        DeleteSessionsDialog(
            count = selectedIds.size,
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                val ids = selectedIds.toList()
                showDeleteConfirm = false
                selectedIds = emptySet()
                scope.launch {
                    val n = harvest.deleteSessions(ids)
                    android.widget.Toast.makeText(context, "已删除 $n 场记录", android.widget.Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
}

@Composable
private fun HistoryHero(
    sessionCount: Int,
    confirmedCount: Int,
    allTime: Boolean,
) {
    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val accent = LocalThemeAccent.current
    val heroCl = heroShape()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(heroCl)
            .background(Brush.linearGradient(listOf(tokens.heroStart, tokens.heroMid, tokens.heroEnd))),
    ) {
        Box(Modifier.fillMaxWidth()) {
            ThemeMotif(Modifier.matchParentSize(), style = style, accent = accent)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("游玩场次", color = Color.White.copy(alpha = 0.82f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            sessionCount.toString(),
                            color = Color.White,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = tokens.numberFont,
                            lineHeight = 36.sp,
                        )
                        Text(" 场", color = Color.White.copy(alpha = 0.82f), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        if (allTime) "累计确认收获" else "所选范围收获",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        confirmedCount.toString(),
                        color = tokens.heroHi,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = tokens.numberFont,
                        lineHeight = 28.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfitOverviewCard(
    summary: HistoryProfitSummary,
    rangeMode: HistoryRangeMode,
    dateRange: HistoryDateRange,
    todayKey: String,
    filter: String?,
    onFilterToggle: (String?) -> Unit,
    onRangeSelect: (HistoryRangeMode) -> Unit,
    onCustomClick: () -> Unit,
    onOpenStats: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val customStart = dateRange.customStart
    val customEnd = dateRange.customEnd
    DiaryCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "收益速览",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = tokens.titleFont,
                        color = ink,
                    )
                    Text(
                        "按当前收益参数估算 · 单位：碎钱",
                        fontSize = 9.sp,
                        color = muted,
                    )
                }
                Row(
                    Modifier
                        .pressClickable(pressedScale = 0.96f, onClick = onOpenStats)
                        .clip(RoundedCornerShape(50))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("详细统计", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Icon(AppIcons.Chev, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(8.dp))
            HistoryRangeBar(
                selected = rangeMode,
                onSelect = onRangeSelect,
                onCustomClick = onCustomClick,
            )
            if (rangeMode == HistoryRangeMode.CUSTOM && customStart != null && customEnd != null) {
                val days = remember(customStart, customEnd) {
                    runCatching {
                        ChronoUnit.DAYS.between(LocalDate.parse(customStart), LocalDate.parse(customEnd)).toInt() + 1
                    }.getOrNull()
                }
                Spacer(Modifier.height(5.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "已选 ${shortGameDate(customStart)} – ${shortGameDate(customEnd)}" +
                            if (days != null) " · 共 $days 天" else "",
                        fontSize = 8.8.sp,
                        color = muted,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "修改",
                        fontSize = 8.8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onCustomClick).padding(2.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("估算总收益", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = muted)
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            summary.total.roundToInt().toString(),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = tokens.numberFont,
                            color = tokens.gold,
                            lineHeight = 32.sp,
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "碎钱",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = muted,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 3.dp)) {
                    Text(
                        periodTitle(dateRange, todayKey),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text("${summary.totalCount} 件收获", fontSize = 9.sp, color = muted)
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(tokens.line.copy(alpha = 0.55f)),
            )
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                summary.categories.forEach { category ->
                    CategoryProfitTile(
                        profit = category,
                        totalProfit = summary.total,
                        leaderTotal = summary.topTotalCategory == category.category,
                        leaderAverage = summary.topAverageCategory == category.category,
                        selected = filter == category.category,
                        onClick = { onFilterToggle(if (filter == category.category) null else category.category) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                when {
                    summary.totalCount == 0 -> "所选时间范围内暂无已确认收获"
                    summary.unpricedCount > 0 -> "另有 ${summary.unpricedCount} 件暂无价目，未计入估算 · 与统计页同口径"
                    else -> "与统计页同口径 · 点击分类可筛选下方场次"
                },
                fontSize = 8.5.sp,
                lineHeight = 12.5.sp,
                color = muted,
            )
        }
    }
}

@Composable
private fun HistoryRangeBar(
    selected: HistoryRangeMode,
    onSelect: (HistoryRangeMode) -> Unit,
    onCustomClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val options = listOf(
        HistoryRangeMode.ALL to "全部",
        HistoryRangeMode.MONTH to "本月",
        HistoryRangeMode.WEEK to "近7日",
        HistoryRangeMode.CUSTOM to "自定义",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(tokens.surface2)
            .border(1.dp, tokens.line, RoundedCornerShape(50))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (mode, label) ->
            val on = selected == mode
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) tokens.primary else Color.Transparent)
                    .pressClickable(pressedScale = 0.96f) {
                        if (mode == HistoryRangeMode.CUSTOM) onCustomClick() else onSelect(mode)
                    }
                    .semantics {
                        this.selected = on
                        role = Role.Button
                    }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (on) tokens.onPrimary else tokens.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CategoryProfitTile(
    profit: HistoryCategoryProfit,
    totalProfit: Double,
    leaderTotal: Boolean,
    leaderAverage: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDiaryTokens.current
    val tint = categoryColor(profit.category)
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val shape = tileShape()
    val share = if (totalProfit > 0.0) (profit.profit / totalProfit * 100.0).roundToInt().coerceIn(0, 100) else 0
    val badge = when {
        leaderTotal && leaderAverage -> "总收益 · 均价最高"
        leaderTotal -> "总收益最高"
        leaderAverage -> "单件均价最高"
        else -> null
    }
    Column(
        modifier
            .clip(shape)
            .background(lerp(MaterialTheme.colorScheme.surface, tint, if (selected) 0.20f else 0.11f))
            .border(
                if (selected) 1.5.dp else 1.dp,
                if (selected) tokens.primary else tint.copy(alpha = 0.26f),
                shape,
            )
            .pressClickable(pressedScale = 0.97f, onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                role = Role.Button
            }
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(tint))
            Spacer(Modifier.width(4.dp))
            Text(
                Category.activityLabel(profit.category),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ink,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                profit.profit.roundToInt().toString(),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = tokens.numberFont,
                color = tokens.gold,
                lineHeight = 19.sp,
                maxLines = 1,
            )
            Spacer(Modifier.width(2.dp))
            Text(
                "碎钱",
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = muted,
                modifier = Modifier.padding(bottom = 2.dp),
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            "占 $share% · 均价 ${profit.average.roundToInt()}",
            fontSize = 8.3.sp,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Box(Modifier.height(15.dp), contentAlignment = Alignment.CenterStart) {
            if (badge != null) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(tokens.primary.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 1.5.dp),
                ) {
                    Text(badge, fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun categoryColor(category: String): Color {
    val tokens = LocalDiaryTokens.current
    return when (category) {
        Category.FISH -> tokens.primary
        Category.INSECT -> tokens.gold
        Category.SHORE -> tokens.sky
        else -> tokens.primary
    }
}

private fun periodTitle(range: HistoryDateRange, todayKey: String): String = when (range.mode) {
    HistoryRangeMode.ALL -> "全部时间"
    HistoryRangeMode.MONTH -> {
        val year = todayKey.substring(0, 4)
        val month = todayKey.substring(5, 7).toIntOrNull() ?: 0
        "${year}年${month}月"
    }
    HistoryRangeMode.WEEK -> "近 7 日"
    HistoryRangeMode.CUSTOM -> "自定义范围"
}

private fun shortGameDate(dayKey: String): String {
    val month = dayKey.substringAfter('-', "").substringBefore('-').toIntOrNull()
    val day = dayKey.substringAfterLast('-').toIntOrNull()
    return if (month != null && day != null) "${month}月${day}日" else dayKey
}

@Composable
private fun SelectionBar(
    count: Int,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 2.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(tileShape())
                .background(primary.copy(alpha = 0.10f))
                .border(1.dp, primary.copy(alpha = 0.18f), tileShape())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("已选 $count 场", fontSize = 12.sp, fontWeight = FontWeight.W700, color = primary)
            Spacer(Modifier.weight(1f))
            Text(
                "全选",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.W700,
                color = primary,
                modifier = Modifier.clickable(onClick = onSelectAll).padding(4.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "取消",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClick = onClear).padding(4.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "删除所选",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.W800,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.clickable(onClick = onDelete).padding(4.dp),
            )
        }
    }
}

@Composable
private fun MonthHeader(dayKey: String, profit: HistoryMonthProfit?) {
    val tokens = LocalDiaryTokens.current
    val estimateText = when {
        profit == null -> null
        profit.pricedCount > 0 || profit.profit > 0.0 -> "· 估算 ≈ ${profit.profit.roundToInt()} 碎钱"
        profit.unpricedCount > 0 -> "· 暂无可估价"
        else -> null
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            monthLabel(dayKey),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.W800,
            fontFamily = tokens.titleFont,
        )
        if (estimateText != null) {
            Spacer(Modifier.width(6.dp))
            val hasEstimate = profit != null && (profit.pricedCount > 0 || profit.profit > 0.0)
            Text(
                estimateText,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (hasEstimate) tokens.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DeleteSessionsDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除 $count 场记录？", fontWeight = FontWeight.W800) },
        text = { Text("将同时删除这些场次下的收获记录，删除后不可恢复。", fontSize = 13.sp) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("确认删除", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun monthLabel(dayKey: String): String {
    val month = dayKey.substringAfter('-').substringBefore('-').toIntOrNull() ?: return dayKey
    return CN_MONTHS.getOrElse(month - 1) { "${month}月" }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .pressClickable(pressedScale = 0.94f, onClick = onClick)
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) tokens.primary
                else MaterialTheme.colorScheme.surface,
            )
            .border(1.dp, if (selected) tokens.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.W700,
            color = if (selected) tokens.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SessionCard(
    stats: StatsRepository,
    session: SessionEntity,
    dayKey: String,
    allCounts: List<SessionCategoryCount>,
    filter: String?,
    profitSlice: HistoryProfitSlice?,
    profitParamKey: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shown = if (filter == null) allCounts else allCounts.filter { it.category == filter }
    val total = shown.sumOf { it.n }
    val radiant = shown.sumOf { it.radiant }
    val end = session.endedAt ?: System.currentTimeMillis()
    val slice = SessionGameDay.sliceForDay(dayKey, session.startedAt, end)
    val rangeStart = slice?.startedAt ?: session.startedAt
    val rangeEnd = slice?.endedAt ?: end
    val active = session.status == "active"
    val maxCat = (shown.maxOfOrNull { it.n } ?: 1).coerceAtLeast(1)
    val tokens = LocalDiaryTokens.current
    val profit = remember(profitSlice, filter, profitParamKey) {
        HistoryProfit.sliceProfit(profitSlice, filter) { species -> stats.calcProfit(species, 0L) }
    }
    val cardMod = Modifier
        .fillMaxWidth()
        .then(if (selected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, cardShape()) else Modifier)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    DiaryCard(cardMod, contentPadding = 15.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                TimeUtil.gameDayDateLabel(dayKey),
                fontSize = 16.sp,
                fontWeight = FontWeight.W800,
                fontFamily = tokens.titleFont,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                TimeUtil.gameDayWeekdayLabel(dayKey),
                fontSize = 11.sp,
                fontWeight = FontWeight.W600,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            if (radiant > 0) {
                RadiantRecordBadge(text = "焕彩 ×$radiant")
                Spacer(Modifier.width(5.dp))
            }
            SourceTag(if (active) "进行中" else "自动记录")
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                total.toString(),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = tokens.numberFont,
                color = tokens.ink,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.width(3.dp))
            Text(
                when (filter) {
                    Category.FISH -> "条"
                    Category.INSECT, Category.SHORE -> "只"
                    else -> "次"
                },
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Column(Modifier.width(158.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatBar("鱼", shown.firstOrNull { it.category == Category.FISH }?.n ?: 0, maxCat, tokens.primary)
                StatBar("虫", shown.firstOrNull { it.category == Category.INSECT }?.n ?: 0, maxCat, tokens.gold)
                StatBar("岸", shown.firstOrNull { it.category == Category.SHORE }?.n ?: 0, maxCat, tokens.sky)
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            "${TimeUtil.time(rangeStart)} – ${TimeUtil.time(rangeEnd)} · ${TimeUtil.durationText(rangeStart, rangeEnd, session.interruptionRanges)}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (profit != null && profit.count > 0 && (profit.pricedCount > 0 || profit.unpricedCount > 0 || profit.profit > 0.0)) {
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val hasEstimate = profit.pricedCount > 0 || profit.profit > 0.0
                Icon(
                    AppIcons.Coins,
                    null,
                    Modifier.size(12.dp),
                    tint = if (hasEstimate) tokens.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                if (hasEstimate) {
                    Text(
                        "预计 ≈ ${profit.profit.roundToInt()} 碎钱",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.gold,
                    )
                    if (profit.unpricedCount > 0) {
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "${profit.unpricedCount} 件未计价",
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        "暂无可估价 · ${profit.unpricedCount} 件未计价",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatBar(label: String, count: Int, max: Int, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$label $count",
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(44.dp),
        )
        Box(
            Modifier
                .weight(1f)
                .height(5.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.outline),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(if (max > 0) (count.toFloat() / max).coerceIn(0f, 1f) else 0f)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(color),
            )
        }
    }
}

@Composable
private fun SourceTag(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text,
            fontSize = 10.sp,
            fontWeight = FontWeight.W700,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryRangeSheet(
    initialStart: String?,
    initialEnd: String?,
    todayKey: String,
    onApply: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember(todayKey) {
        runCatching { LocalDate.parse(todayKey) }.getOrNull() ?: LocalDate.now()
    }
    val initialRange = remember(initialStart, initialEnd, todayKey) {
        val start = initialStart?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf { !it.isAfter(today) }
        val end = initialEnd?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf { !it.isAfter(today) }
        if (start != null && end != null) {
            minOf(start, end) to maxOf(start, end)
        } else {
            today.minusDays(6) to today
        }
    }
    var startDate by remember { mutableStateOf(initialRange.first) }
    var endDate by remember { mutableStateOf(initialRange.second) }
    var selectingEnd by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(YearMonth.from(initialRange.second)) }
    val currentMonth = remember(today) { YearMonth.from(today) }
    val offset = month.atDay(1).dayOfWeek.value - 1
    val cells: List<LocalDate?> = List(offset) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    val weekdays = listOf("一", "二", "三", "四", "五", "六", "日")
    val days = ChronoUnit.DAYS.between(startDate, endDate).toInt().coerceAtLeast(0) + 1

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
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 2.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "自定义时间范围",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = tokens.titleFont,
                        color = tokens.ink,
                    )
                    Text(
                        if (selectingEnd) {
                            "开始 ${shortGameDate(startDate.toString())} · 再点一天选择结束日期"
                        } else {
                            "按游戏日 06:00 切日 · 依次点选开始与结束日期"
                        },
                        fontSize = 10.5.sp,
                        color = tokens.muted,
                    )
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
                RangeMonthArrow("‹", enabled = true) { month = month.minusMonths(1) }
                Text(
                    "${month.year}年${month.monthValue}月",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                RangeMonthArrow("›", enabled = month < currentMonth) {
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
                        Box(Modifier.weight(1f).height(42.dp).padding(2.dp)) {
                            if (date != null) {
                                val isFuture = date.isAfter(today)
                                val isStart = date == startDate
                                val isEnd = date == endDate
                                val inRange = !date.isBefore(startDate) && !date.isAfter(endDate)
                                val isToday = date == today
                                val shape = RoundedCornerShape(11.dp)
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .clip(shape)
                                        .background(
                                            when {
                                                isFuture -> Color.Transparent
                                                isStart || isEnd -> tokens.primary
                                                inRange -> tokens.primarySoft
                                                isToday -> tokens.surface2
                                                else -> Color.Transparent
                                            },
                                        )
                                        .border(
                                            if (isToday && !(isStart || isEnd)) 1.dp else 0.dp,
                                            if (isToday) tokens.primary.copy(alpha = 0.55f) else Color.Transparent,
                                            shape,
                                        )
                                        .clickable(enabled = !isFuture) {
                                            if (!selectingEnd) {
                                                startDate = date
                                                endDate = date
                                                selectingEnd = true
                                            } else {
                                                if (date < startDate) {
                                                    endDate = startDate
                                                    startDate = date
                                                } else {
                                                    endDate = date
                                                }
                                                selectingEnd = false
                                            }
                                        }
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${month.monthValue}月${date.dayOfMonth}日"
                                            selected = isStart || isEnd
                                            role = Role.Button
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        date.dayOfMonth.toString(),
                                        fontSize = 12.sp,
                                        fontWeight = if (isStart || isEnd || isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = when {
                                            isFuture -> tokens.muted.copy(alpha = 0.35f)
                                            isStart || isEnd -> tokens.onPrimary
                                            inRange || isToday -> tokens.primary
                                            else -> tokens.ink
                                        },
                                    )
                                }
                            }
                        }
                    }
                    repeat((7 - week.size).coerceAtLeast(0)) {
                        Spacer(Modifier.weight(1f).height(42.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("已选范围", fontSize = 9.sp, color = tokens.muted)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${shortGameDate(startDate.toString())} – ${shortGameDate(endDate.toString())} · 共 $days 天",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.ink,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .pressClickable(pressedScale = 0.95f) {
                            onApply(startDate.toString(), endDate.toString())
                        }
                        .background(tokens.primary)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text("应用范围", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
                }
            }
        }
    }
}

@Composable
private fun RangeMonthArrow(label: String, enabled: Boolean, onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .size(32.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .clip(RoundedCornerShape(11.dp))
            .background(tokens.surface2),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = if (enabled) tokens.ink else tokens.muted.copy(alpha = 0.35f),
        )
    }
}
