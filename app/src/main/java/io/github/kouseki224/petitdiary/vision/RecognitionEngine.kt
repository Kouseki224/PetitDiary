package io.github.kouseki224.petitdiary.vision

import android.graphics.Bitmap

data class TextLine(
    val text: String,
    val confidence: Float,
    val boundingBox: android.graphics.Rect?,
    val lexicon: List<LexiconCandidate> = emptyList(),
)

data class LexiconCandidate(val text: String, val score: Float)

data class RecognizeResult(
    val lines: List<TextLine>,
    val latencyMs: Long,
    val engineName: String,
)

interface RecognitionEngine {
    val name: String
    suspend fun recognize(crop: Bitmap): RecognizeResult
    fun close()
}

// 支持图鉴闭集评分的引擎（PP-OCRv6）：额外返回按 CTC 概率重打分的候选名
interface LexiconRecognitionEngine {
    suspend fun recognizeWithLexicon(crop: Bitmap, lexicon: List<String>): RecognizeResult
}
