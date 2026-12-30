package io.github.kouseki224.petitdiary.recognition

import android.graphics.Bitmap
import android.media.Image
import io.github.kouseki224.petitdiary.util.ToastNoise

// 本机昵称读取：
// 仅在识别到菜单遮挡时从手机菜单顶栏 720p ROI (130,76,260,38) 高置信 OCR 本机昵称；
// 昵称只保存在本机设置用于跳过玩家名牌/友邻播报，不写入调试文本、证据或日志。
object SelfNicknameReader {
    data class Roi(val x: Int, val y: Int, val w: Int, val h: Int)

    private const val MIN_SCORE = 0.93f
    private val MENU_WORDS = listOf(
        "手机", "地图", "背包", "图鉴", "设置", "任务", "好友", "消息", "邮件",
        "相机", "相册", "时钟", "天气", "日历", "计算器", "便签", "音乐", "商店",
        "家园", "岛屿", "星球", "记录", "指南", "公告", "活动", "时间", "日期", "信号",
        "电量", "账号", "登录", "退出", "欢迎", "世界", "星布", "谷地", "探索", "冒险",
        "旅程", "收藏", "成就", "说明", "提示", "详情", "列表", "筛选", "排序", "全部",
        "普通", "稀有", "金色", "紫色", "蓝色", "UID", "uid", "等级", "经验", "体力",
        "返程", "回家", "离岛", "联机", "单人", "多人", "表情", "动作", "拍照", "确认",
        "取消", "返回", "关闭", "保存", "使用", "选择", "点击", "继续", "完成",
    )

    fun profileRoi(screenW: Int, screenH: Int): Roi {
        val s = screenH / 720f
        val x = (130f * s).toInt().coerceIn(0, maxOf(0, screenW - 8))
        val y = (76f * s).toInt().coerceIn(0, maxOf(0, screenH - 8))
        val w = (260f * s).toInt().coerceIn(8, maxOf(8, screenW - x))
        val h = (38f * s).toInt().coerceIn(8, maxOf(8, screenH - y))
        return Roi(x, y, w, h)
    }

    // 归一化用于行匹配：NFKC 折叠全角字符、去空白、小写，仅保留中英文数字与 _ -
    fun normalize(raw: String): String {
        val folded = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC)
        val out = StringBuilder()
        for (ch in folded) {
            if (ch.isWhitespace()) continue
            if (ch.isLetterOrDigit() || ch in '\u4e00'..'\u9fff' || ch == '_' || ch == '-') {
                out.append(ch.lowercaseChar())
            }
        }
        return out.toString()
    }

    fun parse(lines: List<Pair<String, Float>>): String? {
        var bestScore = -1f
        var bestName: String? = null
        for ((raw, conf) in lines) {
            val text = raw.trim()
            if (text.isEmpty()) continue
            if (text.contains(':') || text.contains('：') || text.contains("UID") || text.contains("uid")) continue
            if (conf > 0f && conf < MIN_SCORE) continue
            val norm = normalize(text)
            if (norm.length !in 1..16) continue
            if (norm.all { it.isDigit() }) continue
            // 昵称可包含「钓鱼/地图」等普通词（如「钓鱼脑」），只排除整条就是界面/菜单文案的情况
            if (ToastNoise.UI_WORDS.any { w -> norm == normalize(w) }) continue
            if (MENU_WORDS.any { w -> norm == normalize(w) }) continue
            if (conf >= bestScore) {
                bestScore = conf
                bestName = norm
            }
        }
        return bestName
    }

    fun sample(image: Image, screenW: Int, screenH: Int): Bitmap? {
        if (screenW < 320 || screenH < 240) return null
        val plane = image.planes.firstOrNull() ?: return null
        if (plane.pixelStride < 3) return null
        val buffer = plane.buffer
        val limit = buffer.limit()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val roi = profileRoi(screenW, screenH)
        if (roi.w < 4 || roi.h < 4) return null
        val rowBytes = roi.w * 4
        val out = java.nio.ByteBuffer.allocate(rowBytes * roi.h)
        val row = ByteArray(rowBytes)
        for (y in 0 until roi.h) {
            val srcBase = (roi.y + y) * rowStride + roi.x * pixelStride
            if (srcBase + (roi.w - 1) * pixelStride + 2 >= limit) return null
            if (pixelStride == 4) {
                val dup = buffer.duplicate()
                dup.position(srcBase)
                dup.get(row, 0, rowBytes)
            } else {
                for (x in 0 until roi.w) {
                    val idx = srcBase + x * pixelStride
                    row[x * 4] = buffer.get(idx)
                    row[x * 4 + 1] = buffer.get(idx + 1)
                    row[x * 4 + 2] = buffer.get(idx + 2)
                    row[x * 4 + 3] = 0xFF.toByte()
                }
            }
            out.put(row)
        }
        out.flip()
        return runCatching {
            Bitmap.createBitmap(roi.w, roi.h, Bitmap.Config.ARGB_8888).also { it.copyPixelsFromBuffer(out) }
        }.getOrNull()
    }
}
