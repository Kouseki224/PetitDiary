package io.github.kouseki224.petitdiary.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.ui.theme.LocalDarkTheme
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.LocalThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.LocalUiStyle
import io.github.kouseki224.petitdiary.ui.theme.ThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.ThemeMode
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.cardShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

private val themeAssetCache = LruCache<String, Bitmap>(16)

@Composable
fun ThemeAssetImage(
    accent: ThemeAccent,
    size: Dp,
    modifier: Modifier = Modifier,
    circular: Boolean = accent.isFriend,
) {
    val context = LocalContext.current
    val assetPath = accent.assetPath
    var bitmap by remember(assetPath) { mutableStateOf(themeAssetCache.get(assetPath)) }
    if (bitmap == null && assetPath.isNotBlank()) {
        LaunchedEffect(assetPath) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open(assetPath).use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
            if (loaded != null) {
                themeAssetCache.put(assetPath, loaded)
                bitmap = loaded
            }
        }
    }
    val shape = if (circular) CircleShape else RoundedCornerShape(9.dp)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = accent.label,
                modifier = Modifier.fillMaxSize().padding(if (circular) 0.dp else 1.dp),
                contentScale = if (circular) ContentScale.Crop else ContentScale.Fit,
            )
        } else {
            Box(
                Modifier.size(size * 0.42f).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            )
        }
    }
}

private val StaticAmbientPhase: State<Float> = mutableFloatStateOf(0f)

/** 首页大卡上的主题纹样：返回 State 由绘制层按系统刷新率读取，不触发整页重组。 */
@Composable
fun rememberAmbientPhase(enabled: Boolean): State<Float> {
    val staticPhase = remember { mutableFloatStateOf(0f) }
    if (!enabled) return staticPhase
    val transition = rememberInfiniteTransition(label = "ambient")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing), RepeatMode.Restart),
        label = "ambient-phase",
    )
}

@Composable
fun ThemeMotif(
    modifier: Modifier = Modifier,
    style: UiStyle = LocalUiStyle.current,
    accent: ThemeAccent = LocalThemeAccent.current,
    phase: State<Float> = StaticAmbientPhase,
) {
    val t = LocalDiaryTokens.current
    val petals = remember(t) {
        listOf(
            Triple(0.83f, 0.09f, Color.White.copy(alpha = 0.40f)),
            Triple(0.76f, 0.15f, t.heroHi.copy(alpha = 0.42f)),
            Triple(0.88f, 0.20f, Color.White.copy(alpha = 0.30f)),
            Triple(0.90f, 0.09f, t.heroHi.copy(alpha = 0.32f)),
            Triple(0.80f, 0.24f, Color.White.copy(alpha = 0.24f)),
        )
    }
    Canvas(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) {
                return@drawWithCache onDrawBehind { }
            }
            val glowCenter1 = Offset(w * 0.86f, h * 0.12f)
            val glowCenter2 = Offset(w * 0.08f, h * 0.98f)
            val glowRadius1 = w * 0.46f
            val glowRadius2 = w * 0.38f
            val glowBrush1 = Brush.radialGradient(
                colors = listOf(t.heroHi.copy(alpha = 1f), Color.Transparent),
                center = glowCenter1,
                radius = glowRadius1,
            )
            val glowBrush2 = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                center = glowCenter2,
                radius = glowRadius2,
            )
            onDrawBehind {
                val phaseValue = phase.value
                val wave = sin(phaseValue * 2.0 * Math.PI).toFloat()
                val pulse = (wave + 1f) / 2f
                drawCircle(
                    brush = glowBrush1,
                    radius = glowRadius1,
                    center = glowCenter1,
                    alpha = 0.24f + 0.10f * pulse,
                )
                drawCircle(
                    brush = glowBrush2,
                    radius = glowRadius2,
                    center = glowCenter2,
                )
            }
        },
    ) {
        val phaseValue = phase.value
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val white = Color.White
        val wave = sin(phaseValue * 2.0 * Math.PI).toFloat()
        val pulse = (wave + 1f) / 2f

        when {
            accent == ThemeAccent.YUNGUO -> {
                // 果园：叶片与果点在右上方轻晃
                val bob = wave * 3.dp.toPx()
                rotate(10f, pivot = Offset(w * 0.84f, h * 0.14f)) {
                    drawOval(t.mint.copy(alpha = 0.36f), topLeft = Offset(w * 0.76f, h * 0.08f + bob), size = Size(w * 0.16f, h * 0.08f))
                    drawOval(white.copy(alpha = 0.20f), topLeft = Offset(w * 0.69f, h * 0.17f - bob), size = Size(w * 0.13f, h * 0.065f))
                    drawOval(t.mint.copy(alpha = 0.26f), topLeft = Offset(w * 0.85f, h * 0.19f + bob * 0.6f), size = Size(w * 0.11f, h * 0.055f))
                }
                drawCircle(t.butter.copy(alpha = 0.46f), radius = w * 0.036f, center = Offset(w * 0.89f, h * 0.24f + bob))
                drawCircle(white.copy(alpha = 0.28f), radius = w * 0.016f, center = Offset(w * 0.88f, h * 0.235f + bob))
                drawCircle(t.butter.copy(alpha = 0.32f), radius = w * 0.026f, center = Offset(w * 0.78f, h * 0.30f - bob * 0.5f))
                for (i in 0..2) {
                    drawArc(
                        color = white.copy(alpha = 0.20f - i * 0.045f),
                        startAngle = 200f, sweepAngle = 140f, useCenter = false,
                        topLeft = Offset(w * 0.03f - i * 3.dp.toPx(), h * 0.85f - i * 2.dp.toPx()),
                        size = Size(w * (0.16f + i * 0.04f), h * (0.10f + i * 0.03f)),
                        style = Stroke(width = 1.1.dp.toPx()),
                    )
                }
            }
            accent == ThemeAccent.MIANDUOLI -> {
                // 玩偶：布点、双圆蝴蝶结与轻柔飘动
                val bob = wave * 2.5.dp.toPx()
                drawCircle(white.copy(alpha = 0.22f), radius = w * 0.034f, center = Offset(w * 0.86f, h * 0.18f + bob))
                drawCircle(t.pink.copy(alpha = 0.42f), radius = w * 0.022f, center = Offset(w * 0.78f, h * 0.11f - bob))
                drawCircle(white.copy(alpha = 0.18f), radius = w * 0.024f, center = Offset(w * 0.90f, h * 0.29f + bob * 0.6f))
                rotate(-14f, pivot = Offset(w * 0.84f, h * 0.86f)) {
                    drawOval(t.pink.copy(alpha = 0.30f), topLeft = Offset(w * 0.76f, h * 0.83f - bob), size = Size(w * 0.085f, h * 0.045f))
                    drawOval(t.lilac.copy(alpha = 0.28f), topLeft = Offset(w * 0.85f, h * 0.83f + bob), size = Size(w * 0.085f, h * 0.045f))
                    drawCircle(t.sky.copy(alpha = 0.42f), radius = w * 0.018f, center = Offset(w * 0.85f, h * 0.855f))
                }
                drawCircle(t.butter.copy(alpha = 0.26f + 0.1f * pulse), radius = w * 0.50f, center = Offset(w * 0.12f, h * 0.88f), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))))
            }
            accent == ThemeAccent.AISHASHANI -> {
                // 竞速：角落速度细纹与方格贴条，轻微流动
                val shift = wave * 3.dp.toPx()
                for (i in 0 until 5) {
                    val x = w - (i + 2) * w * 0.022f + shift
                    drawLine(
                        color = white.copy(alpha = 0.12f + i * 0.012f),
                        start = Offset(x, h * 0.04f),
                        end = Offset(x + w * 0.10f, h * 0.34f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                val cell = w * 0.023f
                val startX = w * 0.87f
                val startY = h * 0.83f
                for (r in 0 until 2) for (c in 0 until 4) {
                    if ((r + c) % 2 == 0) {
                        drawRoundRect(
                            color = white.copy(alpha = 0.36f),
                            topLeft = Offset(startX + c * cell, startY + r * cell),
                            size = Size(cell * 0.92f, cell * 0.92f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(cell * 0.18f, cell * 0.18f),
                        )
                    }
                }
                drawCircle(t.butter.copy(alpha = 0.42f), radius = w * 0.018f, center = Offset(w * 0.80f, h * 0.25f + wave * 1.5.dp.toPx()))
            }
            accent == ThemeAccent.SAFEILI -> {
                // 探险：等高线、流动虚线与罗盘点
                val center = Offset(w * 0.84f, h * 0.24f)
                for (ring in 1..4) {
                    drawCircle(
                        color = white.copy(alpha = 0.16f - ring * 0.015f),
                        radius = w * 0.05f * ring + pulse * 1.2.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                drawCircle(t.butter.copy(alpha = 0.4f), radius = 3.dp.toPx(), center = center)
                drawLine(
                    color = white.copy(alpha = 0.42f),
                    start = Offset(w * 0.06f, h * 0.86f),
                    end = Offset(w * 0.31f, h * 0.76f),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()), phaseValue * 36f),
                )
                drawCircle(white.copy(alpha = 0.38f), radius = 4.dp.toPx(), center = Offset(w * 0.31f, h * 0.755f), style = Stroke(1.2.dp.toPx()))
                drawOval(white.copy(alpha = 0.14f), topLeft = Offset(w * 0.74f, h * 0.72f), size = Size(w * 0.14f, h * 0.07f))
            }
            accent == ThemeAccent.QUEKE -> {
                // 花信：花瓣、信纸细线与飘动
                val bob = wave * 2.5.dp.toPx()
                rotate(12f, pivot = Offset(w * 0.82f, h * 0.12f)) {
                    drawOval(white.copy(alpha = 0.17f), topLeft = Offset(w * 0.70f, -h * 0.10f + bob), size = Size(w * 0.25f, h * 0.25f))
                    drawOval(t.pink.copy(alpha = 0.26f), topLeft = Offset(w * 0.81f, h * 0.02f - bob), size = Size(w * 0.21f, h * 0.19f))
                    drawOval(t.lilac.copy(alpha = 0.22f), topLeft = Offset(w * 0.75f, h * 0.15f + bob * 0.5f), size = Size(w * 0.19f, h * 0.17f))
                }
                drawLine(t.purple.copy(alpha = 0.26f), Offset(w * 0.06f, h * 0.90f), Offset(w * 0.30f, h * 0.90f), strokeWidth = 1.dp.toPx())
                drawLine(t.purple.copy(alpha = 0.18f), Offset(w * 0.06f, h * 0.85f), Offset(w * 0.24f, h * 0.85f), strokeWidth = 1.dp.toPx())
                drawLine(t.purple.copy(alpha = 0.12f), Offset(w * 0.06f, h * 0.80f), Offset(w * 0.19f, h * 0.80f), strokeWidth = 1.dp.toPx())
            }
            accent == ThemeAccent.TAFA || style == UiStyle.PLANET -> {
                // 塔法漫游 / 星球：日芒、日轮与轨道虚线
                val center = Offset(w * 0.84f, h * 0.20f)
                val rayInner = w * 0.052f
                val rayOuter = w * 0.105f + pulse * 1.5.dp.toPx()
                rotate(phaseValue * 20f, pivot = center) {
                    for (i in 0 until 16) {
                        val a = i * Math.PI / 8.0
                        drawLine(
                            color = t.butter.copy(alpha = if (i % 2 == 0) 0.40f else 0.22f),
                            start = Offset(center.x + cos(a).toFloat() * rayInner, center.y + sin(a).toFloat() * rayInner),
                            end = Offset(center.x + cos(a).toFloat() * rayOuter, center.y + sin(a).toFloat() * rayOuter),
                            strokeWidth = 1.6.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(t.butter.copy(alpha = 0.86f), t.butter.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(center.x - w * 0.01f, center.y - h * 0.01f),
                        radius = w * 0.065f,
                    ),
                    radius = w * 0.06f,
                    center = center,
                )
                drawCircle(white.copy(alpha = 0.34f), radius = w * 0.075f, center = center, style = Stroke(1.dp.toPx()))
                // 轨道弧线
                drawArc(
                    color = white.copy(alpha = 0.16f),
                    startAngle = 196f, sweepAngle = 78f, useCenter = false,
                    topLeft = Offset(w * 0.02f, h * 0.44f),
                    size = Size(w * 0.46f, h * 0.34f),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 6.dp.toPx()), phaseValue * 30f),
                    ),
                )
                drawCircle(white.copy(alpha = 0.26f), radius = w * 0.055f, center = Offset(w * 0.09f, h * 0.84f), style = Stroke(1.2.dp.toPx()))
                drawCircle(white.copy(alpha = 0.15f), radius = w * 0.078f + pulse * 1.5.dp.toPx(), center = Offset(w * 0.09f, h * 0.84f), style = Stroke(1.dp.toPx()))
                drawCircle(t.butter.copy(alpha = 0.5f), radius = 2.5.dp.toPx(), center = Offset(w * 0.80f, h * 0.72f + wave * 2.dp.toPx()))
            }
            else -> {
                // 禾夏浮岛：花瓣簇与浅水涟漪，轻轻浮动
                val bob = wave * 3.6.dp.toPx()
                petals.forEachIndexed { i, (px, py, c) ->
                    val sway = sin(phaseValue * 2.0 * Math.PI + i * 0.9).toFloat() * 3.2.dp.toPx()
                    rotate(-12f + i * 14f, pivot = Offset(w * px, h * py)) {
                        drawOval(
                            color = c,
                            topLeft = Offset(w * px, h * py + bob * (if (i % 2 == 0) 1f else -1f) + sway),
                            size = Size(w * 0.052f, h * 0.058f),
                        )
                    }
                }
                drawCircle(t.butter.copy(alpha = 0.55f), radius = 2.6.dp.toPx(), center = Offset(w * 0.855f, h * 0.15f + bob * 0.5f))
                for (i in 0..3) {
                    drawArc(
                        color = white.copy(alpha = 0.24f - i * 0.045f),
                        startAngle = 200f, sweepAngle = 140f, useCenter = false,
                        topLeft = Offset(w * 0.03f - i * 3.dp.toPx(), h * 0.85f - i * 2.dp.toPx()),
                        size = Size(w * (0.15f + i * 0.045f), h * (0.10f + i * 0.03f)),
                        style = Stroke(width = 1.15.dp.toPx(), pathEffect = if (i == 3) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), phaseValue * 20f) else null),
                    )
                }
            }
        }
    }
}

/** 在大卡内侧绘制虚线缝边，不占用布局、不压内容；配合内边距 18dp+ 使用。 */
fun Modifier.insetDashedBorder(
    color: Color,
    cornerRadius: Dp = 20.dp,
    strokeWidth: Dp = 1.2.dp,
    inset: Dp = 7.dp,
    dash: Dp = 6.dp,
    gap: Dp = 4.dp,
): Modifier = drawWithCache {
    val insetPx = inset.toPx()
    val radiusPx = cornerRadius.toPx()
    val widthPx = strokeWidth.toPx()
    val effect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), gap.toPx()), 0f)
    onDrawWithContent {
        drawContent()
        drawRoundRect(
            color = color,
            topLeft = Offset(insetPx, insetPx),
            size = Size(size.width - insetPx * 2, size.height - insetPx * 2),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = widthPx, pathEffect = effect),
        )
    }
}

@Composable
fun ThemeMark(
    color: Color = LocalDiaryTokens.current.pink,
    modifier: Modifier = Modifier,
    size: Dp = 9.dp,
) {
    val style = LocalUiStyle.current
    val accent = LocalThemeAccent.current
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        if (accent == ThemeAccent.AISHASHANI || accent == ThemeAccent.SAFEILI || accent == ThemeAccent.HEXIA || style == UiStyle.PLANET) {
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.5f, 0f); lineTo(w, h * 0.5f); lineTo(w * 0.5f, h); lineTo(0f, h * 0.5f); close()
            }
            drawPath(path, color = color)
        } else {
            // 小花 / 圆点
            drawCircle(color, radius = w * 0.34f, center = Offset(w * 0.5f, h * 0.5f))
            drawCircle(color.copy(alpha = 0.45f), radius = w * 0.17f, center = Offset(w * 0.5f, h * 0.5f))
        }
    }
}

@Composable
fun ThemePickerPanel(
    onModeChange: (ThemeMode) -> Unit,
    onStyleChange: (UiStyle) -> Unit,
    onAccentChange: (ThemeAccent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDiaryTokens.current
    val dark = LocalDarkTheme.current
    val currentStyle = LocalUiStyle.current
    val currentAccent = LocalThemeAccent.current
    val defaultAccent = if (currentStyle == UiStyle.PLANET) ThemeAccent.TAFA else ThemeAccent.HEXIA
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val outline = MaterialTheme.colorScheme.outline

    Column(modifier) {
        Text("界面样式", fontSize = 12.sp, fontWeight = FontWeight.W800, color = ink)
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UiStyle.entries.forEach { style ->
                val selected = style == currentStyle
                val shape = RoundedCornerShape(18.dp)
                val bg = if (selected) {
                    if (style == UiStyle.PLANET) tokens.butterSoft else tokens.primarySoft
                } else MaterialTheme.colorScheme.surfaceVariant
                Column(
                    Modifier
                        .weight(1f)
                        .pressClickable(pressedScale = 0.96f) { onStyleChange(style) }
                        .clip(shape)
                        .background(bg)
                        .border(if (selected) 2.dp else 1.dp, if (selected) tokens.primary else outline.copy(alpha = 0.6f), shape)
                        .padding(horizontal = 11.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            style.label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ink,
                            fontFamily = tokens.titleFont,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(tokens.primary))
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(style.tagline, fontSize = 10.sp, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        if (style == UiStyle.PLANET) "默认主题色：塔法" else "默认主题色：禾夏原色",
                        fontSize = 9.sp,
                        color = if (selected) tokens.primary else muted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("主题色", fontSize = 12.sp, fontWeight = FontWeight.W800, color = ink)
            Spacer(Modifier.width(6.dp))
            Text("可跨界面样式混搭", fontSize = 9.5.sp, color = muted)
        }
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeAccent.planetColors.forEach { accent ->
                val selected = accent == currentAccent
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier
                        .weight(1f)
                        .pressClickable(pressedScale = 0.96f) { onAccentChange(accent) }
                        .clip(shape)
                        .background(if (selected) tokens.primarySoft else MaterialTheme.colorScheme.surfaceVariant)
                        .border(if (selected) 2.dp else 1.dp, if (selected) tokens.primary else outline.copy(alpha = 0.55f), shape)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ThemeAssetImage(accent = accent, size = 30.dp)
                    Spacer(Modifier.width(7.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(accent.label, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                            if (accent == defaultAccent) {
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(tokens.primary.copy(alpha = 0.14f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text("默认", fontSize = 7.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
                                }
                            }
                        }
                        Text(
                            when (accent) {
                                ThemeAccent.HEXIA -> "草木绿 · 珊瑚橙"
                                else -> "枫黄 · 麦金"
                            },
                            fontSize = 9.sp,
                            color = muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("友邻主题", fontSize = 12.sp, fontWeight = FontWeight.W800, color = ink)
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ThemeAccent.friendThemes.forEach { accent ->
                val selected = accent == currentAccent
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .pressClickable(pressedScale = 0.95f) { onAccentChange(accent) }
                        .clip(shape)
                        .background(if (selected) tokens.primarySoft else MaterialTheme.colorScheme.surfaceVariant)
                        .border(if (selected) 2.dp else 1.dp, if (selected) tokens.primary else outline.copy(alpha = 0.5f), shape)
                        .padding(vertical = 7.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ThemeAssetImage(accent = accent, size = 34.dp, circular = true)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        accent.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("明暗模式", fontSize = 12.sp, fontWeight = FontWeight.W800, color = ink)
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf(ThemeMode.SYSTEM to "跟随系统", ThemeMode.LIGHT to "浅色", ThemeMode.DARK to "深色").forEach { (mode, label) ->
                val currentMode = io.github.kouseki224.petitdiary.di.ServiceLocator.settings.themeMode
                val selected = currentMode.equals(mode.name, ignoreCase = true)
                val shape = buttonShape()
                Box(
                    Modifier
                        .weight(1f)
                        .pressClickable(pressedScale = 0.95f) { onModeChange(mode) }
                        .clip(shape)
                        .background(if (selected) tokens.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) tokens.onPrimary else muted,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "切换界面样式时，禾夏 / 塔法会自动切到该样式默认色；友邻主题保持当前选择。",
            fontSize = 9.5.sp,
            lineHeight = 14.sp,
            color = muted,
        )
    }
}
