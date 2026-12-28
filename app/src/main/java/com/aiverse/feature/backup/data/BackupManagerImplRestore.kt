package com.aiverse.feature.backup.data

import android.content.Context
import com.aiverse.R
import com.aiverse.core.security.KeystoreCipher
import com.aiverse.core.util.FileLogger
import com.aiverse.core.util.GitIgnoreMatcher
import com.aiverse.feature.agent.data.local.dao.AgentMessageDao
import com.aiverse.feature.agent.data.local.dao.ChatSessionDao
import com.aiverse.feature.agent.data.local.dao.RoleDao
import com.aiverse.feature.agent.data.local.dao.TodoItemDao
import com.aiverse.feature.agent.data.local.database.AgentDatabase
import com.aiverse.feature.agent.data.repository.FavoriteItem
import com.aiverse.feature.agent.data.repository.FavoriteRepository
import com.aiverse.feature.agent.data.local.entity.AgentMessageEntity
import com.aiverse.feature.agent.data.local.entity.ChatSessionEntity
import com.aiverse.feature.agent.data.local.entity.RoleEntity
import com.aiverse.feature.agent.data.local.entity.TodoItemEntity
import com.aiverse.feature.agent.domain.container.ContainerInstaller
import com.aiverse.feature.agent.domain.model.Role
import com.aiverse.feature.agent.domain.mcp.McpConfigRepository
import com.aiverse.feature.agent.domain.mcp.McpManager
import com.aiverse.feature.agent.domain.memory.MemoryRepository
import com.aiverse.feature.agent.domain.memory.MemoryScope
import com.aiverse.feature.agent.domain.permission.PermissionRulesRepository
import com.aiverse.feature.agent.domain.skill.SkillRepository
import com.aiverse.feature.agent.domain.skill.SkillScope
import com.aiverse.feature.backup.domain.AgentMessageDto
import com.aiverse.feature.backup.domain.BackupCrypto
import com.aiverse.feature.backup.domain.BackupDecryptionException
import com.aiverse.feature.backup.domain.BackupManager
import com.aiverse.feature.backup.domain.BackupMetadata
import com.aiverse.feature.backup.domain.BackupOptions
import com.aiverse.feature.backup.domain.BackupSnapshot
import com.aiverse.feature.backup.domain.ChatSessionDto
import com.aiverse.feature.backup.domain.FavoriteItemDto
import com.aiverse.feature.backup.domain.ImportPreview
import com.aiverse.feature.backup.domain.InputBarPrefsDto
import com.aiverse.feature.backup.domain.MemoryDto
import com.aiverse.feature.backup.domain.PluginBackupMeta
import com.aiverse.feature.backup.domain.ProviderDto
import com.aiverse.feature.backup.domain.RemoteConnectionDto
import com.aiverse.feature.backup.domain.RemoteMountDto
import com.aiverse.feature.backup.domain.RestoreStats
import com.aiverse.feature.backup.domain.RoleDto
import com.aiverse.feature.backup.domain.SkillBackupMeta
import com.aiverse.feature.backup.domain.TodoItemDto
import com.aiverse.feature.backup.domain.WorkspaceBackupMeta
import com.aiverse.feature.backup.domain.toMetadata
import com.aiverse.feature.credentials.data.repository.FileCredentialRepository
import com.aiverse.feature.plugins.domain.PluginManager
import com.aiverse.feature.plugins.runtime.PluginBackupArchiveService
import java.util.Locale
import com.aiverse.feature.settings.data.local.dao.AIProviderDao
import com.aiverse.feature.settings.data.local.entity.AIProviderEntity
import com.aiverse.feature.settings.data.repository.AppearanceSettingsRepository
import com.aiverse.feature.settings.data.repository.BackgroundSettingsRepository
import com.aiverse.feature.settings.data.repository.CompactionModelSettingsRepository
import com.aiverse.feature.settings.data.repository.AgentSoundSettingsRepository
import com.aiverse.feature.settings.data.repository.DefaultModelSettingsRepository
import com.aiverse.feature.settings.data.repository.GeneralSettingsRepository
import com.aiverse.feature.settings.data.repository.InputBarPrefs
import com.aiverse.feature.settings.data.repository.InputBarSettingsRepository
import com.aiverse.feature.settings.data.repository.KeepaliveSettingsRepository
import com.aiverse.feature.settings.data.repository.LiveNotificationSettingsRepository
import com.aiverse.feature.settings.data.repository.ApprovalNotificationSettingsRepository
import com.aiverse.feature.settings.data.repository.ScreenOnSettingsRepository
import com.aiverse.feature.settings.data.repository.LanguageSettingsRepository
import com.aiverse.feature.settings.data.repository.LogSettingsRepository
import com.aiverse.feature.settings.data.repository.SyncSettingsRepository
import com.aiverse.feature.settings.data.repository.ThemeSettingsRepository
import com.aiverse.feature.settings.data.repository.WelcomeEntriesRepository
import com.aiverse.feature.settings.data.repository.VisionModelSettingsRepository
import com.aiverse.feature.settings.data.repository.OptimizeInputModelSettingsRepository
import com.aiverse.feature.settings.domain.model.WelcomeEntry
import com.aiverse.feature.settings.domain.model.DEFAULT_PROVIDER_MAX_CONCURRENT_REQUESTS
import com.aiverse.feature.settings.domain.model.WelcomeIconKind
import com.aiverse.feature.workspace.data.local.dao.RemoteConnectionDao
import com.aiverse.feature.workspace.data.local.entity.RemoteConnectionEntity
import com.aiverse.feature.workspace.data.local.entity.RemoteMountEntity
import com.aiverse.feature.workspace.data.repository.WorkspaceRepository
import com.aiverse.feature.workspace.domain.model.RemoteProtocol
import com.aiverse.feature.workspace.domain.model.Workspace
import com.aiverse.feature.workspace.domain.model.WorkspaceType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

// 从 BackupManagerImpl 拆出的扩展函数：备份恢复导入

    internal suspend fun BackupManagerImpl.restoreFromTar(tar: TarArchiveInputStream, selectedWorkspaces: Set<String>?): RestoreStats {
        val importedPluginData = mutableSetOf<String>()
        try {
            return restoreFromTarInner(tar, selectedWorkspaces, importedPluginData)
        } finally {
            pluginArchive.cleanupImport(importedPluginData)
        }
    }

    internal suspend fun BackupManagerImpl.restoreFromTarInner(
        tar: TarArchiveInputStream,
        selectedWorkspaces: Set<String>?,
        importedPluginData: MutableSet<String>
    ): RestoreStats {
        val restoreMapping = mutableMapOf<String, Workspace>()
        val restoredSkills = mutableSetOf<String>()
        val restoredPlugins = mutableSetOf<String>()
        val pluginImportDirs = mutableMapOf<String, String?>()
        val pluginImportBytes = mutableMapOf<String, Long>()
        var metadata: BackupMetadata? = null
        var stats = RestoreStats()
        var entry = tar.nextEntry
        while (entry != null) {
            when (entry.name) {
                BackupManagerImpl.FILE_LEGACY_SNAPSHOT -> {
                    val plain = tar.readBytes()
                    val snapshot = json.decodeFromString(BackupSnapshot.serializer(), String(plain, Charsets.UTF_8))
                    checkVersion(snapshot.schemaVersion)
                    return restoreLegacy(snapshot)
                }
                BackupManagerImpl.FILE_METADATA -> {
                    val plain = tar.readBytes()
                    metadata = json.decodeFromString(BackupMetadata.serializer(), String(plain, Charsets.UTF_8))
                    checkVersion(metadata.schemaVersion)
                }
                BackupManagerImpl.FILE_SESSIONS -> {
                    val restored = restoreJsonl(tar, ChatSessionDto.serializer()) { dtos ->
                        chatSessionDao.upsertAll(
                            dtos.map { dto ->
                                dto.copy(
                                    workspacePath = resolveSessionWorkspace(dto.workspacePath, restoreMapping)
                                ).toEntity()
                            }
                        )
                    }
                    // 会话是关键数据：全都没解析出来说明备份本身坏了，直接失败而不是"成功 0 条"。
                    if (restored.inserted == 0 && restored.skipped > 0) {
                        throw IllegalStateException(
                            "备份里的会话数据全部无法解析（损坏 ${restored.skipped} 条），请重新导出备份后再试"
                        )
                    }
                    FileLogger.i(BackupManagerImpl.TAG, "恢复会话 ${restored.inserted} 条，跳过 ${restored.skipped} 条")
                    stats += RestoreStats(
                        chatSessions = restored.inserted,
                        skippedItems = restored.skipped,
                        skippedChatSessions = restored.skipped
                    )
                }
                BackupManagerImpl.FILE_MESSAGES -> {
                    val restored = restoreJsonl(tar, AgentMessageDto.serializer()) { dtos ->
                        agentMessageDao.insertAll(dtos.map { it.toEntity() })
                    }
                    FileLogger.i(BackupManagerImpl.TAG, "恢复消息 ${restored.inserted} 条，跳过 ${restored.skipped} 条")
                    stats += RestoreStats(
                        agentMessages = restored.inserted,
                        skippedItems = restored.skipped,
                        skippedAgentMessages = restored.skipped
                    )
                }
                BackupManagerImpl.FILE_TODOS -> {
                    val restored = restoreJsonl(tar, TodoItemDto.serializer()) { dtos ->
                        todoItemDao.upsertAll(dtos.map { it.toEntity() })
                    }
                    FileLogger.i(BackupManagerImpl.TAG, "恢复待办 ${restored.inserted} 条，跳过 ${restored.skipped} 条")
                    stats += RestoreStats(
                        todoItems = restored.inserted,
                        skippedItems = restored.skipped,
                        skippedTodoItems = restored.skipped
                    )
                }
                BackupManagerImpl.FILE_ROLES -> {
                    val restored = restoreJsonl(tar, RoleDto.serializer()) { dtos ->
                        roleDao.upsertAll(dtos.map { it.toEntity() })
                    }
                    ensureDefaultRole()
                    FileLogger.i(BackupManagerImpl.TAG, "恢复角色 ${restored.inserted} 条，跳过 ${restored.skipped} 条")
                    stats += RestoreStats(
                        roles = restored.inserted,
                        skippedItems = restored.skipped,
                        skippedRoles = restored.skipped
                    )
                }
                BackupManagerImpl.FILE_GIT_CREDENTIALS -> {
                    val count = restoreGitCredentialsEntry(tar)
                    FileLogger.i(BackupManagerImpl.TAG, "恢复 git 凭据 $count 条")
                    stats += RestoreStats(gitCredentials = count)
                }
                else -> {
                    if (entry.name.startsWith(BackupManagerImpl.WORKSPACE_PREFIX)) {
                        stats += restoreWorkspaceEntry(tar, entry.name, selectedWorkspaces, restoreMapping)
                    } else if (entry.name.startsWith(BackupManagerImpl.SKILL_PREFIX)) {
                        restoreSkillEntry(tar, entry.name)?.let { restoredSkills += it }
                    } else if (entry.name.startsWith(BackupManagerImpl.PLUGIN_FILE_PREFIX)) {
                        restorePluginEntry(tar, entry.name.removePrefix(BackupManagerImpl.PLUGIN_FILE_PREFIX))?.let { restoredPlugins += it }
                    } else if (entry.name.startsWith(BackupManagerImpl.PLUGIN_PREFIX)) {
                        if (metadata?.pluginDataSections == true || metadata?.plugins.isNullOrEmpty()) {
                            restorePluginDataEntry(
                                tar, entry, importedPluginData, pluginImportDirs, pluginImportBytes
                            )
                        } else {
                            // 旧版 AiVerse 备份把插件文件放在 plugins/ 下；保留兼容。
                            restorePluginEntry(tar, entry.name.removePrefix(BackupManagerImpl.PLUGIN_PREFIX))?.let { restoredPlugins += it }
                        }
                    } else if (entry.name.startsWith(BackupManagerImpl.CUSTOM_PROMPT_PREFIX)) {
                        if (restoreCustomPromptEntry(tar, entry.name)) stats += RestoreStats(customPrompts = 1)
                    } else if (entry.name.startsWith(BackupManagerImpl.MEDIA_PREFIX)) {
                        if (restoreMediaEntry(tar, entry.name)) stats += RestoreStats(mediaFiles = 1)
                    } else if (entry.name.startsWith(BackupManagerImpl.PROVIDER_SCRIPT_PREFIX)) {
                        if (restoreProviderScriptEntry(tar, entry.name)) stats += RestoreStats(providerScripts = 1)
                    } else if (entry.name.startsWith(BackupManagerImpl.SETTINGS_PREFIX)) {
                        if (restoreSettingsEntry(tar, entry.name)) {
                            stats += RestoreStats(settingsFiles = 1)
                        }
                    }
                }
            }
            entry = tar.nextEntry
        }
        val meta = metadata ?: run {
            FileLogger.e(BackupManagerImpl.TAG, "导入失败：tar 中缺少 metadata.json")
            error("不是有效的 AiVerse 备份文件：缺少 metadata.json")
        }
        FileLogger.i(BackupManagerImpl.TAG, "tar 解析完成，开始还原元数据段")
        applyRestoredWorkspaceAliases(meta, restoreMapping)
        val finalStats = stats + RestoreStats(skills = restoredSkills.size, plugins = restoredPlugins.size) +
            restoreMeta(meta, restoreMapping)
        pluginArchive.finishImport(importedPluginData, restoreStatsJson(finalStats))
        return finalStats
    }

    /** 还原 `plugins/<id>/<相对路径>` 插件数据区段到 backup-import 暂存目录，由插件在 hook 中写回真实路径。 */
    private suspend fun BackupManagerImpl.restorePluginDataEntry(
        tar: TarArchiveInputStream,
        entry: TarArchiveEntry,
        imported: MutableSet<String>,
        dirs: MutableMap<String, String?>,
        bytesByPlugin: MutableMap<String, Long>
    ) {
        if (entry.isDirectory) return
        val segments = entry.name.removePrefix(BackupManagerImpl.PLUGIN_PREFIX).split("/", limit = 2)
        if (segments.size != 2) return
        val pluginId = segments[0]
        val relative = segments[1]
        if (!pluginArchive.isValidSectionPath(relative)) return
        val dir = if (dirs.containsKey(pluginId)) {
            dirs[pluginId]
        } else {
            pluginArchive.importTarget(pluginId).also { dirs[pluginId] = it }
        } ?: return
        val size = entry.size
        if (size < 0 || size > BackupManagerImpl.MAX_PLUGIN_FILE_BYTES) return
        val used = bytesByPlugin[pluginId] ?: 0L
        if (used + size > BackupManagerImpl.MAX_PLUGIN_TOTAL_BYTES) return
        val bytes = tar.readBytes()
        if (!pluginArchive.writeImportFile(dir, relative, bytes)) return
        bytesByPlugin[pluginId] = used + bytes.size
        imported += pluginId
    }

    private fun BackupManagerImpl.restoreStatsJson(stats: RestoreStats) = buildJsonObject {
        put("providers", stats.providers)
        put("remoteConnections", stats.remoteConnections)
        put("remoteMounts", stats.remoteMounts)
        put("chatSessions", stats.chatSessions)
        put("agentMessages", stats.agentMessages)
        put("todoItems", stats.todoItems)
        put("mcpServers", stats.mcpServers)
        put("globalPermissionRules", stats.globalPermissionRules)
        put("workspaceFiles", stats.workspaceFiles)
        put("memories", stats.memories)
        put("favorites", stats.favorites)
        put("skills", stats.skills)
        put("plugins", stats.plugins)
        put("roles", stats.roles)
        put("customPrompts", stats.customPrompts)
        put("mediaFiles", stats.mediaFiles)
    }

    /**
     * 还原工作区显示名（别名）：备份 meta 带别名且目标工作区当前无别名时写入。
     * 按**还原后的目录名**（[restoreMapping] 的 value，重名已由 uniqueName 加后缀）写，非备份名；
     * 仅处理内部工作区（外部/远程不纳入备份，不在还原映射里）。
     */
    internal suspend fun BackupManagerImpl.applyRestoredWorkspaceAliases(
        meta: BackupMetadata,
        restoreMapping: Map<String, Workspace>
    ) {
        val aliasByBackupName = meta.workspaces
            .mapNotNull { m -> m.alias?.takeIf { it.isNotBlank() }?.let { m.name to it } }
            .toMap()
        if (aliasByBackupName.isEmpty()) return
        for ((backupName, resolved) in restoreMapping) {
            if (resolved.type != WorkspaceType.INTERNAL) continue
            val alias = aliasByBackupName[backupName] ?: continue
            val latest = workspaceRepository.workspaces.value.firstOrNull {
                it.name == resolved.name && it.type == WorkspaceType.INTERNAL
            }
            // 目标已有别名（如本机重装前已重命名）时不覆盖，尊重本机现状
            if (latest == null || !latest.displayName.isNullOrBlank()) continue
            runCatching { workspaceRepository.setWorkspaceAlias(latest, alias) }
                .onFailure { FileLogger.w(BackupManagerImpl.TAG, "还原工作区别名失败: ${resolved.name} -> $alias", it) }
                .onSuccess { FileLogger.i(BackupManagerImpl.TAG, "还原工作区别名: ${resolved.name} -> $alias") }
        }
    }

    internal suspend fun <T> BackupManagerImpl.restoreJsonl(tar: TarArchiveInputStream, serializer: KSerializer<T>, insert: suspend (List<T>) -> Unit): BackupManagerImpl.JsonlRestore {
        val buffer = ByteArray(64 * 1024)
        val line = ByteArrayOutputStream(16 * 1024)
        val batch = ArrayList<T>(BackupManagerImpl.PAGE_SIZE)
        var count = 0
        var skipped = 0
        while (true) {
            val n = tar.read(buffer)
            if (n < 0) break
            var start = 0
            for (i in 0 until n) {
                if (buffer[i] == '\n'.code.toByte()) {
                    line.write(buffer, start, i - start)
                    start = i + 1
                    if (line.size() > 0) {
                        // 注意：ByteArrayOutputStream.toString(Charset) 是 API 33 才有的方法，
                        // 在 Android 13 以下会抛 NoSuchMethodError，必须用 String(byte[], Charset) 构造器。
                        // 单行解析失败不能拖垮整个导入：跳过并计数，最后在结果里如实报告。
                        val decoded = decodeLine(serializer, line.toByteArray())
                        if (decoded == null) skipped++ else batch.add(decoded)
                        line.reset()
                        if (batch.size >= BackupManagerImpl.PAGE_SIZE) {
                            count += batch.size
                            insert(batch.toList())
                            batch.clear()
                        }
                    } else {
                        line.reset()
                    }
                }
            }
            line.write(buffer, start, n - start)
        }
        if (line.size() > 0) {
            val decoded = decodeLine(serializer, line.toByteArray())
            if (decoded == null) skipped++ else batch.add(decoded)
        }
        if (batch.isNotEmpty()) {
            count += batch.size
            insert(batch.toList())
        }
        return BackupManagerImpl.JsonlRestore(inserted = count, skipped = skipped)
    }

    /** 单行 jsonl 解析；格式不对时返回 null（由调用方计入跳过数），不抛异常。 */
    internal fun <T> BackupManagerImpl.decodeLine(serializer: KSerializer<T>, bytes: ByteArray): T? =
        runCatching {
            json.decodeFromString(serializer, String(bytes, Charsets.UTF_8))
        }.getOrElse {
            FileLogger.w(BackupManagerImpl.TAG, "备份条目解析失败，已跳过", it)
            null
        }

    internal fun BackupManagerImpl.checkVersion(schemaVersion: Int) {
        if (schemaVersion > currentSchemaVersion()) {
            error("备份的数据库版本 v$schemaVersion 高于本应用 v${currentSchemaVersion()}，请升级应用")
        }
    }

    /** 旧格式（单文件 snapshot.json 完整快照）还原。 */
    internal suspend fun BackupManagerImpl.restoreLegacy(snapshot: BackupSnapshot): RestoreStats {
        val restoreMapping = mutableMapOf<String, Workspace>()
        var stats = restoreMeta(snapshot.toMetadata(), restoreMapping)
        if (snapshot.chatSessions.isNotEmpty()) {
            // 按备份中的工作区路径逐个解析到目标工作区（不存在则自动创建空工作区），不再全部塞进当前工作区。
            chatSessionDao.upsertAll(
                snapshot.chatSessions.map {
                    it.copy(workspacePath = resolveSessionWorkspace(it.workspacePath, restoreMapping)).toEntity()
                }
            )
        }
        if (snapshot.agentMessages.isNotEmpty()) {
            agentMessageDao.insertAll(snapshot.agentMessages.map { it.toEntity() })
        }
        if (snapshot.todoItems.isNotEmpty()) {
            todoItemDao.upsertAll(snapshot.todoItems.map { it.toEntity() })
        }
        if (snapshot.roles.isNotEmpty()) {
            roleDao.upsertAll(snapshot.roles.map { it.toEntity() })
            ensureDefaultRole()
        }
        applyRestoredWorkspaceAliases(snapshot.toMetadata(), restoreMapping)
        return stats + RestoreStats(
            chatSessions = snapshot.chatSessions.size,
            agentMessages = snapshot.agentMessages.size,
            todoItems = snapshot.todoItems.size,
            roles = snapshot.roles.size
        )
    }

    /** 元数据段还原（小表 + 应用设置 + 记忆/收藏），新旧格式共用。 */
    internal suspend fun BackupManagerImpl.restoreMeta(meta: BackupMetadata, restoreMapping: MutableMap<String, Workspace>): RestoreStats {
        FileLogger.i(
            BackupManagerImpl.TAG,
            "还原元数据：providers=${meta.providers.size} remoteConnections=${meta.remoteConnections.size} remoteMounts=${meta.remoteMounts.size} " +
                "mcpServers=${meta.mcpServers.size} permissionRules=${meta.globalPermissionRules.size} syncSettings=${meta.syncSettings != null}"
        )
        if (meta.providers.isNotEmpty()) {
            aiProviderDao.insertAllProviders(meta.providers.map { it.toEntity() })
        }
        if (meta.remoteConnections.isNotEmpty()) {
            remoteConnectionDao.insertAllConnections(meta.remoteConnections.mapNotNull { it.toEntity() })
        }
        if (meta.remoteMounts.isNotEmpty()) {
            // 指向已移除协议（旧版本的本地通道）的挂载一并跳过，避免外键约束失败。
            val connectionIds = remoteConnectionDao.getAllConnectionsOnce().map { it.id }.toSet()
            remoteConnectionDao.insertAllMounts(
                meta.remoteMounts.map { it.toEntity() }.filter { it.connectionId in connectionIds }
            )
        }
        if (meta.mcpServers.isNotEmpty()) {
            mcpConfigRepository.setGlobalServers(meta.mcpServers)
            mcpManager.reload()
        }
        if (meta.globalPermissionRules.isNotEmpty()) {
            permissionRulesRepository.setGlobalRules(meta.globalPermissionRules)
        }
        if (meta.includesAppSettings) {
            meta.themeMode?.let { themeSettingsRepository.restore(it) }
            themeSettingsRepository.restoreColors(meta.themePresetId, meta.dynamicColorEnabled)
            appearanceSettingsRepository.restoreCodeDisplay(
                meta.codeFontSizeSp,
                meta.codeWrapEnabled,
                meta.codeAutoFoldEnabled,
                meta.codeShowLineNumber,
                meta.userBubbleOpacity,
                meta.assistantBubbleOpacity
            )
            appearanceSettingsRepository.restoreChatPanelOpacity(meta.chatPanelOpacity)
            appearanceSettingsRepository.restoreFontSizes(
                meta.chatFontSizeSp,
                meta.inputFontSizeSp,
                meta.uiFontScale,
                meta.uiDensity
            )
            appearanceSettingsRepository.restoreUiFontPath(meta.uiFontPath)
            keepaliveSettingsRepository.restore(meta.keepaliveEnabled)
            liveNotificationSettingsRepository.restore(meta.liveNotificationEnabled)
            approvalNotificationSettingsRepository.restore(meta.approvalNotificationEnabled)
            screenOnSettingsRepository.restore(meta.screenOnEnabled)
            agentSoundSettingsRepository.restore(meta.agentSoundEnabled)
            generalSettingsRepository.restoreAutoRemoveStaleModels(meta.autoRemoveStaleModels)
            generalSettingsRepository.restoreStartupSessionMode(meta.startupSessionMode)
            generalSettingsRepository.restoreDefaultSessionMode(meta.defaultSessionMode)
            generalSettingsRepository.restoreFirstByteTimeoutSec(meta.firstByteTimeoutSec)
            generalSettingsRepository.restoreStreamIdleTimeoutSec(meta.streamIdleTimeoutSec)
            generalSettingsRepository.restoreMaxNetworkRetries(meta.maxNetworkRetries)
            generalSettingsRepository.restoreRetryBaseDelayMs(meta.retryBaseDelayMs)
            generalSettingsRepository.restoreRetryMaxDelayMs(meta.retryMaxDelayMs)
            generalSettingsRepository.normalizeRetryDelays()
            generalSettingsRepository.restoreSubAgentMaxRunning(meta.subAgentMaxRunning)
            generalSettingsRepository.restoreEnterToSend(meta.enterToSend)
            generalSettingsRepository.restoreCompactionThresholdPercent(meta.compactionThresholdPercent)
            generalSettingsRepository.restoreSendFileMaxSizeMb(meta.sendFileMaxSizeMb)
            generalSettingsRepository.restoreDeleteExternalWorkspaceSessions(meta.deleteExternalWorkspaceSessions)
            generalSettingsRepository.restoreMcpLazyTools(meta.mcpLazyTools)
            generalSettingsRepository.restoreMcpRequestTimeoutSec(meta.mcpRequestTimeoutSec)
            logSettingsRepository.restore(meta.logLevel)
            if (meta.visionProviderId.isNotBlank() || meta.visionModel.isNotBlank()) {
                visionModelSettingsRepository.setVisionModel(meta.visionProviderId, meta.visionModel)
            }
            if (meta.compactionProviderId.isNotBlank() || meta.compactionModel.isNotBlank()) {
                compactionModelSettingsRepository.setCompactionModel(meta.compactionProviderId, meta.compactionModel)
            }
            if (meta.optimizeProviderId.isNotBlank() || meta.optimizeModel.isNotBlank()) {
                optimizeInputModelSettingsRepository.setOptimizeInputModel(meta.optimizeProviderId, meta.optimizeModel)
            }
            meta.syncSettings?.let { syncSettingsRepository.restore(it) }
            meta.welcomeEntriesJson?.let { welcomeEntriesRepository.restoreFromJson(rewriteWelcomeEntriesIconPaths(it)) }
            if (meta.defaultModelProviderId.isNotBlank() || meta.defaultModel.isNotBlank()) {
                defaultModelSettingsRepository.setDefaultModel(meta.defaultModelProviderId, meta.defaultModel)
            }
            meta.languageTag?.let { languageSettingsRepository.restore(it) }
            meta.inputBarPrefsJson?.let { restoreInputBarPrefs(it) }
            meta.backgroundImagePath?.let { path ->
                // 备份里的路径是导出设备的绝对路径；还原后指向本机 backgrounds 目录下同名文件。
                val fileName = path.substringAfterLast('/')
                if (fileName.isNotBlank()) {
                    backgroundSettingsRepository.restoreImagePath(
                        File(context.filesDir, "${BackupManagerImpl.BACKGROUND_DIR}/$fileName").absolutePath
                    )
                }
            }
        }

        if (meta.memories.isNotEmpty()) {
            meta.memories.forEach { dto ->
                val scope = runCatching { MemoryScope.valueOf(dto.scope) }.getOrDefault(MemoryScope.GLOBAL)
                if (scope == MemoryScope.GLOBAL) {
                    memoryRepository.saveMemory(dto.name, dto.description, dto.content, MemoryScope.GLOBAL, null)
                } else {
                    val targetPath = resolveSessionWorkspace(dto.projectRoot, restoreMapping)
                    memoryRepository.saveMemory(dto.name, dto.description, dto.content, MemoryScope.PROJECT, targetPath)
                }
            }
            FileLogger.i(BackupManagerImpl.TAG, "恢复记忆 ${meta.memories.size} 条")
        }
        if (meta.favorites.isNotEmpty()) {
            favoriteRepository.mergeAll(meta.favorites.map { it.toEntity() })
            FileLogger.i(BackupManagerImpl.TAG, "恢复收藏 ${meta.favorites.size} 条")
        }

        return RestoreStats(
            providers = meta.providers.size,
            remoteConnections = meta.remoteConnections.size,
            remoteMounts = meta.remoteMounts.size,
            mcpServers = meta.mcpServers.size,
            globalPermissionRules = meta.globalPermissionRules.size,
            memories = meta.memories.size,
            favorites = meta.favorites.size
        )
    }

    /**
     * 还原单个技能文件条目：`skills/<scope>/<name>/<相对路径>`。
     * 逐文件写回技能目录（同名技能覆盖）；成功返回 `<scope>/<name>`（供去重计数），失败返回 null。
     */
    internal fun BackupManagerImpl.restoreSkillEntry(tar: TarArchiveInputStream, name: String): String? {
        val parts = name.removePrefix(BackupManagerImpl.SKILL_PREFIX).split('/')
        if (parts.size < 3) return null
        val scope = runCatching { SkillScope.valueOf(parts[0]) }.getOrNull() ?: return null
        val skillName = parts[1]
        val rel = parts.drop(2).joinToString("/")
        if (rel.isBlank()) return null
        val bytes = tar.readBytes()
        if (bytes.isEmpty()) return null
        return if (skillRepository.restoreSkillDir(skillName, scope, mapOf(rel to bytes))) {
            "${parts[0]}/$skillName"
        } else {
            null
        }
    }

    /**
     * 还原单个脚本插件文件条目：`plugin-files/<id>/<相对路径>`。
     * 逐文件写回插件目录（同名插件覆盖，plugin.json 在插件根）；成功返回插件 id（供去重计数），失败返回 null。
     */
    internal fun BackupManagerImpl.restorePluginEntry(tar: TarArchiveInputStream, relativePath: String): String? {
        val parts = relativePath.split('/')
        if (parts.size < 2) return null
        val id = parts[0]
        val relParts = parts.drop(1)
        // 防路径穿越：跳过空段与 . / ..（备份内部生成，正常不含，兜底防御）。
        if (id.isBlank() || relParts.any { it.isBlank() || it == "." || it == ".." }) return null
        val bytes = tar.readBytes()
        if (bytes.isEmpty()) return null
        val target = File(pluginManager.pluginDir(id), relParts.joinToString("/"))
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        return id
    }

    /**
     * 还原单个自定义提示词文件条目：`customPrompts/<相对路径>`。
     * 逐文件写回 prompts.custom 目录（同名覆盖）；成功返回 true，失败返回 false。
     */
    internal fun BackupManagerImpl.restoreCustomPromptEntry(tar: TarArchiveInputStream, name: String): Boolean {
        val rel = name.removePrefix(BackupManagerImpl.CUSTOM_PROMPT_PREFIX)
        if (rel.isBlank() || rel.split('/').any { it.isBlank() || it == "." || it == ".." }) return false
        val target = File(promptsCustomDir, rel)
        target.parentFile?.mkdirs()
        val bytes = tar.readBytes()
        if (bytes.isEmpty()) return false
        target.writeBytes(bytes)
        return true
    }

    /**
     * 还原单个媒体文件条目：`media/<kind>/<文件名>`（kind 为 welcome_icons 或 backgrounds）。
     * 逐文件写回对应目录（同名覆盖）；成功返回 true，失败返回 false。
     */
    internal fun BackupManagerImpl.restoreMediaEntry(tar: TarArchiveInputStream, name: String): Boolean {
        val parts = name.removePrefix(BackupManagerImpl.MEDIA_PREFIX).split('/')
        if (parts.size < 2) return false
        val kind = parts[0]
        val fileName = parts.drop(1).joinToString("/")
        if (fileName.isBlank() || fileName.split('/').any { it.isBlank() || it == "." || it == ".." }) return false
        val base = when (kind) {
            BackupManagerImpl.WELCOME_ICON_DIR -> welcomeIconsDir
            BackupManagerImpl.BACKGROUND_DIR -> backgroundsDir
            else -> return false
        }
        val target = File(base, fileName)
        target.parentFile?.mkdirs()
        val bytes = tar.readBytes()
        if (bytes.isEmpty()) return false
        target.writeBytes(bytes)
        return true
    }

    /** 还原单个 git 凭据条目：`credentials/git-credentials`（git-credential-store 原始格式，每行一条）。
     *  写入 filesDir/aiverse/git-credentials（内部做 base64+反转 混淆后原子落盘）；返回还原的凭据条数。 */
    internal suspend fun BackupManagerImpl.restoreGitCredentialsEntry(tar: TarArchiveInputStream): Int {
        val bytes = tar.readBytes()
        if (bytes.isEmpty()) return 0
        val raw = String(bytes, Charsets.UTF_8)
        credentialRepository.writeRawCredentials(raw)
        return raw.lines().count { it.isNotBlank() }
    }

    /** 导入角色后保证内置默认角色存在（缺失则补建空身份默认角色，RoleSeeder 后续会在需要时填充）。 */
    internal suspend fun BackupManagerImpl.ensureDefaultRole() {
        if (roleDao.getById(Role.DEFAULT_ROLE_ID) != null) return
        val now = System.currentTimeMillis()
        roleDao.upsert(
            RoleEntity(
                id = Role.DEFAULT_ROLE_ID,
                name = "默认角色",
                description = "",
                identityPrompt = "",
                tags = "",
                avatarKind = "NONE",
                avatarValue = "",
                enabled = true,
                isBuiltin = true,
                sortOrder = 0,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    /** 输入框快捷栏偏好 → JSON（供备份应用设置）。 */
    internal fun BackupManagerImpl.encodeInputBarPrefs(): String? {
        val p = inputBarSettingsRepository.load()
        val dto = InputBarPrefsDto(
            showMcp = p.showMcp,
            showThinking = p.showThinking,
            showFolder = p.showFolder,
            showModel = p.showModel,
            showWebSearch = p.showWebSearch,
            showOptimize = p.showOptimize,
            showPlus = p.showPlus,
            webSearchEnabled = inputBarSettingsRepository.webSearchEnabled
        )
        return runCatching { json.encodeToString(InputBarPrefsDto.serializer(), dto) }.getOrNull()
    }

    /** 从备份的 JSON 还原输入框快捷栏偏好（解析失败时静默忽略）。 */
    internal fun BackupManagerImpl.restoreInputBarPrefs(jsonStr: String) {
        val dto = runCatching { json.decodeFromString(InputBarPrefsDto.serializer(), jsonStr) }.getOrNull() ?: return
        inputBarSettingsRepository.updateInputBarPrefs(
            InputBarPrefs(
                showMcp = dto.showMcp,
                showThinking = dto.showThinking,
                showFolder = dto.showFolder,
                showModel = dto.showModel,
                showWebSearch = dto.showWebSearch,
                showOptimize = dto.showOptimize,
                showPlus = dto.showPlus
            )
        )
        inputBarSettingsRepository.webSearchEnabled = dto.webSearchEnabled
    }

    /**
     * 欢迎卡片 JSON 里的图片图标路径改写：备份里的 iconValue 是导出设备的绝对路径，
     * 导入到新设备后目录不同，需把目录前缀替换为当前 filesDir/welcome_icons（文件名保留，与还原后的文件一致）。
     */
    internal fun BackupManagerImpl.rewriteWelcomeEntriesIconPaths(jsonStr: String): String {
        val entries = runCatching {
            json.decodeFromString(ListSerializer(WelcomeEntry.serializer()), jsonStr)
        }.getOrNull() ?: return jsonStr
        val newBase = File(context.filesDir, BackupManagerImpl.WELCOME_ICON_DIR).absolutePath
        val rewritten = entries.map { entry ->
            if (entry.iconKind == WelcomeIconKind.IMAGE && entry.iconValue.isNotBlank()) {
                entry.copy(iconValue = "$newBase/${entry.iconValue.substringAfterLast('/')}")
            } else {
                entry
            }
        }
        return runCatching {
            json.encodeToString(ListSerializer(WelcomeEntry.serializer()), rewritten)
        }.getOrDefault(jsonStr)
    }

    /**
     * 还原单个工作区文件条目：`workspaces/<name>/<相对路径>`。
     * 仅处理勾选的工作区（[selectedWorkspaces] 非 null 时），且只允许写入内部工作区；本地无同名工作区时自动创建，
     * 避免新设备/重装后导入的工作区文件因找不到目标而丢失。
     */
    internal suspend fun BackupManagerImpl.restoreWorkspaceEntry(
        tar: TarArchiveInputStream,
        entryName: String,
        selectedWorkspaces: Set<String>?,
        restoreMapping: MutableMap<String, Workspace>
    ): RestoreStats {
        val segments = entryName.split("/", limit = 3)
        if (segments.size != 3) return RestoreStats()
        val wsName = segments[1]
        if (selectedWorkspaces != null && wsName !in selectedWorkspaces) return RestoreStats()

        val ws = resolveWorkspaceForRestore(wsName, restoreMapping) ?: return RestoreStats()

        val wsDir = File(ws.path)
        if (!isPathInsideWorkspace(wsDir, segments[2])) return RestoreStats()
        val target = File(wsDir, segments[2])
        target.parentFile?.mkdirs()
        FileOutputStream(target).use { out -> tar.copyTo(out) }
        FileLogger.i(BackupManagerImpl.TAG, "恢复工作区文件：${ws.name}/${segments[2]}")
        return RestoreStats(workspaceFiles = 1)
    }

    /**
     * 按备份中的工作区名解析到目标工作区：优先复用本轮导入已解析的映射，其次复用本地同名内部工作区，
     * 都不存在则自动创建一个空内部工作区。工作区文件条目与会话共用同一映射，保证两者落到同一个工作区。
     */
    internal suspend fun BackupManagerImpl.resolveWorkspaceForRestore(
        wsName: String,
        restoreMapping: MutableMap<String, Workspace>
    ): Workspace? {
        restoreMapping[wsName]?.let { return it }
        val reservedNames = restoreMapping.values.map { it.name }.toSet()
        val existing = workspaceRepository.workspaces.value.firstOrNull {
            it.name == wsName && it.type == WorkspaceType.INTERNAL && it.name !in reservedNames
        }
        val resolved = existing ?: run {
            val occupied = workspaceRepository.workspaces.value.map { it.name }.toSet() + reservedNames
            val targetName = WorkspaceRepository.uniqueName(wsName, occupied)
            workspaceRepository.createWorkspace(targetName) ?: return null
        }
        restoreMapping[wsName] = resolved
        FileLogger.i(BackupManagerImpl.TAG, "导入会话目标工作区：${resolved.name} -> ${resolved.path}")
        return resolved
    }

    /**
     * 解析某会话在备份中的原始工作区路径到目标设备的工作区：
     * 1. 现有工作区路径与备份一致（同设备重装场景，内部/外部本地都能对上）直接复用；
     * 2. 旧备份/未备份设置时，若该路径在设备上仍是可用目录，按外部工作区恢复，避免误建内部副本；
     * 3. 否则按路径末段当作工作区名，经 [resolveWorkspaceForRestore] 复用同名内部工作区或自动创建空工作区；
     * 4. 路径为空或解析失败（如无法创建）时兜底回当前工作区。
     */
    internal suspend fun BackupManagerImpl.resolveSessionWorkspace(
        backupWorkspacePath: String,
        restoreMapping: MutableMap<String, Workspace>
    ): String {
        if (backupWorkspacePath.isBlank()) return workspaceRepository.currentPath()
        val normalizedPath = backupWorkspacePath.trimEnd('/')
        workspaceRepository.workspaces.value
            .firstOrNull { it.path.trimEnd('/') == normalizedPath && it.name !in restoreMapping.keys }
            ?.let { return it.path }
        workspaceRepository.restoreExternalWorkspaceFromBackup(backupWorkspacePath)
            ?.let { return it.path }
        val name = normalizedPath.substringAfterLast('/')
        if (name.isEmpty()) return workspaceRepository.currentPath()
        return resolveWorkspaceForRestore(name, restoreMapping)?.path ?: workspaceRepository.currentPath()
    }

    /** 防路径穿越：工作区必须是本地目录，且相对路径规范化后仍位于其内。 */
    internal fun BackupManagerImpl.isPathInsideWorkspace(wsDir: File, relPath: String): Boolean {
        if (!wsDir.isDirectory) return false
        val root = wsDir.canonicalPath
        val target = File(wsDir, relPath).canonicalPath
        return target == root || target.startsWith(root + File.separator)
    }

    internal fun BackupManagerImpl.createTempFile(): File = File.createTempFile("backup", ".tmp", context.cacheDir)

    internal fun BackupManagerImpl.isLegacyUsageTable(content: String): Boolean {
        val lines = content.split('\n')
        if (lines.size != 7 || lines[0] != "| 项目 | 今日 | 累计 |" || lines[1] != "|---|---|---|") {
            return false
        }
        val labels = listOf("调用次数", "输入 tokens", "输出 tokens", "缓存命中 tokens", "预估费用")
        return labels.indices.all { index ->
            val line = lines[index + 2]
            line.startsWith("| ${labels[index]} | ") && line.endsWith(" |") &&
                line.count { it == '|' } == 4 && line.split('|').let { columns ->
                    columns[2].startsWith(" ") && columns[2].endsWith(" ") &&
                        columns[3].startsWith(" ") && columns[3].endsWith(" ")
                }
        }
    }
