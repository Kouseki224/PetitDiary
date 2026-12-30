package io.github.kouseki224.petitdiary.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.LocalUiStyle
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.util.RadiantShareSupport
import io.github.kouseki224.petitdiary.util.radiantAccent
import io.github.kouseki224.petitdiary.util.toRadiantCardPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatRadiantShareTime(ts: Long, pattern: String = "M月d日 HH:mm"): String {
    if (ts <= 0L) return "—"
    return SimpleDateFormat(pattern, Locale.CHINA).format(Date(ts))
}

@Composable
internal fun ShotPreviewCanvas(
    bitmap: Bitmap,
    maskUid: Boolean,
    modifier: Modifier = Modifier,
) {
    val rendered by produceState<Bitmap?>(initialValue = null, bitmap, maskUid) {
        value = withContext(Dispatchers.Default) {
            if (!maskUid) {
                bitmap
            } else {
                runCatching { RadiantShareSupport.renderPhoto(bitmap, true) }.getOrNull()
            }
        }
    }
    DisposableEffect(rendered) {
        val bmp = rendered
        onDispose {
            if (bmp != null && bmp !== bitmap && !bmp.isRecycled) runCatching { bmp.recycle() }
        }
    }
    val bmp = rendered ?: bitmap
    val image = remember(bmp) { bmp.asImageBitmap() }
    Box(modifier.clipToBounds().background(Color(0xFF123542))) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().blur(22.dp),
        )
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(listOf(Color(0x4D0A202C), Color(0x0F081A26), Color(0x5C061622)))),
        )
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Composable
internal fun RadiantCollectibleCard(
    species: Species,
    screenshot: Bitmap?,
    capturedAt: Long,
    maskUid: Boolean,
    modifier: Modifier = Modifier,
    quote: String? = null,
) {
    val context = LocalContext.current
    val tokens = LocalDiaryTokens.current
    val style = LocalUiStyle.current
    val palette = remember(tokens) { tokens.toRadiantCardPalette() }
    val card by produceState<Bitmap?>(
        initialValue = null,
        species,
        screenshot,
        capturedAt,
        maskUid,
        palette,
        quote,
    ) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                RadiantShareSupport.renderCard(
                    context = context,
                    species = species,
                    shot = screenshot,
                    capturedAt = capturedAt,
                    hideUid = maskUid,
                    palette = palette,
                    quote = quote,
                    targetWidth = 1080,
                )
            }.getOrNull()
        }
    }
    DisposableEffect(card) {
        val bmp = card
        onDispose {
            if (bmp != null && !bmp.isRecycled) runCatching { bmp.recycle() }
        }
    }
    val accent = Color(radiantAccent(species.quality, tokens.dark).accent)
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
        val outerRadius: Dp = maxWidth * 0.054f
        val shape = if (style == UiStyle.BENTO) {
            RoundedCornerShape(outerRadius)
        } else {
            RoundedCornerShape(
                topStart = outerRadius * (4.4f / 5.4f),
                topEnd = outerRadius * (4.4f / 5.4f),
                bottomEnd = outerRadius * (4.4f / 5.4f),
                bottomStart = maxWidth * 0.015f,
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .shadow(
                    elevation = 8.dp,
                    shape = shape,
                    ambientColor = accent.copy(alpha = 0.16f),
                    spotColor = accent.copy(alpha = 0.16f),
                ),
        ) {
            val bmp = card
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "${species.name} 焕彩收藏卡",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize().background(tokens.surface))
            }
        }
    }
}
