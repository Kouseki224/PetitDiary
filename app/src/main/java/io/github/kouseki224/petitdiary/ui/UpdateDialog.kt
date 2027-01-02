package io.github.kouseki224.petitdiary.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.kouseki224.petitdiary.BuildConfig
import io.github.kouseki224.petitdiary.update.UpdateCheckResult
import io.github.kouseki224.petitdiary.update.UpdateInfo
import io.github.kouseki224.petitdiary.update.UpdateInstallStart
import io.github.kouseki224.petitdiary.update.UpdateManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private sealed interface UpdateUiState {
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val info: UpdateInfo) : UpdateUiState
    data class Downloading(
        val info: UpdateInfo,
        val progress: Float,
        val downloaded: Long,
        val total: Long,
    ) : UpdateUiState

    data class Verifying(val info: UpdateInfo) : UpdateUiState
    data class Installing(val info: UpdateInfo) : UpdateUiState
    data class NeedsPermission(val info: UpdateInfo, val file: File) : UpdateUiState
    data class Failed(val info: UpdateInfo?, val message: String) : UpdateUiState
}

@Composable
fun UpdateDialog(
    onDismiss: () -> Unit,
    initialInfo: UpdateInfo? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember(initialInfo) {
        mutableStateOf<UpdateUiState>(
            when {
                initialInfo != null -> UpdateUiState.Available(initialInfo)
                UpdateManager.isConfigured -> UpdateUiState.Checking
                else -> UpdateUiState.Failed(null, "更新源尚未配置，请先在构建配置中填写仓库地址")
            }
        )
    }
    var job by remember { mutableStateOf<Job?>(null) }
    var installInProgress by remember { mutableStateOf(false) }

    fun beginInstall(file: File, info: UpdateInfo, cancelCurrent: Boolean = true) {
        if (installInProgress) return
        installInProgress = true
        if (cancelCurrent) job?.cancel()
        state = UpdateUiState.Verifying(info)
        job = scope.launch {
            try {
                val result = runCatching { UpdateManager.installApk(context, file, info) }
                result.onSuccess { start ->
                    state = when (start) {
                        UpdateInstallStart.STARTED -> UpdateUiState.Installing(info)
                        UpdateInstallStart.NEEDS_PERMISSION -> UpdateUiState.NeedsPermission(info, file)
                    }
                }.onFailure { error ->
                    if (error is CancellationException) return@launch
                    state = UpdateUiState.Failed(info, error.message ?: "无法启动安装")
                }
            } finally {
                installInProgress = false
            }
        }
    }

    fun startDownload(info: UpdateInfo) {
        job?.cancel()
        state = UpdateUiState.Downloading(info, 0f, 0L, info.sizeBytes)
        job = scope.launch {
            val result = UpdateManager.downloadApk(context, info) { progress, downloaded, total ->
                state = UpdateUiState.Downloading(info, progress, downloaded, total)
            }
            result.fold(
                onSuccess = { file ->
                    state = UpdateUiState.Verifying(info)
                    beginInstall(file, info, cancelCurrent = false)
                },
                onFailure = { error ->
                    if (error is CancellationException) return@launch
                    state = UpdateUiState.Failed(info, error.message ?: "下载失败，请重试")
                },
            )
        }
    }

    fun startCheck() {
        job?.cancel()
        state = UpdateUiState.Checking
        job = scope.launch {
            val result = UpdateManager.checkForUpdate()
            state = result.fold(
                onSuccess = { check ->
                    when (check) {
                        UpdateCheckResult.UpToDate -> UpdateUiState.UpToDate
                        is UpdateCheckResult.Available -> UpdateUiState.Available(check.info)
                    }
                },
                onFailure = { error -> UpdateUiState.Failed(null, error.message ?: "检查更新失败") },
            )
        }
    }

    LaunchedEffect(initialInfo) {
        if (initialInfo == null && UpdateManager.isConfigured) startCheck()
    }
    DisposableEffect(Unit) {
        onDispose { job?.cancel() }
    }

    // 从系统「安装未知应用」设置返回时，不依赖 ActivityResult 回调，改为回到前台后自动续接安装
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissionState = state as? UpdateUiState.NeedsPermission
    DisposableEffect(lifecycleOwner, permissionState) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && permissionState != null) {
                if (UpdateManager.canInstallPackages(context)) {
                    beginInstall(permissionState.file, permissionState.info)
                } else {
                    scope.launch {
                        delay(400L)
                        val current = state
                        if (current is UpdateUiState.NeedsPermission &&
                            !installInProgress &&
                            UpdateManager.canInstallPackages(context)
                        ) {
                            beginInstall(current.file, current.info)
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    when (val current = state) {
        UpdateUiState.Checking -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("检查更新", fontWeight = FontWeight.W800) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text("正在检查更新…", fontSize = 13.sp)
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        )

        UpdateUiState.UpToDate -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("已是最新版本", fontWeight = FontWeight.W800) },
            text = {
                Text(
                    "当前版本 v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                    fontSize = 13.sp,
                )
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("好的") } },
        )

        is UpdateUiState.Available -> {
            val info = current.info
            AlertDialog(
                onDismissRequest = onDismiss,
                title = {
                    Text(
                        "发现新版本 v${info.versionName}",
                        fontWeight = FontWeight.W800,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "当前 v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}） → v${info.versionName}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (info.sizeBytes > 0) {
                            Text("安装包大小 ${formatBytes(info.sizeBytes)}", fontSize = 12.sp)
                        }
                        if (info.notes.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            info.notes.take(6).forEach { line ->
                                Text("· $line", fontSize = 12.5.sp, lineHeight = 18.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { startDownload(info) }) { Text("立即更新") }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("稍后") }
                },
            )
        }

        is UpdateUiState.Downloading -> {
            val info = current.info
            AlertDialog(
                onDismissRequest = {},
                title = { Text("正在下载更新", fontWeight = FontWeight.W800) },
                text = {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val fraction = current.progress.coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "下载中 ${(fraction * 100).toInt()}% · ${formatBytes(current.downloaded)} / ${formatBytes(current.total)}",
                            fontSize = 12.5.sp,
                        )
                        Text(
                            "请保持网络连接，下载完成后会自动校验并打开系统安装确认。",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        job?.cancel()
                        state = UpdateUiState.Available(info)
                    }) { Text("取消下载") }
                },
            )
        }

        is UpdateUiState.Verifying -> AlertDialog(
            onDismissRequest = {},
            title = { Text("准备安装", fontWeight = FontWeight.W800) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text("安装包已校验，正在打开系统安装…", fontSize = 13.sp)
                }
            },
            confirmButton = {},
        )

        is UpdateUiState.Installing -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("已提交安装", fontWeight = FontWeight.W800) },
            text = {
                Text(
                    "请按系统安装提示确认。如果出现签名不一致提示，请先卸载旧版后再安装新版本。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } },
        )

        is UpdateUiState.NeedsPermission -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("需要安装权限", fontWeight = FontWeight.W800) },
            text = {
                Text(
                    "请在系统设置中允许「种星日记」安装未知应用，返回后会自动继续安装。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}"),
                            )
                        )
                    }.onFailure { UpdateManager.openInstallPermissionSettings(context) }
                }) { Text("去开启") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("稍后") } },
        )

        is UpdateUiState.Failed -> {
            val info = current.info
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("更新未完成", fontWeight = FontWeight.W800) },
                text = {
                    Text(
                        buildString {
                            if (info != null) appendLine("目标版本 v${info.versionName}")
                            append(current.message)
                        }.trim(),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (info != null) startDownload(info) else startCheck()
                    }) { Text(if (info != null) "重新下载" else "重试") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "未知大小"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
    else String.format(Locale.US, "%.0f KB", bytes / 1024.0)
}
