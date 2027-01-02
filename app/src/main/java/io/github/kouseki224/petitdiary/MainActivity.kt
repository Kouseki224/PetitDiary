package io.github.kouseki224.petitdiary

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.Announcement
import io.github.kouseki224.petitdiary.data.AnnouncementRepository
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.AnnouncementPopupDialog
import io.github.kouseki224.petitdiary.ui.BackpackScreen
import io.github.kouseki224.petitdiary.ui.CalibrateScreen
import io.github.kouseki224.petitdiary.ui.HistoryScreen
import io.github.kouseki224.petitdiary.ui.HomeScreen
import io.github.kouseki224.petitdiary.ui.PendingScreen
import io.github.kouseki224.petitdiary.ui.SampleTestScreen
import io.github.kouseki224.petitdiary.ui.SessionDetailScreen
import io.github.kouseki224.petitdiary.ui.SettingsScreen
import io.github.kouseki224.petitdiary.ui.onboarding.OnboardingFlow
import io.github.kouseki224.petitdiary.ui.StatsScreen
import io.github.kouseki224.petitdiary.ui.UpdateDialog
import io.github.kouseki224.petitdiary.ui.theme.DiaryTheme
import io.github.kouseki224.petitdiary.update.UpdateCheckResult
import io.github.kouseki224.petitdiary.update.UpdateInfo
import io.github.kouseki224.petitdiary.update.UpdateManager
import io.github.kouseki224.petitdiary.update.UpdatePromptPolicy
import io.github.kouseki224.petitdiary.ui.theme.ThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.ThemeMode
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.util.AppNotificationIcons
import io.github.kouseki224.petitdiary.util.RadiantSupport

val LocalTabVisible = compositionLocalOf { true }

sealed interface Screen {
    data object Home : Screen
    data object History : Screen
    data object Stats : Screen
    data object Atlas : Screen
    data object Settings : Screen
    data class SessionDetail(val sessionId: Long, val dayKey: String? = null) : Screen
    data object Pending : Screen
    data object Calibrate : Screen
    data object SampleTest : Screen
}

class MainActivity : ComponentActivity() {
    private var pendingRadiantSpeciesId by mutableStateOf<String?>(null)
    private var pendingRadiantSpeciesName by mutableStateOf<String?>(null)
    private var pendingRadiantRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeRadiantIntent(intent)
        refreshLauncherIconIfNeeded()
        applyTaskDescription()
        enableEdgeToEdge()
        setContent {
            var onboardingActive by rememberSaveable { mutableStateOf(!ServiceLocator.settings.onboardingDone) }
            var onboardingReplay by rememberSaveable { mutableStateOf(false) }
            val nav = remember { AppNav() }
            LaunchedEffect(pendingRadiantRequest) {
                if (pendingRadiantRequest <= 0) return@LaunchedEffect
                val id = pendingRadiantSpeciesId
                val name = pendingRadiantSpeciesName
                pendingRadiantSpeciesId = null
                pendingRadiantSpeciesName = null
                nav.openRadiantSpecies(id, name)
            }
            val finishOnboarding: (Boolean) -> Unit = { runHomeGuide ->
                val settings = ServiceLocator.settings
                settings.onboardingDone = true
                settings.notificationPromptHandled = true
                if (!onboardingReplay) {
                    settings.homeGuideDone = !runHomeGuide
                }
                onboardingReplay = false
                onboardingActive = false
                ServiceLocator.setOnboardingShowing(false)
                syncFloatState()
                syncQuickControls()
            }
            LaunchedEffect(onboardingActive) {
                ServiceLocator.setOnboardingShowing(onboardingActive)
                if (!onboardingActive) {
                    syncFloatState()
                    syncQuickControls()
                }
            }
            var announcementPopup by remember { mutableStateOf<Announcement?>(null) }
            var startupUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
            LaunchedEffect(Unit) {
                val settings = ServiceLocator.settings
                if (!settings.onboardingDone) return@LaunchedEffect
                val result = AnnouncementRepository.load(this@MainActivity)
                val candidate = result.items.firstOrNull {
                    it.popup && !AnnouncementRepository.isPopupAcked(this@MainActivity, it)
                }
                if (candidate != null) announcementPopup = candidate
                val now = System.currentTimeMillis()
                if (!UpdatePromptPolicy.shouldAutoCheck(
                        nowMs = now,
                        lastCheckAtMs = settings.updateLastCheckAt,
                        configured = UpdateManager.isConfigured,
                        onboardingDone = settings.onboardingDone,
                    )
                ) return@LaunchedEffect
                settings.updateLastCheckAt = now
                val check = UpdateManager.checkForUpdate().getOrNull() as? UpdateCheckResult.Available
                    ?: return@LaunchedEffect
                if (!UpdatePromptPolicy.shouldPrompt(check.info.versionName, settings.updateLastPromptedVersion)) {
                    return@LaunchedEffect
                }
                settings.updateLastPromptedVersion = check.info.versionName
                startupUpdate = check.info
            }
            var themeMode by remember {
                mutableStateOf(
                    runCatching { ThemeMode.valueOf(ServiceLocator.settings.themeMode) }
                        .getOrDefault(ThemeMode.SYSTEM)
                )
            }
            var uiStyle by remember {
                mutableStateOf(UiStyle.fromKey(ServiceLocator.settings.uiStyle))
            }
            var themeAccent by remember {
                mutableStateOf(ThemeAccent.fromKey(ServiceLocator.settings.themeAccent))
            }
            fun syncFloatAfterTheme() {
                syncFloatState()
            }
            val updateTheme: (ThemeMode) -> Unit = {
                themeMode = it
                ServiceLocator.settings.themeMode = it.name
                syncFloatAfterTheme()
            }
            val updateStyle: (UiStyle) -> Unit = { style ->
                uiStyle = style
                ServiceLocator.settings.uiStyle = style.key
                // 切换界面样式时，星球色自动回到该样式默认色；友邻主题保持不变
                if (themeAccent.isPlanetColor) {
                    val next = ThemeAccent.defaultForStyle(style.key)
                    themeAccent = next
                    ServiceLocator.settings.themeAccent = next.key
                }
                syncFloatAfterTheme()
            }
            val updateAccent: (ThemeAccent) -> Unit = {
                themeAccent = it
                ServiceLocator.settings.themeAccent = it.key
                syncFloatAfterTheme()
            }
            DiaryTheme(themeMode, uiStyle, themeAccent) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize()) {
                        if (onboardingActive) {
                            OnboardingFlow(
                                replay = onboardingReplay,
                                onExit = finishOnboarding,
                            )
                        } else {
                            AppRoot(
                                nav = nav,
                                onReplayOnboarding = {
                                    ServiceLocator.setOnboardingShowing(true)
                                    onboardingReplay = true
                                    onboardingActive = true
                                },
                                onThemeChange = updateTheme,
                                onStyleChange = updateStyle,
                                onAccentChange = updateAccent,
                            )
                            announcementPopup?.let { item ->
                                AnnouncementPopupDialog(
                                    item = item,
                                    onDismiss = {
                                        AnnouncementRepository.markRead(this@MainActivity, item)
                                        AnnouncementRepository.markPopupAcked(this@MainActivity, item)
                                        announcementPopup = null
                                    },
                                )
                            }
                            if (announcementPopup == null) {
                                startupUpdate?.let { info ->
                                    UpdateDialog(
                                        onDismiss = { startupUpdate = null },
                                        initialInfo = info,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        syncFloatState()
        syncQuickControls()
        ServiceLocator.controller.setPaused(ServiceLocator.settings.paused)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeRadiantIntent(intent)
    }

    private fun consumeRadiantIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(RadiantSupport.EXTRA_OPEN_RADIANT, false) != true) return
        pendingRadiantSpeciesId = intent.getStringExtra(RadiantSupport.EXTRA_RADIANT_SPECIES_ID)
        pendingRadiantSpeciesName = intent.getStringExtra(RadiantSupport.EXTRA_RADIANT_SPECIES_NAME)
        pendingRadiantRequest += 1
        intent.removeExtra(RadiantSupport.EXTRA_OPEN_RADIANT)
        intent.removeExtra(RadiantSupport.EXTRA_RADIANT_SPECIES_ID)
        intent.removeExtra(RadiantSupport.EXTRA_RADIANT_SPECIES_NAME)
    }

    override fun onResume() {
        super.onResume()
        applyTaskDescription()
        ServiceLocator.setAppInMultiWindow(isInMultiWindowMode)
        // 授权「显示在其他应用上层」返回应用后自动恢复悬浮窗
        syncFloatState()
        syncQuickControls()
    }

    private fun syncQuickControls() {
        if (!ServiceLocator.settings.onboardingDone) return
        val enabled = ServiceLocator.settings.quickControlsEnabled &&
            io.github.kouseki224.petitdiary.capture.QuickControlService.canNotify(this)
        io.github.kouseki224.petitdiary.capture.QuickControlService.sync(this, enabled)
    }

    private fun syncFloatState() {
        val settings = ServiceLocator.settings
        if (!settings.floatEnabled) return
        if (!android.provider.Settings.canDrawOverlays(this)) {
            settings.floatEnabled = false
            ServiceLocator.notifyFloatConfigChanged()
            io.github.kouseki224.petitdiary.capture.FloatWindowService.sync(this, false)
            return
        }
        // 引导进行中只记录开关，返回首页后再真正显示悬浮窗，避免挡住引导内容
        if (ServiceLocator.onboardingShowing) return
        io.github.kouseki224.petitdiary.capture.FloatWindowService.sync(this, true)
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        ServiceLocator.setAppInMultiWindow(isInMultiWindowMode)
    }

    override fun onDestroy() {
        ServiceLocator.setAppInMultiWindow(false)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun applyTaskDescription() {
        val icon = AppNotificationIcons.iconBitmap(this, 192) ?: return
        runCatching {
            setTaskDescription(android.app.ActivityManager.TaskDescription(getString(R.string.app_name), icon))
        }
    }

    // 部分桌面（如澎湃OS）会缓存旧图标：每次版本升级首次启动时切换一次无入口 alias，触发桌面重新读取应用图标
    private fun refreshLauncherIconIfNeeded() {
        val prefs = getSharedPreferences("petitdiary-launcher-icon", MODE_PRIVATE)
        if (prefs.getInt("version", 0) == BuildConfig.VERSION_CODE) return
        runCatching {
            val pm = packageManager
            val alias = ComponentName(this, "$packageName.LauncherIconRefreshAlias")
            pm.setComponentEnabledSetting(
                alias,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            pm.setComponentEnabledSetting(
                alias,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
            prefs.edit().putInt("version", BuildConfig.VERSION_CODE).apply()
        }
    }
}

@Composable
private fun AppRoot(
    nav: AppNav,
    onReplayOnboarding: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onStyleChange: (UiStyle) -> Unit,
    onAccentChange: (ThemeAccent) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && ServiceLocator.settings.quickControlsEnabled) {
            io.github.kouseki224.petitdiary.capture.QuickControlService.sync(context, true)
        }
    }
    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        io.github.kouseki224.petitdiary.capture.FloatWindowService.setPermissionFlowHidden(false)
        val data = result.data
        if (result.resultCode != 0 && data != null) {
            runCatching { io.github.kouseki224.petitdiary.capture.CaptureService.start(context, result.resultCode, data) }
                .onFailure {
                    android.widget.Toast.makeText(context, "无法启动记录：${it.message ?: "系统限制"}", android.widget.Toast.LENGTH_LONG).show()
                }
        }
    }

    var showUsageGuide by remember { mutableStateOf(false) }
    var showProjectionGuide by remember { mutableStateOf(false) }
    var usageGuideAppInfoFirst by remember { mutableStateOf(false) }
    var pendingStartAfterUsage by remember { mutableStateOf(false) }
    val launchProjection: (io.github.kouseki224.petitdiary.capture.CaptureShareMode) -> Unit = { mode ->
        io.github.kouseki224.petitdiary.capture.FloatWindowService.setPermissionFlowHidden(true)
        runCatching {
            projectionLauncher.launch(
                io.github.kouseki224.petitdiary.capture.CaptureConsentGuide.createScreenCaptureIntent(context, mode)
            )
        }.onFailure {
            io.github.kouseki224.petitdiary.capture.FloatWindowService.setPermissionFlowHidden(false)
            android.widget.Toast.makeText(context, "无法打开录屏授权：${it.message ?: "请重试"}", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val startProjection: () -> Unit = { showProjectionGuide = true }
    val startCapture: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // 切后台自动暂停依赖「使用情况访问权限」：未授权先弹说明，避免与录屏弹窗抢焦点
        if (ServiceLocator.settings.autoPause && !io.github.kouseki224.petitdiary.util.UsageAccess.isGranted(context)) {
            usageGuideAppInfoFirst = io.github.kouseki224.petitdiary.util.UsageAccess.shouldGuideAppInfoFirst(context)
            showUsageGuide = true
        } else {
            startProjection()
        }
    }

    // 旧版用户升级后首次进入时补一次通知权限申请；新用户已完成引导，不再重复弹
    LaunchedEffect(Unit) {
        val settings = ServiceLocator.settings
        if (!settings.notificationPromptHandled && settings.quickControlsEnabled && Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            settings.notificationPromptHandled = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 从应用信息或「使用情况访问权限」页返回后：已授权则继续录屏，未授权则继续引导
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && pendingStartAfterUsage) {
                pendingStartAfterUsage = false
                if (io.github.kouseki224.petitdiary.util.UsageAccess.isGranted(context)) {
                    showUsageGuide = false
                    startProjection()
                } else {
                    usageGuideAppInfoFirst = io.github.kouseki224.petitdiary.util.UsageAccess.shouldGuideAppInfoFirst(context)
                    showUsageGuide = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showUsageGuide) {
        if (usageGuideAppInfoFirst) {
            AlertDialog(
                onDismissRequest = { showUsageGuide = false },
                title = { Text("先解除澎湃OS 受限设置", fontWeight = FontWeight.W800) },
                text = {
                    Text(
                        "小米/澎湃OS 首次安装时可能把应用标记为「受限设置控制」，需要先允许权限才能开启使用情况访问：\n\n" +
                            "1. 点下方「去应用信息」\n" +
                            "2. 在应用信息页点「权限管理」\n" +
                            "3. 点右上角「⋮」→「允许应用获取权限」（部分系统显示为「允许受限制的设置」）并完成验证\n" +
                            "4. 返回后按下一步开启使用情况访问\n\n" +
                            "只有开启自动暂停时才需要此权限。",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        io.github.kouseki224.petitdiary.util.UsageAccess.markAppInfoStepShown(context)
                        usageGuideAppInfoFirst = false
                        pendingStartAfterUsage = true
                        io.github.kouseki224.petitdiary.util.UsageAccess.openAppInfo(context)
                    }) { Text("去应用信息") }
                },
                dismissButton = {
                    TextButton(onClick = { showUsageGuide = false }) { Text("取消") }
                },
            )
        } else {
            AlertDialog(
                onDismissRequest = { showUsageGuide = false },
                title = { Text("开启「切后台自动暂停」", fontWeight = FontWeight.W800) },
                text = {
                    Text(
                        "需要授予「使用情况访问权限」，用来判断当前前台是不是游戏：只有游戏在前台时才会识别，其它应用和本应用的画面不会被记录；切到后台自动暂停，回到游戏自动恢复。\n\n" +
                            "请点「去开启」，打开「允许访问应用使用情况数据」。\n\n" +
                            "如果仍提示「由受限设置控制 / 已拒绝获取敏感权限」：点「应用信息」→ 权限管理 → 右上角「⋮」→ 允许应用获取权限，再回来重试。",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = {
                            pendingStartAfterUsage = true
                            io.github.kouseki224.petitdiary.util.UsageAccess.openAppInfo(context)
                        }) { Text("应用信息") }
                        TextButton(onClick = {
                            pendingStartAfterUsage = true
                            io.github.kouseki224.petitdiary.util.UsageAccess.openSettings(context)
                        }) { Text("去开启") }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showUsageGuide = false }) { Text("取消") }
                },
            )
        }
    }

    if (showProjectionGuide) {
        io.github.kouseki224.petitdiary.capture.CaptureConsentDialog(
            onDismiss = { showProjectionGuide = false },
            onSelect = { mode ->
                showProjectionGuide = false
                launchProjection(mode)
            },
        )
    }

    BackHandler(enabled = nav.canGoBack()) { nav.back() }

    val focusManager = LocalFocusManager.current
    LaunchedEffect(nav.current) {
        focusManager.clearFocus(force = true)
    }
    TabHost(
        nav = nav,
        onReplayOnboarding = onReplayOnboarding,
        onThemeChange = onThemeChange,
        onStyleChange = onStyleChange,
        onAccentChange = onAccentChange,
        startCapture = startCapture,
    )
}

@Composable
private fun TabHost(
    nav: AppNav,
    onReplayOnboarding: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onStyleChange: (UiStyle) -> Unit,
    onAccentChange: (ThemeAccent) -> Unit,
    startCapture: () -> Unit,
) {
    val screen = nav.current
    val rootTabs = remember { listOf(Screen.Home, Screen.History, Screen.Stats, Screen.Atlas, Screen.Settings) }
    val visited = remember {
        mutableStateListOf<Screen>().also { list ->
            if (screen in rootTabs) list.add(screen) else list.add(Screen.Home)
        }
    }
    LaunchedEffect(screen) {
        if (screen in rootTabs && screen !in visited) visited.add(screen)
    }
    val renderTabs = rootTabs.filter { it == screen || it in visited }
    val density = LocalDensity.current.density
    var lastSub by remember { mutableStateOf<Screen?>(null) }
    val currentSub = screen.takeIf { it !in rootTabs }
    LaunchedEffect(currentSub) {
        if (currentSub != null) lastSub = currentSub
    }
    Box(Modifier.fillMaxSize()) {
        renderTabs.forEach { tab ->
            key(tab) {
                val active = screen == tab
                val alphaState = animateFloatAsState(
                    targetValue = if (active) 1f else 0f,
                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                    label = "tabAlpha",
                )
                val offsetState = animateFloatAsState(
                    targetValue = if (active) 0f else 6f,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    label = "tabOffset",
                )
                CompositionLocalProvider(LocalTabVisible provides active) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .zIndex(if (active) 1f else 0f)
                            .graphicsLayer {
                                alpha = alphaState.value
                                translationY = offsetState.value * density
                            },
                    ) {
                        when (tab) {
                            Screen.Home -> HomeScreen(nav, onThemeChange, onStyleChange, onAccentChange, startCapture)
                            Screen.History -> HistoryScreen(nav)
                            Screen.Stats -> StatsScreen(nav)
                            Screen.Atlas -> BackpackScreen(nav)
                            Screen.Settings -> SettingsScreen(nav, onThemeChange, onStyleChange, onAccentChange, onReplayOnboarding)
                            else -> {}
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = currentSub != null,
            enter = slideInHorizontally(
                animationSpec = tween(260, easing = FastOutSlowInEasing),
            ) { it / 4 } + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = tween(200, easing = FastOutSlowInEasing),
            ) { it / 4 } + fadeOut(tween(140)),
            modifier = Modifier.fillMaxSize().zIndex(2f),
        ) {
            val sub = currentSub ?: lastSub
            if (sub != null) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    key(sub) {
                        when (sub) {
                            is Screen.SessionDetail -> SessionDetailScreen(nav, sub.sessionId, sub.dayKey)
                            Screen.Pending -> PendingScreen(nav)
                            Screen.Calibrate -> CalibrateScreen(nav)
                            Screen.SampleTest -> SampleTestScreen(nav)
                            else -> {}
                        }
                    }
                }
            }
        }
    }
}

class AppNav {
    var current by mutableStateOf<Screen>(Screen.Home)
        private set
    var atlasRequest by mutableIntStateOf(0)
        private set
    var radiantTargetRequest by mutableIntStateOf(0)
        private set
    var radiantTargetId by mutableStateOf<String?>(null)
        private set
    var radiantTargetName by mutableStateOf<String?>(null)
        private set
    private val stack = mutableStateListOf<Screen>()

    fun canGoBack(): Boolean = stack.isNotEmpty()

    fun openAtlas() {
        atlasRequest++
        toTab(Screen.Atlas)
    }

    fun openRadiantSpecies(speciesId: String?, speciesName: String?) {
        radiantTargetId = speciesId
        radiantTargetName = speciesName
        radiantTargetRequest++
        toTab(Screen.Atlas)
    }

    fun go(screen: Screen) {
        stack.add(current)
        current = screen
    }

    fun back() {
        current = stack.removeLastOrNull() ?: Screen.Home
    }

    fun toTab(screen: Screen) {
        stack.clear()
        current = screen
    }
}
