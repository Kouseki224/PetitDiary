package io.github.kouseki224.petitdiary.ui

import io.github.kouseki224.petitdiary.ui.components.pressClickable

import android.graphics.Bitmap
import androidx.compose.ui.platform.LocalContext
import io.github.kouseki224.petitdiary.util.RadiantSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kouseki224.petitdiary.AppNav
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.EventSource
import io.github.kouseki224.petitdiary.data.EventStatus
import io.github.kouseki224.petitdiary.data.HarvestEventEntity
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.SessionGameDay
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.DiaryCard
import io.github.kouseki224.petitdiary.ui.components.EmptyHint
import io.github.kouseki224.petitdiary.ui.components.QualityBadge
import io.github.kouseki224.petitdiary.ui.components.QualityCatalogIcon
import io.github.kouseki224.petitdiary.ui.components.RadiantRecordBadge
import io.github.kouseki224.petitdiary.ui.components.SubHeader
import io.github.kouseki224.petitdiary.ui.components.ThemeMotif
import io.github.kouseki224.petitdiary.ui.components.insetDashedBorder
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.LocalThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.LocalUiStyle
import io.github.kouseki224.petitdiary.ui.theme.ThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.ui.theme.heroShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.TimeUtil
import kotlinx.coroutines.launch

@Composable
fun SessionDetailScreen(nav: AppNav, sessionId: Long, dayKey: String? = null) {
    val harvest = ServiceLocator.harvest
    val catalog = ServiceLocator.catalog
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    val session by remember(sessionId) {
        kotlinx.coroutines.flow.flow { emit(harvest.sessionById(sessionId)) }
    }.collectAsStateWithLifecycle(null)
    val allEvents by harvest.sessionEvents(sessionId).collectAsStateWithLifecycle(emptyList())
    val sessionDayKey = dayKey ?: session?.let { TimeUtil.gameDayKey(it.startedAt) }
    val events = remember(allEvents, dayKey) {
        if (dayKey == null) allEvents else allEvents.filter { TimeUtil.gameDayKey(it.capturedAt) == dayKey }
    }
    val sessionNow = System.currentTimeMillis()
    val daySlice = session?.let { s ->
        val end = s.endedAt ?: sessionNow
        sessionDayKey?.let { key -> SessionGameDay.sliceForDay(key, s.startedAt, end) }
    }
    val displayStart = daySlice?.startedAt ?: session?.startedAt
    val displayEnd = daySlice?.endedAt ?: session?.endedAt ?: sessionNow

    var filter by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<HarvestEventEntity?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val filtered = if (filter == null) events else events.filter { it.category == filter }
    val confirmed = events.filter { it.status == EventStatus.CONFIRMED }.sumOf { it.quantity.coerceAtLeast(1) }
    val radiantConfirmed = events
        .filter { it.status == EventStatus.CONFIRMED && it.isRadiant }
        .sumOf { it.quantity.coerceAtLeast(1) }

    if (editing != null) {
        RecordSheet(
            existing = editing,
            onDismiss = { editing = null },
            onSave = { species, name, category, quality, quantity, isRadiant, extra ->
                val prev = editing!!
                editing = null
                scope.launch {
                    val shotBmp = extra.shotBitmap
                    try {
                        val hadShot = shotBmp != null
                        runCatching {
                            val savedShot = shotBmp?.let { bmp ->
                                withContext(Dispatchers.IO) {
                                    val spId = species?.id ?: prev.speciesId.takeIf { name == prev.nameSnapshot }
                                    RadiantSupport.saveScreenshotShot(
                                        context = context,
                                        bitmap = bmp,
                                        name = name,
                                        speciesId = spId,
                                        capturedAt = extra.shotCapturedAt ?: prev.capturedAt,
                                        accountHash = prev.accountHash,
                                        fileStampAt = System.currentTimeMillis(),
                                    )
                                }
                            }
                            if (savedShot != null) {
                                val oldUri = eventLinkedShotUri(prev)
                                if (oldUri != null && oldUri != savedShot.uri) {
                                    RadiantSupport.clearEventIdByUri(context, oldUri)
                                }
                                RadiantSupport.detachShotsFromEvent(context, prev.id, exceptUri = savedShot.uri)
                                RadiantSupport.updateShot(context, savedShot.copy(eventId = prev.id))
                            } else if (extra.clearShotLink) {
                                RadiantSupport.detachShotsFromEvent(context, prev.id)
                            }
                            var newEvidence = prev.evidenceJson
                            if (savedShot != null || extra.clearShotLink) {
                                val obj = runCatching { JSONObject(prev.evidenceJson ?: "{}") }.getOrNull() ?: JSONObject()
                                if (savedShot != null) {
                                    obj.put("radiantShotUri", savedShot.uri)
                                    obj.put("radiantShotFileName", savedShot.fileName)
                                    obj.put("radiantShotAt", savedShot.capturedAt)
                                    obj.put("radiantShotSource", "history-edit-ocr")
                                    extra.shotAnalysis?.let { analysis ->
                                        obj.put("radiantCue", analysis.radiant)
                                        obj.put("radiantRecognizedName", analysis.recognizedName ?: "")
                                        if (analysis.rawLines.isNotEmpty()) {
                                            obj.put("texts", JSONArray(analysis.rawLines))
                                        }
                                    }
                                } else {
                                    obj.remove("radiantShotUri")
                                    obj.remove("radiantShotFileName")
                                    obj.remove("radiantShotAt")
                                    obj.remove("radiantShotSource")
                                }
                                newEvidence = obj.takeIf { it.length() > 0 }?.toString()
                            }
                            val updated = prev.copy(
                                speciesId = species?.id ?: prev.speciesId.takeIf { name == prev.nameSnapshot },
                                nameSnapshot = name,
                                category = category,
                                quality = species?.quality ?: quality,
                                quantity = quantity,
                                capturedAt = if (extra.syncRecordCapturedAt && extra.shotCapturedAt != null) {
                                    extra.shotCapturedAt
                                } else prev.capturedAt,
                                isRadiant = isRadiant,
                                note = extra.note,
                                evidenceJson = newEvidence,
                            )
                            harvest.updateEvent(updated, origin = "edit")
                            val retainedShotUri = if (savedShot == null && !extra.clearShotLink) eventLinkedShotUri(prev) else null
                            if (retainedShotUri != null &&
                                (updated.speciesId != prev.speciesId || updated.nameSnapshot != prev.nameSnapshot)
                            ) {
                                RadiantSupport.rebindShotSpecies(context, retainedShotUri, updated.speciesId, updated.nameSnapshot)
                            }
                            savedShot
                        }.onSuccess { savedShot ->
                            if (hadShot && savedShot == null) {
                                snackbar.showSnackbar("记录已保存，但留影写入相册失败")
                            }
                        }.onFailure { e ->
                            snackbar.showSnackbar("保存失败：${e.message ?: "请重试"}")
                        }
                    } finally {
                        if (shotBmp != null && !shotBmp.isRecycled) runCatching { shotBmp.recycle() }
                    }
                }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(8.dp))
                val s = session
                SubHeader(
                    title = s?.let {
                        TimeUtil.gameDayDateLabel(sessionDayKey ?: TimeUtil.gameDayKey(it.startedAt)) + " · 游玩记录"
                    } ?: "游玩记录",
                    subtitle = s?.let {
                        val start = displayStart ?: it.startedAt
                        if (it.endedAt == null && sessionDayKey == TimeUtil.gameDayTodayKey()) {
                            "${TimeUtil.time(start)} · 进行中"
                        } else {
                            "${TimeUtil.time(start)} – ${TimeUtil.time(displayEnd)}"
                        }
                    },
                    onBack = { nav.back() },
                )
                Spacer(Modifier.height(14.dp))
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
                        if (accent == ThemeAccent.MIANDUOLI) {
                            Box(
                                Modifier.matchParentSize().insetDashedBorder(
                                    color = tokens.heroHi.copy(alpha = 0.7f),
                                    cornerRadius = if (style == UiStyle.BENTO) 23.dp else 18.dp,
                                    strokeWidth = 1.2.dp,
                                    inset = 7.dp,
                                ),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    confirmed.toString(),
                                    fontSize = 38.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = tokens.numberFont,
                                    color = Color.White,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                                Text(
                                    "收获" + (s?.let {
                                        val start = displayStart ?: it.startedAt
                                        " · ${TimeUtil.durationText(start, displayEnd, it.interruptionRanges)}"
                                    } ?: "") +
                                        if (radiantConfirmed > 0) " · ✦ 焕彩 $radiantConfirmed" else "",
                                    fontSize = 10.5.sp,
                                    color = Color.White.copy(alpha = 0.82f),
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                listOf(
                                    Triple(Category.FISH, "鱼类", tokens.mint),
                                    Triple(Category.INSECT, "昆虫", tokens.butter),
                                    Triple(Category.SHORE, "海岸", tokens.pink),
                                ).forEach { (c, label, color) ->
                                    val n = events.filter { it.category == c && it.status == EventStatus.CONFIRMED }.sumOf { it.quantity.coerceAtLeast(1) }
                                    SummaryCat(label, n, color)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val eventsQty = events.sumOf { it.quantity.coerceAtLeast(1) }
                    FilterPill("全部 $eventsQty", filter == null) { filter = null }
                    FilterPill("钓鱼 ${events.filter { it.category == Category.FISH }.sumOf { it.quantity.coerceAtLeast(1) }}", filter == Category.FISH) { filter = Category.FISH }
                    FilterPill("赶海 ${events.filter { it.category == Category.SHORE }.sumOf { it.quantity.coerceAtLeast(1) }}", filter == Category.SHORE) { filter = Category.SHORE }
                    FilterPill("捕虫 ${events.filter { it.category == Category.INSECT }.sumOf { it.quantity.coerceAtLeast(1) }}", filter == Category.INSECT) { filter = Category.INSECT }
                }
                Spacer(Modifier.height(10.dp))
                if (selectedIds.isNotEmpty()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(tileShape())
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("已选 ${selectedIds.size} 条", fontSize = 12.sp, fontWeight = FontWeight.W700,
                            color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.weight(1f))
                        Text("全选", fontSize = 11.5.sp, fontWeight = FontWeight.W700, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { selectedIds = filtered.map { it.id }.toSet() }.padding(4.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("取消", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { selectedIds = emptySet() }.padding(4.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("删除所选", fontSize = 11.5.sp, fontWeight = FontWeight.W800, color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.clickable { showDeleteConfirm = true }.padding(4.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            if (filtered.isEmpty()) {
                EmptyHint("这个会话还没有记录", Modifier.weight(1f).fillMaxWidth())
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    item {
                        DiaryCard(contentPadding = 4.dp) {
                            filtered.forEachIndexed { index, event ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        thickness = 0.8.dp,
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                                val species = event.speciesId?.let { catalog.byId(it) }
                                EventRow(
                                    event = event,
                                    iconPath = species?.iconPath,
                                    quality = event.quality.takeIf { it != Quality.UNKNOWN }
                                        ?: species?.quality
                                        ?: Quality.UNKNOWN,
                                    showDate = sessionDayKey != null && TimeUtil.gameDayKey(event.capturedAt) != sessionDayKey,
                                    selected = event.id in selectedIds,
                                    onToggleSelect = {
                                        selectedIds = if (event.id in selectedIds) selectedIds - event.id else selectedIds + event.id
                                    },
                                    onEdit = { editing = event },
                                    onDelete = {
                                        scope.launch {
                                            harvest.deleteEvent(event.id)
                                            val r = snackbar.showSnackbar("已删除一条记录", actionLabel = "撤销")
                                            if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                                harvest.undoLastDelete()
                                            }
                                        }
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除 ${selectedIds.size} 条记录？", fontWeight = FontWeight.W800) },
            text = { Text("删除后可在提示条中撤销。", fontSize = 13.sp) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val ids = selectedIds.toList()
                    showDeleteConfirm = false
                    selectedIds = emptySet()
                    scope.launch {
                        val n = harvest.deleteEvents(ids)
                        val r = snackbar.showSnackbar("已删除 $n 条记录", actionLabel = "撤销")
                        if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) harvest.undoLastDelete()
                    }
                }) { Text("确认删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SummaryCat(label: String, count: Int, color: Color) {
    Column(
        Modifier
            .clip(tileShape())
            .background(Color.White.copy(alpha = 0.16f))
            .padding(horizontal = 11.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            count.toString(),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = LocalDiaryTokens.current.numberFont,
            color = Color.White,
        )
        Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.8f))
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .pressClickable(pressedScale = 0.94f, onClick = onClick)
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surface,
            )
            .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.W700,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EventRow(
    event: HarvestEventEntity,
    iconPath: String?,
    quality: String,
    showDate: Boolean,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
            .combinedClickable(onClick = { if (selected) onToggleSelect() }, onLongClick = onToggleSelect)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary))
            Spacer(Modifier.size(6.dp))
        }
        Text(
            if (showDate) {
                "${TimeUtil.gameDayDateLabel(TimeUtil.gameDayKey(event.capturedAt))} ${TimeUtil.time(event.capturedAt)}"
            } else {
                TimeUtil.time(event.capturedAt)
            },
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(if (showDate) 66.dp else 38.dp),
        )
        QualityCatalogIcon(iconPath, quality, 34.dp)
        Spacer(Modifier.size(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                event.nameSnapshot,
                fontSize = 13.sp,
                fontWeight = FontWeight.W700,
                maxLines = 1,
            )
            val linkedShot = event.isRadiant && eventLinkedShotUri(event) != null
            Text(
                Category.activityLabel(event.category) +
                    (if (event.status == EventStatus.PENDING) " · 待确认" else "") +
                    (if (linkedShot) " · 已传留影" else ""),
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (event.isRadiant) {
            RadiantRecordBadge()
            Spacer(Modifier.size(6.dp))
        } else if (event.quality != Quality.UNKNOWN) {
            QualityBadge(event.quality)
            Spacer(Modifier.size(6.dp))
        }
        if (event.quantity > 1) {
            Text(
                "×${event.quantity}",
                fontSize = 12.sp,
                fontWeight = FontWeight.W700,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(6.dp))
        }
        val tag = when {
            event.source == EventSource.MANUAL -> "手动"
            event.status == EventStatus.PENDING -> "待确认"
            else -> "自动"
        }
        TagText(tag)
        Spacer(Modifier.size(6.dp))
        Icon(
            AppIcons.Edit, "编辑",
            Modifier.size(17.dp).clickable(onClick = onEdit),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(8.dp))
        Icon(
            AppIcons.Trash, "删除",
            Modifier.size(17.dp).clickable(onClick = onDelete),
            tint = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun TagText(text: String) {
    val isManual = text == "手动"
    val bg = if (isManual) {
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    }
    val fg = if (isManual) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.W700, color = fg)
    }
}
