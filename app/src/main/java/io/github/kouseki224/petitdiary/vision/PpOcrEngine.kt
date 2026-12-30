package io.github.kouseki224.petitdiary.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import io.github.kouseki224.petitdiary.ocr.PpOcrCore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// PP-OCRv6 small det+rec 本地推理；模型文件位于 assets/model/ppocr（许可与归属见同目录 NOTICE）
class PpOcrEngine(private val context: Context) : RecognitionEngine, LexiconRecognitionEngine {
    override val name = "ppocr-v6-small"
    private var coreRef: PpOcrCore? = null
    private var pixelScratch: IntArray? = null
    private val runMutex = Mutex()
    private val core: PpOcrCore
        get() = coreRef ?: run {
            val assets = context.assets
            val det = assets.open("model/ppocr/det.onnx").use { it.readBytes() }
            val rec = assets.open("model/ppocr/rec.onnx").use { it.readBytes() }
            val dict = assets.open("model/ppocr/keys.txt").bufferedReader().readLines().filter { it.isNotEmpty() }
            PpOcrCore(det, rec, dict).also { coreRef = it }
        }

    // 主识别与 UID 识别共用同一引擎，串行执行避免并发访问同一 ONNX 会话
    override suspend fun recognize(crop: Bitmap): RecognizeResult =
        runMutex.withLock { run(crop, emptyList()) }

    override suspend fun recognizeWithLexicon(crop: Bitmap, lexicon: List<String>): RecognizeResult =
        runMutex.withLock { run(crop, lexicon) }

    private fun run(crop: Bitmap, lexicon: List<String>): RecognizeResult {
        val start = System.currentTimeMillis()
        val w = crop.width
        val h = crop.height
        val px = pixelScratch?.takeIf { it.size == w * h }
            ?: IntArray(w * h).also { pixelScratch = it }
        crop.getPixels(px, 0, w, 0, 0, w, h)
        val lines = core.recognize(px, w, h, lexicon)
        return RecognizeResult(
            lines = lines.map {
                TextLine(
                    text = it.text,
                    confidence = it.confidence,
                    boundingBox = Rect(it.left, it.top, it.right, it.bottom),
                    lexicon = it.lexicon.map { c -> LexiconCandidate(c.text, c.score) },
                )
            },
            latencyMs = System.currentTimeMillis() - start,
            engineName = name,
        )
    }

    override fun close() {
        coreRef?.close()
        coreRef = null
    }
}
