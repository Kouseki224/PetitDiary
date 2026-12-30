package io.github.kouseki224.petitdiary.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.EventStatus
import io.github.kouseki224.petitdiary.data.HarvestEventEntity
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.fieldShape
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.RadiantShareSupport
import io.github.kouseki224.petitdiary.util.RadiantShot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RadiantShotEditSheet(
    species: Species,
    shot: RadiantShot,
    records: List<HarvestEventEntity>,
    onDismiss: () -> Unit,
    onSaved: (RadiantShot) -> Unit,
    onDeleted: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = LocalDiaryTokens.current
    val harvest = ServiceLocator.harvest
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val confirmed = remember(records) { records.filter { it.status == EventStatus.CONFIRMED } }
    val initialEventId = remember(shot.uri, confirmed) {
        shot.eventId?.takeIf { id -> confirmed.any { it.id == id } }
            ?: confirmed.firstOrNull { eventLinkedShotUri(it) == shot.uri }?.id
    }
    var selectedEventId by remember(shot.uri, initialEventId) { mutableStateOf(initialEventId) }
    var editedAt by remember(shot.uri) {
        mutableStateOf(shot.capturedAt.takeIf { it > 0L } ?: System.currentTimeMillis())
    }
    var note by remember(shot.uri) { mutableStateOf(shot.note) }
    var syncRecordTime by remember(shot.uri) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    val latestPreview = rememberUpdatedState(preview)
    DisposableEffect(Unit) {
        onDispose {
            latestPreview.value?.let { if (!it.isRecycled) runCatching { it.recycle() } }
        }
    }
    LaunchedEffect(shot.uri) {
        val bmp = withContext(Dispatchers.IO) { RadiantShareSupport.loadBitmap(context, shot.uri, 720) }
        preview?.let { if (!it.isRecycled) runCatching { it.recycle() } }
        preview = bmp
    }

    val selectedEvent = confirmed.firstOrNull { it.id == selectedEventId }
    val recommendedId = confirmed.minByOrNull { kotlin.math.abs(it.capturedAt - editedAt) }?.id
    val oldLinkedUri = selectedEvent?.let { eventLinkedShotUri(it) }
    val conflictShot = selectedEvent != null && oldLinkedUri != null && oldLinkedUri != shot.uri

    fun save() {
        if (saving || deleting) return
        saving = true
        error = null
        scope.launch {
            runCatching {
                saveRadiantShotMetadata(
                    context = context,
                    harvest = harvest,
                    original = shot,
                    capturedAt = editedAt,
                    note = note.trim().take(80),
                    targetEvent = selectedEvent,
                    syncRecordTime = selectedEvent != null && syncRecordTime,
                    source = "shot-edit",
                )
            }.onSuccess {
                saving = false
                onSaved(it)
            }.onFailure {
                saving = false
                error = "保存失败：${it.message ?: "请重试"}"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!saving && !deleting) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.outline),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 2.dp, bottom = 22.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "编辑焕彩留影",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.W800,
                        fontFamily = tokens.titleFont,
                        color = tokens.ink,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${species.name} · 可调整时间、备注与绑定记录",
                        fontSize = 10.5.sp,
                        color = tokens.muted,
                    )
                }
                Box(
                    Modifier
                        .size(28.dp)
                        .pressClickable(enabled = !saving && !deleting, pressedScale = 0.92f, onClick = onDismiss)
                        .clip(CircleShape)
                        .background(tokens.surface2)
                        .border(1.dp, tokens.line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Close, null, Modifier.size(13.dp), tint = tokens.muted)
                }
            }
            Spacer(Modifier.height(11.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(158.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surface2)
                    .border(1.dp, tokens.line, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = preview
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "焕彩留影预览",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text("截图已被清理或无法读取", fontSize = 10.sp, color = tokens.muted)
                }
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(pillShape())
                        .background(tokens.surface.copy(alpha = 0.86f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(10.dp), tint = tokens.purple)
                    Spacer(Modifier.width(4.dp))
                    Text("焕彩留影", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                }
            }
            Spacer(Modifier.height(11.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(tileShape())
                    .background(tokens.surface2)
                    .border(1.dp, tokens.line, tileShape())
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("留影时间", fontSize = 8.8.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        RadiantShotTime.formatTime(editedAt),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.ink,
                    )
                }
                Box(
                    Modifier
                        .pressClickable(enabled = !saving && !deleting, pressedScale = 0.94f) {
                            pickDateTimeDialog(context, editedAt) { editedAt = it }
                        }
                        .clip(pillShape())
                        .background(tokens.primarySoft)
                        .border(1.dp, tokens.primary.copy(alpha = 0.28f), pillShape())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text("调整时间", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("备注（可选）", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.height(5.dp))
            val noteShape = fieldShape()
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(noteShape)
                    .background(tokens.surface)
                    .border(1.dp, tokens.line, noteShape)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (note.isEmpty()) {
                    Text("给这张留影补充说明（最多 80 字）", fontSize = 11.5.sp, color = tokens.muted)
                }
                BasicTextField(
                    value = note,
                    onValueChange = { note = it.take(80) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 12.5.sp, color = tokens.ink),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("绑定记录", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                Spacer(Modifier.weight(1f))
                Text(
                    if (confirmed.isEmpty()) "暂无同物种记录" else "同物种 ${confirmed.size} 条 · 按时间接近排序",
                    fontSize = 8.5.sp,
                    color = tokens.muted,
                )
            }
            Spacer(Modifier.height(5.dp))
            if (confirmed.isEmpty()) {
                Text(
                    "未找到同物种已确认记录，可只保留在焕彩留影中。",
                    fontSize = 9.5.sp,
                    lineHeight = 14.sp,
                    color = tokens.muted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(tileShape())
                        .background(tokens.surface2)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                )
            } else {
                RecordBindingList(
                    records = confirmed,
                    selectedId = selectedEventId,
                    allowNew = true,
                    newLabel = "不绑定记录",
                    newSubtitle = "只保留在焕彩留影，不改动历史记录",
                    maxShown = 6,
                    onSelect = {
                        selectedEventId = it
                        syncRecordTime = false
                    },
                    referenceTime = editedAt,
                    recommendedId = recommendedId,
                    currentShotUri = shot.uri,
                )
            }
            if (conflictShot) {
                Spacer(Modifier.height(7.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(tileShape())
                        .background(tokens.butterSoft)
                        .border(1.dp, tokens.butter.copy(alpha = 0.65f), tileShape())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(12.dp), tint = tokens.accentColor)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "该记录已关联另一张留影，保存后会改为关联当前这张；原留影仍会保留在留影列表和相册中。",
                        fontSize = 8.8.sp,
                        lineHeight = 13.sp,
                        color = tokens.ink,
                    )
                }
            }
            if (selectedEvent != null && editedAt != selectedEvent.capturedAt) {
                Spacer(Modifier.height(7.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressClickable(enabled = !saving && !deleting, pressedScale = 0.98f) {
                            syncRecordTime = !syncRecordTime
                        }
                        .clip(tileShape())
                        .background(tokens.surface2)
                        .border(1.dp, if (syncRecordTime) tokens.primary else tokens.line, tileShape())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "同步更新记录捕获时间",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.ink,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "保存时把记录时间改为 ${RadiantShotTime.formatTime(editedAt)}（原 ${RadiantShotTime.formatTime(selectedEvent.capturedAt)}）",
                            fontSize = 8.5.sp,
                            lineHeight = 12.sp,
                            color = tokens.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .width(38.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (syncRecordTime) tokens.primary else tokens.line)
                            .padding(2.dp),
                    ) {
                        Box(
                            Modifier
                                .size(18.dp)
                                .align(if (syncRecordTime) Alignment.CenterEnd else Alignment.CenterStart)
                                .clip(CircleShape)
                                .background(tokens.surface),
                        )
                    }
                }
            }
            error?.let { message ->
                Spacer(Modifier.height(7.dp))
                Text(message, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(0.9f)
                        .height(44.dp)
                        .pressClickable(enabled = !saving && !deleting, pressedScale = 0.97f) { confirmDelete = true }
                        .clip(buttonShape())
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f))
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f), buttonShape()),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Trash, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(4.dp))
                        Text("删除", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.error)
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .pressClickable(enabled = !saving && !deleting, pressedScale = 0.97f, onClick = onDismiss)
                        .clip(buttonShape())
                        .background(tokens.surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                }
                Box(
                    Modifier
                        .weight(1.5f)
                        .height(44.dp)
                        .pressClickable(enabled = !saving && !deleting, pressedScale = 0.97f) { save() }
                        .clip(buttonShape())
                        .background(if (saving || deleting) tokens.line else tokens.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (saving) "保存中…" else "保存修改",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.onPrimary,
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            title = { Text("删除这张焕彩留影？", fontWeight = FontWeight.W800) },
            text = {
                Text(
                    "将从相册「Pictures/种星日记」移除这张图片，并解除与历史记录的关联；不会删除历史记录本身。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !deleting,
                    onClick = {
                        deleting = true
                        confirmDelete = false
                        scope.launch {
                            runCatching { deleteRadiantShotFully(context, harvest, shot) }
                                .onSuccess {
                                    deleting = false
                                    onDeleted()
                                }
                                .onFailure {
                                    deleting = false
                                    error = "删除失败：${it.message ?: "请重试"}"
                                }
                        }
                    },
                ) { Text("确认删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(enabled = !deleting, onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}
