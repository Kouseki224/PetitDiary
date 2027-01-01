package io.github.kouseki224.petitdiary.capture

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build

enum class CaptureShareMode {
    FullDisplay,
    UserChoice,
}

object CaptureConsentGuide {
    const val TITLE = "选择屏幕共享方式"
    const val CONFIRM = "继续授权"
    const val CANCEL = "取消"
    const val FULL_DISPLAY_LABEL = "共享整个屏幕"
    const val FULL_DISPLAY_RECOMMENDED_LABEL = "共享整个屏幕（推荐）"
    const val USER_CHOICE_LABEL = "仅共享单个应用"
    const val USER_CHOICE_RECOMMENDED_LABEL = "仅共享单个应用（推荐）"

    fun supportsShareModeChoice(apiLevel: Int = Build.VERSION.SDK_INT): Boolean = apiLevel >= 34

    fun isLandscapeOrientation(orientation: Int): Boolean = orientation == Configuration.ORIENTATION_LANDSCAPE

    fun modeOptions(apiLevel: Int, landscape: Boolean): List<Pair<CaptureShareMode, String>> {
        if (!supportsShareModeChoice(apiLevel)) return listOf(CaptureShareMode.FullDisplay to CONFIRM)
        val full = CaptureShareMode.FullDisplay to if (landscape) FULL_DISPLAY_RECOMMENDED_LABEL else FULL_DISPLAY_LABEL
        val single = CaptureShareMode.UserChoice to if (landscape) USER_CHOICE_LABEL else USER_CHOICE_RECOMMENDED_LABEL
        return if (landscape) listOf(full, single) else listOf(single, full)
    }

    fun createScreenCaptureIntent(context: Context, mode: CaptureShareMode): Intent {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val config = when (mode) {
                CaptureShareMode.FullDisplay -> MediaProjectionConfig.createConfigForDefaultDisplay()
                CaptureShareMode.UserChoice -> MediaProjectionConfig.createConfigForUserChoice()
            }
            return manager.createScreenCaptureIntent(config)
        }
        return manager.createScreenCaptureIntent()
    }

    fun message(
        apiLevel: Int = Build.VERSION.SDK_INT,
        landscape: Boolean = false,
    ): String {
        if (apiLevel < 34) {
            return "系统会弹出录屏授权，请按提示允许「开始录制 / 共享屏幕」。\n\n" +
                "提示：开始共享屏幕后，Android 可能隐藏或隐私处理通知栏里的通知内容，这是系统行为，不影响种星日记识别游戏画面。\n\n" +
                "本次授权仅对本次记录有效；停止记录后自动失效。"
        }
        val tip = if (landscape) {
            "横屏下系统单应用列表查找不便，推荐选择「共享整个屏幕」。"
        } else {
            "竖屏下推荐选择「仅共享单个应用」，隐私范围最小。"
        }
        return "$tip\n\n选择本次录屏的共享范围（每次开始记录都需要确认）：\n\n" +
            "• 共享整个屏幕：系统只需确认全屏共享，横屏下更省事；种星日记只在《星布谷地》前台时识别，切到其他应用会暂停并停止接收画面，通知栏内容由系统做隐私处理。\n\n" +
            "• 仅共享单个应用：只共享游戏窗口，隐私范围最小；横屏下系统列表可能只显示完整应用列表，需要找到《星布谷地》。\n\n" +
            "本次授权仅对本次记录有效；停止记录后自动失效。"
    }
}
