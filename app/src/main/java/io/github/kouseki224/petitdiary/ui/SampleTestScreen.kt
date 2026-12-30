package io.github.kouseki224.petitdiary.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.kouseki224.petitdiary.ui.components.DiaryCard
import io.github.kouseki224.petitdiary.ui.components.SubHeader
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.AppNav
import io.github.kouseki224.petitdiary.data.CatalogRepository
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.vision.LexiconRecognitionEngine
import io.github.kouseki224.petitdiary.vision.RecognizeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SampleTestScreen(nav: AppNav) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = ServiceLocator.engine
    val catalog = ServiceLocator.catalog

    val bitmap = remember {
        runCatching {
            context.assets.open("samples/ref-toast.png").use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<RecognizeResult?>(null) }
    var matched by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            SubHeader(title = "离线样张识别测试", subtitle = "验证当前识别引擎 · 不影响正式记录", onBack = { nav.back() })
            Spacer(Modifier.height(12.dp))
            Text(
                "用内置的收获弹窗样张验证 PP-OCR 与图鉴匹配链路，不影响正式记录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            if (bitmap != null) {
                DiaryCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                    )
                }
            } else {
                Text("未找到样张 samples/ref-toast.png", color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(12.dp))
            Button(
                shape = buttonShape(),
                enabled = bitmap != null && !running,
                onClick = {
                    running = true
                    error = null
                    result = null
                    matched = null
                    scope.launch {
                        runCatching {
                            catalog.awaitReady()
                            withContext(Dispatchers.Default) {
                                val eng = engine
                                if (eng is LexiconRecognitionEngine && catalog.lexiconNames.isNotEmpty()) {
                                    eng.recognizeWithLexicon(bitmap!!, catalog.lexiconNames)
                                } else {
                                    eng.recognize(bitmap!!)
                                }
                            }
                        }
                            .onSuccess { r ->
                                result = r
                                val lexTop = r.lines.asSequence()
                                    .flatMap { it.lexicon.asSequence() }
                                    .take(3)
                                    .joinToString(" / ") { "${it.text}(${"%.2f".format(it.score)})" }
                                var textMatch: String? = null
                                for (line in r.lines) {
                                    when (val m = catalog.matchName(line.text)) {
                                        is CatalogRepository.MatchResult.Exact -> { textMatch = m.species.name; break }
                                        is CatalogRepository.MatchResult.Fuzzy -> { textMatch = m.species.name; break }
                                        is CatalogRepository.MatchResult.Ambiguous -> textMatch = "含糊：${m.candidates.joinToString { it.name }}"
                                        CatalogRepository.MatchResult.NotFound -> {}
                                    }
                                }
                                matched = when {
                                    lexTop.isNotEmpty() && textMatch != null -> "闭集：$lexTop · 文本：$textMatch"
                                    lexTop.isNotEmpty() -> "闭集：$lexTop"
                                    else -> textMatch
                                }
                            }
                            .onFailure { error = it.message }
                        running = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (running) "识别中…" else "运行识别") }
            if (running) {
                CircularProgressIndicator(Modifier.padding(top = 12.dp))
            }
            error?.let {
                Spacer(Modifier.height(10.dp))
                Text("识别失败：$it", color = MaterialTheme.colorScheme.error)
            }
            result?.let { r ->
                Spacer(Modifier.height(12.dp))
                DiaryCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                    Column(Modifier.padding(12.dp)) {
                        Text("引擎：${r.engineName} · 耗时 ${r.latencyMs}ms", style = MaterialTheme.typography.titleSmall)
                        matched?.let {
                            Text("图鉴匹配：$it", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                        } ?: Text("图鉴匹配：未命中", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        r.lines.forEach { line ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                Text(line.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(
                                    "%.0f%%".format(line.confidence * 100),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (r.lines.isEmpty()) {
                            Text("没有识别到文字", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
