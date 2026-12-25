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

// 从 SettingsViewModel 拆出的扩展函数：更新检查、下载与安装

    internal fun SettingsViewModel.setLogLevel(level: LogLevel) {
        viewModelScope.launch {
            logSettingsRepository.setLevel(level)
        }
    }

    /**
     * 检查更新。手动模式（关于页点击）不受开关限制；自动模式（主页启动）需开关开启，
     * 每次启动都查一次，失败时静默（不弹错误窗）。
     */
    internal fun SettingsViewModel.checkUpdate(manual: Boolean) {
        // 测试版（debug/beta）不走检查更新：包名与正式版不同，应用内升级会把测试机导向正式包。
        if (isTestPackage) return
        val current = _updateCheckState.value
        // 下载中 / 安装包已就绪：不打断当前流程；手动点「版本」行只把弹窗重新亮出来，不重下
        if (current is UpdateCheckUiState.Downloading || current is UpdateCheckUiState.ReadyToInstall) {
            if (manual) _updateCheckVisible.value = true
            return
        }
        // 已在检测中：手动点击同样只需把弹窗亮回来（用户可能刚把它关掉）
        if (current == UpdateCheckUiState.Checking) {
            if (manual) _updateCheckVisible.value = true
            return
        }
        if (!manual) {
            if (!updateCheckSettingsRepository.autoCheckEnabled) return
        }
        viewModelScope.launch {
            // 手动检查显示「检测中」反馈；自动检查全程无感，仅检测到新版本才弹窗
            if (manual) {
                _updateCheckVisible.value = true
                _updateCheckState.value = UpdateCheckUiState.Checking
            }
            val result = updateCheckService.checkForUpdate(
                currentVersion = currentVersionName(),
                channel = updateCheckSettingsRepository.channel,
                useMirror = updateCheckSettingsRepository.useMirror
            )
            _updateCheckState.value = when (result) {
                is UpdateCheckResult.UpToDate -> {
                    if (manual) UpdateCheckUiState.UpToDate else UpdateCheckUiState.Idle
                }
                is UpdateCheckResult.NewVersion -> {
                    val newVersion = UpdateCheckUiState.NewVersion(
                        latestTag = result.info.latestTag,
                        changelog = result.info.changelog,
                        asset = result.info.latestAsset
                    )
                    _updateCheckVisible.value = true
                    // 本地已有同版本且自检通过的包：直接进入就绪态安装，不重新下载
                    reuseLocalPackage(newVersion) ?: newVersion
                }
                is UpdateCheckResult.Error -> {
                    if (manual) UpdateCheckUiState.Error(result.message) else UpdateCheckUiState.Idle
                }
            }
            // 无论结果如何，都刷新 ~/.aiverse/update-info.json 供 AI 读取
            updateCheckSettingsRepository.writeUpdateInfo(
                currentVersion = currentVersionName(),
                channel = updateCheckSettingsRepository.channel,
                result = result
            )
        }
    }

    /**
     * 下载并安装（更新弹窗主按钮）。
     *
     * 按当前状态分派：已就绪 → 直接拉起安装器（用户可能刚授完权回来）；检测到新版本 → 下载；
     * 下载失败 → 用保留的版本信息重试。下载走「镜像 → 直连」两跳，下完先做包名/签名/versionCode
     * 自检，全过才交给系统安装器。
     */
    internal fun SettingsViewModel.downloadAndInstall() {
        if (!inAppInstallSupported) return
        when (val current = _updateCheckState.value) {
            is UpdateCheckUiState.ReadyToInstall -> startInstall(current)
            is UpdateCheckUiState.NewVersion -> startDownload(current)
            is UpdateCheckUiState.DownloadFailed -> startDownload(current.previous)
            else -> Unit
        }
    }

    /**
     * 复用本地已下载好的同版本更新包：命中后先按 Release 摘要核对 sha256（与下载链路同一层校验），
     * 再跑包名/签名/versionCode 自检，通过就直接进入「就绪待安装」，下次检测不必重下。残包、摘要
     * 不符或校验不符删掉后回退新版本态重新下载；版本不高于本地则清理并进入 NotNewer。本地无包
     * 返回 null。文件查找、摘要计算、包解析与删除都在 IO 线程，避免阻塞主线程造成卡顿/ANR。
     */
    internal suspend fun SettingsViewModel.reuseLocalPackage(target: UpdateCheckUiState.NewVersion): UpdateCheckUiState? =
        withContext(Dispatchers.IO) {
            val local = apkDownloader.localPackage(target.latestTag) ?: return@withContext null
            // 摘要校验与下载链路对齐：Release 给了 sha256 就核对本地包，不符视为残包/被篡改，删包重下
            val expectedSha = target.asset?.sha256
            if (!expectedSha.isNullOrBlank()) {
                val actualSha = runCatching { apkDownloader.sha256Of(local) }.getOrNull()
                if (actualSha == null || !actualSha.equals(expectedSha, ignoreCase = true)) {
                    local.delete()
                    FileLogger.w("SettingsViewModel", "本地更新包摘要不符（$expectedSha），已清理待重下")
                    return@withContext null
                }
            }
            when (val verify = apkVerifier.verify(local)) {
                is ApkVerifyResult.Ok -> UpdateCheckUiState.ReadyToInstall(
                    previous = target,
                    apk = local,
                    needPermission = !ApkInstaller.canInstall(context)
                )
                is ApkVerifyResult.NotNewer -> {
                    local.delete()
                    FileLogger.w("SettingsViewModel", "本地更新包版本不高于本地（${verify.versionCode}），已清理")
                    UpdateCheckUiState.NotNewer
                }
                else -> {
                    // 残包 / 包名或签名不符：删除本地文件，交回新版本态重新下载
                    local.delete()
                    null
                }
            }
        }

    internal fun SettingsViewModel.startDownload(target: UpdateCheckUiState.NewVersion) {
        val asset = target.asset
        if (asset == null) {
            // Release 没挂 APK 资产（或资产命名不认识）：只能引导去浏览器下载
            _updateCheckState.value = UpdateCheckUiState.DownloadFailed(
                previous = target,
                message = context.getString(R.string.about_update_verify_not_apk)
            )
            return
        }
        if (apkDownloadJob?.isActive == true) return
        _updateCheckVisible.value = true
        apkDownloadJob = viewModelScope.launch {
            _updateCheckState.value = UpdateCheckUiState.Downloading(
                latestTag = target.latestTag,
                percent = 0,
                downloaded = 0,
                total = asset.size
            )
            val result = apkDownloader.download(
                url = asset.url,
                fileName = apkDownloader.packageFileName(target.latestTag),
                expectedSize = asset.size,
                expectedSha256 = asset.sha256,
                mirrorUrl = asset.mirrorUrl,
                builtInMirrorUrl = asset.builtInMirrorUrl
            ) { downloaded, total ->
                _updateCheckState.value = UpdateCheckUiState.Downloading(
                    latestTag = target.latestTag,
                    percent = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0,
                    downloaded = downloaded,
                    total = total
                )
            }
            when (result) {
                is ApkDownloadResult.Success -> {
                    // 包解析/签名校验是重 IO，放 IO 线程避免阻塞主线程造成卡顿/ANR
                    val verify = withContext(Dispatchers.IO) { apkVerifier.verify(result.file) }
                    if (verify is ApkVerifyResult.Ok) {
                        val ready = UpdateCheckUiState.ReadyToInstall(
                            previous = target,
                            apk = result.file,
                            needPermission = !ApkInstaller.canInstall(context)
                        )
                        _updateCheckState.value = ready
                        // 已授权就直接拉起安装器；未授权则停在「就绪」态，授权后回来再点一次即可
                        if (!ready.needPermission) startInstall(ready)
                    } else if (verify is ApkVerifyResult.NotNewer) {
                        // 版本不高于本地：清理已下载包并进入不可重试状态，避免用户反复重下
                        withContext(Dispatchers.IO) { result.file.delete() }
                        FileLogger.w("SettingsViewModel", "更新包版本不高于本地（${verify.versionCode}），已清理")
                        _updateCheckState.value = UpdateCheckUiState.NotNewer
                    } else {
                        _updateCheckState.value = UpdateCheckUiState.DownloadFailed(
                            previous = target,
                            message = verifyFailureMessage(verify)
                        )
                    }
                }
                is ApkDownloadResult.Failure -> {
                    _updateCheckState.value = UpdateCheckUiState.DownloadFailed(
                        previous = target,
                        message = result.message
                    )
                }
            }
        }
    }

    /**
     * 拉起系统安装器。未授权「安装未知应用」时先引导去设置页，授权后回到 App 再点一次即装
     * （安装包已落盘，不重下）。
     */
    internal fun SettingsViewModel.startInstall(ready: UpdateCheckUiState.ReadyToInstall) {
        when (ApkInstaller.install(context, ready.apk)) {
            ApkInstaller.Result.STARTED -> {
                FileLogger.i("SettingsViewModel", "已拉起系统安装器：${ready.apk.name}")
                _updateCheckVisible.value = false
                _updateCheckState.value = UpdateCheckUiState.Idle
            }
            ApkInstaller.Result.NEED_PERMISSION -> {
                _updateCheckState.value = ready.copy(needPermission = true)
                _updateCheckVisible.value = true
                if (!ApkInstaller.openInstallPermissionSettings(context)) {
                    _updateCheckState.value = UpdateCheckUiState.DownloadFailed(
                        previous = ready.previous,
                        message = context.getString(R.string.about_update_install_failed)
                    )
                }
            }
            ApkInstaller.Result.NO_HANDLER -> {
                _updateCheckState.value = UpdateCheckUiState.DownloadFailed(
                    previous = ready.previous,
                    message = context.getString(R.string.about_update_install_failed)
                )
            }
        }
    }

    internal fun SettingsViewModel.verifyFailureMessage(result: ApkVerifyResult): String = when (result) {
        is ApkVerifyResult.Ok -> ""
        is ApkVerifyResult.NotAnApk -> context.getString(R.string.about_update_verify_not_apk)
        is ApkVerifyResult.PackageMismatch -> context.getString(R.string.about_update_verify_package)
        is ApkVerifyResult.SignatureMismatch -> context.getString(R.string.about_update_verify_signature)
        is ApkVerifyResult.NotNewer -> context.getString(R.string.about_update_verify_not_newer)
    }

    /** 关闭更新弹窗：只收起界面，下载中的任务继续跑（状态保留，重开可见）。 */
    internal fun SettingsViewModel.dismissUpdateCheck() {
        _updateCheckVisible.value = false
    }

    /** 自动检查更新开关（默认开启）。 */
    internal fun SettingsViewModel.setUpdateCheckEnabled(enabled: Boolean) {
        updateCheckSettingsRepository.autoCheckEnabled = enabled
        _updateCheckEnabled.value = enabled
    }

    /** 更新通道：稳定版 / 最新版。 */
    internal fun SettingsViewModel.setUpdateCheckChannel(channel: UpdateChannel) {
        updateCheckSettingsRepository.channel = channel
        _updateCheckChannel.value = channel
    }

    /** 更新检查镜像源：开启优先 dl.aivapp.cn，关闭优先 GitHub；失败始终回退另一个。 */
    internal fun SettingsViewModel.setUpdateCheckUseMirror(enabled: Boolean) {
        updateCheckSettingsRepository.useMirror = enabled
        _updateCheckUseMirror.value = enabled
    }

    internal fun SettingsViewModel.currentVersionName(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
    }.getOrDefault("unknown")
