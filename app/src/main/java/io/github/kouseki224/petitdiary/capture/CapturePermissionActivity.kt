package io.github.kouseki224.petitdiary.capture

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.theme.DiaryTheme
import io.github.kouseki224.petitdiary.ui.theme.ThemeAccent
import io.github.kouseki224.petitdiary.ui.theme.ThemeMode
import io.github.kouseki224.petitdiary.ui.theme.UiStyle
import io.github.kouseki224.petitdiary.util.UsageAccess

// 透明授权中转页：供悬浮窗「开始记录」在游戏画面上直接拉起使用情况/通知/录屏授权，不跳到首页
class CapturePermissionActivity : ComponentActivity() {

    private enum class Guide { UsageRestricted, UsageSettings, Projection }

    private var guide by mutableStateOf<Guide?>(null)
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
    ) { requestProjection() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = ServiceLocator.settings
        val themeMode = runCatching { ThemeMode.valueOf(settings.themeMode) }.getOrDefault(ThemeMode.SYSTEM)
        val uiStyle = UiStyle.fromKey(settings.uiStyle)
        val themeAccent = ThemeAccent.fromKey(settings.themeAccent)
        setContent {
            DiaryTheme(themeMode, uiStyle, themeAccent) {
                when (guide) {
                    Guide.UsageRestricted -> AlertDialog(
                        onDismissRequest = { finishAndRemoveTask() },
                        title = { Text("先解除澎湃OS 受限设置", fontWeight = FontWeight.W800) },
                        text = {
                            Text(
                                "小米/澎湃OS 首次安装时可能把应用标记为「受限设置控制」，需要先允许权限才能开启使用情况访问：\n\n" +
                                    "1. 点下方「去应用信息」\n" +
                                    "2. 在应用信息页点「权限管理」\n" +
                                    "3. 点右上角「⋮」→「允许应用获取权限」（部分系统显示为「允许受限制的设置」）并完成验证\n" +
                                    "4. 返回后按下一步开启使用情况访问\n\n" +
                                    "只有开启自动暂停时才需要此权限。",
                                fontSize = 15.sp,
                                lineHeight = 21.sp,
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                UsageAccess.markAppInfoStepShown(this@CapturePermissionActivity)
                                guide = null
                                pendingUsage = true
                                UsageAccess.openAppInfo(this@CapturePermissionActivity)
                            }) { Text("去应用信息") }
                        },
                        dismissButton = {
                            TextButton(onClick = { finishAndRemoveTask() }) { Text("取消") }
                        },
                    )
                    Guide.UsageSettings -> AlertDialog(
                        onDismissRequest = { finishAndRemoveTask() },
                        title = { Text("开启「切后台自动暂停」", fontWeight = FontWeight.W800) },
                        text = {
                            Text(
                                "开始记录需要授予「使用情况访问权限」，用来判断当前前台是不是游戏：只有游戏在前台时才识别，其它应用和本应用的画面不会被记录；切到后台自动暂停，回到游戏自动恢复。\n\n" +
                                    "请点「去开启」，打开「允许访问应用使用情况数据」。\n\n" +
                                    "如果仍提示「由受限设置控制 / 已拒绝获取敏感权限」：点「应用信息」→ 权限管理 → 右上角「⋮」→ 允许应用获取权限，再回来重试。",
                                fontSize = 15.sp,
                                lineHeight = 21.sp,
                            )
                        },
                        confirmButton = {
                            Row {
                                TextButton(onClick = {
                                    guide = null
                                    pendingUsage = true
                                    UsageAccess.openAppInfo(this@CapturePermissionActivity)
                                }) { Text("应用信息") }
                                TextButton(onClick = {
                                    guide = null
                                    pendingUsage = true
                                    UsageAccess.openSettings(this@CapturePermissionActivity)
                                }) { Text("去开启") }
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { finishAndRemoveTask() }) { Text("取消") }
                        },
                    )
                    Guide.Projection -> AlertDialog(
                        onDismissRequest = { finishAndRemoveTask() },
                        title = { Text(CaptureConsentGuide.TITLE, fontWeight = FontWeight.W800) },
                        text = {
                            Text(
                                CaptureConsentGuide.message(),
                                fontSize = 15.sp,
                                lineHeight = 21.sp,
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                guide = null
                                launchProjection()
                            }) { Text(CaptureConsentGuide.CONFIRM) }
                        },
                        dismissButton = {
                            TextButton(onClick = { finishAndRemoveTask() }) { Text(CaptureConsentGuide.CANCEL) }
                        },
                    )
                    null -> Unit
                }
            }
        }
        if (savedInstanceState == null) {
            if (settings.autoPause && !UsageAccess.isGranted(this)) {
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
            requestProjection()
        }
    }

    private fun requestProjection() {
        guide = Guide.Projection
    }

    private fun launchProjection() {
        runCatching {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
            projectionLauncher.launch(manager.createScreenCaptureIntent())
        }.onFailure { finishAndRemoveTask() }
    }

    private fun showUsageGuide() {
        guide = if (UsageAccess.shouldGuideAppInfoFirst(this)) {
            Guide.UsageRestricted
        } else {
            Guide.UsageSettings
        }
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
