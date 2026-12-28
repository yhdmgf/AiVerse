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
import com.aiverse.feature.agent.domain.repository.ProviderModelEvents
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

sealed class FetchState {
    object Idle : FetchState()
    object Loading : FetchState()
    data class Success(val models: List<String>, val debugInfo: ModelTestResult? = null) : FetchState()
    data class Error(val message: String, val debugInfo: ModelTestResult? = null) : FetchState()
}

/**
 * 一键同步所有已启用提供商模型列表的进度 / 结果态。
 * [running] 为 true 时 [done]/[total] 表示已完成 / 总数，用于驱动进度提示。
 */
data class SyncAllState(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val success: Int = 0,
    val noKey: Int = 0,
    val failed: Int = 0
)

/** 镜像下载页的完整 UI 状态：空闲 / 下载中（进度）/ 下载完成（可安装）/ 失败。 */
sealed interface ContainerImageDownloadUiState {
    data object Idle : ContainerImageDownloadUiState
    data class Downloading(
        val entryId: String,
        val name: String,
        val version: String,
        val sourceId: String,
        val bytesRead: Long,
        val totalBytes: Long
    ) : ContainerImageDownloadUiState
    data class Done(
        val entryId: String,
        val name: String,
        val version: String,
        val fileUri: String
    ) : ContainerImageDownloadUiState
    data class Error(val entryId: String, val message: String) : ContainerImageDownloadUiState
}

/** 重置容器的进行状态：重置中才有值，[deleted] 为已删除的文件与目录数。 */
data class ContainerResetUiState(val name: String, val deleted: Int)

data class McpAuthUiState(
    val serverName: String? = null,
    val inProgress: Boolean = false,
    val error: String? = null,
    val success: Boolean = false
)

data class McpImportUiState(
    val inProgress: Boolean = false,
    val error: String? = null,
    val importedCount: Int? = null
)

/** 检查更新弹窗状态（全局弹窗宿主在主页 AppNavigation 层渲染，自动/手动共用）。 */
sealed interface UpdateCheckUiState {
    data object Idle : UpdateCheckUiState
    data object Checking : UpdateCheckUiState
    data object UpToDate : UpdateCheckUiState

    /** 检测到新版本。[asset] 为该版本可下载的更新包；Release 没挂 APK 时为 null（只能去浏览器下载）。 */
    data class NewVersion(
        val latestTag: String,
        val changelog: String,
        val asset: UpdateAsset? = null
    ) : UpdateCheckUiState

    /** 正在下载更新包（关闭弹窗不中断，重开可见进度）。 */
    data class Downloading(
        val latestTag: String,
        val percent: Int,
        val downloaded: Long,
        val total: Long
    ) : UpdateCheckUiState

    /** 更新包已落盘并通过自检，等待拉起安装器。[needPermission] 为真表示还没授权安装未知应用。 */
    data class ReadyToInstall(
        val previous: NewVersion,
        val apk: File,
        val needPermission: Boolean
    ) : UpdateCheckUiState

    /** 下载或自检失败。[previous] 保留版本信息，供「重试」与「浏览器下载」继续使用。 */
    data class DownloadFailed(
        val previous: NewVersion,
        val message: String
    ) : UpdateCheckUiState

    /** 下载完成但版本不高于本地（同包名）：已清理下载包，不可重试（重试只会再下再报）。 */
    data object NotNewer : UpdateCheckUiState

    data class Error(val message: String) : UpdateCheckUiState
}

/** Token 统计周期：决定统计起始时间与趋势粒度（今天=小时粒度，其余=天粒度）。 */
enum class TokenStatsPeriod(val labelRes: Int, val startMillis: (Long) -> Long) {
    TODAY(R.string.settings_token_stats_period_today, { now ->
        java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }),
    LAST_7_DAYS(R.string.settings_token_stats_period_7d, { now -> now - 7 * 86_400_000L }),
    LAST_30_DAYS(R.string.settings_token_stats_period_30d, { now -> now - 30 * 86_400_000L }),
    ALL(R.string.settings_token_stats_period_all, { 0L })
}

/** Token 统计页的完整 UI 状态，由周期 + 5 个聚合 Flow 组合而成。 */
data class TokenStatsUiState(
    val period: TokenStatsPeriod = TokenStatsPeriod.LAST_7_DAYS,
    val summary: com.aiverse.feature.agent.data.local.dao.CallSummary? = null,
    val trend: List<com.aiverse.feature.agent.data.local.dao.DayCallStats> = emptyList(),
    val providers: List<com.aiverse.feature.agent.data.local.dao.ProviderCallStats> = emptyList(),
    val models: List<com.aiverse.feature.agent.data.local.dao.ModelCallStats> = emptyList(),
    val recentCalls: List<RecentCallRecord> = emptyList(),
    /** 调用明细当前页（0 起）。 */
    val callsPage: Int = 0,
    /** 当前周期调用总数，供分页显示总页数。 */
    val callsTotal: Int = 0,
    /** 渠道当前页（0 起）。 */
    val providersPage: Int = 0,
    /** 渠道总数。 */
    val providersTotal: Int = 0,
    /** 模型当前页（0 起）。 */
    val modelsPage: Int = 0,
    /** 模型总数。 */
    val modelsTotal: Int = 0,
    /** 当前周期总费用（USD，渠道自定义单价优先，否则回退 models.dev 单价估算）。 */
    val totalCostUsd: Double = 0.0,
    /** 调用明细分页内每条记录的费用（key=记录 id，null=模型无单价）。 */
    val recentCallCosts: Map<Long, Double?> = emptyMap(),
    /** 筛选：指定供应商 ID（null 为不限）。 */
    val filterProviderId: String? = null,
    /** 筛选：指定模型名（null 为不限）。 */
    val filterModel: String? = null,
    /** 筛选：调用类型（chat / title / vision / compaction，null 为不限）。 */
    val filterCallKind: String? = null,
    /** 筛选：调用状态（success / error / cancelled，null 为不限）。 */
    val filterCallStatus: String? = null,
    /** 可供筛选的供应商列表（id to 名称）。 */
    val availableProviders: List<Pair<String, String>> = emptyList(),
    /** 可供筛选的模型列表。 */
    val availableModels: List<String> = emptyList(),
    /** 各供应商 ID 对应的密钥/凭据数量。 */
    val providerKeyCounts: Map<String, Int> = emptyMap(),
    /** 应用启动次数（与周期/筛选无关，全量累计）。 */
    val launchCount: Int = 0,
    /** 应用启动天数：按本地自然日去重，同一天多次打开只算一天。 */
    val launchDays: Int = 0
)

internal data class TokenStatsQuery(
    val period: TokenStatsPeriod,
    val providerId: String?,
    val model: String?,
    val callKind: String?,
    val callStatus: String?
)

internal data class ModelStatsPaging(
    val paged: List<com.aiverse.feature.agent.data.local.dao.ModelCallStats>,
    val page: Int,
    val total: Int
)

/** 技能列表页的 UI 状态：技能 + 来源作用域 + 启停状态。 */
data class SkillUiEntry(
    val name: String,
    val description: String,
    val scope: SkillScope,
    val disabled: Boolean,
    val instructions: String,
    /** 手写技能里的 `required_tools`，编辑页不展示，保存时原样写回。 */
    val requiredTools: List<String> = emptyList(),
    /** 手写技能里的 `file_whitelist`，编辑页不展示，保存时原样写回。 */
    val fileWhitelist: List<String> = emptyList()
)

/** 子代理列表页的 UI 状态：定义内容 + 来源作用域 + 启停状态。 */
data class SubAgentUiEntry(
    val name: String,
    val description: String,
    val scope: AgentDefinitionScope,
    val disabled: Boolean,
    val providerId: String?,
    val model: String?,
    val reasoningEffort: String?,
    val mode: AgentMode?,
    val allowedTools: List<String>,
    val disallowedTools: List<String>,
    val inject: Set<InjectPart>,
    val prompt: String,
    val filePath: String?
)

/** 技能编辑页的保存结果：UI 据此决定是退回列表还是就地报错。 */
sealed interface SkillSaveState {
    data object Idle : SkillSaveState
    data object Saving : SkillSaveState
    data object Saved : SkillSaveState
    data class Failed(val error: SkillSaveError) : SkillSaveState
}

/** 技能导入的 UI 状态：空闲 / 导入中 / 完成（含结果报告）。 */
sealed interface SkillImportState {
    data object Idle : SkillImportState
    data object Running : SkillImportState
    data class Done(val report: SkillImportReport) : SkillImportState
}

/** 子代理编辑页的保存结果：UI 据此决定是退回列表还是就地报错。 */
sealed interface SubAgentSaveState {
    data object Idle : SubAgentSaveState
    data object Saving : SubAgentSaveState
    data object Saved : SubAgentSaveState
    data class Failed(val error: AgentSaveError) : SubAgentSaveState
}

/**
 * 把趋势聚合补全为周期内的完整时间轴：无记录的天/小时补 0，避免周期内调用集中在同一天时
 * 趋势只有单个点而无法绘制折线图。「全部」周期从最早有记录的那天起补到当天。
 */
internal fun padTrend(
    period: TokenStatsPeriod,
    trend: List<com.aiverse.feature.agent.data.local.dao.DayCallStats>,
    tzOffsetMillis: Long
): List<com.aiverse.feature.agent.data.local.dao.DayCallStats> {
    if (trend.isEmpty()) return emptyList()
    val now = System.currentTimeMillis()
    val byDay = trend.associateBy { it.day }
    val isHourly = period == TokenStatsPeriod.TODAY
    val bucketMillis = if (isHourly) 3_600_000L else 86_400_000L
    val endIndex = (now + tzOffsetMillis) / bucketMillis
    val startIndex = when (period) {
        TokenStatsPeriod.TODAY -> (period.startMillis(now) + tzOffsetMillis) / bucketMillis
        TokenStatsPeriod.ALL -> trend.first().day
        else -> (period.startMillis(now) + tzOffsetMillis) / bucketMillis
    }
    if (startIndex > endIndex) return trend
    return (startIndex..endIndex).map { index ->
        byDay[index] ?: com.aiverse.feature.agent.data.local.dao.DayCallStats(index, 0, 0, 0, 0, 0, null, null)
    }
}

/** 圆角风格预设档位（卡片 / 按钮 / 输入框 / 气泡 / 图片，单位 dp），标准档与仓库默认值一致。 */
internal fun cornerStylePresets(): List<IntArray> = listOf(
    intArrayOf(6, 4, 6, 6, 6),
    intArrayOf(
        AppearanceSettingsRepository.DEFAULT_CARD_CORNER,
        AppearanceSettingsRepository.DEFAULT_BUTTON_CORNER,
        AppearanceSettingsRepository.DEFAULT_FIELD_CORNER,
        AppearanceSettingsRepository.DEFAULT_BUBBLE_CORNER,
        AppearanceSettingsRepository.DEFAULT_IMAGE_CORNER
    ),
    intArrayOf(18, 14, 18, 16, 18)
)

/** 以卡片圆角为基准反推当前圆角风格档位；命中不了预设时取最接近的一档。 */
internal fun cornerStyleIndexForCardCorner(cardCorner: Int): Int {
    val presets = cornerStylePresets()
    var bestIndex = 0
    var bestDelta = Int.MAX_VALUE
    presets.forEachIndexed { index, preset ->
        val delta = Math.abs(preset[0] - cardCorner)
        if (delta < bestDelta) {
            bestDelta = delta
            bestIndex = index
        }
    }
    return bestIndex
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    @param:ApplicationContext internal val context: Context,
    internal val repository: AIProviderRepository,
    internal val modelApiService: ModelApiService,
    internal val requestConcurrencyLimiter: ProviderRequestConcurrencyLimiter,
    internal val modelMetadataService: ModelMetadataService,
    internal val logSettingsRepository: LogSettingsRepository,
    internal val themeSettingsRepository: ThemeSettingsRepository,
    internal val themePackageManager: ThemePackageManager,
    internal val backgroundSettingsRepository: BackgroundSettingsRepository,
    internal val themePackRepository: ThemePackRepository,
    internal val pluginManager: PluginManager,
    internal val appearanceSettingsRepository: AppearanceSettingsRepository,
    internal val skillInstallSettingsRepository: SkillInstallSettingsRepository,
    internal val keepaliveSettingsRepository: KeepaliveSettingsRepository,
    internal val screenOnSettingsRepository: ScreenOnSettingsRepository,
    internal val agentSoundSettingsRepository: AgentSoundSettingsRepository,
    internal val liveNotificationSettingsRepository: LiveNotificationSettingsRepository,
    internal val approvalNotificationSettingsRepository: ApprovalNotificationSettingsRepository,
    internal val generalSettingsRepository: GeneralSettingsRepository,
    internal val languageSettingsRepository: LanguageSettingsRepository,
    internal val mcpConfigRepository: McpConfigRepository,
    internal val mcpManager: McpManager,
    internal val permissionRulesRepository: PermissionRulesRepository,
    internal val toolSafetySettingsRepository: ToolSafetySettingsRepository,
    internal val skillRepository: SkillRepository,
    internal val agentDefinitionRepository: AgentDefinitionRepository,
    internal val agentDefinitionConfigRepository: AgentDefinitionConfigRepository,
    internal val toolRegistry: ToolRegistry,
    internal val skillConfigRepository: SkillConfigRepository,
    internal val visionModelSettingsRepository: VisionModelSettingsRepository,
    internal val imageGenModelSettingsRepository: ImageGenModelSettingsRepository,
    internal val compactionModelSettingsRepository: CompactionModelSettingsRepository,
    internal val titleModelSettingsRepository: TitleModelSettingsRepository,
    internal val optimizeInputModelSettingsRepository: OptimizeInputModelSettingsRepository,
    internal val subagentTierSettingsRepository: SubagentTierSettingsRepository,
    internal val defaultModelSettingsRepository: DefaultModelSettingsRepository,
    internal val containerSettingsRepository: ContainerSettingsRepository,
    internal val containerImageCatalog: ContainerImageCatalog,
    internal val containerImageDownloader: ContainerImageDownloader,
    internal val containerImageVersionProbe: ContainerImageVersionProbe,
    internal val containerInstaller: ContainerInstaller,
    internal val containerOsDetector: ContainerOsDetector,
    internal val executionModeRepository: ExecutionModeRepository,
    internal val executionModeHolder: ExecutionModeHolder,
    internal val remoteSshConnection: RemoteSshConnection,
    internal val remoteRepository: RemoteRepository,
    internal val llmCallRecordDao: LlmCallRecordDao,
    internal val chatSessionDao: ChatSessionDao,
    internal val modelCostCalculator: ModelCostCalculator,
    internal val updateCheckSettingsRepository: UpdateCheckSettingsRepository,
    internal val updateCheckService: UpdateCheckService,
    internal val apkDownloader: ApkDownloader,
    internal val apkVerifier: ApkVerifier,
    internal val providerDashboardRunner: ProviderDashboardRunner,
    internal val terminalSettingsRepository: TerminalSettingsRepository,
    internal val proxySettingsRepository: ProxySettingsRepository,
    internal val inputBarSettingsRepository: InputBarSettingsRepository,
    internal val welcomeEntriesRepository: WelcomeEntriesRepository,
    internal val balanceSettingsRepository: BalanceSettingsRepository,
    internal val balanceFetcher: BalanceFetcher,
    internal val okHttpClient: OkHttpClient,
    internal val subscriptionAuthManager: SubscriptionAuthManager,
    internal val providerModelEvents: ProviderModelEvents
) : ViewModel() {
    internal companion object {
        /** 主题包 JSON 编解码：忽略未知字段，便于向前兼容。 */
        val themeJson = Json { ignoreUnknownKeys = true }

        /** 正式包的 applicationId：只有它能应用内覆盖安装 GitHub Releases 里的包。 */
        const val RELEASE_APPLICATION_ID = "com.aiverse"
        const val CALLS_PAGE_SIZE = 10
        const val STATS_PAGE_SIZE = 5
        /** 背景透明度停止拖动后的落盘延迟。 */
        const val BACKGROUND_ALPHA_WRITE_DEBOUNCE_MS = 80L

        /** 圆角风格默认档位（标准档）。 */
        const val DEFAULT_CORNER_STYLE_INDEX = 1

        /** 技能文件导入接受的扩展名（小写，不含点）。 */
        val MARKDOWN_EXTENSIONS = setOf("md", "markdown", "txt")

        /** 技能压缩包导入接受的扩展名（小写，不含点）。 */
        val ZIP_EXTENSIONS = setOf("zip")
    }

    /** 终端个性化配置。 */
    val terminalSettings: StateFlow<TerminalSettings> = terminalSettingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, TerminalSettings())

    /** 输入框快捷栏可开关项快照（订阅仓库单一真源，设置页与对话页即时同步）。 */
    val inputBarPrefs: StateFlow<InputBarPrefs> = inputBarSettingsRepository.inputBarPrefs

    /** 新对话页快捷入口（欢迎卡片）快照（订阅仓库单一真源，设置页与对话页即时同步）。 */
    val welcomeEntries: StateFlow<List<WelcomeEntry>> = welcomeEntriesRepository.entries

    /** 余额查询结果（providerId -> Result），供模型编辑页「余额信息」项显示查到的额度。 */
    internal val _balanceResults = MutableStateFlow<Map<String, Result<String>>>(emptyMap())
    val balanceResults: StateFlow<Map<String, Result<String>>> = _balanceResults.asStateFlow()
















    // ── 全局代理 ──

    /** 全局代理配置快照（SharedPreferences 即时读写，改即对新连接生效）。 */
    val proxyConfig: StateFlow<ProxyConfig> = proxySettingsRepository.config

    /** 代理连通性测试状态。 */
    sealed interface ProxyTestUiState {
        data object Idle : ProxyTestUiState
        data object Testing : ProxyTestUiState
        data class Success(val message: String) : ProxyTestUiState
        data class Error(val message: String) : ProxyTestUiState
    }

    internal val _proxyTestState = MutableStateFlow<ProxyTestUiState>(ProxyTestUiState.Idle)
    val proxyTestState: StateFlow<ProxyTestUiState> = _proxyTestState.asStateFlow()




    internal val _providers = MutableStateFlow<List<AIProviderConfig>>(emptyList())
    val providers: StateFlow<List<AIProviderConfig>> = _providers.asStateFlow()

    /** 新会话默认模型（主页空会话中选择后记忆），供未绑定会话回退。 */
    val defaultModelProviderId: StateFlow<String> = defaultModelSettingsRepository.providerIdFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")
    val defaultModel: StateFlow<String> = defaultModelSettingsRepository.modelFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** 识图模型选择：providerId 为空即「跟随当前聊天模型」。 */
    internal val _visionProviderId = MutableStateFlow("")
    val visionProviderId: StateFlow<String> = _visionProviderId.asStateFlow()

    internal val _visionModel = MutableStateFlow("")
    val visionModel: StateFlow<String> = _visionModel.asStateFlow()

    /** 压缩专用模型选择：providerId 为空即「跟随当前聊天模型」。 */
    internal val _compactionProviderId = MutableStateFlow("")
    val compactionProviderId: StateFlow<String> = _compactionProviderId.asStateFlow()

    internal val _compactionModel = MutableStateFlow("")
    val compactionModel: StateFlow<String> = _compactionModel.asStateFlow()

    /** 标题总结专用模型选择：providerId 为空即「跟随当前聊天模型」。 */
    internal val _titleProviderId = MutableStateFlow("")
    val titleProviderId: StateFlow<String> = _titleProviderId.asStateFlow()

    internal val _titleModel = MutableStateFlow("")
    val titleModel: StateFlow<String> = _titleModel.asStateFlow()

    /** 优化输入专用模型选择：providerId 为空即「跟随当前聊天模型」。 */
    internal val _optimizeProviderId = MutableStateFlow("")
    val optimizeProviderId: StateFlow<String> = _optimizeProviderId.asStateFlow()

    internal val _optimizeModel = MutableStateFlow("")
    val optimizeModel: StateFlow<String> = _optimizeModel.asStateFlow()

    /**
     * 子代理模型档位：三档各一对 (providerId, model)，空串即该档未配置。
     * 映射始终包含全部档位，UI 直接按档位取用，不必判空。
     */
    internal val _subagentTierSelections = MutableStateFlow(
        SubagentModelTier.entries.associateWith { SubagentTierSelection() }
    )
    val subagentTierSelections: StateFlow<Map<SubagentModelTier, SubagentTierSelection>> =
        _subagentTierSelections.asStateFlow()

    /** 生图专用模型选择：providerId 为空即未配置（生图不跟随聊天模型）。 */
    internal val _imageGenProviderId = MutableStateFlow("")
    val imageGenProviderId: StateFlow<String> = _imageGenProviderId.asStateFlow()

    internal val _imageGenModel = MutableStateFlow("")
    val imageGenModel: StateFlow<String> = _imageGenModel.asStateFlow()

    internal val _logLevel = MutableStateFlow(LogLevel.VERBOSE)
    val logLevel: StateFlow<LogLevel> = _logLevel.asStateFlow()

    internal val _logViewerState = MutableStateFlow(LogViewerUiState())
    val logViewerState: StateFlow<LogViewerUiState> = _logViewerState.asStateFlow()

    /** 日志页当前加载任务；切换来源/筛选时取消上一次读取，避免旧结果覆盖新状态。 */
    internal var logLoadJob: Job? = null

    /** 上一次成功加载的签名，供静默刷新跳过无变化的重复解析。 */
    internal var lastLoadedLogSignature: String? = null

    internal val _updateCheckState = MutableStateFlow<UpdateCheckUiState>(UpdateCheckUiState.Idle)
    val updateCheckState: StateFlow<UpdateCheckUiState> = _updateCheckState.asStateFlow()

    /**
     * 更新弹窗是否可见。与 [updateCheckState] 分开：下载中关掉弹窗只收起界面、不打断下载，
     * 之后再点「版本」行即可按原状态重新亮出来（不必重下已完成的包）。
     */
    internal val _updateCheckVisible = MutableStateFlow(false)
    val updateCheckVisible: StateFlow<Boolean> = _updateCheckVisible.asStateFlow()

    internal val _updateCheckEnabled = MutableStateFlow(updateCheckSettingsRepository.autoCheckEnabled)
    val updateCheckEnabled: StateFlow<Boolean> = _updateCheckEnabled.asStateFlow()

    internal val _updateCheckChannel = MutableStateFlow(updateCheckSettingsRepository.channel)
    val updateCheckChannel: StateFlow<UpdateChannel> = _updateCheckChannel.asStateFlow()

    internal val _updateCheckUseMirror = MutableStateFlow(updateCheckSettingsRepository.useMirror)
    val updateCheckUseMirror: StateFlow<Boolean> = _updateCheckUseMirror.asStateFlow()

    /** 更新包下载协程；重试前先顶掉上一个，避免两路并发写同一状态。 */
    internal var apkDownloadJob: Job? = null

    internal val _keepaliveEnabled = MutableStateFlow(false)
    val keepaliveEnabled: StateFlow<Boolean> = _keepaliveEnabled.asStateFlow()

    internal val _screenOnEnabled = MutableStateFlow(false)
    val screenOnEnabled: StateFlow<Boolean> = _screenOnEnabled.asStateFlow()

    internal val _agentSoundEnabled = MutableStateFlow(false)
    val agentSoundEnabled: StateFlow<Boolean> = _agentSoundEnabled.asStateFlow()

    internal val _liveNotificationEnabled = MutableStateFlow(false)
    val liveNotificationEnabled: StateFlow<Boolean> = _liveNotificationEnabled.asStateFlow()

    internal val _approvalNotificationEnabled = MutableStateFlow(false)
    val approvalNotificationEnabled: StateFlow<Boolean> = _approvalNotificationEnabled.asStateFlow()

    internal val _autoRemoveStaleModels = MutableStateFlow(true)
    val autoRemoveStaleModels: StateFlow<Boolean> = _autoRemoveStaleModels.asStateFlow()

    internal val _startupSessionMode = MutableStateFlow(StartupSessionMode.RECENT_SESSION)
    val startupSessionMode: StateFlow<StartupSessionMode> = _startupSessionMode.asStateFlow()

    internal val _defaultSessionMode = MutableStateFlow(DefaultSessionMode.BUILD)
    val defaultSessionMode: StateFlow<DefaultSessionMode> = _defaultSessionMode.asStateFlow()

    internal val _firstByteTimeoutSec = MutableStateFlow(300)
    val firstByteTimeoutSec: StateFlow<Int> = _firstByteTimeoutSec.asStateFlow()

    internal val _streamIdleTimeoutSec = MutableStateFlow(300)
    val streamIdleTimeoutSec: StateFlow<Int> = _streamIdleTimeoutSec.asStateFlow()

    internal val _maxNetworkRetries = MutableStateFlow(6)
    val maxNetworkRetries: StateFlow<Int> = _maxNetworkRetries.asStateFlow()

    internal val _retryBaseDelayMs = MutableStateFlow(GeneralSettingsRepository.DEFAULT_RETRY_BASE_DELAY_MS)
    val retryBaseDelayMs: StateFlow<Int> = _retryBaseDelayMs.asStateFlow()

    internal val _retryMaxDelayMs = MutableStateFlow(GeneralSettingsRepository.DEFAULT_RETRY_MAX_DELAY_MS)
    val retryMaxDelayMs: StateFlow<Int> = _retryMaxDelayMs.asStateFlow()

    internal val _maxSubagentRunning = MutableStateFlow(GeneralSettingsRepository.DEFAULT_MAX_SUBAGENT_RUNNING)
    val maxSubagentRunning: StateFlow<Int> = _maxSubagentRunning.asStateFlow()

    internal val _enterToSend = MutableStateFlow(false)
    val enterToSend: StateFlow<Boolean> = _enterToSend.asStateFlow()

    internal val _pasteImageDirectUpload = MutableStateFlow(true)
    val pasteImageDirectUpload: StateFlow<Boolean> = _pasteImageDirectUpload.asStateFlow()

    internal val _autoExpandReasoning = MutableStateFlow(false)
    val autoExpandReasoning: StateFlow<Boolean> = _autoExpandReasoning.asStateFlow()

    internal val _showTurnSpeedStats = MutableStateFlow(true)
    val showTurnSpeedStats: StateFlow<Boolean> = _showTurnSpeedStats.asStateFlow()

    internal val _showMessageJumper = MutableStateFlow(true)
    val showMessageJumper: StateFlow<Boolean> = _showMessageJumper.asStateFlow()

    internal val _compactionThresholdPercent = MutableStateFlow(85)
    val compactionThresholdPercent: StateFlow<Int> = _compactionThresholdPercent.asStateFlow()

    internal val _sendFileMaxSizeMb = MutableStateFlow(100)
    val sendFileMaxSizeMb: StateFlow<Int> = _sendFileMaxSizeMb.asStateFlow()

    internal val _goalMaxTurns = MutableStateFlow(50)
    val goalMaxTurns: StateFlow<Int> = _goalMaxTurns.asStateFlow()

    internal val _goalMaxTokens = MutableStateFlow(500_000)
    val goalMaxTokens: StateFlow<Int> = _goalMaxTokens.asStateFlow()

    internal val _deleteExternalWorkspaceSessions = MutableStateFlow(false)
    val deleteExternalWorkspaceSessions: StateFlow<Boolean> = _deleteExternalWorkspaceSessions.asStateFlow()

    internal val _mcpLazyTools = MutableStateFlow(false)
    val mcpLazyTools: StateFlow<Boolean> = _mcpLazyTools.asStateFlow()

    internal val _mcpRequestTimeoutSec =
        MutableStateFlow(GeneralSettingsRepository.DEFAULT_MCP_REQUEST_TIMEOUT_SEC)
    val mcpRequestTimeoutSec: StateFlow<Int> = _mcpRequestTimeoutSec.asStateFlow()

    internal val _themeMode = MutableStateFlow(AppThemeMode.AUTO)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    internal val _themePresetId = MutableStateFlow<String?>(null)
    val themePresetId: StateFlow<String?> = _themePresetId.asStateFlow()

    internal val _dynamicColorEnabled = MutableStateFlow(false)
    val dynamicColorEnabled: StateFlow<Boolean> = _dynamicColorEnabled.asStateFlow()

    internal val _iconColorEnabled = MutableStateFlow(true)
    val iconColorEnabled: StateFlow<Boolean> = _iconColorEnabled.asStateFlow()

    internal val _bubbleStyle = MutableStateFlow(ChatBubbleStyle.DEFAULT_USER)
    val bubbleStyle: StateFlow<ChatBubbleStyle> = _bubbleStyle.asStateFlow()

    internal val _userBubbleStyle = MutableStateFlow(ChatBubbleStyle.DEFAULT_USER)
    val userBubbleStyle: StateFlow<ChatBubbleStyle> = _userBubbleStyle.asStateFlow()

    internal val _assistantBubbleStyle = MutableStateFlow(ChatBubbleStyle.DEFAULT_ASSISTANT)
    val assistantBubbleStyle: StateFlow<ChatBubbleStyle> = _assistantBubbleStyle.asStateFlow()

    /** 聊天页自定义背景图文件路径（null=未设置），供设置弹窗展示与预览。 */
    internal val _backgroundImagePath = MutableStateFlow<String?>(null)
    val backgroundImagePath: StateFlow<String?> = _backgroundImagePath.asStateFlow()

    /** 背景图蒙版强度（底色 overlay 不透明度，0~0.85），实时写 DataStore，聊天页底图同步变化。 */
    internal val _backgroundAlpha = MutableStateFlow(BackgroundSettingsRepository.DEFAULT_MASK)
    val backgroundAlpha: StateFlow<Float> = _backgroundAlpha.asStateFlow()

    /** 背景呈现方式（铺满裁切 / 完整显示 / 底部立绘）。 */
    internal val _backgroundMode = MutableStateFlow(BackgroundMode.COVER_CROP)
    val backgroundMode: StateFlow<BackgroundMode> = _backgroundMode.asStateFlow()

    /** 立绘高度（占面板高度比例，仅 PORTRAIT 模式生效）。 */
    internal val _backgroundPortraitHeight = MutableStateFlow(BackgroundSettingsRepository.DEFAULT_PORTRAIT_HEIGHT)
    val backgroundPortraitHeight: StateFlow<Float> = _backgroundPortraitHeight.asStateFlow()

    // 设置页背景：专用图（可选）+ 是否生效。生效时设置页整页铺图，未设置专用图则沿用聊天页那张。
    internal val _settingsBackgroundImagePath = MutableStateFlow<String?>(null)
    val settingsBackgroundImagePath: StateFlow<String?> = _settingsBackgroundImagePath.asStateFlow()


    internal val _settingsBackgroundEnabled = MutableStateFlow(false)
    val settingsBackgroundEnabled: StateFlow<Boolean> = _settingsBackgroundEnabled.asStateFlow()

    /** 全局显示开关：开启后侧边栏会话与设置页卡片也显示背景图。 */
    internal val _globalDisplayEnabled = MutableStateFlow(true)
    val globalDisplayEnabled: StateFlow<Boolean> = _globalDisplayEnabled.asStateFlow()

    /** 当前完整外观配置（主题包槽位 + 个人背景 + 配色来源），供主题包设置面板预览与选择。 */
    internal val _appearanceConfiguration = MutableStateFlow(AppearanceConfiguration.Default)
    val appearanceConfiguration: StateFlow<AppearanceConfiguration> = _appearanceConfiguration.asStateFlow()

    /** 当前已启用插件声明的全部主题包。 */
    internal val _availableThemePacks = MutableStateFlow<List<PluginTheme>>(emptyList())
    val availableThemePacks: StateFlow<List<PluginTheme>> = _availableThemePacks.asStateFlow()

    /** 插件列表是否已从磁盘加载完，主题包面板据此区分加载中与空列表。 */
    val themePacksLoaded: StateFlow<Boolean> = pluginManager.isLoaded

    /** 主题包切换进行中，避免连续点击造成并发事务。 */
    internal val _themePackBusy = MutableStateFlow(false)
    val themePackBusy: StateFlow<Boolean> = _themePackBusy.asStateFlow()

    /** 蒙版强度落盘的节流 job，见 [setBackgroundAlpha]。 */
    internal var backgroundAlphaWriteJob: Job? = null

    internal val _chatFontSizeSp = MutableStateFlow(AppearanceSettingsRepository.DEFAULT_CHAT_FONT_SIZE_SP)
    val chatFontSizeSp: StateFlow<Int> = _chatFontSizeSp.asStateFlow()

    internal val _inputFontSizeSp = MutableStateFlow(AppearanceSettingsRepository.DEFAULT_INPUT_FONT_SIZE_SP)
    val inputFontSizeSp: StateFlow<Int> = _inputFontSizeSp.asStateFlow()

    internal val _uiFontScale = MutableStateFlow(AppearanceSettingsRepository.DEFAULT_UI_FONT_SCALE)
    val uiFontScale: StateFlow<Float> = _uiFontScale.asStateFlow()

    /** 界面密度档（紧凑/标准/舒适），作用于间距/圆角/组件高度（dp）。默认标准档。 */
    internal val _uiDensity = MutableStateFlow(UIDensity.STANDARD)
    val uiDensity: StateFlow<UIDensity> = _uiDensity.asStateFlow()

    /** 界面字体路径（空串=系统默认），全局生效。 */
    internal val _uiFontPath = MutableStateFlow("")
    val uiFontPath: StateFlow<String> = _uiFontPath.asStateFlow()

    /**
     * 圆角风格档位（0 紧凑 / 1 标准 / 2 舒适），作用于卡片、按钮、输入框、气泡、图片五处。
     * 设置页只暴露这三档基础档，分项圆角交给外观插件深度自定义。
     */
    internal val _cornerStyleIndex = MutableStateFlow(DEFAULT_CORNER_STYLE_INDEX)
    val cornerStyleIndex: StateFlow<Int> = _cornerStyleIndex.asStateFlow()

    /** 侧边栏文件树显示偏好（文件名显示/隐藏文件/缩进密度/弱化着色），默认与历史行为一致。 */
    internal val _fileTreeDisplayPrefs = MutableStateFlow(FileTreeDisplayPrefs.Default)
    val fileTreeDisplayPrefs: StateFlow<FileTreeDisplayPrefs> = _fileTreeDisplayPrefs.asStateFlow()

    /** 代码块字体大小（sp），与聊天字号分开调，默认跟随现有代码块字号 13sp。 */
    internal val _codeFontSizeSp = MutableStateFlow(AppearanceSettingsRepository.DEFAULT_CODE_FONT_SIZE_SP)
    val codeFontSizeSp: StateFlow<Int> = _codeFontSizeSp.asStateFlow()

    /** 代码块自动换行（默认关）。 */
    internal val _codeWrapEnabled = MutableStateFlow(AppearanceSettingsRepository.DEFAULT_CODE_WRAP_ENABLED)
    val codeWrapEnabled: StateFlow<Boolean> = _codeWrapEnabled.asStateFlow()

    /** 代码块自动折叠（默认开）。 */
    internal val _codeAutoFoldEnabled = MutableStateFlow(AppearanceSettingsRepository.DEFAULT_CODE_AUTO_FOLD_ENABLED)
    val codeAutoFoldEnabled: StateFlow<Boolean> = _codeAutoFoldEnabled.asStateFlow()

    /** 代码块显示行号（默认开）。 */
    internal val _codeShowLineNumber = MutableStateFlow(AppearanceSettingsRepository.DEFAULT_CODE_SHOW_LINE_NUMBER)
    val codeShowLineNumber: StateFlow<Boolean> = _codeShowLineNumber.asStateFlow()

    /** 三档字号落盘的节流 job（滑块拖动防积压），见 [setChatFontSizeSp] 等。 */
    internal var fontWriteJob: Job? = null

    /** 技能默认安装作用域（默认项目级），由系统提示词注入指引 AI。 */
    internal val _defaultSkillInstallScope = MutableStateFlow(SkillInstallSettingsRepository.DEFAULT_SCOPE)
    val defaultSkillInstallScope: StateFlow<SkillScope> = _defaultSkillInstallScope.asStateFlow()

    /** 用户选择的应用语言 tag（null 表示跟随系统）。 */
    internal val _languageTag = MutableStateFlow<String?>(null)
    val languageTag: StateFlow<String?> = _languageTag.asStateFlow()

    internal val _mcpEntries = MutableStateFlow<List<McpServerEntry>>(emptyList())
    val mcpEntries: StateFlow<List<McpServerEntry>> = _mcpEntries.asStateFlow()

    internal val _skills = MutableStateFlow<List<SkillUiEntry>>(emptyList())
    val skills: StateFlow<List<SkillUiEntry>> = _skills.asStateFlow()

    internal val _skillSaveState = MutableStateFlow<SkillSaveState>(SkillSaveState.Idle)
    val skillSaveState: StateFlow<SkillSaveState> = _skillSaveState.asStateFlow()

    internal val _skillImportState = MutableStateFlow<SkillImportState>(SkillImportState.Idle)
    val skillImportState: StateFlow<SkillImportState> = _skillImportState.asStateFlow()

    /**
     * 正在删除的技能名集合（空集合表示没有删除在进行）。
     * 用集合而非单个名字：批量删除时逐条删除、逐条移除，UI 可据此显示进度并保持弹窗转圈。
     */
    internal val _skillDeleting = MutableStateFlow<Set<String>>(emptySet())
    val skillDeleting: StateFlow<Set<String>> = _skillDeleting.asStateFlow()

    internal val _subAgents = MutableStateFlow<List<SubAgentUiEntry>>(emptyList())
    val subAgents: StateFlow<List<SubAgentUiEntry>> = _subAgents.asStateFlow()

    internal val _subAgentSaveState = MutableStateFlow<SubAgentSaveState>(SubAgentSaveState.Idle)
    val subAgentSaveState: StateFlow<SubAgentSaveState> = _subAgentSaveState.asStateFlow()

    /** 正在删除的子代理名集合（空集合表示没有删除在进行，语义同 [skillDeleting]）。 */
    internal val _subAgentDeleting = MutableStateFlow<Set<String>>(emptySet())
    val subAgentDeleting: StateFlow<Set<String>> = _subAgentDeleting.asStateFlow()

    val mcpStatuses: StateFlow<List<McpServerStatus>> = mcpManager.statuses

    internal val _mcpReloading = MutableStateFlow(false)
    val mcpReloading: StateFlow<Boolean> = _mcpReloading.asStateFlow()

    internal val _mcpAuthState = MutableStateFlow(McpAuthUiState())
    val mcpAuthState: StateFlow<McpAuthUiState> = _mcpAuthState.asStateFlow()

    internal val _mcpImportState = MutableStateFlow(McpImportUiState())
    val mcpImportState: StateFlow<McpImportUiState> = _mcpImportState.asStateFlow()

    internal val _fetchState = MutableStateFlow<FetchState>(FetchState.Idle)
    val fetchState: StateFlow<FetchState> = _fetchState.asStateFlow()

    /** ChatGPT 订阅 / Grok 订阅 OAuth 登录进度与结果。 */
    internal val _subscriptionLoginState = MutableStateFlow(SubscriptionLoginState())
    val subscriptionLoginState: StateFlow<SubscriptionLoginState> = _subscriptionLoginState.asStateFlow()
    internal var subscriptionLoginJob: kotlinx.coroutines.Job? = null








    internal val _syncAllState = MutableStateFlow<SyncAllState>(SyncAllState())
    val syncAllState: StateFlow<SyncAllState> = _syncAllState.asStateFlow()

    internal val _testResults = MutableStateFlow<Map<String, ModelTestResult>>(emptyMap())
    val testResults: StateFlow<Map<String, ModelTestResult>> = _testResults.asStateFlow()

    /** 模型元数据缓存，键为 [modelMetadataKey]（渠道 + 模型）——单价与能力都可能因渠道而异。 */
    internal val _modelMetadata = MutableStateFlow<Map<String, ModelMetadata>>(emptyMap())
    val modelMetadata: StateFlow<Map<String, ModelMetadata>> = _modelMetadata.asStateFlow()

    /**
     * 模型列表接口响应里自带的元数据（上下文长度、能力等），键为 [modelMetadataKey]。
     * 作为优先于内置目录、低于用户自定义的中间层。单独持有并跨 re-resolve 存活：
     * 否则 [resolveModelMetadata] / [loadAllModelMetadata] 重算时会用目录结果覆盖掉接口层。
     * 仅内存缓存，不落盘——重新拉取即刷新，与目录每日同步的定位一致。
     */
    internal val _fetchedMetadata = MutableStateFlow<Map<String, ModelMetadata>>(emptyMap())

    internal val _testing = MutableStateFlow<Set<String>>(emptySet())
    val testing: StateFlow<Set<String>> = _testing.asStateFlow()

    internal val _dashboardTestState = MutableStateFlow<ProviderDashboardState>(ProviderDashboardState.Idle)
    val dashboardTestState: StateFlow<ProviderDashboardState> = _dashboardTestState.asStateFlow()

    internal val _dashboardScripts = MutableStateFlow<List<String>>(emptyList())
    /** 可用面板脚本文件名（打开脚本选择器时经 [loadDashboardScripts] 异步加载）。 */
    val dashboardScripts: StateFlow<List<String>> = _dashboardScripts.asStateFlow()

    internal val _providerDashboards = MutableStateFlow<Map<String, ProviderDashboardState>>(emptyMap())
    val providerDashboards: StateFlow<Map<String, ProviderDashboardState>> = _providerDashboards.asStateFlow()

    internal val _globalRules = MutableStateFlow<List<PermissionRule>>(emptyList())
    val globalRules: StateFlow<List<PermissionRule>> = _globalRules.asStateFlow()

    internal val _projectRules = MutableStateFlow<List<PermissionRule>>(emptyList())
    val projectRules: StateFlow<List<PermissionRule>> = _projectRules.asStateFlow()

    val currentProjectName: StateFlow<String?> = permissionRulesRepository.currentProjectNameFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    internal val _disableSafetyInterception = MutableStateFlow(false)
    val disableSafetyInterception: StateFlow<Boolean> = _disableSafetyInterception.asStateFlow()

    internal val _globalAutoApprove = MutableStateFlow(false)
    val globalAutoApprove: StateFlow<Boolean> = _globalAutoApprove.asStateFlow()

    internal val _activeProfileId = MutableStateFlow(ContainerProfile.BUILTIN_ID)
    val activeProfileId: StateFlow<String> = _activeProfileId.asStateFlow()

    internal val _defaultContainerId = MutableStateFlow(ContainerProfile.BUILTIN_ID)
    val defaultContainerId: StateFlow<String> = _defaultContainerId.asStateFlow()

    internal val _customProfiles = MutableStateFlow<List<ContainerProfile>>(emptyList())
    val customProfiles: StateFlow<List<ContainerProfile>> = _customProfiles.asStateFlow()

    /** 全部 profile（内置 Alpine 也作为普通一项持久化在列表里，首次启动自动写入）。 */
    val profiles: StateFlow<List<ContainerProfile>> = customProfiles
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, listOf(ContainerProfile.BUILTIN_ALPINE))

    /** 各容器已识别的系统类型（profile id → os id），UI 据此显示对应系统图标。 */
    val containerOsMap: StateFlow<Map<String, String>> = containerOsDetector.osMap

    /** 公告内容（跟随界面语言），与 [containerAnnouncementOutdated] 配套供弹窗渲染。 */
    internal val _containerAnnouncementText = MutableStateFlow("")
    val containerAnnouncementText: StateFlow<String> = _containerAnnouncementText.asStateFlow()

    /** 公告是否需要弹出：本地未存哈希或与当前内容哈希不一致（内容更新过）时为 true。 */
    internal val _containerAnnouncementOutdated = MutableStateFlow(false)
    val containerAnnouncementOutdated: StateFlow<Boolean> = _containerAnnouncementOutdated.asStateFlow()

    /** 「提示词」页公告内容（跟随界面语言），与 [promptsAnnouncementOutdated] 配套供弹窗渲染。 */
    internal val _promptsAnnouncementText = MutableStateFlow("")
    val promptsAnnouncementText: StateFlow<String> = _promptsAnnouncementText.asStateFlow()

    /** 「提示词」页公告是否需要弹出：本地未存哈希或与当前内容哈希不一致（内容更新过）时为 true。 */
    internal val _promptsAnnouncementOutdated = MutableStateFlow(false)
    val promptsAnnouncementOutdated: StateFlow<Boolean> = _promptsAnnouncementOutdated.asStateFlow()

    internal val _imageCatalog = MutableStateFlow<List<ContainerImageEntry>>(emptyList())
    val imageCatalog: StateFlow<List<ContainerImageEntry>> = _imageCatalog.asStateFlow()

    /** 全局下载源 id 列表（来自目录 JSON 的 sources 键，保持顺序），供右上角切换。 */
    internal val _imageSourceOptions = MutableStateFlow<List<String>>(emptyList())
    val imageSourceOptions: StateFlow<List<String>> = _imageSourceOptions.asStateFlow()

    /** 当前选中的下载源（默认官方）。 */
    internal val _selectedImageSource = MutableStateFlow("official")
    val selectedImageSource: StateFlow<String> = _selectedImageSource.asStateFlow()

    /** 已下载/已安装的镜像记录（entryId → 记录），跨重启保留。 */
    internal val _downloadedImages = MutableStateFlow<Map<String, DownloadedImageRecord>>(emptyMap())
    val downloadedImages: StateFlow<Map<String, DownloadedImageRecord>> = _downloadedImages.asStateFlow()

    /** 当前选中源下无下载 URL 的镜像 id（如腾讯云不提供 Ubuntu），UI 据此禁用下载按钮。 */
    internal val _sourceUnavailableIds = MutableStateFlow<Set<String>>(emptySet())
    val sourceUnavailableIds: StateFlow<Set<String>> = _sourceUnavailableIds.asStateFlow()

    /**
     * 运行时探测到的精确版本（entryId → 版本号，如 Debian 的 `12.15`）。
     * 只有配了 versionPath 且探测成功的条目会出现在表中；其余条目 UI 回退到内置版本号。
     */
    internal val _imageVersions = MutableStateFlow<Map<String, String>>(emptyMap())
    val imageVersions: StateFlow<Map<String, String>> = _imageVersions.asStateFlow()

    internal val _containerImageDownload = MutableStateFlow<ContainerImageDownloadUiState>(ContainerImageDownloadUiState.Idle)
    val containerImageDownload: StateFlow<ContainerImageDownloadUiState> = _containerImageDownload.asStateFlow()

    /** 正在重置的容器（含已删条目数），为 null 说明不在重置。UI 据此弹进度框。 */
    internal val _containerReset = MutableStateFlow<ContainerResetUiState?>(null)
    val containerReset: StateFlow<ContainerResetUiState?> = _containerReset.asStateFlow()

    /** 当前下载任务句柄，取消下载时 cancel 它（底层 OkHttp call 同步中断）。 */
    internal var downloadJob: kotlinx.coroutines.Job? = null

    /** 当前执行模式（本地 PRoot / 远程 SSH），供 UI 判断是否显示远程连接指示器。 */
    val executionMode: StateFlow<ExecutionMode> = executionModeHolder.mode

    /** 远程 SSH 连接状态，供 UI 显示指示器。 */
    val connectionState: StateFlow<ConnectionState> = remoteSshConnection.connectionState

    /** Token 统计：当前选中的统计周期。 */
    internal val _tokenStatsPeriod = MutableStateFlow(TokenStatsPeriod.LAST_7_DAYS)
    val tokenStatsPeriod: StateFlow<TokenStatsPeriod> = _tokenStatsPeriod.asStateFlow()

    /** Token 统计：周期内汇总、趋势、渠道、模型、明细的组合状态。 */
    internal val _tokenStats = MutableStateFlow(TokenStatsUiState())
    val tokenStats: StateFlow<TokenStatsUiState> = _tokenStats.asStateFlow()

    /** Token 统计：调用明细分页页码（0 起）。 */
    internal val _tokenStatsPage = MutableStateFlow(0)

    /** Token 统计：渠道分页页码（0 起）。 */
    internal val _providerStatsPage = MutableStateFlow(0)

    /** Token 统计：模型分页页码（0 起）。 */
    internal val _modelStatsPage = MutableStateFlow(0)

    /** Token 统计：供应商筛选（null 为全部）。 */
    internal val _filterProviderId = MutableStateFlow<String?>(null)
    val filterProviderId: StateFlow<String?> = _filterProviderId.asStateFlow()

    /** Token 统计：模型筛选（null 为全部）。 */
    internal val _filterModel = MutableStateFlow<String?>(null)
    val filterModel: StateFlow<String?> = _filterModel.asStateFlow()

    /** Token 统计：调用类型筛选（null 为全部）。 */
    internal val _filterCallKind = MutableStateFlow<String?>(null)

    /** Token 统计：调用状态筛选（null 为全部）。 */
    internal val _filterCallStatus = MutableStateFlow<String?>(null)

    /** 工作区已配置的远程连接通道，供容器镜像 SSH 模式下拉复用。 */
    val remoteConnections: StateFlow<List<RemoteConnection>> = remoteRepository.getConnections()
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())

    init {
        initializeSettings()
    }










































    // ── 检查更新 ──


    /** 应用内安装是否可用：正式包与测试变体（debug/beta）都开放，测试变体用于验证更新链路。 */
    val inAppInstallSupported: Boolean
        get() = context.packageName == RELEASE_APPLICATION_ID ||
            context.packageName.endsWith(".debug") || context.packageName.endsWith(".beta")

    /** 是否支持检查更新：正式包与 debug 包支持，beta 测试包不参与检查更新。 */
    val updateCheckSupported: Boolean
        get() = context.packageName == RELEASE_APPLICATION_ID ||
            context.packageName.endsWith(".debug")
































































































































































}

/** 读取公告 md（zh 用中文版，其余英文版）；跟随系统语言时按系统语言判断。读取失败返回空串（空内容不弹窗）。 */
internal fun loadContainerAnnouncement(context: Context, languageTag: String?): String {
    val lang = languageTag?.takeIf { it.isNotBlank() } ?: java.util.Locale.getDefault().language
    val zh = lang.startsWith("zh", ignoreCase = true)
    return runCatching {
        context.assets.open("announcements/container-guide.${if (zh) "zh" else "en"}.md")
            .bufferedReader().use { it.readText() }
    }.getOrDefault("")
}

/** 读取「提示词」页公告 md（zh 用中文版，其余英文版）；读取失败返回空串（空内容不弹窗）。 */
internal fun loadPromptsAnnouncement(context: Context, languageTag: String?): String {
    val lang = languageTag?.takeIf { it.isNotBlank() } ?: java.util.Locale.getDefault().language
    val zh = lang.startsWith("zh", ignoreCase = true)
    return runCatching {
        context.assets.open("announcements/prompts-guide.${if (zh) "zh" else "en"}.md")
            .bufferedReader().use { it.readText() }
    }.getOrDefault("")
}

/** SHA-256 十六进制摘要，用于公告内容比对：内容更新则哈希变，自动重新弹出。 */
internal fun sha256(text: String): String =
    java.security.MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }

/** 文件名的扩展名（小写，不含点）是否在 [exts] 白名单内。 */
internal fun String.hasExtension(exts: Set<String>): Boolean {
    val dot = lastIndexOf('.')
    if (dot < 0 || dot == length - 1) return false
    return substring(dot + 1).lowercase() in exts
}

/**
 * 远程模式下技能/子代理清单的“暂不可用”是否属于瞬态：
 * - 刚启动/刚切换模式时 SSH 配置或主目录尚未就绪（异常文案标识）；
 * - 读取过程中连接身份变化（刚好连上或重连，见 [RemoteAgentConfigIdentityChangedException]）。
 * 这两类后续会被连接就绪/文件变更监听重扫补齐，不应按故障打 WARN。
 */
internal fun isTransientRemoteConfigError(error: java.io.IOException): Boolean =
    error is RemoteAgentConfigIdentityChangedException ||
        error.message == "SSH configuration unavailable" ||
        error.message == "SSH home unavailable"
