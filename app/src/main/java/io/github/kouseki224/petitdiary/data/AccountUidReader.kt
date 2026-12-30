package io.github.kouseki224.petitdiary.data

import java.security.MessageDigest
import java.security.SecureRandom

// 右下角 UID 识别与本地档案标识：
// 档案标识使用本地加盐哈希 acct_<16小写hex>；完整 UID 仅保存在本机档案资料中用于展示，不上传、不写日志。
object AccountUidReader {
    const val DEFAULT_ACCOUNT = "default"
    private const val UID_EXACT_LENGTH = 9
    private const val MIN_OCR_SCORE = 0.65f
    private val ACCOUNT_HASH = Regex("^acct_[0-9a-f]{16}$")

    // 1280x720 基准右下角 (240x40) UID 条
    fun uidRoi(screenW: Int, screenH: Int): IntArray {
        val w = (240f * screenH / 720f).toInt().coerceIn(80, screenW)
        val h = (40f * screenH / 720f).toInt().coerceIn(20, screenH)
        return intArrayOf((screenW - w).coerceAtLeast(0), (screenH - h).coerceAtLeast(0), w, h)
    }

    fun isValidUid(text: String): Boolean =
        text.length == UID_EXACT_LENGTH && text.all { it in '0'..'9' }

    fun sanitizeAccountHash(raw: String?): String =
        if (raw != null && ACCOUNT_HASH.matches(raw)) raw else DEFAULT_ACCOUNT

    fun generateSalt(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashUid(uid: String, salt: String): String {
        if (!isValidUid(uid) || salt.isEmpty()) return "unrecognized"
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest("$salt:$uid".toByteArray(Charsets.UTF_8))
        return "acct_" + digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    private fun findLabelledUid(text: String, knownUids: Set<String> = emptySet()): String? {
        var pos = 0
        while (pos < text.length) {
            var i = pos
            if (i > 0 && text[i - 1].isLetter()) {
                pos++
                continue
            }
            val c0 = text[i]
            if (c0 == 'U' || c0 == 'u' || c0 == 'J' || c0 == 'j' || c0 == 'V' || c0 == 'v') i++
            if (i >= text.length) {
                pos++
                continue
            }
            val c1 = text[i]
            if (!(c1 == 'I' || c1 == 'i' || c1 == 'L' || c1 == 'l' || c1 == '1')) {
                pos++
                continue
            }
            i++
            if (i >= text.length || !(text[i] == 'D' || text[i] == 'd')) {
                pos++
                continue
            }
            i++
            while (i < text.length && (text[i] == ' ' || text[i] == ':' || text[i] == '：' ||
                    text[i] == ';' || text[i] == '.' || text[i] == '-')
            ) i++
            val start = i
            while (i < text.length && text[i] in '0'..'9') i++
            val digits = text.substring(start, i)
            if (digits.length == UID_EXACT_LENGTH) return digits
            // 截断的 6-8 位仅在唯一匹配本地已知 9 位 UID 时修复；10 位以上尾噪不接纳
            if (digits.length in 6..8 && knownUids.isNotEmpty()) {
                val matches = knownUids.filter { isValidUid(it) && it.startsWith(digits) }
                if (matches.size == 1) return matches[0]
            }
            pos++
        }
        return null
    }

    // 从右下角有序 OCR 文本解析严格 9 位 UID；兼容唯一匹配本地已知 UID 的截断前缀修复
    fun parseUid(lines: List<Pair<String, Float>>, knownUids: Set<String> = emptySet()): String? {
        val compact = lines.mapNotNull { (raw, conf) ->
            val t = raw.filterNot { it.isWhitespace() }
            if (t.isEmpty() || (conf > 0f && conf < MIN_OCR_SCORE)) null else t
        }
        for (t in compact) findLabelledUid(t)?.let { return it }
        findLabelledUid(compact.joinToString(""))?.let { return it }
        if (knownUids.isEmpty()) return null
        for (t in compact) findLabelledUid(t, knownUids)?.let { return it }
        return findLabelledUid(compact.joinToString(""), knownUids)
    }
}
