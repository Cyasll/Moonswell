package com.antigravity.companion.system

import com.antigravity.companion.BuildConfig

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.antigravity.companion.harness.AgentExecutionManager
import com.antigravity.companion.harness.ToolApprovalDecision

/**
 * Receives Approve / Session-Allow / Deny / Stop button clicks straight from
 * Android's notification shade or lock screen and resumes the background Agent immediately.
 */
class ToolApprovalActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val approvalId = intent.getStringExtra(EXTRA_APPROVAL_ID)
        when (intent.action) {
            ACTION_ALLOW_ONCE -> {
                AppNotificationManager.cancelApprovalNotification(context)
                AgentExecutionManager.resolveApproval(context, approvalId, ToolApprovalDecision.ALLOW_ONCE)
            }
            ACTION_ALLOW_SESSION -> {
                AppNotificationManager.cancelApprovalNotification(context)
                AgentExecutionManager.resolveApproval(context, approvalId, ToolApprovalDecision.ALLOW_SESSION)
            }
            ACTION_DENY -> {
                AppNotificationManager.cancelApprovalNotification(context)
                AgentExecutionManager.resolveApproval(context, approvalId, ToolApprovalDecision.DENY)
            }
            ACTION_STOP_AGENT -> {
                AgentExecutionManager.stopActiveTurn(context)
            }
        }
    }

    companion object {
        const val ACTION_ALLOW_ONCE = "${BuildConfig.APPLICATION_ID}.action.TOOL_ALLOW_ONCE"
        const val ACTION_ALLOW_SESSION = "${BuildConfig.APPLICATION_ID}.action.TOOL_ALLOW_SESSION"
        const val ACTION_DENY = "${BuildConfig.APPLICATION_ID}.action.TOOL_DENY"
        const val ACTION_STOP_AGENT = "${BuildConfig.APPLICATION_ID}.action.AGENT_STOP"
        const val EXTRA_APPROVAL_ID = "extra_approval_id"
    }
}
