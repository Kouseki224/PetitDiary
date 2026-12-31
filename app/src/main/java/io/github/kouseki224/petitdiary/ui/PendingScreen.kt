package io.github.kouseki224.petitdiary.ui

import io.github.kouseki224.petitdiary.ui.components.pressClickable

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kouseki224.petitdiary.AppNav
import io.github.kouseki224.petitdiary.Screen
import io.github.kouseki224.petitdiary.data.CatalogRepository
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.EventStatus
import io.github.kouseki224.petitdiary.data.HarvestEventEntity
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.data.UiStateCache
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.AppTabBar
import io.github.kouseki224.petitdiary.ui.components.CatalogIcon
import io.github.kouseki224.petitdiary.ui.components.QualityCatalogIcon
import io.github.kouseki224.petitdiary.ui.components.DiaryCard
import io.github.kouseki224.petitdiary.ui.components.EmptyHint
import io.github.kouseki224.petitdiary.ui.components.RadiantRecordBadge
import io.github.kouseki224.petitdiary.ui.components.SquareIconButton
import io.github.kouseki224.petitdiary.ui.components.ThemeMotif
import io.github.kouseki224.petitdiary.ui.components.insetDashedBorder
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.LocalThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.LocalUiStyle
import io.github.kouseki224.petitdiary.ui.theme.ThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.heroShape
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.TimeUtil
import io.github.kouseki224.petitdiary.util.ToastText
import kotlinx.coroutines.launch
import org.json.JSONObject

private data class Candidate(val species: Species, val exact: Boolean)

private fun fallbackCatalogIcon(category: String): String = when (category) {
    Category.INSECT -> "catalog/icons/44124.webp"
    Category.SHORE -> "catalog/icons/43069.webp"
    else -> "catalog/icons/41082.webp"
}

@Composable
fun PendingScreen(nav: AppNav) {
    val harvest = ServiceLocator.harvest
    val catalog = ServiceLocator.catalog
    val scope = rememberCoroutineScope()
    val pending by UiStateCache.pendingEvents.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<HarvestEventEntity?>(null) }

    if (picking != null) {
        SpeciesPickerDialog(
            onDismiss = { picking = null },
            onPick = { species ->
                val event = picking!!
                picking = null
                scope.launch {
                    harvest.updateEvent(
                        event.copy(
                            speciesId = species.id,
                            nameSnapshot = species.name,
                            category = species.category,
                            quality = species.quality ?: Quality.UNKNOWN,
                            status = EventStatus.CONFIRMED,
                            catalogVersion = catalog.catalogVersion,
                        ),
                        origin = "pending-confirm",
                    )
                }
            },
        )
    }

    fun confirm(event: HarvestEventEntity, species: Species?) {
        scope.launch {
            harvest.updateEvent(
                if (species != null) {
                    event.copy(
                        speciesId = species.id,
                        nameSnapshot = species.name,
                        category = species.category,
                        quality = species.quality ?: Quality.UNKNOWN,
                        status = EventStatus.CONFIRMED,
                        catalogVersion = catalog.catalogVersion,
                    )
                } else {
                    event.copy(status = EventStatus.CONFIRMED)
                },
                origin = "pending-confirm",
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { AppTabBar(Screen.Home) { nav.toTab(it) } },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            val tokens = LocalDiaryTokens.current
            Column(Modifier.padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SquareIconButton(AppIcons.Back) { nav.back() }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "待确认",
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = tokens.titleFont,
                                color = tokens.ink,
                            )
                            if (pending.isNotEmpty()) {
                                Spacer(Modifier.width(7.dp))
                                Box(
                                    Modifier
                                        .clip(pillShape())
                                        .background(tokens.accentSoft)
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text("${pending.size} 条", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.accentColor)
                                }
                            }
                        }
                        Text(
                            "不确定的记录不计入历史与统计，确认后才计入",
                            fontSize = 10.sp,
                            color = tokens.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        "全部忽略",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (pending.isEmpty()) tokens.muted.copy(alpha = 0.45f) else tokens.muted,
                        modifier = Modifier
                            .pressClickable(enabled = pending.isNotEmpty(), pressedScale = 0.94f) {
                                scope.launch {
                                    pending.forEach {
                                        harvest.updateEvent(it.copy(status = EventStatus.IGNORED), origin = "pending-ignore")
                                    }
                                    pending.mapNotNull { it.sessionId }.distinct().forEach {
                                        harvest.cleanupInactiveSession(it)
                                    }
                                }
                            }
                            .clip(pillShape())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            if (pending.isEmpty()) {
                EmptyHint("没有待确认的收获", Modifier.fillMaxSize().padding(bottom = 60.dp))
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    item(key = "pending-why") {
                        val infoTint = LocalDiaryTokens.current
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(tileShape())
                                .background(infoTint.surface2)
                                .border(1.dp, infoTint.line, tileShape())
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                AppIcons.Search,
                                null,
                                Modifier.padding(top = 1.dp).size(14.dp),
                                tint = infoTint.primary,
                            )
                            Spacer(Modifier.width(7.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "为什么会有待确认？",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = infoTint.ink,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "自动识别到疑似收获弹窗或捕获对话，但文字置信度偏低、OCR 与图标判断冲突，或名称只是近似图鉴时，系统不会直接入账，而是先放到这里等你核对。待确认不会进入历史场次与统计，确认后才会归档。可在设置 → 记录与识别 → 待确认阈值调整严格程度。",
                                    fontSize = 9.5.sp,
                                    lineHeight = 14.sp,
                                    color = infoTint.muted,
                                )
                            }
                        }
                    }
                    items(pending.size) { index ->
                        val event = pending[index]
                        PendingCard(
                            event = event,
                            catalog = catalog,
                            onPickSpecies = { picking = event },
                            onConfirm = { confirm(event, it) },
                            onIgnore = {
                                scope.launch {
                                    harvest.updateEvent(event.copy(status = EventStatus.IGNORED), origin = "pending-ignore")
                                    harvest.cleanupInactiveSession(event.sessionId)
                                }
                            },
                            onDelete = {
                                scope.launch { harvest.deleteEvent(event.id) }
                            },
                        )
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }
}

private fun evidenceTexts(event: HarvestEventEntity): List<String> = runCatching {
    val arr = JSONObject(event.evidenceJson ?: "{}").optJSONArray("texts")
    if (arr == null) emptyList() else (0 until arr.length()).map { arr.optString(it) }
}.getOrDefault(emptyList())

private fun rawEvidence(event: HarvestEventEntity): String {
    val texts = evidenceTexts(event)
    if (texts.isNotEmpty()) return texts.joinToString(" / ")
    val raw = runCatching { JSONObject(event.evidenceJson ?: "{}").optString("raw") }.getOrDefault("")
    return raw.takeIf { it.isNotBlank() } ?: event.nameSnapshot
}

@Composable
private fun PendingCard(
    event: HarvestEventEntity,
    catalog: CatalogRepository,
    onPickSpecies: () -> Unit,
    onConfirm: (Species?) -> Unit,
    onIgnore: () -> Unit,
    onDelete: () -> Unit,
) {
    var candidates by remember(event.id) { mutableStateOf<List<Candidate>>(emptyList()) }
    LaunchedEffect(event.id, catalog.catalogVersion) {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<Candidate>()
        runCatching {
            val ids = JSONObject(event.evidenceJson ?: "{}").optJSONArray("candidateIds")
            if (ids != null) {
                for (i in 0 until ids.length()) {
                    val sp = catalog.byId(ids.optString(i)) ?: continue
                    if (seen.add(sp.id)) out += Candidate(sp, exact = false)
                }
            }
        }
        val queries = linkedSetOf<String>()
        event.nameSnapshot.trim().takeIf { it.length >= 2 }?.let { queries.add(it) }
        evidenceTexts(event).forEach { text ->
            queries.add(ToastText.clean(text))
            queries.add(text)
        }
        queries.map { it.trim() }.filter { it.length >= 2 }.forEach { q ->
            when (val m = catalog.matchName(q, allowShortNear = true)) {
                is CatalogRepository.MatchResult.Exact ->
                    if (seen.add(m.species.id)) out += Candidate(m.species, exact = true)
                is CatalogRepository.MatchResult.Fuzzy ->
                    if (seen.add(m.species.id)) out += Candidate(m.species, exact = false)
                is CatalogRepository.MatchResult.Ambiguous ->
                    m.candidates.forEach { s -> if (seen.add(s.id)) out += Candidate(s, exact = false) }
                CatalogRepository.MatchResult.NotFound -> {}
            }
        }
        if (out.isEmpty() && event.speciesId != null) {
            catalog.byId(event.speciesId)?.let { out += Candidate(it, exact = false) }
        }
        candidates = out.take(4)
    }

    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val accent = LocalThemeAccent.current
    val resolved = candidates.firstOrNull()?.species ?: event.speciesId?.let { catalog.byId(it) }
    val iconPath = resolved?.iconPath ?: fallbackCatalogIcon(event.category)
    val evidence = rawEvidence(event)

    DiaryCard(contentPadding = 12.dp) {
        val heroCl = heroShape()
        Box(
            Modifier
                .fillMaxWidth()
                .clip(heroCl)
                .background(Brush.linearGradient(listOf(tokens.heroStart, tokens.heroMid, tokens.heroEnd))),
        ) {
            ThemeMotif(Modifier.matchParentSize(), style = style, accent = accent)
            if (accent == ThemeAccent.MIANDUOLI) {
                Box(
                    Modifier
                        .matchParentSize()
                        .insetDashedBorder(
                            color = tokens.heroHi.copy(alpha = 0.7f),
                            cornerRadius = if (style == UiStyle.BENTO) 20.dp else 16.dp,
                            strokeWidth = 1.1.dp,
                            inset = 6.dp,
                        ),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(if (style == UiStyle.BENTO) CircleShape else RoundedCornerShape(16.dp, 16.dp, 16.dp, 6.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), if (style == UiStyle.BENTO) CircleShape else RoundedCornerShape(16.dp, 16.dp, 16.dp, 6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    CatalogIcon(iconPath, 44.dp, bare = true)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "识别提示 · 左侧中下",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.62f),
                    )
                    Text(
                        "「$evidence」",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            TimeUtil.time(event.capturedAt),
                            fontSize = 9.5.sp,
                            color = Color.White.copy(alpha = 0.62f),
                        )
                        if (event.isRadiant) {
                            Spacer(Modifier.width(6.dp))
                            RadiantRecordBadge()
                        }
                        if (resolved != null) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                Modifier
                                    .clip(pillShape())
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("候选：${resolved.name}", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (candidates.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "识别不确定，请选择正确物种",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.ink,
                )
                Spacer(Modifier.weight(1f))
                Text("点击即确认", fontSize = 9.sp, color = tokens.muted)
            }
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                candidates.forEachIndexed { i, cand ->
                    CandidateRow(cand, first = i == 0) { onConfirm(cand.species) }
                }
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(tileShape())
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Search, null, Modifier.size(15.dp), tint = tokens.muted)
                Spacer(Modifier.width(7.dp))
                Text(
                    "未匹配到图鉴条目，可直接确认或手动关联物种",
                    fontSize = 10.5.sp,
                    color = tokens.muted,
                )
            }
        }
        Spacer(Modifier.height(11.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("确认记录", primary = true, modifier = Modifier.weight(1f)) { onConfirm(resolved) }
            ActionButton("关联图鉴", primary = false, modifier = Modifier.weight(1f), onClick = onPickSpecies)
        }
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("忽略", primary = false, modifier = Modifier.weight(1f), compact = true, onClick = onIgnore)
            ActionButton("删除这条记录", primary = false, modifier = Modifier.weight(1f), danger = true, compact = true, onClick = onDelete)
        }
    }
}

@Composable
private fun CandidateRow(cand: Candidate, first: Boolean, onClick: () -> Unit) {
    val exact = cand.exact
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(pressedScale = 0.98f, onClick = onClick)
            .clip(shape)
            .background(
                when {
                    exact -> tokens.primarySoft
                    first -> tokens.primarySoft.copy(alpha = 0.5f)
                    else -> MaterialTheme.colorScheme.surface
                },
            )
            .border(BorderStroke(if (exact) 1.5.dp else 1.dp, if (exact) tokens.primary else tokens.line), shape)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QualityCatalogIcon(cand.species.iconPath, cand.species.quality, 40.dp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    cand.species.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (first) {
                    Spacer(Modifier.width(5.dp))
                    Box(
                        Modifier
                            .clip(pillShape())
                            .background(tokens.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text("推荐", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
                    }
                }
            }
            Text(
                listOfNotNull(
                    Category.label(cand.species.category),
                    cand.species.location,
                    if (exact) "精确匹配 · 点击确认" else "相似候选 · 点击确认",
                ).joinToString(" · "),
                fontSize = 9.5.sp,
                color = tokens.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .clip(pillShape())
                .background(if (exact) tokens.primary else MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            Text(
                if (exact) "精确" else "模糊",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (exact) tokens.onPrimary else tokens.muted,
            )
        }
    }
}

@Composable
private fun ActionButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val shape = buttonShape()
    val borderColor = if (danger) MaterialTheme.colorScheme.error else tokens.line
    Box(
        modifier
            .height(if (compact) 36.dp else 42.dp)
            .pressClickable(pressedScale = 0.96f, onClick = onClick)
            .clip(shape)
            .then(
                if (primary) Modifier.background(tokens.primary)
                else Modifier.border(BorderStroke(1.dp, borderColor), shape),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = if (compact) 11.sp else 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = when {
                primary -> tokens.onPrimary
                danger -> MaterialTheme.colorScheme.error
                else -> tokens.ink
            },
        )
    }
}
