package io.github.kouseki224.petitdiary.ui

import io.github.kouseki224.petitdiary.ui.components.pressClickable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import io.github.kouseki224.petitdiary.AppNav
import io.github.kouseki224.petitdiary.Screen
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.SessionCategoryCount
import io.github.kouseki224.petitdiary.data.SessionEntity
import io.github.kouseki224.petitdiary.data.SessionGameDay
import io.github.kouseki224.petitdiary.data.UiStateCache
import io.github.kouseki224.petitdiary.LocalTabVisible
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.AppTabBar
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val FILTER_CHIPS = listOf(null to "全部", Category.FISH to "钓鱼", Category.SHORE to "赶海", Category.INSECT to "捕虫")
private val CN_MONTHS = listOf("一月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "十一月", "十二月")

private data class HistoryEntry(
    val session: SessionEntity,
    val dayKey: String,
    val counts: List<SessionCategoryCount>,
)

@Composable
fun HistoryScreen(nav: AppNav) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val harvest = ServiceLocator.harvest

    val tabVisible = LocalTabVisible.current
    val sessions by rememberVisibleFlow(UiStateCache.historySessions, tabVisible, emptyList())
    val catCounts by rememberVisibleFlow(UiStateCache.sessionCategoryCounts, tabVisible, emptyList())
    val confirmedTotal by rememberVisibleFlow(UiStateCache.confirmedTotal, tabVisible, 0)
    var filter by remember { mutableStateOf<String?>(null) }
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
    val filterCounts = remember(entries) {
        entries.flatMap { it.counts }.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.n } }
    }
    val allFilterCount = remember(filterCounts) { filterCounts.values.sum() }
    val activeSessionIds = remember(sessions) {
        sessions.filter { it.status == "active" }.map { it.id }.toSet()
    }
    val visible = remember(entries, filter) {
        entries.filter { e ->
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { AppTabBar(Screen.History) { nav.toTab(it) } },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(8.dp))
                HeaderBar(
                    title = "历史记录",
                    subtitle = "共 ${entries.size} 次游玩 · $confirmedTotal 条收获",
                    trailing = { SquareIconButton(AppIcons.Download) { exportLauncher.launch(io.github.kouseki224.petitdiary.util.TimeUtil.exportJsonFileName()) } },
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "按本地时间 06:00 切日 · 跨日场次自动拆分",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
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
                                        entries.size.toString(),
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
                                Text("累计确认收获", color = Color.White.copy(alpha = 0.82f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    confirmedTotal.toString(),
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
                Spacer(Modifier.height(11.dp))
                Row(
                    Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FILTER_CHIPS.forEach { (key, label) ->
                        val n = if (key == null) allFilterCount else filterCounts[key] ?: 0
                        FilterPill(label = if (key == null) label else "$label $n", selected = filter == key) { filter = key }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (selectedIds.isNotEmpty()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(tileShape())
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("已选 ${selectedIds.size} 场", fontSize = 12.sp, fontWeight = FontWeight.W700,
                            color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.weight(1f))
                        Text("全选", fontSize = 11.5.sp, fontWeight = FontWeight.W700, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                selectedIds = visible.map { it.session.id }.distinct().filterNot { it in activeSessionIds }.toSet()
                            }.padding(4.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("取消", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { selectedIds = emptySet() }.padding(4.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("删除所选", fontSize = 11.5.sp, fontWeight = FontWeight.W800, color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.clickable { showDeleteConfirm = true }.padding(4.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (visible.isEmpty()) {
                EmptyHint(
                    if (sessions.isEmpty()) "还没有游玩会话\n回首页点「开始记录」试试" else "这个分类下还没有会话",
                    Modifier.fillMaxSize().padding(bottom = 60.dp),
                )
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        visibleWithHeader.size,
                        key = { index ->
                            val entry = visibleWithHeader[index].first
                            "${entry.session.id}:${entry.dayKey}"
                        },
                    ) { index ->
                        val (entry, showMonth) = visibleWithHeader[index]
                        val session = entry.session
                        if (showMonth) {
                            Text(
                                monthLabel(entry.dayKey),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.W800,
                                fontFamily = LocalDiaryTokens.current.titleFont,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                            )
                        }
                        SessionCard(
                            session = session,
                            dayKey = entry.dayKey,
                            allCounts = entry.counts,
                            filter = filter,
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
    session: SessionEntity,
    dayKey: String,
    allCounts: List<SessionCategoryCount>,
    filter: String?,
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
                StatBar("岸", shown.firstOrNull { it.category == Category.SHORE }?.n ?: 0, maxCat, tokens.accentColor)
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            "${TimeUtil.time(rangeStart)} – ${TimeUtil.time(rangeEnd)} · ${TimeUtil.durationText(rangeStart, rangeEnd, session.interruptionRanges)}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
