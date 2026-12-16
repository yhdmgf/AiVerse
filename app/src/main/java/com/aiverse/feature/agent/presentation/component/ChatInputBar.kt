package com.aiverse.feature.agent.presentation.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.aiverse.R
import com.aiverse.core.theme.Brand
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.theme.LocalHyperOSStyle
import com.aiverse.core.theme.LocalInputFontSizeSp
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.glassBorderOr
import com.aiverse.core.theme.chatPanelGlassOr
import com.aiverse.core.theme.LocalChatInputStyle
import com.aiverse.core.theme.chatPanelSurface
import com.aiverse.core.ui.expandEnter
import com.aiverse.core.ui.expandExit
import com.aiverse.core.ui.rememberImeBottomInset
import com.aiverse.core.ui.PressableSurface
import com.aiverse.feature.onboarding.domain.OnboardingStep
import com.aiverse.feature.onboarding.presentation.onboardingTarget
import com.aiverse.feature.agent.domain.command.SlashCommand
import com.aiverse.feature.agent.domain.command.SlashCommandKind
import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.agent.domain.model.GoalStatus
import com.aiverse.feature.agent.presentation.SessionGoalUi
import com.aiverse.feature.agent.domain.model.ReasoningEffort
import com.aiverse.feature.agent.domain.model.TodoItem
import com.aiverse.feature.agent.domain.provider.ReasoningProtocol
import com.aiverse.feature.agent.domain.provider.reasoningCapabilityOf
import com.aiverse.feature.agent.domain.provider.reasoningProtocolOf
import com.aiverse.feature.agent.domain.permission.PermissionChoice
import com.aiverse.feature.agent.domain.tool.PendingToolPermission
import com.aiverse.feature.agent.domain.tool.mode.PlanApprovalRequest
import com.aiverse.feature.agent.domain.mention.FileMentionState
import com.aiverse.feature.agent.domain.mention.fileMentionQuery
import com.aiverse.feature.agent.presentation.QueuedRequest
import com.aiverse.feature.settings.data.remote.ModelTestResult
import com.aiverse.feature.settings.data.repository.InputBarPrefs
import com.aiverse.feature.settings.data.repository.DEFAULT_QUICK_ACTION_ORDER
import com.aiverse.feature.settings.data.repository.InputBarQuickAction
import com.aiverse.feature.settings.domain.model.AIProviderConfig
import com.aiverse.feature.settings.domain.model.ModelMetadata
import com.aiverse.feature.settings.domain.model.modelMetadataKey
import com.aiverse.feature.settings.domain.model.ProviderDashboardState
import com.aiverse.feature.workspace.presentation.WorkspaceViewModel
import com.aiverse.feature.workspace.presentation.component.WorkspaceIconButton
import com.aiverse.core.ui.ExpandableChevronIcon
import compose.icons.FeatherIcons
import compose.icons.feathericons.AlertCircle
import compose.icons.feathericons.ArrowUp
import compose.icons.feathericons.Check
import compose.icons.feathericons.Copy
import compose.icons.feathericons.Pause
import compose.icons.feathericons.Play
import compose.icons.feathericons.RotateCcw
import compose.icons.feathericons.Target
import compose.icons.feathericons.X
import compose.icons.feathericons.Maximize
import compose.icons.feathericons.Minimize
import compose.icons.feathericons.Box
import compose.icons.feathericons.Cpu
import compose.icons.feathericons.Folder
import compose.icons.feathericons.Globe
import compose.icons.feathericons.Plus
import compose.icons.feathericons.Square
import compose.icons.feathericons.Shield
import compose.icons.feathericons.Zap
import kotlinx.coroutines.launch

/** 输入框高度标准档基准上下限（裸 dp）：超过上限后文本在框内滚动。与 TextField 的 heightIn 一致。
 *  实际值在 [ChatInputBar] 内按密度令牌缩放。 */
private const val INPUT_FIELD_MIN_HEIGHT_BASE_DP = 36
private const val INPUT_FIELD_MAX_HEIGHT_BASE_DP = 140

/**
 * 输入框快捷栏的一个可开关项插槽：供可见按钮渲染与溢出菜单（图标+文字）复用。
 *
 * [buttonContent] 为可见时渲染的按钮；[hostContent] 为溢出时承载内部弹层的隐形宿主
 * （buttonVisible=false，不显示按钮，但保持组合以响应 [QuickActionSlot.onTrigger] 打开弹层）。
 */
private class QuickActionSlot(
    val action: InputBarQuickAction,
    val icon: ImageVector,
    val labelRes: Int,
    val onTrigger: () -> Unit,
    val buttonContent: @Composable () -> Unit,
    val hostContent: @Composable () -> Unit,
    /** 快捷栏开关是否展示该按钮；false 时按钮不进快捷栏/溢出菜单，但弹层宿主仍组合，保证斜杠命令能打开抽屉（#451）。 */
    val barVisible: Boolean = true
)

@Composable
internal fun ChatInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    /** 回车键是否直接发送：开启后 IME 回车键变为「发送」，关闭则回车换行（默认）。 */
    enterToSend: Boolean = false,
    onStop: () -> Unit,
    isBusy: Boolean,
    workspaceViewModel: WorkspaceViewModel?,
    hasRunningSessions: () -> Boolean,
    onSwitchWorkspaceConfirmed: () -> Unit = {},
    activeProvider: AIProviderConfig?,
    providers: List<AIProviderConfig>,
    modelMetadata: Map<String, ModelMetadata>,
    onSelectModel: (String, String) -> Unit,
    currentMode: AgentMode,
    onToggleMode: (AgentMode) -> Unit,
    currentGoal: SessionGoalUi? = null,
    onSetGoalPaused: (Boolean) -> Unit = {},
    onClearGoal: () -> Unit = {},
    reasoningEffort: ReasoningEffort,
    onReasoningEffortChange: (ReasoningEffort) -> Unit,
    pendingAttachments: List<PendingUploadAttachment>,
    onRemoveAttachment: (Int) -> Unit,
    canUploadFiles: Boolean,
    canUploadImages: Boolean,
    onUploadFile: () -> Unit,
    onUploadApp: () -> Unit,
    onUploadImage: () -> Unit,
    onTakePhoto: () -> Unit,
    onUploadCanvas: () -> Unit = {},
    slashCommands: List<SlashCommand> = emptyList(),
    fileMentionState: FileMentionState = FileMentionState.Idle,
    onFileMentionOpen: () -> Unit = {},
    onFileMentionDismiss: () -> Unit = {},
    matchFileMentions: (String) -> List<String> = { emptyList() },
    queuedRequests: List<QueuedRequest> = emptyList(),
    isStoppingPreviousRun: Boolean = false,
    onRemoveQueued: (String) -> Unit = {},
    onMoveQueued: (Int, Int) -> Unit = { _, _ -> },
    onEditQueued: (QueuedRequest) -> Unit = {},
    onInterjectQueued: (String) -> Unit = {},
    dashboardState: ProviderDashboardState = ProviderDashboardState.Idle,
    onRefreshDashboard: () -> Unit = {},
    onRefreshDashboardByButton: () -> Unit = {},
    onDashboardExpandedChange: (Boolean) -> Unit = {},
    todoItems: List<TodoItem> = emptyList(),
    sessionId: String = "",
    onTodoExpandedChange: (Boolean) -> Unit = {},
    forceCollapseDashboard: Boolean = false,
    /** 消息列表正在滚动时内容区淡出到 40%，停止滚动恢复；用于长列表阅读时降低底部干扰（同 git 页 tab 栏）。 */
    isScrolling: Boolean = false,
    forceOpenModelSheet: Boolean = false,
    /** 外部触发打开模型选择抽屉的信号：每次递增时打开（供斜杠命令 /models 调用）。 */
    modelSheetOpenSignal: Int = 0,
    /** 外部触发打开思考强度弹层的信号：每次递增时打开（供斜杠命令 /thinking 调用）。 */
    thinkingSheetOpenSignal: Int = 0,
    /** 外部触发打开工作区选择抽屉的信号：每次递增时打开（供斜杠命令 /workspace 调用）。 */
    folderSheetOpenSignal: Int = 0,
    /** 外部在当前光标/选区处插入草稿的信号：每次递增执行一次插入，执行后由输入框消费（#482/#582）。 */
    draftInsertSignal: Int = 0,
    /** 配合 [draftInsertSignal] 待插入的文本；有选区替换选区，写完光标停插入末尾。 */
    draftInsertText: String = "",
    /** 一次插入执行完毕后的回调：用于消费信号，避免重进页面时重放（#582）。 */
    onDraftInsertConsumed: () -> Unit = {},
    onSelectModelInOnboarding: (() -> Unit)? = null,
    onModelSheetDismiss: (() -> Unit)? = null,
    /** 长按模型图标时打开 AI 供应商设置页。 */
    onOpenProviders: () -> Unit = {},
    /** 长按联网搜索图标时打开搜索提供商设置页。 */
    onOpenSearchProviders: () -> Unit = {},
    /** 点击「优化输入」按钮：把输入框内容交给模型润色后填回。 */
    onOptimizeInput: () -> Unit = {},
    /** 点击「优化输入」按钮的停止态：取消正在进行的优化任务。 */
    onCancelOptimize: () -> Unit = {},
    /** 优化输入是否进行中：进行时按钮显示进度环，点击改为停止。 */
    isOptimizing: Boolean = false,
    /** 是否存在可撤销的「优化输入」回填：为 true 时全屏按钮下方常驻显示撤销小按钮。 */
    canUndoOptimize: Boolean = false,
    /** 点击撤销小按钮：恢复最近一次「优化输入」回填前的旧草稿。 */
    onUndoOptimize: () -> Unit = {},
    /** 长按「优化输入」按钮时打开默认模型配置页。 */
    onOpenOptimizeModelSettings: () -> Unit = {},
    /** 点击输入区的 MCP 图标，直接打开 MCP 服务器设置页。 */
    onOpenMcp: () -> Unit = {},
    /** 待发送附件「应用内预览」：打开编辑器并直接进预览模式（容器路径）。 */
    onOpenInEditor: (String) -> Unit = {},
    /** 粘贴剪贴板图片（issue #432）长按菜单入口：用户主动点「粘贴图片」时为 true 语义，
     *  取不到图必须给提示，否则看起来像点了没反应。 */
    onPasteImageFromMenu: () -> Unit = {},
    /** 粘贴剪贴板图片（issue #432）剪贴板监听入口：输入框聚焦期间剪贴板变化自动触发，
     *  非图片时应静默，不干扰默认文本粘贴。 */
    onClipboardImageChanged: () -> Unit = {},
    /** 主页模型弹层的连通性测试：null（无设置页 ViewModel 的宿主）时弹层不显示测试按钮。 */
    onRunModelTest: (suspend (AIProviderConfig, String) -> ModelTestResult)? = null,
    /** 输入框快捷栏可开关项快照。 */
    inputBarPrefs: InputBarPrefs = InputBarPrefs(),
    /** 切换联网搜索工具启用状态。 */
    onToggleWebSearch: () -> Unit = {},
    /** 联网搜索工具当前是否启用。 */
    webSearchEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val inputFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val hasContent = value.isNotBlank() || pendingAttachments.isNotEmpty()
    // 已有图片附件时不再提示「粘贴图片」，否则重复粘贴会白占名额。
    val hasImageAttachment = pendingAttachments.any { it.isImage }
    val canSend = hasContent
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showFullScreenInput by remember { mutableStateOf(false) }
    // 粘贴剪贴板图片（issue #432）：长按菜单项文字在组合期先取好，菜单 lambda 不是 Composable 作用域。
    val pasteImageLabel = stringResource(R.string.chat_paste_image_action)
    // 粘贴完全走系统原生工具栏（与上游一致）；「粘贴图片」用输入框右侧的独立按钮承接。
    var clipboardImageReady by remember { mutableStateOf(false) }
    // 输入框是否聚焦：兜底的剪贴板监听只在聚焦时注册，避免在后台乱弹抽屉。
    var hasInputFocus by remember { mutableStateOf(false) }
    val inputContext = LocalContext.current
    val clipboardManager = remember(inputContext) {
        inputContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    // 应用窗口是否持有焦点：从别的 App 复制图片切回来时输入框可能一直保持焦点，
    // 只监听 hasInputFocus 不会重读剪贴板（Android 10+ 还要求窗口有焦点才能读到）。
    var windowHasFocus by remember(view) { mutableStateOf(view.hasWindowFocus()) }
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { windowHasFocus = it }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        // 监听器注册前窗口焦点可能刚变化过，补一次真实状态。
        windowHasFocus = view.hasWindowFocus()
        onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }
    val canReadClipboard = hasInputFocus && windowHasFocus
    // 监听器只在可读取剪贴板时注册，用 rememberUpdatedState 保证回调不捕获陈旧 lambda。
    val currentOnClipboardImageChanged by rememberUpdatedState(onClipboardImageChanged)
    DisposableEffect(clipboardManager, canReadClipboard) {
        if (clipboardManager == null || !canReadClipboard) return@DisposableEffect onDispose { }
        // 兜底入口：覆盖直接粘贴 / Ctrl+V 的肌肉记忆；是否真为图片由宿主判定。
        val listener = ClipboardManager.OnPrimaryClipChangedListener {
            clipboardImageReady = clipboardManager.primaryHasImage(inputContext)
            currentOnClipboardImageChanged()
        }
        clipboardManager.addPrimaryClipChangedListener(listener)
        // 监听器注册前后剪贴板可能已变化（尤其在后台复制后切回），注册时主动同步一次状态。
        clipboardImageReady = clipboardManager.primaryHasImage(inputContext)
        onDispose { clipboardManager.removePrimaryClipChangedListener(listener) }
    }
    // 剪贴板是否含图片：输入框聚焦且窗口有焦点时才读取（后台读剪贴板会被系统拦）；
    // 切回前台/重新聚焦都会重新读取，避免粘贴入口偶尔不出现。
    LaunchedEffect(canReadClipboard, clipboardManager) {
        if (canReadClipboard) clipboardImageReady = clipboardManager?.primaryHasImage(inputContext) == true
    }
    // TextField 的 String 重载在整串替换时会保留旧 selection 下标（点快捷命令补全时光标会停在中间），
    // 这里自持 TextFieldValue：外部改值时把光标移到末尾。
    var inputFieldValue by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    LaunchedEffect(value) {
        if (inputFieldValue.text != value) {
            inputFieldValue = TextFieldValue(value, TextRange(value.length))
        }
    }
    // 外部请求在光标/选区处插入草稿（#482）：有选区替换选区，无选区在光标处插入，
    // 写完光标停在插入内容末尾。信号为 0 表示尚无请求，不执行。
    LaunchedEffect(draftInsertSignal) {
        if (draftInsertSignal == 0) return@LaunchedEffect
        val current = inputFieldValue
        val start = current.selection.min.coerceIn(0, current.text.length)
        val end = current.selection.max.coerceIn(0, current.text.length)
        val newText = current.text.substring(0, start) + draftInsertText + current.text.substring(end)
        val newCursor = start + draftInsertText.length
        inputFieldValue = TextFieldValue(newText, TextRange(newCursor))
        onValueChange(newText)
        onDraftInsertConsumed()
    }
    // 命令名后出现空格（进入参数/正文）或 @（文件引用优先）即退出选命令阶段
    val slashArgs = value.substringAfter('/', "")
    val showSlashMenu = slashCommands.isNotEmpty() &&
        value.startsWith("/") &&
        !value.contains("\n") &&
        !slashArgs.contains(' ') &&
        !slashArgs.contains('@')
    // 树形下钻栈：空栈展示根命令；点父命令入栈进入其子命令，叶子命令回填完整路径后清栈。
    var drillStack by remember { mutableStateOf<List<SlashCommand>>(emptyList()) }
    LaunchedEffect(slashCommands) { drillStack = emptyList() }
    val currentLevelCommands: List<SlashCommand> =
        drillStack.lastOrNull()?.children ?: slashCommands
    val filteredCommands = if (showSlashMenu) {
        // 二级层：去掉已下钻的父命令路径前缀，只拿剩余的最后一段作为子命令过滤词；
        // 回填 `/git` 后剩余为空，展示全部子命令，避免按父命令名把二级项过滤空。
        val body = value.trim().trimStart('/')
        val parentPath = drillStack.joinToString(" ") { it.name }
        val remainder = if (drillStack.isNotEmpty() && body.startsWith(parentPath, ignoreCase = true)) {
            body.removePrefix(parentPath).trim()
        } else body
        val query = remainder.split(Regex("\\s+")).lastOrNull { it.isNotEmpty() } ?: ""
        currentLevelCommands.filter { it.name.startsWith(query, ignoreCase = true) }
    } else emptyList()

    // `@` 文件引用：`/` 菜单优先；查询词从文本末尾提取。忙碌排队时同样可用（队列消息支持引用）。
    val mentionQuery = if (!showSlashMenu) fileMentionQuery(value) else null
    val mentionFiles = remember(mentionQuery, fileMentionState) {
        if (mentionQuery != null && fileMentionState is FileMentionState.Ready) {
            matchFileMentions(mentionQuery)
        } else {
            emptyList()
        }
    }
    LaunchedEffect(mentionQuery) {
        if (mentionQuery != null) onFileMentionOpen() else onFileMentionDismiss()
    }
    // 选中文件：把 `@查询词` 替换为 `@相对路径 `，光标移到末尾。
    val applyMention: (String) -> Unit = { path ->
        val at = value.lastIndexOf('@')
        if (at >= 0) {
            val newText = value.substring(0, at) + "@" + path + " "
            inputFieldValue = TextFieldValue(newText, TextRange(newText.length))
            onValueChange(newText)
        }
    }

    Surface(
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            // 容器内边距、附件区四周这类留白不构成命中节点，点击会穿透到聊天页内容层，
            // 被当成「点消息区」收掉刚聚焦的光标（#510）。这里补成与点输入框等价。
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        inputFocusRequester.requestFocus()
                        keyboardController?.show()
                    }
                )
            }
    ) {
        val densityTokens = LocalUIDensityTokens.current
        // 插件覆盖层：声明了 chatInputMinHeight 时以插件值为准（按密度缩放后再叠加），否则回退标准档基准。
        val chatInputOverride = LocalChatInputStyle.current
        val inputFieldMinHeight = chatInputOverride?.minHeight?.let(densityTokens::scale)
            ?: densityTokens.scale(INPUT_FIELD_MIN_HEIGHT_BASE_DP)
        val inputFieldMaxHeight = densityTokens.scale(INPUT_FIELD_MAX_HEIGHT_BASE_DP)
        val imeInset = rememberImeBottomInset()
        // 滚动弱化：内容区（slash 菜单/排队面板/数据面板/输入框本体）整体淡出到 40%，蒙版渐变保持不透明。
        val contentAlpha by animateFloatAsState(
            targetValue = if (isScrolling) 0.4f else 1f,
            animationSpec = tween(200),
            label = "inputbar-content-alpha"
        )
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth()
        ) {
            val dashboardBodyMaxHeight = (maxHeight - imeInset - Spacing.md).coerceAtLeast(0.dp) * 0.4f
            // issue #269：原来的底部半透明渐变颜色蒙版已删除，改由 AIChatPanel 内容层的底部渐隐
            // （BlendMode.DstIn 擦除内容本身）负责防止内容压在输入框/导航栏上，不再往输入区铺色；
            // 该渐隐随 inputBarReservePx 上移，键盘弹起整块跟着上移。输入框自身的玻璃底保留。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = contentAlpha }
                    .padding(horizontal = densityTokens.lg)
                    .padding(bottom = Spacing.md)
                    .padding(bottom = imeInset)
            ) {
            if (filteredCommands.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.sm),
                    shape = RoundedCornerShape(Radius.lg),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                    ) {
                        if (drillStack.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.sm))
                                    .clickable { drillStack = drillStack.dropLast(1) }
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "‹",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(Spacing.sm))
                                Text(
                                    stringResource(R.string.slash_command_back_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        filteredCommands.forEach { command ->
                            val isParent = command.children.isNotEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.sm))
                                    .clickable {
                                        if (isParent) {
                                            // 父命令既下钻展示子命令，也把 `/父命令` 回填到输入框：
                                            // 不选子命令时直接发送即可执行父命令本身（如打开 Git 视图）。
                                            val path = (drillStack.map { it.name } + command.name)
                                                .joinToString(" ")
                                            val filled = "/$path"
                                            drillStack = drillStack + command
                                            onValueChange(filled)
                                            inputFieldValue = TextFieldValue(filled, TextRange(filled.length))
                                        } else {
                                            val path = (drillStack.map { it.name } + command.name)
                                                .joinToString(" ")
                                            onValueChange(
                                                if (command.acceptsArgs) "/$path " else "/$path"
                                            )
                                            drillStack = emptyList()
                                        }
                                    }
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "/${command.name}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(Spacing.sm))
                                Text(
                                    command.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (command.kind == SlashCommandKind.SKILL) {
                                    Spacer(Modifier.width(Spacing.sm))
                                    Text(
                                        stringResource(R.string.settings_skills),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (isParent) {
                                    Spacer(Modifier.width(Spacing.sm))
                                    Text(
                                        "›",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (mentionQuery != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.sm),
                    shape = RoundedCornerShape(Radius.lg),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                    ) {
                        // 提示拆成「一句话结论 + 原因/下一步」两行：容器未就绪时用户不知道要先去终端初始化，
                        // 只写「无法搜索文件」会被误以为是文件列表坏了。
                        val mentionHint: Pair<String, String?>? = when (fileMentionState) {
                            FileMentionState.Idle, FileMentionState.Loading ->
                                stringResource(R.string.chat_mention_loading) to null
                            FileMentionState.Unavailable ->
                                stringResource(R.string.chat_mention_unavailable) to
                                    stringResource(R.string.chat_mention_unavailable_hint)
                            is FileMentionState.Error ->
                                stringResource(R.string.chat_mention_error) to null
                            is FileMentionState.Ready -> null
                        }
                        when {
                            mentionHint != null -> Column(
                                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
                            ) {
                                Text(
                                    mentionHint.first,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                mentionHint.second?.let { hint ->
                                    Text(
                                        text = hint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                        modifier = Modifier.padding(top = Spacing.xs)
                                    )
                                }
                            }
                            mentionFiles.isEmpty() -> Text(
                                stringResource(R.string.chat_mention_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
                            )
                            else -> mentionFiles.forEach { path ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(Radius.sm))
                                        .clickable { applyMention(path) }
                                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        path,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (queuedRequests.isNotEmpty()) {
                QueuedRequestPanel(
                    queuedRequests = queuedRequests,
                    sessionId = sessionId,
                    isStopping = isStoppingPreviousRun,
                    forceCollapse = forceCollapseDashboard,
                    onRemoveQueued = onRemoveQueued,
                    onMoveQueued = onMoveQueued,
                    onEditQueued = onEditQueued,
                    onInterjectQueued = onInterjectQueued
                )
            }

            if (todoItems.isNotEmpty()) {
                TodoDashboardBar(
                    items = todoItems,
                    sessionId = sessionId,
                    forceCollapse = forceCollapseDashboard,
                    onExpandedChange = onTodoExpandedChange
                )
            }

            if (activeProvider != null && activeProvider.dashboardScriptPath.isNotBlank()) {
                ProviderDashboardBar(
                    provider = activeProvider,
                    state = dashboardState,
                    onRefresh = onRefreshDashboard,
                    onRefreshByButton = onRefreshDashboardByButton,
                    onExpandedChange = onDashboardExpandedChange,
                    maxExpandedBodyHeight = dashboardBodyMaxHeight,
                    forceCollapse = forceCollapseDashboard
                )
            }

            currentGoal?.let { goal ->
                GoalBannerRow(
                    goal = goal,
                    onSetPaused = onSetGoalPaused,
                    onClear = onClearGoal
                )
            }

            val hyperOS = LocalHyperOSStyle.current
            // 卡片顶部只留 2dp（标准档；非 HyperOS 0）：正文上方已有 TextField 自带的 16dp 上内距，
            // 外层再叠 6dp 只会让光标离上边框更远。底部内距走密度令牌，保住图标与下边框的距离。
            val inputTopInset = if (hyperOS) densityTokens.xs / 2 else 0.dp
            // 展开键随整行上移，这里补回同样的量，维持它与上边框的原有距离。
            val expandButtonTopOffset = if (hyperOS) densityTokens.xs else densityTokens.xs / 2
            // 插件覆盖：声明了 chatInput.cornerRadius / chatInput.shadow 时以插件值为准，
            // 否则回退现状（HyperOS 阴影档走 elevationMd，圆角走密度令牌 fieldCorner）。
            val inputCorner = chatInputOverride?.cornerRadius?.let(densityTokens::scale)
                ?: densityTokens.fieldCorner
            val inputShadow = chatInputOverride?.shadow?.let(densityTokens::scale)
                ?: if (hyperOS) densityTokens.elevationMd else 0.dp
            val inputShape = RoundedCornerShape(inputCorner)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (inputShadow > 0.dp) {
                            Modifier.shadow(
                                elevation = inputShadow,
                                shape = inputShape,
                                clip = false,
                                ambientColor = Color.Black.copy(alpha = densityTokens.ambientAlpha),
                                spotColor = Color.Black.copy(alpha = densityTokens.spotAlpha)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(inputShape)
                    .background(chatPanelGlassOr(MaterialTheme.semanticColors.surfaceGlass))
                    .border(
                        if (hyperOS) 0.5.dp else 1.dp,
                        if (hyperOS) MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outlineVariant,
                        inputShape
                    )
                    .padding(
                        // 左内距收到 8dp（标准档），模式键与正文左缘同步左移到 24dp 口径；右侧保持 16dp（标准档）。
                        PaddingValues(
                            start = densityTokens.sm,
                            end = densityTokens.lg,
                            top = inputTopInset,
                            bottom = if (hyperOS) densityTokens.scale(6) else densityTokens.xs / 2
                        )
                    )
            ) {
                PendingAttachmentPreviewList(
                    attachments = pendingAttachments,
                    onRemoveAttachment = onRemoveAttachment,
                    onOpenInEditor = onOpenInEditor
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    CompositionLocalProvider(
                        LocalTextToolbar provides LocalTextToolbar.current
                    ) {
                        TextField(
                            value = inputFieldValue,
                            onValueChange = { new ->
                                inputFieldValue = new
                                onValueChange(new.text)
                            },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = LocalInputFontSizeSp.current.sp
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = inputFieldMinHeight, max = inputFieldMaxHeight)
                                .onFocusChanged { hasInputFocus = it.isFocused }
                                .focusRequester(inputFocusRequester),
                            placeholder = {
                                Text(
                                    stringResource(if (isBusy) R.string.chat_queue_hint else R.string.chat_input_placeholder),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = LocalInputFontSizeSp.current.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            enabled = true,
                            keyboardOptions = if (enterToSend) {
                                KeyboardOptions(imeAction = ImeAction.Send)
                            } else {
                                KeyboardOptions(imeAction = ImeAction.Default)
                            },
                            keyboardActions = if (enterToSend) {
                                KeyboardActions(onSend = { onSend() })
                            } else {
                                KeyboardActions.Default
                            },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            )
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.Start
                    ) {
                        // 仅当剪贴板确实含图片、且还没有图片附件时才出现，避免常驻/重复。
                        if (clipboardImageReady && !hasImageAttachment) {
                            IconButton(
                                onClick = {
                                    clipboardImageReady = false
                                    view.post { onPasteImageFromMenu() }
                                },
                                modifier = Modifier.size(densityTokens.scale(32))
                            ) {
                                Icon(
                                    Icons.Outlined.ContentPaste,
                                    contentDescription = pasteImageLabel,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(densityTokens.scale(18))
                                )
                            }
                        }
                        IconButton(
                            onClick = { showFullScreenInput = true },
                            modifier = Modifier
                                .padding(top = expandButtonTopOffset)
                                .size(densityTokens.scale(32))
                        ) {
                            Icon(
                                FeatherIcons.Maximize,
                                contentDescription = stringResource(R.string.chat_input_expand),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(densityTokens.scale(18))
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 顶部不再叠 4dp：正文与按钮行之间已有 TextField 自带的 16dp 下内距兜底。
                        .padding(top = 0.dp, bottom = densityTokens.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 模式名纯文字：底色容器已去掉，只保留文字色（AUTO 保留 error 安全语义）。
                        val modeTextColor = when (currentMode) {
                            AgentMode.AUTO -> MaterialTheme.colorScheme.error
                            AgentMode.BUILD,
                            AgentMode.PLAN,
                            AgentMode.EXPERT -> MaterialTheme.colorScheme.onSurface
                        }
                        val modeContext = LocalContext.current
                        // 模式选择菜单：点击按钮向上展开四个选项（自动/构建/计划/专家），选后才切换，不再循环切换。
                        var modeMenuExpanded by remember { mutableStateOf(false) }
                        Box(
                            modifier = Modifier.padding(start = Spacing.sm)
                        ) {
                            // 点击高亮裁剪进按钮圆角，不再方块溢出容器。
                            // 高度收到 32dp 与右侧图标齐平；横向内距左右对称，左侧外边距 8dp 补偿后文字仍对齐正文 24dp 口径。
                            PressableSurface(
                                onClick = { modeMenuExpanded = !modeMenuExpanded },
                                shape = RoundedCornerShape(Radius.xs),
                                contentPadding = PaddingValues(start = Spacing.sm, end = Spacing.sm, top = 0.dp, bottom = 0.dp),
                                // 与右侧 32dp 快捷图标齐平。
                                modifier = Modifier.height(densityTokens.scale(32))
                            ) {
                                Text(
                                    text = stringResource(currentMode.labelRes),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = modeTextColor
                                    )
                                )
                            }
                            if (modeMenuExpanded) {
                                Popup(
                                    alignment = Alignment.BottomStart, // 向上展开
                                    onDismissRequest = { modeMenuExpanded = false },
                                    properties = PopupProperties(focusable = true, dismissOnBackPress = true)
                                ) {
                                    val menuTokens = LocalUIDensityTokens.current
                                    Surface(
                                        shape = RoundedCornerShape(menuTokens.cardCorner),
                                        color = MaterialTheme.colorScheme.surface,
                                        shadowElevation = menuTokens.elevationMd,
                                        border = BorderStroke(menuTokens.scale(1), MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .width(IntrinsicSize.Min)
                                                .padding(vertical = 4.dp)
                                        ) {
                                            // 菜单顺序：自动 / 构建 / 计划 / 专家
                                            listOf(
                                                AgentMode.AUTO,
                                                AgentMode.BUILD,
                                                AgentMode.PLAN,
                                                AgentMode.EXPERT
                                            ).forEach { m ->
                                                val selected = m == currentMode
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            modeMenuExpanded = false
                                                            if (m != currentMode) {
                                                                onToggleMode(m)
                                                                // 切换后提示当前模式状态，避免用户不知道切到了什么。
                                                                Toast.makeText(
                                                                    modeContext,
                                                                    modeContext.getString(m.switchMessageRes),
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            }
                                                        }
                                                        .background(
                                                            if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                                                        )
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = stringResource(m.labelRes),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = if (selected) {
                                                            MaterialTheme.colorScheme.onSecondaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        }
                                                    )
                                                    if (selected) {
                                                        Spacer(Modifier.width(Spacing.xs))
                                                        Icon(
                                                            FeatherIcons.Check,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        // 模式名与右侧工具条之间的竖直分割线：仅当快捷工具条有任何启用项时才显示，
                        // 工具条全关后不再留下孤线（#369）。
                        val capability = reasoningCapabilityOf(activeProvider, activeProvider?.effectiveModel.orEmpty(), modelMetadata)
                        val hasReasoningControl = !capability.isKnown ||
                            capability.levels.isNotEmpty() || capability.canDisable
                        val hasQuickAction = inputBarPrefs.showModel ||
                            (workspaceViewModel != null && inputBarPrefs.showFolder) ||
                            inputBarPrefs.showMcp ||
                            (hasReasoningControl && inputBarPrefs.showThinking) ||
                            inputBarPrefs.showWebSearch
                        if (hasQuickAction) {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = Spacing.xs)
                                    .width(densityTokens.scale(1))
                                    .height(densityTokens.scale(14))
                                    .background(MaterialTheme.colorScheme.outline)
                            )
                        }

                        BoxWithConstraints(modifier = Modifier.weight(1f)) {
                            val density = LocalDensity.current
                            val maxWpx = with(density) { maxWidth.toPx() }
                            var itemWidths by remember { mutableStateOf<Map<InputBarQuickAction, Int>>(emptyMap()) }
                            // 溢出菜单打开弹层信号：每次点击溢出项时递增，对应弹层组件（隐形宿主）据此打开。
                            var modelOpenSignal by remember { mutableStateOf(0) }
                            var thinkingOpenSignal by remember { mutableStateOf(0) }
                            var folderOpenSignal by remember { mutableStateOf(0) }
                            // 内部溢出菜单点击信号 + 外部（斜杠命令）打开信号合并后传给模型弹层。
                            val modelCombinedSignal = modelOpenSignal + modelSheetOpenSignal
                            val thinkingCombinedSignal = thinkingOpenSignal + thinkingSheetOpenSignal
                            val folderCombinedSignal = folderOpenSignal + folderSheetOpenSignal
                            // 快捷栏按钮顺序统一为设置页「快捷栏」排序（按使用频率，高频靠前）。
                            // 每个可开关项携带图标/中文名/触发逻辑，供溢出菜单以「图标+文字」项展示。
                            val quickSlots: List<QuickActionSlot> = buildList {
                            add(QuickActionSlot(
                                action = InputBarQuickAction.MODEL,
                                icon = FeatherIcons.Cpu,
                                labelRes = R.string.inputbar_action_model,
                                onTrigger = { modelOpenSignal++ },
                                barVisible = inputBarPrefs.showModel,
                                buttonContent = @Composable {
                                        ModelIconButton(
                                            provider = activeProvider,
                                            providers = providers,
                                            modelMetadata = modelMetadata,
                                            onSelectModel = onSelectModel,
                                            forceOpenSheet = forceOpenModelSheet,
                                            onSelectSuccessInOnboarding = onSelectModelInOnboarding,
                                            onSheetDismiss = onModelSheetDismiss,
                                            onOpenProviders = onOpenProviders,
                                            runModelTest = onRunModelTest,
                                            openSignal = modelCombinedSignal,
                                            modifier = Modifier.onboardingTarget(OnboardingStep.OPEN_MODEL_PICKER)
                                        )
                                    },
                                    hostContent = @Composable {
                                        ModelIconButton(
                                            provider = activeProvider,
                                            providers = providers,
                                            modelMetadata = modelMetadata,
                                            onSelectModel = onSelectModel,
                                            onOpenProviders = onOpenProviders,
                                            runModelTest = onRunModelTest,
                                            openSignal = modelCombinedSignal,
                                            buttonVisible = false
                                        )
                                    }
                                ))
                                if (workspaceViewModel != null) {
                                    val ws = workspaceViewModel
                                    add(QuickActionSlot(
                                        action = InputBarQuickAction.FOLDER,
                                        icon = FeatherIcons.Folder,
                                        labelRes = R.string.inputbar_action_folder,
                                        onTrigger = { folderOpenSignal++ },
                                        barVisible = inputBarPrefs.showFolder,
                                        buttonContent = @Composable {
                                            WorkspaceIconButton(
                                                viewModel = ws,
                                                hasRunningSessions = hasRunningSessions,
                                                onSwitchConfirmed = onSwitchWorkspaceConfirmed,
                                                openSignal = folderCombinedSignal,
                                                modifier = Modifier.size(32.dp),
                                                iconSize = 20.dp
                                            )
                                        },
                                        hostContent = @Composable {
                                            WorkspaceIconButton(
                                                viewModel = ws,
                                                hasRunningSessions = hasRunningSessions,
                                                onSwitchConfirmed = onSwitchWorkspaceConfirmed,
                                                openSignal = folderCombinedSignal,
                                                buttonVisible = false
                                            )
                                        }
                                    ))
                                }
                                add(QuickActionSlot(
                                    action = InputBarQuickAction.MCP,
                                    icon = FeatherIcons.Box,
                                    labelRes = R.string.inputbar_action_mcp,
                                    onTrigger = { onOpenMcp() },
                                    barVisible = inputBarPrefs.showMcp,
                                    buttonContent = @Composable {
                                        IconButton(onClick = onOpenMcp, modifier = Modifier.size(32.dp)) {
                                            Icon(
                                                FeatherIcons.Box,
                                                contentDescription = stringResource(R.string.settings_mcp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    },
                                    hostContent = @Composable { }
                                ))
                                if (hasReasoningControl) add(QuickActionSlot(
                                    action = InputBarQuickAction.THINKING,
                                    icon = FeatherIcons.Zap,
                                    labelRes = R.string.inputbar_action_thinking,
                                    onTrigger = { thinkingOpenSignal++ },
                                    barVisible = inputBarPrefs.showThinking,
                                    buttonContent = @Composable {
                                        ReasoningEffortSelector(
                                            effort = reasoningEffort,
                                            capability = capability,
                                            protocol = activeProvider?.let { reasoningProtocolOf(it) } ?: ReasoningProtocol.OPENAI_CHAT,
                                            model = activeProvider?.effectiveModel.orEmpty(),
                                            onChange = onReasoningEffortChange,
                                            enabled = !isBusy,
                                            openSignal = thinkingCombinedSignal
                                        )
                                    },
                                    hostContent = @Composable {
                                        ReasoningEffortSelector(
                                            effort = reasoningEffort,
                                            capability = capability,
                                            protocol = activeProvider?.let { reasoningProtocolOf(it) } ?: ReasoningProtocol.OPENAI_CHAT,
                                            model = activeProvider?.effectiveModel.orEmpty(),
                                            onChange = onReasoningEffortChange,
                                            enabled = !isBusy,
                                            openSignal = thinkingCombinedSignal,
                                            buttonVisible = false
                                        )
                                    }
                                ))
                                add(QuickActionSlot(
                                    action = InputBarQuickAction.WEB_SEARCH,
                                    icon = FeatherIcons.Globe,
                                    labelRes = R.string.inputbar_action_web_search,
                                    onTrigger = { onToggleWebSearch() },
                                    barVisible = inputBarPrefs.showWebSearch,
                                    buttonContent = @Composable {
                                        // 单击切换联网搜索；长按跳「设置 → 搜索提供商」，与模型按钮长按跳供应商一致。
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .combinedClickable(
                                                    onClick = onToggleWebSearch,
                                                    onLongClick = onOpenSearchProviders
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                FeatherIcons.Globe,
                                                contentDescription = stringResource(R.string.chat_web_search_toggle),
                                                tint = if (webSearchEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    },
                                    hostContent = @Composable { }
                                ))
                            }.sortedBy { DEFAULT_QUICK_ACTION_ORDER.indexOf(it.action) }
                            val visibleItems = mutableListOf<QuickActionSlot>()
                            val overflowItems = mutableListOf<QuickActionSlot>()
                            // 开关关闭的项：不进快捷栏/溢出菜单，但仍保留隐形宿主，保证斜杠命令能打开对应抽屉（#451）。
                            val hiddenItems = quickSlots.filter { !it.barVisible }
                            // 首帧测量完成前 itemWidths 为空，用预估宽度分配，避免把全部按钮塞进单行被裁剪
                            // （表现为按钮「隐藏」且无溢出入口）。
                            val estimateW = with(density) { 32.dp.toPx() }.toInt()
                            var used = 0
                            for (slot in quickSlots) {
                                if (!slot.barVisible) continue
                                val w = itemWidths[slot.action] ?: estimateW
                                if (used + w <= maxWpx) {
                                    visibleItems.add(slot)
                                    used += w
                                } else {
                                    overflowItems.add(slot)
                                }
                            }
                            var overflowExpanded by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                visibleItems.forEach { slot ->
                                    Box(
                                        modifier = Modifier.onSizeChanged {
                                            itemWidths = itemWidths + (slot.action to it.width)
                                        }
                                    ) { slot.buttonContent() }
                                }
                                if (overflowItems.isNotEmpty()) {
                                    Box {
                                        // 溢出入口：MoreVert（···）图标，点开自绘紧凑菜单（图标+文字项）。
                                        IconButton(onClick = { overflowExpanded = !overflowExpanded }, modifier = Modifier.size(32.dp)) {
                                            Icon(
                                                Icons.Default.MoreVert,
                                                contentDescription = stringResource(R.string.chat_more_tools),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        // 与模式键、优化长按菜单同一套自绘 Popup：外壳 / 行高 / 图标 / 字号一致（#370）。
                                        if (overflowExpanded) {
                                            Popup(
                                                alignment = Alignment.BottomStart,
                                                onDismissRequest = { overflowExpanded = false },
                                                properties = PopupProperties(focusable = true, dismissOnBackPress = true)
                                            ) {
                                                val menuTokens = LocalUIDensityTokens.current
                                                Surface(
                                                    shape = RoundedCornerShape(menuTokens.cardCorner),
                                                    color = MaterialTheme.colorScheme.surface,
                                                    shadowElevation = menuTokens.elevationMd,
                                                    border = BorderStroke(menuTokens.scale(1), MaterialTheme.colorScheme.outlineVariant)
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .wrapContentWidth()
                                                            .padding(vertical = 4.dp)
                                                    ) {
                                                        overflowItems.forEach { slot ->
                                                            RestoreMenuRow(
                                                                icon = slot.icon,
                                                                label = stringResource(slot.labelRes),
                                                                enabled = true,
                                                                onClick = {
                                                                    overflowExpanded = false
                                                                    slot.onTrigger()
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            // 隐形宿主：让溢出项与开关关闭项中的弹层组件（model/thinking/folder）保持组合，
                            // 点击溢出菜单或斜杠命令递增 openSignal 时才能打开对应弹层（按钮本身隐藏）。
                            (overflowItems + hiddenItems).forEach { slot ->
                                Box(modifier = Modifier.size(0.dp)) {
                                    slot.hostContent()
                                }
                            }
                        }
                    }
                    if (inputBarPrefs.showOptimize) {
                        // 优化输入：单击把输入框内容交给模型润色后填回（空文本无反应）；长按跳默认模型配置页。
                        // 优化中：显示进度环，点击停止；非优化中显示 ✨，点击触发优化。
                        // 可撤销回填：按钮原地变成 ↺（还原态），单击直接还原原文，长按弹出还原/继续优化选项。
                        val isRestoreState = canUndoOptimize && !isOptimizing
                        val optimizeLabel = when {
                            isOptimizing -> stringResource(R.string.chat_optimize_stop)
                            isRestoreState -> stringResource(R.string.chat_optimize_undo)
                            else -> stringResource(R.string.chat_optimize_input)
                        }
                        var restoreMenuExpanded by remember { mutableStateOf(false) }
                        val progressAlpha by animateFloatAsState(
                            targetValue = if (isOptimizing) 1f else 0f,
                            animationSpec = tween(80),
                            label = "optimizeProgressAlpha"
                        )
                        val restoreRotation by animateFloatAsState(
                            targetValue = if (isRestoreState) 0f else -90f,
                            animationSpec = tween(160),
                            label = "optimizeRestoreRotation"
                        )
                        val restoreAlpha by animateFloatAsState(
                            targetValue = if (isRestoreState) 1f else 0f,
                            animationSpec = tween(160),
                            label = "optimizeRestoreAlpha"
                        )
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .semantics { contentDescription = optimizeLabel }
                                .combinedClickable(
                                    onClick = {
                                        when {
                                            isOptimizing -> onCancelOptimize()
                                            isRestoreState -> onUndoOptimize()
                                            value.isNotBlank() -> onOptimizeInput()
                                        }
                                    },
                                    onLongClick = {
                                        if (isRestoreState) {
                                            restoreMenuExpanded = true
                                        } else {
                                            onOpenOptimizeModelSettings()
                                        }
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (progressAlpha > 0f) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { alpha = progressAlpha },
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (restoreAlpha > 0f) {
                                Icon(
                                    FeatherIcons.RotateCcw,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer {
                                            alpha = restoreAlpha
                                            rotationZ = restoreRotation
                                        }
                                )
                            }
                            if (restoreAlpha < 1f) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { alpha = (1f - restoreAlpha) * (1f - progressAlpha) }
                                )
                            }
                            // 与模式选择菜单同一套自绘 Popup：正对按钮中心向上展开，行高 / 字号 / 内距对齐紧凑模式菜单。
                            if (restoreMenuExpanded) {
                                Popup(
                                    alignment = Alignment.BottomCenter,
                                    onDismissRequest = { restoreMenuExpanded = false },
                                    properties = PopupProperties(focusable = true, dismissOnBackPress = true)
                                ) {
                                    val menuTokens = LocalUIDensityTokens.current
                                    Surface(
                                        shape = RoundedCornerShape(menuTokens.cardCorner),
                                        color = MaterialTheme.colorScheme.surface,
                                        shadowElevation = menuTokens.elevationMd,
                                        border = BorderStroke(menuTokens.scale(1), MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .wrapContentWidth()
                                                .padding(vertical = 4.dp)
                                        ) {
                                            RestoreMenuRow(
                                                icon = FeatherIcons.RotateCcw,
                                                label = stringResource(R.string.chat_optimize_restore_original),
                                                enabled = true,
                                                onClick = {
                                                    restoreMenuExpanded = false
                                                    onUndoOptimize()
                                                }
                                            )
                                            RestoreMenuRow(
                                                icon = Icons.Default.AutoAwesome,
                                                label = stringResource(R.string.chat_optimize_continue),
                                                enabled = value.isNotBlank(),
                                                onClick = {
                                                    restoreMenuExpanded = false
                                                    onOptimizeInput()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (inputBarPrefs.showPlus) {
                        UploadIconButton(
                            enabled = true,
                            icon = FeatherIcons.Plus,
                            contentDescription = stringResource(R.string.chat_add_attachment),
                            onClick = { showAttachmentSheet = true }
                        )
                    }
                    SendButton(canSend = canSend, hasContent = hasContent, isBusy = isBusy, onSend = onSend, onStop = onStop)
                }
            }
        }
        }
    }

    if (showAttachmentSheet) {
        AttachmentSheet(
            canUploadFiles = canUploadFiles,
            canUploadImages = canUploadImages,
            onUploadFile = {
                showAttachmentSheet = false
                onUploadFile()
            },
            onUploadApp = {
                showAttachmentSheet = false
                onUploadApp()
            },
            onUploadImage = {
                showAttachmentSheet = false
                onUploadImage()
            },
            onTakePhoto = {
                showAttachmentSheet = false
                onTakePhoto()
            },
            onUploadCanvas = {
                showAttachmentSheet = false
                onUploadCanvas()
            },
            onDismiss = { showAttachmentSheet = false }
        )
    }

    if (showFullScreenInput) {
        FullScreenInputDialog(
            value = value,
            onValueChange = onValueChange,
            placeholder = stringResource(if (isBusy) R.string.chat_queue_hint else R.string.chat_input_placeholder),
            onPasteImageFromMenu = onPasteImageFromMenu,
            hasImageAttachment = hasImageAttachment,
            onDismiss = { showFullScreenInput = false }
        )
    }
}

/**
 * 全屏输入框：底部输入框被高度上限截断、框内滚动时，点右上角「展开」进入这里，
 * 用整屏编辑同一份草稿（内容实时回写，收起后输入框里就是最新文本）。
 */
@Composable
private fun FullScreenInputDialog(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onPasteImageFromMenu: () -> Unit = {},
    hasImageAttachment: Boolean = false,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            // 不设则 dialog window 是 WRAP_CONTENT，内容铺不满屏
            usePlatformDefaultWidth = false,
            // 不设则内容被系统栏 inset 挤进安全区，底色在状态栏处断开、露出后面的聊天界面
            decorFitsSystemWindows = false
        )
    ) {
        // dialog 有自己的 window：系统栏图标色要单独按当前主题设置，否则浅色主题下状态栏图标压在浅底上看不见。
        val view = LocalView.current
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val lightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f
        SideEffect {
            dialogWindow?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBackground
                    isAppearanceLightNavigationBars = lightBackground
                }
            }
        }

        val imeInset = rememberImeBottomInset()
        val focusRequester = remember { FocusRequester() }
        var clipboardImageReady by remember { mutableStateOf(false) }
        // 打开即聚焦，键盘不停，可以接着往下写。
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
        // 全屏输入与底部输入框保持一致的「粘贴图片」入口；菜单项文字在组合期取好。
        val pasteImageLabel = stringResource(R.string.chat_paste_image_action)
        val dialogContext = LocalContext.current
        val dialogClipboard = remember(dialogContext) {
            dialogContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        }
        // 弹窗打开即聚焦，等窗口拿到焦点后再读（后台读剪贴板会被系统拦）。
        var dialogWindowHasFocus by remember(view) { mutableStateOf(view.hasWindowFocus()) }
        DisposableEffect(view) {
            val listener = ViewTreeObserver.OnWindowFocusChangeListener { dialogWindowHasFocus = it }
            view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
            dialogWindowHasFocus = view.hasWindowFocus()
            onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
        }
        LaunchedEffect(dialogWindowHasFocus, dialogClipboard) {
            if (dialogWindowHasFocus) clipboardImageReady = dialogClipboard?.primaryHasImage(dialogContext) == true
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(bottom = imeInset)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.chat_input_fullscreen_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    if (clipboardImageReady && !hasImageAttachment) {
                        IconButton(
                            onClick = {
                                clipboardImageReady = false
                                onPasteImageFromMenu()
                            }
                        ) {
                            Icon(
                                Icons.Outlined.ContentPaste,
                                contentDescription = pasteImageLabel,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            FeatherIcons.Minimize,
                            contentDescription = stringResource(R.string.common_collapse_action),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                CompositionLocalProvider(
                    LocalTextToolbar provides LocalTextToolbar.current
                ) {
                    TextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .focusRequester(focusRequester),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = LocalInputFontSizeSp.current.sp
                        ),
                        placeholder = {
                            Text(
                                placeholder,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = LocalInputFontSizeSp.current.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        )
                    )
                }

            }
        }
    }
}

/** 优化长按菜单的自绘紧凑行：与模式菜单行同一套内距 / 字号，避免 DropdownMenuItem 默认 48dp 行高。 */
@Composable
private fun RestoreMenuRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
    Row(
        modifier = Modifier
            .wrapContentWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun UploadIconButton(
    enabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(32.dp)
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
internal fun SendButton(
    canSend: Boolean,
    hasContent: Boolean,
    isBusy: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    val densityTokens = LocalUIDensityTokens.current
    // AI 工作中：输入框为空显示停止按钮；有内容显示橙色发送（消息排队发送）；空闲时按常规发送按钮。
    // 可发送态用主题 primary 而非固定色，自定义主题包下随之推导变化；前景色按态取语义 on* 色。
    val showStop = isBusy && !hasContent
    val clickable = showStop || canSend
    val (buttonColor, iconTint) = when {
        showStop -> MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.onError
        isBusy -> Brand.Orange to MaterialTheme.semanticColors.onWarning
        canSend -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .size(densityTokens.scale(36))
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(densityTokens.scale(36))
                .clip(CircleShape)
                .background(buttonColor)
                .clickable(enabled = clickable, onClick = if (showStop) onStop else onSend),
            contentAlignment = Alignment.Center
        ) {
            if (showStop) {
                Icon(
                    FeatherIcons.Square,
                    contentDescription = stringResource(R.string.chat_stop),
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(
                    FeatherIcons.ArrowUp,
                    contentDescription = stringResource(R.string.chat_send),
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun ToolPermissionPanel(
    request: PendingToolPermission,
    onChoice: (PermissionChoice) -> Unit,
    modifier: Modifier = Modifier,
    sessionTitle: String = "",
    forceCollapse: Boolean = false,
    isScrolling: Boolean = false
) {
    var expanded by remember { mutableStateOf(true) }
    // 余额面板展开时同帧收起本面板，避免叠加
    val effectiveExpanded = expanded && !forceCollapse

    // 滚动弱化：用户上下滑动列表时，悬浮授权弹窗跟随淡化为 40%，避免遮挡用户查看背后消息；停止滑动后平滑恢复
    val panelAlpha by animateFloatAsState(
        targetValue = if (isScrolling) 0.4f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "permission-panel-alpha"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            // 内嵌于消息列表（列表 contentPadding 已提供水平留白），此处仅保留垂直间距，
            // 避免与列表 padding 叠加导致面板比消息气泡/输入框窄。
            .padding(vertical = Spacing.xs)
            .graphicsLayer { alpha = panelAlpha },
        color = chatPanelSurface(),
        shape = RoundedCornerShape(Radius.md),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.sm))
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = FeatherIcons.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(Modifier.width(Spacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = request.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = request.toolName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (request.origin == PendingToolPermission.ORIGIN_PLUGIN_PERMISSION) {
                        Text(
                            text = stringResource(R.string.chat_perm_plugin_source, request.pluginName.orEmpty(), request.pluginId.orEmpty()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val permissionSessionTitle = sessionTitle.ifBlank {
                        if (request.origin == PendingToolPermission.ORIGIN_PLUGIN_PERMISSION) request.sessionId else ""
                    }
                    if (permissionSessionTitle.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.chat_perm_session_label, permissionSessionTitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.size(28.dp)
                ) {
                    ExpandableChevronIcon(
                        expanded = effectiveExpanded,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 18.dp
                    )
                }
            }

            AnimatedVisibility(
                visible = effectiveExpanded,
                enter = expandEnter(),
                exit = expandExit()
            ) {
                Column {
                    Spacer(Modifier.height(Spacing.sm))
                    Surface(
                        shape = RoundedCornerShape(Radius.sm),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = androidx.compose.foundation.BorderStroke(
                            0.5.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                                    .heightIn(max = 160.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = request.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (request.details.isNotBlank()) {
                                    Spacer(Modifier.height(Spacing.xs))
                                    Text(
                                        text = request.details,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    val canRemember = request.rememberablePatterns.isNotEmpty()
                    val rememberLabel = when {
                        !canRemember -> request.rememberDisabledReason ?: stringResource(R.string.chat_perm_single_use_desc)
                        request.rememberablePatterns == listOf("*") -> stringResource(R.string.chat_perm_always_tool_desc)
                        else -> stringResource(R.string.chat_perm_always_prefix) + request.rememberablePatterns.joinToString("、")
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = rememberLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(Spacing.sm))
                    // 左对齐胶囊按钮行：不再各 weight(1f) 平分整行，改为按内容自适应宽度，
                    // 避免三个等宽大按钮占满整行、按钮偏大。
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.Start)) {
                        AgentActionButton(
                            text = stringResource(R.string.chat_perm_deny),
                            onClick = { onChoice(PermissionChoice.REJECT) },
                            tone = AgentActionTone.Danger,
                            pill = true
                        )
                        // 插件主动授权请求不产生永久授权：仅插件来源隐藏「始终允许」。
                        // 常规工具沿用 pill 行（本地已重构为内容自适应，与上游 weight 行不同）。
                        if (request.origin != PendingToolPermission.ORIGIN_PLUGIN_PERMISSION) AgentActionButton(
                            text = stringResource(R.string.chat_perm_always_allow),
                            onClick = { onChoice(PermissionChoice.ALWAYS) },
                            enabled = canRemember,
                            tone = AgentActionTone.Neutral,
                            pill = true
                        )
                        AgentActionButton(
                            text = stringResource(R.string.common_allow),
                            onClick = { onChoice(PermissionChoice.ONCE) },
                            tone = AgentActionTone.Success,
                            pill = true
                        )
                    }
                }
            }
        }
    }
}

/**
 * 失败错误气泡：风格对齐 ToolPermissionPanel / AskUserQuestionPanel（内联面板，与消息同宽）。
 * 默认折叠为一行标题（请求失败），点击展开完整错误详情；右上角可一键复制、可关闭。
 * Issue #55：作为失败回复下方的一条消息随消息流滚动，而非常驻输入框上方；折叠态收紧留白。
 */
@Composable
internal fun ErrorBubble(
    message: String,
    onDismiss: (() -> Unit)? = null
) {
    var expanded by remember(message) { mutableStateOf(false) }
    var copied by remember(message) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val copyScope = rememberCoroutineScope()
    val t = LocalUIDensityTokens.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs),
        color = chatPanelGlassOr(MaterialTheme.semanticColors.surfaceGlass),
        shape = RoundedCornerShape(Radius.md),
        border = BorderStroke(t.scale(1), glassBorderOr(MaterialTheme.semanticColors.surfaceGlassBorder))
    ) {
        // 折叠态收紧留白：上下内边距用 sm 而非 md，行内按钮收紧到 30dp，整卡高度贴近单行文字。
        Column(modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.sm))
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    FeatherIcons.AlertCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(t.scale(16))
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(R.string.chat_error_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                ExpandableChevronIcon(
                    expanded = expanded,
                    contentDescription = if (expanded) stringResource(R.string.common_collapse) else stringResource(R.string.common_expand),
                    tint = Brand.IconGray,
                    size = 18.dp
                )
                Spacer(Modifier.width(Spacing.md))
                IconButton(
                    onClick = {
                        copyScope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("error", message)))
                            copied = true
                        }
                    },
                    modifier = Modifier.size(t.scale(30))
                ) {
                    Icon(
                        if (copied) FeatherIcons.Check else FeatherIcons.Copy,
                        contentDescription = if (copied) stringResource(R.string.chat_copied) else stringResource(R.string.chat_copy),
                        tint = if (copied) MaterialTheme.colorScheme.primary else Brand.IconGray,
                        modifier = Modifier.size(t.scale(16))
                    )
                }
                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(t.scale(30))
                    ) {
                        Icon(
                            FeatherIcons.X,
                            contentDescription = stringResource(R.string.common_close),
                            tint = Brand.IconGray,
                            modifier = Modifier.size(t.scale(16))
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandEnter(),
                exit = expandExit()
            ) {
                Column {
                    Spacer(Modifier.height(Spacing.sm))
                    SelectionContainer {
                        Column(
                            modifier = Modifier
                                .heightIn(max = t.scale(160))
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 计划审查面板：AI 从 PLAN 模式切回 BUILD 时弹出，展示计划摘要供用户批准或继续反馈。
 * 风格与 ToolPermissionPanel / AskUserQuestionPanel 一致。
 */
@Composable
internal fun PlanApprovalPanel(
    state: PlanApprovalRequest,
    onApprove: () -> Unit,
    onRefine: () -> Unit,
    forceCollapse: Boolean = false,
    sessionTitle: String = ""
) {
    var expanded by remember { mutableStateOf(true) }
    // 余额面板展开时同帧收起本面板，避免叠加顶开输入框
    val effectiveExpanded = expanded && !forceCollapse

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        color = chatPanelSurface(),
        shape = RoundedCornerShape(Radius.md),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.sm))
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary)
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(R.string.chat_plan_completed),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                ExpandableChevronIcon(
                    expanded = effectiveExpanded,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 18.dp
                )
            }

            AnimatedVisibility(
                visible = effectiveExpanded,
                enter = expandEnter(),
                exit = expandExit()
            ) {
                Column {
                    // 多会话并行时标注这份计划属于哪个会话，避免用户批错对象
                    if (sessionTitle.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.chat_perm_session_label, sessionTitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(Spacing.xs))
                    }
                    if (state.reason.isNotBlank()) {
                        Spacer(Modifier.height(Spacing.xs))
                        SelectionContainer {
                            Column(
                                modifier = Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = state.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(Spacing.md))
                    // 左对齐胶囊按钮行：去掉 weight(1f) 平分整行，改为按内容自适应宽度，与权限/提问面板一致。
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.Start)) {
                        AgentActionButton(
                            text = stringResource(R.string.chat_continue_feedback),
                            onClick = onRefine,
                            tone = AgentActionTone.Neutral,
                            pill = true
                        )
                        AgentActionButton(
                            text = stringResource(R.string.chat_approve_and_implement),
                            onClick = onApprove,
                            tone = AgentActionTone.Success,
                            pill = true
                        )
                    }
                }
            }
        }
    }
}

/**
 * 会话持续目标（goal）的常驻卡片：置于输入框上方，显示目标文本、状态与暂停/恢复、清除操作。
 * 样式与输入框卡片一致（圆角 + 描边）。
 */
@Composable
private fun GoalBannerRow(
    goal: SessionGoalUi,
    onSetPaused: (Boolean) -> Unit,
    onClear: () -> Unit
) {
    val statusLabel = when (goal.status) {
        GoalStatus.ACTIVE -> stringResource(R.string.chat_goal_status_active)
        GoalStatus.PAUSED -> stringResource(R.string.chat_goal_status_paused)
        GoalStatus.COMPLETED -> stringResource(R.string.chat_goal_status_completed)
        GoalStatus.BLOCKED -> stringResource(R.string.chat_goal_status_blocked)
        GoalStatus.EXHAUSTED -> stringResource(R.string.chat_goal_status_exhausted)
    }
    val accent = when (goal.status) {
        GoalStatus.ACTIVE -> MaterialTheme.colorScheme.primary
        GoalStatus.COMPLETED -> MaterialTheme.semanticColors.success
        GoalStatus.BLOCKED, GoalStatus.EXHAUSTED -> MaterialTheme.colorScheme.error
        GoalStatus.PAUSED -> MaterialTheme.semanticColors.subtleText
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Spacing.sm),
        shape = RoundedCornerShape(Radius.lg),
        color = chatPanelSurface(),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.sm, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = FeatherIcons.Target,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.chat_goal_label, statusLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1
                )
                Text(
                    text = goal.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (goal.status == GoalStatus.ACTIVE || goal.status == GoalStatus.PAUSED) {
                IconButton(
                    onClick = { onSetPaused(goal.status == GoalStatus.ACTIVE) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = if (goal.status == GoalStatus.ACTIVE) FeatherIcons.Pause else FeatherIcons.Play,
                        contentDescription = stringResource(
                            if (goal.status == GoalStatus.ACTIVE) R.string.chat_goal_pause else R.string.chat_goal_resume
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            IconButton(onClick = onClear, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = FeatherIcons.X,
                    contentDescription = stringResource(R.string.chat_goal_clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/** 剪贴板里是否有图片（按 mimetype 判定，兼容 content:// 与纯 URI 投递）。 */
private fun ClipboardManager.primaryHasImage(context: Context): Boolean {
    val clip = primaryClip ?: return false
    val desc = clip.description
    for (i in 0 until clip.itemCount) {
        // 先看声明的 mimetype；小米 / 澎湃复制图片时经常写成 text/plain 或不声明。
        val declared = desc?.getMimeType(i)
        if (declared != null && declared.startsWith("image/")) return true
        // 再用 ContentResolver 查 uri 的真实类型兜底（相册、截图、浏览器都走这条路）。
        val uri = clip.getItemAt(i).uri ?: continue
        val resolved = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (resolved != null && resolved.startsWith("image/")) return true
    }
    return false
}
