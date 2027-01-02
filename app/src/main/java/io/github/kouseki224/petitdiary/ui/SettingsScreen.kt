package io.github.kouseki224.petitdiary.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import io.github.kouseki224.petitdiary.ui.components.pressClickable

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.currentStateAsState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import io.github.kouseki224.petitdiary.AppNav
import io.github.kouseki224.petitdiary.BuildConfig
import io.github.kouseki224.petitdiary.Screen
import io.github.kouseki224.petitdiary.data.AccountUidReader
import io.github.kouseki224.petitdiary.data.AnnouncementRepository
import io.github.kouseki224.petitdiary.data.PendingGate
import io.github.kouseki224.petitdiary.data.RecordImportResult
import io.github.kouseki224.petitdiary.data.SettingsRepository
import io.github.kouseki224.petitdiary.LocalTabVisible
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.update.UpdateManager
import io.github.kouseki224.petitdiary.util.RadiantSupport
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.rememberVisibleFlow
import io.github.kouseki224.petitdiary.ui.components.AppTabBar
import io.github.kouseki224.petitdiary.ui.components.DiaryCard
import io.github.kouseki224.petitdiary.ui.components.ThemeMark
import io.github.kouseki224.petitdiary.ui.components.ThemeMotif
import io.github.kouseki224.petitdiary.ui.components.ThemePickerPanel
import io.github.kouseki224.petitdiary.ui.components.insetDashedBorder
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.LocalThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.LocalUiStyle
import io.github.kouseki224.petitdiary.ui.theme.ThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.ThemeMode
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.fieldShape
import io.github.kouseki224.petitdiary.ui.theme.statusGradient
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    nav: AppNav,
    onModeChange: (ThemeMode) -> Unit,
    onStyleChange: (UiStyle) -> Unit,
    onAccentChange: (ThemeAccent) -> Unit,
    onReplayOnboarding: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = ServiceLocator.settings
    val catalog = ServiceLocator.catalog
    val harvest = ServiceLocator.harvest
    val accounts = ServiceLocator.accounts
    val tabVisible = LocalTabVisible.current
    val activeAccount by rememberVisibleFlow(accounts.activeAccountFlow, tabVisible, "")
    val knownAccounts by rememberVisibleFlow(accounts.knownAccountsFlow, tabVisible, emptyList())
    val profileVersion by rememberVisibleFlow(accounts.profileVersionFlow, tabVisible, 0)
    var accountVersion by remember { mutableStateOf(0) }
    var showAccountEditor by remember { mutableStateOf(false) }
    var accountEditorTarget by remember { mutableStateOf<String?>(null) }

    var fps by remember { mutableFloatStateOf(settings.sampleFps) }
    var pendingThreshold by remember { mutableStateOf(settings.pendingThreshold) }
    var gameplayMode by remember { mutableStateOf(settings.gameplayMode) }
    var floatEnabled by remember { mutableStateOf(settings.floatEnabled) }
    var floatAlpha by remember { mutableFloatStateOf(settings.floatAlpha) }
    var floatClickThrough by remember { mutableStateOf(settings.floatClickThrough) }
    var floatAutoFollow by remember { mutableStateOf(settings.floatAutoFollowCapture) }
    var quickControlsEnabled by remember { mutableStateOf(settings.quickControlsEnabled) }
    var debugMode by remember { mutableStateOf(settings.debugMode) }
    var radiantNotifyEnabled by remember { mutableStateOf(settings.radiantNotifyEnabled) }
    var radiantScreenshotEnabled by remember { mutableStateOf(settings.radiantScreenshotEnabled) }
    var showRadiantNotifyDialog by remember { mutableStateOf(false) }
    var showRadiantScreenshotDialog by remember { mutableStateOf(false) }
    var biteAudioEnabled by remember { mutableStateOf(settings.biteAudioEnabled) }
    var autoSelfNickEnabled by remember { mutableStateOf(settings.autoSelfNicknameEnabled) }
    var soupTier by remember { mutableStateOf(settings.soupTier) }
    var autoPause by remember { mutableStateOf(settings.autoPause) }
    var gamePackage by remember { mutableStateOf(settings.gamePackage) }
    var nickBlacklist by remember { mutableStateOf(settings.nicknameBlacklist) }
    var newNickname by remember { mutableStateOf("") }
    var selfNickInput by remember { mutableStateOf(settings.manualSelfNickname) }
    var autoSelfNick by remember { mutableStateOf(settings.autoSelfNickname) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showFairness by remember { mutableStateOf(false) }
    var showUpdate by remember { mutableStateOf(false) }
    var showLegal by remember { mutableStateOf(false) }
    var showAnnouncements by remember { mutableStateOf(false) }
    var announcementUnread by remember { mutableStateOf(0) }
    var showUsageGuide by remember { mutableStateOf(false) }
    var usageGuideAppInfoFirst by remember { mutableStateOf(false) }
    var autoUidDetect by remember { mutableStateOf(settings.autoUidDetect) }
    var pendingImport by remember { mutableStateOf<PendingRecordImport?>(null) }
    var importBusy by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    val region = settings.region
    val floatVisible by rememberVisibleFlow(ServiceLocator.floatVisible, tabVisible, false)
    val floatTick by rememberVisibleFlow(ServiceLocator.floatConfigTickFlow, tabVisible, 0)
    val captureActive by rememberVisibleFlow(ServiceLocator.captureActive, tabVisible, false)
    LaunchedEffect(floatVisible, floatTick) {
        floatEnabled = settings.floatEnabled
        floatClickThrough = settings.floatClickThrough
        floatAlpha = settings.floatAlpha
        floatAutoFollow = settings.floatAutoFollowCapture
        quickControlsEnabled = settings.quickControlsEnabled
    }
    LaunchedEffect(Unit) {
        announcementUnread = AnnouncementRepository.cached(context)
            .count { !AnnouncementRepository.isRead(context, it) }
    }
    val lifecycleState = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState().value
    val usageGranted = remember(lifecycleState) { io.github.kouseki224.petitdiary.util.UsageAccess.isGranted(context) }
    LaunchedEffect(usageGranted) { if (usageGranted) showUsageGuide = false }
    LaunchedEffect(lifecycleState) {
        if (lifecycleState == androidx.lifecycle.Lifecycle.State.RESUMED) {
            autoSelfNick = settings.autoSelfNickname
        }
    }
    LaunchedEffect(activeAccount, profileVersion, pendingImport != null, importBusy) {
        val pending = pendingImport ?: return@LaunchedEffect
        if (importBusy) return@LaunchedEffect
        val currentActive = accounts.activeAccount
        val sourceProfile = pending.preview.sourceUid
            .takeIf { it.isNotBlank() }
            ?.let { accounts.profileHashForUid(it) }
            ?.let { accounts.accountDisplay(it) }
        if (pending.targetHash != currentActive || pending.sourceProfile?.hash != sourceProfile?.hash) {
            pendingImport = pending.copy(
                targetHash = currentActive,
                targetDisplay = accounts.accountDisplay(currentActive),
                sourceProfile = sourceProfile,
            )
        }
    }

    val importRecordLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val text = readImportJson(context, uri)
                        text to harvest.parseImportPreview(text)
                    }
                }.onSuccess { (text, preview) ->
                    val targetHash = accounts.activeAccount
                    val sourceProfile = preview.sourceUid
                        .takeIf { it.isNotBlank() }
                        ?.let { accounts.profileHashForUid(it) }
                        ?.let { accounts.accountDisplay(it) }
                    importError = null
                    pendingImport = PendingRecordImport(
                        json = text,
                        preview = preview,
                        targetHash = targetHash,
                        targetDisplay = accounts.accountDisplay(targetHash),
                        sourceProfile = sourceProfile,
                    )
                }.onFailure { e ->
                    Toast.makeText(context, "导入失败：${e.message ?: "JSON 格式不正确"}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val radiantPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            radiantNotifyEnabled = true
            settings.radiantNotifyEnabled = true
            Toast.makeText(context, "焕彩提示通知已开启", Toast.LENGTH_SHORT).show()
        } else {
            radiantNotifyEnabled = false
            settings.radiantNotifyEnabled = false
            Toast.makeText(context, "未获得通知权限，焕彩提示通知保持关闭", Toast.LENGTH_LONG).show()
        }
    }
    fun requestEnableRadiantNotify() {
        val needPermission = Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needPermission) {
            radiantPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            radiantNotifyEnabled = true
            settings.radiantNotifyEnabled = true
            Toast.makeText(context, "焕彩提示通知已开启", Toast.LENGTH_SHORT).show()
        }
    }
    val quickControlsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            quickControlsEnabled = true
            settings.quickControlsEnabled = true
            io.github.kouseki224.petitdiary.capture.QuickControlService.sync(context, true)
        } else {
            quickControlsEnabled = false
            settings.quickControlsEnabled = false
            io.github.kouseki224.petitdiary.capture.QuickControlService.sync(context, false)
            Toast.makeText(context, "未获得通知权限，常驻通知栏保持关闭", Toast.LENGTH_LONG).show()
        }
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            biteAudioEnabled = true
            settings.biteAudioEnabled = true
            Toast.makeText(
                context,
                if (captureActive) "咬钩音频辅助已开启，重新开始记录后生效" else "咬钩音频辅助已开启",
                Toast.LENGTH_LONG,
            ).show()
        } else {
            biteAudioEnabled = false
            settings.biteAudioEnabled = false
            Toast.makeText(context, "未获得录音权限，咬钩音频辅助保持关闭", Toast.LENGTH_LONG).show()
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val json = harvest.exportJson(catalog.catalogVersion)
                        val stream = context.contentResolver.openOutputStream(uri) ?: error("无法打开导出文件")
                        stream.use { it.write(json.toByteArray()) }
                    }
                }.onSuccess { Toast.makeText(context, "记录已导出", Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(context, "导出失败：${it.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    val toggleAutoPause: (Boolean) -> Unit = { want ->
        autoPause = want
        settings.autoPause = want
        if (!want) ServiceLocator.controller.setAutoPaused(false)
    }
    fun turnOffAutoUidForManual(): Boolean {
        if (!settings.autoUidDetect) return false
        autoUidDetect = false
        settings.autoUidDetect = false
        ServiceLocator.controller.onAutoUidSettingChanged()
        return true
    }
    fun manualSwitchAccount(hash: String) {
        if (hash == activeAccount) return
        val disabledAuto = turnOffAutoUidForManual()
        accounts.setActive(hash)
        accountVersion++
        Toast.makeText(
            context,
            if (disabledAuto) "已切换账号档案，并关闭自动识别账号" else "已切换账号档案",
            Toast.LENGTH_SHORT,
        ).show()
    }
    fun runImport(pending: PendingRecordImport, switchToSource: Boolean) {
        if (importBusy) return
        if (!switchToSource) {
            val currentActive = accounts.activeAccount
            if (currentActive != pending.targetHash) {
                val currentDisplay = accounts.accountDisplay(currentActive)
                pendingImport = pending.copy(
                    targetHash = currentActive,
                    targetDisplay = currentDisplay,
                    sourceProfile = pending.preview.sourceUid
                        .takeIf { it.isNotBlank() }
                        ?.let { accounts.profileHashForUid(it) }
                        ?.let { accounts.accountDisplay(it) },
                )
                importError = "当前档案已切换，已更新目标档案，请确认后重试"
                return
            }
        }
        val sourceUid = pending.preview.sourceUid
        if (switchToSource && !AccountUidReader.isValidUid(sourceUid)) {
            importError = "文件缺少有效的来源 UID，无法新建来源档案"
            return
        }
        if (switchToSource && ServiceLocator.captureActive.value) {
            importError = "正在记录中，请先停止记录再新建或切换档案"
            return
        }
        if (!recordImportInFlight.compareAndSet(false, true)) {
            importError = "已有导入正在进行，请稍候"
            return
        }
        importBusy = true
        importError = null
        val appContext = context.applicationContext
        ServiceLocator.appScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    catalog.awaitReady()
                    val existingSource = if (switchToSource) accounts.profileHashForUid(sourceUid) else null
                    val targetHash = if (switchToSource) {
                        existingSource ?: accounts.hashOf(sourceUid)
                    } else {
                        pending.targetHash
                    }
                    var createdProfile = false
                    if (switchToSource && existingSource == null) {
                        val previous = accounts.activeAccount
                        accounts.remember(targetHash)
                        accounts.setUid(targetHash, sourceUid)
                        if (previous == AccountUidReader.DEFAULT_ACCOUNT) {
                            try {
                                harvest.claimDefaultAccount(targetHash)
                            } catch (t: Throwable) {
                                runCatching { accounts.removeProfile(targetHash) }
                                throw t
                            }
                            try {
                                accounts.claimDefaultProfile(targetHash, sourceUid)
                                RadiantSupport.reassignShotsAccount(appContext, AccountUidReader.DEFAULT_ACCOUNT, targetHash)
                            } finally {
                                accounts.setActive(targetHash)
                            }
                        } else {
                            createdProfile = true
                        }
                    }
                    try {
                        val imported = harvest.importJson(pending.json, catalog.catalogVersion, targetHash)
                        if (switchToSource && accounts.activeAccount != targetHash) {
                            accounts.setActive(targetHash)
                        }
                        ImportOutcome(targetHash, imported, switched = switchToSource)
                    } catch (t: Throwable) {
                        if (createdProfile) {
                            runCatching { accounts.removeProfile(targetHash) }
                        }
                        throw t
                    }
                }
            }
            withContext(Dispatchers.Main.immediate) {
                recordImportInFlight.set(false)
                importBusy = false
                result.onSuccess { outcome ->
                    pendingImport = null
                    importError = null
                    val skip = if (outcome.result.eventsSkipped > 0) "，跳过重复 ${outcome.result.eventsSkipped} 条" else ""
                    if (outcome.switched) {
                        accountVersion++
                        val disabledAuto = turnOffAutoUidForManual()
                        val targetName = accounts.accountDisplay(outcome.targetHash).name
                        Toast.makeText(
                            appContext,
                            "已导入并切换到档案「$targetName」：新增 ${outcome.result.sessionsAdded} 场 / ${outcome.result.eventsAdded} 条记录$skip" +
                                if (disabledAuto) "，自动识别账号已关闭" else "",
                            Toast.LENGTH_LONG,
                        ).show()
                    } else {
                        Toast.makeText(
                            appContext,
                            "导入完成：新增 ${outcome.result.sessionsAdded} 场 / ${outcome.result.eventsAdded} 条记录$skip",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }.onFailure { e ->
                    val message = e.message ?: "请重试"
                    importError = "导入失败：$message"
                    Toast.makeText(appContext, "导入失败：$message", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val toggleFloat: (Boolean) -> Unit = { want ->
        floatEnabled = want
        settings.floatEnabled = want
        ServiceLocator.notifyFloatConfigChanged()
        io.github.kouseki224.petitdiary.capture.FloatWindowService.sync(context, want)
    }
    val toggleRadiantShot: (Boolean) -> Unit = { want ->
        if (want) {
            showRadiantScreenshotDialog = true
        } else {
            radiantScreenshotEnabled = false
            settings.radiantScreenshotEnabled = false
            Toast.makeText(context, "焕彩自动截图已关闭", Toast.LENGTH_SHORT).show()
        }
    }
    val toggleBiteAudio: (Boolean) -> Unit = { want ->
        if (!want) {
            biteAudioEnabled = false
            settings.biteAudioEnabled = false
        } else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            biteAudioEnabled = true
            settings.biteAudioEnabled = true
            Toast.makeText(
                context,
                if (captureActive) "咬钩音频辅助已开启，重新开始记录后生效" else "咬钩音频辅助已开启",
                Toast.LENGTH_SHORT,
            ).show()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { AppTabBar(Screen.Settings) { nav.toTab(it) } },
    ) { padding ->
        val uiStyle = LocalUiStyle.current
        val tokens = LocalDiaryTokens.current
        val bento = uiStyle == UiStyle.BENTO
        val accountItems = remember(activeAccount, knownAccounts, accountVersion, profileVersion) {
            accounts.accountDisplays()
        }
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            SettingsHeader()
            GroupTitle("账号与档案", "ACCOUNT", topPadding = 9.dp)
            AccountHeroCard(
                style = uiStyle,
                accounts = accountItems,
                activeAccount = activeAccount,
                onSwitch = { hash -> manualSwitchAccount(hash) },
                onEditProfile = { hash ->
                    accountEditorTarget = hash
                    showAccountEditor = true
                },
                onAddManual = {
                    accountEditorTarget = null
                    showAccountEditor = true
                },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "不同游戏档案分开保存，记录、图鉴、统计与焕彩留影互不影响；点上方「编辑」可修改名称/UID 或删除档案。",
                fontSize = 9.5.sp,
                lineHeight = 14.sp,
                color = tokens.muted,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            Spacer(Modifier.height(8.dp))
            DiaryCard(contentPadding = 6.dp) {
                SettingSwitch(
                    AppIcons.IdCard,
                    "自动识别游戏账号",
                    if (autoUidDetect) "回到主界面或切换账号时识别右下角 UID · 略耗电"
                    else "默认关闭 · 不扫描右下角 UID，可手动选择档案",
                    autoUidDetect,
                ) { on ->
                    autoUidDetect = on
                    settings.autoUidDetect = on
                    ServiceLocator.controller.onAutoUidSettingChanged()
                    Toast.makeText(
                        context,
                        if (on) "已开启自动识别账号（略耗电）" else "已关闭自动识别，可手动切换档案",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                SettingSwitch(
                    AppIcons.User,
                    "自动读取本机昵称",
                    when {
                        settings.manualSelfNickname.isNotBlank() ->
                            "已手动设置昵称「${settings.manualSelfNickname}」；自动读取仅在清空手动昵称后生效"
                        !autoSelfNickEnabled && settings.selfNickname.isNotBlank() ->
                            "自动读取已关闭；已保存昵称「${settings.selfNickname}」仍用于过滤，可在下方清除"
                        settings.selfNickname.isNotBlank() ->
                            "当前昵称「${settings.selfNickname}」· 用于过滤自己的名字，避免误计入收获"
                        autoSelfNickEnabled -> "打开游戏菜单时自动识别顶栏昵称，仅保存在本机"
                        else -> "默认关闭 · 不读取游戏菜单昵称，可手动填写"
                    },
                    autoSelfNickEnabled,
                ) { on ->
                    autoSelfNickEnabled = on
                    settings.autoSelfNicknameEnabled = on
                    Toast.makeText(
                        context,
                        if (on) "已开启自动读取本机昵称" else "已关闭自动读取本机昵称",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }

            GroupTitle("快捷开关", "QUICK")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickToggleTile(
                    modifier = Modifier.weight(1f),
                    style = uiStyle,
                    icon = AppIcons.Pause,
                    title = "自动暂停",
                    subtitle = "离开游戏自动停",
                    checked = autoPause,
                    tint = tokens.mintSoft,
                    iconBg = tokens.primary,
                    iconTint = tokens.onPrimary,
                ) { toggleAutoPause(!autoPause) }
                QuickToggleTile(
                    modifier = Modifier.weight(1f),
                    style = uiStyle,
                    icon = AppIcons.Camera,
                    title = "焕彩截图",
                    subtitle = "焕彩时自动留图",
                    checked = radiantScreenshotEnabled,
                    tint = tokens.butterSoft,
                    iconBg = tokens.butter,
                    iconTint = tokens.stopInk,
                ) { toggleRadiantShot(!radiantScreenshotEnabled) }
            }

            GroupTitle("外观与主题", "APPEARANCE")
            DiaryCard(contentPadding = 12.dp) {
                ThemePickerPanel(
                    onModeChange = onModeChange,
                    onStyleChange = onStyleChange,
                    onAccentChange = onAccentChange,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            GroupTitle("记录与识别", "RECORD")
            GroupCard {
                SettingRow(
                    AppIcons.Display, "屏幕捕获授权",
                    if (captureActive) "已授权，正在识别画面" else "尚未开启屏幕录制",
                    if (captureActive) "运行中" else "未启动",
                    ok = captureActive,
                )

                SettingSwitch(
                    AppIcons.Pause,
                    "切后台自动暂停",
                    "离开游戏自动暂停识别，切回游戏自动恢复",
                    autoPause,
                ) { on -> toggleAutoPause(on) }
                if (autoPause) {
                    SettingRow(
                        AppIcons.Shield,
                        "自动暂停权限",
                        "用于判断你是否离开了游戏",
                        if (usageGranted) "已授权" else "去开启",
                        ok = usageGranted,
                        chevron = !usageGranted,
                        onClick = if (usageGranted) null else ({
                            usageGuideAppInfoFirst = io.github.kouseki224.petitdiary.util.UsageAccess.shouldGuideAppInfoFirst(context)
                            showUsageGuide = true
                        }),
                    )
                }
                SettingRow(
                    AppIcons.Scan, "识别区域",
                    "框选游戏里出现收获提示的位置",
                    "调整", chevron = true,
                ) { nav.go(Screen.Calibrate) }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingIcon(AppIcons.Game)
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("当前玩法", fontSize = 13.5.sp, fontWeight = FontWeight.W700)
                            Text(
                                "自动判断钓鱼 / 捕虫 / 赶海，识别不准可手动指定",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            SettingsRepository.MODE_AUTO to "自动",
                            SettingsRepository.MODE_FISH to "钓鱼",
                            SettingsRepository.MODE_INSECT to "捕虫",
                            SettingsRepository.MODE_SHORE to "赶海",
                        ).forEach { (id, label) ->
                            ThemeChip(label, gameplayMode == id) {
                                gameplayMode = id
                                settings.gameplayMode = id
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingIcon(AppIcons.Timer)
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("识别频率", fontSize = 13.5.sp, fontWeight = FontWeight.W700)
                            Text("每秒识别 ${"%.1f".format(fps)} 次 · 推荐 2 次", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${"%.1f".format(fps)} 次", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.W700)
                            Spacer(Modifier.width(6.dp))
                            ResetDefaultChip(enabled = fps != 2f) {
                                fps = 2f
                                settings.sampleFps = 2f
                            }
                        }
                    }
                    DiarySlider(
                        value = fps,
                        range = 1f..5f,
                        onValueChange = {
                            fps = (it * 10).toInt() / 10f
                            settings.sampleFps = fps
                        },
                        ticks = listOf("1", "2", "3", "4", "5"),
                        highlightTickIndex = 1,
                    )
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingIcon(AppIcons.Sliders)
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("待确认阈值", fontSize = 13.5.sp, fontWeight = FontWeight.W700)
                            Text(
                                "越高越不容易进待确认 · 当前：${PendingGate.label(pendingThreshold)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ResetDefaultChip(enabled = pendingThreshold != PendingGate.DEFAULT) {
                            pendingThreshold = PendingGate.DEFAULT
                            settings.pendingThreshold = PendingGate.DEFAULT
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PendingGate.LEVELS.forEach { id ->
                            ThemeChip(PendingGate.label(id), pendingThreshold == id) {
                                pendingThreshold = id
                                settings.pendingThreshold = id
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        PendingGate.description(pendingThreshold),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingIcon(AppIcons.Package)
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("游戏包名", fontSize = 13.5.sp, fontWeight = FontWeight.W700)
                            Text("通常无需填写；自动找不到游戏时再填", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    DiaryTextField(
                        value = gamePackage,
                        onValueChange = {
                            gamePackage = it
                            settings.gamePackage = it
                        },
                        placeholder = "留空自动检测",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                SettingRow(AppIcons.Test, "离线识别测试", "用截图或录屏检查识别效果", "去测试", chevron = true) {
                    nav.go(Screen.SampleTest)
                }
            }

            GroupTitle("悬浮窗与通知", "FLOAT")
            GroupCard {
                SettingSwitch(
                    AppIcons.Float, "悬浮窗",
                    "浮在游戏上方显示实时数据，并提供快捷启停与透明度调整",
                    floatEnabled,
                ) { on -> toggleFloat(on) }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingIcon(AppIcons.Opacity)
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("悬浮窗透明度", fontSize = 13.5.sp, fontWeight = FontWeight.W700)
                            Text("${(floatAlpha * 100).roundToInt()}% · 越低越不挡画面", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${(floatAlpha * 100).roundToInt()}%", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.W700)
                            Spacer(Modifier.width(6.dp))
                            ResetDefaultChip(enabled = floatAlpha != 1f) {
                                floatAlpha = 1f
                                settings.floatAlpha = 1f
                                if (settings.floatEnabled && android.provider.Settings.canDrawOverlays(context)) {
                                    io.github.kouseki224.petitdiary.capture.FloatWindowService.sync(context, true)
                                }
                            }
                        }
                    }
                    DiarySlider(
                        value = floatAlpha,
                        range = 0.3f..1f,
                        onValueChange = {
                            floatAlpha = (it.coerceIn(0.3f, 1f) * 100).roundToInt() / 100f
                            settings.floatAlpha = floatAlpha
                        },
                        onValueChangeFinished = {
                            if (settings.floatEnabled && android.provider.Settings.canDrawOverlays(context)) {
                                io.github.kouseki224.petitdiary.capture.FloatWindowService.sync(context, true)
                            }
                        },
                        ticks = listOf("30%", "50%", "100%"),
                        toFraction = ::floatAlphaToSliderFraction,
                        fromFraction = ::sliderFractionToFloatAlpha,
                    )
                }
                SettingSwitch(
                    AppIcons.Eye, "记录时自动显示悬浮窗",
                    "开始记录自动出现，停止后保留以便快速再次开始（需悬浮窗权限）",
                    floatAutoFollow,
                ) { on ->
                    floatAutoFollow = on
                    settings.floatAutoFollowCapture = on
                    if (on && captureActive && android.provider.Settings.canDrawOverlays(context)) {
                        floatEnabled = true
                        settings.floatEnabled = true
                        ServiceLocator.notifyFloatConfigChanged()
                        io.github.kouseki224.petitdiary.capture.FloatWindowService.sync(context, true)
                    }
                }
                SettingSwitch(
                    AppIcons.Tap, "点击穿透",
                    "开启后点击会穿透到游戏，长按悬浮窗可拖动",
                    floatClickThrough,
                ) {
                    floatClickThrough = it
                    settings.floatClickThrough = it
                    if (settings.floatEnabled && android.provider.Settings.canDrawOverlays(context)) {
                        io.github.kouseki224.petitdiary.capture.FloatWindowService.sync(context, true)
                    }
                }
                SettingRow(
                    AppIcons.Drag, "悬浮窗位置",
                    "长按悬浮窗拖动调整位置",
                    if (floatEnabled) "重置" else "需要先开启",
                ) {
                    settings.floatX = 0.5f
                    settings.floatY = 0.10f
                    if (floatEnabled && android.provider.Settings.canDrawOverlays(context)) {
                        io.github.kouseki224.petitdiary.capture.FloatWindowService.sync(context, true)
                    }
                    Toast.makeText(context, "已重置到正中上方", Toast.LENGTH_SHORT).show()
                }
                SettingSwitch(
                    AppIcons.Bolt, "常驻通知栏快捷控制",
                    "在通知栏快速开始/停止记录、开关悬浮窗（需通知权限）",
                    quickControlsEnabled,
                ) { on ->
                    if (!on) {
                        quickControlsEnabled = false
                        settings.quickControlsEnabled = false
                        io.github.kouseki224.petitdiary.capture.QuickControlService.sync(context, false)
                    } else if (Build.VERSION.SDK_INT >= 33 &&
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        quickControlsPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        quickControlsEnabled = true
                        settings.quickControlsEnabled = true
                        io.github.kouseki224.petitdiary.capture.QuickControlService.sync(context, true)
                    }
                }
            }

            GroupTitle("焕彩体验", "RADIANT")
            GroupCard {
                SettingSwitch(
                    AppIcons.Camera, "焕彩截图",
                    "焕彩出现时自动保存整屏截图到相册「种星日记」",
                    radiantScreenshotEnabled,
                ) { on -> toggleRadiantShot(on) }
                SettingSwitch(
                    AppIcons.Bell, "焕彩提示通知",
                    "发现焕彩时提醒；开启焕彩截图时会同步告知保存结果",
                    radiantNotifyEnabled,
                ) { on ->
                    if (on) {
                        showRadiantNotifyDialog = true
                    } else {
                        radiantNotifyEnabled = false
                        settings.radiantNotifyEnabled = false
                        Toast.makeText(context, "焕彩提示通知已关闭", Toast.LENGTH_SHORT).show()
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(
                        "焕彩标记与统计始终开启；截图和通知可独立关闭，随时可在设置调整。",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            GroupTitle("昵称与过滤", "IDENTITY")
            GroupCard {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingIcon(AppIcons.Edit)
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("手动昵称", fontSize = 13.5.sp, fontWeight = FontWeight.W700)
                            Text(
                                when {
                                    settings.manualSelfNickname.isNotBlank() ->
                                        "当前使用手动昵称「${settings.manualSelfNickname}」· 用于过滤自己的名字，避免误计入收获"
                                    settings.selfNickname.isNotBlank() ->
                                        "当前昵称「${settings.selfNickname}」· 用于过滤自己的名字，避免误计入收获"
                                    else -> "填写自己的游戏昵称，用于过滤自己的名字，避免被误计入收获"
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DiaryTextField(
                            value = selfNickInput,
                            onValueChange = { selfNickInput = it },
                            placeholder = "输入你的游戏昵称",
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "保存",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.W800,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val n = io.github.kouseki224.petitdiary.recognition.SelfNicknameReader.normalize(selfNickInput.trim())
                                    settings.manualSelfNickname = n
                                    selfNickInput = n
                                    autoSelfNick = settings.autoSelfNickname
                                    val msg = when {
                                        n.isNotBlank() -> "本机昵称已保存"
                                        autoSelfNickEnabled && autoSelfNick.isNotBlank() -> "已清除手动昵称，改用自动读取"
                                        autoSelfNick.isNotBlank() -> "已清除手动昵称，继续使用已保存的自动昵称"
                                        else -> "已清除手动昵称"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                    if (autoSelfNick.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (autoSelfNickEnabled) "自动读取：$autoSelfNick"
                                else "自动读取已关闭 · 已保存昵称：$autoSelfNick",
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "清除自动",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        settings.autoSelfNickname = ""
                                        autoSelfNick = ""
                                        accounts.clearAutoNickname(activeAccount)
                                        Toast.makeText(context, "已清除自动读取的昵称", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    } else if (!autoSelfNickEnabled) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "自动读取已关闭；可开启自动读取，或直接填写上方手动昵称",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingIcon(AppIcons.Filter)
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("额外跳过名单", fontSize = 13.5.sp, fontWeight = FontWeight.W700)
                            Text("兜底：好友捕获的提醒被误计入自己收获时，用名单跳过", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DiaryTextField(
                            value = newNickname,
                            onValueChange = { newNickname = it },
                            placeholder = "输入要跳过的昵称",
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "添加",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.W800,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val n = io.github.kouseki224.petitdiary.recognition.SelfNicknameReader.normalize(newNickname.trim())
                                    if (n.isNotEmpty()) {
                                        settings.addNickname(n)
                                        nickBlacklist = settings.nicknameBlacklist
                                        newNickname = ""
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                    if (nickBlacklist.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            nickBlacklist.forEach { name ->
                                Row(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(start = 9.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(name, fontSize = 11.sp, fontWeight = FontWeight.W700)
                                    Spacer(Modifier.size(4.dp))
                                    Text(
                                        "×",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                settings.removeNickname(name)
                                                nickBlacklist = settings.nicknameBlacklist
                                            }
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                    } else {
                        Text("暂无名单", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }

            GroupTitle("收益估算", "PROFIT")
            GroupCard {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingIcon(AppIcons.Coins)
                        Spacer(Modifier.size(10.dp))
                        Column {
                            Text("时鱼汤熟练度", fontSize = 13.5.sp, fontWeight = FontWeight.W700)
                            Text("用于首页、历史与统计的收益估算", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            SettingsRepository.SOUP_BEGINNER to "入门",
                            SettingsRepository.SOUP_PROFICIENT to "掌握",
                            SettingsRepository.SOUP_SKILLED to "熟练",
                            SettingsRepository.SOUP_PERFECT to "完美",
                        ).forEach { (id, label) ->
                            ThemeChip(label, soupTier == id) {
                                soupTier = id
                                settings.soupTier = id
                            }
                        }
                    }
                }
            }

            GroupTitle("实验与调试", "ADVANCED")
            GroupCard {
                SettingSwitch(
                    AppIcons.Volume, "咬钩音频辅助",
                    "实验性功能 · 通过系统音频识别咬钩声，增强记录准确度（需录音权限）",
                    biteAudioEnabled,
                ) { on -> toggleBiteAudio(on) }
                SettingSwitch(AppIcons.Wrench, "调试详情面板", "在悬浮窗里查看识别详情，排查问题时用", debugMode) { on ->
                    debugMode = on
                    settings.debugMode = on
                    if (settings.floatEnabled && android.provider.Settings.canDrawOverlays(context)) {
                        io.github.kouseki224.petitdiary.capture.FloatWindowService.sync(context, true)
                    }
                }
            }

            GroupTitle("数据与边界", "DATA")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DataActionTile(
                    modifier = Modifier.weight(1f),
                    style = uiStyle,
                    icon = AppIcons.Download,
                    title = "导出记录",
                    subtitle = "保存为 JSON 文件",
                    tint = tokens.mintSoft,
                    iconTint = tokens.primary,
                ) { exportLauncher.launch(io.github.kouseki224.petitdiary.util.TimeUtil.exportJsonFileName()) }
                DataActionTile(
                    modifier = Modifier.weight(1f),
                    style = uiStyle,
                    icon = AppIcons.Upload,
                    title = "导入 JSON",
                    subtitle = "预览确认后导入记录",
                    tint = tokens.skySoft,
                    iconTint = tokens.sky,
                ) { importRecordLauncher.launch(arrayOf("*/*")) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DataActionTile(
                    modifier = Modifier.weight(1f),
                    style = uiStyle,
                    icon = AppIcons.Shield,
                    title = "隐私与边界",
                    subtitle = "了解数据如何保存",
                    tint = tokens.butterSoft,
                    iconTint = tokens.gold,
                ) { showPrivacy = true }
                DataActionTile(
                    modifier = Modifier.weight(1f),
                    style = uiStyle,
                    icon = AppIcons.Flag,
                    title = "公平运营声明",
                    subtitle = "了解使用约定",
                    tint = tokens.lilacSoft,
                    iconTint = tokens.lilac,
                ) { showFairness = true }
            }
            Spacer(Modifier.height(8.dp))
            GroupCard {
                SettingRow(
                    AppIcons.Megaphone,
                    "最新公告",
                    "项目动态、维护通知与使用提示",
                    if (announcementUnread > 0) "$announcementUnread 条未读" else "查看",
                    chevron = true,
                ) { showAnnouncements = true }
                SettingRow(
                    AppIcons.Refresh,
                    "检查更新",
                    "当前版本 v${BuildConfig.VERSION_NAME} · 从 GitHub Releases 获取",
                    if (UpdateManager.isConfigured) "检查" else "未配置",
                    chevron = true,
                ) { showUpdate = true }
                SettingRow(
                    AppIcons.Share,
                    "QQ 交流群",
                    "点击复制群号，问题反馈与玩家交流",
                    QQ_GROUP_NUMBER,
                    chevron = true,
                ) {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("QQ 群号", QQ_GROUP_NUMBER))
                    Toast.makeText(context, "已复制 QQ 群号：$QQ_GROUP_NUMBER", Toast.LENGTH_SHORT).show()
                }
                SettingRow(
                    AppIcons.Book,
                    "开源许可与声明",
                    "非官方同人工具 · AGPL-3.0-only",
                    "查看",
                    chevron = true,
                ) { showLegal = true }
            }

            GroupTitle("使用指引", "GUIDE")
            GroupCard {
                SettingRow(
                    AppIcons.Compass,
                    "首次启动引导",
                    "重新查看欢迎、权限与体验设置",
                    "重新查看",
                    chevron = true,
                ) { onReplayOnboarding() }
                SettingRow(
                    AppIcons.Home,
                    "首页导览",
                    "重播主题入口与开始记录提示",
                    "重播",
                    chevron = true,
                ) {
                    settings.homeGuideDone = false
                    ServiceLocator.requestHomeGuideReplay()
                    nav.toTab(Screen.Home)
                }
            }

            Text(
                "种星日记 ${BuildConfig.VERSION_NAME} · 非官方同人工具",
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
            )
        }
    }
    if (showAccountEditor) {
        AccountProfileEditorSheet(
            targetHash = accountEditorTarget,
            onDismiss = { showAccountEditor = false },
            onSaved = {
                showAccountEditor = false
                accountVersion++
            },
        )
    }

    pendingImport?.let { pending ->
        ImportRecordSheet(
            pending = pending,
            busy = importBusy,
            error = importError,
            captureActive = captureActive,
            onDismiss = {
                if (!importBusy) {
                    pendingImport = null
                    importError = null
                }
            },
            onConfirmCurrent = { runImport(pending, switchToSource = false) },
            onCreateOrSwitchSource = { runImport(pending, switchToSource = true) },
        )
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
                title = { Text("开启「自动暂停」权限", fontWeight = FontWeight.W800) },
                text = {
                    Text(
                        "自动暂停需要「使用情况访问」权限，用来判断你是否离开游戏。\n\n" +
                            "请点「去开启」，打开「允许访问应用使用情况数据」。\n\n" +
                            "如果仍提示「由受限设置控制 / 已拒绝获取敏感权限」：返回应用信息 → 权限管理 → 右上角「⋮」→ 允许应用获取权限，再回来重试。\n\n" +
                            "标准路径：系统设置 → 隐私保护 → 权限管理 → 特殊权限设置 → 使用情况访问权限 → 种星日记。\n\n" +
                            "如果不需要自动暂停，可以不用开启。",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = {
                            io.github.kouseki224.petitdiary.util.UsageAccess.openAppInfo(context)
                        }) { Text("应用信息") }
                        TextButton(onClick = {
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

    if (showAnnouncements) {
        AnnouncementCenterDialog(onDismiss = {
            showAnnouncements = false
            announcementUnread = AnnouncementRepository.cached(context)
                .count { !AnnouncementRepository.isRead(context, it) }
        })
    }

    if (showUpdate) {
        UpdateDialog(onDismiss = { showUpdate = false })
    }

    if (showLegal) {
        AlertDialog(
            onDismissRequest = { showLegal = false },
            title = { Text("开源许可与使用声明", fontWeight = FontWeight.W800) },
            text = {
                Text(
                    "本工具为独立非官方同人作品，与《星布谷地》游戏官方及发行方无任何隶属、合作或授权关系。\n\n" +
                        "· 仅通过你主动授权的系统屏幕捕获识别画面，并做本地记录\n" +
                        "· 不读取、不注入、不修改任何游戏进程内存或网络封包\n" +
                        "· 不自动点击或操控游戏，不模拟触控\n" +
                        "· 识别与记录默认全部在本机完成；启动时最多每 24 小时静默检查一次更新，也可手动检查 GitHub Releases\n" +
                        "· 源码以 AGPL-3.0-only 开源，第三方模型/素材许可见仓库 THIRD_PARTY_NOTICES.md",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/Kouseki224/PetitDiary"),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Text("项目主页") }
            },
            dismissButton = { TextButton(onClick = { showLegal = false }) { Text("关闭") } },
        )
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("隐私与使用边界", fontWeight = FontWeight.W800) },
            text = {
                Text(
                    "本工具为独立非官方同人工具，与《星布谷地》官方及发行方无隶属、合作或授权关系，仅用于个人记录游戏收获。\n\n" +
                        "· 仅通过你授权的系统屏幕捕获识别画面；不读取、不注入、不修改任何游戏进程内存或网络封包\n" +
                        "· 不自动点击或操控游戏\n" +
                        "· 屏幕画面只在本机识别，不会上传\n" +
                        "· 开启「焕彩截图」会自动保存整屏画面到相册；手动选择截图或保存分享图也会写入相册\n" +
                        "· 账号 UID 与昵称仅保存在本机用于档案展示，不上传；导出 JSON 会携带来源 UID 与识别证据，分享前请自查\n" +
                        "· 导入前会展示来源 UID、导出时间、记录数量与目标档案，确认后才写入；来源 UID 不一致时可新建/切换来源档案或仍导入当前档案\n" +
                        "· 启动/刷新公告、静默或手动检查更新时会访问 GitHub，不携带账号信息\n" +
                        "· 识别记录和统计只保存在本机\n" +
                        "· 请遵守游戏官方用户协议，勿用于商业用途",
                    fontSize = 13.sp,
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("知道了") } },
        )
    }

    if (showRadiantNotifyDialog) {
        AlertDialog(
            onDismissRequest = { showRadiantNotifyDialog = false },
            title = { Text("开启焕彩提示通知", fontWeight = FontWeight.W800) },
            text = {
                Text(
                    "发现焕彩个体会发一条通知提醒你，需要允许通知权限。\n\n" +
                        "即使关闭此开关，只要开启「焕彩截图」，保存结果仍会通过通知和 Toast 提醒。\n\n" +
                        "焕彩记录和统计始终开启，不依赖这个开关。",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRadiantNotifyDialog = false
                    requestEnableRadiantNotify()
                }) { Text("去授权并开启") }
            },
            dismissButton = {
                TextButton(onClick = { showRadiantNotifyDialog = false }) { Text("取消") }
            },
        )
    }

    if (showRadiantScreenshotDialog) {
        AlertDialog(
            onDismissRequest = { showRadiantScreenshotDialog = false },
            title = { Text("开启焕彩自动截图", fontWeight = FontWeight.W800) },
            text = {
                Text(
                    "开启后，发现焕彩时会自动保存一张整屏截图到相册「种星日记」，并同步到背包的焕彩橱窗，方便查看和分享。\n\n" +
                        "截图只在你开启后保存，关闭开关即停止。",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRadiantScreenshotDialog = false
                    radiantScreenshotEnabled = true
                    settings.radiantScreenshotEnabled = true
                    Toast.makeText(context, "焕彩自动截图已开启", Toast.LENGTH_SHORT).show()
                }) { Text("确认开启") }
            },
            dismissButton = {
                TextButton(onClick = { showRadiantScreenshotDialog = false }) { Text("取消") }
            },
        )
    }

    if (showFairness) {
        AlertDialog(
            onDismissRequest = { showFairness = false },
            title = { Text("公平运营声明", fontWeight = FontWeight.W800) },
            text = {
                Text(
                    "本工具为独立非官方同人工具，与游戏官方及发行方无关，未获其授权或认可。\n\n" +
                        "· 仅通过系统屏幕捕获做本地识别与记录，不读取、不注入、不修改任何游戏进程内存或网络封包\n" +
                        "· 不自动点击或操控游戏\n" +
                        "· 仅用于个人记录自己的游戏收获，数据保存在本机\n" +
                        "· 请遵守游戏官方的用户协议与公平运营声明\n" +
                        "· 请勿用于商业用途、代练或任何破坏游戏公平性的行为",
                    fontSize = 13.sp,
                )
            },
            confirmButton = { TextButton(onClick = { showFairness = false }) { Text("知道了") } },
        )
    }
}

private const val QQ_GROUP_NUMBER = "1134472532"

private data class ImportOutcome(
    val targetHash: String,
    val result: RecordImportResult,
    val switched: Boolean,
)

private val recordImportInFlight = AtomicBoolean(false)

private fun pct(v: Float) = "%.0f%%".format(v * 100)

@Composable
private fun SettingsHeader() {
    val style = LocalUiStyle.current
    val tokens = LocalDiaryTokens.current
    val bento = style == UiStyle.BENTO
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Text(
            if (bento) "SETTINGS · 偏好设置" else "CONTROL · 控制台",
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.primary,
            letterSpacing = 0.8.sp,
        )
        Spacer(Modifier.height(1.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "设置",
                fontSize = 29.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = tokens.titleFont,
                color = tokens.ink,
                lineHeight = 32.sp,
            )
            Spacer(Modifier.size(7.dp))
            ThemeMark()
        }
        Text(
            if (bento) "把记录调成顺手又顺眼的样子" else "把星球调成你的节奏",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = tokens.muted,
        )
    }
}

@Composable
private fun GroupTitle(text: String, kicker: String? = null, topPadding: Dp = 15.dp) {
    val tokens = LocalDiaryTokens.current
    val bento = LocalUiStyle.current == UiStyle.BENTO
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, top = topPadding, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!bento) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(tokens.primary))
            Spacer(Modifier.size(6.dp))
        }
        Text(
            text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.ink,
            fontFamily = tokens.titleFont,
            letterSpacing = 0.4.sp,
        )
        if (!kicker.isNullOrBlank()) {
            Spacer(Modifier.size(6.dp))
            Text(
                kicker,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.primary,
                letterSpacing = 0.8.sp,
            )
        }
        Spacer(Modifier.size(7.dp))
        Box(Modifier.height(1.dp).weight(1f).background(tokens.line.copy(alpha = 0.65f)))
    }
}

@Composable
private fun DiaryTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val tokens = LocalDiaryTokens.current
    val shape = fieldShape()
    Box(
        modifier
            .height(42.dp)
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, tokens.line, shape)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontSize = 11.5.sp, color = tokens.muted)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = TextStyle(fontSize = 12.sp, color = tokens.ink),
            cursorBrush = SolidColor(tokens.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun floatAlphaToSliderFraction(value: Float): Float {
    val v = value.coerceIn(0.3f, 1f)
    return if (v <= 0.5f) {
        0.5f * (v - 0.3f) / 0.2f
    } else {
        0.5f + 0.5f * (v - 0.5f) / 0.5f
    }.coerceIn(0f, 1f)
}

private fun sliderFractionToFloatAlpha(fraction: Float): Float {
    val f = fraction.coerceIn(0f, 1f)
    return if (f <= 0.5f) {
        0.3f + (f / 0.5f) * 0.2f
    } else {
        0.5f + ((f - 0.5f) / 0.5f) * 0.5f
    }.coerceIn(0.3f, 1f)
}

@Composable
private fun DiarySlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    ticks: List<String> = emptyList(),
    highlightTickIndex: Int? = null,
    toFraction: ((Float) -> Float)? = null,
    fromFraction: ((Float) -> Float)? = null,
) {
    val tokens = LocalDiaryTokens.current
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    val frac = (toFraction?.invoke(value) ?: ((value - range.start) / span)).coerceIn(0f, 1f)
    val latestFromFraction = rememberUpdatedState(fromFraction)
    val latestOnValueChange = rememberUpdatedState(onValueChange)
    val latestOnFinished = rememberUpdatedState(onValueChangeFinished)
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(34.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val widthPx = constraints.maxWidth.coerceAtLeast(1)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tokens.line.copy(alpha = 0.8f)),
            )
            Box(
                Modifier
                    .fillMaxWidth(frac)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tokens.primary),
            )
            Box(
                Modifier
                    .offset(x = (maxWidth - 16.dp) * frac)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(tokens.primary)
                    .border(2.dp, tokens.surface, CircleShape),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(range, widthPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val touchSlop = viewConfiguration.touchSlop
                            val thumbPx = 16.dp.toPx()
                            val usableWidth = (widthPx - thumbPx).coerceAtLeast(1f)
                            fun applyFraction(fraction: Float) {
                                val f = fraction.coerceIn(0f, 1f)
                                val mapping = latestFromFraction.value
                                val newValue = if (mapping != null) mapping(f) else range.start + span * f
                                latestOnValueChange.value(newValue)
                            }
                            fun fractionAt(x: Float): Float =
                                ((x - thumbPx / 2f) / usableWidth).coerceIn(0f, 1f)
                            var dragging = false
                            var vertical = false
                            drag(down.id) { change ->
                                if (vertical) return@drag
                                if (!dragging) {
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                                        dragging = true
                                    } else if (abs(dy) > touchSlop && abs(dy) >= abs(dx)) {
                                        vertical = true
                                        return@drag
                                    }
                                }
                                if (dragging) {
                                    change.consume()
                                    applyFraction(fractionAt(change.position.x))
                                }
                            }
                            if (dragging) latestOnFinished.value()
                        }
                    },
            )
        }
        if (ticks.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ticks.forEachIndexed { index, label ->
                    val highlight = index == highlightTickIndex
                    Text(
                        label,
                        fontSize = 8.sp,
                        fontWeight = if (highlight) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (highlight) tokens.primary else tokens.muted.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ResetDefaultChip(enabled: Boolean, onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .pressClickable(enabled = enabled, pressedScale = 0.92f, onClick = onClick)
            .clip(shape)
            .background(if (enabled) tokens.primarySoft else tokens.surface2)
            .border(1.dp, if (enabled) tokens.primary.copy(alpha = 0.32f) else tokens.line.copy(alpha = 0.55f), shape)
            .padding(horizontal = 7.dp, vertical = 4.dp),
    ) {
        Text(
            "恢复默认",
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (enabled) tokens.primary else tokens.muted.copy(alpha = 0.55f),
        )
    }
}

@Composable
private fun GroupCard(content: @Composable () -> Unit) {
    DiaryCard(contentPadding = 6.dp) { content() }
}

@Composable
private fun AccountHeroCard(
    style: UiStyle,
    accounts: List<io.github.kouseki224.petitdiary.data.AccountDisplay>,
    activeAccount: String,
    onSwitch: (String) -> Unit,
    onEditProfile: (String) -> Unit,
    onAddManual: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val accent = LocalThemeAccent.current
    val bento = style == UiStyle.BENTO
    val shape = if (bento) RoundedCornerShape(26.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
    val ink = if (bento) Color.White else tokens.ink
    val sub = if (bento) Color.White.copy(alpha = 0.76f) else tokens.muted
    val iconShape = if (bento) RoundedCornerShape(16.dp) else RoundedCornerShape(16.dp, 16.dp, 16.dp, 6.dp)
    val slotShape = RoundedCornerShape(14.dp)
    val shadowColor = if (bento) tokens.heroEnd.copy(alpha = 0.27f) else tokens.ink.copy(alpha = 0.12f)
    val current = accounts.firstOrNull { it.hash == activeAccount } ?: accounts.firstOrNull()
    val orderedAccounts = if (current == null) accounts else listOf(current) + accounts.filter { it.hash != current.hash }
    val nextAccount = if (accounts.size > 1 && current != null) {
        val currentIndex = accounts.indexOfFirst { it.hash == current.hash }.coerceAtLeast(0)
        accounts[(currentIndex + 1) % accounts.size].hash
    } else null
    Box(
        Modifier
            .fillMaxWidth()
            .shadow(if (bento) 12.dp else 8.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .then(
                if (bento) Modifier.background(statusGradient())
                else Modifier
                    .background(Brush.verticalGradient(listOf(tokens.primarySoft, tokens.surface)))
                    .border(1.dp, tokens.primary.copy(alpha = 0.24f), shape)
            ),
    ) {
        ThemeMotif(Modifier.matchParentSize(), style = style, accent = accent)
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(46.dp)
                        .shadow(2.dp, iconShape, ambientColor = tokens.ink.copy(alpha = 0.18f), spotColor = tokens.ink.copy(alpha = 0.18f))
                        .clip(iconShape)
                        .background(if (bento) tokens.stopBg else tokens.surface)
                        .border(1.dp, if (bento) Color.White.copy(alpha = 0.35f) else tokens.line, iconShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        current?.initial ?: "档",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = tokens.titleFont,
                        color = if (bento) tokens.deep else tokens.primary,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "当前档案",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = sub,
                        letterSpacing = 0.5.sp,
                    )
                    Text(
                        current?.name ?: "默认档案",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = tokens.titleFont,
                        color = ink,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Text(
                        when {
                            current == null -> ""
                            current.uid.isNotBlank() && current.aliasOrNick.isNotBlank() -> "UID ${current.uid} · 独立统计"
                            current.uid.isNotBlank() -> "已识别游戏 UID · 独立统计"
                            current.isDefault -> "等待自动识别 UID"
                            else -> "UID 待识别 · 独立统计"
                        },
                        fontSize = 8.5.sp,
                        color = sub,
                        maxLines = 1,
                    )
                }
                if (current != null) {
                    Row(
                        Modifier
                            .pressClickable(pressedScale = 0.94f) { onEditProfile(current.hash) }
                            .clip(RoundedCornerShape(50))
                            .background(if (bento) Color.White.copy(alpha = 0.17f) else tokens.surface)
                            .border(
                                1.dp,
                                if (bento) Color.White.copy(alpha = 0.2f) else tokens.line,
                                RoundedCornerShape(50),
                            )
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            AppIcons.Edit,
                            null,
                            Modifier.size(10.dp),
                            tint = if (bento) Color.White else tokens.primary,
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "编辑",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (bento) Color.White else tokens.primary,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Row(
                    Modifier
                        .then(if (nextAccount != null) Modifier.pressClickable(pressedScale = 0.94f) { onSwitch(nextAccount) } else Modifier)
                        .clip(RoundedCornerShape(50))
                        .background(if (bento) Color.White.copy(alpha = 0.17f) else tokens.surface)
                        .border(
                            1.dp,
                            if (bento) Color.White.copy(alpha = 0.2f) else tokens.line,
                            RoundedCornerShape(50),
                        )
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.Swap,
                        null,
                        Modifier.size(11.dp),
                        tint = if (bento) Color.White else tokens.primary,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "切换",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (bento) Color.White else tokens.primary,
                    )
                }
            }
            Spacer(Modifier.height(11.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                orderedAccounts.forEach { item ->
                    val hash = item.hash
                    val selected = hash == activeAccount
                    val slotLabel = when {
                        item.aliasOrNick.isNotBlank() -> item.aliasOrNick
                        item.uid.isNotBlank() -> item.uid
                        item.isDefault -> "默认档案"
                        else -> "UID 待识别"
                    }
                    Row(
                        Modifier
                            .width(104.dp)
                            .height(44.dp)
                            .pressClickable(pressedScale = 0.97f) { if (!selected) onSwitch(hash) }
                            .clip(slotShape)
                            .background(
                                when {
                                    selected && bento -> Color.White.copy(alpha = 0.22f)
                                    selected -> tokens.primarySoft
                                    bento -> Color.White.copy(alpha = 0.11f)
                                    else -> tokens.surface
                                }
                            )
                            .border(
                                1.dp,
                                when {
                                    selected && bento -> Color.White.copy(alpha = 0.32f)
                                    selected -> tokens.primary
                                    bento -> Color.White.copy(alpha = 0.13f)
                                    else -> tokens.line
                                },
                                slotShape,
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    when {
                                        selected && bento -> tokens.heroHi
                                        bento -> Color.White.copy(alpha = 0.2f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                item.initial,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = when {
                                    selected && bento -> tokens.stopInk
                                    bento -> Color.White
                                    else -> tokens.primary
                                },
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                slotLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ink,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                            Text(
                                if (selected) "当前" else if (item.isDefault) "未识别" else "点击切换",
                                fontSize = 7.sp,
                                color = sub,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .width(78.dp)
                        .height(44.dp)
                        .clip(slotShape)
                        .then(
                            Modifier.insetDashedBorder(
                                color = if (bento) Color.White.copy(alpha = 0.36f) else tokens.line,
                                cornerRadius = 14.dp,
                                strokeWidth = 1.dp,
                                inset = 1.dp,
                                dash = 4.dp,
                                gap = 4.dp,
                            )
                        )
                        .pressClickable(pressedScale = 0.97f, onClick = onAddManual),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "+ 新档",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (bento) Color.White.copy(alpha = 0.86f) else tokens.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickToggleTile(
    modifier: Modifier = Modifier,
    style: UiStyle,
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    tint: Color,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val bento = style == UiStyle.BENTO
    val shape = tileShape()
    val iconShape = if (bento) RoundedCornerShape(11.dp) else RoundedCornerShape(12.dp, 12.dp, 12.dp, 4.dp)
    val shadowColor = tokens.ink.copy(alpha = 0.08f)
    Row(
        modifier
            .height(if (bento) 64.dp else 58.dp)
            .pressClickable(pressedScale = 0.97f, onClick = onClick)
            .shadow(if (bento) 3.dp else 2.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(if (bento) tint else tokens.surface)
            .then(if (bento) Modifier else Modifier.border(1.dp, tokens.line.copy(alpha = 0.75f), shape))
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(iconShape)
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(16.dp), tint = iconTint)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, maxLines = 1)
            Text(
                subtitle,
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.muted,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        DiaryMiniSwitch(checked, tokens.primary, tokens.line)
    }
}

@Composable
private fun DiaryMiniSwitch(checked: Boolean, onColor: Color, offColor: Color) {
    val bg by animateColorAsState(
        targetValue = if (checked) onColor else offColor,
        animationSpec = tween(150),
        label = "miniSwitchBg",
    )
    val thumbX by animateDpAsState(
        targetValue = if (checked) 14.dp else 0.dp,
        animationSpec = tween(150),
        label = "miniSwitchThumb",
    )
    Box(
        Modifier
            .size(width = 34.dp, height = 20.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset { IntOffset(thumbX.roundToPx(), 0) }
                .size(16.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
private fun DataActionTile(
    modifier: Modifier = Modifier,
    style: UiStyle,
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    iconTint: Color,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val bento = style == UiStyle.BENTO
    val shape = tileShape()
    val shadowColor = tokens.ink.copy(alpha = 0.08f)
    Row(
        modifier
            .height(if (bento) 58.dp else 54.dp)
            .pressClickable(pressedScale = 0.97f, onClick = onClick)
            .shadow(if (bento) 2.dp else 0.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(if (bento) tint else tokens.surface)
            .then(if (bento) Modifier else Modifier.border(1.dp, tokens.line.copy(alpha = 0.75f), shape))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = iconTint)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, maxLines = 1)
            Text(
                subtitle,
                fontSize = 7.5.sp,
                color = tokens.muted,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SettingIcon(icon: ImageVector) {
    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val shape = if (style == UiStyle.BENTO) RoundedCornerShape(11.dp) else CircleShape
    val (bg, fg) = when (icon) {
        AppIcons.Float, AppIcons.Opacity, AppIcons.Eye, AppIcons.Tap -> tokens.skySoft to tokens.sky
        AppIcons.Test, AppIcons.Scan, AppIcons.Download, AppIcons.Upload, AppIcons.Sliders,
        AppIcons.Timer, AppIcons.Package, AppIcons.Wrench, AppIcons.Coins -> tokens.butterSoft to tokens.gold
        AppIcons.Bell, AppIcons.Sparkle, AppIcons.Game, AppIcons.Star, AppIcons.Volume,
        AppIcons.Camera, AppIcons.Bolt, AppIcons.Megaphone, AppIcons.Refresh -> tokens.accentSoft to tokens.accentColor
        AppIcons.Shield, AppIcons.Book, AppIcons.Flag, AppIcons.Compass, AppIcons.Display -> tokens.lilacSoft to tokens.lilac
        AppIcons.Play, AppIcons.Pause -> tokens.mintSoft to tokens.primary
        else -> tokens.primarySoft to tokens.primary
    }
    Box(
        Modifier
            .size(29.dp)
            .clip(shape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(15.dp), tint = fg)
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    name: String,
    sub: String,
    value: String,
    ok: Boolean = false,
    chevron: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressClickable(pressedScale = 0.985f, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingIcon(icon)
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 13.5.sp, fontWeight = FontWeight.W700)
            Text(sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            value,
            fontSize = 12.5.sp,
            fontWeight = if (ok) FontWeight.W700 else FontWeight.W500,
            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (chevron) {
            Spacer(Modifier.size(4.dp))
            Icon(AppIcons.Chev, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingSwitch(
    icon: ImageVector,
    name: String,
    sub: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(pressedScale = 0.985f) { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingIcon(icon)
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 13.5.sp, fontWeight = FontWeight.W700)
            Text(sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val switchBg by animateColorAsState(
            targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            animationSpec = tween(150),
            label = "settingSwitchBg",
        )
        val thumbX by animateDpAsState(
            targetValue = if (checked) 17.dp else 0.dp,
            animationSpec = tween(150),
            label = "settingSwitchThumb",
        )
        Box(
            Modifier
                .size(width = 40.dp, height = 23.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(switchBg)
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .offset { IntOffset(thumbX.roundToPx(), 0) }
                    .size(17.dp)
                    .clip(RoundedCornerShape(50))
                    .background(androidx.compose.ui.graphics.Color.White),
            )
        }
    }
}

private fun readImportJson(context: android.content.Context, uri: Uri): String {
    val maxBytes = 16 * 1024 * 1024
    return context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) error("导入文件过大（最大 16 MB）")
            out.write(buf, 0, n)
        }
        out.toByteArray().toString(Charsets.UTF_8)
    } ?: error("无法读取文件")
}

@Composable
private fun ThemeChip(label: String, selected: Boolean, onClick: () -> Unit) {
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
