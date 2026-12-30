package io.github.kouseki224.petitdiary.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.EventStatus
import io.github.kouseki224.petitdiary.data.HarvestEventEntity
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.recognition.ManualRadiantAnalysis
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.RadiantShareSupport
import io.github.kouseki224.petitdiary.util.RadiantShot
import io.github.kouseki224.petitdiary.util.RadiantSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RadiantShotUploadSheet(
    species: Species,
    records: List<HarvestEventEntity>,
    onDismiss: () -> Unit,
    onSaved: (RadiantShot) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = LocalDiaryTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var analysis by remember { mutableStateOf<ManualRadiantAnalysis?>(null) }
    var analyzing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var radiantConfirmed by remember { mutableStateOf(false) }
    var detectedShotTime by remember { mutableStateOf<Long?>(null) }
    var shotTimeMode by remember { mutableStateOf(RadiantShotTime.MODE_NOW) }
    var shotNowAt by remember { mutableStateOf(System.currentTimeMillis()) }
    var shotCapturedAt by remember { mutableStateOf(0L) }
    var syncRecordTime by remember { mutableStateOf(false) }
    var selectedEventId by remember(records) {
        mutableStateOf(
            records
                .filter { it.status == EventStatus.CONFIRMED && it.isRadiant && eventLinkedShotUri(it) == null }
                .sortedByDescending { it.capturedAt }
                .firstOrNull()
                ?.id,
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    val latestBitmap = rememberUpdatedState(bitmap)
    DisposableEffect(Unit) {
        onDispose {
            latestBitmap.value?.let { if (!it.isRecycled) runCatching { it.recycle() } }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        error = null
        loading = true
        analyzing = true
        analysis = null
        scope.launch {
            val (bmp, detectedTime) = withContext(Dispatchers.IO) {
                RadiantShareSupport.loadBitmap(context, uri.toString(), 2400) to
                    RadiantShotTime.readCaptureTime(context, uri)
            }
            if (bmp == null) {
                loading = false
                analyzing = false
                error = "无法读取这张图片，请重选截图"
                return@launch
            }
            val result = analyzeRadiantScreenshot(bmp)
            bitmap?.let { if (!it.isRecycled) runCatching { it.recycle() } }
            bitmap = bmp
            analysis = result
            radiantConfirmed = result?.radiant == true
            val now = System.currentTimeMillis()
            shotNowAt = now
            detectedShotTime = detectedTime
            if (detectedTime != null) {
                shotCapturedAt = detectedTime
                shotTimeMode = RadiantShotTime.MODE_SHOT
            } else {
                shotCapturedAt = now
                shotTimeMode = RadiantShotTime.MODE_NOW
            }
            loading = false
            analyzing = false
            if (result == null) {
                error = "本地识别失败，请重选截图；也可以确认后仍按当前物种保存"
            }
        }
    }

    val recognized = analysis?.species
    val recognizedNameText = recognized?.name ?: analysis?.recognizedName?.takeIf { it.isNotBlank() }
    val selectedEvent = selectedEventId?.let { id ->
        records.firstOrNull { it.id == id && it.status == EventStatus.CONFIRMED }
    }
    val selectedLinkedUri = selectedEvent?.let { eventLinkedShotUri(it) }
    val conflictShot = selectedEvent != null && selectedLinkedUri != null
    val speciesMismatch = analysis != null && recognized != null && recognized.id != species.id
    val needsConfirm = bitmap != null && (analysis?.radiant != true || speciesMismatch)
    val busy = loading || analyzing
    val canSave = bitmap != null && !busy && !saving && (!needsConfirm || radiantConfirmed)

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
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
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 2.dp, bottom = 22.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "补充焕彩留影",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.W800,
                        fontFamily = tokens.titleFont,
                        color = tokens.ink,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "为「${species.name}」补选自己截的图；本地识别，不上传。",
                        fontSize = 10.5.sp,
                        color = tokens.muted,
                    )
                }
                Box(
                    Modifier
                        .size(28.dp)
                        .pressClickable(enabled = !saving, pressedScale = 0.92f, onClick = onDismiss)
                        .clip(CircleShape)
                        .background(tokens.surface2)
                        .border(1.dp, tokens.line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Close, null, Modifier.size(13.dp), tint = tokens.muted)
                }
            }
            Spacer(Modifier.height(11.dp))
            if (bitmap == null) {
                val shape = tileShape()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressClickable(enabled = !busy, pressedScale = 0.985f) { launcher.launch("image/*") }
                        .clip(shape)
                        .background(tokens.surface2)
                        .border(1.dp, tokens.purple.copy(alpha = 0.28f), shape)
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tokens.purpleSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AppIcons.Upload, null, Modifier.size(17.dp), tint = tokens.purple)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (loading) "正在读取图片…" else "选择游戏截图",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.ink,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "与「录入焕彩收藏」相同流程：本地 OCR 识别物种、焕彩文案与右下角 UID。",
                            fontSize = 9.5.sp,
                            lineHeight = 14.sp,
                            color = tokens.muted,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Icon(AppIcons.Chev, null, Modifier.size(14.dp), tint = tokens.purple)
                }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF1C4F5A))
                        .border(1.dp, tokens.purple.copy(alpha = 0.24f), RoundedCornerShape(18.dp)),
                ) {
                    ShotPreviewCanvas(
                        bitmap = bitmap!!,
                        maskUid = false,
                        modifier = Modifier.matchParentSize(),
                    )
                    Row(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(pillShape())
                            .background(Color(0xAA0A1418))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.Scan, null, Modifier.size(11.dp), tint = Color(0xFFFFD166))
                        Spacer(Modifier.width(4.dp))
                        Text("本地识别 · 截图预览", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("目标物种：${species.name}", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, modifier = Modifier.weight(1f))
                    Text(
                        "重选截图",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.primary,
                        modifier = Modifier
                            .pressClickable(enabled = !busy && !saving, pressedScale = 0.94f) { launcher.launch("image/*") }
                            .padding(horizontal = 5.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.height(7.dp))
                if (analyzing) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(tileShape())
                            .background(tokens.surface2)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(Modifier.size(13.dp), color = tokens.purple, strokeWidth = 1.6.dp)
                        Spacer(Modifier.width(7.dp))
                        Text("正在按录入流程识别物种与焕彩文案…", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                    }
                }
                analysis?.let { a ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(tileShape())
                            .background(tokens.surface2)
                            .border(1.dp, tokens.line, tileShape())
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcons.Scan, null, Modifier.size(12.dp), tint = tokens.purple)
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "OCR 识别：${recognizedNameText ?: "未识别到物种"}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.ink,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                if (a.radiant) "焕彩文案已命中" else "未检测到焕彩文案",
                                fontSize = 8.8.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (a.radiant) tokens.primary else tokens.muted,
                            )
                        }
                        if (speciesMismatch) {
                            val recName = recognizedNameText ?: "未知物种"
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "OCR 识别为「$recName」，与当前物种「${species.name}」不同；如截图不是当前物种，请重选。",
                                fontSize = 8.5.sp,
                                lineHeight = 12.sp,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        val rawText = a.rawLines.joinToString(" / ").takeIf { it.isNotBlank() }
                        if (!rawText.isNullOrBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "识别依据：$rawText",
                                fontSize = 8.5.sp,
                                lineHeight = 12.sp,
                                color = tokens.muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (a.uid != null) {
                            Spacer(Modifier.height(2.dp))
                            Text("已读取右下角 UID（仍按当前档案保存留影）", fontSize = 8.sp, color = tokens.muted)
                        }
                    }
                }
                if (!busy) {
                    Spacer(Modifier.height(8.dp))
                    Text("留影时间", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                    Spacer(Modifier.height(4.dp))
                    ShotTimeChooser(
                        detectedAt = detectedShotTime,
                        mode = shotTimeMode,
                        nowAt = shotNowAt,
                        selectedAt = shotCapturedAt.takeIf { it > 0L } ?: shotNowAt,
                        onUseShot = { ts ->
                            shotCapturedAt = ts
                            shotTimeMode = RadiantShotTime.MODE_SHOT
                        },
                        onUseNow = {
                            val now = System.currentTimeMillis()
                            shotNowAt = now
                            shotCapturedAt = now
                            shotTimeMode = RadiantShotTime.MODE_NOW
                        },
                        onCustom = {
                            pickDateTimeDialog(
                                context,
                                shotCapturedAt.takeIf { it > 0L } ?: shotNowAt,
                            ) { ts ->
                                shotCapturedAt = ts
                                shotTimeMode = RadiantShotTime.MODE_CUSTOM
                            }
                        },
                    )
                }
                if (needsConfirm) {
                    Spacer(Modifier.height(7.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(tileShape())
                            .background(tokens.surface2)
                            .border(1.dp, tokens.butter.copy(alpha = 0.65f), tileShape())
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    analysis == null -> "截图识别未完成"
                                    speciesMismatch && analysis?.radiant != true -> "物种不一致，且未检测到焕彩文案"
                                    speciesMismatch -> "OCR 识别为另物种"
                                    else -> "未检测到「焕彩」文案"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.ink,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "确认后仍按「${species.name}」的焕彩留影保存；不确定时建议重选截图。",
                                fontSize = 8.5.sp,
                                lineHeight = 12.sp,
                                color = tokens.muted,
                            )
                        }
                        Spacer(Modifier.width(7.dp))
                        Box(
                            Modifier
                                .pressClickable(pressedScale = 0.94f) { radiantConfirmed = !radiantConfirmed }
                                .clip(RoundedCornerShape(50))
                                .background(if (radiantConfirmed) tokens.primary else tokens.surface)
                                .border(1.dp, if (radiantConfirmed) tokens.primary else tokens.line, RoundedCornerShape(50))
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                        ) {
                            Text(
                                if (radiantConfirmed) "已确认留影" else "确认仍保存",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (radiantConfirmed) tokens.onPrimary else tokens.ink,
                            )
                        }
                    }
                }
            }
                if (!busy) {
                    Spacer(Modifier.height(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Flag, null, Modifier.size(12.dp), tint = tokens.purple)
                        Spacer(Modifier.width(5.dp))
                        Text("绑定到记录（可选）", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                        Spacer(Modifier.weight(1f))
                        val confirmedCount = records.count { it.status == EventStatus.CONFIRMED }
                        Text(
                            if (confirmedCount > 0) "同物种 $confirmedCount 条记录" else "暂无可绑定记录",
                            fontSize = 8.5.sp,
                            color = tokens.muted,
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    val refTime = shotCapturedAt.takeIf { it > 0L }
                    val recommendedId = if (refTime != null) {
                        records
                            .filter { it.status == EventStatus.CONFIRMED }
                            .minByOrNull { kotlin.math.abs(it.capturedAt - refTime) }
                            ?.id
                    } else null
                    RecordBindingList(
                        records = records,
                        selectedId = selectedEventId,
                        allowNew = true,
                        newLabel = "仅保存留影（不绑定记录）",
                        newSubtitle = "只写入相册与焕彩留影，不改动历史记录",
                        onSelect = {
                            selectedEventId = it
                            syncRecordTime = false
                        },
                        referenceTime = refTime,
                        recommendedId = recommendedId,
                    )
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
                                "所选记录已关联另一张留影，保存后将改为关联当前截图；原留影仍会保留在留影列表和相册中。",
                                fontSize = 8.8.sp,
                                lineHeight = 13.sp,
                                color = tokens.ink,
                            )
                        }
                    }
                    if (selectedEvent != null && shotCapturedAt > 0L && shotCapturedAt != selectedEvent.capturedAt) {
                        Spacer(Modifier.height(7.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressClickable(pressedScale = 0.98f) { syncRecordTime = !syncRecordTime }
                                .clip(tileShape())
                                .background(tokens.surface2)
                                .border(1.dp, if (syncRecordTime) tokens.primary else tokens.line, tileShape())
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("同步更新记录捕获时间", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "保存时把记录时间改为 ${RadiantShotTime.formatTime(shotCapturedAt)}（原 ${RadiantShotTime.formatTime(selectedEvent.capturedAt)}）",
                                    fontSize = 8.5.sp,
                                    lineHeight = 12.sp,
                                    color = tokens.muted,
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
                }
            error?.let { message ->
                Spacer(Modifier.height(7.dp))
                Text(message, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(11.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .pressClickable(enabled = !saving, pressedScale = 0.97f, onClick = onDismiss)
                        .clip(buttonShape())
                        .background(tokens.surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", fontSize = 13.sp, fontWeight = FontWeight.W700, color = tokens.muted)
                }
                Box(
                    Modifier
                        .weight(2f)
                        .height(44.dp)
                        .pressClickable(enabled = canSave, pressedScale = 0.97f) {
                            val bmp = bitmap ?: return@pressClickable
                            saving = true
                            error = null
                            scope.launch {
                                val harvest = ServiceLocator.harvest
                                val accountHash = ServiceLocator.accounts.activeAccount
                                val shotAt = shotCapturedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                                var created: RadiantShot? = null
                                runCatching {
                                    val saved = withContext(Dispatchers.IO) {
                                        RadiantSupport.saveScreenshotShot(
                                            context = context,
                                            bitmap = bmp,
                                            name = species.name,
                                            speciesId = species.id,
                                            capturedAt = shotAt,
                                            accountHash = accountHash,
                                            fileStampAt = System.currentTimeMillis(),
                                        )
                                    } ?: error("保存失败，请重试")
                                    created = saved
                                    val targetEvent = selectedEventId?.let { id -> records.firstOrNull { it.id == id } }
                                    if (targetEvent != null) {
                                        saveRadiantShotMetadata(
                                            context = context,
                                            harvest = harvest,
                                            original = saved,
                                            capturedAt = saved.capturedAt,
                                            note = saved.note,
                                            targetEvent = targetEvent,
                                            syncRecordTime = syncRecordTime,
                                            source = "species-upload-ocr",
                                            analysis = analysis,
                                        )
                                    }
                                    saved
                                }.onSuccess { saved ->
                                    saving = false
                                    Toast.makeText(context, "已补充焕彩留影", Toast.LENGTH_SHORT).show()
                                    onSaved(saved)
                                }.onFailure { e ->
                                    created?.let { shot ->
                                        withContext(Dispatchers.IO) {
                                            runCatching { deleteRadiantShotFully(context, harvest, shot) }
                                        }
                                    }
                                    saving = false
                                    error = "保存失败：${e.message ?: "请重试"}"
                                }
                            }
                        }
                        .clip(buttonShape())
                        .background(if (canSave) tokens.primary else tokens.line),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        when {
                            saving -> "保存中…"
                            analyzing || loading -> "识别中…"
                            bitmap == null -> "先选择截图"
                            needsConfirm && !radiantConfirmed -> "先确认留影"
                            else -> "保存留影"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.onPrimary,
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                "保存后写入 Pictures/种星日记 并展示在「焕彩留影」；绑定到某条记录时会同步补上留影关联（未标记焕彩的记录会标记为焕彩）。",
                fontSize = 8.5.sp,
                lineHeight = 13.sp,
                color = tokens.muted,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}
