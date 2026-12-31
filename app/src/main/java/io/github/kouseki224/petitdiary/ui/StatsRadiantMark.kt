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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.kouseki224.petitdiary.LocalTabVisible
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens

internal val LocalStatsRadiantSweep = compositionLocalOf<State<Float>?> { null }
private const val RADIANT_SWEEP_DURATION_MS = 4200
private const val RADIANT_SWEEP_FPS = 30

// 统计页所有焕彩标记共用同一个扫光相位，整页只保留一个无限动画；隐藏 Tab / 后台时定格为静态
@Composable
internal fun StatsRadiantShimmerHost(enabled: Boolean = true, content: @Composable () -> Unit) {
    val tabVisible = LocalTabVisible.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val visible = enabled && tabVisible && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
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

// 当日物种 焕彩芯片：暖纸底 + 品质色渐变跑马灯描边 + 轻扫光；复用统计页共享相位，不为每个芯片单独建动画
@Composable
internal fun StatsSunPaperOverlay(
    borderColors: List<Color>,
    modifier: Modifier = Modifier,
) {
    if (borderColors.size < 2) return
    val sweepState = LocalStatsRadiantSweep.current
    // 三周期色带按一整周期平移，首尾相位完全一致，循环处不跳色
    val colors = remember(borderColors) {
        borderColors + borderColors + borderColors + listOf(borderColors.first())
    }
    Canvas(modifier) {
        val raw = sweepState?.value ?: -1f
        val p = if (raw >= 0f) raw else 0.16f
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val stroke = 1.5.dp.toPx()
        val inset = stroke / 2f
        val period = w * 1.15f
        val startX = -period * 0.5f - p * period
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = colors,
                start = Offset(startX, 0f),
                end = Offset(startX + period * 3f, 0f),
            ),
            topLeft = Offset(inset, inset),
            size = Size(w - stroke, h - stroke),
            cornerRadius = CornerRadius((10.dp.toPx() - inset).coerceAtLeast(0f)),
            style = Stroke(width = stroke),
        )
        val sheenPhase = ((p * 2f) % 1f + 1f) % 1f
        val band = w * 0.36f
        val left = -band + (w + band) * sheenPhase
        val sheen = Brush.linearGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.50f), Color.Transparent),
            start = Offset(left, 0f),
            end = Offset(left + band, h * 0.8f),
        )
        clipRect { drawRect(brush = sheen, size = size) }
    }
}
