@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.kouseki224.petitdiary.ui.onboarding

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.AccountProfileEditorSheet
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.CatalogIcon
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.GameLauncher
import io.github.kouseki224.petitdiary.util.UsageAccess
import kotlinx.coroutines.launch

private const val QQ_GROUP_NUMBER = "1134472532"
private const val DEMO_ZERO_DURATION_MS = 1560

private data class CheckItem(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val on: Boolean,
    val step: Int,
)

private data class DemoCoachPage(
    val label: String,
    val title: String,
    val text: String,
    val next: String,
)

private val demoCoachPages = listOf(
    DemoCoachPage(
        label = "首页",
        title = "这是装满收获时的首页。",
        text = "今日 15 个、预计 ≈ 347 碎钱；最近收获和焕彩留影会自动汇总在这里。",
        next = "下一步：统计",
    ),
    DemoCoachPage(
        label = "统计",
        title = "统计会自动帮你算清楚。",
        text = "累计收获、时长、收益与品质分布随时切换范围，不需要自己记账。",
        next = "下一步：背包",
    ),
    DemoCoachPage(
        label = "背包",
        title = "物种和焕彩留影都收进背包。",
        text = "已收录 124 / 317 种；点「万象橱窗」的「+ 录入」，可以补录以往的焕彩截图。",
        next = "下一步：看录入入口",
    ),
    DemoCoachPage(
        label = "录入入口",
        title = "想补录以前的焕彩？",
        text = "以后在背包 → 万象橱窗点「+ 录入」，就能从相册选旧截图，自动识别并生成收藏卡。",
        next = "我准备好了",
    ),
)

private fun gameInstalled(context: Context): Boolean {
    val pkg = GameLauncher.gamePackage(context)
    return runCatching { context.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
}

@Composable
internal fun OnboardingFlow(
    replay: Boolean,
    onExit: (runHomeGuide: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = ServiceLocator.settings
    val accounts = ServiceLocator.accounts
    val tokens = LocalDiaryTokens.current

    var stage by rememberSaveable { mutableIntStateOf(0) } // 0 设置步骤，1 应用预览
    var setupStep by rememberSaveable { mutableIntStateOf(0) } // 0 欢迎，1 屏幕录制，2 辅助与焕彩，3 账号与数据
    var demoStep by rememberSaveable { mutableIntStateOf(0) }
    var zeroing by remember { mutableStateOf(false) }
    var showHandoff by rememberSaveable { mutableStateOf(false) }
    val zeroProgress = remember { Animatable(0f) }

    var refreshTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasOverlay = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val hasNotify = remember(refreshTick) {
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val usageGranted = remember(refreshTick) { UsageAccess.isGranted(context) }
    val autoPauseOn = remember(refreshTick) { settings.autoPause }
    val usageOn = usageGranted && autoPauseOn
    val floatOn = settings.floatEnabled && hasOverlay
    val gameReady = remember(refreshTick) { gameInstalled(context) }

    val activeAccount by accounts.activeAccountFlow.collectAsStateWithLifecycle()
    val knownAccounts by accounts.knownAccountsFlow.collectAsStateWithLifecycle()
    val profileVersion by accounts.profileVersionFlow.collectAsStateWithLifecycle()
    val profileCreated = remember(activeAccount, knownAccounts, profileVersion, refreshTick) {
        knownAccounts.isNotEmpty() ||
            accounts.editableNameOf(activeAccount).isNotBlank() ||
            accounts.accountDisplay(activeAccount).uid.isNotBlank()
    }
    val profileName = remember(activeAccount, knownAccounts, profileVersion, refreshTick) {
        accounts.accountDisplay(activeAccount).name
    }

    var autoUid by remember { mutableStateOf(settings.autoUidDetect) }
    var radiantShot by remember { mutableStateOf(settings.radiantScreenshotEnabled) }
    var radiantNotify by remember { mutableStateOf(settings.radiantNotifyEnabled) }
    val radiantNotifyOn = radiantNotify && hasNotify
    var pendingNotifyForRadiant by remember { mutableStateOf(false) }
    var showAccountEditor by remember { mutableStateOf(false) }
    var showUsageGuide by remember { mutableStateOf(false) }
    var usageGuideAppInfoFirst by remember { mutableStateOf(false) }

    val notifyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        refreshTick++
        if (granted) {
            if (pendingNotifyForRadiant) {
                radiantNotify = true
                settings.radiantNotifyEnabled = true
            }
            Toast.makeText(context, "通知权限已开启", Toast.LENGTH_SHORT).show()
        } else {
            if (pendingNotifyForRadiant) {
                radiantNotify = false
                settings.radiantNotifyEnabled = false
            }
            Toast.makeText(context, "未获得通知权限，可稍后再开启", Toast.LENGTH_SHORT).show()
        }
        pendingNotifyForRadiant = false
    }

    fun requestNotification(forRadiantNotify: Boolean) {
        if (hasNotify) {
            if (forRadiantNotify) {
                radiantNotify = true
                settings.radiantNotifyEnabled = true
            } else {
                refreshTick++
            }
            return
        }
        pendingNotifyForRadiant = forRadiantNotify
        if (Build.VERSION.SDK_INT >= 33) {
            notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun requestFloat() {
        if (hasOverlay) {
            settings.floatEnabled = true
            ServiceLocator.notifyFloatConfigChanged()
            refreshTick++
            return
        }
        settings.floatEnabled = true
        ServiceLocator.notifyFloatConfigChanged()
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
            )
        }.onFailure {
            settings.floatEnabled = false
            Toast.makeText(context, "无法打开悬浮窗权限设置", Toast.LENGTH_SHORT).show()
        }
        refreshTick++
    }

    fun requestUsage() {
        settings.autoPause = true
        usageGuideAppInfoFirst = UsageAccess.shouldGuideAppInfoFirst(context)
        showUsageGuide = true
        refreshTick++
    }

    fun toggleRadiantShot(want: Boolean) {
        radiantShot = want
        settings.radiantScreenshotEnabled = want
    }

    fun toggleRadiantNotify(want: Boolean) {
        if (!want) {
            radiantNotify = false
            settings.radiantNotifyEnabled = false
            return
        }
        requestNotification(forRadiantNotify = true)
    }

    fun toggleAutoUid(want: Boolean) {
        autoUid = want
        settings.autoUidDetect = want
        ServiceLocator.controller.onAutoUidSettingChanged()
        Toast.makeText(
            context,
            if (want) "已开启自动识别账号（略耗电）" else "已关闭自动识别，可手动创建档案",
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun startZeroing() {
        if (zeroing) return
        zeroing = true
        scope.launch {
            zeroProgress.snapTo(0f)
            zeroProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = DEMO_ZERO_DURATION_MS, easing = LinearEasing),
            )
            zeroing = false
            showHandoff = true
        }
    }

    val skipHomeLabel = if (replay) "退出引导" else "先逛逛首页"
    val skipStepLabel = if (replay) "退出" else "稍后"

    val checkItems = listOf(
        CheckItem(AppIcons.Scan, "屏幕录制", "开始时由系统请求", true, 1),
        CheckItem(AppIcons.Float, "实时悬浮窗", if (floatOn) "已开启" else "未开启", floatOn, 2),
        CheckItem(AppIcons.Bell, "通知权限", if (hasNotify) "已开启" else "未开启", hasNotify, 2),
        CheckItem(AppIcons.Pause, "切后台自动暂停", if (usageOn) "已开启" else "未开启", usageOn, 2),
        CheckItem(AppIcons.Star, "焕彩截图", if (radiantShot) "已开启" else "关闭", radiantShot, 2),
        CheckItem(AppIcons.Bell, "焕彩提示通知", if (radiantNotifyOn) "已开启" else "关闭", radiantNotifyOn, 2),
        CheckItem(
            AppIcons.Edit,
            "账号档案",
            when {
                profileCreated -> "手动 · $profileName"
                autoUid -> "自动识别（略耗电）"
                else -> "待创建"
            },
            profileCreated || autoUid,
            3,
        ),
        CheckItem(AppIcons.Game, "游戏检测", if (gameReady) "已检测到《星布谷地》" else "未检测到", gameReady, 1),
    )

    BackHandler(
        enabled = showHandoff || stage == 1 || setupStep > 0 || replay,
    ) {
        when {
            showHandoff -> onExit(true)
            stage == 0 && setupStep > 0 -> setupStep--
            stage == 0 && replay -> onExit(false)
            stage == 0 -> Unit
            zeroing -> Unit
            demoStep > 0 -> demoStep--
            else -> {
                stage = 0
                setupStep = 3
            }
        }
    }

    Box(Modifier.fillMaxSize().background(tokens.bg)) {
        when {
            showHandoff -> DemoAppPage(
                step = DEMO_HOME,
                progress = 1f,
                autoPauseOn = usageOn,
                standalone = true,
            )

            stage == 1 -> DemoShell(
                step = demoStep,
                zeroing = zeroing,
                zeroProgress = zeroProgress.value,
                autoPauseOn = usageOn,
                onSkip = { if (!zeroing) showHandoff = true },
                onPrev = { if (!zeroing && demoStep > 0) demoStep-- },
                onNext = { if (!zeroing && demoStep < 3) demoStep++ },
                onZero = { startZeroing() },
            )

            setupStep == 0 -> WelcomeStep(
                replay = replay,
                onStart = { setupStep = 1 },
                onSkip = { onExit(false) },
            )

            setupStep == 1 -> ScreenRecordStep(
                stepNumber = 2,
                replay = replay,
                skipStepLabel = skipStepLabel,
                gameReady = gameReady,
                onRecheckGame = {
                    refreshTick++
                    val ok = gameInstalled(context)
                    Toast.makeText(
                        context,
                        if (ok) "已检测到游戏" else "仍未检测到游戏，请先安装或启动一次游戏",
                        Toast.LENGTH_SHORT,
                    ).show()
                },
                onBack = { setupStep = 0 },
                onSkip = { onExit(false) },
                onNext = { setupStep = 2 },
            )

            setupStep == 2 -> AssistStep(
                stepNumber = 3,
                replay = replay,
                skipStepLabel = skipStepLabel,
                floatOn = floatOn,
                hasNotify = hasNotify,
                usageOn = usageOn,
                radiantShot = radiantShot,
                radiantNotifyOn = radiantNotifyOn,
                onRequestFloat = { requestFloat() },
                onRequestNotify = { requestNotification(forRadiantNotify = false) },
                onRequestUsage = { requestUsage() },
                onToggleRadiantShot = { want -> toggleRadiantShot(want) },
                onToggleRadiantNotify = { want -> toggleRadiantNotify(want) },
                onBack = { setupStep = 1 },
                onSkip = { onExit(false) },
                onNext = { setupStep = 3 },
            )

            else -> AccountStep(
                stepNumber = 4,
                replay = replay,
                skipStepLabel = skipStepLabel,
                profileCreated = profileCreated,
                profileName = profileName,
                autoUid = autoUid,
                gameReady = gameReady,
                checkItems = checkItems,
                onOpenAccountEditor = { showAccountEditor = true },
                onToggleAutoUid = { want -> toggleAutoUid(want) },
                onJumpStep = { target -> setupStep = target },
                onBack = { setupStep = 2 },
                onSkip = { onExit(false) },
                onNext = {
                    stage = 1
                    demoStep = 0
                },
            )
        }
    }

    if (showAccountEditor) {
        AccountProfileEditorSheet(
            targetHash = null,
            onDismiss = { showAccountEditor = false },
            onSaved = {
                showAccountEditor = false
                autoUid = settings.autoUidDetect
                refreshTick++
            },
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
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        UsageAccess.markAppInfoStepShown(context)
                        showUsageGuide = false
                        UsageAccess.openAppInfo(context)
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
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                    )
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = {
                            showUsageGuide = false
                            UsageAccess.openAppInfo(context)
                        }) { Text("应用信息") }
                        TextButton(onClick = {
                            showUsageGuide = false
                            UsageAccess.openSettings(context)
                        }) { Text("去开启") }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showUsageGuide = false }) { Text("取消") }
                },
            )
        }
    }

    if (showHandoff) {
        HandoffSheet(
            onDismiss = { onExit(true) },
        )
    }
}

@Composable
private fun OnboardingScaffold(
    stepNumber: Int?,
    skipLabel: String,
    onBack: (() -> Unit)?,
    onSkip: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    Column(
        Modifier
            .fillMaxSize()
            .background(tokens.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                Box(
                    Modifier
                        .size(34.dp)
                        .pressClickable(pressedScale = 0.92f, onClick = onBack)
                        .clip(CircleShape)
                        .background(tokens.surface)
                        .border(1.dp, tokens.line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Back, null, Modifier.size(16.dp), tint = tokens.ink)
                }
                Spacer(Modifier.width(8.dp))
            }
            BrandMini()
            Spacer(Modifier.weight(1f))
            if (stepNumber != null) {
                Text(
                    "步骤 $stepNumber / 4",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.muted,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                skipLabel,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.muted,
                modifier = Modifier
                    .pressClickable(pressedScale = 0.94f, onClick = onSkip)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
        if (stepNumber != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 2.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(4) { index ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(pillShape())
                            .background(if (index < stepNumber) tokens.primary else tokens.line),
                    )
                }
            }
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 10.dp),
            content = content,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 10.dp),
            content = footer,
        )
    }
}

@Composable
private fun BrandMini() {
    val tokens = LocalDiaryTokens.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Brush.linearGradient(listOf(tokens.heroStart, tokens.heroMid))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Sparkle, null, Modifier.size(16.dp), tint = Color.White)
        }
        Spacer(Modifier.width(7.dp))
        Text(
            "种星日记",
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = tokens.titleFont,
            color = tokens.ink,
        )
    }
}

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = LocalDiaryTokens.current
    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .pressClickable(pressedScale = 0.98f, onClick = onClick)
            .clip(buttonShape())
            .background(tokens.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.onPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PageHead(eyebrow: String, title: String, subtitle: String) {
    val tokens = LocalDiaryTokens.current
    Text(
        eyebrow,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.ExtraBold,
        color = tokens.primary,
        letterSpacing = 0.6.sp,
    )
    Spacer(Modifier.height(5.dp))
    Text(
        title,
        fontSize = 29.sp,
        lineHeight = 35.5.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFamily = tokens.titleFont,
        color = tokens.ink,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        subtitle,
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
        color = tokens.muted,
    )
}

@Composable
private fun SectionLabel(text: String, hint: String? = null) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 13.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
        if (!hint.isNullOrBlank()) {
            Spacer(Modifier.width(6.dp))
            Text(hint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.muted)
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun WelcomeStep(
    replay: Boolean,
    onStart: () -> Unit,
    onSkip: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    OnboardingScaffold(
        stepNumber = null,
        skipLabel = if (replay) "退出引导" else "先逛逛",
        onBack = null,
        onSkip = onSkip,
        content = {
            WelcomeDemoCard()
            Spacer(Modifier.height(10.dp))
            Text(
                "PETIT DIARY · 种星日记",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.primary,
                letterSpacing = 0.7.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "把每一次收获，\n写进种星日记。",
                fontSize = 30.sp,
                lineHeight = 35.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = tokens.titleFont,
                color = tokens.ink,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                "画面里的收获提示，会被自动识别并记入日记。",
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = tokens.muted,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "本地识别 · 只读屏幕 · 不上传",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.primary,
                letterSpacing = 0.2.sp,
            )
            Spacer(Modifier.height(10.dp))
            WelcomeRoadmapCard()
            Spacer(Modifier.height(10.dp))
            Text(
                "非官方同人工具，与《星布谷地》官方及发行方无隶属关系。",
                fontSize = 12.sp,
                lineHeight = 17.5.sp,
                color = tokens.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        footer = {
            PrimaryButton("开始设置 →", onStart)
        },
    )
}

@Composable
private fun WelcomeDemoCard() {
    val tokens = LocalDiaryTokens.current
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(4.dp, cardShape(), ambientColor = tokens.ink.copy(alpha = 0.08f), spotColor = tokens.ink.copy(alpha = 0.08f))
            .clip(cardShape())
            .background(tokens.surface)
            .border(1.dp, tokens.line.copy(alpha = 0.75f), cardShape())
            .padding(9.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(tokens.heroStart, tokens.heroMid, tokens.heroEnd))),
        ) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, top = 8.dp)
                    .clip(pillShape())
                    .background(Color.White.copy(alpha = 0.16f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Scan, null, Modifier.size(12.dp), tint = Color.White.copy(alpha = 0.9f))
                    Spacer(Modifier.width(4.dp))
                    Text("屏幕捕获示意", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.92f))
                }
            }
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(top = 9.dp)
                    .padding(horizontal = 14.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(17.dp))
                    .background(tokens.surface.copy(alpha = 0.94f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CatalogIcon("catalog/icons/44069.webp", 46.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("青带凤蝶", fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                        Text("焕彩个体 · 读到收获提示", fontSize = 12.5.sp, color = tokens.muted)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp)
                .padding(bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(tokens.primarySoft),
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
            }
            Spacer(Modifier.width(9.dp))
            Column {
                Text("自动写入今日收获", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                Text("图鉴、统计、留影一并整理", fontSize = 12.sp, color = tokens.muted)
            }
        }
    }
}

@Composable
private fun WelcomeRoadmapCard() {
    val tokens = LocalDiaryTokens.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(cardShape())
            .background(tokens.surface)
            .border(1.dp, tokens.line, cardShape())
            .padding(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Timer, null, Modifier.size(15.dp), tint = tokens.primary)
            Spacer(Modifier.width(6.dp))
            Text("接下来大约 1 分钟", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.weight(1f))
            Text("4 步完成", fontSize = 11.5.sp, color = tokens.muted)
        }
        Spacer(Modifier.height(5.dp))
        RoadmapRow(1, AppIcons.Scan, "屏幕录制", "唯一必需，开始记录时才请求", "必需", tokens.primary, tokens.onPrimary)
        HorizontalDivider(Modifier.padding(vertical = 1.dp), thickness = 0.7.dp, color = tokens.line.copy(alpha = 0.7f))
        RoadmapRow(2, AppIcons.Float, "辅助权限与焕彩体验", "悬浮窗、通知、自动暂停与焕彩截图", "可选", tokens.surface2, tokens.muted)
        HorizontalDivider(Modifier.padding(vertical = 1.dp), thickness = 0.7.dp, color = tokens.line.copy(alpha = 0.7f))
        RoadmapRow(3, AppIcons.Edit, "账号档案", "手动创建优先，自动识别默认关闭", "手动", tokens.surface2, tokens.muted)
        HorizontalDivider(Modifier.padding(vertical = 1.dp), thickness = 0.7.dp, color = tokens.line.copy(alpha = 0.7f))
        RoadmapRow(4, AppIcons.Chart, "演示与交接", "看真实页面，归零后交给你", "预览", tokens.surface2, tokens.muted)
    }
}

@Composable
private fun RoadmapRow(
    index: Int,
    icon: ImageVector,
    title: String,
    desc: String,
    tag: String,
    tagBg: Color,
    tagFg: Color,
) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(23.dp).clip(CircleShape).background(tokens.primary),
            contentAlignment = Alignment.Center,
        ) {
            Text(index.toString(), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
        }
        Spacer(Modifier.width(7.dp))
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(tokens.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(17.dp), tint = tokens.ink)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.height(1.dp))
            Text(desc, fontSize = 11.5.sp, lineHeight = 16.sp, color = tokens.muted)
        }
        Spacer(Modifier.width(6.dp))
        SmallTag(tag, tagBg, tagFg)
    }
}

@Composable
private fun ScreenRecordStep(
    stepNumber: Int,
    replay: Boolean,
    skipStepLabel: String,
    gameReady: Boolean,
    onRecheckGame: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onNext: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    OnboardingScaffold(
        stepNumber = stepNumber,
        skipLabel = skipStepLabel,
        onBack = onBack,
        onSkip = onSkip,
        content = {
            PageHead(
                eyebrow = "01 / 屏幕录制",
                title = "先确认屏幕录制。",
                subtitle = "唯一必需项，开始记录时由系统单次授权。",
            )
            Spacer(Modifier.height(10.dp))
            MustCard(
                icon = AppIcons.Scan,
                title = "屏幕录制",
                tag = "必需",
                desc = "识别屏幕左侧收获提示，画面只在本机处理。",
                trailing = "开始记录时请求",
            )
            SectionLabel("授权时怎么选？")
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AuthChoiceTile(
                    AppIcons.Display,
                    "共享整屏",
                    "都可以；通知栏会被系统隐私化",
                    Modifier.weight(1f).fillMaxHeight(),
                )
                AuthChoiceTile(
                    AppIcons.Game,
                    "单个应用",
                    "先启动游戏，再在列表中选它",
                    Modifier.weight(1f).fillMaxHeight(),
                )
            }
            Spacer(Modifier.height(10.dp))
            GameRow(gameReady, onRecheckGame)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GuardRow(AppIcons.Shield, "只读屏幕，不碰游戏", "不注入、不改内存与封包，也不自动点击")
                GuardRow(AppIcons.Sparkle, "按单次会话授权", "不能提前永久开启；每次点「开始记录」确认即可")
            }
        },
        footer = {
            PrimaryButton("继续 →", onNext)
        },
    )
}

@Composable
private fun AuthChoiceTile(
    icon: ImageVector,
    title: String,
    desc: String,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDiaryTokens.current
    Column(
        modifier
            .clip(tileShape())
            .background(tokens.surface)
            .border(1.dp, tokens.line, tileShape())
            .padding(horizontal = 11.dp, vertical = 10.dp),
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(tokens.primarySoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(17.dp), tint = tokens.primary)
        }
        Spacer(Modifier.height(8.dp))
        Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
        Spacer(Modifier.height(2.dp))
        Text(desc, fontSize = 11.5.sp, lineHeight = 16.5.sp, color = tokens.muted)
    }
}

@Composable
private fun GuardRow(icon: ImageVector, title: String, desc: String) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(tileShape())
            .background(tokens.surface)
            .border(1.dp, tokens.line, tileShape())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(tokens.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(16.dp), tint = tokens.ink)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.height(2.dp))
            Text(desc, fontSize = 11.5.sp, lineHeight = 17.sp, color = tokens.muted)
        }
    }
}

@Composable
private fun MustCard(
    icon: ImageVector,
    title: String,
    tag: String,
    desc: String,
    trailing: String,
) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(cardShape())
            .background(tokens.surface)
            .border(1.dp, tokens.primary.copy(alpha = 0.25f), cardShape())
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(tokens.primarySoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(19.dp), tint = tokens.primary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                Spacer(Modifier.width(6.dp))
                SmallTag(tag, tokens.primarySoft, tokens.primary)
            }
            Spacer(Modifier.height(3.dp))
            Text(desc, fontSize = 12.sp, lineHeight = 17.sp, color = tokens.muted)
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(pillShape())
                .background(tokens.surface2)
                .padding(horizontal = 9.dp, vertical = 5.dp),
        ) {
            Text(trailing, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.muted, maxLines = 1)
        }
    }
}

@Composable
private fun GameRow(installed: Boolean, onRecheck: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(cardShape())
            .background(tokens.surface)
            .border(1.dp, if (installed) tokens.line else tokens.butter.copy(alpha = 0.52f), cardShape())
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(tokens.primarySoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Game, null, Modifier.size(18.dp), tint = tokens.primary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("游戏检测", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.height(2.dp))
            Text(
                if (installed) "开始记录时可直接切换过去" else "请先安装或启动一次游戏",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = if (installed) tokens.muted else tokens.gold,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (installed) {
            Box(
                Modifier
                    .clip(pillShape())
                    .background(tokens.primarySoft)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
                Text("已检测到", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.primary)
            }
        } else {
            Box(
                Modifier
                    .pressClickable(pressedScale = 0.94f, onClick = onRecheck)
                    .clip(pillShape())
                    .background(tokens.butterSoft)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
                Text("重新检测", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.gold)
            }
        }
    }
}

@Composable
private fun SmallTag(text: String, background: Color, color: Color) {
    Box(
        Modifier
            .clip(pillShape())
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
    }
}

@Composable
private fun HintLine(icon: ImageVector, text: String) {
    val tokens = LocalDiaryTokens.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.padding(top = 1.dp).size(15.dp), tint = tokens.primary)
        Spacer(Modifier.width(7.dp))
        Text(text, fontSize = 12.sp, lineHeight = 17.sp, color = tokens.muted, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun OnboardingGroupCard(content: @Composable ColumnScope.() -> Unit) {
    val tokens = LocalDiaryTokens.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(cardShape())
            .background(tokens.surface)
            .border(1.dp, tokens.line, cardShape()),
        content = content,
    )
}

@Composable
private fun AssistStep(
    stepNumber: Int,
    replay: Boolean,
    skipStepLabel: String,
    floatOn: Boolean,
    hasNotify: Boolean,
    usageOn: Boolean,
    radiantShot: Boolean,
    radiantNotifyOn: Boolean,
    onRequestFloat: () -> Unit,
    onRequestNotify: () -> Unit,
    onRequestUsage: () -> Unit,
    onToggleRadiantShot: (Boolean) -> Unit,
    onToggleRadiantNotify: (Boolean) -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onNext: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    OnboardingScaffold(
        stepNumber = stepNumber,
        skipLabel = skipStepLabel,
        onBack = onBack,
        onSkip = onSkip,
        content = {
            PageHead(
                eyebrow = "02 / 辅助与焕彩",
                title = "按你的习惯，\n选开需要的功能。",
                subtitle = "都非必需，可随时在设置调整。",
            )
            SectionLabel("辅助权限", "可稍后开启")
            OnboardingGroupCard {
                PermissionRow(
                    icon = AppIcons.Float,
                    title = "实时悬浮窗",
                    desc = "今日数量、碎钱与时长，支持快捷启停",
                    done = floatOn,
                    onGrant = onRequestFloat,
                )
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), thickness = 0.7.dp, color = tokens.line.copy(alpha = 0.72f))
                PermissionRow(
                    icon = AppIcons.Bell,
                    title = "通知权限",
                    desc = "记录状态、快捷控制与焕彩提醒（Android 13+）",
                    done = hasNotify,
                    onGrant = onRequestNotify,
                )
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), thickness = 0.7.dp, color = tokens.line.copy(alpha = 0.72f))
                PermissionRow(
                    icon = AppIcons.Pause,
                    title = "切后台自动暂停",
                    desc = "离开游戏自动暂停，回来自动恢复",
                    done = usageOn,
                    onGrant = onRequestUsage,
                )
            }
            SectionLabel("焕彩体验", "推荐开启")
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OptCard(
                    icon = AppIcons.Camera,
                    title = "焕彩截图",
                    desc = "焕彩出现时自动截图到相册「种星日记」",
                    on = radiantShot,
                    tag = "推荐",
                    onToggle = { onToggleRadiantShot(!radiantShot) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                OptCard(
                    icon = AppIcons.Bell,
                    title = "焕彩提示通知",
                    desc = "发现时提醒，并告知截图保存结果（需通知权限）",
                    on = radiantNotifyOn,
                    tag = null,
                    onToggle = { onToggleRadiantNotify(!radiantNotifyOn) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                HintLine(
                    AppIcons.Shield,
                    if (radiantShot) "原始截图只保存在本机相册「种星日记」；分享与收藏卡会遮挡 UID。"
                    else "建议开启：以后可用历史焕彩截图补录。",
                )
                HintLine(AppIcons.Sparkle, "咬钩音频辅助为实验性功能，默认关闭，可在设置中按需开启。")
            }
        },
        footer = {
            PrimaryButton("继续 →", onNext)
        },
    )
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    desc: String,
    done: Boolean,
    onGrant: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (done) tokens.primarySoft else tokens.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(18.dp), tint = if (done) tokens.primary else tokens.ink)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                Spacer(Modifier.width(5.dp))
                SmallTag("推荐", tokens.primarySoft, tokens.primary)
            }
            Spacer(Modifier.height(2.dp))
            Text(desc, fontSize = 12.sp, lineHeight = 16.5.sp, color = tokens.muted)
        }
        Spacer(Modifier.width(8.dp))
        if (done) {
            Box(
                Modifier
                    .clip(pillShape())
                    .background(tokens.primarySoft)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text("✓ 已完成", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.primary, maxLines = 1)
            }
        } else {
            Box(
                Modifier
                    .pressClickable(pressedScale = 0.94f, onClick = onGrant)
                    .clip(pillShape())
                    .background(tokens.primary)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text("去开启", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun OptCard(
    icon: ImageVector,
    title: String,
    desc: String,
    on: Boolean,
    tag: String?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDiaryTokens.current
    Column(
        modifier
            .pressClickable(pressedScale = 0.985f, onClick = onToggle)
            .clip(cardShape())
            .background(if (on) tokens.primarySoft.copy(alpha = 0.34f) else tokens.surface)
            .border(1.dp, if (on) tokens.primary.copy(alpha = 0.36f) else tokens.line, cardShape())
            .padding(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (on) tokens.primarySoft else tokens.surface2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(17.dp), tint = if (on) tokens.primary else tokens.ink)
            }
            Spacer(Modifier.weight(1f))
            SwitchVisual(on)
        }
        Spacer(Modifier.height(9.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, maxLines = 1)
            if (tag != null) {
                Spacer(Modifier.width(4.dp))
                SmallTag(tag, tokens.primarySoft, tokens.primary)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(desc, fontSize = 11.5.sp, lineHeight = 16.5.sp, color = tokens.muted)
    }
}

@Composable
private fun SwitchVisual(on: Boolean) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .width(44.dp)
            .height(26.dp)
            .clip(pillShape())
            .background(if (on) tokens.primary else tokens.lineStrong.copy(alpha = 0.36f))
            .padding(2.5.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(21.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
private fun AccountStep(
    stepNumber: Int,
    replay: Boolean,
    skipStepLabel: String,
    profileCreated: Boolean,
    profileName: String,
    autoUid: Boolean,
    gameReady: Boolean,
    checkItems: List<CheckItem>,
    onOpenAccountEditor: () -> Unit,
    onToggleAutoUid: (Boolean) -> Unit,
    onJumpStep: (Int) -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onNext: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val manualSelected = profileCreated || !autoUid
    OnboardingScaffold(
        stepNumber = stepNumber,
        skipLabel = skipStepLabel,
        onBack = onBack,
        onSkip = onSkip,
        content = {
            PageHead(
                eyebrow = "03 / 账号与数据",
                title = "先选好，账号怎么记。",
                subtitle = "推荐手动创建档案，之后可随时在设置切换。",
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressClickable(pressedScale = 0.985f, onClick = onOpenAccountEditor)
                        .clip(cardShape())
                        .background(if (manualSelected) tokens.primarySoft.copy(alpha = 0.36f) else tokens.surface)
                        .border(1.dp, if (manualSelected) tokens.primary.copy(alpha = 0.42f) else tokens.line, cardShape())
                        .padding(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(tokens.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Edit, null, Modifier.size(17.dp), tint = tokens.onPrimary)
                        }
                        Spacer(Modifier.weight(1f))
                        SmallTag("推荐", tokens.primarySoft, tokens.primary)
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(
                        if (profileCreated) "已创建档案" else "手动创建档案",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.ink,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        if (profileCreated) "$profileName · 可继续编辑" else "填写昵称与 9 位 UID，本机保存",
                        fontSize = 11.5.sp,
                        lineHeight = 16.5.sp,
                        color = tokens.muted,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (profileCreated) "编辑 ›" else "去创建 ›",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.primary,
                    )
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressClickable(pressedScale = 0.985f, onClick = { onToggleAutoUid(!autoUid) })
                        .clip(cardShape())
                        .background(if (autoUid) tokens.primarySoft.copy(alpha = 0.36f) else tokens.surface)
                        .border(1.dp, if (autoUid) tokens.primary.copy(alpha = 0.42f) else tokens.line, cardShape())
                        .padding(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (autoUid) tokens.primarySoft else tokens.surface2),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Scan, null, Modifier.size(17.dp), tint = if (autoUid) tokens.primary else tokens.ink)
                        }
                        Spacer(Modifier.weight(1f))
                        SwitchVisual(autoUid)
                    }
                    Spacer(Modifier.height(9.dp))
                    Text("自动识别账号", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "记录时识别右下角 UID 并切换，略耗电",
                        fontSize = 11.5.sp,
                        lineHeight = 16.5.sp,
                        color = tokens.muted,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(AppIcons.Shield, "UID 仅保存在本机", Modifier.weight(1f))
                StatusChip(AppIcons.Game, if (gameReady) "游戏已检测到" else "未检测到游戏", Modifier.weight(1f))
            }
            SectionLabel("已开启项", "进入前检查")
            CheckCard(
                items = checkItems,
                onItemClick = { item -> onJumpStep(item.step) },
            )
            Spacer(Modifier.height(9.dp))
            HintLine(AppIcons.Sparkle, "手动档案不依赖自动识别；不同 UID 数据互不混合，也可以稍后在「设置 → 账号档案」创建或切换。")
        },
        footer = {
            PrimaryButton("下一步：进入应用预览 →", onNext)
        },
    )
}

@Composable
private fun StatusChip(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val tokens = LocalDiaryTokens.current
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surface)
            .border(1.dp, tokens.line, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(15.dp), tint = tokens.primary)
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted, maxLines = 1)
    }
}

@Composable
private fun CheckCard(
    items: List<CheckItem>,
    onItemClick: (CheckItem) -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val onCount = items.count { it.on }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(cardShape())
            .background(tokens.surface)
            .border(1.dp, tokens.line, cardShape())
            .padding(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("已开启项检查", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(pillShape())
                    .background(tokens.primarySoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("已开启 $onCount / ${items.size}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text("点任意项可回到对应步骤", fontSize = 11.5.sp, color = tokens.muted)
        Spacer(Modifier.height(8.dp))
        items.chunked(2).forEachIndexed { rowIndex, rowItems ->
            if (rowIndex > 0) Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { item ->
                    Row(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pressClickable(pressedScale = 0.975f, onClick = { onItemClick(item) })
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (item.on) tokens.primarySoft.copy(alpha = 0.42f) else tokens.surface2.copy(alpha = 0.38f))
                            .border(
                                1.dp,
                                if (item.on) tokens.primary.copy(alpha = 0.26f) else tokens.line.copy(alpha = 0.8f),
                                RoundedCornerShape(13.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (item.on) tokens.primary else tokens.surface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (item.on) "✓" else "–",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (item.on) tokens.onPrimary else tokens.muted,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.ink,
                                maxLines = 1,
                            )
                            Text(
                                item.value,
                                fontSize = 10.5.sp,
                                color = tokens.muted,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DemoShell(
    step: Int,
    zeroing: Boolean,
    zeroProgress: Float,
    autoPauseOn: Boolean,
    onSkip: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onZero: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val zeroPage = when {
        zeroProgress < 0.36f -> DEMO_BACKPACK
        zeroProgress < 0.70f -> DEMO_STATS
        else -> DEMO_HOME
    }
    val visibleStep = if (zeroing) zeroPage else step
    val page = demoCoachPages[visibleStep]

    Box(Modifier.fillMaxSize()) {
        DemoAppPage(
            step = visibleStep,
            progress = if (zeroing) zeroProgress else 0f,
            autoPauseOn = autoPauseOn,
        )
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(top = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .clip(pillShape())
                    .background(tokens.deep)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Sparkle, null, Modifier.size(11.dp), tint = Color.White.copy(alpha = 0.88f))
                Spacer(Modifier.width(5.dp))
                Text(
                    if (zeroing) "演示数据归零中 · ${page.label}" else "演示数据 · ${visibleStep + 1} / 4 ${page.label}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            if (!zeroing) {
                Box(
                    Modifier
                        .pressClickable(pressedScale = 0.94f, onClick = onSkip)
                        .clip(pillShape())
                        .background(tokens.surface)
                        .border(1.dp, tokens.line, pillShape())
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Text("跳过演示", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = tokens.ink)
                }
            }
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp),
        ) {
            if (zeroing) {
                ZeroStrip(zeroProgress)
            } else {
                CoachCard(
                    page = page,
                    step = step,
                    onPrev = onPrev,
                    onNext = onNext,
                    onZero = onZero,
                )
            }
            Spacer(Modifier.height(74.dp))
        }
    }
}

@Composable
private fun ZeroStrip(progress: Float) {
    val tokens = LocalDiaryTokens.current
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(6.dp, cardShape(), ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.12f))
            .clip(cardShape())
            .background(tokens.surface)
            .border(1.dp, tokens.line.copy(alpha = 0.75f), cardShape())
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(18.dp).clip(CircleShape).background(tokens.primarySoft),
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
            }
            Spacer(Modifier.width(7.dp))
            Text(
                "演示数据归零中 · 背包 → 统计 → 首页",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.ink,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(pillShape())
                .background(tokens.line),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0.001f, 1f))
                    .height(6.dp)
                    .clip(pillShape())
                    .background(Brush.horizontalGradient(listOf(tokens.primary, tokens.heroMid))),
            )
        }
    }
}

@Composable
private fun CoachCard(
    page: DemoCoachPage,
    step: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onZero: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(6.dp, cardShape(), ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.12f))
            .clip(cardShape())
            .background(tokens.surface)
            .border(1.dp, tokens.line.copy(alpha = 0.75f), cardShape())
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Scan, null, Modifier.size(11.dp), tint = tokens.primary)
                Spacer(Modifier.width(4.dp))
                Text(
                    "代码渲染界面 · ${page.label}",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primary,
                    maxLines = 1,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(4) { index ->
                    Box(
                        Modifier
                            .size(width = if (index == step) 12.dp else 5.dp, height = 5.dp)
                            .clip(pillShape())
                            .background(if (index == step) tokens.primary else tokens.line),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(page.title, fontSize = 17.5.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.titleFont, color = tokens.ink)
        Spacer(Modifier.height(3.dp))
        Text(page.text, fontSize = 12.5.sp, lineHeight = 18.4.sp, color = tokens.muted)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .pressClickable(pressedScale = 0.98f, onClick = if (step == 3) onZero else onNext)
                    .clip(buttonShape())
                    .background(tokens.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${page.next} →",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.onPrimary,
                    maxLines = 1,
                )
            }
            if (step > 0) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .height(40.dp)
                        .pressClickable(pressedScale = 0.94f, onClick = onPrev)
                        .clip(buttonShape())
                        .border(1.dp, tokens.line, buttonShape())
                        .padding(horizontal = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("返回", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                }
            }
        }
    }
}

@Composable
private fun HandoffSheet(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val tokens = LocalDiaryTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tokens.lineStrong),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.primarySoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("0", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.numberFont, color = tokens.primary)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "✓ 演示数据已全部归零",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.primary,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "这本日记，现在交给你。",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = tokens.titleFont,
                        color = tokens.ink,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "刚才都是演示数据；接下来每一颗星都会写进你的种星日记。",
                        fontSize = 12.5.sp,
                        lineHeight = 18.4.sp,
                        color = tokens.muted,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(28.dp)
                        .pressClickable(pressedScale = 0.92f, onClick = onDismiss)
                        .clip(CircleShape)
                        .background(tokens.surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Close, null, Modifier.size(13.dp), tint = tokens.muted)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(cardShape())
                    .background(tokens.surface2.copy(alpha = 0.55f))
                    .border(1.dp, tokens.line, cardShape())
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HandoffMetric("0", "今日收获", Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(28.dp).background(tokens.line))
                HandoffMetric("0", "已收录", Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(28.dp).background(tokens.line))
                HandoffMetric("0", "焕彩记录", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(cardShape())
                    .background(tokens.surface)
                    .border(1.dp, tokens.line, cardShape())
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(tokens.heroStart, tokens.heroMid))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(17.dp), tint = Color.White)
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("种星日记交流群", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                        Spacer(Modifier.width(5.dp))
                        SmallTag("QQ 群", tokens.primarySoft, tokens.primary)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text("$QQ_GROUP_NUMBER · 反馈、更新与晒收获", fontSize = 10.5.sp, color = tokens.muted)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .pressClickable(pressedScale = 0.94f) {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("QQ 群号", QQ_GROUP_NUMBER))
                            Toast.makeText(context, "已复制 QQ 群号：$QQ_GROUP_NUMBER", Toast.LENGTH_SHORT).show()
                        }
                        .clip(pillShape())
                        .background(tokens.primarySoft)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text("复制群号", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary, maxLines = 1)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "加群自愿，不影响使用。下一步先选一个喜欢的外观风格。",
                fontSize = 11.5.sp,
                lineHeight = 17.2.sp,
                color = tokens.muted,
            )
            Spacer(Modifier.height(10.dp))
            PrimaryButton("去首页选外观 →", onDismiss)
        }
    }
}

@Composable
private fun HandoffMetric(value: String, label: String, modifier: Modifier = Modifier) {
    val tokens = LocalDiaryTokens.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.numberFont, color = tokens.ink)
        Text(label, fontSize = 11.5.sp, color = tokens.muted)
    }
}
