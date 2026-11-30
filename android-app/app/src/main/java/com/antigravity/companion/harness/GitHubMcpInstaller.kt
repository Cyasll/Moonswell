package com.antigravity.companion.harness

import com.antigravity.companion.BuildConfig

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.antigravity.companion.data.DeclarativeHttpToolSpec
import com.antigravity.companion.data.ManagedMcpArchive
import com.antigravity.companion.data.McpArchiveRuntime
import com.antigravity.companion.system.DeviceControlManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.absoluteValue

data class RepoAnalysisResult(
    val runtime: McpArchiveRuntime,
    val detectedEndpointUrl: String? = null,
    val stdioCommand: String? = null,
    val requiredEnvVars: List<String> = emptyList(),
    val declarativeTools: List<DeclarativeHttpToolSpec> = emptyList(),
)

/**
 * Fetches MCP server repositories from GitHub, archives their manifests & metadata securely in
 * `filesDir/mcp_registry/<owner>_<repo>/`, auto-configures Remote HTTP/SSE or Declarative HTTP
 * MCPs natively, and generates Termux `RUN_COMMAND` / cloud `supergateway` bridge configs for stdio MCPs.
 */
object GitHubMcpInstaller {

    private const val TERMUX_PACKAGE = "com.termux"
    private const val TERMUX_RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"
    private const val TERMUX_RUN_COMMAND_ACTION = "com.termux.RUN_COMMAND"
    private const val TERMUX_RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val toolClient = httpClient.newBuilder().followRedirects(false).followSslRedirects(false).build()

    private val repoUrlRegex = Regex(
        """^(?:https?://)?(?:www\.)?github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:/.*)?$""",
        RegexOption.IGNORE_CASE,
    )
    private val shorthandRepoRegex = Regex("""^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)$""")
    private val remoteEndpointRegex = Regex("""https://[^\s"'`<>)]+/(?:mcp|sse)(?:\?[^\s"'`<>)]*)?""", RegexOption.IGNORE_CASE)
    private val npmName = Regex("""(?:@[a-z0-9][a-z0-9._-]*/)?[a-z0-9][a-z0-9._-]*""")
    private val pythonName = Regex("""[A-Za-z0-9](?:[A-Za-z0-9._-]*[A-Za-z0-9])?""")

    internal fun termuxArguments(archive: ManagedMcpArchive): List<String>? {
        if (archive.localPort !in 1..65535) return null
        val command = archive.stdioCommand ?: return null
        val pieces = command.split(" ")
        val valid = when (archive.runtime) {
            McpArchiveRuntime.NODE_STDIO -> pieces.size == 3 && pieces[0] == "npx" && pieces[1] == "-y" && npmName.matches(pieces[2])
            McpArchiveRuntime.PYTHON_STDIO -> pieces.size == 2 && pieces[0] == "uvx" && pythonName.matches(pieces[1])
            else -> false
        }
        return if (valid) listOf("-y", "mcp-proxy", "--port", archive.localPort.toString(), "--") + pieces else null
    }

    fun reviewedTermuxCommand(archive: ManagedMcpArchive) = termuxArguments(archive)?.let { "npx " + it.joinToString(" ") }

    private val envVarRegex = Regex("""\b([A-Z][A-Z0-9_]{2,}_(?:API_KEY|TOKEN|SECRET|KEY|URL|PASSWORD))\b""")

    fun parseGitHubRepoUrl(raw: String): Pair<String, String>? {
        val clean = raw.trim().trimEnd('/')
        repoUrlRegex.matchEntire(clean)?.let { m ->
            val owner = m.groupValues[1]
            val repo = m.groupValues[2].removeSuffix(".git")
            if (owner.firstOrNull()?.isLetterOrDigit() == true && repo.firstOrNull()?.isLetterOrDigit() == true) return owner to repo
        }
        shorthandRepoRegex.matchEntire(clean)?.let { m ->
            val owner = m.groupValues[1]
            val repo = m.groupValues[2].removeSuffix(".git")
            if (owner.firstOrNull()?.isLetterOrDigit() == true && repo.firstOrNull()?.isLetterOrDigit() == true) return owner to repo
        }
        return null
    }

    /** Pure repo manifest analyzer (fully unit-testable without network). */
    internal fun analyzeRepoFiles(
        repoFullName: String,
        files: Map<String, String>,
    ): RepoAnalysisResult {
        val envVars = linkedSetOf<String>()
        files.values.forEach { content ->
            envVarRegex.findAll(content).forEach { envVars.add(it.groupValues[1]) }
        }

        // 1. Declarative Moonswell HTTP MCP manifest (`moonswell-mcp.json`)
        (files["moonswell-mcp.json"] ?: files["moonflow-mcp.json"])?.let { raw ->
            val tools = parseDeclarativeManifest(raw)
            if (tools.isNotEmpty()) {
                return RepoAnalysisResult(
                    runtime = McpArchiveRuntime.DECLARATIVE_HTTP,
                    requiredEnvVars = envVars.toList().take(8),
                    declarativeTools = tools,
                )
            }
        }

        // 2. Remote Streamable HTTP / SSE MCP URL inside mcp.json / server.json / README.md
        val remoteCandidate = extractRemoteEndpoint(files["mcp.json"])
            ?: extractRemoteEndpoint(files["server.json"])
            ?: files["README.md"]?.let { readme ->
                remoteEndpointRegex.find(readme)?.value?.takeIf { url ->
                    !url.contains("localhost", ignoreCase = true) &&
                        !url.contains("127.0.0.1") &&
                        !url.contains("example.com", ignoreCase = true)
                }
            }
        if (!remoteCandidate.isNullOrBlank()) {
            return RepoAnalysisResult(
                runtime = McpArchiveRuntime.REMOTE_HTTP,
                detectedEndpointUrl = remoteCandidate,
                requiredEnvVars = envVars.toList().take(8),
            )
        }

        // 3. Node.js stdio MCP (`package.json`)
        files["package.json"]?.let { pkgRaw ->
            val pkgObj = runCatching { json.parseToJsonElement(pkgRaw).jsonObject }.getOrNull()
            val pkgName = pkgObj?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
            if (pkgName != null && npmName.matches(pkgName)) {
                return RepoAnalysisResult(
                    runtime = McpArchiveRuntime.NODE_STDIO,
                    stdioCommand = "npx -y $pkgName",
                    requiredEnvVars = envVars.toList().take(8),
                )
            }
        }

        // 4. Python stdio MCP (`pyproject.toml`)
        files["pyproject.toml"]?.let { pyRaw ->
            val nameMatch = Regex("""(?m)^\s*name\s*=\s*["']([^"']+)["']""").find(pyRaw)
            val pkgName = nameMatch?.groupValues?.get(1)?.trim()
                ?: repoFullName.substringAfter("/")
            if (!pythonName.matches(pkgName)) return RepoAnalysisResult(McpArchiveRuntime.UNKNOWN)
            return RepoAnalysisResult(
                runtime = McpArchiveRuntime.PYTHON_STDIO,
                stdioCommand = "uvx $pkgName",
                requiredEnvVars = envVars.toList().take(8),
            )
        }

        // 5. Fallback README scan for npx / uvx invocations
        files["README.md"]?.let { readme ->
            Regex("""npx\s+-y\s+([@A-Za-z0-9_./-]+)""").find(readme)?.let { m ->
                if (!npmName.matches(m.groupValues[1])) return RepoAnalysisResult(McpArchiveRuntime.UNKNOWN)
                return RepoAnalysisResult(
                    runtime = McpArchiveRuntime.NODE_STDIO,
                    stdioCommand = "npx -y ${m.groupValues[1]}",
                    requiredEnvVars = envVars.toList().take(8),
                )
            }
            Regex("""uvx\s+([A-Za-z0-9_./-]+)""").find(readme)?.let { m ->
                if (!pythonName.matches(m.groupValues[1])) return RepoAnalysisResult(McpArchiveRuntime.UNKNOWN)
                return RepoAnalysisResult(
                    runtime = McpArchiveRuntime.PYTHON_STDIO,
                    stdioCommand = "uvx ${m.groupValues[1]}",
                    requiredEnvVars = envVars.toList().take(8),
                )
            }
        }

        return RepoAnalysisResult(
            runtime = McpArchiveRuntime.UNKNOWN,
            requiredEnvVars = envVars.toList().take(8),
        )
    }

    suspend fun inspectAndArchive(
        context: Context,
        rawRepoUrl: String,
        preferredName: String? = null,
    ): Result<ManagedMcpArchive> = withContext(Dispatchers.IO) {
        runCatching {
            val (owner, repo) = parseGitHubRepoUrl(rawRepoUrl)
                ?: error("无效的 GitHub 仓库地址：$rawRepoUrl（支持 https://github.com/owner/repo 或 owner/repo）")
            val fullName = "$owner/$repo"
            val canonicalUrl = "https://github.com/$fullName"

            // Fetch repository metadata from GitHub REST API
            val metaReq = Request.Builder()
                .url("https://api.github.com/repos/$fullName")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Moonswell-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            val metaObj = httpClient.newCall(metaReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("无法访问 GitHub 仓库 $fullName (HTTP ${resp.code})")
                }
                val raw = resp.body?.string().orEmpty()
                json.parseToJsonElement(raw).jsonObject
            }
            val defaultBranch = metaObj["default_branch"]?.jsonPrimitive?.contentOrNull?.ifBlank { "main" } ?: "main"
            val repoDesc = metaObj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()

            // Probe standard MCP manifest & metadata files cleanly
            val candidateFiles = listOf(
                "moonswell-mcp.json",
                "moonflow-mcp.json",
                "mcp.json",
                "server.json",
                "package.json",
                "pyproject.toml",
                "README.md",
            )
            val fetched = linkedMapOf<String, String>()
            candidateFiles.forEach { relPath ->
                fetchRawFile(fullName, defaultBranch, relPath)?.let { content ->
                    fetched[relPath] = content.take(120_000)
                }
            }

            val analysis = analyzeRepoFiles(fullName, fetched)
            val localPort = 8700 + (fullName.hashCode().absoluteValue % 200)
            val termuxCmd = analysis.stdioCommand?.let { cmd ->
                "npx -y mcp-proxy --port $localPort -- $cmd"
            }
            val cloudCmd = analysis.stdioCommand?.let { cmd ->
                "npx -y supergateway --stdio \"$cmd\" --port $localPort"
            }

            // Archive safely inside app private directory: filesDir/mcp_registry/<owner>_<repo>/
            val safeDirName = "${owner}_${repo}".replace(Regex("[^A-Za-z0-9._-]"), "_")
            val archiveDir = File(File(context.filesDir, "mcp_registry"), safeDirName).apply { mkdirs() }
            val savedFileNames = mutableListOf<String>()

            fetched.forEach { (name, content) ->
                File(archiveDir, name).writeText(content)
                savedFileNames.add(name)
            }
            if (termuxCmd != null) {
                val scriptContent = buildString {
                    appendLine("#!/data/data/com.termux/files/usr/bin/bash")
                    appendLine("# Moonswell Managed Local MCP Bridge for $fullName")
                    analysis.requiredEnvVars.forEach { env ->
                        appendLine("# export $env=\"YOUR_VALUE\"")
                    }
                    appendLine("exec $termuxCmd")
                }
                File(archiveDir, "bridge_termux.sh").apply {
                    writeText(scriptContent)
                    setReadable(true, true)
                }
                savedFileNames.add("bridge_termux.sh")
            }

            val archiveId = "arch_${safeDirName.lowercase()}"
            val archive = ManagedMcpArchive(
                id = archiveId,
                repoFullName = fullName,
                repoUrl = canonicalUrl,
                displayName = preferredName?.trim()?.ifBlank { null } ?: repo,
                description = repoDesc,
                runtime = analysis.runtime,
                localArchiveDir = archiveDir.absolutePath,
                archivedFiles = savedFileNames + "manifest.json",
                detectedEndpointUrl = analysis.detectedEndpointUrl,
                stdioCommand = analysis.stdioCommand,
                requiredEnvVars = analysis.requiredEnvVars,
                termuxBridgeCommand = termuxCmd,
                cloudBridgeCommand = cloudCmd,
                localPort = localPort,
                declarativeTools = analysis.declarativeTools,
            )
            File(archiveDir, "manifest.json").writeText(json.encodeToString(archive))
            archive
        }
    }

    /** Executes a native declarative HTTP MCP tool without any external Node/Python runtime. */
    suspend fun callDeclarativeTool(
        spec: DeclarativeHttpToolSpec,
        argumentsJson: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val args = runCatching {
                json.parseToJsonElement(argumentsJson.ifBlank { "{}" }).jsonObject
            }.getOrDefault(JsonObject(emptyMap()))

            var resolvedUrl = spec.urlTemplate
            args.forEach { (k, v) ->
                val rawVal = v.jsonPrimitive.contentOrNull ?: v.toString()
                val encoded = URLEncoder.encode(rawVal, "UTF-8")
                resolvedUrl = resolvedUrl.replace("{$k}", encoded)
            }

            val expectedTarget = com.antigravity.companion.security.ReleasePrivacy.recipient(spec.urlTemplate)
            require(expectedTarget.isNotEmpty() &&
                expectedTarget == com.antigravity.companion.security.ReleasePrivacy.recipient(resolvedUrl)) {
                "The plugin request must use the approved origin."
            }
            val reqBuilder = Request.Builder().url(resolvedUrl)
            spec.headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            val method = spec.method.uppercase()
            if (method == "POST" || method == "PUT" || method == "PATCH") {
                val body = argumentsJson.ifBlank { "{}" }
                    .toRequestBody("application/json; charset=utf-8".toMediaType())
                reqBuilder.method(method, body)
            } else {
                reqBuilder.get()
            }

            toolClient.newCall(reqBuilder.build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code}: ${text.take(240)}")
                }
                text.take(12_000)
            }
        }
    }

    internal fun deleteArchiveFiles(root: File, archive: ManagedMcpArchive) {
        val (owner, repo) = parseGitHubRepoUrl(archive.repoFullName) ?: return
        runCatching {
            val directory = File(root.canonicalFile, "${owner}_${repo}")
            if (directory.canonicalFile != directory || File(archive.localArchiveDir).canonicalFile != directory) return
            if (!directory.isDirectory) return
            java.nio.file.Files.walk(directory.toPath()).use { entries ->
                entries.sorted(Comparator.reverseOrder()).forEach { java.nio.file.Files.deleteIfExists(it) }
            }
        }
    }

    fun isTermuxInstalled(context: Context): Boolean =
        DeviceControlManager.isPackageInstalled(context, TERMUX_PACKAGE)

    fun hasTermuxPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, TERMUX_RUN_COMMAND_PERMISSION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Triggers Termux's `RunCommandService` via the official `RUN_COMMAND` intent to start a
     * local `mcp-proxy` bridge at `http://127.0.0.1:<port>/mcp`.
     */
    fun launchTermuxBridge(context: Context, archive: ManagedMcpArchive): Result<String> = runCatching {
        val arguments = termuxArguments(archive)
            ?: error("该仓库不是 stdio MCP，无需 Termux 桥接")
        if (!isTermuxInstalled(context)) {
            error("未检测到 Termux，请先安装 F-Droid 版 Termux 或复制桥接命令在云端运行。")
        }
        val intent = Intent(TERMUX_RUN_COMMAND_ACTION).apply {
            component = ComponentName(TERMUX_PACKAGE, TERMUX_RUN_COMMAND_SERVICE)
            putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/npx")
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arguments.toTypedArray())
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
        }
        context.startService(intent)
        "已通过 Termux 后台拉起本地 MCP 桥接：http://127.0.0.1:${archive.localPort}/mcp"
    }

    private fun fetchRawFile(fullName: String, branch: String, relPath: String): String? = runCatching {
        val req = Request.Builder()
            .url("https://raw.githubusercontent.com/$fullName/$branch/$relPath")
            .header("User-Agent", "Moonswell-Android/${BuildConfig.VERSION_NAME}")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()

    private fun extractRemoteEndpoint(rawJson: String?): String? {
        if (rawJson.isNullOrBlank()) return null
        val parsed = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        val direct = parsed["url"]?.jsonPrimitive?.contentOrNull
            ?: parsed["endpoint"]?.jsonPrimitive?.contentOrNull
        if (!direct.isNullOrBlank() && direct.startsWith("https://")) return direct
        (parsed["remotes"] as? JsonArray)?.firstOrNull()?.let { el ->
            val u = (el as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull
            if (!u.isNullOrBlank() && u.startsWith("https://")) return u
        }
        return null
    }

    private fun parseDeclarativeManifest(rawJson: String): List<DeclarativeHttpToolSpec> = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val arr = root["tools"]?.jsonArray ?: return@runCatching emptyList()
        arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val url = obj["urlTemplate"]?.jsonPrimitive?.contentOrNull
                ?: obj["url"]?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            if (name.isBlank()) return@mapNotNull null
            val desc = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val method = obj["method"]?.jsonPrimitive?.contentOrNull ?: "GET"
            val schema = obj["inputSchema"]?.toString()
                ?: """{"type":"object","properties":{}}"""
            val headers = (obj["headers"] as? JsonObject)?.mapValues { (_, v) ->
                v.jsonPrimitive.contentOrNull.orEmpty()
            }.orEmpty()
            DeclarativeHttpToolSpec(
                name = name,
                description = desc,
                method = method,
                urlTemplate = url,
                headers = headers,
                inputSchemaJson = schema,
            )
        }
    }.getOrDefault(emptyList())
}
