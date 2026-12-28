package com.aiverse.feature.plugins.domain

import com.aiverse.core.theme.PluginStyleColorTokens
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.domain.newmodel.PluginSheetHeight
import java.net.URI
import java.net.URISyntaxException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

// 从 PluginManifestParser 抽出的清单读取器（原私有内嵌类 Reader）

internal class PluginManifestReader(internal val hostApi: SemVer) {
    internal val errors = mutableListOf<PluginError>()

    internal fun err(code: PluginErrorCode, detail: String = "") {
        errors += PluginError(code, detail)
    }

    fun read(obj: JsonObject): ManifestParseResult {
        obj.keys.filter { it !in TOP_LEVEL_KEYS }.forEach { err(PluginErrorCode.UNSUPPORTED_FIELD, it) }

        val manifestVersion = readManifestVersion(obj)
        val id = readPluginId(obj)
        val name = readLocalized(obj, "name", MAX_NAME)
        val version = readVersion(obj)
        val publisher = readPublisher(obj, id)
        val repository = readRepository(obj)
        val description = readLocalized(obj, "description", MAX_DESCRIPTION, allowNewlines = true)
        val license = readText(obj, "license", MAX_LICENSE)
        val engines = readEngines(obj)
        val runtime = readRuntime(obj)
        val rawContributes = obj["contributes"] as? JsonObject
        val rawThemes = rawContributes?.get("themes") as? JsonArray
        if (rawThemes != null && (rawThemes.isEmpty() || rawThemes.size > 8)) {
            err(PluginErrorCode.FIELD_INVALID, "contributes.themes")
        }
        if (rawThemes != null && rawThemes.isNotEmpty()) {
            if (obj.containsKey("runtime")) err(PluginErrorCode.FIELD_INVALID, "runtime")
            if (obj.containsKey("configPage")) err(PluginErrorCode.FIELD_INVALID, "configPage")
            if (rawContributes.containsKey("configPage")) {
                err(PluginErrorCode.UNSUPPORTED_CONTRIBUTION, "contributes.configPage")
            }
            listOf(
                "skills", "agents", "languages", "completions", "languageServers", "workspaceTools",
                "uiEntries", "dashboards", "tools", "hooks", "mcp", "executionBackends", "workflows", "sessions",
                "sessionSources", "shizuku", "overlay", "backup", "modelAccess", "providers",
                "modes", "styleTokens"
            ).forEach { key ->
                if (rawContributes.containsKey(key)) {
                    err(PluginErrorCode.UNSUPPORTED_CONTRIBUTION, "contributes.$key")
                }
            }
        }
        val parsedContributes = readContributes(obj)
        val icon = readIcon(obj)

        val needsRuntime = parsedContributes != null && (
            parsedContributes.tools.isNotEmpty() || parsedContributes.hooks.isNotEmpty() ||
                parsedContributes.sessionSources.isNotEmpty() || parsedContributes.sessions.isNotEmpty() ||
                parsedContributes.executionBackends.isNotEmpty() || parsedContributes.workflows.isNotEmpty() ||
                parsedContributes.uiEntries.any { it.handler != null } ||
                parsedContributes.dashboards.isNotEmpty()
            )
        if (needsRuntime && runtime == null) missing("runtime")
        if (errors.isNotEmpty()) return ManifestParseResult.Failure(errors.toList())
        // readContributes 只在「contributes 缺失」或「类型不对」时返回 null，两种情况都会先记录错误，
        // 因此走到这里时 null 只可能是上面已返回的分支；显式兜底一次，让后续读取拿到非空类型。
        val contributes = parsedContributes
            ?: return ManifestParseResult.Failure(errors.toList())

        return ManifestParseResult.Success(
            PluginManifest(
                manifestVersion = requireNotNull(manifestVersion),
                id = requireNotNull(id),
                name = requireNotNull(name),
                version = requireNotNull(version),
                publisher = requireNotNull(publisher),
                repository = requireNotNull(repository),
                description = requireNotNull(description),
                license = requireNotNull(license),
                pluginApi = requireNotNull(engines),
                skills = contributes.skills,
                agents = contributes.agents,
                workspaceTools = contributes.workspaceTools,
                uiEntries = contributes.uiEntries,
                dashboards = contributes.dashboards,
                modes = contributes.modes,
                runtime = runtime,
                tools = contributes.tools,
                hooks = contributes.hooks,
                mcp = contributes.mcp,
                sessionSources = contributes.sessionSources,
                executionBackends = contributes.executionBackends,
                workflows = contributes.workflows,
                sessions = contributes.sessions,
                themes = contributes.themes,
                shizuku = contributes.shizuku,
                ssh = contributes.ssh,
                overlay = contributes.overlay,
                backup = contributes.backup,
                modelAccess = contributes.modelAccess,
                providers = contributes.providers,
                languages = contributes.languages,
                completions = contributes.completions,
                languageServers = contributes.languageServers,
                configPage = contributes.configPage ?: readConfigPage(obj["configPage"], "configPage"),
                styleTokens = contributes.styleTokens
                    ?: readStyleTokens(obj["styleTokens"], "styleTokens"),
                icon = icon
            )
        )
    }



    internal fun JsonElement.stringOrNull(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content
















    internal class Contributes(
        val skills: List<PluginContributionRef>,
        val agents: List<PluginContributionRef>,
        val workspaceTools: List<PluginWorkspaceToolRef>,
        val uiEntries: List<PluginUiEntryRef>,
        val dashboards: List<PluginDashboardRef>,
        val modes: List<PluginModeRef>,
        val tools: List<PluginToolRef>,
        val hooks: List<PluginHookRef>,
        val mcp: List<PluginMcpRef>,
        val sessionSources: List<PluginSessionSourceRef>,
        val executionBackends: List<PluginExecutionBackendRef>,
        val workflows: List<PluginWorkflowRef>,
        val sessions: List<PluginExternalSessionRef>,
        val themes: List<PluginContributionRef>,
        val shizuku: PluginShizukuRef?,
        val ssh: PluginSshRef?,
        val overlay: PluginOverlayRef?,
        val backup: PluginBackupRef?,
        val modelAccess: PluginModelAccessRef?,
        val providers: List<PluginProviderRef>,
        val configPage: String?,
        val styleTokens: PluginStyleTokensRef?,
        val languages: List<PluginLanguageRef>,
        val completions: List<PluginCompletionRef>,
        val languageServers: List<PluginLanguageServerRef>
    )

    internal fun readContributes(obj: JsonObject): Contributes? {
        // contributes 可整体缺省（例如只有顶层 styleTokens 的纯外观插件，见 #273/#271 测试）：
        // 缺省时按空贡献处理，不记错误；只有类型不对才算清单非法。
        val raw = obj["contributes"] ?: return Contributes(
            skills = emptyList(),
            agents = emptyList(),
            workspaceTools = emptyList(),
            uiEntries = emptyList(),
            dashboards = emptyList(),
            modes = emptyList(),
            tools = emptyList(),
            hooks = emptyList(),
            mcp = emptyList(),
            sessionSources = emptyList(),
            executionBackends = emptyList(),
            workflows = emptyList(),
            sessions = emptyList(),
            themes = emptyList(),
            shizuku = null,
            ssh = null,
            overlay = null,
            backup = null,
            modelAccess = null,
            providers = emptyList(),
            configPage = null,
            styleTokens = null,
            languages = emptyList(),
            completions = emptyList(),
            languageServers = emptyList()
        )
        val contributes = raw as? JsonObject ?: return null.also { invalid("contributes") }
        var ok = true
        contributes.keys.filter {
            it != "skills" && it != "agents" && it != "workspaceTools" && it != "uiEntries" && it != "dashboards" &&
                it != "tools" && it != "hooks" && it != "mcp" &&
                it != "sessionSources" && it != "sessions" && it != "themes" && it != "executionBackends" && it != "workflows" && it != "shizuku" && it != "ssh" && it != "overlay" && it != "backup" &&
                it != "modelAccess" && it != "providers" && it != "configPage" && it != "styleTokens" && it != "languages" &&
                it != "completions" && it != "languageServers" && it != "modes"
        }.forEach {
            err(PluginErrorCode.UNSUPPORTED_CONTRIBUTION, it)
            ok = false
        }
        val skills = readContributionList(contributes["skills"], "contributes.skills") ?: run { ok = false; emptyList() }
        val agents = readContributionList(contributes["agents"], "contributes.agents") ?: run { ok = false; emptyList() }
        val workspaceTools = readWorkspaceTools(contributes["workspaceTools"], "contributes.workspaceTools") ?: run { ok = false; emptyList() }
        val uiEntries = readUiEntries(contributes["uiEntries"], "contributes.uiEntries")
            ?: run { ok = false; emptyList() }
        val dashboards = readDashboards(contributes["dashboards"], "contributes.dashboards")
            ?: run { ok = false; emptyList() }
        val modes = readModes(contributes["modes"], "contributes.modes")
            ?: run { ok = false; emptyList() }
        val tools = readTools(contributes["tools"], "contributes.tools") ?: run { ok = false; emptyList() }
        val hooks = readHooks(contributes["hooks"], "contributes.hooks") ?: run { ok = false; emptyList() }
        val mcpRefs = readContributionList(contributes["mcp"], "contributes.mcp", extension = ".json")
            ?: run { ok = false; emptyList() }
        val mcp = mcpRefs.map { PluginMcpRef(it.id, it.file) }
        val sessionSources = readSessionSources(contributes["sessionSources"], "contributes.sessionSources")
            ?: run { ok = false; emptyList() }
        val executionBackends = readExecutionBackends(contributes["executionBackends"], "contributes.executionBackends")
            ?: run { ok = false; emptyList() }
        val workflows = readWorkflows(contributes["workflows"], "contributes.workflows")
            ?: run { ok = false; emptyList() }
        val sessions = readExternalSessions(contributes["sessions"], "contributes.sessions")
            ?: run { ok = false; emptyList() }
        val themes = readContributionList(contributes["themes"], "contributes.themes", extension = ".json")
            ?: run { ok = false; emptyList() }
        val shizuku = readShizuku(contributes["shizuku"], "contributes.shizuku")
            ?: run {
                if (contributes["shizuku"] != null) ok = false
                null
            }
        val ssh = readSsh(contributes["ssh"], "contributes.ssh")
            ?: run {
                if (contributes["ssh"] != null) ok = false
                null
            }
        val overlay = readOverlay(contributes["overlay"], "contributes.overlay")
            ?: run {
                if (contributes["overlay"] != null) ok = false
                null
            }
        val backup = readBackup(contributes["backup"], "contributes.backup")
            ?: run {
                if (contributes["backup"] != null) ok = false
                null
            }
        val modelAccess = readModelAccess(contributes["modelAccess"], "contributes.modelAccess")
            ?: run {
                if (contributes["modelAccess"] != null) ok = false
                null
            }
        val providers = readProviders(contributes["providers"], "contributes.providers")
            ?: run { ok = false; emptyList() }
        if (hooks.any { it.event in PluginHookEvents.BACKUP } && backup == null) {
            missing("contributes.backup")
            ok = false
        }
        if (uiEntries.any { it.slot == PluginUiSlots.BACKUP_DATA }) {
            if (backup == null) {
                missing("contributes.backup")
                ok = false
            }
            if (hooks.none { it.event == PluginHookEvents.BACKUP_EXPORT_BEFORE }) {
                missing("contributes.hooks")
                ok = false
            }
        }
        val languages = readLanguages(contributes["languages"], "contributes.languages")
            ?: run { ok = false; emptyList() }
        val completions = readCompletions(contributes["completions"], "contributes.completions")
            ?: run { ok = false; emptyList() }
        val languageServers =
            readLanguageServers(contributes["languageServers"], "contributes.languageServers")
                ?: run { ok = false; emptyList() }
        val configPage = readConfigPage(contributes["configPage"], "contributes.configPage")
        val styleTokens = readStyleTokens(contributes["styleTokens"], "contributes.styleTokens")
            ?: run {
                if (contributes["styleTokens"] != null) ok = false
                null
            }
        if (ok && skills.isEmpty() && agents.isEmpty() && workspaceTools.isEmpty() && uiEntries.isEmpty() && dashboards.isEmpty() &&
            modes.isEmpty() && tools.isEmpty() && hooks.isEmpty() && mcp.isEmpty() && sessionSources.isEmpty() && sessions.isEmpty() && themes.isEmpty() && executionBackends.isEmpty() && workflows.isEmpty() &&
            shizuku == null && ssh == null && overlay == null && backup == null && modelAccess == null &&
            providers.isEmpty() &&
            configPage == null && styleTokens == null && languages.isEmpty() && completions.isEmpty() &&
            languageServers.isEmpty()
        ) {
            invalid("contributes")
            ok = false
        }
        return if (ok) Contributes(
            skills, agents, workspaceTools, uiEntries, dashboards, modes, tools, hooks, mcp, sessionSources,
            executionBackends, workflows, sessions, themes,
            shizuku, ssh, overlay, backup, modelAccess, providers, configPage, styleTokens, languages,
            completions, languageServers
        ) else null
    }





































}
