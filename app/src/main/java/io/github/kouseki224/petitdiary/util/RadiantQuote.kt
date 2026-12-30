package io.github.kouseki224.petitdiary.util

object RadiantQuote {
    private val SENTENCE_BREAK = Regex("[。！？!?\\n]+")
    private val WHITESPACE = Regex("[\\s\\u00A0]+")
    private val TRIM_CHARS = charArrayOf(
        '，', ',', '。', '.', '！', '!', '？', '?', '：', ':', '；', ';', '、',
        '"', '\'', '“', '”', '‘', '’', '「', '」', '『', '』', '【', '】', '(', ')', '（', '）', ' ',
    )
    private val CATCH_CUES = listOf(
        "抓到了", "捉到了", "捕到了", "网到了", "夹到了", "捡到了", "拾到了",
        "钓到了", "钓上了", "捕获了", "获得了", "发现了",
    )
    private val RADIANT_WORDS = listOf(
        "焕彩个体", "煥彩个体", "焕采个体", "煥采个体",
        "换彩个体", "炫彩个体", "焕彩", "煥彩", "焕采", "煥采", "换彩", "炫彩",
    )

    fun fallback(speciesName: String): String =
        "“抓到了${speciesName.trim()}的焕彩个体。”"

    fun resolve(speciesName: String, rawLines: List<String>, recognizedName: String? = null): String =
        fromOcr(speciesName, rawLines, recognizedName) ?: fallback(speciesName)

    fun fromOcr(speciesName: String, rawLines: List<String>, recognizedName: String? = null): String? {
        val names = listOfNotNull(speciesName, recognizedName)
            .map { normalize(it) }
            .filter { it.length >= 2 }
            .distinct()
        if (names.isEmpty()) return null
        val lines = rawLines.map { it.replace(WHITESPACE, "").trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val joined = lines.joinToString("")
        val candidates = buildList {
            addAll(lines)
            addAll(SENTENCE_BREAK.split(joined))
            lines.forEach { addAll(SENTENCE_BREAK.split(it)) }
        }.map { it.trim() }.filter { it.length >= 4 }.distinct()

        var best: String? = null
        var bestScore = Int.MIN_VALUE
        for (cand in candidates) {
            val norm = normalize(cand)
            val nameHit = names.any { norm.contains(it) }
            if (!nameHit) continue
            val hasRadiant = ToastText.isRadiant(cand) && RADIANT_WORDS.any { cand.contains(it) }
            if (!hasRadiant) continue
            val hasIndividual = norm.contains("个体") || norm.contains("個體") ||
                norm.contains("个休") || norm.contains("个件") || norm.contains("個休") || norm.contains("個件")
            if (!hasIndividual) continue
            val hasRadiantIndividual = RADIANT_WORDS.take(6).any { cand.contains(it) }
            val cueHit = CATCH_CUES.any { cand.contains(it) }
            val oldSlogan = cand.contains("焕发了新光彩") || cand.contains("焕发新光彩") ||
                cand.contains("更好的生态") || cand.contains("让生物焕发")
            var score = 0
            if (oldSlogan) score -= 12
            if (hasIndividual) score += 5
            if (hasRadiantIndividual) score += 4
            if (cueHit) score += 3
            if (norm.length in 8..36) score += 2
            val nameIndex = names.map { norm.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: -1
            if (nameIndex > 0) score += 2
            if (nameIndex > 0 && norm.indexOf("个体") > nameIndex) score += 1
            if (norm.length > 48) score -= 4
            if (score > bestScore) {
                bestScore = score
                best = cand
            }
        }
        val chosen = best ?: return null
        return wrap(chosen, names)
    }

    private fun wrap(sentence: String, names: List<String>): String {
        var text = sentence.trim()
        val cueIndex = CATCH_CUES.map { text.indexOf(it) }.filter { it in 1..8 }.minOrNull()
        if (cueIndex != null) text = text.substring(cueIndex)
        if (text.length > 56) {
            val nameIdx = names.map { text.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: 0
            val markerIdx = RADIANT_WORDS.map { text.indexOf(it) }.filter { it >= 0 }.minOrNull()
            val end = if (markerIdx != null) {
                val maybeEnd = markerIdx + RADIANT_WORDS.filter { text.startsWith(it, markerIdx) }.maxOfOrNull { it.length }.let { len ->
                    if (text.startsWith("个体", markerIdx + (len ?: 0)) || text.startsWith("個體", markerIdx + (len ?: 0))) {
                        markerIdx + (len ?: 0) + 2
                    } else {
                        markerIdx + (len ?: 2)
                    }
                }
                maybeEnd.coerceAtMost(text.length)
            } else {
                text.length
            }
            val start = (nameIdx - 14).coerceAtLeast(0)
            text = text.substring(start, end.coerceAtLeast(start + 1))
        }
        text = text.trim { it in TRIM_CHARS }
        if (text.isEmpty()) return fallback(names.firstOrNull() ?: "")
        val body = text.trimEnd('。', '，', ',', '.', '！', '!', '？', '?')
        return "“$body。”"
    }

    private fun normalize(raw: String): String =
        raw.filter { it.isLetterOrDigit() }
}
