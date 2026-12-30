package io.github.kouseki224.petitdiary.util

object OverlayText {
    // 悬浮窗计数单位随当日收获分类变化：纯鱼=条，纯虫/岸=只，混合=个
    fun catchUnit(fish: Int, insect: Int, shore: Int): String = when {
        fish > 0 && insect == 0 && shore == 0 -> "条"
        fish == 0 && (insect > 0 || shore > 0) -> "只"
        else -> "个"
    }

    fun tickerLabel(name: String, count: Int, radiant: Boolean): String {
        val suffix = if (count > 1) "×$count" else "+1"
        return if (radiant) "✦ $name $suffix" else "$name $suffix"
    }
}
