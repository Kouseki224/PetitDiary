package io.github.kouseki224.petitdiary.data

// 品质展示与排序统一口径：焕彩整体优先，焕彩内部按基础品质金 > 紫 > 普通 > 未知，其次非焕彩金 > 紫 > 普通 > 未知
object QualityOrder {
    const val RADIANT = "radiant"

    fun isRadiantValue(quality: String?): Boolean = quality == RADIANT

    fun rank(quality: String?, radiant: Boolean): Int {
        val base = when (quality) {
            Quality.GOLD -> 0
            Quality.PURPLE -> 1
            Quality.GRAY -> 2
            else -> 3
        }
        return if (radiant) base else 4 + base
    }

    fun label(quality: String?, radiant: Boolean): String {
        if (radiant) return "焕彩"
        return when (quality) {
            Quality.GOLD -> "金色"
            Quality.PURPLE -> "紫色"
            Quality.GRAY -> "灰色"
            else -> "未知"
        }
    }

    fun shortLabel(quality: String?, radiant: Boolean): String {
        if (radiant) return "焕"
        return when (quality) {
            Quality.GOLD -> "金"
            Quality.PURPLE -> "紫"
            Quality.GRAY -> "普"
            else -> "?"
        }
    }
}
