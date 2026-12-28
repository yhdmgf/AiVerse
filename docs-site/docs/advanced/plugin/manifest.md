---
description: "AiVerse 文档「plugin.json 清单参考」：plugin.json 是插件的唯一入口声明。宿主仅加载清单中列出的内容；无法识别的字段和贡献类型将直接拒绝安装，不会静默忽略。"
---

# plugin.json 清单参考

`plugin.json` 是插件的唯一入口声明。宿主仅加载清单中列出的内容；无法识别的字段和贡献类型将直接拒绝安装，不会静默忽略。

清单有配套的 JSON Schema（`plugins/schema/plugin.schema.json`）：在编辑器里给 `plugin.json` 加上 `"$schema": "…/plugin.schema.json"`（相对路径指向该文件）后，字段名写错或类型不对会直接红线，还有字段补全与枚举提示。`$schema` 只给编辑器用，宿主会忽略它的内容。

插件项目不在本仓库里，相对路径指不到仓库内的 schema，脚手架生成的项目已把 `$schema` 指向仓库的 raw 地址（`https://raw.githubusercontent.com/yhdmgf/AiVerse/main/plugins/schema/plugin.schema.json`），编辑器联网即可获得补全与校验；也可以把 schema 复制进自己的仓库后改成相对路径。

## 顶层字段

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `$schema` | 否 | JSON Schema 地址，仅编辑器使用；宿主忽略 |
| `manifestVersion` | 是 | 固定为整数 `1` |
| `id` | 是 | 稳定插件标识，格式 `发布者.插件名` |
| `name` | 是 | 展示名称，字符串或按语言的对象，最多 80 字符，不能换行 |
| `version` | 是 | 语义化版本，如 `1.0.0`、`1.1.0-beta.1` |
| `publisher` | 是 | 发布者标识，必须等于 `id` 的第一段 |
| `repository` | 是 | 源码仓库，必须是 `https://` 地址，不能包含账号、查询参数或片段 |
| `description` | 是 | 用途说明，字符串或按语言的对象，最多 600 字符，允许换行 |
| `license` | 是 | 许可证名称，最多 100 字符 |
| `icon` | 否 | 插件列表与详情图标：内置图标名，或包内 `.png` / `.webp` 相对路径 |
| `engines` | 是 | 目前仅接受 `{"pluginApi": "版本范围"}` |
| `runtime` | 有 `tools` / `hooks` / `sessionSources` / `sessions` / `executionBackends` / `workflows` / `dashboards` 或带 `handler` 的 `uiEntries` 时必填 | 业务进程的入口与启动方式 |
| `contributes` | 否 | 提供的内容，至少一项；只靠顶层 `styleTokens` 的纯外观插件可整体省略 |
| `configPage` | 否 | 插件配置页，包内 HTML 相对路径；也可声明在 `contributes.configPage` 中 |
| `styleTokens` | 否 | 样式令牌；也可写在 `contributes.styleTokens`（两处都写时以 `contributes` 为准） |

### 插件图标

`icon` 只接受两种值：

- 内置图标名：小写字母开头，仅含小写字母、数字和连字符，最多 32 个字符，如 `terminal`、`book`、`settings`、`cloud`、`tool`、`monitor`、`package`；未知名称回退 `package`。
- 包内图片：以 `.png` 或 `.webp` 结尾的相对路径，如 `icons/logo.png`。图片必须位于包内，单文件不超过 256 KiB；宿主按最大边 160px 采样解码，无需提供多套尺寸。

不支持 SVG、JPEG 等其它格式，清单里写这些后缀会直接拒绝安装。图片解码失败或未声明 `icon` 时显示宿主默认的 `package` 图标。插件 HTML 页面内部仍可自行使用包内 SVG 图片，那与清单图标无关。

### id 与 publisher

- `id` 正则：`^[\p{L}][\p{L}\p{N}_-]{0,31}\.[\p{L}][\p{L}\p{N}_-]{0,31}$`，每段最多 32 个字符，允许 Unicode 字母；
- `publisher` 正则：`^[a-z][a-z0-9-]{0,31}$`，仅允许小写 ASCII，且必须等于 `id` 的第一段；
- 因此 `id` 第一段仍受 `publisher` 限制，只能是小写 ASCII（如 `yhdmgf`）；第二段（插件名）可使用中文；
- 清单 `id` 不能以 `dev-` 开头（宿主保留该前缀给开发版）；
- 插件 ID 同时用作安装目录名，安装后不应依赖重命名区分版本；
- 局部 ID（技能、工具、页面等）正则为 `^[A-Za-z][A-Za-z0-9_-]{0,63}$`：仅允许 ASCII 字母、数字、下划线和连字符，最多 64 个字符，同一类型内不可重复。

### 多语言文字

`name`、`description` 以及各贡献的 `title`、`description` 均可声明为字符串或语言对象：

```json
{
  "name": {"default": "Demo Kit", "zh-CN": "演示套件"},
  "description": {"default": "Demo plugin.", "zh-CN": "演示插件。"}
}
```

取值顺序为：完整语言标签（`zh-CN`）→ 语言（`zh`）→ `default` → `en` → 第一项。标签大小写和 `-`/`_` 不敏感，最多 16 种语言。

### 版本范围

`engines.pluginApi` 支持 `^1.1.0`、`~1.1.0`、`>=1.1.0 <2.0.0`、精确版本 `1.1.0`。不支持 `1.x`、`*`、`||` 和区间简写。宿主插件 API 为 `1.1.0`，范围必须包含该版本；旧的 `^1.0.0` 范围仍然有效，使用 `contributes.executionBackends`、`contributes.workflows`、`contributes.modes`、`contributes.languages`、`contributes.completions`、`contributes.languageServers`、`contributes.dashboards` 或 `uiEntries[].when` 的插件应要求 `^1.1.0`。

## runtime

```json
{
  "runtime": {
    "type": "javascript",
    "entry": "dist/main.js",
    "resident": true,
    "dependencies": {"tool": "npm", "file": "package.json"}
  }
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `type` | 是 | `javascript`（用 `node` 启动）或 `python`（用 `python3` 启动） |
| `entry` | 是 | 包内入口文件；JavaScript 用 `.js`/`.mjs`/`.cjs`，Python 用 `.py`，最大 2 MiB |
| `command` | 否 | 覆盖默认启动命令的字符串数组，直接交给 `execve`，不经 shell；最多 16 段，每段最多 200 字符，不得为绝对路径或包含 `..` |
| `dependencies` | 否 | 依赖输入：`tool` 为 `npm` 或 `pip`，`file` 分别为 `.json`（如 `package.json`）或 `.txt`（如 `requirements.txt`） |
| `resident` | 否 | 为 `true` 时进程不参与 10 分钟空闲回收，首次启动后常驻；停用、卸载、版本替换或 App 进程结束仍会关闭 |

存在 `contributes.tools`、`contributes.hooks`、`contributes.sessionSources`、`contributes.sessions`、`contributes.executionBackends`、`contributes.workflows`、`contributes.dashboards` 或使用 `handler` 的 `uiEntries` 时必须提供 `runtime`。TypeScript 源码构建见[运行时与 SDK](/advanced/plugin/source-build#运行时与-sdk)。

## contributes

`contributes` 是一个对象，可用键如下。普通数组每类最多 64 项（`dashboards` 最多 2 项；`sessions`、`executionBackends`、`workflows` 最多 32 项；`languages`、`completions`、`languageServers` 最多 16 项），至少要有其中一项：

| 键 | 类型 | 作用 |
| --- | --- | --- |
| `skills` | 数组 | 技能 Markdown |
| `agents` | 数组 | 子代理定义 |
| `workspaceTools` | 数组 | 右侧项目工具抽屉中的页面 |
| `modes` | 数组，最多 16 项 | 插件自定义工作模式，显示在聊天模式菜单内置模式下方（与内置模式之间有分隔线） |
| `uiEntries` | 数组 | 挂载到宿主槽位的页面入口或动作 |
| `dashboards` | 数组 | 聊天输入框上方的自定义面板，最多 2 项，需要 `runtime` |
| `tools` | 数组 | AI 可调用工具 |
| `hooks` | 数组 | 生命周期 hook |
| `mcp` | 数组 | MCP 服务器配置 |
| `sessionSources` | 数组 | 外部会话源 |
| `sessions` | 数组，最多 32 项 | 外部会话源（新版 `sessions.invoke` 协议） |
| `executionBackends` | 数组，最多 32 项 | 插件执行后端（文件系统、命令执行、终端与工作区） |
| `workflows` | 数组，最多 32 项 | 插件 Agent 工作流（对话回合、取消、压缩与标题） |
| `providers` | 数组 | 插件自带的 OpenAI 兼容上游 |
| `languages` | 数组 | 编辑器 TextMate 语法，最多 16 项 |
| `completions` | 数组 | 编辑器补全词表，最多 16 项，不需要 runtime |
| `languageServers` | 数组 | 本地 LSP server，最多 16 项，不需要 runtime |
| `shizuku` | 对象 | 声明使用 Shizuku |
| `ssh` | 对象 | 声明使用 SSH 桥 |
| `overlay` | 对象 | 声明系统浮层 |
| `backup` | 对象 | 声明接收备份与还原事件 |
| `modelAccess` | 对象 | 声明调用使用者已配置的 AI 供应商 |
| `styleTokens` | 对象 | 宿主组件纯装饰外观 |
| `themes` | 数组，1–8 项（仅主题插件） | 插件主题包（`schemaVersion: 1` 的 JSON） |
| `configPage` | 字符串 | 插件详情中的配置页 |

### modes

每项声明一个插件自定义工作模式。模式不引入新的权限语义：运行期仍按 `baseMode` 对应的内置模式判定权限，插件只定义名称、图标、提示词与工具过滤。`modes` 与 `configPage` 一样不需要 `runtime`。

```json
{
  "contributes": {
    "modes": [
      {
        "id": "review",
        "name": { "default": "Code Review", "zh-CN": "代码审查" },
        "description": { "default": "Read-only review.", "zh-CN": "只读审查。" },
        "icon": "shield",
        "baseMode": "plan",
        "prompt": "content/review.md",
        "toolsAllow": ["readFile", "list", "search"],
        "toolsDeny": ["writeFile", "Bash"]
      }
    ]
  }
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一插件内唯一；写入会话的键为 `<插件ID>:<局部ID>` |
| `name` | 是 | 本地化文本，≤ 80 字符 |
| `description` | 否 | 本地化文本，≤ 600 字符，默认空串 |
| `icon` | 否 | 内置图标短标签，正则 `^[a-z][a-z0-9-]{0,31}$`，默认 `sliders` |
| `baseMode` | 否 | `build`、`plan` 或 `expert`，默认 `build`；`auto` 会被拒绝（`FIELD_INVALID`） |
| `prompt` | 否 | 包内 `.md` 相对路径；文件须存在且正文不能为空。正文在角色身份之后注入系统提示词 |
| `toolsAllow` | 否 | 工具白名单，数组 ≤ 64；留空（默认）不限制。每项为 `^[A-Za-z][A-Za-z0-9_.-]{0,63}$` |
| `toolsDeny` | 否 | 工具黑名单，数组 ≤ 64；同时命中白名单与黑名单时黑名单优先 |

运行期行为：

- 插件启用后，模式出现在聊天输入框的模式菜单内置模式下方（与内置模式之间有分隔线）；选中后会话记录自定义模式键，权限按 `baseMode` 判定。
- 实际可用工具为：在可用工具集合内，按非空 `toolsAllow` 过滤，再排除 `toolsDeny`；自定义模式始终移除 `planMode`，避免会话模式与自定义模式脱节。
- 插件停用或卸载后模式立即失效；会话里保存的自定义键找不到时，回退到会话保存的基础权限模式继续运行。
- 插件配置页可以通过现有页面桥 `aicode.fs.write` 写入 `data://modes.json` 覆盖清单默认值。覆盖文件为 `{ "modes": [ ... ] }`，合法时整份列表替换清单声明；最多 16 项、文件 ≤ 256 KiB。覆盖条目的 `baseMode` 必填（`build` / `plan` / `expert`，缺省或非法会跳过该条目），`name` 必填（字符串 ≤ 200、本地化值 ≤ 600，与清单声明的 ≤ 80 不同）；`prompt` 直接放提示词正文（内联字符串，超过 128 KiB 字符时按空串处理）；其余字段规则与上表相同。文件整体缺失、无法解析、超过 256 KiB 或超过 16 项时回退清单默认值，不合法条目会被忽略。宿主在打开模式菜单或发送消息前会重读该文件，保存后下一轮立即生效。

### executionBackends

每项声明一个执行后端：`id`、`title`（兼容 `name`）、`description?`、`capabilities?` 与必填 `handlers`。`capabilities` 支持 `filesystem`（默认 true）、`command`（默认 true）、`terminal`、`fileWatch`、`portForward`、`isRemoteEnvironment`（默认 true）、`workspaceDiscovery`（`scan` / `register` / `hybrid`）和 `projectConfigLocation`（`workspaceDir` / `appPrivateDir`）；启用 `filesystem` / `command` / `terminal` 时必须分别提供 `handlers.fs` / `handlers.exec` / `handlers.terminal`；`projectConfigLocation` 为 `workspaceDir` 时 `isRemoteEnvironment` 必须为 `false`。`handlers` 还支持 `execStream`、`execHealth`、`workspaceList`、`workspaceCreate`、`workspaceDelete`、`workspaceSelect`。

> **当前支持范围**：`execStream` / `execHealth` 已真正启用；`workspaceList` / `workspaceCreate` / `workspaceDelete` / `workspaceSelect` 已接入 `WorkspaceRepository` 生命周期；`fileWatch` / `portForward` 按清单原值透传能力位，但执行后端协议暂无对应 handler，文件监听仍走页面桥 `fs.watch` / 本地 `host.ports.*`。完整协议见[插件执行后端](/advanced/plugin/execution-backends)。

### workflows

每项声明一个插件 Agent 工作流：`id`、`title`、`description?`、`capabilities?` 与必填 `handlers.startTurn` / `handlers.cancelTurn`。`capabilities` 支持 `streaming`（默认 true）、`tools`（默认 true）、`compaction`、`titleGeneration`、`attachments`（按需在 `handlers` 提供 `compact` / `generateTitle`）。

> **当前支持范围**：`workflow.invoke` 已由 SDK 的 `definePlugin()` 路由，并支持二进制 IPC 流式事件；`startTurn` 会收到本轮普通附件与图片、`providerId` / `model` / `reasoningEffort` 以及最多 20 条 `recentMessages`。附件句柄只在当前轮次有效，轮次结束或 `startTurn` 返回后读取会抛 `ATTACHMENT_EXPIRED`。二进制流路径下生成器 `return` 值不被宿主消费，需显式 `yield` 终止事件。完整协议见[插件 Agent 工作流](/advanced/plugin/workflows)。

### completions

纯数据词表，不需要 `runtime`。每项按扩展名或文件名匹配编辑器文件，两者至少提供一个；同一插件内 `id` 不能重复，最多 16 项。

```json
{
  "contributes": {
    "completions": [
      {"id": "kotlin-extra", "file": "completions/kotlin.json", "extensions": ["kt", "kts"]}
    ]
  }
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一插件内唯一 |
| `file` | 是 | 包内 UTF-8 JSON 词表，最大 256 KiB |
| `extensions` | 否（与 `filenames` 至少一项） | 不带点的小写扩展名，最多 16 个；每项 1–16 位小写字母/数字 |
| `filenames` | 否（与 `extensions` 至少一项） | 精确匹配的文件名，最多 16 个，每项 1–64 位字母/数字/`_`/`.`/`+`/`-` |

词表结构如下：

```json
{"words": ["coroutineScope", "launch", "withContext"]}
```

`words` 中每项最长 64 字符，不能含空白或控制字符；宿主会去重，并限制单文件 2000 项、多份词表合计 3000 项。候选会与当前文件里的标识符、内置语言关键字合并，点击候选或按回车插入。词表读取失败只影响这一份补全，不影响文件打开。

### themes

主题包仅提供静态外观资源，不需要 `runtime`。声明非空 `contributes.themes` 时整个清单必须是**纯主题包**：数组 1–8 项，每项使用 `{id, file}` 结构，`id` 在同包内唯一，`file` 为 ZIP 根目录下的 `.json` 相对路径；不能同时声明顶层 `runtime`、`configPage`（顶层或 `contributes.configPage`）或 `tools` / `hooks` / `uiEntries` / `workflows` / `sessions` / `styleTokens` 等其它贡献，否则报 `FIELD_INVALID` / `UNSUPPORTED_CONTRIBUTION`。

```json
{
  "contributes": {
    "themes": [{"id": "paper", "file": "themes/paper.json"}]
  }
}
```

下面是只提供图标颜色的 `themes/paper.json`：

```json
{
  "schemaVersion": 1,
  "name": "纸庭",
  "iconColors": {
    "light": {"normal": "#44352D", "selected": "#9A5038"},
    "dark": {"normal": "#F0E0D2", "selected": "#FFB59B"}
  }
}
```

主题 JSON 上限为 128 KiB，未知字段会被拒绝。`schemaVersion` 必须为整数 `1`；`name` 是非空单行名称，最多 80 字符。以下外观项至少提供一项，所有颜色均为不透明的 `#RRGGBB`，不接受简写、透明通道或颜色名称：

| 字段 | 格式 |
| --- | --- |
| `app` | 必须同时提供 `light` 和 `dark`。两套配色各需 10 个颜色字段：`primary`、`secondary`、`tertiary`、`background`、`surface`、`surfaceVariant`、`onSurface`、`onSurfaceVariant`、`outline`、`outlineVariant`。`background` 要与模式匹配（浅色相对亮度不低于 0.5，深色低于 0.5）。 |
| `icons` | 至多 256 项。键是点分隔的 ASCII 标识，例如 `chat.menu`；每段以小写字母开头，后接 ASCII 字母或数字，完整键最多 80 字符。每项至少包含 `file`、`lightColor`、`darkColor` 之一。只覆盖宿主已接入的图标，未知键不会显示。 |
| `glyphs` | 至多 256 项。键为 Feather 图形名（如 `search`、`trash-2`，大小写、下划线、空格与连字符不敏感；归一化为小写 kebab-case，如 `Trash2` → `trash-2`）或 `*` 兜底，归一化后须为内置 Feather 图标名且键长 ≤ 80。每项至少包含 `file`、`lightColor`、`darkColor` 之一。同一图形在全 App 的所有使用点共享覆盖；写错图形名会在导入时校验失败。 |
| `iconColors` | 用 `light`、`dark` 分别提供图标角色颜色。角色为 `normal`、`muted`、`selected`，可按需填写，但至少填写一个色值。 |
| `terminal` | 提供 `background`、`foreground`、`cursor` 和 `ansi`。`ansi` 必须是 16 个颜色字符串，前 8 个是标准色，后 8 个是对应亮色。 |
| `editor` | `light` / `dark` 至少提供一个；每个提供 `background`、`foreground`、`comment`、`string`、`keyword`、`number`、`function`、`type`、`variable`、`constant`、`operator`，可选 `selection`。`light` 背景相对亮度不低于 0.5，`dark` 低于 0.5；缺少的一侧回落到编辑器内置预设。 |
| `background` | `file` 指向包内背景图片；`opacity` 可省略，默认 `0.15`，范围 `0` 至 `0.2`。 |

`icons` 与 `glyphs` 中只填 `file` 的图标按图片原色显示；按当前明暗模式取 `lightColor` / `darkColor` 着色，当前模式未配置对应颜色时保留原色。图标按 `icons` 位置键 → `glyphs` 图形名 → `glyphs["*"]` 兜底 → 带位置键调用时的 `iconColors` 角色色 → 内置图标的顺序取值；`iconColors` 不会给主题位图着色。

图片 `file` 也相对于 ZIP 根目录，而不是主题 JSON 所在目录。图标与 `glyphs` 图形支持带透明通道的静态 PNG / WebP，文件上限 256 KiB，每边不超过 256 像素；背景支持静态 PNG / JPEG / WebP，文件上限 4 MiB，每边不超过 8192 像素且总像素数不超过 2400 万。无需提供额外的缩略图，宿主会生成。主题不读取外部 URL，也不执行任何脚本或页面。

主题包不需要运行时 SDK。TypeScript 项目可从 `@jieapi/plugin-sdk` 导入 `ThemePluginManifest` 与 `ThemePackSpec` 做类型检查。按[纯资源主题包](/advanced/plugin/packaging#纯资源主题包)打包并导入；启用后可在外观设置中选择整套主题，或在各外观项的下拉菜单选择单项来源。

### skills / agents

```json
{
  "skills": [{"id": "project-notes", "file": "skills/project-notes/SKILL.md"}],
  "agents": [{"id": "reviewer", "file": "agents/reviewer.md"}]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一类型内唯一 |
| `file` | 是 | 包内 `.md` 相对路径，最大 512 KiB |

技能和子代理的格式见[技能、子代理与 MCP](/advanced/plugin/skills-agents-mcp)。

### tools

```json
{
  "tools": [
    {
      "id": "echo",
      "title": {"default": "Echo", "zh-CN": "回显"},
      "description": {"default": "Echo the text.", "zh-CN": "回显文本。"},
      "inputSchema": "schemas/echo.input.json",
      "handler": "tools.echo"
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，决定 AI 工具名的一部分 |
| `title` | 是 | 展示名称，最多 80 字符 |
| `description` | 否 | 供 AI 参考的用途说明，最多 600 字符；省略时为空字符串 |
| `inputSchema` | 是 | 包内 `.json` JSON Schema 文件，最大 256 KiB，根必须是 `{"type": "object"}` |
| `handler` | 是 | 入口脚本 handler 表中的键，如 `tools.echo` |

工具需要 `runtime`。声明不会执行 handler，首次调用时才会启动进程。

### hooks

```json
{
  "hooks": [
    {"id": "run-log", "event": "agent.run.finished", "handler": "hooks.runFinished"},
    {"id": "guard-bash", "event": "agent.tool.before", "handler": "hooks.guardBash", "mode": "transform"},
    {"id": "review", "event": "agent.permission.review", "handler": "hooks.review", "mode": "review"}
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID |
| `event` | 是 | 必须是宿主支持的事件，参见[生命周期 Hooks](/advanced/plugin/hooks) |
| `handler` | 是 | 入口脚本 handler 表中的键 |
| `mode` | 否 | `observe`（默认）、`transform`、`review`；可写事件必须显式声明对应模式，声明错误将导致拒绝安装 |

`backup.export.before` 与 `backup.import.finished` 会带出完整备份包或写入暂存区，必须同时声明 `contributes.backup` 并由使用者授权；若声明了这两个事件却没有 `contributes.backup`，安装会被拒绝。

### modelAccess

```json
{
  "modelAccess": {
    "purpose": "在团队群聊中轮流调用多个模型"
  }
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `purpose` | 是 | 用途说明，最多 200 字符；显示在安装预览与插件详情 |

声明后可调用 `host.model.*` / `aicode.model.*`，请求计入对应供应商用量，插件拿不到 Key；未声明时返回 `MODEL_ACCESS_NOT_DECLARED`。调用方式见[模型句柄与流式调用](/advanced/plugin/model-handles)。

### providers

```json
{
  "providers": [
    {
      "id": "gateway",
      "name": {"default": "Local Gateway", "zh-CN": "本地网关"},
      "description": "插件内运行的 OpenAI 兼容网关",
      "format": "openai",
      "baseUrl": "http://127.0.0.1:18080/v1"
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一插件内唯一；落库后为 `plugin:<插件ID>:<局部ID>` |
| `name` | 是 | 提供商名称，最多 80 字符，支持多语言对象 |
| `description` | 是 | 一句话说明，最多 600 字符 |
| `format` | 是 | 固定 `openai` |
| `baseUrl` | 是 | `http`/`https` 绝对地址，不带账号信息，最多 2048 字符 |

插件启用时宿主按清单写入供应商列表，只补缺失条目、不覆盖使用者改过的名称、模型、Key 与代理；停用或卸载时移除。清单里删掉的条目会在下次启用时清掉。需要改端口或追加模型时用运行时接口，见[插件提供商](/advanced/plugin/shizuku-providers)。

### mcp

```json
{
  "mcp": [{"id": "project-context", "file": "mcp/project-context.json"}]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID |
| `file` | 是 | 包内 `.json` 文件，最大 256 KiB，内容为现有 MCP 配置格式 |

### 提供商

两种写法并存：清单里的 `contributes.providers` 由宿主在启用时写入供应商列表，字段见上文 [providers](#providers)；运行时的 `aicode.providers.register` 用于改端口、补模型与维护 Key，还支持 `anthropic` / `gemini`。详见[插件提供商](/advanced/plugin/shizuku-providers)。

插件 provider 的请求会自动携带 `X-AiCode-Session-Id` 请求头，值为当前 App 会话 ID，插件网关可用它把请求路由到对应会话。

### sessionSources（旧版）

`sessionSources` 声明外部会话源，用于侧栏展示插件或远端系统托管的会话分组、读取历史消息、发送消息、中断会话与刷新列表。必须提供 `runtime`。

```json
{
  "contributes": {
    "sessionSources": [
      {
        "id": "harness",
        "title": {"default": "Harness", "zh-CN": "外部会话"},
        "handlers": {
          "listSessions": "sessions.listSessions",
          "readSession": "sessions.readSession",
          "sendMessage": "sessions.sendMessage",
          "interruptSession": "sessions.interruptSession",
          "createSession": "sessions.createSession",
          "refresh": "sessions.refresh"
        }
      }
    ]
  }
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同插件内唯一，最多 64 项 |
| `title` | 是 | 本地化分组标题，最多 80 字符 |
| `handlers.listSessions` | 是 | 分页列出会话摘要的 handler |
| `handlers.readSession` | 是 | 分页读取指定会话历史消息的 handler |
| `handlers.sendMessage` | 否 | 向外部会话发送消息的 handler |
| `handlers.interruptSession` | 否 | 中断指定外部会话的 handler |
| `handlers.createSession` | 否 | 新建外部会话的 handler |
| `handlers.refresh` | 否 | 宿主触发列表刷新时调用的 handler |

协议字段、返回结构与插件侧推送方法见[外部会话源协议](/advanced/plugin/session#会话源协议)。

### sessions（新版）

`sessions` 声明新版外部会话源，通过 JSON-RPC `sessions.invoke` 调用 handler，与旧版 `sessionSources` 可共存，必须提供 `runtime`。

```json
{
  "contributes": {
    "sessions": [
      {
        "id": "remote",
        "title": {"default": "Remote Agents"},
        "description": "可选说明",
        "handlers": {
          "refresh": "sessions.refresh",
          "readMessages": "sessions.read",
          "watchMessages": "sessions.watch"
        }
      }
    ]
  }
}
```

- 数组最多 **32** 项；每项只允许 `id`、`title`、`description`、`handlers`，未知字段报 `UNSUPPORTED_FIELD`。
- `title` 必填本地化 ≤ 80；`description` 可选 ≤ 600（缺省空串）。
- `handlers` 必填，只允许 `readMessages`（**必填**）、`refresh`、`watchMessages`、`readAttachment`、`createSession`、`deleteSession`、`renameSession`、`pinSession`；handler 名匹配 `^[A-Za-z][A-Za-z0-9_.-]{0,63}$`。
- 当前接通状态：`refresh`、`readMessages`、`readAttachment`、`createSession`、`deleteSession`、`renameSession`、`pinSession` 已接入调用；`watchMessages` 作为通知调用并忽略返回值。完整入参、响应结构与 `host.sessions.*` 推送见[外部会话源协议](/advanced/plugin/session)。

### 主动授权请求

插件需要用户授权时，可以使用原生授权卡片：

```ts
const result = await hostCall('host.permissions.request', {
  sessionId: appSessionId,
  requestId: remoteRequestId,
  title: '执行远端命令',
  description: '运行项目测试',
  operation: {kind: 'command', command: 'npm test', workingDirectory: '/project'},
});
if (result.decision === 'allow') {
  // 将本次决定回传给实际执行方。
}
```

`sessionId` 必须是当前工作区会话 ID（或本插件自己的外部会话），`requestId` 在等待期间按插件内唯一，重复提交返回 `REQUEST_EXISTS`；`title` ≤ 200、`description` ≤ 4000、`operation` ≤ 8000 字符且 `operation.kind` ≤ 100。返回 `allow` / `deny` / `cancel`，只批准本次请求，不产生永久授权，也不覆盖宿主工具的权限判断。超时、工作区切换、会话移除或插件停用时取消。可用 `host.permissions.cancel({requestId})` 撤回，返回 `{cancelled}`；页面对应 `aicode.permissions.request(options)` / `cancel(requestId)`。卡片由 App 固定标注插件来源。请求默认等待 2 分钟，可用 `timeoutMs` 设置 1 秒至 10 分钟。

### workspaceTools

```json
{
  "workspaceTools": [
    {
      "id": "build-apk",
      "title": {"default": "Build APK", "zh-CN": "构建 APK"},
      "description": {"default": "Build the current project.", "zh-CN": "构建当前项目。"},
      "icon": "hammer",
      "category": "构建",
      "pageFile": "pages/build-apk.html"
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID |
| `title` | 是 | 本地化名称，最多 80 字符 |
| `description` | 否 | 本地化说明，最多 600 字符 |
| `icon` | 否 | 图标名/短标签，默认 `play`，去首尾空白后非空、最多 32 字符且不含控制字符 |
| `category` | 否 | 分类名，默认 `通用`，非空、最多 32 字符且不含控制字符 |
| `pageFile` | 是 | 包内 `.html`/`.htm` 页面，最大 2 MiB |

### languages

```json
{
  "languages": [
    {
      "id": "zig",
      "name": "Zig",
      "scopeName": "source.zig",
      "grammar": "syntaxes/zig.tmLanguage.json",
      "extensions": ["zig", "zon"],
      "filenames": ["build.zig.zon"]
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一插件的语言不可重名 |
| `name` | 是 | 本地化名称，最多 80 字符 |
| `scopeName` | 是 | TextMate scope，按 JSON Schema 要求以 `source.` 或 `text.` 开头、总长 ≤ 120 字符；宿主解析器实际接受 1–128 字符的标识符，但仍应按 Schema 书写 |
| `grammar` | 是 | 包内 TextMate grammar JSON，最大 2 MiB |
| `extensions` | 否（与 `filenames` 至少一项） | 不带点的小写扩展名，最多 16 个；每项 1–16 位小写字母/数字（宿主实际校验 `^[a-z0-9]{1,16}$`） |
| `filenames` | 否（与 `extensions` 至少一项） | 精确匹配的文件名，最多 16 个，每项 1–64 位字母/数字/`_`/`.`/`+`/`-`，如 `Dockerfile` |

插件启用后，宿主在打开文件时注册尚未加载的 grammar；扩展名和文件名映射用于为对应文件启用 TextMate 语法。纯声明式语言包不需要 `runtime`。

内置语法优先，插件不能覆盖内置 scope；多个插件声明同一 scope 时，宿主按插件 ID 稳定排序，先注册者生效。停用或卸载插件后映射立即移除，已打开的编辑器保留当前实例，重新打开文件后降级为纯文本；重启 App 后 grammar 才会从内存中释放。声明的 grammar 文件缺失或超过 2 MiB 会导致插件加载失败；文件存在但 JSON 解析失败时只影响该语言，不会阻止插件其他能力。

### languageServers

注册容器内的本地 LSP server。声明是纯数据，不需要 `runtime`；安装或启用插件不会自动安装或联网。宿主在打开匹配文件时于本地容器内启动 server，没装容器则不启动，文件照常打开。

```json
{
  "languageServers": [
    {
      "id": "gopls",
      "name": {"default": "Gopls", "zh-CN": "Gopls"},
      "languageId": "go",
      "extensions": ["go"],
      "filenames": ["go.work"],
      "command": ["gopls", "serve"],
      "install": ["go", "install", "golang.org/x/tools/gopls@latest"],
      "initializationOptions": {"usePlaceholders": true},
      "settings": {"gopls": {"staticcheck": false}}
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一插件内不可重名 |
| `name` | 是 | 本地化名称，最多 80 字符；只用于展示，不参与执行身份判断 |
| `languageId` | 是 | LSP languageId，如 `go`、`typescriptreact`，最多 64 字符 |
| `extensions` | 否（与 `filenames` 至少一项） | 不带点的小写扩展名，最多 16 个；每项 1–16 位小写字母/数字 |
| `filenames` | 否（与 `extensions` 至少一项） | 精确匹配的文件名，最多 16 个，每项 1–64 位字母/数字/`_`/`.`/`+`/`-` |
| `command` | 是 | 非空 argv，直接交给 execve，不经 shell |
| `install` | 否 | 用户点按安装按钮时在本地容器执行的 argv；首项限包管理器 |
| `initializationOptions` | 否 | 透传给 LSP `initialize` 的 JSON 对象，序列化后不超过 32 KiB |
| `settings` | 否 | 透传给 `workspace/configuration` 的 JSON 对象，序列化后不超过 32 KiB |

上面的 `initializationOptions` 与 `settings` 只是结构示意，实际键值按所用 server 的文档填写；`staticcheck: false` 表示不额外开启高开销检查。

`command` 最多 16 项。首项必须是容器 `PATH` 中的简单命令名（字母或数字开头，仅含字母、数字、`_`、`.`、`+`、`-`，最多 64 字符），如 `gopls`、`clangd`；后续参数每项最多 200 字符，不能包含 `/`、`\`、`..` 或控制字符。不允许绝对路径、相对路径或包内路径，插件包也不能携带要执行的二进制；请让使用者先把 server 安装到容器 `PATH`。server 通过标准输入输出说 LSP，不需要宿主桥或页面接口。

`install` 最多 16 项，首项必须是受支持的包管理器：`npm`、`pnpm`、`yarn`、`bun`、`pip`、`pip3`、`pipx`、`uv`、`go`、`cargo`、`rustup`、`gem`、`composer`、`dotnet`、`opam`、`apk`、`apt`、`apt-get`、`dnf`、`yum`、`pacman`、`zypper`。参数每项最多 200 字符，不能包含控制字符或 `..`；宿主会逐项加单引号后执行，不接受 shell 脚本、解释器或下载器。声明本身不会安装：插件详情页有「安装语言服务」入口；编辑器里 server 起不来且声明了 `install` 时也会弹出安装确认，点「开始安装」才在本地容器执行，可能需要联网并写入容器 `PATH`；失败时展示截断后的输出。插件详情的安装作为插件自己的终端任务执行，终端默认不显示这类标签，可以离开页面继续等待。安装只支持本机 PRoot 容器。

当前接入的能力：

- 补全：输入时把 server 的候选合并进补全列表，与 TextMate 语法、补全词表共存；不支持 snippet 占位符，`${1:xxx}` 会降级为纯文本插入。
- 诊断：支持 server 推送（`publishDiagnostics`）与主动拉取（`textDocument/diagnostic`）两种；结果画成波浪线，顶栏显示问题数，点按看说明。
- 悬停与跳转定义：长按符号弹出说明和定义位置，点定义把光标挪过去。
- 文档同步：只发改动区间；保存、关闭文件都会通知 server。
- 配置：server 查询 `workspace/configuration` 时按 `settings` 分段回值。

重命名、语义高亮暂未接入。多个插件命中同一文件时会弹一次选择，选中结果记在本机，插件换版本后重新询问。

`install` 是新增字段，开发期 `pluginApi` 仍为 `1.1.0`；旧版宿主会把含该字段的清单当作未知字段拒绝安装，发布后需要按实际兼容范围调整 `engines.pluginApi`。

声明只登记候选，不会自动选择或启动 server。使用者在编辑器中选择并确认后，宿主才按工作区启动进程，并把当前文件全文（包括未保存内容）发送给 server；插件停用、卸载或版本替换后，旧描述与正在使用的进程会失效。完整示例见 `plugins/samples/lsp-gopls/`。

### uiEntries

```json
{
  "uiEntries": [
    {
      "id": "memory",
      "title": {"zh-CN": "记忆管理", "en": "Memory"},
      "slot": "settings.ai",
      "page": "pages/memory.html",
      "icon": "book"
    },
    {
      "id": "sync",
      "title": {"zh-CN": "同步笔记", "en": "Sync notes"},
      "slot": "drawer.footer",
      "icon": "refresh",
      "handler": "actions.sync",
      "confirm": true
    }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一插件的入口不可重名 |
| `title` | 是 | 本地化名称，最多 80 字符 |
| `slot` | 是 | 宿主槽位，仅可取下表的值 |
| `page` | 二选一 | 包内 `.html`/`.htm` 页面，最大 2 MiB |
| `handler` | 二选一 | runtime 的 handler 名；需要声明 `runtime` |
| `confirm` | 否 | 仅动作入口：执行前弹确认框 |
| `icon` | 否 | 图标名，默认 `book`，最长 32 字符 |
| `picker` | 否 | 仅动作入口：`{ "items": [{ "id", "label", "description?" }] }`，最多 20 项；`id` 非空且 ≤ 100、`label` 非空且 ≤ 200、`description` ≤ 500，`id` 不可重复；选中项的 `id` 以 `selected` 传给 handler |
| `presentation` | 否 | 仅页面入口：`fullscreen`（默认）或 `sheet`（原生底部抽屉） |
| `sheet` | 否 | 仅 `presentation: "sheet"`：`{ "height": { "mode": "content" \| "fixed", "initial": 0.1–1, "max": 0.1–1 } }`；`initial` 默认 `0.4`、`max` 默认 `0.92`，`max` 小于 `initial` 时按 `initial` 处理 |
| `when` | 否 | 仅 `editor.selection.menu`：按 `extensions` / `filenames` 决定是否显示入口 |

除 `backup.data` 外，`page` 与 `handler` 必须且只能出现一个。`settings.*` 槽位只接受 `page`；`files.tree.menu`、`editor.selection.menu` 与 `chat.input.toolbar` 只接受 `handler`；`backup.data` 只接受数据选项（不能写 `page` / `handler` / `confirm`）。动作上下文与返回行为见[槽位入口](/advanced/plugin/ui-pages#槽位入口)；`chat.input.toolbar` 的 handler 返回 Adaptive Card 时宿主用底部弹层渲染，卡片内按钮可回调同一 handler，见[自定义面板](/advanced/dashboard-cards#插件面板)。

`chat.input.toolbar` 入口以内置按钮同尺寸的图标出现在输入框工具栏「+」左侧，`icon` 建议明确指定。

`editor.selection.menu` 的动作可以用 `when` 限定适用文件；不写时始终显示。`when.extensions` 是不带点的小写扩展名，`when.filenames` 是精确文件名，两者至少写一个，最多各 16 个。例如 JSON 格式化动作只在 `.json` / `.jsonc` 文件中出现：

```json
{
  "id": "format-json",
  "title": "格式化 JSON",
  "slot": "editor.selection.menu",
  "handler": "editor.formatJson",
  "when": { "extensions": ["json", "jsonc"] }
}
```

| `slot` | 位置 |
| --- | --- |
| `settings.general` | 设置页「通用」分组末尾 |
| `settings.ai` | 设置页「AI 配置」分组末尾 |
| `settings.environment` | 设置页「运行环境」分组末尾 |
| `settings.permissions` | 设置页「权限与后台」分组末尾 |
| `settings.data` | 设置页「数据与诊断」分组末尾 |
| `settings.help` | 设置页「帮助与关于」分组末尾 |
| `drawer.footer` | 侧栏底部，浏览器与设置之上 |
| `chat.header.menu` | 聊天顶栏「更多」菜单底部 |
| `chat.input.toolbar` | 聊天输入框工具栏，「+」附件按钮左侧的图标按钮 |
| `chat.welcome` | 聊天空态建议区，最多展示 3 条 |
| `chat.session.menu` | 会话长按菜单，删除项之前 |
| `files.tree.menu` | 文件树文件/目录长按菜单，插件项在删除之前 |
| `editor.selection.menu` | 代码编辑器选中文本后的浮动菜单 |
| `backup.data` | 备份页「选择导出数据」组末尾，只接受数据选项；授权后显示并参与导出 |

同一插件在每个槽位最多声明 2 个入口（`backup.data` 最多 1 个）；超出会在安装时拒绝。入口顺序由宿主决定：宿主自己的项始终在前，插件项按插件显示名与声明顺序排列，插件不能指定排序或插入位置。

### dashboards

在聊天输入框上方（供应商面板之后）挂一张自定义面板，内容由 runtime handler 返回 Adaptive Card。面板默认不占位：handler 首次返回卡片后才显示；之后返回 `null` 则本次不展示（让出位置），下一次按 `refreshOn` 再询问时返回卡片又会出现，所以插件可以自己决定什么时候出现。面板没有固定标题，收起态显示卡片 `compact`，展开后 `compact` 仍作为顶行、`body` 在其下方展开，全部由卡片决定。为兼容旧版插件，运行时解析会接受并忽略清单里的 `contributes.dashboards[].title`，不再将其作为不支持的字段拒绝导入。同一 handler 也接收卡片内 `submit` 按钮的回调，可借此在进程内保持状态。需要声明 `runtime`，每个插件最多 2 个面板，宿主同时最多展示 4 个。

```json
{
  "contributes": {
    "dashboards": [
      {
        "id": "quota",
        "handler": "dashboard.render",
        "refreshOn": ["session", "done", "manual", "button"]
      }
    ]
  }
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一插件的面板不可重名 |
| `handler` | 是 | runtime 的 handler 名，经 `dashboard.invoke` 调用 |
| `refreshOn` | 否 | 订阅的刷新时机，可多选：`session`（会话就绪）/ `llm`（每次模型请求返回）/ `done`（一轮任务结束）/ `manual`（手动刷新）/ `button`（卡片内刷新按钮）；缺省或空数组均为 `session`、`done`、`manual`、`button` |

handler 参数与返回值见[进程协议](/advanced/plugin/tools-runtime#进程协议)，卡片写法与 `submit` 回调见[自定义面板](/advanced/dashboard-cards#插件面板)。完整示例见 `plugins/samples/dashboard-demo/`。

### configPage

```json
{
  "contributes": {
    "configPage": "pages/config.html"
  }
}
```

也可写在顶层：

```json
{
  "configPage": "pages/config.html",
  "contributes": {"skills": [{"id": "hello", "file": "skills/hello/SKILL.md"}]}
}
```

配置页仅出现在「设置 → 插件」的插件详情中，与启停、卸载等原生项通过分段控件切换，不会混入设置主菜单。必须是包内 `.html`/`.htm` 文件。

### shizuku

```json
{
  "contributes": {
    "shizuku": {"purpose": "切换免打扰与查询系统设置"}
  }
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `purpose` | 是 | 用途说明，最多 200 字符，展示在授权界面 |

声明不会自动获得授权。使用者需在插件详情中单独开启 Shizuku 权限，且系统中的 Shizuku 服务须正在运行。

### overlay

```json
{
  "contributes": {
    "overlay": {
      "purpose": "悬浮小组件与状态 HUD",
      "surfaces": [
        {"id": "pet", "page": "pages/pet.html", "width": 240, "height": 320, "draggable": true, "snap": "x"}
      ]
    }
  }
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `purpose` | 是 | 用途说明，最多 200 字符 |
| `surfaces` | 是 | 至少 1 个、最多 3 个浮层页面 |

每个 surface：

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 局部 ID，同一插件内唯一 |
| `page` | 是 | 包内 `.html`/`.htm` 页面 |
| `width` | 否 | 默认宽度，单位 dp，默认 240，范围 48–720 |
| `height` | 否 | 默认高度，单位 dp，默认 320，范围 48–1200 |
| `draggable` | 否 | 是否允许拖动，默认 `true` |
| `snap` | 否 | 松手吸附轴：`none`、`x`、`y`、`both`，默认 `none` |

浮层需要 App 获得「显示在其他应用上层」的系统权限；满足后首次 `overlay.create` 会自动记录该插件的授权，无需提前在详情页单独开启（详情页开关可随时关闭并清理窗口）。

### backup

```json
{
  "contributes": {
    "backup": {"purpose": "把额外数据随备份一起导出"},
    "hooks": [
      {"id": "before-export", "event": "backup.export.before", "handler": "hooks.onExportBefore"},
      {"id": "after-import", "event": "backup.import.finished", "handler": "hooks.onImport"}
    ],
    "uiEntries": [
      {"id": "extra-data", "title": "记忆 / 技能", "slot": "backup.data", "icon": "package"}
    ]
  }
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `purpose` | 是 | 用途说明，最多 200 字符，展示在授权界面 |

声明不会自动获得授权。使用者需在插件详情中单独开启「备份与还原事件」授权，停用期间不派发，重新启用后恢复；卸载插件会撤销授权。

`backup.data` 槽位在插件已启用、声明 `contributes.backup` 并取得使用者授权后显示在备份页「选择导出数据」中，勾选后参与导出与还原。暂存目录、备份区段与事件 payload 见[备份与还原事件](/advanced/plugin/hooks#备份与还原事件)。

## 会被拒绝的声明方式

| 声明方式 | 结果 |
| --- | --- |
| 顶层或对象内出现未支持的字段 | `UNSUPPORTED_FIELD`，提示具体路径 |
| `contributes` 中出现未支持的贡献键 | `UNSUPPORTED_CONTRIBUTION`，提示具体路径 |
| `manifestVersion` 不是 `1` | 拒绝安装 |
| `id` 不是两段、任一段为空或超过 32 字符、含非法字符，或第一段不是小写 ASCII（须与 `publisher` 规则一致） | `FIELD_INVALID` |
| `publisher` 与 `id` 第一段不一致 | `FIELD_INVALID` |
| `repository` 不是 https、包含账号或查询参数 | `FIELD_INVALID` |
| 技能/子代理的 `file` 不是 `.md` | `FIELD_INVALID` |
| 工具 `inputSchema` 不是 `.json` 或根不是 object | `FIELD_INVALID` / `CONTENT_INVALID` |
| 存在 `tools`、`hooks`、`sessionSources`、`sessions`、`executionBackends`、`workflows` 或带 `handler` 的 `uiEntries` 但未声明 `runtime` | `FIELD_MISSING` |
| hook 的 `event` 不在支持列表，或 `mode` 与事件不匹配 | `FIELD_INVALID` |
| `languageServers` 的命令首项是路径，或参数包含 `/`、`\`、`..`、控制字符 | `FIELD_INVALID` |
| `languageServers` 的 `extensions` / `filenames` 都为空，或 JSON 参数超过 32 KiB | `FIELD_INVALID` |
| 同一类型内 `id` 重复 | `DUPLICATE_ID` |
| `contributes` 为空或仅包含未支持的类型 | `FIELD_INVALID` |

更完整的导入报错排查参见[打包、导入与排错](/advanced/plugin/packaging)。

## 附录：本实现的贡献类型总表

## plugin.json 全字段

```json
{
  "$schema": "../schema/plugin.schema.json",
  "manifestVersion": 1,
  "id": "community.demo-kit",
  "name": { "default": "Demo Kit", "zh-CN": "演示套件" },
  "version": "1.0.0",
  "publisher": "community",
  "repository": "https://github.com/example/demo-kit",
  "description": { "default": "A demo plugin.", "zh-CN": "演示插件。" },
  "license": "MIT",
  "icon": "icons/icon.png",
  "engines": { "pluginApi": "^1.1.0" },
  "runtime": {
    "type": "javascript",
    "entry": "dist/main.js",
    "dependencies": { "tool": "npm", "file": "package.json" },
    "resident": true
  },
  "contributes": {}
}
```

顶层**只允许**这 15 个键，多出任何一个都以 `UNSUPPORTED_FIELD` 拒绝安装：

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `$schema` | 否 | 仅给编辑器用，宿主不解析其内容 |
| `manifestVersion` | 是 | 整数 `1`，其它值拒绝 |
| `id` | 是 | `发布者.插件名`，正则见下 |
| `name` | 是 | 本地化文本，≤ 80 字符，不能含换行 |
| `version` | 是 | 严格语义化版本，构建元数据会被丢弃 |
| `publisher` | 是 | 必须等于 `id` 第一段 |
| `repository` | 是 | `https://`，须有主机与非空路径，不能含账号、查询串、锚点，≤ 300 |
| `description` | 是 | 本地化文本，≤ 600 字符，允许换行 |
| `license` | 是 | ≤ 100 字符 |
| `icon` | 否 | 内置图标名，或包内 `.png` / `.webp` 相对路径 |
| `engines` | 是 | 只能是 `{ "pluginApi": "范围" }` |
| `runtime` | 条件必填 | 有 `tools` / `hooks` / `sessionSources` / `sessions` / `executionBackends` / `workflows`，或 `uiEntries` 里有带 `handler` 的入口时必填 |
| `contributes` | 否 | 贡献集合；**可以整体省略**（例如只靠顶层 `styleTokens` 做纯外观插件） |
| `configPage` | 否 | 配置页 HTML 路径；也可写在 `contributes.configPage` |
| `styleTokens` | 否 | 样式令牌；也可写在 `contributes.styleTokens`（两处都写时以 `contributes` 为准） |

### id 与 publisher

- `id` 正则：`^[\p{L}][\p{L}\p{N}_-]{0,31}\.[\p{L}][\p{L}\p{N}_-]{0,31}$`，两段各 ≤ 32 字符，允许 Unicode 字母；
- `publisher` 正则：`^[a-z][a-z0-9-]{0,31}$`，只允许小写 ASCII，且必须等于 `id` 第一段；
- 因此 `id` 第一段实际仍受 `publisher` 约束，只能是 `yhdmgf` 这类小写 ASCII；第二段（插件名）可以用中文；
- `id` 同时是安装目录名；商店侧要求第一段是作者名，`aiverse.*` 为官方保留。

### 本地化文本

`name`、`description`、各贡献的 `title` / `description` 都接受两种写法：

```json
{ "name": "演示套件" }
```

```json
{ "name": { "default": "Demo Kit", "zh-CN": "演示套件", "en": "Demo Kit" } }
```

对象写法规则：1～16 个键；键是 `default` 或语言标签（正则 `^[a-z]{2,3}(-[a-z0-9]{2,8})*$`，`zh_CN`、`zh-cn` 会被归一为 `zh-cn`）；值非空且不超长；归一后重复的键视为非法。`default` **不是必填**。

取值顺序：完整标签（`zh-CN`）→ 语言部分（`zh`）→ `default` → `en` → 第一项。

### version 与 engines.pluginApi

- `version` 必须是 `主.次.修订`，可带 `-预发布` 与 `+构建元数据`（后者解析时丢弃）；不允许前导零。
- `pluginApi` 是用空格分隔的一个或多个比较子，全部满足才算兼容：`^1.1.0`、`~1.1.0`、`>=1.1.0`、`>1.1.0`、`<=2.0.0`、`<2.0.0`、`=1.1.0`、`1.1.0`（精确）。不支持 `1.x`、`*`、`||`、连字符区间。宿主当前插件 API 为 `1.1.0`，范围不包含它则以 `API_INCOMPATIBLE` 拒绝。

### 图标

`icon` 以 `.png` / `.webp` 结尾时按包内位图处理（须满足路径约束、文件存在、≤ 256 KiB）；否则必须是内置图标名，正则 `^[a-z][a-z0-9-]{0,31}$`。写 `.svg` / `.jpg` 会被直接拒绝，不会当作图标名。未声明时用宿主默认图标。

### runtime

```json
{
  "runtime": {
    "type": "javascript",
    "entry": "dist/main.js",
    "command": ["node", "--max-old-space-size=256", "dist/main.js"],
    "dependencies": { "tool": "npm", "file": "package.json" },
    "resident": true
  }
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `type` | 是 | `javascript`（默认 `node <entry>`）或 `python`（默认 `python3 <entry>`） |
| `entry` | 是 | 包内入口，后缀须与 `type` 匹配 |
| `command` | 否 | 覆盖启动命令，1～16 段，每段非空、≤ 200 字符、不以 `/` 开头、不含 `..`；直接交给 `execve`，不经 shell |
| `dependencies` | 否 | `tool` 为 `npm`（`file` 须 `.json`）或 `pip`（`file` 须 `.txt`） |
| `resident` | 否 | `true` 时进程不参与空闲回收；停用、卸载、版本替换、App 退出仍会关闭 |

`runtime` 内只允许这 5 个键。何时必须声明：`contributes.tools`、`contributes.hooks`、`contributes.sessionSources`、`contributes.sessions`、`contributes.executionBackends`、`contributes.workflows` 任一非空，或 `uiEntries` 中任一入口带 `handler`；纯 `themes` 不需要。

## 贡献类型总表

`contributes` 是一个对象，允许的键**恰好 25 个**，其它键以 `UNSUPPORTED_CONTRIBUTION` 拒绝。写了 `contributes` 但所有项都为空，也视为无效。

| 键 | 形态 | 作用 | 需要 runtime |
| --- | --- | --- | --- |
| `tools` | 数组 ≤ 64 | AI 可调用工具 | 是 |
| `skills` | 数组 ≤ 64 | 技能 Markdown | 否 |
| `agents` | 数组 ≤ 64 | 子代理定义 | 否 |
| `workspaceTools` | 数组 ≤ 64 | 右侧项目工具抽屉里的页面入口 | 否 |
| `modes` | 数组 ≤ 16 | 插件自定义工作模式 | 否 |
| `uiEntries` | 数组 ≤ 64 | 挂到 14 个宿主槽位的入口 | 仅带 `handler` 的入口 |
| `dashboards` | 数组 ≤ 2 | 聊天输入框上方的自定义面板 | 是 |
| `hooks` | 数组 ≤ 64 | 生命周期 hook | 是 |
| `mcp` | 数组 ≤ 64 | MCP 服务器配置文件 | 否 |
| `sessionSources` | 数组 ≤ 64 | 外部会话源（旧协议） | 是 |
| `sessions` | 数组 ≤ 32 | 外部会话源（新版 `sessions.invoke` 协议） | 是 |
| `executionBackends` | 数组 ≤ 32 | 插件执行后端（文件系统、命令执行、终端与工作区） | 是 |
| `workflows` | 数组 ≤ 32 | 插件 Agent 工作流（对话回合、取消、压缩与标题） | 是 |
| `providers` | 数组 ≤ 64 | 插件自带的 OpenAI 兼容上游 | 否 |
| `languages` | 数组 ≤ 16 | 编辑器 TextMate 语法 | 否 |
| `completions` | 数组 ≤ 16 | 编辑器补全词表 | 否 |
| `languageServers` | 数组 ≤ 16 | 本地 LSP server | 否 |
| `shizuku` | 对象 | 声明使用 Shizuku 执行系统命令 | 否 |
| `ssh` | 对象 | 声明使用 SSH 桥 | 否 |
| `backup` | 对象 | 声明接收备份 / 还原事件 | 否 |
| `modelAccess` | 对象 | 声明调用使用者已配置的供应商 | 否 |
| `overlay` | 对象 | 声明系统浮层 | 否 |
| `styleTokens` | 对象 | 宿主组件纯装饰外观 | 否 |
| `themes` | 数组 1–8（仅主题插件） | 主题包（`schemaVersion: 1` 的 JSON） | 否 |
| `configPage` | 字符串 | 插件详情里的配置页 | 否 |

所有数组内的 `id` 都是局部 ID：正则 `^[A-Za-z][A-Za-z0-9_-]{0,63}$`，同一数组内不可重复（`DUPLICATE_ID`）。
