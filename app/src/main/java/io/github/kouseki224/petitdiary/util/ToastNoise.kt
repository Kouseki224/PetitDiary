package io.github.kouseki224.petitdiary.util

// 识别区域内界面/场景词：精确短词（如“金色”）不参与近似匹配，长短语不进入待确认。
object ToastNoise {
    val UI_WORDS = listOf(
        "点击", "继续", "屏幕", "空白", "背包", "力气", "工具", "食物", "烹饪",
        "摇树", "新纪录", "新记录", "尺寸", "厘米", "图鉴", "足迹", "经验",
        "首次", "第一次", "任务", "培育", "鲜花", "焕彩", "显示", "布景",
        "提示", "前往", "进度", "追踪", "委托", "广场", "商店", "对话",
        "聊天", "采访", "收集", "放置", "建造", "装饰", "品质", "金色", "紫色", "普通",
        "备忘录", "暂无追踪", "查看备忘", "待机", "记录中", "今日记录", "今日收获",
        "预计收益", "每小时", "条/时", "碎钱", "打开应用", "开始记录", "停止记录",
        "点击穿透", "隐藏", "长按拖动", "最近：", "最近", "待确认",
        "钓鱼", "捕虫", "捉虫", "鱼饵", "体力", "收获",
        "普通品质", "金色品质", "紫色品质", "品质普通", "品质金色", "品质紫色",
        "上钩", "上钩了", "咬钩", "咬钩了", "脱钩", "起竿", "收竿", "收杆", "抛竿",
        "钓鱼中", "等待中", "新图鉴", "新收录", "首次发现", "已存入", "放入背包",
        "背包已满", "完美", "稀有", "传说",
    )

    // 近似匹配前挡界面词：2 字词只做整词判断，避免误伤“普通黄道蟹”这类物种名
    fun isUiText(cleaned: String): Boolean {
        if (cleaned.isEmpty()) return true
        return UI_WORDS.any { w -> cleaned == w || (w.length >= 3 && cleaned.contains(w)) }
    }

    // 弹窗本体只显示纯中文物种名（无获得动词/数量），2~8 字未收录文本也可进待确认
    fun looksLikeBareName(cleaned: String): Boolean {
        if (cleaned.length !in 2..8) return false
        if (cleaned.any { it !in '\u4e00'..'\u9fff' }) return false
        if (cleaned.endsWith("的") || cleaned.endsWith("是")) return false
        return UI_WORDS.none { w -> cleaned == w || (w.length >= 3 && cleaned.contains(w)) }
    }
}
