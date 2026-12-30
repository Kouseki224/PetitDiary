package io.github.kouseki224.petitdiary.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.Announcement
import io.github.kouseki224.petitdiary.data.AnnouncementRepository
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AnnouncementCenterDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val tokens = LocalDiaryTokens.current
    val initial = remember { AnnouncementRepository.cached(context) }
    var items by remember { mutableStateOf(initial) }
    var readKeys by remember {
        mutableStateOf(initial.filter { AnnouncementRepository.isRead(context, it) }.map { it.key }.toSet())
    }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Announcement?>(null) }
    var refreshToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshToken) {
        loading = true
        error = null
        val result = AnnouncementRepository.load(context, force = true)
        items = result.items
        readKeys = result.items
            .filter { AnnouncementRepository.isRead(context, it) }
            .map { it.key }
            .toSet()
        error = result.error
        loading = false
    }

    selected?.let { item ->
        AnnouncementDetailDialog(item = item, onDismiss = { selected = null })
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("最新公告", fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                if (loading) {
                    Spacer(Modifier.width(10.dp))
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = tokens.primary,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (error != null && items.isNotEmpty()) {
                    Text(
                        "当前显示缓存公告：$error",
                        fontSize = 11.sp,
                        color = tokens.muted,
                    )
                }
                if (items.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(AppIcons.Bell, null, Modifier.size(28.dp), tint = tokens.muted)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (loading) "正在获取公告…" else (error ?: "暂时没有新公告"),
                            fontSize = 13.sp,
                            color = tokens.muted,
                        )
                    }
                } else {
                    items.forEach { item ->
                        val read = item.key in readKeys || AnnouncementRepository.isRead(context, item)
                        AnnouncementCard(item = item, read = read) {
                            AnnouncementRepository.markRead(context, item)
                            readKeys = readKeys + item.key
                            selected = item
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { refreshToken++ }) { Text("刷新") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
private fun AnnouncementCard(
    item: Announcement,
    read: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val tone = announcementTone(item)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.surface2)
            .border(1.dp, tokens.line, RoundedCornerShape(16.dp))
            .pressClickable(pressedScale = 0.985f, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AnnouncementSeverityChip(item)
            if (item.pinned) {
                Text("置顶", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.muted)
            }
            Spacer(Modifier.weight(1f))
            item.publishedAt?.let {
                Text(formatAnnouncementDate(it), fontSize = 10.sp, color = tokens.muted)
            }
            if (!read) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(tokens.primary))
            }
        }
        Text(
            item.title,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.summary.isNotBlank()) {
            Text(
                item.summary,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = tokens.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!read) {
            Text("未读", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tone.color)
        }
    }
}

@Composable
private fun AnnouncementDetailDialog(
    item: Announcement,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val tokens = LocalDiaryTokens.current
    var pendingUrl by remember { mutableStateOf<String?>(null) }

    val url = item.actionUrl
    if (pendingUrl != null) {
        AlertDialog(
            onDismissRequest = { pendingUrl = null },
            title = { Text("打开外部链接", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "即将离开种星日记并打开：\n\n$pendingUrl",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingUrl?.let { openAnnouncementUrl(context, it) }
                    pendingUrl = null
                }) { Text("打开") }
            },
            dismissButton = {
                TextButton(onClick = { pendingUrl = null }) { Text("取消") }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AnnouncementSeverityChip(item)
                Text("公告详情", fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(item.title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                item.publishedAt?.let {
                    Text(formatAnnouncementDate(it), fontSize = 10.5.sp, color = tokens.muted)
                }
                if (item.summary.isNotBlank()) {
                    Text(item.summary, fontSize = 12.5.sp, lineHeight = 19.sp, color = tokens.muted)
                }
                if (item.body.isNotBlank()) {
                    Text(item.body, fontSize = 13.sp, lineHeight = 20.sp, color = tokens.ink)
                }
            }
        },
        confirmButton = {
            if (!url.isNullOrBlank() && AnnouncementRepository.isValidActionUrl(url)) {
                TextButton(onClick = {
                    if (AnnouncementRepository.isTrustedActionUrl(url)) {
                        openAnnouncementUrl(context, url)
                    } else {
                        pendingUrl = url
                    }
                }) { Text(item.actionLabel ?: "打开链接") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
fun AnnouncementPopupDialog(
    item: Announcement,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val tokens = LocalDiaryTokens.current
    var pendingUrl by remember { mutableStateOf<String?>(null) }
    val url = item.actionUrl

    if (pendingUrl != null) {
        AlertDialog(
            onDismissRequest = { pendingUrl = null },
            title = { Text("打开外部链接", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "即将离开种星日记并打开：\n\n$pendingUrl",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingUrl?.let { openAnnouncementUrl(context, it) }
                    pendingUrl = null
                    onDismiss()
                }) { Text("打开") }
            },
            dismissButton = {
                TextButton(onClick = { pendingUrl = null }) { Text("取消") }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AnnouncementSeverityChip(item)
                Text("公告", fontWeight = FontWeight.ExtraBold, color = tokens.ink)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(item.title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = tokens.ink)
                item.publishedAt?.let {
                    Text(formatAnnouncementDate(it), fontSize = 10.5.sp, color = tokens.muted)
                }
                if (item.summary.isNotBlank()) {
                    Text(item.summary, fontSize = 12.5.sp, lineHeight = 19.sp, color = tokens.muted)
                }
                if (item.body.isNotBlank()) {
                    Text(item.body, fontSize = 13.sp, lineHeight = 20.sp, color = tokens.ink)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了") }
        },
        dismissButton = if (!url.isNullOrBlank() && AnnouncementRepository.isValidActionUrl(url)) {
            {
                TextButton(onClick = {
                    if (AnnouncementRepository.isTrustedActionUrl(url)) {
                        openAnnouncementUrl(context, url)
                        onDismiss()
                    } else {
                        pendingUrl = url
                    }
                }) { Text(item.actionLabel ?: "查看详情") }
            }
        } else null,
    )
}

@Composable
private fun AnnouncementSeverityChip(item: Announcement) {
    val tone = announcementTone(item)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tone.bg)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(tone.label, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = tone.color)
    }
}

private data class AnnouncementTone(val label: String, val color: Color, val bg: Color)

@Composable
private fun announcementTone(item: Announcement): AnnouncementTone {
    val tokens = LocalDiaryTokens.current
    return when {
        item.isCritical -> AnnouncementTone("重要", tokens.danger, tokens.errorSoft)
        item.isWarning -> AnnouncementTone("注意", tokens.gold, tokens.goldSoft)
        else -> AnnouncementTone("公告", tokens.primary, tokens.primarySoft)
    }
}

private fun formatAnnouncementDate(epochMs: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(epochMs))

private fun openAnnouncementUrl(context: Context, url: String) {
    if (!AnnouncementRepository.isValidActionUrl(url)) return
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
