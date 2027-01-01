package com.aiverse.feature.plugins.domain.tool

import android.content.Context
import com.aiverse.R
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.agent.domain.tool.AgentTool
import com.aiverse.feature.agent.domain.tool.ParameterType
import com.aiverse.feature.agent.domain.tool.PendingToolPermission
import com.aiverse.feature.agent.domain.tool.ToolCapability
import com.aiverse.feature.agent.domain.tool.ToolParameter
import com.aiverse.feature.agent.domain.tool.ToolPermissionPolicy
import com.aiverse.feature.agent.domain.tool.ToolResult
import com.aiverse.feature.plugins.data.index.PluginIndexClient
import com.aiverse.feature.plugins.data.index.PluginIndexPlugin
import com.aiverse.feature.plugins.data.index.PluginIndexSnapshot
import com.aiverse.feature.plugins.data.index.PluginIndexSource
import com.aiverse.feature.plugins.data.index.PluginIndexSourceRepository
import com.aiverse.feature.plugins.data.index.PluginOfficialRepositories
import com.aiverse.feature.plugins.domain.PluginInstallOrigin
import com.aiverse.feature.plugins.domain.PluginInstallResult
import com.aiverse.feature.plugins.domain.PluginManager
import com.aiverse.feature.plugins.domain.PluginPreviewResult
import com.aiverse.feature.plugins.runtime.PluginHookDispatcher
import com.aiverse.feature.plugins.runtime.PluginProviderRegistrar
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * 让 AI 管理插件：列出已安装插件、搜索商店、安装、启用与禁用。
 *
 * 安装链路与插件商店一致：解析 Release → 下载 → 预览校验（id / publisher / repository / 版本
 * 必须与索引登记一致）→ 提交安装；新装默认停用，本工具默认安装后立即启用（可传 `enable=false` 仅安装）。
 * 搜索覆盖已启用插件源的全部条目，不按贡献类型过滤——只声明 `configPage` 的纯配置类插件
 * （如美化/主题插件）同样可被搜索、安装与启停。
 *
 * 注意：本工具构造期间 [PluginManager] 尚在依赖图中依赖 [com.aiverse.feature.agent.domain.tool.ToolRegistry]，
 * 直接注入会成环，故相关依赖用 [Lazy] 延迟到工具执行时再取。
 */
class ManagePluginTool @Inject constructor(
    private val indexClient: PluginIndexClient,
    private val sourceRepository: PluginIndexSourceRepository,
    private val pluginManager: Lazy<PluginManager>,
    private val pluginHookDispatcher: Lazy<PluginHookDispatcher>,
    private val pluginProviderRegistrar: Lazy<PluginProviderRegistrar>,
    @param:ApplicationContext private val appContext: Context
) : AgentTool() {
    private companion object {
        const val TAG = "ManagePluginTool"
        const val MAX_SEARCH_RESULTS = 30
        const val MAX_SEARCH_ERRORS = 5
    }

    override val name = "managePlugin"
    override val description: String
        get() = appContext.getString(R.string.tool_plugin_description)
    override val permissionPolicy = ToolPermissionPolicy.ASK
    override val capabilities = setOf(ToolCapability.NETWORK_READ, ToolCapability.MODIFY_AGENT_CONFIG)

    override fun effectiveCapabilities(args: Map<String, JsonElement>): Set<ToolCapability> {
        return when (args["action"]?.jsonPrimitive?.contentOrNull) {
            "list" -> setOf(ToolCapability.READ_AGENT_CONFIG)
            "search" -> setOf(ToolCapability.NETWORK_READ)
            "enable", "disable" -> setOf(ToolCapability.MODIFY_AGENT_CONFIG)
            else -> capabilities
        }
    }

    override val parameters: Map<String, ToolParameter> = mapOf(
        "action" to ToolParameter(
            name = "action",
            type = ParameterType.STRING,
            description = "操作类型：list=列出已安装插件；search=在已启用的插件源中搜索；install=按 id 安装商店插件（默认装完即启用）；enable=启用已安装插件；disable=禁用已安装插件",
            enum = listOf("list", "search", "install", "enable", "disable")
        ),
        "query" to ToolParameter(
            name = "query",
            type = ParameterType.STRING,
            description = "search 必填：搜索关键词，大小写不敏感，匹配插件名称（任意语言）、作者、id、描述与标签。install 时也可用它按插件 id 或名称定位（与 id 二选一）",
            required = false
        ),
        "id" to ToolParameter(
            name = "id",
            type = ParameterType.STRING,
            description = "插件 id（如 aiverse.beautify）：enable/disable 必填；install 与 query 二选一（优先按精确 id 匹配）",
            required = false
        ),
        "enable" to ToolParameter(
            name = "enable",
            type = ParameterType.BOOLEAN,
            description = "仅 install 可选：安装后是否立即启用，默认 true；传 false 表示只安装不启用",
            required = false
        )
    )

    override fun buildPermissionRequest(
        callId: String,
        args: Map<String, JsonElement>,
        argsPreview: String
    ): PendingToolPermission {
        val action = args["action"]?.jsonPrimitive?.contentOrNull ?: "unknown"
        val target = args["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: args["query"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: "未指定"
        val summary = when (action) {
            "list" -> "列出已安装插件"
            "search" -> "搜索插件商店：$target"
            "install" -> "安装插件：$target"
            "enable" -> "启用插件：$target"
            "disable" -> "禁用插件：$target"
            else -> "管理插件"
        }
        return PendingToolPermission(
            id = callId,
            toolName = this.name,
            title = appContext.getString(R.string.tool_plugin_confirm_title),
            summary = summary,
            details = "操作：$action\n目标：$target\ninstall 会联网下载并校验插件包，安装/启停会即时改变已加载的插件与贡献。",
            argsPreview = argsPreview
        )
    }

    override suspend fun execute(args: Map<String, JsonElement>): ToolResult {
        val action = args["action"]?.jsonPrimitive?.contentOrNull
            ?: return ToolResult.Error("缺少必需参数：action")
        return try {
            when (action) {
                "list" -> listPlugins()
                "search" -> searchPlugins(args)
                "install" -> installPlugin(args)
                "enable" -> setPluginEnabled(args, enabled = true)
                "disable" -> setPluginEnabled(args, enabled = false)
                else -> ToolResult.Error("未知的 action：$action")
            }
        } catch (e: Exception) {
            FileLogger.e(TAG, "manage_plugin 执行失败: ${e.message}", e)
            ToolResult.Error(appContext.getString(R.string.tool_plugin_failed, e.message ?: e.javaClass.simpleName))
        }
    }

    private fun listPlugins(): ToolResult {
        val manager = pluginManager.get()
        val installed = manager.installedPlugins()
        val root = buildJsonObject {
            putJsonArray("plugins") {
                installed.forEach { plugin ->
                    add(buildJsonObject {
                        put("id", plugin.id)
                        val manifest = plugin.manifest
                        if (manifest != null) {
                            put("name", manifest.name.resolve("zh"))
                            put("version", manifest.version.toString())
                            put("publisher", manifest.publisher)
                            put("description", manifest.description.resolve("zh"))
                            manifest.configPage?.let { put("configPage", it) }
                            put("hasConfigPage", manifest.configPage != null)
                            put("toolCount", manifest.tools.size)
                            put("skillCount", manifest.skills.size)
                            put("agentCount", manifest.agents.size)
                        }
                        put("enabled", plugin.enabled)
                        put("active", plugin.isActive)
                        plugin.record.sourceName?.let { put("source", it) }
                    })
                }
            }
        }
        return ToolResult.Success(root)
    }

    private suspend fun searchPlugins(args: Map<String, JsonElement>): ToolResult {
        val query = args["query"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (query.isBlank()) return ToolResult.Error("search 缺少必需参数：query")
        val needle = query.lowercase()
        val loaded = loadIndexes()
        if (loaded.snapshots.isEmpty()) {
            return ToolResult.Error(
                appContext.getString(
                    R.string.tool_plugin_index_unavailable,
                    loaded.errors.joinToString("；") { "${it.first}: ${it.second}" }
                )
            )
        }
        val manager = pluginManager.get()
        manager.ensureLoaded()
        val installedById = manager.installedPlugins().associateBy { it.id }
        val seen = mutableSetOf<String>()
        val matched = mutableListOf<Pair<PluginIndexSource, PluginIndexPlugin>>()
        loaded.snapshots.forEach { (source, snapshot) ->
            snapshot.index.plugins.forEach { plugin ->
                if (plugin.id in seen) return@forEach
                if (!matchesQuery(plugin, needle)) return@forEach
                seen.add(plugin.id)
                matched.add(source to plugin)
            }
        }
        val sorted = matched.sortedWith(
            compareByDescending<Pair<PluginIndexSource, PluginIndexPlugin>> { indexClient.isCompatible(it.second) }
                .thenByDescending { it.first.official }
        )
        val root = buildJsonObject {
            put("query", query)
            put("total", sorted.size)
            put("truncated", sorted.size > MAX_SEARCH_RESULTS)
            putJsonArray("items") {
                sorted.take(MAX_SEARCH_RESULTS).forEach { (source, plugin) ->
                    add(buildJsonObject {
                        put("id", plugin.id)
                        put("name", plugin.name.resolve("zh"))
                        put("author", plugin.author)
                        put("description", plugin.description.resolve("zh"))
                        plugin.version?.let { put("version", it) }
                        put("source", source.name)
                        put("official", PluginOfficialRepositories.isOfficial(plugin.repository))
                        put("compatible", indexClient.isCompatible(plugin))
                        if (plugin.tags.isNotEmpty()) {
                            putJsonArray("tags") { plugin.tags.forEach { add(JsonPrimitive(it)) } }
                        }
                        val installed = installedById[plugin.id]
                        if (installed != null) {
                            put("installed", true)
                            put("installedVersion", installed.record.version)
                            put("enabled", installed.enabled)
                        } else {
                            put("installed", false)
                        }
                    })
                }
            }
            if (loaded.errors.isNotEmpty()) {
                putJsonArray("sourceErrors") {
                    loaded.errors.take(MAX_SEARCH_ERRORS).forEach { (source, error) ->
                        add(buildJsonObject {
                            put("source", source)
                            put("error", error)
                        })
                    }
                }
            }
        }
        return ToolResult.Success(root)
    }

    private suspend fun installPlugin(args: Map<String, JsonElement>): ToolResult {
        val idArg = args["id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        val queryArg = args["query"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        val needle = idArg ?: queryArg
            ?: return ToolResult.Error("install 缺少必需参数：id（或 query）")
        val autoEnable = args["enable"]?.jsonPrimitive?.booleanOrNull ?: true

        var located = locatePlugin(needle, idArg != null)
        if (located == null) {
            // 索引有一小时缓存：没找到时强制刷新一次再找，覆盖刚发布的新插件。
            located = locatePlugin(needle, idArg != null, forceRefresh = true)
        }
        val target = located
            ?: return ToolResult.Error(appContext.getString(R.string.tool_plugin_not_found_in_store, needle))

        val manager = pluginManager.get()
        manager.ensureLoaded()
        manager.getPlugin(target.second.id)?.let { existing ->
            val state = if (existing.enabled) "已启用" else "已禁用"
            return ToolResult.Error(
                appContext.getString(
                    R.string.tool_plugin_already_installed,
                    existing.id,
                    existing.record.version,
                    state
                )
            )
        }
        val source = target.first
        val plugin = target.second
        if (!indexClient.isCompatible(plugin)) {
            return ToolResult.Error(
                appContext.getString(
                    R.string.tool_plugin_incompatible,
                    plugin.id,
                    plugin.minAppVersion ?: "?"
                )
            )
        }

        val asset = indexClient.resolveRelease(plugin, source)
        val packageFile = indexClient.download(asset)
        val preview = when (val result = packageFile.file.inputStream().use { manager.preview(it) }) {
            is PluginPreviewResult.Ready -> result.preview
            is PluginPreviewResult.Failed -> {
                val first = result.errors.firstOrNull()
                return ToolResult.Error(
                    appContext.getString(
                        R.string.tool_plugin_preview_failed,
                        first?.let { "${it.code}: ${it.detail}" } ?: "unknown"
                    )
                )
            }
        }
        val manifestVersion = preview.manifest.version.toString()
        val mismatch = when {
            preview.manifest.id != plugin.id -> "id: ${preview.manifest.id} != ${plugin.id}"
            preview.manifest.publisher != plugin.author ->
                "publisher: ${preview.manifest.publisher} != ${plugin.author}"
            preview.manifest.repository != plugin.repository ->
                "repository: ${preview.manifest.repository} != ${plugin.repository}"
            asset.version != manifestVersion -> "version: $manifestVersion != ${asset.version}"
            else -> null
        }
        if (mismatch != null) {
            manager.discard(preview.token)
            return ToolResult.Error(appContext.getString(R.string.tool_plugin_consistency_failed, mismatch))
        }

        val source = target.first
        val origin = PluginInstallOrigin(
            kind = PluginInstallOrigin.KIND_INDEX,
            sourceId = source.id,
            sourceName = source.name,
            indexUrl = source.indexUrl,
            repository = plugin.repository,
            official = PluginOfficialRepositories.isOfficial(plugin.repository)
        )
        return when (val result = manager.install(preview.token, origin)) {
            is PluginInstallResult.Failed -> ToolResult.Error(
                appContext.getString(
                    R.string.tool_plugin_install_failed,
                    "${result.error.code}: ${result.error.detail}".trim()
                )
            )
            is PluginInstallResult.Installed -> {
                val enabled = if (autoEnable) applyEnabled(result.pluginId, true) else false
                val installed = manager.getPlugin(result.pluginId)
                val configPage = installed?.manifest?.configPage
                ToolResult.Success(buildJsonObject {
                    put("id", result.pluginId)
                    put("version", manifestVersion)
                    put("enabled", enabled)
                    if (configPage != null) put("configPage", configPage)
                    put(
                        "message",
                        appContext.getString(
                            if (enabled) R.string.tool_plugin_installed_enabled else R.string.tool_plugin_installed_disabled,
                            plugin.name.resolve("zh"),
                            result.pluginId,
                            manifestVersion
                        )
                    )
                })
            }
        }
    }

    private suspend fun setPluginEnabled(args: Map<String, JsonElement>, enabled: Boolean): ToolResult {
        val id = args["id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error("${if (enabled) "enable" else "disable"} 缺少必需参数：id")
        val manager = pluginManager.get()
        val plugin = manager.getPlugin(id)
            ?: return ToolResult.Error(appContext.getString(R.string.tool_plugin_not_installed, id))
        val name = plugin.manifest?.name?.resolve("zh") ?: id
        if (plugin.enabled == enabled) {
            return ToolResult.Success(
                JsonPrimitive(
                    appContext.getString(
                        if (enabled) R.string.tool_plugin_already_enabled else R.string.tool_plugin_already_disabled,
                        name,
                        id
                    )
                )
            )
        }
        if (!applyEnabled(id, enabled)) {
            return ToolResult.Error(appContext.getString(R.string.tool_plugin_toggle_failed, id))
        }
        return ToolResult.Success(
            JsonPrimitive(
                appContext.getString(
                    if (enabled) R.string.tool_plugin_enabled else R.string.tool_plugin_disabled,
                    name,
                    id
                )
            )
        )
    }

    /**
     * 落盘启停并联动画插件生命周期，与设置页开关同一套动作：
     * 停用前派发 `plugin.disabled` hook 并移除该插件的提供商；启用后派发 `plugin.enabled` 并补齐提供商。
     */
    private suspend fun applyEnabled(id: String, enabled: Boolean): Boolean {
        val manager = pluginManager.get()
        if (!enabled) {
            runCatching { pluginHookDispatcher.get().dispatchPluginDisabled(id) }
                .onFailure { FileLogger.w(TAG, "插件停用前 hook 派发失败: $id", it) }
        }
        val persisted = manager.setEnabled(id, enabled)
        if (!persisted) return false
        if (enabled) {
            runCatching { pluginHookDispatcher.get().dispatchPluginEnabled(id) }
                .onFailure { FileLogger.w(TAG, "插件启用 hook 派发失败: $id", it) }
            runCatching { pluginProviderRegistrar.get().sync(id) }
                .onFailure { FileLogger.w(TAG, "按清单补齐插件提供商失败: $id", it) }
        } else {
            runCatching { pluginProviderRegistrar.get().removeAll(id) }
                .onFailure { FileLogger.w(TAG, "移除插件提供商失败: $id", it) }
        }
        runCatching { manager.refresh() }
            .onFailure { FileLogger.w(TAG, "启停后刷新插件失败: $id", it) }
        return true
    }

    /** 在已启用插件源里按 id（优先精确匹配）或名称定位插件；返回来源与索引条目。 */
    private suspend fun locatePlugin(
        needle: String,
        preferId: Boolean,
        forceRefresh: Boolean = false
    ): Pair<PluginIndexSource, PluginIndexPlugin>? {
        val loaded = loadIndexes(forceRefresh)
        val candidates = loaded.snapshots.flatMap { (source, snapshot) ->
            snapshot.index.plugins.map { source to it }
        }
        val byId = candidates.firstOrNull { it.second.id.equals(needle, ignoreCase = true) }
        if (byId != null) return byId
        if (preferId) return null
        val lowered = needle.lowercase()
        val byName = candidates.filter { (_, plugin) ->
            plugin.name.values.values.any { it.trim().equals(needle, ignoreCase = true) } ||
                plugin.name.values.values.any { it.lowercase().contains(lowered) }
        }
        return byName.firstOrNull()
    }

    private data class LoadedIndexes(
        val snapshots: List<Pair<PluginIndexSource, PluginIndexSnapshot>>,
        val errors: List<Pair<String, String>>
    )

    private suspend fun loadIndexes(forceRefresh: Boolean = false): LoadedIndexes {
        val sources = sourceRepository.sources.first().filter { it.enabled }
        val snapshots = mutableListOf<Pair<PluginIndexSource, PluginIndexSnapshot>>()
        val errors = mutableListOf<Pair<String, String>>()
        sources.forEach { source ->
            try {
                snapshots.add(source to indexClient.fetchIndex(source, forceRefresh = forceRefresh))
            } catch (e: Exception) {
                FileLogger.w(TAG, "读取插件索引失败: ${source.id}", e)
                errors.add(source.name to (e.message ?: e.javaClass.simpleName))
            }
        }
        return LoadedIndexes(snapshots, errors)
    }

    /** 搜索匹配：id、作者、任意语言名称/描述、标签；大小写不敏感。 */
    private fun matchesQuery(plugin: PluginIndexPlugin, needle: String): Boolean =
        plugin.id.lowercase().contains(needle) ||
            plugin.author.lowercase().contains(needle) ||
            plugin.name.values.values.any { it.lowercase().contains(needle) } ||
            plugin.description.values.values.any { it.lowercase().contains(needle) } ||
            plugin.tags.any { it.lowercase().contains(needle) }
}