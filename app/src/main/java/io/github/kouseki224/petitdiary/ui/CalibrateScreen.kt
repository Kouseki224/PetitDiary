package io.github.kouseki224.petitdiary.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.kouseki224.petitdiary.AppNav
import io.github.kouseki224.petitdiary.data.SettingsRepository
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.DiaryCard
import io.github.kouseki224.petitdiary.ui.components.SubHeader
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import kotlin.math.roundToInt

private enum class DragMode { MOVE, TL, TR, BL, BR }

private const val SAMPLE_CROP_TOP = 0.12f
private const val SAMPLE_CROP_HEIGHT = 1f - SAMPLE_CROP_TOP * 2

@Composable
fun CalibrateScreen(nav: AppNav) {
    val context = LocalContext.current
    val settings = ServiceLocator.settings
    val initial = settings.region
    var left by remember { mutableFloatStateOf(initial.left) }
    var top by remember { mutableFloatStateOf(initial.top) }
    var right by remember { mutableFloatStateOf(initial.right) }
    var bottom by remember { mutableFloatStateOf(initial.bottom) }
    var ignoreTop by remember { mutableFloatStateOf(settings.ignoreTopRatio) }

    // 示例图上下各裁 12%，只保留中间主要画面
    val sample = remember {
        runCatching {
            context.assets.open("samples/ref-full.png").use { BitmapFactory.decodeStream(it) }
        }.getOrNull()?.let { src ->
            val cut = (src.height * SAMPLE_CROP_TOP).toInt()
            Bitmap.createBitmap(src, 0, cut, src.width, (src.height - cut * 2).coerceAtLeast(1))
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            SubHeader(title = "校准识别区域", subtitle = "直接拖框或拉四角调整", onBack = { nav.back() })
            Spacer(Modifier.height(10.dp))
            Text(
                "在图上直接拖动方框移动、拉动四角调整大小；也可细调滑块。默认区域位于左侧中下方，已避开上方备忘录；示例图仅作示意，实际位置以真机为准。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            DiaryCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                if (sample != null) {
                    val ratio = sample.width.toFloat() / sample.height
                    val primary = MaterialTheme.colorScheme.primary
                    // 示例图上下各裁 12%，把整屏比例坐标映射到裁剪后的示例图上显示/拖动
                    val displayTop = ((top - SAMPLE_CROP_TOP) / SAMPLE_CROP_HEIGHT)
                    val displayBottom = ((bottom - SAMPLE_CROP_TOP) / SAMPLE_CROP_HEIGHT)
                    Box(Modifier.fillMaxWidth().aspectRatio(ratio)) {
                        Image(
                            bitmap = sample.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Canvas(Modifier.fillMaxSize()) {
                            val tl = Offset(size.width * left, size.height * displayTop)
                            val wh = Size(size.width * (right - left), size.height * (displayBottom - displayTop))
                            drawRect(color = primary, topLeft = tl, size = wh, style = Stroke(width = 2.5.dp.toPx()))
                            val hr = 7.dp.toPx()
                            listOf(tl, Offset(tl.x + wh.width, tl.y), Offset(tl.x, tl.y + wh.height), Offset(tl.x + wh.width, tl.y + wh.height))
                                .forEach { drawCircle(color = primary, radius = hr, center = it) }
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    var boxW = 1f; var boxH = 1f
                                    var mode = DragMode.MOVE
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            boxW = size.width.toFloat().coerceAtLeast(1f)
                                            boxH = size.height.toFloat().coerceAtLeast(1f)
                                            val fx = start.x / boxW
                                            val fy = start.y / boxH
                                            val vt = (top - SAMPLE_CROP_TOP) / SAMPLE_CROP_HEIGHT
                                            val vb = (bottom - SAMPLE_CROP_TOP) / SAMPLE_CROP_HEIGHT
                                            val tol = 0.06f
                                            mode = when {
                                                kotlin.math.abs(fx - left) < tol && kotlin.math.abs(fy - vt) < tol -> DragMode.TL
                                                kotlin.math.abs(fx - right) < tol && kotlin.math.abs(fy - vt) < tol -> DragMode.TR
                                                kotlin.math.abs(fx - left) < tol && kotlin.math.abs(fy - vb) < tol -> DragMode.BL
                                                kotlin.math.abs(fx - right) < tol && kotlin.math.abs(fy - vb) < tol -> DragMode.BR
                                                fx in left..right && fy in vt..vb -> DragMode.MOVE
                                                else -> DragMode.MOVE
                                            }
                                        },
                                        onDrag = { change, drag ->
                                            change.consume()
                                            val dx = drag.x / boxW
                                            val dy = drag.y / boxH * SAMPLE_CROP_HEIGHT
                                            val minSpan = 0.03f
                                            when (mode) {
                                                DragMode.MOVE -> {
                                                    val w = right - left
                                                    val h = bottom - top
                                                    val nl = (left + dx).coerceIn(0f, 1f - w)
                                                    val nt = (top + dy).coerceIn(0f, 1f - h)
                                                    left = nl; right = nl + w
                                                    top = nt; bottom = nt + h
                                                }
                                                DragMode.TL -> {
                                                    left = (left + dx).coerceIn(0f, right - minSpan)
                                                    top = (top + dy).coerceIn(0f, bottom - minSpan)
                                                }
                                                DragMode.TR -> {
                                                    right = (right + dx).coerceIn(left + minSpan, 1f)
                                                    top = (top + dy).coerceIn(0f, bottom - minSpan)
                                                }
                                                DragMode.BL -> {
                                                    left = (left + dx).coerceIn(0f, right - minSpan)
                                                    bottom = (bottom + dy).coerceIn(top + minSpan, 1f)
                                                }
                                                DragMode.BR -> {
                                                    right = (right + dx).coerceIn(left + minSpan, 1f)
                                                    bottom = (bottom + dy).coerceIn(top + minSpan, 1f)
                                                }
                                            }
                                        },
                                    )
                                },
                        )
                    }
                } else {
                    Text("未找到内置参考图，请直接按比例调整滑块", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(12.dp))
            sliderRow("左边界", left) { if (it < right - 0.03f) left = it }
            sliderRow("上边界", top) { if (it < bottom - 0.03f) top = it }
            sliderRow("右边界", right) { if (it > left + 0.03f) right = it }
            sliderRow("下边界", bottom) { if (it > top + 0.03f) bottom = it }
            Spacer(Modifier.height(8.dp))
            Text(
                "忽略顶部：识别区域上沿一定比例内的文本不参与匹配，可挡住任务追踪/备忘内容。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            sliderRow("忽略顶部", ignoreTop, valueRange = 0f..0.5f, steps = 49) { ignoreTop = it }
            Spacer(Modifier.height(12.dp))
            Row {
                TextButton(onClick = {
                    left = SettingsRepository.DEFAULT_REGION.left
                    top = SettingsRepository.DEFAULT_REGION.top
                    right = SettingsRepository.DEFAULT_REGION.right
                    bottom = SettingsRepository.DEFAULT_REGION.bottom
                    ignoreTop = 0.1f
                }) { Text("恢复默认") }
                Spacer(Modifier.weight(1f))
                Button(
                    shape = buttonShape(),
                    onClick = {
                    settings.region = SettingsRepository.RegionRect(left, top, right, bottom)
                    settings.ignoreTopRatio = ignoreTop
                    Toast.makeText(context, "识别区域已保存", Toast.LENGTH_SHORT).show()
                    nav.back()
                }) { Text("保存") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun sliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 199,
    onChange: (Float) -> Unit,
) {
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text("${"%.1f".format(value * 100)}%", style = MaterialTheme.typography.labelLarge)
        }
        Slider(value = value, onValueChange = onChange, valueRange = valueRange, steps = steps)
    }
}
