package io.github.kouseki224.petitdiary.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import io.github.kouseki224.petitdiary.ui.components.pressClickable

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import io.github.kouseki224.petitdiary.data.EventStatus
import io.github.kouseki224.petitdiary.data.SpeciesBagStat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.StateFlow
import io.github.kouseki224.petitdiary.AppNav
import io.github.kouseki224.petitdiary.LocalTabVisible
import io.github.kouseki224.petitdiary.Screen
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.QualityOrder
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.data.UiStateCache
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.AppTabBar
import io.github.kouseki224.petitdiary.ui.components.CatalogIcon
import io.github.kouseki224.petitdiary.ui.components.EmptyHint
import io.github.kouseki224.petitdiary.ui.components.RadiantBadge
import io.github.kouseki224.petitdiary.ui.components.RadiantRecordBadge
import io.github.kouseki224.petitdiary.ui.components.RadiantShimmerHost
import io.github.kouseki224.petitdiary.ui.components.RadiantShimmerOverlay
import io.github.kouseki224.petitdiary.ui.components.insetDashedBorder
import io.github.kouseki224.petitdiary.ui.components.qualityColor
import io.github.kouseki224.petitdiary.ui.components.rememberSpeciesList
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.LocalUiStyle
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.RadiantShot
import io.github.kouseki224.petitdiary.util.RadiantSupport
import io.github.kouseki224.petitdiary.util.TimeUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.text.Collator
import java.util.Locale

private data class AtlasQualityCounts(val gold: Int, val purple: Int, val normal: Int)

private fun qualityRank(quality: String?): Int = QualityOrder.rank(quality, radiant = false)

private fun qualityShort(quality: String?): String = when (quality) {
    Quality.GOLD -> "金"
    Quality.PURPLE -> "紫"
    Quality.GRAY -> "普"
    else -> "未知"
}

private val BackpackSortOptions = listOf(
    "count" to "按数量",
    "recent" to "按最近",
    "radiant" to "按焕彩",
    "quality" to "按品质",
    "name" to "按名称",
)

private val AtlasSortOptions = listOf(
    "collected" to "已收录优先",
    "count" to "按数量",
    "quality" to "按品质",
    "recent" to "按最近",
    "name" to "按名称",
)

private fun speciesNameComparator(): Comparator<Species> {
    val collator = Collator.getInstance(Locale.CHINA)
    return Comparator { a, b -> collator.compare(a.name, b.name) }
}

private fun backpackSortComparator(
    sort: String,
    bagStats: Map<String, SpeciesBagStat>,
    recordStats: Map<String, Int>,
): Comparator<Species> = when (sort) {
    "recent" -> compareByDescending<Species> { bagStats[it.id]?.lastAt ?: Long.MIN_VALUE }
        .thenByDescending { bagStats[it.id]?.total ?: (recordStats[it.id] ?: 0) }
        .thenBy { it.id }
    "radiant" -> compareByDescending<Species> { bagStats[it.id]?.radiant ?: 0 }
        .thenBy { QualityOrder.rank(it.quality, radiant = (bagStats[it.id]?.radiant ?: 0) > 0) }
        .thenByDescending { bagStats[it.id]?.total ?: (recordStats[it.id] ?: 0) }
        .thenBy { it.id }
    "quality" -> compareBy<Species> { QualityOrder.rank(it.quality, (bagStats[it.id]?.radiant ?: 0) > 0) }
        .thenByDescending { bagStats[it.id]?.total ?: (recordStats[it.id] ?: 0) }
        .thenBy { it.id }
    "name" -> speciesNameComparator().thenBy { it.id }
    else -> compareByDescending<Species> { bagStats[it.id]?.total ?: (recordStats[it.id] ?: 0) }
        .thenByDescending { bagStats[it.id]?.radiant ?: 0 }
        .thenBy { it.id }
}

private fun atlasSortComparator(
    sort: String,
    recordStats: Map<String, Int>,
    bagStats: Map<String, SpeciesBagStat>,
): Comparator<Species> = when (sort) {
    "count" -> compareByDescending<Species> { recordStats[it.id] ?: 0 }
        .thenBy { QualityOrder.rank(it.quality, (bagStats[it.id]?.radiant ?: 0) > 0) }
        .thenBy { it.id }
    "quality" -> compareBy<Species> { QualityOrder.rank(it.quality, (bagStats[it.id]?.radiant ?: 0) > 0) }
        .thenByDescending { recordStats[it.id] ?: 0 }
        .thenBy { it.id }
    "recent" -> compareByDescending<Species> { bagStats[it.id]?.lastAt ?: Long.MIN_VALUE }
        .thenByDescending { recordStats[it.id] ?: 0 }
        .thenBy { it.id }
    "name" -> speciesNameComparator().thenBy { it.id }
    else -> compareByDescending<Species> { (recordStats[it.id] ?: 0) > 0 }
        .thenByDescending { recordStats[it.id] ?: 0 }
        .thenBy { it.id }
}

@Composable
private fun BackpackSortMenu(
    sort: String,
    options: List<Pair<String, String>>,
    onSort: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDiaryTokens.current
    var open by remember { mutableStateOf(false) }
    val label = options.firstOrNull { it.first == sort }?.second ?: options.first().second
    Box(modifier) {
        Row(
            Modifier
                .pressClickable(pressedScale = 0.94f) { open = true }
                .clip(pillShape())
                .background(tokens.surface)
                .border(1.dp, tokens.line, pillShape())
                .padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, maxLines = 1)
            Spacer(Modifier.width(2.dp))
            Text("⌄", fontSize = 9.5.sp, color = tokens.muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text,
                            fontSize = 11.sp,
                            fontWeight = if (value == sort) FontWeight.ExtraBold else FontWeight.Normal,
                            color = if (value == sort) tokens.primary else tokens.ink,
                        )
                    },
                    onClick = {
                        onSort(value)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun <T> rememberVisibleFlow(flow: StateFlow<T>, visible: Boolean, initial: T): androidx.compose.runtime.State<T> {
    val state = remember(flow) { mutableStateOf(initial) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(flow, visible, owner) {
        if (!visible) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            flow.collect { state.value = it }
        }
    }
    return state
}

@Composable
fun BackpackScreen(nav: AppNav) {
    val all = rememberSpeciesList()
    val accounts = ServiceLocator.accounts
    var section by remember { mutableStateOf("backpack") }
    var backpackCategory by remember { mutableStateOf("all") }
    var backpackRadiantOnly by remember { mutableStateOf(false) }
    var backpackQuery by remember { mutableStateOf("") }
    var backpackSort by remember { mutableStateOf("count") }
    var atlasCategory by remember { mutableStateOf("all") }
    var atlasStatus by remember { mutableStateOf("all") }
    var atlasQuery by remember { mutableStateOf("") }
    var atlasSort by remember { mutableStateOf("collected") }
    var detail by remember { mutableStateOf<Species?>(null) }
    var showManualRadiant by remember { mutableStateOf(false) }
    var showRecord by remember { mutableStateOf(false) }
    var shareSpecies by remember { mutableStateOf<Species?>(null) }
    val tabVisible = LocalTabVisible.current
    val bagStats by rememberVisibleFlow(UiStateCache.bagStats, tabVisible, emptyMap())
    val todayCount by rememberVisibleFlow(UiStateCache.todayCount, tabVisible, 0)
    val activeAccount by rememberVisibleFlow(accounts.activeAccountFlow, tabVisible, accounts.activeAccountFlow.value)
    val profileVersion by rememberVisibleFlow(accounts.profileVersionFlow, tabVisible, accounts.profileVersionFlow.value)
    val uiStyle = LocalUiStyle.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recordStats = remember(bagStats) { bagStats.mapValues { it.value.total } }
    LaunchedEffect(nav.atlasRequest) {
        if (nav.atlasRequest > 0) section = "atlas"
    }
    var handledRadiantRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(nav.radiantTargetRequest, all) {
        if (nav.radiantTargetRequest > handledRadiantRequest && all.isNotEmpty()) {
            handledRadiantRequest = nav.radiantTargetRequest
            val target = nav.radiantTargetId?.let { id -> all.firstOrNull { it.id == id } }
                ?: nav.radiantTargetName?.let { name -> all.firstOrNull { it.name == name } }
            if (target != null) {
                section = "backpack"
                detail = target
            }
        }
    }
    BackHandler(enabled = tabVisible && section == "atlas") { section = "backpack" }

    val collected = recordStats.count { it.value > 0 }
    val totalCount = all.size
    val allById = remember(all) { all.associateBy { it.id } }
    val counts = remember(all) { Category.ALL.associateWith { c -> all.count { it.category == c } } }
    val collectedByCat = remember(recordStats, allById) {
        Category.ALL.associateWith { c -> recordStats.count { (k, v) -> v > 0 && allById[k]?.category == c } }
    }
    val quality = remember(all, recordStats) {
        var gold = 0
        var purple = 0
        var normal = 0
        all.forEach { s ->
            if ((recordStats[s.id] ?: 0) > 0) {
                when (s.quality) {
                    Quality.GOLD -> gold++
                    Quality.PURPLE -> purple++
                    else -> normal++
                }
            }
        }
        AtlasQualityCounts(gold, purple, normal)
    }
    val totalRadiant = remember(bagStats) { bagStats.values.sumOf { it.radiant } }
    val radiantSpeciesCount = remember(bagStats) { bagStats.values.count { it.radiant > 0 } }
    val bagTotal = remember(bagStats) { bagStats.values.sumOf { it.total } }
    val capturedSpecies = remember(all, recordStats, bagStats) {
        all.filter { (bagStats[it.id]?.total ?: (recordStats[it.id] ?: 0)) > 0 }
            .sortedWith(
                compareByDescending<Species> { bagStats[it.id]?.total ?: (recordStats[it.id] ?: 0) }
                    .thenByDescending { bagStats[it.id]?.radiant ?: 0 }
                    .thenBy { it.id },
            )
    }
    val showcase = remember(capturedSpecies, bagStats) {
        val radiant = capturedSpecies.filter { (bagStats[it.id]?.radiant ?: 0) > 0 }
            .sortedWith(
                compareBy<Species> { QualityOrder.rank(it.quality, radiant = true) }
                    .thenByDescending { bagStats[it.id]?.radiant ?: 0 }
                    .thenByDescending { bagStats[it.id]?.lastAt ?: 0L }
                    .thenBy { it.id },
            )
        val fallback = capturedSpecies.filter { (bagStats[it.id]?.radiant ?: 0) <= 0 }
            .sortedWith(
                compareBy<Species> { qualityRank(it.quality) }
                    .thenByDescending { bagStats[it.id]?.total ?: 0 }
                    .thenByDescending { bagStats[it.id]?.lastAt ?: 0L }
                    .thenBy { it.id },
            )
        (radiant + fallback).distinctBy { it.id }.take(6)
    }
    val heroIcons = remember(showcase, all) {
        (showcase.take(4).ifEmpty { all.take(4) }).mapNotNull { it.iconPath }
    }
    val featured = remember(all, capturedSpecies, bagStats) {
        capturedSpecies.minWithOrNull(
            compareBy<Species> { QualityOrder.rank(it.quality, (bagStats[it.id]?.radiant ?: 0) > 0) }
                .thenByDescending { bagStats[it.id]?.radiant ?: 0 }
                .thenByDescending { bagStats[it.id]?.total ?: 0 }
                .thenBy { it.id },
        ) ?: all.firstOrNull { it.category == Category.FISH } ?: all.firstOrNull()
    }
    val accountShort = remember(activeAccount, profileVersion) { accounts.accountDisplay(activeAccount).name }

    RadiantShimmerHost {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            AppTabBar(Screen.Atlas) { tab ->
                if (tab == Screen.Atlas) section = "backpack"
                nav.toTab(tab)
            }
        },
    ) { padding ->
        AnimatedContent(
            targetState = section,
            transitionSpec = {
                val forward = targetState == "atlas"
                (
                    slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { if (forward) it / 4 else -it / 4 } +
                        fadeIn(tween(170))
                    ) togetherWith (
                    slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { if (forward) -it / 6 else it / 6 } +
                        fadeOut(tween(120))
                    ) using SizeTransform(clip = false)
            },
            label = "backpackSection",
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) { targetSection ->
            if (targetSection == "backpack") {
                BackpackHomePage(
                    modifier = Modifier.fillMaxSize(),
                    capturedSpecies = capturedSpecies,
                    showcase = showcase,
                    heroIcons = heroIcons,
                    bagStats = bagStats,
                    bagTotal = bagTotal,
                    collected = collected,
                    totalCount = totalCount,
                    totalRadiant = totalRadiant,
                    radiantSpeciesCount = radiantSpeciesCount,
                    todayCount = todayCount,
                    category = backpackCategory,
                    onCategory = { backpackCategory = it },
                    query = backpackQuery,
                    onQuery = { backpackQuery = it },
                    sort = backpackSort,
                    onSort = { backpackSort = it },
                    recordStats = recordStats,
                    radiantOnly = backpackRadiantOnly,
                    onRadiantOnly = { backpackRadiantOnly = !backpackRadiantOnly },
                    accountShort = accountShort,
                    onOpenAtlas = { section = "atlas" },
                    onOpenSpecies = { detail = it },
                    onShareSpecies = { shareSpecies = it },
                    onOpenManualRadiant = { showManualRadiant = true },
                    onManualRecord = { showRecord = true },
                    onGoHome = { nav.toTab(Screen.Home) },
                )
            } else {
                AtlasSecondaryPage(
                    modifier = Modifier.fillMaxSize(),
                    all = all,
                    bagStats = bagStats,
                    recordStats = recordStats,
                    status = atlasStatus,
                    onStatus = { atlasStatus = it },
                    category = atlasCategory,
                    onCategory = { atlasCategory = it },
                    query = atlasQuery,
                    onQuery = { atlasQuery = it },
                    sort = atlasSort,
                    onSort = { atlasSort = it },
                    collected = collected,
                    totalCount = totalCount,
                    counts = counts,
                    collectedByCat = collectedByCat,
                    quality = quality,
                    featured = featured,
                    totalRadiant = totalRadiant,
                    accountShort = accountShort,
                    onBack = { section = "backpack" },
                    onOpenSpecies = { detail = it },
                )
            }
        }
    }
    }

    detail?.let { s ->
        val stat = bagStats[s.id]
        SpeciesDetailSheet(
            species = s,
            recordCount = stat?.total ?: (recordStats[s.id] ?: 0),
            radiantCount = stat?.radiant ?: 0,
            onClose = { detail = null },
        )
    }
    if (showManualRadiant) {
        RadiantManualEntrySheet(
            onDismiss = { showManualRadiant = false },
            onSaved = { showManualRadiant = false },
        )
    }
    if (showRecord) {
        RecordSheet(
            existing = null,
            onDismiss = { showRecord = false },
            onSave = { sp, name, category, quality, quantity, isRadiant, extra ->
                showRecord = false
                scope.launch {
                    saveManualRecordWithExtra(
                        context = context,
                        harvest = ServiceLocator.harvest,
                        species = sp,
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
    shareSpecies?.let { s ->
        val stat = bagStats[s.id]
        RadiantShareSheet(
            species = s,
            radiantCount = stat?.radiant ?: 0,
            lastCapturedAt = stat?.lastAt ?: 0L,
            onDismiss = { shareSpecies = null },
            onOpenDetail = {
                shareSpecies = null
                detail = s
            },
        )
    }
}

internal data class QualityCardStyle(
    val bg: Brush,
    val border: Color,
    val meta: Color,
    val watermark: Color?,
    val artBg: Color,
)

internal fun qualityCardStyle(
    quality: String,
    tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens,
): QualityCardStyle {
    val dark = tokens.dark
    val artBg = if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.58f)
    return when (quality) {
        Quality.GOLD -> if (dark) QualityCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF3C321E), Color(0xFF342A18), Color(0xFF2A2418))),
            border = Color(0x4DFFD06E),
            meta = Color(0xFFC8B48A),
            watermark = Color(0x2BFFD680),
            artBg = artBg,
        ) else QualityCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFFFFF4D0), Color(0xFFFFE7AC), Color(0xFFFFF9EB))),
            border = Color(0x57C18A1E),
            meta = Color(0xFF8E7547),
            watermark = Color(0x2BB9821C),
            artBg = artBg,
        )
        Quality.PURPLE -> if (dark) QualityCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF312A46), Color(0xFF29213B), Color(0xFF231E32))),
            border = Color(0x47C2AEFF),
            meta = Color(0xFFB3A8CE),
            watermark = Color(0x26CEBCFF),
            artBg = artBg,
        ) else QualityCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFFF3EDFF), Color(0xFFE5DAFF), Color(0xFFFBF8FF))),
            border = Color(0x4D765DC6),
            meta = Color(0xFF7E70A4),
            watermark = Color(0x2A7359C2),
            artBg = artBg,
        )
        else -> if (dark) QualityCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF26332D), Color(0xFF202C26), Color(0xFF1C2722))),
            border = Color(0x1FFFFFFF),
            meta = Color(0xFF9FB3A7),
            watermark = null,
            artBg = artBg,
        ) else QualityCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFFF7FAF4), Color(0xFFECF2E9), Color(0xFFFCFDF9))),
            border = Color(0x42788C81),
            meta = Color(0xFF7B8D83),
            watermark = null,
            artBg = artBg,
        )
    }
}

private fun formatCardRecentTime(ts: Long?): String =
    if (ts == null || ts <= 0L) "—" else SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(ts))

@Composable
private fun BackpackHomePage(
    modifier: Modifier,
    capturedSpecies: List<Species>,
    showcase: List<Species>,
    heroIcons: List<String>,
    bagStats: Map<String, SpeciesBagStat>,
    bagTotal: Int,
    collected: Int,
    totalCount: Int,
    totalRadiant: Int,
    radiantSpeciesCount: Int,
    todayCount: Int,
    category: String,
    onCategory: (String) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    sort: String,
    onSort: (String) -> Unit,
    recordStats: Map<String, Int>,
    radiantOnly: Boolean,
    onRadiantOnly: () -> Unit,
    accountShort: String,
    onOpenAtlas: () -> Unit,
    onOpenSpecies: (Species) -> Unit,
    onShareSpecies: (Species) -> Unit,
    onOpenManualRadiant: () -> Unit,
    onManualRecord: () -> Unit,
    onGoHome: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val uiStyle = LocalUiStyle.current
    val catCounts = remember(capturedSpecies) {
        Category.ALL.associateWith { c -> capturedSpecies.count { it.category == c } }
    }
    val list = remember(capturedSpecies, category, radiantOnly, bagStats, query, sort, recordStats) {
        val q = query.trim()
        capturedSpecies.filter { s ->
            (category == "all" || s.category == category) &&
                (!radiantOnly || (bagStats[s.id]?.radiant ?: 0) > 0) &&
                (q.isEmpty() || s.name.contains(q) || s.aliases.any { it.contains(q) } ||
                    s.location?.contains(q) == true || s.season?.contains(q) == true)
        }.sortedWith(backpackSortComparator(sort, bagStats, recordStats))
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth()) {
                BackpackHeader(
                    collected = collected,
                    totalCount = totalCount,
                    accountShort = accountShort,
                    onOpenAtlas = onOpenAtlas,
                    onOpenManual = onManualRecord,
                )
                Spacer(Modifier.height(9.dp))
                BackpackHero(
                    bagTotal = bagTotal,
                    collected = collected,
                    totalCount = totalCount,
                    totalRadiant = totalRadiant,
                    todayCount = todayCount,
                    heroIcons = heroIcons,
                )
                Spacer(Modifier.height(9.dp))
                BackpackShowcaseShelf(
                    showcase = showcase,
                    bagStats = bagStats,
                    totalRadiant = totalRadiant,
                    radiantSpeciesCount = radiantSpeciesCount,
                    onClick = { s ->
                        if ((bagStats[s.id]?.radiant ?: 0) > 0) onShareSpecies(s) else onOpenSpecies(s)
                    },
                    onAddManual = onOpenManualRadiant,
                )
                Spacer(Modifier.height(11.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "我的背包",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.ink,
                        fontFamily = tokens.titleFont,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${capturedSpecies.size} 种 · $bagTotal 只",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.muted,
                    )
                    Spacer(Modifier.width(6.dp))
                    BackpackSortMenu(
                        sort = sort,
                        options = BackpackSortOptions,
                        onSort = onSort,
                    )
                }
                Spacer(Modifier.height(7.dp))
                BackpackFilterChips(
                    category = category,
                    onCategory = onCategory,
                    totalCount = capturedSpecies.size,
                    catCounts = catCounts,
                    radiantOnly = radiantOnly,
                    onRadiantOnly = onRadiantOnly,
                )
                Spacer(Modifier.height(6.dp))
                AtlasSearchField(
                    query = query,
                    style = uiStyle,
                    onQuery = onQuery,
                    placeholder = "搜索背包物种 / 产地 / 季节",
                )
                Spacer(Modifier.height(2.dp))
            }
        }
        if (list.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val noCaptured = capturedSpecies.isEmpty()
                    val emptyTitle = when {
                        noCaptured -> "背包还是空的"
                        radiantOnly -> "还没有带焕彩的记录"
                        query.isNotBlank() -> "没有找到「${query.trim()}」"
                        else -> "这个分类还没有捕获物种"
                    }
                    val emptySubtitle = when {
                        noCaptured -> "开始记录或手动补记后，捕获的物种会收进背包"
                        radiantOnly -> "任意物种捕获时都有概率出现焕彩，不必着急"
                        query.isNotBlank() -> "换个关键词，或清空搜索试试"
                        else -> "切换其他分类看看，或者去首页继续记录"
                    }
                    Text(
                        emptyTitle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.ink,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        emptySubtitle,
                        fontSize = 10.5.sp,
                        color = tokens.muted,
                        textAlign = TextAlign.Center,
                    )
                    if (!radiantOnly && noCaptured) {
                        Spacer(Modifier.height(12.dp))
                        Box(
                            Modifier
                                .pressClickable(pressedScale = 0.95f, onClick = onGoHome)
                                .clip(pillShape())
                                .background(tokens.primary)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text("去首页记录", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
                        }
                    }
                }
            }
        } else {
            itemsIndexed(list, key = { _, item -> item.id }) { _, species ->
                BackpackCell(
                    species = species,
                    stat = bagStats[species.id],
                    style = uiStyle,
                    onClick = { onOpenSpecies(species) },
                )
            }
        }
    }
}

@Composable
private fun BackpackHeader(
    collected: Int,
    totalCount: Int,
    accountShort: String,
    onOpenAtlas: () -> Unit,
    onOpenManual: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "BACKPACK · 我的背包",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.primary,
                letterSpacing = 0.8.sp,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                "背包",
                fontSize = 29.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = tokens.titleFont,
                color = tokens.ink,
                lineHeight = 32.sp,
            )
            Text(
                "当前档案 $accountShort · 图鉴 $collected / $totalCount 种",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                color = tokens.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val pill = pillShape()
        val shadowColor = tokens.ink.copy(alpha = 0.10f)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .pressClickable(pressedScale = 0.94f, onClick = onOpenManual)
                    .shadow(4.dp, pill, ambientColor = shadowColor, spotColor = shadowColor)
                    .clip(pill)
                    .background(tokens.primarySoft)
                    .border(1.dp, tokens.primary.copy(alpha = 0.28f), pill)
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Edit, null, Modifier.size(13.dp), tint = tokens.primary)
                Spacer(Modifier.width(4.dp))
                Text("手动补记", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
            }
            Row(
                Modifier
                    .pressClickable(pressedScale = 0.94f, onClick = onOpenAtlas)
                    .shadow(4.dp, pill, ambientColor = shadowColor, spotColor = shadowColor)
                    .clip(pill)
                    .background(tokens.surface)
                    .border(1.dp, tokens.line, pill)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Book, null, Modifier.size(13.dp), tint = tokens.primary)
                Spacer(Modifier.width(4.dp))
                Text("图鉴", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                Spacer(Modifier.width(3.dp))
                Text(collected.toString(), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary, fontFamily = tokens.numberFont)
            }
        }
    }
}

@Composable
private fun BackpackHero(
    bagTotal: Int,
    collected: Int,
    totalCount: Int,
    totalRadiant: Int,
    todayCount: Int,
    heroIcons: List<String>,
) {
    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val bento = style == UiStyle.BENTO
    val shape = cardShape()
    val shadowColor = tokens.ink.copy(alpha = if (tokens.dark) 0.24f else 0.11f)
    val brush = if (bento) {
        Brush.linearGradient(listOf(tokens.mintSoft, tokens.skySoft, tokens.pinkSoft))
    } else {
        Brush.verticalGradient(listOf(tokens.primarySoft, tokens.surface))
    }
    Box(
        Modifier
            .fillMaxWidth()
            .shadow(if (bento) 10.dp else 12.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(brush)
            .border(1.dp, tokens.primary.copy(alpha = if (bento) 0.18f else 0.24f), shape),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = if (tokens.dark) 0.08f else 0.40f),
                radius = 65.dp.toPx(),
                center = Offset(size.width - 16.dp.toPx(), 12.dp.toPx()),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    rotate(-20f) {
                        drawOval(
                            color = tokens.butter.copy(alpha = if (tokens.dark) 0.42f else 0.78f),
                            topLeft = Offset(size.width * 0.04f, size.height * 0.28f),
                            size = Size(size.width * 0.92f, size.height * 0.44f),
                            style = Stroke(width = 1.4.dp.toPx()),
                        )
                    }
                }
                val iconShape = CircleShape
                Box(
                    Modifier
                        .size(60.dp)
                        .shadow(6.dp, iconShape, ambientColor = tokens.ink.copy(alpha = 0.16f), spotColor = tokens.ink.copy(alpha = 0.16f))
                        .clip(iconShape)
                        .background(tokens.surface)
                        .border(2.dp, tokens.primary.copy(alpha = 0.30f), iconShape),
                    contentAlignment = Alignment.Center,
                ) {
                    CatalogIcon(heroIcons.getOrNull(0) ?: "catalog/icons/41082.webp", 50.dp, bare = true)
                }
                heroIcons.getOrNull(1)?.let { path ->
                    HeroSatellite(path, 26.dp, Modifier.align(Alignment.TopEnd))
                }
                heroIcons.getOrNull(2)?.let { path ->
                    HeroSatellite(path, 23.dp, Modifier.align(Alignment.BottomStart))
                }
                heroIcons.getOrNull(3)?.let { path ->
                    HeroSatellite(path, 21.dp, Modifier.align(Alignment.BottomEnd))
                }
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "背包陈列 · 当前档案",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.muted,
                    letterSpacing = 0.2.sp,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        bagTotal.toString(),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = tokens.numberFont,
                        color = tokens.ink,
                        lineHeight = 30.sp,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "只入囊",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.muted,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                Spacer(Modifier.height(5.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeroPill(tokens.primary, "图鉴 $collected/$totalCount")
                    HeroPill(tokens.purple, "焕彩 $totalRadiant 次")
                    HeroPill(tokens.gold, "今日 $todayCount")
                }
            }
        }
    }
}

@Composable
private fun HeroSatellite(path: String, size: Dp, modifier: Modifier = Modifier) {
    val tokens = LocalDiaryTokens.current
    val shape = CircleShape
    Box(
        modifier
            .size(size)
            .shadow(4.dp, shape, ambientColor = tokens.ink.copy(alpha = 0.15f), spotColor = tokens.ink.copy(alpha = 0.15f))
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, tokens.line, shape),
        contentAlignment = Alignment.Center,
    ) {
        CatalogIcon(path, size * 0.8f, bare = true)
    }
}

@Composable
private fun HeroPill(dot: Color, text: String) {
    val tokens = LocalDiaryTokens.current
    Row(
        Modifier
            .clip(pillShape())
            .background(tokens.surface.copy(alpha = 0.72f))
            .border(1.dp, tokens.line.copy(alpha = 0.7f), pillShape())
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(4.dp))
        Text(text, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = tokens.ink, maxLines = 1)
    }
}

@Composable
private fun BackpackShowcaseShelf(
    showcase: List<Species>,
    bagStats: Map<String, SpeciesBagStat>,
    totalRadiant: Int,
    radiantSpeciesCount: Int,
    onClick: (Species) -> Unit,
    onAddManual: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    val shadowColor = tokens.ink.copy(alpha = if (tokens.dark) 0.24f else 0.10f)
    val hasGoldPurple = remember(showcase) {
        showcase.any { it.quality == Quality.GOLD || it.quality == Quality.PURPLE }
    }
    val caption = when {
        showcase.isEmpty() -> "收录第一只焕彩"
        totalRadiant > 0 -> "焕彩 $radiantSpeciesCount 种 · $totalRadiant 次"
        hasGoldPurple -> "金 / 紫品质精选"
        else -> "背包精选 · 随机焕彩"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(5.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, tokens.line, shape)
            .padding(start = 9.dp, end = 9.dp, top = 9.dp, bottom = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Sparkle, null, Modifier.size(13.dp), tint = tokens.purple)
            Spacer(Modifier.width(4.dp))
            Text("万象橱窗", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.width(6.dp))
            Text(
                caption,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Row(
                Modifier
                    .pressClickable(pressedScale = 0.94f, onClick = onAddManual)
                    .clip(pillShape())
                    .background(tokens.primarySoft)
                    .border(1.dp, tokens.primary.copy(alpha = 0.28f), pillShape())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("＋ 录入", fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
            }
        }
        Spacer(Modifier.height(7.dp))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(showcase, key = { it.id }) { species ->
                BackpackShowcaseCard(
                    species = species,
                    stat = bagStats[species.id],
                    onClick = { onClick(species) },
                )
            }
            item(key = "add-showcase") { BackpackShowcaseAddCard(onClick = onAddManual) }
        }
    }
}

@Composable
private fun BackpackShowcaseAddCard(onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    val shape = RoundedCornerShape(17.dp)
    Box(
        Modifier
            .width(82.dp)
            .height(93.dp)
            .pressClickable(pressedScale = 0.95f, onClick = onClick)
            .clip(shape)
            .background(tokens.surface2)
            .insetDashedBorder(
                color = tokens.purple.copy(alpha = 0.42f),
                cornerRadius = 17.dp,
                strokeWidth = 1.2.dp,
                inset = 1.dp,
                dash = 4.dp,
                gap = 4.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(tokens.surface)
                    .border(1.dp, tokens.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("＋", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = tokens.purple)
            }
            Spacer(Modifier.height(5.dp))
            Text("录入焕彩", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, maxLines = 1)
            Spacer(Modifier.height(1.dp))
            Text("手动收藏", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = tokens.muted, maxLines = 1)
        }
    }
}

@Composable
private fun BackpackShowcaseCard(
    species: Species,
    stat: SpeciesBagStat?,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val shape = RoundedCornerShape(17.dp)
    val total = stat?.total ?: 0
    val radiant = stat?.radiant ?: 0
    val hasRadiant = radiant > 0
    val hasManual = (stat?.manualRadiant ?: 0) > 0
    val quality = species.quality ?: Quality.UNKNOWN
    val qStyle = remember(quality, tokens) { qualityCardStyle(quality, tokens) }
    val shadowColor = tokens.ink.copy(alpha = if (tokens.dark) 0.22f else 0.10f)
    val bgBrush = if (hasRadiant) {
        Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft))
    } else {
        qStyle.bg
    }
    Box(
        Modifier
            .width(82.dp)
            .pressClickable(pressedScale = 0.95f, onClick = onClick)
            .shadow(4.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(bgBrush, shape)
            .border(1.5.dp, if (hasRadiant) tokens.purple.copy(alpha = 0.30f) else qStyle.border, shape),
    ) {
        RadiantShimmerOverlay(
            active = hasRadiant,
            modifier = Modifier.matchParentSize(),
            strength = 0.85f,
            compact = true,
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(qStyle.artBg),
                contentAlignment = Alignment.Center,
            ) {
                CatalogIcon(species.iconPath, 40.dp, bare = true)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                species.name,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(2.dp))
            if (hasRadiant) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(8.dp), tint = tokens.purple)
                    Text("焕彩 ×$radiant", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = tokens.purple)
                }
            } else {
                Text(
                    "${qualityShort(quality)} ×$total",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = qualityColor(quality),
                    maxLines = 1,
                )
            }
        }
        if (hasManual) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .clip(pillShape())
                    .background(tokens.purple)
                    .padding(horizontal = 4.dp, vertical = 1.5.dp),
            ) {
                Text("手动", fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, lineHeight = 8.sp)
            }
        }
    }
}

@Composable
private fun BackpackFilterChips(
    category: String,
    onCategory: (String) -> Unit,
    totalCount: Int,
    catCounts: Map<String, Int>,
    radiantOnly: Boolean,
    onRadiantOnly: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val activeBg = if (style == UiStyle.BENTO) tokens.ink else tokens.primary
    val activeFg = if (style == UiStyle.BENTO) tokens.bg else tokens.onPrimary
    val shadowColor = tokens.ink.copy(alpha = 0.08f)
    val options = listOf(
        Triple("all", "全部", totalCount),
        Triple(Category.FISH, "鱼", catCounts[Category.FISH] ?: 0),
        Triple(Category.INSECT, "虫", catCounts[Category.INSECT] ?: 0),
        Triple(Category.SHORE, "岸", catCounts[Category.SHORE] ?: 0),
    )
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (key, label, count) ->
            val on = category == key
            val shape = pillShape()
            Row(
                Modifier
                    .pressClickable(pressedScale = 0.94f) { onCategory(key) }
                    .shadow(2.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
                    .clip(shape)
                    .background(if (on) activeBg else tokens.surface)
                    .border(1.dp, if (on) activeBg else tokens.line, shape)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = if (on) activeFg else tokens.muted)
                Spacer(Modifier.width(4.dp))
                Text(
                    count.toString(),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (on) activeFg.copy(alpha = 0.8f) else tokens.muted.copy(alpha = 0.75f),
                    fontFamily = tokens.numberFont,
                )
            }
        }
        val shape = pillShape()
        Row(
            Modifier
                .pressClickable(pressedScale = 0.94f, onClick = onRadiantOnly)
                .shadow(2.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
                .clip(shape)
                .then(
                    if (radiantOnly) Modifier.background(Brush.linearGradient(listOf(tokens.pink, tokens.lilac, tokens.sky)), shape)
                    else Modifier.background(tokens.surface, shape)
                )
                .border(1.dp, if (radiantOnly) Color.Transparent else tokens.line, shape)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                AppIcons.Sparkle,
                null,
                Modifier.size(11.dp),
                tint = if (radiantOnly) Color.White else tokens.purple,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "只看焕彩",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (radiantOnly) Color.White else tokens.purple,
            )
        }
    }
}

@Composable
private fun BackpackCell(
    species: Species,
    stat: SpeciesBagStat?,
    style: UiStyle,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val shape = if (style == UiStyle.BENTO) RoundedCornerShape(20.dp) else RoundedCornerShape(18.dp)
    val total = stat?.total ?: 0
    val radiant = stat?.radiant ?: 0
    val hasRadiant = radiant > 0
    val quality = species.quality ?: Quality.UNKNOWN
    val qStyle = remember(quality, tokens) { qualityCardStyle(quality, tokens) }
    val shadowColor = tokens.ink.copy(alpha = if (tokens.dark) 0.22f else 0.09f)
    val borderWidth = if (style == UiStyle.PLANET) 1.5.dp else 1.dp
    val bgBrush = if (hasRadiant) {
        Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft))
    } else {
        qStyle.bg
    }
    val metaColor = if (hasRadiant) tokens.muted else qStyle.meta
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 156.dp)
            .pressClickable(pressedScale = 0.96f, onClick = onClick)
            .shadow(if (hasRadiant) 5.dp else 3.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(bgBrush, shape)
            .border(borderWidth, if (hasRadiant) tokens.purple.copy(alpha = 0.30f) else qStyle.border, shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = if (tokens.dark) 0.05f else 0.35f),
                radius = 27.dp.toPx(),
                center = Offset(size.width - 14.dp.toPx(), 14.dp.toPx()),
            )
        }
        RadiantShimmerOverlay(
            active = hasRadiant,
            modifier = Modifier.matchParentSize(),
            compact = true,
        )
        if (!hasRadiant) {
            qStyle.watermark?.let { wm ->
                Icon(
                    AppIcons.Sparkle,
                    null,
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 9.dp, bottom = 20.dp)
                        .size(22.dp),
                    tint = wm,
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(qStyle.artBg),
                contentAlignment = Alignment.Center,
            ) {
                CatalogIcon(species.iconPath, 56.dp, bare = true)
            }
            Spacer(Modifier.height(5.dp))
            Text(
                species.name,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            )
            Spacer(Modifier.height(2.dp))
            if (hasRadiant) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(8.dp), tint = tokens.purple)
                    Text("焕彩 ×$radiant", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = tokens.purple, maxLines = 1)
                }
            } else {
                Text(
                    species.location ?: Category.label(species.category),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = qStyle.meta,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                "最近 ${formatCardRecentTime(stat?.lastAt)}",
                fontSize = 7.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = metaColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(50))
                .background(tokens.surface.copy(alpha = 0.72f))
                .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
            Text(
                "×$total",
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = tokens.ink,
                lineHeight = 9.sp,
            )
        }
        Box(Modifier.align(Alignment.TopEnd).padding(5.dp)) {
            BackpackQualityPill(quality, tokens, radiant = hasRadiant)
        }
    }
}

@Composable
private fun BackpackQualityPill(quality: String, tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens, radiant: Boolean = false) {
    val label = if (radiant) "焕彩" else QualityOrder.shortLabel(quality, radiant = false)
    val fg = when {
        radiant -> tokens.purple
        quality == Quality.GOLD -> tokens.gold
        quality == Quality.PURPLE -> tokens.purple
        else -> tokens.muted
    }
    Box(
        Modifier
            .height(17.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (tokens.dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.84f))
            .border(1.dp, fg.copy(alpha = if (tokens.dark) 0.36f else 0.30f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = fg, lineHeight = 9.sp)
    }
}

@Composable
private fun AtlasSecondaryPage(
    modifier: Modifier,
    all: List<Species>,
    bagStats: Map<String, SpeciesBagStat>,
    recordStats: Map<String, Int>,
    status: String,
    onStatus: (String) -> Unit,
    category: String,
    onCategory: (String) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    sort: String,
    onSort: (String) -> Unit,
    collected: Int,
    totalCount: Int,
    counts: Map<String, Int>,
    collectedByCat: Map<String, Int>,
    quality: AtlasQualityCounts,
    featured: Species?,
    totalRadiant: Int,
    accountShort: String,
    onBack: () -> Unit,
    onOpenSpecies: (Species) -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val uiStyle = LocalUiStyle.current
    val list = remember(all, category, status, query, sort, recordStats, bagStats) {
        val q = query.trim()
        all.filter { s ->
            val isCollected = (recordStats[s.id] ?: 0) > 0
            (category == "all" || s.category == category) &&
                (status == "all" ||
                    (status == "collected" && isCollected) ||
                    (status == "uncollected" && !isCollected)) &&
                (q.isEmpty() ||
                    s.name.contains(q) || s.aliases.any { it.contains(q) } ||
                    s.location?.contains(q) == true || s.season?.contains(q) == true)
        }.sortedWith(atlasSortComparator(sort, recordStats, bagStats))
    }
    val scopeParts = buildList {
        if (status == "collected") add("已收录")
        if (status == "uncollected") add("未收录")
        if (category != "all") add(Category.label(category))
    }
    val resultSummary = if (scopeParts.isEmpty()) "全部图鉴 · ${list.size} 种"
        else scopeParts.joinToString(" · ") + " · ${list.size} 种"
    Column(modifier) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val backShape = pillShape()
                val shadowColor = tokens.ink.copy(alpha = 0.09f)
                Row(
                    Modifier
                        .pressClickable(pressedScale = 0.94f, onClick = onBack)
                        .shadow(4.dp, backShape, ambientColor = shadowColor, spotColor = shadowColor)
                        .clip(backShape)
                        .background(tokens.surface)
                        .border(1.dp, tokens.line, backShape)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Back, null, Modifier.size(12.dp), tint = tokens.ink)
                    Spacer(Modifier.width(2.dp))
                    Text("背包", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                }
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier
                        .clip(pillShape())
                        .background(tokens.surface)
                        .border(1.dp, tokens.line, pillShape())
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(11.dp), tint = tokens.purple)
                    Spacer(Modifier.width(4.dp))
                    Text("焕彩 $totalRadiant 次", fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.muted)
                }
            }
            Spacer(Modifier.height(7.dp))
            AtlasHeader(
                style = uiStyle,
                totalCount = totalCount,
                collected = collected,
                accountShort = accountShort,
            )
            Spacer(Modifier.height(9.dp))
            if (all.isEmpty()) {
                EmptyHint("图鉴加载中…", Modifier.fillMaxWidth().padding(vertical = 40.dp))
            } else {
                val atlasRadiantSpecies = remember(bagStats) { bagStats.values.count { it.radiant > 0 } }
                BentoAtlasHero(
                    collected = collected,
                    totalCount = totalCount,
                    counts = counts,
                    collectedByCat = collectedByCat,
                    quality = quality,
                    radiantSpecies = atlasRadiantSpecies,
                    featured = featured,
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AtlasSearchField(
                        query = query,
                        style = uiStyle,
                        onQuery = onQuery,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    BackpackSortMenu(
                        sort = sort,
                        options = AtlasSortOptions,
                        onSort = onSort,
                    )
                }
                Spacer(Modifier.height(8.dp))
                AtlasFilterPanel(
                    status = status,
                    onStatus = onStatus,
                    category = category,
                    onCategory = onCategory,
                    totalCount = totalCount,
                    collected = collected,
                    counts = counts,
                    collectedByCat = collectedByCat,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    resultSummary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.muted,
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                )
                Spacer(Modifier.height(4.dp))
            }
        }
        if (all.isNotEmpty()) {
            if (list.isEmpty()) {
                EmptyHint(
                    when {
                        query.isNotBlank() -> "没有找到「${query.trim()}」"
                        status == "uncollected" && category != "all" -> "${Category.label(category)}已全部收录，太厉害了"
                        status == "uncollected" -> "全部图鉴都已收录，太厉害了"
                        status == "collected" && category != "all" -> "${Category.label(category)}还没有已收录的物种"
                        status == "collected" -> "还没有已收录的物种"
                        else -> "这个分类还没有物种"
                    },
                    Modifier.fillMaxSize().padding(bottom = 60.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(list, key = { _, item -> item.id }) { _, s ->
                        AtlasCell(
                            species = s,
                            style = uiStyle,
                            count = recordStats[s.id] ?: 0,
                            radiant = bagStats[s.id]?.radiant ?: 0,
                            onClick = { onOpenSpecies(s) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AtlasHeader(
    style: UiStyle,
    totalCount: Int,
    collected: Int,
    accountShort: String,
) {
    val tokens = LocalDiaryTokens.current
    val pct = if (totalCount > 0) collected * 100 / totalCount else 0
    Column(Modifier.fillMaxWidth()) {
        Text(
            if (style == UiStyle.BENTO) "ATLAS · $collected / $totalCount 种" else "ECO ATLAS · $collected / $totalCount 种",
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.primary,
            letterSpacing = 0.8.sp,
        )
        Spacer(Modifier.height(1.dp))
        Text(
            "图鉴收藏板",
            fontSize = 27.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = tokens.titleFont,
            color = tokens.ink,
            lineHeight = 30.sp,
        )
        Text(
            "已收录 $collected 种 · 生态完成度 $pct% · 当前档案 $accountShort",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = tokens.muted,
        )
    }
}

@Composable
private fun BentoAtlasHero(
    collected: Int,
    totalCount: Int,
    counts: Map<String, Int>,
    collectedByCat: Map<String, Int>,
    quality: AtlasQualityCounts,
    radiantSpecies: Int,
    featured: Species?,
) {
    val tokens = LocalDiaryTokens.current
    val pct = if (totalCount > 0) collected * 100 / totalCount else 0
    val shape = cardShape()
    val shadowColor = tokens.ink.copy(alpha = 0.12f)
    Box(
        Modifier
            .fillMaxWidth()
            .shadow(10.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(Brush.linearGradient(listOf(tokens.mintSoft, tokens.skySoft, tokens.butterSoft)))
            .border(1.dp, tokens.primary.copy(alpha = 0.18f), shape),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.42f),
                radius = 65.dp.toPx(),
                center = Offset(size.width - 35.dp.toPx(), 25.dp.toPx()),
            )
        }
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(74.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val sw = size.minDimension * 0.12f
                        val inset = sw / 2f
                        val arcSize = Size(size.width - sw, size.height - sw)
                        drawArc(Color.White.copy(alpha = 0.72f), -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round))
                        if (pct > 0) drawArc(tokens.primary, -90f, 360f * pct / 100f, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$pct%", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, fontFamily = tokens.numberFont)
                        Text("已收录", fontSize = 7.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                    }
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("我的图鉴收藏板", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted, letterSpacing = 0.3.sp)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$collected", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, fontFamily = tokens.numberFont, color = tokens.ink, lineHeight = 23.sp)
                        Text(" / $totalCount 种", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink, modifier = Modifier.padding(bottom = 2.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf(
                            Triple("鱼", Category.FISH, tokens.primary),
                            Triple("虫", Category.INSECT, tokens.gold),
                            Triple("岸", Category.SHORE, tokens.sky),
                        ).forEach { (label, c, color) ->
                            Row(
                                Modifier
                                    .clip(pillShape())
                                    .background(Color.White.copy(alpha = 0.62f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(5.dp).clip(CircleShape).background(color))
                                Spacer(Modifier.width(3.dp))
                                Text("$label ${collectedByCat[c] ?: 0}/${counts[c] ?: 0}", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = tokens.ink.copy(alpha = 0.86f))
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .size(60.dp)
                        .shadow(6.dp, RoundedCornerShape(20.dp), ambientColor = tokens.ink.copy(alpha = 0.14f), spotColor = tokens.ink.copy(alpha = 0.14f))
                        .graphicsLayer { rotationZ = 6f }
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CatalogIcon(featured?.iconPath, 54.dp, bare = true)
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                    .clip(pillShape())
                    .background(Color.White.copy(alpha = 0.6f))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (radiantSpecies > 0) {
                    QualityPill("焕彩", radiantSpecies, tokens.purple, tokens)
                }
                QualityPill("金", quality.gold, tokens.gold, tokens)
                QualityPill("紫", quality.purple, tokens.purple, tokens)
                QualityPill("普通", quality.normal, tokens.muted, tokens)
                QualityPill("未收", (totalCount - collected).coerceAtLeast(0), tokens.muted.copy(alpha = 0.55f), tokens)
            }
        }
    }
}

@Composable
private fun QualityPill(label: String, count: Int, color: Color, tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text("$label ", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
        Text("$count", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
    }
}

@Composable
private fun AtlasSearchField(
    query: String,
    style: UiStyle,
    onQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
) {
    val tokens = LocalDiaryTokens.current
    val shape = RoundedCornerShape(50)
    val shadowColor = tokens.ink.copy(alpha = 0.09f)
    Row(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .shadow(if (style == UiStyle.BENTO) 5.dp else 3.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, tokens.line, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Search, null, Modifier.size(15.dp), tint = tokens.muted)
        Spacer(Modifier.width(7.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    placeholder ?: if (style == UiStyle.BENTO) "找找看，它住在哪里？" else "检索物种 / 产地 / 季节",
                    fontSize = 10.5.sp,
                    color = tokens.muted,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = 11.5.sp,
                    color = tokens.ink,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AtlasFilterPanel(
    status: String,
    onStatus: (String) -> Unit,
    category: String,
    onCategory: (String) -> Unit,
    totalCount: Int,
    collected: Int,
    counts: Map<String, Int>,
    collectedByCat: Map<String, Int>,
) {
    val tokens = LocalDiaryTokens.current
    val shape = if (LocalUiStyle.current == UiStyle.BENTO) {
        RoundedCornerShape(18.dp)
    } else {
        RoundedCornerShape(16.dp, 16.dp, 16.dp, 5.dp)
    }
    val scopedTotal = if (category == "all") totalCount else counts[category] ?: 0
    val scopedCollected = if (category == "all") collected else collectedByCat[category] ?: 0
    val statusOptions = listOf(
        Triple("all", "全部", scopedTotal),
        Triple("collected", "已收录", scopedCollected),
        Triple("uncollected", "未收录", (scopedTotal - scopedCollected).coerceAtLeast(0)),
    )
    val categoryAllCount = when (status) {
        "collected" -> collected
        "uncollected" -> (totalCount - collected).coerceAtLeast(0)
        else -> totalCount
    }
    val categoryOptions = listOf(Triple("all", "全部", categoryAllCount)) + Category.ALL.map { key ->
        val total = counts[key] ?: 0
        val owned = collectedByCat[key] ?: 0
        val count = when (status) {
            "collected" -> owned
            "uncollected" -> (total - owned).coerceAtLeast(0)
            else -> total
        }
        Triple(key, Category.label(key), count)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, tokens.line, shape)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        AtlasFilterRow(
            label = "收录",
            options = statusOptions,
            selected = status,
            onSelect = onStatus,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(tokens.line.copy(alpha = 0.65f)))
        AtlasFilterRow(
            label = "分类",
            options = categoryOptions,
            selected = category,
            onSelect = onCategory,
        )
    }
}

@Composable
private fun AtlasFilterRow(
    label: String,
    options: List<Triple<String, String, Int>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(30.dp)) {
            Text(
                label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.muted,
            )
        }
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (key, text, count) ->
                AtlasFilterPill(
                    label = text,
                    count = count,
                    on = selected == key,
                    onClick = { onSelect(key) },
                )
            }
        }
    }
}

@Composable
private fun AtlasFilterPill(
    label: String,
    count: Int,
    on: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val bento = LocalUiStyle.current == UiStyle.BENTO
    val onBg = if (bento) tokens.ink else tokens.primary
    val onFg = if (bento) tokens.bg else tokens.onPrimary
    Row(
        Modifier
            .pressClickable(pressedScale = 0.94f, onClick = onClick)
            .clip(pillShape())
            .background(if (on) onBg else tokens.surface2)
            .border(1.dp, if (on) onBg else tokens.line.copy(alpha = 0.75f), pillShape())
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (on) onFg else tokens.muted,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "$count",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = if (on) onFg.copy(alpha = 0.82f) else tokens.muted,
        )
    }
}

@Composable
private fun AtlasCell(
    species: Species,
    style: UiStyle,
    count: Int,
    radiant: Int,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val collected = count > 0
    val shape = RoundedCornerShape(22.dp)
    val quality = species.quality ?: Quality.UNKNOWN
    val qStyle = remember(quality, tokens) { qualityCardStyle(quality, tokens) }
    val hasRadiant = collected && radiant > 0
    val planet = style == UiStyle.PLANET
    val borderColor = when {
        !collected -> tokens.lineStrong.copy(alpha = 0.75f)
        hasRadiant -> tokens.purple.copy(alpha = 0.30f)
        else -> qStyle.border
    }
    val shadowColor = tokens.ink.copy(alpha = 0.09f)
    val bgBrush = when {
        !collected -> null
        hasRadiant -> Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft))
        else -> qStyle.bg
    }
    val metaColor = if (collected && !hasRadiant) qStyle.meta else tokens.muted
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 140.dp)
            .pressClickable(pressedScale = 0.96f, onClick = onClick)
            .shadow(if (collected) 4.dp else 0.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .then(
                if (bgBrush != null) Modifier.background(bgBrush, shape)
                else Modifier.background(MaterialTheme.colorScheme.surfaceVariant, shape)
            )
            .then(
                if (!collected) Modifier.insetDashedBorder(
                    color = borderColor,
                    cornerRadius = 22.dp,
                    strokeWidth = 1.5.dp,
                    inset = 1.dp,
                    dash = 5.dp,
                    gap = 4.dp,
                ) else Modifier.border(if (planet) 1.5.dp else 1.dp, borderColor, shape)
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (collected) {
            Canvas(Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = if (tokens.dark) 0.05f else 0.35f),
                    radius = 28.dp.toPx(),
                    center = Offset(size.width - 18.dp.toPx(), 18.dp.toPx()),
                )
            }
            if (!hasRadiant) {
                qStyle.watermark?.let { wm ->
                    Icon(
                        AppIcons.Sparkle,
                        null,
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 9.dp, bottom = 18.dp)
                            .size(20.dp),
                        tint = wm,
                    )
                }
            }
            RadiantShimmerOverlay(
                active = hasRadiant,
                modifier = Modifier.matchParentSize(),
                compact = true,
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(if (collected) 72.dp else 64.dp)
                    .clip(CircleShape)
                    .background(if (collected) qStyle.artBg else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                if (collected) {
                    CatalogIcon(species.iconPath, 64.dp, bare = true)
                } else {
                    Box(Modifier.graphicsLayer { alpha = 0.28f }) {
                        CatalogIcon(species.iconPath, 54.dp, bare = true)
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                species.name,
                fontSize = 11.5.sp,
                fontWeight = if (collected) FontWeight.ExtraBold else FontWeight.Bold,
                color = if (collected) tokens.ink else tokens.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (!collected) "未收录"
                else listOfNotNull(species.location ?: Category.label(species.category), species.season).joinToString(" · "),
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                color = metaColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            )
        }
        if (!collected) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .size(19.dp)
                    .clip(CircleShape)
                    .background(tokens.surface)
                    .border(1.dp, tokens.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("?", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.muted)
            }
        } else {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (tokens.dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.68f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    "×$count",
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    color = tokens.ink,
                    lineHeight = 8.sp,
                )
            }
            if (quality != Quality.UNKNOWN || radiant > 0) {
                Box(Modifier.align(Alignment.TopEnd).padding(7.dp)) {
                    AtlasQualityPill(quality, tokens, radiant = radiant > 0)
                }
            }
        }
    }
}

@Composable
private fun AtlasQualityPill(quality: String, tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens, radiant: Boolean = false) {
    val label = if (radiant) "焕彩" else QualityOrder.shortLabel(quality, radiant = false)
    val fg = when {
        radiant -> tokens.purple
        quality == Quality.GOLD -> tokens.gold
        quality == Quality.PURPLE -> tokens.purple
        else -> tokens.muted
    }
    Box(
        Modifier
            .height(17.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (tokens.dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.84f))
            .border(1.dp, fg.copy(alpha = if (tokens.dark) 0.36f else 0.30f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = fg, lineHeight = 9.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeciesDetailSheet(
    species: Species,
    recordCount: Int,
    radiantCount: Int,
    onClose: () -> Unit,
) {
    val harvest = ServiceLocator.harvest
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var records by remember { mutableStateOf<List<io.github.kouseki224.petitdiary.data.HarvestEventEntity>>(emptyList()) }
    var showRecords by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(false) }
    var radiantShots by remember(species.id) { mutableStateOf<List<RadiantShot>>(emptyList()) }
    var shotsLoading by remember(species.id) { mutableStateOf(false) }
    var viewerShot by remember { mutableStateOf<RadiantShot?>(null) }
    var editingShot by remember { mutableStateOf<RadiantShot?>(null) }
    var showUploadShot by remember { mutableStateOf(false) }
    var shotReload by remember { mutableStateOf(0) }
    var recordReload by remember { mutableStateOf(0) }
    var pendingDeleteEvent by remember { mutableStateOf<io.github.kouseki224.petitdiary.data.HarvestEventEntity?>(null) }
    LaunchedEffect(species.id, recordCount, radiantCount, shotReload, recordReload) {
        records = harvest.eventsBySpecies(species.id)
    }
    LaunchedEffect(species.id, radiantCount, shotReload) {
        shotsLoading = true
        radiantShots = withContext(Dispatchers.IO) {
            RadiantSupport.loadShots(context, species.id, species.name)
        }
        shotsLoading = false
    }

    if (showManual) {
        RecordSheet(
            existing = null,
            initialSpecies = species,
            onDismiss = { showManual = false },
            onSave = { sp, name, category, quality, quantity, isRadiant, extra ->
                showManual = false
                scope.launch {
                    saveManualRecordWithExtra(
                        context = context,
                        harvest = harvest,
                        species = sp,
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

    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val bento = style == UiStyle.BENTO
    val quality = species.quality?.takeIf { it.isNotBlank() } ?: Quality.UNKNOWN
    val confirmedRecords = records.filter { it.status == EventStatus.CONFIRMED }
    val lastAt = confirmedRecords.firstOrNull()?.capturedAt
    val artTint = when {
        !bento -> tokens.primarySoft
        species.category == Category.FISH -> tokens.mintSoft
        species.category == Category.INSECT -> tokens.butterSoft
        else -> tokens.accentSoft
    }
    val tileColors = if (bento) {
        listOf(tokens.mintSoft, tokens.skySoft, tokens.butterSoft)
    } else {
        listOf(tokens.primarySoft, tokens.butterSoft, tokens.lilacSoft)
    }
    val actionShape = if (bento) RoundedCornerShape(14.dp) else RoundedCornerShape(50)
    val hasRadiant = radiantCount > 0
    val qualityBg: Color = when (quality) {
        Quality.GOLD -> tokens.goldSoft
        Quality.PURPLE -> tokens.purpleSoft
        else -> tokens.surface2
    }

    if (!showManual) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = MaterialTheme.colorScheme.surface,
        sheetState = sheetState,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 34.dp, height = 4.dp)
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
                .padding(bottom = 28.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    Modifier
                        .size(28.dp)
                        .pressClickable(pressedScale = 0.9f, onClick = onClose)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, tokens.line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Close, null, Modifier.size(12.dp), tint = tokens.muted)
                }
            }
            if (hasRadiant) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft)))
                        .border(1.dp, tokens.purple.copy(alpha = 0.20f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Sparkle, null, Modifier.size(13.dp), tint = tokens.purple)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "本种有 $radiantCount 次焕彩记录，已计入背包",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.purple,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (bento) {
                    Box(
                        Modifier
                            .size(82.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(if (hasRadiant) Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft)) else Brush.linearGradient(listOf(artTint, artTint))),
                        contentAlignment = Alignment.Center,
                    ) {
                        CatalogIcon(species.iconPath, 72.dp, bare = true)
                    }
                } else {
                    Box(Modifier.size(82.dp), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .insetDashedBorder(
                                    color = tokens.primary.copy(alpha = 0.42f),
                                    cornerRadius = 41.dp,
                                    strokeWidth = 1.2.dp,
                                    inset = 1.dp,
                                    dash = 4.dp,
                                    gap = 4.dp,
                                ),
                        )
                        Box(
                            Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(if (hasRadiant) Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft)) else Brush.linearGradient(listOf(artTint, artTint))),
                            contentAlignment = Alignment.Center,
                        ) {
                            CatalogIcon(species.iconPath, 66.dp, bare = true)
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val no = species.id.takeLast(3).padStart(3, '0')
                    Text(
                        if (bento) "NO. $no" else "SPECIMEN No.$no",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.primary,
                        letterSpacing = 0.9.sp,
                    )
                    Spacer(Modifier.height(1.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            species.name,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = tokens.titleFont,
                            color = tokens.ink,
                            lineHeight = 26.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(5.dp))
                        SheetQualityTag(quality, radiant = hasRadiant)
                    }
                    Spacer(Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        SheetTag(Category.label(species.category))
                        SheetTag(species.location ?: "产地未知")
                        SheetTag(species.season ?: "全年")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BagStatTile(
                    label = "累计入囊",
                    value = "×$recordCount 只",
                    bgColor = tileColors[0],
                    modifier = Modifier.weight(1f),
                )
                BagStatTile(
                    label = if (hasRadiant) "最高品质" else "固定品质",
                    value = if (hasRadiant) "焕彩" else Quality.label(quality),
                    bgColor = if (hasRadiant) tokens.purpleSoft else qualityBg,
                    valueColor = if (hasRadiant) tokens.purple else qualityColor(quality),
                    modifier = Modifier.weight(1f),
                )
                BagStatTile(
                    label = "焕彩记录",
                    value = if (hasRadiant) "×$radiantCount 次" else "暂无",
                    bgBrush = Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft)),
                    valueColor = if (hasRadiant) tokens.purple else tokens.muted,
                    sparkle = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "每个物种的基础品质固定；任意物种捕获时都有概率出现焕彩，焕彩视为最高品质展示。",
                fontSize = 9.sp,
                lineHeight = 14.sp,
                color = tokens.muted,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            Spacer(Modifier.height(10.dp))
            RadiantMemorySection(
                species = species,
                recordCount = recordCount,
                radiantCount = radiantCount,
                confirmedRecords = confirmedRecords,
                shots = radiantShots,
                loading = shotsLoading,
                onOpenShot = { viewerShot = it },
                onUploadShot = { showUploadShot = true },
            )
            if (confirmedRecords.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp).padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("最近记录", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                    Spacer(Modifier.weight(1f))
                    Text("共 $recordCount 条", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    confirmedRecords.take(3).forEach { event ->
                        BackpackRecordRow(event, quality, tokens, onDelete = { pendingDeleteEvent = event })
                    }
                }
            }
            Spacer(Modifier.height(11.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(
                    Modifier
                        .weight(1.4f)
                        .height(42.dp)
                        .pressClickable(pressedScale = 0.97f) { showManual = true }
                        .clip(actionShape)
                        .background(tokens.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Edit, null, Modifier.size(14.dp), tint = tokens.onPrimary)
                        Spacer(Modifier.width(5.dp))
                        Text("手动补记一条", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(42.dp)
                        .pressClickable(enabled = confirmedRecords.isNotEmpty(), pressedScale = 0.97f) { showRecords = true }
                        .clip(actionShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, tokens.line, actionShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (confirmedRecords.isEmpty()) "暂无记录" else "全部记录 ×$recordCount",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (confirmedRecords.isNotEmpty()) tokens.ink else tokens.muted.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
    }

    if (showRecords) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showRecords = false },
            title = { Text("「${species.name}」的记录", fontWeight = FontWeight.W800) },
            text = {
                Column {
                    confirmedRecords.take(40).forEach { e ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                TimeUtil.dateTime(e.capturedAt),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (e.isRadiant) {
                                Spacer(Modifier.size(6.dp))
                                RadiantBadge()
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "×${e.quantity}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.W700,
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .pressClickable(pressedScale = 0.9f) {
                                        showRecords = false
                                        pendingDeleteEvent = e
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    AppIcons.Trash,
                                    "删除记录",
                                    Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    if (confirmedRecords.isEmpty()) {
                        Text("没有记录", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showRecords = false }) { Text("好的") }
            },
        )
    }
    pendingDeleteEvent?.let { event ->
        val linkedShot = eventLinkedShotUri(event) != null
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDeleteEvent = null },
            title = { Text("删除这条记录？", fontWeight = FontWeight.W800) },
            text = {
                Text(
                    "将从当前档案删除「${event.nameSnapshot}」×${event.quantity.coerceAtLeast(1)} 的这条记录，背包与统计会同步更新。" +
                        if (linkedShot) " 关联的焕彩留影会保留在留影区，可随后单独删除。" else "",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        val target = event
                        pendingDeleteEvent = null
                        scope.launch {
                            runCatching { harvest.deleteEvent(target.id) }
                                .onSuccess {
                                    recordReload++
                                    shotReload++
                                    Toast.makeText(context, "已删除记录", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure {
                                    Toast.makeText(context, "删除失败：${it.message ?: "请重试"}", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                ) { Text("确认删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingDeleteEvent = null }) { Text("取消") }
            },
        )
    }
    viewerShot?.let { shot ->
        RadiantShotViewer(
            species = species,
            shot = shot,
            recordCount = recordCount,
            radiantCount = radiantCount,
            confirmedRecords = confirmedRecords,
            onDismiss = { viewerShot = null },
            onEdit = {
                viewerShot = null
                editingShot = shot
            },
        )
    }
    editingShot?.let { shot ->
        RadiantShotEditSheet(
            species = species,
            shot = shot,
            records = confirmedRecords,
            onDismiss = { editingShot = null },
            onSaved = {
                editingShot = null
                shotReload++
            },
            onDeleted = {
                editingShot = null
                shotReload++
            },
        )
    }
    if (showUploadShot) {
        RadiantShotUploadSheet(
            species = species,
            records = confirmedRecords,
            onDismiss = { showUploadShot = false },
            onSaved = {
                showUploadShot = false
                shotReload++
            },
        )
    }
}

@Composable
private fun BagStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    bgColor: Color? = null,
    bgBrush: Brush? = null,
    valueColor: Color = LocalDiaryTokens.current.ink,
    sparkle: Boolean = false,
) {
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    Column(
        modifier
            .clip(shape)
            .then(
                when {
                    bgBrush != null -> Modifier.background(bgBrush, shape)
                    else -> Modifier.background(bgColor ?: tokens.surface2, shape)
                }
            )
            .border(1.dp, tokens.line.copy(alpha = 0.6f), shape)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (sparkle) {
                Icon(AppIcons.Sparkle, null, Modifier.size(9.dp), tint = tokens.purple)
                Spacer(Modifier.width(2.dp))
            }
            Text(label, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = tokens.muted, maxLines = 1)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor,
            fontFamily = tokens.numberFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BackpackRecordRow(
    event: io.github.kouseki224.petitdiary.data.HarvestEventEntity,
    quality: String,
    tokens: io.github.kouseki224.petitdiary.ui.theme.DiaryTokens,
    onDelete: () -> Unit,
) {
    val shape = tileShape()
    val radiant = event.isRadiant
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.surface2)
            .border(1.dp, tokens.line.copy(alpha = 0.65f), shape)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (radiant) tokens.purple else qualityColor(quality)))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (radiant) {
                    RadiantRecordBadge()
                } else {
                    Text(
                        QualityOrder.shortLabel(quality, radiant = false).let { if (it == "?") "未知" else it },
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.ink,
                    )
                }
            }
            Spacer(Modifier.height(1.dp))
            Text(
                "${formatRecentRecord(event.capturedAt)} · 当前档案",
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.muted,
            )
        }
        Text(
            "+${event.quantity.coerceAtLeast(1)}",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = tokens.numberFont,
            color = tokens.primary,
        )
        Spacer(Modifier.width(4.dp))
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .pressClickable(pressedScale = 0.88f, onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Trash,
                "删除记录",
                Modifier.size(13.dp),
                tint = tokens.muted.copy(alpha = 0.78f),
            )
        }
    }
}

@Composable
private fun SheetTag(text: String) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, tokens.line, RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(text, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
    }
}

@Composable
private fun SheetQualityTag(quality: String, radiant: Boolean = false) {
    val tokens = LocalDiaryTokens.current
    val color = if (radiant) tokens.purple else qualityColor(quality)
    val label = if (radiant) "焕彩" else QualityOrder.shortLabel(quality, radiant = false).let { if (it == "?") "未知" else it }
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.32f), RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = color)
    }
}

private fun formatRecentRecord(ts: Long?): String {
    if (ts == null) return "暂无"
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = ts }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return if (sameDay) "今天 ${TimeUtil.time(ts)}"
    else SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(ts))
}
