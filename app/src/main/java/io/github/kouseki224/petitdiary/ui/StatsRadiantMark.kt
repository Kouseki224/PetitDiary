package io.github.kouseki224.petitdiary.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.DrawScope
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

private val LocalStatsRadiantSweep = compositionLocalOf<State<Float>?> { null }
private const val RADIANT_SWEEP_DURATION_MS = 4200
private const val RADIANT_SWEEP_FPS = 30

private data class ChipDust(
    val xPct: Float,
    val yPct: Float,
    val size: Float,
    val kind: Int,
    val cycles: Int,
    val delay: Float,
)

// 当日物种焕彩容器上的少量星砂微光：kind 0/1=星芒（白/品质色），2/3=微粒（白/品质色）
private val CHIP_DUST = listOf(
    ChipDust(0.08f, 0.28f, 0.085f, 1, 1, 0.05f),
    ChipDust(0.26f, 0.72f, 0.060f, 2, 2, 0.34f),
    ChipDust(0.48f, 0.18f, 0.075f, 0, 1, 0.62f),
    ChipDust(0.72f, 0.76f, 0.065f, 3, 2, 0.18f),
    ChipDust(0.91f, 0.26f, 0.090f, 1, 1, 0.80f),
)

// 统计页所有焕彩标记共用同一个扫光相位，整页只保留一个无限动画；隐藏 Tab / 后台时定格为静态
@Composable
internal fun StatsRadiantShimmerHost(content: @Composable () -> Unit) {
    val tabVisible = LocalTabVisible.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val visible = tabVisible && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val sweepState: State<Float> = if (visible) {
        val transition = rememberInfiniteTransition(label = "statsRadiantShimmer")
        val raw = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = RADIANT_SWEEP_DURATION_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "statsRadiantSweep",
        )
        val steps = ((RADIANT_SWEEP_DURATION_MS * RADIANT_SWEEP_FPS) / 1000).coerceAtLeast(1)
        remember(raw) { derivedStateOf { (raw.value * steps).toInt() / steps.toFloat() } }
    } else {
        remember { mutableFloatStateOf(-1f) }
    }
    CompositionLocalProvider(LocalStatsRadiantSweep provides sweepState, content = content)
}

// 统计页简/详细共用焕彩标记：与背包最近记录同款渐变徽章，叠加轻微扫光
@Composable
internal fun StatsRadiantMark(modifier: Modifier = Modifier) {
    val tokens = LocalDiaryTokens.current
    val sweepState = LocalStatsRadiantSweep.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(tokens.pink, tokens.lilac, tokens.sky))),
    ) {
        if (sweepState != null) {
            Canvas(Modifier.matchParentSize()) {
                val phase = sweepState.value
                if (phase <= 0f || phase >= 1f) return@Canvas
                val bandWidth = size.width * 0.62f
                val left = -bandWidth + (size.width + bandWidth) * phase
                val brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.34f), Color.Transparent),
                    start = Offset(left, 0f),
                    end = Offset(left + bandWidth, size.height),
                )
                clipRect { drawRect(brush = brush, size = size) }
            }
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

// 详细统计“当日物种”焕彩容器：复用统计页共享扫光相位，绘制轻扫光 + 品质色呼吸光晕，避免每个芯片单独建动画
@Composable
internal fun StatsRadiantChipOverlay(
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    if (!active) return
    val sweepState = LocalStatsRadiantSweep.current ?: return
    Canvas(modifier) {
        val phase = sweepState.value
        if (phase < 0f) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val p = phase.coerceIn(0f, 1f)
        val breath = (sin(p * 2f * PI.toFloat()) + 1f) * 0.5f
        drawCircle(
            brush = Brush.radialGradient(
                0f to accent.copy(alpha = 0.20f + 0.10f * breath),
                0.55f to accent.copy(alpha = 0.06f + 0.04f * breath),
                1f to Color.Transparent,
                center = Offset(w * 0.88f, h * 0.08f),
                radius = w * 0.95f,
            ),
            radius = w * 0.95f,
            center = Offset(w * 0.88f, h * 0.08f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color.White.copy(alpha = 0.16f + 0.08f * breath),
                0.6f to Color.White.copy(alpha = 0.03f),
                1f to Color.Transparent,
                center = Offset(w * 0.12f, h * 0.92f),
                radius = w * 0.8f,
            ),
            radius = w * 0.8f,
            center = Offset(w * 0.12f, h * 0.92f),
        )
        val bandWidth = w * 0.55f
        val left = -bandWidth + (w + bandWidth) * p
        val sheen = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.30f),
                accent.copy(alpha = 0.14f),
                Color.Transparent,
            ),
            start = Offset(left, 0f),
            end = Offset(left + bandWidth, h),
        )
        clipRect { drawRect(brush = sheen, size = size) }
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
            val outer = h * dust.size * scale
            val alpha = (envelope * 0.85f).coerceIn(0f, 1f)
            if (alpha <= 0.002f || outer <= 0.05f) return@forEachIndexed
            val color = when (dust.kind) {
                0 -> Color.White
                1 -> accent
                2 -> Color.White
                else -> accent
            }
            if (dust.kind <= 1) {
                drawCircle(color = color.copy(alpha = alpha * 0.14f), radius = outer * 1.8f, center = Offset(cx, cy))
                drawSparkleStar(
                    center = Offset(cx, cy),
                    outer = outer,
                    alpha = alpha,
                    color = color,
                    rotationDeg = 20f + 18f * drift * (if (index % 2 == 0) 1f else -1f),
                )
            } else {
                drawCircle(color = color.copy(alpha = alpha * 0.18f), radius = outer * 1.9f, center = Offset(cx, cy))
                drawCircle(color = color.copy(alpha = alpha), radius = outer * 0.7f, center = Offset(cx, cy))
            }
        }
    }
}

private fun DrawScope.drawSparkleStar(
    center: Offset,
    outer: Float,
    alpha: Float,
    color: Color,
    rotationDeg: Float,
) {
    val path = Path()
    val rot = Math.toRadians(rotationDeg.toDouble())
    val inner = outer * 0.32f
    for (i in 0 until 8) {
        val ang = -Math.PI / 2 + i * Math.PI / 4 + rot
        val r = if (i % 2 == 0) outer else inner
        val x = center.x + (cos(ang) * r).toFloat()
        val y = center.y + (sin(ang) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color.copy(alpha = alpha))
}
