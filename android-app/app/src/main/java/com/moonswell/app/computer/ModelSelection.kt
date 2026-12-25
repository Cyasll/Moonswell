package com.moonswell.app.computer

import com.moonswell.app.data.*
import com.moonswell.app.harness.AgentExecutionManager
import com.moonswell.app.harness.SessionGrants

internal data class ModelChoice(
    val model: String, val card: String? = null, val device: String? = null,
    val account: String? = null, val level: String? = null,
) {
    fun sameSource(session: ChatSession) = session.remoteDeviceId == device &&
        session.remoteAccountId == account && session.boundCardId == card

    fun needsNew(session: ChatSession) = session.isReadOnly ||
        (!sameSource(session) && (session.messages.isNotEmpty() || !session.draft.isEmpty || session.remotePendingTurn != null))
}

internal fun ComputerCard.choice(modelId: String): ModelChoice? {
    val details = profile?.takeIf { available } ?: return null
    val model = details.model(modelId) ?: return null
    return ModelChoice(model.id,device=id,account=details.identity,level=model.defaultLevel)
}

/** A new provider never receives an old transcript or an unsent draft as a side effect. */
internal fun VaultRepository.chooseModel(
    selected: ModelChoice, title: String, sessionId: String? = state.value.activeSession?.id,
    keepDraft: Boolean = false,
    newChatGroup: String? = null,
): Boolean {
    val stateAtOpen = state.value
    val session = stateAtOpen.sessions.find { it.id == sessionId && it.visible }
    val source = selected.card?.let { id -> stateAtOpen.apiCards.find { it.id == id } }
    if (selected.model.isBlank()) return false
    if (selected.device == null && (source == null || selected.model !in source.availableModels + source.selectedModelId)) return false
    if (selected.device != null && (selected.account == null || selected.card != null)) return false
    if (newChatGroup != null || session == null || selected.needsNew(session) || (keepDraft && !selected.sameSource(session)) ||
        AgentExecutionManager.state.value.sessionId == session.id) {
        val created = createNewSession(title=title, boundCardId=selected.card,boundModelId=selected.model,
            groupName=newChatGroup ?: session?.groupName.orEmpty(), remoteDeviceId=selected.device,remoteAccountId=selected.account)
        return created != null
    }

    var applied = false
    val saved = mutate { cur ->
        val current = cur.sessions.firstOrNull { it.id == session.id && it.visible } ?: return@mutate cur
        if (selected.needsNew(current)) return@mutate cur
        val same = selected.sameSource(current)
        val unchanged = same && current.boundModelId == selected.model
        val bound = if (unchanged) current else current.copy(
            boundCardId = selected.card, boundModelId = selected.model, remoteDeviceId = selected.device,
            remoteAccountId = selected.account, remoteThreadId = current.remoteThreadId.takeIf { same },
            thinkingLevel = ThinkingLevel.AUTO, thinkingTierWire = selected.level.orEmpty(),
            permissionRevision = current.permissionRevision + 1,
            permissionTemplate = if (same) current.permissionTemplate else current.permissionTemplate.safeDefault(),
        )
        applied = true
        cur.copy(activeSessionId = bound.id, activeCardId = selected.card ?: cur.activeCardId,
            sessions = cur.sessions.map { if (it.id == bound.id) bound else it },
            apiCards = cur.apiCards.map { if (it.id == selected.card) it.copy(selectedModelId=selected.model) else it })
    }
    if (saved && applied && (!selected.sameSource(session) || selected.model != session.boundModelId)) SessionGrants.clear(session.id)
    return saved && applied
}
