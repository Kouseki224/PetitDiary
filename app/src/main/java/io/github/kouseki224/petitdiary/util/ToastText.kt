package io.github.kouseki224.petitdiary.util

// 收获弹窗文本清洗：去掉动词前缀与数量后缀，只留物种名。
// 只在识别链路使用，图鉴名归一化仍走 TextNormalizer。
object ToastText {
    private val PREFIXES = listOf(
        "恭喜", "获得了", "钓到了", "钓上了", "钓了", "抓到了", "捕到了", "捉到了",
        "网到了", "夹到了", "捕获了", "捡到了", "拾到了",
        "获得", "钓到", "钓上", "抓到", "捕到", "捉到", "网到", "夹到", "捕获", "捡到", "拾到",
    )

    private val QTY_SUFFIX = Regex("(?:[×xX*＋+]\\s*\\d+\\s*(?:条|尾|个|只|份)?|\\d+\\s*(?:条|尾|个|只|份))+\\s*$")
    private val LEADING_BONUS = Regex("^\\+\\d+")
    // 焕彩等标记后缀：只去掉名字后的标记，不影响正常名称
    private val RADIANT_SUFFIX = Regex("(?:的?[焕煥]彩(?:个体|個體)|[（(\\[【·•\\s]+[焕煥]彩[）)\\]】]?|的?[焕煥]彩$).*$")
    // 只认完整动词，避免「钓鱼佬」这类玩家 ID 因裸「钓」字被当成收获弹窗
    private val GAIN_MARKERS = listOf("恭喜", "获得", "钓到", "钓上", "钓了", "抓到", "捕到", "捉到", "网到", "夹到", "捕获", "捡到", "拾到")

    fun clean(raw: String): String {
        var s = raw.trim()
        s = s.replace(LEADING_BONUS, "")
        s = s.replace(RADIANT_SUFFIX, "")
        s = s.replace(QTY_SUFFIX, "")
        var changed = true
        while (changed) {
            changed = false
            for (p in PREFIXES) {
                if (s.startsWith(p) && s.length > p.length) {
                    s = s.substring(p.length)
                    changed = true
                }
            }
        }
        // 任务进度/说明文本常带数字或百分号（如 捕获鲑鱼0/3）：数量已经剥离，剩余仍含数字/% 直接拒绝，
        // 避免 TextNormalizer 把数字过滤后误命中图鉴
        if (s.any { it.isDigit() } || s.contains('%') || s.contains('％')) return ""
        return TextNormalizer.normalize(s)
    }

    // 识别文本是否带焕彩标记（繁→简后匹配中文关键词，兼容英文 radiant）
    private val RADIANT_MARKERS = listOf(
        "焕彩个体", "煥彩个体", "焕采个体", "煥采个体",
        "换彩个体", "炫彩个体", "烷彩个体", "烧彩个体", "烁彩个体", "烛彩个体", "烦彩个体",
        "换采个体", "炫采个体", "焕彩个休", "焕彩个件", "换彩个休", "换彩个件",
        "的换彩", "的烷彩", "的烧彩", "的烁彩", "的烛彩",
        "【换彩", "（换彩", "(换彩", "[换彩", "【烷彩", "【烧彩", "【烁彩",
        "焕发了新光彩", "焕发新光彩", "焕发了新光", "换发了新光", "更好的生态让生物",
    )

    fun isRadiant(raw: String): Boolean {
        if (raw.isBlank()) return false
        if (raw.contains("焕彩") || raw.contains("煥彩") || raw.contains("焕采") || raw.contains("煥采")) return true
        val norm = TextNormalizer.normalize(raw)
        if (norm.contains("焕彩") || norm.contains("焕采")) return true
        if (RADIANT_MARKERS.any { raw.contains(it) || norm.contains(it) }) return true
        return raw.lowercase().contains("radiant")
    }

    fun isNewCatch(raw: String): Boolean {
        if (raw.isBlank()) return false
        val norm = TextNormalizer.normalize(raw)
        val lower = raw.lowercase()
        return norm.contains("第一次") || norm.contains("首次") || norm.contains("初次") ||
            norm.contains("新图鉴") || norm.contains("新纪录") || norm.contains("新记录") ||
            lower.contains("first time") || lower.contains("my first")
    }

    // 粗判是否像收获弹窗（含获得类动词、数量尾或 +N 奖励），unmatched 的纯任务文本靠它挡在待确认之外
    fun hasGainMarkers(raw: String): Boolean {
        if (QTY_SUFFIX.containsMatchIn(raw)) return true
        if (LEADING_BONUS.containsMatchIn(raw)) return true
        return GAIN_MARKERS.any { raw.contains(it) }
    }

    private val RARE_TYPO_TOKENS = listOf(
        "螃鲏" to "鳑鲏", "旁皮" to "鳑鲏", "旁鲏" to "鳑鲏", "鳑皮" to "鳑鲏",
        "螗螂" to "螳螂", "堂螂" to "螳螂", "唐螂" to "螳螂",
        "天蚕娥" to "天蚕蛾", "蚕娥" to "蚕蛾", "蚕蚁" to "蚕蛾",
        // 魟常被 OCR 误成虹/缸/红/肛；仅替换后能精确命中图鉴时才采用
        "赤虹" to "赤魟", "赤缸" to "赤魟", "赤红" to "赤魟", "赤肛" to "赤魟",
        "豹纹虹" to "豹纹魟", "豹纹红" to "豹纹魟", "豹纹缸" to "豹纹魟",
        "鞭尾虹" to "鞭尾魟", "鞭尾红" to "鞭尾魟",
        "多鳞沙粒虹" to "多鳞沙粒魟", "花尾燕虹" to "花尾燕魟",
        "蓝斑条尾虹" to "蓝斑条尾魟", "黑斑条尾虹" to "黑斑条尾魟",
    )

    // 仅修正常见生僻字 OCR 形近词；修正后仍需精确命中图鉴才使用
    fun fixOcrTypos(raw: String): String {
        var out = raw
        for ((wrong, right) in RARE_TYPO_TOKENS) {
            if (wrong in out) out = out.replace(wrong, right)
        }
        return out
    }
}
