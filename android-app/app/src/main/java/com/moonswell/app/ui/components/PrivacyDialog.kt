package com.moonswell.app.ui.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.moonswell.app.system.MoonswellAccessibilityService
import com.moonswell.app.R
import com.moonswell.app.ui.i18n.tr

@Composable
internal fun PhoneUseDisclosure(recipient: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    PrivacyDialog(
        title = tr(R.string.release_phone_title),
        detail = if (android.os.Build.VERSION.SDK_INT >= 34) tr(R.string.release_phone_body, recipient)
            else tr(R.string.phone_manual_disclosure),
        onConfirm = {
            onDismiss()
            MoonswellAccessibilityService.openAccessibilitySettings(context)
        },
        onDismiss = onDismiss,
    )
}

@Composable
fun PrivacyDialog(
    title: String,
    detail: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirm: String = tr(R.string.action_confirm),
    cancel: String = tr(R.string.action_cancel),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(detail, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(cancel) } },
    )
}
