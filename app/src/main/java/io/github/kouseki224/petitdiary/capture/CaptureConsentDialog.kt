package io.github.kouseki224.petitdiary.capture

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import android.os.Build

@Composable
fun CaptureConsentDialog(
    onDismiss: () -> Unit,
    onSelect: (CaptureShareMode) -> Unit,
) {
    val apiLevel = Build.VERSION.SDK_INT
    val landscape = CaptureConsentGuide.isLandscapeOrientation(LocalConfiguration.current.orientation)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(CaptureConsentGuide.TITLE, fontWeight = FontWeight.W800) },
        text = {
            Text(
                CaptureConsentGuide.message(apiLevel, landscape),
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        },
        confirmButton = {
            if (CaptureConsentGuide.supportsShareModeChoice(apiLevel)) {
                Column(horizontalAlignment = Alignment.End) {
                    CaptureConsentGuide.modeOptions(apiLevel, landscape).forEach { (mode, label) ->
                        TextButton(onClick = { onSelect(mode) }) { Text(label) }
                    }
                }
            } else {
                TextButton(onClick = { onSelect(CaptureShareMode.FullDisplay) }) {
                    Text(CaptureConsentGuide.CONFIRM)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(CaptureConsentGuide.CANCEL) }
        },
    )
}
