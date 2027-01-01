package io.github.kouseki224.petitdiary.recognition

import android.graphics.Bitmap
import android.os.SystemClock
import io.github.kouseki224.petitdiary.data.AccountUidReader
import io.github.kouseki224.petitdiary.data.CatalogRepository
import io.github.kouseki224.petitdiary.data.HarvestRepository
import io.github.kouseki224.petitdiary.data.NameFuzzy
import io.github.kouseki224.petitdiary.data.PendingGate
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.SettingsRepository
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.util.NonCreatureFilter
import io.github.kouseki224.petitdiary.util.RadiantSupport
import io.github.kouseki224.petitdiary.util.TextNormalizer
import io.github.kouseki224.petitdiary.util.ToastNoise
import io.github.kouseki224.petitdiary.util.ToastText
import io.github.kouseki224.petitdiary.vision.LexiconRecognitionEngine
import io.github.kouseki224.petitdiary.vision.RecognitionEngine
import io.github.kouseki224.petitdiary.vision.RecognizeResult
import io.github.kouseki224.petitdiary.vision.TextLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class RecognitionController(
    private val scope: CoroutineScope,
    private val engine: RecognitionEngine,
    private val catalog: CatalogRepository,
    private val harvest: HarvestRepository,
) {
    data class Frame(
        val bitmap: Bitmap,
        val ts: Long,
        val hud: HudFrameInput? = null,
        val dialogue: Bitmap? = null,
        val bite: BiteVisualResult? = null,
        val beach: BeachThumb? = null,
        val profile: Bitmap? = null,
        val uid: Bitmap? = null,
    )

    data class Stats(
        val framesReceived: Long = 0,
        val framesProcessed: Long = 0,
        val framesSkipped: Long = 0,
        val eventsEmitted: Long = 0,
        val lastLatencyMs: Long = 0,
        val lastMaskDiff: Float = 0f,
        val lastVerdict: String = "",
        val friendFiltered: Long = 0,
        val lastError: String? = null,
        val lastOcrText: String = "",
        val lastFrameAtMs: Long = 0L,
        val lastVisualScore: Float = 0f,
        val lastCategoryHint: String = "全部",
        val lastHudState: String = "—",
        val lastAuxState: String = "—",
        val lastEngine: String = "—",
        val lastHudTop: String = "未知",
        val lastFriendFilter: String = "无",
        val lastRowEvidence: String = "—",
        val lastPendingReason: String = "—",
        val lastDialogueInfo: String = "—",
        val lastSelfNicknameRead: String = "—",
    )

    data class RecordedNotice(
        val id: Long,
        val name: String,
        val count: Int = 1,
        val radiant: Boolean = false,
    )

    private val recordedFlow = MutableSharedFlow<RecordedNotice>(extraBufferCapacity = 16)
    val recorded: SharedFlow<RecordedNotice> = recordedFlow.asSharedFlow()
    private val recordedSeq = java.util.concurrent.atomic.AtomicLong(0L)

    private data class UidOcrResult(val generation: Long, val lines: List<Pair<String, Float>>)

    // UID OCR 结果回传主 worker 统一处理账号状态，避免跨线程修改识别/账号状态
    private val uidResults = Channel<UidOcrResult>(
        capacity = 2,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val frames = Channel<Frame>(
        capacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
        onUndeliveredElement = {
            it.bitmap.recycle()
            it.dialogue?.let { d -> runCatching { d.recycle() } }
            it.profile?.let { p -> runCatching { p.recycle() } }
            it.uid?.let { u -> runCatching { u.recycle() } }
        },
    )
    private val tracker = ToastStackTracker()
    private val iconRecognizer by lazy { IconFallbackRecognizer(ServiceLocator.appContext, catalog) }
    private val hudModel by lazy { HudIconModelLoader.load(ServiceLocator.appContext) }
    private val beachDetector by lazy { BeachTargetDetector(ServiceLocator.appContext) }
    private var job: Job? = null
    private val statsFlow = MutableStateFlow(Stats())
    val stats: StateFlow<Stats> = statsFlow
    val recordedCount: StateFlow<Long> = statsFlow
        .map { it.eventsEmitted }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), statsFlow.value.eventsEmitted)

    // 识别放到低优先级独立线程，避免与游戏渲染争抢 CPU 导致掉帧
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "harvest-recognition").apply {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        }
    }.asCoroutineDispatcher()

    // UID OCR 独立低优先级线程，不阻塞主吐司识别与结算
    private val uidWorker = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "harvest-uid-ocr").apply {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        }
    }.asCoroutineDispatcher()

    private val nonCreatureNames: Set<String> = runCatching {
        val json = JSONObject(
            ServiceLocator.appContext.assets.open("catalog/prices.json").bufferedReader().use { it.readText() },
        )
        val arr = json.optJSONArray("nonCreature")
        (0 until (arr?.length() ?: 0)).mapNotNull { arr!!.optString(it) }
            .map { TextNormalizer.normalize(it) }
            .filter { it.isNotEmpty() }
            .toSet()
    }.getOrDefault(emptySet())

    private fun isKnownNonCreature(raw: String): Boolean {
        val cleaned = ToastText.clean(raw).ifEmpty { TextNormalizer.normalize(raw) }
        if (cleaned.isEmpty()) return false
        return NonCreatureFilter.isNonCreature(cleaned, nonCreatureNames) { catalog.exactMatch(it) != null }
    }

    private fun isRareCatalogLine(line: LineBox): Boolean {
        if (line.confidence > 0f && line.confidence < RARE_LINE_MIN_CONF) return false
        val cleaned = ToastText.clean(line.text)
        if (cleaned.length !in 2..10) return false
        if (cleaned.any { it !in '\u4e00'..'\u9fff' }) return false
        if (ToastNoise.isUiText(cleaned) || isKnownNonCreature(cleaned)) return false
        if (catalog.exactMatch(cleaned) != null) return true
        val fixed = ToastText.fixOcrTypos(cleaned)
        return fixed != cleaned && catalog.exactMatch(fixed) != null
    }

    @Volatile var activeSessionId: Long? = null
        private set

    @Volatile private var lastMask: GlyphMask? = null
    private var maskRetryPending = false
    private var pixelScratch: IntArray? = null
    private var lastWeakOcrTs = 0L
    private var lastOcrMask: GlyphMask? = null
    private var weakBypassUsed = false
    private var auxFingerprintPixels: IntArray? = null
    private val auxOcrCache = OcrRoiFingerprintCache<List<TextLine>>()

    // 低置信弹窗的候选帧缓冲：首帧低置信先不立即写待确认，短时提升采集帧率再试清晰帧，
    // 高置信/SP完全相同物种自动切换时取消待确认；超时或弹窗消失时只落一次最佳结果。
    @Volatile var fastCaptureRequested: Boolean = false
        private set
    private data class BufferedFrame(
        val ts: Long,
        val engineName: String,
        val latencyMs: Long,
        val visualScore: Float,
        val rows: List<RowMatch>,
        val quality: Float,
    )
    private var bufferStartTs = 0L
    private var bufferAttempts = 0
    private var bufferedBest: BufferedFrame? = null
    private var pendingSuppressed = false
    private var lastToastSeenTs = 0L
    // 新 Toast 出现时短时升频 + 允许多帧重试（对昆虫等无专属动作模型类别尤其关键）
    private var toastBurstUntil = 0L
    private var toastBurstFrames = 0
    // 自动模式：根据本会话最近确认的收获类别，自适应收窄图标与待确认范围；手动模式优先
    private var inferredCategory: String? = null
    private var inferredCategoryAt = 0L

    // HUD 状态：自动识别当前工具/钓鱼动作，失败时回落历史类别
    private var bufferFastCapture = false
    private var lastProcessTs = 0L
    private var lastHudClassifyTs = 0L
    private var lastHudSnapshot: HudFishingSnapshot? = null
    private var hudActionState: HudActionState = HudActionState.UNKNOWN
    @Volatile private var hudModeCategory: String? = null
    @Volatile private var hudModeOtherTool = false
    private var hudSettleBoostUntil = 0L
    private var hudTopVisible: Boolean? = null
    private var hudTopSeenVisible = false
    private var hudTopHiddenStreak = 0
    private var hudTopUnknownStreak = 0
    private var hudMenuOverlay = false

    // 鱼漂咬钩视觉/音频与对话、赶海辅助（均为软提示，失败或未命中不影响主识别链路）
    @Volatile var wantsBiteVisualProbe: Boolean = true
        private set
    @Volatile var wantsBeachProbe: Boolean = false
        private set
    @Volatile var shouldReadSelfNickname: Boolean = false
        private set
    @Volatile var wantsUidProbe: Boolean = true
        private set
    private val uidProbeEpochCounter = java.util.concurrent.atomic.AtomicLong(1L)
    val uidProbeEpoch: Long get() = uidProbeEpochCounter.get()
    private val uidGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    @Volatile var uidProbeResultSeq: Long = 0L
        private set
    @Volatile var uidProbeValid: Boolean = false
        private set
    private var pendingUidHash: String? = null
    private var pendingUidCount = 0
    private var lastUidHash: String? = null
    private var biteAssistUntil = 0L
    private var audioBiteUntil = 0L
    private var lastDialogueOcrTs = 0L
    private var profileCandidate: String? = null
    private var profileCandidateCount = 0
    private val toastPersistedAt = HashMap<String, Long>()
    private val dialoguePersistedAt = HashMap<String, Long>()
    private data class RecentAutoRef(
        val eventId: String,
        val species: Species,
        val sessionId: Long,
        val ts: Long,
        val accountHash: String,
        var radiant: Boolean,
        var radiantHandled: Boolean = false,
    )
    private val recentAutoRefs = ArrayDeque<RecentAutoRef>()
    private var lastBeachInferTs = 0L
    private var beachTargetPresent = false
    private val pauseFlow = MutableStateFlow(false)
    val isPausedFlow: StateFlow<Boolean> = pauseFlow

    @Volatile var paused: Boolean = false
        private set
    @Volatile var autoPaused: Boolean = false
        private set

    private fun syncPauseFlow() { pauseFlow.value = paused || autoPaused }

    fun setPaused(value: Boolean) {
        paused = value
        syncPauseFlow()
        if (value) {
            clearQueuedFrames()
            invalidateUidGeneration()
        }
    }

    fun setAutoPaused(value: Boolean) {
        if (autoPaused == value) return
        autoPaused = value
        syncPauseFlow()
        if (value) {
            clearQueuedFrames()
            invalidateUidGeneration()
        }
    }

    private fun invalidateUidGeneration() {
        uidGeneration.incrementAndGet()
        while (uidResults.tryReceive().isSuccess) {}
    }

    private fun drainQueuedFrames() {
        while (true) {
            val f = frames.tryReceive().getOrNull() ?: break
            f.bitmap.recycle()
            f.dialogue?.let { d -> runCatching { d.recycle() } }
            f.profile?.let { p -> runCatching { p.recycle() } }
            f.uid?.let { u -> runCatching { u.recycle() } }
        }
    }

    private fun clearQueuedFrames() {
        drainQueuedFrames()
        lastMask = null
        maskRetryPending = false
        resetBufferState()
        tracker.reset()
    }

    private fun resetBufferState() {
        bufferStartTs = 0L
        bufferAttempts = 0
        bufferedBest = null
        pendingSuppressed = false
        lastToastSeenTs = 0L
        toastBurstUntil = 0L
        toastBurstFrames = 0
        bufferFastCapture = false
        hudSettleBoostUntil = 0L
        biteAssistUntil = 0L
        audioBiteUntil = 0L
        fastCaptureRequested = false
        lastWeakOcrTs = 0L
        lastOcrMask = null
        weakBypassUsed = false
        auxFingerprintPixels = null
        auxOcrCache.clear()
    }

    private fun resetHudState() {
        lastHudSnapshot = null
        lastHudClassifyTs = 0L
        hudActionState = HudActionState.UNKNOWN
        hudModeCategory = null
        hudModeOtherTool = false
        hudSettleBoostUntil = 0L
        hudTopVisible = null
        hudTopSeenVisible = false
        hudTopHiddenStreak = 0
        hudTopUnknownStreak = 0
        hudMenuOverlay = false
        shouldReadSelfNickname = false
        profileCandidate = null
        profileCandidateCount = 0
        biteAssistUntil = 0L
        audioBiteUntil = 0L
        lastDialogueOcrTs = 0L
        lastBeachInferTs = 0L
        beachTargetPresent = false
        toastPersistedAt.clear()
        dialoguePersistedAt.clear()
        recentAutoRefs.clear()
    }

    private fun refreshFastCapture(now: Long) {
        if (hudSettleBoostUntil > 0L && now >= hudSettleBoostUntil) hudSettleBoostUntil = 0L
        if (biteAssistUntil > 0L && now >= biteAssistUntil) biteAssistUntil = 0L
        if (audioBiteUntil > 0L && now >= audioBiteUntil) audioBiteUntil = 0L
        if (toastBurstUntil > 0L && now >= toastBurstUntil) toastBurstUntil = 0L
        fastCaptureRequested = bufferFastCapture ||
            hudSettleBoostUntil > 0L ||
            biteAssistUntil > 0L ||
            audioBiteUntil > 0L ||
            toastBurstUntil > 0L
    }

    private fun updateProbeModes(now: Long) {
        val manual = ServiceLocator.settings.gameplayMode
        val auto = manual == SettingsRepository.MODE_AUTO
        val inferred = inferredCategory?.takeIf { now - inferredCategoryAt <= AUTO_CATEGORY_TTL_MS }
        val cat = hudModeCategory ?: if (auto && !hudModeOtherTool) inferred else null
        val noOtherTool = !hudModeOtherTool && !hudMenuOverlay
        wantsBiteVisualProbe = when (manual) {
            SettingsRepository.MODE_FISH -> !hudMenuOverlay
            SettingsRepository.MODE_INSECT, SettingsRepository.MODE_SHORE -> false
            else -> noOtherTool && (cat == null || cat == "fish")
        }
        wantsBeachProbe = when (manual) {
            SettingsRepository.MODE_SHORE -> !hudMenuOverlay
            SettingsRepository.MODE_FISH, SettingsRepository.MODE_INSECT -> false
            else -> noOtherTool && cat == "shore"
        }
        wantsUidProbe = ServiceLocator.settings.autoUidDetect && !hudMenuOverlay
    }

    // 由采集/设置/系统状态变化触发一次 UID 识别（菜单关闭、恢复记录、旋转、开启开关等）
    fun requestUidProbe() {
        uidProbeEpochCounter.incrementAndGet()
    }

    fun onAutoUidSettingChanged() {
        val enabled = ServiceLocator.settings.autoUidDetect
        updateProbeModes(System.currentTimeMillis())
        if (enabled) {
            requestUidProbe()
        } else {
            wantsUidProbe = false
            clearPendingUid()
        }
    }

    private fun clearPendingUid() {
        pendingUidHash = null
        pendingUidCount = 0
    }

    private fun setBufferFastCapture(on: Boolean) {
        bufferFastCapture = on
        refreshFastCapture(lastProcessTs)
    }

    private fun resetInferredCategory() {
        inferredCategory = null
        inferredCategoryAt = 0L
    }

    private fun effectiveCategoryHint(now: Long): String? {
        ServiceLocator.settings.categoryHint()?.let { return it }
        if (ServiceLocator.settings.gameplayMode != SettingsRepository.MODE_AUTO) return null
        hudModeCategory?.let { return it }
        if (hudModeOtherTool) return null
        val inferred = inferredCategory ?: return null
        return if (now - inferredCategoryAt <= AUTO_CATEGORY_TTL_MS) inferred else null
    }

    fun start(sessionId: Long) {
        job?.cancel()
        drainQueuedFrames()
        invalidateUidGeneration()
        clearPendingUid()
        uidProbeValid = false
        tracker.reset()
        resetBufferState()
        resetHudState()
        resetInferredCategory()
        updateProbeModes(System.currentTimeMillis())
        requestUidProbe()
        lastMask = null
        maskRetryPending = false
        activeSessionId = sessionId
        statsFlow.update { Stats(framesReceived = it.framesReceived, lastFrameAtMs = System.currentTimeMillis()) }
        job = scope.launch(worker) {
            for (frame in frames) {
                try {
                    process(frame)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.w(TAG, "process frame failed", e)
                    statsFlow.update {
                        it.copy(lastError = "处理异常：${e.javaClass.simpleName}: ${e.message}".take(80))
                    }
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        activeSessionId = null
        clearPendingUid()
        resetBufferState()
        resetHudState()
        resetInferredCategory()
        tracker.reset()
        drainQueuedFrames()
        invalidateUidGeneration()
    }

    fun submit(
        bitmap: Bitmap,
        ts: Long,
        hud: HudFrameInput? = null,
        dialogue: Bitmap? = null,
        bite: BiteVisualResult? = null,
        beach: BeachThumb? = null,
        profile: Bitmap? = null,
        uid: Bitmap? = null,
    ) {
        statsFlow.update { it.copy(framesReceived = it.framesReceived + 1, lastFrameAtMs = ts) }
        val sent = frames.trySend(Frame(bitmap, ts, hud, dialogue, bite, beach, profile, uid))
        if (sent.isFailure) {
            bitmap.recycle()
            dialogue?.let { d -> runCatching { d.recycle() } }
            profile?.let { p -> runCatching { p.recycle() } }
            uid?.let { u -> runCatching { u.recycle() } }
        }
    }

    // 音频线程检测到碰钩声：只做采集提速与钓鱼类别软提示
    fun submitAudioBite() {
        val now = System.currentTimeMillis()
        audioBiteUntil = now + BITE_ASSIST_MS
        applyBiteHint(now, "音频碰钩")
        lastProcessTs = maxOf(lastProcessTs, now)
        refreshFastCapture(now)
    }

    private fun applyBiteHint(now: Long, note: String) {
        val mode = ServiceLocator.settings.gameplayMode
        if (mode == SettingsRepository.MODE_INSECT || mode == SettingsRepository.MODE_SHORE) return
        if (hudModeOtherTool) return
        if (mode == SettingsRepository.MODE_AUTO &&
            (hudActionState == HudActionState.UNKNOWN ||
                hudActionState == HudActionState.IDLE_ROD ||
                hudActionState == HudActionState.CAST_WAITING ||
                hudActionState == HudActionState.BITE ||
                hudActionState == HudActionState.REELING)
        ) {
            if (hudModeCategory == null || hudModeCategory == "fish") hudModeCategory = "fish"
        }
        updateProbeModes(now)
        statsFlow.update {
            it.copy(
                lastAuxState = note,
                lastCategoryHint = effectiveCategoryHint(now) ?: "全部",
            )
        }
    }

    private suspend fun process(frame: Frame) {
        var uidHandedOff = false
        try {
            if (paused || autoPaused) return
            catalog.awaitReady()
            drainUidResults()
            lastProcessTs = frame.ts
            refreshFastCapture(frame.ts)
            // 用 HUD 小模型识别工具/钓鱼动作，失败保持原逻辑
            val hudInput = frame.hud
            if (hudInput != null && frame.ts - lastHudClassifyTs >= HUD_CLASSIFY_INTERVAL_MS) {
                val model = hudModel
                if (model != null) {
                    runCatching { HudIconModelLoader.probe(model, hudInput) }.getOrNull()?.let { snap ->
                        lastHudClassifyTs = frame.ts
                        val prev = lastHudSnapshot
                        val wasActive = prev?.isActiveFishing() == true
                        val isActive = snap.isActiveFishing()
                        if (wasActive && !isActive) {
                            hudSettleBoostUntil = frame.ts + HUD_SETTLE_BOOST_MS
                        }
                        // 顶部手机/背包槽位连续消失视为进入菜单/全屏界面：软抑制低置信待确认
                        val topVisible = snap.topBarVisible()
                        val topHidden = snap.topBarHidden()
                        if (topVisible) {
                            hudTopVisible = true
                            hudTopSeenVisible = true
                            hudTopHiddenStreak = 0
                            hudTopUnknownStreak = 0
                            profileCandidate = null
                            profileCandidateCount = 0
                            if (hudMenuOverlay) {
                                hudMenuOverlay = false
                                clearPendingUid()
                                requestUidProbe()
                                statsFlow.update { it.copy(lastAuxState = "主界面恢复") }
                            }
                        } else if (topHidden) {
                            hudTopVisible = false
                            hudTopUnknownStreak = 0
                            hudTopHiddenStreak++
                            if (hudTopSeenVisible && hudTopHiddenStreak >= HUD_MENU_HIDDEN_SAMPLES && !hudMenuOverlay) {
                                hudMenuOverlay = true
                                clearPendingUid()
                                statsFlow.update { it.copy(lastAuxState = "菜单/弹窗遮挡") }
                            }
                        } else {
                            hudTopHiddenStreak = 0
                            hudTopUnknownStreak++
                            // 顶部槽位持续未知（模型抖动）时解除菜单遮挡，避免一直压制待确认/昵称读取
                            if (hudMenuOverlay && hudTopUnknownStreak >= HUD_MENU_UNKNOWN_CLEAR_SAMPLES) {
                                hudMenuOverlay = false
                                profileCandidate = null
                                profileCandidateCount = 0
                                clearPendingUid()
                                requestUidProbe()
                                statsFlow.update { it.copy(lastAuxState = "主界面恢复") }
                            }
                        }
                        lastHudSnapshot = snap
                        hudActionState = snap.actionState()
                        hudModeCategory = snap.detectedCategory()
                        hudModeOtherTool = hudModeCategory == null && snap.hasConfidentNonHarvestTool()
                        if (hudModeCategory == "fish") beachTargetPresent = false
                        shouldReadSelfNickname = hudMenuOverlay &&
                            ServiceLocator.settings.autoSelfNicknameEnabled &&
                            ServiceLocator.settings.manualSelfNickname.isBlank()
                        updateProbeModes(frame.ts)
                        val hudLabel = if (hudMenuOverlay) "${hudActionState.label}·菜单" else hudActionState.label
                        statsFlow.update {
                            it.copy(
                                lastHudState = hudLabel,
                                lastHudTop = when {
                                    topVisible -> "可见"
                                    topHidden -> "隐藏"
                                    else -> "未知"
                                },
                                lastCategoryHint = effectiveCategoryHint(frame.ts) ?: "全部",
                            )
                        }
                    }
                }
            }
            frame.bite?.takeIf { it.detected }?.let { bite ->
                biteAssistUntil = frame.ts + BITE_ASSIST_MS
                applyBiteHint(frame.ts, "咬钩视觉 ${(bite.confidence * 100).toInt()}%")
            }
            processBeach(frame)
            frame.uid?.let { uid ->
                if (ServiceLocator.settings.autoUidDetect && wantsUidProbe && !hudMenuOverlay) {
                    uidHandedOff = true
                    val generation = uidGeneration.get()
                    scope.launch(uidWorker) {
                        val lines = runCatching {
                            engine.recognize(uid).lines.map { it.text to it.confidence }
                        }.getOrDefault(emptyList())
                        runCatching { uid.recycle() }
                        uidResults.trySend(UidOcrResult(generation, lines))
                    }
                }
            }
            frame.profile?.let { profile ->
                runCatching { processProfile(profile) }
                    .onFailure { android.util.Log.w(TAG, "profile nickname ocr failed", it) }
            }
            frame.dialogue?.let { dlg ->
                runCatching { processDialogue(frame, dlg) }
                    .onFailure { android.util.Log.w(TAG, "dialogue assist failed", it) }
            }
            refreshFastCapture(frame.ts)
            val w = frame.bitmap.width
            val h = frame.bitmap.height
            val px = pixelScratch?.takeIf { it.size == w * h }
                ?: IntArray(w * h).also { pixelScratch = it }
            frame.bitmap.getPixels(px, 0, w, 0, 0, w, h)
            val mask = extractGlyphMask(px, w, h)
            val visual = analyzeToastVisual(px, w, h)
            // 候选帧缓冲超时/弹窗消失时结算最佳低置信帧；保留原主链路作为兜底
            if (mask.ones < 30) {
                if (bufferStartTs > 0L) flushBufferedPending(suppressUntilQuiet = false)
                pendingSuppressed = false
                setBufferFastCapture(false)
                lastOcrMask = null
            } else if (bufferStartTs > 0L && frame.ts - bufferStartTs >= BUFFER_WINDOW_MS) {
                flushBufferedPending(suppressUntilQuiet = true)
            } else if (pendingSuppressed && lastToastSeenTs > 0L && frame.ts - lastToastSeenTs > SUPPRESS_RESET_MS) {
                pendingSuppressed = false
            }
            val prev = lastMask
            val diff = prev?.diffRatio(mask) ?: 1f
            val appeared = prev != null && prev.ones < 30 && mask.ones >= 40
            if ((appeared || (prev == null && mask.ones >= 40)) && visual.likelyToast && !hudMenuOverlay) {
                toastBurstUntil = frame.ts + TOAST_BURST_MS
                toastBurstFrames = 0
                refreshFastCapture(frame.ts)
            }
            val burstActive = toastBurstUntil > frame.ts
            var isRetry = false
            if (prev != null && mask.sameContentAs(prev)) {
                val bufferActive = bufferStartTs > 0L &&
                    frame.ts - bufferStartTs <= BUFFER_WINDOW_MS &&
                    bufferAttempts < BUFFER_MAX_ATTEMPTS
                val burstAllow = burstActive && toastBurstFrames < TOAST_BURST_MAX_FRAMES
                if (!maskRetryPending && !bufferActive && !burstAllow) {
                    statsFlow.update { it.copy(framesSkipped = it.framesSkipped + 1, lastMaskDiff = diff, lastVisualScore = visual.score) }
                    return
                }
                maskRetryPending = false
                isRetry = true
                if (burstAllow) toastBurstFrames++
            }
            // 无吐司视觉、无短时提速/候选帧时降低 OCR 频率；仅软节流，1.5~2s 内仍会放行一次，不阻断高置信兜底。
            // 相对上次 OCR 帧明显变化时在间隔内提前放行一次，避免低对比度新吐司被整段间隔漏掉。
            val weakScene = !visual.likelyToast && !burstActive && bufferStartTs == 0L && !isRetry
            if (weakScene && lastWeakOcrTs > 0L && frame.ts - lastWeakOcrTs < WEAK_OCR_MIN_GAP_MS) {
                val changedFromLastOcr = lastOcrMask?.let { mask.diffRatio(it) } ?: 1f
                val strongChange = changedFromLastOcr >= WEAK_OCR_STRONG_CHANGE_DIFF
                if (!(strongChange && !weakBypassUsed)) {
                    statsFlow.update { it.copy(framesSkipped = it.framesSkipped + 1, lastMaskDiff = diff, lastVisualScore = visual.score) }
                    return
                }
                weakBypassUsed = true
            } else {
                weakBypassUsed = false
            }
            lastWeakOcrTs = frame.ts
            lastOcrMask = mask

            val result = runCatching {
                val eng = engine
                if (eng is LexiconRecognitionEngine && catalog.lexiconNames.isNotEmpty()) {
                    eng.recognizeWithLexicon(frame.bitmap, catalog.lexiconNames)
                } else {
                    eng.recognize(frame.bitmap)
                }
            }
                .onFailure { e ->
                    android.util.Log.w(TAG, "ocr failed", e)
                    statsFlow.update {
                        it.copy(lastError = "OCR异常：${e.javaClass.simpleName}: ${e.message}".take(80))
                    }
                }
                .getOrNull() ?: run {
                    if (!isRetry && prev != null) {
                        maskRetryPending = true
                    } else {
                        maskRetryPending = false
                        lastMask = mask
                    }
                    return
                }
            // OCR 未读到任何文字但画面里明显有白字（可能是弹窗首帧识别失败）时不推进掩码，下一帧允许重试一次
            if (result.lines.isNotEmpty() || mask.ones <= 30 || isRetry || prev == null) {
                lastMask = mask
                maskRetryPending = false
            } else {
                maskRetryPending = true
            }
            val engineUsed = result.engineName
            val latencyUsed = result.latencyMs
            val ocrTextUsed = result.lines.joinToString(" / ") { l -> l.text }.take(120)
            statsFlow.update {
                it.copy(
                    framesProcessed = it.framesProcessed + 1,
                    lastLatencyMs = result.latencyMs,
                    lastMaskDiff = diff,
                    lastError = null,
                    lastVisualScore = visual.score,
                    lastEngine = "PP-OCR",
                    // 保留最近一次非空 OCR 文本，避免弹窗消失后的空帧把调试行刷成「—」看不到刚抓到的名字
                    lastOcrText = if (result.lines.isNotEmpty()) ocrTextUsed else it.lastOcrText,
                )
            }

            val ignoreTop = ServiceLocator.settings.ignoreTopRatio
            fun boxesOf(lines: List<io.github.kouseki224.petitdiary.vision.TextLine>) = lines.mapNotNull { line ->
                line.boundingBox?.let {
                    LineBox(
                        text = line.text,
                        confidence = line.confidence,
                        left = it.left.toFloat(),
                        top = it.top.toFloat(),
                        right = it.right.toFloat(),
                        bottom = it.bottom.toFloat(),
                        lexicon = line.lexicon,
                    )
                }
            }
            val boxes = boxesOf(result.lines)
            // 保留低置信灰色副行参与好友双行结构判定；最终主识别仍只使用高置信行
            val structureBoxes = sanityFilter(boxes, w, h, ignoreTop)
                .filter { it.confidence <= 0f || it.confidence >= FRIEND_STRUCT_MIN_CONF }
            val structureRows = clusterRows(structureBoxes)
            val highConfBoxes = structureBoxes.filter { it.confidence <= 0f || it.confidence >= MIN_OCR_LINE_CONF }
            if (structureRows.isEmpty()) {
                val reason = when {
                    result.lines.isEmpty() -> "OCR 无文字"
                    boxes.isEmpty() -> "无文本框"
                    else -> "过滤后无有效行（${highConfBoxes.size}/${boxes.size}）"
                }
                statsFlow.update { it.copy(lastVerdict = reason) }
            }
            val (rowsAfterFriend, friendHits) = filterFriendRows(structureRows, px, w, h)
            val friendFilterNote = if (friendHits.isEmpty()) "无" else {
                "跳过${friendHits.size}（${friendHits.first().second.take(10)}）"
            }
            if (friendHits.isNotEmpty()) {
                val subName = friendHits.first().second
                val verdict = "好友弹窗跳过（副行：$subName）"
                statsFlow.update {
                    it.copy(
                        friendFiltered = it.friendFiltered + friendHits.size,
                        lastFriendFilter = friendFilterNote,
                        lastVerdict = verdict,
                    )
                }
            } else {
                statsFlow.update { it.copy(lastFriendFilter = friendFilterNote) }
            }
            val activeRows = rowsAfterFriend
                .map { r ->
                    r.filter {
                        it.confidence <= 0f || it.confidence >= MIN_OCR_LINE_CONF || isRareCatalogLine(it)
                    }
                }
                .filter { it.isNotEmpty() }
            var baseMatches: MutableList<RowMatch> = activeRows.map { matchRow(it) }.toMutableList()
            val categoryHint = effectiveCategoryHint(frame.ts)
            statsFlow.update { it.copy(lastCategoryHint = categoryHint ?: "全部") }
            // 图标模型复核/兜底：OCR 与图标一致才自动记录；冲突或无把握进待确认
            if (baseMatches.isNotEmpty()) {
                for (i in baseMatches.indices) {
                    val m = baseMatches[i]
                    if (!m.toastLike) continue
                    // OCR 高置信且已确认物种时直接入账；短名可能被长名截断时仍交给图标模型消歧
                    if (m.species != null && m.ocrConfident && !catalog.isAmbiguousShortName(m.species)) continue
                    val outcome = runCatching {
                        iconRecognizer.recognize(px, w, h, activeRows.getOrNull(i), categoryHint)
                    }.getOrNull() ?: IconFallbackRecognizer.Outcome(available = false, result = null)
                    baseMatches[i] = reconcileRow(m, outcome)
                }
            }
            // OCR 无有效行/全部被过滤，但吐司视觉已出现：多帧尝试图标模型兜底
            if (friendHits.isEmpty() && !baseMatches.any { it.toastLike } && !hudMenuOverlay &&
                (appeared || isRetry || prev == null || burstActive) &&
                (visual.likelyToast || burstActive)
            ) {
                val outcome = runCatching {
                    iconRecognizer.recognize(px, w, h, null, categoryHint)
                }.getOrNull()
                val icon = outcome?.result
                val sp = icon?.let { if (it.vetoed) null else it.species }
                val autoAccept = outcome?.available == true && icon != null && sp != null &&
                    (icon.strict || (icon.confident && visual.likelyToast &&
                        icon.cosine >= ICON_FALLBACK_AUTO_COS && icon.margin >= ICON_FALLBACK_AUTO_MARGIN))
                if (autoAccept && icon != null && sp != null) {
                    val iq = icon.quality
                    val sLabel = iq?.let { q ->
                        val labels = ArrayList<String>(4)
                        if (q.selectedProb >= 0.5f) labels.add("选中")
                        if (q.cooldownProb >= 0.5f) labels.add("冷却")
                        if (q.newBadgeProb >= 0.5f) labels.add("新")
                        if (q.specialBadgeProb >= 0.5f) labels.add("特殊")
                        labels.joinToString("/")
                    }.orEmpty()
                    baseMatches = mutableListOf(
                        RowMatch(
                            key = sp.id, displayText = sp.name, species = sp,
                            fuzzy = false, candidates = emptyList(), toastLike = true,
                            ocrTexts = emptyList(), ocrCandidate = null, ocrConfident = false,
                            iconSpecies = sp, iconCosine = icon.cosine, iconMargin = icon.margin,
                            iconQuality = iq?.quality?.label.orEmpty(),
                            iconQualityProb = iq?.confidence ?: 0f,
                            iconRadiant = iq != null && iq.quality == IconFallbackRecognizer.IconQuality.Radiant &&
                                iq.probs.getOrNull(4)?.let { it >= 0.55f } == true,
                            iconState = sLabel,
                            consensus = "icon-only",
                        )
                    )
                } else if (ServiceLocator.settings.debugMode) {
                    val note = if (icon == null) "图标兜底：无结果/模型不可用"
                    else "图标兜底：${icon.species?.name ?: "?"}(cos${"%.2f".format(icon.cosine)}/差${"%.2f".format(icon.margin)}) 未达自动门限"
                    statsFlow.update { it.copy(lastPendingReason = note) }
                }
            }
            // 待确认准入门控：必须同时满足真实吐司视觉 + 文本/候选证据；
            // 纯图标猜测、无文本支持、物品/界面名不再刷入待确认。
            val debugOn = ServiceLocator.settings.debugMode
            var dbgEvidence: String? = null
            var dbgPending: String? = null
            for (i in baseMatches.indices) {
                val m = baseMatches[i]
                val row = activeRows.getOrNull(i)
                if (m.toastLike && m.species == null) {
                    val dec = evaluatePendingRow(m, row, px, w, h, categoryHint)
                    if (!dec.allowed) baseMatches[i] = m.copy(toastLike = false)
                    if (debugOn) {
                        dbgEvidence = formatRowEvidence(m, dec.visual)
                        dbgPending = (if (dec.allowed) "待确认：" else "丢弃：") + dec.reason
                    }
                } else if (debugOn && m.toastLike) {
                    dbgEvidence = formatRowEvidence(m, null)
                    dbgPending = "自动：${m.consensus.ifEmpty { "ocr" }}"
                }
                // 菜单/全屏弹窗遮挡主 HUD 时：低置信/未匹配行不再刷入待确认，高置信 OCR 自动入账不受影响
                if (hudMenuOverlay && baseMatches[i].species == null && baseMatches[i].toastLike) {
                    baseMatches[i] = baseMatches[i].copy(toastLike = false)
                    if (debugOn) dbgPending = "抑制：菜单遮挡"
                }
            }
            if (debugOn && dbgEvidence != null) {
                val ev = dbgEvidence
                val pr = dbgPending
                statsFlow.update {
                    it.copy(
                        lastRowEvidence = ev,
                        lastPendingReason = pr ?: it.lastPendingReason,
                    )
                }
            }
            val radiantRows = attributeRadiantRows(activeRows, baseMatches)
            val rowMatches = baseMatches.mapIndexed { idx, m ->
                if (radiantRows.getOrNull(idx) == true || m.iconRadiant) m.copy(radiant = true) else m
            }
            val autoRows = rowMatches.filter { it.toastLike && it.species != null }
            val unresolvedRows = rowMatches.filter { it.toastLike && it.species == null }
            var immediatePendingRows: List<RowMatch> = emptyList()
            if (autoRows.isNotEmpty()) {
                val best = bufferedBest
                if (best != null) {
                    val remaining = best.rows.filter { b -> autoRows.none { a -> sameToastCandidate(b, a) } }
                    if (remaining.isEmpty()) {
                        // 同一弹窗后续清晰帧已确认，取消之前缓存的低置信待确认
                        bufferedBest = null
                        bufferStartTs = 0L
                        bufferAttempts = 0
                        setBufferFastCapture(false)
                    } else {
                        bufferedBest = best.copy(rows = remaining, quality = frameQuality(remaining, best.visualScore))
                    }
                }
                if (unresolvedRows.isNotEmpty()) immediatePendingRows = unresolvedRows
            } else if (unresolvedRows.isNotEmpty()) {
                if (!pendingSuppressed) {
                    updateBuffer(frame.ts, engineUsed, latencyUsed, visual.score, unresolvedRows)
                }
            }
            val anyToastLike = autoRows.isNotEmpty() || unresolvedRows.isNotEmpty()
            if (anyToastLike) {
                lastToastSeenTs = frame.ts
            } else if (pendingSuppressed && lastToastSeenTs > 0L && frame.ts - lastToastSeenTs > SUPPRESS_RESET_MS) {
                pendingSuppressed = false
                setBufferFastCapture(false)
            }
            // 从无白字的背景帧切到有字帧时视为新弹窗，清掉上次残留计数，避免同种弹窗被永久抑制
            if (anyToastLike && (prev == null || prev.ones < 30) && mask.ones >= 40) {
                tracker.reset()
            }
            val trackerInput = autoRows + immediatePendingRows
            val emissions = tracker.update(frame.ts, trackerInput)
            var radiantHandled = false
            var savedCount = 0
            for (emission in emissions) {
                // 对话兜底与吐司可能在同一收获先后出现：短期内同一物种/候选不重复计数
                val dedupKey = emission.species?.id ?: emission.displayText
                if (recentlyPersisted(dialoguePersistedAt, dedupKey, frame.ts, DIALOGUE_TOAST_DEDUP_MS) ||
                    (emission.species == null && recentlyPersisted(dialoguePersistedAt, emission.displayText, frame.ts, DIALOGUE_TOAST_DEDUP_MS))
                ) continue
                val eventId = persist(emission, engineUsed, latencyUsed, frame.ts)
                if (eventId != null) {
                    savedCount++
                    notePersisted(toastPersistedAt, emission, frame.ts)
                    emission.species?.let { sp ->
                        if (ServiceLocator.settings.gameplayMode == SettingsRepository.MODE_AUTO) {
                            inferredCategory = sp.category
                            inferredCategoryAt = frame.ts
                            updateProbeModes(frame.ts)
                        }
                        recordedFlow.tryEmit(
                            RecordedNotice(
                                id = recordedSeq.incrementAndGet(),
                                name = sp.name,
                                radiant = emission.radiant,
                            )
                        )
                    }
                }
                if (emission.radiant && !radiantHandled && activeSessionId != null) {
                    val notify = ServiceLocator.settings.radiantNotifyEnabled
                    val screenshot = ServiceLocator.settings.radiantScreenshotEnabled
                    if (notify || screenshot) {
                        radiantHandled = true
                        val targetAccount = recentAutoRefs.lastOrNull { it.eventId == eventId }?.accountHash
                            ?: ServiceLocator.accounts.activeAccount
                        markRefRadiantHandled(eventId)
                        handleRadiant(emission, screenshot, targetAccount)
                    }
                }
            }
            if (rowMatches.isNotEmpty() || bufferedBest != null) {
                val firstAuto = autoRows.firstOrNull()
                val verdict = when {
                    firstAuto != null -> verdictFor(firstAuto)
                    bufferedBest != null -> "低置信缓存(${bufferAttempts}帧) → 待确认"
                    pendingSuppressed && unresolvedRows.isNotEmpty() -> "低置信已缓存待确认"
                    else -> rowMatches.firstOrNull()?.let { verdictFor(it) } ?: "待确认"
                }
                statsFlow.update { it.copy(lastVerdict = verdict) }
            }
            if (emissions.isNotEmpty()) {
                statsFlow.update {
                    it.copy(
                        eventsEmitted = it.eventsEmitted + savedCount,
                        lastVerdict = if (savedCount == 0) "识别到但会话未激活" else it.lastVerdict,
                    )
                }
            }
        } finally {
            frame.bitmap.recycle()
            frame.dialogue?.let { d -> runCatching { d.recycle() } }
            frame.profile?.let { p -> runCatching { p.recycle() } }
            if (!uidHandedOff) frame.uid?.let { u -> runCatching { u.recycle() } }
        }
    }

    private suspend fun drainUidResults() {
        val generation = uidGeneration.get()
        while (true) {
            val result = uidResults.tryReceive().getOrNull() ?: break
            if (result.generation != generation) continue
            runCatching { applyUidResult(result) }
                .onFailure { android.util.Log.w(TAG, "apply uid result failed", it) }
        }
    }

    private fun markUidProbeInvalid() {
        uidProbeValid = false
        uidProbeResultSeq = uidProbeResultSeq + 1L
        clearPendingUid()
    }

    private suspend fun applyUidResult(result: UidOcrResult) {
        if (!ServiceLocator.settings.autoUidDetect) {
            markUidProbeInvalid()
            return
        }
        val accounts = ServiceLocator.accounts
        val uidText = AccountUidReader.parseUid(result.lines, accounts.knownUids())
        if (uidText == null) {
            markUidProbeInvalid()
            return
        }
        val previous = accounts.activeAccount
        val computed = accounts.hashOf(uidText)
        if (computed == AccountUidReader.DEFAULT_ACCOUNT) {
            markUidProbeInvalid()
            return
        }
        uidProbeValid = true
        uidProbeResultSeq = uidProbeResultSeq + 1L
        if (computed == previous) {
            clearPendingUid()
            lastUidHash = computed
            accounts.setUid(computed, uidText)
            return
        }
        // 已有本地档案时，新 UID 需连续读到两帧才切换，单帧误读不切档
        val directBind = previous == AccountUidReader.DEFAULT_ACCOUNT && accounts.knownAccountsFlow.value.isEmpty()
        if (!directBind) {
            if (pendingUidHash == computed) {
                pendingUidCount++
            } else {
                pendingUidHash = computed
                pendingUidCount = 1
            }
            if (pendingUidCount < UID_CONFIRM_COUNT) {
                statsFlow.update {
                    it.copy(lastAuxState = "检测到新账号，确认中（${pendingUidCount}/$UID_CONFIRM_COUNT）")
                }
                requestUidProbe()
                return
            }
        }
        accounts.remember(computed)
        if (previous == AccountUidReader.DEFAULT_ACCOUNT) {
            // 仅使用默认档案时，识别到真实 UID 后直接接管默认档案数据并切换，不再保留空默认档
            ServiceLocator.harvest.claimDefaultAccount(computed)
            accounts.claimDefaultProfile(computed, uidText)
            RadiantSupport.reassignShotsAccount(ServiceLocator.appContext, AccountUidReader.DEFAULT_ACCOUNT, computed)
        } else {
            accounts.setUid(computed, uidText)
        }
        accounts.setActive(computed)
        lastUidHash = computed
        clearPendingUid()
        resetInferredCategory()
        resetBufferState()
        tracker.reset()
        recentAutoRefs.clear()
        statsFlow.update {
            it.copy(
                lastAuxState = if (previous == AccountUidReader.DEFAULT_ACCOUNT) "已识别账号档案" else "已切换账号档案",
                lastSelfNicknameRead = "账号档案 ${accounts.accountDisplay(computed).name}",
            )
        }
    }

    private suspend fun recognizeAux(key: String, bitmap: Bitmap): RecognizeResult? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val px = auxFingerprintPixels?.takeIf { it.size == w * h }
            ?: IntArray(w * h).also { auxFingerprintPixels = it }
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val fp = computeOcrRoiFingerprint(px, w, h)
        auxOcrCache.lookup(key, fp, SystemClock.elapsedRealtime())?.let { lines ->
            return RecognizeResult(lines, 0L, engine.name)
        }
        val result = runCatching { engine.recognize(bitmap) }.getOrNull() ?: return null
        if (result.lines.isNotEmpty()) {
            auxOcrCache.store(key, fp, result.lines, SystemClock.elapsedRealtime())
        }
        return result
    }

    private suspend fun processProfile(profile: Bitmap) {
        val settings = ServiceLocator.settings
        if (!settings.autoSelfNicknameEnabled || settings.manualSelfNickname.isNotBlank()) return
        val result = recognizeAux("profile", profile) ?: return
        val lines = result.lines.map { it.text to it.confidence }
        val parsed = SelfNicknameReader.parse(lines)
        if (parsed == null) {
            profileCandidate = null
            profileCandidateCount = 0
            statsFlow.update { it.copy(lastSelfNicknameRead = "候选被过滤（低置信/界面词）") }
            return
        }
        val invalid = catalog.matchName(parsed, allowShortNear = false) !is CatalogRepository.MatchResult.NotFound ||
            parsed in nonCreatureNames || isCloseToCatalog(parsed, null)
        if (invalid) {
            profileCandidate = null
            profileCandidateCount = 0
            statsFlow.update { it.copy(lastSelfNicknameRead = "拒绝：疑似物种/物品名（$parsed）") }
            return
        }
        if (parsed == profileCandidate) {
            profileCandidateCount++
        } else {
            profileCandidate = parsed
            profileCandidateCount = 1
        }
        if (profileCandidateCount < 2) {
            statsFlow.update { it.copy(lastSelfNicknameRead = "候选 ${profileCandidateCount}/2：$parsed") }
            return
        }
        val previous = settings.autoSelfNickname
        if (parsed != previous) {
            settings.autoSelfNickname = parsed
            statsFlow.update {
                it.copy(
                    lastAuxState = if (previous.isBlank()) "已读取本机昵称" else "本机昵称已更新",
                    lastSelfNicknameRead = "已确认：$parsed",
                )
            }
        } else {
            statsFlow.update { it.copy(lastSelfNicknameRead = "已确认（未变化）：$parsed") }
        }
        val accounts = ServiceLocator.accounts
        accounts.setAutoNicknameIfAbsent(accounts.activeAccount, parsed)
    }

    private fun isSkippedNicknameRow(queries: Collection<String>): Boolean {
        val settings = ServiceLocator.settings
        val skipNames = settings.nicknameBlacklist + settings.selfNickname
        if (skipNames.isEmpty()) return false
        for (q in queries) {
            val cleaned = ToastText.clean(q)
            val isCatalog = cleaned.length >= 2 &&
                catalog.matchName(cleaned, allowShortNear = true) !is CatalogRepository.MatchResult.NotFound
            if (FriendToastFilter.matchesSkipNickname(q, isCatalog, skipNames)) return true
        }
        return false
    }

    private fun pruneRecent(map: HashMap<String, Long>, now: Long, keepMs: Long = 15_000L) {
        if (map.size > 32) {
            val it = map.entries.iterator()
            while (it.hasNext()) {
                if (now - it.next().value > keepMs) it.remove()
            }
        }
    }

    private fun recentlyPersisted(map: HashMap<String, Long>, key: String, now: Long, windowMs: Long): Boolean {
        val at = map[key] ?: return false
        return now - at in 0..windowMs
    }

    private fun notePersisted(map: HashMap<String, Long>, row: RowMatch, now: Long) {
        val keys = listOfNotNull(
            row.species?.id,
            row.species?.name,
            row.displayText.takeIf { it.isNotBlank() },
        )
        for (k in keys) map[k] = now
        pruneRecent(map, now)
    }

    private fun processBeach(frame: Frame) {
        val thumb = frame.beach ?: return
        if (!wantsBeachProbe) return
        if (lastBeachInferTs > 0L && frame.ts - lastBeachInferTs < BEACH_INFER_INTERVAL_MS) return
        lastBeachInferTs = frame.ts
        val res = runCatching { beachDetector.detect(thumb) }.getOrNull() ?: return
        if (!res.available) return
        val had = beachTargetPresent
        val has = res.targetCount > 0
        beachTargetPresent = has
        if (has) {
            val mode = ServiceLocator.settings.gameplayMode
            if (mode == SettingsRepository.MODE_AUTO && !hudModeOtherTool &&
                (hudModeCategory == null || hudModeCategory == "shore" || hudModeCategory == "insect")
            ) {
                // 赶海目标模型命中时作为自动模式类别软提示，不阻断用户手动模式与 HUD 其他工具
                hudModeCategory = "shore"
                updateProbeModes(frame.ts)
            }
            val note = "赶海目标 ${res.targetCount}${if (res.warning) "·警戒" else ""}"
            statsFlow.update {
                if (it.lastAuxState == note) it else it.copy(
                    lastAuxState = note,
                    lastCategoryHint = effectiveCategoryHint(frame.ts) ?: "全部",
                )
            }
        } else if (had) {
            hudSettleBoostUntil = maxOf(hudSettleBoostUntil, frame.ts + BEACH_SETTLE_BOOST_MS)
            statsFlow.update { it.copy(lastAuxState = "赶海目标消失→提速") }
        }
    }

    private suspend fun processDialogue(frame: Frame, dialogue: Bitmap) {
        if (lastDialogueOcrTs > 0L && frame.ts - lastDialogueOcrTs < DIALOGUE_OCR_INTERVAL_MS) return
        lastDialogueOcrTs = frame.ts
        val result = recognizeAux("dialogue", dialogue) ?: return
        val texts = result.lines.map { it.text.trim() }.filter { it.isNotEmpty() }
        val parsed = DialogueAssist.parse(texts)
        if (parsed == null) {
            val note = "非捕获句：${texts.joinToString("").take(20)}"
            statsFlow.update {
                if (it.lastAuxState == "对话气泡" && it.lastDialogueInfo == note) it else
                    it.copy(lastAuxState = "对话气泡", lastDialogueInfo = note)
            }
            return
        }
        fun showClue(info: String) {
            if (parsed.newCue || parsed.radiant) {
                val note = if (parsed.radiant) "对话焕彩线索" else "对话新图鉴线索"
                statsFlow.update { if (it.lastAuxState == note) it else it.copy(lastAuxState = note) }
            }
            statsFlow.update { if (it.lastDialogueInfo == info) it else it.copy(lastDialogueInfo = info) }
        }
        val parsedName = parsed.name?.takeIf { it.isNotBlank() }
        if (parsedName != null && (isKnownNonCreature(parsedName) || ToastNoise.isUiText(parsedName))) {
            statsFlow.update { it.copy(lastDialogueInfo = "不采纳：非生物/界面名 $parsedName") }
            return
        }
        val exact = parsedName?.let { catalog.exactMatch(it) }
        var fuzzySpecies: Species? = null
        val candidates = ArrayList<Species>()
        if (parsedName != null && exact == null) {
            when (val m = catalog.matchName(parsedName, allowShortNear = true)) {
                is CatalogRepository.MatchResult.Exact -> fuzzySpecies = m.species
                is CatalogRepository.MatchResult.Fuzzy -> fuzzySpecies = m.species
                is CatalogRepository.MatchResult.Ambiguous -> candidates.addAll(m.candidates)
                CatalogRepository.MatchResult.NotFound -> {}
            }
        }
        var rawMatched = false
        if (parsed.radiant && exact == null) {
            // 特写描述句优先按原文出现的最近自动记录物种名 + 图鉴名/别名取最长命中
            val fromRaw = findSpeciesInRaw(parsed.raw, frame.ts)
            if (fromRaw != null) {
                fuzzySpecies = fromRaw
                rawMatched = true
            }
        }
        var autoSpecies = if (parsed.radiant && rawMatched) fuzzySpecies else (exact ?: fuzzySpecies)
        var ambiguousResolved = false
        if (autoSpecies != null && catalog.isAmbiguousShortName(autoSpecies)) {
            val matched = autoSpecies
            val family = catalog.ambiguityFamily(matched)
            val rawAll = (listOf(parsed.raw) + texts).joinToString(" ")
            val rawNorm = TextNormalizer.normalize(rawAll)
            val longer = family
                .filter { it.id != matched.id }
                .filter { rawAll.contains(it.name) || rawNorm.contains(TextNormalizer.normalize(it.name)) }
                .maxByOrNull { it.name.length }
            if (longer != null) {
                autoSpecies = longer
                ambiguousResolved = true
            } else {
                candidates.clear()
                candidates.addAll(family)
                autoSpecies = null
            }
        }
        val canCreateNew = parsed.hasCatchCue && parsedName != null
        val effectiveName = parsedName ?: autoSpecies?.name ?: ""
        if (autoSpecies == null) {
            if (!canCreateNew || effectiveName.isBlank()) {
                showClue("线索：${parsed.raw.take(24)}")
                return
            }
            // 新物种/未收录：仅新图鉴线索或接近图鉴的候选进入待确认，避免把 NPC 闲聊刷进待确认
            val hint = effectiveCategoryHint(frame.ts)
            if (isKnownNonCreature(effectiveName)) {
                statsFlow.update { it.copy(lastDialogueInfo = "不采纳：非生物名 $effectiveName") }
                return
            }
            val nearCatalog = isCloseToCatalog(effectiveName, hint) || candidates.any { closeToName(effectiveName, it.name, lenient = false) }
            val strongNewCue = parsed.newCue && parsed.hasCatchCue &&
                effectiveName.length in 2..8 && effectiveName.all { it in '\u4e00'..'\u9fff' } &&
                ToastNoise.looksLikeBareName(effectiveName) && !isKnownNonCreature(effectiveName)
            val allowPending = nearCatalog ||
                (strongNewCue && PendingGate.thresholds(ServiceLocator.settings.pendingThreshold).allowDialogueNewCue)
            if (!allowPending) {
                statsFlow.update { it.copy(lastDialogueInfo = "不采纳：${parsed.raw.take(20)}") }
                return
            }
            if (recentlyPersisted(toastPersistedAt, effectiveName, frame.ts, DIALOGUE_TOAST_DEDUP_MS) ||
                recentlyPersisted(dialoguePersistedAt, effectiveName, frame.ts, DIALOGUE_SELF_DEDUP_MS)
            ) return
            val row = RowMatch(
                key = "pending:dialogue:$effectiveName",
                displayText = effectiveName,
                species = null,
                fuzzy = false,
                candidates = candidates.take(4),
                toastLike = true,
                ocrTexts = texts,
                radiant = parsed.radiant,
                consensus = "dialogue-missed",
            )
            if (persist(row, "dialogue", result.latencyMs, frame.ts) == null) return
            notePersisted(dialoguePersistedAt, row, frame.ts)
            statsFlow.update {
                it.copy(
                    eventsEmitted = it.eventsEmitted + 1,
                    lastVerdict = "对话待确认「$effectiveName」",
                    lastAuxState = "对话识别",
                    lastDialogueInfo = "待确认：${parsed.raw.take(20)} → $effectiveName",
                )
            }
            return
        }

        val row = RowMatch(
            key = autoSpecies.id,
            displayText = autoSpecies.name,
            species = autoSpecies,
            fuzzy = exact == null || rawMatched || ambiguousResolved,
            candidates = emptyList(),
            toastLike = true,
            ocrTexts = texts,
            radiant = parsed.radiant,
            ocrCandidate = autoSpecies,
            ocrConfident = false,
            consensus = "dialogue",
        )

        // 焕彩特写通常晚于普通吐司：优先回写最近同物种自动记录，避免去重丢弃或重复新增
        if (parsed.radiant) {
            val recent = findRecentRefFor(autoSpecies, frame.ts)
            if (recent != null) {
                val upgraded = if (!recent.radiant) {
                    runCatching { harvest.markEventRadiant(recent.eventId) }.getOrDefault(false)
                } else false
                if (upgraded || recent.radiant) recent.radiant = true
                if (ServiceLocator.settings.gameplayMode == SettingsRepository.MODE_AUTO) {
                    inferredCategory = autoSpecies.category
                    inferredCategoryAt = frame.ts
                    updateProbeModes(frame.ts)
                }
                notePersisted(dialoguePersistedAt, row, frame.ts)
                val notify = ServiceLocator.settings.radiantNotifyEnabled
                val screenshot = ServiceLocator.settings.radiantScreenshotEnabled
                if ((notify || screenshot) && !recent.radiantHandled) {
                    recent.radiantHandled = true
                    handleRadiant(row, screenshot, recent.accountHash)
                }
                statsFlow.update {
                    it.copy(
                        lastVerdict = if (upgraded) "对话焕彩升级 → ${autoSpecies.name}" else "对话焕彩确认 → ${autoSpecies.name}",
                        lastCategoryHint = effectiveCategoryHint(frame.ts) ?: "全部",
                        lastAuxState = "对话识别",
                        lastDialogueInfo = if (upgraded) "焕彩升级 → ${autoSpecies.name}" else "焕彩确认 → ${autoSpecies.name}",
                    )
                }
                return
            }
            if (!canCreateNew) {
                showClue("线索：${parsed.raw.take(24)}")
                return
            }
        } else if (!canCreateNew) {
            showClue("线索：${parsed.raw.take(24)}")
            return
        }

        val dedupKeys = listOfNotNull(autoSpecies.id, autoSpecies.name, parsedName)
        if (dedupKeys.any {
                recentlyPersisted(toastPersistedAt, it, frame.ts, DIALOGUE_TOAST_DEDUP_MS) ||
                    recentlyPersisted(dialoguePersistedAt, it, frame.ts, DIALOGUE_SELF_DEDUP_MS)
            }
        ) {
            statsFlow.update { it.copy(lastDialogueInfo = "去重跳过：$effectiveName") }
            return
        }
        val eventId = persist(row, "dialogue", result.latencyMs, frame.ts) ?: return
        notePersisted(dialoguePersistedAt, row, frame.ts)
        if (ServiceLocator.settings.gameplayMode == SettingsRepository.MODE_AUTO) {
            inferredCategory = autoSpecies.category
            inferredCategoryAt = frame.ts
            updateProbeModes(frame.ts)
        }
        statsFlow.update {
            it.copy(
                eventsEmitted = it.eventsEmitted + 1,
                lastVerdict = "对话补获 → ${autoSpecies.name}",
                lastCategoryHint = effectiveCategoryHint(frame.ts) ?: "全部",
                lastAuxState = "对话识别",
                lastDialogueInfo = "自动：${parsed.raw.take(20)} → ${autoSpecies.name}",
            )
        }
        recordedFlow.tryEmit(
            RecordedNotice(
                id = recordedSeq.incrementAndGet(),
                name = autoSpecies.name,
                radiant = parsed.radiant,
            )
        )
        if (parsed.radiant) {
            val notify = ServiceLocator.settings.radiantNotifyEnabled
            val screenshot = ServiceLocator.settings.radiantScreenshotEnabled
            if (notify || screenshot) {
                val targetAccount = recentAutoRefs.lastOrNull { it.eventId == eventId }?.accountHash
                    ?: ServiceLocator.accounts.activeAccount
                markRefRadiantHandled(eventId)
                handleRadiant(row, screenshot, targetAccount)
            }
        }
    }

    private fun isCloseToCatalog(raw: String, categoryHint: String?): Boolean {
        val cleaned0 = ToastText.clean(raw)
        if (cleaned0.length !in 2..10) return false
        if (cleaned0.any { it !in '\u4e00'..'\u9fff' }) return false
        if (isKnownNonCreature(cleaned0) || ToastNoise.isUiText(cleaned0)) return false
        val cleaned = ToastText.fixOcrTypos(cleaned0)
        val maxDist = when {
            cleaned.length <= 2 -> 0
            cleaned.length <= 5 -> 1
            else -> 2
        }
        fun matches(names: List<String>): Boolean {
            for (n in names) {
                if (kotlin.math.abs(n.length - cleaned.length) > maxDist) continue
                val d = NameFuzzy.editDistance(n, cleaned)
                if (d > maxDist) continue
                if (d >= 2 && !(n.first() == cleaned.first() && n.last() == cleaned.last() &&
                        kotlin.math.abs(n.length - cleaned.length) <= 1)) continue
                return true
            }
            return false
        }
        val primary = catalog.lexiconNamesFor(categoryHint)
        if (primary.isNotEmpty() && matches(primary)) return true
        if (categoryHint != null) return matches(catalog.lexiconNames)
        return false
    }

    private data class PendingDecision(
        val allowed: Boolean,
        val reason: String,
        val visual: RowToastVisual,
    )

    private fun evaluatePendingRow(
        m: RowMatch,
        row: List<LineBox>?,
        pixels: IntArray,
        w: Int,
        h: Int,
        categoryHint: String?,
    ): PendingDecision {
        val emptyVisual = RowToastVisual(-999f, false, 0f, 0f, false)
        if (row.isNullOrEmpty()) return PendingDecision(false, "无行框", emptyVisual)
        val gate = PendingGate.thresholds(ServiceLocator.settings.pendingThreshold)
        // 硬前置：必须是真实的暗底胶囊 + 左侧圆形徽章 + 亮字视觉，场景普通白字一律不进待确认
        val visual = analyzeRowToastVisual(pixels, w, h, row)
        if (visual.badgeContrast < gate.minBadgeContrast ||
            visual.darkRatio < gate.minDarkRatio ||
            visual.whiteRatio < gate.minWhiteRatio
        ) {
            val contrast = if (visual.badgeContrast > -900f) visual.badgeContrast.toInt() else -999
            return PendingDecision(
                false,
                "吐司视觉不足（徽章$contrast 暗底${(visual.darkRatio * 100).toInt()}% 亮字${(visual.whiteRatio * 100).toInt()}%）",
                visual,
            )
        }
        val confs = row.map { it.confidence }.filter { it > 0f }
        val rowConf = if (confs.isEmpty()) 1f else confs.average().toFloat()
        if (rowConf < gate.minRowConfidence) {
            return PendingDecision(false, "OCR 行置信过低 ${"%.2f".format(rowConf)}", visual)
        }
        val raw = m.ocrTexts.firstOrNull { ToastText.clean(it).length >= 2 } ?: m.displayText
        val cleanedRaw = ToastText.clean(raw)
        if (cleanedRaw.isEmpty()) return PendingDecision(false, "无有效文本", visual)
        if (isKnownNonCreature(cleanedRaw) || ToastNoise.isUiText(cleanedRaw)) {
            return PendingDecision(false, "非生物/界面文本「${cleanedRaw.take(8)}」", visual)
        }
        val textCandidates = (m.ocrTexts.map { ToastText.clean(it) } + cleanedRaw)
            .filter { it.length in 2..10 }
        val textClose = textCandidates.any { isCloseToCatalog(it, categoryHint) }
        val rawNameLike = textCandidates.any { text ->
            text.length in 2..8 && text.all { it in '\u4e00'..'\u9fff' } &&
                !isKnownNonCreature(text) && ToastNoise.looksLikeBareName(text)
        }
        // 短名同时是多个长名后缀/前缀（如 招潮蟹/清白招潮蟹/丑招潮蟹）时，不能按高置信 OCR 猜基础种
        if (m.consensus == "ocr-ambiguous" && rawNameLike) {
            return PendingDecision(true, "相似物种歧义（${m.ocrCandidate?.name ?: "?"}）", visual)
        }
        val conflict = m.consensus == "conflict"
        if (conflict) {
            if (m.ocrScore < gate.minConflictScore) {
                return PendingDecision(false, "冲突 OCR 分数过低 ${"%.1f".format(m.ocrScore)}", visual)
            }
            // 仅闭集 CTC 评分冲突需要 margin 门槛；模糊/多候选冲突没有 margin，保持原有待确认兜底
            val hasLexScore = m.ocrScore != 0f || m.ocrMargin != 0f
            if (hasLexScore && m.ocrMargin < gate.minConflictMargin) {
                return PendingDecision(false, "冲突 OCR 候选无区分度 ${"%.2f".format(m.ocrMargin)}", visual)
            }
            if (!rawNameLike) return PendingDecision(false, "冲突但 OCR 文本不像名称", visual)
            val ocrTop = m.ocrCandidate
            val candidateRelated = ocrTop != null && textCandidates.any { closeToName(it, ocrTop.name, lenient = false) }
            if (!candidateRelated) return PendingDecision(false, "冲突但 OCR 文本与闭集候选不一致", visual)
            return PendingDecision(true, "OCR/图标冲突（${m.ocrCandidate?.name ?: "?"}/${m.iconSpecies?.name ?: "?"}）", visual)
        }
        if (textClose && rawNameLike && gate.allowTextClose) {
            return PendingDecision(true, "文本近似图鉴", visual)
        }
        // 无严格文本近似时，仅接受与闭集 top 候选文本相关的强候选（用于 4 字物种 2 字 OCR 错字等场景）
        val candidatePlausible = m.ocrCandidate != null &&
            m.ocrScore >= gate.minCandidateScore &&
            rawNameLike &&
            textCandidates.any { closeToName(it, m.ocrCandidate.name, lenient = false) }
        if (candidatePlausible) {
            return PendingDecision(true, "低置信候选 ${m.ocrCandidate?.name ?: "?"}（${"%.1f".format(m.ocrScore)}）", visual)
        }
        if (textClose && rawNameLike) {
            return PendingDecision(false, "文本近似图鉴但当前档位仅接受闭集候选", visual)
        }
        return PendingDecision(false, "文本不近似图鉴且无可靠候选", visual)
    }

    private fun closeToName(raw: String, name: String, lenient: Boolean): Boolean {
        val cleaned = ToastText.clean(raw)
        if (cleaned.length !in 2..10 || cleaned.any { it !in '\u4e00'..'\u9fff' }) return false
        if (kotlin.math.abs(cleaned.length - name.length) > if (lenient) 2 else 1) return false
        val maxDist = when {
            cleaned.length <= 3 -> 1
            cleaned.length == 4 -> if (lenient) 2 else 1
            else -> 2
        }
        return NameFuzzy.editDistance(cleaned, name) <= maxDist
    }

    private fun formatRowEvidence(m: RowMatch, visual: RowToastVisual?): String {
        val sb = StringBuilder()
        if (visual != null) {
            val contrast = if (visual.badgeContrast > -900f) visual.badgeContrast.toInt() else -999
            sb.append("视觉[徽").append(contrast)
                .append(" 暗").append((visual.darkRatio * 100).toInt()).append('%')
                .append(" 亮").append((visual.whiteRatio * 100).toInt()).append("%] ")
        }
        val text = m.ocrTexts.firstOrNull()?.let { ToastText.clean(it).take(10) }.orEmpty()
        val cand = m.ocrCandidate
        if (cand != null) {
            sb.append("闭集 ").append(cand.name).append("(")
                .append("%.1f".format(m.ocrScore)).append('/')
                .append("%.1f".format(m.ocrMargin)).append(") ")
        } else if (text.isNotEmpty()) {
            sb.append("文本「").append(text).append("」 ")
        }
        val iconSp = m.iconSpecies
        if (iconSp != null) {
            sb.append("图标 ").append(iconSp.name)
                .append("(cos").append("%.2f".format(m.iconCosine))
                .append(" 差").append("%.2f".format(m.iconMargin))
            if (m.iconQuality.isNotEmpty()) {
                sb.append(' ').append(m.iconQuality)
                if (m.iconQualityProb > 0f) sb.append("%.2f".format(m.iconQualityProb))
            }
            if (m.iconState.isNotEmpty()) sb.append(' ').append(m.iconState)
            sb.append(") ")
        } else if (m.iconCosine > 0f) {
            sb.append("图标无匹配 ")
        }
        sb.append("共识 ").append(m.consensus.ifEmpty { "—" })
        return sb.toString()
    }

    private fun rowQuality(m: RowMatch): Float {
        var q = 0f
        if (m.ocrCandidate != null) q += 10f + m.ocrScore + m.ocrMargin * 0.1f
        q += m.iconCosine * 0.5f
        if (m.candidates.isNotEmpty()) q += 0.2f
        return q
    }

    private fun frameQuality(rows: List<RowMatch>, visualScore: Float): Float =
        rows.sumOf { rowQuality(it).toDouble() }.toFloat() + visualScore * 0.01f

    private fun updateBuffer(
        ts: Long,
        engineName: String,
        latencyMs: Long,
        visualScore: Float,
        unresolved: List<RowMatch>,
    ) {
        val q = frameQuality(unresolved, visualScore)
        if (bufferStartTs == 0L) {
            bufferStartTs = ts
            bufferAttempts = 1
            bufferedBest = BufferedFrame(ts, engineName, latencyMs, visualScore, unresolved, q)
            setBufferFastCapture(true)
        } else if (ts - bufferStartTs <= BUFFER_WINDOW_MS && bufferAttempts < BUFFER_MAX_ATTEMPTS) {
            bufferAttempts++
            val best = bufferedBest
            if (best == null || q >= best.quality) {
                bufferedBest = BufferedFrame(ts, engineName, latencyMs, visualScore, unresolved, q)
            }
            setBufferFastCapture(bufferAttempts < BUFFER_MAX_ATTEMPTS)
        } else {
            setBufferFastCapture(false)
        }
    }

    private fun sameToastCandidate(buffered: RowMatch, auto: RowMatch): Boolean {
        val sp = auto.species ?: return false
        if (buffered.ocrCandidate?.id == sp.id) return true
        if (buffered.candidates.any { it.id == sp.id }) return true
        if (buffered.iconSpecies?.id == sp.id) return true
        val bt = ToastText.clean(buffered.displayText)
        return bt.isNotEmpty() && (bt == sp.name || bt == ToastText.clean(auto.displayText))
    }

    private suspend fun flushBufferedPending(suppressUntilQuiet: Boolean) {
        val best = bufferedBest
        val hadBuffer = bufferStartTs > 0L
        bufferedBest = null
        bufferStartTs = 0L
        bufferAttempts = 0
        setBufferFastCapture(false)
        if (best == null) {
            pendingSuppressed = if (hadBuffer) suppressUntilQuiet else false
            return
        }
        var saved = 0
        val seen = HashSet<String>()
        for (row in best.rows) {
            if (!row.toastLike || row.species != null) continue
            if (!seen.add(row.key)) continue
            val ok = persist(row, best.engineName, best.latencyMs, best.ts)
            if (ok != null) {
                saved++
            }
        }
        if (saved > 0) {
            statsFlow.update {
                it.copy(
                    eventsEmitted = it.eventsEmitted + saved,
                    lastVerdict = "缓存待确认 → ${best.rows.firstOrNull()?.displayText ?: "未识别"}",
                )
            }
        }
        pendingSuppressed = if (hadBuffer) suppressUntilQuiet else false
    }

    // OCR 闭集评分与图标复核融合：一致才自动记录，冲突或无把握进入待确认
    private fun reconcileRow(m: RowMatch, outcome: IconFallbackRecognizer.Outcome): RowMatch {
        if (!m.toastLike) return m
        val ocrSpecies = m.species
        val ambiguousFamily = ocrSpecies
            ?.takeIf { catalog.isAmbiguousShortName(it) }
            ?.let { catalog.ambiguityFamily(it) }
            .orEmpty()
        val hasAmbiguity = ocrSpecies != null && ambiguousFamily.size > 1
        // 图标模型不可用（加载/推理异常）时：普通高置信 OCR 退化为原判定；
        // 短名可能只是长名的截断（如 招潮蟹 / 清白招潮蟹），必须进入待确认而不是猜基础种
        if (!outcome.available) {
            return if (hasAmbiguity) ambiguousPendingRow(m, ambiguousFamily, null) else m
        }
        val icon = outcome.result
        val iconCandidate = icon?.species?.takeIf { !icon.vetoed }
        val iconConfident = icon != null && icon.confident && iconCandidate != null
        val iconStrict = icon != null && icon.strict && iconCandidate != null
        val ocrTop = m.ocrCandidate ?: m.species
        val ocrTopValid = ocrTop != null && m.ocrScore >= OCR_AGREE_MIN_SCORE
        // 图标品质/状态头输出透传到 RowMatch 与证据 JSON（仅作证据与焕彩软提示，不设硬门禁）
        val iq = icon?.quality
        val qLabel = iq?.quality?.label.orEmpty()
        val qProb = iq?.confidence ?: 0f
        val qRadiant = iq != null &&
            iq.quality == IconFallbackRecognizer.IconQuality.Radiant && iq.probs.getOrNull(4)?.let { it >= 0.55f } == true
        val sLabel = iq?.let { q ->
            val labels = ArrayList<String>(4)
            if (q.selectedProb >= 0.5f) labels.add("选中")
            if (q.cooldownProb >= 0.5f) labels.add("冷却")
            if (q.newBadgeProb >= 0.5f) labels.add("新")
            if (q.specialBadgeProb >= 0.5f) labels.add("特殊")
            labels.joinToString("/")
        }.orEmpty()
        val merged = LinkedHashSet<Species>()
        m.species?.let { merged.add(it) }
        m.ocrCandidate?.let { merged.add(it) }
        m.candidates.forEach { merged.add(it) }

        // 短名可能只是长名的边缘截断：优先用图标识别与图标品质消歧，确认不了就进待确认
        if (hasAmbiguity && ocrSpecies != null) {
            if (icon != null && iconConfident && iconCandidate != null) {
                if (iconCandidate.id == ocrSpecies.id &&
                    iconAgreesWithSpeciesQuality(icon, ocrSpecies)
                ) {
                    return m.copy(
                        key = iconCandidate.id,
                        displayText = iconCandidate.name,
                        species = iconCandidate,
                        fuzzy = false,
                        candidates = emptyList(),
                        toastLike = true,
                        ocrCandidate = iconCandidate,
                        ocrConfident = m.ocrConfident,
                        iconSpecies = iconCandidate,
                        iconCosine = icon.cosine,
                        iconMargin = icon.margin,
                        iconQuality = qLabel,
                        iconQualityProb = qProb,
                        iconRadiant = qRadiant,
                        iconState = sLabel,
                        consensus = "ocr+icon",
                    )
                }
                val sameFamily = ambiguousFamily.any { it.id == iconCandidate.id }
                if (sameFamily && iconAgreesWithSpeciesQuality(icon, iconCandidate)) {
                    return m.copy(
                        key = iconCandidate.id,
                        displayText = iconCandidate.name,
                        species = iconCandidate,
                        fuzzy = false,
                        candidates = emptyList(),
                        toastLike = true,
                        ocrCandidate = ocrSpecies,
                        ocrConfident = false,
                        iconSpecies = iconCandidate,
                        iconCosine = icon.cosine,
                        iconMargin = icon.margin,
                        iconQuality = qLabel,
                        iconQualityProb = qProb,
                        iconRadiant = qRadiant,
                        iconState = sLabel,
                        consensus = "ocr-ambiguous-icon",
                    )
                }
                return ambiguousPendingRow(m, ambiguousFamily, icon)
            }
            return ambiguousPendingRow(m, ambiguousFamily, icon)
        }

        if (iconConfident && icon != null && iconCandidate != null) {
            val ocrSame = ocrTop != null && ocrTop.id == iconCandidate.id
            if (ocrSame && ocrTopValid) {
                val sameAsConfident = m.ocrConfident && ocrTop?.id == iconCandidate.id
                return m.copy(
                    key = iconCandidate.id,
                    displayText = iconCandidate.name,
                    species = iconCandidate,
                    fuzzy = false,
                    candidates = emptyList(),
                    toastLike = true,
                    ocrCandidate = iconCandidate,
                    ocrConfident = sameAsConfident,
                    iconSpecies = iconCandidate,
                    iconCosine = icon.cosine,
                    iconMargin = icon.margin,
                    iconQuality = qLabel,
                    iconQualityProb = qProb,
                    iconRadiant = qRadiant,
                    iconState = sLabel,
                    consensus = if (sameAsConfident) "ocr+icon" else "ocr-low+icon",
                )
            }
            // 短名 OCR 误读常产生多候选（如多种「X鱼」），图标命中候选之一时应视为消歧一致而非冲突
            if (m.candidates.any { it.id == iconCandidate.id } && m.ocrScore >= OCR_AGREE_MIN_SCORE) {
                return m.copy(
                    key = iconCandidate.id,
                    displayText = iconCandidate.name,
                    species = iconCandidate,
                    fuzzy = false,
                    candidates = emptyList(),
                    toastLike = true,
                    ocrCandidate = iconCandidate,
                    ocrConfident = false,
                    iconSpecies = iconCandidate,
                    iconCosine = icon.cosine,
                    iconMargin = icon.margin,
                    iconQuality = qLabel,
                    iconQualityProb = qProb,
                    iconRadiant = qRadiant,
                    iconState = sLabel,
                    consensus = "ocr-candidates+icon",
                )
            }
            if (ocrTop != null && ocrTopValid) {
                val ordered = LinkedHashSet<Species>()
                ordered.add(iconCandidate)
                ordered.addAll(merged)
                return m.copy(
                    key = "pending:conflict:${ocrTop.id}",
                    species = null,
                    fuzzy = false,
                    candidates = ordered.toList().take(4),
                    toastLike = true,
                    iconSpecies = iconCandidate,
                    iconCosine = icon.cosine,
                    iconMargin = icon.margin,
                    iconQuality = qLabel,
                    iconQualityProb = qProb,
                    iconRadiant = qRadiant,
                    iconState = sLabel,
                    consensus = "conflict",
                )
            }
            if (iconStrict) {
                return m.copy(
                    key = iconCandidate.id,
                    displayText = iconCandidate.name,
                    species = iconCandidate,
                    fuzzy = false,
                    candidates = emptyList(),
                    toastLike = true,
                    ocrCandidate = null,
                    ocrConfident = false,
                    iconSpecies = iconCandidate,
                    iconCosine = icon.cosine,
                    iconMargin = icon.margin,
                    iconQuality = qLabel,
                    iconQualityProb = qProb,
                    iconRadiant = qRadiant,
                    iconState = sLabel,
                    consensus = "icon-only",
                )
            }
            val pend = LinkedHashSet<Species>()
            pend.add(iconCandidate)
            pend.addAll(m.candidates)
            return m.copy(
                key = "pending:icon:${iconCandidate.id}",
                displayText = m.displayText.ifBlank { iconCandidate.name },
                species = null,
                fuzzy = false,
                candidates = pend.toList().take(4),
                toastLike = true,
                iconSpecies = iconCandidate,
                iconCosine = icon.cosine,
                iconMargin = icon.margin,
                iconQuality = qLabel,
                iconQualityProb = qProb,
                iconRadiant = qRadiant,
                iconState = sLabel,
                consensus = "icon-only-low",
            )
        }

        // OCR 高置信已在上游直接入账；这里仅在低置信/fuzzy 场景由图标未确认时进入待确认
        if (m.ocrConfident && ocrTop != null) return m

        // OCR 低置信/未命中 + 图标未达确认门槛：进入待确认
        if (iconCandidate != null && icon != null && icon.cosine >= 0.55f && icon.margin >= 0.03f) {
            merged.add(iconCandidate)
        }
        val baseKey = m.ocrCandidate?.id
            ?: m.candidates.firstOrNull()?.id
            ?: m.displayText.takeIf { it.isNotBlank() }
            ?: iconCandidate?.id
            ?: m.key
        return m.copy(
            key = "pending:$baseKey",
            displayText = m.displayText.ifBlank { merged.firstOrNull()?.name ?: "未识别" },
            species = null,
            fuzzy = false,
            candidates = merged.toList().take(4),
            toastLike = true,
            iconSpecies = iconCandidate ?: icon?.species,
            iconCosine = icon?.cosine ?: 0f,
            iconMargin = icon?.margin ?: 0f,
            iconQuality = qLabel,
            iconQualityProb = qProb,
            iconRadiant = qRadiant,
            iconState = sLabel,
            consensus = if (m.candidates.isNotEmpty()) "ocr-low" else "unverified",
        )
    }

    private fun iconAgreesWithSpeciesQuality(
        icon: IconFallbackRecognizer.IconResult,
        species: Species,
    ): Boolean {
        val q = icon.quality ?: return false
        val idx = when (species.quality) {
            Quality.GRAY -> 0
            Quality.PURPLE -> 2
            Quality.GOLD -> 3
            else -> return false
        }
        return q.probs.getOrNull(idx)?.let { it >= 0.55f } == true
    }

    private fun ambiguousPendingRow(
        m: RowMatch,
        family: List<Species>,
        icon: IconFallbackRecognizer.IconResult?,
    ): RowMatch {
        val candidates = LinkedHashSet<Species>()
        icon?.species?.takeIf { !icon.vetoed }?.let { candidates.add(it) }
        family.forEach { candidates.add(it) }
        val iq = icon?.quality
        val qLabel = iq?.quality?.label.orEmpty()
        val qProb = iq?.confidence ?: 0f
        val qRadiant = iq != null &&
            iq.quality == IconFallbackRecognizer.IconQuality.Radiant &&
            iq.probs.getOrNull(4)?.let { it >= 0.55f } == true
        val sLabel = iq?.let { q ->
            val labels = ArrayList<String>(4)
            if (q.selectedProb >= 0.5f) labels.add("选中")
            if (q.cooldownProb >= 0.5f) labels.add("冷却")
            if (q.newBadgeProb >= 0.5f) labels.add("新")
            if (q.specialBadgeProb >= 0.5f) labels.add("特殊")
            labels.joinToString("/")
        }.orEmpty()
        return RowMatch(
            key = "pending:ambiguous:${m.species?.id ?: m.key}",
            displayText = m.species?.name ?: m.displayText,
            species = null,
            fuzzy = true,
            candidates = candidates.toList().take(4),
            toastLike = true,
            ocrTexts = m.ocrTexts,
            radiant = m.radiant,
            ocrCandidate = m.species ?: m.ocrCandidate,
            ocrConfident = false,
            ocrScore = m.ocrScore,
            ocrMargin = m.ocrMargin,
            iconSpecies = icon?.species?.takeIf { !icon.vetoed },
            iconCosine = icon?.cosine ?: 0f,
            iconMargin = icon?.margin ?: 0f,
            iconQuality = qLabel,
            iconQualityProb = qProb,
            iconRadiant = qRadiant,
            iconState = sLabel,
            consensus = "ocr-ambiguous",
        )
    }

    private data class LexiconOutcome(val ranked: List<Pair<Species, Float>>, val margin: Float)

    private fun lexiconOutcome(row: List<LineBox>): LexiconOutcome? {
        val hits = row.flatMap { it.lexicon }
        if (hits.isEmpty()) return null
        val rawCombined = row.joinToString("") { it.text.trim() }
        val cleaned = ToastText.clean(rawCombined)
        // 纯数字/进度文本（如任务 0/3）不参与图鉴闭集；带 ×1 等数量后缀的弹窗清洗后仍可评分
        if (cleaned.isEmpty() && rawCombined.isNotEmpty()) return null
        if (cleaned.isNotEmpty()) {
            if (isKnownNonCreature(cleaned) || ToastNoise.isUiText(cleaned)) return null
            val sentenceChars = "。！？，；：…"
            if (rawCombined.any { it in sentenceChars }) return null
            val nameLike = cleaned.length in 2..8 &&
                cleaned.all { it in '\u4e00'..'\u9fff' } &&
                (ToastText.hasGainMarkers(rawCombined) ||
                    ToastNoise.looksLikeBareName(cleaned) ||
                    BRACKET_NAME.containsMatchIn(rawCombined))
            if (!nameLike) return null
        }
        val best = LinkedHashMap<String, Pair<Species, Float>>()
        for (h in hits) {
            val sp = catalog.exactMatch(h.text) ?: continue
            val prev = best[sp.id]
            if (prev == null || h.score > prev.second) best[sp.id] = sp to h.score
        }
        if (best.isEmpty()) return null
        val ranked = best.values.sortedByDescending { it.second }
        val margin = if (ranked.size >= 2) ranked[0].second - ranked[1].second else 1f
        return LexiconOutcome(ranked, margin)
    }

    private fun bestRawDisplay(ocrTexts: List<String>): String? =
        ocrTexts.map { ToastText.clean(it) }
            .filter { it.length in 2..8 && it.none { c -> c.isDigit() } }
            .filter { it !in nonCreatureNames && !ToastNoise.isUiText(it) }
            .maxByOrNull { it.length }

    // 好友/同岛联机播报过滤：
    // 1) 好友标记/跳过昵称副行连同上方主行整槽跳过；
    // 2) 无自身捕获动词主行 + 下方紧凑昵称副行整槽跳过；
    // 3) 像素级主行白字上移 + 下方灰字副行特征兜底（OCR 漏识副行时仍能拦截）。
    private fun filterFriendRows(
        rows: List<List<LineBox>>,
        pixels: IntArray,
        w: Int,
        h: Int,
    ): Pair<List<List<LineBox>>, List<Pair<String, String>>> {
        if (rows.isEmpty()) return rows to emptyList()
        val info = rows.map { r ->
            FriendToastFilter.RowGeo(
                text = r.joinToString("") { it.text.trim() },
                height = r.map { it.height }.average().let { if (it.isNaN()) 0f else it.toFloat() },
                left = r.minOf { it.left },
                right = r.maxOf { it.right },
                cy = r.map { it.cy }.average().let { if (it.isNaN()) 0f else it.toFloat() },
            )
        }
        fun isCatalogName(text: String): Boolean {
            val cleaned = ToastText.clean(text)
            return cleaned.length >= 2 && catalog.matchName(cleaned, allowShortNear = true) !is CatalogRepository.MatchResult.NotFound
        }
        val catalogFlags = info.map { isCatalogName(it.text) }
        val settings = ServiceLocator.settings
        val skipNames = settings.nicknameBlacklist + settings.selfNickname
        val slotDrops = FriendToastFilter.findFriendSlotDrops(info, catalogFlags, skipNames)
        val drop = slotDrops.drop.toMutableSet()
        val hits = slotDrops.hits.toMutableList()

        // 像素级好友吐司：主行白字上移且下方存在暗灰昵称副行像素
        for (i in info.indices) {
            if (i in drop) continue
            val main = info[i]
            if (main.height <= 0f) continue
            if (!rowLooksLikeFriendToast(pixels, w, h, rows[i])) continue
            val alignedSubs = info.indices.filter { j ->
                if (j == i || j in drop) return@filter false
                val sub = info[j]
                val dy = sub.cy - main.cy
                if (dy < main.height * 0.35f || dy > main.height * 1.8f) return@filter false
                !(kotlin.math.abs(sub.left - main.left) > main.height * 2.2f && sub.left > main.left + main.height * 6f)
            }
            // 属性/焕彩/物种名副行说明更像自己的多行吐司，不按像素好友吐司丢弃
            if (alignedSubs.any { j ->
                    val t = info[j].text
                    catalogFlags[j] || FriendToastFilter.isBenignSubline(t, isCatalogSpecies = false)
                }
            ) continue
            drop.add(i)
            var subText = "灰字副行"
            alignedSubs.forEach { j ->
                if (info[j].text.isNotBlank()) subText = info[j].text
                drop.add(j)
            }
            hits.add(main.text.ifBlank { "好友播报" } to subText)
        }
        if (drop.isEmpty()) return rows to emptyList()
        return rows.filterIndexed { idx, _ -> idx !in drop } to hits
    }

    // 一行 = 同一 cy 的 OCR 行合集；先试整行拼接，再试各段
    private fun matchRow(row: List<LineBox>): RowMatch {
        val parts = row.map { it.text.trim() }.filter { it.isNotEmpty() }
        val ocrTexts = parts
        var fuzzy: CatalogRepository.MatchResult? = null
        var ambiguous: CatalogRepository.MatchResult? = null
        val rawJoined = parts.joinToString("")
        val spacedJoined = parts.joinToString(" ")
        val queries = linkedSetOf(rawJoined, spacedJoined).apply { addAll(parts) }
        // 本机昵称（自动读取/手动）+ 用户跳过名单：命中整行直接跳过，不进匹配/待确认
        if (isSkippedNicknameRow(queries)) {
            return RowMatch(
                key = "skip", displayText = parts.firstOrNull() ?: "", species = null,
                fuzzy = false, candidates = emptyList(), toastLike = false, ocrTexts = ocrTexts,
            )
        }
        val blacklist = ServiceLocator.settings.nicknameBlacklist
        val textCandidates = LinkedHashSet<String>()
        fun addCandidate(raw: String) {
            val cleaned = ToastText.clean(raw)
            if (cleaned.length >= 2) textCandidates.add(cleaned)
        }
        addCandidate(rawJoined)
        addCandidate(spacedJoined)
        parts.map { ToastText.clean(it) }
            .filter { it.length >= 2 }
            .sortedByDescending { it.length }
            .forEach { textCandidates.add(it) }
        val fullCleaned = ToastText.clean(rawJoined)
        val spacedCleaned = ToastText.clean(spacedJoined)
        if ((fullCleaned.length >= 2 && isKnownNonCreature(fullCleaned)) ||
            (spacedCleaned.length >= 2 && spacedCleaned != fullCleaned && isKnownNonCreature(spacedCleaned))
        ) {
            return RowMatch(
                key = "non-creature:${fullCleaned.ifEmpty { spacedCleaned }}",
                displayText = fullCleaned.ifEmpty { spacedCleaned },
                species = null,
                fuzzy = false,
                candidates = emptyList(),
                toastLike = false,
                ocrTexts = ocrTexts,
            )
        }
        // 生僻字形近词修正：如「彩石螃鲏」→「彩石鳑鲏」，整行优先于分段
        for (cleaned in textCandidates.toList()) {
            val fixed = ToastText.fixOcrTypos(cleaned)
            if (fixed != cleaned) {
                catalog.exactMatch(fixed)?.let { sp ->
                    return RowMatch(
                        key = sp.id, displayText = sp.name, species = sp,
                        fuzzy = false, candidates = emptyList(), toastLike = true, ocrTexts = ocrTexts,
                        ocrCandidate = sp, ocrConfident = true, consensus = "ocr-typo-fixed",
                    )
                }
            }
        }
        // 整行拼接优先于分段命中，避免「清白」+「招潮蟹」拆行时先命中基础种「招潮蟹」
        for (cleaned in textCandidates) {
            if (isKnownNonCreature(cleaned)) continue
            catalog.exactMatch(cleaned)?.let { sp ->
                return RowMatch(
                    key = sp.id, displayText = sp.name, species = sp,
                    fuzzy = false, candidates = emptyList(), toastLike = true, ocrTexts = ocrTexts,
                    ocrCandidate = sp, ocrConfident = true, consensus = "ocr",
                )
            }
        }
        // 整行带额外前后缀时按最长包含匹配，仍优先完整长名；
        // 仅接受带获得/数量标记的弹窗行且交给图标复核，避免普通界面长句里出现物种名就直接入账
        val contained = if (ToastText.hasGainMarkers(rawJoined) || ToastText.hasGainMarkers(spacedJoined)) {
            catalog.longestContainedSpecies(fullCleaned)
        } else null
        if (contained != null) {
            return RowMatch(
                key = contained.id, displayText = contained.name, species = contained,
                fuzzy = true, candidates = emptyList(), toastLike = true, ocrTexts = ocrTexts,
                ocrCandidate = contained, ocrConfident = false, consensus = "ocr-contained",
            )
        }
        // PP-OCRv6 图鉴闭集 CTC 评分优先；低置信时不直接返回，继续用原文精确/模糊与图标证据兜底
        val lex = lexiconOutcome(row)
        var lexFallback: RowMatch? = null
        if (lex != null) {
            val top = lex.ranked[0]
            val rankedCandidates = lex.ranked.take(4).map { it.first }
            val confident = top.second >= OCR_CONF_SCORE && lex.margin >= OCR_CONF_MARGIN
            if (confident) {
                return RowMatch(
                    key = top.first.id,
                    displayText = top.first.name,
                    species = top.first,
                    fuzzy = false,
                    candidates = emptyList(),
                    toastLike = true,
                    ocrTexts = ocrTexts,
                    ocrCandidate = top.first,
                    ocrConfident = true,
                    ocrScore = top.second,
                    ocrMargin = lex.margin,
                    consensus = "ocr",
                )
            }
            val rawDisplay = bestRawDisplay(ocrTexts) ?: top.first.name
            lexFallback = RowMatch(
                key = rankedCandidates.joinToString("|") { it.id },
                displayText = rawDisplay,
                species = null,
                fuzzy = false,
                candidates = rankedCandidates,
                toastLike = true,
                ocrTexts = ocrTexts,
                ocrCandidate = top.first,
                ocrConfident = false,
                ocrScore = top.second,
                ocrMargin = lex.margin,
                consensus = "ocr-low",
            )
        }
        for (cleaned in textCandidates) {
            // 已知非生物名/料理不再参与精确/模糊匹配与待确认
            if (isKnownNonCreature(cleaned)) continue
            // 界面短词（金色/钓鱼等）不参与近似匹配，避免误配成金鳟/某种鱼
            if (ToastNoise.isUiText(cleaned)) continue
            val m = catalog.matchName(cleaned, allowShortNear = true)
            when (m) {
                is CatalogRepository.MatchResult.Exact ->
                    return RowMatch(
                        key = m.species.id,
                        displayText = m.species.name,
                        species = m.species,
                        fuzzy = false,
                        candidates = emptyList(),
                        toastLike = true,
                        ocrTexts = ocrTexts,
                        ocrCandidate = m.species,
                        ocrConfident = true,
                        consensus = "ocr",
                    )
                is CatalogRepository.MatchResult.Fuzzy -> if (fuzzy == null) fuzzy = m
                is CatalogRepository.MatchResult.Ambiguous -> if (ambiguous == null) ambiguous = m
                CatalogRepository.MatchResult.NotFound -> {}
            }
        }
        // 括号名兜底（如「某某」等显式包裹）：仅在主流程未精确命中时尝试
        val bracketNames = ocrTexts.flatMap { t -> BRACKET_NAME.findAll(t).map { it.groupValues[1] } }
        for (bracketName in bracketNames) {
            val cand = ToastText.clean(bracketName)
            if (cand.length !in 2..12) continue
            if (cand in blacklist || isKnownNonCreature(cand)) continue
            if (ToastNoise.isUiText(cand)) continue
            when (val bm = catalog.matchName(cand, allowShortNear = true)) {
                is CatalogRepository.MatchResult.Exact ->
                    return RowMatch(
                        key = bm.species.id, displayText = bm.species.name, species = bm.species,
                        fuzzy = false, candidates = emptyList(), toastLike = true, ocrTexts = ocrTexts,
                        ocrCandidate = bm.species, ocrConfident = true, consensus = "ocr",
                    )
                is CatalogRepository.MatchResult.Fuzzy -> if (fuzzy == null) fuzzy = bm
                else -> {}
            }
        }
        val f = fuzzy
        if (f is CatalogRepository.MatchResult.Fuzzy) {
            return RowMatch(
                key = f.species.id, displayText = f.species.name, species = f.species,
                fuzzy = true, candidates = listOf(f.species), toastLike = true, ocrTexts = ocrTexts,
                ocrCandidate = f.species, ocrConfident = false, consensus = "ocr-fuzzy",
            )
        }
        val a = ambiguous
        if (a is CatalogRepository.MatchResult.Ambiguous) {
            return RowMatch(
                a.candidates.map { it.id }.sorted().joinToString("|"),
                a.candidates.first().name, null, true, a.candidates, true, ocrTexts,
                ocrCandidate = a.candidates.firstOrNull(),
                ocrConfident = false,
                consensus = "ocr-ambiguous",
            )
        }
        // 闭集低置信候选兜底（未找到更精确的原文匹配时）
        lexFallback?.let { return it }
        // 未收录：带获得标记，或纯中文物种名样式（弹窗只显示裸名称）都进待确认
        val best = bestRawDisplay(ocrTexts)
        val sentenceChars = "。！？，；：…"
        val toastLike = best != null &&
            rawJoined.none { it in sentenceChars } &&
            (queries.any { ToastText.hasGainMarkers(it) } || ToastNoise.looksLikeBareName(best))
        return RowMatch(
            key = best ?: ocrTexts.joinToString("").ifEmpty { "?" },
            displayText = best ?: ocrTexts.firstOrNull() ?: "",
            species = null,
            fuzzy = false,
            candidates = emptyList(),
            toastLike = toastLike,
            ocrTexts = ocrTexts,
            ocrCandidate = null,
            ocrConfident = false,
            consensus = "ocr-missed",
        )
    }

    private fun handleRadiant(emission: RowMatch, screenshot: Boolean, accountHash: String) {
        val ctx = ServiceLocator.appContext
        val name = emission.species?.name ?: emission.displayText.ifBlank { "未知物种" }
        val speciesId = emission.species?.id
        if (!screenshot) {
            RadiantSupport.notifyRadiant(ctx, name, speciesId)
            return
        }
        // 从 MediaProjection 获取当前整屏帧，保留焕彩特写画面；失败时退回传入裁剪帧
        val copy = runCatching { ServiceLocator.fullFrameProvider?.invoke() }.getOrNull()
        ServiceLocator.appScope.launch(Dispatchers.IO) {
            val saved = if (copy != null) {
                try {
                    RadiantSupport.saveScreenshot(ctx, copy, name, speciesId, accountHash = accountHash)
                } finally {
                    runCatching { copy.recycle() }
                }
            } else {
                false
            }
            RadiantSupport.notifyRadiant(
                ctx,
                name,
                speciesId,
                screenshotSaved = saved,
                screenshotRequested = true,
            )
        }
    }

    private fun verdictFor(m: RowMatch): String = when {
        m.species != null && m.consensus == "ocr-ambiguous-icon" -> "相似物种图标确认 → ${m.species.name}"
        m.species != null && m.consensus == "ocr+icon" -> "OCR+图标一致 → ${m.species.name}"
        m.species != null && m.consensus == "ocr-low+icon" -> "OCR低置信+图标一致 → ${m.species.name}"
        m.species != null && m.consensus == "ocr-candidates+icon" -> "OCR候选+图标一致 → ${m.species.name}"
        m.species != null && m.consensus == "icon-only" -> "图标识别 → ${m.species.name}"
        m.species != null && !m.fuzzy -> "精确匹配 → ${m.displayText}"
        m.species != null -> "近似匹配 → ${m.displayText}"
        m.consensus == "conflict" ->
            "冲突 → 待确认（OCR ${m.ocrCandidate?.name ?: "?"} / 图标 ${m.iconSpecies?.name ?: "?"}）"
        m.consensus == "ocr-ambiguous" ->
            "相似物种歧义 → 待确认「${m.displayText}」"
        m.candidates.isNotEmpty() -> "低置信/含糊 → 待确认「${m.displayText}」"
        m.toastLike -> "未收录/未确认 → 待确认「${m.displayText}」"
        else -> "非弹窗文本"
    }

    private suspend fun persist(m: RowMatch, engineName: String, latencyMs: Long, ts: Long): String? {
        val sessionId = activeSessionId ?: return null
        val evidence = JSONObject()
            .put("engine", engineName)
            .put("latencyMs", latencyMs)
            .put("fuzzy", m.fuzzy)
            .put("cleaned", m.displayText)
            .put("radiant", m.radiant)
            .put("texts", JSONArray(m.ocrTexts))
            .put("consensus", m.consensus)
            .put("ocrConfident", m.ocrConfident)
            .put("ocrScore", m.ocrScore.toDouble())
            .put("ocrMargin", m.ocrMargin.toDouble())
            .put("iconCosine", m.iconCosine.toDouble())
            .put("iconMargin", m.iconMargin.toDouble())
            .put("iconQuality", m.iconQuality)
            .put("iconQualityProb", m.iconQualityProb.toDouble())
            .put("iconRadiant", m.iconRadiant)
            .put("iconState", m.iconState)
        m.ocrCandidate?.let {
            evidence.put("ocrCandidateId", it.id).put("ocrCandidateName", it.name)
        }
        m.iconSpecies?.let {
            evidence.put("iconSpeciesId", it.id).put("iconSpeciesName", it.name)
        }
        val ids = JSONArray()
        m.candidates.forEach { ids.put(it.id) }
        evidence.put("candidateIds", ids)
        if (m.species != null) {
            val eventId = harvest.addAutoEvent(
                sessionId = sessionId,
                species = m.species,
                quality = m.species.quality ?: Quality.UNKNOWN,
                capturedAt = ts,
                evidenceJson = evidence.toString(),
                isRadiant = m.radiant,
            )
            recentAutoRefs.addLast(
                RecentAutoRef(
                    eventId = eventId,
                    species = m.species,
                    sessionId = sessionId,
                    ts = ts,
                    accountHash = ServiceLocator.accounts.activeAccount,
                    radiant = m.radiant,
                ),
            )
            val cutoff = ts - RADIANT_UPGRADE_WINDOW_MS * 2
            while (recentAutoRefs.size > 24 || (recentAutoRefs.isNotEmpty() && recentAutoRefs.first().ts < cutoff && recentAutoRefs.size > 12)) {
                recentAutoRefs.removeFirst()
            }
            return eventId
        }
        harvest.addPendingEvent(
            sessionId = sessionId,
            nameSnapshot = m.displayText,
            category = "",
            capturedAt = ts,
            evidenceJson = evidence.toString(),
            isRadiant = m.radiant,
        )
        return ""
    }

    private fun findRecentRefFor(species: Species, ts: Long): RecentAutoRef? {
        val session = activeSessionId ?: return null
        val matches = recentAutoRefs.filter { ref ->
            ref.sessionId == session &&
                (ref.species.id == species.id || ref.species.name == species.name) &&
                ts - ref.ts in -1000L..RADIANT_UPGRADE_WINDOW_MS
        }
        // 同物种连续捕获时优先升级尚未标记焕彩的最近记录
        return matches.lastOrNull { !it.radiant } ?: matches.lastOrNull()
    }

    private fun findSpeciesInRaw(raw: String, ts: Long): Species? {
        val entries = ArrayList<Pair<String, Species>>()
        val session = activeSessionId
        for (ref in recentAutoRefs) {
            if (ref.sessionId == session && ts - ref.ts in -1000L..RADIANT_UPGRADE_WINDOW_MS) {
                entries.add(ref.species.name to ref.species)
            }
        }
        for (sp in catalog.all()) {
            entries.add(sp.name to sp)
            sp.aliases.forEach { alias -> if (alias.isNotBlank()) entries.add(alias.trim() to sp) }
        }
        return DialogueAssist.findLongestMention(raw, entries)
    }

    private fun markRefRadiantHandled(eventId: String?) {
        if (eventId.isNullOrBlank()) return
        recentAutoRefs.firstOrNull { it.eventId == eventId }?.radiantHandled = true
    }

    private companion object {
        const val TAG = "RecognitionController"
        val BRACKET_NAME = Regex("[「『【《]([^」』】》\\s]{2,12})[」』】》]")
        const val OCR_CONF_SCORE = -1.0f
        const val OCR_CONF_MARGIN = 0.5f
        const val OCR_AGREE_MIN_SCORE = -2.5f
        const val BUFFER_WINDOW_MS = 750L
        const val BUFFER_MAX_ATTEMPTS = 3
        const val TOAST_BURST_MS = 900L
        const val TOAST_BURST_MAX_FRAMES = 5
        const val ICON_FALLBACK_AUTO_COS = 0.78f
        const val ICON_FALLBACK_AUTO_MARGIN = 0.08f
        const val SUPPRESS_RESET_MS = 1200L
        const val MIN_OCR_LINE_CONF = 0.50f
        const val RARE_LINE_MIN_CONF = 0.30f
        const val FRIEND_STRUCT_MIN_CONF = 0.28f
        const val RADIANT_UPGRADE_WINDOW_MS = 6_000L
        const val WEAK_OCR_MIN_GAP_MS = 1_600L
        const val WEAK_OCR_STRONG_CHANGE_DIFF = 0.35f
        const val AUTO_CATEGORY_TTL_MS = 10 * 60_000L
        const val HUD_CLASSIFY_INTERVAL_MS = 350L
        const val HUD_SETTLE_BOOST_MS = 1200L
        const val HUD_MENU_HIDDEN_SAMPLES = 2
        const val HUD_MENU_UNKNOWN_CLEAR_SAMPLES = 3
        const val BITE_ASSIST_MS = 2500L
        const val DIALOGUE_OCR_INTERVAL_MS = 450L
        const val DIALOGUE_SELF_DEDUP_MS = 2500L
        const val DIALOGUE_TOAST_DEDUP_MS = 4000L
        const val BEACH_INFER_INTERVAL_MS = 1000L
        const val BEACH_SETTLE_BOOST_MS = 1500L
        const val UID_CONFIRM_COUNT = 2
    }
}
