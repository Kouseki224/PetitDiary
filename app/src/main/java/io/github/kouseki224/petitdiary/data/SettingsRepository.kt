package io.github.kouseki224.petitdiary.data

import android.content.Context
import android.content.SharedPreferences

class SettingsRepository private constructor(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("petitdiary-settings", Context.MODE_PRIVATE)

    init {
        // 首次引入引导标记：在写入任何默认值前区分新安装与旧版本用户，避免旧用户升级后被重复引导
        val previousSetupVersion = sp.getInt(KEY_ONBOARDING_VERSION, 0)
        if (previousSetupVersion < ONBOARDING_VERSION) {
            val editor = sp.edit().putInt(KEY_ONBOARDING_VERSION, ONBOARDING_VERSION)
            if (previousSetupVersion == 0) {
                val legacyUser = sp.contains(KEY_REGION_VERSION) || sp.contains(KEY_THEME) ||
                    sp.contains(KEY_ACCENT) || sp.contains(KEY_UI_STYLE) || sp.contains(KEY_AUTO_UID_DETECT) ||
                    sp.contains(KEY_RADIANT_SCREENSHOT_ENABLED) || sp.contains(KEY_FLOAT_ENABLED) ||
                    sp.contains(KEY_FPS) || sp.contains(KEY_QUICK_CONTROLS_ENABLED)
                if (legacyUser) {
                    if (!sp.contains(KEY_ONBOARDING_DONE)) editor.putBoolean(KEY_ONBOARDING_DONE, true)
                    if (!sp.contains(KEY_HOME_GUIDE_DONE)) editor.putBoolean(KEY_HOME_GUIDE_DONE, true)
                    // 旧版自动识别账号、自动读取昵称与焕彩截图的默认值分别是开/开/关，升级时保持原状态
                    if (!sp.contains(KEY_AUTO_UID_DETECT)) editor.putBoolean(KEY_AUTO_UID_DETECT, true)
                    if (!sp.contains(KEY_AUTO_SELF_NICKNAME_ENABLED)) {
                        editor.putBoolean(KEY_AUTO_SELF_NICKNAME_ENABLED, true)
                    }
                    if (!sp.contains(KEY_RADIANT_SCREENSHOT_ENABLED)) {
                        editor.putBoolean(KEY_RADIANT_SCREENSHOT_ENABLED, false)
                    }
                } else {
                    editor.putBoolean(KEY_ONBOARDING_DONE, false)
                    editor.putBoolean(KEY_HOME_GUIDE_DONE, false)
                    editor.putBoolean(KEY_AUTO_UID_DETECT, false)
                    editor.putBoolean(KEY_AUTO_SELF_NICKNAME_ENABLED, false)
                    editor.putBoolean(KEY_RADIANT_SCREENSHOT_ENABLED, true)
                }
            } else if (!sp.contains(KEY_AUTO_SELF_NICKNAME_ENABLED)) {
                // 引导版本升级：自动读取昵称与自动识别账号统一默认关闭
                editor.putBoolean(KEY_AUTO_SELF_NICKNAME_ENABLED, false)
            }
            editor.apply()
        }
        // 按实机截图重设默认识别区域，并重置可能挡住弹窗的忽略顶部比例（旧校准值会随新区域失配）
        if (sp.getInt(KEY_REGION_VERSION, 0) < REGION_VERSION) {
            sp.edit()
                .putFloat(KEY_LEFT, DEFAULT_REGION.left)
                .putFloat(KEY_TOP, DEFAULT_REGION.top)
                .putFloat(KEY_RIGHT, DEFAULT_REGION.right)
                .putFloat(KEY_BOTTOM, DEFAULT_REGION.bottom)
                .putFloat(KEY_IGNORE_TOP, 0.1f)
                .putInt(KEY_REGION_VERSION, REGION_VERSION)
                .apply()
        }
        // 旧版晨露/暮霞配色迁移为新主题色；首次升级按旧色选默认界面样式
        runCatching {
            val rawAccent = sp.getString(KEY_ACCENT, null)?.lowercase()
            val migratedAccent = when (rawAccent) {
                "morning" -> ACCENT_HEXIA
                "sunset" -> ACCENT_TAFA
                null -> ACCENT_HEXIA
                else -> rawAccent
            }
            if (rawAccent == null || rawAccent != migratedAccent) {
                sp.edit().putString(KEY_ACCENT, migratedAccent).apply()
            }
            if (!sp.contains(KEY_UI_STYLE)) {
                sp.edit().putString(KEY_UI_STYLE, if (migratedAccent == ACCENT_TAFA) STYLE_PLANET else STYLE_BENTO).apply()
            }
        }
    }

    data class RegionRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun isValid() = right > left + 0.02f && bottom > top + 0.02f &&
                left >= 0f && top >= 0f && right <= 1f && bottom <= 1f
    }

    var region: RegionRect
        get() = RegionRect(
            left = sp.getFloat(KEY_LEFT, DEFAULT_REGION.left),
            top = sp.getFloat(KEY_TOP, DEFAULT_REGION.top),
            right = sp.getFloat(KEY_RIGHT, DEFAULT_REGION.right),
            bottom = sp.getFloat(KEY_BOTTOM, DEFAULT_REGION.bottom),
        )
        set(value) {
            sp.edit()
                .putFloat(KEY_LEFT, value.left)
                .putFloat(KEY_TOP, value.top)
                .putFloat(KEY_RIGHT, value.right)
                .putFloat(KEY_BOTTOM, value.bottom)
                .apply()
        }

    var themeMode: String
        get() = (sp.getString(KEY_THEME, "SYSTEM") ?: "SYSTEM").uppercase()
        set(value) = sp.edit().putString(KEY_THEME, value.uppercase()).apply()

    var uiStyle: String
        get() = sp.getString(KEY_UI_STYLE, STYLE_BENTO) ?: STYLE_BENTO
        set(value) = sp.edit().putString(KEY_UI_STYLE, value).apply()

    var themeAccent: String
        get() = sp.getString(KEY_ACCENT, ACCENT_HEXIA) ?: ACCENT_HEXIA
        set(value) = sp.edit().putString(KEY_ACCENT, value).apply()

    // 悬浮窗位置（屏幕归一化比例，默认正中上方）
    var floatX: Float
        get() = sp.getFloat(KEY_FLOAT_X, 0.5f)
        set(value) = sp.edit().putFloat(KEY_FLOAT_X, value).apply()

    var floatY: Float
        get() = sp.getFloat(KEY_FLOAT_Y, 0.10f)
        set(value) = sp.edit().putFloat(KEY_FLOAT_Y, value).apply()

    var floatEnabled: Boolean
        get() = sp.getBoolean(KEY_FLOAT_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_FLOAT_ENABLED, value).apply()

    // 开始记录自动显示悬浮窗；停止后保留悬浮窗便于快速再次开始
    var floatAutoFollowCapture: Boolean
        get() = sp.getBoolean(KEY_FLOAT_AUTO_FOLLOW, true)
        set(value) = sp.edit().putBoolean(KEY_FLOAT_AUTO_FOLLOW, value).apply()

    // 悬浮窗首次拖动提示气泡是否已展示过
    var floatDragHintShown: Boolean
        get() = sp.getBoolean(KEY_FLOAT_DRAG_HINT_SHOWN, false)
        set(value) = sp.edit().putBoolean(KEY_FLOAT_DRAG_HINT_SHOWN, value).apply()

    // 悬浮窗整体透明度（0.3~1.0）
    var floatAlpha: Float
        get() = sp.getFloat(KEY_FLOAT_ALPHA, 1f).coerceIn(0.3f, 1f)
        set(value) = sp.edit().putFloat(KEY_FLOAT_ALPHA, value.coerceIn(0.3f, 1f)).apply()

    // 点击穿透（触摸直接落到游戏），默认关闭；开启后长按悬浮窗状态点可拖动并关闭穿透
    var floatClickThrough: Boolean
        get() = sp.getBoolean(KEY_FLOAT_CLICK_THROUGH, false)
        set(value) = sp.edit().putBoolean(KEY_FLOAT_CLICK_THROUGH, value).apply()

    // 常驻通知栏快捷控制（开始/停止记录、开关悬浮窗）
    var quickControlsEnabled: Boolean
        get() = sp.getBoolean(KEY_QUICK_CONTROLS_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_QUICK_CONTROLS_ENABLED, value).apply()

    // 焕彩标记与统计始终开启；通知提示与自动截图各自独立开关（默认关闭）
    var radiantNotifyEnabled: Boolean
        get() = sp.getBoolean(KEY_RADIANT_NOTIFY_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_RADIANT_NOTIFY_ENABLED, value).apply()

    var radiantScreenshotEnabled: Boolean
        get() = sp.getBoolean(KEY_RADIANT_SCREENSHOT_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_RADIANT_SCREENSHOT_ENABLED, value).apply()

    // 首次启动引导与首页导览：老用户升级后默认均视为完成
    var onboardingDone: Boolean
        get() = sp.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = sp.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    var homeGuideDone: Boolean
        get() = sp.getBoolean(KEY_HOME_GUIDE_DONE, false)
        set(value) = sp.edit().putBoolean(KEY_HOME_GUIDE_DONE, value).apply()

    // 旧版首次进入时的通知权限自动申请只提示一次；完成引导后不再重复弹
    var notificationPromptHandled: Boolean
        get() = sp.getBoolean(KEY_NOTIFICATION_PROMPT_HANDLED, false)
        set(value) = sp.edit().putBoolean(KEY_NOTIFICATION_PROMPT_HANDLED, value).apply()

    var debugMode: Boolean
        get() = sp.getBoolean(KEY_DEBUG_MODE, false)
        set(value) = sp.edit().putBoolean(KEY_DEBUG_MODE, value).apply()

    var autoPause: Boolean
        get() = sp.getBoolean(KEY_AUTO_PAUSE, true)
        set(value) = sp.edit().putBoolean(KEY_AUTO_PAUSE, value).apply()

    // 自动识别右下角 UID 并切换账号档案；新用户默认关闭，填写 UID 时优先手动创建档案
    var autoUidDetect: Boolean
        get() = sp.getBoolean(KEY_AUTO_UID_DETECT, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO_UID_DETECT, value).apply()

    var nicknameBlacklist: Set<String>
        get() = (sp.getString(KEY_NICKNAME_BLACKLIST, "") ?: "")
            .split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        set(value) = sp.edit().putString(KEY_NICKNAME_BLACKLIST, value.joinToString("\n")).apply()

    fun addNickname(name: String) {
        val n = name.trim()
        if (n.isNotEmpty()) nicknameBlacklist = nicknameBlacklist + n
    }

    fun removeNickname(name: String) {
        nicknameBlacklist = nicknameBlacklist - name
    }

    // 本机游戏昵称：自动读取自手机菜单顶栏，手动填写优先；仅本机使用，不写日志/证据
    var autoSelfNicknameEnabled: Boolean
        get() = sp.getBoolean(KEY_AUTO_SELF_NICKNAME_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO_SELF_NICKNAME_ENABLED, value).apply()

    var autoSelfNickname: String
        get() = sp.getString(KEY_AUTO_SELF_NICKNAME, "") ?: ""
        set(value) = sp.edit().putString(KEY_AUTO_SELF_NICKNAME, value.trim()).apply()

    var manualSelfNickname: String
        get() = sp.getString(KEY_MANUAL_SELF_NICKNAME, "") ?: ""
        set(value) = sp.edit().putString(KEY_MANUAL_SELF_NICKNAME, value.trim()).apply()

    val selfNickname: String
        get() = manualSelfNickname.ifBlank { autoSelfNickname }

    var gamePackage: String
        get() = sp.getString(KEY_GAME_PACKAGE, "") ?: ""
        set(value) = sp.edit().putString(KEY_GAME_PACKAGE, value.trim()).apply()

    var paused: Boolean
        get() = sp.getBoolean(KEY_PAUSED, false)
        set(value) = sp.edit().putBoolean(KEY_PAUSED, value).apply()

    var soupTier: String
        get() = sp.getString(KEY_SOUP_TIER, SOUP_PERFECT) ?: SOUP_PERFECT
        set(value) = sp.edit().putString(KEY_SOUP_TIER, value).apply()

    var starWeights: String
        get() = sp.getString(KEY_STAR_WEIGHTS, "0.65,0.30,0.05") ?: "0.65,0.30,0.05"
        set(value) = sp.edit().putString(KEY_STAR_WEIGHTS, value).apply()

    var soupScope: String
        get() = sp.getString(KEY_SOUP_SCOPE, "normal_only") ?: "normal_only"
        set(value) = sp.edit().putString(KEY_SOUP_SCOPE, value).apply()

    // 焕彩个体处理：保留收藏不计变现（默认） / 按 3★ 直卖
    var radiantSell: Boolean
        get() = sp.getBoolean(KEY_RADIANT_SELL, false)
        set(value) = sp.edit().putBoolean(KEY_RADIANT_SELL, value).apply()

    var sampleFps: Float
        get() = sp.getFloat(KEY_FPS, 2f)
        set(value) = sp.edit().putFloat(KEY_FPS, value).apply()

    // 待确认列表准入档位：越高越严格，默认中低
    var pendingThreshold: String
        get() = PendingGate.normalize(sp.getString(KEY_PENDING_THRESHOLD, PendingGate.DEFAULT))
        set(value) = sp.edit().putString(KEY_PENDING_THRESHOLD, PendingGate.normalize(value)).apply()

    // 首页展示位：主图（禾夏浮岛右侧）与星球漫游三颗卫星（鱼 / 虫 / 岸），按物种 ID 记忆
    var featuredSpeciesId: String
        get() = sp.getString(KEY_FEATURED_SPECIES, DEFAULT_FEATURED_SPECIES_ID)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_FEATURED_SPECIES_ID
        set(value) = sp.edit().putString(KEY_FEATURED_SPECIES, value.trim()).apply()

    fun planetSlotSpeciesId(category: String): String =
        sp.getString(planetSlotKey(category), null)?.takeIf { it.isNotBlank() }
            ?: defaultPlanetSlotSpeciesId(category)

    fun setPlanetSlotSpeciesId(category: String, speciesId: String) {
        sp.edit().putString(planetSlotKey(category), speciesId.trim()).apply()
    }

    var ignoreTopRatio: Float
        get() = sp.getFloat(KEY_IGNORE_TOP, 0.1f)
        set(value) = sp.edit().putFloat(KEY_IGNORE_TOP, value).apply()

    // 手动玩法模式提示（auto 不做限制；fish/insect/shore 用于收窄图标目标与待确认候选范围）
    var gameplayMode: String
        get() = sp.getString(KEY_GAMEPLAY_MODE, MODE_AUTO) ?: MODE_AUTO
        set(value) = sp.edit().putString(KEY_GAMEPLAY_MODE, value).apply()

    // 咬钩音频辅助（可选）：开启后通过系统音频回放采集识别碰钩声，仅做采集提速/钓鱼类别软提示
    var biteAudioEnabled: Boolean
        get() = sp.getBoolean(KEY_BITE_AUDIO, false)
        set(value) = sp.edit().putBoolean(KEY_BITE_AUDIO, value).apply()

    // 启动静默更新检查节流与同版本只提示一次
    var updateLastCheckAt: Long
        get() = sp.getLong(KEY_UPDATE_LAST_CHECK_AT, 0L)
        set(value) = sp.edit().putLong(KEY_UPDATE_LAST_CHECK_AT, value).apply()

    var updateLastPromptedVersion: String
        get() = sp.getString(KEY_UPDATE_LAST_PROMPTED_VERSION, "") ?: ""
        set(value) = sp.edit().putString(KEY_UPDATE_LAST_PROMPTED_VERSION, value.trim()).apply()

    fun categoryHint(): String? = when (gameplayMode) {
        MODE_FISH -> Category.FISH
        MODE_INSECT -> Category.INSECT
        MODE_SHORE -> Category.SHORE
        else -> null
    }

    companion object {
        // 默认裁剪区域（按实机截图：左中下方收获弹窗带，避开左上方备忘录与右侧场景干扰）
        val DEFAULT_REGION = RegionRect(0.005f, 0.48f, 0.26f, 0.72f)
        private const val REGION_VERSION = 3
        private const val ONBOARDING_VERSION = 2
        private const val KEY_ONBOARDING_VERSION = "onboarding_version"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_HOME_GUIDE_DONE = "home_guide_done"
        private const val KEY_NOTIFICATION_PROMPT_HANDLED = "notification_prompt_handled"
        private const val KEY_REGION_VERSION = "region_version"
        private const val KEY_LEFT = "region_left"
        private const val KEY_TOP = "region_top"
        private const val KEY_RIGHT = "region_right"
        private const val KEY_BOTTOM = "region_bottom"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_ACCENT = "theme_accent"
        private const val KEY_UI_STYLE = "ui_style"
        private const val KEY_FLOAT_X = "float_x"
        private const val KEY_FLOAT_Y = "float_y"
        private const val KEY_FLOAT_ENABLED = "float_enabled"
        private const val KEY_FLOAT_AUTO_FOLLOW = "float_auto_follow_capture"
        private const val KEY_FLOAT_DRAG_HINT_SHOWN = "float_drag_hint_shown"
        private const val KEY_FLOAT_ALPHA = "float_alpha"
        private const val KEY_QUICK_CONTROLS_ENABLED = "quick_controls_enabled"
        private const val KEY_FLOAT_CLICK_THROUGH = "float_click_through"
        private const val KEY_RADIANT_NOTIFY_ENABLED = "radiant_notify_enabled"
        private const val KEY_RADIANT_SCREENSHOT_ENABLED = "radiant_screenshot_enabled"
        private const val KEY_DEBUG_MODE = "debug_mode"
        private const val KEY_AUTO_PAUSE = "auto_pause"
        private const val KEY_AUTO_UID_DETECT = "auto_uid_detect"
        private const val KEY_GAME_PACKAGE = "game_package"
        private const val KEY_NICKNAME_BLACKLIST = "nickname_blacklist"
        private const val KEY_AUTO_SELF_NICKNAME_ENABLED = "auto_self_nickname_enabled"
        private const val KEY_AUTO_SELF_NICKNAME = "auto_self_nickname"
        private const val KEY_MANUAL_SELF_NICKNAME = "manual_self_nickname"
        private const val KEY_PAUSED = "paused"
        private const val KEY_SOUP_TIER = "soup_tier"
        private const val KEY_STAR_WEIGHTS = "star_weights"
        private const val KEY_SOUP_SCOPE = "soup_scope"
        private const val KEY_RADIANT_SELL = "radiant_sell"
        private const val KEY_FPS = "sample_fps"
        private const val KEY_PENDING_THRESHOLD = "pending_threshold"
        private const val KEY_IGNORE_TOP = "ignore_top_ratio"
        private const val KEY_GAMEPLAY_MODE = "gameplay_mode"
        private const val KEY_BITE_AUDIO = "bite_audio_enabled"
        private const val KEY_UPDATE_LAST_CHECK_AT = "update_last_check_at"
        private const val KEY_UPDATE_LAST_PROMPTED_VERSION = "update_last_prompted_version"
        private const val KEY_FEATURED_SPECIES = "hero_featured_species"

        private fun planetSlotKey(category: String) = "hero_planet_${category.trim().lowercase()}"

        const val DEFAULT_FEATURED_SPECIES_ID = "41300"
        const val DEFAULT_PLANET_FISH_SPECIES_ID = "41079"
        const val DEFAULT_PLANET_INSECT_SPECIES_ID = "44092"
        const val DEFAULT_PLANET_SHORE_SPECIES_ID = "43040"

        fun defaultPlanetSlotSpeciesId(category: String): String = when (category.lowercase()) {
            Category.INSECT -> DEFAULT_PLANET_INSECT_SPECIES_ID
            Category.SHORE -> DEFAULT_PLANET_SHORE_SPECIES_ID
            else -> DEFAULT_PLANET_FISH_SPECIES_ID
        }

        const val ACCENT_HEXIA = "hexia"
        const val ACCENT_TAFA = "tafa"
        const val STYLE_BENTO = "bento"
        const val STYLE_PLANET = "planet"
        const val SOUP_BEGINNER = "beginner"
        const val SOUP_PROFICIENT = "proficient"
        const val SOUP_SKILLED = "skilled"
        const val SOUP_PERFECT = "perfect"

        const val MODE_AUTO = "auto"
        const val MODE_FISH = "fish"
        const val MODE_INSECT = "insect"
        const val MODE_SHORE = "shore"

        @Volatile private var instance: SettingsRepository? = null
        fun get(context: Context): SettingsRepository = instance ?: synchronized(this) {
            instance ?: SettingsRepository(context).also { instance = it }
        }
    }
}
