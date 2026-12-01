package com.moonswell.app.ui.components

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ChartSeries(
    val name: String,
    val values: List<Float>,
    val colorHex: String? = null,
)

data class DonutSlice(
    val label: String,
    val value: Float,
    val colorHex: String? = null,
)

data class KpiMetric(
    val label: String,
    val value: String,
    val delta: String = "",
    val positive: Boolean? = null,
    val subtext: String = "",
)

data class TimelineStep(
    val time: String,
    val title: String,
    val detail: String = "",
    val done: Boolean = false,
)

data class ProgressItem(
    val label: String,
    val value: Float, // 0..100 or raw
    val max: Float = 100f,
    val displayValue: String = "",
    val colorHex: String? = null,
)

enum class PhysicsSimType(val id: String, val label: String) {
    UNIFORM_ACCEL("uniform_accel", "匀加速直线运动"),
    PROJECTILE("projectile", "抛体运动"),
    PENDULUM("pendulum", "单摆简谐运动"),
    WAVE("wave", "简谐横波"),
}

sealed interface GenerativeUiWidget {
    val title: String
    val subtitle: String

    data class LineChart(
        override val title: String,
        override val subtitle: String = "",
        val unit: String = "",
        val xLabels: List<String>,
        val series: List<ChartSeries>,
        val smooth: Boolean = true,
    ) : GenerativeUiWidget

    data class BarChart(
        override val title: String,
        override val subtitle: String = "",
        val unit: String = "",
        val xLabels: List<String>,
        val series: List<ChartSeries>,
    ) : GenerativeUiWidget

    data class DonutChart(
        override val title: String,
        override val subtitle: String = "",
        val unit: String = "",
        val centerLabel: String = "",
        val slices: List<DonutSlice>,
    ) : GenerativeUiWidget

    data class MetricGrid(
        override val title: String,
        override val subtitle: String = "",
        val metrics: List<KpiMetric>,
    ) : GenerativeUiWidget

    data class Timeline(
        override val title: String,
        override val subtitle: String = "",
        val steps: List<TimelineStep>,
    ) : GenerativeUiWidget

    data class ProgressList(
        override val title: String,
        override val subtitle: String = "",
        val items: List<ProgressItem>,
    ) : GenerativeUiWidget

    data class PhysicsSim(
        override val title: String,
        override val subtitle: String = "",
        val simType: PhysicsSimType,
        val params: Map<String, Float> = emptyMap(),
        val notes: String = "",
    ) : GenerativeUiWidget
}

/**
 * Tolerant pure-Kotlin parser for Moonswell `moonswell-ui` Generative UI JSON specs (unit-tested).
 */
object GenerativeUiParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** Concise prompt reference injected when `ui_generative_render` is enabled in Moonswell Core MCP. */
    val SYSTEM_PROMPT_GUIDE: String = """
        ## Native Generative UI (Dual Engine)
        When presenting quantitative trends, comparisons, dashboards, or interactive physics/math/algorithm animations, render rich native interactive widgets directly in your reply:
        1. **Track A — Native Material 3 Compose (` ```moonswell-ui ` JSON)** — instant, zero-latency, theme-native:
           - `line_chart`: `{"type":"line_chart","title":"最近7天平均气温变化","unit":"°C","labels":["11/20","11/21","11/22","11/23","11/24","11/25","11/26"],"series":[{"name":"最高温","values":[14,16,15,12,11,13,15]},{"name":"最低温","values":[5,6,4,2,1,3,4]}]}`
           - `bar_chart`: `{"type":"bar_chart","title":"...","unit":"...","labels":[...],"series":[{"name":"...","values":[...]}]}`
           - `donut_chart`: `{"type":"donut_chart","title":"...","unit":"%","centerLabel":"总计","slices":[{"label":"A","value":45},{"label":"B","value":55}]}`
           - `metric_grid`: `{"type":"metric_grid","title":"...","metrics":[{"label":"平均气温","value":"13.7°C","delta":"+1.2°C","positive":true,"subtext":"较上周"}]}`
           - `timeline`: `{"type":"timeline","title":"...","steps":[{"time":"Step 1","title":"...","detail":"...","done":true}]}`
           - `progress_list`: `{"type":"progress_list","title":"...","items":[{"label":"...","value":78,"max":100,"displayValue":"78%"}]}`
           - `physics_sim` (interactive 60fps sliders + vectors): `{"type":"physics_sim","sim":"uniform_accel","title":"匀加速运动小车演示","params":{"v0":1.5,"a":2.0},"notes":"v(t)=v0+at, x(t)=v0t+0.5at²"}` — `sim` supports `uniform_accel`, `projectile` (`v0`,`angle`,`g`), `pendulum` (`length`,`angle`), `wave` (`amplitude`,`frequency`).
        2. **Track B — Sandboxed Offline Interactive Canvas (` ```moonswell-canvas ` HTML+SVG/Canvas+JS)** — for ANY open-ended custom animation or interactive demo outside the built-in templates (e.g. sorting algorithms, optics, orbital mechanics, circuit flow): output a compact self-contained HTML snippet (no external CDN/network URLs!). You may use CSS vars `var(--moonswell-bg)`, `var(--moonswell-surface)`, `var(--moonswell-text)`, `var(--moonswell-primary)`, `var(--moonswell-secondary)`, `var(--moonswell-border)`.
    """.trimIndent()

    fun parse(rawInput: String): GenerativeUiWidget? {
        val cleaned = sanitizeLooseJson(rawInput)
        if (cleaned.isBlank()) return null
        val root = runCatching { json.parseToJsonElement(cleaned).jsonObject }.getOrNull() ?: return null

        val typeRaw = (root.str("type") ?: root.str("kind") ?: root.str("widget") ?: "").lowercase().trim()
        val title = root.str("title") ?: root.str("name") ?: "交互可视化"
        val subtitle = root.str("subtitle") ?: root.str("description") ?: ""

        return when (typeRaw) {
            "line_chart", "line", "area_chart", "area", "trend" -> parseLineChart(root, title, subtitle)
            "bar_chart", "bar", "column_chart", "column" -> parseBarChart(root, title, subtitle)
            "donut_chart", "pie_chart", "donut", "pie" -> parseDonutChart(root, title, subtitle)
            "metric_grid", "metrics", "kpi", "kpi_grid", "stats" -> parseMetricGrid(root, title, subtitle)
            "timeline", "steps" -> parseTimeline(root, title, subtitle)
            "progress_list", "progress", "progress_bars" -> parseProgressList(root, title, subtitle)
            "physics_sim", "physics", "simulation", "sim" -> parsePhysicsSim(root, title, subtitle)
            else -> {
                // Heuristic fallback if model omitted `type`
                when {
                    root["sim"] != null || root["sim_type"] != null -> parsePhysicsSim(root, title, subtitle)
                    root["slices"] != null -> parseDonutChart(root, title, subtitle)
                    root["metrics"] != null -> parseMetricGrid(root, title, subtitle)
                    root["steps"] != null -> parseTimeline(root, title, subtitle)
                    root["series"] != null -> parseLineChart(root, title, subtitle)
                    else -> null
                }
            }
        }
    }

    private fun parseLineChart(root: JsonObject, title: String, subtitle: String): GenerativeUiWidget.LineChart? {
        val labels = extractStringList(root, "labels", "xLabels", "x_labels", "categories")
        val series = extractSeries(root)
        if (series.isEmpty()) return null
        val maxLen = series.maxOf { it.values.size }
        val finalLabels = if (labels.isNotEmpty()) labels else (1..maxLen).map { "$it" }
        return GenerativeUiWidget.LineChart(
            title = title,
            subtitle = subtitle,
            unit = root.str("unit") ?: "",
            xLabels = finalLabels,
            series = series,
            smooth = root["smooth"]?.jsonPrimitive?.booleanOrNull ?: true,
        )
    }

    private fun parseBarChart(root: JsonObject, title: String, subtitle: String): GenerativeUiWidget.BarChart? {
        val labels = extractStringList(root, "labels", "xLabels", "x_labels", "categories")
        val series = extractSeries(root)
        if (series.isEmpty()) return null
        val maxLen = series.maxOf { it.values.size }
        val finalLabels = if (labels.isNotEmpty()) labels else (1..maxLen).map { "$it" }
        return GenerativeUiWidget.BarChart(
            title = title,
            subtitle = subtitle,
            unit = root.str("unit") ?: "",
            xLabels = finalLabels,
            series = series,
        )
    }

    private fun parseDonutChart(root: JsonObject, title: String, subtitle: String): GenerativeUiWidget.DonutChart? {
        val arr = (root["slices"] ?: root["data"] ?: root["items"]) as? JsonArray ?: return null
        val slices = arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val lbl = o.str("label") ?: o.str("name") ?: return@mapNotNull null
            val v = o.flt("value") ?: o.flt("amount") ?: return@mapNotNull null
            if (v <= 0f) null else DonutSlice(lbl, v, o.str("color"))
        }
        if (slices.isEmpty()) return null
        return GenerativeUiWidget.DonutChart(
            title = title,
            subtitle = subtitle,
            unit = root.str("unit") ?: "",
            centerLabel = root.str("centerLabel") ?: root.str("center_label") ?: "",
            slices = slices,
        )
    }

    private fun parseMetricGrid(root: JsonObject, title: String, subtitle: String): GenerativeUiWidget.MetricGrid? {
        val arr = (root["metrics"] ?: root["items"] ?: root["cards"]) as? JsonArray ?: return null
        val metrics = arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val lbl = o.str("label") ?: o.str("title") ?: return@mapNotNull null
            val v = o.str("value") ?: o["value"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            KpiMetric(
                label = lbl,
                value = v,
                delta = o.str("delta") ?: o.str("trend") ?: "",
                positive = o["positive"]?.jsonPrimitive?.booleanOrNull,
                subtext = o.str("subtext") ?: o.str("note") ?: "",
            )
        }
        if (metrics.isEmpty()) return null
        return GenerativeUiWidget.MetricGrid(title, subtitle, metrics)
    }

    private fun parseTimeline(root: JsonObject, title: String, subtitle: String): GenerativeUiWidget.Timeline? {
        val arr = (root["steps"] ?: root["items"] ?: root["events"]) as? JsonArray ?: return null
        val steps = arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val t = o.str("title") ?: o.str("label") ?: return@mapNotNull null
            TimelineStep(
                time = o.str("time") ?: o.str("stage") ?: o.str("step") ?: "",
                title = t,
                detail = o.str("detail") ?: o.str("description") ?: "",
                done = o["done"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }
        if (steps.isEmpty()) return null
        return GenerativeUiWidget.Timeline(title, subtitle, steps)
    }

    private fun parseProgressList(root: JsonObject, title: String, subtitle: String): GenerativeUiWidget.ProgressList? {
        val arr = (root["items"] ?: root["bars"]) as? JsonArray ?: return null
        val items = arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val lbl = o.str("label") ?: o.str("name") ?: return@mapNotNull null
            val v = o.flt("value") ?: return@mapNotNull null
            val max = (o.flt("max") ?: 100f).coerceAtLeast(1f)
            ProgressItem(
                label = lbl,
                value = v,
                max = max,
                displayValue = o.str("displayValue") ?: o.str("display_value") ?: "",
                colorHex = o.str("color"),
            )
        }
        if (items.isEmpty()) return null
        return GenerativeUiWidget.ProgressList(title, subtitle, items)
    }

    private fun parsePhysicsSim(root: JsonObject, title: String, subtitle: String): GenerativeUiWidget.PhysicsSim {
        val rawSim = (root.str("sim") ?: root.str("sim_type") ?: root.str("simType") ?: "uniform_accel").lowercase()
        val simType = when {
            rawSim.contains("proj") || rawSim.contains("抛") -> PhysicsSimType.PROJECTILE
            rawSim.contains("pend") || rawSim.contains("摆") -> PhysicsSimType.PENDULUM
            rawSim.contains("wave") || rawSim.contains("波") || rawSim.contains("spring") -> PhysicsSimType.WAVE
            else -> PhysicsSimType.UNIFORM_ACCEL
        }
        val params = mutableMapOf<String, Float>()
        (root["params"] as? JsonObject)?.forEach { (k, v) ->
            (v as? JsonPrimitive)?.floatOrNull?.let { params[k.lowercase()] = it }
                ?: (v as? JsonPrimitive)?.contentOrNull?.toFloatOrNull()?.let { params[k.lowercase()] = it }
        }
        // Also accept flat params on root
        listOf("v0", "a", "acceleration", "initial_velocity", "angle", "theta", "g", "length", "amplitude", "frequency").forEach { k ->
            if (k !in params) root.flt(k)?.let { params[k] = it }
        }
        return GenerativeUiWidget.PhysicsSim(
            title = title,
            subtitle = subtitle.ifBlank { simType.label },
            simType = simType,
            params = params,
            notes = root.str("notes") ?: root.str("formula") ?: "",
        )
    }

    private fun extractSeries(root: JsonObject): List<ChartSeries> {
        val rawSeries = root["series"] as? JsonArray
        if (rawSeries != null) {
            return rawSeries.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val name = o.str("name") ?: o.str("label") ?: "数据"
                val vals = extractFloatList(o["values"] ?: o["data"])
                if (vals.isEmpty()) null else ChartSeries(name, vals, o.str("color"))
            }
        }
        // Single-series shorthand: {"values":[1,2,3]}
        val directVals = extractFloatList(root["values"] ?: root["data"])
        return if (directVals.isNotEmpty()) {
            listOf(ChartSeries(root.str("seriesName") ?: "数值", directVals, root.str("color")))
        } else emptyList()
    }

    private fun extractStringList(root: JsonObject, vararg keys: String): List<String> {
        for (k in keys) {
            val arr = root[k] as? JsonArray ?: continue
            val list = arr.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            if (list.isNotEmpty()) return list
        }
        return emptyList()
    }

    private fun extractFloatList(el: kotlinx.serialization.json.JsonElement?): List<Float> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val p = item as? JsonPrimitive ?: return@mapNotNull null
            p.floatOrNull ?: p.doubleOrNull?.toFloat() ?: p.contentOrNull?.toFloatOrNull()
        }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.flt(key: String): Float? {
        val p = this[key] as? JsonPrimitive ?: return null
        return p.floatOrNull ?: p.doubleOrNull?.toFloat() ?: p.contentOrNull?.toFloatOrNull()
    }

    private fun sanitizeLooseJson(raw: String): String {
        var s = raw.trim()
        // Strip accidental trailing commas before } or ]
        s = s.replace(Regex(",\\s*([}\\]])"), "$1")
        // Extract outermost {...} if model wrapped extra prose around JSON
        val start = s.indexOf('{')
        val end = s.lastIndexOf('}')
        return if (start >= 0 && end > start) s.substring(start, end + 1) else s
    }
}
