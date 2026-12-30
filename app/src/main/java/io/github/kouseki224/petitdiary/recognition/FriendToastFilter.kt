package io.github.kouseki224.petitdiary.recognition

import io.github.kouseki224.petitdiary.util.ToastText
import io.github.kouseki224.petitdiary.util.ToastNoise

// 联机好友/同岛玩家播报的文本结构规则：
// 好友吐司通常是「无自身捕获动词的主行 + 正下方紧凑小号灰色昵称副行」，整槽跳过，不把副行昵称当未知物种。
object FriendToastFilter {
    private val FRIEND_MARKERS = listOf(
        "好友", "友邻", "队友", "同伴", "玩家", "拜访", "访客", "帮助", "赠送", "送给", "送来", "的渔获",
    )
    private val SELF_VERBS = listOf("钓到", "钓上", "捕获", "获得", "拾取", "恭喜")
    private val ATTR_LABELS = listOf(
        "新纪录", "新记录", "新发现", "已收录", "图鉴",
        "体长", "尺寸", "重量", "长度", "特大", "超大", "大号", "巨型", "迷你",
    )

    fun hasFriendMarker(text: String): Boolean = FRIEND_MARKERS.any { text.contains(it) }

    fun hasSelfCatchVerb(text: String): Boolean {
        if (SELF_VERBS.any { text.contains(it) }) return true
        val plus = Regex("[+＋]\\s*\\d")
        return plus.containsMatchIn(text)
    }

    // 属性/数量/焕彩/新图鉴副行不是好友昵称；物种名副行（堆叠换行）也保留
    fun isBenignSubline(text: String, isCatalogSpecies: Boolean): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return true
        if (isCatalogSpecies) return true
        if (Regex("^(?:[×xX*＋+]\\s*\\d+|\\+\\d+)$").matches(trimmed)) return true
        if (ToastText.isRadiant(trimmed)) return true
        if (ToastText.isNewCatch(trimmed)) return true
        if (ToastText.hasGainMarkers(trimmed)) return true
        if (ATTR_LABELS.any { trimmed.contains(it) }) return true
        if (Regex("\\d+(?:\\.\\d+)?\\s*(?:cm|CM|厘米|kg|KG|克|g|G|米|m|星)").containsMatchIn(trimmed)) return true
        if (ToastNoise.isUiText(trimmed)) return true
        return false
    }

    fun looksLikeNicknameSubline(text: String, isCatalogSpecies: Boolean): Boolean {
        val trimmed = text.trim()
        if (trimmed.length !in 2..16) return false
        if (isBenignSubline(trimmed, isCatalogSpecies)) return false
        if (trimmed.contains('。') || trimmed.contains('！') || trimmed.contains('？') ||
            trimmed.contains('，') || trimmed.contains('：')
        ) return false
        val hasWordChar = trimmed.any { it.isLetterOrDigit() || it in '\u4e00'..'\u9fff' }
        return hasWordChar
    }
}
