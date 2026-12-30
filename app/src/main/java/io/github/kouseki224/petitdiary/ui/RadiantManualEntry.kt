package io.github.kouseki224.petitdiary.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kouseki224.petitdiary.data.AccountUidReader
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.EventStatus
import io.github.kouseki224.petitdiary.data.HarvestEventEntity
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.recognition.ManualRadiantAnalysis
import io.github.kouseki224.petitdiary.recognition.ManualRadiantAnalyzer
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.CatalogIcon
import io.github.kouseki224.petitdiary.ui.components.RadiantBadge
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.components.rememberSpeciesList
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.fieldShape
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.RadiantQuote
import io.github.kouseki224.petitdiary.util.RadiantSupport
import io.github.kouseki224.petitdiary.util.RadiantShareSupport
import io.github.kouseki224.petitdiary.util.RadiantShot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

private enum class RadiantEntryStep { SOURCE, PICK_SPECIES, CONFIRM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RadiantManualEntrySheet(
    onDismiss: () -> Unit,
    onSaved: (Species) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = LocalDiaryTokens.current
    val catalog = ServiceLocator.catalog
    val harvest = ServiceLocator.harvest
    val accounts = ServiceLocator.accounts
    val allSpecies = rememberSpeciesList()
    val activeAccount by accounts.activeAccountFlow.collectAsStateWithLifecycle()
    val knownAccounts by accounts.knownAccountsFlow.collectAsStateWithLifecycle()
    val profileVersion by accounts.profileVersionFlow.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var step by remember { mutableStateOf(RadiantEntryStep.SOURCE) }
    var pickerReturn by remember { mutableStateOf(RadiantEntryStep.SOURCE) }
    var entryMode by remember { mutableStateOf("shot") }
    var selectedSpecies by remember { mutableStateOf<Species?>(null) }
    var screenshot by remember { mutableStateOf<Bitmap?>(null) }
    var analysis by remember { mutableStateOf<ManualRadiantAnalysis?>(null) }
    var analyzing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var capturedAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var nowAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var shotDetectedTime by remember { mutableStateOf<Long?>(null) }
    var shotTimeMode by remember { mutableStateOf(RadiantShotTime.MODE_NOW) }
    var bindableRecords by remember { mutableStateOf<List<HarvestEventEntity>>(emptyList()) }
    var boundEventId by remember { mutableStateOf<String?>(null) }
    var syncBoundRecordTime by remember { mutableStateOf(false) }
    var quantity by remember { mutableIntStateOf(1) }
    var note by remember { mutableStateOf("") }
    var detectedUid by remember { mutableStateOf<String?>(null) }
    var forceCurrentAccount by remember { mutableStateOf(false) }
    var uidManual by remember { mutableStateOf(false) }
    var radiantConfirmed by remember { mutableStateOf(false) }
    var showUidDialog by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var pickerCategory by remember { mutableStateOf("all") }
    val latestScreenshot = rememberUpdatedState(screenshot)
    DisposableEffect(Unit) {
        onDispose {
            latestScreenshot.value?.let { bmp -> if (!bmp.isRecycled) runCatching { bmp.recycle() } }
        }
    }

    val screenshotLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        analyzing = true
        error = null
        scope.launch {
            val (loaded, detectedTime) = withContext(Dispatchers.IO) {
                RadiantShareSupport.loadBitmap(context, uri.toString(), 2600) to
                    RadiantShotTime.readCaptureTime(context, uri)
            }
            if (loaded == null) {
                analyzing = false
                error = "无法读取这张图片，请重选截图，或改用「直接选择物种」"
                return@launch
            }
            val result = try {
                withContext(Dispatchers.IO) {
                    ManualRadiantAnalyzer.analyze(
                        bitmap = loaded,
                        engine = ServiceLocator.engine,
                        catalog = catalog,
                        region = ServiceLocator.settings.region,
                        knownUids = accounts.knownUids(),
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (!loaded.isRecycled) runCatching { loaded.recycle() }
                throw e
            } catch (_: Throwable) {
                null
            }
            if (result == null) {
                if (!loaded.isRecycled) runCatching { loaded.recycle() }
                analyzing = false
                error = "本地识别失败，请重试、重选截图或直接选择物种"
                return@launch
            }
            screenshot?.let { if (!it.isRecycled) runCatching { it.recycle() } }
            screenshot = loaded
            analysis = result
            detectedUid = result.uid
            selectedSpecies = result.species
            entryMode = "shot"
            val now = System.currentTimeMillis()
            nowAt = now
            shotDetectedTime = detectedTime
            if (detectedTime != null) {
                capturedAt = detectedTime
                shotTimeMode = RadiantShotTime.MODE_SHOT
            } else {
                capturedAt = now
                shotTimeMode = RadiantShotTime.MODE_NOW
            }
            forceCurrentAccount = false
            uidManual = false
            radiantConfirmed = false
            analyzing = false
            step = RadiantEntryStep.CONFIRM
        }
    }

    val detectedUidValid = detectedUid?.takeIf { AccountUidReader.isValidUid(it) }
    val uidAccountHash = detectedUidValid?.let { accounts.hashOf(it) }
        ?.takeIf { it != AccountUidReader.DEFAULT_ACCOUNT }
    val uidAccountKnown = uidAccountHash != null &&
        (uidAccountHash == activeAccount || knownAccounts.contains(uidAccountHash))
    val useUidAccount = detectedUidValid != null && uidAccountHash != null && !forceCurrentAccount
    val effectiveTargetHash = if (useUidAccount) uidAccountHash else activeAccount
    val targetIsNewProfile = useUidAccount && !uidAccountKnown
    val targetKnownForDisplay = effectiveTargetHash == activeAccount || knownAccounts.contains(effectiveTargetHash)
    val targetName = remember(effectiveTargetHash, targetKnownForDisplay, targetIsNewProfile, activeAccount, profileVersion) {
        when {
            targetKnownForDisplay -> accounts.accountDisplay(effectiveTargetHash).name
            targetIsNewProfile -> "新档案"
            else -> "默认档案"
        }
    }
    val targetUidRaw: String = if (useUidAccount) detectedUidValid.orEmpty() else accounts.uidOf(activeAccount)
    val targetUidText = remember(targetUidRaw, effectiveTargetHash, detectedUidValid, profileVersion) {
        targetUidRaw.takeIf { it.isNotBlank() }?.let { "UID ${maskUidText(it)}" } ?: ""
    }
    val targetExtra = targetUidText.takeIf { it.isNotBlank() && !targetName.startsWith("UID") }
    val targetHint = when {
        targetIsNewProfile -> "未找到对应档案，保存时新建并切换"
        useUidAccount && effectiveTargetHash != activeAccount -> "保存后切换到该档案"
        forceCurrentAccount && detectedUidValid != null && uidAccountHash != null && uidAccountHash != activeAccount ->
            "按当前档案保存，不切换账号"
        else -> null
    }
    val showAccountChoice = detectedUidValid != null && uidAccountHash != null && uidAccountHash != activeAccount

    LaunchedEffect(step, selectedSpecies?.id, effectiveTargetHash) {
        if (step == RadiantEntryStep.CONFIRM && selectedSpecies != null) {
            val list = runCatching {
                harvest.eventsBySpecies(selectedSpecies!!.id, effectiveTargetHash)
            }.getOrDefault(emptyList())
                .filter { it.status == EventStatus.CONFIRMED }
                .sortedByDescending { it.capturedAt }
            bindableRecords = list
            if (list.none { it.id == boundEventId }) boundEventId = null
        } else {
            bindableRecords = emptyList()
            boundEventId = null
        }
    }

    fun openSpeciesPicker(returnTo: RadiantEntryStep, initialQuery: String = "") {
        if (saving || analyzing) return
        pickerReturn = returnTo
        query = initialQuery
        pickerCategory = "all"
        step = RadiantEntryStep.PICK_SPECIES
    }

    fun reselectShot() {
        if (!saving && !analyzing) screenshotLauncher.launch("image/*")
    }

    fun openUidDialog() {
        if (!saving && !analyzing) showUidDialog = true
    }

    fun applyManualUid(raw: String) {
        detectedUid = raw
        uidManual = true
        forceCurrentAccount = false
    }

    fun pickDateTime() {
        val cal = Calendar.getInstance().apply { timeInMillis = capturedAt }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val picked = Calendar.getInstance().apply {
                    set(year, month, day, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), 0)
                    set(Calendar.MILLISECOND, 0)
                }
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        picked.set(Calendar.HOUR_OF_DAY, hour)
                        picked.set(Calendar.MINUTE, minute)
                        capturedAt = picked.timeInMillis
                        shotTimeMode = RadiantShotTime.MODE_CUSTOM
                    },
                    picked.get(Calendar.HOUR_OF_DAY),
                    picked.get(Calendar.MINUTE),
                    true,
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH),
        ).show()
    }

    fun saveEntry() {
        val sp = selectedSpecies ?: return
        if (analyzing) return
        if (entryMode == "shot" && analysis?.radiant != true && !radiantConfirmed) {
            error = "未检测到焕彩文案，请先确认按焕彩收录或重选截图"
            return
        }
        if (saving) return
        saving = true
        error = null
        val targetHash = effectiveTargetHash
        val newProfile = targetIsNewProfile
        val uidToBind = if (useUidAccount) detectedUidValid else null
        val recognizedRaw = analysis?.recognizedName?.takeIf { it.isNotBlank() }
        val recognizedMismatch = entryMode == "shot" && recognizedRaw != null &&
            recognizedRaw != sp.name && catalog.exactMatch(recognizedRaw)?.id != sp.id
        val quoteText = if (recognizedMismatch) {
            RadiantQuote.fallback(sp.name)
        } else {
            RadiantQuote.resolve(sp.name, analysis?.rawLines.orEmpty(), recognizedRaw)
        }
        val bound = bindableRecords.firstOrNull { it.id == boundEventId && it.status == EventStatus.CONFIRMED }
        val saveTargetHash = bound?.accountHash ?: targetHash
        val manualEvidence = JSONObject().apply {
            put("source", "manual-entry")
            put("detectSource", analysis?.source ?: "manual-species")
            put("radiant", true)
            put("radiantCue", analysis?.radiant == true)
            put("radiantConfirmed", if (entryMode == "shot" && analysis?.radiant != true) radiantConfirmed else true)
            put("recognizedName", analysis?.recognizedName ?: "")
            put("quote", quoteText)
            put("uid", detectedUidValid ?: "")
            put(
                "uidSource",
                when {
                    detectedUidValid == null -> "none"
                    uidManual -> "manual"
                    else -> "ocr"
                },
            )
            put(
                "targetAccount",
                when {
                    !useUidAccount -> "current"
                    newProfile -> "uid-new"
                    else -> "uid"
                },
            )
            put("texts", JSONArray(analysis?.rawLines ?: emptyList<String>()))
        }
        val evidence = if (bound != null) {
            val merged = runCatching { JSONObject(bound.evidenceJson ?: "{}") }.getOrNull() ?: JSONObject()
            merged.put("bindSource", "manual-radiant-bind")
            val keys = manualEvidence.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                merged.put(key, manualEvidence.get(key))
            }
            merged
        } else {
            manualEvidence
        }.toString()
        val noteClean = note.trim().take(100).ifBlank { null }
        val shotBmp = if (entryMode == "shot") screenshot else null
        val qty = quantity
        val ts = capturedAt
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    var savedShot: RadiantShot? = null
                    if (shotBmp != null) {
                        val copy = shotBmp.copy(Bitmap.Config.ARGB_8888, false)
                        if (copy != null) {
                            try {
                                savedShot = RadiantSupport.saveScreenshotShot(
                                    context = context,
                                    bitmap = copy,
                                    name = sp.name,
                                    speciesId = sp.id,
                                    capturedAt = ts,
                                    accountHash = saveTargetHash,
                                    fileStampAt = System.currentTimeMillis(),
                                )
                            } finally {
                                runCatching { copy.recycle() }
                            }
                        }
                    }
                    if (shotBmp != null && savedShot == null) {
                        throw IllegalStateException("截图保存失败，请重试")
                    }
                    val finalEvidence = if (savedShot != null) {
                        val obj = runCatching { JSONObject(evidence) }.getOrNull() ?: JSONObject()
                        obj.put("radiantShotUri", savedShot.uri)
                        obj.put("radiantShotFileName", savedShot.fileName)
                        obj.put("radiantShotAt", ts)
                        obj.put("radiantShotSource", if (bound != null) "manual-bind-ocr" else "manual-entry-ocr")
                        if (noteClean != null) obj.put("radiantShotNote", noteClean) else obj.remove("radiantShotNote")
                        obj.toString()
                    } else {
                        evidence
                    }
                    if (bound != null) {
                        val shotNow = savedShot
                        if (shotNow != null) {
                            val oldUri = eventLinkedShotUri(bound)
                            if (oldUri != null && oldUri != shotNow.uri) {
                                RadiantSupport.clearEventIdByUri(context, oldUri)
                            }
                            RadiantSupport.detachShotsFromEvent(context, bound.id, exceptUri = shotNow.uri)
                        }
                        harvest.updateEvent(
                            bound.copy(
                                capturedAt = if (syncBoundRecordTime) ts else bound.capturedAt,
                                isRadiant = true,
                                note = noteClean ?: bound.note,
                                evidenceJson = finalEvidence,
                            ),
                            origin = "manual-radiant-bind",
                        )
                        val shotNote = noteClean ?: bound.note.orEmpty()
                        shotNow?.let { RadiantSupport.updateShot(context, it.copy(eventId = bound.id, note = shotNote)) }
                    } else {
                        val newId = harvest.addManualEvent(
                            species = sp,
                            nameSnapshot = sp.name,
                            category = sp.category,
                            quantity = qty,
                            quality = sp.quality ?: Quality.UNKNOWN,
                            capturedAt = ts,
                            isRadiant = true,
                            note = noteClean,
                            evidenceJson = finalEvidence,
                            accountHashOverride = saveTargetHash,
                        )
                        val note = noteClean.orEmpty()
                        savedShot?.let { RadiantSupport.updateShot(context, it.copy(eventId = newId, note = note)) }
                    }
                }
            }.onSuccess {
                if (bound == null && saveTargetHash != AccountUidReader.DEFAULT_ACCOUNT && uidToBind != null) {
                    accounts.remember(saveTargetHash)
                    accounts.setUid(saveTargetHash, uidToBind)
                }
                if (saveTargetHash != accounts.activeAccount) accounts.setActive(saveTargetHash)
                saving = false
                val qtyText = if (bound != null) " · 已关联记录" else if (qty > 1) " ×$qty" else ""
                val profileNote = if (bound == null && newProfile) " · 新档案" else ""
                Toast.makeText(context, "已加入万象橱窗 · ${sp.name}$qtyText$profileNote", Toast.LENGTH_SHORT).show()
                onSaved(sp)
            }.onFailure { e ->
                saving = false
                error = "保存失败：${e.message ?: "请重试"}"
            }
        }
    }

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
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 2.dp, bottom = 16.dp),
        ) {
            when (step) {
                RadiantEntryStep.SOURCE -> {
                    EntryHeader(
                        title = "录入焕彩收藏",
                        subtitle = "截图只在本机识别与保存，不上传。",
                        onClose = { if (!saving) onDismiss() },
                    )
                    Spacer(Modifier.height(10.dp))
                    SourceShotCard(
                        analyzing = analyzing,
                        onClick = { if (!saving && !analyzing) screenshotLauncher.launch("image/*") },
                    )
                    Spacer(Modifier.height(10.dp))
                    FeatureHintRow()
                    Spacer(Modifier.height(10.dp))
                    SourceAltCard(
                        title = "直接选择物种",
                        subtitle = "没有截图，或截图识别不成功时，搜索图鉴物种手动登记。",
                        onClick = {
                            entryMode = "species"
                            analysis = null
                            detectedUid = null
                            selectedSpecies = null
                            screenshot?.let { old -> if (!old.isRecycled) runCatching { old.recycle() } }
                            screenshot = null
                            forceCurrentAccount = false
                            uidManual = false
                            radiantConfirmed = false
                            capturedAt = System.currentTimeMillis()
                            openSpeciesPicker(RadiantEntryStep.SOURCE)
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    NoteBox("保存后会计入当前档案的收获记录（来源：手动）与焕彩次数；不想改统计的话，可在物种详情里只补留影。")
                    error?.let { msg ->
                        Spacer(Modifier.height(8.dp))
                        Text(msg, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                    }
                }

                RadiantEntryStep.PICK_SPECIES -> {
                    EntryHeader(
                        title = "选择物种",
                        subtitle = "搜索或筛选图鉴物种",
                        onBack = {
                            step = pickerReturn
                            error = null
                        },
                        onClose = { if (!saving) onDismiss() },
                    )
                    Spacer(Modifier.height(10.dp))
                    SpeciesSearchField(query = query, onQuery = { query = it })
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val options = listOf("all" to "全部") + Category.ALL.map { it to Category.label(it) }
                        options.forEach { (key, label) ->
                            val on = pickerCategory == key
                            Box(
                                Modifier
                                    .pressClickable(pressedScale = 0.94f) { pickerCategory = key }
                                    .clip(pillShape())
                                    .background(if (on) tokens.primary else tokens.surface2)
                                    .border(1.dp, if (on) tokens.primary else tokens.line, pillShape())
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    label,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (on) tokens.onPrimary else tokens.muted,
                                )
                            }
                        }
                    }
                    val list = remember(allSpecies, pickerCategory, query) {
                        val q = query.trim()
                        allSpecies.filter { s ->
                            (pickerCategory == "all" || s.category == pickerCategory) && (
                                q.isEmpty() || s.name.contains(q, ignoreCase = true) ||
                                    s.aliases.any { it.contains(q, ignoreCase = true) } ||
                                    s.location?.contains(q, ignoreCase = true) == true ||
                                    s.season?.contains(q, ignoreCase = true) == true
                                )
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("共 ${list.size} 种", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                        Spacer(Modifier.weight(1f))
                        Text("点击物种立即选择", fontSize = 9.5.sp, color = tokens.muted)
                    }
                    Spacer(Modifier.height(5.dp))
                    if (list.isEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().height(200.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text("没有找到匹配的物种", fontSize = 12.sp, color = tokens.muted)
                            if (query.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                ActionText("清空搜索词，查看全部物种", onClick = { query = "" })
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.fillMaxWidth().height(380.dp),
                            contentPadding = PaddingValues(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(list, key = { _, s -> s.id }) { _, species ->
                                val selected = species.id == selectedSpecies?.id
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .pressClickable(pressedScale = 0.94f) {
                                            selectedSpecies = species
                                            step = RadiantEntryStep.CONFIRM
                                        }
                                        .padding(vertical = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(if (selected) tokens.primarySoft else tokens.surface2)
                                            .border(
                                                if (selected) 2.dp else 1.dp,
                                                if (selected) tokens.primary else tokens.line.copy(alpha = 0.7f),
                                                RoundedCornerShape(18.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CatalogIcon(species.iconPath, 58.dp, bare = true)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        species.name,
                                        fontSize = 9.5.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (selected) tokens.primary else tokens.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        "${Category.label(species.category)} · ${Quality.label(species.quality ?: Quality.UNKNOWN)}",
                                        fontSize = 8.sp,
                                        color = tokens.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }

                RadiantEntryStep.CONFIRM -> {
                    val shotAnalysis = analysis
                    val recognized = shotAnalysis?.recognizedName?.takeIf { it.isNotBlank() }
                    val selected = selectedSpecies
                    val isShot = entryMode == "shot"
                    val speciesMismatch = isShot && selected != null && recognized != null &&
                        recognized != selected.name && catalog.exactMatch(recognized)?.id != selected.id
                    val radiantNeedsConfirm = isShot && shotAnalysis?.radiant != true
                    val canSaveNow = selected != null && (!radiantNeedsConfirm || radiantConfirmed) && !saving && !analyzing
                    val confirmSubtitle = when {
                        !isShot -> "已选择手动登记，可继续修改物种、档案和时间。"
                        selected == null -> "截图识别没有完成，请核对大图并手动选择物种。"
                        radiantNeedsConfirm -> "请核对截图与识别结果，确认焕彩标记后再保存。"
                        else -> "已从截图识别到物种和焕彩标记，核对下方截图与识别结果后保存。"
                    }
                    EntryHeader(
                        title = "确认焕彩收录",
                        subtitle = confirmSubtitle,
                        onBack = {
                            error = null
                            step = RadiantEntryStep.SOURCE
                        },
                        onClose = { if (!saving) onDismiss() },
                    )
                    Spacer(Modifier.height(10.dp))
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
                            Text("正在识别新截图，请稍候…", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (isShot && screenshot != null) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(172.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF1C4F5A))
                                .border(1.dp, tokens.purple.copy(alpha = 0.24f), RoundedCornerShape(18.dp)),
                        ) {
                            ShotPreviewCanvas(
                                bitmap = screenshot!!,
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
                            if (detectedUidValid != null) {
                                Text(
                                    "UID ${maskUidText(detectedUidValid)}${if (uidManual) " · 手填" else ""}",
                                    fontSize = 7.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0x66000000))
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            ActionText("重选截图", onClick = { reselectShot() })
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (selected != null) {
                        val cardQuote = if (speciesMismatch) {
                            RadiantQuote.fallback(selected.name)
                        } else {
                            RadiantQuote.resolve(
                                selected.name,
                                shotAnalysis?.rawLines.orEmpty(),
                                shotAnalysis?.recognizedName,
                            )
                        }
                        RecognitionResultCard(
                            selected = selected,
                            isShot = isShot,
                            analysis = shotAnalysis,
                            quote = cardQuote,
                            speciesMismatch = speciesMismatch,
                            recognized = recognized,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (speciesMismatch) {
                            NoteBox("OCR 识别为「$recognized」，当前匹配「${selected.name}」；如不对请点下方「换物种」。")
                            Spacer(Modifier.height(8.dp))
                        }
                    } else {
                        if (isShot) {
                            val hasRaw = !shotAnalysis?.rawLines.isNullOrEmpty()
                            val failureBody = when {
                                recognized != null -> "可能 OCR 把名字读错了，或图鉴未收录该名称。可直接搜索修正，或从图鉴里手动选择。"
                                hasRaw -> "读到了一些文字，但没能确定物种或焕彩。可能截图区域不完整或画面被遮挡；可重选截图，或手动选择物种。"
                                else -> "没能从这张截图里识别到物种或焕彩文案。请确认选的是游戏捕获/对话截图，也可以重选截图或手动选择物种。"
                            }
                            WarningActionBox(
                                title = if (recognized != null) "识别到「$recognized」，但没匹配到图鉴物种" else "截图识别未成功",
                                body = failureBody,
                                primaryLabel = "搜索并手动选择物种",
                                onPrimary = { openSpeciesPicker(RadiantEntryStep.CONFIRM, recognized ?: "") },
                                secondaryLabel = "重选截图",
                                onSecondary = { reselectShot() },
                            )
                            Spacer(Modifier.height(8.dp))
                        } else {
                            WarningActionBox(
                                title = "还没有确定物种",
                                body = "从图鉴里搜索并选择这只物种后，才能保存到万象橱窗。",
                                primaryLabel = "选择物种",
                                onPrimary = { openSpeciesPicker(RadiantEntryStep.CONFIRM) },
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    if (selected != null) {
                        val boundRecord = bindableRecords.firstOrNull { it.id == boundEventId }
                        Spacer(Modifier.height(9.dp))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcons.Flag, null, Modifier.size(12.dp), tint = tokens.purple)
                            Spacer(Modifier.width(5.dp))
                            Text("绑定已有记录（可选）", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                            Spacer(Modifier.weight(1f))
                            Text(
                                if (bindableRecords.isEmpty()) "暂无同物种记录" else "共 ${bindableRecords.size} 条可选",
                                fontSize = 8.5.sp,
                                color = tokens.muted,
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        if (bindableRecords.isEmpty()) {
                            NoteBox("未找到同物种的已确认记录；保存时会新建一条手动焕彩记录。")
                        } else {
                            val refTime = if (isShot) capturedAt else null
                            val recommendedId = if (refTime != null) {
                                bindableRecords.minByOrNull { kotlin.math.abs(it.capturedAt - refTime) }?.id
                            } else null
                            RecordBindingList(
                                records = bindableRecords,
                                selectedId = boundEventId,
                                allowNew = true,
                                newLabel = "新建一条手动焕彩记录",
                                newSubtitle = "不改动已有历史记录，单独新增一条",
                                maxShown = 6,
                                onSelect = {
                                    boundEventId = it
                                    syncBoundRecordTime = false
                                },
                                referenceTime = refTime,
                                recommendedId = recommendedId,
                            )
                            if (boundRecord != null) {
                                Spacer(Modifier.height(5.dp))
                                val oldUri = eventLinkedShotUri(boundRecord)
                                if (oldUri != null) {
                                    NoteBox("所选记录已关联一张留影，保存后会改为关联本次截图；原留影仍保留在留影列表和相册中。")
                                    Spacer(Modifier.height(5.dp))
                                }
                                if (isShot && capturedAt != boundRecord.capturedAt) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .pressClickable(pressedScale = 0.98f) { syncBoundRecordTime = !syncBoundRecordTime }
                                            .clip(tileShape())
                                            .background(tokens.surface2)
                                            .border(1.dp, if (syncBoundRecordTime) tokens.primary else tokens.line, tileShape())
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("同步更新记录捕获时间", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                "保存时把记录时间改为 ${RadiantShotTime.formatTime(capturedAt)}（原 ${RadiantShotTime.formatTime(boundRecord.capturedAt)}）",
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
                                                .background(if (syncBoundRecordTime) tokens.primary else tokens.line)
                                                .padding(2.dp),
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(18.dp)
                                                    .align(if (syncBoundRecordTime) Alignment.CenterEnd else Alignment.CenterStart)
                                                    .clip(CircleShape)
                                                    .background(tokens.surface),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(5.dp))
                                }
                                NoteBox(
                                    if (syncBoundRecordTime) {
                                        "将补充到所选历史记录：更新焕彩标记/留影/备注，并把记录捕获时间改为上方时间；不再新建重复记录。"
                                    } else {
                                        "将补充到所选历史记录：保留它的捕获时间，更新焕彩标记/留影/备注；不再新建重复记录。"
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (selected != null && radiantNeedsConfirm) {
                        WarningActionBox(
                            title = "未检测到「焕彩」文案",
                            body = "可能是文案被遮挡、动画还没播完或 OCR 失败。确认这只确实是焕彩个体后再保存；如果不确定，建议重选截图。",
                            primaryLabel = if (radiantConfirmed) "已确认按焕彩收录" else "确认仍按焕彩收录",
                            primaryActive = radiantConfirmed,
                            onPrimary = { radiantConfirmed = !radiantConfirmed },
                            secondaryLabel = "重选截图",
                            onSecondary = { reselectShot() },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (!isShot) {
                        NoteBox("未使用截图：手动选择物种后直接按焕彩收录，不写入留影。")
                        Spacer(Modifier.height(8.dp))
                    }

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(tileShape())
                            .background(tokens.surface)
                            .border(1.dp, tokens.line, tileShape())
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                    ) {
                        FieldRow(
                            label = "写入档案",
                            value = targetName,
                            extra = targetExtra,
                            hint = targetHint,
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (showAccountChoice) {
                                ChoicePill(
                                    label = if (uidAccountKnown) "写入 UID 档案" else "新建档案",
                                    selected = !forceCurrentAccount,
                                    onClick = { forceCurrentAccount = false },
                                )
                                ChoicePill(
                                    label = "写入当前档案",
                                    selected = forceCurrentAccount,
                                    onClick = { forceCurrentAccount = true },
                                )
                                Spacer(Modifier.weight(1f))
                                ActionText("修改 UID", onClick = { openUidDialog() })
                            } else if (detectedUidValid != null) {
                                Text(
                                    if (uidAccountHash == activeAccount) "已按 UID 匹配当前档案" else "已按 UID 匹配档案",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.muted,
                                )
                                Spacer(Modifier.weight(1f))
                                ActionText("修改 UID", onClick = { openUidDialog() })
                            } else {
                                Text("未识别到 UID", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                                Spacer(Modifier.weight(1f))
                                ActionText("填写 UID", onClick = { openUidDialog() })
                            }
                        }
                        FieldDivider(tokens.line)
                        val boundForForm = bindableRecords.firstOrNull { it.id == boundEventId }
                        FieldRow(
                            label = if (boundForForm != null) "留影时间" else "捕获时间",
                            value = formatRadiantShareTime(capturedAt, "MM-dd HH:mm"),
                            onClick = { pickDateTime() },
                        )
                        if (isShot) {
                            Column(
                                Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 9.dp),
                            ) {
                                Text("时间来源", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                                Spacer(Modifier.height(6.dp))
                                ShotTimeChooser(
                                    detectedAt = shotDetectedTime,
                                    mode = shotTimeMode,
                                    nowAt = nowAt,
                                    selectedAt = capturedAt,
                                    onUseShot = { ts ->
                                        capturedAt = ts
                                        shotTimeMode = RadiantShotTime.MODE_SHOT
                                    },
                                    onUseNow = {
                                        val now = System.currentTimeMillis()
                                        nowAt = now
                                        capturedAt = now
                                        shotTimeMode = RadiantShotTime.MODE_NOW
                                    },
                                    onCustom = { pickDateTime() },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        FieldDivider(tokens.line)
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("数量", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted, modifier = Modifier.width(64.dp))
                            Spacer(Modifier.weight(1f))
                            if (boundForForm != null) {
                                Text(
                                    "沿用所选记录 ×${boundForForm.quantity.coerceAtLeast(1)}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tokens.ink,
                                )
                            } else {
                                StepMiniButton("−") { if (quantity > 1) quantity-- }
                                Text(
                                    quantity.toString(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tokens.ink,
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                )
                                StepMiniButton("+") { if (quantity < 99) quantity++ }
                            }
                        }
                        FieldDivider(tokens.line)
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("备注", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted, modifier = Modifier.width(64.dp))
                            Box(Modifier.weight(1f)) {
                                if (note.isEmpty()) {
                                    Text("选填，例如陪朋友钓到", fontSize = 10.sp, color = tokens.muted)
                                }
                                BasicTextField(
                                    value = note,
                                    onValueChange = { note = it.take(100) },
                                    singleLine = true,
                                    textStyle = TextStyle(fontSize = 10.5.sp, color = tokens.ink),
                                    cursorBrush = SolidColor(tokens.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    when {
                        detectedUidValid == null -> {
                            Spacer(Modifier.height(8.dp))
                            NoteBox(
                                if (isShot) "未识别到右下角 UID：默认记入当前档案；如知道 UID，可点上方「填写 UID」手动关联。"
                                else "未关联 UID：默认记入当前档案；如知道 UID，可点上方「填写 UID」手动关联。",
                            )
                        }
                        targetIsNewProfile -> {
                            Spacer(Modifier.height(8.dp))
                            WarningBox("识别到 UID ${maskUidText(detectedUidValid)}，但本机没有对应档案：默认保存时新建档案并切换；也可以改为写入当前档案。")
                        }
                        forceCurrentAccount && uidAccountHash != null && uidAccountHash != activeAccount -> {
                            Spacer(Modifier.height(8.dp))
                            NoteBox("已选择写入当前档案：保存时不按截图 UID 新建或切换档案。")
                        }
                    }
                    error?.let { msg ->
                        Spacer(Modifier.height(7.dp))
                        Text(msg, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .weight(0.42f)
                                .height(42.dp)
                                .pressClickable(pressedScale = 0.97f) { openSpeciesPicker(RadiantEntryStep.CONFIRM) }
                                .clip(buttonShape())
                                .background(tokens.surface2)
                                .border(1.dp, tokens.line, buttonShape()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(AppIcons.Edit, null, Modifier.size(13.dp), tint = tokens.ink)
                                Spacer(Modifier.width(4.dp))
                                Text("换物种", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                            }
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(42.dp)
                                .pressClickable(enabled = canSaveNow, pressedScale = 0.97f) { saveEntry() }
                                .clip(buttonShape())
                                .background(if (canSaveNow) tokens.primary else tokens.line),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                when {
                                    saving -> "保存中…"
                                    analyzing -> "正在识别截图…"
                                    selected == null -> "请先选择物种"
                                    radiantNeedsConfirm && !radiantConfirmed -> "先确认焕彩"
                                    targetIsNewProfile -> "新建档案并保存"
                                    boundEventId != null -> "关联并保存"
                                    else -> "保存到橱窗"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.onPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    val summaryTarget = when {
                        targetIsNewProfile -> "新档案"
                        effectiveTargetHash != activeAccount -> targetName
                        else -> "当前档案"
                    }
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(AppIcons.Shield, null, Modifier.size(12.dp), tint = tokens.primary)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "保存为${summaryTarget}的一次手动捕获（计入焕彩次数）" + if (isShot) "，同时写入焕彩留影。" else "。",
                            fontSize = 8.5.sp,
                            lineHeight = 13.sp,
                            color = tokens.muted,
                        )
                    }
                }
            }
        }
    }
    if (showUidDialog) {
        ManualUidDialog(
            initial = detectedUid.orEmpty(),
            canClear = detectedUidValid != null,
            onDismiss = { showUidDialog = false },
            onConfirm = { uid ->
                applyManualUid(uid)
                showUidDialog = false
            },
            onClear = {
                detectedUid = null
                uidManual = false
                forceCurrentAccount = false
                showUidDialog = false
            },
        )
    }
}

@Composable
private fun EntryHeader(
    title: String,
    subtitle: String,
    onClose: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val tokens = LocalDiaryTokens.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        if (onBack != null) {
            Box(
                Modifier
                    .padding(top = 2.dp, end = 8.dp)
                    .size(28.dp)
                    .pressClickable(pressedScale = 0.92f, onClick = onBack)
                    .clip(CircleShape)
                    .background(tokens.surface2)
                    .border(1.dp, tokens.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Back, null, Modifier.size(13.dp), tint = tokens.ink)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.titleFont, color = tokens.ink)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 10.sp, lineHeight = 15.sp, color = tokens.muted)
        }
        Box(
            Modifier
                .size(28.dp)
                .pressClickable(pressedScale = 0.92f, onClick = onClose)
                .clip(CircleShape)
                .background(tokens.surface2)
                .border(1.dp, tokens.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Close, null, Modifier.size(13.dp), tint = tokens.muted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecognitionResultCard(
    selected: Species,
    isShot: Boolean,
    analysis: ManualRadiantAnalysis?,
    quote: String,
    speciesMismatch: Boolean,
    recognized: String?,
) {
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    val rawLines = analysis?.rawLines.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
    val sourceLabel = when {
        !isShot -> "手动选择"
        analysis?.source == "dialogue" -> "对话气泡"
        analysis?.source == "toast" -> "吐司区域"
        analysis == null -> "未完成识别"
        else -> "截图识别"
    }
    val statusText = when {
        !isShot -> "手动选择"
        speciesMismatch -> "待核对"
        analysis?.radiant == true -> "识别完成"
        else -> "需确认焕彩"
    }
    val statusGood = isShot && !speciesMismatch && analysis?.radiant == true
    val statusBg = when {
        statusGood -> tokens.primarySoft
        isShot -> tokens.butterSoft
        else -> tokens.surface2
    }
    val statusFg = when {
        statusGood -> tokens.primary
        isShot -> tokens.ink
        else -> tokens.muted
    }
    val meta = "${Category.label(selected.category)} · ${Quality.label(selected.quality ?: Quality.UNKNOWN)}品质"
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, tokens.line, shape)
            .padding(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.surface2)
                    .border(1.dp, tokens.line.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                CatalogIcon(selected.iconPath, 36.dp, bare = true)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        selected.name,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(5.dp))
                    RadiantBadge()
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    meta,
                    fontSize = 8.5.sp,
                    color = tokens.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .clip(pillShape())
                    .background(statusBg)
                    .border(1.dp, statusFg.copy(alpha = 0.28f), pillShape())
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(statusText, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = statusFg, maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.surface2)
                .padding(horizontal = 9.dp, vertical = 7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Scan, null, Modifier.size(11.dp), tint = tokens.primary)
                Spacer(Modifier.width(4.dp))
                Text("OCR 识别结果", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                Spacer(Modifier.weight(1f))
                Text(sourceLabel, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
            }
            Spacer(Modifier.height(3.dp))
            Text(
                when {
                    rawLines.isNotEmpty() -> rawLines.joinToString("\n")
                    isShot -> "未读到可用文字，可重选截图或手动选择物种"
                    else -> "未使用截图，已手动选择物种"
                },
                fontSize = 9.5.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.ink,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (isShot) {
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    val radiantHit = analysis?.radiant == true
                    ResultTag(
                        text = if (radiantHit) "焕彩文案已命中" else "未检测到焕彩文案",
                        good = radiantHit,
                    )
                    if (!recognized.isNullOrBlank()) {
                        ResultTag(
                            text = "OCR 物种：$recognized",
                            good = !speciesMismatch,
                        )
                    }
                    if (analysis?.uid != null) {
                        ResultTag(text = "UID 已读取", good = true)
                    }
                }
            }
        }
        if (quote.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Top) {
                Text("收录引文", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                Spacer(Modifier.width(6.dp))
                Text(
                    quote,
                    fontSize = 9.2.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ResultTag(text: String, good: Boolean) {
    val tokens = LocalDiaryTokens.current
    val bg = if (good) tokens.primarySoft else tokens.butterSoft
    val fg = if (good) tokens.primary else tokens.ink
    Box(
        Modifier
            .clip(pillShape())
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, fontSize = 7.8.sp, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 1)
    }
}

@Composable
private fun SourceShotCard(
    analyzing: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(enabled = !analyzing, pressedScale = 0.985f, onClick = onClick)
            .clip(shape)
            .background(Brush.linearGradient(listOf(tokens.lilacSoft, tokens.skySoft)))
            .border(1.dp, tokens.purple.copy(alpha = 0.28f), shape)
            .padding(horizontal = 11.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(tokens.surface)
                .border(1.dp, tokens.line, RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (analyzing) {
                CircularProgressIndicator(Modifier.size(18.dp), color = tokens.purple, strokeWidth = 2.dp)
            } else {
                Icon(AppIcons.Scan, null, Modifier.size(19.dp), tint = tokens.purple)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("从截图识别", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                Spacer(Modifier.width(5.dp))
                Box(
                    Modifier
                        .clip(pillShape())
                        .background(tokens.surface.copy(alpha = 0.8f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text("推荐", fontSize = 7.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.purple)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                if (analyzing) "正在本地识别截图，请稍候…" else "选择相册或文件中的游戏截图，自动提取物种、焕彩文案和右下角 UID。",
                fontSize = 9.5.sp,
                lineHeight = 14.sp,
                color = tokens.muted,
            )
        }
        Icon(AppIcons.Chev, null, Modifier.size(13.dp), tint = tokens.muted)
    }
}

@Composable
private fun FeatureHintRow() {
    val tokens = LocalDiaryTokens.current
    val items = listOf(
        Triple(AppIcons.Scan, "物种 OCR", "对照图鉴精确匹配"),
        Triple(AppIcons.Sparkle, "焕彩判定", "识别焕彩文案"),
        Triple(AppIcons.Shield, "UID 关联", "自动匹配档案"),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (icon, title, sub) ->
            Column(
                Modifier
                    .weight(1f)
                    .clip(tileShape())
                    .background(tokens.surface2)
                    .border(1.dp, tokens.line, tileShape())
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, null, Modifier.size(15.dp), tint = tokens.primary)
                Spacer(Modifier.height(3.dp))
                Text(title, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, maxLines = 1)
                Text(sub, fontSize = 7.sp, color = tokens.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun SourceAltCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(pressedScale = 0.985f, onClick = onClick)
            .clip(shape)
            .background(tokens.surface2)
            .border(1.dp, tokens.line, shape)
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.surface)
                .border(1.dp, tokens.line, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Search, null, Modifier.size(17.dp), tint = tokens.primary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.height(1.dp))
            Text(subtitle, fontSize = 9.sp, lineHeight = 13.sp, color = tokens.muted)
        }
        Icon(AppIcons.Chev, null, Modifier.size(13.dp), tint = tokens.muted)
    }
}

@Composable
private fun NoteBox(text: String) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(tileShape())
            .background(tokens.surface2)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(AppIcons.Shield, null, Modifier.padding(top = 1.dp).size(12.dp), tint = tokens.primary)
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 8.5.sp, lineHeight = 13.sp, color = tokens.muted)
    }
}

@Composable
private fun WarningBox(text: String) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .fillMaxWidth()
            .clip(tileShape())
            .background(tokens.butterSoft)
            .border(1.dp, tokens.butter.copy(alpha = 0.45f), tileShape())
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(text, fontSize = 9.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = tokens.ink)
    }
}

@Composable
private fun WarningActionBox(
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    primaryActive: Boolean = false,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val tokens = LocalDiaryTokens.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(tileShape())
            .background(tokens.butterSoft)
            .border(1.dp, tokens.butter.copy(alpha = 0.45f), tileShape())
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(title, fontSize = 10.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
        Spacer(Modifier.height(3.dp))
        Text(body, fontSize = 9.sp, lineHeight = 13.5.sp, color = tokens.muted)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier
                    .pressClickable(pressedScale = 0.96f, onClick = onPrimary)
                    .clip(pillShape())
                    .background(if (primaryActive) tokens.surface else tokens.ink)
                    .border(1.dp, if (primaryActive) tokens.primary else tokens.ink, pillShape())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (primaryActive) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(10.dp), tint = tokens.primary)
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    primaryLabel,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (primaryActive) tokens.primary else tokens.bg,
                )
            }
            if (secondaryLabel != null && onSecondary != null) {
                Box(
                    Modifier
                        .pressClickable(pressedScale = 0.96f, onClick = onSecondary)
                        .clip(pillShape())
                        .background(tokens.surface)
                        .border(1.dp, tokens.line, pillShape())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(secondaryLabel, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                }
            }
        }
    }
}

@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .pressClickable(pressedScale = 0.94f, onClick = onClick)
            .clip(pillShape())
            .background(if (selected) tokens.primarySoft else tokens.surface2)
            .border(1.dp, if (selected) tokens.primary else tokens.line, pillShape())
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            label,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) tokens.primary else tokens.muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun ActionText(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color? = null,
) {
    val tokens = LocalDiaryTokens.current
    Text(
        label,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.ExtraBold,
        color = color ?: tokens.primary,
        maxLines = 1,
        modifier = modifier
            .pressClickable(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 3.dp),
    )
}

@Composable
private fun ManualUidDialog(
    initial: String,
    canClear: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onClear: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    var draft by remember(initial) { mutableStateOf(initial.filter { it.isDigit() }.take(9)) }
    var error by remember(initial) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surface,
        shape = tileShape(),
        title = {
            Text(
                "填写 UID",
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = tokens.titleFont,
                color = tokens.ink,
            )
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "输入游戏右下角的 9 位数字 UID。会优先匹配本机已有档案；没有对应档案时默认新建，保存后切换。",
                    fontSize = 9.5.sp,
                    lineHeight = 14.sp,
                    color = tokens.muted,
                )
                Spacer(Modifier.height(9.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(fieldShape())
                        .background(tokens.surface2)
                        .border(
                            1.dp,
                            if (error != null) MaterialTheme.colorScheme.error else tokens.line,
                            fieldShape(),
                        )
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Shield, null, Modifier.size(14.dp), tint = tokens.primary)
                    Spacer(Modifier.width(7.dp))
                    Box(Modifier.weight(1f)) {
                        if (draft.isEmpty()) {
                            Text("9 位数字 UID", fontSize = 11.sp, color = tokens.muted)
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { value ->
                                draft = value.filter { it.isDigit() }.take(9)
                                error = null
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = TextStyle(fontSize = 12.sp, color = tokens.ink),
                            cursorBrush = SolidColor(tokens.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text("${draft.length}/9", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                }
                error?.let { msg ->
                    Spacer(Modifier.height(5.dp))
                    Text(msg, fontSize = 9.5.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Box(
                Modifier
                    .pressClickable(pressedScale = 0.96f) {
                        val digits = draft.filter { it.isDigit() }
                        if (digits.length != 9 || !AccountUidReader.isValidUid(digits)) {
                            error = "请输入完整的 9 位数字 UID"
                        } else {
                            onConfirm(digits)
                        }
                    }
                    .clip(pillShape())
                    .background(tokens.primary)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text("使用此 UID", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canClear) {
                    ActionText("清除 UID", onClick = onClear)
                    Spacer(Modifier.width(8.dp))
                }
                ActionText("取消", onClick = onDismiss, color = tokens.muted)
            }
        },
    )
}

@Composable
private fun SpeciesSearchField(query: String, onQuery: (String) -> Unit) {
    val tokens = LocalDiaryTokens.current
    val focusManager = LocalFocusManager.current
    val shape = fieldShape()
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(tokens.surface2)
            .border(1.dp, tokens.line, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Search, null, Modifier.size(15.dp), tint = tokens.muted)
        Spacer(Modifier.width(7.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text("搜索物种名称 / 别名 / 产地 / 季节", fontSize = 11.sp, color = tokens.muted)
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(fontSize = 12.sp, color = tokens.ink),
                cursorBrush = SolidColor(tokens.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                Modifier
                    .size(24.dp)
                    .pressClickable(pressedScale = 0.9f) { onQuery("") }
                    .clip(CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Close, null, Modifier.size(11.dp), tint = tokens.muted)
            }
        }
    }
}

@Composable
private fun FieldRow(
    label: String,
    value: String,
    extra: String? = null,
    hint: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressClickable(pressedScale = 0.99f, onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted, modifier = Modifier.width(64.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    value,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (extra != null) {
                    Spacer(Modifier.width(5.dp))
                    Text(extra, fontSize = 8.5.sp, color = tokens.muted, maxLines = 1)
                }
            }
            if (hint != null) {
                Text(hint, fontSize = 8.sp, color = tokens.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FieldDivider(color: Color) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(color.copy(alpha = 0.65f)))
}

@Composable
private fun StepMiniButton(symbol: String, onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .size(26.dp)
            .pressClickable(pressedScale = 0.9f, onClick = onClick)
            .clip(RoundedCornerShape(8.dp))
            .background(tokens.primarySoft),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
    }
}

private fun maskUidText(uid: String?): String {
    if (uid.isNullOrBlank()) return "未识别"
    if (uid.length <= 6) return "•••"
    return "${uid.take(3)}•••${uid.takeLast(3)}"
}
