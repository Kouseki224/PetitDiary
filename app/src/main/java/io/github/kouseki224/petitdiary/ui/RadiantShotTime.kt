package io.github.kouseki224.petitdiary.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// 读取截图本身的拍摄时间：优先 EXIF 原始时间，其次 MediaStore DATE_TAKEN；拿不到就返回 null
internal object RadiantShotTime {
    const val MODE_SHOT = "shot"
    const val MODE_NOW = "now"
    const val MODE_CUSTOM = "custom"

    private const val MIN_VALID_MS = 946684800000L // 2000-01-01
    private const val MAX_FUTURE_SKEW_MS = 86_400_000L
    private val EXIF_FORMATS = listOf("yyyy:MM:dd HH:mm:ss", "yyyy-MM-dd HH:mm:ss")

    fun parseExifDateTime(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.startsWith("0000")) return null
        for (pattern in EXIF_FORMATS) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.CHINA).parse(value)?.time
            }.getOrNull()
            if (parsed != null && isValid(parsed)) return parsed
        }
        return null
    }

    private fun isValid(ts: Long): Boolean = ts >= MIN_VALID_MS && ts <= System.currentTimeMillis() + MAX_FUTURE_SKEW_MS

    suspend fun readCaptureTime(context: Context, uri: Uri): Long? = withContext(Dispatchers.IO) {
        readFromExif(context, uri) ?: readFromMediaStore(context, uri)
    }

    private fun readFromExif(context: Context, uri: Uri): Long? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val exif = ExifInterface(input)
            listOf(
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_DATETIME_DIGITIZED,
                ExifInterface.TAG_DATETIME,
            ).firstNotNullOfOrNull { tag -> parseExifDateTime(exif.getAttribute(tag)) }
        }
    }.getOrNull()

    private fun readFromMediaStore(context: Context, uri: Uri): Long? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(MediaStore.Images.Media.DATE_TAKEN),
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
            if (index < 0 || cursor.isNull(index)) return@use null
            val value = cursor.getLong(index)
            if (isValid(value)) value else null
        }
    }.getOrNull()

    fun formatTime(ts: Long): String =
        SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(ts))
}

internal fun pickDateTimeDialog(context: Context, initial: Long, onPicked: (Long) -> Unit) {
    val cal = Calendar.getInstance().apply { timeInMillis = initial }
    DatePickerDialog(
        context,
        { _, year, month, day ->
            val picked = Calendar.getInstance().apply {
                set(year, month, day, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), 0)
                set(Calendar.MILLISECOND, 0)
            }
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    picked.set(Calendar.HOUR_OF_DAY, hour)
                    picked.set(Calendar.MINUTE, minute)
                    onPicked(picked.timeInMillis)
                },
                picked.get(Calendar.HOUR_OF_DAY),
                picked.get(Calendar.MINUTE),
                true,
            ).show()
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH),
    ).show()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShotTimeChooser(
    detectedAt: Long?,
    mode: String,
    nowAt: Long,
    selectedAt: Long,
    onUseShot: (Long) -> Unit,
    onUseNow: () -> Unit,
    modifier: Modifier = Modifier,
    onCustom: (() -> Unit)? = null,
) {
    Column(modifier) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (detectedAt != null) {
                ShotTimeChip(
                    label = "截图时间 ${RadiantShotTime.formatTime(detectedAt)}",
                    selected = mode == RadiantShotTime.MODE_SHOT,
                    onClick = { onUseShot(detectedAt) },
                )
            }
            ShotTimeChip(
                label = "当前时间 ${RadiantShotTime.formatTime(nowAt)}",
                selected = mode == RadiantShotTime.MODE_NOW,
                onClick = onUseNow,
            )
            onCustom?.let { pick ->
                ShotTimeChip(
                    label = if (mode == RadiantShotTime.MODE_CUSTOM) {
                        "自定义 ${RadiantShotTime.formatTime(selectedAt)}"
                    } else {
                        "自定义时间"
                    },
                    selected = mode == RadiantShotTime.MODE_CUSTOM,
                    onClick = pick,
                )
            }
        }
        if (detectedAt == null) {
            Spacer(Modifier.height(4.dp))
            Text(
                "未读取到截图拍摄时间，可使用当前时间或自定义时间",
                fontSize = 8.5.sp,
                color = LocalDiaryTokens.current.muted,
            )
        }
    }
}

@Composable
private fun ShotTimeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val tokens = LocalDiaryTokens.current
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .pressClickable(pressedScale = 0.94f, onClick = onClick)
            .clip(shape)
            .background(if (selected) tokens.primary else tokens.surface2)
            .border(1.dp, if (selected) tokens.primary else tokens.line, shape)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) tokens.onPrimary else tokens.ink,
            maxLines = 1,
        )
    }
}
