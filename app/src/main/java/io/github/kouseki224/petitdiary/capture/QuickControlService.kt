package io.github.kouseki224.petitdiary.capture

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import io.github.kouseki224.petitdiary.MainActivity
import io.github.kouseki224.petitdiary.R
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.util.AppNotificationIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

// 常驻通知栏快捷控制：不占悬浮窗也能开始/停止记录、开关悬浮窗
class QuickControlService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observeJob: Job? = null
    private var startedForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "常驻快捷控制", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "通知栏快捷开始/停止记录与开关悬浮窗"
                    setShowBadge(false)
                },
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!ensureForeground()) return START_NOT_STICKY
        when (intent?.action) {
            ACTION_STOP_RECORD -> stopService(Intent(this, CaptureService::class.java))
            ACTION_TOGGLE_FLOAT -> toggleFloat()
        }
        startObserver()
        updateNotification()
        return START_STICKY
    }

    private fun ensureForeground(): Boolean {
        if (startedForeground) return true
        if (!ForegroundStartGate.specialUseAllowed(this)) return false
        val notification = buildNotification()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            startedForeground = true
            true
        }.getOrDefault(false)
    }

    private fun startObserver() {
        if (observeJob?.isActive == true) return
        observeJob = scope.launch {
            launch {
                combine(
                    ServiceLocator.captureActive,
                    ServiceLocator.controller.isPausedFlow,
                    ServiceLocator.floatVisible,
                ) { active, paused, floatVisible -> Triple(active, paused, floatVisible) }
                    .distinctUntilChanged()
                    .collect { updateNotification() }
            }
            launch {
                ServiceLocator.floatConfigTickFlow.collect { updateNotification() }
            }
        }
    }

    private fun toggleFloat() {
        val settings = ServiceLocator.settings
        if (settings.floatEnabled || ServiceLocator.floatVisible.value) {
            settings.floatEnabled = false
            ServiceLocator.notifyFloatConfigChanged()
            FloatWindowService.sync(this, false)
            updateNotification()
            return
        }
        settings.floatEnabled = true
        ServiceLocator.notifyFloatConfigChanged()
        if (!Settings.canDrawOverlays(this)) {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            Toast.makeText(this, "请授予悬浮窗权限，返回应用后自动显示", Toast.LENGTH_LONG).show()
            updateNotification()
            return
        }
        FloatWindowService.sync(this, true)
        updateNotification()
    }

    private fun updateNotification() {
        if (!startedForeground) return
        runCatching {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun buildNotification(): Notification {
        val active = ServiceLocator.captureActive.value
        val paused = ServiceLocator.controller.paused || ServiceLocator.controller.autoPaused
        val floatOn = ServiceLocator.settings.floatEnabled || ServiceLocator.floatVisible.value
        val status = when {
            !active -> "未在记录"
            paused -> "已暂停"
            else -> "记录中"
        }
        val openIntent = PendingIntent.getActivity(
            this, 10,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val recordIntent = if (active) {
            PendingIntent.getService(
                this, 11,
                Intent(this, QuickControlService::class.java).setAction(ACTION_STOP_RECORD),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        } else {
            PendingIntent.getActivity(
                this, 12,
                Intent(this, CapturePermissionActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION,
                ),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        val floatIntent = PendingIntent.getService(
            this, 13,
            Intent(this, QuickControlService::class.java).setAction(ACTION_TOGGLE_FLOAT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("种星日记 · $status")
            .setContentText(if (active) "屏幕识别运行中 · 悬浮窗${if (floatOn) "已开" else "已关"}" else "快捷开始记录、开关悬浮窗")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                if (active) R.drawable.ic_stat_stop else R.drawable.ic_stat_notify,
                if (active) "停止记录" else "开始记录",
                recordIntent,
            )
            .addAction(
                R.drawable.ic_stat_notify,
                if (floatOn) "关闭悬浮窗" else "开启悬浮窗",
                floatIntent,
            )
        AppNotificationIcons.largeIcon(this)?.let { builder.setLargeIcon(it) }
        return builder.build()
    }

    override fun onDestroy() {
        observeJob?.cancel()
        observeJob = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "quick-controls"
        private const val NOTIFICATION_ID = 4
        const val ACTION_SHOW = "io.github.kouseki224.petitdiary.quick.SHOW"
        const val ACTION_HIDE = "io.github.kouseki224.petitdiary.quick.HIDE"
        const val ACTION_STOP_RECORD = "io.github.kouseki224.petitdiary.quick.STOP_RECORD"
        const val ACTION_TOGGLE_FLOAT = "io.github.kouseki224.petitdiary.quick.TOGGLE_FLOAT"

        fun canNotify(context: Context): Boolean =
            Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        fun sync(context: Context, enabled: Boolean) {
            runCatching {
                if (enabled) {
                    context.startForegroundService(
                        Intent(context, QuickControlService::class.java).setAction(ACTION_SHOW),
                    )
                } else {
                    context.stopService(Intent(context, QuickControlService::class.java))
                }
            }
        }
    }
}
