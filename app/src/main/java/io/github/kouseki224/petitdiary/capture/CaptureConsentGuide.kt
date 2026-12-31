package io.github.kouseki224.petitdiary.capture

import android.os.Build

object CaptureConsentGuide {
    const val TITLE = "选择屏幕共享方式"
    const val CONFIRM = "继续授权"
    const val CANCEL = "取消"

    fun message(apiLevel: Int = Build.VERSION.SDK_INT): String {
        return if (apiLevel >= 34) {
            "系统会弹出录屏授权，两种方式都可以：\n\n" +
                "• 共享一个应用屏幕：请先启动《星布谷地》，回到种星日记点「开始记录」，在系统列表中选中《星布谷地》。只共享游戏画面，通知栏和其他应用不会进入录屏。\n\n" +
                "• 共享全部屏幕：也可以直接共享整个屏幕；Android 会对通知栏内容做隐私化处理或隐藏通知详情，这是系统行为，不影响种星日记识别游戏画面。\n\n" +
                "如果列表里暂时找不到《星布谷地》，先启动一次游戏再回来重试，或直接选择共享全部屏幕。\n\n" +
                "本次授权仅对本次记录有效；停止记录后自动失效。"
        } else {
            "系统会弹出录屏授权，请按提示允许「开始录制 / 共享屏幕」。\n\n" +
                "提示：开始共享屏幕后，Android 可能隐藏或隐私处理通知栏里的通知内容，这是系统行为，不影响种星日记识别游戏画面。\n\n" +
                "本次授权仅对本次记录有效；停止记录后自动失效。"
        }
    }
}
