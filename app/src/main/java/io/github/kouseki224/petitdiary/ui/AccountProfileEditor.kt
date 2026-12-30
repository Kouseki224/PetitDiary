package io.github.kouseki224.petitdiary.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kouseki224.petitdiary.data.AccountUidReader
import io.github.kouseki224.petitdiary.di.ServiceLocator
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.buttonShape
import io.github.kouseki224.petitdiary.ui.theme.fieldShape
import io.github.kouseki224.petitdiary.ui.theme.tileShape
import io.github.kouseki224.petitdiary.util.RadiantSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountProfileEditorSheet(
    targetHash: String?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = LocalDiaryTokens.current
    val accounts = ServiceLocator.accounts
    val harvest = ServiceLocator.harvest
    val settings = ServiceLocator.settings
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val profile = remember(targetHash) { targetHash?.let { accounts.accountDisplay(it) } }
    val isCreate = profile == null
    var name by remember(targetHash) { mutableStateOf(profile?.aliasOrNick ?: "") }
    var uid by remember(targetHash) { mutableStateOf(profile?.uid ?: "") }
    var disableAuto by remember(targetHash) { mutableStateOf(true) }
    var autoDetectOn by remember { mutableStateOf(settings.autoUidDetect) }
    var error by remember(targetHash) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var deleteInput by remember { mutableStateOf("") }
    var deleteCounts by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var deleteDisableAuto by remember { mutableStateOf(true) }
    val knownAccounts by accounts.knownAccountsFlow.collectAsStateWithLifecycle()
    val profileVersion by accounts.profileVersionFlow.collectAsStateWithLifecycle()
    val profileCount = remember(knownAccounts, profileVersion) { accounts.accountDisplays().size }
    val canDelete = profile != null && !profile.isDefault && profileCount > 1
    val cleanUid = uid.trim()
    val uidChanged = profile == null ||
        if (profile.isDefault) cleanUid.isNotEmpty() else cleanUid != profile.uid

    fun saveProfile() {
        if (busy) return
        val cleanName = name.trim().take(16)
        if (isCreate || profile == null) {
            if (!AccountUidReader.isValidUid(cleanUid)) {
                error = "请输入完整的 9 位数字 UID"
                return
            }
            if (ServiceLocator.captureActive.value) {
                error = "正在记录中，请先停止记录再新建档案"
                return
            }
            val newHash = accounts.hashOf(cleanUid)
            if (accounts.knownAccountsFlow.value.contains(newHash)) {
                error = "该 UID 已存在档案，请切换后编辑原档案"
                return
            }
            busy = true
            error = null
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val previous = accounts.activeAccount
                        if (previous == AccountUidReader.DEFAULT_ACCOUNT) {
                            harvest.claimDefaultAccount(newHash)
                            try {
                                accounts.claimDefaultProfile(newHash, cleanUid)
                                RadiantSupport.reassignShotsAccount(context, AccountUidReader.DEFAULT_ACCOUNT, newHash)
                                if (cleanName.isNotBlank()) accounts.setAlias(newHash, cleanName)
                            } catch (t: Throwable) {
                                runCatching { harvest.reassignAccountData(newHash, AccountUidReader.DEFAULT_ACCOUNT) }
                                throw t
                            }
                        } else {
                            accounts.remember(newHash)
                            accounts.setUid(newHash, cleanUid)
                            if (cleanName.isNotBlank()) accounts.setAlias(newHash, cleanName)
                        }
                        accounts.setActive(newHash)
                        if (disableAuto && settings.autoUidDetect) {
                            settings.autoUidDetect = false
                            ServiceLocator.controller.onAutoUidSettingChanged()
                        }
                    }
                }
                busy = false
                if (result.isSuccess) {
                    Toast.makeText(context, "已创建并切换到新档案", Toast.LENGTH_SHORT).show()
                    onSaved()
                } else {
                    error = "创建失败：${result.exceptionOrNull()?.message ?: "请重试"}"
                }
            }
            return
        }
        val old = profile
        if (!old.isDefault && !AccountUidReader.isValidUid(cleanUid)) {
            error = "请输入完整的 9 位数字 UID"
            return
        }
        if (old.isDefault && cleanUid.isNotEmpty() && !AccountUidReader.isValidUid(cleanUid)) {
            error = "请输入完整的 9 位数字 UID"
            return
        }
        if (uidChanged && ServiceLocator.captureActive.value) {
            error = "正在记录中，请先停止记录再修改 UID"
            return
        }
        val newHash = if (uidChanged) accounts.hashOf(cleanUid) else old.hash
        if (uidChanged && newHash != old.hash && accounts.knownAccountsFlow.value.contains(newHash)) {
            error = "该 UID 已被另一个档案使用"
            return
        }
        busy = true
        error = null
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    when {
                        !uidChanged -> {
                            accounts.setAlias(old.hash, cleanName)
                        }
                        old.isDefault -> {
                            harvest.claimDefaultAccount(newHash)
                            try {
                                accounts.claimDefaultProfile(newHash, cleanUid)
                                RadiantSupport.reassignShotsAccount(context, AccountUidReader.DEFAULT_ACCOUNT, newHash)
                                accounts.setAlias(newHash, cleanName)
                                accounts.setActive(newHash)
                            } catch (t: Throwable) {
                                runCatching { harvest.reassignAccountData(newHash, AccountUidReader.DEFAULT_ACCOUNT) }
                                throw t
                            }
                        }
                        else -> {
                            harvest.reassignAccountData(old.hash, newHash)
                            val migrated = accounts.migrateProfile(old.hash, newHash, cleanUid, cleanName)
                            if (!migrated) {
                                runCatching { harvest.reassignAccountData(newHash, old.hash) }
                                throw IllegalStateException("目标 UID 已存在档案")
                            }
                            RadiantSupport.reassignShotsAccount(context, old.hash, newHash)
                        }
                    }
                    if (uidChanged && disableAuto && settings.autoUidDetect) {
                        settings.autoUidDetect = false
                        ServiceLocator.controller.onAutoUidSettingChanged()
                    }
                }
            }
            busy = false
            if (result.isSuccess) {
                Toast.makeText(
                    context,
                    when {
                        uidChanged -> "档案已更新，记录已迁移到新 UID"
                        else -> "档案名称已保存"
                    },
                    Toast.LENGTH_SHORT,
                ).show()
                onSaved()
            } else {
                error = "保存失败：${result.exceptionOrNull()?.message ?: "请重试"}"
            }
        }
    }

    fun openDeleteDialog() {
        val old = profile ?: return
        deleteInput = ""
        deleteCounts = null
        deleteDisableAuto = true
        showDelete = true
        scope.launch {
            deleteCounts = runCatching { withContext(Dispatchers.IO) { harvest.accountDataCounts(old.hash) } }.getOrNull()
        }
    }

    fun confirmDelete() {
        val old = profile ?: return
        if (busy || deleteInput.trim() != "删除") return
        if (ServiceLocator.captureActive.value) {
            showDelete = false
            error = "正在记录中，请先停止记录再删除档案"
            return
        }
        busy = true
        error = null
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    harvest.deleteAccountData(old.hash)
                    RadiantSupport.removeShotsForAccount(context, old.hash)
                    accounts.removeProfile(old.hash)
                    if (deleteDisableAuto && settings.autoUidDetect) {
                        settings.autoUidDetect = false
                        ServiceLocator.controller.onAutoUidSettingChanged()
                    }
                }
            }
            busy = false
            showDelete = false
            if (result.isSuccess) {
                Toast.makeText(context, "已删除档案「${old.name}」", Toast.LENGTH_SHORT).show()
                onSaved()
            } else {
                error = "删除失败：${result.exceptionOrNull()?.message ?: "请重试"}"
            }
        }
    }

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
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 2.dp, bottom = 22.dp),
        ) {
            Text(
                if (isCreate) "新建档案" else "编辑档案",
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = tokens.titleFont,
                color = tokens.ink,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (isCreate) "输入游戏右下角的 9 位 UID 创建独立档案；档案名选填。" else "可自由修改档案名称与 UID；修改 UID 会把该档案的全部记录迁移到新 UID。",
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                color = tokens.muted,
            )
            Spacer(Modifier.height(12.dp))
            ProfileFieldLabel("档案名称")
            Spacer(Modifier.height(6.dp))
            ProfileTextField(
                value = name,
                onValueChange = { name = it.take(16) },
                placeholder = "选填，最多 16 字",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            ProfileFieldLabel("游戏 UID（9 位）")
            Spacer(Modifier.height(6.dp))
            ProfileTextField(
                value = uid,
                onValueChange = { raw ->
                    uid = raw.filter { it.isDigit() }.take(9)
                    error = null
                },
                placeholder = if (profile?.isDefault == true) "选填；填写后转为该 UID 的档案" else "9 位数字 UID",
                modifier = Modifier.fillMaxWidth(),
                keyboardType = KeyboardType.Number,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                if (profile?.isDefault == true) {
                    "默认档案可继续留空 UID 仅使用名称；填写 9 位 UID 会把默认档案的记录迁移到对应 UID 档案。"
                } else {
                    "修改 UID 后，原 UID 的自动识别不会再命中此档案；同一 UID 不能重复创建档案。"
                },
                fontSize = 9.5.sp,
                lineHeight = 14.sp,
                color = tokens.muted,
            )
            if (autoDetectOn && (isCreate || uidChanged)) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressClickable(pressedScale = 0.98f) { disableAuto = !disableAuto }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    val boxColor = if (disableAuto) tokens.primary else tokens.line
                    Box(
                        Modifier
                            .padding(top = 1.dp)
                            .size(18.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (disableAuto) tokens.primary else tokens.surface2)
                            .border(1.dp, boxColor, RoundedCornerShape(5.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (disableAuto) {
                            Text("✓", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("保存后关闭「自动识别游戏账号」", fontSize = 12.sp, fontWeight = FontWeight.W700, color = tokens.ink)
                        Text(
                            "避免回到游戏后按右下角 UID 自动切回/重建档案；之后可在设置里重新开启。",
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            color = tokens.muted,
                        )
                    }
                }
            }
            error?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Text(msg, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .pressClickable(enabled = !busy, pressedScale = 0.97f, onClick = onDismiss)
                        .clip(buttonShape())
                        .background(tokens.surface2)
                        .border(1.dp, tokens.line, buttonShape()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", fontSize = 13.sp, fontWeight = FontWeight.W700, color = tokens.muted)
                }
                Box(
                    Modifier
                        .weight(2f)
                        .height(44.dp)
                        .pressClickable(enabled = !busy, pressedScale = 0.97f) { saveProfile() }
                        .clip(buttonShape())
                        .background(if (busy) tokens.line else tokens.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        when {
                            busy -> "处理中…"
                            isCreate -> "创建并切换"
                            uidChanged -> "保存并迁移记录"
                            else -> "保存修改"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.onPrimary,
                    )
                }
            }
            if (!isCreate) {
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .pressClickable(enabled = !busy && canDelete, pressedScale = 0.97f) { openDeleteDialog() }
                        .clip(buttonShape())
                        .background(if (canDelete) MaterialTheme.colorScheme.error.copy(alpha = 0.10f) else tokens.surface2)
                        .border(1.dp, if (canDelete) MaterialTheme.colorScheme.error.copy(alpha = 0.35f) else tokens.line, buttonShape()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (canDelete) "删除档案…" else "至少保留一个档案，当前不可删除",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (canDelete) MaterialTheme.colorScheme.error else tokens.muted,
                    )
                }
            }
        }
    }

    if (showDelete && profile != null) {
        val counts = deleteCounts
        AlertDialog(
            onDismissRequest = { if (!busy) showDelete = false },
            title = { Text("删除档案「${profile.name}」？", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column {
                    Text(
                        "将永久删除该档案的全部收获记录、场次、待确认与焕彩记录，以及名称/UID 设置；其他档案不受影响。\n\n" +
                            "系统中已保存到相册的焕彩图片不会被删除，但应用内的留影索引会一并移除。\n\n" +
                            "当前档案：" +
                            (if (profile.uid.isNotBlank()) "UID ${profile.uid}" else "默认档案") +
                            (counts?.let { " · ${it.first} 条记录 · ${it.second} 个场次" } ?: ""),
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = tokens.ink,
                    )
                    if (settings.autoUidDetect) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressClickable(pressedScale = 0.98f) { deleteDisableAuto = !deleteDisableAuto }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                Modifier
                                    .padding(top = 1.dp)
                                    .size(18.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (deleteDisableAuto) tokens.primary else tokens.surface2)
                                    .border(1.dp, if (deleteDisableAuto) tokens.primary else tokens.line, RoundedCornerShape(5.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (deleteDisableAuto) {
                                    Text("✓", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "同时关闭自动识别账号（否则回到游戏可能重新建立该 UID 档案）",
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                                color = tokens.muted,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("请输入「删除」以确认：", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = tokens.ink)
                    Spacer(Modifier.height(6.dp))
                    ProfileTextField(
                        value = deleteInput,
                        onValueChange = { deleteInput = it.take(4) },
                        placeholder = "删除",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && deleteInput.trim() == "删除",
                    onClick = { confirmDelete() },
                ) {
                    Text("永久删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!busy) showDelete = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ProfileFieldLabel(text: String) {
    Text(
        text,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        color = LocalDiaryTokens.current.muted,
        modifier = Modifier.padding(horizontal = 2.dp),
    )
}

@Composable
private fun ProfileTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val tokens = LocalDiaryTokens.current
    val shape = fieldShape()
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(tokens.surface2)
            .border(1.dp, tokens.line, shape)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontSize = 12.sp, color = tokens.muted)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = TextStyle(fontSize = 13.sp, color = tokens.ink),
            cursorBrush = SolidColor(tokens.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
