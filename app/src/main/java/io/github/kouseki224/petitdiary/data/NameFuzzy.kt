package io.github.kouseki224.petitdiary.data

// 纯 JVM 名称近似匹配：供识别链路与回归测试共用。
// 命中顺序：片段/截断 → OCR 错字近似（允许 1 字差异，4 字及以上允许 2 字差异）。
object NameFuzzy {
    data class Entry(val name: String, val category: String)

    sealed class Result {
        data class Fuzzy(val names: List<String>) : Result()
        data class Ambiguous(val names: List<String>) : Result()
        data object NotFound : Result()
    }

    private const val MAX_CANDIDATES = 4

    fun find(text: String, entries: List<Entry>, allowNear: Boolean): Result {
        if (text.length < 2) return Result.NotFound
        if (text.endsWith("的") || text.endsWith("是")) return Result.NotFound
        if (text.any { it !in '\u4e00'..'\u9fff' }) return Result.NotFound
        val unique = entries.distinctBy { it.name }

        // 截断/片段：只接受文本比名字短的方向，避免把长句片段误配成物种
        val minLen = if (text.length == 2 && !allowNear) 3 else 2
        if (text.length > 2 || allowNear) {
            val hits = LinkedHashSet<String>()
            for (e in unique) {
                if (e.name == text) continue
                val floor = if (e.category == Category.FISH) minLen else minLen + 1
                if (e.name.length >= floor && e.name.contains(text)) hits.add(e.name)
            }
            if (hits.size == 1) return Result.Fuzzy(hits.toList())
            if (hits.size > 1) return Result.Ambiguous(hits.take(MAX_CANDIDATES))
        }

        // OCR 错字：2~3 字允许 1 字差异，4 字及以上允许 2 字差异（如 彩石旁皮 → 彩石鳑鲏）
        val nearFloor = if (allowNear) 2 else 3
        if (text.length >= nearFloor) {
            var best = Int.MAX_VALUE
            val bestNames = LinkedHashSet<String>()
            for (e in unique) {
                val name = e.name
                if (name == text) continue
                val minLen = minOf(name.length, text.length)
                val maxDist = if (minLen >= 4) 2 else 1
                if (kotlin.math.abs(name.length - text.length) > maxDist) continue
                val d = editDistance(text, name)
                if (d !in 1..maxDist) continue
                if (d < best) {
                    best = d
                    bestNames.clear()
                    bestNames.add(name)
                } else if (d == best) {
                    bestNames.add(name)
                }
            }
            if (bestNames.size == 1) return Result.Fuzzy(bestNames.toList())
            if (bestNames.size > 1) return Result.Ambiguous(bestNames.take(MAX_CANDIDATES))
        }
        return Result.NotFound
    }

    fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }
}
