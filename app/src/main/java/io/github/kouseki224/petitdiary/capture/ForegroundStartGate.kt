package io.github.kouseki224.petitdiary.capture

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

// Android 14+ 启动前台服务除了声明权限，还要检查对应 AppOp 没有被系统/ROM 拒绝
object ForegroundStartGate {
    fun specialUseAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        return permissionAndAppOpAllowed(context, Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE)
    }

    fun mediaProjectionAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        return permissionAndAppOpAllowed(context, Manifest.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION)
    }

    private fun permissionAndAppOpAllowed(context: Context, permission: String): Boolean {
        if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) return false
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return true
        val op = AppOpsManager.permissionToOp(permission) ?: return true
        val mode = runCatching {
            ops.unsafeCheckOpNoThrow(op, android.os.Process.myUid(), context.packageName)
        }.getOrDefault(AppOpsManager.MODE_ALLOWED)
        return mode != AppOpsManager.MODE_IGNORED && mode != AppOpsManager.MODE_ERRORED
    }
}
