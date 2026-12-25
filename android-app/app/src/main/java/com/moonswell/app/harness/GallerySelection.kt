package com.moonswell.app.harness

import com.moonswell.app.system.DeviceGalleryManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** One dispatcher per turn and session. Receipts are issued by MediaStore search only. */
internal class GallerySelection {
    private val candidates = linkedSetOf<String>()

    fun record(refs: Set<String>) {
        for (ref in refs) {
            candidates.remove(ref)
            candidates.add(ref)
            if (candidates.size > 512) candidates.remove(candidates.first())
        }
    }

    fun forReview(arguments: String): List<Pair<String, Long>> {
        if (candidates.isEmpty() || arguments.length > 4096) return emptyList()
        val args = runCatching { Json.parseToJsonElement(arguments) as? JsonObject }.getOrNull() ?: return emptyList()
        val refs = args["media_refs"] as? JsonArray ?: return emptyList()
        if (refs.size !in 1..6) return emptyList()
        return refs.map { element ->
            if (element !is JsonPrimitive || !element.isString) return emptyList()
            val ref = DeviceGalleryManager.parseMediaRef(element.content) ?: return emptyList()
            if ("${ref.first}:${ref.second}" !in candidates) return emptyList()
            ref
        }.distinct()
    }

    /** Only IDs already present in the final response survive the turn. No names or thumbnails. */
    fun referencedIn(reply: CharSequence): Set<String> {
        if (candidates.isEmpty()) return emptySet()
        return links.findAll(reply).mapNotNull { match ->
            val id = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            "${match.groupValues[1]}:$id".takeIf { it in candidates }
        }.toSet()
    }

    companion object {
        private val fields = setOf("start_date", "end_date", "location", "album", "media_type")

        /** A misspelled or malformed filter is not consent to run a broader search. */
        fun validSearch(arguments: String): Boolean {
            if (arguments.length > 4096) return false
            val obj = runCatching { Json.parseToJsonElement(arguments) as? JsonObject }.getOrNull() ?: return false
            for ((key, value) in obj) {
                if (value !is JsonPrimitive) return false
                if (key == "limit") {
                    if (value.isString || (value.intOrNull ?: 0) <= 0) return false
                } else if (key !in fields || !value.isString || value.content.isBlank()) {
                    return false
                }
            }
            fun property(key: String) = (obj[key] as? JsonPrimitive)?.content
            if (property("media_type")?.trim()?.lowercase() !in setOf(null, "all", "image", "photo", "video")) return false
            return runCatching {
                DeviceGalleryManager.parseDateRangeMillis(property("start_date"), property("end_date"))
            }.isSuccess
        }

        private val links = Regex("""\]\((?:moonswell|moonflow)-media://(image|video)/([0-9]{1,19})\)""")
    }
}
