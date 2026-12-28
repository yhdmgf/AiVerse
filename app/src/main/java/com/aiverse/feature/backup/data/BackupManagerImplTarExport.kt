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
import com.aiverse.feature.workspace.domain.FileReadTooLargeException
import com.aiverse.feature.workspace.domain.WORKTREES_DIR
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

// 从 BackupManagerImpl 拆出的扩展函数：tar 写出与备份采集

    /** 打开 tar 流：先按需解密到临时文件，再解压；调用方负责 [TarSource.close]。 */
    internal fun BackupManagerImpl.openTar(input: InputStream, pw: CharArray?): TarSource {
        if (pw == null) {
            FileLogger.i(BackupManagerImpl.TAG, "明文备份：直接解压 tar.gz")
            val p = BufferedInputStream(input)
            val gz = GzipCompressorInputStream(p)
            return TarSource(TarArchiveInputStream(gz), null)
        }
        FileLogger.i(BackupManagerImpl.TAG, "加密备份：先解密到临时文件")
        val temp = createTempFile()
        try {
            BufferedInputStream(input).use { src ->
                FileOutputStream(temp).buffered().use { dst -> BackupCrypto.decryptStream(src, dst, pw) }
            }
            val p = FileInputStream(temp).buffered()
            val gz = GzipCompressorInputStream(p)
            return TarSource(TarArchiveInputStream(gz), temp)
        } catch (e: Throwable) {
            temp.delete()
            throw e
        }
    }

    internal suspend fun BackupManagerImpl.writeTarGz(
        output: OutputStream,
        options: BackupOptions,
        pluginSections: List<PluginBackupArchiveService.Section>
    ) {
        val stream = object : FilterOutputStream(output) {
            override fun write(bytes: ByteArray, offset: Int, length: Int) {
                out.write(bytes, offset, length)
            }

            override fun close() {
                flush()
            }
        }
        stream.buffered().use { fos ->
            GzipCompressorOutputStream(fos).use { gz ->
                TarArchiveOutputStream(gz).use { tar ->
                    tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_GNU)
                    writeMetadataEntry(tar, buildMetadata(options))
                    if (options.providers) {
                        writeProviderScriptEntries(tar)
                    }
                    if (options.workspaceFiles) {
                        writeWorkspaceEntries(tar)
                    }
                    if (options.skills) {
                        writeSkillEntries(tar)
                    }
                    if (options.plugins) {
                        writePluginEntries(tar)
                    }
                    writePluginDataSections(tar, pluginSections)
                    if (options.appSettings) {
                        writeSettingsEntries(tar)
                    }
                    if (options.roles) {
                        writeJsonlFileEntry(tar, BackupManagerImpl.FILE_ROLES) { writer ->
                            roleDao.getAllOnce().forEach { writer.writeLine(json.encodeToString(RoleDto.serializer(), it.toDto())) }
                        }
                    }
                    if (options.customPrompts) {
                        writeCustomPromptEntries(tar)
                    }
                    if (options.mediaFiles) {
                        writeMediaEntries(tar)
                    }
                    if (options.gitCredentials) {
                        // git 凭据以 git-credential-store 原始格式入包（不走 KeystoreCipher），
                        // metadata.json 仍为首个条目，新条目只追加在其后。
                        val raw = credentialRepository.readRawCredentials()
                        if (raw.isNotBlank()) writeTarEntry(tar, BackupManagerImpl.FILE_GIT_CREDENTIALS, raw.toByteArray(Charsets.UTF_8))
                    }
                    if (options.chatHistory) {
                        writeJsonlFileEntry(tar, BackupManagerImpl.FILE_SESSIONS) { writer ->
                            var lastTs = 0L
                            var lastId = ""
                            while (true) {
                                val batch = chatSessionDao.getPageAfter(lastTs, lastId, BackupManagerImpl.PAGE_SIZE)
                                if (batch.isEmpty()) break
                                batch.forEach { writer.writeLine(json.encodeToString(ChatSessionDto.serializer(), it.toDto())) }
                                lastTs = batch.last().updatedAt
                                lastId = batch.last().id
                            }
                        }
                        writeJsonlFileEntry(tar, BackupManagerImpl.FILE_MESSAGES) { writer ->
                            var lastTs = 0L
                            var lastId = ""
                            while (true) {
                                val batch = agentMessageDao.getPageAfter(lastTs, lastId, BackupManagerImpl.PAGE_SIZE)
                                if (batch.isEmpty()) break
                                batch.forEach { writer.writeLine(json.encodeToString(AgentMessageDto.serializer(), it.toDto())) }
                                lastTs = batch.last().timestamp
                                lastId = batch.last().id
                            }
                        }
                        writeJsonlFileEntry(tar, BackupManagerImpl.FILE_TODOS) { writer ->
                            var lastTs = 0L
                            var lastId = ""
                            while (true) {
                                val batch = todoItemDao.getPageAfter(lastTs, lastId, BackupManagerImpl.PAGE_SIZE)
                                if (batch.isEmpty()) break
                                batch.forEach { writer.writeLine(json.encodeToString(TodoItemDto.serializer(), it.toDto())) }
                                lastTs = batch.last().createdAt
                                lastId = batch.last().id
                            }
                        }
                    }
                }
            }
        }
    }

    internal suspend fun BackupManagerImpl.buildMetadata(options: BackupOptions): BackupMetadata = BackupMetadata(
        schemaVersion = currentSchemaVersion(),
        appVersion = appVersionName(),
        createdAt = System.currentTimeMillis(),
        providers = if (options.providers) aiProviderDao.getAllProvidersOnce().map { it.toDto() } else emptyList(),
        remoteConnections = if (options.remoteConnections) remoteConnectionDao.getAllConnectionsOnce().map { it.toDto() } else emptyList(),
        remoteMounts = if (options.remoteConnections) remoteConnectionDao.getAllMountsOnce().map { it.toDto() } else emptyList(),
        mcpServers = if (options.mcpServers) mcpConfigRepository.getGlobalServers() else emptyList(),
        globalPermissionRules = if (options.permissionRules) permissionRulesRepository.getGlobalRulesOnce() else emptyList(),
        themeMode = if (options.appSettings) themeSettingsRepository.snapshot() else null,
        themePresetId = if (options.appSettings) themeSettingsRepository.presetSnapshot() else null,
        dynamicColorEnabled = if (options.appSettings) themeSettingsRepository.dynamicColorSnapshot() else false,
        chatFontSizeSp = if (options.appSettings) appearanceSettingsRepository.chatFontSizeSnapshot() else null,
        inputFontSizeSp = if (options.appSettings) appearanceSettingsRepository.inputFontSizeSnapshot() else null,
        uiFontScale = if (options.appSettings) appearanceSettingsRepository.uiFontScaleSnapshot() else null,
        uiDensity = if (options.appSettings) appearanceSettingsRepository.uiDensitySnapshot() else null,
        uiFontPath = if (options.appSettings) appearanceSettingsRepository.uiFontPathSnapshot() else null,
        codeFontSizeSp = if (options.appSettings) appearanceSettingsRepository.codeFontSizeSnapshot() else 13,
        codeWrapEnabled = if (options.appSettings) appearanceSettingsRepository.codeWrapSnapshot() else false,
        codeAutoFoldEnabled = if (options.appSettings) appearanceSettingsRepository.codeAutoFoldSnapshot() else true,
        codeShowLineNumber = if (options.appSettings) appearanceSettingsRepository.codeShowLineNumberSnapshot() else true,
        userBubbleOpacity = if (options.appSettings) appearanceSettingsRepository.userBubbleOpacitySnapshot() else 100,
        assistantBubbleOpacity = if (options.appSettings) appearanceSettingsRepository.assistantBubbleOpacitySnapshot() else 100,
        chatPanelOpacity = if (options.appSettings) appearanceSettingsRepository.chatPanelOpacitySnapshot() else 100,
        keepaliveEnabled = if (options.appSettings) keepaliveSettingsRepository.snapshot() else false,
        liveNotificationEnabled = if (options.appSettings) liveNotificationSettingsRepository.snapshot() else false,
        approvalNotificationEnabled = if (options.appSettings) approvalNotificationSettingsRepository.snapshot() else false,
        screenOnEnabled = if (options.appSettings) screenOnSettingsRepository.snapshot() else false,
        agentSoundEnabled = if (options.appSettings) agentSoundSettingsRepository.snapshot() else false,
        autoRemoveStaleModels = if (options.appSettings) generalSettingsRepository.autoRemoveStaleModelsSnapshot() else true,
        startupSessionMode = if (options.appSettings) generalSettingsRepository.startupSessionModeSnapshot() else null,
        defaultSessionMode = if (options.appSettings) generalSettingsRepository.defaultSessionModeSnapshot() else null,
        firstByteTimeoutSec = if (options.appSettings) generalSettingsRepository.firstByteTimeoutSecSnapshot() else 300,
        streamIdleTimeoutSec = if (options.appSettings) generalSettingsRepository.streamIdleTimeoutSecSnapshot() else 0,
        maxNetworkRetries = if (options.appSettings) generalSettingsRepository.maxNetworkRetriesSnapshot() else 6,
        retryBaseDelayMs = if (options.appSettings) generalSettingsRepository.retryBaseDelayMsSnapshot() else 500,
        retryMaxDelayMs = if (options.appSettings) generalSettingsRepository.retryMaxDelayMsSnapshot() else 10_000,
        subAgentMaxRunning = if (options.appSettings) generalSettingsRepository.maxSubagentRunningSnapshot()
            else GeneralSettingsRepository.DEFAULT_MAX_SUBAGENT_RUNNING,
        enterToSend = if (options.appSettings) generalSettingsRepository.enterToSendSnapshot() else false,
        compactionThresholdPercent = if (options.appSettings) generalSettingsRepository.compactionThresholdPercentSnapshot() else 90,
        sendFileMaxSizeMb = if (options.appSettings) generalSettingsRepository.sendFileMaxSizeMbSnapshot() else 100,
        deleteExternalWorkspaceSessions = if (options.appSettings) generalSettingsRepository.deleteExternalWorkspaceSessionsSnapshot() else false,
        mcpLazyTools = if (options.appSettings) generalSettingsRepository.mcpLazyToolsSnapshot() else false,
        mcpRequestTimeoutSec = if (options.appSettings) generalSettingsRepository.mcpRequestTimeoutSecSnapshot() else 60,
        logLevel = if (options.appSettings) logSettingsRepository.snapshot() else null,
        visionProviderId = if (options.appSettings) visionModelSettingsRepository.getVisionProviderId() else "",
        visionModel = if (options.appSettings) visionModelSettingsRepository.getVisionModel() else "",
        compactionProviderId = if (options.appSettings) compactionModelSettingsRepository.getCompactionProviderId() else "",
        compactionModel = if (options.appSettings) compactionModelSettingsRepository.getCompactionModel() else "",
        optimizeProviderId = if (options.appSettings) optimizeInputModelSettingsRepository.getOptimizeInputProviderId() else "",
        optimizeModel = if (options.appSettings) optimizeInputModelSettingsRepository.getOptimizeInputModel() else "",
        syncSettings = if (options.appSettings) syncSettingsRepository.snapshot() else null,
        welcomeEntriesJson = if (options.appSettings) welcomeEntriesRepository.entriesJsonSnapshot() else null,
        defaultModelProviderId = if (options.appSettings) defaultModelSettingsRepository.getDefaultProviderId() else "",
        defaultModel = if (options.appSettings) defaultModelSettingsRepository.getDefaultModel() else "",
        languageTag = if (options.appSettings) languageSettingsRepository.snapshot() else null,
        inputBarPrefsJson = if (options.appSettings) encodeInputBarPrefs() else null,
        backgroundImagePath = if (options.appSettings) backgroundSettingsRepository.imagePathFlow.first() else null,
        workspaces = if (options.workspaceFiles) collectWorkspaceMetas() else emptyList(),
        memories = if (options.memories) collectMemories() else emptyList(),
        favorites = if (options.favorites) favoriteRepository.getAllOnce().map { it.toDto() } else emptyList(),
        skills = if (options.skills) collectSkillMetas() else emptyList(),
        plugins = if (options.plugins) collectPluginMetas() else emptyList(),
        pluginDataSections = true,
        customPromptFileCount = if (options.customPrompts) collectCustomPromptFileCount() else 0,
        mediaFileCount = if (options.mediaFiles) collectMediaFileCount() else 0,
        includesAppSettings = options.appSettings
    )

    /** 收集全部记忆：全局 + 各工作区项目级（本地/远程工作区均可，远程经项目键映射到本地目录）。 */
    internal fun BackupManagerImpl.collectMemories(): List<MemoryDto> {
        val result = mutableListOf<MemoryDto>()
        memoryRepository.listGlobalMemories().forEach { m ->
            result += MemoryDto(m.name, m.description, m.content, MemoryScope.GLOBAL.name)
        }
        val seenRoots = mutableSetOf<String>()
        workspaceRepository.workspaces.value.forEach { ws ->
            if (!seenRoots.add(ws.path)) return@forEach
            memoryRepository.listProjectMemories(ws.path).forEach { m ->
                result += MemoryDto(m.name, m.description, m.content, MemoryScope.PROJECT.name, ws.path)
            }
        }
        return result
    }

    internal fun BackupManagerImpl.writeMetadataEntry(tar: TarArchiveOutputStream, metadata: BackupMetadata) {
        val content = json.encodeToString(BackupMetadata.serializer(), metadata).toByteArray(Charsets.UTF_8)
        writeTarEntry(tar, BackupManagerImpl.FILE_METADATA, content)
    }

    internal fun BackupManagerImpl.writeTarEntry(tar: TarArchiveOutputStream, name: String, content: ByteArray) {
        val entry = TarArchiveEntry(name).apply { size = content.size.toLong() }
        tar.putArchiveEntry(entry)
        tar.write(content)
        tar.closeArchiveEntry()
    }

    /**
     * 先将 jsonl 写入一个临时文件，获取确切的 [File.length] 设置 TarArchiveEntry.size，
     * 然后流式拷入 TarArchiveOutputStream，避免在 Header 中 size 设为 0 导致写入越界异常。
     */
    internal suspend fun BackupManagerImpl.writeJsonlFileEntry(
        tar: TarArchiveOutputStream,
        entryName: String,
        block: suspend (JsonlWriter) -> Unit
    ) {
        val tmp = createTempFile()
        try {
            FileOutputStream(tmp).use { fos ->
                val writer = JsonlWriter(fos)
                block(writer)
                writer.flush()
            }
            val entry = TarArchiveEntry(entryName).apply { size = tmp.length() }
            tar.putArchiveEntry(entry)
            FileInputStream(tmp).use { fis -> fis.copyTo(tar) }
            tar.closeArchiveEntry()
        } finally {
            tmp.delete()
        }
    }

    /**
     * 把供应商配置里的 dashboardScriptPath 解析成 `~/.aiverse/scripts` 下的真实文件。
     * 解析规则与 `ProviderDashboardRunner` 保持一致：支持纯文件名、`scripts/`、`.aiverse/scripts/`、
     * `~/...` 和绝对路径；绝对路径必须落在 `.aiverse/scripts` 下。工作区等外部路径不重复打包，
     * 交给工作区文件备份处理。
     */
    internal fun BackupManagerImpl.resolveReferencedProviderScript(rawPath: String): File? {
        val raw = rawPath.trim()
        if (raw.isBlank()) return null
        val relative = when {
            raw.startsWith("~/.aiverse/scripts/") -> raw.removePrefix("~/.aiverse/scripts/")
            raw.startsWith(".aiverse/scripts/") -> raw.removePrefix(".aiverse/scripts/")
            raw.startsWith("scripts/") -> raw.removePrefix("scripts/")
            raw.startsWith("/") -> raw.substringAfter("/.aiverse/scripts/", "")
            else -> raw
        }
        if (relative.isBlank()) return null
        val scriptsRoot = providerScriptsDir.canonicalFile
        val script = File(scriptsRoot, relative).canonicalFile
        // 防路径穿越：解析后必须仍在 ~/.aiverse/scripts 内，且必须是真实存在的文件。
        if (!script.path.startsWith(scriptsRoot.path + File.separator)) return null
        if (!script.isFile || script.length() == 0L) return null
        return script
    }

    /** 第二遍：只把被供应商配置引用的脚本写入 tar，未引用的脚本不打包。 */
    internal suspend fun BackupManagerImpl.writeProviderScriptEntries(tar: TarArchiveOutputStream) {
        val scriptsRoot = providerScriptsDir.canonicalFile
        aiProviderDao.getAllProvidersOnce()
            .mapNotNull { resolveReferencedProviderScript(it.dashboardScriptPath) }
            .distinctBy { it.canonicalPath }
            .forEach { file ->
                val rel = file.relativeTo(scriptsRoot).invariantSeparatorsPath
                writeTarFileEntry(tar, "${BackupManagerImpl.PROVIDER_SCRIPT_PREFIX}$rel", file)
            }
    }

    internal fun BackupManagerImpl.restoreProviderScriptEntry(tar: TarArchiveInputStream, name: String): Boolean {
        val relative = name.removePrefix(BackupManagerImpl.PROVIDER_SCRIPT_PREFIX)
        if (relative.isBlank()) return false
        val scriptsRoot = providerScriptsDir.canonicalFile
        val target = File(scriptsRoot, relative).canonicalFile
        if (!target.path.startsWith(scriptsRoot.path + File.separator)) return false
        target.parentFile?.mkdirs()
        FileOutputStream(target).use { out -> tar.copyTo(out) }
        return true
    }

    /** 仅备份内部本地工作区；外部本地工作区是用户设备上的目录，不属于 App 私有数据，不纳入备份。工作树随主工作区统一备份，不单独导出。 */
    internal fun BackupManagerImpl.backupLocalWorkspaces(): List<Workspace> =
        workspaceRepository.workspaces.value.filter {
            it.type != WorkspaceType.EXTERNAL_LOCAL && it.worktreeParentPath == null
        }

    /** 第一遍：统计每个本地工作区将备份的文件数（写 metadata 用），并带上显示名别名供还原恢复。 */
    internal fun BackupManagerImpl.collectWorkspaceMetas(): List<WorkspaceBackupMeta> =
        backupLocalWorkspaces().mapNotNull { ws ->
            var count = 0
            walkWorkspaceFiles(ws) { _, _ -> count++ }
            if (count > 0) WorkspaceBackupMeta(ws.name, count, ws.displayName) else null
        }

    /** 第二遍：把各本地工作区文件写入 tar（`workspaces/<name>/<相对路径>`）。 */
    internal fun BackupManagerImpl.writeWorkspaceEntries(tar: TarArchiveOutputStream) {
        backupLocalWorkspaces().forEach { ws ->
            walkWorkspaceFiles(ws) { file, parts ->
                writeTarFileEntry(tar, "workspaces/${ws.name}/${parts.joinToString("/")}", file)
            }
        }
    }

    /** 第一遍：统计每个技能的目录文件数（写 metadata 用）。 */
    internal fun BackupManagerImpl.collectSkillMetas(): List<SkillBackupMeta> =
        skillRepository.exportAllSkills().map { SkillBackupMeta(it.name, it.scope.name, it.files.size) }

    /** 第二遍：把各技能目录文件写入 tar（`skills/<scope>/<name>/<相对路径>`）。 */
    internal fun BackupManagerImpl.writeSkillEntries(tar: TarArchiveOutputStream) {
        skillRepository.exportAllSkills().forEach { bundle ->
            bundle.files.forEach { (rel, bytes) ->
                writeTarEntry(tar, "${BackupManagerImpl.SKILL_PREFIX}${bundle.scope.name}/${bundle.name}/$rel", bytes)
            }
        }
    }

    /** 第一遍：统计每个已安装插件的文件数（写 metadata 用）。 */
    internal fun BackupManagerImpl.collectPluginMetas(): List<PluginBackupMeta> =
        pluginManager.installedPlugins().mapNotNull { plugin ->
            val manifest = plugin.manifest ?: return@mapNotNull null
            val count = pluginManager.collectPluginFiles(plugin.id).size
            if (count > 0) PluginBackupMeta(plugin.id, manifest.name.resolve(Locale.getDefault().toLanguageTag()), count) else null
        }

    /** 第二遍：把各插件目录文件写入 tar（`plugins/<id>/<相对路径>`，zip 内 plugin.json 在插件根）。 */
    internal fun BackupManagerImpl.writePluginEntries(tar: TarArchiveOutputStream) {
        pluginManager.installedPlugins().forEach { plugin ->
            pluginManager.collectPluginFiles(plugin.id).forEach { (rel, bytes) ->
                writeTarEntry(tar, "${BackupManagerImpl.PLUGIN_FILE_PREFIX}${plugin.id}/$rel", bytes)
            }
        }
    }

    /** 把插件通过 backup.export.before 写入暂存目录的数据打包为 `plugins/<id>/…` 区段。 */
    internal fun BackupManagerImpl.writePluginDataSections(
        tar: TarArchiveOutputStream,
        sections: List<PluginBackupArchiveService.Section>
    ) {
        sections.forEach { section ->
            var total = 0L
            for (relative in pluginArchive.listExportFiles(section)) {
                if (!pluginArchive.isValidSectionPath(relative)) continue
                val remaining = BackupManagerImpl.MAX_PLUGIN_TOTAL_BYTES - total
                if (remaining <= 0L) break
                val limit = minOf(BackupManagerImpl.MAX_PLUGIN_FILE_BYTES, remaining)
                val bytes = try {
                    pluginArchive.readExportFile(section, relative, limit)
                } catch (e: FileReadTooLargeException) {
                    FileLogger.w(BackupManagerImpl.TAG, "跳过超过读取上限的插件数据文件: ${section.pluginId}/$relative (${limit}B)")
                    continue
                } catch (e: Exception) {
                    FileLogger.w(BackupManagerImpl.TAG, "读取插件数据文件失败: ${section.pluginId}/$relative", e)
                    continue
                }
                writeTarEntry(tar, "${BackupManagerImpl.PLUGIN_PREFIX}${section.pluginId}/$relative", bytes)
                total += bytes.size
            }
        }
    }

    /**
     * 设置类数据整体入包，而不是逐项抄字段：
     * `settings/datastore/<name>`、`settings/shared_prefs/<name>`、`settings/plugin-registry.json`、
     * `settings/plugin-data/<id>/<相对路径>`。以后新增设置项自动被覆盖，不用再补备份范围。
     */
    internal fun BackupManagerImpl.writeSettingsEntries(tar: TarArchiveOutputStream) {
        fun writeFlat(dir: File, prefix: String) {
            if (!dir.isDirectory) return
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.length() > 0) {
                    writeTarEntry(tar, "$prefix${file.name}", file.readBytes())
                }
            }
        }
        writeFlat(datastoreDir, BackupManagerImpl.SETTINGS_DATASTORE_PREFIX)
        writeFlat(sharedPrefsDir, BackupManagerImpl.SETTINGS_SHARED_PREFS_PREFIX)
        val registry = File(context.filesDir, BackupManagerImpl.PLUGIN_REGISTRY_FILE)
        if (registry.isFile && registry.length() > 0) {
            writeTarEntry(tar, BackupManagerImpl.SETTINGS_PLUGIN_REGISTRY, registry.readBytes())
        }
        val pluginData = pluginDataDir
        if (pluginData.isDirectory) {
            walkDirectory(pluginData) { file, relParts ->
                writeTarEntry(
                    tar,
                    "${BackupManagerImpl.SETTINGS_PLUGIN_DATA_PREFIX}${relParts.joinToString("/")}",
                    file.readBytes()
                )
            }
        }
    }

    /** 单个设置文���落回本机；导入完成需提示用户重启，DataStore 实例才会重新读盘。 */
    internal suspend fun BackupManagerImpl.restoreSettingsEntry(tar: TarArchiveInputStream, name: String): Boolean {
        val base: File
        val rel: String
        when {
            name.startsWith(BackupManagerImpl.SETTINGS_DATASTORE_PREFIX) -> {
                base = datastoreDir
                rel = name.removePrefix(BackupManagerImpl.SETTINGS_DATASTORE_PREFIX)
            }
            name.startsWith(BackupManagerImpl.SETTINGS_SHARED_PREFS_PREFIX) -> {
                base = sharedPrefsDir
                rel = name.removePrefix(BackupManagerImpl.SETTINGS_SHARED_PREFS_PREFIX)
            }
            name.startsWith(BackupManagerImpl.SETTINGS_PLUGIN_DATA_PREFIX) -> {
                base = pluginDataDir
                rel = name.removePrefix(BackupManagerImpl.SETTINGS_PLUGIN_DATA_PREFIX)
            }
            name == BackupManagerImpl.SETTINGS_PLUGIN_REGISTRY -> {
                base = context.filesDir
                rel = BackupManagerImpl.PLUGIN_REGISTRY_FILE
            }
            else -> return false
        }
        // 备份是外部文件，落盘前确认目标没有跳出既定目录。
        val root = base.canonicalFile
        val target = File(root, rel).canonicalFile
        if (!target.path.startsWith(root.path + File.separator)) {
            FileLogger.w(BackupManagerImpl.TAG, "跳过越界的设置条目：$name")
            return false
        }
        val bytes = tar.readBytes()
        if (name == "${BackupManagerImpl.SETTINGS_DATASTORE_PREFIX}workspace_prefs.preferences_pb" &&
            workspaceRepository.restoreWorkspacePrefsFromBackup(bytes)
        ) {
            FileLogger.i(BackupManagerImpl.TAG, "已直接恢复工作区偏好：$name")
            return true
        }
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        return true
    }

    /** 第一遍：统计 prompts.custom 目录下将备份的文件数（写 metadata 用）。 */
    internal fun BackupManagerImpl.collectCustomPromptFileCount(): Int {
        var count = 0
        walkDirectory(promptsCustomDir) { _, _ -> count++ }
        return count
    }

    /** 第二遍：把 prompts.custom 目录文件写入 tar（`customPrompts/<相对路径>`）。 */
    internal fun BackupManagerImpl.writeCustomPromptEntries(tar: TarArchiveOutputStream) {
        walkDirectory(promptsCustomDir) { file, parts ->
            writeTarFileEntry(tar, "${BackupManagerImpl.CUSTOM_PROMPT_PREFIX}${parts.joinToString("/")}", file)
        }
    }

    /** 第一遍：统计图标/背景图目录文件数（写 metadata 用）。 */
    internal fun BackupManagerImpl.collectMediaFileCount(): Int {
        var count = 0
        walkDirectory(welcomeIconsDir) { _, _ -> count++ }
        walkDirectory(backgroundsDir) { _, _ -> count++ }
        return count
    }

    /** 第二遍：把图标/背景图文件写入 tar（`media/welcome_icons/<name>`、`media/backgrounds/<name>`）。 */
    internal fun BackupManagerImpl.writeMediaEntries(tar: TarArchiveOutputStream) {
        walkDirectory(welcomeIconsDir) { file, parts ->
            writeTarFileEntry(tar, "${BackupManagerImpl.MEDIA_PREFIX}${BackupManagerImpl.WELCOME_ICON_DIR}/${parts.joinToString("/")}", file)
        }
        walkDirectory(backgroundsDir) { file, parts ->
            writeTarFileEntry(tar, "${BackupManagerImpl.MEDIA_PREFIX}${BackupManagerImpl.BACKGROUND_DIR}/${parts.joinToString("/")}", file)
        }
    }

    /** 递归遍历目录文件（符号链接跳过，防循环），按相对路径回调。 */
    internal fun BackupManagerImpl.walkDirectory(dir: File, onFile: (File, List<String>) -> Unit) {
        if (!dir.isDirectory) return
        fun walk(current: File, relParts: List<String>) {
            current.listFiles()?.forEach { f ->
                if (java.nio.file.Files.isSymbolicLink(f.toPath())) return@forEach
                val parts = relParts + f.name
                if (f.isDirectory) walk(f, parts) else onFile(f, parts)
            }
        }
        walk(dir, emptyList())
    }

    /**
     * 递归遍历本地工作区，按「.gitignore（锚定）+ 同步忽略清单」排除文件；
     * `.git` 目录强制包含（其内部不参与忽略判断）；符号链接跳过（防循环）。
     */
    internal fun BackupManagerImpl.walkWorkspaceFiles(
        workspace: Workspace,
        onFile: (File, List<String>) -> Unit
    ) {
        val root = File(workspace.path)
        if (!root.isDirectory) return  // 远程工作区或不存在：本地无文件可备份
        val customIgnores = syncSettingsRepository.ignoredPatterns.value
            .split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val gitignorePatterns = parseGitIgnore(File(root, ".gitignore"))

        fun walk(dir: File, relParts: List<String>) {
            dir.listFiles()?.forEach { f ->
                val parts = relParts + f.name
                if (java.nio.file.Files.isSymbolicLink(f.toPath())) return@forEach
                // 工作树目录随主工作区整棵备份会重复计数且 git 元数据与 .git 记录不匹配，跳过。
                if (relParts.isEmpty() && f.isDirectory && f.name == WORKTREES_DIR) return@forEach
                if (parts.first() != ".git" &&
                    (customIgnores.any { it in parts } ||
                        GitIgnoreMatcher.isIgnored(gitignorePatterns, parts, anchored = true))
                ) {
                    return@forEach
                }
                if (f.isDirectory) walk(f, parts) else onFile(f, parts)
            }
        }
        walk(root, emptyList())
    }

    /** 解析工作区根 .gitignore：去空行/注释/结尾斜杠。 */
    internal fun BackupManagerImpl.parseGitIgnore(file: File): List<String> =
        if (!file.isFile) emptyList()
        else file.readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.trim().removeSuffix("/") }

    internal fun BackupManagerImpl.writeTarFileEntry(tar: TarArchiveOutputStream, name: String, file: File) {
        val entry = TarArchiveEntry(name).apply { size = file.length() }
        tar.putArchiveEntry(entry)
        FileInputStream(file).use { it.copyTo(tar) }
        tar.closeArchiveEntry()
    }
