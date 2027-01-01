package io.github.kouseki224.petitdiary.data

import android.content.Context
import io.github.kouseki224.petitdiary.util.TextNormalizer
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Species(
    val id: String,
    val name: String,
    val category: String,
    val aliases: List<String>,
    val iconPath: String?,
    val quality: String?,
    val location: String?,
    val season: String?,
    val time: String?,
    val weather: String?,
    val collection: String?,
    val source: String,
)

class CatalogRepository private constructor(context: Context) {
    private val db = AppDatabase.get(context)
    private val catalogDao = db.catalogDao()
    private val meta = context.getSharedPreferences("petitdiary-catalog-meta", Context.MODE_PRIVATE)
    private val loaded = CompletableDeferred<Unit>()

    @Volatile private var cache: List<Species> = emptyList()
    private val _speciesFlow = MutableStateFlow<List<Species>>(emptyList())
    val speciesFlow: StateFlow<List<Species>> = _speciesFlow
    @Volatile private var version: String = ""

    @Volatile private var normIndex: List<Pair<String, Species>> = emptyList()
    @Volatile private var fuzzyEntries: List<NameFuzzy.Entry> = emptyList()
    @Volatile private var lexiconNamesCache: List<String> = emptyList()
    @Volatile private var lexiconByCategory: Map<String, List<String>> = emptyMap()
    @Volatile private var containedKeys: List<Pair<String, Species>> = emptyList()
    @Volatile private var ambiguousVariantsById: Map<String, List<Species>> = emptyMap()

    val catalogVersion: String get() = version
    val lexiconNames: List<String> get() = lexiconNamesCache
    fun lexiconNamesFor(category: String?): List<String> =
        if (category == null) lexiconNamesCache else lexiconByCategory[category].orEmpty()

    // 识别 / 统计在冷启动时等待图鉴加载完成，避免用到空缓存
    suspend fun awaitReady() = loaded.await()

    private fun isBundledSource(source: String): Boolean =
        source.startsWith("内置图鉴")

    suspend fun loadBundled(context: Context) {
        try {
            val json = context.assets.open("catalog/catalog.json").bufferedReader().use { it.readText() }
            val bundledVersion = normalizeCatalogVersion(JSONObject(json).optString("catalogVersion", BUNDLED_VERSION))
            val bundled = parseUnified(json, source = BUNDLED_SOURCE)
            // 先把内置图鉴放进内存并标记就绪，保证识别链路不因数据库异常/迁移失败而空图鉴
            cache = bundled
            _speciesFlow.value = bundled
            version = bundledVersion
            rebuildIndex()
            loaded.complete(Unit)
            try {
                val existing = catalogDao.all()
                // 用户导入过图鉴则保留（包含旧版本升级前导入、尚无 meta 标记的数据）；旧内置来源不算导入
                val wasImported = meta.getBoolean(KEY_IMPORTED, false) ||
                    existing.any { !isBundledSource(it.source) }
                if (existing.isEmpty() || !wasImported) {
                    val sameBundled = existing.isNotEmpty() &&
                        meta.getString(KEY_VERSION, null) == bundledVersion &&
                        existing.all { isBundledSource(it.source) }
                    if (sameBundled) {
                        cache = existing.map { it.toSpecies() }
                    } else {
                        catalogDao.replaceAll(bundled.map { it.toEntity() })
                        cache = bundled
                    }
                    version = bundledVersion
                    saveMeta(imported = false, version = bundledVersion)
                } else {
                    val dbSpecies = existing.map { it.toSpecies() }
                    if (dbSpecies.isNotEmpty()) {
                        cache = dbSpecies
                        version = meta.getString(KEY_VERSION, null) ?: bundledVersion
                    }
                    if (!meta.getBoolean(KEY_IMPORTED, false)) saveMeta(imported = true, version = version)
                }
                rebuildIndex()
            } catch (t: Throwable) {
                // 数据库/迁移失败时降级为内置图鉴内存缓存，识别仍可用
                android.util.Log.e("CatalogRepository", "catalog db load failed, keep bundled catalog", t)
            }
        } catch (t: Throwable) {
            android.util.Log.e("CatalogRepository", "catalog asset load failed", t)
        } finally {
            loaded.complete(Unit)
        }
    }

    private fun saveMeta(imported: Boolean, version: String) {
        meta.edit().putBoolean(KEY_IMPORTED, imported).putString(KEY_VERSION, version).apply()
    }

    fun all(): List<Species> = cache
    fun byId(id: String) = cache.firstOrNull { it.id == id }

    fun exactMatch(raw: String): Species? {
        val text = TextNormalizer.normalize(raw)
        return normIndex.firstOrNull { it.first == text }?.second
    }

    // 整行含前缀/杂字时按最长包含匹配，优先完整长名（如「清白招潮蟹」不会被截成「招潮蟹」）
    fun longestContainedSpecies(raw: String, categoryHint: String? = null): Species? {
        val norm = TextNormalizer.normalize(raw)
        if (norm.isEmpty()) return null
        return CatalogNameResolver.longestContained(norm, containedKeys) {
            categoryHint != null && it.category == categoryHint
        }
    }

    // 某些短名本身也是图鉴条目，但同时也是更长物种名的子串（如 招潮蟹 ⊂ 清白招潮蟹/丑招潮蟹）
    fun ambiguousVariants(species: Species): List<Species> = ambiguousVariantsById[species.id].orEmpty()

    fun isAmbiguousShortName(species: Species): Boolean = ambiguousVariants(species).isNotEmpty()

    fun ambiguityFamily(species: Species, categoryHint: String? = null): List<Species> {
        if (!isAmbiguousShortName(species)) return listOf(species)
        val variants = ambiguousVariants(species).let { list ->
            if (categoryHint == null) list else list.sortedByDescending { it.category == categoryHint }
        }
        return listOf(species) + variants
    }

    fun matchName(raw: String, allowShortNear: Boolean = false): MatchResult {
        val text = TextNormalizer.normalize(raw)
        if (text.length < 2) return MatchResult.NotFound
        normIndex.firstOrNull { it.first == text }?.let { return MatchResult.Exact(it.second) }
        return when (val r = NameFuzzy.find(text, fuzzyEntries, allowShortNear)) {
            is NameFuzzy.Result.Fuzzy -> {
                speciesByNormName(r.names.first())?.let { MatchResult.Fuzzy(it) } ?: MatchResult.NotFound
            }
            is NameFuzzy.Result.Ambiguous -> {
                val list = r.names.mapNotNull { speciesByNormName(it) }.distinctBy { it.id }
                when {
                    list.isEmpty() -> MatchResult.NotFound
                    list.size == 1 -> MatchResult.Fuzzy(list.first())
                    else -> MatchResult.Ambiguous(list.take(4))
                }
            }
            NameFuzzy.Result.NotFound -> MatchResult.NotFound
        }
    }

    private fun speciesByNormName(norm: String): Species? =
        normIndex.firstOrNull { it.first == norm }?.second

    private fun rebuildIndex() {
        normIndex = cache.flatMap { s -> (listOf(s.name) + s.aliases).map { TextNormalizer.normalize(it) to s } }
        fuzzyEntries = normIndex.map { NameFuzzy.Entry(it.first, it.second.category) }
        lexiconNamesCache = cache.flatMap { s -> (listOf(s.name) + s.aliases) }
            .map { TextNormalizer.normalize(it) }
            .filter { it.isNotEmpty() }
            .distinct()
        lexiconByCategory = cache.groupBy { it.category }.mapValues { (_, list) ->
            list.flatMap { s -> (listOf(s.name) + s.aliases) }
                .map { TextNormalizer.normalize(it) }
                .filter { it.isNotEmpty() }
                .distinct()
        }
        containedKeys = normIndex
            .distinctBy { it.first }
            .filter { it.first.length >= 2 }
            .sortedByDescending { it.first.length }
        val normNames = cache.map { TextNormalizer.normalize(it.name) to it }
        ambiguousVariantsById = CatalogNameResolver.ambiguousVariantMap(normNames, { it.id })
    }

    private fun parseUnified(json: String, source: String): List<Species> {
        val obj = JSONObject(json)
        val arr = obj.getJSONArray("species")
        return (0 until arr.length()).map { i ->
            val s = arr.getJSONObject(i)
            val aliases = mutableListOf<String>()
            s.optJSONArray("aliases")?.let { a -> (0 until a.length()).forEach { aliases.add(a.getString(it)) } }
            Species(
                id = s.getString("id"),
                name = s.getString("name"),
                category = s.getString("category"),
                aliases = aliases,
                iconPath = s.optString("icon", null),
                quality = s.optString("quality", null),
                location = s.optString("location", null),
                season = s.optString("season", null),
                time = s.optString("time", null),
                weather = s.optString("weather", null),
                collection = s.optString("collection", null),
                source = source,
            )
        }
    }


    private fun Species.toEntity() = CatalogSpeciesEntity(
        id = id, name = name, category = category,
        aliasesJson = JSONArray(aliases).toString(), iconPath = iconPath,
        quality = quality, location = location, season = season,
        time = time, weather = weather, collection = collection, source = source,
    )

    private fun CatalogSpeciesEntity.toSpecies() = Species(
        id = id, name = name, category = category,
        aliases = runCatching {
            val a = JSONArray(aliasesJson); (0 until a.length()).map { a.getString(it) }
        }.getOrDefault(emptyList()),
        iconPath = iconPath, quality = quality, location = location,
        season = season, time = time, weather = weather, collection = collection, source = source,
    )

    sealed class MatchResult {
        data class Exact(val species: Species) : MatchResult()
        data class Fuzzy(val species: Species) : MatchResult()
        data class Ambiguous(val candidates: List<Species>) : MatchResult()
        object NotFound : MatchResult()
    }

    companion object {
        const val BUNDLED_VERSION = "1.0"
        private const val BUNDLED_SOURCE = "内置图鉴 1.0"
        private const val KEY_IMPORTED = "catalog_imported"
        private const val KEY_VERSION = "catalog_version"

        fun normalizeCatalogVersion(raw: String?): String {
            val value = raw?.trim().orEmpty()
            if (value.isEmpty() || value == BUNDLED_VERSION) return BUNDLED_VERSION
            if (value.startsWith("内置图鉴")) return BUNDLED_VERSION
            return value
        }

        @Volatile private var instance: CatalogRepository? = null
        fun get(context: Context): CatalogRepository = instance ?: synchronized(this) {
            instance ?: CatalogRepository(context).also { instance = it }
        }
    }
}
