package io.github.kouseki224.petitdiary.data

// 待确认列表准入档位：越高越严格，未确认项越少进入待确认
object PendingGate {
    const val LOW = "low"
    const val MEDIUM_LOW = "medium_low"
    const val MEDIUM = "medium"
    const val HIGH = "high"
    const val DEFAULT = HIGH
    val LEVELS = listOf(LOW, MEDIUM_LOW, MEDIUM, HIGH)

    data class Thresholds(
        val minRowConfidence: Float,
        val minBadgeContrast: Float,
        val minDarkRatio: Float,
        val minWhiteRatio: Float,
        val minConflictScore: Float,
        val minConflictMargin: Float,
        val minCandidateScore: Float,
        val allowTextClose: Boolean,
        val allowDialogueNewCue: Boolean,
    )

    fun normalize(level: String?): String =
        level?.lowercase()?.takeIf { it in LEVELS } ?: DEFAULT

    fun thresholds(level: String?): Thresholds = when (normalize(level)) {
        LOW -> Thresholds(
            minRowConfidence = 0.54f,
            minBadgeContrast = 32f,
            minDarkRatio = 0.28f,
            minWhiteRatio = 0.020f,
            minConflictScore = -0.65f,
            minConflictMargin = 0.06f,
            minCandidateScore = -0.70f,
            allowTextClose = true,
            allowDialogueNewCue = true,
        )
        MEDIUM -> Thresholds(
            minRowConfidence = 0.64f,
            minBadgeContrast = 46f,
            minDarkRatio = 0.40f,
            minWhiteRatio = 0.030f,
            minConflictScore = -0.32f,
            minConflictMargin = 0.14f,
            minCandidateScore = -0.30f,
            allowTextClose = true,
            allowDialogueNewCue = true,
        )
        HIGH -> Thresholds(
            minRowConfidence = 0.70f,
            minBadgeContrast = 52f,
            minDarkRatio = 0.44f,
            minWhiteRatio = 0.035f,
            minConflictScore = -0.18f,
            minConflictMargin = 0.18f,
            minCandidateScore = -0.15f,
            allowTextClose = false,
            allowDialogueNewCue = false,
        )
        else -> Thresholds(
            minRowConfidence = 0.60f,
            minBadgeContrast = 40f,
            minDarkRatio = 0.36f,
            minWhiteRatio = 0.026f,
            minConflictScore = -0.45f,
            minConflictMargin = 0.11f,
            minCandidateScore = -0.45f,
            allowTextClose = true,
            allowDialogueNewCue = true,
        )
    }

    fun label(level: String?): String = when (normalize(level)) {
        LOW -> "低"
        MEDIUM -> "中"
        HIGH -> "高"
        else -> "中低"
    }

    fun description(level: String?): String = when (normalize(level)) {
        LOW -> "宽松：尽量保留疑似项，适合想多核对一些内容时。"
        MEDIUM -> "中：较严格，只保留更接近图鉴或高置信冲突的候选。"
        HIGH -> "高（默认）：最严格，只保留闭集高置信疑似项，可能漏掉少量异常。"
        else -> "中低：适度收紧，减少界面或背景误入待确认。"
    }
}
