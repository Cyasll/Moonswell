package com.moonswell.app.computer

import com.moonswell.app.R

internal fun LinkProblem.messageId() = when (this) {
    LinkProblem.FORMAT -> R.string.computer_format
    LinkProblem.EXPIRED -> R.string.computer_expired
    LinkProblem.USED -> R.string.computer_used
    LinkProblem.VERSION -> R.string.computer_version
    LinkProblem.CERTIFICATE -> R.string.computer_certificate
    LinkProblem.NETWORK -> R.string.computer_network
    LinkProblem.DENIED -> R.string.computer_denied
    LinkProblem.OFFLINE -> R.string.computer_offline
    LinkProblem.EMPTY -> R.string.computer_no_models
    LinkProblem.ACCOUNT -> R.string.computer_changed
    LinkProblem.AUTH -> R.string.computer_auth
    LinkProblem.QUOTA -> R.string.computer_quota
    LinkProblem.MODEL -> R.string.computer_model
    LinkProblem.ISOLATION -> R.string.computer_isolation
    LinkProblem.INTERRUPTED -> R.string.task_uncertain
    LinkProblem.UNSUPPORTED -> R.string.computer_unsupported
    LinkProblem.REVOKED -> R.string.computer_revoked
    LinkProblem.PROTOCOL -> R.string.computer_protocol
    LinkProblem.TOO_LARGE -> R.string.computer_large
    LinkProblem.BUSY -> R.string.computer_busy
    LinkProblem.STORAGE -> R.string.computer_storage
}
