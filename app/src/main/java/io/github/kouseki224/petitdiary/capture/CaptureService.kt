package io.github.kouseki224.petitdiary.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import io.github.kouseki224.petitdiary.MainActivity
import io.github.kouseki224.petitdiary.R
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.util.AppNotificationIcons
import io.github.kouseki224.petitdiary.util.TimeUtil
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private data class UidGlyphMask(
    val bits: BooleanArray,
    val ones: Int,
    val whiteRatio: Float,
) {
    fun diffCount(other: UidGlyphMask?): Int {
        if (other == null || other.bits.size != bits.size) return bits.size
        var diff = 0
        for (i in bits.indices) if (bits[i] != other.bits[i]) diff++
        return diff
    }
}

class CaptureService : Service() {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null
    private var lastCaptureUptime = 0L
    private var lastHudSampleUptime = 0L
    private var lastBeachSampleUptime = 0L
    private var lastProfileSampleUptime = 0L
    private var lastUidCheckUptime = 0L
    private var lastUidOcrUptime = 0L
    private var lastUidMask: UidGlyphMask? = null
    private var pendingUidMask: UidGlyphMask? = null
    private var pendingUidMaskStable = 0
    private var handledUidEpoch = 0L
    private var uidForceProbe = false
    private var uidForceNotBefore = 0L
    private var seenUidResultSeq = 0L
    private var uidBackoffIndex = 0
    private var uidNextRetryAt = 0L
    private var uidProbeSentAsBackoff = false
    private var audioRecord: AudioRecord? = null
    private var audioThread: Thread? = null
    @Volatile private var audioRunning = false
    private var sessionId = 0L
    private var sessionAccount = ""
    private var sessionDayKey = ""
    private var cropBuffer: ByteBuffer? = null
    private var rowScratch: ByteArray? = null
    private var surfaceDetached = false
    private var captureJob: Job? = null
    @Volatile private var destroyed = false
    private var autoFloatActive = false
    private val interruptions = mutableListOf<Pair<Long, Long>>()
    private var pausedSince: Long? = null
    private var stallRetried = false
    private var captureWidth = 0
    private var captureHeight = 0
    private var captureDensityDpi = 0
    private var displayManager: DisplayManager? = null
    private var displayListener: DisplayManager.DisplayListener? = null

    private data class CaptureMetrics(val width: Int, val height: Int, val densityDpi: Int)

    private val orientationDebounce = Runnable {
        if (!destroyed) handleDisplayMetricsChange()
    }

    // 录屏等外部原因可能让画面帧停掉而服务还活着，超过阈值就收尾并提醒用户重开
    private val stallWatchdog = object : Runnable {
        override fun run() {
            // 暂停时主动摘掉 VirtualDisplay 的 Surface，不再有帧产出，看门狗不判中断
            if (ServiceLocator.controller.paused || ServiceLocator.controller.autoPaused) {
                lastCaptureUptime = SystemClock.uptimeMillis()
                stallRetried = false
                handler?.postDelayed(this, 5000L)
                return
            }
            val idleMs = SystemClock.uptimeMillis() - lastCaptureUptime
            if (idleMs >= STALL_TIMEOUT_MS) {
                if (!stallRetried) {
                    // 恢复记录后偶发画面流未重新挂上：先强制重挂一次 Surface 再给一个超时周期
                    stallRetried = true
                    lastCaptureUptime = SystemClock.uptimeMillis()
                    surfaceDetached = true
                    syncVirtualDisplaySurface()
                    handler?.postDelayed(this, STALL_TIMEOUT_MS)
                } else {
                    notifyInterrupted()
                    stopSelf()
                }
            } else {
                handler?.postDelayed(this, STALL_TIMEOUT_MS - idleMs)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
                @Suppress("DEPRECATION")
                val data = intent?.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
                if (data == null || resultCode == 0) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                // 已在录制或初始化中，忽略重复 START，避免旧录屏资源泄漏/并发写同一字段
                if (captureJob?.isActive == true || projection != null || virtualDisplay != null || sessionId != 0L) {
                    return START_NOT_STICKY
                }
                ServiceLocator.setCaptureActive(true)
                // 新一次记录不继承上次的手动暂停状态
                ServiceLocator.settings.paused = false
                ServiceLocator.controller.setPaused(false)
                // 先按暂停起步，等前台检测确认游戏在前台再开始识别，避免把我们自己 App 的画面记进去
                ServiceLocator.controller.setAutoPaused(true)
                if (!startAsForeground()) {
                    ServiceLocator.setCaptureActive(false)
                    ServiceLocator.controller.setAutoPaused(false)
                    ServiceLocator.controller.setPaused(false)
                    Toast.makeText(this, "无法开始记录：系统拒绝了录屏前台服务", Toast.LENGTH_LONG).show()
                    stopSelf()
                    return START_NOT_STICKY
                }
                startCapture(resultCode, data)
                applyAutoFloatOnStart()
                return START_NOT_STICKY
            }
        }
    }

    private fun applyAutoFloatOnStart() {
        if (!ServiceLocator.settings.floatAutoFollowCapture) return
        if (!android.provider.Settings.canDrawOverlays(this)) return
        autoFloatActive = true
        ServiceLocator.settings.floatEnabled = true
        ServiceLocator.notifyFloatConfigChanged()
        FloatWindowService.sync(this, true)
    }

    private fun applyAutoFloatOnStop() {
        if (!autoFloatActive) return
        autoFloatActive = false
        // 停止记录后保留悬浮窗，方便直接再次开始；隐藏仍由悬浮窗内「隐藏」或设置开关控制
    }

    private fun startAsForeground(): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "收获记录", NotificationManager.IMPORTANCE_LOW)
            )
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                !ForegroundStartGate.mediaProjectionAllowed(this)
            ) {
                error("mediaProjection app-op denied")
            }
            startForeground(
                NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        }.onFailure { Log.e(TAG, "startForeground failed", it) }.isSuccess
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, CaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("正在记录收获")
            .setContentText("屏幕识别运行中，点击返回应用")
            .setContentIntent(openIntent)
            .addAction(R.drawable.ic_stat_stop, "停止", stopIntent)
            .setOngoing(true)
        AppNotificationIcons.largeIcon(this)?.let { builder.setLargeIcon(it) }
        return builder.build()
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        captureJob = ServiceLocator.appScope.launch {
            resetUidProbeState()
            try {
                val sid = ServiceLocator.harvest.startSession()
                if (destroyed) {
                    runCatching { ServiceLocator.harvest.closeSession(sid) }
                    return@launch
                }
                sessionId = sid
                sessionAccount = ServiceLocator.accounts.activeAccount
                sessionDayKey = TimeUtil.gameDayKey(System.currentTimeMillis())
                ServiceLocator.controller.start(sid)
                resetUidProbeState()
                ServiceLocator.controller.requestUidProbe()
                currentCoroutineContext().ensureActive()
                if (destroyed) return@launch
                setupProjection(resultCode, data)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "start capture failed", e)
                if (!destroyed) runCatching { stopSelf() }
            }
        }
    }

    private fun readDisplayMetrics(): CaptureMetrics {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            CaptureMetrics(bounds.width(), bounds.height(), resources.configuration.densityDpi)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            CaptureMetrics(dm.widthPixels, dm.heightPixels, dm.densityDpi)
        }
    }

    private fun setupProjection(resultCode: Int, data: Intent) {
        if (destroyed) return
        val metrics = readDisplayMetrics()
        val width = metrics.width
        val height = metrics.height
        captureWidth = width
        captureHeight = height
        captureDensityDpi = metrics.densityDpi

        val thread = HandlerThread("capture-reader", android.os.Process.THREAD_PRIORITY_BACKGROUND).also { it.start() }
        handlerThread = thread
        val h = Handler(thread.looper)
        handler = h

        val projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val proj = projectionManager.getMediaProjection(resultCode, data)
        if (proj == null) {
            stopSelf()
            return
        }
        projection = proj
        ServiceLocator.fullFrameProvider = { captureFullFrame() }
        proj.registerCallback(projectionCallback, h)
        runCatching { startAudioCapture(proj) }

        val reader = ImageReader.newInstance(width, height, android.graphics.PixelFormat.RGBA_8888, 3)
        imageReader = reader
        reader.setOnImageAvailableListener({ r -> onImageAvailable(r) }, h)

        virtualDisplay = proj.createVirtualDisplay(
            "petitdiary-capture", width, height, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface, null, h,
        )
        registerDisplayListener(h)
        lastCaptureUptime = SystemClock.uptimeMillis()
        h.postDelayed(stallWatchdog, STALL_TIMEOUT_MS)
        h.post(foregroundCheck)
    }

    private fun registerDisplayListener(h: Handler) {
        val dm = getSystemService(DISPLAY_SERVICE) as? DisplayManager ?: return
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) {
                if (displayId != Display.DEFAULT_DISPLAY) return
                h.removeCallbacks(orientationDebounce)
                h.postDelayed(orientationDebounce, ROTATION_DEBOUNCE_MS)
            }
        }
        displayManager = dm
        displayListener = listener
        runCatching { dm.registerDisplayListener(listener, h) }
    }

    private fun handleDisplayMetricsChange() {
        val vd = virtualDisplay ?: return
        val h = handler ?: return
        val m = readDisplayMetrics()
        if (m.width == captureWidth && m.height == captureHeight && m.densityDpi == captureDensityDpi) return
        // 先摘掉旧 Surface，避免旧分辨率帧继续回调；再换新尺寸 reader 并复用同一个 VirtualDisplay
        // （Android 14+ 同一 MediaProjection 不允许再次 createVirtualDisplay）
        runCatching { vd.surface = null }
        val oldReader = imageReader
        imageReader = null
        runCatching { oldReader?.setOnImageAvailableListener(null, null) }
        runCatching { oldReader?.close() }
        val newReader = runCatching {
            ImageReader.newInstance(m.width, m.height, android.graphics.PixelFormat.RGBA_8888, 3)
        }.getOrElse {
            Log.w(TAG, "create resized reader failed", it)
            stopSelf()
            return
        }
        newReader.setOnImageAvailableListener({ r -> onImageAvailable(r) }, h)
        imageReader = newReader
        captureWidth = m.width
        captureHeight = m.height
        captureDensityDpi = m.densityDpi
        cropBuffer = null
        rowScratch = null
        resetUidProbeState()
        ServiceLocator.controller.requestUidProbe()
        runCatching { imageReader?.acquireLatestImage()?.close() }
        val resized = runCatching {
            vd.resize(m.width, m.height, m.densityDpi)
            vd.surface = newReader.surface
        }.isSuccess
        if (!resized) {
            Log.w(TAG, "resize virtual display failed")
            notifyInterrupted()
            stopSelf()
            return
        }
        lastCaptureUptime = SystemClock.uptimeMillis()
        stallRetried = false
        surfaceDetached = false
        if (ServiceLocator.controller.paused || ServiceLocator.controller.autoPaused) {
            runCatching { vd.surface = null }
            surfaceDetached = true
            runCatching { imageReader?.acquireLatestImage()?.close() }
        }
    }

    private val foregroundCheck = object : Runnable {
        override fun run() {
            // 只有游戏在前台时才识别；其它应用/无权限取不到前台包名暂停。
            // 本应用以 MIUI 小窗/多窗口悬浮在游戏上时游戏仍在后面，不暂停。
            val screenOn = runCatching {
                (getSystemService(POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
            }.getOrDefault(true)
            val inGame = screenOn && if (ServiceLocator.settings.autoPause) {
                val game = cachedGamePackage()
                val (top, gameResumed) = runCatching { pollForeground() }.getOrDefault(null to false)
                // 游戏 Activity 仍处于 resumed 时即使上面叠了系统浮层/小窗也继续识别；
                // 本应用以小窗悬浮且系统已暂停游戏时由 appInMultiWindow 兜底
                gameResumed || top == game || (top == packageName && ServiceLocator.appInMultiWindow)
            } else {
                true
            }
            ServiceLocator.controller.setAutoPaused(!inGame)
            trackPauseState(System.currentTimeMillis())
            syncVirtualDisplaySurface()
            if (inGame) maybeRolloverGameDaySession()
            handler?.postDelayed(this, 2000L)
        }
    }

    // 与历史/统计的 06:00 游戏日保持一致：跨日后结束旧场次并开启新场次
    private fun maybeRolloverGameDaySession() {
        val sid = sessionId
        if (sid == 0L) return
        val currentDay = TimeUtil.gameDayKey(System.currentTimeMillis())
        if (sessionDayKey.isBlank()) {
            sessionDayKey = currentDay
            return
        }
        if (currentDay == sessionDayKey) return
        val oldAccount = sessionAccount
        val ranges = snapshotInterruptions(System.currentTimeMillis())
        sessionId = 0L
        sessionDayKey = ""
        interruptions.clear()
        pausedSince = null
        ServiceLocator.appScope.launch {
            runCatching { ServiceLocator.harvest.closeSession(sid, ranges) }
            val next = runCatching { ServiceLocator.harvest.startSession() }.getOrNull()
            if (next != null && !destroyed && ServiceLocator.accounts.activeAccount == oldAccount) {
                sessionId = next
                sessionAccount = oldAccount
                sessionDayKey = TimeUtil.gameDayKey(System.currentTimeMillis())
                ServiceLocator.controller.start(next)
            }
        }
    }

    // 记录暂停/切后台区间，结算时从游玩时长中扣除
    private fun trackPauseState(now: Long) {
        synchronized(interruptions) {
            val paused = ServiceLocator.controller.paused || ServiceLocator.controller.autoPaused
            if (paused) {
                if (pausedSince == null) pausedSince = now
            } else {
                pausedSince?.let { s ->
                    if (now > s) interruptions.add(s to now)
                    pausedSince = null
                }
            }
        }
    }

    private fun snapshotInterruptions(now: Long): List<Pair<Long, Long>> = synchronized(interruptions) {
        pausedSince?.let { s ->
            if (now > s) interruptions.add(s to now)
            pausedSince = null
        }
        interruptions.toList()
    }

    // 暂停时直接把 VirtualDisplay 的 Surface 置空，停止以屏幕刷新率持续合成（发烫主要来源之一）
    private fun syncVirtualDisplaySurface() {
        val vd = virtualDisplay ?: return
        val shouldPause = ServiceLocator.controller.paused || ServiceLocator.controller.autoPaused
        if (shouldPause && !surfaceDetached) {
            runCatching { vd.surface = null }
            surfaceDetached = true
            runCatching { imageReader?.acquireLatestImage()?.close() }
        } else if (!shouldPause && surfaceDetached) {
            runCatching { vd.surface = imageReader?.surface }
            surfaceDetached = false
            lastCaptureUptime = SystemClock.uptimeMillis()
            // 恢复采集即补一次 UID 识别；短暂手动暂停/恢复也覆盖
            ServiceLocator.controller.requestUidProbe()
        }
    }

    @Volatile private var lastForegroundPackage: String? = null
    private val activeActivities = LinkedHashMap<String, Long>()
    private var lastEventTimestamp = 0L
    private var lastUsageStatsFallbackAt = 0L
    @Volatile private var cachedGamePackageKey: String? = null
    @Volatile private var cachedGamePackageValue: String = io.github.kouseki224.petitdiary.util.GameLauncher.GAME_PACKAGE
    @Volatile private var cachedGamePackageAt = 0L

    private fun cachedGamePackage(): String {
        val custom = ServiceLocator.settings.gamePackage.trim()
        val now = SystemClock.uptimeMillis()
        if (custom != cachedGamePackageKey || now - cachedGamePackageAt >= 60_000L) {
            cachedGamePackageValue = io.github.kouseki224.petitdiary.util.GameLauncher.gamePackage(this)
            cachedGamePackageKey = custom
            cachedGamePackageAt = now
        }
        return cachedGamePackageValue
    }

    private fun isIgnoredForegroundPackage(pkg: String): Boolean =
        pkg == "com.android.systemui" ||
            pkg.contains("inputmethod") ||
            pkg.contains("permissioncontroller") ||
            pkg == "com.android.packageinstaller" ||
            pkg.contains("securitycenter")

    // 增量维护「当前仍在 resumed 的 Activity」集合：浮层/系统弹窗暂停后自动移除，不会像 last-resumed 那样卡在错误包名
    private fun pollForeground(): Pair<String?, Boolean> {
        val um = getSystemService(USAGE_STATS_SERVICE) as? android.app.usage.UsageStatsManager ?: return null to false
        val now = System.currentTimeMillis()
        val game = cachedGamePackage()
        val from = if (lastEventTimestamp > 0L) lastEventTimestamp else now - 10 * 60_000L
        val events = runCatching { um.queryEvents(from, now) }.getOrNull()
        if (events != null) {
            val e = android.app.usage.UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.timeStamp > lastEventTimestamp) lastEventTimestamp = e.timeStamp
                val pkg = e.packageName ?: continue
                if (isIgnoredForegroundPackage(pkg)) continue
                val cls = e.className ?: ""
                val key = if (cls.isEmpty()) pkg else "$pkg/$cls"
                when (e.eventType) {
                    android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED,
                    android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                        activeActivities.remove(key)
                        activeActivities[key] = e.timeStamp
                    }
                    android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED,
                    android.app.usage.UsageEvents.Event.ACTIVITY_STOPPED -> {
                        if (cls.isNotEmpty()) {
                            activeActivities.remove(key)
                        } else {
                            val it = activeActivities.keys.iterator()
                            while (it.hasNext()) {
                                val k = it.next()
                                if (k == pkg || k.startsWith("$pkg/")) it.remove()
                            }
                        }
                    }
                    android.app.usage.UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                        if (cls.isNotEmpty()) activeActivities.remove(key)
                    }
                }
            }
        }
        val expireBefore = now - 30 * 60_000L
        activeActivities.entries.removeAll { it.value < expireBefore }
        var gameResumed = activeActivities.keys.any { it == game || it.startsWith("$game/") }
        var top = activeActivities.maxByOrNull { it.value }?.key?.substringBefore('/')
        val shouldFallback = top == null && (now - lastUsageStatsFallbackAt >= 15_000L || lastForegroundPackage == game)
        if (shouldFallback) {
            val stats = runCatching {
                um.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_DAILY, now - 24 * 3600_000L, now)
            }.getOrNull()
            if (stats != null) {
                lastUsageStatsFallbackAt = now
                top = stats.filter { it.lastTimeUsed > 0 && !isIgnoredForegroundPackage(it.packageName ?: "") }
                    ?.maxByOrNull { it.lastTimeUsed }?.packageName
                if (top == game && !gameResumed) {
                    activeActivities["$game/"] = now
                    gameResumed = true
                }
            }
        }
        if (top == null) top = lastForegroundPackage
        if (top != null) lastForegroundPackage = top
        return top to gameResumed
    }

    private fun notifyInterrupted() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(ALERT_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(ALERT_CHANNEL_ID, "记录中断提醒", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("识别已中断")
            .setContentText("屏幕画面采集停止，请回到应用重新开始记录")
            .setContentIntent(openIntent)
            .setAutoCancel(true)
        AppNotificationIcons.largeIcon(this)?.let { builder.setLargeIcon(it) }
        manager.notify(ALERT_NOTIFICATION_ID, builder.build())
    }

    private fun onImageAvailable(reader: ImageReader) {
        if (reader !== imageReader) {
            runCatching { reader.acquireLatestImage()?.close() }
            return
        }
        if (ServiceLocator.controller.paused || ServiceLocator.controller.autoPaused) {
            // 暂停时立即摘掉 Surface，不再继续接收 60fps 合成帧
            syncVirtualDisplaySurface()
            return
        }
        if (surfaceDetached) syncVirtualDisplaySurface()
        val now = SystemClock.uptimeMillis()
        val baseInterval = (1000f / ServiceLocator.settings.sampleFps.coerceAtLeast(0.5f)).toLong().coerceAtLeast(100)
        val intervalMs = if (ServiceLocator.controller.fastCaptureRequested) {
            minOf(baseInterval, FAST_CAPTURE_INTERVAL_MS)
        } else baseInterval
        if (now - lastCaptureUptime < intervalMs) {
            runCatching { reader.acquireLatestImage()?.close() }
            return
        }
        val activeAccount = ServiceLocator.accounts.activeAccount
        if (sessionId != 0L && sessionAccount != activeAccount) {
            val ranges = snapshotInterruptions(System.currentTimeMillis())
            val oldSession = sessionId
            sessionId = 0L
            sessionAccount = activeAccount
            sessionDayKey = ""
            ServiceLocator.controller.setAutoPaused(true)
            ServiceLocator.appScope.launch {
                runCatching { ServiceLocator.harvest.closeSession(oldSession, ranges) }
                val next = runCatching { ServiceLocator.harvest.startSession() }.getOrNull()
                if (next != null && !destroyed && ServiceLocator.accounts.activeAccount == activeAccount) {
                    sessionId = next
                    sessionDayKey = TimeUtil.gameDayKey(System.currentTimeMillis())
                    ServiceLocator.controller.start(next)
                    ServiceLocator.controller.setAutoPaused(false)
                }
            }
            interruptions.clear()
            pausedSince = null
            runCatching { reader.acquireLatestImage()?.close() }
            return
        }
        if (sessionId == 0L) {
            runCatching { reader.acquireLatestImage()?.close() }
            return
        }
        lastCaptureUptime = now
        stallRetried = false
        var image: Image? = null
        var dialogueBitmap: Bitmap? = null
        var profileBitmap: Bitmap? = null
        var uidBitmap: Bitmap? = null
        try {
            image = reader.acquireLatestImage() ?: return
            val bitmap = cropRegion(image, captureWidth, captureHeight) ?: return
            var hud: io.github.kouseki224.petitdiary.recognition.HudFrameInput? = null
            var bite: io.github.kouseki224.petitdiary.recognition.BiteVisualResult? = null
            var beach: io.github.kouseki224.petitdiary.recognition.BeachThumb? = null
            if (now - lastHudSampleUptime >= HUD_SAMPLE_INTERVAL_MS) {
                lastHudSampleUptime = now
                hud = runCatching {
                    io.github.kouseki224.petitdiary.recognition.HudSlotSampler.sample(image, captureWidth, captureHeight)
                }.getOrNull()
                dialogueBitmap = runCatching {
                    io.github.kouseki224.petitdiary.recognition.DialogueAssist.sample(image, captureWidth, captureHeight)
                }.getOrNull()
                if (ServiceLocator.controller.wantsBiteVisualProbe) {
                    bite = runCatching {
                        io.github.kouseki224.petitdiary.recognition.BiteVisualDetector.detect(image, captureWidth, captureHeight)
                    }.getOrNull()
                }
                if (ServiceLocator.controller.wantsBeachProbe && now - lastBeachSampleUptime >= BEACH_SAMPLE_INTERVAL_MS) {
                    lastBeachSampleUptime = now
                    beach = runCatching {
                        io.github.kouseki224.petitdiary.recognition.BeachSampler.sample(image, captureWidth, captureHeight)
                    }.getOrNull()
                }
            }
            if (ServiceLocator.controller.shouldReadSelfNickname && now - lastProfileSampleUptime >= PROFILE_SAMPLE_INTERVAL_MS) {
                lastProfileSampleUptime = now
                profileBitmap = runCatching {
                    io.github.kouseki224.petitdiary.recognition.SelfNicknameReader.sample(image, captureWidth, captureHeight)
                }.getOrNull()
            }
            val uidController = ServiceLocator.controller
            if (ServiceLocator.settings.autoUidDetect && uidController.wantsUidProbe) {
                val epoch = uidController.uidProbeEpoch
                if (epoch != handledUidEpoch) {
                    handledUidEpoch = epoch
                    uidForceProbe = true
                    uidForceNotBefore = now + UID_EVENT_SETTLE_MS
                    lastUidCheckUptime = 0L
                    lastUidMask = null
                    pendingUidMask = null
                    pendingUidMaskStable = 0
                    uidBackoffIndex = 0
                    uidNextRetryAt = 0L
                }
                if (now - lastUidCheckUptime >= UID_CHECK_INTERVAL_MS) {
                    lastUidCheckUptime = now
                    val resultSeq = uidController.uidProbeResultSeq
                    if (resultSeq != seenUidResultSeq) {
                        seenUidResultSeq = resultSeq
                        if (uidController.uidProbeValid) {
                            uidBackoffIndex = 0
                            uidNextRetryAt = 0L
                        } else {
                            uidBackoffIndex = if (uidProbeSentAsBackoff) {
                                (uidBackoffIndex + 1).coerceAtMost(UID_BACKOFF_MS.lastIndex)
                            } else 0
                            uidNextRetryAt = now + UID_BACKOFF_MS[uidBackoffIndex]
                        }
                    }
                    val mask = runCatching { uidGlyphMask(image, captureWidth, captureHeight) }.getOrNull()
                    val maskValid = mask != null && mask.ones in UID_MASK_MIN_CELLS..UID_MASK_MAX_CELLS &&
                        mask.whiteRatio in UID_MASK_MIN_RATIO..UID_MASK_MAX_RATIO
                    if (maskValid && mask != null) {
                        val prevPending = pendingUidMask
                        if (prevPending != null && mask.diffCount(prevPending) <= UID_MASK_STABLE_DIFF) {
                            pendingUidMaskStable++
                        } else {
                            pendingUidMask = mask
                            pendingUidMaskStable = 1
                        }
                    } else {
                        pendingUidMask = null
                        pendingUidMaskStable = 0
                    }
                    val stable = maskValid && pendingUidMaskStable >= 2
                    val sinceOcr = now - lastUidOcrUptime
                    val forceDue = uidForceProbe && now >= uidForceNotBefore && sinceOcr >= UID_MIN_OCR_GAP_MS &&
                        (maskValid || now >= uidForceNotBefore + UID_FORCE_FALLBACK_MS)
                    val changeDue = !uidForceProbe && maskValid && stable && mask != null &&
                        mask.diffCount(lastUidMask) >= UID_MASK_CHANGE_DIFF && sinceOcr >= UID_CHANGE_MIN_GAP_MS
                    val backoffDue = !uidForceProbe && !uidController.uidProbeValid &&
                        now >= uidNextRetryAt && sinceOcr >= UID_MIN_OCR_GAP_MS
                    if (forceDue || changeDue || backoffDue) {
                        lastUidOcrUptime = now
                        uidProbeSentAsBackoff = backoffDue
                        uidNextRetryAt = now + UID_BACKOFF_MS[uidBackoffIndex]
                        if (maskValid && mask != null) lastUidMask = mask
                        pendingUidMask = null
                        pendingUidMaskStable = 0
                        if (forceDue) uidForceProbe = false
                        uidBitmap = runCatching { cropUidRoi(image, captureWidth, captureHeight) }.getOrNull()
                    }
                }
            }
            ServiceLocator.controller.submit(
                bitmap,
                System.currentTimeMillis(),
                hud,
                dialogueBitmap,
                bite,
                beach,
                profileBitmap,
                uidBitmap,
            )
            dialogueBitmap = null
            profileBitmap = null
            uidBitmap = null
        } catch (e: Exception) {
            Log.w(TAG, "capture frame failed", e)
        } finally {
            runCatching { dialogueBitmap?.recycle() }
            runCatching { profileBitmap?.recycle() }
            runCatching { uidBitmap?.recycle() }
            runCatching { image?.close() }
        }
    }

    private fun startAudioCapture(projection: MediaProjection) {
        if (!ServiceLocator.settings.biteAudioEnabled) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val config = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(io.github.kouseki224.petitdiary.recognition.BiteAudioDetector.REQUIRED_SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()
        val minBuf = AudioRecord.getMinBufferSize(
            format.sampleRate,
            format.channelMask,
            format.encoding,
        ).coerceAtLeast(4096)
        val record = AudioRecord.Builder()
            .setAudioPlaybackCaptureConfig(config)
            .setAudioFormat(format)
            .setBufferSizeInBytes(minBuf * 2)
            .build()
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { record.release() }
            return
        }
        audioRecord = record
        audioRunning = true
        runCatching { record.startRecording() }
        val detector = io.github.kouseki224.petitdiary.recognition.BiteAudioDetector(format.sampleRate)
        val t = Thread({
            val shortBuf = ShortArray(960)
            val floatBuf = FloatArray(960)
            try {
                while (audioRunning) {
                    val n = record.read(shortBuf, 0, shortBuf.size)
                    if (n <= 0) {
                        if (n < 0) break
                        continue
                    }
                    for (i in 0 until n) floatBuf[i] = shortBuf[i] / 32768f
                    if (detector.feed(floatBuf, n)) {
                        ServiceLocator.controller.submitAudioBite()
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "audio capture stopped", e)
            }
        }, "fishing-audio").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 2
            start()
        }
        audioThread = t
    }

    private fun stopAudioCapture() {
        audioRunning = false
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        audioThread = null
    }

    private fun cropRegion(image: Image, screenW: Int, screenH: Int): Bitmap? {
        val region = ServiceLocator.settings.region
        if (!region.isValid()) return null
        val left = (region.left * screenW).toInt().coerceIn(0, screenW - 2)
        val top = (region.top * screenH).toInt().coerceIn(0, screenH - 2)
        val right = (region.right * screenW).toInt().coerceIn(left + 1, screenW)
        val bottom = (region.bottom * screenH).toInt().coerceIn(top + 1, screenH)

        val plane = image.planes[0]
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val cw = right - left
        val ch = bottom - top
        val rowBytes = cw * 4
        val size = rowBytes * ch
        val buf = cropBuffer?.takeIf { it.capacity() == size }
            ?: ByteBuffer.allocate(size).also { cropBuffer = it }
        val row = rowScratch?.takeIf { it.size == rowBytes }
            ?: ByteArray(rowBytes).also { rowScratch = it }
        val src = plane.buffer
        buf.clear()
        for (y in 0 until ch) {
            src.position((top + y) * rowStride + left * pixelStride)
            src.get(row)
            buf.put(row)
        }
        buf.flip()
        // 只取目标区域的像素（全屏拷贝每帧约 18MB 内存带宽，是持续发热的主要来源）
        val crop = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        crop.copyPixelsFromBuffer(buf)
        return crop
    }

    // 仅在需要保存焕彩特写时调用：从当前 MediaProjection Image 读取整屏 RGBA（一次性全屏拷贝）。
    // ImageReader 必须由采集 Handler 线程独占访问；调用方在工作线程等待结果。
    fun captureFullFrame(): Bitmap? {
        if (destroyed || ServiceLocator.controller.paused || ServiceLocator.controller.autoPaused) return null
        val h = handler ?: return null
        if (Looper.myLooper() == h.looper) return captureFullFrameOnHandler()
        val lock = ReentrantLock()
        val done = lock.newCondition()
        var completed = false
        var abandoned = false
        var result: Bitmap? = null
        val posted = h.post {
            val bmp = if (lock.withLock { !abandoned }) {
                runCatching { captureFullFrameOnHandler() }.getOrNull()
            } else {
                null
            }
            lock.withLock {
                completed = true
                if (abandoned) {
                    if (bmp != null && !bmp.isRecycled) runCatching { bmp.recycle() }
                } else {
                    result = bmp
                }
                done.signalAll()
            }
        }
        if (!posted) return null
        lock.withLock {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(800L)
            while (!completed) {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0L) {
                    abandoned = true
                    return null
                }
                try {
                    done.awaitNanos(remaining)
                } catch (e: InterruptedException) {
                    abandoned = true
                    Thread.currentThread().interrupt()
                    return null
                }
            }
            return result
        }
    }

    private fun captureFullFrameOnHandler(): Bitmap? {
        if (destroyed || ServiceLocator.controller.paused || ServiceLocator.controller.autoPaused) return null
        val reader = imageReader ?: return null
        val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return null
        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val w = captureWidth
            val h = captureHeight
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            if (w <= 0 || h <= 0 || pixelStride < 3 || rowStride < w * pixelStride) return null
            val rowBytes = w * 4
            val buf = ByteBuffer.allocate(rowBytes * h)
            val row = ByteArray(rowBytes)
            val src = plane.buffer
            if (src.limit() < (h - 1) * rowStride + (w - 1) * pixelStride + 3) return null
            buf.clear()
            for (y in 0 until h) {
                src.position(y * rowStride)
                if (pixelStride == 4) {
                    src.get(row, 0, rowBytes)
                } else {
                    for (x in 0 until w) {
                        val idx = x * pixelStride
                        row[x * 4] = src.get(idx)
                        row[x * 4 + 1] = src.get(idx + 1)
                        row[x * 4 + 2] = src.get(idx + 2)
                        row[x * 4 + 3] = 0xFF.toByte()
                    }
                }
                buf.put(row)
            }
            buf.flip()
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.copyPixelsFromBuffer(buf) }
        } finally {
            runCatching { image.close() }
        }
    }

    private fun resetUidProbeState() {
        lastUidCheckUptime = 0L
        lastUidOcrUptime = 0L
        lastUidMask = null
        pendingUidMask = null
        pendingUidMaskStable = 0
        handledUidEpoch = ServiceLocator.controller.uidProbeEpoch
        uidForceProbe = false
        uidForceNotBefore = 0L
        seenUidResultSeq = ServiceLocator.controller.uidProbeResultSeq
        uidBackoffIndex = 0
        uidNextRetryAt = 0L
        uidProbeSentAsBackoff = false
    }

    // 只取右下角 UID 条里的亮白低饱和文字，忽略背后透明游戏画面；
    // 用粗粒度白色字形掩码做变化检测，避免场景动画导致频繁 UID OCR。
    private fun uidGlyphMask(image: Image, screenW: Int, screenH: Int): UidGlyphMask? {
        val (left, top, w, h) = io.github.kouseki224.petitdiary.data.AccountUidReader.uidRoi(screenW, screenH)
        if (w <= 0 || h <= 0) return null
        val plane = image.planes.firstOrNull() ?: return null
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        if (pixelStride < 3) return null
        val src = plane.buffer
        val limit = src.limit()
        val counts = IntArray(UID_MASK_GRID_W * UID_MASK_GRID_H)
        var whiteSamples = 0
        var totalSamples = 0
        val step = maxOf(1, h / 32)
        var y = 0
        while (y < h) {
            val sy = top + y
            val rowBase = sy * rowStride
            val gy = ((y.toLong() * UID_MASK_GRID_H) / h).toInt().coerceIn(0, UID_MASK_GRID_H - 1)
            var x = 0
            while (x < w) {
                val sx = left + x
                val idx = rowBase + sx * pixelStride
                if (idx + 2 < limit) {
                    val c0 = src.get(idx).toInt() and 0xFF
                    val c1 = src.get(idx + 1).toInt() and 0xFF
                    val c2 = src.get(idx + 2).toInt() and 0xFF
                    val mx = maxOf(c0, c1, c2)
                    val mn = minOf(c0, c1, c2)
                    if (mx >= 200 && mx - mn <= 50) {
                        val gx = ((x.toLong() * UID_MASK_GRID_W) / w).toInt().coerceIn(0, UID_MASK_GRID_W - 1)
                        counts[gy * UID_MASK_GRID_W + gx]++
                        whiteSamples++
                    }
                    totalSamples++
                }
                x += step
            }
            y += step
        }
        if (totalSamples <= 0) return null
        val bits = BooleanArray(counts.size) { counts[it] > 0 }
        var ones = 0
        for (b in bits) if (b) ones++
        val ratio = whiteSamples.toFloat() / totalSamples
        return UidGlyphMask(bits, ones, ratio)
    }

    private fun cropUidRoi(image: Image, screenW: Int, screenH: Int): Bitmap? {
        val (left, top, w, h) = io.github.kouseki224.petitdiary.data.AccountUidReader.uidRoi(screenW, screenH)
        val plane = image.planes.firstOrNull() ?: return null
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        if (pixelStride < 3) return null
        val rowBytes = w * 4
        val buf = ByteBuffer.allocate(rowBytes * h)
        val row = ByteArray(rowBytes)
        val src = plane.buffer
        for (y in 0 until h) {
            val srcBase = (top + y) * rowStride + left * pixelStride
            if (srcBase + (w - 1) * pixelStride + 2 >= src.limit()) return null
            if (pixelStride == 4) {
                src.position(srcBase)
                src.get(row, 0, rowBytes)
            } else {
                for (x in 0 until w) {
                    val idx = srcBase + x * pixelStride
                    row[x * 4] = src.get(idx)
                    row[x * 4 + 1] = src.get(idx + 1)
                    row[x * 4 + 2] = src.get(idx + 2)
                    row[x * 4 + 3] = 0xFF.toByte()
                }
            }
            buf.put(row)
        }
        buf.flip()
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.copyPixelsFromBuffer(buf) }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopSelf()
        }
    }

    override fun onDestroy() {
        destroyed = true
        try {
            runCatching { applyAutoFloatOnStop() }
            runCatching { stopAudioCapture() }
            runCatching { captureJob?.cancel() }
            captureJob = null
            handler?.removeCallbacks(stallWatchdog)
            handler?.removeCallbacks(orientationDebounce)
            displayListener?.let { l -> runCatching { displayManager?.unregisterDisplayListener(l) } }
            displayListener = null
            displayManager = null
            ServiceLocator.setCaptureActive(false)
            runCatching {
                projection?.unregisterCallback(projectionCallback)
            }
            runCatching {
                projection?.stop()
            }
            projection = null
            ServiceLocator.fullFrameProvider = null
            runCatching { virtualDisplay?.release() }
            virtualDisplay = null
            runCatching { imageReader?.close() }
            imageReader = null
            runCatching { handlerThread?.quitSafely() }
            handlerThread = null
            handler = null
            runCatching { ServiceLocator.controller.stop() }
            runCatching { ServiceLocator.controller.setAutoPaused(false) }
            runCatching { ServiceLocator.controller.setPaused(false) }
            val sid = sessionId
            val ranges = runCatching { snapshotInterruptions(System.currentTimeMillis()) }.getOrDefault(emptyList())
            if (sid > 0L) {
                ServiceLocator.appScope.launch {
                    runCatching { ServiceLocator.harvest.closeSession(sid, ranges) }
                }
            }
            sessionId = 0L
            sessionAccount = ""
            sessionDayKey = ""
        } catch (t: Throwable) {
            Log.w(TAG, "capture onDestroy cleanup failed", t)
        } finally {
            super.onDestroy()
        }
    }

    companion object {
        private const val TAG = "CaptureService"
        private const val CHANNEL_ID = "capture"
        private const val ALERT_CHANNEL_ID = "capture-alert"
        private const val NOTIFICATION_ID = 1
        private const val ALERT_NOTIFICATION_ID = 2
        private const val STALL_TIMEOUT_MS = 15_000L
        private const val ROTATION_DEBOUNCE_MS = 120L
        private const val FAST_CAPTURE_INTERVAL_MS = 160L
        private const val HUD_SAMPLE_INTERVAL_MS = 350L
        private const val BEACH_SAMPLE_INTERVAL_MS = 1200L
        private const val PROFILE_SAMPLE_INTERVAL_MS = 600L
        private const val UID_CHECK_INTERVAL_MS = 500L
        private const val UID_MIN_OCR_GAP_MS = 1000L
        private const val UID_CHANGE_MIN_GAP_MS = 8_000L
        private const val UID_EVENT_SETTLE_MS = 350L
        private const val UID_FORCE_FALLBACK_MS = 1_200L
        private const val UID_MASK_GRID_W = 48
        private const val UID_MASK_GRID_H = 12
        private const val UID_MASK_MIN_CELLS = 4
        private const val UID_MASK_MAX_CELLS = 300
        private const val UID_MASK_MIN_RATIO = 0.006f
        private const val UID_MASK_MAX_RATIO = 0.45f
        private const val UID_MASK_STABLE_DIFF = 3
        private const val UID_MASK_CHANGE_DIFF = 8
        private val UID_BACKOFF_MS = longArrayOf(15_000L, 30_000L, 60_000L)
        const val ACTION_START = "io.github.kouseki224.petitdiary.capture.START"
        const val ACTION_STOP = "io.github.kouseki224.petitdiary.capture.STOP"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, CaptureService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, CaptureService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
