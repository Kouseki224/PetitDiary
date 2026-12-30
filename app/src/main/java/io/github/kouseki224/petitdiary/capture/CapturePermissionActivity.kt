package io.github.kouseki224.petitdiary.capture

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.util.UsageAccess

// 透明授权中转页：供悬浮窗「开始记录」在游戏画面上直接拉起使用情况/通知/录屏授权，不跳到首页
class CapturePermissionActivity : ComponentActivity() {

    private var pendingUsage = false

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode != RESULT_OK || data == null) {
            finishAndRemoveTask()
            return@registerForActivityResult
        }
        runCatching { CaptureService.start(this, result.resultCode, data) }
            .onFailure {
                android.widget.Toast.makeText(this, "无法启动记录：${it.message ?: "系统限制"}", android.widget.Toast.LENGTH_LONG).show()
            }
        // 授权页运行在独立任务栈里，结束时连任务一起移除，系统直接回到上一层（游戏），不会露出主界面
        finishAndRemoveTask()
    }

    private val notificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { launchProjection() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            if (ServiceLocator.settings.autoPause && !UsageAccess.isGranted(this)) {
                showUsageGuide()
            } else {
                requestNotificationThenProjection()
            }
        }
    }

    private fun requestNotificationThenProjection() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchProjection()
        }
    }

    private fun launchProjection() {
        runCatching {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
            projectionLauncher.launch(manager.createScreenCaptureIntent())
        }.onFailure { finishAndRemoveTask() }
    }

    private fun showUsageGuide() {
        if (UsageAccess.shouldGuideAppInfoFirst(this)) {
            AlertDialog.Builder(this)
                .setTitle("先解除澎湃OS 受限设置")
                .setMessage(
                    "小米/澎湃OS 首次安装时可能把应用标记为「受限设置控制」，需要先允许权限才能开启使用情况访问：\n\n" +
                        "1. 点下方「去应用信息」\n" +
                        "2. 在应用信息页点「权限管理」\n" +
                        "3. 点右上角「⋮」→「允许应用获取权限」（部分系统显示为「允许受限制的设置」）并完成验证\n" +
                        "4. 返回后按下一步开启使用情况访问\n\n" +
                        "只有开启自动暂停时才需要此权限。",
                )
                .setPositiveButton("去应用信息") { _, _ ->
                    UsageAccess.markAppInfoStepShown(this)
                    pendingUsage = true
                    UsageAccess.openAppInfo(this)
                }
                .setNegativeButton("取消") { _, _ -> finishAndRemoveTask() }
                .setOnCancelListener { finishAndRemoveTask() }
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("开启「切后台自动暂停」")
            .setMessage(
                "开始记录需要授予「使用情况访问权限」，用来判断当前前台是不是游戏：只有游戏在前台时才识别，其它应用和本应用的画面不会被记录；切到后台自动暂停，回到游戏自动恢复。\n\n" +
                    "请点「去开启」，打开「允许访问应用使用情况数据」。\n\n" +
                    "如果仍提示「由受限设置控制 / 已拒绝获取敏感权限」：点「应用信息」→ 权限管理 → 右上角「⋮」→ 允许应用获取权限，再回来重试。",
            )
            .setPositiveButton("去开启") { _, _ ->
                pendingUsage = true
                UsageAccess.openSettings(this)
            }
            .setNeutralButton("应用信息") { _, _ ->
                pendingUsage = true
                UsageAccess.openAppInfo(this)
            }
            .setNegativeButton("取消") { _, _ -> finishAndRemoveTask() }
            .setOnCancelListener { finishAndRemoveTask() }
            .show()
    }

    override fun onResume() {
        super.onResume()
        if (pendingUsage) {
            pendingUsage = false
            if (UsageAccess.isGranted(this)) {
                requestNotificationThenProjection()
            } else {
                showUsageGuide()
            }
        }
    }
}
