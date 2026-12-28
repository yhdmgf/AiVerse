---
description: "AiVerse 文档「进程侧 host.* 接口」：列出插件进程可调用的 110 个宿主方法，涵盖文件、终端、会话、网络与通知等能力及错误码。"
---

# 进程侧 host.* 接口

## 进程侧 host.* 方法表（110 个）

进程用 `{"jsonrpc":"2.0","id":"...","method":"host.xxx","params":{...}}` 调用，宿主回 `result` 或 `error`（`error.code` 是稳定错误码，如 `PARAM_MISSING`、`PATH_DENIED`、`TOO_LARGE`、`PLUGIN_INACTIVE`）。方法名与 SDK `HostMethodMap` 一一对应，由 `scripts/check-host-methods.mjs` 校验。

### 文件 `host.fs.*`（11）

路径为当前执行环境的真实绝对路径：本地模式是容器内路径（与终端一致），SSH 模式是远端路径；`~` 展开到 home；裸相对路径挂到工作区根；`data://` 映射到插件自己的数据目录（卸载时清除）。单次读 ≤ 512 KiB，写 ≤ 1 MiB，列表最多 500 项，路径 ≤ 1024 字符，不能修改受保护的根目录。所有 `host.fs.*`、`host.bash`、`host.terminal.run` 与 `host.chat.sendFile` 都接受可选 `channel`（`follow` 默认跟随当前执行环境，`local` 固定手机本地，`remote` 固定当前 SSH 服务器并要求 App 处于远程模式）；显式通道只作用于本次调用，不修改全局执行模式，非法值报 `PARAM_INVALID`，当前模式不支持该通道报 `CHANNEL_UNAVAILABLE`；远程模式下显式 `local` 只切换到本地容器 HOME，不绑定任何本地工作区，工作区根回退到本地 HOME。

| 方法 | 入参 | 返回 |
| --- | --- | --- |
| `host.fs.read` | `path`，可选 `offset` / `limit`（字节） | `{ content, size, returned, nextOffset }`；不传 `limit` 且整文件超 512 KiB 报 `TOO_LARGE` |
| `host.fs.write` | `path`, `content` | `{ ok }` |
| `host.fs.append` | `path`, `content` | `{ ok }` |
| `host.fs.list` | `path` | 目录条目列表 |
| `host.fs.stat` | `path` | 大小、是否目录、修改时间等 |
| `host.fs.mkdir` | `path` | `{ ok }` |
| `host.fs.delete` | `path` | `{ ok }` |
| `host.fs.rename` | `from`, `to` | `{ ok }` |
| `host.fs.copy` | `from`, `to`, `overwrite`（默认 false） | `{ ok }` |
| `host.fs.readBinary` | `path` | `{ base64, size }` |
| `host.fs.writeBinary` | `path`, `base64` | `{ ok }` |

### Shell 与终端（8）

| 方法 | 入参 | 返回 / 说明 |
| --- | --- | --- |
| `host.bash` | `command`（≤ 4000 字符），`timeout`（秒，默认 30，上限 300），`channel?` | `{ output, exitCode, truncated }`；在工作区一次性执行 |
| `host.terminal.run` | `command`, `title`（≤ 120），`channel?` | `{ tabId, state }`；在共享终端新建标签，页面关闭不停止；标签绑定创建时的通道 |
| `host.terminal.poll` | `tabId`, `offset` | `{ output, offset, state, exitCode?, truncated }`；`state` 为 `running` / `finished` / `cancelled`，命令结束后返回真实 `exitCode` |
| `host.terminal.write` | `tabId`, `text`, `appendNewline`（默认 true） | `{ ok }` |
| `host.terminal.stop` | `tabId` | 发 Ctrl-C；2 秒内未退出则直接关闭标签 |
| `host.terminal.close` | `tabId` | 关闭标签 |
| `host.terminal.list` | — | 本插件创建的标签及状态 |
| `host.shizuku.exec` | `command`（去首尾空白后非空，≤4096 字符）, `timeout?`（秒，默认 120，钳制 1–1800） | `{ output, exitCode, truncated }`；输出上限约 400,000 字符（`truncated` 恒为 `false`）；需声明并授权 `shizuku` |

### SSH（2，需声明并授权 `ssh`）

| 方法 | 入参 | 返回 |
| --- | --- | --- |
| `host.ssh.list` | — | `{ servers: [{ id, name }] }`，列出使用者已保存的全部 SFTP 协议 SSH 连接；声明本身不按服务器收窄范围，插件可看到全部这类连接 |
| `host.ssh.exec` | `serverId`, `command`（去首尾空白后非空，≤4096 字符）, `timeout?`（秒，默认 120，钳制 1–1800） | `{ output, exitCode, truncated }`；`serverId` 必须是已保存的 SFTP 连接，否则返回 `SSH_SERVER_NOT_FOUND`；stdout + stderr 合并为 `output`，超限时 `truncated` 为 `true`；独立连接，用完即关 |

### 端口映射（3）

| 方法 | 入参 | 返回 |
| --- | --- | --- |
| `host.ports.forward` | `port`（必填，1–65535），`localPort?`（期望的手机侧端口），`host?`（默认 `127.0.0.1`）；兼容旧字段 `requestedPort` / `targetPort` / `targetHost` | `{ id, localPort, remoteHost, remotePort, url, direct }`（同时附带旧字段 `requestedPort` / `targetHost` / `targetPort`） |
| `host.ports.close` | `id`（`forward` 返回的映射 id）；兼容旧字段 `port` / `requestedPort` | `{ closed }` |
| `host.ports.list` | — | `[{ id, localPort, remoteHost, remotePort, url, direct, ... }]` |

`host.ports.forward` 把服务器视角的 `host:port` 映射到手机 `127.0.0.1:localPort`；同一插件对同一 `host:port` 重复 `forward` 会复用已有映射。`localPort` 是期望端口，被占用或未指定时由宿主分配，实际以返回值为准。进程退出时该插件的全部映射被回收。

### 聊天与会话 `host.chat.*`（22）

全部限定当前工作区。

| 方法 | 入参 | 返回 |
| --- | --- | --- |
| `host.chat.listSessions` | `includeSubagents?`（默认 false），`limit?`（默认 50，范围 1–200） | `{ sessions: [...] }` |
| `host.chat.createSession` | `title?`, `mode?`（`build` / `plan` / `auto`） | `{ session }` |
| `host.chat.listMessages` | `sessionId`, `limit?`（默认 50，范围 1–200）, `before` / `after`（时间戳，二选一） | `{ sessionId, messages, hasMore }`；单次返回内容总字符超过 1,000,000 时会截断并令 `hasMore: true` |
| `host.chat.sendMessage` | `sessionId`, `text`, `interject?` | `{ sessionId, messageId, accepted }`；`text` 非空且 ≤ 32000 字符；目标会话空闲时直接发送，忙碌时默认入队等待，`interject: true` 改为作为用户插话搭车送达；忙碌时返回后可通过 `listQueuedMessages` 查询队列 |
| `host.chat.listQueuedMessages` | `sessionId` | `{ sessionId, messages: [{ messageId, text, createdAt, position }] }` |
| `host.chat.cancelMessage` | `sessionId`, `messageId?` 或 `all?` | `{ sessionId, cancelled }`；`cancelled` 为取消的排队消息数量；`messageId` 与 `all` 均未提供报 `PARAM_INVALID`，指定 `messageId` 未匹配到排队消息报 `MESSAGE_NOT_FOUND` |
| `host.chat.editMessage` | `sessionId`, `messageId`, `text` | `{ sessionId, messageId, queued, ok }`；`text` 非空且 ≤ 32000 字符；优先改排队消息（`queued: true`），否则编辑已落库的用户消息（`queued: false`，仅允许 USER 角色，否则 `MESSAGE_NOT_EDITABLE`；找不到消息报 `MESSAGE_NOT_FOUND`） |
| `host.chat.sendFile` | `sessionId`, `path`, `name?`, `mimeType?`, `text?`, `channel?` | `{ sessionId, messageId, fileName, path, sizeBytes, accepted }`；读取 `channel` 指定的源文件并发送为附件；文件不存在或不是文件报 `NOT_FOUND`，超过「发送文件大小上限」报 `TOO_LARGE`；未传 `text` 时使用宿主默认文件提示文案 |
| `host.chat.setDraft` | `sessionId?`, `text`, `append`（默认 false）, `at?`（`"cursor"` 在当前光标/选区处插入，有选区替换选区，写完光标停插入末尾） | `{ sessionId?, accepted }` |
| `host.chat.stop` | `sessionId` | `{ sessionId, accepted }` |
| `host.chat.openSession` | `sessionId` | `{ sessionId, accepted }`；切换到该会话 |
| `host.chat.getSession` | `sessionId` | `{ session }` |
| `host.chat.setModel` | `sessionId`, `providerId`, `model` | `{ ok, session }`；切换该会话使用的模型 |
| `host.chat.renameSession` | `sessionId`, `title` | `{ ok, session }` |
| `host.chat.pinSession` | `sessionId`, `pinned` | `{ ok, session }` |
| `host.chat.deleteSession` | `sessionId` | `{ sessionId, accepted }` |
| `host.chat.getRunState` | `sessionId` | `{ sessionId, run, queuedCount }`；`queuedCount` 为当前待执行排队消息数 |
| `host.chat.waitForRun` | `sessionId`, `timeoutMs?`（默认 120000，范围 1000–600000） | `{ sessionId, timedOut, run }` |
| `host.chat.listApprovals` | `sessionId` | `{ sessionId, tool, question, plan }`，无则为 `null` |
| `host.chat.resolveToolApproval` | `sessionId`, `requestId`, `choice`（`once` / `allow` / `always` / `reject` / `deny`） | `{ ok }`；不可记忆的请求写 `always` 报 `NOT_REMEMBERABLE` |
| `host.chat.resolveQuestion` | `sessionId`, `requestId`, `answers: [{ question, selected: [...], customText? }]`；`customText` 去空白非空且 ≤ 2000 字符 | `{ ok }`；无待答问题报 `APPROVAL_NOT_FOUND` |
| `host.chat.resolvePlanApproval` | `sessionId`, `requestId`, `choice`（`approve` / `refine`；`reject` 为 `refine` 别名） | `{ ok }` |

`sendMessage` / `sendFile` / `setDraft` / `stop` / `openSession` / `deleteSession` 需要聊天页存活（App 主界面存在时即满足），否则返回 `CHAT_UI_UNAVAILABLE`；聊天页请求队列已满返回 `CHAT_BUSY`。

### 模型句柄 `host.model.*`（7，需声明 `modelAccess`）

插件拿不到 Key；请求经宿主适配器发出并计入对应渠道用量。每个插件最多同时持有 16 个句柄、8 条流；`start` 请求体 ≤ 3 Mi 字符，`read` 单次最多 500 个事件、最长等待 20 秒。

| 方法 | 入参 | 返回 |
| --- | --- | --- |
| `host.model.listProviders` | — | `{ providers: [{ id, name, type, enabled, hasKey, isPlugin, isDefault, defaultModel, selectedModel, modelCount }] }`；不含 Key、地址、自定义头、代理 |
| `host.model.listModels` | `providerId` | `{ providerId, models: [...], truncated? }`；不联网 |
| `host.model.create` | `providerId`, `model?`, `systemPrompt?`, `params?`, `name?` | `{ handle }`；`params` 支持 `temperature`、`maxOutputTokens`、`reasoningEffort` |
| `host.model.start` | `handleId`, `messages`, `tools?`, `systemPrompt?`, `params?` | `{ streamId }` |
| `host.model.read` | `streamId`, `cursor?`（默认 0）, `maxEvents?`（默认 100，范围 1–500）, `waitMs?`（默认 10000，范围 0–20000） | `{ streamId, events, cursor, done, status?, final?, error? }`；事件类型 `text` / `reasoning` / `toolCall` / `retry` / `keySwitch`（`usage` 只在终态 `final.usage` 中返回） |
| `host.model.cancel` | `streamId` | `{ ok }` |
| `host.model.close` | `handleId` | `{ ok }` |

### 插件提供商 `host.providers.*`（8）

只作用于调用方插件自己注册的提供商，`providerId` 可传局部 ID 或 `plugin:<插件ID>:<局部ID>`。

| 方法 | 入参 | 说明 |
| --- | --- | --- |
| `host.providers.register` | `providerId`, `name`, `format`, `baseUrl`, `options?` | 注册或刷新路由字段，返回 `{providerId, format, baseUrl, useResponseApi, useResponseWebSocket, created}` |
| `host.providers.unregister` | `providerId` | 注销条目，返回 `{providerId, removed}` |
| `host.providers.setBaseUrl` | `providerId`, `baseUrl` | 只更新服务地址 |
| `host.providers.listModels` | `providerId` | 该提供商当前模型列表 |
| `host.providers.addModel` | `providerId`, `model`, 其余为模型元数据 | 追加模型，重复视为成功；无选中模型时自动选中 |
| `host.providers.deleteModel` | `providerId`, `model` | 删除；删的是选中模型时回退 |
| `host.providers.setModelContext` | `providerId`, `model`, `contextTokens` | 设置上下文窗口 |
| `host.providers.setApiKey` | `providerId`, `apiKey` | 单 Key，空串清除；只加密落盘、不回显 |

`format` 为 `openai` / `anthropic` / `gemini`；`options` 只对 `openai`（两个开关）与 `gemini`（仅 `useResponseApi`）有意义。字段细节见[插件提供商](/advanced/plugin/shizuku-providers#注册)。

### 宿主工具（4）

| 方法 | 入参 | 说明 |
| --- | --- | --- |
| `host.tools.list` | `includeSchema`（默认 false） | 返回宿主当前对 AI 暴露的工具列表 `{ tools }`（最多 200 项，`includeSchema` 时附带 `inputSchema`；只读） |
| `host.tools.execute` | `name`, `arguments`, `timeoutMs?`, 会话上下文 | 执行内置 / MCP 工具；`plugin__` 工具与需要会话的工具不允许；受权限策略约束，需确认时挂起等使用者处理。**应用内浏览器**就是内置工具 `browser`，`arguments` 形如 `{ "action": "navigate", "url": "https://example.com" }`，动作有 `navigate` / `click`（`selector`）/ `type`（`selector` + `text`）/ `getText` / `screenshot` / `evaluate`（`script`）/ `scroll` / `back` / `forward` / `reload`，返回 JSON 文本结果；经此调用会在当前会话里走工具授权，与 AI 自己调用 `browser` 工具一致 |
| `host.tools.pending` | `sessionId` | 本插件发起的待审批请求 `{ approval }` |
| `host.tools.resolve` | `requestId`, `choice` | 回传使用者的选择（仅限本插件发起的请求） |

### 会话源推送 `host.sessionSource.*`（6，需声明 `sessionSources` 或 `sessions`）

| 方法 | 参数 | 行为 |
| --- | --- | --- |
| `host.sessionSource.setSessions` | `sourceId`, `sessions: [{ sessionId, title, updatedAt?, ... }]` | 覆盖本会话源在侧栏的列表（最多 1000 条）；宿主按 id 做增量 Diff，只有变化项才重绘 |
| `host.sessionSource.setMessages` | `sourceId`, `sessionId`, `page: { messages, hasMore? }`, `revision?` | 回填某个外部会话的消息分页；`messages` 最多 100 条，序列化后 ≤ 4 MiB，超限报 `PARAM_INVALID` |
| `host.sessionSource.pushEvent` | `sourceId`, `sessionId`, `type`, `callId?`, ... | 推送一条流式事件；`type` 为 `message`、`turn-end`、`tool-start`、`tool-output`、`tool-end`，工具事件需要 `callId`，整体 > 1 MiB 拒绝 |
| `host.sessionSource.setLoading` | `sourceId`, `loading`（布尔） | 标记会话源分组是否在加载 |
| `host.sessionSource.setThinking` | `sourceId`, `sessionId`, `visible`（布尔）, `text?` | 控制会话等待思考气泡展示与文案 |
| `host.sessionSource.setError` | `sourceId`, `error` | 显示或清除分组错误（≤ 1000 字符）；传 `null` 清除 |

两套命名都同时支持旧版 `sessionSources` 与新版 `sessions` 来源，`sourceId` 也可传完整 `sourceKey`（取最后一段匹配）。完整协议与限制见[外部会话源协议](/advanced/plugin/session)。

### 上游会话源别名 `host.sessions.*`（6）

与 `host.sessionSource.*` 对应的上游命名，按上游文档写的插件可直接调用：

- `host.sessions.upsert`：按 `sessionId` 新增或覆盖指定会话，不删除未提及的已有会话；返回 `{ ok, count }`。
- `host.sessions.replaceAll`：等价于 `host.sessionSource.setSessions`，整体替换该来源的会话列表。
- `host.sessions.remove`、`host.sessions.setLoading`、`host.sessions.setError`、`host.sessions.setThinking`：与 `host.sessionSource.*` 同名方法行为一致。

### 系统能力（14）

| 方法 | 入参 | 说明 |
| --- | --- | --- |
| `host.clipboard.read` | — | `{ text }` |
| `host.clipboard.write` | `text` | `{ ok }` |
| `host.share.text` | `text`, `title?` | 系统分享文本 |
| `host.share.image` | `path`, `title?` | 分享当前可访问路径下的图片（工作区 / 本地文件，远程 SSH 路径会先复制到本地缓存；≤ 20 MiB） |
| `host.share.file` | `path`, `title?` | 分享当前可访问路径下的文件（工作区 / 本地文件，远程 SSH 路径会先复制到本地缓存；≤ 20 MiB） |
| `host.ui.openUrl` | `url`（http / https） | **只用系统浏览器打开**，不会在应用内打开；要操作应用内（侧边栏）浏览器见下方 `host.tools.execute` + `browser` 工具 |
| `host.webview.login` | `loginUrl`, `targetDomain` / `cookieName` / `timeoutMs` / `localStorageKeys` / `userAgent`（或 `url` + `cookieUrls`） | 应用内打开登录页并取该域 Cookie（含 HttpOnly）；需使用者确认且校验域名白名单；Cookie 只在内存传递、不落盘，登录页关闭后按目标域及其子域逐个 host 清理；取消抛 `CANCELLED`；返回 `{ url, finalUrl, cookies, localStorage? }` |
| `host.app.info` | — | `{ packageName, versionName, versionCode, sdkInt, languageTag, isForeground }` |
| `host.app.isForeground` | — | 布尔 |
| `host.log` / `host.log.write` | `level`, `message`, `tag?` | 写应用日志；`host.log.write` 为同义别名 |
| `host.notify` | `title`（≤ 100）, `body`（≤ 1000）, `key?`（≤ 64，不含控制字符） | `{ ok }`；tag 为 `plugin:<pluginId>[:key]`，同一 key 覆盖；缺权限/通知关闭抛 `NOTIFICATION_PERMISSION_DENIED` / `NOTIFICATION_DISABLED` |
| `host.tip` | `text`（≤ 500）, `title?`（≤ 80）, `action?: { label（≤ 24）, handler（`^[A-Za-z][A-Za-z0-9_.-]{0,63}$`） }` | 聊天内提示条；队列最多 3 条，同一插件只留最新一条；点击按钮时以 `ui.invoke` 调用 `handler`（`{tipId, action:"primary"}`，10 秒超时），失败仅记录日志 |
| `host.http.request` | `url`, `method`（默认 GET）, `headers?`, `body?`, `timeout`（秒） | 宿主代理的 HTTP；不跟随重定向、不注入宿主凭据；响应体最多 1 MiB；有 body 未设 Content-Type 时按 `application/json`；返回 `{ status, headers, body, truncated }` |

### 应用内登录 `host.webview.login`

让插件在自己的应用内窗口里打开目标站点的登录页，用户登录完成后把该站点的 Cookie 回传给插件，无需跳到系统浏览器。适合插件要接入需要账号的第三方服务（网盘、论坛、模型站点等）。

**流程**

1. 插件调用 `host.webview.login`，宿主先弹出确认框，写明是哪个插件、要登录哪个域名；用户点允许后才加载登录页。
2. 登录页在应用内打开，与内置浏览器共用同一套 Cookie 与主题，不会出现白框。
3. 用户在登录页完成登录后，点右上角「保存」；宿主读取当前地址的 Cookie（含 HttpOnly），再按目标域二次过滤。
   顶栏「保存」左边还有一个电脑图标，就是浏览器标识：**内置能力，任何插件调用 `webview.login` 都有，不需要声明也不需要传参**。默认按桌面电脑 UA 加载，点开可切系统默认 / 安卓手机 / 安卓平板 / 桌面电脑 / iPhone / iPad，切换后立即刷新页面。
   选过的标识**按插件分别记住**：同一个插件下次再打开登录页，用的还是上次那个；不同插件互不影响，卸载插件时这条记录一并清掉。
   初始标识的优先级是：**使用者上次在这个插件里选的 > 插件传的 `userAgent` > 桌面电脑**。插件只能在没人选过时决定初始值，不能覆盖使用者自己的选择。
   切换时改的不只是 UA 串，`Sec-CH-UA-Mobile`、`Sec-CH-UA-Platform` 和 `navigator.userAgentData` 这些客户端提示会一起改。只换 UA 串的站点识别不完整，读客户端提示的站点照样会把页面当手机。
   标题右边的图标是站点信息：HTTPS 页面显示地球图标，非 HTTPS 显示警示色。点开有两个入口——「查看证书」列出公用名 / 组织 / 颁发者 / 有效期 / 证书与公钥的 SHA-256 指纹（另起一次 TLS 握手取叶子证书，不发任何请求）；「查看 Cookies」显示当前页面的 Cookie 明文，可一键复制或删除（只过期当前站点，不动别的站点）。
4. 宿主回传 `{ url, finalUrl, cookies }`（声明了 `localStorageKeys` 时再加 `localStorage`），`cookies` 是 `{ name: value }` 对象；这些凭证只在内存里传递，不落盘、不写日志。
5. 回传完成后按登录过程中访问过的、属于目标域及其子域的每个 host 逐个清理 Cookie（子域上的 host-only Cookie 也在清理范围内），并按这些 host 的 origin 清理网站存储；内置浏览器里其它站点不受影响。

系统返回键或关闭按钮 → 报错 `CANCELLED`；超过 `timeoutMs` → `TIMEOUT`；同一插件同时只能有一个登录请求，否则 `REQUEST_EXISTS`。

**参数**

| 参数 | 必填 | 说明 |
| --- | --- | --- |
| `loginUrl` | 是（或兼容写法 `url`，`url` 优先） | 登录页地址，必须是 http / https，且 host 必须等于目标域或是它的子域 |
| `targetDomain` | 否 | 登录完成判定的目标域；回传时只取该域及其子域的 Cookie。优先级为 `cookieUrls` 首个 host > `targetDomain` > 登录页自身 host，即同时给了 `cookieUrls` 和 `targetDomain` 时也取 `cookieUrls` 首个 host |
| `cookieName` | 否 | 只回传指定名字的 Cookie；传了但没读到时报错，防止把「没登录」当成成功 |
| `timeoutMs` | 否 | 登录超时毫秒数，默认 300000（5 分钟），下限 10000、上限 600000，超出自动钳制 |
| `localStorageKeys` | 否 | 字符串数组，最多 10 个，每个只允许字母、数字和 `_ . : -`（≤ 64 字符）。传了之后，点「保存」时会在登录页里读取这些键的 `localStorage` 值，随结果 `localStorage` 字段回传；用于凭证放在 localStorage 而不是 Cookie 的站点（如 DeepSeek 网页版的 `userToken`） |
| `userAgent` | 否 | 这个插件在登录页里的**默认**浏览器标识（单行可打印 ASCII，≤ 512 字符）。不传时默认桌面电脑；使用者自己在顶栏选过标识后，以他的选择为准 |

**返回**

| 字段 | 说明 |
| --- | --- |
| `url` | 点「保存」时登录页的最终地址 |
| `finalUrl` | 与 `url` 相同，兼容另一种风格插件的读取字段 |
| `cookies` | `{ name: value }`，只含目标域及其子域的 Cookie |
| `localStorage` | 仅当传了 `localStorageKeys` 时出现：`{ key: value }`，只含声明过且读到的键；读取失败时带 `__error` 说明原因 |

**示例**

```js
const r = await host.call('host.webview.login', {
  loginUrl: 'https://example.com/login',
  targetDomain: 'example.com',
  cookieName: 'session',
  timeoutMs: 180000
});
// r.cookies.session 即登录凭证；后续请求请用 host.http.request 自带 Cookie 头
```

**Cookie 存在哪里、插件怎么取用**

宿主**不保存** Cookie。点「保存」时宿主从登录 WebView 的 Cookie 管理器读出当前站点的 Cookie，装进返回值的 `cookies` 一次性交给插件；登录页关闭后会立刻清掉目标域及其子域上、本次登录过程中访问过的每个 host 的 Cookie。因此：

| 问题 | 答案 |
| --- | --- |
| 宿主有没有把 Cookie 存到文件或系统 Cookie 里 | 没有。只在内存里传给调用方，不落盘、不写日志 |
| 内置浏览器 / 侧边栏浏览器会不会因此处于登录态 | 不会。登录态在回传后按域逐个 host 清理（含子域），两边不共享 |
| 登录页写进 localStorage 的数据会不会保留 | 会保留。Cookie 与 IndexedDB 会按域清理，但系统 WebView 不提供按站点清 localStorage 的接口，需要插件自己避免把凭据放在 localStorage |
| 插件后续请求会不会自动带上 Cookie | 不会。`host.http.request` 不注入任何宿主凭据，需要插件自己放进 `Cookie` 请求头 |
| 插件该把 Cookie 存在哪 | 自己调用 `host.secrets.set` 存到插件私有的加密存储里（按插件 ID 隔离） |

推荐写法：登录成功后立刻把 `cookies` 序列化存进 `host.secrets`，之后每次请求先取出、拼接请求头。

```js
// 1) 登录并持久化到插件私有加密存储
const r = await host.call('host.webview.login', {
  loginUrl: 'https://example.com/login',
  targetDomain: 'example.com',
  cookieName: 'session'
});
await host.call('host.secrets.set', {
  key: 'example_cookies',
  value: JSON.stringify(r.cookies)
});

// 2) 之后每次请求：取出 → 拼请求头 → 发请求
async function apiGet(path) {
  const { value } = await host.call('host.secrets.get', { key: 'example_cookies' });
  if (!value) throw new Error('未登录');
  const cookieHeader = Object.entries(JSON.parse(value))
    .map(([k, v]) => `${k}=${v}`).join('; ');
  return host.call('host.http.request', {
    url: 'https://example.com' + path,
    headers: { Cookie: cookieHeader }
  });
}

// 3) 服务端返回 401 / 403 时：删掉旧凭证并重新走第 1 步
await host.call('host.secrets.delete', { key: 'example_cookies' });
```

::: tip 与 `host.ui.openUrl` 的区别
`host.ui.openUrl` 只会用系统浏览器打开网址，拿不到任何 Cookie；需要在应用内登录并取凭证时用本方法。
:::

### 密钥存储 `host.secrets.*`（4）

插件私有的加密键值存储，按插件 ID 隔离。

| 方法 | 入参 | 返回 |
| --- | --- | --- |
| `host.secrets.get` | `key` | `{ value }`，不存在为空串 |
| `host.secrets.set` | `key`, `value` | `{ ok }` |
| `host.secrets.delete` | `key` | `{ ok }` |
| `host.secrets.list` | — | `{ keys: [...] }`，只返回键名 |

写入（`host.secrets.set` / `delete`）前会校验已有存储文件；文件损坏或 schema 版本不支持时返回 `STORAGE_FAILED`，不会覆盖或清空原有数据。

### 浮层 `host.overlay.*`（4，需声明 `overlay`，且 App 已获系统悬浮窗权限；首次创建自动记录插件授权）

| 方法 | 入参 | 说明 |
| --- | --- | --- |
| `host.overlay.create` | `surface`（清单里的 surface id），可选位置 / 尺寸 | 显示一个已声明的浮层 |
| `host.overlay.update` | `overlayId`, 尺寸 / 位置 | 更新 |
| `host.overlay.close` | `overlayId` 或 `surface` | 关闭 |
| `host.overlay.postMessage` | `overlayId` 或 `surface`, `payload` | 发给浮层页面 |

浮层页面的消息会以 `overlay.message` handler 回到进程。

### 宿主权限与其他交互（`host.permissions.*`、工作区与问答卡）

| 方法 | 入参 | 返回 |
| --- | --- | --- |
| `host.permissions.request` | `sessionId`（≤ 1024，须为当前工作区会话或本插件外部会话）, `requestId`（≤ 256，等待期间同插件内不可重复）, `title`（≤ 200）, `description`（≤ 4000）, `operation`（对象，≤ 8000 字符，`kind` ≤ 100 用于卡片标注）, `timeoutMs`（1 秒～10 分钟，默认 2 分钟） | `{ decision }`：`allow` / `deny` / `cancel`；超时 `reason: "timeout"` |
| `host.permissions.cancel` | `requestId`（≤ 256） | `{ cancelled }`；已结束或未知请求返回 `false` |
| `host.askUser.pick` | `sessionId`, `title?`（≤ 200）, `options: [{ id, label, description? }]`（1–20 项；`id` 非空唯一 ≤ 100、`label` 非空 ≤ 200、`description` ≤ 500）, `version?`（默认 1） | 宿主渲染单选选择器；返回 `{ selected }`（选项 id）或 `{ canceled: true }`；`version > 1` 时返回 `{ status: "UNSUPPORTED" }` |
| `host.sessions.upsert` | `sourceId`, `sessions`（或 `items`）: 会话数组，最多 1000 项 | 按 `sessionId` 增量新增/覆盖指定会话，其它已有会话保留；返回 `{ ok, count }` |
| `host.sessions.replaceAll` / `remove` / `setLoading` / `setError` / `setThinking` | 与 `host.sessionSource.*` 对应方法同字段 | 上游命名，行为与对应 `host.sessionSource.*` 一致 |
| `host.workspaces.set` / `host.workspaces.upsert` | `backendId`, `items`（或 `workspaces`）: `[{ id, name, path, type?, available?, group?, capabilities? }]`，最多 500 项 | `set` 整体替换、`upsert` 按 `id` 合并该插件执行后端的工作区；`backendId` 必须是本插件 `executionBackends` 声明的 id；返回 `{ ok, count }` |
| `host.workspaces.remove` | `backendId`, `workspaceIds`: `string[]`，最多 500 项 | 按工作区 `id` 删除并同步侧栏；返回 `{ ok, count }` |
| `host.workspaces.setDefaultModel` | `backendId`, `workspaceId?`, `providerId`, `model` | 为插件执行后端的工作区（`workspaceId` 省略或空白为后端级）设置默认模型；`backendId` 必须属于已启用的本插件，`providerId` 必须是本插件的插件提供商（`plugin:<pluginId>:<localId>`），`model` 非空；返回 `{ ok: true, backendId, workspaceId?, providerId, model }` |
| `host.workflows.readAttachment` | `attachmentId`, `turnId`, `offset?`（默认 0）, `maxBytes?`（默认且最大 256 KiB） | 分块读取本轮暂存附件；返回 `{ data, offset, size, eof, name, mimeType }`，`data` 为 Base64；句柄失效抛 `ATTACHMENT_EXPIRED` |
| `host.sessions.requestQuestion` | `sessionId`, `requestId`, `questions: [{ question, header?, options: [{ label, description? }], multiSelect? }]`, `timeoutMs?` | 在会话里插问答卡（与模型侧同一套 UI）；每题 2–4 个选项、宿主再追加「其他」自由输入。返回 `{ requestId, sessionId, status, answers?, reason? }`，`status` 为 `answered` / `dismissed` / `cancelled` / `timeout`；同一 `requestId` 在途时抛 `REQUEST_EXISTS`，同会话最多 3 个在途 |
| `host.sessions.cancelQuestion` | `sessionId`, `requestId` | 撤回自己尚未回答的提问；返回 `{ requestId, sessionId, status, cancelled }`，未找到时 `status: "not_found"` |

卡片由 App 显示并标注来源插件，只对本次有效，不产生永久授权，也不能覆盖宿主工具的 DENY / PLAN；工作区切换、会话移除或插件停用时自动取消。

### MCP 与诊断（1）

| 方法 | 说明 |
| --- | --- |
| `host.mcp.status` | MCP server 连接状态 |
| （`host.tools.list` 已含） | — |
