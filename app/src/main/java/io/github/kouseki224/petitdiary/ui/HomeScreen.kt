package io.github.kouseki224.petitdiary.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import io.github.kouseki224.petitdiary.ui.components.pressClickable

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import io.github.kouseki224.petitdiary.AppNav
import io.github.kouseki224.petitdiary.LocalTabVisible
import io.github.kouseki224.petitdiary.Screen
import io.github.kouseki224.petitdiary.capture.CaptureService
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.HarvestEventEntity
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.QualityOrder
import io.github.kouseki224.petitdiary.data.SettingsRepository
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.data.UiStateCache
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.AppTabBar
import io.github.kouseki224.petitdiary.ui.components.CatalogIcon
import io.github.kouseki224.petitdiary.ui.components.RadiantShimmerHost
import io.github.kouseki224.petitdiary.ui.components.RadiantShimmerOverlay
import io.github.kouseki224.petitdiary.ui.components.ThemeAssetImage
import io.github.kouseki224.petitdiary.ui.components.ThemeMotif
import io.github.kouseki224.petitdiary.ui.components.ThemePickerPanel
import io.github.kouseki224.petitdiary.ui.components.insetDashedBorder
import io.github.kouseki224.petitdiary.ui.components.rememberAmbientPhase
import io.github.kouseki224.petitdiary.ui.components.rememberVisibleFlow
import io.github.kouseki224.petitdiary.ui.components.qualityColor
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.LocalThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.LocalUiStyle
import io.github.kouseki224.petitdiary.ui.theme.ThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.ThemeMode
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.ui.theme.accentDeep
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.heroShape
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.statusBorder
import io.github.kouseki224.petitdiary.ui.theme.statusGradient
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.GameLauncher
import io.github.kouseki224.petitdiary.util.TimeUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val CAT_ICON = mapOf(
    Category.FISH to "catalog/icons/41082.webp",
    Category.INSECT to "catalog/icons/44124.webp",
    Category.SHORE to "catalog/icons/43069.webp",
)
private val PLANET_SLOT_CATEGORIES = listOf(Category.FISH, Category.INSECT, Category.SHORE)
private const val FEATURED_DEFAULT_NAME = "彩虹仙女龙鱼"
private val PLANET_SLOT_DEFAULT_NAMES = mapOf(
    Category.FISH to "巨骨舌鱼",
    Category.INSECT to "猫头鹰环蝶",
    Category.SHORE to "彩虹螳螂虾",
)

private fun planetSlotLabel(category: String): String = when (category) {
    Category.FISH -> "鱼"
    Category.INSECT -> "虫"
    Category.SHORE -> "岸"
    else -> Category.label(category)
}

private fun resolveHeroSpecies(
    list: List<Species>,
    id: String?,
    defaultId: String?,
    defaultName: String?,
): Species? =
    list.firstOrNull { it.id == id }
        ?: list.firstOrNull { it.id == defaultId }
        ?: defaultName?.let { name -> list.firstOrNull { it.name == name } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    nav: AppNav,
    onThemeChange: (ThemeMode) -> Unit,
    onStyleChange: (UiStyle) -> Unit,
    onAccentChange: (ThemeAccent) -> Unit,
    startCapture: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val harvest = ServiceLocator.harvest
    val controller = ServiceLocator.controller
    val catalog = ServiceLocator.catalog
    val accounts = ServiceLocator.accounts
    val uiStyle = LocalUiStyle.current
    val themeAccent = LocalThemeAccent.current
    val tokens = LocalDiaryTokens.current

    val tabVisible = LocalTabVisible.current
    val captureActive by rememberVisibleFlow(ServiceLocator.captureActive, tabVisible, ServiceLocator.captureActive.value)
    val engineStats by rememberVisibleFlow(controller.stats, tabVisible, controller.stats.value)
    val isPaused by rememberVisibleFlow(controller.isPausedFlow, tabVisible, controller.isPausedFlow.value)
    val pendingCount by rememberVisibleFlow(UiStateCache.pendingCount, tabVisible, 0)
    val todayCount by rememberVisibleFlow(UiStateCache.todayCount, tabVisible, 0)
    val byCategory by rememberVisibleFlow(UiStateCache.todayByCategory, tabVisible, emptyList())
    val recent by rememberVisibleFlow(UiStateCache.recentToday, tabVisible, emptyList())
    val lastSession by rememberVisibleFlow(UiStateCache.lastSession, tabVisible, emptyList())
    val recordStats by rememberVisibleFlow(UiStateCache.recordStats, tabVisible, emptyMap())
    val overlay by rememberVisibleFlow(UiStateCache.overlay, tabVisible, null)
    val activeAccount by rememberVisibleFlow(accounts.activeAccountFlow, tabVisible, accounts.activeAccountFlow.value)
    val knownAccounts by rememberVisibleFlow(accounts.knownAccountsFlow, tabVisible, accounts.knownAccountsFlow.value)
    val profileVersion by rememberVisibleFlow(accounts.profileVersionFlow, tabVisible, accounts.profileVersionFlow.value)
    val speciesList = io.github.kouseki224.petitdiary.ui.components.rememberSpeciesList()

    var showRecord by remember { mutableStateOf(false) }
    var showAppearance by rememberSaveable { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var accountVersion by remember { mutableStateOf(0) }
    var showProfileEditor by remember { mutableStateOf(false) }
    var profileEditorTarget by remember { mutableStateOf<String?>(null) }
    var autoPausePref by remember { mutableStateOf(ServiceLocator.settings.autoPause) }
    val todayProfit = overlay?.profit ?: 0.0
    val settings = ServiceLocator.settings
    val floatVisible by rememberVisibleFlow(ServiceLocator.floatVisible, tabVisible, ServiceLocator.floatVisible.value)
    val floatTick by rememberVisibleFlow(ServiceLocator.floatConfigTickFlow, tabVisible, ServiceLocator.floatConfigTickFlow.value)
    var floatEnabled by remember { mutableStateOf(settings.floatEnabled) }
    LaunchedEffect(floatVisible, floatTick) {
        floatEnabled = settings.floatEnabled
    }
    val guideReplayTick by rememberVisibleFlow(ServiceLocator.homeGuideReplayTickFlow, tabVisible, ServiceLocator.homeGuideReplayTickFlow.value)
    var handledReplayTick by remember { mutableIntStateOf(guideReplayTick) }
    var guideStep by rememberSaveable { mutableStateOf<Int?>(null) }
    var guideAppearancePending by rememberSaveable { mutableStateOf(false) }
    var themeBounds by remember { mutableStateOf<Rect?>(null) }
    var startBounds by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(Unit) {
        if (!settings.homeGuideDone && guideStep == null) guideStep = 0
    }
    LaunchedEffect(guideReplayTick) {
        if (guideReplayTick != handledReplayTick) {
            handledReplayTick = guideReplayTick
            settings.homeGuideDone = false
            guideAppearancePending = false
            guideStep = 0
        }
    }
    LaunchedEffect(captureActive) {
        if (captureActive && guideStep != null) {
            settings.homeGuideDone = true
            guideStep = null
            guideAppearancePending = false
        }
    }
    val toggleFloat: (Boolean) -> Unit = { on ->
        floatEnabled = on
        settings.floatEnabled = on
        ServiceLocator.notifyFloatConfigChanged()
        io.github.kouseki224.petitdiary.capture.FloatWindowService.sync(context, on)
    }
    var pickerTarget by remember { mutableStateOf<String?>(null) }
    var featuredSpeciesId by remember { mutableStateOf(settings.featuredSpeciesId) }
    var planetSlotIds by remember {
        mutableStateOf(PLANET_SLOT_CATEGORIES.associateWith { settings.planetSlotSpeciesId(it) })
    }
    val featuredSpecies = remember(featuredSpeciesId, speciesList) {
        resolveHeroSpecies(
            speciesList,
            featuredSpeciesId,
            SettingsRepository.DEFAULT_FEATURED_SPECIES_ID,
            FEATURED_DEFAULT_NAME,
        )
    }
    val featuredPath = featuredSpecies?.iconPath ?: CAT_ICON[Category.FISH]!!
    val planetSatellitePaths = remember(planetSlotIds, speciesList) {
        PLANET_SLOT_CATEGORIES.associateWith { cat ->
            val sp = resolveHeroSpecies(
                speciesList,
                planetSlotIds[cat],
                SettingsRepository.defaultPlanetSlotSpeciesId(cat),
                PLANET_SLOT_DEFAULT_NAMES[cat],
            )
            sp?.iconPath ?: CAT_ICON[cat]!!
        }
    }

    if (showRecord) {
        RecordSheet(
            existing = null,
            onDismiss = { showRecord = false },
            onSave = { species, name, category, quality, quantity, isRadiant, extra ->
                showRecord = false
                scope.launch {
                    saveManualRecordWithExtra(
                        context = context,
                        harvest = harvest,
                        species = species,
                        name = name,
                        category = category,
                        quality = quality,
                        quantity = quantity,
                        isRadiant = isRadiant,
                        extra = extra,
                    )
                }
            },
        )
    }

    if (showAppearance) {
        ModalBottomSheet(
            onDismissRequest = {
                showAppearance = false
                if (guideAppearancePending) {
                    guideAppearancePending = false
                    guideStep = 1
                }
            },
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
            ThemePickerPanel(
                onModeChange = onThemeChange,
                onStyleChange = onStyleChange,
                onAccentChange = onAccentChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 4.dp, bottom = 22.dp),
            )
        }
    }

    if (showAccountSheet) {
        val accountItems = remember(activeAccount, knownAccounts, accountVersion, profileVersion) {
            accounts.accountDisplays().take(8)
        }
        ModalBottomSheet(
            onDismissRequest = { showAccountSheet = false },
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
            AccountSwitcherSheet(
                accounts = accountItems,
                activeAccount = activeAccount,
                onSwitch = { hash ->
                    if (hash != activeAccount) {
                        accounts.setActive(hash)
                        accountVersion++
                        showAccountSheet = false
                        Toast.makeText(context, "已切换账号档案", Toast.LENGTH_SHORT).show()
                    }
                },
                onManage = {
                    showAccountSheet = false
                    nav.toTab(Screen.Settings)
                },
                onEdit = { hash ->
                    showAccountSheet = false
                    profileEditorTarget = hash
                    showProfileEditor = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 4.dp, bottom = 22.dp),
            )
        }
    }

    if (showProfileEditor) {
        AccountProfileEditorSheet(
            targetHash = profileEditorTarget,
            onDismiss = { showProfileEditor = false },
            onSaved = {
                showProfileEditor = false
                accountVersion++
            },
        )
    }

    pickerTarget?.let { target ->
        val featuredMode = target == "featured"
        val defaultId = if (featuredMode) {
            SettingsRepository.DEFAULT_FEATURED_SPECIES_ID
        } else {
            SettingsRepository.defaultPlanetSlotSpeciesId(target)
        }
        val defaultName = if (featuredMode) FEATURED_DEFAULT_NAME else PLANET_SLOT_DEFAULT_NAMES[target] ?: ""
        val currentId = if (featuredMode) featuredSpeciesId else planetSlotIds[target]
        val slotTitle = if (featuredMode) "更换首页主图" else "更换「${planetSlotLabel(target)}」位图标"
        val slotSubtitle = if (featuredMode) {
            "从全部图鉴中选择物种 · 默认 $defaultName"
        } else {
            "${Category.label(target)}图鉴 · 默认 $defaultName"
        }
        HeroSpeciesPickerSheet(
            title = slotTitle,
            subtitle = slotSubtitle,
            all = speciesList,
            categoryFilter = if (featuredMode) null else target,
            selectedId = currentId,
            defaultId = defaultId,
            onSelect = { sp ->
                if (featuredMode) {
                    featuredSpeciesId = sp.id
                    settings.featuredSpeciesId = sp.id
                } else {
                    planetSlotIds = planetSlotIds + (target to sp.id)
                    settings.setPlanetSlotSpeciesId(target, sp.id)
                }
                pickerTarget = null
            },
            onReset = {
                if (featuredMode) {
                    featuredSpeciesId = defaultId
                    settings.featuredSpeciesId = defaultId
                } else {
                    planetSlotIds = planetSlotIds + (target to defaultId)
                    settings.setPlanetSlotSpeciesId(target, defaultId)
                }
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null },
        )
    }

    val collected = recordStats.count { it.value > 0 }
    val totalSpecies = speciesList.size
    val activeDisplay = remember(activeAccount, profileVersion) { accounts.accountDisplay(activeAccount) }
    val activeAlias = activeDisplay.aliasOrNick
    val accountInitial = activeDisplay.initial
    val accountShort = activeDisplay.name
    val ambientResumed = rememberIsResumed()
    val ambientPhase = rememberAmbientPhase(ambientResumed)
    val greeting = remember(activeAccount, activeAlias) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val lead = when (hour) {
            in 5..10 -> "早上好"
            in 11..13 -> "中午好"
            in 14..17 -> "下午好"
            in 18..22 -> "晚上好"
            else -> "夜深了"
        }
        "$lead，${activeAlias.ifBlank { "种星人" }}"
    }
    val dateLine = remember { SimpleDateFormat("M月d日 E", Locale.CHINA).format(Date()) }
    val unit = when {
        (byCategory.firstOrNull { it.k == Category.INSECT }?.n ?: 0) > 0 && byCategory.firstOrNull { it.k == Category.FISH }?.n == 0 -> "只"
        (byCategory.firstOrNull { it.k == Category.FISH }?.n ?: 0) > 0 && byCategory.firstOrNull { it.k == Category.INSECT }?.n == 0 -> "条"
        todayCount > 0 -> "只"
        else -> "个"
    }
    val elapsedBase = lastSession.firstOrNull()?.startedAt

    val showGuide = guideStep != null && !showAppearance && !captureActive
    BackHandler(enabled = showGuide) {
        settings.homeGuideDone = true
        guideStep = null
        guideAppearancePending = false
    }
    RadiantShimmerHost {
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { AppTabBar(Screen.Home) { nav.toTab(it) } },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            HomeHeader(
                style = uiStyle,
                accent = themeAccent,
                dateLine = dateLine,
                greeting = greeting,
                pendingCount = pendingCount,
                accountShort = accountShort,
                accountInitial = accountInitial,
                onAvatar = { showAppearance = true },
                onAccount = { showAccountSheet = true },
                onBell = { nav.go(Screen.Pending) },
                onThemeBounds = { themeBounds = it },
            )
            Spacer(Modifier.height(12.dp))

            if (uiStyle == UiStyle.BENTO) {
                BentoHero(
                    active = captureActive,
                    elapsedBase = elapsedBase,
                    recorded = engineStats.eventsEmitted,
                    pending = pendingCount,
                    paused = isPaused,
                    autoPause = autoPausePref,
                    todayCount = todayCount,
                    unit = unit,
                    profit = todayProfit,
                    byCategory = byCategory,
                    featuredPath = featuredPath,
                    onPickFeatured = { pickerTarget = "featured" },
                    phase = ambientPhase,
                    onStart = startCapture,
                    onStartBounds = { startBounds = it },
                    onStop = { CaptureService.stop(context) },
                    onTogglePause = {
                        val next = !ServiceLocator.controller.paused
                        ServiceLocator.settings.paused = next
                        ServiceLocator.controller.setPaused(next)
                    },
                    onToggleAutoPause = {
                        val next = !autoPausePref
                        autoPausePref = next
                        ServiceLocator.settings.autoPause = next
                        if (!next) ServiceLocator.controller.setAutoPaused(false)
                    },
                )
                Spacer(Modifier.height(10.dp))
            } else {
                PlanetHero(
                    active = captureActive,
                    elapsedBase = elapsedBase,
                    pending = pendingCount,
                    paused = isPaused,
                    todayCount = todayCount,
                    profit = todayProfit,
                    accent = themeAccent,
                    satellitePaths = planetSatellitePaths,
                    byCategory = byCategory,
                    onPickSatellite = { category -> pickerTarget = category },
                    onAccent = onAccentChange,
                    phase = ambientPhase,
                )
                Spacer(Modifier.height(10.dp))
                PlanetControls(
                    active = captureActive,
                    paused = isPaused,
                    onStart = startCapture,
                    onStartBounds = { startBounds = it },
                    onStop = { CaptureService.stop(context) },
                    onTogglePause = {
                        val next = !ServiceLocator.controller.paused
                        ServiceLocator.settings.paused = next
                        ServiceLocator.controller.setPaused(next)
                    },
                )
                Spacer(Modifier.height(8.dp))
                AutoPauseLine(autoPausePref) {
                    val next = !autoPausePref
                    autoPausePref = next
                    ServiceLocator.settings.autoPause = next
                    if (!next) ServiceLocator.controller.setAutoPaused(false)
                }
                Spacer(Modifier.height(10.dp))
            }

            QuickActions(
                style = uiStyle,
                onLaunch = {
                    if (!GameLauncher.launch(context)) {
                        Toast.makeText(context, "未检测到游戏（${GameLauncher.gamePackage(context)}）· 可在设置中填写真实包名", Toast.LENGTH_LONG).show()
                    }
                },
                onManual = { showRecord = true },
            )

            if (pendingCount > 0) {
                Spacer(Modifier.height(10.dp))
                PendingBanner(pendingCount, uiStyle) { nav.go(Screen.Pending) }
            }

            if (uiStyle == UiStyle.BENTO && totalSpecies > 0) {
                Spacer(Modifier.height(10.dp))
                AtlasProgressCard(collected, totalSpecies, tokens) { nav.openAtlas() }
            }

            Spacer(Modifier.height(15.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (captureActive) "实时捕获" else "最近收获",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.W800,
                    color = tokens.ink,
                    fontFamily = tokens.titleFont,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.pressClickable(pressedScale = 0.94f) { nav.go(Screen.History) }.clip(pillShape()).padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("全部", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.primary)
                    Icon(AppIcons.Chev, null, Modifier.size(13.dp), tint = tokens.primary)
                }
            }
            Spacer(Modifier.height(8.dp))
            RecentCarousel(
                recent = recent,
                catalog = catalog,
                style = uiStyle,
                live = captureActive,
                onEmptyAction = { showRecord = true },
            )
            Spacer(Modifier.height(72.dp))
        }
        HomeFloatPill(
            enabled = floatEnabled,
            onClick = { toggleFloat(!floatEnabled) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 14.dp),
        )
        }
    }
        if (showGuide) {
            HomeGuideOverlay(
                step = guideStep ?: 0,
                themeBounds = themeBounds,
                startBounds = startBounds,
                onPrimary = {
                    if (guideStep == 0) {
                        guideAppearancePending = true
                        showAppearance = true
                    } else {
                        settings.homeGuideDone = true
                        guideStep = null
                        guideAppearancePending = false
                        startCapture()
                    }
                },
                onSecondary = {
                    if (guideStep == 0) {
                        guideAppearancePending = false
                        guideStep = 1
                    } else {
                        settings.homeGuideDone = true
                        guideStep = null
                        guideAppearancePending = false
                    }
                },
            )
        }
    }
    }
}

@Composable
private fun HomeGuideOverlay(
    step: Int,
    themeBounds: Rect?,
    startBounds: Rect?,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val accent = LocalThemeAccent.current
    val density = LocalDensity.current
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    val target = if (step == 0) themeBounds else startBounds
    val localRect = target?.let {
        Rect(
            left = it.left - overlayOrigin.x,
            top = it.top - overlayOrigin.y,
            right = it.right - overlayOrigin.x,
            bottom = it.bottom - overlayOrigin.y,
        )
    }
    val topDp = localRect?.let {
        with(density) { (it.bottom + 10.dp.toPx()).toDp() }
    } ?: 132.dp
    val title = if (step == 0) "先选一个喜欢的风格" else "第一次记录，从这里开始"
    val text = if (step == 0) {
        "点右上角「${accent.label}」就能打开外观：两种界面样式 + 7 套主题，实时切换。"
    } else {
        "点「开始记录」后，系统会弹出本次录屏确认；允许后切到游戏就会自动记入日记。"
    }
    val primaryLabel = if (step == 0) "试试外观" else "立即开始"
    val secondaryLabel = if (step == 0) "稍后" else "知道了"

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayOrigin = it.boundsInRoot().topLeft },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(step) { detectTapGestures { } },
        ) {
            val scrim = Color.Black.copy(alpha = 0.46f)
            val rect = localRect
            if (rect == null) {
                drawRect(scrim)
            } else {
                val padPx = 6.dp.toPx()
                val left = (rect.left - padPx).coerceAtLeast(0f)
                val top = (rect.top - padPx).coerceAtLeast(0f)
                val right = (rect.right + padPx).coerceAtMost(size.width)
                val bottom = (rect.bottom + padPx).coerceAtMost(size.height)
                drawRect(scrim, Offset(0f, 0f), Size(size.width, top))
                drawRect(scrim, Offset(0f, bottom), Size(size.width, (size.height - bottom).coerceAtLeast(0f)))
                drawRect(scrim, Offset(0f, top), Size(left, (bottom - top).coerceAtLeast(0f)))
                drawRect(scrim, Offset(right, top), Size((size.width - right).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f)))
                drawRoundRect(
                    color = tokens.primary,
                    topLeft = Offset(left, top),
                    size = Size((right - left).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(width = 2.5.dp.toPx()),
                )
                drawRoundRect(
                    color = tokens.primary.copy(alpha = 0.22f),
                    topLeft = Offset(left - 3.dp.toPx(), top - 3.dp.toPx()),
                    size = Size((right - left + 6.dp.toPx()).coerceAtLeast(0f), (bottom - top + 6.dp.toPx()).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(19.dp.toPx()),
                    style = Stroke(width = 4.dp.toPx()),
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = topDp)
                .padding(horizontal = 14.dp),
            contentAlignment = if (step == 0) Alignment.TopEnd else Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .width(292.dp)
                    .shadow(12.dp, RoundedCornerShape(22.dp), ambientColor = Color.Black.copy(alpha = 0.20f), spotColor = Color.Black.copy(alpha = 0.20f))
                    .clip(RoundedCornerShape(22.dp))
                    .background(tokens.surface)
                    .border(1.dp, tokens.primary.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                    .padding(15.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(12.dp), tint = tokens.primary)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "首页导览 · ${step + 1} / 2",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.primary,
                        letterSpacing = 0.3.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    title,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = tokens.titleFont,
                    color = tokens.ink,
                )
                Spacer(Modifier.height(4.dp))
                Text(text, fontSize = 11.sp, lineHeight = 17.sp, color = tokens.muted)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(38.dp)
                            .pressClickable(pressedScale = 0.97f, onClick = onPrimary)
                            .clip(buttonShape())
                            .background(tokens.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            primaryLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.onPrimary,
                        )
                    }
                    Spacer(Modifier.width(7.dp))
                    Box(
                        Modifier
                            .height(38.dp)
                            .pressClickable(pressedScale = 0.95f, onClick = onSecondary)
                            .clip(buttonShape())
                            .background(tokens.surface2)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            secondaryLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.muted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeFloatPill(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDiaryTokens.current
    val bento = LocalUiStyle.current == UiStyle.BENTO
    val shape = if (bento) RoundedCornerShape(50) else RoundedCornerShape(15.dp, 15.dp, 15.dp, 6.dp)
    val fg = if (enabled) tokens.onPrimary else tokens.ink
    val iconShape = if (bento) CircleShape else RoundedCornerShape(9.dp, 9.dp, 9.dp, 4.dp)
    val shadowColor = if (enabled) tokens.primary.copy(alpha = 0.34f) else tokens.ink.copy(alpha = 0.16f)
    Row(
        modifier
            .pressClickable(pressedScale = 0.95f, onClick = onClick)
            .shadow(if (enabled) 8.dp else 4.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(if (enabled) tokens.primary else tokens.surface)
            .border(1.dp, if (enabled) Color.Transparent else tokens.line, shape)
            .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(iconShape)
                .background(if (enabled) tokens.onPrimary.copy(alpha = 0.22f) else tokens.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Float,
                null,
                Modifier.size(14.dp),
                tint = if (enabled) tokens.onPrimary else tokens.muted,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            "悬浮窗",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = fg,
            maxLines = 1,
        )
        Spacer(Modifier.width(5.dp))
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (enabled) tokens.butter else tokens.muted.copy(alpha = 0.45f)),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            if (enabled) "开" else "关",
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (enabled) tokens.onPrimary.copy(alpha = 0.90f) else tokens.muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun HomeHeader(
    style: UiStyle,
    accent: ThemeAccent,
    dateLine: String,
    greeting: String,
    pendingCount: Int,
    accountShort: String,
    accountInitial: String,
    onAvatar: () -> Unit,
    onAccount: () -> Unit,
    onBell: () -> Unit,
    onThemeBounds: (Rect) -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val markShape = if (style == UiStyle.BENTO) CircleShape else RoundedCornerShape(12.dp, 12.dp, 12.dp, 4.dp)
    val bellShape = if (style == UiStyle.BENTO) CircleShape else RoundedCornerShape(11.dp, 11.dp, 11.dp, 4.dp)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(markShape)
                        .background(tokens.butterSoft)
                        .border(1.dp, tokens.butter.copy(alpha = 0.45f), markShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(17.dp), tint = tokens.primary)
                }
                Spacer(Modifier.width(9.dp))
                Text(
                    "星布谷地 · $dateLine",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.muted,
                    letterSpacing = 0.3.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                Box(
                    Modifier
                        .size(36.dp)
                        .pressClickable(pressedScale = 0.92f, onClick = onBell)
                        .clip(bellShape)
                        .background(tokens.surface)
                        .border(1.dp, tokens.line.copy(alpha = 0.75f), bellShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Bell, null, Modifier.size(17.dp), tint = tokens.ink)
                }
                if (pendingCount > 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(tokens.accentColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (pendingCount > 9) "9+" else pendingCount.toString(),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.W800,
                            color = tokens.onAccent,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                greeting,
                fontSize = 19.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = tokens.titleFont,
                color = tokens.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Row(
                Modifier
                    .onGloballyPositioned { onThemeBounds(it.boundsInRoot()) }
                    .pressClickable(pressedScale = 0.94f, onClick = onAvatar)
                    .clip(pillShape())
                    .background(tokens.surface)
                    .border(1.dp, tokens.line.copy(alpha = 0.75f), pillShape())
                    .padding(start = 4.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ThemeAssetImage(accent = accent, size = 26.dp, circular = true)
                Spacer(Modifier.width(4.dp))
                Text(accent.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tokens.ink)
            }
            Spacer(Modifier.width(5.dp))
            Row(
                Modifier
                    .pressClickable(pressedScale = 0.94f, onClick = onAccount)
                    .clip(pillShape())
                    .background(tokens.surface)
                    .border(1.dp, tokens.line.copy(alpha = 0.75f), pillShape())
                    .padding(start = 3.dp, end = 7.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(tokens.primarySoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(accountInitial, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    accountShort,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BentoHero(
    active: Boolean,
    elapsedBase: Long?,
    recorded: Long,
    pending: Int,
    paused: Boolean,
    autoPause: Boolean,
    todayCount: Int,
    unit: String,
    profit: Double,
    byCategory: List<io.github.kouseki224.petitdiary.data.CategoryCount>,
    featuredPath: String,
    onPickFeatured: () -> Unit,
    phase: State<Float>,
    onStart: () -> Unit,
    onStartBounds: (Rect) -> Unit,
    onStop: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleAutoPause: () -> Unit,
) {
    val resumed = rememberIsResumed()
    val elapsed by androidx.compose.runtime.produceState(0L, active, elapsedBase, resumed) {
        value = elapsedBase?.let { System.currentTimeMillis() - it } ?: 0L
        while (active && resumed) {
            delay(1000)
            value = elapsedBase?.let { System.currentTimeMillis() - it } ?: 0L
        }
    }
    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val accent = LocalThemeAccent.current
    val shape = heroShape()
    val border = statusBorder()
    val deep = accentDeep()
    val dashed = accent == ThemeAccent.MIANDUOLI
    val artShape = when {
        style == UiStyle.BENTO -> RoundedCornerShape(46.dp, 54.dp, 50.dp, 55.dp)
        else -> CircleShape
    }
    Box(
        Modifier
            .fillMaxWidth()
            .shadow(12.dp, shape, ambientColor = tokens.heroMid.copy(alpha = 0.34f), spotColor = tokens.heroMid.copy(alpha = 0.34f))
            .clip(shape)
            .background(statusGradient())
            .then(if (border != null) Modifier.border(BorderStroke(1.dp, border), shape) else Modifier),
    ) {
        ThemeMotif(Modifier.matchParentSize(), style = style, accent = accent, phase = phase)
        if (dashed) {
            Box(
                Modifier
                    .matchParentSize()
                    .insetDashedBorder(
                        color = tokens.heroHi.copy(alpha = 0.72f),
                        cornerRadius = if (style == UiStyle.BENTO) 23.dp else 18.dp,
                        strokeWidth = 1.2.dp,
                        inset = 7.dp,
                    ),
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .clip(pillShape())
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), pillShape())
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (active) {
                        RecDot()
                        Spacer(Modifier.width(5.dp))
                        Text(if (paused) "已暂停" else "正在记录", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(4.dp))
                        Text(TimeUtil.duration(0, elapsed), color = tokens.heroHi, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(tokens.heroHi))
                        Spacer(Modifier.width(5.dp))
                        Text("记录已就绪", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (active) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .pressClickable(pressedScale = 0.9f, onClick = onTogglePause)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (!paused) AppIcons.Pause else AppIcons.Play,
                            null,
                            Modifier.size(13.dp),
                            tint = Color.White,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("今日已入账", color = Color.White.copy(alpha = 0.82f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            todayCount.toString(),
                            color = Color.White,
                            fontSize = 56.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = tokens.numberFont,
                            lineHeight = 58.sp,
                            letterSpacing = (-1.4).sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            unit,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 9.dp),
                        )
                    }
                    if (profit > 0) {
                        Row(
                            Modifier
                                .clip(pillShape())
                                .background(Color.White.copy(alpha = 0.15f))
                                .border(1.dp, Color.White.copy(alpha = 0.15f), pillShape())
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("预计 ", color = Color.White.copy(alpha = 0.88f), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            Text("≈ ${profit.roundToInt()}", color = tokens.heroHi, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.numberFont)
                            Text(" 碎钱", color = Color.White.copy(alpha = 0.82f), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            if (active) "已记录 $recorded 次 · 待确认 $pending" else "屏幕识别未启动 · 数据仅保存在本机",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 10.5.sp,
                        )
                    }
                }
                Box(
                    Modifier
                        .size(98.dp)
                        .pressClickable(pressedScale = 0.94f, onClick = onPickFeatured),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .insetDashedBorder(
                                color = Color.White.copy(alpha = 0.32f),
                                cornerRadius = 48.dp,
                                strokeWidth = 1.1.dp,
                                inset = 1.dp,
                                dash = 3.5.dp,
                                gap = 3.5.dp,
                            ),
                    )
                    Box(
                        Modifier
                            .size(92.dp)
                            .graphicsLayer {
                                val wave = sin(phase.value * 2.0 * PI).toFloat()
                                translationY = wave * 6f
                                rotationZ = -4f + wave * 1.8f
                            }
                            .clip(artShape)
                            .border(2.dp, Color.White.copy(alpha = 0.38f), artShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.matchParentSize()) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.03f)),
                                    center = Offset(size.width * 0.38f, size.height * 0.32f),
                                    radius = size.minDimension * 0.75f,
                                ),
                                radius = size.minDimension * 0.75f,
                                center = Offset(size.width * 0.38f, size.height * 0.32f),
                            )
                        }
                        CatalogIcon(
                            featuredPath,
                            82.dp,
                            modifier = Modifier.graphicsLayer { rotationZ = 4f },
                            bare = true,
                        )
                    }
                    Icon(
                        AppIcons.Sparkle,
                        null,
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(16.dp)
                            .graphicsLayer {
                                val wave = sin(phase.value * 2.0 * PI).toFloat()
                                alpha = 0.55f + 0.45f * ((wave + 1f) / 2f)
                            },
                        tint = tokens.heroHi,
                    )
                    Icon(
                        AppIcons.Sparkle,
                        null,
                        Modifier
                            .align(Alignment.BottomStart)
                            .size(11.dp)
                            .graphicsLayer {
                                val wave = sin(phase.value * 2.0 * PI).toFloat()
                                alpha = 0.4f + 0.4f * ((1f - wave) / 2f)
                            },
                        tint = Color.White.copy(alpha = 0.65f),
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(tokens.surface.copy(alpha = 0.95f))
                            .border(1.dp, tokens.line.copy(alpha = 0.8f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AppIcons.Edit, null, Modifier.size(11.dp), tint = tokens.primary)
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Triple("鱼", Category.FISH, AppIcons.Fish),
                    Triple("虫", Category.INSECT, AppIcons.Bug),
                    Triple("岸", Category.SHORE, AppIcons.Shell),
                ).forEach { (label, cat, icon) ->
                    val n = byCategory.firstOrNull { it.k == cat }?.n ?: 0
                    Row(
                        Modifier
                            .clip(pillShape())
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.13f), pillShape())
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icon, null, Modifier.size(11.dp), tint = Color.White.copy(alpha = 0.9f))
                        Spacer(Modifier.width(3.dp))
                        Text("$label ", color = Color.White.copy(alpha = 0.9f), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        Text(n.toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            if (active) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .pressClickable(pressedScale = 0.97f, onClick = onStop)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.stopBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Stop, null, Modifier.size(15.dp), tint = tokens.stopInk)
                        Spacer(Modifier.width(6.dp))
                        Text("结束并保存本次记录", color = tokens.stopInk, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            } else {
                Box(
                    Modifier
                        .onGloballyPositioned { onStartBounds(it.boundsInRoot()) }
                        .fillMaxWidth()
                        .height(42.dp)
                        .pressClickable(pressedScale = 0.97f, onClick = onStart)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.stopBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Play, null, Modifier.size(16.dp), tint = deep)
                        Spacer(Modifier.width(6.dp))
                        Text("开始记录", color = deep, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    "开始前需授权「屏幕录制」· 画面仅本机识别，不上传",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 9.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(7.dp))
            AutoPausePill(autoPause, onHero = true, onToggle = onToggleAutoPause)
        }
    }
}

@Composable
private fun PlanetHero(
    active: Boolean,
    elapsedBase: Long?,
    pending: Int,
    paused: Boolean,
    todayCount: Int,
    profit: Double,
    accent: ThemeAccent,
    satellitePaths: Map<String, String>,
    byCategory: List<io.github.kouseki224.petitdiary.data.CategoryCount>,
    onPickSatellite: (String) -> Unit,
    onAccent: (ThemeAccent) -> Unit,
    phase: State<Float>,
) {
    val resumed = rememberIsResumed()
    val elapsed by androidx.compose.runtime.produceState(0L, active, elapsedBase, resumed) {
        value = elapsedBase?.let { System.currentTimeMillis() - it } ?: 0L
        while (active && resumed) {
            delay(1000)
            value = elapsedBase?.let { System.currentTimeMillis() - it } ?: 0L
        }
    }
    val tokens = LocalDiaryTokens.current
    val shape = heroShape()
    val planetLine = tokens.primary.copy(alpha = 0.26f)
    fun countOf(category: String): Int = byCategory.firstOrNull { it.k == category }?.n ?: 0
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(10.dp, shape, ambientColor = tokens.ink.copy(alpha = 0.12f), spotColor = tokens.ink.copy(alpha = 0.12f))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(tokens.primarySoft, tokens.surface)))
            .border(1.dp, planetLine, shape),
    ) {
        Box(Modifier.fillMaxWidth()) {
            ThemeMotif(Modifier.matchParentSize(), style = UiStyle.PLANET, accent = accent, phase = phase)
            Column(Modifier.fillMaxWidth().padding(11.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(tokens.primary))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            when (accent) {
                                ThemeAccent.HEXIA -> "禾夏 · 夏日花园"
                                ThemeAccent.TAFA -> "塔法 · 枫叶高地"
                                else -> "${accent.label} · ${accent.title.substringAfter(" · ", accent.title)}"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primary,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(ThemeAccent.HEXIA to "禾夏", ThemeAccent.TAFA to "塔法").forEach { (a, label) ->
                            val sel = a == accent
                            Box(
                                Modifier
                                    .pressClickable(pressedScale = 0.94f) { onAccent(a) }
                                    .clip(pillShape())
                                    .background(if (sel) tokens.primary else tokens.surface)
                                    .border(1.dp, if (sel) tokens.primary else tokens.line, pillShape())
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = if (sel) tokens.onPrimary else tokens.muted)
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(232.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.matchParentSize()) {
                        val phaseValue = phase.value
                        val wave = sin(phaseValue * 2.0 * PI).toFloat()
                        val c = center
                        val breathe = 0.5f + 0.5f * wave
                        val ring1Angle = -20f + sin(phaseValue * 2.0 * PI + 0.4).toFloat() * 3.2f
                        val ring2Angle = 26f - sin(phaseValue * 2.0 * PI).toFloat() * 3.2f
                        rotate(ring2Angle, pivot = c) {
                            val rw = 212.dp.toPx()
                            val rh = 104.dp.toPx()
                            drawOval(
                                color = tokens.accentColor.copy(alpha = 0.26f),
                                topLeft = Offset(c.x - rw / 2f, c.y - rh / 2f),
                                size = Size(rw, rh),
                                style = Stroke(width = 1.4.dp.toPx()),
                            )
                        }
                        rotate(ring1Angle, pivot = c) {
                            val rw = 252.dp.toPx()
                            val rh = 132.dp.toPx()
                            drawOval(
                                color = tokens.butter.copy(alpha = 0.58f),
                                topLeft = Offset(c.x - rw / 2f, c.y - rh / 2f),
                                size = Size(rw, rh),
                                style = Stroke(width = 1.4.dp.toPx()),
                            )
                            val ang = (phaseValue * 2.0 * PI + 0.8).toFloat()
                            drawCircle(
                                color = tokens.butter.copy(alpha = 0.92f),
                                radius = 2.6.dp.toPx(),
                                center = Offset(c.x + cos(ang) * rw / 2f, c.y + sin(ang) * rh / 2f),
                            )
                        }
                        drawCircle(
                            color = tokens.butter.copy(alpha = 0.30f),
                            radius = 81.dp.toPx() + 7.dp.toPx() + breathe * 0.8.dp.toPx(),
                            center = c,
                        )
                        drawCircle(
                            color = tokens.butter.copy(alpha = 0.15f),
                            radius = 81.dp.toPx() + 14.dp.toPx() + breathe * 1.4.dp.toPx(),
                            center = c,
                        )
                    }
                    Icon(
                        AppIcons.Sparkle,
                        null,
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 38.dp, top = 26.dp)
                            .size(14.dp)
                            .graphicsLayer {
                                val wave = sin(phase.value * 2.0 * PI).toFloat()
                                alpha = 0.72f + 0.28f * wave
                                rotationZ = wave * 10f
                            },
                        tint = tokens.butter,
                    )
                    Icon(
                        AppIcons.Sparkle,
                        null,
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 46.dp, bottom = 26.dp)
                            .size(9.dp)
                            .graphicsLayer {
                                alpha = 0.6f + 0.3f * cos(phase.value * 2.0 * PI).toFloat()
                            },
                        tint = tokens.butter.copy(alpha = 0.85f),
                    )
                    Box(
                        Modifier
                            .size(190.dp)
                            .graphicsLayer {
                                val wave = sin(phase.value * 2.0 * PI).toFloat()
                                translationY = wave * 3.5f
                                scaleX = 1f + 0.018f * wave
                                scaleY = 1f + 0.018f * wave
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(162.dp)
                                .shadow(16.dp, CircleShape, ambientColor = tokens.primary.copy(alpha = 0.30f), spotColor = tokens.primary.copy(alpha = 0.30f))
                                .clip(CircleShape)
                                .background(tokens.orbC)
                                .border(2.dp, Color(0xFFFFF0BE).copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(Modifier.matchParentSize()) {
                                val r = size.minDimension
                                val drift = sin(phase.value * 2.0 * PI).toFloat()
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(tokens.orbA, tokens.orbB, tokens.orbC),
                                        center = Offset(r * (0.32f + 0.025f * drift), r * (0.26f - 0.02f * drift)),
                                        radius = r * 1.02f,
                                    ),
                                    radius = r * 0.92f,
                                    center = center,
                                )
                                drawOval(
                                    brush = Brush.linearGradient(
                                        colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                                        start = Offset(r * 0.08f, r * 0.20f),
                                        end = Offset(r * 0.55f, r * 0.62f),
                                    ),
                                    topLeft = Offset(-r * 0.14f, r * (0.16f + 0.015f * drift)),
                                    size = Size(r * 0.64f, r * 0.46f),
                                )
                                drawOval(
                                    brush = Brush.linearGradient(
                                        colors = listOf(Color.Transparent, Color(0xFF002D1C).copy(alpha = 0.20f)),
                                        start = Offset(r * 0.42f, r * 0.38f),
                                        end = Offset(r * 1.04f, r * 0.94f),
                                    ),
                                    topLeft = Offset(r * 0.46f, r * (0.50f - 0.015f * drift)),
                                    size = Size(r * 0.68f, r * 0.56f),
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                                        center = Offset(r * 0.31f, r * 0.25f),
                                        radius = r * 0.38f,
                                    ),
                                    radius = r * 0.38f,
                                    center = Offset(r * 0.31f, r * 0.25f),
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("TODAY CATCH", color = Color.White.copy(alpha = 0.84f), fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp)
                                Text(
                                    todayCount.toString(),
                                    color = Color.White,
                                    fontSize = 48.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = tokens.numberFont,
                                    lineHeight = 50.sp,
                                    letterSpacing = (-1.2).sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                                Text(if (active) "\u53ea\u5165\u8d26" else "\u5c1a\u672a\u8bb0\u5f55", color = Color.White.copy(alpha = 0.9f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp)
                                Spacer(Modifier.height(5.dp))
                                Box(
                                    Modifier
                                        .clip(pillShape())
                                        .background(Color.White.copy(alpha = 0.2f))
                                        .border(1.dp, Color.White.copy(alpha = 0.2f), pillShape())
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        if (profit > 0) "\u9884\u8ba1 \u2248 ${profit.roundToInt()} \u788e\u94b1" else if (pending > 0) "\u5f85\u786e\u8ba4 $pending \u6761" else "\u7b49\u5f85\u4e0b\u4e00\u6b21\u6536\u83b7",
                                        color = Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 15.dp, top = 14.dp)
                            .graphicsLayer {
                                val p = phase.value
                                translationX = sin(p * 2.0 * PI + 1.2).toFloat() * 3.5f
                                translationY = cos(p * 2.0 * PI + 1.2).toFloat() * 3.5f
                            },
                    ) {
                        PlanetSatellite(
                            path = satellitePaths[Category.FISH] ?: CAT_ICON[Category.FISH]!!,
                            label = planetSlotLabel(Category.FISH),
                            count = countOf(Category.FISH),
                            size = 41.dp,
                            showDot = true,
                            pillFirst = true,
                            onClick = { onPickSatellite(Category.FISH) },
                        )
                    }
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 15.dp, top = 102.dp)
                            .graphicsLayer {
                                val p = phase.value
                                translationX = sin(p * 2.0 * PI + 3.4).toFloat() * 3f
                                translationY = cos(p * 2.0 * PI + 3.4).toFloat() * 3f
                            },
                    ) {
                        PlanetSatellite(
                            path = satellitePaths[Category.INSECT] ?: CAT_ICON[Category.INSECT]!!,
                            label = planetSlotLabel(Category.INSECT),
                            count = countOf(Category.INSECT),
                            size = 41.dp,
                            showDot = false,
                            pillBelow = true,
                            onClick = { onPickSatellite(Category.INSECT) },
                        )
                    }
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 24.dp, bottom = 16.dp)
                            .graphicsLayer {
                                val p = phase.value
                                translationX = sin(p * 2.0 * PI + 5.3).toFloat() * 2.5f
                                translationY = cos(p * 2.0 * PI + 5.3).toFloat() * 2.5f
                            },
                    ) {
                        PlanetSatellite(
                            path = satellitePaths[Category.SHORE] ?: CAT_ICON[Category.SHORE]!!,
                            label = planetSlotLabel(Category.SHORE),
                            count = countOf(Category.SHORE),
                            size = 36.dp,
                            showDot = false,
                            pillFirst = true,
                            onClick = { onPickSatellite(Category.SHORE) },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier
                            .clip(pillShape())
                            .background(tokens.surface)
                            .border(1.dp, tokens.line, pillShape())
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (active) RecDot(tint = tokens.primary) else Box(Modifier.size(6.dp).clip(CircleShape).background(tokens.muted.copy(alpha = 0.5f)))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (active) "记录中" else if (paused) "已暂停" else "尚未开始",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.ink,
                        )
                        if (active) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                TimeUtil.duration(0, elapsed),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.muted,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "PP-OCR · ${String.format(Locale.US, "%.1f", ServiceLocator.settings.sampleFps)} FPS",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.muted,
                        letterSpacing = 0.3.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanetSatellite(
    path: String,
    label: String,
    count: Int,
    size: androidx.compose.ui.unit.Dp,
    showDot: Boolean,
    pillFirst: Boolean = false,
    pillBelow: Boolean = false,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val pill: @Composable () -> Unit = {
        Row(
            Modifier
                .clip(pillShape())
                .background(tokens.surface.copy(alpha = 0.94f))
                .border(1.dp, tokens.line.copy(alpha = 0.85f), pillShape())
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.muted)
            Spacer(Modifier.width(3.dp))
            Text(
                count.toString(),
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.ink,
                fontFamily = tokens.numberFont,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
    if (pillBelow) {
        Column(
            Modifier.pressClickable(pressedScale = 0.92f, onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Satellite(path, size, showDot)
            Spacer(Modifier.height(3.dp))
            pill()
        }
    } else {
        Row(
            Modifier.pressClickable(pressedScale = 0.92f, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pillFirst) {
                pill()
                Spacer(Modifier.width(4.dp))
                Satellite(path, size, showDot)
            } else {
                Satellite(path, size, showDot)
                Spacer(Modifier.width(4.dp))
                pill()
            }
        }
    }
}

@Composable
private fun Satellite(path: String, size: androidx.compose.ui.unit.Dp, showDot: Boolean = false) {
    val tokens = LocalDiaryTokens.current
    val shape = CircleShape
    Box(
        Modifier
            .size(size)
            .shadow(6.dp, shape, ambientColor = tokens.ink.copy(alpha = 0.14f), spotColor = tokens.ink.copy(alpha = 0.14f))
            .clip(shape)
            .background(tokens.surface)
            .border(1.5.dp, tokens.primary.copy(alpha = 0.20f), shape),
        contentAlignment = Alignment.Center,
    ) {
        CatalogIcon(path, size * 0.82f, bare = true)
        if (showDot) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(tokens.butter)
                    .border(1.5.dp, tokens.surface, CircleShape),
            )
        }
    }
}

@Composable
private fun PlanetControls(
    active: Boolean,
    paused: Boolean,
    onStart: () -> Unit,
    onStartBounds: (Rect) -> Unit,
    onStop: () -> Unit,
    onTogglePause: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .onGloballyPositioned { onStartBounds(it.boundsInRoot()) }
                .weight(1f)
                .height(44.dp)
                .pressClickable(pressedScale = 0.97f, onClick = if (active) onStop else onStart)
                .clip(RoundedCornerShape(15.dp))
                .background(tokens.primary),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (active) AppIcons.Stop else AppIcons.Play, null, Modifier.size(15.dp), tint = tokens.onPrimary)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (active) "结束并保存本次记录" else "开始记录",
                    color = tokens.onPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.W800,
                )
            }
        }
        if (active) {
            Box(
                Modifier
                    .size(44.dp)
                    .pressClickable(pressedScale = 0.93f, onClick = onTogglePause)
                    .clip(RoundedCornerShape(15.dp))
                    .background(tokens.surface)
                    .border(1.dp, tokens.line, RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (!paused) AppIcons.Pause else AppIcons.Play,
                    null,
                    Modifier.size(17.dp),
                    tint = tokens.primary,
                )
            }
        }
    }
}

@Composable
private fun AutoPauseLine(autoPause: Boolean, onToggle: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(pressedScale = 0.985f, onClick = onToggle)
            .clip(tileShape())
            .background(tokens.surface)
            .border(1.dp, tokens.line.copy(alpha = 0.7f), tileShape())
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("切后台自动暂停", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = tokens.ink)
        Spacer(Modifier.weight(1f))
        MiniSwitch(autoPause, tokens.primary, tokens.surface)
        Spacer(Modifier.width(5.dp))
        Text(if (autoPause) "已开启" else "已关闭", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (autoPause) tokens.primary else tokens.muted)
    }
}

@Composable
private fun MiniSwitch(checked: Boolean, activeColor: Color, thumbColor: Color) {
    val bg by animateColorAsState(
        targetValue = if (checked) activeColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
        animationSpec = tween(150),
        label = "miniSwitchBg",
    )
    val thumbX by animateDpAsState(
        targetValue = if (checked) 13.dp else 0.dp,
        animationSpec = tween(150),
        label = "miniSwitchThumb",
    )
    Box(
        Modifier
            .size(width = 30.dp, height = 17.dp)
            .clip(pillShape())
            .background(bg)
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset { IntOffset(thumbX.roundToPx(), 0) }
                .size(13.dp)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

@Composable
private fun AutoPausePill(autoPause: Boolean, onHero: Boolean, onToggle: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    if (onHero) {
        Row(
            Modifier
                .fillMaxWidth()
                .pressClickable(pressedScale = 0.985f, onClick = onToggle)
                .clip(RoundedCornerShape(11.dp))
                .background(Color.White.copy(alpha = 0.16f))
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("切后台自动暂停", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            MiniSwitch(autoPause, Color.White, tokens.primary)
            Spacer(Modifier.width(5.dp))
            Text(if (autoPause) "已开启" else "已关闭", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun QuickActions(style: UiStyle, onLaunch: () -> Unit, onManual: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    val bento = style == UiStyle.BENTO
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (bento) 8.dp else 7.dp)) {
        QuickTile(
            style = style,
            icon = AppIcons.Game,
            title = "启动游戏",
            subtitle = "回到星布谷地",
            tileBg = if (bento) tokens.skySoft else tokens.surface,
            iconBg = if (bento) tokens.sky else tokens.skySoft,
            iconTint = if (bento) Color.White else tokens.sky,
            onClick = onLaunch,
            modifier = Modifier.weight(1f),
        )
        QuickTile(
            style = style,
            icon = AppIcons.Edit,
            title = "手动补记",
            subtitle = "漏网之鱼",
            tileBg = if (bento) tokens.accentSoft else tokens.surface,
            iconBg = if (bento) tokens.accentColor else tokens.accentSoft,
            iconTint = if (bento) Color.White else tokens.accentColor,
            onClick = onManual,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun QuickTile(
    style: UiStyle,
    icon: ImageVector,
    title: String,
    subtitle: String,
    tileBg: Color,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDiaryTokens.current
    val bento = style == UiStyle.BENTO
    val shape = if (bento) RoundedCornerShape(21.dp) else RoundedCornerShape(19.dp)
    val shadowColor = tokens.ink.copy(alpha = if (bento) 0.10f else 0.12f)
    Box(
        modifier
            .height(if (bento) 70.dp else 58.dp)
            .pressClickable(pressedScale = 0.96f, onClick = onClick)
            .shadow(3.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(tileBg)
            .then(if (bento) Modifier else Modifier.border(1.dp, tokens.line.copy(alpha = 0.75f), shape)),
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = if (bento) 12.dp else 9.dp, end = if (bento) 20.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(if (bento) 38.dp else 32.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(if (bento) 19.dp else 16.dp), tint = iconTint)
            }
            Spacer(Modifier.width(if (bento) 9.dp else 8.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = if (bento) 12.sp else 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, maxLines = 1)
                Text(
                    subtitle,
                    fontSize = if (bento) 8.5.sp else 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (bento) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 7.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.58f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Chev, null, Modifier.size(10.dp), tint = tokens.ink)
            }
        } else {
            Icon(
                AppIcons.Chev,
                null,
                Modifier.align(Alignment.CenterEnd).padding(end = 7.dp).size(12.dp),
                tint = tokens.muted,
            )
        }
    }
}

@Composable
private fun PendingBanner(count: Int, style: UiStyle, onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    val bento = style == UiStyle.BENTO
    val shape = if (bento) RoundedCornerShape(20.dp) else tileShape()
    val iconShape = if (bento) RoundedCornerShape(13.dp) else RoundedCornerShape(11.dp, 11.dp, 11.dp, 4.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(pressedScale = 0.98f, onClick = onClick)
            .clip(shape)
            .background(tokens.butterSoft)
            .border(1.dp, tokens.butter.copy(alpha = 0.55f), shape)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(iconShape)
                .background(tokens.butter),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Bell, null, Modifier.size(17.dp), tint = tokens.stopInk)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text("$count 条待确认", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Text(
                if (bento) "点一下确认，就会入账到今日统计" else "确认后计入今日收成",
                fontSize = 9.sp,
                color = tokens.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            Modifier
                .clip(pillShape())
                .background(tokens.ink)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("去确认", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.bg)
            Icon(AppIcons.Chev, null, Modifier.size(11.dp), tint = tokens.bg)
        }
    }
}

@Composable
private fun AtlasProgressCard(collected: Int, total: Int, tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens, onClick: () -> Unit) {
    val pct = if (total > 0) collected * 100 / total else 0
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(pressedScale = 0.985f, onClick = onClick)
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, tokens.line.copy(alpha = 0.8f), shape)
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = 4.dp.toPx()
                val inset = sw / 2f
                val arcSize = Size(size.width - sw, size.height - sw)
                drawArc(tokens.line.copy(alpha = 0.85f), -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Butt))
                if (pct > 0) drawArc(tokens.primary, -90f, 360f * pct / 100f, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Butt))
            }
            Text("$pct%", fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary, fontFamily = tokens.numberFont)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("本档案图鉴收集", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.muted)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("已收录 ", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                Text(collected.toString(), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary, fontFamily = tokens.numberFont)
                Text(" / $total 种", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            }
        }
        Row(
            Modifier.width(70.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(56f).height(6.dp).clip(pillShape()).background(tokens.primary))
            Box(Modifier.weight(30f).height(6.dp).clip(pillShape()).background(tokens.butter))
            Box(Modifier.weight(14f).height(6.dp).clip(pillShape()).background(tokens.accentColor))
        }
    }
}

@Composable
private fun RecentCarousel(
    recent: List<HarvestEventEntity>,
    catalog: io.github.kouseki224.petitdiary.data.CatalogRepository,
    style: UiStyle,
    live: Boolean,
    onEmptyAction: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    if (recent.isEmpty()) {
        Box(
            Modifier
                .fillMaxWidth()
                .pressClickable(pressedScale = 0.985f, onClick = onEmptyAction)
                .clip(cardShape())
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, tokens.line.copy(alpha = 0.55f), cardShape())
                .padding(vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (live) "本局还没有捕获\n回到游戏收获试试" else "还没有收获记录\n开始记录或手动补记试试",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = tokens.muted,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val visible = remember(recent) { recent.take(6) }
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        items(visible, key = { it.id }) { event ->
            val species = event.speciesId?.let { catalog.byId(it) }
            if (style == UiStyle.BENTO) {
                BentoRecentCard(event, species, tokens)
            } else {
                PlanetRecentCard(event, species, tokens)
            }
        }
    }
}

@Composable
private fun BentoRecentCard(event: HarvestEventEntity, species: Species?, tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens) {
    val recentQuality = species?.quality?.takeIf { it != Quality.UNKNOWN } ?: event.quality
    val qStyle = remember(recentQuality, tokens) { qualityCardStyle(recentQuality, tokens) }
    val hasRadiant = event.isRadiant
    val cardBg = if (hasRadiant) {
        Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft))
    } else {
        qStyle.bg
    }
    val borderColor = if (hasRadiant) tokens.purple.copy(alpha = 0.30f) else qStyle.border
    val metaColor = if (hasRadiant) tokens.muted else qStyle.meta
    val cardShape = RoundedCornerShape(21.dp)
    val artShape = RoundedCornerShape(15.dp)
    val shadowColor = tokens.ink.copy(alpha = 0.10f)
    Box(
        Modifier
            .width(128.dp)
            .shadow(3.dp, cardShape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(cardShape)
            .background(cardBg, cardShape)
            .border(1.dp, borderColor, cardShape),
    ) {
        RadiantShimmerOverlay(active = hasRadiant, modifier = Modifier.matchParentSize(), compact = true)
        Column(
            Modifier.fillMaxWidth().padding(9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .clip(artShape)
                    .background(qStyle.artBg),
                contentAlignment = Alignment.Center,
            ) {
                CatalogIcon(species?.iconPath ?: CAT_ICON[event.category], 62.dp, bare = true)
                if (hasRadiant || recentQuality != Quality.UNKNOWN) {
                    QualityDot(recentQuality, Modifier.align(Alignment.TopEnd).padding(5.dp), radiant = hasRadiant)
                }
                if (event.quantity > 1) {
                    Text(
                        "×${event.quantity}",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.ink.copy(alpha = 0.75f),
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                event.nameSnapshot,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            )
            val meta = buildList {
                species?.location?.takeIf { it.isNotBlank() }?.let { add(it) }
                add(TimeUtil.time(event.capturedAt))
            }.joinToString(" · ")
            Text(
                meta,
                fontSize = 8.5.sp,
                color = metaColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun PlanetRecentCard(event: HarvestEventEntity, species: Species?, tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens) {
    val recentQuality = species?.quality?.takeIf { it != Quality.UNKNOWN } ?: event.quality
    val qStyle = remember(recentQuality, tokens) { qualityCardStyle(recentQuality, tokens) }
    val hasRadiant = event.isRadiant
    val cardBg = if (hasRadiant) {
        Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft))
    } else {
        qStyle.bg
    }
    val borderColor = if (hasRadiant) tokens.purple.copy(alpha = 0.30f) else qStyle.border
    val metaColor = if (hasRadiant) tokens.muted else qStyle.meta
    val shape = RoundedCornerShape(21.dp)
    val shadowColor = tokens.ink.copy(alpha = 0.11f)
    Box(
        Modifier
            .width(98.dp)
            .shadow(6.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(cardBg, shape)
            .border(1.dp, borderColor, shape),
    ) {
        RadiantShimmerOverlay(active = hasRadiant, modifier = Modifier.matchParentSize(), compact = true)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clip(CircleShape)
                        .background(qStyle.artBg)
                        .border(1.5.dp, borderColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    CatalogIcon(species?.iconPath ?: CAT_ICON[event.category], 48.dp, bare = true)
                }
                if (event.isRadiant) {
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(tokens.surface)
                            .border(1.dp, tokens.line, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AppIcons.Sparkle, null, Modifier.size(9.dp), tint = tokens.accentColor)
                    }
                }
                if (hasRadiant || recentQuality != Quality.UNKNOWN) {
                    Box(Modifier.align(Alignment.BottomEnd)) {
                        PlanetQualityPill(recentQuality, tokens, radiant = hasRadiant)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                event.nameSnapshot,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                TimeUtil.time(event.capturedAt),
                fontSize = 7.5.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = metaColor,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PlanetQualityPill(quality: String, tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens, radiant: Boolean = false) {
    val label = QualityOrder.shortLabel(quality, radiant)
    val fg = when {
        radiant -> tokens.purple
        quality == Quality.GOLD -> tokens.gold
        quality == Quality.PURPLE -> tokens.purple
        else -> tokens.muted
    }
    val pill = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .height(16.dp)
            .clip(pill)
            .background(if (tokens.dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.84f))
            .border(1.dp, fg.copy(alpha = if (tokens.dark) 0.36f else 0.30f), pill)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = fg, lineHeight = 8.sp)
    }
}

@Composable
private fun QualityDot(quality: String, modifier: Modifier = Modifier, radiant: Boolean = false) {
    val tokens = LocalDiaryTokens.current
    val color = if (radiant) tokens.purple else qualityColor(quality)
    val label = QualityOrder.shortLabel(quality, radiant)
    Box(
        modifier
            .size(17.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
    }
}

@Composable
private fun RecDot(tint: Color = Color.White) {
    // 只在页面可见时驱动无限动画，避免后台/不可见时持续刷新耗电
    if (rememberIsResumed()) {
        val transition = rememberInfiniteTransition()
        val pulseState = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        )
        Canvas(Modifier.size(12.dp)) {
            val pulse = pulseState.value
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(tint, radius = size.minDimension * 0.23f, center = center)
            drawCircle(
                color = tint.copy(alpha = (1f - pulse) * 0.55f),
                radius = size.minDimension * (0.23f + pulse * 0.27f),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    } else {
        Canvas(Modifier.size(12.dp)) {
            drawCircle(tint.copy(alpha = 0.75f), radius = size.minDimension * 0.23f, center = Offset(size.width / 2f, size.height / 2f))
        }
    }
}

@Composable
private fun rememberIsResumed(): Boolean {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val state by owner.lifecycle.currentStateAsState()
    return state.isAtLeast(Lifecycle.State.RESUMED) && LocalTabVisible.current
}

@Composable
private fun AccountSwitcherSheet(
    accounts: List<io.github.kouseki224.petitdiary.data.AccountDisplay>,
    activeAccount: String,
    onSwitch: (String) -> Unit,
    onManage: () -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val bento = style == UiStyle.BENTO
    val cardShape = cardShape()
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("切换档案", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.titleFont, color = tokens.ink)
                Text(
                    "自动识别游戏右下角 UID 分档 · 数据仅保存在本机",
                    fontSize = 10.sp,
                    color = tokens.muted,
                )
            }
            Box(
                Modifier
                    .pressClickable(pressedScale = 0.94f, onClick = onManage)
                    .clip(pillShape())
                    .background(tokens.primarySoft)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text("档案管理", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            accounts.forEach { item ->
                val hash = item.hash
                val selected = hash == activeAccount
                val shape = if (bento) cardShape else tileShape()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressClickable(pressedScale = 0.985f) { onSwitch(hash) }
                        .clip(shape)
                        .background(if (selected) tokens.primarySoft else tokens.surface)
                        .border(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) tokens.primary else tokens.line,
                            shape,
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(if (bento) CircleShape else RoundedCornerShape(12.dp, 12.dp, 12.dp, 4.dp))
                            .background(if (selected) tokens.primary else tokens.primarySoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            item.initial,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = tokens.titleFont,
                            color = if (selected) tokens.onPrimary else tokens.primary,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                item.uid.isNotBlank() && item.aliasOrNick.isNotBlank() -> "UID ${item.uid} · 独立统计"
                                item.uid.isNotBlank() -> "已识别游戏 UID · 独立统计"
                                item.isDefault -> "等待自动识别 UID"
                                else -> "UID 待识别 · 独立统计"
                            },
                            fontSize = 9.5.sp,
                            color = tokens.muted,
                        )
                    }
                    Box(
                        Modifier
                            .size(28.dp)
                            .pressClickable(pressedScale = 0.9f) { onEdit(hash) }
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AppIcons.Edit, null, Modifier.size(13.dp), tint = tokens.muted)
                    }
                    Spacer(Modifier.width(4.dp))
                    if (selected) {
                        Box(
                            Modifier
                                .clip(pillShape())
                                .background(tokens.primary)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text("当前", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
                        }
                    } else {
                        Icon(AppIcons.Chev, null, Modifier.size(15.dp), tint = tokens.muted)
                    }
                }
            }
        }
        if (accounts.size <= 1) {
            Spacer(Modifier.height(9.dp))
            Text(
                if (accounts.singleOrNull()?.isDefault == true) {
                    "开始记录并识别到游戏右下角 UID 后，会自动接管默认档案并开始使用，无需手动新建。"
                } else {
                    "开始记录并识别到新的右下角 UID 后，会自动建立并切换对应档案；不同 UID 的记录互不混合。"
                },
                fontSize = 10.sp,
                lineHeight = 15.sp,
                color = tokens.muted,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}
