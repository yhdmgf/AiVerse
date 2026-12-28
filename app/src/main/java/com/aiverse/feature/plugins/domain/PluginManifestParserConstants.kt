package com.aiverse.feature.plugins.domain

// 从 PluginManifestParser 拆出的内部常量（原 private 成员，放宽为 internal 供同包解析器使用）

internal val TOP_LEVEL_KEYS = setOf(
    // 仅给编辑器（JSON Schema）用，宿主不解析其内容。
    "\$schema",
    "manifestVersion", "id", "name", "version", "publisher", "repository",
    "description", "license", "engines", "runtime", "contributes", "configPage", "styleTokens", "icon"
)
internal val ENGINE_KEYS = setOf("pluginApi")
internal val RUNTIME_KEYS = setOf("type", "entry", "command", "dependencies", "resident")
internal val RUNTIME_DEPENDENCY_KEYS = setOf("tool", "file")
internal val CONTRIBUTION_KEYS = setOf("id", "file")
internal val TOOL_KEYS = setOf("id", "title", "description", "inputSchema", "handler")
internal val HOOK_KEYS = setOf("id", "event", "handler", "mode")
internal val UI_ENTRY_KEYS = setOf(
    "id", "slot", "title", "page", "handler", "confirm", "icon", "picker", "presentation", "sheet", "when"
)
internal val UI_ENTRY_WHEN_KEYS = setOf("extensions", "filenames")
internal val WORKSPACE_TOOL_KEYS = setOf("id", "title", "description", "icon", "category", "pageFile")
internal val MODE_KEYS = setOf("id", "name", "description", "icon", "baseMode", "prompt", "toolsAllow", "toolsDeny")
internal val MODE_TOOL_NAME = Regex("^[A-Za-z][A-Za-z0-9_.-]{0,63}$")
internal val SESSION_SOURCE_KEYS = setOf("id", "title", "handlers")
internal val EXTERNAL_SESSION_KEYS = setOf("id", "title", "description", "handlers")
internal val EXTERNAL_SESSION_HANDLER_KEYS = setOf(
    "refresh", "readMessages", "createSession", "deleteSession", "renameSession", "pinSession",
    "watchMessages", "readAttachment"
)
internal val SESSION_SOURCE_HANDLER_KEYS =
    setOf("listSessions", "readSession", "sendMessage", "interruptSession", "createSession", "refresh")
internal val SHIZUKU_KEYS = setOf("purpose")
internal val SSH_KEYS = setOf("purpose")
internal val BACKUP_KEYS = setOf("purpose")
internal val MODEL_ACCESS_KEYS = setOf("purpose")
internal val PROVIDER_KEYS = setOf("id", "name", "description", "format", "baseUrl")
internal val OVERLAY_KEYS = setOf("purpose", "surfaces")
internal val LANGUAGE_KEYS = setOf("id", "name", "scopeName", "grammar", "extensions", "filenames")
internal val COMPLETION_KEYS = setOf("id", "file", "extensions", "filenames")
internal val LANGUAGE_SERVER_KEYS = setOf(
    "id", "name", "languageId", "extensions", "filenames", "command",
    "initializationOptions", "settings", "install"
)
internal val OVERLAY_SURFACE_KEYS = setOf("id", "page", "width", "height", "draggable", "snap")
internal val STYLE_TOKEN_KEYS = setOf(
    "chatInputRadius", "cardRadius", "buttonRadius", "fieldRadius", "bubbleRadius", "imageRadius",
    "userBubbleOpacity", "assistantBubbleOpacity", "chatPanelOpacity",
    "topBarOpacity", "drawerOpacity",
    "bubbleUserColor", "bubbleUserTextColor", "topBarColor", "topBarTextColor",
    "drawerColor", "drawerTextColor", "iconColor",
    "userBubbleStyle", "assistantBubbleStyle",
    "chatInputMinHeight", "chatInputShadow"
)
internal val PLUGIN_ID = Regex("^[\\p{L}][\\p{L}\\p{N}_-]{0,31}\\.[\\p{L}][\\p{L}\\p{N}_-]{0,31}$")
internal val PUBLISHER = Regex("^[a-z][a-z0-9-]{0,31}$")
internal val LOCAL_ID = Regex("^[A-Za-z][A-Za-z0-9_-]{0,63}$")
internal val HANDLER_NAME = Regex("^[A-Za-z][A-Za-z0-9_.-]{0,63}$")
internal val BUILTIN_ICON = Regex("^[a-z][a-z0-9-]{0,31}$")
internal val LANGUAGE_TAG = Regex("^[a-z]{2,3}(-[a-z0-9]{2,8})*$")
internal const val MAX_NAME = 80
/** 单个插件最多声明的语法数；超出的清单直接拒绝，避免一次注册几十份语法拖慢编辑器初始化。 */
internal const val MAX_LANGUAGES = 16
internal const val MAX_COMPLETIONS = 16
internal const val MAX_LANGUAGE_SERVERS = 16
internal const val MAX_LANGUAGE_SERVER_COMMAND_PARTS = 16
internal const val MAX_LANGUAGE_SERVER_COMMAND_CHARS = 200
internal const val MAX_LANGUAGE_SERVER_JSON_BYTES = 32 * 1024
internal val LANGUAGE_SERVER_LANGUAGE_ID = Regex("^[A-Za-z0-9][A-Za-z0-9_.+-]{0,63}$")
internal val LANGUAGE_SERVER_COMMAND = Regex("^[A-Za-z0-9][A-Za-z0-9_.+-]{0,63}$")
/** 允许作为安装命令首项的包管理器；不含 shell、解释器与下载器。 */
internal val LANGUAGE_SERVER_INSTALLERS = setOf(
    "npm", "pnpm", "yarn", "bun",
    "pip", "pip3", "pipx", "uv",
    "go", "cargo", "rustup", "gem", "composer", "dotnet", "opam",
    "apk", "apt", "apt-get", "dnf", "yum", "pacman", "zypper"
)
internal const val MAX_EXTENSIONS = 16
internal val SCOPE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9_.+-]{0,127}$")
internal val FILE_EXTENSION = Regex("^[a-z0-9]{1,16}$")
internal val FILE_NAME = Regex("^[A-Za-z0-9_.+-]{1,64}$")
internal const val MAX_DESCRIPTION = 600
internal const val MAX_COMMAND_PARTS = 16
internal const val MAX_COMMAND_PART_CHARS = 200
internal const val MAX_LICENSE = 100
internal const val MAX_REPOSITORY = 300
internal const val MAX_LOCALES = 16
internal const val MAX_IDS_PER_TYPE = 64
internal const val MAX_DASHBOARDS = 2
internal const val MAX_MODES = 16
internal const val MAX_MODE_TOOLS = 64
internal const val MAX_PICKER_OPTIONS = 20
internal const val MAX_SHIZUKU_PURPOSE = 200
internal const val MAX_SSH_PURPOSE = 200
internal const val MAX_BACKUP_PURPOSE = 200
internal const val MAX_MODEL_ACCESS_PURPOSE = 200
internal const val MAX_PROVIDERS = 64
internal const val MAX_EXECUTION_BACKENDS = 32
internal const val MAX_WORKFLOWS = 32
internal const val MAX_PROVIDER_BASE_URL = 2048
internal const val MAX_OVERLAY_PURPOSE = 200
internal const val MAX_WORKSPACE_TOOL_ICON = 32
internal const val MAX_WORKSPACE_TOOL_CATEGORY = 32
internal const val MAX_OVERLAY_SURFACES = 3
internal const val MIN_OVERLAY_EDGE = 48
internal const val MAX_OVERLAY_WIDTH = 720
internal const val MAX_OVERLAY_HEIGHT = 1200
internal val STYLE_TOKEN_RADIUS_RANGE = 0..48
internal val STYLE_TOKEN_OPACITY_RANGE = 10..100
internal val STYLE_TOKEN_SIZE_RANGE = 0..160
internal val STYLE_TOKEN_SHADOW_RANGE = 0..40
/** 各样式令牌的取值范围；颜色令牌不在其中，单独校验。 */
internal val STYLE_TOKEN_RANGES = mapOf(
    "chatInputRadius" to STYLE_TOKEN_RADIUS_RANGE,
    "cardRadius" to STYLE_TOKEN_RADIUS_RANGE,
    "buttonRadius" to STYLE_TOKEN_RADIUS_RANGE,
    "fieldRadius" to STYLE_TOKEN_RADIUS_RANGE,
    "bubbleRadius" to STYLE_TOKEN_RADIUS_RANGE,
    "imageRadius" to STYLE_TOKEN_RADIUS_RANGE,
    "userBubbleOpacity" to STYLE_TOKEN_OPACITY_RANGE,
    "assistantBubbleOpacity" to STYLE_TOKEN_OPACITY_RANGE,
    "chatPanelOpacity" to STYLE_TOKEN_OPACITY_RANGE,
    "topBarOpacity" to STYLE_TOKEN_OPACITY_RANGE,
    "drawerOpacity" to STYLE_TOKEN_OPACITY_RANGE,
    "chatInputMinHeight" to STYLE_TOKEN_SIZE_RANGE,
    "chatInputShadow" to STYLE_TOKEN_SHADOW_RANGE
)
internal val STYLE_TOKEN_COLOR_KEYS = setOf(
    "bubbleUserColor", "bubbleUserTextColor", "topBarColor", "topBarTextColor",
    "drawerColor", "drawerTextColor", "iconColor"
)
internal val STYLE_TOKEN_BUBBLE_STYLE_KEYS = setOf(
    "userBubbleStyle", "assistantBubbleStyle"
)
