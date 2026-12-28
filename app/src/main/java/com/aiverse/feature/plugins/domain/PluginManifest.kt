package com.aiverse.feature.plugins.domain

import com.aiverse.feature.agent.domain.dashboard.DashboardRefreshReason
import kotlinx.serialization.json.JsonObject

/** `contributes` 里指向包内 Markdown 文件的一条贡献。[file] 相对于包根目录。 */
data class PluginContributionRef(val id: String, val file: String)

/**
 * 插件页可挂载的宿主槽位。插件只能取这里的值，不能自定义插入位置，
 * 避免第三方入口打乱宿主布局；新增槽位属于宿主插件 API 变更。
 */
object PluginUiSlots {
    const val SETTINGS_GENERAL = "settings.general"
    const val SETTINGS_AI = "settings.ai"
    const val SETTINGS_ENVIRONMENT = "settings.environment"
    const val SETTINGS_PERMISSIONS = "settings.permissions"
    const val SETTINGS_DATA = "settings.data"
    const val SETTINGS_HELP = "settings.help"

    /** 侧栏底部、浏览器与设置之上。 */
    const val DRAWER_FOOTER = "drawer.footer"

    /** 聊天顶栏「更多」菜单底部。 */
    const val CHAT_HEADER_MENU = "chat.header.menu"

    /** 聊天输入框底部工具栏（附件按钮左侧）：只接受动作入口，以图标按钮呈现；handler 可返回卡片由宿主弹层渲染。 */
    const val CHAT_INPUT_TOOLBAR = "chat.input.toolbar"

    /** 聊天空态建议区。 */
    const val CHAT_WELCOME = "chat.welcome"

    /** 会话长按菜单。 */
    const val CHAT_SESSION_MENU = "chat.session.menu"

    /** 文件树文件/目录长按菜单。 */
    const val FILES_TREE_MENU = "files.tree.menu"

    /** 代码编辑器选中文本后的浮动菜单。 */
    const val EDITOR_SELECTION_MENU = "editor.selection.menu"

    /** 备份页「选择导出数据」组末尾，用于插件提供额外数据选项。 */
    const val BACKUP_DATA = "backup.data"

    val ALL = setOf(
        SETTINGS_GENERAL, SETTINGS_AI, SETTINGS_ENVIRONMENT, SETTINGS_PERMISSIONS, SETTINGS_DATA, SETTINGS_HELP,
        DRAWER_FOOTER, CHAT_HEADER_MENU, CHAT_INPUT_TOOLBAR, CHAT_WELCOME, CHAT_SESSION_MENU, FILES_TREE_MENU, EDITOR_SELECTION_MENU,
        BACKUP_DATA
    )

    /** 这些槽位只接受动作入口，不提供页面或提示词。 */
    val ACTION_ONLY = setOf(FILES_TREE_MENU, EDITOR_SELECTION_MENU, CHAT_INPUT_TOOLBAR)

    /** 这些槽位只接受数据选项：没有页面、没有 handler，由宿主渲染开关。 */
    val DATA_ONLY = setOf(BACKUP_DATA)

    /** 单插件在每个槽位可声明的入口数；超出在安装时拒绝，避免一个插件挤满列表。 */
    const val MAX_ENTRIES_PER_PLUGIN = 2

    /** 设置页槽位：只接受页面入口，交互型入口在聊天上下文里使用。 */
    fun isSettingsSlot(slot: String): Boolean = slot.startsWith("settings.")
}

/** 槽位入口的三种形态：HTML 页面、调用插件 runtime 的动作，或宿主渲染的数据选项。 */
enum class PluginUiEntryKind { PAGE, ACTION, DATA }

/** `uiEntries[].when` 的文件过滤条件；只对编辑器选区菜单生效，按当前文件扩展名 / 文件名决定是否显示。 */
data class PluginUiEntryWhenRef(
    val extensions: List<String> = emptyList(),
    val filenames: List<String> = emptyList()
)

/**
 * `contributes.uiEntries` 声明的一个槽位入口。`page` 与 `handler` 必须且只能出现一个；
 * `page` 是包内 HTML 相对路径，`handler` 走插件 runtime 的 `ui.invoke`。
 */
data class PluginPickerOptionRef(
    val id: String,
    val label: String,
    val description: String = ""
)

/** 清单声明的抽屉高度配置（解析前的原始形态，比例为 0..1 小数）。 */
data class PluginSheetHeightRef(
    val mode: String = "content",
    val initial: Float = 0.4f,
    val max: Float = 0.92f
)

data class PluginUiEntryRef(
    val id: String,
    val slot: String,
    val title: LocalizedText,
    val page: String? = null,
    val handler: String? = null,
    /** 仅动作入口：执行前让宿主弹确认框。 */
    val confirm: Boolean = false,
    val icon: String = "book",
    /** 静态兜底选项：入口点击后先弹宿主单选选择器，选中再把 selected 交给 handler。 */
    val picker: List<PluginPickerOptionRef> = emptyList(),
    /** 外壳形态：缺省 null 按 fullscreen；可选 "sheet" 原生底部抽屉。 */
    val presentation: String? = null,
    val sheet: PluginSheetHeightRef? = null,
    /** 仅 `editor.selection.menu`：按当前文件类型决定是否显示该动作。 */
    val whenFilter: PluginUiEntryWhenRef? = null
) {
    val kind: PluginUiEntryKind
        get() = when {
            slot == PluginUiSlots.BACKUP_DATA -> PluginUiEntryKind.DATA
            page != null -> PluginUiEntryKind.PAGE
            else -> PluginUiEntryKind.ACTION
        }
}

/** `contributes.workspaceTools` 声明的工作区工具项，包含入口元数据与页面定义文件引用。 */
data class PluginWorkspaceToolRef(
    val id: String,
    val title: LocalizedText,
    val description: LocalizedText,
    val icon: String = "play",
    val category: String = "通用",
    val pageFile: String
)

/** 插件运行时类型：`javascript` 用 node 启动，`python` 用 python3 启动。 */
object PluginRuntimeTypes {
    const val JAVASCRIPT = "javascript"
    const val PYTHON = "python"

    val ALL = setOf(JAVASCRIPT, PYTHON)
}

/** `contributes.runtime.dependencies` 声明的依赖输入。 */
data class PluginDependencyRef(val tool: String, val file: String)

/** 插件业务逻辑入口：容器内进程启动所需的信息。 */
data class PluginRuntimeRef(
    val type: String,
    val entry: String,
    val command: List<String>? = null,
    val dependencies: PluginDependencyRef? = null,
    /** 为 true 时进程不参与空闲回收，直到插件停用、卸载、版本替换或 App 进程结束。 */
    val resident: Boolean = false
)

/** `contributes.tools` 声明的 AI 可调用工具。`handler` 是 runtime 导出的 handlers 表里的稳定键。 */
data class PluginToolRef(
    val id: String,
    val title: LocalizedText,
    val description: LocalizedText,
    val inputSchema: String,
    val handler: String
)

/** `contributes.dashboards` 声明的自定义卡片面板；`refreshOn` 缺省按全部常用时机刷新。 */
data class PluginDashboardRef(
    val id: String,
    val handler: String,
    val refreshOn: Set<com.aiverse.feature.agent.domain.dashboard.DashboardRefreshReason> =
        com.aiverse.feature.agent.domain.dashboard.DashboardRefreshReason.DEFAULT
)

/**
 * `contributes.modes` 声明的工作模式。模式本身只提供提示词与工具过滤，权限语义仍由 [baseMode]
 * 对应的内置模式决定，插件不能绕过 PLAN 只读或危险操作确认。
 */
object PluginModeBaseModes {
    const val BUILD = "build"
    const val PLAN = "plan"
    const val EXPERT = "expert"

    val ALL = setOf(BUILD, PLAN, EXPERT)
}

data class PluginModeRef(
    val id: String,
    val name: LocalizedText,
    val description: LocalizedText = LocalizedText.single(""),
    val icon: String = "sliders",
    val baseMode: String = PluginModeBaseModes.BUILD,
    /** 包内自定义模式提示词 Markdown 相对路径；null 表示只做工具过滤与基础模式设置。 */
    val prompt: String? = null,
    val toolsAllow: List<String> = emptyList(),
    val toolsDeny: List<String> = emptyList()
)

/**
 * hook 的三种模式：`observe` 只观察并返回日志；`transform` 等待宿主应用结构化变更；
 * `review` 只在宿主 ASK 分支做代审核决定。
 */
object PluginHookModes {
    const val OBSERVE = "observe"
    const val TRANSFORM = "transform"
    const val REVIEW = "review"

    val ALL = setOf(OBSERVE, TRANSFORM, REVIEW)
}

/** 宿主支持的插件生命周期事件；清单 `event` 只能取这里的值。 */
/** 兼容旧调用点的别名；事件、模式、摘要的唯一事实源是 [HookEventSpec]。 */
object PluginHookEvents {
    val APP_STARTED = HookEventSpec.APP_STARTED.event
    val APP_FOREGROUND_CHANGED = HookEventSpec.APP_FOREGROUND_CHANGED.event
    val WORKSPACE_CHANGED = HookEventSpec.WORKSPACE_CHANGED.event
    val CHAT_SESSION_CREATED = HookEventSpec.CHAT_SESSION_CREATED.event
    val CHAT_SESSION_SELECTED = HookEventSpec.CHAT_SESSION_SELECTED.event
    val CHAT_SESSION_DELETED = HookEventSpec.CHAT_SESSION_DELETED.event
    val CHAT_SESSION_REWOUND = HookEventSpec.CHAT_SESSION_REWOUND.event
    val CHAT_MODEL_CHANGED = HookEventSpec.CHAT_MODEL_CHANGED.event
    val CHAT_REASONING_EFFORT_CHANGED = HookEventSpec.CHAT_REASONING_EFFORT_CHANGED.event
    val CHAT_MODE_CHANGED = HookEventSpec.CHAT_MODE_CHANGED.event
    val CHAT_MESSAGES_CHANGED = HookEventSpec.CHAT_MESSAGES_CHANGED.event
    val CHAT_QUEUE_CHANGED = HookEventSpec.CHAT_QUEUE_CHANGED.event
    val CHAT_MESSAGE_EDITED = HookEventSpec.CHAT_MESSAGE_EDITED.event
    val CHAT_MESSAGES_DELETED = HookEventSpec.CHAT_MESSAGES_DELETED.event
    val CHAT_APPROVAL_CHANGED = HookEventSpec.CHAT_APPROVAL_CHANGED.event
    val PLUGIN_INSTALLED = HookEventSpec.PLUGIN_INSTALLED.event
    val PLUGIN_UNINSTALLED = HookEventSpec.PLUGIN_UNINSTALLED.event
    val PLUGIN_ENABLED = HookEventSpec.PLUGIN_ENABLED.event
    val PLUGIN_DISABLED = HookEventSpec.PLUGIN_DISABLED.event
    val PROVIDER_MODEL_ADDED = HookEventSpec.PROVIDER_MODEL_ADDED.event
    val PROVIDER_MODEL_REMOVED = HookEventSpec.PROVIDER_MODEL_REMOVED.event
    val AGENT_RUN_STARTED = HookEventSpec.AGENT_RUN_STARTED.event
    val AGENT_RUN_FINISHED = HookEventSpec.AGENT_RUN_FINISHED.event
    val AGENT_REQUEST_STARTED = HookEventSpec.AGENT_REQUEST_STARTED.event
    val AGENT_REQUEST_FINISHED = HookEventSpec.AGENT_REQUEST_FINISHED.event
    val AGENT_TOOL_STARTED = HookEventSpec.AGENT_TOOL_STARTED.event
    val AGENT_TOOL_FINISHED = HookEventSpec.AGENT_TOOL_FINISHED.event
    val AGENT_COMPACTION = HookEventSpec.AGENT_COMPACTION.event
    val AGENT_TOOL_BEFORE = HookEventSpec.AGENT_TOOL_BEFORE.event
    val AGENT_TOOL_AFTER = HookEventSpec.AGENT_TOOL_AFTER.event
    val AGENT_HTTP_BEFORE = HookEventSpec.AGENT_HTTP_BEFORE.event
    val CHAT_MESSAGE_DISPLAY = HookEventSpec.CHAT_MESSAGE_DISPLAY.event
    val AGENT_PERMISSION_REVIEW = HookEventSpec.AGENT_PERMISSION_REVIEW.event
    val BACKUP_EXPORT_BEFORE = HookEventSpec.BACKUP_EXPORT_BEFORE.event
    val BACKUP_IMPORT_FINISHED = HookEventSpec.BACKUP_IMPORT_FINISHED.event

    /** 涉及备份文件与使用者数据的事件；声明这些事件必须同时声明 contributes.backup。 */
    val BACKUP = HookEventSpec.BACKUP_EVENTS

    /** 只允许 `mode: "transform"` 的事件。 */
    val TRANSFORM = HookEventSpec.TRANSFORM_EVENTS

    /** 只允许 `mode: "review"` 的事件。 */
    val REVIEW = HookEventSpec.REVIEW_EVENTS

    val ALL = HookEventSpec.ALL_EVENTS
}
/**
 * `contributes.hooks` 声明的一条生命周期 hook。[handler] 是 runtime 导出的 handlers 表里的稳定键；
 * [mode] 缺省为 [PluginHookModes.OBSERVE]，可写 hook 必须显式声明 `transform`。
 */
data class PluginHookRef(
    val id: String,
    val event: String,
    val handler: String,
    val mode: String = PluginHookModes.OBSERVE
)

/** `contributes.mcp` 声明的 MCP 配置文件；文件沿用现有 `{"mcpServers": {...}}` 结构。 */
data class PluginMcpRef(val id: String, val file: String)

/** 插件运行时注册提供商时可选的上游格式，分别复用宿主现有的 OpenAI / Anthropic / Gemini 适配器。 */
object PluginProviderFormats {
    const val OPENAI = "openai"
    const val ANTHROPIC = "anthropic"
    const val GEMINI = "gemini"

    val ALL = setOf(OPENAI, ANTHROPIC, GEMINI)
}

/**
 * `contributes.sessionSources[].handlers` 声明宿主会话 UI 应调用的插件 handler。
 * list/read 为只读必需能力；send/interrupt/create 供后续写操作逐步接入。
 */
data class PluginSessionSourceHandlersRef(
    val listSessions: String,
    val readSession: String,
    val sendMessage: String? = null,
    val interruptSession: String? = null,
    val createSession: String? = null,
    /** 可选：宿主请求插件刷新会话列表。插件应立即返回，随后通过 host API 推送结果。 */
    val refresh: String? = null
)

/**
 * `contributes.sessionSources` 声明一个外部会话源。宿主只读取插件返回的 session /
 * message JSON，不要求插件把历史写进本地数据库。
 */
data class PluginSessionSourceRef(
    val id: String,
    val title: LocalizedText,
    val handlers: PluginSessionSourceHandlersRef
)

/** `contributes.sessions[].handlers` 声明上游新版外部会话源对应的 runtime handler。 */
data class PluginExternalSessionHandlersRef(
    val refresh: String? = null,
    val readMessages: String,
    val createSession: String? = null,
    val deleteSession: String? = null,
    val renameSession: String? = null,
    val pinSession: String? = null,
    val watchMessages: String? = null,
    val readAttachment: String? = null
)

/** `contributes.sessions[]` 声明一个上游新版外部会话源（通过 `sessions.invoke` 调用）。 */
data class PluginExternalSessionRef(
    val id: String,
    val title: LocalizedText,
    val description: LocalizedText = LocalizedText.single(""),
    val handlers: PluginExternalSessionHandlersRef
)

/**
 * `contributes.shizuku` 声明插件使用 Shizuku。使用者单独授权后，插件可在 Android 系统
 * 直接执行任意命令；声明只保留用途说明。
 */
data class PluginShizukuRef(val purpose: String)

/**
 * `contributes.ssh` 声明插件使用 SSH 桥。声明只保留用途说明，展示在使用者授权界面。
 */
data class PluginSshRef(val purpose: String)

/**
 * `contributes.backup` 声明插件接收备份与还原事件。事件会带出完整备份文件，
 * 可能包含 API Key、会话记录等敏感数据，因此必须由使用者单独授权。
 */
data class PluginBackupRef(val purpose: String)

/**
 * `contributes.modelAccess` 声明插件会调用使用者已配置的 AI 供应商。
 * 声明本身不授予 Key 读取权限；请求经宿主适配器发出，会计入对应渠道的用量。
 */
data class PluginModelAccessRef(val purpose: String)

/**
 * `contributes.providers[]` 声明插件自带的上游提供商：插件在本机起一个 OpenAI 兼容网关，
 * 宿主把它当作普通供应商调用。`baseUrl` 是网关地址，端口由插件自行决定。
 *
 * 声明只描述「装好并启用后应出现在供应商列表里的一条记录」，写入由宿主完成；
 * 插件仍可在运行时用 `providers.*` 接口改地址、加模型。
 */
data class PluginProviderRef(
    val id: String,
    val name: LocalizedText,
    val description: LocalizedText,
    val format: String = PluginProviderFormats.OPENAI,
    val baseUrl: String
)

/** `contributes.overlay.surfaces[]` 声明的宿主托管浮层；页面由宿主 WebView 加载。 */
data class PluginOverlaySurfaceRef(
    val id: String,
    val page: String,
    val width: Int = 240,
    val height: Int = 320,
    val draggable: Boolean = true,
    val snap: String = PluginOverlaySnap.NONE
)

/**
 * 浮层松手后的吸附轴。窗口几何由宿主完成，插件只消费 `snap` 事件调整贴边后的表现。
 */
object PluginOverlaySnap {
    const val NONE = "none"
    const val X = "x"
    const val Y = "y"
    const val BOTH = "both"

    val ALL = setOf(NONE, X, Y, BOTH)
}

/** `contributes.overlay` 声明插件使用系统悬浮窗；使用者需在插件详情中单独授权。 */
data class PluginOverlayRef(
    val purpose: String,
    val surfaces: List<PluginOverlaySurfaceRef> = emptyList()
)


/** `contributes.executionBackends[].capabilities` 声明执行后端具备的能力与工作区行为。 */
data class PluginExecutionBackendCapabilitiesRef(
    val filesystem: Boolean = true,
    val command: Boolean = true,
    val terminal: Boolean = false,
    val fileWatch: Boolean = false,
    val portForward: Boolean = false,
    val isRemoteEnvironment: Boolean = true,
    val workspaceDiscovery: String = PluginBackendDiscoveryModes.SCAN,
    val projectConfigLocation: String = PluginBackendConfigLocations.APP_PRIVATE_DIR
)

object PluginBackendDiscoveryModes {
    const val SCAN = "scan"
    const val REGISTER = "register"
    const val HYBRID = "hybrid"

    val ALL = setOf(SCAN, REGISTER, HYBRID)
}

object PluginBackendConfigLocations {
    const val WORKSPACE_DIR = "workspaceDir"
    const val APP_PRIVATE_DIR = "appPrivateDir"

    val ALL = setOf(WORKSPACE_DIR, APP_PRIVATE_DIR)
}

/** `contributes.executionBackends[].handlers` 声明各执行能力对应的 runtime handler 名称。 */
data class PluginExecutionBackendHandlersRef(
    val fs: String? = null,
    val exec: String? = null,
    val execStream: String? = null,
    val execHealth: String? = null,
    val terminal: String? = null,
    val workspaceList: String? = null,
    val workspaceCreate: String? = null,
    val workspaceDelete: String? = null,
    val workspaceSelect: String? = null
)

/** `contributes.executionBackends[]` 声明一个插件提供的执行后端。 */
data class PluginExecutionBackendRef(
    val id: String,
    val name: LocalizedText,
    val description: LocalizedText = LocalizedText.single(""),
    val capabilities: PluginExecutionBackendCapabilitiesRef = PluginExecutionBackendCapabilitiesRef(),
    val handlers: PluginExecutionBackendHandlersRef
)

/** `contributes.workflows[].capabilities` 声明插件工作流的能力集。 */
data class PluginWorkflowCapabilitiesRef(
    val streaming: Boolean = true,
    val tools: Boolean = true,
    val compaction: Boolean = false,
    val titleGeneration: Boolean = false,
    val attachments: Boolean = false
)

/** `contributes.workflows[].handlers` 声明插件工作流对应的 runtime handler 名称。 */
data class PluginWorkflowHandlersRef(
    val startTurn: String,
    val cancelTurn: String,
    val compact: String? = null,
    val generateTitle: String? = null
)

/** `contributes.workflows[]` 声明一个插件提供的 Agent 工作流。 */
data class PluginWorkflowRef(
    val id: String,
    val title: LocalizedText,
    val description: LocalizedText = LocalizedText.single(""),
    val capabilities: PluginWorkflowCapabilitiesRef = PluginWorkflowCapabilitiesRef(),
    val handlers: PluginWorkflowHandlersRef
)

/**
 * 已通过结构校验的插件清单（`plugin.json`）。校验只证明格式合法，不代表可信：
 * 安装身份还取决于来源，清单里的 `id` / `publisher` 文本不是身份证明。
 */
data class PluginManifest(
    val manifestVersion: Int,
    val id: String,
    val name: LocalizedText,
    val version: SemVer,
    val publisher: String,
    val repository: String,
    val description: LocalizedText,
    val license: String,
    val pluginApi: String,
    val skills: List<PluginContributionRef>,
    val agents: List<PluginContributionRef>,
    val workspaceTools: List<PluginWorkspaceToolRef> = emptyList(),
    val uiEntries: List<PluginUiEntryRef> = emptyList(),
    val dashboards: List<PluginDashboardRef> = emptyList(),
    val modes: List<PluginModeRef> = emptyList(),
    val runtime: PluginRuntimeRef? = null,
    val tools: List<PluginToolRef> = emptyList(),
    val hooks: List<PluginHookRef> = emptyList(),
    val mcp: List<PluginMcpRef> = emptyList(),
    val sessionSources: List<PluginSessionSourceRef> = emptyList(),
    val executionBackends: List<PluginExecutionBackendRef> = emptyList(),
    val workflows: List<PluginWorkflowRef> = emptyList(),
    val sessions: List<PluginExternalSessionRef> = emptyList(),
    val themes: List<PluginContributionRef> = emptyList(),
    val shizuku: PluginShizukuRef? = null,
    val ssh: PluginSshRef? = null,
    val overlay: PluginOverlayRef? = null,
    val backup: PluginBackupRef? = null,
    val modelAccess: PluginModelAccessRef? = null,
    val providers: List<PluginProviderRef> = emptyList(),
    val languages: List<PluginLanguageRef> = emptyList(),
    val completions: List<PluginCompletionRef> = emptyList(),
    val languageServers: List<PluginLanguageServerRef> = emptyList(),
    val configPage: String? = null,
    val styleTokens: PluginStyleTokensRef? = null,
    /** 内置图标名，或包内 `.png` / `.webp` 相对路径；缺省用宿主默认图标。 */
    val icon: String? = null
) {
    /** 清单声明的贡献总数。 */
    val contributionCount: Int
        get() = skills.size + agents.size + workspaceTools.size + uiEntries.size + dashboards.size + modes.size +
            tools.size + hooks.size + mcp.size + sessionSources.size + executionBackends.size + workflows.size + sessions.size + themes.size + (if (shizuku != null) 1 else 0) + (if (ssh != null) 1 else 0) +
            (if (overlay != null) 1 + overlay.surfaces.size else 0) + (if (backup != null) 1 else 0) +
            (if (modelAccess != null) 1 else 0) + (if (configPage != null) 1 else 0) +
            providers.size +
            languages.size + completions.size + languageServers.size +
            (if (styleTokens != null) 1 else 0)
}

/** 安装与加载过程中的失败原因。UI 按 [PluginErrorCode] 取本地化文案，[detail] 是语言无关的定位信息。 */
enum class PluginErrorCode {
    ARCHIVE_UNREADABLE,
    ARCHIVE_TOO_LARGE,
    ARCHIVE_TOO_MANY_ENTRIES,
    ARCHIVE_ENTRY_TOO_LARGE,
    ARCHIVE_UNSAFE_PATH,
    ARCHIVE_DUPLICATE_ENTRY,
    MANIFEST_MISSING,
    MANIFEST_TOO_LARGE,
    MANIFEST_NOT_JSON,
    FIELD_MISSING,
    FIELD_INVALID,
    UNSUPPORTED_MANIFEST_VERSION,
    UNSUPPORTED_FIELD,
    UNSUPPORTED_CONTRIBUTION,
    API_INCOMPATIBLE,
    DUPLICATE_ID,
    FILE_MISSING,
    CONTENT_INVALID,
    /** 主题包插件不能在开发模式下登记。 */
    THEME_DEV_UNSUPPORTED,
    /** 开发项目声明的依赖尚未在项目目录安装；detail 为安装命令。 */
    DEV_DEPENDENCIES_MISSING,
    /** 开发项目自动构建失败；detail 为终端输出尾部。 */
    DEV_BUILD_FAILED,
    STORAGE_FAILED,
    PREVIEW_EXPIRED,
    /** 包内 plugin.json 的 repository 与商店索引登记的不一致；detail 带两个地址供界面展示。 */
    REPOSITORY_MISMATCH
}

data class PluginError(val code: PluginErrorCode, val detail: String = "")

/**
 * `contributes.languages` 声明的一份 TextMate 语法：插件启用后，编辑器按 [extensions] 匹配文件，
 * 用包内 [grammar]（`.json` 语法文件）上色。纯声明式，不启动插件进程。
 */
/**
 * `contributes.completions` 声明的一份补全词表：`file` 是包内 JSON（`{"words": [...]}`），
 * 按扩展名 / 文件名匹配当前文件后并入编辑器补全候选。
 */
data class PluginCompletionRef(
    val id: String,
    val file: String,
    val extensions: List<String>,
    val filenames: List<String> = emptyList()
)

/**
 * `contributes.languageServers` 声明的一个本地语言服务（LSP server）。
 *
 * 纯声明，安装插件不会自动装 server 或联网；命令只接受容器 PATH 中的简单程序名与不含路径的
 * 参数，`install` 只接受受支持的包管理器，避免借清单执行任意脚本。
 */
data class PluginLanguageServerRef(
    val id: String,
    val name: LocalizedText,
    val languageId: String,
    val extensions: List<String>,
    val filenames: List<String> = emptyList(),
    val command: List<String>,
    val initializationOptions: JsonObject? = null,
    val settings: JsonObject = JsonObject(emptyMap()),
    val install: List<String>? = null
)

data class PluginLanguageRef(
    val id: String,
    val name: LocalizedText,
    val scopeName: String,
    val grammar: String,
    val extensions: List<String>,
    val filenames: List<String> = emptyList()
)
