package com.moonswell.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.moonswell.app.R
import com.moonswell.app.ui.i18n.tr

/** A dialog can disappear on recreation, but a decision must never be replayed. */
internal class LocalChangePrompt {
    class Request(
        val target: String,
        @StringRes val explanation: Int,
        @StringRes val action: Int,
        val run: () -> Unit,
    )

    var pending by mutableStateOf<Request?>(null)
        private set

    fun ask(
        target: String,
        @StringRes explanation: Int,
        @StringRes action: Int = R.string.action_delete,
        change: () -> Unit,
    ) {
        if (pending == null) pending = Request(target, explanation, action, change)
    }

    fun finish(request: Request, confirmed: Boolean) {
        if (pending !== request) return
        pending = null
        if (confirmed) request.run()
    }
}

@Composable
internal fun rememberLocalChangePrompt(): LocalChangePrompt {
    val prompt = remember { LocalChangePrompt() }
    prompt.pending?.let { request ->
        PrivacyDialog(
            title = tr(if (request.action == R.string.action_delete) R.string.ask_delete else R.string.ask_reset_spend),
            detail = tr(request.explanation, request.target),
            confirm = tr(request.action),
            onConfirm = { prompt.finish(request, confirmed = true) },
            onDismiss = { prompt.finish(request, confirmed = false) },
        )
    }
    return prompt
}
