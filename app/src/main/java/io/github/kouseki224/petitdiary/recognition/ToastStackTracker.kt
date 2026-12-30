package io.github.kouseki224.petitdiary.recognition

import io.github.kouseki224.petitdiary.data.Species

// 一行弹窗的匹配结果。species 仅在自动确认时非空；待确认行 species == null 且 toastLike == true。
// ocr* 保存 OCR/闭集评分，icon* 保存图标模型复核，consensus 记录最终证据组合。
data class RowMatch(
    val key: String,
    val displayText: String,
    val species: Species?,
    val fuzzy: Boolean,
    val candidates: List<Species>,
    val toastLike: Boolean,
    val ocrTexts: List<String>,
    val radiant: Boolean = false,
    val ocrCandidate: Species? = species,
    val ocrConfident: Boolean = species != null && !fuzzy,
    val ocrScore: Float = 0f,
    val ocrMargin: Float = 0f,
    val iconSpecies: Species? = null,
    val iconCosine: Float = 0f,
    val iconMargin: Float = 0f,
    val iconQuality: String = "",
    val iconQualityProb: Float = 0f,
    val iconRadiant: Boolean = false,
    val iconState: String = "",
    val consensus: String = "",
)

// 堆叠弹窗计数器：同屏多行（多只昆虫/连续收获堆叠）按名字计数，
// 只在计数上升时发射增量；同一名字堆叠 N 行补发 N 次。
// 计数在整屏无弹窗约 400ms 后清零，下一次出现重新计。
class ToastStackTracker(private val resetGraceMs: Long = 400) {
    private val counts = LinkedHashMap<String, Int>()
    private val absent = HashMap<String, Int>()
    private var lastToastLikeTs = 0L

    @Synchronized
    fun update(ts: Long, rows: List<RowMatch>): List<RowMatch> {
        val active = rows.filter { it.toastLike }
        if (active.isEmpty()) {
            if (counts.isNotEmpty() && ts - lastToastLikeTs >= resetGraceMs) {
                counts.clear()
                absent.clear()
            }
            return emptyList()
        }
        lastToastLikeTs = ts
        val cur = LinkedHashMap<String, RowMatch>()
        for (r in active) {
            val prev = cur[r.key]
            if (prev == null) cur[r.key] = r
        }
        // 连续两帧没出现的名字才移除计数：单帧 OCR 漏读不触发重复发射
        val it = counts.keys.iterator()
        while (it.hasNext()) {
            val k = it.next()
            if (cur.containsKey(k)) {
                absent.remove(k)
            } else {
                val n = (absent[k] ?: 0) + 1
                if (n >= 2) {
                    it.remove()
                    absent.remove(k)
                } else {
                    absent[k] = n
                }
            }
        }
        val out = mutableListOf<RowMatch>()
        for ((k, row) in cur) {
            val c = active.count { it.key == k }
            val prev = counts[k] ?: 0
            if (c > prev) {
                counts[k] = c
                repeat(c - prev) { out.add(row) }
            }
        }
        return out
    }

    @Synchronized
    fun reset() {
        counts.clear()
        absent.clear()
        lastToastLikeTs = 0L
    }
}
