package io.github.kouseki224.petitdiary.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.kouseki224.petitdiary.LocalTabVisible
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val LocalStatsRadiantSweep = compositionLocalOf<State<Float>?> { null }
private val LocalStatsRadiantDemand = compositionLocalOf<StatsRadiantDemand?> { null }
private const val RADIANT_SWEEP_DURATION_MS = 4200

private data class ChipDust(
    val xPct: Float,
    val yPct: Float,
    val size: Float,
    val kind: Int,
    val cycles: Int,
    val delay: Float,
)

// 星砂微光：kind 0/2=白、1/3=品质色；点/星芒各半，整数周期保证首尾无缝
private val CHIP_DUST = listOf(
    ChipDust(0.08f, 0.28f, 0.085f, 1, 1, 0.05f),
    ChipDust(0.26f, 0.72f, 0.060f, 2, 2, 0.34f),
    ChipDust(0.48f, 0.18f, 0.075f, 0, 1, 0.62f),
    ChipDust(0.72f, 0.76f, 0.065f, 3, 2, 0.18f),
    ChipDust(0.91f, 0.26f, 0.090f, 1, 1, 0.80f),
)

internal class StatsRadiantDemand {
    var activeCount by mutableIntStateOf(0)
        private set

    fun acquire() {
        activeCount += 1
    }

    fun release() {
        if (activeCount > 0) activeCount -= 1
    }
}

@Composable
private fun registerRadiantDemand() {
    val demand = LocalStatsRadiantDemand.current
    DisposableEffect(demand) {
        demand?.acquire()
        onDispose { demand?.release() }
    }
}

// 统计页所有焕彩标记共用同一个 VSync 共享相位：
// 仅当前台可见且真的有焕彩控件在屏幕上时才启动，跟随屏幕原生刷新率（60/90/120/144Hz）不降帧；
// 绘制全部走 drawWithCache 缓存，状态只在绘制阶段读取，不触发整页重组。
@Composable
internal fun StatsRadiantShimmerHost(enabled: Boolean = true, content: @Composable () -> Unit) {
    val tabVisible = LocalTabVisible.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val demand = remember { StatsRadiantDemand() }
    val visible = enabled && tabVisible && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val animate = visible && demand.activeCount > 0
    val sweepState: State<Float> = if (animate) {
        val transition = rememberInfiniteTransition(label = "statsRadiantShimmer")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = RADIANT_SWEEP_DURATION_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "statsRadiantSweep",
        )
    } else {
        remember { mutableFloatStateOf(-1f) }
    }
    CompositionLocalProvider(
        LocalStatsRadiantSweep provides sweepState,
        LocalStatsRadiantDemand provides demand,
        content = content,
    )
}

// 统计页简/详细共用焕彩标记：与背包最近记录同款渐变徽章，叠加轻微扫光
@Composable
internal fun StatsRadiantMark(modifier: Modifier = Modifier) {
    registerRadiantDemand()
    val tokens = LocalDiaryTokens.current
    val sweepState = LocalStatsRadiantSweep.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(tokens.pink, tokens.lilac, tokens.sky))),
    ) {
        if (sweepState != null) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.62f)
                    .graphicsLayer {
                        val phase = sweepState.value
                        if (phase < 0f) {
                            alpha = 0f
                        } else {
                            alpha = 1f
                            val bandWidth = size.width
                            val totalWidth = bandWidth / 0.62f
                            translationX = -bandWidth + (totalWidth + bandWidth) * phase
                        }
                    }
                    .drawWithCache {
                        val brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.34f), Color.Transparent),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height),
                        )
                        onDrawBehind { drawRect(brush = brush, size = size) }
                    },
            )
        }
        Row(
            Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Sparkle, null, Modifier.size(8.dp), tint = Color.White)
            Spacer(Modifier.width(2.dp))
            Text("焕彩", fontSize = 7.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
    }
}

// 当日物种焕彩芯片：柔彩底 + 呼吸光晕 + 斜向扫光 + 星砂，
// 融合当前品质色跑马灯描边与星芒；所有动效共用同一相位，首尾无缝。
@Composable
internal fun StatsRadiantChipOverlay(
    borderColors: List<Color>,
    accent: Color,
    starColor: Color = accent,
    modifier: Modifier = Modifier,
) {
    if (borderColors.size < 2) return
    registerRadiantDemand()
    val sweepState = LocalStatsRadiantSweep.current
    val density = LocalDensity.current
    val strokePx = with(density) { 1.5.dp.toPx() }
    val cornerPx = with(density) { 10.dp.toPx() }
    val starInner = with(density) { 5.dp.toPx() }
    val starCenterX = with(density) { 12.dp.toPx() }
    Box(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val inset = strokePx / 2f
            val outer = Path().apply {
                addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(cornerPx, cornerPx)))
            }
            val inner = Path().apply {
                addRoundRect(
                    RoundRect(
                        inset,
                        inset,
                        w - inset,
                        h - inset,
                        CornerRadius((cornerPx - inset).coerceAtLeast(0f)),
                    ),
                )
            }
            val ring = Path().apply { op(outer, inner, PathOperation.Difference) }
            val period = w * 1.15f
            val borderBrush = Brush.linearGradient(
                colors = borderColors + borderColors + borderColors + listOf(borderColors.first()),
                start = Offset(0f, 0f),
                end = Offset(period * 3f, 0f),
            )
            val glowCenterA = Offset(w * 0.88f, h * 0.08f)
            val glowCenterB = Offset(w * 0.12f, h * 0.92f)
            val glowA = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.20f), accent.copy(alpha = 0.06f), Color.Transparent),
                center = glowCenterA,
                radius = w * 0.95f,
            )
            val glowB = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f), Color.Transparent),
                center = glowCenterB,
                radius = w * 0.80f,
            )
            val band = w * 0.55f
            val bandHeight = h
            val sweepBrush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.30f),
                    accent.copy(alpha = 0.14f),
                    Color.Transparent,
                ),
                start = Offset(0f, 0f),
                end = Offset(band, bandHeight),
            )
            val sparkle = Path().apply {
                val innerR = 0.32f
                for (i in 0 until 8) {
                    val ang = -Math.PI / 2 + i * Math.PI / 4
                    val r = if (i % 2 == 0) 1f else innerR
                    val x = (cos(ang) * r).toFloat()
                    val y = (sin(ang) * r).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            onDrawBehind {
                if (w <= 0f || h <= 0f || period <= 0f) return@onDrawBehind
                val raw = sweepState?.value ?: -1f
                val p = if (raw >= 0f) raw else 0.16f
                val breath = (sin(p * 2f * PI.toFloat()) + 1f) * 0.5f
                drawCircle(brush = glowA, radius = w * 0.95f, center = glowCenterA, alpha = 0.80f + 0.20f * breath)
                drawCircle(brush = glowB, radius = w * 0.80f, center = glowCenterB, alpha = 0.72f + 0.28f * breath)

                val sweepLeft = -band + (w + band) * p
                withTransform({ translate(left = sweepLeft, top = 0f) }) {
                    drawRect(brush = sweepBrush, topLeft = Offset.Zero, size = Size(band, bandHeight))
                }

                // 与斜向扫光同向（左→右）移动一整周期，首尾相位一致
                val startX = -period * 1.5f + p * period
                clipPath(ring) {
                    withTransform({ translate(left = startX, top = 0f) }) {
                        drawRect(brush = borderBrush, topLeft = Offset.Zero, size = Size(period * 3f, h))
                    }
                }

                CHIP_DUST.forEachIndexed { index, dust ->
                    val cycle = ((p * dust.cycles + dust.delay) % 1f + 1f) % 1f
                    val envelope = when {
                        cycle < 0.20f -> cycle / 0.20f
                        cycle < 0.48f -> 1f - 0.10f * ((cycle - 0.20f) / 0.28f)
                        cycle < 0.68f -> 0.90f * (1f - (cycle - 0.48f) / 0.20f)
                        else -> 0f
                    }
                    if (envelope <= 0.002f) return@forEachIndexed
                    val scale = when {
                        cycle < 0.20f -> 0.45f + 0.55f * (cycle / 0.20f)
                        cycle < 0.48f -> 1f + 0.08f * ((cycle - 0.20f) / 0.28f)
                        else -> 1.08f - 0.35f * ((cycle - 0.48f) / 0.20f)
                    }
                    val drift = (cycle / 0.68f).coerceAtMost(1f)
                    val cx = w * dust.xPct + w * 0.018f * drift * (if (index % 2 == 0) 1f else -1f)
                    val cy = h * dust.yPct - h * 0.10f * drift
                    val outerR = h * dust.size * scale
                    val alpha = (envelope * 0.85f).coerceIn(0f, 1f)
                    if (alpha <= 0.002f || outerR <= 0.05f) return@forEachIndexed
                    val color = if (dust.kind % 2 == 0) Color.White else accent
                    if (dust.kind <= 1) {
                        drawCircle(color = color.copy(alpha = alpha * 0.14f), radius = outerR * 1.8f, center = Offset(cx, cy))
                        withTransform({
                            translate(left = cx, top = cy)
                            rotate(degrees = 20f + 18f * drift * (if (index % 2 == 0) 1f else -1f), pivot = Offset.Zero)
                            scale(scaleX = outerR, scaleY = outerR, pivot = Offset.Zero)
                        }) {
                            drawPath(path = sparkle, color = color.copy(alpha = alpha))
                        }
                    } else {
                        drawCircle(color = color.copy(alpha = alpha * 0.18f), radius = outerR * 1.9f, center = Offset(cx, cy))
                        drawCircle(color = color.copy(alpha = alpha), radius = outerR * 0.7f, center = Offset(cx, cy))
                    }
                }

                val wave = (sin(p * 2f * PI.toFloat()) + 1f) * 0.5f
                val starScale = (0.88f + 0.24f * wave) * starInner
                withTransform({
                    translate(left = starCenterX, top = h / 2f)
                    rotate(degrees = 12f * wave, pivot = Offset.Zero)
                    scale(scaleX = starScale, scaleY = starScale, pivot = Offset.Zero)
                }) {
                    drawPath(path = sparkle, color = starColor.copy(alpha = 0.80f + 0.20f * wave))
                }
            }
        },
    )
}
