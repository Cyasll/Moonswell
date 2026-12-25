package com.moonswell.app.data

/**
 * Grants and full access describe a particular audience, including the account behind an endpoint.
 * Replacing its credential invalidates the scope even when the displayed host and card ID survive.
 * Sync times, names, price changes and model catalogue refreshes have no effect.
 */
internal fun VaultSnapshot.restrictChangedRecipients(previous: VaultSnapshot): VaultSnapshot {
    val searchChanged = previous.webSearchProvider != webSearchProvider ||
        previous.webSearchApiKeyEncrypted != webSearchApiKeyEncrypted
    val mcpChanged = (mcpServers !== previous.mcpServers || mcpArchives !== previous.mcpArchives) &&
        externalOffers() != previous.externalOffers()
    val cardsChanged = previous.apiCards !== apiCards || previous.activeCardId != activeCardId
    if (!searchChanged && !mcpChanged && !cardsChanged) return this
    val oldById = previous.sessions.associateBy { it.id }
    return copy(sessions = sessions.map { s ->
        val old = oldById[s.id] ?: return@map s
        val needsReset = (s.remoteDeviceId == null && (mcpChanged ||
            cardsChanged && !resolveSessionCard(s).sameRecipient(previous.resolveSessionCard(old)))) ||
            (searchChanged && allowsCore(s, "web_search"))
        if (!needsReset) s else s.copy(
            permissionRevision = maxOf(old.permissionRevision + 1, s.permissionRevision),
            permissionTemplate = s.permissionTemplate.safeDefault(),
            sessionApprovedTools = emptySet(),
        )
    })
}

private fun ApiKeyCard?.sameRecipient(other: ApiKeyCard?): Boolean = this === other ||
    this != null && other != null && id == other.id && provider == other.provider &&
        baseUrl == other.baseUrl && encryptedApiKey == other.encryptedApiKey

private fun VaultSnapshot.externalOffers() = mcpServers
    .filter { !it.isBuiltIn && it.enabled }.associate { server ->
        val specs = server.archiveId?.let { id -> mcpArchives.firstOrNull { it.id == id }?.declarativeTools }
        server.id to (server.copy(name = "", lastSyncMs = null, lastError = null) to specs)
    }
