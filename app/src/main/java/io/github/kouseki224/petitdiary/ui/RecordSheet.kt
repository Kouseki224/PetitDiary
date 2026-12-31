package io.github.kouseki224.petitdiary.ui

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.HarvestEventEntity
import io.github.kouseki224.petitdiary.data.HarvestRepository
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.util.RadiantQuote
import io.github.kouseki224.petitdiary.util.RadiantShareSupport
import io.github.kouseki224.petitdiary.util.RadiantSupport
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.recognition.ManualRadiantAnalysis
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.QualityCatalogIcon
import io.github.kouseki224.petitdiary.ui.components.SpeciesRow
import io.github.kouseki224.petitdiary.ui.components.rememberSpeciesList
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.fieldShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class RecordSheetExtra(
    val note: String? = null,
    val shotBitmap: Bitmap? = null,
    val clearShotLink: Boolean = false,
    val shotAnalysis: ManualRadiantAnalysis? = null,
    val shotCapturedAt: Long? = null,
    val syncRecordCapturedAt: Boolean = false,
)

internal fun eventLinkedShotUri(event: HarvestEventEntity?): String? {
    val raw = event?.evidenceJson ?: return null
    return runCatching { JSONObject(raw).optString("radiantShotUri", "") }.getOrNull()?.takeIf { it.isNotBlank() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordSheet(
    existing: HarvestEventEntity?,
    onDismiss: () -> Unit,
    onSave: (species: Species?, name: String, category: String, quality: String, quantity: Int, isRadiant: Boolean, extra: RecordSheetExtra) -> Unit,
    initialSpecies: Species? = null,
) {
    val allSpecies = rememberSpeciesList()
    val tokens = LocalDiaryTokens.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember(existing?.id, initialSpecies?.id) { mutableStateOf(existing?.nameSnapshot ?: initialSpecies?.name ?: "") }
    var selected by remember(existing?.id, initialSpecies?.id, allSpecies) {
        mutableStateOf(
            existing?.speciesId?.let { id -> allSpecies.firstOrNull { it.id == id } }
                ?: initialSpecies?.let { ini -> allSpecies.firstOrNull { it.id == ini.id } ?: ini },
        )
    }
    var category by remember { mutableStateOf(existing?.category?.takeIf { it.isNotEmpty() } ?: initialSpecies?.category ?: Category.FISH) }
    var quality by remember { mutableStateOf(existing?.quality ?: initialSpecies?.quality ?: Quality.UNKNOWN) }
    var quantity by remember { mutableStateOf(existing?.quantity ?: 1) }
    var isRadiant by remember(existing?.id, initialSpecies?.id) { mutableStateOf(existing?.isRadiant ?: false) }
    var note by remember(existing?.id) { mutableStateOf(existing?.note.orEmpty()) }
    var pickedShot by remember(existing?.id) { mutableStateOf<Bitmap?>(null) }
    var existingThumb by remember(existing?.id) { mutableStateOf<Bitmap?>(null) }
    var linkedShotUri by remember(existing?.id) { mutableStateOf(existing?.let(::eventLinkedShotUri)) }
    var clearShotLink by remember(existing?.id) { mutableStateOf(false) }
    var shotLoading by remember { mutableStateOf(false) }
    var shotAnalyzing by remember { mutableStateOf(false) }
    var shotAnalysis by remember(existing?.id) { mutableStateOf<ManualRadiantAnalysis?>(null) }
    var radiantConfirmed by remember(existing?.id) { mutableStateOf(existing?.isRadiant == true) }
    var shotDetectedTime by remember(existing?.id) { mutableStateOf<Long?>(null) }
    var shotTimeMode by remember(existing?.id) { mutableStateOf(RadiantShotTime.MODE_NOW) }
    var shotNowAt by remember(existing?.id) { mutableStateOf(System.currentTimeMillis()) }
    var shotCapturedAt by remember(existing?.id) { mutableStateOf(0L) }
    var syncRecordCapturedAt by remember(existing?.id) { mutableStateOf(false) }
    var shotError by remember { mutableStateOf<String?>(null) }
    val shotHandedOff = remember { booleanArrayOf(false) }
    val latestPicked = rememberUpdatedState(pickedShot)
    val latestThumb = rememberUpdatedState(existingThumb)
    DisposableEffect(Unit) {
        onDispose {
            if (!shotHandedOff[0]) {
                latestPicked.value?.let { if (!it.isRecycled) runCatching { it.recycle() } }
            }
            latestThumb.value?.let { if (!it.isRecycled) runCatching { it.recycle() } }
        }
    }
    LaunchedEffect(existing?.id) {
        val uri = linkedShotUri ?: return@LaunchedEffect
        shotLoading = true
        val bmp = withContext(Dispatchers.IO) { RadiantShareSupport.loadBitmap(context, uri, 420) }
        existingThumb?.let { if (!it.isRecycled) runCatching { it.recycle() } }
        existingThumb = bmp
        shotLoading = false
    }
    val shotLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        shotError = null
        shotLoading = true
        shotAnalyzing = true
        shotAnalysis = null
        scope.launch {
            val (bmp, detectedTime) = withContext(Dispatchers.IO) {
                RadiantShareSupport.loadBitmap(context, uri.toString(), 2400) to
                    RadiantShotTime.readCaptureTime(context, uri)
            }
            if (bmp == null) {
                shotLoading = false
                shotAnalyzing = false
                shotError = "无法读取这张图片，请重选"
                return@launch
            }
            val analysis = analyzeRadiantScreenshot(bmp)
            shotLoading = false
            shotAnalyzing = false
            pickedShot?.let { if (!it.isRecycled) runCatching { it.recycle() } }
            pickedShot = bmp
            clearShotLink = false
            isRadiant = true
            syncRecordCapturedAt = false
            shotAnalysis = analysis
            radiantConfirmed = analysis?.radiant == true
            val now = System.currentTimeMillis()
            shotNowAt = now
            shotDetectedTime = detectedTime
            if (detectedTime != null) {
                shotCapturedAt = detectedTime
                shotTimeMode = RadiantShotTime.MODE_SHOT
            } else {
                shotCapturedAt = now
                shotTimeMode = RadiantShotTime.MODE_NOW
            }
            if (analysis == null) {
                shotError = "本地识别失败，请重选截图；也可以确认后仍按当前内容关联"
            } else {
                val recognized = analysis.species
                if (recognized != null) {
                    // 已有物种不自动覆盖，只有空选择或同一物种时才自动填入，避免 OCR 误读改错记录
                    val current = selected
                    if (current == null || current.id == recognized.id || current.name == recognized.name) {
                        selected = recognized
                        query = recognized.name
                        category = recognized.category
                        recognized.quality?.takeIf { it.isNotBlank() && it != Quality.UNKNOWN }?.let { quality = it }
                        focusManager.clearFocus()
                    }
                }
            }
        }
    }
    val fixedQuality = (selected ?: initialSpecies)?.quality?.takeIf { it.isNotBlank() && it != Quality.UNKNOWN }
    val trimmedQuery = query.trim()
    val searchActive = selected == null && trimmedQuery.isNotEmpty()
    val matches = remember(searchActive, trimmedQuery, allSpecies) {
        if (!searchActive) emptyList()
        else allSpecies.filter { s ->
            s.name.contains(trimmedQuery, ignoreCase = true) ||
                s.aliases.any { it.contains(trimmedQuery, ignoreCase = true) }
        }
    }
    val visibleMatches = matches.take(5)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                if (existing == null) "手动补记" else "编辑记录",
                fontSize = 19.sp,
                fontWeight = FontWeight.W800,
                fontFamily = tokens.titleFont,
            )
            Spacer(Modifier.height(12.dp))
            SearchBox(
                query = query,
                placeholder = "输入名称或别名，从图鉴选择",
                onQuery = {
                    query = it
                    if (it.trim() != selected?.name) selected = null
                },
                onClear = {
                    query = ""
                    selected = null
                },
                onSearch = { focusManager.clearFocus() },
            )
            if (selected != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(tileShape())
                        .background(tokens.primarySoft)
                        .border(1.dp, tokens.primary.copy(alpha = 0.28f), tileShape())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QualityCatalogIcon(
                        selected?.iconPath,
                        selected?.quality,
                        22.dp,
                        iconSize = 18.dp,
                        shape = RoundedCornerShape(7.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("已选图鉴物种", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                        Text(
                            "${selected?.name} · ${Quality.label(selected?.quality ?: Quality.UNKNOWN)}品质",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        "清除",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.primary,
                        modifier = Modifier
                            .pressClickable(pressedScale = 0.94f) {
                                query = ""
                                selected = null
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            } else if (searchActive) {
                Spacer(Modifier.height(8.dp))
                if (matches.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "匹配到 ${matches.size} 个图鉴物种",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.primary,
                        )
                        Spacer(Modifier.weight(1f))
                        Text("点选填入", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(6.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(tileShape())
                            .background(tokens.surface2)
                            .border(1.dp, tokens.primary.copy(alpha = 0.35f), tileShape()),
                    ) {
                        visibleMatches.forEach { s ->
                            SpeciesRow(s, onClick = {
                                selected = s
                                query = s.name
                                category = s.category
                                s.quality?.takeIf { it.isNotBlank() }?.let { quality = it }
                                focusManager.clearFocus()
                            })
                        }
                        if (matches.size > visibleMatches.size) {
                            Text(
                                "还有 ${matches.size - visibleMatches.size} 个匹配 · 继续输入缩小范围",
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(tileShape())
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline, tileShape())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text("没有匹配到图鉴物种", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "可直接点下方「保存」按“$trimmedQuery”补记；也可以换个关键词，或清空搜索重新选择。",
                            fontSize = 9.5.sp,
                            lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "清空搜索",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.primary,
                            modifier = Modifier
                                .pressClickable(pressedScale = 0.94f) {
                                    query = ""
                                    selected = null
                                }
                                .padding(vertical = 2.dp),
                        )
                    }
                }
            }
            if (selected == null) {
                Spacer(Modifier.height(14.dp))
                FieldLabel("类别")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Category.ALL.forEach { c ->
                        OptionChip(Category.label(c), category == c) { category = c }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel("品质")
            if (fixedQuality != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionChip(Quality.label(fixedQuality), true) {}
                    Text(
                        "品质随物种固定",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Quality.ALL.forEach { q ->
                        OptionChip(Quality.label(q), quality == q) { quality = q }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel("焕彩")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionChip("普通", !isRadiant) { isRadiant = false }
                OptionChip("焕彩", isRadiant) { isRadiant = true }
                Text(
                    "任意物种随机出现",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (existing != null || isRadiant) {
                Spacer(Modifier.height(14.dp))
                FieldLabel(if (existing == null) "焕彩留影（可选）" else "焕彩留影")
                val hasPicked = pickedShot != null
                val hasLinked = existing != null && linkedShotUri != null && !clearShotLink
                val preview = pickedShot ?: if (hasLinked) existingThumb else null
                val requiresShotConfirm = hasPicked && isRadiant && shotAnalysis?.radiant != true && !radiantConfirmed
                val recognizedSpecies = shotAnalysis?.species
                val recognizedNameText = recognizedSpecies?.name ?: shotAnalysis?.recognizedName?.takeIf { it.isNotBlank() }
                val speciesMismatch = selected != null && shotAnalysis != null &&
                    recognizedNameText != null && recognizedSpecies?.id != selected?.id &&
                    recognizedNameText != selected?.name
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressClickable(enabled = !shotLoading && !shotAnalyzing, pressedScale = 0.985f) {
                            shotLauncher.launch("image/*")
                        }
                        .clip(tileShape())
                        .background(tokens.surface2)
                        .border(1.dp, tokens.line.copy(alpha = 0.8f), tileShape())
                        .padding(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(tokens.surface)
                            .border(1.dp, tokens.line, RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (preview != null) {
                            Image(
                                bitmap = preview.asImageBitmap(),
                                contentDescription = "焕彩留影预览",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(11.dp)),
                            )
                        } else {
                            Icon(AppIcons.Sparkle, null, Modifier.size(20.dp), tint = tokens.muted.copy(alpha = 0.65f))
                        }
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                shotLoading -> "正在读取图片…"
                                shotAnalyzing -> "正在识别截图…"
                                hasPicked -> "已选择新截图 · OCR 已识别"
                                hasLinked -> "已关联留影"
                                existing == null -> "添加焕彩截图（可选）"
                                else -> "补充旧记录截图"
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.ink,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            when {
                                shotAnalyzing -> "按「录入焕彩收藏」同一流程识别物种与焕彩文案"
                                hasPicked -> "保存后写入相册，并关联到这条记录与物种图鉴"
                                hasLinked -> "可更换截图或解除关联（不会删除相册原图）"
                                existing == null -> "可选：从相册选择截图，自动走 OCR 识别、时间选择并关联到新记录"
                                else -> "记录缺少留影时可从相册选择截图，自动走截图 OCR 识别流程"
                            },
                            fontSize = 8.8.sp,
                            lineHeight = 13.sp,
                            color = tokens.muted,
                        )
                    }
                }
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier
                            .pressClickable(enabled = !shotLoading && !shotAnalyzing, pressedScale = 0.94f) {
                                shotLauncher.launch("image/*")
                            }
                            .clip(RoundedCornerShape(50))
                            .background(tokens.primarySoft)
                            .border(1.dp, tokens.primary.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            if (shotAnalyzing) "识别中…" else if (hasPicked || hasLinked) "更换截图" else "选择截图",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.primary,
                        )
                    }
                    if (hasPicked || hasLinked) {
                        Box(
                            Modifier
                                .pressClickable(enabled = !shotAnalyzing, pressedScale = 0.94f) {
                                    pickedShot?.let { if (!it.isRecycled) runCatching { it.recycle() } }
                                    pickedShot = null
                                    shotAnalysis = null
                                    radiantConfirmed = false
                                    shotDetectedTime = null
                                    shotTimeMode = RadiantShotTime.MODE_NOW
                                    shotCapturedAt = 0L
                                    syncRecordCapturedAt = false
                                    if (linkedShotUri != null) clearShotLink = true
                                    shotError = null
                                }
                                .clip(RoundedCornerShape(50))
                                .background(tokens.surface)
                                .border(1.dp, tokens.line, RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                if (existing == null) "移除截图" else "移除关联",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.muted,
                            )
                        }
                    }
                }
                if (hasPicked && !shotAnalyzing) {
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "留影时间",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.ink,
                    )
                    Spacer(Modifier.height(4.dp))
                    ShotTimeChooser(
                        detectedAt = shotDetectedTime,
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
                    if (existing != null && shotCapturedAt > 0L && shotCapturedAt != existing.capturedAt) {
                        Spacer(Modifier.height(7.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressClickable(pressedScale = 0.98f) { syncRecordCapturedAt = !syncRecordCapturedAt }
                                .clip(tileShape())
                                .background(tokens.surface2)
                                .border(1.dp, if (syncRecordCapturedAt) tokens.primary else tokens.line, tileShape())
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("同步更新记录捕获时间", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "保存时把记录时间改为 ${RadiantShotTime.formatTime(shotCapturedAt)}（原 ${RadiantShotTime.formatTime(existing.capturedAt)}）",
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
                                    .background(if (syncRecordCapturedAt) tokens.primary else tokens.line)
                                    .padding(2.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(18.dp)
                                        .align(if (syncRecordCapturedAt) Alignment.CenterEnd else Alignment.CenterStart)
                                        .clip(CircleShape)
                                        .background(tokens.surface),
                                )
                            }
                        }
                    }
                }
                if (shotAnalyzing) {
                    Spacer(Modifier.height(7.dp))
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
                shotAnalysis?.let { a ->
                    Spacer(Modifier.height(7.dp))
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
                                "OCR 识别：${recognizedNameText ?: "未识别到物种"}" +
                                    if (a.species != null) "（已填入）" else "",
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
                        if (speciesMismatch) {
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "OCR 识别为「$recognizedNameText」，当前保留「${selected?.name ?: ""}」",
                                    fontSize = 8.5.sp,
                                    lineHeight = 12.sp,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                )
                                if (recognizedSpecies != null) {
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        Modifier
                                            .pressClickable(pressedScale = 0.94f) {
                                                selected = recognizedSpecies
                                                query = recognizedSpecies.name
                                                category = recognizedSpecies.category
                                                recognizedSpecies.quality?.takeIf { it.isNotBlank() && it != Quality.UNKNOWN }?.let { quality = it }
                                                focusManager.clearFocus()
                                            }
                                            .clip(RoundedCornerShape(50))
                                            .background(tokens.primary)
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text("采用识别", fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
                                    }
                                }
                            }
                        }
                        if (a.uid != null) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (existing == null) "已读取右下角 UID（仍按当前档案保存）" else "已读取右下角 UID（本条记录仍写入原档案）",
                                fontSize = 8.sp,
                                color = tokens.muted,
                            )
                        }
                    }
                }
                if (requiresShotConfirm) {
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
                                if (shotAnalysis == null) "截图识别未完成" else "未检测到「焕彩」文案",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.ink,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "确认这只确实是焕彩个体后再保存；不确定时建议重选截图。",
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
                                if (radiantConfirmed) "已确认焕彩" else "确认按焕彩",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (radiantConfirmed) tokens.onPrimary else tokens.ink,
                            )
                        }
                    }
                }
                shotError?.let { message ->
                    Spacer(Modifier.height(5.dp))
                    Text(message, fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                }
                if (existing != null) {
                    Spacer(Modifier.height(14.dp))
                    FieldLabel("备注")
                    val noteShape = fieldShape()
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(noteShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline, noteShape)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (note.isEmpty()) {
                            Text("补充说明（可选，最多 80 字）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BasicTextField(
                            value = note,
                            onValueChange = { note = it.take(80) },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel("数量")
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepperButton("−") { if (quantity > 1) quantity-- }
                Text(
                    quantity.toString(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.W800,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                StepperButton("+") { if (quantity < 999) quantity++ }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(46.dp)
                        .pressClickable(pressedScale = 0.97f, onClick = onDismiss)
                        .clip(buttonShape())
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", fontSize = 14.sp, fontWeight = FontWeight.W700, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val shotNeedsConfirm = pickedShot != null && isRadiant &&
                    shotAnalysis?.radiant != true && !radiantConfirmed
                val canSave = (selected != null || query.trim().length >= 2) &&
                    !shotLoading && !shotAnalyzing && !shotNeedsConfirm
                Box(
                    Modifier
                        .weight(2f)
                        .height(46.dp)
                        .pressClickable(
                            enabled = canSave,
                            pressedScale = 0.97f,
                        ) {
                            val shotToSave = if (isRadiant) pickedShot else null
                            if (shotToSave != null) {
                                shotHandedOff[0] = true
                            } else {
                                pickedShot?.let { if (!it.isRecycled) runCatching { it.recycle() } }
                            }
                            pickedShot = null
                            onSave(
                                selected,
                                selected?.name ?: query.trim(),
                                selected?.category ?: category,
                                fixedQuality ?: quality,
                                quantity,
                                isRadiant,
                                RecordSheetExtra(
                                    note = if (existing != null) note.trim().take(80).ifBlank { null } else null,
                                    shotBitmap = shotToSave,
                                    clearShotLink = clearShotLink && shotToSave == null,
                                    shotAnalysis = if (shotToSave != null) shotAnalysis else null,
                                    shotCapturedAt = if (shotToSave != null) {
                                        shotCapturedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                                    } else null,
                                    syncRecordCapturedAt = syncRecordCapturedAt,
                                ),
                            )
                        }
                        .clip(buttonShape())
                        .background(if (canSave) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        when {
                            shotAnalyzing -> "识别中…"
                            shotNeedsConfirm -> "先确认焕彩"
                            else -> "保存"
                        },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.W800,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchBox(
    query: String,
    placeholder: String,
    onQuery: (String) -> Unit,
    onClear: () -> Unit = { onQuery("") },
    onSearch: () -> Unit = {},
) {
    val shape = fieldShape()
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Search, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.size(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(placeholder, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                Modifier
                    .size(24.dp)
                    .pressClickable(pressedScale = 0.9f, onClick = onClear)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Close, null, Modifier.size(11.dp), tint = tokens.muted)
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.W700, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .pressClickable(pressedScale = 0.94f, onClick = onClick)
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) tokens.primary
                else MaterialTheme.colorScheme.surfaceVariant,
            )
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
private fun StepperButton(symbol: String, onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .size(36.dp)
            .pressClickable(pressedScale = 0.92f, onClick = onClick)
            .clip(tileShape())
            .background(tokens.primarySoft),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 16.sp, fontWeight = FontWeight.W800, color = tokens.primary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeciesPickerDialog(onDismiss: () -> Unit, onPick: (Species) -> Unit) {
    val allSpecies = rememberSpeciesList()
    val focusManager = LocalFocusManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var query by remember { mutableStateOf("") }
    val matches = remember(query, allSpecies) {
        val q = query.trim()
        if (q.isEmpty()) emptyList()
        else allSpecies.filter { s ->
            s.name.contains(q, ignoreCase = true) || s.aliases.any { it.contains(q, ignoreCase = true) }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text("关联图鉴物种", fontSize = 19.sp, fontWeight = FontWeight.W800, fontFamily = LocalDiaryTokens.current.titleFont)
            Spacer(Modifier.height(12.dp))
            SearchBox(
                query = query,
                placeholder = "搜索名称或别名",
                onQuery = { query = it },
                onClear = { query = "" },
                onSearch = { focusManager.clearFocus() },
            )
            Spacer(Modifier.height(8.dp))
            if (matches.isEmpty()) {
                Text(
                    if (query.isBlank()) "输入名称搜索图鉴" else "没有匹配的物种",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "匹配到 ${matches.size} 个物种",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = LocalDiaryTokens.current.primary,
                    )
                    Spacer(Modifier.weight(1f))
                    Text("点击选择", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(6.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = if (imeOpen) 200.dp else 300.dp)) {
                    items(matches, key = { it.id }) { s ->
                        SpeciesRow(s, onClick = {
                            focusManager.clearFocus()
                            onPick(s)
                        })
                    }
                }
            }
        }
    }
}

internal suspend fun saveManualRecordWithExtra(
    context: Context,
    harvest: HarvestRepository,
    species: Species?,
    name: String,
    category: String,
    quality: String,
    quantity: Int,
    isRadiant: Boolean,
    extra: RecordSheetExtra,
    now: Long = System.currentTimeMillis(),
): String {
    val shotBmp = extra.shotBitmap
    try {
        val useShot = isRadiant && shotBmp != null
        val capturedAt = if (useShot) (extra.shotCapturedAt ?: now) else now
        val eventId = harvest.addManualEvent(
            species = species,
            nameSnapshot = name,
            category = category,
            quantity = quantity,
            quality = quality,
            capturedAt = capturedAt,
            isRadiant = isRadiant,
            note = extra.note,
        )
        if (shotBmp == null || !useShot) return eventId
        val savedOk = withContext(Dispatchers.IO) {
            val accountHash = ServiceLocator.accounts.activeAccount
            val shotAt = extra.shotCapturedAt ?: now
            val saved = RadiantSupport.saveScreenshotShot(
                context = context,
                bitmap = shotBmp,
                name = name,
                speciesId = species?.id,
                capturedAt = shotAt,
                accountHash = accountHash,
                fileStampAt = System.currentTimeMillis(),
            )
            if (saved != null) {
                RadiantSupport.updateShot(context, saved.copy(eventId = eventId))
                val event = harvest.eventById(eventId)
                if (event != null) {
                    val obj = runCatching { JSONObject(event.evidenceJson ?: "{}") }.getOrNull() ?: JSONObject()
                    obj.put("source", "manual-entry-ocr")
                    obj.put("radiant", true)
                    obj.put("radiantShotUri", saved.uri)
                    obj.put("radiantShotFileName", saved.fileName)
                    obj.put("radiantShotAt", saved.capturedAt)
                    obj.put("radiantShotSource", "manual-add-ocr")
                    extra.shotAnalysis?.let { a ->
                        obj.put("radiantCue", a.radiant)
                        obj.put("radiantConfirmed", true)
                        obj.put("radiantRecognizedName", a.recognizedName ?: "")
                        obj.put("quote", RadiantQuote.resolve(name, a.rawLines, a.recognizedName))
                        if (a.rawLines.isNotEmpty()) obj.put("texts", JSONArray(a.rawLines))
                    }
                    harvest.updateEvent(event.copy(evidenceJson = obj.toString()), origin = "manual-add-ocr")
                }
            }
            saved != null
        }
        if (!savedOk) {
            Toast.makeText(context.applicationContext, "记录已保存，但留影写入相册失败", Toast.LENGTH_SHORT).show()
        }
        return eventId
    } finally {
        if (shotBmp != null && !shotBmp.isRecycled) runCatching { shotBmp.recycle() }
    }
}
