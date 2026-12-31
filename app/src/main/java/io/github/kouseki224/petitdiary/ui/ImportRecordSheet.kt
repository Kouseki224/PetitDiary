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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.AccountDisplay
import io.github.kouseki224.petitdiary.data.ImportOwnerRelation
import io.github.kouseki224.petitdiary.data.RecordImportPreview
import io.github.kouseki224.petitdiary.data.importOwnerRelation
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.fieldShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.TimeUtil

internal data class PendingRecordImport(
    val json: String,
    val preview: RecordImportPreview,
    val targetHash: String,
    val targetDisplay: AccountDisplay,
    val sourceProfile: AccountDisplay?,
) {
    val ownerRelation: ImportOwnerRelation
        get() = importOwnerRelation(preview.sourceUid, targetDisplay.uid)
}

private enum class ImportNoticeTone {
    MATCH,
    WARNING,
    NEUTRAL,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportRecordSheet(
    pending: PendingRecordImport,
    busy: Boolean,
    error: String?,
    captureActive: Boolean,
    onDismiss: () -> Unit,
    onConfirmCurrent: () -> Unit,
    onCreateOrSwitchSource: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val busyState = rememberUpdatedState(busy)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value -> value != SheetValue.Hidden || !busyState.value },
    )
    val relation = pending.ownerRelation
    val mismatch = relation == ImportOwnerRelation.MISMATCH
    val sourceProfile = pending.sourceProfile

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.outline),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 2.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (mismatch) "来源档案不一致" else "确认导入记录",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = tokens.titleFont,
                    color = tokens.ink,
                )
                Text(
                    when (relation) {
                        ImportOwnerRelation.MATCH -> "已核对来源与目标档案，确认后写入本地记录。"
                        ImportOwnerRelation.MISMATCH -> "导入前请确认来源 UID 与目标档案，避免混入其他账号的记录。"
                        ImportOwnerRelation.UNSPECIFIED -> "文件未标注来源 UID，请先确认来源再导入当前档案。"
                    },
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = tokens.ink.copy(alpha = 0.78f),
                )
            }

            ImportInfoCard(pending)

            when (relation) {
                ImportOwnerRelation.MATCH -> ImportNoticeCard(
                    title = "来源 UID 与当前档案一致",
                    body = "记录将归入当前档案「${pending.targetDisplay.name}」。",
                    tone = ImportNoticeTone.MATCH,
                )
                ImportOwnerRelation.MISMATCH -> {
                    val currentUid = pending.targetDisplay.uid.ifBlank { "未绑定 UID" }
                    val body = buildString {
                        append("来源 UID ${pending.preview.sourceUid} 与当前档案 UID $currentUid 不一致。")
                        append("仍导入当前档案会混合两份记录，请先确认文件来源。")
                        if (pending.targetDisplay.isDefault && sourceProfile == null) {
                            append("\n当前为默认档案：新建来源档案时，默认档案已有记录与留影会一并迁入新档案。")
                        }
                        if (captureActive) {
                            append("\n正在记录中：停止记录后才能新建或切换档案，当前仍可直接导入。")
                        }
                    }
                    ImportNoticeCard(
                        title = "来源 UID 与当前档案不一致",
                        body = body,
                        tone = ImportNoticeTone.WARNING,
                    )
                }
                ImportOwnerRelation.UNSPECIFIED -> ImportNoticeCard(
                    title = "文件未标注来源 UID",
                    body = "可能来自旧版导出或未绑定 UID 的档案；记录将归入当前档案「${pending.targetDisplay.name}」。",
                    tone = ImportNoticeTone.NEUTRAL,
                )
            }

            Text(
                "重复记录会自动跳过；导入文件中的识别证据可能包含 UID、OCR 原文或本地截图路径。",
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                color = tokens.ink.copy(alpha = 0.78f),
            )

            if (busy) {
                Row(
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = tokens.primary,
                    )
                    Text("正在导入，请稍候…", fontSize = 11.sp, color = tokens.ink.copy(alpha = 0.78f))
                }
            }

            error?.let { message ->
                val shape = fieldShape()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(tokens.errorSoft)
                        .border(1.dp, tokens.danger.copy(alpha = 0.35f), shape)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                ) {
                    Text(message, fontSize = 11.sp, lineHeight = 16.sp, color = tokens.onErrorSoft)
                }
            }

            if (mismatch) {
                ImportActionCard(
                    title = if (sourceProfile != null) "切换到来源档案并导入" else "新建来源 UID 档案并导入",
                    subtitle = if (sourceProfile != null) {
                        "档案「${sourceProfile.name}」已存在，切换后导入这些记录"
                    } else {
                        "为 UID ${pending.preview.sourceUid} 建立独立档案后导入"
                    },
                    primary = true,
                    enabled = !busy && !captureActive,
                    onClick = onCreateOrSwitchSource,
                )
                ImportActionCard(
                    title = "仍导入当前档案",
                    subtitle = "归入「${pending.targetDisplay.name}」，与当前记录合并",
                    primary = false,
                    enabled = !busy,
                    onClick = onConfirmCurrent,
                )
                ImportCancelButton(enabled = !busy, onClick = onDismiss)
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .semantics { role = Role.Button }
                            .pressClickable(enabled = !busy, pressedScale = 0.97f, onClick = onDismiss)
                            .clip(buttonShape())
                            .background(tokens.surface2)
                            .border(1.dp, tokens.line, buttonShape()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "取消",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.W700,
                            color = tokens.ink.copy(alpha = if (busy) 0.5f else 0.78f),
                        )
                    }
                    Box(
                        Modifier
                            .weight(2f)
                            .height(48.dp)
                            .semantics { role = Role.Button }
                            .pressClickable(enabled = !busy, pressedScale = 0.97f, onClick = onConfirmCurrent)
                            .clip(buttonShape())
                            .background(tokens.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (busy) "处理中…" else "导入当前档案",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.onPrimary.copy(alpha = if (busy) 0.88f else 1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportInfoCard(pending: PendingRecordImport) {
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    val preview = pending.preview
    val sourceLabel = when {
        preview.sourceUid.isBlank() -> "未标注"
        pending.sourceProfile != null -> pending.sourceProfile.importLabel()
        else -> "UID ${preview.sourceUid}（本机未建档）"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.surface2)
            .border(1.dp, tokens.line, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(
            "文件信息",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.primary,
            letterSpacing = 0.6.sp,
        )
        ImportInfoRow("来源档案", sourceLabel)
        ImportInfoRow("导出时间", if (preview.exportedAt > 0L) TimeUtil.dateTime(preview.exportedAt) else "未标注")
        ImportInfoRow("文件内容", "${preview.events} 条记录 · ${preview.sessions} 个场次")
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(tokens.line.copy(alpha = 0.7f)),
        )
        ImportInfoRow("导入到", pending.targetDisplay.importLabel(), emphasize = true)
    }
}

@Composable
private fun ImportInfoRow(
    label: String,
    value: String,
    emphasize: Boolean = false,
) {
    val tokens = LocalDiaryTokens.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            label,
            modifier = Modifier.width(56.dp),
            fontSize = 10.5.sp,
            lineHeight = 16.sp,
            color = tokens.ink.copy(alpha = 0.72f),
        )
        Text(
            value,
            modifier = Modifier.weight(1f),
            fontSize = if (emphasize) 12.5.sp else 12.sp,
            lineHeight = 17.sp,
            fontWeight = if (emphasize) FontWeight.ExtraBold else FontWeight.W700,
            color = tokens.ink,
        )
    }
}

@Composable
private fun ImportNoticeCard(
    title: String,
    body: String,
    tone: ImportNoticeTone,
) {
    val tokens = LocalDiaryTokens.current
    val shape = tileShape()
    val (background, accent) = when (tone) {
        ImportNoticeTone.MATCH -> tokens.primarySoft to tokens.primary
        ImportNoticeTone.WARNING -> tokens.butterSoft to tokens.gold
        ImportNoticeTone.NEUTRAL -> tokens.surface2 to tokens.muted
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(1.dp, accent.copy(alpha = 0.35f), shape)
            .padding(11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .padding(top = 4.dp)
                .size(7.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.ink,
            )
            Text(
                body,
                fontSize = 11.sp,
                lineHeight = 16.5.sp,
                color = tokens.ink.copy(alpha = 0.82f),
            )
        }
    }
}

@Composable
private fun ImportActionCard(
    title: String,
    subtitle: String,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val shape = buttonShape()
    val background = if (primary && enabled) tokens.primary else tokens.surface2
    val border = if (primary && enabled) tokens.primary else tokens.line
    val titleColor = when {
        !enabled -> tokens.muted
        primary -> tokens.onPrimary
        else -> tokens.ink
    }
    val subtitleColor = when {
        !enabled -> tokens.muted
        primary -> tokens.onPrimary.copy(alpha = 0.82f)
        else -> tokens.ink.copy(alpha = 0.72f)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { role = Role.Button }
            .pressClickable(enabled = enabled, pressedScale = 0.985f, onClick = onClick)
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = titleColor)
        Text(subtitle, fontSize = 11.sp, lineHeight = 15.5.sp, color = subtitleColor)
    }
}

@Composable
private fun ImportCancelButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics { role = Role.Button }
            .pressClickable(enabled = enabled, pressedScale = 0.97f, onClick = onClick)
            .clip(buttonShape())
            .background(tokens.surface2)
            .border(1.dp, tokens.line, buttonShape()),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "取消",
            fontSize = 13.sp,
            fontWeight = FontWeight.W700,
            color = tokens.ink.copy(alpha = if (enabled) 0.78f else 0.5f),
        )
    }
}

private fun AccountDisplay.importLabel(): String = when {
    uid.isNotBlank() && name == "UID $uid" -> name
    uid.isNotBlank() -> "$name · UID $uid"
    isDefault -> "默认档案"
    else -> "UID 待识别"
}
