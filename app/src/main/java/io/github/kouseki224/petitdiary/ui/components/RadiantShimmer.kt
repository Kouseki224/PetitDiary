package io.github.kouseki224.petitdiary.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.kouseki224.petitdiary.LocalTabVisible
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class RadiantDust(
    val xPct: Float,
    val yPct: Float,
    val sizeCqw: Float,
    val star: Boolean,
    val color: Int,
    val alpha: Float,
    val dxCqw: Float,
    val dyCqw: Float,
    val cycles: Int,
)

// 紧凑卡片只用 5 颗星砂；cycles 为整数保证整周期首尾无缝
private val RADIANT_DUST = listOf(
    RadiantDust(27f, 11f, 7.4f, true, 1, 1.0f, 0.8f, 0.5f, 2),
    RadiantDust(9f, 47f, 7.0f, true, 2, 0.96f, 0.5f, -0.5f, 2),
    RadiantDust(22f, 87f, 6.2f, true, 0, 0.95f, 0.8f, -0.3f, 2),
    RadiantDust(51f, 9f, 4.4f, false, 0, 0.88f, 0.5f, 0.4f, 2),
    RadiantDust(70f, 71f, 4.2f, false, 0, 0.88f, -0.3f, 0.5f, 2),
)

private const val GLOW_PERIOD_MS = 6200
private const val GLOW_G2_DELAY_MS = 2600f
private const val SHEEN_PERIOD_MS = 6400
private val CSS_EASE_IN_OUT = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

// 还原预览 CSS 的 ease-in-out alternate：clock 覆盖完整往返周期，offset 为负延迟折算后的相位
private fun alternateEase(clock: Float, offset: Float): Float {
    val p = ((clock * 2f + offset) % 2f + 2f) % 2f
    val forward = if (p <= 1f) p else 2f - p
    return CSS_EASE_IN_OUT.transform(forward)
}

private val LocalRadiantShimmerPhase = compositionLocalOf<State<Float>?> { null }
private val LocalRadiantShimmerDemand = compositionLocalOf<RadiantShimmerDemand?> { null }

private class RadiantShimmerDemand {
    var activeCount by mutableIntStateOf(0)
        private set

    fun acquire() {
        activeCount += 1
    }

    fun release() {
        if (activeCount > 0) activeCount -= 1
    }
}

// 一组同位焕彩卡片共享一个 VSync 时钟；仅在可见且存在活跃卡片时启动，不可见返回 null
@Composable
fun RadiantShimmerHost(content: @Composable () -> Unit) {
    val tabVisible = LocalTabVisible.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val demand = remember { RadiantShimmerDemand() }
    val visible = tabVisible && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val animate = visible && demand.activeCount > 0
    val phase: State<Float>? = if (animate) {
        val transition = rememberInfiniteTransition(label = "radiantShimmerHost")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = SHEEN_PERIOD_MS * 2, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "radiantShimmerPhase",
        )
    } else {
        null
    }
    CompositionLocalProvider(
        LocalRadiantShimmerPhase provides phase,
        LocalRadiantShimmerDemand provides demand,
        content = content,
    )
}

// 焕彩卡片流光 A+C 星砂珠光：暖冷双珠光呼吸作底 + 轻微珠光 + 星芒/微点错峰闪烁，只画在可见焕彩卡片
@Composable
fun RadiantShimmerOverlay(
    active: Boolean,
    modifier: Modifier = Modifier,
    strength: Float = 1f,
) {
    if (!active) return
    val demand = LocalRadiantShimmerDemand.current
    DisposableEffect(demand) {
        demand?.acquire()
        onDispose { demand?.release() }
    }
    val dark = LocalDiaryTokens.current.dark
    val sharedPhase = LocalRadiantShimmerPhase.current ?: return
    Box(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) {
                return@drawWithCache onDrawBehind { }
            }

            val glowA = if (dark) Color(0x85FFF0F8) else Color(0xD9FFFFFF)
            val glowB = if (dark) Color(0x61FFD082) else Color(0xA6FFE2A6)
            val glowC = if (dark) Color(0x57BEA6FF) else Color(0x8CD6C4FF)
            val glowD = if (dark) Color(0x4D82D2FF) else Color(0x80AAE6FF)
            val glowCenter1 = Offset(w * 0.87f, w * 0.15f)
            val glowCenter2 = Offset(w * 0.11f, h - w * 0.09f)
            val glowRadius1 = w * 0.37f * sqrt(2f)
            val glowRadius2 = w * 0.33f * sqrt(2f)
            val glowBrush1 = Brush.radialGradient(
                0f to glowA,
                0.54f to glowB,
                0.72f to Color.Transparent,
                1f to Color.Transparent,
                center = glowCenter1,
                radius = glowRadius1,
            )
            val glowBrush2 = Brush.radialGradient(
                0f to glowD,
                0.52f to glowC,
                0.72f to Color.Transparent,
                1f to Color.Transparent,
                center = glowCenter2,
                radius = glowRadius2,
            )

            val elemLeft = -0.10f * w
            val elemTop = -0.10f * h
            val elemW = 1.20f * w
            val elemH = 1.20f * h
            val bgW = 2.30f * elemW
            val bgH = elemH
            val angleRad = Math.toRadians(118.0)
            val dx = sin(angleRad).toFloat()
            val dy = -cos(angleRad).toFloat()
            val gradLen = abs(bgW * dx) + abs(bgH * dy)
            val gradStart = Offset(bgW / 2f - dx * gradLen / 2f, bgH / 2f - dy * gradLen / 2f)
            val gradEnd = Offset(bgW / 2f + dx * gradLen / 2f, bgH / 2f + dy * gradLen / 2f)
            val sheenWhite = if (dark) Color(255, 244, 230) else Color(255, 255, 255)
            val sheenWarm = if (dark) Color(255, 214, 150) else Color(255, 232, 180)
            val whitePeak = ((if (dark) 0.22f else 0.34f) * 0.72f * strength).coerceIn(0f, 1f)
            val warmPeak = ((if (dark) 0.12f else 0.22f) * 0.72f * strength).coerceIn(0f, 1f)
            val sheenBrush = Brush.linearGradient(
                0f to Color.Transparent,
                0.34f to Color.Transparent,
                0.48f to sheenWhite.copy(alpha = whitePeak),
                0.54f to sheenWarm.copy(alpha = warmPeak),
                0.66f to Color.Transparent,
                1f to Color.Transparent,
                start = gradStart,
                end = gradEnd,
            )

            val unitStar = Path().apply {
                for (i in 0 until 8) {
                    val ang = -Math.PI / 2 + i * Math.PI / 4
                    val r = if (i % 2 == 0) 1f else 0.34f
                    val x = (cos(ang) * r).toFloat()
                    val y = (sin(ang) * r).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            val dustMain = if (dark) Color(0xFFFFF4FA) else Color.White
            val dustWarm = if (dark) Color(0xFFFFD98C) else Color(0xFFFFD267)
            val dustLilac = if (dark) Color(0xFFD8C6FF) else Color(0xFFC8AEFF)

            onDrawBehind {
                val clock = sharedPhase.value
                val phase1 = alternateEase(clock, 0f)
                val phase2 = alternateEase(clock, GLOW_G2_DELAY_MS / GLOW_PERIOD_MS)
                val scale1 = 0.92f + 0.24f * phase1
                val scale2 = 0.92f + 0.24f * phase2
                val alpha1 = ((0.42f + 0.50f * phase1) * strength).coerceIn(0f, 1f)
                val alpha2 = ((0.42f + 0.50f * phase2) * strength).coerceIn(0f, 1f)
                withTransform({ scale(scaleX = scale1, scaleY = scale1, pivot = glowCenter1) }) {
                    drawCircle(brush = glowBrush1, radius = glowRadius1, center = glowCenter1, alpha = alpha1)
                }
                withTransform({ scale(scaleX = scale2, scaleY = scale2, pivot = glowCenter2) }) {
                    drawCircle(brush = glowBrush2, radius = glowRadius2, center = glowCenter2, alpha = alpha2)
                }

                val sheenPhase = alternateEase(clock, 0f)
                val bgPos = 1.10f - 1.20f * sheenPhase
                val imgLeft = elemLeft + (elemW - bgW) * bgPos
                clipRect(0f, 0f, w, h) {
                    translate(left = imgLeft, top = elemTop) {
                        drawRect(brush = sheenBrush, topLeft = Offset.Zero, size = Size(bgW, bgH))
                    }
                }

                val dustT = (clock * 2f) % 1f
                RADIANT_DUST.forEachIndexed { index, dust ->
                    val delayPhase = (index * 0.37f) % 1f
                    val cycle = ((dustT * dust.cycles + delayPhase) % 1f + 1f) % 1f
                    val envelope = when {
                        cycle < 0.22f -> cycle / 0.22f
                        cycle < 0.48f -> 1f - 0.12f * ((cycle - 0.22f) / 0.26f)
                        cycle < 0.68f -> 0.88f * (1f - (cycle - 0.48f) / 0.20f)
                        else -> 0f
                    }
                    if (envelope <= 0.002f) return@forEachIndexed
                    val dustScale = when {
                        cycle < 0.22f -> lerp(0.4f, 1f, cycle / 0.22f)
                        cycle < 0.48f -> lerp(1f, 1.08f, (cycle - 0.22f) / 0.26f)
                        cycle < 0.68f -> lerp(1.08f, 0.55f, (cycle - 0.48f) / 0.20f)
                        else -> 0.55f
                    }
                    val drift = (cycle / 0.68f).coerceAtMost(1f)
                    val cx = w * (dust.xPct / 100f) + w * (dust.dxCqw * 1.8f / 100f) * drift
                    val cy = h * (dust.yPct / 100f) + w * (dust.dyCqw * 1.8f / 100f) * drift
                    val alpha = (dust.alpha * envelope * strength).coerceIn(0f, 1f)
                    if (alpha <= 0.002f) return@forEachIndexed
                    val dustColor = when (dust.color) {
                        0 -> dustMain
                        1 -> dustWarm
                        else -> dustLilac
                    }
                    val radius = w * (dust.sizeCqw / 100f) * dustScale * 0.5f
                    if (radius <= 0.05f) return@forEachIndexed
                    if (dust.star) {
                        drawCircle(
                            color = dustColor.copy(alpha = alpha * 0.11f),
                            radius = radius * 1.5f,
                            center = Offset(cx, cy),
                        )
                        withTransform({
                            translate(left = cx, top = cy)
                            rotate(degrees = 24f * drift, pivot = Offset.Zero)
                            scale(scaleX = radius, scaleY = radius, pivot = Offset.Zero)
                        }) {
                            drawPath(path = unitStar, color = dustColor.copy(alpha = alpha))
                        }
                    } else {
                        drawCircle(color = dustColor.copy(alpha = alpha), radius = radius, center = Offset(cx, cy))
                    }
                }
            }
        },
    )
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction.coerceIn(0f, 1f)
