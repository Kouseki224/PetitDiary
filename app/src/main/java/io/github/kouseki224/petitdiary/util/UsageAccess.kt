package io.github.kouseki224.petitdiary.util

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings

// 「使用情况访问权限」检测与跳转：用于切后台自动暂停判断当前前台是否为游戏
object UsageAccess {
    private const val GUIDE_PREFS = "petitdiary-usage-guide"
    private const val KEY_APP_INFO_STEP_DONE = "app_info_step_done"

    fun isXiaomiFamily(): Boolean {
        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")
    }

    // 澎湃/小米首次安装容易被「受限设置」拦截，先引导去应用信息允许权限
    fun shouldGuideAppInfoFirst(context: Context): Boolean {
        if (!isXiaomiFamily()) return false
        val done = context.getSharedPreferences(GUIDE_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_APP_INFO_STEP_DONE, false)
        return !done
    }

    fun markAppInfoStepShown(context: Context) {
        context.getSharedPreferences(GUIDE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_APP_INFO_STEP_DONE, true)
            .apply()
    }
    fun isGranted(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = runCatching {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }.getOrDefault(AppOpsManager.MODE_ERRORED)
        if (mode != AppOpsManager.MODE_ALLOWED && mode != AppOpsManager.MODE_DEFAULT) return false
        // 澎湃/部分 ROM 未授权时 AppOps 也可能返回 ALLOWED，必须确认确实能读到近期用量
        val um = context.getSystemService(android.app.usage.UsageStatsManager::class.java) ?: return false
        val now = System.currentTimeMillis()
        val from = now - 10 * 60 * 1000L
        val stats = runCatching {
            um.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_DAILY, from, now)
        }.getOrNull()
        val hasStats = !stats.isNullOrEmpty()
        if (hasStats) return true
        val events = runCatching { um.queryEvents(from, now) }.getOrNull() ?: return false
        return events.hasNextEvent()
    }

    fun openSettings(context: Context): Boolean {
        val intents = listOf(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return intents.any { intent -> runCatching { context.startActivity(intent) }.isSuccess }
    }

    fun openAppInfo(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

    // 澎湃/部分 ROM 需要先在应用信息/权限管理里允许权限或解除受限设置，使用情况访问开关才可用
    fun openAppPermissionSettings(context: Context): Boolean {
        val miui = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            putExtra("extra_pkgname", context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(miui) }.isSuccess) return true
        return runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
    }
}
