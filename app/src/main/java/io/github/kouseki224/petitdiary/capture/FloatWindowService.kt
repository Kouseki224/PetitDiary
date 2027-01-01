package io.github.kouseki224.petitdiary.capture

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View.MeasureSpec
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import io.github.kouseki224.petitdiary.MainActivity
import io.github.kouseki224.petitdiary.data.OverlaySnapshot
import io.github.kouseki224.petitdiary.data.StatsRepository
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.theme.ThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.ThemePaletteResolver
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.recognition.RecognitionController
import io.github.kouseki224.petitdiary.util.OverlayText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

// 悬浮窗使用原生 View（Service 内无 Compose LifecycleOwner，ComposeView 会崩溃）
// 悬浮窗信息条：收起显示 状态+今日条数+预计碎钱；展开显示 三格 KPI + 分类色条 + 最近收获 + 待确认 + 操作
class FloatWindowService : Service() {

    private var wm: WindowManager? = null
    private var capsule: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var expanded = false
    private var shownActive = false
    private var badgeView: LinearLayout? = null
    private var badgeSpacer: View? = null
    private var badgeHintText: TextView? = null
    private var dragTipText: TextView? = null
    private var detail: View? = null
    private var dotView: View? = null
    private var statusText: TextView? = null
    private var normalSummary: LinearLayout? = null
    private var tickerText: TextView? = null
    private var countText: TextView? = null
    private var coinText: TextView? = null
    private var pillText: TextView? = null
    private var stripCatch: TextView? = null
    private var stripHourly: TextView? = null
    private var stripProfit: TextView? = null
    private var segBar: SegBar? = null
    private var fishText: TextView? = null
    private var insectText: TextView? = null
    private var shoreText: TextView? = null
    private var latestText: TextView? = null
    private var radiantText: TextView? = null
    private var pendingRow: LinearLayout? = null
    private var pendingText: TextView? = null
    private var recordBtn: TextView? = null
    private var debugPanel: LinearLayout? = null
    private var debugToggle: TextView? = null
    private var debugSummaryText: TextView? = null
    private var debugDetailScroll: ScrollView? = null
    private var debugDetailText: TextView? = null
    private var cardScroll: BoundedScrollView? = null
    private val debugMetricValues = HashMap<String, TextView>()
    private var debugDetailExpanded = false
    private var handleView: View? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var builtThemeKey: String? = null

    // 配色（跟随应用明暗主题与主题色）
    private var cBg = 0xFFFFFFFF.toInt()
    private var cCard2 = 0xFFF4F0E4.toInt()
    private var cInk = 0xFF35402E.toInt()
    private var cMuted = 0xFF8A9179.toInt()
    private var cLine = 0xFFE7E1CF.toInt()
    private var cAccent = 0xFF4E8D46.toInt()
    private var cOnAccent = 0xFFFFFFFF.toInt()
    private var cGold = 0xFFDD9A2B.toInt()
    private var cWarn = 0xFFF08A4B.toInt()
    private var cButter = 0xFFF3C460.toInt()
    private var cDanger = 0xFFCF5B47.toInt()
    private var cBorder = 0x554E8D46
    private var cStyle = UiStyle.BENTO

    private val uiHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val statsRepo: StatsRepository by lazy { StatsRepository.get(applicationContext) }
    private val snapshotLock = Any()
    private var snapshotRefreshing = false
    private var snapshotRefreshQueued = false
    private var refreshJob: Job? = null
    private var stateJob: Job? = null
    private var tickerJob: Job? = null
    private var statsJob: Job? = null
    @Volatile private var lastSnapshot: OverlaySnapshot? = null
    private var lastActiveShown: Boolean? = null
    private var lastNoFramesShown = false
    private val tickerQueue = ArrayDeque<RecognitionController.RecordedNotice>()
    private var tickerPlaying = false
    private var tickerHideRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE -> stopSelf(startId)
            else -> runCatching { show() }
                .onFailure { Toast.makeText(this, "悬浮窗启动失败：${it.message}", Toast.LENGTH_LONG).show() }
        }
        return START_NOT_STICKY
    }

    private fun show() {
        val mgr = getSystemService(NotificationManager::class.java)
        if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
            mgr.createNotificationChannel(NotificationChannel(CHANNEL_ID, "悬浮窗", NotificationManager.IMPORTANCE_LOW))
        }
        val hint = if (ServiceLocator.settings.floatClickThrough) {
            "穿透中：长按状态点拖动或关闭穿透"
        } else {
            "长按胶囊拖动，点击展开"
        }
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(io.github.kouseki224.petitdiary.R.drawable.ic_stat_notify)
            .setContentTitle("悬浮窗已开启")
            .setContentText(hint)
        io.github.kouseki224.petitdiary.util.AppNotificationIcons.largeIcon(this)?.let { builder.setLargeIcon(it) }
        val notification = builder.build()
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                if (!ForegroundStartGate.specialUseAllowed(this)) error("specialUse app-op denied")
                startForeground(3, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(3, notification)
            }
        }.isSuccess
        if (!started) {
            Toast.makeText(this, "悬浮窗前台服务启动被系统拒绝", Toast.LENGTH_LONG).show()
            ServiceLocator.setFloatVisible(false)
            ServiceLocator.settings.floatEnabled = false
            ServiceLocator.notifyFloatConfigChanged()
            stopSelf()
            return
        }
        // 已在显示：刷新透明度 / 点击穿透 / 主题配置后返回
        if (capsule != null) {
            if (builtThemeKey != themeKey()) rebuildView()
            applyWindowConfig()
            applySnapshot(lastSnapshot)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            // 保留开关为开，引导去系统授权，回到应用后 onResume 会自动重新拉起悬浮窗
            Toast.makeText(this, "请授予「显示在其他应用上层」权限，返回应用后自动显示", Toast.LENGTH_LONG).show()
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            ServiceLocator.setFloatVisible(false)
            stopSelf()
            return
        }
        initColors()
        builtThemeKey = themeKey()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            // 不要加 FLAG_SECURE：会拦截系统截屏/录屏并把悬浮窗在录制中显示为黑块
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            applyPosition(this)
        }
        params = p
        val root = buildView()
        capsule = root
        applyConfigTo(p)
        runCatching { wm?.addView(root, p) }
            .onFailure {
                ServiceLocator.setFloatVisible(false)
                ServiceLocator.settings.floatEnabled = false
                ServiceLocator.notifyFloatConfigChanged()
                stopSelf()
                return
            }
        if (permissionFlowHidden) root.visibility = View.GONE
        if (ServiceLocator.settings.floatClickThrough) ensureHandle()
        showDragHintOnce()
        startPolling()
        startStateObserver()
        startRecordedObserver()
        startStatsObserver()
    }

    private fun initColors() {
        val dark = isDarkTheme()
        val accent = ThemeAccent.fromKey(ServiceLocator.settings.themeAccent)
        val style = UiStyle.fromKey(ServiceLocator.settings.uiStyle)
        val pal = ThemePaletteResolver.resolve(accent, style, dark)
        cStyle = style
        cBg = pal.surface
        cCard2 = pal.surface2
        cInk = pal.ink
        cMuted = pal.muted
        cLine = pal.line
        cAccent = pal.primary
        cOnAccent = pal.primaryInk
        cGold = pal.gold
        cWarn = pal.accentColor
        cButter = pal.butter
        cDanger = pal.danger
        cBorder = if (dark) {
            (cAccent and 0x00FFFFFF) or 0x66000000
        } else {
            (cAccent and 0x00FFFFFF) or 0x4D000000
        }
    }

    private fun isDarkTheme(): Boolean {
        return when (ServiceLocator.settings.themeMode.lowercase()) {
            "dark" -> true
            "light" -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
    }

    private fun themeKey(): String = "${isDarkTheme()}:${ServiceLocator.settings.uiStyle}:${ServiceLocator.settings.themeAccent}"

    private fun rebuildView() {
        val mgr = wm ?: return
        val p = params ?: return
        val old = capsule ?: return
        // 先移除穿透把手，重建主窗后由 applyWindowConfig 重新加到最上层
        removeHandle()
        cancelTicker()
        runCatching { mgr.removeView(old) }
        initColors()
        val root = buildView()
        capsule = root
        applyConfigTo(p)
        applyExpandedState()
        if (permissionFlowHidden) root.visibility = View.GONE
        builtThemeKey = themeKey()
        runCatching { mgr.addView(root, p) }
        if (expanded) root.post { clampWindowIntoBounds() }
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)

    private fun rounded(color: Int, radiusDp: Float, strokeColor: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
            if (strokeColor != null) setStroke(dp(1f), strokeColor)
        }

    /** 悬浮窗卡片也跟随界面样式：禾夏浮岛大圆角，塔法漫游右下大圆/左下切角 */
    private fun styleCardBg(color: Int, strokeColor: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        setStroke(dp(1f), strokeColor)
        if (cStyle == UiStyle.BENTO) {
            cornerRadius = dp(22f).toFloat()
        } else {
            val r = dp(18f).toFloat()
            val small = dp(7f).toFloat()
            cornerRadii = floatArrayOf(r, r, r, r, r, r, small, small)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildView(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // 收起胶囊：● 记录中 今日 19 · 793 碎钱
        val badge = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(cBg, 999f, cBorder)
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
        }
        dotView = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(cAccent)
            }
        }
        badge.addView(dotView, LinearLayout.LayoutParams(dp(8f), dp(8f)).apply { marginEnd = dp(7f) })
        statusText = TextView(this).apply {
            textSize = 11.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cInk)
        }
        badge.addView(statusText)
        // 「今日 N · 碎钱」与实时捕获滚动条共用同一位置：捕获时滑入物种名，结束后恢复常规摘要
        val summaryBox = FrameLayout(this)
        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val label = TextView(this).apply {
            text = "今日"
            textSize = 10.5f
            setTextColor(cMuted)
        }
        summary.addView(label)
        countText = TextView(this).apply {
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cInk)
        }
        summary.addView(countText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(5f) })
        val sep = TextView(this).apply {
            text = "·"
            textSize = 10.5f
            setTextColor(cMuted)
        }
        summary.addView(sep, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(5f); marginEnd = dp(5f) })
        coinText = TextView(this).apply {
            textSize = 11f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cGold)
        }
        summary.addView(coinText)
        normalSummary = summary
        summaryBox.addView(summary, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        tickerText = TextView(this).apply {
            textSize = 11.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cAccent)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        summaryBox.addView(tickerText, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        badge.addView(summaryBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(7f) })
        // 右侧留白：6 点抓手始终显示；展开时露出「长按拖动」文案
        // 注意：weight 占位只在展开（固定 270dp）时 VISIBLE，收起时必须 GONE；
        // 高度必须给固定值，否则普通 View 在 AT_MOST 高度下会被量成整屏高度，把胶囊撑成竖长椭圆
        badgeSpacer = View(this).apply { visibility = View.GONE }
        badge.addView(badgeSpacer, LinearLayout.LayoutParams(0, dp(1f), 1f))
        val badgeRight = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        badgeRight.addView(object : View(this) {
            private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cMuted }
            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                if (w <= 0f || h <= 0f) return
                val r = w * 0.085f
                for (i in 0..1) {
                    val x = w * (if (i == 0) 0.3f else 0.7f)
                    for (j in 0..2) {
                        val y = h * (0.2f + 0.3f * j)
                        canvas.drawCircle(x, y, r, dotPaint)
                    }
                }
            }
        }, LinearLayout.LayoutParams(dp(12f), dp(12f)))
        badgeHintText = TextView(this).apply {
            text = "长按拖动"
            textSize = 8.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cMuted)
            visibility = View.GONE
        }
        badgeRight.addView(badgeHintText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4f) })
        badge.addView(badgeRight, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(7f) })
        badgeView = badge
        root.addView(badge)

        // 首次开启时的拖动提示小气泡（仅显示约 3 秒）
        dragTipText = TextView(this).apply {
            text = "↓ 长按胶囊可拖动位置"
            textSize = 10.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = rounded(0xE018201C.toInt(), 999f)
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            visibility = View.GONE
        }
        root.addView(dragTipText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6f) })

        // 展开卡片：圆角背景放在滚动容器外层，滚动时保留底部圆角，避免被矩形视口裁成直角
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13f), dp(12f), dp(13f), dp(12f))
            visibility = View.VISIBLE
        }
        val bounded = BoundedScrollView(this).apply {
            maxHeightPx = maxExpandedCardPx()
            background = styleCardBg(cBg, cBorder)
            clipToOutline = true
            clipChildren = true
            visibility = View.GONE
        }
        detail = bounded
        cardScroll = bounded
        bounded.addView(card)
        root.addView(
            bounded,
            LinearLayout.LayoutParams(dp(270f), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8f) },
        )

        // 头部：今日记录 + 状态胶囊
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val headTitle = TextView(this).apply {
            text = "今日记录"
            textSize = 10.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cMuted)
        }
        head.addView(headTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        pillText = TextView(this).apply {
            textSize = 9.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
            background = rounded(withAlpha(cAccent, 0x24), 999f)
            setTextColor(cAccent)
        }
        head.addView(pillText)
        card.addView(head, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(9f) })

        // 三格 KPI
        val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun stripCell(valueInit: String, label: String, valueColor: Int, assign: (TextView) -> Unit): View {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                background = rounded(cCard2, 10f)
                setPadding(dp(4f), dp(8f), dp(4f), dp(7f))
            }
            val v = TextView(this).apply {
                text = valueInit
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(valueColor)
                gravity = Gravity.CENTER
                maxLines = 1
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
                setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            }
            assign(v)
            val l = TextView(this).apply {
                text = label
                textSize = 8.5f
                setTextColor(cMuted)
                gravity = Gravity.CENTER
                maxLines = 1
            }
            box.addView(v)
            box.addView(l, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(1f) })
            return box
        }
        val cell1 = stripCell("0 个", "今日收获", cInk) { stripCatch = it }
        val cell2 = stripCell("0.0 个/时", "每小时", cInk) { stripHourly = it }
        val cell3 = stripCell("0 碎钱", "预计收益", cGold) { stripProfit = it }
        strip.addView(cell1, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) })
        strip.addView(cell2, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) })
        strip.addView(cell3, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(strip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2f) })

        // 分类色条
        segBar = SegBar(this).apply {
            colors = intArrayOf(cAccent, cButter, cWarn)
            trackColor = cCard2
        }
        card.addView(segBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(7f)).apply { topMargin = dp(8f) })

        // 图例 + 最近收获
        val legend = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fishText = legendChip("鱼 0")
        insectText = legendChip("虫 0")
        shoreText = legendChip("岸 0")
        legend.addView(fishText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(7f) })
        legend.addView(insectText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(7f) })
        legend.addView(shoreText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) })
        latestText = TextView(this).apply {
            text = "最近：暂无收获"
            textSize = 8.5f
            setTextColor(cMuted)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.END
        }
        legend.addView(latestText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(legend, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5f) })

        // 今日焕彩（有数据时才显示）
        radiantText = TextView(this).apply {
            textSize = 9f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cGold)
            visibility = View.GONE
        }
        card.addView(radiantText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5f) })

        // 待确认条
        pendingRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(withAlpha(cWarn, 0x26), 10f)
            setPadding(dp(9f), dp(7f), dp(9f), dp(7f))
            visibility = View.GONE
            setOnClickListener { openApp() }
        }
        pendingText = TextView(this).apply {
            textSize = 10f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cWarn)
        }
        pendingRow?.addView(pendingText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val goConfirm = TextView(this).apply {
            text = "去确认 ›"
            textSize = 10f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cWarn)
        }
        pendingRow?.addView(goConfirm)
        card.addView(pendingRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8f) })

        // 透明度快捷调节：单行内联滑杆，避免展开卡片被明显撑高
        val opacityRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2f), dp(5f), dp(2f), dp(2f))
        }
        opacityRow.addView(TextView(this).apply {
            text = "透明度"
            textSize = 10f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cInk)
        })
        val opacityValue = TextView(this).apply {
            text = "${(ServiceLocator.settings.floatAlpha * 100).roundToInt()}%"
            textSize = 9.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cAccent)
            gravity = Gravity.END
        }
        opacityRow.addView(
            opacityValue,
            LinearLayout.LayoutParams(dp(38f), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6f) },
        )
        val opacitySlider = MiniSlider(this).apply {
            setColors(cLine, cAccent, cBg, cAccent)
            fraction = ((ServiceLocator.settings.floatAlpha.coerceIn(0.3f, 1f) - 0.3f) / 0.7f)
            onFraction = { f ->
                val alpha = (0.3f + f.coerceIn(0f, 1f) * 0.7f).coerceIn(0.3f, 1f)
                opacityValue.text = "${(alpha * 100).roundToInt()}%"
                val p = params
                if (p != null && ServiceLocator.settings.floatClickThrough) {
                    p.alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        alpha.coerceAtMost(0.8f)
                    } else {
                        alpha
                    }
                    runCatching { wm?.updateViewLayout(capsule, p) }
                } else {
                    capsule?.alpha = alpha
                }
            }
            onFinished = { f ->
                val alpha = ((0.3f + f.coerceIn(0f, 1f) * 0.7f).coerceIn(0.3f, 1f) * 100f).roundToInt() / 100f
                ServiceLocator.settings.floatAlpha = alpha
                ServiceLocator.notifyFloatConfigChanged()
                applyWindowConfig()
                opacityValue.text = "${(alpha * 100).roundToInt()}%"
            }
        }
        opacityRow.addView(
            opacitySlider,
            LinearLayout.LayoutParams(0, dp(26f), 1f).apply { marginStart = dp(4f) },
        )
        card.addView(
            opacityRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2f) },
        )

        // 点击穿透开关（在悬浮窗内直接开启）
        val penRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2f), dp(6f), dp(2f), dp(2f))
            setOnClickListener { enableClickThrough() }
        }
        val penCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        penCol.addView(TextView(this).apply {
            text = "点击穿透"
            textSize = 10f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cInk)
        })
        penCol.addView(TextView(this).apply {
            text = "开启后触摸直落游戏；长按左侧状态点可拖动并关闭"
            textSize = 8f
            setTextColor(cMuted)
        })
        penRow.addView(penCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        penRow.addView(TextView(this).apply {
            text = "开启"
            textSize = 9.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cOnAccent)
            background = rounded(cAccent, 999f)
            setPadding(dp(9f), dp(4f), dp(9f), dp(4f))
        })
        card.addView(penRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4f) })

        // 操作按钮：展开态直接开始/停止记录（不在悬浮窗提供暂停）
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        recordBtn = actionButton("开始记录", ACTION_PRIMARY) {
            if (shownActive || ServiceLocator.captureActive.value) {
                stopCaptureFromOverlay()
            } else {
                startCapturePermissionFlow()
            }
        }
        val openBtn = actionButton("打开应用", ACTION_OUTLINE) { openApp() }
        val hideBtn = actionButton("隐藏", ACTION_DANGER) {
            ServiceLocator.settings.floatEnabled = false
            ServiceLocator.notifyFloatConfigChanged()
            hide()
        }
        actions.addView(recordBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) })
        actions.addView(openBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) })
        actions.addView(hideBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(actions, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })

        // 调试区（仅调试模式显示）：紧凑指标网格 + 两行摘要 + 可展开固定高度滚动详情
        debugMetricValues.clear()
        val dbgPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(cCard2, 10f, cLine)
            setPadding(dp(8f), dp(7f), dp(8f), dp(7f))
            visibility = View.GONE
        }
        debugPanel = dbgPanel
        val dbgHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        dbgHead.addView(
            TextView(this).apply {
                text = "调试面板"
                textSize = 8.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(cMuted)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        debugToggle = TextView(this).apply {
            text = "详情 ▾"
            textSize = 8.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(cAccent)
            setPadding(dp(8f), dp(2f), dp(2f), dp(2f))
            setOnClickListener {
                debugDetailExpanded = !debugDetailExpanded
                updateDebugText()
            }
        }
        dbgHead.addView(debugToggle)
        dbgPanel.addView(dbgHead)
        fun addMetricRow(cells: List<Triple<String, String, Float>>) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
            }
            cells.forEachIndexed { idx, (label, key, weight) ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dp(5f), 0, 0)
                }
                cell.addView(
                    TextView(this).apply {
                        text = label
                        textSize = 7f
                        setTextColor(cMuted)
                        maxLines = 1
                    },
                )
                val value = TextView(this).apply {
                    text = "—"
                    textSize = 9f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(cInk)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                debugMetricValues[key] = value
                cell.addView(value)
                row.addView(
                    cell,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).apply {
                        if (idx < cells.lastIndex) marginEnd = dp(6f)
                    },
                )
            }
            dbgPanel.addView(row)
        }
        addMetricRow(
            listOf(
                Triple("引擎(配/实)", "engine", 1f),
                Triple("图鉴/已记", "count", 1f),
                Triple("耗时", "ms", 1f),
            ),
        )
        addMetricRow(
            listOf(
                Triple("帧 收/识/跳", "frames", 1f),
                Triple("掩码", "mask", 1f),
                Triple("画面视觉", "visual", 1f),
            ),
        )
        addMetricRow(
            listOf(
                Triple("HUD", "hud", 1f),
                Triple("顶部", "top", 1f),
                Triple("类别", "cat", 1f),
            ),
        )
        addMetricRow(
            listOf(
                Triple("本机昵称", "nick", 1.5f),
                Triple("辅助", "aux", 1f),
            ),
        )
        debugSummaryText = TextView(this).apply {
            textSize = 8.5f
            setTextColor(cInk)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(6f), 0, 0)
            setLineSpacing(0f, 1.15f)
        }
        dbgPanel.addView(debugSummaryText)
        val dbgScroll = ScrollView(this).apply {
            visibility = View.GONE
            background = rounded(withAlpha(cLine, 0x33), 8f)
            clipToOutline = true
            setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
            isVerticalScrollBarEnabled = true
        }
        debugDetailText = TextView(this).apply {
            textSize = 8f
            setTextColor(cMuted)
            typeface = android.graphics.Typeface.MONOSPACE
            setLineSpacing(0f, 1.2f)
        }
        dbgScroll.addView(debugDetailText)
        dbgPanel.addView(
            dbgScroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(84f)).apply { topMargin = dp(6f) },
        )
        debugDetailScroll = dbgScroll
        card.addView(
            dbgPanel,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8f)
            },
        )

        // 手势：点击胶囊展开/收起；长按拖动移动位置
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var lastX = 0f
        var lastY = 0f
        var armed = false
        var moved = false
        var dragging = false
        val armDrag = Runnable {
            armed = true
            badge.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        badge.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY
                    lastX = downX; lastY = downY
                    armed = false; moved = false; dragging = false
                    uiHandler.postDelayed(armDrag, 350L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (armed) {
                        dragging = true
                        updatePosition(ev.rawX - lastX, ev.rawY - lastY)
                    } else if (hypot(ev.rawX - downX, ev.rawY - downY) > slop) {
                        moved = true
                        uiHandler.removeCallbacks(armDrag)
                    }
                    lastX = ev.rawX; lastY = ev.rawY
                    true
                }
                MotionEvent.ACTION_UP -> {
                    uiHandler.removeCallbacks(armDrag)
                    if (!armed && !moved) {
                        expanded = !expanded
                        applyExpandedState()
                        applySnapshot(lastSnapshot)
                        if (expanded) capsule?.post { clampWindowIntoBounds() }
                    }
                    armed = false; dragging = false
                    v.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    uiHandler.removeCallbacks(armDrag)
                    armed = false; dragging = false
                    true
                }
                else -> false
            }
        }
        applyExpandedState()
        return root
    }

    // 展开态胶囊撑满卡片同宽并显示「长按拖动」，收起态恢复紧凑只留抓手
    private fun applyExpandedState() {
        detail?.visibility = if (expanded) View.VISIBLE else View.GONE
        badgeHintText?.visibility = if (expanded) View.VISIBLE else View.GONE
        badgeSpacer?.visibility = if (expanded) View.VISIBLE else View.GONE
        badgeView?.let { b ->
            val lp = b.layoutParams as? LinearLayout.LayoutParams ?: return@let
            val target = if (expanded) dp(270f) else LinearLayout.LayoutParams.WRAP_CONTENT
            if (lp.width != target) {
                lp.width = target
                b.layoutParams = lp
            }
        }
        if (expanded) hideDragTip()
    }

    private fun collapseForPermissionFlow() {
        if (expanded) {
            expanded = false
            applyExpandedState()
        }
        hideDragTip()
    }

    private fun stopCaptureFromOverlay() {
        runCatching { stopService(Intent(this, CaptureService::class.java)) }
        // 若录屏服务已自行收尾或处于授权隐藏态，停止操作后仍保持悬浮窗可见
        if (permissionFlowHidden) FloatWindowService.setPermissionFlowHidden(false)
        if (capsule?.visibility != View.VISIBLE) capsule?.visibility = View.VISIBLE
        if (handleView != null) handleView?.visibility = View.VISIBLE
        Toast.makeText(this, "已停止记录", Toast.LENGTH_SHORT).show()
        applySnapshot(lastSnapshot)
        uiHandler.postDelayed({ applySnapshot(lastSnapshot) }, 500L)
    }

    private fun startCapturePermissionFlow() {
        collapseForPermissionFlow()
        FloatWindowService.setPermissionFlowHidden(true)
        runCatching {
            startActivity(
                Intent(this, CapturePermissionActivity::class.java)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TASK or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION,
                    ),
            )
        }.onFailure {
            FloatWindowService.setPermissionFlowHidden(false)
            Toast.makeText(this, "无法打开录屏授权：${it.message ?: "请重试"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun applyPermissionFlowHidden(hidden: Boolean) {
        if (hidden) {
            collapseForPermissionFlow()
            capsule?.visibility = View.GONE
            handleView?.visibility = View.GONE
            return
        }
        collapseForPermissionFlow()
        capsule?.visibility = View.VISIBLE
        handleView?.visibility = View.VISIBLE
        val p = params
        if (p != null && capsule != null) {
            applyPosition(p)
            runCatching { wm?.updateViewLayout(capsule, p) }
            positionHandle(p)
        }
        applySnapshot(lastSnapshot)
        capsule?.post { clampWindowIntoBounds() }
    }

    private fun hideDragTip() {
        val tip = dragTipText ?: return
        tip.animate().cancel()
        tip.alpha = 1f
        tip.visibility = View.GONE
    }

    private fun showDragHintOnce() {
        val s = ServiceLocator.settings
        if (s.floatDragHintShown) return
        s.floatDragHintShown = true
        uiHandler.postDelayed({
            val tip = dragTipText ?: return@postDelayed
            if (capsule == null || expanded) return@postDelayed
            tip.text = if (ServiceLocator.settings.floatClickThrough) "↓ 长按左侧状态点可拖动" else "↓ 长按胶囊可拖动位置"
            tip.alpha = 1f
            tip.visibility = View.VISIBLE
            uiHandler.postDelayed({
                if (tip.visibility != View.VISIBLE) return@postDelayed
                tip.animate().alpha(0f).setDuration(300L).withEndAction {
                    tip.visibility = View.GONE
                    tip.alpha = 1f
                }.start()
            }, 3000L)
        }, 500L)
    }

    private fun legendChip(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 8.5f
        setTextColor(cMuted)
        maxLines = 1
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)

    private fun actionButton(label: String, style: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 10.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(4f), dp(7f), dp(4f), dp(7f))
            when (style) {
                ACTION_PRIMARY -> {
                    background = rounded(cAccent, 9f)
                    setTextColor(cOnAccent)
                }
                ACTION_DANGER -> {
                    background = rounded(Color.TRANSPARENT, 9f, withAlpha(cDanger, 0x66))
                    setTextColor(cDanger)
                }
                else -> {
                    background = rounded(Color.TRANSPARENT, 9f, cLine)
                    setTextColor(cInk)
                }
            }
            setOnClickListener { onClick() }
        }

    private fun pulseNumber(view: TextView) {
        view.animate().cancel()
        view.scaleX = 0.86f
        view.scaleY = 0.86f
        view.alpha = 0.58f
        view.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(190L)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
    }

    private fun setPlainNumber(tv: TextView?, value: String) {
        if (tv == null) return
        val old = tv.text?.toString()
        if (old == value) return
        tv.text = value
        if (!old.isNullOrEmpty()) pulseNumber(tv)
    }

    private fun setMetric(tv: TextView?, num: String, unit: String, color: Int) {
        tv ?: return
        val sb = SpannableStringBuilder(num)
        val start = sb.length
        sb.append(" ").append(unit)
        sb.setSpan(RelativeSizeSpan(0.62f), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(cMuted), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val changed = tv.text?.toString() != sb.toString()
        tv.text = sb
        tv.setTextColor(color)
        if (changed) pulseNumber(tv)
    }

    private fun startPolling() {
        if (refreshJob?.isActive == true) return
        refreshJob = scope.launch {
            var lastFetchAt = 0L
            while (isActive && capsule != null) {
                val now = System.currentTimeMillis()
                val active = ServiceLocator.captureActive.value
                val intervalMs = if (active) 4_000L else 10_000L
                if (lastFetchAt == 0L || now - lastFetchAt >= intervalMs) {
                    lastFetchAt = now
                    refreshSnapshotNow()
                }
                val nextDelay = (intervalMs - (System.currentTimeMillis() - lastFetchAt)).coerceAtLeast(100L)
                delay(nextDelay)
            }
        }
    }

    // 识别成功后立即拉取快照，不再等下一轮轮询；同一时刻的多次触发合并为一次补刷
    private fun refreshSnapshotNow() {
        if (capsule == null) return
        synchronized(snapshotLock) {
            if (snapshotRefreshing) {
                snapshotRefreshQueued = true
                return
            }
            snapshotRefreshing = true
        }
        scope.launch {
            try {
                while (true) {
                    val snap = runCatching { statsRepo.overlaySnapshot() }.getOrNull()
                    if (snap != null) {
                        lastSnapshot = snap
                        uiHandler.post { if (capsule != null) applySnapshot(snap) }
                    }
                    val again = synchronized(snapshotLock) {
                        if (snapshotRefreshQueued) {
                            snapshotRefreshQueued = false
                            true
                        } else {
                            snapshotRefreshing = false
                            false
                        }
                    }
                    if (!again) break
                }
            } catch (e: CancellationException) {
                synchronized(snapshotLock) {
                    snapshotRefreshing = false
                    snapshotRefreshQueued = false
                }
                throw e
            }
        }
    }

    // 直接观察录屏/暂停/账号档案切换，立即刷新悬浮窗，不依赖轮询
    private fun startStateObserver() {
        if (stateJob?.isActive == true) return
        stateJob = scope.launch {
            combine(
                ServiceLocator.captureActive,
                ServiceLocator.controller.isPausedFlow,
                ServiceLocator.accounts.activeAccountFlow,
            ) { a, p, acc -> Triple(a, p, acc) }
                .distinctUntilChanged()
                .collect {
                    uiHandler.post { if (capsule != null) applySnapshot(lastSnapshot) }
                    refreshSnapshotNow()
                }
        }
    }

    private fun startRecordedObserver() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            ServiceLocator.controller.recorded.collect { notice ->
                uiHandler.post { if (capsule != null) enqueueTicker(notice) }
                refreshSnapshotNow()
            }
        }
    }

    // 调试面板里 OCR 原文/判定/已记条数随识别帧即时刷新，而不是等 2 秒轮询
    private fun startStatsObserver() {
        if (statsJob?.isActive == true) return
        statsJob = scope.launch {
            ServiceLocator.controller.stats.collect {
                if (!ServiceLocator.settings.debugMode) return@collect
                uiHandler.post { if (capsule != null && ServiceLocator.settings.debugMode) updateDebugText() }
            }
        }
    }

    private fun enqueueTicker(notice: RecognitionController.RecordedNotice) {
        if (tickerText == null) return
        val last = tickerQueue.lastOrNull()
        if (last != null && last.name == notice.name && last.radiant == notice.radiant) {
            tickerQueue.removeLast()
            tickerQueue.addLast(last.copy(count = last.count + notice.count))
        } else {
            tickerQueue.addLast(notice)
            while (tickerQueue.size > 5) tickerQueue.removeFirst()
        }
        if (!tickerPlaying) playNextTicker()
    }

    private fun playNextTicker() {
        val v = tickerText
        val summary = normalSummary
        if (v == null || summary == null) {
            tickerQueue.clear()
            tickerPlaying = false
            return
        }
        val notice = tickerQueue.removeFirstOrNull()
        if (notice == null) {
            tickerPlaying = false
            summary.visibility = View.VISIBLE
            v.visibility = View.GONE
            return
        }
        tickerPlaying = true
        summary.visibility = View.INVISIBLE
        tickerHideRunnable?.let { uiHandler.removeCallbacks(it) }
        tickerHideRunnable = null
        v.animate().cancel()
        v.text = OverlayText.tickerLabel(notice.name, notice.count, notice.radiant)
        v.setTextColor(if (notice.radiant) cGold else cAccent)
        v.alpha = 0f
        v.translationX = dp(26f).toFloat()
        v.visibility = View.VISIBLE
        v.animate().alpha(1f).translationX(0f).setDuration(170L).withEndAction {
            if (capsule == null || tickerText !== v) return@withEndAction
            val out = Runnable {
                if (capsule == null || tickerText !== v) return@Runnable
                v.animate().alpha(0f).translationX(-dp(18f).toFloat()).setDuration(160L).withEndAction {
                    if (tickerText === v) v.visibility = View.GONE
                    if (tickerText === v) playNextTicker()
                }.start()
            }
            tickerHideRunnable = out
            uiHandler.postDelayed(out, 1050L)
        }.start()
    }

    private fun cancelTicker() {
        tickerHideRunnable?.let { uiHandler.removeCallbacks(it) }
        tickerHideRunnable = null
        tickerText?.animate()?.cancel()
        tickerText?.visibility = View.GONE
        normalSummary?.visibility = View.VISIBLE
        tickerPlaying = false
        tickerQueue.clear()
    }

    private fun applySnapshot(snap: OverlaySnapshot?) {
        val ctrl = ServiceLocator.controller
        val st = ctrl.stats.value
        val paused = ctrl.paused || ctrl.autoPaused
        val active = ServiceLocator.captureActive.value
        shownActive = active
        val now = System.currentTimeMillis()
        val noFrames = active && !paused && st.lastFrameAtMs > 0L && now - st.lastFrameAtMs > 6000L
        val statusLabel = when {
            !active -> "未在记录"
            paused -> "已暂停"
            noFrames -> "无画面"
            else -> "记录中"
        }
        statusText?.text = statusLabel
        val dotColor = when {
            !active -> cMuted
            paused -> cWarn
            noFrames -> cDanger
            else -> cAccent
        }
        (dotView?.background as? GradientDrawable)?.setColor(dotColor)
        setPlainNumber(countText, (snap?.todayCount ?: 0).toString())
        setPlainNumber(coinText, "${(snap?.profit ?: 0.0).roundToInt()} 碎钱")

        if (lastActiveShown != null && lastActiveShown != active) {
            Toast.makeText(this, if (active) "已开始记录" else "记录已停止", Toast.LENGTH_SHORT).show()
        }
        lastActiveShown = active
        if (active && noFrames && !lastNoFramesShown) {
            Toast.makeText(this, "画面采集中断，记录可能已停止", Toast.LENGTH_LONG).show()
        }
        lastNoFramesShown = active && noFrames

        val durationSecs = snap?.durationSecs ?: 0L
        val h = durationSecs / 3600
        val m = (durationSecs % 3600) / 60
        pillText?.text = "$statusLabel · %d:%02d".format(h, m)
        pillText?.setTextColor(dotColor)
        (pillText?.background as? GradientDrawable)?.setColor(withAlpha(dotColor, 0x24))

        val fish = snap?.fish ?: 0
        val insect = snap?.insect ?: 0
        val shore = snap?.shore ?: 0
        val unit = OverlayText.catchUnit(fish, insect, shore)
        setMetric(stripCatch, (snap?.todayCount ?: 0).toString(), unit, cInk)
        setMetric(stripHourly, "%.1f".format(snap?.hourly ?: 0.0), "$unit/时", cInk)
        setMetric(stripProfit, "${(snap?.profit ?: 0.0).roundToInt()}", "碎钱", cGold)

        val total = (fish + insect + shore).coerceAtLeast(1)
        segBar?.fractions = floatArrayOf(fish.toFloat() / total, insect.toFloat() / total, shore.toFloat() / total)
        segBar?.invalidate()
        fishText?.text = "鱼 $fish"
        insectText?.text = "虫 $insect"
        shoreText?.text = "岸 $shore"
        latestText?.text = snap?.latestName?.let { name ->
            "最近：$name ×${snap.latestQty.coerceAtLeast(1)}${snap.latestTime?.let { " · $it" } ?: ""}"
        } ?: "最近：暂无收获"

        val radiant = snap?.radiant ?: 0
        radiantText?.visibility = if (radiant > 0) View.VISIBLE else View.GONE
        radiantText?.text = "✦ 今日焕彩 $radiant $unit"

        val pending = snap?.pending ?: 0
        pendingRow?.visibility = if (pending > 0) View.VISIBLE else View.GONE
        pendingText?.text = "$pending 条待确认"

        recordBtn?.let { btn ->
            btn.text = if (active) "停止记录" else "开始记录"
            btn.background = rounded(if (active) cDanger else cAccent, 9f)
            btn.setTextColor(if (active) Color.WHITE else cOnAccent)
        }

        updateDebugText()
    }

    private fun updateDebugText() {
        val panel = debugPanel ?: return
        if (!ServiceLocator.settings.debugMode) {
            panel.visibility = View.GONE
            return
        }
        val st = ServiceLocator.controller.stats.value
        val s = ServiceLocator.settings
        val engineText = "PP-OCR"
        val catalogCount = ServiceLocator.catalog.all().size
        val nickEffective = s.selfNickname.ifBlank { "未设置" }
        val nickSource = when {
            s.manualSelfNickname.isNotBlank() -> "手动"
            s.autoSelfNickname.isNotBlank() -> "自动"
            else -> "无"
        }
        val autoNick = if (s.autoSelfNicknameEnabled) "开" else "关"
        debugMetricValues["engine"]?.text = engineText
        debugMetricValues["count"]?.text = "$catalogCount / ${st.eventsEmitted}"
        debugMetricValues["ms"]?.text = "${st.lastLatencyMs}ms"
        debugMetricValues["frames"]?.text = "${st.framesReceived}/${st.framesProcessed}/${st.framesSkipped}"
        debugMetricValues["mask"]?.text = "${"%.1f".format(st.lastMaskDiff * 100)}%"
        debugMetricValues["visual"]?.text = "%.0f".format(st.lastVisualScore)
        debugMetricValues["hud"]?.text = st.lastHudState.ifEmpty { "—" }
        debugMetricValues["top"]?.text = st.lastHudTop
        debugMetricValues["cat"]?.text = st.lastCategoryHint
        debugMetricValues["nick"]?.text = if (s.selfNickname.isBlank()) "未设置" else "$nickEffective($nickSource/自动$autoNick)"
        debugMetricValues["aux"]?.text = st.lastAuxState.ifEmpty { "—" }
        val verdict = st.lastVerdict.ifEmpty { "—" }
        debugSummaryText?.text = "判定 $verdict\n待确认 ${st.lastPendingReason}"
        debugDetailText?.text = buildString {
            appendLine("引擎 PP-OCR · 图鉴 $catalogCount · 已记 ${st.eventsEmitted}")
            appendLine("耗时 ${st.lastLatencyMs}ms · 帧 收${st.framesReceived}/识${st.framesProcessed}/跳${st.framesSkipped}")
            appendLine("掩码 ${"%.1f".format(st.lastMaskDiff * 100)}% · 画面视觉 ${"%.0f".format(st.lastVisualScore)}")
            appendLine("HUD ${st.lastHudState} · 顶部 ${st.lastHudTop} · 类别 ${st.lastCategoryHint}")
            appendLine("本机昵称 $nickEffective（$nickSource，自动读取$autoNick）")
            appendLine("昵称读取 ${st.lastSelfNicknameRead}")
            appendLine("好友过滤 ${st.lastFriendFilter}")
            appendLine("辅助 ${st.lastAuxState}")
            appendLine("判定 $verdict")
            appendLine("行证据 ${st.lastRowEvidence}")
            appendLine("待确认 ${st.lastPendingReason}")
            appendLine("对话 ${st.lastDialogueInfo}")
            if (st.lastError != null) appendLine("错误 ${st.lastError.take(80)}")
            append("OCR ${st.lastOcrText.ifEmpty { "—" }.take(120)}")
        }
        val expanded = debugDetailExpanded
        debugToggle?.text = if (expanded) "收起 ▴" else "详情 ▾"
        debugDetailScroll?.visibility = if (expanded) View.VISIBLE else View.GONE
        panel.visibility = View.VISIBLE
    }

    private fun applyConfigTo(p: WindowManager.LayoutParams) {
        val s = ServiceLocator.settings
        val userAlpha = s.floatAlpha.coerceIn(0.3f, 1f)
        if (s.floatClickThrough) {
            // Android 12+ 会拦截不透明度 > 80% 的非可信悬浮窗的穿透触摸，穿透模式下最高按 80% 显示
            p.alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                userAlpha.coerceAtMost(0.8f)
            } else {
                userAlpha
            }
            capsule?.alpha = 1f
        } else {
            // 窗口 alpha 低于 0.5 时系统会忽略悬浮窗触摸；交互模式保持窗口不透明，只降低内容 View 的 alpha
            p.alpha = 1f
            capsule?.alpha = userAlpha
        }
        p.flags = if (s.floatClickThrough) p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        else p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
    }

    private fun applyWindowConfig() {
        val p = params ?: return
        val clickThrough = ServiceLocator.settings.floatClickThrough
        // 穿透状态下展开卡片不可交互，直接收起，仅保留状态点可触摸拖动
        if (clickThrough && expanded) {
            expanded = false
            applyExpandedState()
        }
        applyConfigTo(p)
        applyPosition(p)
        runCatching { wm?.updateViewLayout(capsule, p) }
        if (clickThrough) ensureHandle() else removeHandle()
    }

    private fun enableClickThrough() {
        ServiceLocator.settings.floatClickThrough = true
        ServiceLocator.notifyFloatConfigChanged()
        applyWindowConfig()
        Toast.makeText(this, "已开启点击穿透，长按状态点可拖动并关闭", Toast.LENGTH_SHORT).show()
        applySnapshot(lastSnapshot)
    }

    // Android 的 FLAG_NOT_TOUCHABLE 会让整个窗口收不到任何触摸事件，
    // 所以穿透时在状态点上叠一个 34dp 的可触摸小窗：长按拖动位置，松手关闭穿透；
    // 轻点则关闭穿透并展开卡片。其余区域触摸全部落到游戏。
    private fun ensureHandle() {
        val mgr = wm ?: return
        val p = params ?: return
        if (handleView != null) {
            positionHandle(p)
            return
        }
        val size = dp(34f)
        val view = View(this)
        val hp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = p.x
            y = p.y + dp(2f)
        }
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var lastX = 0f
        var lastY = 0f
        var armed = false
        var moved = false
        val armDrag = Runnable {
            armed = true
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        view.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY
                    lastX = downX; lastY = downY
                    armed = false; moved = false
                    uiHandler.postDelayed(armDrag, 350L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (armed) {
                        updatePosition(ev.rawX - lastX, ev.rawY - lastY)
                    } else if (hypot(ev.rawX - downX, ev.rawY - downY) > slop) {
                        moved = true
                        uiHandler.removeCallbacks(armDrag)
                    }
                    lastX = ev.rawX; lastY = ev.rawY
                    true
                }
                MotionEvent.ACTION_UP -> {
                    uiHandler.removeCallbacks(armDrag)
                    val longPress = armed
                    armed = false
                    disableClickThroughFromHandle(expand = !longPress && !moved)
                    v.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    uiHandler.removeCallbacks(armDrag)
                    armed = false
                    true
                }
                else -> false
            }
        }
        handleView = view
        handleParams = hp
        if (permissionFlowHidden) view.visibility = View.GONE
        runCatching { mgr.addView(view, hp) }.onFailure {
            handleView = null
            handleParams = null
            // 小窗添加失败时回退为可交互，避免主窗穿透后无法操作
            ServiceLocator.settings.floatClickThrough = false
            ServiceLocator.notifyFloatConfigChanged()
            applyConfigTo(p)
            runCatching { wm?.updateViewLayout(capsule, p) }
        }
    }

    private fun disableClickThroughFromHandle(expand: Boolean) {
        ServiceLocator.settings.floatClickThrough = false
        ServiceLocator.notifyFloatConfigChanged()
        removeHandle()
        expanded = expand
        applyExpandedState()
        val p = params
        if (p != null) {
            applyConfigTo(p)
            applyPosition(p)
            runCatching { wm?.updateViewLayout(capsule, p) }
        }
        applySnapshot(lastSnapshot)
        if (expand) capsule?.post { clampWindowIntoBounds() }
        Toast.makeText(this, "已关闭点击穿透", Toast.LENGTH_SHORT).show()
    }

    private fun positionHandle(p: WindowManager.LayoutParams) {
        val h = handleParams ?: return
        val v = handleView ?: return
        h.x = p.x
        h.y = p.y + dp(2f)
        runCatching { wm?.updateViewLayout(v, h) }
    }

    private fun removeHandle() {
        val v = handleView ?: return
        handleView = null
        handleParams = null
        runCatching { wm?.removeView(v) }
    }

    // 横屏高度有限，展开卡片最大留出顶部/底部安全间距并可内部滚动，避免显示不全
    private fun maxExpandedCardPx(): Int {
        val h = resources.displayMetrics.heightPixels
        return (h * 0.82f).toInt().coerceAtLeast(dp(160f))
    }

    private class BoundedScrollView(context: Context) : ScrollView(context) {
        var maxHeightPx: Int = Int.MAX_VALUE
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val capped = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST)
            super.onMeasure(widthMeasureSpec, capped)
        }
    }

    private fun applyPosition(p: WindowManager.LayoutParams) {
        val s = ServiceLocator.settings
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        // 以展开卡片宽度为锚，保证左右不超出屏幕
        val maxW = dp(270f).coerceAtMost((w - dp(12f)).coerceAtLeast(1))
        val half = maxW / 2f
        p.x = (s.floatX * w - half).roundToInt().coerceIn(0, (w - maxW).coerceAtLeast(0))
        p.y = (s.floatY * h).roundToInt().coerceIn(0, (h - dp(80f)).coerceAtLeast(0))
        cardScroll?.maxHeightPx = maxExpandedCardPx()
    }

    // 展开卡片后若超出屏幕，向上/向左收回并保存新位置
    private fun clampWindowIntoBounds() {
        val p = params ?: return
        val root = capsule ?: return
        val vw = root.width
        val vh = root.height
        if (vw <= 0 || vh <= 0) return
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        val margin = dp(8f)
        var moved = false
        if (p.x + vw > w - margin && vw <= w - margin * 2) {
            p.x = w - margin - vw
            moved = true
        }
        if (p.y + vh > h - margin) {
            p.y = (h - margin - vh).coerceAtLeast(margin)
            moved = true
        }
        if (!moved) return
        val s = ServiceLocator.settings
        val maxW = dp(270f).coerceAtMost((w - dp(12f)).coerceAtLeast(1))
        s.floatX = ((p.x + maxW / 2f) / w).coerceIn(0.02f, 0.92f)
        s.floatY = (p.y.toFloat() / h).coerceIn(0.02f, 0.88f)
        applyPosition(p)
        runCatching { wm?.updateViewLayout(root, p) }
        positionHandle(p)
    }

    private fun updatePosition(dx: Float, dy: Float) {
        val p = params ?: return
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        val s = ServiceLocator.settings
        val maxW = dp(270f).coerceAtMost((w - dp(12f)).coerceAtLeast(1))
        val nx = (p.x + dx + maxW / 2f) / w
        val ny = (p.y + dy) / h
        s.floatX = nx.coerceIn(0.02f, 0.92f)
        s.floatY = ny.coerceIn(0.02f, 0.88f)
        applyPosition(p)
        runCatching { wm?.updateViewLayout(capsule, p) }
        positionHandle(p)
        ServiceLocator.notifyFloatPosition()
    }

    private fun openApp() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
    }

    private fun hide() {
        ServiceLocator.setFloatVisible(false)
        stopSelf()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (capsule == null) return
        if (builtThemeKey != themeKey()) {
            rebuildView()
            applyWindowConfig()
            applySnapshot(lastSnapshot)
            return
        }
        val p = params ?: return
        applyPosition(p)
        runCatching { wm?.updateViewLayout(capsule, p) }
        positionHandle(p)
        if (expanded) capsule?.post { clampWindowIntoBounds() }
        applySnapshot(lastSnapshot)
    }

    override fun onDestroy() {
        refreshJob?.cancel()
        refreshJob = null
        stateJob?.cancel()
        stateJob = null
        tickerJob?.cancel()
        tickerJob = null
        statsJob?.cancel()
        statsJob = null
        cancelTicker()
        scope.cancel()
        uiHandler.removeCallbacksAndMessages(null)
        removeHandle()
        runCatching { capsule?.let { wm?.removeView(it) } }
        capsule = null
        wm = null
        if (activeInstance === this) activeInstance = null
        super.onDestroy()
    }

    // 透明度内联滑杆：原生 SeekBar 在各 ROM 上着色差异大，自绘保持与卡片圆角/主题色一致
    private class MiniSlider(context: Context) : View(context) {
        var fraction: Float = 1f
        var onFraction: ((Float) -> Unit)? = null
        var onFinished: ((Float) -> Unit)? = null
        private var trackColor = 0xFFE7E1CF.toInt()
        private var fillColor = 0xFF4E8D46.toInt()
        private var thumbFill = 0xFFFFFFFF.toInt()
        private var thumbStroke = 0xFF4E8D46.toInt()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val density = resources.displayMetrics.density

        init {
            isClickable = true
        }

        fun setColors(track: Int, fill: Int, thumbBg: Int, thumbEdge: Int) {
            trackColor = track
            fillColor = fill
            thumbFill = thumbBg
            thumbStroke = thumbEdge
            invalidate()
        }

        private fun updateFromX(x: Float) {
            val r = 8f * density
            val edge = r + density
            val usable = (width - edge * 2f).coerceAtLeast(1f)
            fraction = ((x - edge) / usable).coerceIn(0f, 1f)
            invalidate()
            onFraction?.invoke(fraction)
        }

        override fun onDraw(canvas: Canvas) {
            val cy = height / 2f
            val r = 8f * density
            val edge = r + density
            val x0 = edge
            val x1 = (width - edge).coerceAtLeast(x0)
            val trackH = 4f * density
            paint.style = Paint.Style.FILL
            paint.color = trackColor
            canvas.drawRoundRect(x0, cy - trackH / 2f, x1, cy + trackH / 2f, trackH / 2f, trackH / 2f, paint)
            val tx = x0 + (x1 - x0) * fraction.coerceIn(0f, 1f)
            paint.color = fillColor
            canvas.drawRoundRect(x0, cy - trackH / 2f, tx, cy + trackH / 2f, trackH / 2f, trackH / 2f, paint)
            paint.color = thumbFill
            canvas.drawCircle(tx, cy, r, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * density
            paint.color = thumbStroke
            canvas.drawCircle(tx, cy, r, paint)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    updateFromX(event.x)
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    updateFromX(event.x)
                    onFinished?.invoke(fraction)
                    parent?.requestDisallowInterceptTouchEvent(false)
                    performClick()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    onFinished?.invoke(fraction)
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }

    // 分类占比条：三段色条（鱼 / 虫 / 岸）
    private class SegBar(context: Context) : View(context) {
        var fractions = floatArrayOf(0f, 0f, 0f)
        var colors = intArrayOf(0, 0, 0)
        var trackColor = 0
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val clipPath = Path()

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            paint.color = trackColor
            canvas.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, paint)
            rect.set(0f, 0f, w, h)
            clipPath.reset()
            clipPath.addRoundRect(rect, h / 2f, h / 2f, Path.Direction.CW)
            val save = canvas.save()
            canvas.clipPath(clipPath)
            var x = 0f
            for (i in fractions.indices) {
                val segW = w * fractions[i].coerceAtLeast(0f)
                if (segW <= 0f) continue
                paint.color = colors.getOrElse(i) { trackColor }
                canvas.drawRect(x, 0f, x + segW + 0.5f, h, paint)
                x += segW
            }
            canvas.restoreToCount(save)
        }
    }

    companion object {
        private const val CHANNEL_ID = "float-window"
        const val ACTION_SHOW = "io.github.kouseki224.petitdiary.float.SHOW"
        const val ACTION_HIDE = "io.github.kouseki224.petitdiary.float.HIDE"
        const val ACTION_PRIMARY = 0
        const val ACTION_OUTLINE = 1
        const val ACTION_DANGER = 2
        @Volatile private var activeInstance: FloatWindowService? = null
        @Volatile private var permissionFlowHidden = false

        fun setPermissionFlowHidden(hidden: Boolean) {
            permissionFlowHidden = hidden
            val svc = activeInstance ?: return
            if (Looper.myLooper() == Looper.getMainLooper()) {
                svc.applyPermissionFlowHidden(hidden)
            } else {
                svc.uiHandler.post { svc.applyPermissionFlowHidden(hidden) }
            }
        }

        fun sync(context: Context, enabled: Boolean) {
            ServiceLocator.setFloatVisible(enabled)
            val intent = Intent(context, FloatWindowService::class.java)
                .setAction(if (enabled) ACTION_SHOW else ACTION_HIDE)
            runCatching {
                if (enabled) {
                    context.startForegroundService(intent)
                } else {
                    // 直接用 stopService 避免后台启动服务受限导致悬浮窗残留，onDestroy 会移除悬浮窗视图
                    context.stopService(Intent(context, FloatWindowService::class.java))
                }
            }.onFailure {
                if (enabled) {
                    ServiceLocator.setFloatVisible(false)
                    ServiceLocator.settings.floatEnabled = false
                    ServiceLocator.notifyFloatConfigChanged()
                    Toast.makeText(context, "悬浮窗启动失败：${it.message ?: "系统限制"}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
