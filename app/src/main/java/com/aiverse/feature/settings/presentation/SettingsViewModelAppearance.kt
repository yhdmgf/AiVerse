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

// 从 SettingsViewModel 拆出的扩展函数：外观、字体、背景与主题包

    internal fun SettingsViewModel.setThemePreset(id: String) {
        viewModelScope.launch {
            themeSettingsRepository.setThemePresetId(id)
        }
    }

    internal fun SettingsViewModel.setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themeSettingsRepository.setDynamicColorEnabled(enabled)
        }
    }

    /** 应用某个主题包的指定槽位（分槽位独立选择）；未选择的槽位保持原来源。 */
    internal fun SettingsViewModel.applyThemePack(theme: PluginTheme, slots: Set<ThemePackSlot>) {
        if (slots.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _themePackBusy.value = true
            try {
                pluginManager.applyTheme(theme, slots)
            } finally {
                _themePackBusy.value = false
            }
        }
    }

    /** 图标槽位恢复为宿主内置图标。 */
    internal fun SettingsViewModel.useBuiltInIcons() {
        viewModelScope.launch(Dispatchers.IO) {
            _themePackBusy.value = true
            try { themePackRepository.useBuiltInIcons() } finally { _themePackBusy.value = false }
        }
    }

    /** 编辑器配色槽位恢复为内置（编辑器设置）。 */
    internal fun SettingsViewModel.useBuiltInEditorTheme() {
        viewModelScope.launch(Dispatchers.IO) {
            _themePackBusy.value = true
            try { themePackRepository.useBuiltInEditorTheme() } finally { _themePackBusy.value = false }
        }
    }

    /** 背景图槽位：false=无背景图，true=切回个人自定义背景图。 */
    internal fun SettingsViewModel.selectAppearanceBackground(usePersonal: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            _themePackBusy.value = true
            try { themePackRepository.selectBackground(usePersonal) } finally { _themePackBusy.value = false }
        }
    }

    /** 终端配色槽位切到指定预设。 */
    internal fun SettingsViewModel.selectTerminalAppearance(themeId: String) {
        viewModelScope.launch {
            terminalSettingsRepository.setThemeId(themeId)
        }
    }

    /** 一键恢复默认外观来源：默认蓝、内置图标、终端跟随应用、无主题包背景并关闭动态取色；保留明暗模式、已装主题包与个人背景图。 */
    internal fun SettingsViewModel.resetAppearanceSources() {
        viewModelScope.launch {
            _themePackBusy.value = true
            try {
                terminalSettingsRepository.setThemeId(com.aiverse.feature.terminal.domain.model.TerminalThemePreset.FOLLOW_APP.id)
                themePackRepository.resetSources()
            } finally {
                _themePackBusy.value = false
            }
        }
    }

    internal fun SettingsViewModel.setIconColorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themeSettingsRepository.setIconColorEnabled(enabled)
        }
    }

    internal fun SettingsViewModel.setBubbleStyle(style: ChatBubbleStyle) {
        viewModelScope.launch {
            themeSettingsRepository.setBubbleStyle(style)
        }
    }

    internal fun SettingsViewModel.setUserBubbleStyle(style: ChatBubbleStyle) {
        viewModelScope.launch {
            themeSettingsRepository.setUserBubbleStyle(style)
        }
    }

    internal fun SettingsViewModel.setAssistantBubbleStyle(style: ChatBubbleStyle) {
        viewModelScope.launch {
            themeSettingsRepository.setAssistantBubbleStyle(style)
        }
    }

    /** 选择新背景图（拷贝到私有目录后替换）。 */
    internal fun SettingsViewModel.setBackgroundImage(uri: Uri) {
        viewModelScope.launch {
            backgroundSettingsRepository.setBackgroundImage(uri)
        }
    }

    /** 移除背景图。 */
    internal fun SettingsViewModel.clearBackgroundImage() {
        viewModelScope.launch {
            backgroundSettingsRepository.clearBackground()
        }
    }

    /**
     * 调节背景图蒙版强度（0~0.85，实际范围由 BackgroundSettingsRepository 的 MIN_MASK/MAX_MASK 决定）。
     *
     * 滑块拖动会连续打进数十个值，DataStore 的写是串行的，逐个落盘会积压出肉眼可见的延迟，
     * 回读又会把整个设置页带着重组。此处只保留最后一个值，停手约 80ms 后写一次。
     */
    internal fun SettingsViewModel.setBackgroundAlpha(mask: Float) {
        backgroundAlphaWriteJob?.cancel()
        backgroundAlphaWriteJob = viewModelScope.launch {
            delay(SettingsViewModel.BACKGROUND_ALPHA_WRITE_DEBOUNCE_MS)
            backgroundSettingsRepository.setBackgroundMask(mask)
        }
    }

    /** 设置背景呈现方式。 */
    internal fun SettingsViewModel.setBackgroundMode(mode: BackgroundMode) {
        viewModelScope.launch {
            backgroundSettingsRepository.setBackgroundMode(mode)
        }
    }

    /** 设置立绘高度比例（仅 PORTRAIT 模式生效）。 */
    internal fun SettingsViewModel.setBackgroundPortraitHeight(ratio: Float) {
        backgroundAlphaWriteJob?.cancel()
        backgroundAlphaWriteJob = viewModelScope.launch {
            delay(SettingsViewModel.BACKGROUND_ALPHA_WRITE_DEBOUNCE_MS)
            backgroundSettingsRepository.setPortraitHeight(ratio)
        }
    }

    /** 设置页专用背景图（与聊天页那张分开存）。 */
    internal fun SettingsViewModel.setSettingsBackgroundImage(uri: Uri) {
        viewModelScope.launch {
            backgroundSettingsRepository.setSettingsBackgroundImage(uri)
            // 导入即视为要用：省掉用户再点一次开关。
            backgroundSettingsRepository.setSettingsBackgroundEnabled(true)
        }
    }

    /** 移除设置页专用背景图，设置页回落到聊天页那张。 */
    internal fun SettingsViewModel.clearSettingsBackgroundImage() {
        viewModelScope.launch {
            backgroundSettingsRepository.clearSettingsBackgroundImage()
        }
    }

    /** 设置页背景图是否生效。 */
    internal fun SettingsViewModel.setSettingsBackgroundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            backgroundSettingsRepository.setSettingsBackgroundEnabled(enabled)
        }
    }

    /** 全局显示开关：开启后侧边栏会话与设置页卡片也显示背景图。 */
    internal fun SettingsViewModel.setGlobalDisplayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            backgroundSettingsRepository.setGlobalDisplayEnabled(enabled)
        }
    }

    /** 设置应用语言；tag 为空字符串或 null 表示跟随系统。 */
    internal fun SettingsViewModel.setLanguage(tag: String?) {
        viewModelScope.launch {
            languageSettingsRepository.setLanguage(tag?.takeIf { it.isNotBlank() })
        }
    }

    /** 设置聊天字体大小（sp）。滑块拖动连续调用，80ms 节流落盘一次。 */
    internal fun SettingsViewModel.setChatFontSizeSp(sizeSp: Int) {
        fontWriteJob?.cancel()
        fontWriteJob = viewModelScope.launch {
            delay(SettingsViewModel.BACKGROUND_ALPHA_WRITE_DEBOUNCE_MS)
            appearanceSettingsRepository.setChatFontSizeSp(sizeSp)
        }
    }

    /** 设置输入框字体大小（sp）。 */
    internal fun SettingsViewModel.setInputFontSizeSp(sizeSp: Int) {
        fontWriteJob?.cancel()
        fontWriteJob = viewModelScope.launch {
            delay(SettingsViewModel.BACKGROUND_ALPHA_WRITE_DEBOUNCE_MS)
            appearanceSettingsRepository.setInputFontSizeSp(sizeSp)
        }
    }

    /** 设置界面字体缩放系数。 */
    internal fun SettingsViewModel.setUiFontScale(scale: Float) {
        fontWriteJob?.cancel()
        fontWriteJob = viewModelScope.launch {
            delay(SettingsViewModel.BACKGROUND_ALPHA_WRITE_DEBOUNCE_MS)
            appearanceSettingsRepository.setUiFontScale(scale)
        }
    }

    /** 设置界面密度档（间距/圆角/组件高度随档缩放）。 */
    internal fun SettingsViewModel.setUiDensity(density: UIDensity) {
        viewModelScope.launch {
            appearanceSettingsRepository.setUiDensity(density)
        }
    }

    /** 设置界面字体路径（空串=系统默认），全局生效。 */
    internal fun SettingsViewModel.setUiFontPath(path: String) {
        viewModelScope.launch {
            appearanceSettingsRepository.setUiFontPath(path)
        }
    }

    /** 设置圆角风格档位（0 紧凑 / 1 标准 / 2 舒适），一键套用到五处圆角。 */
    internal fun SettingsViewModel.setCornerStyle(index: Int) {
        val preset = cornerStylePresets()[index.coerceIn(0, cornerStylePresets().lastIndex)]
        viewModelScope.launch {
            appearanceSettingsRepository.setCardCorner(preset[0])
            appearanceSettingsRepository.setButtonCorner(preset[1])
            appearanceSettingsRepository.setFieldCorner(preset[2])
            appearanceSettingsRepository.setBubbleCorner(preset[3])
            appearanceSettingsRepository.setImageCorner(preset[4])
        }
    }

    /** 设置文件树文件名显示方式。 */
    internal fun SettingsViewModel.setFileNameDisplay(display: FileNameDisplay) {
        viewModelScope.launch {
            appearanceSettingsRepository.setFileNameDisplay(display)
        }
    }

    /** 设置是否显示隐藏文件。 */
    internal fun SettingsViewModel.setShowHiddenFiles(show: Boolean) {
        viewModelScope.launch {
            appearanceSettingsRepository.setShowHiddenFiles(show)
        }
    }

    /** 设置文件树缩进密度。 */
    internal fun SettingsViewModel.setFileIndentDensity(density: FileTreeIndentDensity) {
        viewModelScope.launch {
            appearanceSettingsRepository.setFileIndentDensity(density)
        }
    }

    /** 设置是否弱化着色 .gitignore / dotfile。 */
    internal fun SettingsViewModel.setFileMutedColoring(muted: Boolean) {
        viewModelScope.launch {
            appearanceSettingsRepository.setFileMutedColoring(muted)
        }
    }

    /** 设置代码块字体大小（sp）。 */
    internal fun SettingsViewModel.setCodeFontSizeSp(sizeSp: Int) {
        fontWriteJob?.cancel()
        fontWriteJob = viewModelScope.launch {
            delay(SettingsViewModel.BACKGROUND_ALPHA_WRITE_DEBOUNCE_MS)
            appearanceSettingsRepository.setCodeFontSizeSp(sizeSp)
        }
    }

    /** 设置代码块自动换行。 */
    internal fun SettingsViewModel.setCodeWrapEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appearanceSettingsRepository.setCodeWrapEnabled(enabled)
        }
    }

    /** 设置代码块自动折叠。 */
    internal fun SettingsViewModel.setCodeAutoFoldEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appearanceSettingsRepository.setCodeAutoFoldEnabled(enabled)
        }
    }

    /** 设置代码块显示行号。 */
    internal fun SettingsViewModel.setCodeShowLineNumber(enabled: Boolean) {
        viewModelScope.launch {
            appearanceSettingsRepository.setCodeShowLineNumber(enabled)
        }
    }

    /** 恢复外观为默认值（清空三档字号、密度档、界面字体、代码显示、气泡透明度与文件树显示偏好，回到仓库默认）。 */
    internal fun SettingsViewModel.restoreAppearanceDefaults() {
        viewModelScope.launch {
            appearanceSettingsRepository.restoreFontSizes(null, null, null, null)
            appearanceSettingsRepository.restoreUiFontPath(null)
            appearanceSettingsRepository.restoreCodeDisplay(null, null, null, null, null, null)
            appearanceSettingsRepository.restoreChatPanelOpacity(null)
            appearanceSettingsRepository.restoreFileTreeDisplay()
            terminalSettingsRepository.setThemeId(com.aiverse.feature.terminal.domain.model.TerminalThemePreset.FOLLOW_APP.id)
            runCatching { themePackRepository.resetSources() }
        }
    }

    /** 导出当前外观为一份主题包 JSON（供 UI 层分享 / 复制）；失败回 null。 */
    internal fun SettingsViewModel.exportThemePackage(onResult: (String?) -> Unit) {
        viewModelScope.launch {
            onResult(runCatching {
                SettingsViewModel.themeJson.encodeToString(themePackageManager.currentPackage())
            }.getOrNull())
        }
    }

    /** 导入并整体套用一份主题包 JSON；成功 / 失败通过回调回传，异常内部吞掉不崩溃。 */
    internal fun SettingsViewModel.importThemePackage(json: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val pkg = runCatching { SettingsViewModel.themeJson.decodeFromString<ThemePackage>(json) }.getOrNull()
            if (pkg == null) {
                onResult(false)
                return@launch
            }
            onResult(runCatching { themePackageManager.applyPackage(pkg) }.isSuccess)
        }
    }
