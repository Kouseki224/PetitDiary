package io.github.kouseki224.petitdiary.data

// 相似物种名解析：优先完整长名，并标出既是独立物种又是更长物种名子串的短名
object CatalogNameResolver {
    fun <T> longestContained(
        rawNorm: String,
        normalizedEntries: List<Pair<String, T>>,
        minLength: Int = 2,
    ): T? = normalizedEntries
        .asSequence()
        .filter { it.first.length >= minLength && it.first.length < rawNorm.length && rawNorm.contains(it.first) }
        .maxByOrNull { it.first.length }
        ?.second

    fun <T> ambiguousVariantMap(
        normalizedEntries: List<Pair<String, T>>,
        idOf: (T) -> String,
        minLength: Int = 2,
    ): Map<String, List<T>> {
        val unique = normalizedEntries.distinctBy { it.first }
        val out = LinkedHashMap<String, List<T>>()
        for ((shortNorm, shortItem) in unique) {
            if (shortNorm.length < minLength) continue
            val shortId = idOf(shortItem)
            val variants = unique
                .filter { (longNorm, longItem) ->
                    idOf(longItem) != shortId &&
                        longNorm.length > shortNorm.length &&
                        longNorm.contains(shortNorm)
                }
                .map { it.second }
                .distinctBy { idOf(it) }
            if (variants.isNotEmpty()) out[shortId] = variants
        }
        return out
    }
}
