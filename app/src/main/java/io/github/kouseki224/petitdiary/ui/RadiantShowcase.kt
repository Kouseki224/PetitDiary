package io.github.kouseki224.petitdiary.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.HarvestEventEntity
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.CatalogIcon
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.pillShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.RadiantShot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ShotLoad(val loading: Boolean, val bitmap: ImageBitmap?)

@Composable
private fun rememberShotLoad(uri: String, maxDim: Int): ShotLoad {
    val context = LocalContext.current
    val state by produceState(ShotLoad(true, null), uri, maxDim) {
        value = ShotLoad(true, null)
        val bmp = withContext(Dispatchers.IO) { decodeShotBitmap(context, uri, maxDim) }
        value = ShotLoad(false, bmp)
    }
    return state
}

private fun decodeShotBitmap(context: Context, uri: String, maxDim: Int): ImageBitmap? {
    return runCatching {
        val parsed = Uri.parse(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return@runCatching null
        var sample = 1
        while (w / (sample * 2) >= maxDim || h / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(parsed)?.use {
            BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap()
        }
    }.getOrNull()
}

private fun formatShotTime(ts: Long?, pattern: String = "M月d日 HH:mm"): String {
    if (ts == null || ts <= 0L) return "—"
    return SimpleDateFormat(pattern, Locale.CHINA).format(Date(ts))
}

@Composable
internal fun RadiantMemorySection(
    species: Species,
    recordCount: Int,
    radiantCount: Int,
    confirmedRecords: List<HarvestEventEntity>,
    shots: List<RadiantShot>,
    loading: Boolean,
    onOpenShot: (RadiantShot) -> Unit,
    onUploadShot: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val radiantEvents = remember(confirmedRecords) { confirmedRecords.filter { it.isRadiant } }
    val firstRadiantAt = remember(radiantEvents) { radiantEvents.minOfOrNull { it.capturedAt } }
    val lastRadiantAt = remember(radiantEvents) { radiantEvents.maxOfOrNull { it.capturedAt } }
    val firstCapturedAt = remember(confirmedRecords) { confirmedRecords.minOfOrNull { it.capturedAt } }
    val lastCapturedAt = remember(confirmedRecords) { confirmedRecords.maxOfOrNull { it.capturedAt } }
    val quality = species.quality?.takeIf { it.isNotBlank() } ?: Quality.UNKNOWN

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Sparkle, null, Modifier.size(13.dp), tint = tokens.purple)
            Spacer(Modifier.width(4.dp))
            Text("焕彩留影", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    loading -> "正在整理…"
                    shots.isNotEmpty() -> "共 ${shots.size} 张 · 点开可查看"
                    else -> "还没有留影"
                },
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.muted,
            )
            Spacer(Modifier.width(6.dp))
            Row(
                Modifier
                    .pressClickable(pressedScale = 0.94f, onClick = onUploadShot)
                    .clip(pillShape())
                    .background(tokens.primarySoft)
                    .border(1.dp, tokens.primary.copy(alpha = 0.28f), pillShape())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Upload, null, Modifier.size(10.dp), tint = tokens.primary)
                Spacer(Modifier.width(3.dp))
                Text("选择截图", fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
            }
        }
        Spacer(Modifier.height(6.dp))
        if (loading) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(tileShape())
                    .background(tokens.surface2)
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("正在整理这只物种的焕彩截图…", fontSize = 10.sp, color = tokens.muted)
            }
        } else if (shots.isEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(tileShape())
                    .background(tokens.surface2)
                    .border(1.dp, tokens.line.copy(alpha = 0.7f), tileShape())
                    .padding(horizontal = 10.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Star, null, Modifier.size(14.dp), tint = tokens.purple)
                Spacer(Modifier.width(7.dp))
                Text(
                    if (ServiceLocator.settings.radiantScreenshotEnabled) {
                        "这只物种还没有留影；点右上角「选择截图」补选自己截的图，下次焕彩出现时也会自动留影"
                    } else {
                        "还没有留影；点右上角「选择截图」补选，或到设置开启「焕彩截图」后自动留影"
                    },
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    color = tokens.muted,
                )
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shots, key = { it.uri }) { shot ->
                    RadiantShotCard(shot = shot, onClick = { onOpenShot(shot) })
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("详细信息", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            Spacer(Modifier.weight(1f))
            Text("可截图分享", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
        }
        Spacer(Modifier.height(6.dp))
        val info = listOf(
            "图鉴编号" to "NO. ${species.id.takeLast(3).padStart(3, '0')}",
            "类别" to Category.label(species.category),
            "固定品质" to Quality.label(quality),
            "产地" to (species.location ?: "未知"),
            "季节" to (species.season ?: "未知"),
            "出现时间" to (species.time ?: "未知"),
            "天气" to (species.weather ?: "未知"),
            "图鉴系列" to (species.collection ?: "默认图鉴"),
            "累计入囊" to "×$recordCount 只",
            "焕彩次数" to "×$radiantCount 次",
            "首次捕获" to formatShotTime(firstCapturedAt, "yyyy年M月d日 HH:mm"),
            "最近捕获" to formatShotTime(lastCapturedAt, "yyyy年M月d日 HH:mm"),
            "首次焕彩" to formatShotTime(firstRadiantAt, "yyyy年M月d日 HH:mm"),
            "最近焕彩" to formatShotTime(lastRadiantAt, "yyyy年M月d日 HH:mm"),
        )
        info.chunked(2).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowItems.forEach { (label, value) ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.surface2)
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                    ) {
                        Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
                        Spacer(Modifier.height(1.dp))
                        Text(
                            value,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun RadiantShotCard(shot: RadiantShot, onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    val shape = RoundedCornerShape(16.dp)
    val load = rememberShotLoad(shot.uri, 360)
    Column(
        Modifier.width(118.dp).pressClickable(pressedScale = 0.95f, onClick = onClick),
    ) {
        Box(
            Modifier
                .width(118.dp)
                .height(160.dp)
                .clip(shape)
                .background(tokens.surface2)
                .border(1.5.dp, tokens.purple.copy(alpha = 0.28f), shape),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = load.bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "焕彩留影",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(
                    if (load.loading) "读取中…" else "截图不可用",
                    fontSize = 9.sp,
                    color = tokens.muted,
                )
            }
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(pillShape())
                    .background(Color(0x990A1512))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Sparkle, null, Modifier.size(8.dp), tint = Color(0xFFFFD166))
                Spacer(Modifier.width(2.dp))
                Text("留影", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            formatShotTime(shot.capturedAt, "M月d日 HH:mm"),
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            color = tokens.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun RadiantShotViewer(
    species: Species,
    shot: RadiantShot,
    recordCount: Int,
    radiantCount: Int,
    confirmedRecords: List<HarvestEventEntity>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit = {},
) {
    val context = LocalContext.current
    val tokens = LocalDiaryTokens.current
    val load = rememberShotLoad(shot.uri, 1600)
    val radiantEvents = remember(confirmedRecords) { confirmedRecords.filter { it.isRadiant } }
    val firstRadiantAt = remember(radiantEvents) { radiantEvents.minOfOrNull { it.capturedAt } }
    val lastRadiantAt = remember(radiantEvents) { radiantEvents.maxOfOrNull { it.capturedAt } }
    val quality = species.quality?.takeIf { it.isNotBlank() } ?: Quality.UNKNOWN

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xF20A1512))) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier
                            .clip(pillShape())
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), pillShape())
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.Sparkle, null, Modifier.size(12.dp), tint = Color(0xFFFFD166))
                        Spacer(Modifier.width(4.dp))
                        Text("焕彩留影 · ${formatShotTime(shot.capturedAt, "M月d日 HH:mm")}", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier
                            .pressClickable(pressedScale = 0.94f, onClick = onEdit)
                            .clip(pillShape())
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), pillShape())
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.Edit, null, Modifier.size(12.dp), tint = Color.White)
                        Spacer(Modifier.width(4.dp))
                        Text("编辑", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(32.dp)
                            .pressClickable(pressedScale = 0.92f, onClick = onDismiss)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AppIcons.Close, null, Modifier.size(13.dp), tint = Color.White)
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = load.bitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "焕彩截图",
                            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Text(
                            if (load.loading) "正在读取截图…" else "截图已被清理或无法读取",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                        .background(tokens.surface)
                        .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(17.dp))
                                .background(Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft, tokens.skySoft))),
                            contentAlignment = Alignment.Center,
                        ) {
                            CatalogIcon(species.iconPath, 46.dp, bare = true)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    species.name,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = tokens.titleFont,
                                    color = tokens.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(Modifier.width(6.dp))
                                Row(
                                    Modifier
                                        .clip(pillShape())
                                        .background(Brush.linearGradient(listOf(tokens.pinkSoft, tokens.lilacSoft)))
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(AppIcons.Sparkle, null, Modifier.size(9.dp), tint = tokens.purple)
                                    Spacer(Modifier.width(3.dp))
                                    Text("焕彩 ×$radiantCount", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = tokens.purple)
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "${Category.label(species.category)} · ${species.location ?: "产地未知"} · ${species.season ?: "全年"} · ${Quality.label(quality)}品质",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ViewerStat("累计入囊", "×$recordCount 只", Modifier.weight(1f))
                        ViewerStat("首次焕彩", formatShotTime(firstRadiantAt, "M月d日 HH:mm"), Modifier.weight(1f))
                        ViewerStat("最近焕彩", formatShotTime(lastRadiantAt, "M月d日 HH:mm"), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ViewerStat("出现时间", species.time ?: "未知", Modifier.weight(1f))
                        ViewerStat("天气", species.weather ?: "未知", Modifier.weight(1f))
                        ViewerStat("图鉴编号", "NO. ${species.id.takeLast(3).padStart(3, '0')}", Modifier.weight(1f))
                    }
                    val boundEvent = remember(shot, confirmedRecords) {
                        shot.eventId?.let { id -> confirmedRecords.firstOrNull { it.id == id } }
                            ?: confirmedRecords.firstOrNull { eventLinkedShotUri(it) == shot.uri }
                    }
                    if (boundEvent != null || shot.note.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.surface2)
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                        ) {
                            if (boundEvent != null) {
                                Text(
                                    "绑定记录：${formatShotTime(boundEvent.capturedAt, "M月d日 HH:mm")} · ×${boundEvent.quantity.coerceAtLeast(1)}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.muted,
                                )
                            }
                            if (shot.note.isNotBlank()) {
                                if (boundEvent != null) Spacer(Modifier.height(2.dp))
                                Text(
                                    "备注：${shot.note}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(44.dp)
                                .pressClickable(pressedScale = 0.97f) {
                                    shareRadiantShot(context, shot, species, recordCount, radiantCount)
                                }
                                .clip(pillShape())
                                .background(tokens.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(AppIcons.Share, null, Modifier.size(15.dp), tint = tokens.onPrimary)
                                Spacer(Modifier.width(6.dp))
                                Text("分享这张焕彩留影", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
                            }
                        }
                        Box(
                            Modifier
                                .height(44.dp)
                                .pressClickable(pressedScale = 0.97f, onClick = onDismiss)
                                .clip(pillShape())
                                .background(tokens.surface2)
                                .border(1.dp, tokens.line, pillShape())
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("关闭", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerStat(label: String, value: String, modifier: Modifier = Modifier) {
    val tokens = LocalDiaryTokens.current
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.surface2)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(label, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
        Spacer(Modifier.height(1.dp))
        Text(
            value,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun shareRadiantShot(
    context: Context,
    shot: RadiantShot,
    species: Species,
    recordCount: Int,
    radiantCount: Int,
) {
    val uri = runCatching { Uri.parse(shot.uri) }.getOrNull() ?: return
    val quality = species.quality?.takeIf { it.isNotBlank() } ?: Quality.UNKNOWN
    val text = buildString {
        append("我在种星日记里遇到了焕彩「${species.name}」！")
        append("\n")
        append("${Category.label(species.category)} · ${Quality.label(quality)}品质 · 累计入囊 ×$recordCount 只 · 焕彩 ×$radiantCount 次")
        species.location?.takeIf { it.isNotBlank() }?.let { append("\n产地：$it") }
        species.season?.takeIf { it.isNotBlank() }?.let { append(" · 季节：$it") }
        append("\n留影时间：${formatShotTime(shot.capturedAt, "yyyy年M月d日 HH:mm")}")
        append("\n#星布谷地 #种星日记")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, text)
        clipData = ClipData.newUri(context.contentResolver, "焕彩留影", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "分享焕彩留影"))
    }
}
