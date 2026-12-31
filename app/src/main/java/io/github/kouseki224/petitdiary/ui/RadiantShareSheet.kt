package io.github.kouseki224.petitdiary.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.RadiantQuote
import io.github.kouseki224.petitdiary.util.RadiantShareSupport
import io.github.kouseki224.petitdiary.util.RadiantShot
import io.github.kouseki224.petitdiary.util.RadiantSupport
import io.github.kouseki224.petitdiary.util.toRadiantCardPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RadiantShareSheet(
    species: Species,
    radiantCount: Int,
    lastCapturedAt: Long,
    onDismiss: () -> Unit,
    onOpenDetail: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = LocalDiaryTokens.current
    val palette = remember(tokens) { tokens.toRadiantCardPalette() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var style by remember { mutableStateOf("card") }
    var hideUid by remember { mutableStateOf(true) }
    var shots by remember(species.id) { mutableStateOf<List<RadiantShot>>(emptyList()) }
    var shotsLoading by remember(species.id) { mutableStateOf(true) }
    val shotBitmapState = remember(species.id) { mutableStateOf<Bitmap?>(null) }
    var shotBitmap by shotBitmapState
    var quote by remember(species.id) { mutableStateOf(RadiantQuote.fallback(species.name)) }
    var sharing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val activeRenders = remember(species.id) { java.util.concurrent.atomic.AtomicInteger(0) }
    val disposed = remember(species.id) { java.util.concurrent.atomic.AtomicBoolean(false) }
    fun releaseRender() {
        if (activeRenders.decrementAndGet() == 0 && disposed.get()) {
            val bmp = shotBitmapState.value
            shotBitmapState.value = null
            if (bmp != null && !bmp.isRecycled) runCatching { bmp.recycle() }
        }
    }
    DisposableEffect(species.id) {
        onDispose {
            disposed.set(true)
            if (activeRenders.get() == 0) {
                val bmp = shotBitmapState.value
                shotBitmapState.value = null
                if (bmp != null && !bmp.isRecycled) runCatching { bmp.recycle() }
            }
        }
    }

    LaunchedEffect(species.id) {
        shotsLoading = true
        val loaded = withContext(Dispatchers.IO) {
            val list = runCatching { RadiantSupport.loadShots(context, species.id, species.name) }.getOrDefault(emptyList())
            val first = list.firstOrNull()
            val bmp = first?.let { RadiantShareSupport.loadBitmap(context, it.uri, 1600) }
            val loadedQuote = loadRadiantQuote(species)
            Triple(list, bmp, loadedQuote)
        }
        shots = loaded.first
        shotBitmapState.value?.let { old -> if (!old.isRecycled) runCatching { old.recycle() } }
        shotBitmapState.value = loaded.second
        quote = loaded.third
        shotsLoading = false
    }

    val photoAvailable = shots.isNotEmpty() && shotBitmap != null
    LaunchedEffect(shotsLoading, photoAvailable) {
        if (!shotsLoading && !photoAvailable) style = "card"
    }
    val displayAt = remember(shots, lastCapturedAt) {
        shots.firstOrNull()?.capturedAt ?: lastCapturedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
    }

    fun prepareShareBitmap(
        styleNow: String,
        hideNow: Boolean,
        shot: Bitmap?,
        ts: Long,
        quoteText: String,
    ): Bitmap? {
        return if (styleNow == "photo" && shot != null) {
            RadiantShareSupport.renderPhoto(shot, hideNow)
        } else {
            RadiantShareSupport.renderCard(
                context = context,
                species = species,
                shot = shot,
                capturedAt = ts,
                hideUid = hideNow,
                palette = palette,
                quote = quoteText,
            )
        }
    }

    fun shareNow() {
        if (sharing) return
        sharing = true
        val styleNow = style
        val hideNow = hideUid
        val shot = shotBitmap
        val ts = displayAt
        val quoteNow = quote
        activeRenders.incrementAndGet()
        scope.launch {
            val uri = try {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val generated = prepareShareBitmap(styleNow, hideNow, shot, ts, quoteNow) ?: return@withContext null
                        try {
                            RadiantShareSupport.writeTempShareFile(context, generated)
                        } finally {
                            runCatching { generated.recycle() }
                        }
                    }
                }.getOrNull()
            } finally {
                sharing = false
                releaseRender()
            }
            if (uri != null) {
                RadiantShareSupport.shareImage(context, uri, RadiantShareSupport.shareText(species), "分享焕彩收藏")
            } else {
                Toast.makeText(context, "分享图生成失败，请重试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun saveNow() {
        if (saving) return
        saving = true
        val styleNow = style
        val hideNow = hideUid
        val shot = shotBitmap
        val ts = displayAt
        val quoteNow = quote
        activeRenders.incrementAndGet()
        scope.launch {
            val ok = try {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val generated = prepareShareBitmap(styleNow, hideNow, shot, ts, quoteNow) ?: return@withContext false
                        try {
                            RadiantShareSupport.saveToGallery(context, generated, species.name)
                        } finally {
                            runCatching { generated.recycle() }
                        }
                    }
                }.getOrDefault(false)
            } finally {
                saving = false
                releaseRender()
            }
            Toast.makeText(
                context,
                if (ok) "已保存到相册 Pictures/种星日记" else "保存失败，请重试",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun copyTextNow() {
        val text = RadiantShareSupport.shareText(species)
        val cm = context.getSystemService(ClipboardManager::class.java)
        runCatching {
            cm.setPrimaryClip(ClipData.newPlainText("焕彩收藏", text))
        }.onSuccess {
            Toast.makeText(context, "文案已复制", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, "复制失败，请重试", Toast.LENGTH_SHORT).show()
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!sharing && !saving) onDismiss() },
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
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 2.dp, bottom = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "分享焕彩收藏",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = tokens.titleFont,
                        color = tokens.ink,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${species.name} · 焕彩 ×$radiantCount",
                        fontSize = 10.sp,
                        color = tokens.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier
                        .size(28.dp)
                        .pressClickable(pressedScale = 0.92f, onClick = { if (!sharing && !saving) onDismiss() })
                        .clip(CircleShape)
                        .background(tokens.surface2)
                        .border(1.dp, tokens.line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Close, null, Modifier.size(13.dp), tint = tokens.muted)
                }
            }
            Spacer(Modifier.height(10.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(pillShape())
                    .background(tokens.surface2)
                    .border(1.dp, tokens.line, pillShape())
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val options = listOf("card" to "收藏卡", "photo" to "留影原图")
                options.forEach { (key, label) ->
                    val selected = style == key
                    val enabled = key == "card" || (photoAvailable && !shotsLoading)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(34.dp)
                            .pressClickable(pressedScale = 0.97f) {
                                if (key == "card") {
                                    style = "card"
                                } else if (photoAvailable) {
                                    style = "photo"
                                } else {
                                    Toast.makeText(context, "这只物种还没有可用的焕彩留影，先分享收藏卡吧", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .then(
                                if (selected) Modifier
                                    .shadow(2.dp, pillShape(), ambientColor = tokens.ink.copy(alpha = 0.10f), spotColor = tokens.ink.copy(alpha = 0.10f))
                                    .clip(pillShape())
                                    .background(tokens.surface)
                                    .border(1.dp, tokens.purple.copy(alpha = 0.24f), pillShape())
                                else Modifier,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (key == "card") AppIcons.Sparkle else AppIcons.Grid,
                                null,
                                Modifier.size(12.dp),
                                tint = if (selected) tokens.purple else if (enabled) tokens.muted else tokens.muted.copy(alpha = 0.45f),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                label,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (selected) tokens.ink else if (enabled) tokens.muted else tokens.muted.copy(alpha = 0.55f),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            if (style == "card") {
                RadiantCollectibleCard(
                    species = species,
                    screenshot = shotBitmap,
                    capturedAt = displayAt,
                    maskUid = hideUid,
                    quote = quote,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF1C4F5A))
                        .border(1.dp, tokens.purple.copy(alpha = 0.24f), RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = shotBitmap
                    if (bmp != null) {
                        ShotPreviewCanvas(
                            bitmap = bmp,
                            maskUid = hideUid,
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        Text(
                            if (shotsLoading) "正在读取留影…" else "这只物种还没有可用的留影",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                    Row(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(9.dp)
                            .clip(pillShape())
                            .background(Color(0xAA0A1418))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.Star, null, Modifier.size(10.dp), tint = Color(0xFFFFD166))
                        Spacer(Modifier.width(3.dp))
                        Text("留影原图", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(tileShape())
                    .background(tokens.surface2)
                    .border(1.dp, tokens.line, tileShape())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tokens.surface)
                        .border(1.dp, tokens.line, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Shield, null, Modifier.size(15.dp), tint = tokens.primary)
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text("隐藏 UID 与档案名", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                    Spacer(Modifier.height(1.dp))
                    Text(
                        if (style == "card") "分享图右下角用「✦ 种星日记」品牌胶囊遮挡 UID，收藏卡不展示档案名"
                        else "留影原图右下角用「✦ 种星日记」品牌胶囊遮挡 UID",
                        fontSize = 8.5.sp,
                        lineHeight = 12.sp,
                        color = tokens.muted,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = hideUid,
                    onCheckedChange = { hideUid = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.onPrimary,
                        checkedTrackColor = tokens.primary,
                        checkedBorderColor = tokens.primary,
                        uncheckedThumbColor = tokens.surface,
                        uncheckedTrackColor = tokens.line,
                        uncheckedBorderColor = tokens.line,
                    ),
                )
            }
            Spacer(Modifier.height(10.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .pressClickable(enabled = !sharing && !saving, pressedScale = 0.97f) { shareNow() }
                    .clip(buttonShape())
                    .background(if (sharing || saving) tokens.line else tokens.primary),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Share, null, Modifier.size(15.dp), tint = tokens.onPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (sharing) "正在生成分享图…" else "分享给好友",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.onPrimary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .pressClickable(enabled = !sharing && !saving, pressedScale = 0.97f) { saveNow() }
                        .clip(buttonShape())
                        .background(tokens.surface2)
                        .border(1.dp, tokens.line, buttonShape()),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Download, null, Modifier.size(14.dp), tint = tokens.ink)
                        Spacer(Modifier.width(5.dp))
                        Text(if (saving) "保存中…" else "保存图片", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .pressClickable(enabled = !sharing && !saving, pressedScale = 0.97f) { copyTextNow() }
                        .clip(buttonShape())
                        .background(tokens.surface2)
                        .border(1.dp, tokens.line, buttonShape()),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Edit, null, Modifier.size(14.dp), tint = tokens.ink)
                        Spacer(Modifier.width(5.dp))
                        Text("复制文案", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(
                Modifier.fillMaxWidth().pressClickable(pressedScale = 0.98f, onClick = onOpenDetail),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("查看物种详情与全部留影", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tokens.primary)
                Spacer(Modifier.width(2.dp))
                Icon(AppIcons.Chev, null, Modifier.size(11.dp), tint = tokens.primary)
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Shield, null, Modifier.size(11.dp), tint = tokens.muted)
                Spacer(Modifier.width(4.dp))
                Text("分享图只在本机生成，不会上传到服务器", fontSize = 8.sp, color = tokens.muted)
            }
        }
    }
}

private suspend fun loadRadiantQuote(species: Species): String {
    val fallback = RadiantQuote.fallback(species.name)
    return runCatching {
        val events = ServiceLocator.harvest.eventsBySpecies(species.id).filter { it.isRadiant }
        for (event in events) {
            val ev = event.evidenceJson?.let { runCatching { JSONObject(it) }.getOrNull() } ?: continue
            val stored = ev.optString("quote", "")
            if (stored.isNotBlank()) return@runCatching stored
            val arr = ev.optJSONArray("texts") ?: continue
            val lines = buildList {
                for (i in 0 until arr.length()) {
                    val line = arr.optString(i, "").trim()
                    if (line.isNotEmpty()) add(line)
                }
            }
            if (lines.isEmpty()) continue
            val recognizedRaw = ev.optString("recognizedName", "").takeIf { it.isNotBlank() }
            val recognized = recognizedRaw?.takeIf { rec ->
                rec == species.name || ServiceLocator.catalog.exactMatch(rec)?.id == species.id
            }
            val fromOcr = RadiantQuote.fromOcr(species.name, lines, recognized)
            if (fromOcr != null) return@runCatching fromOcr
        }
        fallback
    }.getOrDefault(fallback)
}
