package io.github.kouseki224.petitdiary.data

data class AmbiguousResolution(
    val species: Species?,
    val candidates: List<Species>,
    val consensus: String,
)

// 短名同时是长名子串时的消歧：优先图标物种；图标不明确时用品质过滤候选，仍无法排除才回落 OCR 基础名
object AmbiguousSpeciesResolver {
    const val MIN_QUALITY_CONFIDENCE = 0.45f

    fun resolve(
        ocrBase: Species,
        family: List<Species>,
        iconCandidate: Species?,
        iconConfident: Boolean,
        observedQuality: String?,
        observedQualityConfidence: Float,
        ocrConfident: Boolean = true,
        categoryHint: String? = null,
    ): AmbiguousResolution {
        val knownQuality = observedQuality?.takeIf {
            it in Quality.ALL && it != Quality.UNKNOWN && observedQualityConfidence >= MIN_QUALITY_CONFIDENCE
        }
        val qualityMatches = if (knownQuality != null) {
            val matches = family.filter { it.quality == knownQuality }
            val preferred = if (categoryHint == null) emptyList() else matches.filter { it.category == categoryHint }
            if (preferred.isNotEmpty()) preferred else matches
        } else emptyList()
        fun accept(species: Species, consensus: String) =
            AmbiguousResolution(species, emptyList(), consensus)
        // 高置信 OCR 基础名不做硬拦截：证据不足或互相冲突时回落基础名，仅低置信候选才进待确认
        fun pending(candidates: List<Species>) = if (ocrConfident) {
            accept(ocrBase, "ocr-ambiguous-fallback")
        } else {
            AmbiguousResolution(
                null,
                candidates.distinctBy { it.id }.ifEmpty { family },
                "ocr-ambiguous",
            )
        }

        val iconInFamily = iconCandidate?.let { c -> family.firstOrNull { it.id == c.id } }
        if (iconConfident && iconCandidate != null) {
            if (iconInFamily != null && (knownQuality == null || iconCandidate.quality == knownQuality)) {
                val consensus = if (iconCandidate.id == ocrBase.id) "ocr+icon" else "ocr-ambiguous-icon"
                return accept(iconCandidate, consensus)
            }
            if (knownQuality != null && qualityMatches.isNotEmpty()) {
                if (qualityMatches.any { it.id == ocrBase.id }) {
                    return accept(ocrBase, "ocr-ambiguous-quality")
                }
                if (qualityMatches.size == 1) {
                    return accept(qualityMatches.first(), "ocr-ambiguous-quality")
                }
            }
            if (iconInFamily == null) {
                return pending(family + iconCandidate)
            }
            return pending(if (qualityMatches.isNotEmpty()) qualityMatches else family)
        }

        if (knownQuality != null && qualityMatches.isNotEmpty()) {
            if (qualityMatches.any { it.id == ocrBase.id }) {
                return accept(ocrBase, "ocr-ambiguous-quality")
            }
            if (qualityMatches.size == 1) {
                return accept(qualityMatches.first(), "ocr-ambiguous-quality")
            }
            return pending(qualityMatches)
        }

        // 图标/品质都无法给出反对证据时回到高置信 OCR，避免海胆、寄居蟹等基础种被硬门禁漏记
        return accept(ocrBase, "ocr-ambiguous-fallback")
    }
}
