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
    private val PLUS_NUM = Regex("[+＋]\\s*\\d")
    private val QTY_ONLY = Regex("^(?:[×xX*＋+]\\s*\\d+|\\+\\d+)$")
    private val ATTR_UNIT = Regex("\\d+(?:\\.\\d+)?\\s*(?:cm|CM|厘米|kg|KG|克|g|G|米|m|星)")
    private val CLOCK_TIME = Regex("\\d{1,2}[:：]\\d{2}")

    fun hasFriendMarker(text: String): Boolean = FRIEND_MARKERS.any { text.contains(it) }

    fun hasSelfCatchVerb(text: String): Boolean {
        if (SELF_VERBS.any { text.contains(it) }) return true
        return PLUS_NUM.containsMatchIn(text)
    }

    // 属性/数量/焕彩/新图鉴副行不是好友昵称；物种名副行（堆叠换行）也保留
    fun isBenignSubline(text: String, isCatalogSpecies: Boolean): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return true
        if (isCatalogSpecies) return true
        if (QTY_ONLY.matches(trimmed)) return true
        if (ToastText.isRadiant(trimmed)) return true
        if (ToastText.isNewCatch(trimmed)) return true
        if (ToastText.hasGainMarkers(trimmed)) return true
        if (ATTR_LABELS.any { trimmed.contains(it) }) return true
        if (ATTR_UNIT.containsMatchIn(trimmed)) return true
        if (CLOCK_TIME.containsMatchIn(trimmed)) return true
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

    private fun normalizedSkipNames(names: Collection<String>): Set<String> = names
        .flatMap { listOf(SelfNicknameReader.normalize(it), SelfNicknameReader.normalize(ToastText.clean(it))) }
        .filter { it.length >= 2 }
        .toSet()

    fun matchesSkipNickname(text: String, isCatalogSpecies: Boolean, skipNames: Collection<String>): Boolean {
        val skip = normalizedSkipNames(skipNames)
        if (skip.isEmpty()) return false
        val variants = listOf(
            SelfNicknameReader.normalize(text),
            SelfNicknameReader.normalize(ToastText.clean(text)),
        ).filter { it.isNotEmpty() }
        if (variants.any { it in skip }) return true
        if (isCatalogSpecies) return false
        val compact = text.trim()
        if (compact.length > 24) return false
        if (compact.any { it in "。！？，：；" }) {
            // 短昵称副行允许冒号/标点（如「小明：星野」），完整句或带捕获动词的文本不做包含匹配
            if (compact.length > 16 || ToastText.hasGainMarkers(compact)) return false
        }
        return variants.any { norm -> skip.any { norm.contains(it) } }
    }

    data class RowGeo(
        val text: String,
        val height: Float,
        val left: Float,
        val right: Float,
        val cy: Float,
    )

    data class SlotDrops(
        val drop: Set<Int>,
        val hits: List<Pair<String, String>>,
    )

    // 好友播报的昵称/好友标记在副行，必须连同上方主行整槽剔除，不能只丢副行。
    fun findFriendSlotDrops(
        rows: List<RowGeo>,
        catalogFlags: List<Boolean>,
        skipNames: Collection<String>,
    ): SlotDrops {
        if (rows.isEmpty()) return SlotDrops(emptySet(), emptyList())
        val drop = mutableSetOf<Int>()
        val hits = mutableListOf<Pair<String, String>>()

        fun flagAt(index: Int): Boolean = catalogFlags.getOrElse(index) { false }

        fun aligned(main: RowGeo, sub: RowGeo): Boolean {
            val mainW = (main.right - main.left).coerceAtLeast(1f)
            val subW = (sub.right - sub.left).coerceAtLeast(1f)
            val leftDiff = kotlin.math.abs(sub.left - main.left)
            val overlap = minOf(main.right, sub.right) - maxOf(main.left, sub.left)
            return leftDiff <= main.height * 3.2f || overlap >= minOf(mainW, subW) * 0.30f
        }

        fun pairMainAbove(subIndex: Int): Int? {
            val sub = rows[subIndex]
            var best: Int? = null
            var bestGap = Float.MAX_VALUE
            for (i in 0 until subIndex) {
                if (i in drop) continue
                val main = rows[i]
                if (main.height <= 0f) continue
                val gap = (sub.cy - sub.height / 2f) - (main.cy + main.height / 2f)
                if (gap < -main.height * 0.25f || gap > main.height * 0.95f) continue
                val dy = sub.cy - main.cy
                if (dy < main.height * 0.35f || dy > main.height * 2.1f) continue
                if (sub.height < main.height * 0.18f || sub.height > main.height * 1.2f + 4f) continue
                if (!aligned(main, sub)) continue
                if (hasSelfCatchVerb(main.text)) continue
                if (!flagAt(i) && isBenignSubline(main.text, isCatalogSpecies = false)) continue
                if (gap < bestGap) {
                    bestGap = gap
                    best = i
                }
            }
            return best
        }

        fun markSublineSlot(index: Int, reason: String) {
            if (index in drop) return
            val sub = rows[index]
            // 跳过名单命中时，即使昵称过长或带标点，只要不是图鉴物种/属性副行，同样连同上方主行整槽剔除
            val looksLikeSubline = looksLikeNicknameSubline(sub.text, flagAt(index)) ||
                hasFriendMarker(sub.text) ||
                (!flagAt(index) && !isBenignSubline(sub.text, isCatalogSpecies = false))
            val mainIndex = if (looksLikeSubline) pairMainAbove(index) else null
            drop.add(index)
            if (mainIndex != null) drop.add(mainIndex)
            val mainText = mainIndex?.let { ToastText.clean(rows[it].text).ifEmpty { rows[it].text } } ?: ""
            hits.add((mainText.ifBlank { "好友播报" }) to ToastText.clean(sub.text).ifEmpty { sub.text })
        }

        for (i in rows.indices) {
            val text = rows[i].text
            if (text.isBlank()) continue
            val cleaned = ToastText.clean(text)
            if (hasFriendMarker(text) || hasFriendMarker(cleaned)) {
                markSublineSlot(i, cleaned.ifEmpty { text })
                continue
            }
            if (matchesSkipNickname(text, flagAt(i), skipNames)) {
                markSublineSlot(i, cleaned.ifEmpty { text })
            }
        }

        for (i in rows.indices) {
            if (i in drop) continue
            val main = rows[i]
            if (main.height <= 0f) continue
            if (hasSelfCatchVerb(main.text)) continue
            if (!flagAt(i) && isBenignSubline(main.text, isCatalogSpecies = false)) continue
            val mainClean = ToastText.clean(main.text)
            for (j in i + 1 until rows.size) {
                if (j in drop) continue
                val sub = rows[j]
                val dy = sub.cy - main.cy
                if (dy < main.height * 0.35f) continue
                if (dy > main.height * 2.1f) break
                val gap = (sub.cy - sub.height / 2f) - (main.cy + main.height / 2f)
                if (gap < -main.height * 0.25f || gap > main.height * 0.95f) continue
                if (sub.height < main.height * 0.18f || sub.height > main.height * 1.2f + 4f) continue
                if (!aligned(main, sub)) continue
                if (hasSelfCatchVerb(sub.text)) continue
                if (!looksLikeNicknameSubline(sub.text, flagAt(j))) continue
                drop.add(i)
                drop.add(j)
                hits.add(mainClean.ifEmpty { main.text } to sub.text)
                break
            }
        }
        return SlotDrops(drop, hits)
    }
}
