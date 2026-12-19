---
description: "AiVerse 文档「plugin.json 清单参考」：plugin.json 是插件的唯一入口声明。宿主仅加载清单中列出的内容；无法识别的字段和贡献类型将直接拒绝安装，不会静默忽略。"
---

# plugin.json 清单参考

`plugin.json` 是插件的唯一入口声明。宿主仅加载清单中列出的内容；无法识别的字段和贡献类型将直接拒绝安装，不会静默忽略。

清单有配套的 JSON Schema（`plugins/schema/plugin.schema.json`）：在编辑器里给 `plugin.json` 加上 `"$schema": "…/plugin.schema.json"`（相对路径指向该文件）后，字段名写错或类型不对会直接红线，还有字段补全与枚举提示。`$schema` 只给编辑器用，宿主会忽略它的内容。

独立项目不在本仓库里，相对路径指不到那份 schema，可以把它复制进自己的仓库，或改成仓库的 raw 地址（`https://raw.githubusercontent.com/yhdmgf/AiVerse/main/plugins/schema/plugin.schema.json`）；使用 `plugins/template` 开始的项目默认已指向仓库内路径，搬出去时改这一行即可。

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
| `runtime` | 有工具、Hook 或动作型入口时必填 | 业务进程的入口与启动方式 |
| `contributes` | 是 | 提供的内容，至少一项 |
| `configPage` | 否 | 插件配置页，包内 HTML 相对路径；也可声明在 `contributes.configPage` 中 |

### 插件图标

`icon` 只接受两种值：

- 内置图标名：小写字母开头，仅含小写字母、数字和连字符，最多 32 个字符，如 `terminal`、`book`、`settings`、`cloud`、`tool`、`monitor`、`package`；未知名称回退 `package`。
- 包内图片：以 `.png` 或 `.webp` 结尾的相对路径，如 `icons/logo.png`。图片必须位于包内，单文件不超过 256 KiB；宿主按最大边 160px 采样解码，无需提供多套尺寸。

不支持 SVG、JPEG 等其它格式，清单里写这些后缀会直接拒绝安装。图片解码失败或未声明 `icon` 时显示宿主默认的 `package` 图标。插件 HTML 页面内部仍可自行使用包内 SVG 图片，那与清单图标无关。

### id 与 publisher

- `id` 形如 `community.demo-kit`：两段均以小写字母开头，仅含小写字母、数字和连字符，每段最多 32 个字符；
- `publisher` 必须等于 `id` 的第一段；
- 插件 ID 同时用作安装目录名，安装后不应依赖重命名区分版本；
- 局部 ID（技能、工具、页面等）由字母开头，仅含字母、数字、下划线、连字符，最多 64 个字符，同一类型内不可重复。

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

`engines.pluginApi` 支持 `^1.1.0`、`~1.1.0`、`>=1.1.0 <2.0.0`、精确版本 `1.1.0`。不支持 `1.x`、`*`、`||` 和区间简写。宿主插件 API 为 `1.1.0`，范围必须包含该版本；旧的 `^1.0.0` 范围仍然有效，使用 `contributes.executionBackends`、`contributes.workflows`、`contributes.languages`、`contributes.completions`、`contributes.languageServers` 或 `uiEntries[].when` 的插件应要求 `^1.1.0`。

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

存在 `contributes.tools`、`contributes.hooks`、`contributes.sessionSources`、`contributes.executionBackends`、`contributes.workflows` 或使用 `handler` 的 `uiEntries` 时必须提供 `runtime`。TypeScript 源码构建见[运行时与 SDK](/advanced/plugin/source-build#运行时与-sdk)。

## contributes

`contributes` 是一个对象，可用键如下。普通数组每类最多 64 项（`executionBackends`、`workflows` 最多 32 项；`languages`、`completions`、`languageServers` 最多 16 项），至少要有其中一项：

| 键 | 类型 | 作用 |
| --- | --- | --- |
| `skills` | 数组 | 技能 Markdown |
| `agents` | 数组 | 子代理定义 |
| `workspaceTools` | 数组 | 右侧项目工具抽屉中的页面 |
| `uiEntries` | 数组 | 挂载到宿主槽位的页面入口或动作 |
| `tools` | 数组 | AI 可调用工具 |
| `hooks` | 数组 | 生命周期 hook |
| `mcp` | 数组 | MCP 服务器配置 |
| `sessionSources` | 数组 | 外部会话源 |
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
| `configPage` | 字符串 | 插件详情中的配置页 |

### executionBackends

每项声明一个执行后端：`id`、`title`（兼容 `name`）、`description?`、`capabilities?` 与必填 `handlers`。`capabilities` 支持 `filesystem`（默认 true）、`command`（默认 true）、`terminal`、`fileWatch`、`portForward`、`isRemoteEnvironment`（默认 true）、`workspaceDiscovery`（`scan` / `register` / `hybrid`）和 `projectConfigLocation`（`workspaceDir` / `appPrivateDir`）；启用 `filesystem` / `command` / `terminal` 时必须分别提供 `handlers.fs` / `handlers.exec` / `handlers.terminal`。`handlers` 还支持 `execStream`、`execHealth`、`workspaceList`、`workspaceCreate`、`workspaceDelete`、`workspaceSelect`。

> **当前支持范围**：`fileWatch` / `portForward` 即使声明为 `true`，宿主适配器也不会启用；`execStream` / `execHealth` 以及 `workspaceCreate` / `workspaceDelete` / `workspaceSelect` 会被清单解析，但宿主暂未调用。另外 `@jieapi/plugin-sdk` 0.2.0 的 `definePlugin()` 暂不路由 `backend.invoke`，实现执行后端插件需自行处理 stdin JSON-RPC。

### workflows

每项声明一个插件 Agent 工作流：`id`、`title`、`description?`、`capabilities?` 与必填 `handlers.startTurn` / `handlers.cancelTurn`。`capabilities` 支持 `streaming`（默认 true）、`tools`（默认 true）、`compaction`、`titleGeneration`、`attachments`（按需在 `handlers` 提供 `compact` / `generateTitle`）。

> **当前支持范围**：`@jieapi/plugin-sdk` 0.2.0 的 `definePlugin()` 暂不路由 `workflow.invoke`，实现工作流插件需自行处理 stdin JSON-RPC。附件暂存目前只收集本轮用户输入的图片（`inputImages`），不收集普通文件附件；`startTurn` 返回并结束本轮后附件句柄即失效，再读取会抛 `ATTACHMENT_EXPIRED`。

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
| `extensions` | 否 | 不带点的小写扩展名，最多 16 个 |
| `filenames` | 否 | 精确匹配的文件名，最多 16 个 |

词表结构如下：

```json
{"words": ["coroutineScope", "launch", "withContext"]}
```

`words` 中每项最长 64 字符，不能含空白或控制字符；宿主会去重，并限制单文件 2000 项、多份词表合计 3000 项。候选会与当前文件里的标识符、内置语言关键字合并，点击候选或按回车插入。词表读取失败只影响这一份补全，不影响文件打开。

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

### sessionSources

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

`sessionId` 必须是当前工作区会话 ID。返回 `allow` / `deny` / `cancel`，只批准本次请求，不产生永久授权，也不覆盖宿主工具的权限判断。超时、工作区切换、会话移除或插件停用时取消。可用 `host.permissions.cancel({requestId})` 撤回；页面对应 `aicode.permissions.request(options)` / `cancel(requestId)`。卡片由 App 固定标注插件来源。请求默认等待 2 分钟，可用 `timeoutMs` 设置 1 秒至 10 分钟。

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
| `icon` | 否 | 图标名，默认 `play` |
| `category` | 否 | 分类名，默认 `通用` |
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
| `scopeName` | 是 | TextMate scope，以 `source.` 或 `text.` 开头，最多 120 字符 |
| `grammar` | 是 | 包内 TextMate grammar JSON，最大 2 MiB |
| `extensions` | 至少一个 | 不带点的小写扩展名，最多 16 个 |
| `filenames` | 至少一个 | 精确匹配的文件名，最多 16 个，如 `Dockerfile` |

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
| `extensions` | 至少一个 | 不带点的小写扩展名，最多 16 个 |
| `filenames` | 至少一个 | 精确匹配的文件名，最多 16 个 |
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
| `page` | 二选一 | 包内 `.html`/`.htm` 页面，最大 512 KiB |
| `handler` | 二选一 | runtime 的 handler 名；需要声明 `runtime` |
| `confirm` | 否 | 仅动作入口：执行前弹确认框 |
| `icon` | 否 | 图标名，默认 `book`，最长 32 字符 |
| `when` | 否 | 仅 `editor.selection.menu`：按 `extensions` / `filenames` 决定是否显示入口 |

除 `backup.data` 外，`page` 与 `handler` 必须且只能出现一个。`settings.*` 槽位只接受 `page`；`files.tree.menu` 与 `editor.selection.menu` 只接受 `handler`；`backup.data` 只接受数据选项（不能写 `page` / `handler` / `confirm`）。动作上下文与返回行为见[槽位入口](/advanced/plugin/ui-pages#槽位入口)。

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
| `chat.welcome` | 聊天空态建议区，最多展示 3 条 |
| `chat.session.menu` | 会话长按菜单，删除项之前 |
| `files.tree.menu` | 文件树文件/目录长按菜单，插件项在删除之前 |
| `editor.selection.menu` | 代码编辑器选中文本后的浮动菜单 |
| `backup.data` | 备份页「选择导出数据」组末尾（当前尚未挂载导出项），只接受数据选项 |

同一插件在每个槽位最多声明 2 个入口（`backup.data` 最多 1 个）；超出会在安装时拒绝。入口顺序由宿主决定：宿主自己的项始终在前，插件项按插件显示名与声明顺序排列，插件不能指定排序或插入位置。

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

浮层需要使用者单独授权，且 App 需获得「显示在其他应用上层」的系统权限。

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

`backup.data` 槽位目前只完成清单解析与安装校验，宿主尚未提供可挂载的导出项，因此声明后不会显示在备份页；后续接入导出项后才会出现勾选开关并参与导出。暂存目录、备份区段与事件 payload 见[备份与还原事件](/advanced/plugin/hooks#备份与还原事件)。

## 会被拒绝的声明方式

| 声明方式 | 结果 |
| --- | --- |
| 顶层或对象内出现未支持的字段 | `UNSUPPORTED_FIELD`，提示具体路径 |
| `contributes` 中出现未支持的贡献键 | `UNSUPPORTED_CONTRIBUTION`，提示具体路径 |
| `manifestVersion` 不是 `1` | 拒绝安装 |
| `id` 不是两段、包含大写或下划线 | `FIELD_INVALID` |
| `publisher` 与 `id` 第一段不一致 | `FIELD_INVALID` |
| `repository` 不是 https、包含账号或查询参数 | `FIELD_INVALID` |
| 技能/子代理的 `file` 不是 `.md` | `FIELD_INVALID` |
| 工具 `inputSchema` 不是 `.json` 或根不是 object | `FIELD_INVALID` / `CONTENT_INVALID` |
| 存在 `tools`、`hooks`、`sessionSources` 或带 `handler` 的 `uiEntries` 但未声明 `runtime` | `FIELD_MISSING` |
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
| `runtime` | 条件必填 | 有 `tools` / `hooks` / `sessionSources` / `executionBackends` / `workflows`，或 `uiEntries` 里有带 `handler` 的入口时必填 |
| `contributes` | 否 | 贡献集合；**可以整体省略**（例如只靠顶层 `styleTokens` 做纯外观插件） |
| `configPage` | 否 | 配置页 HTML 路径；也可写在 `contributes.configPage` |
| `styleTokens` | 否 | 样式令牌；也可写在 `contributes.styleTokens`（两处都写时以 `contributes` 为准） |

### id 与 publisher

- `id` 正则：`^[\p{L}][\p{L}\p{N}_-]{0,31}\.[\p{L}][\p{L}\p{N}_-]{0,31}$`，两段各 ≤ 32 字符，允许 Unicode 字母；
- `publisher` 正则：`^[a-z][a-z0-9-]{0,31}$`，只允许小写 ASCII，且必须等于 `id` 第一段；
- 因此 `id` 第一段实际仍受 `publisher` 约束，只能是 `yhdmgf` 这类小写 ASCII；第二段（插件名）可以用中文；
- `id` 同时是安装目录名；商店侧要求第一段是作者名，`aicode.*` 为官方保留。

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

`runtime` 内只允许这 5 个键。何时必须声明：`contributes.tools` 非空、`contributes.hooks` 非空、`contributes.sessionSources` 非空、或 `uiEntries` 中任一入口带 `handler`。

## 贡献类型总表

`contributes` 是一个对象，允许的键**恰好 21 个**，其它键以 `UNSUPPORTED_CONTRIBUTION` 拒绝。写了 `contributes` 但所有项都为空，也视为无效。

| 键 | 形态 | 作用 | 需要 runtime |
| --- | --- | --- | --- |
| `tools` | 数组 ≤ 64 | AI 可调用工具 | 是 |
| `skills` | 数组 ≤ 64 | 技能 Markdown | 否 |
| `agents` | 数组 ≤ 64 | 子代理定义 | 否 |
| `workspaceTools` | 数组 ≤ 64 | 右侧项目工具抽屉里的页面入口 | 否 |
| `uiEntries` | 数组 ≤ 64 | 挂到 13 个宿主槽位的入口 | 仅带 `handler` 的入口 |
| `hooks` | 数组 ≤ 64 | 生命周期 hook | 是 |
| `mcp` | 数组 ≤ 64 | MCP 服务器配置文件 | 否 |
| `sessionSources` | 数组 ≤ 64 | 外部会话源 | 是 |
| `executionBackends` | 数组 ≤ 32 | 插件执行后端（文件系统、命令执行、终端与工作区） | 是 |
| `workflows` | 数组 ≤ 32 | 插件 Agent 工作流（对话回合、取消、压缩与标题） | 是 |
| `providers` | 数组 ≤ 64 | 插件自带的 OpenAI 兼容上游 | 是 |
| `languages` | 数组 ≤ 16 | 编辑器 TextMate 语法 | 否 |
| `completions` | 数组 ≤ 16 | 编辑器补全词表 | 否 |
| `languageServers` | 数组 ≤ 16 | 本地 LSP server | 否 |
| `shizuku` | 对象 | 声明使用 Shizuku 执行系统命令 | 否 |
| `ssh` | 对象 | 声明使用 SSH 桥 | 否 |
| `backup` | 对象 | 声明接收备份 / 还原事件 | 否 |
| `modelAccess` | 对象 | 声明调用使用者已配置的供应商 | 否 |
| `overlay` | 对象 | 声明系统浮层 | 否 |
| `styleTokens` | 对象 | 宿主组件纯装饰外观 | 否 |
| `configPage` | 字符串 | 插件详情里的配置页 | 否 |

所有数组内的 `id` 都是局部 ID：正则 `^[A-Za-z][A-Za-z0-9_-]{0,63}$`，同一数组内不可重复（`DUPLICATE_ID`）。
