package io.github.kouseki224.petitdiary.recognition

import io.github.kouseki224.petitdiary.util.ToastNoise
import io.github.kouseki224.petitdiary.util.ToastText
import kotlin.math.abs
import kotlin.math.max

// 焕彩标记归属：本行自带物种/弹窗证据时只标记本行，不向同屏其他堆叠弹窗传播；
// 只有不带物种的焕彩描述副行（如「更好的生态让生物焕发了新光彩！」）才归给最近的一条收获行。
internal fun attributeRadiantRows(
    rows: List<List<LineBox>>,
    matches: List<RowMatch>,
): List<Boolean> {
    if (rows.isEmpty()) return emptyList()
    val own = rows.map { r -> ToastText.isRadiant(r.joinToString("") { it.text.trim() }) }
    val result = BooleanArray(rows.size) { i ->
        own[i] && matches.getOrNull(i)?.let { it.species != null || it.toastLike } == true
    }
    if (own.none { it }) return result.toList()
    val lefts = rows.map { r -> r.minOf { it.left } }
    val cys = rows.map { r -> r.map { it.cy }.average().let { if (it.isNaN()) 0f else it.toFloat() } }
    val heights = rows.map { r -> r.map { it.height }.average().let { if (it.isNaN()) 1f else it.toFloat() } }
    val mainRows = rows.indices.filter { i ->
        matches.getOrNull(i)?.let { it.species != null || it.toastLike } == true
    }
    if (mainRows.isEmpty()) return result.toList()

    for (j in rows.indices) {
        if (!own[j]) continue
        val mj = matches.getOrNull(j)
        // 已带物种或本身像收获弹窗的行只标记自己，避免多行堆叠时把旁边正常弹窗染成焕彩
        if (mj?.species != null || mj?.toastLike == true) continue
        if (ToastNoise.isUiText(ToastText.clean(rows[j].joinToString("") { it.text.trim() }))) continue
        var best = -1
        var bestScore = Float.MAX_VALUE
        for (i in mainRows) {
            if (i == j) continue
            val hMax = max(max(heights[i], heights[j]), 1f)
            val dy = abs(cys[i] - cys[j])
            val dx = abs(lefts[i] - lefts[j])
            if (dy > hMax * 1.8f || dx > hMax * 2.0f) continue
            val mi = matches.getOrNull(i)
            val score = dy + dx * 0.25f + if (mi?.species != null) 0f else hMax * 0.6f
            if (score < bestScore) {
                bestScore = score
                best = i
            }
        }
        if (best >= 0) result[best] = true
    }
    return result.toList()
}
