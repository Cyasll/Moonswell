package com.moonswell.app.harness

import com.moonswell.app.data.ChatMessage

internal fun ChatMessage.interruptionTrace(): String {
    if (toolCalls.isEmpty() || !content.contains("执行已中断")) return ""
    val trace = toolCalls.takeLast(5).joinToString("；") { tc ->
        val status = if (tc.isError) "失败/中断" else "完成"
        "${tc.name}($status)"
    }
    return "\n[上一轮已执行步骤摘要：$trace]"
}

/** A model must not be instructed to use a capability that isn't in the current catalogue. */
internal fun toolInstructions(tools: Set<String>) = buildString {
    if (tools.isEmpty()) return@buildString
    appendLine("Use only tools offered for this request. Respect denials, consent scopes and stop requests. Never retry a denied or uncertain action.")
    if ("web_search" in tools) appendLine("Use web_search for current information and cite the sources.")
    if ("web_fetch_page" in tools) appendLine("Use web_fetch_page when a snippet does not give enough detail.")
    if ("subsession_spawn" in tools) appendLine("Use subsession_spawn for independent read-only subtasks when appropriate.")
    if ("memory_read" in tools) appendLine("Use memory_read only for context relevant to the user's request.")
    if ("memory_upsert" in tools) appendLine("Use memory_upsert for lasting preferences the user wants remembered.")
    if ("gallery_search_media" in tools || "gallery_inspect_media" in tools) {
        if ("gallery_inspect_media" in tools) {
            appendLine("Use gallery_inspect_media only for 1–6 media_ref values returned by a gallery search in this turn.")
        }
        appendLine("For media returned by a gallery tool, use [description](moonswell-media://image/<id>) or [description](moonswell-media://video/<id>). Never guess media IDs.")
    }
    if (tools.none { it.startsWith("phone_") }) return@buildString
    appendLine("## Phone Use")
    if ("device_launch_app" in tools) appendLine("Prefer device_launch_app to searching the launcher.")
    if (tools.filter { it.startsWith("phone_") }.singleOrNull() == "phone_request_user_handoff") {
        appendLine("Only user handoff is available. Ask the user to do the cross-app step with phone_request_user_handoff. Do not assume success or expect screen data. Never ask for credentials or codes.")
        return@buildString
    }
    if ("phone_ui_tree" in tools) appendLine("Start with phone_ui_tree. Reuse a current ui_after when supplied.")
    if ("phone_tap_text" in tools) appendLine("Prefer phone_tap_text over coordinates on labelled controls.")
    if ("phone_screenshot" in tools) appendLine("Use phone_screenshot only if visual detail is necessary.")
    if ("phone_wait" in tools) appendLine("Use phone_wait for loading screens. Stop repeated actions if the page does not change.")
    append("For passwords, login, OTP, CAPTCHA, biometric or payment confirmation and sensitive screens, stop all interaction. ")
    if ("phone_request_user_handoff" in tools) appendLine("Use phone_request_user_handoff and wait for the user.")
    else appendLine("Ask the user to take over.")
    appendLine("After a handoff check the current screen before continuing. Never repeat a submission when the result is uncertain.")
}
