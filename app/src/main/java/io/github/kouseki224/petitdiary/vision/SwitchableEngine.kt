package io.github.kouseki224.petitdiary.vision

import android.content.Context
import android.graphics.Bitmap

// 固定使用 PP-OCRv6 + 图鉴闭集评分；ML Kit 已移除
class SwitchableEngine(context: Context) : RecognitionEngine, LexiconRecognitionEngine {
    private val ppocr = PpOcrEngine(context)

    override val name: String get() = ppocr.name

    override suspend fun recognize(crop: Bitmap): RecognizeResult = ppocr.recognize(crop)

    override suspend fun recognizeWithLexicon(crop: Bitmap, lexicon: List<String>): RecognizeResult =
        ppocr.recognizeWithLexicon(crop, lexicon)

    override fun close() = ppocr.close()
}
