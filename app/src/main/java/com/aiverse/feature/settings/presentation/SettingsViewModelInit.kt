package com.aiverse.feature.settings.presentation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aiverse.core.net.AppProxy
import com.aiverse.core.theme.ChatBubbleStyle
import com.aiverse.core.theme.FileNameDisplay
import com.aiverse.core.theme.FileTreeDisplayPrefs
import com.aiverse.core.theme.FileTreeIndentDensity
import com.aiverse.core.theme.ThemePackage
import com.aiverse.core.theme.UIDensity
import com.aiverse.core.util.ApkInstaller
import com.aiverse.core.util.AILogger
import com.aiverse.core.util.FileLogger
import com.aiverse.core.util.LogLevel
import com.aiverse.core.util.buildZip
import com.aiverse.feature.agent.data.local.dao.ChatSessionDao
import com.aiverse.feature.agent.data.local.dao.LlmCallRecordDao
import com.aiverse.feature.agent.data.local.dao.RecentCallRecord
import com.aiverse.feature.agent.data.local.entity.LlmCallRecordEntity
import com.aiverse.feature.agent.domain.container.ConnectionState
import com.aiverse.feature.agent.domain.container.ContainerImageCatalog
import com.aiverse.feature.agent.domain.container.ContainerImageEntry
import com.aiverse.feature.agent.domain.container.ContainerInstaller
import com.aiverse.feature.agent.domain.container.ContainerOsDetector
import com.aiverse.feature.agent.domain.container.ContainerProfile
import com.aiverse.feature.agent.domain.container.RemoteSshConnection
import com.aiverse.feature.agent.domain.container.RootfsSource
import com.aiverse.feature.agent.domain.container.displayLabel
import com.aiverse.feature.agent.domain.provider.ProviderRequestConcurrencyLimiter
import com.aiverse.feature.agent.domain.mcp.McpConfigRepository
import com.aiverse.feature.agent.domain.mcp.McpManager
import com.aiverse.feature.agent.domain.mcp.McpScope
import com.aiverse.feature.agent.domain.mcp.McpServerConfig
import com.aiverse.feature.agent.domain.mcp.McpServerEntry
import com.aiverse.feature.agent.domain.mcp.McpServerStatus
import com.aiverse.feature.agent.domain.mcp.McpToolDescriptor
import com.aiverse.feature.agent.domain.mcp.auth.McpOAuthCancelledException
import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.agent.domain.permission.PermissionRule
import com.aiverse.feature.agent.domain.permission.PermissionRulesRepository
import com.aiverse.feature.agent.domain.skill.GithubRepoRef
import com.aiverse.feature.agent.domain.skill.SkillConfigRepository
import com.aiverse.feature.agent.domain.skill.SkillForm
import com.aiverse.feature.agent.domain.skill.SkillImportError
import com.aiverse.feature.agent.domain.skill.SkillImportReport
import com.aiverse.feature.agent.domain.skill.SkillRepository
import com.aiverse.feature.agent.domain.skill.SkillSaveError
import com.aiverse.feature.agent.domain.skill.SkillScope
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionConfigRepository
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionForm
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionRepository
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionScope
import com.aiverse.feature.agent.domain.subagent.AgentSaveError
import com.aiverse.feature.agent.domain.subagent.InjectPart
import com.aiverse.feature.agent.domain.subagent.SubagentModelTier
import com.aiverse.feature.agent.domain.subagent.SubagentTierSelection
import com.aiverse.feature.agent.domain.tool.ToolRegistry
import com.aiverse.feature.settings.data.remote.ModelApiService
import com.aiverse.feature.settings.data.remote.ContainerImageDownloader
import com.aiverse.feature.settings.data.remote.ContainerImageVersionProbe
import com.aiverse.feature.settings.data.remote.ModelMetadataService
import com.aiverse.feature.settings.data.remote.ModelTestResult
import com.aiverse.feature.settings.data.remote.ApkDownloadResult
import com.aiverse.feature.settings.data.remote.ApkDownloader
import com.aiverse.feature.settings.data.remote.ApkVerifier
import com.aiverse.feature.settings.data.remote.ApkVerifyResult
import com.aiverse.feature.settings.data.remote.BalanceFetcher
import com.aiverse.feature.settings.data.remote.UpdateAsset
import com.aiverse.feature.settings.data.remote.UpdateCheckResult
import com.aiverse.feature.settings.data.remote.UpdateCheckService
import com.aiverse.feature.settings.data.repository.UpdateCheckSettingsRepository
import com.aiverse.feature.settings.data.repository.InputBarPrefs
import com.aiverse.feature.settings.data.repository.InputBarSettingsRepository
import com.aiverse.feature.settings.data.repository.WelcomeEntriesRepository
import com.aiverse.feature.settings.data.repository.BalanceSettingsRepository
import com.aiverse.feature.settings.data.repository.UpdateChannel
import dagger.hilt.android.qualifiers.ApplicationContext
import com.aiverse.feature.settings.data.repository.AppThemeMode
import com.aiverse.feature.settings.data.repository.AppearanceConfiguration
import com.aiverse.feature.settings.data.repository.ThemePackRepository
import com.aiverse.feature.settings.data.repository.ThemePackSelection
import com.aiverse.core.theme.ThemePackSlot
import com.aiverse.core.theme.PreparedThemePack
import com.aiverse.feature.plugins.domain.PluginManager
import com.aiverse.feature.plugins.domain.newmodel.PluginTheme
import com.aiverse.feature.settings.data.repository.ContainerSettingsRepository
import com.aiverse.feature.settings.data.repository.DownloadedImageRecord
import com.aiverse.feature.settings.data.repository.effectiveVersion
import com.aiverse.feature.settings.data.repository.ExecutionMode
import com.aiverse.feature.settings.data.repository.CompactionModelSettingsRepository
import com.aiverse.feature.settings.data.repository.OptimizeInputModelSettingsRepository
import com.aiverse.feature.settings.data.repository.DefaultModelSettingsRepository
import com.aiverse.feature.settings.data.repository.TitleModelSettingsRepository
import com.aiverse.feature.settings.data.repository.SubagentTierSettingsRepository
import com.aiverse.feature.settings.data.repository.ExecutionModeHolder
import com.aiverse.feature.settings.data.repository.ExecutionModeRepository
import com.aiverse.feature.settings.data.repository.GeneralSettingsRepository
import com.aiverse.feature.settings.data.repository.AgentSoundSettingsRepository
import com.aiverse.feature.settings.data.repository.AppearanceSettingsRepository
import com.aiverse.feature.settings.data.repository.SkillInstallSettingsRepository
import com.aiverse.feature.settings.data.repository.KeepaliveSettingsRepository
import com.aiverse.feature.settings.data.repository.LiveNotificationSettingsRepository
import com.aiverse.feature.settings.data.repository.ApprovalNotificationSettingsRepository
import com.aiverse.feature.settings.data.repository.LanguageSettingsRepository
import com.aiverse.feature.settings.data.repository.LogSettingsRepository
import com.aiverse.feature.settings.data.repository.ProxyConfig
import com.aiverse.feature.settings.data.repository.ProxySettingsRepository
import com.aiverse.feature.settings.data.repository.ScreenOnSettingsRepository
import com.aiverse.feature.settings.data.repository.StartupSessionMode
import com.aiverse.feature.settings.domain.model.DefaultSessionMode
import com.aiverse.feature.settings.data.repository.ThemePackageManager
import com.aiverse.feature.settings.data.repository.ThemeSettingsRepository
import com.aiverse.feature.settings.data.repository.ToolSafetySettingsRepository
import com.aiverse.feature.settings.data.repository.BackgroundMode
import com.aiverse.feature.settings.data.repository.BackgroundSettingsRepository
import com.aiverse.feature.settings.data.repository.ImageGenModelSettingsRepository
import com.aiverse.feature.settings.data.repository.VisionModelSettingsRepository
import com.aiverse.feature.workspace.domain.RemoteAgentConfigIdentityChangedException
import com.aiverse.feature.workspace.domain.model.RemoteConnection
import com.aiverse.feature.workspace.domain.repository.RemoteRepository
import com.aiverse.feature.settings.domain.model.AIProviderConfig
import com.aiverse.feature.settings.domain.model.BalanceConfig
import com.aiverse.feature.settings.domain.model.DashboardContext
import com.aiverse.feature.settings.domain.model.ModelMetadata
import com.aiverse.feature.settings.domain.model.modelMetadataKey
import com.aiverse.feature.settings.domain.model.ProviderDashboardResult
import com.aiverse.feature.settings.domain.model.ProviderDashboardState
import com.aiverse.feature.settings.domain.service.ModelCostCalculator
import com.aiverse.feature.settings.domain.service.ProviderDashboardRunner
import com.aiverse.feature.settings.domain.model.ProviderType
import com.aiverse.feature.settings.domain.model.ProxyType
import com.aiverse.feature.settings.domain.model.WelcomeEntry
import com.aiverse.R
import com.aiverse.feature.settings.domain.repository.AIProviderRepository
import com.aiverse.feature.terminal.data.repository.TerminalSettings
import com.aiverse.feature.terminal.data.repository.TerminalSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import javax.inject.Inject
import com.aiverse.feature.settings.data.auth.SubscriptionAuthManager
import com.aiverse.feature.settings.data.auth.SubscriptionLoginState
import com.aiverse.feature.settings.data.auth.SubscriptionLoginStatus
import com.aiverse.feature.settings.domain.model.defaultSubscriptionBaseUrl
import kotlinx.coroutines.CancellationException

// 从 SettingsViewModel 拆出的扩展函数：初始化（原 init 块）
internal fun SettingsViewModel.initializeSettings() {
        // 先同步拿本地目录（内存 → 磁盘缓存 → 内置 assets），保证首帧就有列表、断网也不为空
        containerImageCatalog.load()
        // 目录快照变化时同步刷新列表与源选项：启动预热从仓库拉到最新版本号后会在这里反映出来
        viewModelScope.launch {
            containerImageCatalog.catalog.collect { data ->
                _imageCatalog.value = data.images
                _imageSourceOptions.value = data.sources.keys.toList()
                // 仅在当前选中源已不存在时才回退（否则会把用户刚切的源重置掉）
                if (_selectedImageSource.value !in data.sources) {
                    _selectedImageSource.value = data.sources.keys.firstOrNull { it == "official" }
                        ?: data.sources.keys.firstOrNull() ?: "official"
                }
            }
        }
        // 已下载/已安装记录跨重启保留
        viewModelScope.launch {
            containerSettingsRepository.downloadedImagesFlow.collect { records ->
                _downloadedImages.value = records.associateBy { it.entryId }
            }
        }
        // 当前源下不可用的镜像集合（源切换后自动更新）
        viewModelScope.launch {
            combine(_imageCatalog, _selectedImageSource) { entries, sourceId ->
                entries.filter { containerImageCatalog.urlFor(it, sourceId, ContainerImageCatalog.CURRENT_ABI) == null }
                    .map { it.id }.toSet()
            }.collect { _sourceUnavailableIds.value = it }
        }
        // 精确版本探测：Debian 之类的条目内置值只有主版本，而 rootfs 内容随上游滚动，
        // 故按「当前源 + 当前架构」读版本文件补上补丁号。失败静默保留内置版本；
        // 切源后重探（版本文件 URL 随源变化），collectLatest 顺带取消上一轮未完成的探测。
        viewModelScope.launch {
            combine(_imageCatalog, _selectedImageSource) { entries, sourceId -> entries to sourceId }
                .collectLatest { (entries, sourceId) ->
                    _imageVersions.value = entries.mapNotNull { entry ->
                        val url = containerImageCatalog.versionUrlFor(
                            entry, sourceId, ContainerImageCatalog.CURRENT_ABI
                        ) ?: return@mapNotNull null
                        containerImageVersionProbe.probe(url)?.let { entry.id to it }
                    }.toMap()
                }
        }
        // 公告按「内容哈希比对」判断是否弹出：首次（无哈希）或内容更新（哈希不一致）即弹。
        viewModelScope.launch {
            combine(_languageTag, containerSettingsRepository.announcementShownHashFlow) { tag, storedHash ->
                val text = loadContainerAnnouncement(context, tag)
                _containerAnnouncementText.value = text
                _containerAnnouncementOutdated.value = storedHash != sha256(text)
            }.collect {}
        }
        // 「提示词」页公告同样按「内容哈希比对」判断是否弹出。
        viewModelScope.launch {
            combine(_languageTag, generalSettingsRepository.promptsAnnouncementShownHashFlow) { tag, storedHash ->
                val text = loadPromptsAnnouncement(context, tag)
                _promptsAnnouncementText.value = text
                _promptsAnnouncementOutdated.value = storedHash != sha256(text)
            }.collect {}
        }
        viewModelScope.launch {
            launch {
                repository.getAllProviders().collectLatest {
                    _providers.value = it
                }
            }

            launch {
                visionModelSettingsRepository.providerIdFlow.collectLatest {
                    _visionProviderId.value = it
                }
            }

            launch {
                visionModelSettingsRepository.modelFlow.collectLatest {
                    _visionModel.value = it
                }
            }

            launch {
                compactionModelSettingsRepository.providerIdFlow.collectLatest {
                    _compactionProviderId.value = it
                }
            }

            launch {
                compactionModelSettingsRepository.modelFlow.collectLatest {
                    _compactionModel.value = it
                }
            }

            launch {
                titleModelSettingsRepository.providerIdFlow.collectLatest {
                    _titleProviderId.value = it
                }
            }

            launch {
                titleModelSettingsRepository.modelFlow.collectLatest {
                    _titleModel.value = it
                }
            }

            launch {
                optimizeInputModelSettingsRepository.providerIdFlow.collectLatest {
                    _optimizeProviderId.value = it
                }
            }

            launch {
                optimizeInputModelSettingsRepository.modelFlow.collectLatest {
                    _optimizeModel.value = it
                }
            }

            // 三档子代理模型：任一档变化即刷新快照，UI 按档位渲染。
            SubagentModelTier.entries.forEach { tier ->
                launch {
                    subagentTierSettingsRepository.selectionFlow(tier).collectLatest { selection ->
                        _subagentTierSelections.value = _subagentTierSelections.value + (tier to selection)
                    }
                }
            }

            launch {
                imageGenModelSettingsRepository.providerIdFlow.collectLatest {
                    _imageGenProviderId.value = it
                }
            }

            launch {
                imageGenModelSettingsRepository.modelFlow.collectLatest {
                    _imageGenModel.value = it
                }
            }

            launch {
                logSettingsRepository.levelFlow.collectLatest {
                    _logLevel.value = it
                }
            }

            launch {
                keepaliveSettingsRepository.enabledFlow.collectLatest {
                    _keepaliveEnabled.value = it
                }
            }

            launch {
                screenOnSettingsRepository.enabledFlow.collectLatest {
                    _screenOnEnabled.value = it
                }
            }

            launch {
                agentSoundSettingsRepository.enabledFlow.collectLatest {
                    _agentSoundEnabled.value = it
                }
            }

            launch {
                liveNotificationSettingsRepository.enabledFlow.collectLatest {
                    _liveNotificationEnabled.value = it
                }
            }

            launch {
                approvalNotificationSettingsRepository.enabledFlow.collectLatest {
                    _approvalNotificationEnabled.value = it
                }
            }

            launch {
                generalSettingsRepository.autoRemoveStaleModelsFlow.collectLatest {
                    _autoRemoveStaleModels.value = it
                }
            }

            launch {
                generalSettingsRepository.startupSessionModeFlow.collectLatest {
                    _startupSessionMode.value = it
                }
            }

            launch {
                generalSettingsRepository.defaultSessionModeFlow.collectLatest {
                    _defaultSessionMode.value = it
                }
            }

            launch {
                generalSettingsRepository.firstByteTimeoutSecFlow.collectLatest {
                    _firstByteTimeoutSec.value = it
                }
            }

            launch {
                generalSettingsRepository.streamIdleTimeoutSecFlow.collectLatest {
                    _streamIdleTimeoutSec.value = it
                }
            }

            launch {
                generalSettingsRepository.maxNetworkRetriesFlow.collectLatest {
                    _maxNetworkRetries.value = it
                }
            }

            launch {
                generalSettingsRepository.retryBaseDelayMsFlow.collectLatest {
                    _retryBaseDelayMs.value = it
                }
            }

            launch {
                generalSettingsRepository.retryMaxDelayMsFlow.collectLatest {
                    _retryMaxDelayMs.value = it
                }
            }

            launch {
                generalSettingsRepository.maxSubagentRunningFlow.collectLatest {
                    _maxSubagentRunning.value = it
                }
            }

            launch {
                generalSettingsRepository.enterToSendFlow.collectLatest {
                    _enterToSend.value = it
                }
            }

            launch {
                generalSettingsRepository.pasteImageDirectUploadFlow.collectLatest {
                    _pasteImageDirectUpload.value = it
                }
            }

            launch {
                generalSettingsRepository.autoExpandReasoningFlow.collectLatest {
                    _autoExpandReasoning.value = it
                }
            }

            launch {
                generalSettingsRepository.showTurnSpeedStatsFlow.collectLatest {
                    _showTurnSpeedStats.value = it
                }
            }

            launch {
                generalSettingsRepository.showMessageJumperFlow.collectLatest {
                    _showMessageJumper.value = it
                }
            }

            launch {
                generalSettingsRepository.compactionThresholdPercentFlow.collectLatest {
                    _compactionThresholdPercent.value = it
                }
            }

            launch {
                generalSettingsRepository.sendFileMaxSizeMbFlow.collectLatest {
                    _sendFileMaxSizeMb.value = it
                }
            }

            launch {
                generalSettingsRepository.goalMaxTurnsFlow.collectLatest {
                    _goalMaxTurns.value = it
                }
            }

            launch {
                generalSettingsRepository.goalMaxTokensFlow.collectLatest {
                    _goalMaxTokens.value = it
                }
            }

            launch {
                generalSettingsRepository.deleteExternalWorkspaceSessionsFlow.collectLatest {
                    _deleteExternalWorkspaceSessions.value = it
                }
            }

            launch {
                generalSettingsRepository.mcpLazyToolsFlow.collectLatest {
                    _mcpLazyTools.value = it
                }
            }

            launch {
                generalSettingsRepository.mcpRequestTimeoutSecFlow.collectLatest {
                    _mcpRequestTimeoutSec.value = it
                }
            }

            launch {
                themeSettingsRepository.themeModeFlow.collectLatest {
                    _themeMode.value = it
                }
            }

            launch {
                themeSettingsRepository.themePresetIdFlow.collectLatest {
                    _themePresetId.value = it
                }
            }

            launch {
                themeSettingsRepository.dynamicColorFlow.collectLatest {
                    _dynamicColorEnabled.value = it
                }
            }
            launch {
                themeSettingsRepository.iconColorFlow.collectLatest {
                    _iconColorEnabled.value = it
                }
            }
            launch {
                themeSettingsRepository.bubbleStyleFlow.collectLatest {
                    _bubbleStyle.value = it
                }
            }
            launch {
                themeSettingsRepository.userBubbleStyleFlow.collectLatest {
                    _userBubbleStyle.value = it
                }
            }
            launch {
                themeSettingsRepository.assistantBubbleStyleFlow.collectLatest {
                    _assistantBubbleStyle.value = it
                }
            }

            launch {
                backgroundSettingsRepository.imagePathFlow.collectLatest {
                    _backgroundImagePath.value = it
                }
            }

            launch {
                backgroundSettingsRepository.maskFlow.collectLatest {
                    _backgroundAlpha.value = it
                }
            }

            launch {
                backgroundSettingsRepository.backgroundModeFlow.collectLatest {
                    _backgroundMode.value = it
                }
            }

            launch {
                backgroundSettingsRepository.portraitHeightFlow.collectLatest {
                    _backgroundPortraitHeight.value = it
                }
            }

            launch {
                backgroundSettingsRepository.settingsImagePathFlow.collectLatest {
                    _settingsBackgroundImagePath.value = it
                }
            }

            launch {
                backgroundSettingsRepository.settingsBackgroundEnabledFlow.collectLatest {
                    _settingsBackgroundEnabled.value = it
                }
            }

            launch {
                backgroundSettingsRepository.globalDisplayEnabledFlow.collectLatest {
                    _globalDisplayEnabled.value = it
                }
            }

            launch(Dispatchers.IO) {
                runCatching { pluginManager.ensureLoaded() }
            }

            launch {
                combine(
                    themePackRepository.preferences,
                    backgroundSettingsRepository.imagePathFlow,
                    terminalSettingsRepository.settingsFlow
                ) { prefs, personalImage, terminal ->
                    themePackRepository.configuration(prefs, personalImage, terminal.themeId)
                }.collectLatest { _appearanceConfiguration.value = it }
            }

            launch {
                pluginManager.plugins
                    .map { plugins -> plugins.filter { it.isActive }.flatMap { it.content?.themes.orEmpty() }.sortedBy { it.spec.name } }
                    .collectLatest { _availableThemePacks.value = it }
            }

            launch {
                appearanceSettingsRepository.chatFontSizeSpFlow.collectLatest {
                    _chatFontSizeSp.value = it
                }
            }

            launch {
                appearanceSettingsRepository.inputFontSizeSpFlow.collectLatest {
                    _inputFontSizeSp.value = it
                }
            }

            launch {
                appearanceSettingsRepository.uiFontScaleFlow.collectLatest {
                    _uiFontScale.value = it
                }
            }

            launch {
                appearanceSettingsRepository.uiDensityFlow.collectLatest {
                    _uiDensity.value = it
                }
            }

            launch {
                appearanceSettingsRepository.uiFontPathFlow.collectLatest {
                    _uiFontPath.value = it
                }
            }

            launch {
                // 设置页只暴露三档圆角风格，以卡片圆角为基准反推当前档位。
                appearanceSettingsRepository.cardCornerFlow.collectLatest {
                    _cornerStyleIndex.value = cornerStyleIndexForCardCorner(it)
                }
            }

            launch {
                appearanceSettingsRepository.fileTreeDisplayPrefsFlow.collectLatest {
                    _fileTreeDisplayPrefs.value = it
                }
            }

            launch {
                appearanceSettingsRepository.codeFontSizeSpFlow.collectLatest {
                    _codeFontSizeSp.value = it
                }
            }

            launch {
                appearanceSettingsRepository.codeWrapEnabledFlow.collectLatest {
                    _codeWrapEnabled.value = it
                }
            }

            launch {
                appearanceSettingsRepository.codeAutoFoldEnabledFlow.collectLatest {
                    _codeAutoFoldEnabled.value = it
                }
            }

            launch {
                appearanceSettingsRepository.codeShowLineNumberFlow.collectLatest {
                    _codeShowLineNumber.value = it
                }
            }

            launch {
                skillInstallSettingsRepository.defaultInstallScopeFlow.collectLatest {
                    _defaultSkillInstallScope.value = it
                }
            }

            launch {
                languageSettingsRepository.languageFlow.collectLatest {
                    _languageTag.value = it
                }
            }

            launch {
                containerSettingsRepository.activeProfileIdFlow.collectLatest {
                    _activeProfileId.value = it
                }
            }

            launch {
                containerSettingsRepository.defaultContainerIdFlow.collectLatest {
                    _defaultContainerId.value = it
                }
            }

            launch {
                // 先做存量数据归一，再开始收集，避免升级后的第一帧闪出旧顺序：
                // 1) 首次启动写入内置 Alpine 默认项（置位标记后不再自动补回）；
                // 2) 把存量列表顺序归一为「新建在前」的显示序（此后顺序由用户拖拽决定，不再实时排序）。
                containerSettingsRepository.ensureBuiltinDefault()
                containerSettingsRepository.ensureProfileDisplayOrder()
                containerSettingsRepository.customProfilesFlow.collectLatest {
                    // 存储顺序即显示顺序：新增插到最前、编辑不动位置、拖拽重排由 reorderCustomProfiles 落库
                    _customProfiles.value = it
                }
            }

            launch {
                // 运行模式自愈：激活 profile 与 execution_mode 是两份持久化数据，历史中断可能留下
                // 「内置本地容器被选中、运行模式仍是 REMOTE_SSH」。以 active id + rootfsSource 为真源，
                // 发现不一致就立即回写，顶栏的「SSH: 未连接 / ↑↓」随 holder 一起消失。
                combine(
                    containerSettingsRepository.activeProfileIdFlow,
                    containerSettingsRepository.customProfilesFlow
                ) { id, profiles ->
                    // 激活 id 找不到对应 profile 时按本地内置容器处理；不要回退列表首项，
                    // 否则列表首项若是远程 profile 会把本地模式误切成 REMOTE_SSH。
                    // 同时把悬空的 active id 修回内置，避免容器页没有任何一项处于选中态。
                    val stored = profiles.firstOrNull { it.id == id }
                    if (stored == null && id != ContainerProfile.BUILTIN_ID) {
                        containerSettingsRepository.setActiveProfile(ContainerProfile.BUILTIN_ID)
                    }
                    val profile = stored ?: ContainerProfile.BUILTIN_ALPINE
                    if (profile.rootfsSource is RootfsSource.RemoteSsh) {
                        ExecutionMode.REMOTE_SSH
                    } else {
                        ExecutionMode.LOCAL_PROOT
                    }
                }.collectLatest { mode ->
                    if (executionModeHolder.currentMode() != mode) {
                        executionModeRepository.setExecutionMode(mode)
                        executionModeHolder.setMode(mode)
                    }
                }
            }

            launch {
                mcpConfigRepository.effectiveEntriesFlow.collectLatest {
                    _mcpEntries.value = it
                }
            }

            launch {
                skillConfigRepository.changes.collectLatest {
                    refreshSkills()
                }
            }

            launch {
                agentDefinitionConfigRepository.changes.collectLatest {
                    refreshSubAgents()
                }
            }

            launch {
                refreshSkills()
            }

            // 全局技能/子代理在远程模式下以远端为源，本地目录监听（skills.changes）不会触发；
            // 执行模式切换或远程连接就绪后需重扫，否则列表停留在旧环境的内容。
            launch {
                executionMode.collectLatest {
                    refreshSkills()
                    refreshSubAgents()
                }
            }

            launch {
                connectionState.collectLatest { state ->
                    if (state == ConnectionState.CONNECTED) {
                        refreshSkills()
                        refreshSubAgents()
                    }
                }
            }

            launch {
                permissionRulesRepository.globalRulesFlow.collectLatest {
                    _globalRules.value = it
                }
            }

            launch {
                permissionRulesRepository.currentProjectRulesFlow.collectLatest {
                    _projectRules.value = it
                }
            }

            launch {
                toolSafetySettingsRepository.disableSafetyInterceptionFlow.collectLatest {
                    _disableSafetyInterception.value = it
                }
            }

            launch {
                toolSafetySettingsRepository.globalAutoApproveFlow.collectLatest {
                    _globalAutoApprove.value = it
                }
            }

            launch {
                generalSettingsRepository.launchStatsFlow.collectLatest {
                    _tokenStats.value = _tokenStats.value.copy(
                        launchCount = it.count,
                        launchDays = it.days
                    )
                }
            }

            launch {
                combine(
                    combine(_tokenStatsPeriod, _filterProviderId, _filterModel) { period, providerId, model ->
                        Triple(period, providerId, model)
                    },
                    combine(_filterCallKind, _filterCallStatus) { kind, status -> kind to status }
                ) { filters, callFilters ->
                    TokenStatsQuery(filters.first, filters.second, filters.third, callFilters.first, callFilters.second)
                }.flatMapLatest { query ->
                    val period = query.period
                    val filterProviderId = query.providerId
                    val filterModel = query.model
                    val start = period.startMillis(System.currentTimeMillis())
                    val tz = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()).toLong()
                    combine(
                        combine(
                            if (period == TokenStatsPeriod.TODAY) {
                                llmCallRecordDao.getHourStats(start, tz, filterProviderId, filterModel)
                            } else {
                                llmCallRecordDao.getDayStats(start, tz, filterProviderId, filterModel)
                            },
                            llmCallRecordDao.getSummary(start, filterProviderId, filterModel)
                        ) { rawTrend, summary -> rawTrend to summary },
                        combine(
                            llmCallRecordDao.getProviderStats(start, filterProviderId, filterModel),
                            _providerStatsPage
                        ) { list, page ->
                            val total = list.size
                            val lastPage = if (total == 0) 0 else (total - 1) / SettingsViewModel.STATS_PAGE_SIZE
                            val safePage = page.coerceIn(0, lastPage)
                            val paged = list.drop(safePage * SettingsViewModel.STATS_PAGE_SIZE).take(SettingsViewModel.STATS_PAGE_SIZE)
                            Triple(paged, safePage, total)
                        },
                        combine(
                            combine(
                                llmCallRecordDao.getModelStats(start, filterProviderId, filterModel),
                                _modelStatsPage
                            ) { list, page ->
                                val total = list.size
                                val lastPage = if (total == 0) 0 else (total - 1) / SettingsViewModel.STATS_PAGE_SIZE
                                val safePage = page.coerceIn(0, lastPage)
                                val paged = list.drop(safePage * SettingsViewModel.STATS_PAGE_SIZE).take(SettingsViewModel.STATS_PAGE_SIZE)
                                ModelStatsPaging(paged, safePage, total)
                            },
                            // 总费用必须带渠道聚合：自定义单价按渠道存储，丢渠道就会取错价。
                            llmCallRecordDao.getModelProviderCostStats(start, filterProviderId, filterModel)
                        ) { modelPaging, costStats -> modelPaging to costStats },
                        // 明细分页：页号或总数变化时重查当前页，其余聚合不重复计算
                        combine(
                            _tokenStatsPage,
                            llmCallRecordDao.getCallsCount(
                                start, filterProviderId, filterModel, query.callKind, query.callStatus
                            )
                        ) { page, total -> page to total }
                            .flatMapLatest { (page, total) ->
                                llmCallRecordDao.getRecentCalls(
                                    start, SettingsViewModel.CALLS_PAGE_SIZE, page * SettingsViewModel.CALLS_PAGE_SIZE,
                                    filterProviderId, filterModel, query.callKind, query.callStatus
                                ).map { calls -> Triple(calls, total, page) }
                            },
                        // 可选筛选选项列表（全局不限过滤条件时的渠道与模型列表）
                        combine(
                            llmCallRecordDao.getProviderStats(start),
                            llmCallRecordDao.getModelStats(start),
                            _providers
                        ) { allProviders, allModels, configuredProviders ->
                            val providerList = (allProviders.mapNotNull { p ->
                                val id = p.providerId ?: return@mapNotNull null
                                id to (p.providerName ?: id)
                            } + configuredProviders.map { it.id to it.name }).distinctBy { it.first }
                            val modelList = allModels.mapNotNull { it.model }.distinct()
                            val keyCounts = configuredProviders.associate { it.id to it.apiKeys.size }
                            Triple(providerList, modelList, keyCounts)
                        }
                    ) { (rawTrend, summary), (pProviders, pPage, pTotal), (modelPaging, costStats), (calls, total, page), (availableProviders, availableModels, keyCounts) ->
                        val trend = padTrend(period, rawTrend, tz)
                        val costs = withContext(Dispatchers.Default) {
                            val perCall = calls.associate {
                                it.record.id to callCostUsd(it.record.providerId, it.record.model, it.record.inputTokens.toLong(), it.record.cachedInputTokens.toLong(), it.record.outputTokens.toLong(), it.record.cacheCreationTokens.toLong())
                            }
                            val periodTotal = costStats.sumOf { s ->
                                callCostUsd(s.providerId, s.model, s.inputTokens, s.cachedInputTokens, s.outputTokens, s.cacheCreationTokens) ?: 0.0
                            }
                            perCall to periodTotal
                        }
                        TokenStatsUiState(
                            period = period,
                            summary = summary,
                            trend = trend,
                            providers = pProviders,
                            models = modelPaging.paged,
                            recentCalls = calls,
                            callsPage = page,
                            callsTotal = total,
                            providersPage = pPage,
                            providersTotal = pTotal,
                            modelsPage = modelPaging.page,
                            modelsTotal = modelPaging.total,
                            totalCostUsd = costs.second,
                            recentCallCosts = costs.first,
                            filterProviderId = filterProviderId,
                            filterModel = filterModel,
                            filterCallKind = query.callKind,
                            filterCallStatus = query.callStatus,
                            availableProviders = availableProviders,
                            availableModels = availableModels,
                            providerKeyCounts = keyCounts,
                            // 保留已收集到的启动统计：本管线每次发射会用全新状态整体覆盖 _tokenStats，
                            // 若不复用当前值，launchStatsFlow 写入的值会被冲回默认 0。
                            launchCount = _tokenStats.value.launchCount,
                            launchDays = _tokenStats.value.launchDays
                        )
                    }
                }.collectLatest { _tokenStats.value = it }
            }
        }
}
