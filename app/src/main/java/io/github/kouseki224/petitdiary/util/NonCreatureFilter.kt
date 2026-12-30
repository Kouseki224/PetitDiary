package io.github.kouseki224.petitdiary.util

// 已知识别噪声：游戏内作物/食材/料理等非生物名称，避免被待确认或模糊匹配当作收货物种。
object NonCreatureFilter {
    private val GRADE_PREFIXES = listOf(
        "梦幻果王", "果王", "瘦小", "奇异", "丰硕", "特大", "巨型", "精品", "新鲜",
    )
    private val DISH_SUFFIXES = listOf(
        "蛋糕", "面包", "披萨", "汉堡", "三明治", "沙拉", "果汁", "果茶", "花茶",
        "奶茶", "奶昔", "布丁", "饼干", "冰淇淋", "炒饭", "烩饭", "拉面", "寿司",
        "烤串", "果酱", "汽水", "苏打", "浓汤", "龙虾汤", "鲜汤", "米饭", "意面",
    )

    fun isNonCreature(
        cleaned: String,
        names: Set<String>,
        isCatalogSpeciesExact: (String) -> Boolean,
    ): Boolean {
        if (cleaned.isEmpty()) return false
        if (isCatalogSpeciesExact(cleaned)) return false
        if (cleaned in names) return true
        for (prefix in GRADE_PREFIXES) {
            if (cleaned.startsWith(prefix) && cleaned.length > prefix.length) {
                val rest = cleaned.substring(prefix.length)
                if (rest in names) return true
            }
        }
        for (suffix in DISH_SUFFIXES) {
            if (cleaned.endsWith(suffix) && cleaned.length > suffix.length) return true
        }
        return false
    }
}
