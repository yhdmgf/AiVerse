package com.aiverse.feature.settings.presentation.component

import com.aiverse.core.ui.LiquidGlassPageHost
import com.aiverse.core.ui.liquidGlassTopBar
import androidx.compose.ui.graphics.Color
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.feature.onboarding.domain.OnboardingStep
import com.aiverse.feature.onboarding.presentation.onboardingTarget
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import com.aiverse.core.ui.BatchDeleteConfirmDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.FloatingTabBar
import com.aiverse.core.ui.FloatingTabItem
import com.aiverse.feature.settings.data.local.CustomModelMetadataStore
import com.aiverse.feature.settings.data.local.ProviderPreset
import com.aiverse.feature.settings.domain.model.AIProviderConfig
import com.aiverse.feature.settings.domain.model.DEFAULT_PROVIDER_MAX_CONCURRENT_REQUESTS
import com.aiverse.feature.settings.domain.model.KeyRotationStrategy
import com.aiverse.feature.settings.domain.model.ModelMetadata
import com.aiverse.feature.settings.domain.model.ProviderKey
import com.aiverse.feature.settings.domain.model.ProviderType
import com.aiverse.feature.settings.data.repository.ProxyConfig
import com.aiverse.feature.settings.domain.model.ProxyType
import com.aiverse.feature.settings.domain.model.mergeModelMetadata
import com.aiverse.feature.settings.domain.model.modelMetadataKey
import com.aiverse.feature.settings.domain.model.sanitized
import com.aiverse.feature.settings.presentation.FetchState
import com.aiverse.feature.settings.presentation.SettingsViewModel
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import compose.icons.FeatherIcons
import compose.icons.feathericons.ArrowLeft
import compose.icons.feathericons.CheckSquare
import android.widget.Toast
import compose.icons.feathericons.Cpu
import compose.icons.feathericons.DownloadCloud
import compose.icons.feathericons.Eye
import compose.icons.feathericons.EyeOff
import compose.icons.feathericons.Folder
import compose.icons.feathericons.Play
import compose.icons.feathericons.Plus
import compose.icons.feathericons.Sliders
import compose.icons.feathericons.Trash2
import compose.icons.feathericons.X
import com.aiverse.feature.settings.domain.model.ProviderDashboardState
import androidx.compose.ui.res.stringResource
import com.aiverse.R
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.aiverse.feature.settings.data.auth.SubscriptionCredentials
import com.aiverse.feature.settings.data.auth.SubscriptionLoginStatus
import com.aiverse.feature.settings.domain.model.defaultSubscriptionBaseUrl
import com.aiverse.feature.settings.presentation.balanceConfigFor
import com.aiverse.feature.settings.presentation.cancelSubscriptionLogin
import com.aiverse.feature.settings.presentation.clearDashboardTestState
import com.aiverse.feature.settings.presentation.clearTestResults
import com.aiverse.feature.settings.presentation.fetchModels
import com.aiverse.feature.settings.presentation.loadDashboardScripts
import com.aiverse.feature.settings.presentation.loginSubscription
import com.aiverse.feature.settings.presentation.resetFetchState
import com.aiverse.feature.settings.presentation.resetSubscriptionLoginState
import com.aiverse.feature.settings.presentation.resolveAutoModelMetadata
import com.aiverse.feature.settings.presentation.resolveModelMetadata
import com.aiverse.feature.settings.presentation.testDashboardScript
import com.aiverse.feature.settings.presentation.testModel
import com.aiverse.feature.settings.presentation.testProxy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderEditorScreen(
    viewModel: SettingsViewModel,
    initialProvider: AIProviderConfig?,
    onNavigateBack: () -> Unit,
    onSave: (AIProviderConfig) -> Unit,
    /**
     * 从预设库新建时预填的名称/类型/Base URL/模型列表；
     * 仅当 [initialProvider] 为 null（新建场景）时生效。
     */
    presetPrefill: ProviderPreset? = null,
    initialTab: Int = 0,
    onboardingStep: OnboardingStep? = null,
    onOnboardingModelAdded: (() -> Unit)? = null,
    onOnboardingDismissFetchDialog: (() -> Unit)? = null
) {
    val t = LocalUIDensityTokens.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val presetType by remember {
        mutableStateOf(presetPrefill?.type?.let { runCatching { ProviderType.valueOf(it) }.getOrNull() })
    }
    var name by remember { mutableStateOf(initialProvider?.name ?: presetPrefill?.name ?: "") }
    var apiKey by remember { mutableStateOf(initialProvider?.apiKey ?: "") }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var multiKeyEnabled by remember { mutableStateOf(initialProvider?.multiKeyEnabled ?: false) }
    val apiKeys = remember { mutableStateListOf<ProviderKey>().apply { addAll(initialProvider?.apiKeys ?: emptyList()) } }
    var keyRotationStrategy by remember { mutableStateOf(initialProvider?.keyRotationStrategy ?: KeyRotationStrategy.SEQUENTIAL) }
    var keyCooldownMinutes by remember { mutableIntStateOf(initialProvider?.keyCooldownMinutes ?: 5) }
    var keySwitchStatusCodes by remember {
        mutableStateOf(initialProvider?.keySwitchStatusCodes?.joinToString(",") ?: "")
    }
    var maxConcurrentRequests by remember {
        mutableStateOf((initialProvider?.maxConcurrentRequests ?: DEFAULT_PROVIDER_MAX_CONCURRENT_REQUESTS).toString())
    }
    var baseUrl by remember { mutableStateOf(initialProvider?.baseUrl ?: presetPrefill?.baseUrl ?: "") }
    var useFullUrl by remember { mutableStateOf(initialProvider?.useFullUrl ?: false) }
    var useResponseApi by remember { mutableStateOf(initialProvider?.useResponseApi ?: false) }
    var useResponseWebSocket by remember { mutableStateOf(initialProvider?.useResponseWebSocket ?: false) }
    var anthropicCacheBreakpoints by remember { mutableStateOf(initialProvider?.anthropicCacheBreakpoints ?: true) }
    var openaiChatCacheKey by remember { mutableStateOf(initialProvider?.openaiChatCacheKey ?: false) }
    var dashboardScriptPath by remember { mutableStateOf(initialProvider?.dashboardScriptPath ?: "") }
    val scriptParams = remember {
        mutableStateListOf<Pair<String, String>>().apply {
            addAll(initialProvider?.scriptParams?.toList() ?: emptyList())
        }
    }
    val customHeaders = remember {
        mutableStateListOf<Pair<String, String>>().apply {
            addAll(initialProvider?.customHeaders?.toList() ?: emptyList())
        }
    }
    var proxyEnabled by remember { mutableStateOf(initialProvider?.proxyEnabled ?: false) }
    var proxyType by remember { mutableStateOf(initialProvider?.proxyType ?: ProxyType.HTTP) }
    var proxyHost by remember { mutableStateOf(initialProvider?.proxyHost ?: "") }
    var proxyPort by remember { mutableIntStateOf(initialProvider?.proxyPort ?: 0) }
    var proxyUsername by remember { mutableStateOf(initialProvider?.proxyUsername ?: "") }
    var proxyPassword by remember { mutableStateOf(initialProvider?.proxyPassword ?: "") }
    var isEnabled by remember { mutableStateOf(initialProvider?.isEnabled ?: true) }
    var type by remember { mutableStateOf(initialProvider?.type ?: presetType ?: ProviderType.OPENAI) }
    var subscriptionCreds by remember {
        mutableStateOf(
            SubscriptionCredentials(
                accessToken = initialProvider?.subscriptionAccessToken ?: "",
                refreshToken = initialProvider?.subscriptionRefreshToken ?: "",
                expiresAtMillis = initialProvider?.subscriptionExpiresAt ?: 0L,
                accountId = initialProvider?.subscriptionAccountId ?: "",
                email = initialProvider?.subscriptionEmail ?: "",
                plan = initialProvider?.subscriptionPlan ?: ""
            )
        )
    }
    val subscriptionLoginState by viewModel.subscriptionLoginState.collectAsStateWithLifecycle()
    var showLogoutConfirm by remember { mutableStateOf(false) }
    val providerId = remember { initialProvider?.id ?: System.currentTimeMillis().toString() }
    val models = remember {
        mutableStateListOf<String>().apply {
            addAll(initialProvider?.models ?: presetPrefill?.models ?: emptyList())
        }
    }
    val customMetadataStore = remember { CustomModelMetadataStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var customMetadata by remember { mutableStateOf<Map<String, ModelMetadata>>(emptyMap()) }
    var editingModel by remember { mutableStateOf<String?>(null) }
    val pagerState = rememberPagerState(initialPage = initialTab) { 2 }
    LaunchedEffect(initialTab) {
        if (pagerState.currentPage != initialTab) {
            pagerState.animateScrollToPage(initialTab)
        }
    }
    var showTypeSheet by remember { mutableStateOf(false) }
    var showAddModelSheet by remember { mutableStateOf(false) }
    var showFetchDialog by remember { mutableStateOf(false) }
    var showScriptPickerSheet by remember { mutableStateOf(false) }
    var showProxyPage by remember { mutableStateOf(false) }
    var showKeysPage by remember { mutableStateOf(false) }
    var showHeadersSheet by remember { mutableStateOf(false) }
    var showScriptParamsSheet by remember { mutableStateOf(false) }
    var fetchDialogKey by remember { mutableIntStateOf(0) }

    // 两个 tab 的滚动状态提升到页面层，聚合出「是否正在滚动」供底部 tab栏滚动弱化（同 Git 页面）。
    val configScrollState = rememberScrollState()
    val modelsListState = rememberLazyListState()
    var modelsOrderDirty by remember { mutableStateOf(false) }
    val tabsScrolling by remember {
        derivedStateOf {
            configScrollState.isScrollInProgress || modelsListState.isScrollInProgress
        }
    }

    val fetchState by viewModel.fetchState.collectAsStateWithLifecycle()
    val autoRemoveStaleModels by viewModel.autoRemoveStaleModels.collectAsStateWithLifecycle()
    val testResults by viewModel.testResults.collectAsStateWithLifecycle()
    val testing by viewModel.testing.collectAsStateWithLifecycle()
    val proxyTestState by viewModel.proxyTestState.collectAsStateWithLifecycle()
    val dashboardTestState by viewModel.dashboardTestState.collectAsStateWithLifecycle()
    val dashboardScripts by viewModel.dashboardScripts.collectAsStateWithLifecycle()
    val modelMetadata by viewModel.modelMetadata.collectAsStateWithLifecycle()
    // 订阅登录状态在下方 LaunchedEffect 中消费；这里单独收集避免未使用告警。
    val modelIdSet by remember {
        derivedStateOf { models.toSet() }
    }

    DisposableEffect(Unit) {
        viewModel.resetFetchState()
        viewModel.clearTestResults()
        viewModel.clearDashboardTestState()
        onDispose {
            viewModel.resetFetchState()
            viewModel.clearTestResults()
            viewModel.clearDashboardTestState()
            viewModel.cancelSubscriptionLogin()
            viewModel.resetSubscriptionLoginState()
        }
    }

    LaunchedEffect(type, modelIdSet) {
        viewModel.resolveModelMetadata(providerId, type, models.toList())
    }

    LaunchedEffect(onboardingStep) {
        if (onboardingStep == OnboardingStep.SIMULATE_FETCH_DIALOG) {
            fetchDialogKey++
            showFetchDialog = true
        }
    }

    LaunchedEffect(providerId) {
        customMetadata = customMetadataStore.all()
    }

    fun currentConfig() = AIProviderConfig(
        id = providerId,
        name = name.ifEmpty { context.getString(R.string.provider_new) },
        type = type,
        apiKey = apiKey,
        multiKeyEnabled = multiKeyEnabled,
        apiKeys = apiKeys.toList(),
        keyRotationStrategy = keyRotationStrategy,
        keyCooldownMinutes = keyCooldownMinutes,
        keySwitchStatusCodes = keySwitchStatusCodes.split(",").mapNotNull { it.trim().toIntOrNull() },
        maxConcurrentRequests = maxConcurrentRequests.toIntOrNull()
            ?.coerceAtLeast(0)
            ?: if (maxConcurrentRequests.isBlank()) DEFAULT_PROVIDER_MAX_CONCURRENT_REQUESTS else Int.MAX_VALUE,
        baseUrl = baseUrl.ifBlank {
            if (type.isSubscription) defaultSubscriptionBaseUrl(type) else defaultProviderBaseUrl(type)
        },
        useFullUrl = useFullUrl,
        isEnabled = isEnabled,
        defaultModel = initialProvider?.defaultModel ?: "",
        models = models.toList(),
        selectedModel = initialProvider?.selectedModel ?: "",
        useResponseApi = useResponseApi,
        useResponseWebSocket = useResponseWebSocket,
        anthropicCacheBreakpoints = anthropicCacheBreakpoints,
        openaiChatCacheKey = openaiChatCacheKey,
        dashboardScriptPath = dashboardScriptPath,
        dashboardRefreshInterval = initialProvider?.dashboardRefreshInterval ?: 5,
        customHeaders = customHeaders.filter { it.first.isNotBlank() }.toMap(),
        sortOrder = initialProvider?.sortOrder ?: -1,
        pinned = initialProvider?.pinned ?: false,
        proxyEnabled = proxyEnabled,
        proxyType = proxyType,
        proxyHost = proxyHost,
        proxyPort = proxyPort,
        proxyUsername = proxyUsername,
        proxyPassword = proxyPassword,
        scriptParams = scriptParams.filter { it.first.isNotBlank() }.toMap(),
        subscriptionAccessToken = subscriptionCreds.accessToken,
        subscriptionRefreshToken = subscriptionCreds.refreshToken,
        subscriptionExpiresAt = subscriptionCreds.expiresAtMillis,
        subscriptionAccountId = subscriptionCreds.accountId,
        subscriptionEmail = subscriptionCreds.email,
        subscriptionPlan = subscriptionCreds.plan
    ).sanitized()

    // 新建场景下判断用户是否填写了实质内容：名称、API Key、Base URL 任一非空白，或已添加模型 / DIY 脚本参数。
    // 全空白时退出编辑页（防止新建一个名为「默认供应商」的空记录）。
    fun hasSubstantiveInput(): Boolean =
        initialProvider != null ||
            name.isNotBlank() ||
            apiKey.isNotBlank() ||
            apiKeys.any { it.value.isNotBlank() } ||
            baseUrl.isNotBlank() ||
            dashboardScriptPath.isNotBlank() ||
            scriptParams.any { it.first.isNotBlank() } ||
            customHeaders.any { it.first.isNotBlank() } ||
            models.isNotEmpty()

    var lastSubmittedConfig by remember {
        mutableStateOf(if (initialProvider != null) currentConfig() else null)
    }

    fun saveCurrent() {
        if (!hasSubstantiveInput()) return
        val config = currentConfig()
        if (config == lastSubmittedConfig) return
        onSave(config)
        lastSubmittedConfig = config
    }

    LaunchedEffect(subscriptionLoginState) {
        val st = subscriptionLoginState
        if (st.providerType == type && st.status == SubscriptionLoginStatus.SUCCESS) {
            val creds = st.credentials
            if (creds != null) {
                subscriptionCreds = creds
                val cfg = currentConfig().copy(
                    subscriptionAccessToken = creds.accessToken,
                    subscriptionRefreshToken = creds.refreshToken,
                    subscriptionExpiresAt = creds.expiresAtMillis,
                    subscriptionAccountId = creds.accountId,
                    subscriptionEmail = creds.email,
                    subscriptionPlan = creds.plan
                ).sanitized()
                onSave(cfg)
                lastSubmittedConfig = cfg
            }
            viewModel.resetSubscriptionLoginState()
        }
    }

    // 拉取成功后自动对齐：远端已不存在的本地模型直接移除（可在「偏好设置」关掉）。拉取失败或返回空列表时不动列表。
    LaunchedEffect(fetchState, showFetchDialog, autoRemoveStaleModels) {
        if (!autoRemoveStaleModels) return@LaunchedEffect
        val state = fetchState
        if (!showFetchDialog || state !is FetchState.Success) return@LaunchedEffect
        val remote = state.models.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (remote.isEmpty()) return@LaunchedEffect
        val stale = models.filterNot { it in remote }
        if (stale.isNotEmpty()) {
            models.removeAll(stale)
            saveCurrent()
            Toast.makeText(
                context,
                context.getString(R.string.provider_models_aligned_removed, stale.size),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val modelsReorderableState = rememberReorderableLazyListState(modelsListState) { from, to ->
        if (from.index !in models.indices || to.index !in models.indices || from.index == to.index) return@rememberReorderableLazyListState
        models.add(to.index, models.removeAt(from.index))
        modelsOrderDirty = true
    }
    val hapticFeedback = LocalHapticFeedback.current

    var isSelectionMode by rememberSaveable { mutableStateOf(false) }
    val selectedModels = remember { mutableStateListOf<String>() }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage == 0 && isSelectionMode) {
            isSelectionMode = false
            selectedModels.clear()
        }
    }

    fun saveAndNavigateBack() {
        modelsOrderDirty = false
        saveCurrent()
        onNavigateBack()
    }

    if (showProxyPage || showKeysPage) {
        BackHandler {
            showProxyPage = false
            showKeysPage = false
        }
    } else if (isSelectionMode) {
        BackHandler {
            isSelectionMode = false
            selectedModels.clear()
        }
    } else {
        BackHandler { saveAndNavigateBack() }
    }

    LiquidGlassPageHost { liquidGlass ->
    Scaffold(
        containerColor = if (liquidGlass) Color.Transparent else settingsPageBackground(),
        topBar = {
            Box(modifier = if (liquidGlass) Modifier.liquidGlassTopBar() else Modifier) {
            TopAppBar(
                title = { Text(if (initialProvider == null) stringResource(R.string.provider_add) else stringResource(R.string.provider_edit)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (liquidGlass) Color.Transparent else settingsPageBackground(),
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                navigationIcon = {
                    IconButton(onClick = {
                        if (isSelectionMode) {
                            isSelectionMode = false
                            selectedModels.clear()
                        } else {
                            saveAndNavigateBack()
                        }
                    }) {
                        Icon(FeatherIcons.ArrowLeft, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    if (pagerState.currentPage == 1 && models.isNotEmpty()) {
                        IconButton(onClick = {
                            isSelectionMode = !isSelectionMode
                            if (!isSelectionMode) selectedModels.clear()
                        }) {
                            Icon(
                                FeatherIcons.CheckSquare,
                                contentDescription = stringResource(R.string.provider_models_select),
                                tint = if (isSelectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = {
                        scope.launch { pagerState.animateScrollToPage(1) }
                        showAddModelSheet = true
                    }) {
                        Icon(FeatherIcons.Plus, contentDescription = stringResource(R.string.provider_add_model))
                    }
                }
            )
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                if (tab == 0) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(configScrollState)
                            .padding(horizontal = t.lg)
                            .padding(bottom = 70.dp),
                        verticalArrangement = Arrangement.spacedBy(t.sm)
                    ) {
                    if (type.isSubscription) {
                        val loginInProgress = subscriptionLoginState.providerType == type &&
                            (subscriptionLoginState.status == SubscriptionLoginStatus.WAITING ||
                                subscriptionLoginState.status == SubscriptionLoginStatus.DEVICE_CODE)
                        SettingsGroupHeader(text = stringResource(R.string.provider_subscription_account))
                        SettingsGroup {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = t.lg, vertical = t.md),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (subscriptionCreds.isLoggedIn) {
                                            stringResource(R.string.provider_subscription_logged_in)
                                        } else {
                                            stringResource(R.string.provider_subscription_not_logged_in)
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (subscriptionCreds.isLoggedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (subscriptionCreds.isLoggedIn) {
                                        Spacer(Modifier.width(t.sm))
                                        Text(
                                            text = subscriptionCreds.email.ifBlank { subscriptionCreds.accountId },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                val subscriptionDesc = stringResource(
                                    if (type == ProviderType.CHATGPT_SUBSCRIPTION) R.string.provider_subscription_desc_chatgpt
                                    else R.string.provider_subscription_desc_grok
                                )
                                val planLine = if (subscriptionCreds.plan.isNotBlank()) {
                                    stringResource(R.string.provider_subscription_plan, subscriptionCreds.plan)
                                } else {
                                    ""
                                }
                                Text(
                                    text = if (subscriptionCreds.isLoggedIn) {
                                        planLine.ifBlank { subscriptionDesc }
                                    } else {
                                        subscriptionDesc
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (loginInProgress) {
                                    Text(
                                        text = subscriptionLoginState.message.ifBlank {
                                            stringResource(R.string.provider_subscription_login_waiting)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else if (subscriptionLoginState.providerType == type &&
                                    subscriptionLoginState.status == SubscriptionLoginStatus.ERROR) {
                                    Text(
                                        text = subscriptionLoginState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            SettingsDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = t.lg, vertical = t.sm),
                                horizontalArrangement = Arrangement.spacedBy(t.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (subscriptionCreds.isLoggedIn) {
                                    Button(onClick = { showLogoutConfirm = true }) {
                                        Text(stringResource(R.string.provider_subscription_logout))
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.loginSubscription(type) },
                                        enabled = !loginInProgress
                                    ) {
                                        if (loginInProgress) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Spacer(Modifier.width(t.xs))
                                        }
                                        Text(
                                            stringResource(
                                                if (type == ProviderType.CHATGPT_SUBSCRIPTION) R.string.provider_subscription_login_chatgpt
                                                else R.string.provider_subscription_login_grok
                                            )
                                        )
                                    }
                                }
                                if (loginInProgress) {
                                    TextButton(onClick = { viewModel.cancelSubscriptionLogin() }) {
                                        Text(stringResource(R.string.provider_subscription_cancel_login))
                                    }
                                }
                            }
                            SettingsDivider()
                            val testNoticeLinkStyles = TextLinkStyles(
                                style = SpanStyle(
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline
                                )
                            )
                            val testNotice = buildAnnotatedString {
                                append(stringResource(R.string.provider_subscription_test_notice_prefix))
                                withLink(
                                    LinkAnnotation.Clickable("subscription_issue", testNoticeLinkStyles) {
                                        openUrlInSystemBrowser(context, SUBSCRIPTION_FEEDBACK_URL)
                                    }
                                ) {
                                    append(stringResource(R.string.provider_subscription_test_notice_issue))
                                }
                                append(stringResource(R.string.provider_subscription_test_notice_middle))
                                withLink(
                                    LinkAnnotation.Clickable("subscription_qq_group", testNoticeLinkStyles) {
                                        joinQQGroup(context, SUBSCRIPTION_QQ_GROUP_KEY, SUBSCRIPTION_QQ_GROUP_URL)
                                    }
                                ) {
                                    append(stringResource(R.string.provider_subscription_test_notice_qq))
                                }
                                append(stringResource(R.string.provider_subscription_test_notice_suffix))
                            }
                            Text(
                                text = testNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = t.lg, end = t.lg, bottom = t.md)
                            )
                        }
                        if (showLogoutConfirm) {
                            AlertDialog(
                                onDismissRequest = { showLogoutConfirm = false },
                                title = { Text(stringResource(R.string.provider_subscription_logout)) },
                                text = { Text(stringResource(R.string.provider_subscription_logout_confirm)) },
                                confirmButton = {
                                    TextButton(onClick = {
                                        showLogoutConfirm = false
                                        subscriptionCreds = SubscriptionCredentials()
                                        val cfg = currentConfig().copy(
                                            subscriptionAccessToken = "",
                                            subscriptionRefreshToken = "",
                                            subscriptionExpiresAt = 0L,
                                            subscriptionAccountId = "",
                                            subscriptionEmail = "",
                                            subscriptionPlan = ""
                                        ).sanitized()
                                        onSave(cfg)
                                        lastSubmittedConfig = cfg
                                        viewModel.resetSubscriptionLoginState()
                                    }) {
                                        Text(stringResource(R.string.provider_subscription_logout))
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showLogoutConfirm = false }) {
                                        Text(stringResource(R.string.common_cancel))
                                    }
                                }
                            )
                        }
                    }

                    // ── 基本信息 ──
                    SettingsGroupHeader(text = stringResource(R.string.provider_section_basic))
                    SettingsGroup(
                        modifier = Modifier.onboardingTarget(OnboardingStep.PROVIDER_CONFIG_INFO)
                    ) {
                        ProviderTextFieldRow(
                            label = stringResource(R.string.common_name),
                            value = name,
                            onValueChange = { name = it }
                        )
                        if (!type.isSubscription && !multiKeyEnabled) {
                            ProviderTextFieldRow(
                                label = stringResource(R.string.provider_api_key),
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                visualTransformation = if (apiKeyVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailing = {
                                    Icon(
                                        imageVector = if (apiKeyVisible) FeatherIcons.EyeOff else FeatherIcons.Eye,
                                        contentDescription = stringResource(
                                            if (apiKeyVisible) R.string.provider_hide_api_key else R.string.provider_show_api_key
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clickable { apiKeyVisible = !apiKeyVisible }
                                            .padding(2.dp)
                                    )
                                }
                            )
                        }
                        if (!type.isSubscription) {
                        ProviderTextFieldRow(
                            label = stringResource(R.string.provider_base_url),
                            value = baseUrl,
                            onValueChange = { baseUrl = it }
                        )
                        SettingsDivider()
                        SettingsRow(
                            icon = null,
                            title = stringResource(R.string.provider_headers_title),
                            subtitle = if (customHeaders.isEmpty()) {
                                stringResource(R.string.provider_headers_desc)
                            } else {
                                stringResource(R.string.provider_headers_count, customHeaders.count { it.first.isNotBlank() })
                            },
                            onClick = { showHeadersSheet = true },
                            trailing = {
                                Text(
                                    text = if (customHeaders.isEmpty()) {
                                        stringResource(R.string.provider_headers_add)
                                    } else {
                                        stringResource(R.string.provider_headers_manage)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                        SettingsDivider()
                        SettingsRow(
                            icon = null,
                            title = stringResource(R.string.provider_section_type),
                            onClick = { showTypeSheet = true },
                            trailing = {
                                Text(
                                    text = providerTypeLabel(type),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                        }
                    }

                    // ── 选项 ──
                    SettingsGroupHeader(text = stringResource(R.string.provider_section_options))
                    SettingsGroup {
                        ProviderSwitchRow(
                            title = stringResource(R.string.common_enabled),
                            checked = isEnabled,
                            onCheckedChange = { isEnabled = it }
                        )
                        SettingsDivider()
                        ProviderTextFieldRow(
                            label = stringResource(R.string.provider_max_concurrent_requests),
                            value = maxConcurrentRequests,
                            onValueChange = { value ->
                                if (value.all { it in '0'..'9' }) maxConcurrentRequests = value
                            },
                            placeholder = DEFAULT_PROVIDER_MAX_CONCURRENT_REQUESTS.toString(),
                            keyboardType = KeyboardType.Number
                        )
                        Text(
                            text = stringResource(R.string.provider_max_concurrent_requests_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = t.lg, vertical = t.xs)
                        )
                        if (!type.isSubscription) {
                        SettingsDivider()
                        ProviderSwitchRow(
                            title = stringResource(R.string.provider_full_url),
                            subtitle = stringResource(R.string.provider_full_url_desc),
                            checked = useFullUrl,
                            onCheckedChange = { useFullUrl = it }
                        )
                        // 新版端点开关：OpenAI 是 Responses API，Gemini 是 Interactions API，
                        // 共用 useResponseApi 一个字段（语义一致：切到该家的新版统一端点）。
                        if (type == ProviderType.OPENAI || type == ProviderType.GEMINI) {
                            SettingsDivider()
                            ProviderSwitchRow(
                                title = stringResource(
                                    if (type == ProviderType.GEMINI) R.string.provider_interactions_api
                                    else R.string.provider_response_api
                                ),
                                checked = useResponseApi,
                                onCheckedChange = { useResponseApi = it }
                            )
                        }
                        // WebSocket 流式依赖 Responses API，仅在 OpenAI 且已开启时出现。
                        if (type == ProviderType.OPENAI && useResponseApi) {
                            SettingsDivider()
                            ProviderSwitchRow(
                                title = stringResource(R.string.provider_response_websocket_title),
                                subtitle = stringResource(R.string.provider_response_websocket_subtitle),
                                checked = useResponseWebSocket,
                                onCheckedChange = { useResponseWebSocket = it }
                            )
                        }
                        // 余额信息：openai 兼容缓存键上方。开启查询该提供商余额，展开可自定义 URL/Header/JSON 键。
                        if (initialProvider != null) {
                            val balanceCfg = viewModel.balanceConfigFor(initialProvider)
                            if (balanceCfg != null) {
                                SettingsDivider()
                                ProviderBalanceInfoRow(
                                    provider = initialProvider,
                                    viewModel = viewModel,
                                    initialConfig = balanceCfg
                                )
                            }
                        }
                        if (type == ProviderType.OPENAI) {
                            SettingsDivider()
                            ProviderSwitchRow(
                                title = stringResource(R.string.provider_cache_openai_chat_title),
                                subtitle = stringResource(R.string.provider_cache_openai_chat_subtitle),
                                checked = openaiChatCacheKey,
                                onCheckedChange = { openaiChatCacheKey = it }
                            )
                        }
                        if (type == ProviderType.ANTHROPIC) {
                            SettingsDivider()
                            ProviderSwitchRow(
                                title = stringResource(R.string.provider_cache_anthropic_title),
                                subtitle = stringResource(R.string.provider_cache_anthropic_subtitle),
                                checked = anthropicCacheBreakpoints,
                                onCheckedChange = { anthropicCacheBreakpoints = it }
                            )
                        }
                        }
                        if (!type.isSubscription) {
                        SettingsDivider()
                        ProviderSwitchRow(
                            title = stringResource(R.string.provider_multi_key_title),
                            subtitle = stringResource(R.string.provider_multi_key_subtitle),
                            checked = multiKeyEnabled,
                            onCheckedChange = { enabled ->
                                multiKeyEnabled = enabled
                                // 开启时把已填的单 Key 带进列表，避免输入框隐藏后看起来「刚填的 Key 丢了」。
                                if (enabled && apiKeys.isEmpty() && apiKey.isNotBlank()) apiKeys.add(ProviderKey(apiKey))
                            }
                        )
                        if (multiKeyEnabled) {
                            SettingsDivider()
                            SettingsRow(
                                icon = null,
                                title = stringResource(R.string.provider_multi_key_manage),
                                onClick = { showKeysPage = true },
                                trailing = {
                                    Text(
                                        text = stringResource(
                                            R.string.provider_multi_key_summary,
                                            apiKeys.count { it.value.isNotBlank() },
                                            keyRotationStrategyLabel(keyRotationStrategy)
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                        }
                        }
                        SettingsDivider()
                        SettingsRow(
                            icon = null,
                            title = stringResource(R.string.proxy_title),
                            onClick = { showProxyPage = true },
                            trailing = {
                                Text(
                                    text = if (proxyEnabled) {
                                        "${proxyTypeLabel(proxyType)} ${proxyHost}:${proxyPort}"
                                    } else {
                                        stringResource(R.string.provider_proxy_off)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }

                    // ── 自定义面板 (DIY) ──
                    SettingsGroupHeader(text = stringResource(R.string.provider_section_dashboard))
                    SettingsGroup {
                        Text(
                            text = stringResource(R.string.provider_dashboard_intro),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = t.lg, vertical = t.sm)
                        )
                        SettingsDivider()
                        ProviderTextFieldRow(
                            label = stringResource(R.string.provider_dashboard_script),
                            value = dashboardScriptPath,
                            onValueChange = { dashboardScriptPath = it },
                            placeholder = stringResource(R.string.provider_dashboard_script_placeholder),
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (dashboardScriptPath.isNotBlank()) {
                                        IconButton(
                                            onClick = { dashboardScriptPath = "" },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = FeatherIcons.X,
                                                contentDescription = stringResource(R.string.provider_dashboard_clear_script),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            showScriptPickerSheet = true
                                            viewModel.loadDashboardScripts()
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = FeatherIcons.Folder,
                                            contentDescription = stringResource(R.string.provider_dashboard_select_script),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        )
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = t.lg, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.provider_dashboard_test_btn),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.provider_dashboard_script_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(t.sm))
                            IconButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    viewModel.testDashboardScript(currentConfig(), dashboardScriptPath)
                                },
                                enabled = dashboardScriptPath.isNotBlank() && dashboardTestState !is ProviderDashboardState.Loading,
                                modifier = Modifier.size(36.dp)
                            ) {
                                if (dashboardTestState is ProviderDashboardState.Loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = FeatherIcons.Play,
                                        contentDescription = stringResource(R.string.provider_dashboard_run_test),
                                        tint = if (dashboardScriptPath.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        SettingsDivider()
                        SettingsRow(
                            icon = null,
                            title = stringResource(R.string.provider_script_params_title),
                            subtitle = if (scriptParams.isEmpty()) {
                                stringResource(R.string.provider_script_params_desc)
                            } else {
                                stringResource(R.string.provider_script_params_count, scriptParams.count { it.first.isNotBlank() })
                            },
                            onClick = { showScriptParamsSheet = true },
                            trailing = {
                                Text(
                                    text = if (scriptParams.isEmpty()) {
                                        stringResource(R.string.provider_script_param_add)
                                    } else {
                                        stringResource(R.string.provider_script_param_manage)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                        if (dashboardTestState !is ProviderDashboardState.Idle) {
                            SettingsDivider()
                            DashboardTestResultBox(
                                state = dashboardTestState,
                                providerName = name.ifBlank { stringResource(R.string.provider_dashboard_preview_title) }
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = t.lg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = t.md, end = t.xs, top = t.sm, bottom = t.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSelectionMode) {
                            Text(
                                stringResource(R.string.provider_models_selected_count, selectedModels.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            val allSelected = models.isNotEmpty() && selectedModels.size == models.size
                            TextButton(
                                onClick = {
                                    if (allSelected) {
                                        selectedModels.clear()
                                    } else {
                                        selectedModels.clear()
                                        selectedModels.addAll(models)
                                    }
                                },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Text(stringResource(if (allSelected) R.string.provider_models_deselect_all else R.string.provider_models_select_all), style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = {
                                    selectedModels.forEach { m -> viewModel.testModel(currentConfig(), m) }
                                },
                                enabled = selectedModels.isNotEmpty(),
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(FeatherIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(t.xs))
                                Text(stringResource(R.string.provider_models_batch_test), style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = { showBatchDeleteConfirm = true },
                                enabled = selectedModels.isNotEmpty(),
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Icon(FeatherIcons.Trash2, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(t.xs))
                                Text(stringResource(R.string.provider_models_batch_delete), style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = {
                                    isSelectionMode = false
                                    selectedModels.clear()
                                },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Text(stringResource(R.string.common_cancel), style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            Text(
                                stringResource(R.string.provider_models_count, models.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    fetchDialogKey++
                                    showFetchDialog = true
                                },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.onboardingTarget(OnboardingStep.PROVIDER_FETCH_MODELS)
                            ) {
                                Icon(FeatherIcons.DownloadCloud, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(t.xs))
                                Text(stringResource(R.string.provider_fetch_models))
                            }
                        }
                    }
                    if (models.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = t.xl),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(t.sm)
                            ) {
                                Text(
                                    text = stringResource(R.string.provider_no_models),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.provider_no_models_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = modelsListState,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 70.dp)
                        ) {
                            itemsIndexed(
                                items = models,
                                key = { _, model -> model }
                            ) { index, model ->
                                ReorderableItem(
                                    state = modelsReorderableState,
                                    key = model
                                ) { isDragging ->
                                    val isFirst = index == 0
                                    val isLast = index == models.lastIndex
                                    val shape = if (isDragging) {
                                        RoundedCornerShape(t.rLg)
                                    } else {
                                        RoundedCornerShape(
                                            topStart = if (isFirst) t.lg else 0.dp,
                                            topEnd = if (isFirst) t.lg else 0.dp,
                                            bottomStart = if (isLast) t.lg else 0.dp,
                                            bottomEnd = if (isLast) t.lg else 0.dp
                                        )
                                    }
                                    val dragScale by animateFloatAsState(
                                        targetValue = if (isDragging) 0.95f else 1f,
                                        animationSpec = tween(durationMillis = if (isDragging) 120 else 220),
                                        label = "modelDragScale"
                                    )
                                    val dragElevation by animateDpAsState(
                                        targetValue = if (isDragging) 8.dp else 0.dp,
                                        animationSpec = tween(durationMillis = if (isDragging) 120 else 220),
                                        label = "modelDragElevation"
                                    )
                                    Surface(
                                        shape = shape,
                                        color = MaterialTheme.semanticColors.cardSurface,
                                        shadowElevation = dragElevation,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .zIndex(if (isDragging) 1f else 0f)
                                            .graphicsLayer {
                                                scaleX = dragScale
                                                scaleY = dragScale
                                            }
                                    ) {
                                        ProviderModelRow(
                                            model = model,
                                            metadata = mergeModelMetadata(model, modelMetadata[modelMetadataKey(providerId, model)], customMetadata[modelMetadataKey(providerId, model)]),
                                            testing = model in testing,
                                            result = testResults[model],
                                            onTest = { viewModel.testModel(currentConfig(), model) },
                                            onEdit = {
                                                editingModel = model
                                                showAddModelSheet = true
                                            },
                                            onRemove = {
                                                models.remove(model)
                                                selectedModels.remove(model)
                                                scope.launch {
                                                    customMetadataStore.remove(providerId, model)
                                                    customMetadata = customMetadataStore.all()
                                                }
                                                saveCurrent()
                                            },
                                            showDivider = !isLast && !isDragging,
                                            selectionMode = isSelectionMode,
                                            selected = model in selectedModels,
                                            onToggleSelect = {
                                                if (model in selectedModels) {
                                                    selectedModels.remove(model)
                                                } else {
                                                    selectedModels.add(model)
                                                }
                                            },
                                            dragModifier = if (isSelectionMode) Modifier else Modifier.longPressDraggableHandle(
                                                onDragStarted = {
                                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                                },
                                                onDragStopped = {
                                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                                    if (modelsOrderDirty) {
                                                        modelsOrderDirty = false
                                                        saveCurrent()
                                                    }
                                                }
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }

            FloatingTabBar(
                pagerState = pagerState,
                items = listOf(
                    FloatingTabItem(FeatherIcons.Sliders, stringResource(R.string.provider_config)),
                    FloatingTabItem(FeatherIcons.Cpu, stringResource(R.string.common_model))
                ),
                maskColor = settingsPageBackground(),
                isScrolling = tabsScrolling,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
    }

    if (showTypeSheet) {
        ProviderTypeSelectionSheet(
            selected = type,
            onSelected = { type = it },
            onDismiss = { showTypeSheet = false }
        )
    }

    if (showProxyPage) {
        ProviderProxyPage(
            config = ProxyConfig(
                enabled = proxyEnabled,
                type = proxyType,
                host = proxyHost,
                port = proxyPort,
                username = proxyUsername,
                password = proxyPassword
            ),
            testState = proxyTestState,
            onBack = { showProxyPage = false },
            onSetEnabled = { proxyEnabled = it },
            onSetType = { proxyType = it },
            onSetHost = { proxyHost = it },
            onSetPort = { proxyPort = it },
            onSetUsername = { proxyUsername = it },
            onSetPassword = { proxyPassword = it },
            onTestProxy = { url ->
                viewModel.testProxy(
                    ProxyConfig(
                        enabled = true,
                        type = proxyType,
                        host = proxyHost,
                        port = proxyPort,
                        username = proxyUsername,
                        password = proxyPassword
                    ),
                    url
                )
            }
        )
    }

    if (showKeysPage) {
        ProviderKeysPage(
            keys = apiKeys,
            strategy = keyRotationStrategy,
            cooldownMinutes = keyCooldownMinutes,
            switchStatusCodes = keySwitchStatusCodes,
            onBack = { showKeysPage = false },
            onSetStrategy = { keyRotationStrategy = it },
            onSetCooldownMinutes = { keyCooldownMinutes = it },
            onSetSwitchStatusCodes = { keySwitchStatusCodes = it }
        )
    }

    if (showScriptPickerSheet) {
        ScriptPickerBottomSheet(
            scripts = dashboardScripts,
            onSelect = { selectedScript ->
                dashboardScriptPath = selectedScript
                showScriptPickerSheet = false
            },
            onDismiss = { showScriptPickerSheet = false }
        )
    }

    if (showHeadersSheet) {
        ProviderHeadersSheet(
            headers = customHeaders,
            onDismiss = { showHeadersSheet = false }
        )
    }

    if (showScriptParamsSheet) {
        ProviderScriptParamsSheet(
            params = scriptParams,
            onDismiss = { showScriptParamsSheet = false }
        )
    }

    if (showAddModelSheet) {
        key(editingModel) {
            AddModelSheet(
                existingModels = models,
                title = if (editingModel != null) {
                    stringResource(R.string.provider_edit_model)
                } else {
                    stringResource(R.string.provider_add_model)
                },
                confirmLabel = if (editingModel != null) {
                    stringResource(R.string.common_save)
                } else {
                    stringResource(R.string.common_add)
                },
                initial = editingModel?.let { mergeModelMetadata(it, modelMetadata[modelMetadataKey(providerId, it)], customMetadata[modelMetadataKey(providerId, it)]) },
                resolveDefault = { id -> viewModel.resolveAutoModelMetadata(type, id) },
                onSave = { model, meta ->
                    val editing = editingModel
                    if (editing != null && model != editing) {
                        val idx = models.indexOf(editing)
                        if (idx >= 0) models[idx] = model else models.add(model)
                    } else if (model !in models) {
                        models.add(model)
                    }
                    scope.launch {
                        if (editing != null && model != editing) {
                            customMetadataStore.remove(providerId, editing)
                        }
                        customMetadataStore.put(providerId, model, meta)
                        customMetadata = customMetadataStore.all()
                    }
                    saveCurrent()
                    editingModel = null
                    showAddModelSheet = false
                },
                onDismiss = {
                    editingModel = null
                    showAddModelSheet = false
                }
            )
        }
    }

    if (showBatchDeleteConfirm) {
        BatchDeleteConfirmDialog(
            title = stringResource(R.string.provider_models_batch_delete_title),
            message = stringResource(R.string.provider_models_batch_delete_confirm, selectedModels.size),
            onConfirm = {
                showBatchDeleteConfirm = false
                val toDelete = selectedModels.toList()
                models.removeAll(toDelete.toSet())
                selectedModels.clear()
                isSelectionMode = false
                scope.launch {
                    toDelete.forEach { m -> customMetadataStore.remove(providerId, m) }
                    customMetadata = customMetadataStore.all()
                }
                saveCurrent()
            },
            onDismiss = { showBatchDeleteConfirm = false }
        )
    }

    // 模型拉取结果弹窗
    if (showFetchDialog) {
        key(fetchDialogKey) {
            FetchModelsDialog(
                fetchState = fetchState,
                providerId = providerId,
                modelMetadata = modelMetadata,
                existingModels = models,
                isOnboarding = onboardingStep == OnboardingStep.SIMULATE_FETCH_DIALOG,
                onFetchModels = { viewModel.fetchModels(currentConfig()) },
                onAddModel = { m ->
                    if (m !in models) {
                        models.add(m)
                        saveCurrent()
                    }
                },
                onAddModels = { list ->
                    val toAdd = list.filter { it !in models }
                    if (toAdd.isNotEmpty()) {
                        models.addAll(toAdd)
                        saveCurrent()
                    }
                },
                onDismiss = {
                    showFetchDialog = false
                    viewModel.resetFetchState()
                },
                onOnboardingModelAdded = onOnboardingModelAdded,
                onOnboardingDismissFetchDialog = onOnboardingDismissFetchDialog
            )
        }
    }
}
