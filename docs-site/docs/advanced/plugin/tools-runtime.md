---
description: "AiVerse 文档「AI 工具与插件运行时」：AI 工具使模型能够调用插件自身代码，同一运行时还可响应 Hook 和页面调用。推荐用 TypeScript + SDK 注册 handler，源码写法见运行时与 SDK；本篇说明工具行为…"
---

# AI 工具与插件运行时

AI 工具使模型能够调用插件自身代码，同一运行时还可响应 Hook 和页面调用。推荐用 TypeScript + SDK 注册 handler，源码写法见[运行时与 SDK](/advanced/plugin/source-build#运行时与-sdk)；本篇说明工具行为、宿主接口与底层协议。

## 声明工具

在 `contributes.tools` 中声明 `handler` 和 `inputSchema`，并提供 `runtime`；字段写法见[工具清单](/advanced/plugin/manifest#tools)。

`inputSchema` 指向包内 JSON 文件，例如 `schemas/echo.input.json`：

```json
{
  "type": "object",
  "properties": {
    "text": {"type": "string", "description": "要回显的文本"}
  },
  "required": ["text"]
}
```

`handler` 是入口脚本 handler 表中的键。工具对 AI 暴露的名称由宿主生成：

```text
plugin__<清洗后的插件ID>__<清洗后的工具id>
```

例如 `demo.hello` 的 `echo` 显示为 `plugin__demo_hello__echo`。点号及其他非法字符将被替换为下划线，插件不可覆盖内置工具名称。

首次调用会显示工具授权提示；PLAN 模式下按外部工具拦截。每次调用都会重新执行权限判断，不会因上次批准而放行。

## 运行时入口

`runtime` 支持：

| 类型 | 启动命令 | 入口后缀 |
| --- | --- | --- |
| `javascript` | `node <entry>` | `.js`、`.mjs`、`.cjs` |
| `python` | `python3 <entry>` | `.py` |

可使用 `command` 覆盖启动命令；数组直接交给 `execve`，不经 shell。入口文件最大 2 MiB，工作目录为插件自身的安装目录。

`resident: true` 表示进程不参与 10 分钟空闲回收。插件停用、卸载、版本替换或 App 进程结束时仍会关闭。常驻进程会持续占用内存和容器资源，仅在确需常驻服务时启用。

工具调用单次超时为 120 秒。超时或进程异常将结束该次调用并返回工具错误；常驻进程不会因该次超时被直接终止。

## 进程协议

TypeScript SDK 负责消息收发；使用其他语言或自行接入协议时，宿主与插件均按行读写 JSON，一行一条消息，不可跨行。

宿主发往插件：

| 方法 | 参数 | 说明 |
| --- | --- | --- |
| `tool.invoke` | `{handler, args}` | 执行 AI 插件工具与委托执行 |
| `hook.invoke` | `{handler, args}` | 执行生命周期 hook |
| `ui.invoke` | `{handler, args}` | 槽位动作、页面 `aicode.invoke`、旧版 `sessionSources` handler、浮层 `overlay.message`、tip 按钮回调；编辑器动作可返回 `edits`，动作入口也可返回 Adaptive Card |
| `dashboard.invoke` | `{handler, args}` | 渲染 `contributes.dashboards` 面板与处理其 `submit` 回调，见[自定义面板](/advanced/dashboard-cards#插件面板) |
| `backend.invoke` | `{handler, args}` | 执行后端 handler（`executionBackends`） |
| `workflow.invoke` | `{handler, args}` | 工作流 handler（`workflows`） |
| `sessions.invoke` | `{handler, args}` | 新版外部会话源 handler（`sessions`） |

插件使用同一条 `id` 返回 `result` 或 `error`：

```json
{"jsonrpc":"2.0","id":1,"result":{"text":"hello"}}
{"jsonrpc":"2.0","id":2,"error":{"code":"PLUGIN_ERROR","message":"something failed"}}
```

进程调用宿主使用 `host.*` 请求，SDK 的 `hostCall` 会生成 `id` 并匹配响应。自行实现协议时，也需要区分响应与通知。

页面事件使用 SDK 的 `emit`，用法见[插件事件](/advanced/plugin/ui-components#插件事件)。自行实现运行时时，按行输出不带 `id` 的通知：

```json
{"jsonrpc":"2.0","method":"plugin.event","params":{"name":"records.changed","payload":{"count":4}}}
```

## host API 细节

进程侧统一通过 `hostCall('host.方法', {参数})` 调用；页面桥的部分方法使用位置参数，不能直接照搬调用形式。

方法名与入参在 SDK 里有类型声明（`@jieapi/plugin-sdk` 的 `HostMethodMap`）：不写泛型时，方法名有补全、拼错会在编译期报错，参数与返回值自动推导；需要自己指定返回类型时仍可写 `hostCall<T>('host.方法', {参数})`，这种写法只校验字段名与字段类型，不校验字段与方法是否对应——能用推导就别写泛型。

自行实现协议时，方法名以宿主实际支持为准，写错会在运行期返回 `METHOD_UNKNOWN`。下表与 SDK 声明一一对应。

### 方法废弃与迁移

宿主移除某个 `host.*` 方法前会先标废弃：插件仍能编译、调用仍然有效，但编辑器会在调用处标删除线，悬停能看到取代它的方法与计划移除的版本（`1.4.0` 这种）。看到这类提示请尽快迁移：要到后续版本宿主才真正删除分支，那之后调用返回 `METHOD_UNKNOWN`。

`engines.pluginApi` 不会跟着单个方法的废弃升高——只废弃一两个方法却在清单上报不兼容，会连带拒绝只用其他 API 的插件，所以废弃走方法级过渡，不靠整体版本门禁。

### 文件

| 方法 | 参数 | 返回 / 限制 |
| --- | --- | --- |
| `host.fs.read` | `{path, offset?, limit?}` | `{content, size, returned, nextOffset}`；不传 `limit` 时最多 512 KiB，超过报 `TOO_LARGE`；传了 `limit` 可按字节窗口分段读取大文件 |
| `host.fs.write` | `{path, content}` | 原子写；内容最多 1 MiB |
| `host.fs.list` | `{path}` | `{entries: [{name, isDir, size}]}`；最多 500 条 |
| `host.fs.stat` | `{path}` | `{exists, isDir, size}` |
| `host.fs.delete` | `{path}` | 删除文件或目录 |
| `host.fs.mkdir` | `{path}` | 创建目录（含父目录） |
| `host.fs.rename` | `{from, to}` | 移动/重命名；目标存在返回 `FILE_EXISTS` |
| `host.fs.copy` | `{from, to, overwrite?}` | 复制文件或目录；`overwrite` 默认 false |
| `host.fs.append` | `{path, content}` | 追加文本；总大小不超过 1 MiB |
| `host.fs.readBinary` | `{path}` | `{base64, size}`；单次最多 512 KiB |
| `host.fs.writeBinary` | `{path, base64}` | Base64 写入；解码后最多 1 MiB |

宿主文件接口的路径规则与[页面文件接口](/advanced/plugin/ui-pages#文件)相同，支持真实路径、`~` 和 `data://`。进程另有 `AICODE_DATA_DIR` 与 `AICODE_WORKSPACE` 环境变量；SSH 模式下，`host.fs.*` 默认操作远端路径，进程自身的文件操作仍发生在手机容器。`host.fs.*`、`host.bash`、`host.terminal.run` 与 `host.chat.sendFile` 可传可选 `channel`（`follow` 默认 / `local` 手机本地 / `remote` 当前 SSH 服务器，`remote` 需 App 处于远程模式）单次临时指定执行通道，不影响全局设置；非法值返回 `PARAM_INVALID`，当前模式不支持时返回 `CHANNEL_UNAVAILABLE`。远程模式下 `local` 不绑定本地工作区，工作区根回退到本地容器 HOME。

### 命令与终端

| 方法 | 参数 | 返回 / 限制 |
| --- | --- | --- |
| `host.bash` | `{command, timeout?, channel?}` | `{output, exitCode, truncated}`；默认 30 秒，范围 1–300 秒；命令最长 4000 字符 |
| `host.terminal.run` | `{command, title?, channel?}` | `{tabId, state}`；命令最长 4000 字符；标签绑定创建时的通道 |
| `host.terminal.poll` | `{tabId, offset}` | `{output, offset, state, exitCode?, truncated}`；命令结束后 `state` 变为 `finished` 并带回真实 `exitCode`（`cancelled` 表示被 `terminal.stop` 中断）；仅保留最近 128 KiB |
| `host.terminal.stop` | `{tabId}` | 发送 Ctrl-C，2 秒未退出则关闭 |
| `host.terminal.close` | `{tabId}` | 关闭标签 |
| `host.terminal.write` | `{tabId, text, appendNewline?}` | 向标签写入输入；文本最多 4000 字符 |
| `host.terminal.list` | 无 | 列出该插件自己的标签 `{tabId, title, command, state}` |

终端标签的归属、显示和生命周期与[页面终端接口](/advanced/plugin/ui-pages#命令与终端)相同。

### 会话与消息

| 方法 | 参数 | 返回 / 限制 |
| --- | --- | --- |
| `host.chat.listSessions` | `{includeSubagents?, limit?}` | `{sessions}`；仅当前工作区，`limit` 默认 50、上限 200 |
| `host.chat.createSession` | `{title?, mode?}` | `{session}`；`mode` 支持 `build` / `plan` / `auto` |
| `host.chat.listMessages` | `{sessionId, limit?, before?, after?}` | `{sessionId, messages, hasMore}`；`before` / `after` 互斥 |
| `host.chat.sendMessage` | `{sessionId, text, interject?}` | `{sessionId, messageId, accepted}`；`text` 非空且最长 32000 字符；会话空闲时启动普通 AI 轮次，忙碌时入队，需要聊天页存活；`interject: true` 时忙碌会话改为用户插话搭车送达 |
| `host.chat.listQueuedMessages` | `{sessionId}` | `{sessionId, messages: [{messageId, text, createdAt, position}]}`；查看当前待执行队列 |
| `host.chat.cancelMessage` | `{sessionId, messageId?}` 或 `{sessionId, all: true}` | `{sessionId, cancelled}`；`cancelled` 为取消数量，指定 `messageId` 未找到排队消息返回 `MESSAGE_NOT_FOUND` |
| `host.chat.editMessage` | `{sessionId, messageId, text}` | `{sessionId, messageId, queued, ok}`；`text` 非空且最长 32000 字符；改排队消息（`queued: true`）或已落库用户消息（`queued: false`，不可编辑返回 `MESSAGE_NOT_EDITABLE`，找不到返回 `MESSAGE_NOT_FOUND`） |
| `host.chat.sendFile` | `{sessionId, path, name?, mimeType?, text?, channel?}` | `{sessionId, messageId, fileName, path, sizeBytes, accepted}`；按 `channel` 读取源文件并作为附件发送；文件不存在或不是文件返回 `NOT_FOUND`，超过发送文件大小上限返回 `TOO_LARGE`；未传 `text` 时使用宿主默认文件提示文案 |
| `host.chat.setDraft` | `{text, sessionId?, append?, at?}` | `{sessionId?, accepted}`；写入输入框，`append` 为 true 时追加，`at: "cursor"` 在当前光标/选区处插入，需要聊天页存活 |
| `host.chat.stop` | `{sessionId}` | `{sessionId, accepted}`；停止该会话的 AI 轮次 |
| `host.chat.openSession` | `{sessionId}` | `{sessionId, accepted}`；切换聊天页当前会话 |
| `host.chat.getSession` | `{sessionId}` | `{session}` |
| `host.chat.renameSession` | `{sessionId, title}` | `{ok, session}`；重命名，标题最多 100 字 |
| `host.chat.pinSession` | `{sessionId, pinned}` | `{ok, session}`；置顶/取消置顶 |
| `host.chat.deleteSession` | `{sessionId}` | 删除会话；需要聊天页存活 |
| `host.chat.getRunState` | `{sessionId}` | `{sessionId, run, queuedCount}`；`queuedCount` 为待执行队列长度 |
| `host.chat.waitForRun` | `{sessionId, timeoutMs?}` | `{sessionId, timedOut, run}`；默认 120 秒，范围 1–600 秒 |
| `host.chat.listApprovals` | `{sessionId}` | `{sessionId, tool, question, plan}`，无待处理项为 `null` |
| `host.chat.resolveToolApproval` | `{sessionId, requestId, choice}` | `{ok}`；`choice` 接受 `once` / `allow` / `always` / `reject` / `deny` |
| `host.chat.resolveQuestion` | `{sessionId, requestId, answers}` | 回答 `AskUserQuestion` |
| `host.chat.resolvePlanApproval` | `{sessionId, requestId, choice}` | `approve` / `refine` |

会话范围、消息格式、运行状态与审批行为见[页面会话接口](/advanced/plugin/ui-pages#会话与消息)。进程侧可用 `host.chat.waitForRun` 或 `agent.run.finished` Hook 等待结果；`sendMessage` 仅表示请求已受理，不等待 AI 完成。`sendMessage` / `sendFile` / `setDraft` / `stop` / `openSession` / `deleteSession` 需要聊天页存活，否则返回 `CHAT_UI_UNAVAILABLE`。

### 系统、密钥与网络

| 方法 | 参数 | 返回 / 限制 |
| --- | --- | --- |
| `host.notify` | `{title, body, key?}` | 标题最多 100 字，正文最多 1000 字，`key` 最多 64 字；同一 `key` 覆盖上一条 |
| `host.tip` | `{title?, text, action?{label, handler}}` | 标题最多 80 字，正文最多 500 字，按钮文字最多 24 字；同插件仅保留最新一条，队列最多 3 条 |
| `host.app.isForeground` | 无 | App 是否有 Activity 处于 STARTED |
| `host.clipboard.read` / `write` | `{}` / `{text}` | 剪贴板文本：读返回 `{text}`（空或非文本时为空串），写返回 `{ok}`；按 UTF-8 字节计上限 1 MiB |
| `host.share.text` | `{text, title?}` | 拉起系统分享；文本最多 100000 字符，`title` 同时作为选择器标题与主题 |
| `host.ui.openUrl` | `{url}` | 仅 http/https，最长 4096 字符 |
| `host.app.info` | 无 | 包名、版本、SDK、语言、前后台 |
| `host.log` / `host.log.write` | `{level, message, tag?}` | 写宿主日志；`level` 仅 `debug` / `info` / `warn` / `error`，正文最多 2000 字符，`tag` 缺省 `plugin:<插件ID>` 且最多 64 字符 |
| `host.secrets.get` / `set` / `delete` | `{key}` / `{key, value}` / `{key}` | 加密键值；`key` 须匹配 `^[A-Za-z0-9._-]{1,64}$`，值按 UTF-8 计最多 64 KiB；`get` 返回 `{value}`（不存在时为空串），`set` / `delete` 返回 `{ok}` |
| `host.secrets.list` | 无 | `{keys}`，只返回键名 |
| `host.http.request` | `{url, method?, headers?, body?, timeout?}` | `{status, headers, body, truncated}`；不跟随重定向、不注入凭据 |

`host.http.request` 只接受 http/https；URL 最长 4096 字符；`method` 仅 `GET` / `POST` / `PUT` / `PATCH` / `DELETE` / `HEAD`（默认 `GET`），`GET` / `HEAD` 不能带 `body`；`timeout` 默认 30 秒、范围 1–60 秒。请求头最多 64 项，名称匹配 `^[A-Za-z0-9-]{1,64}$`、值最长 8192 字符且仅允许可见 ASCII 与制表符，禁止 `Host` / `Content-Length` / `Connection` / `Transfer-Encoding` / `Expect` / `Upgrade`；请求体与响应体各最多 1 MiB；请求未设 `Content-Type` 时按 `application/json` 发送，`POST` / `PUT` / `PATCH` 无 `body` 时发送空体；响应头多值以 `, ` 合并。

### 工具与 MCP

| 方法 | 参数 | 返回 / 限制 |
| --- | --- | --- |
| `host.tools.list` | `{includeSchema?}` | `{tools}`；最多 200 项，描述最多 500 字符；`includeSchema` 为 true 时附带参数 schema |
| `host.tools.execute` | `{name, arguments, sessionId?, context?, timeoutMs?}` | 工具结果；只允许内置 / MCP 工具，ASK 时挂起等待审批 |
| `host.tools.pending` | `{sessionId?}` | `{approval}`；没有待审批请求时 `approval` 为 `null` |
| `host.tools.resolve` | `{requestId, choice}` | `{ok}`；`choice` 为 `once` / `always` / `reject` |
| `host.mcp.status` | 无 | `{servers}` 连接状态 |

### 专用能力接口

| 接口 | 参考文档 |
| --- | --- |
| `host.model.*`：模型列表、句柄与流式请求 | [模型句柄与流式调用](/advanced/plugin/model-handles#页面与进程接口) |
| `host.providers.*`：注册本插件提供商并维护模型与凭据 | [模型与凭据维护](/advanced/plugin/shizuku-providers#由插件维护模型与凭据) |
| `host.shizuku.exec`：Android 系统命令 | [Shizuku](/advanced/plugin/shizuku-providers#shizuku) |
| `host.overlay.*`：系统浮层管理与消息 | [进程接口](/advanced/plugin/overlay#进程接口) |

### 端口映射

| 方法 | 参数 | 返回 / 限制 |
| --- | --- | --- |
| `host.ports.forward` | `{port, localPort?, host?}`；兼容旧字段 `requestedPort` / `targetHost` / `targetPort` | `{id, localPort, remoteHost, remotePort, url, direct}`，另附带旧字段 `requestedPort` / `targetHost` / `targetPort`；`port` 为 1–65535 的目标端口，`host` 默认 `127.0.0.1`，`localPort` 是期望端口，实际以返回为准 |
| `host.ports.close` | `{id}`；旧字段 `port` / `requestedPort` 同样接受 | `{closed}`；只能关闭本插件建立的映射 |
| `host.ports.list` | 无 | `[{id, localPort, remoteHost, remotePort, url, direct, ...}]` |

`host.ports.forward` 把远程服务器视角的 `host:port` 映射到手机 `127.0.0.1:localPort`，插件连接返回的 `localPort`（或直接打开 `url`）即可转发到远端目标。仅绑定 `127.0.0.1`，不向局域网暴露；同一插件重复 forward 同一 `host:port` 会复用已有映射；调用 `close`（传 `id`）或插件进程退出时回收全部映射。

### 外部会话源

声明 `sessionSources` 后，插件进程通过以下方法维护侧栏会话分组、消息快照与流式增量：

| 方法 | 参数 | 说明 |
| --- | --- | --- |
| `host.sessionSource.setSessions` | `{sourceId, sessions}` | 覆盖本会话源在侧栏的会话列表；宿主按 ID 做增量 Diff |
| `host.sessionSource.setMessages` | `{sourceId, sessionId, page: {messages, hasMore?}, revision?}` | 回填某个外部会话的消息分页 |
| `host.sessionSource.pushEvent` | `{sourceId, sessionId, type, callId?, ...}` | 推送 `message`、`turn-end`、`tool-start`、`tool-output`、`tool-end` 事件 |
| `host.sessionSource.setLoading` | `{sourceId, loading}` | 标记会话源分组是否在加载 |
| `host.sessionSource.setError` | `{sourceId, error}` | 显示或清除分组错误；传 `null` 清除 |
| `host.sessionSource.setThinking` | `{sourceId, sessionId, visible, text?}` | 控制会话等待思考气泡展示与文案 |

上游别名 `host.sessions.upsert` 按 `sessionId` 增量新增/覆盖指定会话（保留其它会话），`host.sessions.replaceAll` 等价于 `setSessions` 整体替换；`host.sessions.remove`、`setLoading`、`setError`、`setThinking` 分别等价于对应 `host.sessionSource.*` 方法。`host.workspaces.*` 与 `host.workflows.readAttachment` 已接入插件执行后端与工作流附件子系统。

清单 handler 的参数、返回结构与会话字段见[外部会话源协议](/advanced/plugin/session#会话源协议)。

#### 原生结构化问答（仅进程侧）

`host.sessions.requestQuestion` / `host.sessions.cancelQuestion` 只供插件进程侧使用，页面桥不提供对应调用。`sessionId` 可以是裸会话 ID，也兼容上游 `<sourceKey>|<sessionId>` 复合 ID；问题通过宿主原生单选 / 多选卡展示，用户可对每题追加「其他」自由输入。

| 方法 | 参数 | 返回 |
| --- | --- | --- |
| `host.sessions.requestQuestion` | `{sessionId, requestId, questions, timeoutMs?}` | 等待用户作答；`{requestId, sessionId, status, answers?, reason?}` |
| `host.sessions.cancelQuestion` | `{sessionId, requestId}` | `{requestId, sessionId, status, cancelled}` |

- `requestId` 去首尾空白后 1–200 字符，`sessionId` 为裸会话 ID 或 `<sourceKey>|<sessionId>` 复合 ID。`questions` 为 1–4 题，每题 2–4 个选项，`multiSelect` 默认为 `false`；`question` 去空白后非空且 ≤ 500 字符，`header` 去空白后超过 64 字符会被截断，选项 `label` 去空白后非空、≤ 200 字符且同题内不可重复，`description` ≤ 1000 字符。`timeoutMs` 会被收紧到 5 秒至 10 分钟，默认 5 分钟。
- 同一插件、同一会话内按 `requestId` 去重：请求仍在等待时重复调用以 `REQUEST_EXISTS` 错误结束；终态后在短期窗口内重试返回已解决状态与 `previousStatus`，不会重新出卡，也不重发答案。
- 答案只返回给首次挂起的原调用一次。用户点「补充」时返回 `dismissed`；超时返回 `timeout`；远端撤回、会话被移除、插件停用或重装时返回 `cancelled` 并带 `reason`。`cancelQuestion` 的 `cancelled` 表示本次调用是否真的撤回；重复撤回或撤销已答 / 已超时问题时只返回原终态且 `cancelled: false`；未知 `requestId` 返回 `not_found`。

```ts
import { sessions } from '@jieapi/plugin-sdk';

const sessionId = 'harness|s1';
const requestId = 'deploy-choice-1';
const result = await sessions.requestQuestion({
  sessionId,
  requestId,
  questions: [{
    question: '选择部署方式',
    header: '部署',
    options: [
      { label: '覆盖', description: '直接替换当前版本' },
      { label: '灰度', description: '先切换一小部分流量' }
    ]
  }],
  timeoutMs: 120000
});

// 未终态时需要主动撤回：
await sessions.cancelQuestion({ sessionId, requestId });
```

### 工具目录与代执行

`host.tools.list({includeSchema?})` 返回宿主注册的工具：`name`、`description`、`type`（`builtin` / `mcp` / `plugin`）、`permissionPolicy`（如 `ask`、`auto_approve`）与 `capabilities`。`includeSchema: true` 时额外返回 `inputSchema`；单个 schema 超过 64 KiB 或累计超过 256 KiB 时省略该项，不会报错。最多返回 200 项。

`host.tools.execute({name, arguments, sessionId?, context?, timeoutMs?})` 把一次工具调用交给宿主：

| 项 | 行为 |
| --- | --- |
| 工具范围 | 只允许内置与 MCP 工具；`plugin__` 前缀返回 `TOOL_NOT_ALLOWED`，未知工具返回 `TOOL_NOT_FOUND` |
| 会话型工具 | `askUserQuestion`、`planMode`、`goalStatus`、`todo`、`task`、`messageParent` 依赖聊天会话，经此执行返回 `TOOL_NOT_ALLOWED` |
| Shizuku | 执行 `Shizuku` 工具与 `host.shizuku.exec` 走同一道插件级授权：清单未声明 `contributes.shizuku` 返回 `SHIZUKU_NOT_DECLARED`，使用者未在插件详情中授权返回 `SHIZUKU_NOT_AUTHORIZED`；未通过该校验时不会进入策略评估，也不会挂起审批 |
| 会话命名空间 | `sessionId` 缺省 `plugin:<插件ID>`，只能使用该会话或它的 `:` 子会话，其它值返回 `SESSION_FORBIDDEN` |
| 上下文 | `context` 支持 `path`、`selection`、`language`；`projectRoot` 始终是当前工作区 |
| 超时 | `timeoutMs` 默认 120000，范围 1000–600000，同时约束等待授权与执行本身 |
| 结果 | `{status, data?, message?, code?, images?, imagesTruncated?, dataTruncated?}`；`status` 为 `success` / `error` / `partial` |

`data` 超过 256 KiB 时转为截断字符串并带 `dataTruncated: true`；结果图片为 `{mimeType, base64, path?}`，单图超过 1.5 MiB 或合计超过 2 MiB 时整张省略并带 `imagesTruncated: true`。`arguments` 超过 2 MiB 返回 `PARAM_INVALID`。

权限策略判定为 ASK 时，`execute` 挂起等待确认，请求不进入聊天页弹窗队列，也不会点亮侧边栏等待指示。插件需轮询 `host.tools.pending({sessionId})`，由自己的页面展示 `approval`：

| 字段 | 说明 |
| --- | --- |
| `id` | 请求 ID，传给 `resolve` |
| `toolName` | 工具名 |
| `title` / `summary` | 标题与摘要 |
| `details` / `argsPreview` | 详细信息最多 4000 字符；参数预览 `argsPreview` 最多 500 字符 |
| `sessionId` | 发起请求的插件会话 |
| `rememberablePatterns` | 可记住的授权范围；为空时不展示「始终允许」 |
| `rememberDisabledReason?` | 不能记住时的原因 |

使用者点击后调用 `host.tools.resolve({requestId, choice})`，`choice` 为 `once` / `always` / `reject`；`always` 仅在 `rememberablePatterns` 非空时有效。`pending` 只返回指定会话的请求，`resolve` 只接受当前插件会话命名空间内的请求。

等待授权超时返回 `TOOL_APPROVAL_TIMEOUT`，执行超时返回 `TOOL_TIMEOUT`，策略拒绝返回 `TOOL_DENIED`，使用者拒绝返回 `TOOL_USER_REJECTED`；请求已过期、已处理或不属于当前插件时返回 `APPROVAL_NOT_FOUND`。等待 `Shizuku` 审批期间使用者收回了插件级授权，执行前会再次校验并返回 `SHIZUKU_NOT_AUTHORIZED`。

工具调用绑定发起时的工作区与执行环境。评估或等待审批期间切换工作区、本地 / SSH 模式或 SSH 服务器，会使旧请求失效；应提示使用者在新环境重新发起，不要自动重试写操作。失效请求不会执行，也不会把「始终允许」写入新项目。

页面侧使用 `aicode.tools.list` / `execute` / `pending` / `resolve`，调用形式见[页面工具接口](/advanced/plugin/ui-pages#工具与-mcp)。页面审批流程与模型工具循环见[模型句柄与流式调用](/advanced/plugin/model-handles#审批流程)。

## handler 约定

`hostCall` 从插件 SDK 导入，注册方式见[运行时与 SDK](/advanced/plugin/source-build#运行时与-sdk)。

handler 可返回字符串、数字、布尔、数组或对象。抛出的异常会作为工具错误返回给 AI。

```ts
import { definePlugin, hostCall } from '@jieapi/plugin-sdk';

definePlugin({
  handlers: {
    'tools.notify': async (args) => {
      await hostCall('host.notify', {
        title: String(args.title ?? ''),
        body: String(args.body ?? ''),
        key: args.key === undefined ? undefined : String(args.key)
      });
      return {ok: true, logs: ['notification sent']};
    }
  }
});
```

`logs` 最多 50 行、单行 500 字符，写入应用日志，不会作为工具结果展示给 AI。

页面调用同一 handler 的方式见[进程调用](/advanced/plugin/ui-pages#进程调用)。SDK 已处理 `ui.invoke`；自行实现协议时缺少该方法会返回 `METHOD_UNKNOWN`。

### 自定义面板 handler

`contributes.dashboards` 的 handler 经 `dashboard.invoke` 调用，参数为 `{kind, id, context, action?, formValues?}`：`kind` 为 `render` 时渲染卡片，为 `action` 时处理卡片内 `submit` 按钮的回调，此时带 `action.id` 与 `formValues`（同卡片内 `Input.*` 节点的值）。`chat.input.toolbar` 入口的 handler 经 `ui.invoke` 调用，使用动作入口通用参数（`entryId`、`slot`、当前 `sessionId` 等）以及 `context`；首次点击与之后的自动刷新都不带 `kind`，卡片内 `submit` 时额外带 `kind: "action"`、`action.id` 与 `formValues`（不带 `id`）。`args.context` 与供应商面板脚本的环境变量同构（`model`、`sessionId`、`agentState`、`refreshReason`、各项 token，以及会话调用聚合 `callCount`、`modelDurationMillis`、`avgTtfbMillis`、`outputTokensPerSecond`、`totalCachedTokens` 与上下文用量 `contextUsedTokens` / `contextLimitTokens`）；`chat.input.toolbar` 入口在点击时与之后的每次自动刷新都会带上当时的 `context`。弹层打开期间，宿主在会话就绪、每次模型请求返回、一轮任务结束时静默重新调用同一 handler（不带 `action`），用返回的卡片替换内容，已填的表单值保留。

`dashboard.invoke` 返回 Adaptive Card 对象（或其 JSON 文本），也可能是 `null` 表示本次不展示；`ui.invoke` 动作可直接返回卡片对象，也可把卡片放在返回值的 `card` 字段。面板 handler（`contributes.dashboards`）返回 `null` 表示本次不展示：宿主不渲染、不占位，之后按 `refreshOn` 再次询问时可以返回卡片重新出现，`demo.dashboard` 的待办面板在当前会话没有待办时就是这样隐藏的。SDK 导出了 `DashboardArgs` / `DashboardCard` 类型：

```ts
import { definePlugin, type DashboardArgs, type DashboardCard } from '@jieapi/plugin-sdk';

let note = '';

definePlugin({
  handlers: {
    'dashboard.render': (raw) => {
      const args = raw as DashboardArgs;
      if (args.kind === 'action' && args.action.id === 'save') note = String(args.formValues.note ?? '');
      const card: DashboardCard = {type: 'AdaptiveCard', body: [
        {type: 'InputText', id: 'note', label: '备注', defaultValue: note},
        {type: 'ActionButton', title: '保存', action: 'submit', id: 'save'}
      ]};
      return card;
    }
  }
});
```

`dashboard.invoke` 的面板渲染超时 15 秒、回调超时 30 秒；卡片超过 1 MiB、表单值超过 256 KiB 会被拒绝。`ui.invoke` 动作入口（含 `chat.input.toolbar` 首次调用、自动刷新与提交）的单次调用超时为 120 秒。

TypeScript 插件也可以用 SDK 的 `Card` 构建器代替手写 JSON，用法见[用 SDK 的 Card 构建器拼卡片](/advanced/dashboard-cards#用-sdk-的-card-构建器拼卡片)。

## 依赖准备

插件依赖第三方库时，请勿提交 `node_modules` 或虚拟环境。应声明依赖输入：

```json
{
  "runtime": {
    "type": "javascript",
    "entry": "dist/main.js",
    "dependencies": {"tool": "npm", "file": "package.json"}
  }
}
```

或：

```json
{
  "runtime": {
    "type": "python",
    "entry": "main.py",
    "dependencies": {"tool": "pip", "file": "requirements.txt"}
  }
}
```

在插件详情页点击「准备依赖」时，宿主准备第三方库：

- **包管理器选择**：Node.js 依赖默认使用 npm，可在插件页右上角设置里的「插件依赖包管理器」切换为 pnpm；老用户没有该设置时也按 npm 处理。切换只影响之后的依赖准备和开发构建，不会自动重装已安装插件。
- **命令与暂存目录**：宿主在 `dependencies/.staging/` 中生成仅含生产 `dependencies` 的 `package.json` 并执行固定命令（不接受插件传入）。
- **npm（默认）**：执行 `npm install --no-save --package-lock=false --no-audit --no-fund`；沿用宿主指纹缓存 `aiverseDir/dependencies/<pluginId>/<fingerprint>`，完成后写入 `.complete` 标记，命中缓存时把 `node_modules` 软链进插件安装目录。npm 与 pnpm 的依赖指纹互相隔离。构建期 SDK、TypeScript、bundler 和 `devDependencies` 不会进入运行时；运行时需要的库必须放在 `dependencies`，并在构建时 external。
- **pnpm（可选）**：同目录有 `package-lock.json` 且没有 `pnpm-lock.yaml` 时先执行 `pnpm import`，再执行 `pnpm install --prod --no-frozen-lockfile`。成功后把暂存的 `node_modules` 直接移入插件安装目录，并在其中记录依赖指纹；不再写入宿主依赖缓存。包文件通过容器全局 pnpm store 的硬链接共享，与开发目录及其他 pnpm 项目共用同一份实体。依赖清单或 `pnpm-lock.yaml` 变化时按指纹重新安装；插件版本替换会替换安装目录，重新点「准备依赖」即可用已预热的 store 快速重装。
- **pip**：执行 `python3 -m venv .venv && .venv/bin/pip install --disable-pip-version-check -r <file>`，沿用宿主指纹缓存并把 `.venv` 软链进插件安装目录；Python runtime 优先使用缓存虚拟环境中的解释器。
- 插件安装目录里的 `node_modules` / `.venv` **不要打包进发布 zip**（侧载/打包本身也会跳过它们）；pnpm 模式下 `node_modules` 是真实目录。
- 准备命令在插件自己的终端标签里执行（终端默认隐藏这类标签），离开插件页后继续运行；准备结果会持久化保存，刷新或重启后仍可识别；准备期间若插件已替换或卸载，旧任务的结果不会覆盖新安装的状态。环境安装会随 Node.js 自动安装 pnpm；准备或开发构建缺少可用 pnpm 时会尝试用容器里已有的 npm 自动安装（固定 pnpm 10 并通过 `pnpm --version` 校验；pnpm 12 起的原生二进制在 Android PRoot 容器内可能无法执行），再尝试 corepack 准备 pnpm 10，仍失败则提示用户手动安装或切回 npm。

「开发中」的插件不走这套流程：它直接读取开发目录，依赖也使用开发目录里已有的 `node_modules` 或 `.venv`，详情页没有「准备依赖」按钮。详见[开发者侧载](/advanced/plugin/quick-start#_3-开发者侧载)。

## 常驻与自启动

需要长期运行的服务（例如本地提供商、文件监听）应设置 `resident: true`，并声明 `app.started` hook：

```json
{
  "runtime": {"type": "javascript", "entry": "dist/main.js", "resident": true},
  "contributes": {
    "hooks": [{"id": "boot", "event": "app.started", "handler": "hooks.boot"}]
  }
}
```

`app.started` 仅在 App 主进程启动完成时派发一次，安装后需要立即启动时应另提供手动入口。handler 完成初始化后应尽快返回，服务在进程内继续运行；payload 与超时规则见 [Hooks 文档](/advanced/plugin/hooks#执行顺序与超时)。容器未初始化或缺少 node/python 时，Hook 会失败并记录日志，后续调用工具或 Hook 仍会按需启动进程。

## 安全边界

- 插件进程与 Bash 同级，拥有容器内的文件、网络和命令能力；
- 页面与宿主接口的限制不构成对插件进程的沙箱；
- 命令与参数会原样执行，请勿在 `command` 中拼接未经校验的用户输入；
- 仅安装可信来源的插件。

## 相关

- 工具调用前后的拦截与改写：[生命周期 Hooks](/advanced/plugin/hooks)
- 插件进程向页面推送事件：[页面样式、组件与事件](/advanced/plugin/ui-components)
- 将由进程启动的本地服务注册为提供商：[Shizuku 与插件提供商](/advanced/plugin/shizuku-providers)
