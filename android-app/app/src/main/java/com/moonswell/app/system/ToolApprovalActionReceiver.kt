package com.moonswell.app.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.moonswell.app.BuildConfig
import com.moonswell.app.harness.AgentExecutionManager

/** Only stopping a task is available from the notification shade. */
class ToolApprovalActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_STOP_AGENT || intent.data?.authority != "agent-stop") return
        val turn = intent.data?.lastPathSegment?.takeIf { it.isNotBlank() } ?: return
        AgentExecutionManager.stopActiveTurn(context, expectedTurn = turn)
    }
    companion object {
        const val ACTION_STOP_AGENT = "${BuildConfig.APPLICATION_ID}.action.AGENT_STOP"
    }
}
