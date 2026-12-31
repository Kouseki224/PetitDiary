package io.github.kouseki224.petitdiary.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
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

// cycles 为每个整周期内的闪烁次数（整数），保证动画周期首尾无缝衔接
private val RADIANT_DUST = listOf(
    RadiantDust(27f, 11f, 7.4f, true, 1, 1.0f, 0.8f, 0.5f, 2),
    RadiantDust(83f, 25f, 6.4f, true, 0, 0.98f, -0.4f, 0.6f, 2),
    RadiantDust(9f, 47f, 7.0f, true, 2, 0.96f, 0.5f, -0.5f, 2),
    RadiantDust(89f, 58f, 5.6f, true, 1, 0.94f, 0.2f, 0.6f, 2),
    RadiantDust(22f, 87f, 6.2f, true, 0, 0.95f, 0.8f, -0.3f, 2),
    RadiantDust(78f, 89f, 5.8f, false, 2, 0.92f, -0.5f, 0.7f, 3),
    RadiantDust(51f, 9f, 4.4f, false, 0, 0.88f, 0.5f, 0.4f, 2),
    RadiantDust(34f, 24f, 4.0f, false, 1, 0.88f, 0.4f, -0.6f, 3),
    RadiantDust(70f, 71f, 4.2f, false, 0, 0.88f, -0.3f, 0.5f, 2),
)

private val RADIANT_DUST_COMPACT = RADIANT_DUST.filterIndexed { index, _ -> index % 2 == 0 }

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

// 一组同位焕彩卡片共享一个流光时钟，避免每张卡片各自建立无限动画；不可见时定格为静态
@Composable
fun RadiantShimmerHost(content: @Composable () -> Unit) {
    val tabVisible = LocalTabVisible.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val visible = tabVisible && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val phase: State<Float> = if (visible) {
        val transition = rememberInfiniteTransition(label = "radiantShimmerHost")
        val raw = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = SHEEN_PERIOD_MS * 2, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "radiantShimmerPhase",
        )
        remember(raw) { derivedStateOf { quantizeClock(raw.value, SHEEN_PERIOD_MS * 2) } }
    } else {
        remember { mutableFloatStateOf(0.16f) }
    }
    CompositionLocalProvider(LocalRadiantShimmerPhase provides phase, content = content)
}

// 焕彩卡片流光 A+C 星砂珠光：暖冷双珠光呼吸作底 + 轻微珠光 + 星芒/微点错峰闪烁，只画在可见焕彩卡片
@Composable
fun RadiantShimmerOverlay(
    active: Boolean,
    modifier: Modifier = Modifier,
    strength: Float = 1f,
    compact: Boolean = false,
) {
    if (!active) return
    val tokens = LocalDiaryTokens.current
    val dark = tokens.dark
    val sharedPhase = LocalRadiantShimmerPhase.current
    if (sharedPhase != null) {
        Canvas(modifier) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val clock = sharedPhase.value
            drawRadiantStardustGlow(clock, clock, dark, strength, compact)
        }
        return
    }
    val tabVisible = LocalTabVisible.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    if (!tabVisible || !lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) return
    val transition = rememberInfiniteTransition(label = "radiantShimmer")
    // 预览：珠光呼吸 6.2s alternate（往返 12.4s），柔光带 6.4s alternate（往返 12.8s）
    val glowAnim = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = GLOW_PERIOD_MS * 2, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "radiantGlowClock",
    )
    val sheenAnim = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = SHEEN_PERIOD_MS * 2, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "radiantSheenClock",
    )
    val glowQuantized = if (compact) {
        remember(glowAnim) {
            derivedStateOf { quantizeClock(glowAnim.value, GLOW_PERIOD_MS * 2) }
        }
    } else null
    val sheenQuantized = if (compact) {
        remember(sheenAnim) {
            derivedStateOf { quantizeClock(sheenAnim.value, SHEEN_PERIOD_MS * 2) }
        }
    } else null
    Canvas(modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val glowClock = glowQuantized?.value ?: glowAnim.value
        val sheenClock = sheenQuantized?.value ?: sheenAnim.value
        drawRadiantStardustGlow(glowClock, sheenClock, dark, strength, compact)
    }
}

private fun quantizeClock(value: Float, periodMs: Int): Float {
    val steps = ((periodMs * 30) / 1000).coerceAtLeast(1)
    return (value * steps).toInt() / steps.toFloat()
}

private fun DrawScope.drawRadiantStardustGlow(
    glowClock: Float,
    sheenClock: Float,
    dark: Boolean,
    strength: Float,
    compact: Boolean,
) {
    val w = size.width
    val h = size.height

    // C：g1 右上暖珠光 / g2 左下冷珠光；6.2s ease-in-out alternate，g2 延迟 -2.6s
    val glowA = if (dark) Color(0x85FFF0F8) else Color(0xD9FFFFFF)
    val glowB = if (dark) Color(0x61FFD082) else Color(0xA6FFE2A6)
    val glowC = if (dark) Color(0x57BEA6FF) else Color(0x8CD6C4FF)
    val glowD = if (dark) Color(0x4D82D2FF) else Color(0x80AAE6FF)
    val phase1 = alternateEase(glowClock, 0f)
    val phase2 = alternateEase(glowClock, GLOW_G2_DELAY_MS / GLOW_PERIOD_MS)
    val scale1 = 0.92f + 0.24f * phase1
    val scale2 = 0.92f + 0.24f * phase2
    drawGlow(
        center = Offset(w * 0.87f, w * 0.15f),
        radius = w * 0.37f * sqrt(2f) * scale1,
        centerColor = glowA,
        midColor = glowB,
        alpha = 0.42f + 0.50f * phase1,
        strength = strength,
        midStop = 0.54f,
    )
    drawGlow(
        center = Offset(w * 0.11f, h - w * 0.09f),
        radius = w * 0.33f * sqrt(2f) * scale2,
        centerColor = glowD,
        midColor = glowC,
        alpha = 0.42f + 0.50f * phase2,
        strength = strength,
        midStop = 0.52f,
    )

    // C：柔光带完全按预览 CSS：inset -10%、230% 100% 背景、118deg 渐变、6.4s ease-in-out alternate
    // background-position 110% -> -10% 向右扫过，峰值位置 48% 白 / 54% 暖，整体叠 0.72 透明度
    val sheenPhase = alternateEase(sheenClock, 0f)
    val bgPos = 1.10f - 1.20f * sheenPhase
    val elemLeft = -0.10f * w
    val elemTop = -0.10f * h
    val elemW = 1.20f * w
    val elemH = 1.20f * h
    val bgW = 2.30f * elemW
    val bgH = elemH
    val imgLeft = elemLeft + (elemW - bgW) * bgPos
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
    clipRect(0f, 0f, w, h) {
        translate(left = imgLeft, top = elemTop) {
            drawRect(
                brush = Brush.linearGradient(
                    0f to Color.Transparent,
                    0.34f to Color.Transparent,
                    0.48f to sheenWhite.copy(alpha = whitePeak),
                    0.54f to sheenWarm.copy(alpha = warmPeak),
                    0.66f to Color.Transparent,
                    1f to Color.Transparent,
                    start = gradStart,
                    end = gradEnd,
                ),
                topLeft = Offset.Zero,
                size = Size(bgW, bgH),
            )
        }
    }

    // A：星芒与微点错峰闪烁、轻微漂浮；cycles 为整数，整周期首尾相位一致
    val dustT = (glowClock * 2f) % 1f
    val dustMain = if (dark) Color(0xFFFFF4FA) else Color.White
    val dustWarm = if (dark) Color(0xFFFFD98C) else Color(0xFFFFD267)
    val dustLilac = if (dark) Color(0xFFD8C6FF) else Color(0xFFC8AEFF)
    val dustList = if (compact) RADIANT_DUST_COMPACT else RADIANT_DUST
    dustList.forEachIndexed { index, dust ->
        val delayPhase = (index * 0.37f) % 1f
        val cycle = ((dustT * dust.cycles + delayPhase) % 1f + 1f) % 1f
        val envelope = when {
            cycle < 0.22f -> cycle / 0.22f
            cycle < 0.48f -> 1f - 0.12f * ((cycle - 0.22f) / 0.26f)
            cycle < 0.68f -> 0.88f * (1f - (cycle - 0.48f) / 0.20f)
            else -> 0f
        }
        if (envelope <= 0.002f) return@forEachIndexed
        val scale = when {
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
        val radius = w * (dust.sizeCqw / 100f) * scale * 0.5f
        if (radius <= 0.05f) return@forEachIndexed
        if (dust.star) {
            if (!compact) {
                drawCircle(color = dustColor.copy(alpha = alpha * 0.14f), radius = radius * 2.4f, center = Offset(cx, cy))
            }
            drawCircle(color = dustColor.copy(alpha = alpha * if (compact) 0.11f else 0.12f), radius = radius * 1.5f, center = Offset(cx, cy))
            drawRadianceStar(Offset(cx, cy), radius, alpha, dustColor, rotationDeg = 24f * drift)
        } else {
            if (!compact) {
                drawCircle(color = dustColor.copy(alpha = alpha * 0.16f), radius = radius * 2.7f, center = Offset(cx, cy))
            }
            drawCircle(color = dustColor.copy(alpha = alpha), radius = radius, center = Offset(cx, cy))
        }
    }
}

private fun DrawScope.drawGlow(
    center: Offset,
    radius: Float,
    centerColor: Color,
    midColor: Color,
    alpha: Float,
    strength: Float,
    midStop: Float,
) {
    val a0 = (centerColor.alpha * alpha * strength).coerceIn(0f, 1f)
    val a1 = (midColor.alpha * alpha * strength).coerceIn(0f, 1f)
    if (a0 <= 0.001f && a1 <= 0.001f) return
    drawCircle(
        brush = Brush.radialGradient(
            0f to centerColor.copy(alpha = a0),
            midStop to midColor.copy(alpha = a1),
            0.72f to Color.Transparent,
            1f to Color.Transparent,
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

private fun DrawScope.drawRadianceStar(
    center: Offset,
    outer: Float,
    alpha: Float,
    color: Color,
    rotationDeg: Float,
) {
    val path = Path()
    val rot = Math.toRadians(rotationDeg.toDouble())
    val inner = outer * 0.34f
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

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction.coerceIn(0f, 1f)
