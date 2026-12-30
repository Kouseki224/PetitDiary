package io.github.kouseki224.petitdiary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.EventSource
import io.github.kouseki224.petitdiary.data.EventStatus
import io.github.kouseki224.petitdiary.data.HarvestEventEntity
import io.github.kouseki224.petitdiary.ui.components.RadiantBadge
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 截图关联记录选择器：同物种多条记录/多次焕彩时，指定补充到哪一条
@Composable
internal fun RecordBindingList(
    records: List<HarvestEventEntity>,
    selectedId: String?,
    allowNew: Boolean,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    newLabel: String = "新建一条记录",
    newSubtitle: String = "不改动已有历史记录，单独新增一条记录",
    maxShown: Int = 8,
    referenceTime: Long? = null,
    recommendedId: String? = null,
    currentShotUri: String? = null,
) {
    val tokens = LocalDiaryTokens.current
    val confirmed = records.filter { it.status == EventStatus.CONFIRMED }
    val ordered = if (referenceTime != null && referenceTime > 0L) {
        confirmed.sortedWith(
            compareBy<HarvestEventEntity> { kotlin.math.abs(it.capturedAt - referenceTime) }
                .thenByDescending { it.capturedAt },
        )
    } else {
        confirmed.sortedByDescending { it.capturedAt }
    }
    val shown = ordered.take(maxShown)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (allowNew) {
            BindingRow(
                selected = selectedId == null,
                title = newLabel,
                subtitle = newSubtitle,
                onClick = { onSelect(null) },
            )
        }
        shown.forEach { event ->
            val linkedUri = eventLinkedShotUri(event)
            val source = when {
                event.source == EventSource.MANUAL -> "手动"
                event.status == EventStatus.PENDING -> "待确认"
                else -> "自动"
            }
            BindingRow(
                selected = selectedId == event.id,
                title = "${formatBindingTime(event.capturedAt)} · ×${event.quantity.coerceAtLeast(1)}",
                subtitle = buildString {
                    append(event.nameSnapshot)
                    append(" · ")
                    append(source)
                    when {
                        linkedUri != null && linkedUri == currentShotUri -> append(" · 当前留影")
                        linkedUri != null -> append(" · 已有留影")
                    }
                    if (!event.isRadiant) append(" · 未标记焕彩")
                },
                badge = event.isRadiant,
                recommended = event.id == recommendedId,
                onClick = { onSelect(event.id) },
            )
        }
        val total = confirmed.size
        if (total > shown.size) {
            Text(
                "共 $total 条同物种记录，仅显示最近 ${shown.size} 条",
                fontSize = 8.5.sp,
                color = tokens.muted,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
private fun BindingRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    badge: Boolean = false,
    recommended: Boolean = false,
) {
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(pressedScale = 0.98f, onClick = onClick)
            .clip(shape)
            .background(if (selected) tokens.primarySoft else tokens.surface2)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) tokens.primary else tokens.line, shape)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(if (selected) tokens.primary else Color.Transparent)
                .border(1.5.dp, if (selected) tokens.primary else tokens.muted.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(tokens.onPrimary))
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (recommended) {
                    Spacer(Modifier.width(5.dp))
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(tokens.primarySoft)
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                    ) {
                        Text("时间最近", fontSize = 7.5.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
                    }
                }
                if (badge) {
                    Spacer(Modifier.width(5.dp))
                    RadiantBadge()
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                fontSize = 8.5.sp,
                color = tokens.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatBindingTime(ts: Long): String =
    SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(ts))
