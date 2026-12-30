package io.github.kouseki224.petitdiary.recognition

import android.graphics.Bitmap
import io.github.kouseki224.petitdiary.data.AccountUidReader
import io.github.kouseki224.petitdiary.data.CatalogRepository
import io.github.kouseki224.petitdiary.data.SettingsRepository
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.util.ToastText
import io.github.kouseki224.petitdiary.vision.LexiconRecognitionEngine
import io.github.kouseki224.petitdiary.vision.RecognitionEngine
import kotlin.math.max
import kotlin.math.roundToInt

data class ManualRadiantAnalysis(
    val species: Species?,
    val radiant: Boolean,
    val rawLines: List<String>,
    val source: String?,
    val uid: String?,
    val recognizedName: String? = null,
)

// 手动收录焕彩收藏时的本地截图识别：对话气泡优先，吐司区兜底，同时读取右下角 UID
object ManualRadiantAnalyzer {
    suspend fun analyze(
        bitmap: Bitmap,
        engine: RecognitionEngine,
        catalog: CatalogRepository,
        region: SettingsRepository.RegionRect,
        knownUids: Set<String>,
    ): ManualRadiantAnalysis {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return ManualRadiantAnalysis(null, false, emptyList(), null, null)

        var species: Species? = null
        var radiant = false
        var rawLines = emptyList<String>()
        var source: String? = null
        var recognizedName: String? = null
        var dialogueLines: List<String> = emptyList()

        // 1) 对话气泡路径：与自动识别 processDialogue 相同的 ROI 和解析器
        runCatching {
            val bubbleRoi = DialogueAssist.bubbleInteriorRoi(w, h)
            val bubbleBmp = crop(bitmap, bubbleRoi.x, bubbleRoi.y, bubbleRoi.w, bubbleRoi.h) ?: return@runCatching
            val bx = IntArray(bubbleRoi.w * bubbleRoi.h)
            bubbleBmp.getPixels(bx, 0, bubbleRoi.w, 0, 0, bubbleRoi.w, bubbleRoi.h)
            bubbleBmp.recycle()
            val step = max(2, (3f * h / 720f).roundToInt())
            val metrics = DialogueAssist.measureBubblePixels(bx, bubbleRoi.w, bubbleRoi.h, step)
            if (!metrics.hasCreamBubble) return@runCatching
            val textRoi = DialogueAssist.dialogueTextRoi(w, h)
            val textBmp = crop(bitmap, textRoi.x, textRoi.y, textRoi.w, textRoi.h) ?: return@runCatching
            val ocr = runCatching { engine.recognize(textBmp) }.getOrNull()
            textBmp.recycle()
            val lines = ocr?.lines?.map { it.text.trim() }?.filter { it.isNotEmpty() } ?: return@runCatching
            dialogueLines = lines
            val parsed = DialogueAssist.parse(lines) ?: return@runCatching
            val name = parsed.name
            var sp = name?.let { resolveSpecies(catalog, it) }
            var fromMention = false
            // 识别文案没带已知捕获动词（如「网到了」）时，仍允许从原文最长命中已收录物种
            if (sp == null && parsed.radiant) {
                sp = matchCatalogMention(catalog, parsed.raw)
                fromMention = sp != null
            }
            if (fromMention && sp != null) recognizedName = sp.name
            else if (!name.isNullOrBlank()) recognizedName = name
            else if (sp != null) recognizedName = sp.name
            if (sp != null || parsed.radiant || !name.isNullOrBlank()) {
                species = sp
                radiant = parsed.radiant || ToastText.isRadiant(parsed.raw)
                rawLines = lines
                source = "dialogue"
            }
        }

        // 2) 吐司捕获区路径：对话没给出完整物种/焕彩时兜底
        if (species == null || !radiant) {
            runCatching {
                val left = (region.left * w).toInt().coerceIn(0, w - 2)
                val top = (region.top * h).toInt().coerceIn(0, h - 2)
                val right = (region.right * w).toInt().coerceIn(left + 1, w)
                val bottom = (region.bottom * h).toInt().coerceIn(top + 1, h)
                val cropBmp = crop(bitmap, left, top, right - left, bottom - top) ?: return@runCatching
                val eng = engine
                val ocr = runCatching {
                    if (eng is LexiconRecognitionEngine && catalog.lexiconNames.isNotEmpty()) {
                        eng.recognizeWithLexicon(cropBmp, catalog.lexiconNames)
                    } else {
                        eng.recognize(cropBmp)
                    }
                }.getOrNull()
                cropBmp.recycle()
                val lines = ocr?.lines ?: return@runCatching
                val texts = lines.map { it.text.trim() }.filter { it.isNotEmpty() }
                if (texts.isEmpty()) return@runCatching
                val joined = texts.joinToString("")
                val toastRadiant = ToastText.isRadiant(joined) || texts.any { ToastText.isRadiant(it) }
                var toastSpecies: Species? = null
                var matchedCleaned: String? = null
                var firstCleaned: String? = null
                for (line in lines) {
                    val raw = line.text
                    val cleaned = ToastText.clean(raw)
                    if (firstCleaned.isNullOrBlank() && cleaned.length in 2..12) firstCleaned = cleaned
                    val direct = matchClean(catalog, cleaned) ?: matchClean(catalog, ToastText.fixOcrTypos(cleaned))
                    if (direct != null) {
                        toastSpecies = direct
                        matchedCleaned = cleaned.takeIf { it.isNotBlank() } ?: direct.name
                        break
                    }
                    val lexName = line.lexicon.firstOrNull { catalog.exactMatch(it.text) != null }?.text
                    val lexSpecies = lexName?.let { catalog.exactMatch(it) }
                    if (lexSpecies != null) {
                        toastSpecies = lexSpecies
                        matchedCleaned = lexName ?: lexSpecies.name
                        break
                    }
                }
                if (toastSpecies == null) {
                    val cleaned = ToastText.clean(joined)
                    if (firstCleaned.isNullOrBlank() && cleaned.length in 2..12) firstCleaned = cleaned
                    val joinedSpecies = matchClean(catalog, cleaned)
                    if (joinedSpecies != null) {
                        toastSpecies = joinedSpecies
                        matchedCleaned = cleaned.takeIf { it.isNotBlank() } ?: joinedSpecies.name
                    }
                }
                if (toastSpecies != null || toastRadiant) {
                    if (species == null) species = toastSpecies
                    if (recognizedName == null) {
                        recognizedName = matchedCleaned?.takeIf { it.isNotBlank() } ?: toastSpecies?.name
                    }
                    radiant = radiant || toastRadiant
                    if (rawLines.isEmpty()) rawLines = texts
                    source = if (source == null) "toast" else source
                } else {
                    if (recognizedName == null) recognizedName = firstCleaned
                    if (rawLines.isEmpty()) rawLines = texts
                }
            }
        }
        if (rawLines.isEmpty() && dialogueLines.isNotEmpty()) {
            rawLines = dialogueLines
            if (source == null) source = "dialogue"
        }

        // 3) 右下角 UID：同 AccountUidReader 自动识别路径
        val uid = runCatching {
            val roi = AccountUidReader.uidRoi(w, h)
            val uidBmp = crop(bitmap, roi[0], roi[1], roi[2], roi[3]) ?: return@runCatching null
            val ocr = runCatching { engine.recognize(uidBmp) }.getOrNull()
            uidBmp.recycle()
            val pairs = ocr?.lines?.map { it.text to it.confidence } ?: return@runCatching null
            AccountUidReader.parseUid(pairs, knownUids)
        }.getOrNull()

        return ManualRadiantAnalysis(
            species = species,
            radiant = radiant,
            rawLines = rawLines,
            source = source,
            uid = uid,
            recognizedName = recognizedName,
        )
    }

    private fun matchClean(catalog: CatalogRepository, cleaned: String): Species? {
        if (cleaned.length < 2) return null
        catalog.exactMatch(cleaned)?.let { return it }
        return when (val m = catalog.matchName(cleaned, allowShortNear = true)) {
            is CatalogRepository.MatchResult.Exact -> m.species
            is CatalogRepository.MatchResult.Fuzzy -> m.species
            else -> null
        }
    }

    private fun matchCatalogMention(catalog: CatalogRepository, raw: String): Species? {
        if (raw.isBlank()) return null
        val entries = ArrayList<Pair<String, Species>>()
        for (sp in catalog.all()) {
            entries.add(sp.name to sp)
            sp.aliases.forEach { alias -> if (alias.isNotBlank()) entries.add(alias.trim() to sp) }
        }
        return DialogueAssist.findLongestMention(raw, entries)
    }

    private fun resolveSpecies(catalog: CatalogRepository, rawName: String): Species? {
        val cleaned = ToastText.clean(rawName)
        if (cleaned.length < 2) return null
        catalog.exactMatch(cleaned)?.let { return it }
        val fixed = ToastText.fixOcrTypos(cleaned)
        if (fixed != cleaned) catalog.exactMatch(fixed)?.let { return it }
        return matchClean(catalog, cleaned)
    }

    private fun crop(bitmap: Bitmap, x: Int, y: Int, w: Int, h: Int): Bitmap? {
        if (w <= 0 || h <= 0) return null
        val left = x.coerceIn(0, max(0, bitmap.width - 1))
        val top = y.coerceIn(0, max(0, bitmap.height - 1))
        val width = w.coerceIn(1, bitmap.width - left)
        val height = h.coerceIn(1, bitmap.height - top)
        return runCatching { Bitmap.createBitmap(bitmap, left, top, width, height) }.getOrNull()
    }
}
