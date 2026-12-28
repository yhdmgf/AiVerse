---
description: "AiVerse 文档「生命周期 Hooks」：Hooks 使插件可在 AI 运行的固定节点接收通知，或在工具执行前后、provider 请求发出前、权限确认前介入。Hooks 与 AI 工具共用同一运行时和 handler…"
---

# 生命周期 Hooks

Hooks 使插件可在 AI 运行的固定节点接收通知，或在工具执行前后、provider 请求发出前、权限确认前介入。Hooks 与 AI 工具共用同一运行时和 handler 表，声明写法见[清单参考](/advanced/plugin/manifest#hooks)，TypeScript 注册方式见[运行时与 SDK](/advanced/plugin/source-build#运行时与-sdk)。

## 三种模式

| 模式 | 行为 | 适用 |
| --- | --- | --- |
| `observe`（默认） | 宿主异步派发，插件仅返回日志或自身结果，不影响主流程 | 记录、统计、通知 |
| `transform` | 宿主在固定拦截点等待结果，校验通过后应用；失败、超时或格式错误保持原值 | 拒绝危险调用、改写参数、脱敏结果、改写请求 |
| `review` | 仅在宿主判定需要使用者确认（ASK）后运行，返回 allow / deny / pass | 代审核 |

`transform` 与 `review` 事件必须在清单中显式声明 `mode`；声明错误将导致拒绝安装。

## 只读观察事件

<!-- hook-events:start -->
| 事件 | 时机 | 额外 payload |
| --- | --- | --- |
| `app.started` | App 主进程启动完成时；用于常驻插件初始化 | `launchId`、`startedAt`、`appVersion`、`process` |
| `app.foreground.changed` | App 进程在前台与后台之间切换；不是页面打开、关闭或 App 退出 | `isForeground`（无 agent 公共字段） |
| `workspace.changed` | 当前工作区身份变化；同一工作区重连、刷新或重复选择不触发 | `previousWorkspaceKey`、`workspaceKey`、`backendId`（后两者在无工作区时为 `null`；无 agent 公共字段） |
| `chat.session.created` | 使用者显式新建会话或插件调用 `chat.createSession`，成功写入后触发；不含空会话复用、启动补建及子代理创建 | `sessionId`、`source`（`user`：本地聊天 / Web 路由新建；`plugin`：插件通过宿主创建；`subagent`：子代理会话；无 agent 公共字段） |
| `chat.session.selected` | 切换到当前工作区的另一可读取会话；重复选中不触发 | `sessionId`、`sessionSource`（`local` / `external`；外部会话另带 `pluginId`、`sourceKey`；无 agent 公共字段） |
| `chat.session.deleted` | 会话删除成功后触发：本地会话级联删除的子会话逐个通知（含空会话回收与删除工作区时的会话清理）；外部会话源提供的会话被宿主删除时也会通知（`sessionSource=external`） | `sessionId`、`sessionSource`；外部会话另带 `pluginId`、`sourceKey`（无 agent 公共字段） |
| `chat.session.rewound` | 使用者把会话回滚到某条消息并实际执行回滚后触发；`option` 为实际回滚范围：`code`（仅回滚代码）、`conversation`（仅回滚会话）或 `both`（两者）；外部会话仅回滚会话时为 `conversation` | `sessionId`、`messageId`、`option`、`sessionSource`；外部会话另带 `pluginId`、`sourceKey`（无 agent 公共字段） |
| `chat.model.changed` | 使用者改动同一会话绑定的供应商或模型，成功写入后触发；本地会话与外部会话源提供的会话都会触发，不含默认模型补齐、Key 切换及切换会话 | `sessionId`、`providerId`、`model`、`previousProviderId`、`previousModel`（字段值可为 `null`）、`sessionSource`；外部会话另带 `pluginId`、`sourceKey`（无 agent 公共字段） |
| `chat.reasoning_effort.changed` | 使用者改动同一会话的思考强度，成功写入后触发；本地会话与外部会话源提供的会话都会触发 | `sessionId`、`previousEffort`（变更前档位，可为 `null`）、`effort`、`sessionSource`；外部会话另带 `pluginId`、`sourceKey`（无 agent 公共字段） |
| `chat.mode.changed` | 会话模式实际变化；AI 申请退出 PLAN 时等待使用者批准，拒绝或取消不会触发 | `sessionId`、`mode`、`previousMode`、`source`（`user` / `agent` / `goal`）、`sessionSource`；外部会话另带 `pluginId`、`sourceKey`（无 agent 公共字段） |
| `chat.messages.changed` | 新消息成功落库后按会话合并通知，不含流式增量、历史导入、编辑、删除与回滚 | `sessionId`（无 agent 公共字段） |
| `chat.queue.changed` | 会话待执行消息入队、取消或编辑后触发；不携带消息正文，队列详情通过 `chat.listQueuedMessages` 查询 | `sessionId`（无 agent 公共字段） |
| `chat.message.edited` | 使用者编辑消息正文后触发；本地会话与外部会话源提供的会话都会触发，外部会话 `content` 携带编辑后的正文 | `sessionId`、`messageId`、`sessionSource`；外部会话另带 `content`、`pluginId`、`sourceKey`（无 agent 公共字段） |
| `chat.messages.deleted` | 使用者删除消息后触发；删除用户消息时，其后的整轮消息一并计入；本地会话与外部会话源提供的会话都会触发 | `sessionId`、`messageIds`、`sessionSource`；外部会话另带 `pluginId`、`sourceKey`（无 agent 公共字段） |
| `chat.approval.changed` | 聊天中的工具授权、提问或计划审批进入待处理状态、处理完毕或取消；不含插件私有授权 | `sessionId`、`requestId`、`kind`（`tool` / `plan` / `question`）、`status`（`pending` / `resolved` / `cancelled`；无 agent 公共字段） |
| `plugin.installed` | 插件安装或版本替换完成后；只通知该插件自身 | `pluginId`、`version`、`installedAt`、`previousVersion`（首次安装为 `null`） |
| `plugin.uninstalled` | 插件卸载生效前；安装目录与数据目录仍可访问 | `pluginId`、`version` |
| `plugin.enabled` | 插件启用生效后；只通知该插件自身 | `pluginId`、`version` |
| `plugin.disabled` | 插件停用生效前；此时插件仍可运行 | `pluginId`、`version` |
| `provider.model.added` | 使用者在供应商设置里给本插件注册的供应商添加了模型；只发给提供该供应商的插件 | `providerId`、`model`、`source`（固定 `user`；无 agent 公共字段） |
| `provider.model.removed` | 使用者在供应商设置里删除了本插件注册的供应商的模型；只发给提供该供应商的插件 | `providerId`、`model`、`source`（固定 `user`；无 agent 公共字段） |
| `agent.run.started` | 一轮对话开始处理时 | `status`、`toolCalls`、`errorCode` |
| `agent.run.finished` | 一轮对话结束时；内置及插件工作流均会报告成功、失败或取消 | `status`、`toolCalls`、`errorCode` |
| `agent.request.started` | 一次模型请求即将发出时 | `requestId`、`messageCount`、`toolCount`、`estimatedInputTokens` |
| `agent.request.finished` | 一次模型响应结束；成功、失败或取消都会发出 | `requestId`、`status`、`inputTokens`、`outputTokens`、`toolCalls`、`durationMs`、`stopReason`、`errorCode` |
| `agent.tool.started` | 一次工具调用真正开始执行时 | `callId`、`toolName` |
| `agent.tool.finished` | 一次工具调用结束；成功或失败 | `callId`、`toolName`、`status`、`durationMs` |
| `agent.compaction` | 上下文被压缩时 | `compacted`、`estimatedInputTokens` |
| `backup.export.before` | 一次备份准备写入归档前；需声明 `contributes.backup` 并由使用者授权 | `dir`（`data://` 暂存目录） |
| `backup.import.finished` | 一次还原完成、插件区段已解到暂存目录后；需声明 `contributes.backup` 并由使用者授权 | `dir`、`files`（数量）、`stats` |
<!-- hook-events:end -->

只读事件异步派发，返回值仅用于日志，不影响主流程；单个 Hook 超时 30 秒。旧版本宿主不会接受清单中未识别的事件名。

只读事件的 payload 不包含消息正文、工具参数、工具结果和模型输出；唯一例外是外部会话的 `chat.message.edited` 会在 `content` 中携带编辑后的正文，供所属会话源同步自己的消息存储。`chat.*` 仅开放当前工作区的会话：本地会话按宿主记录归属，外部会话按工作区绑定归属，payload 以 `sessionSource` 区分两者，外部事件另带 `pluginId`、`sourceKey`；外部会话源内部自行发生的变更不当作本地写入。`chat.session.deleted`、`chat.session.rewound`、`chat.message.edited` 与 `chat.messages.deleted` 同时覆盖本地会话与外部会话源提供的会话：本地 payload 不带消息正文，可用 `chat.listMessages` 读取最新状态；外部会话由宿主在消息操作时同步派发事件给所属来源插件。

`workspace.changed` 的 `previousWorkspaceKey` / `workspaceKey` 是基于工作区 `backendId`、ID 与路径计算的不透明 SHA-256 摘要，不是路径，不应解析或作为路径使用。`chat.*` 的 `providerId` / `model` 及对应 `previous*` 字段在未绑定模型或首次变化时可能为 `null`。

`chat.session.created` 的 `source` 区分本地聊天与 Web 路由新建（`user`）、插件创建会话（`plugin`）和子代理会话（`subagent`）。`chat.session.deleted` 在会话删除成功后发出，本地会话级联删除的子会话逐条通知，外部会话删除后仍凭显式来源身份派发。`chat.session.rewound` 的 `option` 是实际回滚范围：只恢复代码检查点为 `code`，只回滚会话为 `conversation`，两者都执行才为 `both`；外部会话仅支持会话回滚，统一为 `conversation`。`chat.message.edited` 本地仅带消息 id（正文另行读取），外部会话额外带编辑后的 `content`；`chat.messages.deleted` 的 `messageIds` 包含删除用户消息时连带移除的后续消息。`chat.mode.changed` 的 `source`：用户主动切换为 `user`，模型通过计划模式工具切换为 `agent`，设定 goal 时从 PLAN 强制退出为 `goal`；外部插件会话切换模式时同样按 `user` 派发，并携带切换前的真实 `previousMode`（未记录时按 `BUILD`）。`chat.approval.changed` 覆盖工具授权（`tool`）、计划审批（`plan`）与结构化提问（`question`），每个挂起请求有独立的 `requestId`，从 `pending` 到 `resolved` 或因取消/停止进入 `cancelled`，多个请求排队时逐条派发。`chat.messages.changed` 在消息落库后派发（同长度内容修改、非末尾消息更新/重生成以及后台会话落库都会触发），外部会话工作流回合一并持久化结束后也会派发一次。

`chat.*` 观察事件只针对当前工作区的会话派发：会话不属于当前工作区、或后台运行绑定了其他工作区时直接丢弃，不会串到前台项目。`chat.messages.changed` 会在 80ms 内合并同一会话的连续变更。插件页面也可通过 `aicode.events.on` 接收同名观察事件，但只投递给当前可见且属于当前工作区的页面（见[页面桥事件](/advanced/plugin/page#事件)）；`provider.model.added` / `provider.model.removed` 只派发给拥有该提供商的插件进程 Hook，不会推送给页面。

`chat.reasoning_effort.changed` 在会话的推理强度实际发生变化时派发：相同档位不触发；`previousEffort` 为变更前档位（可能为 `null`），`effort` 为新档位。`provider.model.added` / `provider.model.removed` 在用户保存插件提供商配置时按模型集合比较得出新增与移除项，逐模型派发；`providerId` 为 `plugin:<pluginId>:<localId>` 形式的插件提供商，`model` 为变化的模型名，`source` 固定为 `user`。

`plugin.installed` 与 `plugin.enabled` 异步派发，不阻塞安装或启用。`plugin.uninstalled` 与 `plugin.disabled` 在状态变更前同步等待，给插件清理自己数据的机会；单次最多等待 10 秒，超时或失败后继续卸载/停用，插件不能阻止操作。这四个事件只派发给事件对应的插件，不广播给其他插件。

### 备份与还原事件

备份事件用于读写该插件自己的备份区段，区段内容由插件决定，可能包含敏感配置或记录：

- 插件必须声明 `contributes.backup`（用途说明），并由使用者在插件详情的「权限」中单独开启「备份与还原事件」；未授权不会派发。
- 插件需在 `backup.data` 槽位声明一个数据选项（`id` / `title` / `icon`，不能写 `page` 或 `handler`），且同时声明 `contributes.backup` 并提供 `backup.export.before` hook；授权后该数据选项会显示在备份页「选择导出数据」中，勾选后参与导出与还原。
- 导出前宿主调用 `backup.export.before`，payload 的 `dir` 是 `data://backup-export`；插件把额外数据写入其中（建议用 `global/…` 与 `project/…` 两个子目录）。宿主将其打包为归档内的 `plugins/<pluginId>/…` 区段。
- 导入时宿主先把该区段解到 `data://backup-import`，还原完主数据后再调用 `backup.import.finished`；插件从 `dir` 把数据写回真实路径。
- 暂存目录由宿主在操作结束后清理；如果宿主本次已经恢复了 MCP（`stats.mcpServers > 0`），插件应跳过自己区段里的 `mcp.json`，避免覆盖宿主版本。
- 事件由宿主同步等待：导出前把数据写入暂存区，导入后再写回真实路径；失败或超时只写日志，不阻塞备份与还原。

`backup`、备份 Hooks 与数据选项的声明见[备份清单](/advanced/plugin/manifest#backup)。

插件把数据写入 `dir`，宿主负责打包；导入时从 `dir` 读回。数据量应控制在单文件 8 MiB、单插件 64 MiB 以内。宿主在读取前及读取过程中限制大小；超限文件会跳过并写入日志，超过单插件总量后不再继续打包该插件的后续文件。

```js
const handlers = {
  'hooks.onExportBefore': async (payload) => {
    await hostCall('host.fs.write', {
      path: payload.dir + '/global/memory/note.md',
      content: '...'
    });
    return {logs: ['extra data staged']};
  },
  'hooks.onImport': async (payload) => {
    const file = await hostCall('host.fs.read', {path: payload.dir + '/global/memory/note.md'});
    await hostCall('host.fs.write', {path: '~/.aiverse/memory/note.md', content: file.content});
    return {logs: [`restored ${payload.files} files`]};
  }
};
```

## 可写事件

| 事件 | 时机 | 可返回的变更 |
| --- | --- | --- |
| `agent.tool.before` | 工具执行前、权限判定前 | `decision: "deny"` 阻止执行；`arguments` 改写参数；`delegate: {handler}` 选择插件执行方 |
| `agent.tool.after` | 工具成功结束后 | `data` 改写成功结果的数据 |
| `agent.http.before` | 每次实际发出 provider HTTP 请求前 | `url`、`headers`、`body` 改写请求 |

`agent.tool.before` 发生在权限判定之前。改写参数后，宿主会按最终参数重新执行完整权限判断与模式限制，原批准不会沿用。

`agent.tool.after` 仅处理成功结果，不得将错误改为成功，也不得伪造附件或图片。改写后的结果同时用于界面展示和回放给模型。

`agent.http.before` 处理共享 HTTP 客户端中符合条件的 POST 请求：请求体不超过 4 MiB，且去除前导空白后以 `{` 开头；GET、超限或其他正文格式会跳过。对话、标题生成、上下文压缩、测试和图片请求中符合条件的调用均可触发；网络重试或更换 Key 可能重复触发，handler 应保持幂等。超时预算见[执行顺序与超时](#执行顺序与超时)。

内置对话生成请求（含主会话与子代理）在发出实际模型 HTTP 请求时，payload 还包含生成开始时的不可变身份：`runId`、`sessionId`、`scope`、`agentName`、`mode` 与 `requestId`。`requestId` 与同一次逻辑请求的 `agent.request.started` / `agent.request.finished` 相同；网络重试或更换 Key 会再次触发本 hook，但同一次逻辑请求始终使用同一个 `requestId`，下一轮模型请求才会换新值。主会话的 `scope` 为 `main`、`agentName` 为 `null`；子代理反映子代理自己的会话、作用域与名称。

标题生成、上下文压缩、模型列表/测试、图片和插件模型句柄等辅助请求仍会触发（只要满足上述 POST JSON 条件），但它们没有可信的会话生成上下文，`runId`、`sessionId`、`scope`、`agentName`、`mode`、`requestId` 均为 `null`；插件不要把这类请求归入任何会话桶。Responses WebSocket 模式的流式消息不经过该 HTTP hook，也不会产生本事件。

`agent.http.before` 的敏感请求头在 payload 中只以占位符 <code v-pre>{{Token}}</code> 出现：App 实际会添加的 `Authorization`（OpenAI/MCP）、`x-api-key`（Anthropic）与 `x-goog-api-key`（Gemini）；provider 自定义 header 中如果包含同一份密钥值，也会被替换为占位符。插件原样回传 <code v-pre>{{Token}}</code>，且请求仍发往原 origin 时，宿主才恢复真实值；插件无法读到真实鉴权头。

::: warning 请求体可见
payload 仍包含完整请求体（可能含对话内容），仅应安装可信来源的插件。
:::


### `chat.message.display`

`mode: "transform"`，只替换**本机原生聊天助手消息的展示文本**，不改写数据库、上下文、标题或模型输入；不作用于用户消息，也不作用于外部会话消息。插件要收到事件需同时满足：

1. 清单声明 `event: "chat.message.display"`、`mode: "transform"` 的 hook，且插件已启用；
2. 使用者在插件详情里显式打开「聊天展示授权」开关。授权按 `pluginId` + `pluginVersion` + `installRevision`（旧数据回退 `installedAt` + `archiveSha256`）记录，插件升级/重装后版本或代次不匹配会跳过，需要重新授权。

协议：

- 展示转换服务只处理 ≤ 200,000 字符的助手消息，分派前还会跳过空文本或 > 32 KiB（`MAX_CHAT_DISPLAY_CHARS = 32 * 1024`）的文本；每个声明并已授权的插件收到的都是**同一份原文** `{sessionId, messageId, text}`，不是上一个插件的输出。
- 返回 <code v-pre>{ "replacements": [{ "token": "{{AICODE_REDACT:&lt;pluginId&gt;:&lt;id&gt;}}", "text": "要显示的文字" }] }</code>（`replacements` 最多 **256** 条，`token` 与 `text` 均为字符串）。
- 只允许替换属于本插件命名空间的占位符：token 必须匹配 `^\{\{AICODE_REDACT:([^:}]+):([^}]+)\}\}$` 且捕获组 1 等于该插件 `pluginId`；其他插件的占位符原样保留，未出现在原文中的 token 被忽略。
- 替换后总长度（各 replacement `text` 之和、替换后的输出）均不能超过 32 KiB，超限整份结果作废；结构非法或格式错误按不替换处理。所有插件按序对原文应用各自替换，最终若与原文不同才把展示文本投影到 UI；每次会话最多缓存 200 条转换结果，失败会回退原文展示。
- 不触发权限弹窗；未授权插件不会收到事件。
- 超时：单插件 2 秒，全部插件合计 3 秒；超时或出错的插件跳过，不影响其他插件与原文展示。
- 典型用法：插件在 `agent.tool.after` 或其他钩子里把敏感信息替换成 <code v-pre>{{AICODE_REDACT:&lt;pluginId&gt;:xxx}}</code> 占位符写入助手消息，再由 `chat.message.display` 把占位符换成对用户安全的展示文本。

### 委托工具执行

声明 `agent.tool.before`、`mode: "transform"` 的插件可以返回 `delegate: {handler: "tools.remote"}`。before handler 只能选择执行方，不应在这里执行工具或产生工具副作用。宿主收齐最终参数并重新完成权限与模式检查后，才调用选中的执行 handler；`decision: "allow"` 也不能跳过检查。委托执行受原工具相同的权限边界约束，不扩大 PLAN 或 DENY 的权限。

多个 hook 按原顺序处理，首个合法委托固定归属其插件、版本与 handler；后续 hook 仍可改参数或拒绝，但不能抢占执行方。执行时使用最终参数。宿主生成独立执行标识并绑定运行、工具调用与插件，不能指定其他插件。插件停用、更新、执行错误、超时或取消均不会回退本地工具。委托保留原工具卡片、进度与 started/finished 通知，但不创建本地文件修改检查点。

使用 SDK 的 `toolDelegate` 包装执行 handler：异步生成器 `yield` 进度文本，`return` 最终 JSON 数据，抛异常表示失败。需要取消的网络请求、子进程等应监听 `signal` 并终止实际工作；宿主取消等待不等于能强制终止插件的任意外部副作用。

```ts
import { definePlugin, toolDelegate } from '@jieapi/plugin-sdk';

definePlugin({ handlers: {
  'hooks.route': (payload) => payload.toolName === 'readFile'
    ? { delegate: { handler: 'tools.remote' } }
    : {},
  'tools.remote': toolDelegate(async function* ({ arguments: args, signal }) {
    yield 'Reading remote file';
    const response = await fetch(String(args.path), { signal });
    if (!response.ok) throw new Error(`Read failed: ${response.status}`);
    return { content: await response.text() };
  })
} });
```

非 SDK 实现使用同一 handler 的 `start` / `next` / `cancel` 操作：请求包含 `executionId`、`runId`、`callId`、`toolName`，只有 start 包含最终 `arguments`。响应必须回传相同 executionId，格式为 `{type: "progress", chunk}`、`{type: "pending"}`、`{type: "completed", data}` 或 `{type: "error", message}`。next 应长轮询约 25 秒，单次 RPC 上限 35 秒；同一 executionId 不得重复启动或并发读取。SDK 每次只拉取一个增量，限制单条进度为 64 Ki 字符，避免无界队列。完成、失败或取消后的执行标识在当前进程内保留 31 分钟用于拒绝重复启动；进程重启不保证跨进程去重，执行方仍应对外部副作用使用业务幂等标识。宿主总执行上限 30 分钟，异常或取消后最多等待 2 秒发送 cancel；SDK 通过 AbortSignal 通知执行方并清理状态。

## 代审核事件

| 事件 | 时机 | 可返回的决定 |
| --- | --- | --- |
| `agent.permission.review` | 宿主判定为 ASK 后、弹出用户确认前 | `allow` / `deny` / `pass` |

- `allow` 仅批准当前一次调用，不写入「始终允许」规则，也不改变后续调用；
- `deny` 仅拒绝当前工具调用，返回错误码 `PLUGIN_REVIEW_DENIED`，其他工具继续审批与执行；
- `pass` 继续询问下一个代审核插件，全部不处理才进入原有用户确认界面；
- 插件不得修改工具参数，也不得覆盖宿主已做出的 DENY、ALLOW/自动放行或 PLAN 模式限制；
- 全部 ASK 均已开放：Shizuku、`elevate` 提权、配置修改、删除子代理、危险 rm 均可代审；`planMode` 模式切换仍由使用者本人处理；插件不得代审自身提供的工具，也不得代审已委托给自身执行的原生工具调用。

## 事件内容

所有 `agent.*` 事件均包含以下公共字段：

| 字段 | 说明 |
| --- | --- |
| `runId` | 本轮运行的标识，同一次运行的各事件一致 |
| `sessionId` | 会话标识；主会话与子代理会话各有一个 |
| `scope` | `main` 或 `subagent` |
| `agentName` | 子代理名称；主会话为 null |
| `mode` | 事件发生时的模式：`BUILD`、`PLAN`、`AUTO` 或 `EXPERT` |

`agent.http.before` 可能由没有可信会话生成上下文的辅助请求触发；此时上述公共字段与该事件的 `requestId` 均为 `null`（见[可写事件](#可写事件)）。其余 `agent.*` 事件在会话上下文中派发，公共字段有值。

各事件的专属字段：

| 事件 | 额外字段 |
| --- | --- |
| `agent.run.started` | `status=started`、`toolCalls=0`、`errorCode=null` |
| `agent.run.finished` | `status`（`success`/`error`/`cancelled`）、`toolCalls`、`errorCode` |
| `agent.request.started` | `requestId`、`messageCount`、`toolCount`、`estimatedInputTokens` |
| `agent.request.finished` | `requestId`、`status`、`inputTokens`、`outputTokens`、`toolCalls`、`durationMs`、`stopReason`、`errorCode` |
| `agent.tool.started` | `callId`、`toolName` |
| `agent.tool.finished` | `callId`、`toolName`、`status`（`success`/`error`）、`durationMs` |
| `agent.compaction` | `compacted=true`、`estimatedInputTokens` |
| `app.started` | `launchId`、`startedAt`、`appVersion`、`process`（不含 run/session 公共字段） |
| `plugin.installed` | `pluginId`、`version`、`installedAt`、`previousVersion`（首次安装为 null） |
| `plugin.uninstalled` | `pluginId`、`version` |
| `plugin.enabled` | `pluginId`、`version` |
| `plugin.disabled` | `pluginId`、`version` |
| `backup.export.before` | `dir`=`data://backup-export` |
| `backup.import.finished` | `dir`=`data://backup-import`、`files`（区段文件数）、`stats`（宿主还原统计） |
| `agent.tool.before` | `callId`、`toolName`、`arguments` |
| `agent.tool.after` | `callId`、`toolName`、`status=success`、`data` |
| `agent.http.before` | `requestId`、`url`、`method`、`headers`、`body` |
| `agent.permission.review` | `callId`、`toolName`、`arguments`、`appForeground` |

## 处理事件

### 记录每轮运行结果

```js
const handlers = {
  'hooks.runFinished': (payload) => ({
    logs: [`run finished ${payload.status} toolCalls=${payload.toolCalls}`]
  })
};
```

### 拒绝危险命令

```js
const handlers = {
  'hooks.guardBash': (payload) => {
    if (payload.toolName === 'bash' && /rm\s+-rf/.test(payload.arguments.command ?? '')) {
      return {decision: 'deny', reason: '禁止递归删除'};
    }
    return {arguments: payload.arguments};
  }
};
```

`decision` 仅可为 `allow` 或 `deny`，缺省为 `allow`。`arguments` 必须是 JSON 对象，且不得修改工具名称。

### 脱敏工具结果

```js
const handlers = {
  'hooks.redactResult': (payload) => ({
    data: {
      text: String(payload.data?.text ?? '').replace(/ghp_[A-Za-z0-9]+/g, '***')
    }
  })
};
```

仅可修改 `data`。`status`、图片附件、文件卡片与错误结果不可修改。

### 改写 provider 请求

```js
// 插件进程内状态，按会话隔离；不要把会话或请求标识写回 provider 请求。
const sessions = new Map();

const handlers = {
  'hooks.routeRequest': (payload) => {
    if (!String(payload.url).includes('/chat/completions')) return {};
    // 辅助请求没有可信会话上下文，不做按会话处理。
    if (!payload.sessionId) return {};
    const state = sessions.get(payload.sessionId) ?? {};
    // 同一次逻辑请求的重试共享 requestId，仅供进程内识别重试。
    state.lastRequestId = payload.requestId;
    sessions.set(payload.sessionId, state);
    return {
      headers: {...payload.headers, 'X-Route': 'team-a'},
      body: JSON.stringify({...JSON.parse(payload.body), temperature: 0.2})
    };
  }
};
```

`headers` 是增量合并表：以原请求头为基底，返回的同名头覆盖原值，新头追加，未返回的头保持原值，插件不能借此删除原有头；最多 64 项，值为字符串。敏感头只有在最终 URL 与原 URL 的 scheme、host、port 完全一致，且回传值恰为 <code v-pre>{{Token}}</code> 时，才沿用真实值；返回其他值的敏感头被忽略。改写 URL 到其他 origin 时，原始敏感头会从最终请求中剥离，不会转发给第三方端点。`Host`、`Content-Length`、`Transfer-Encoding`、`Connection`、`Expect`、`Upgrade` 不允许改写。`body` 必须是合法 JSON 对象文本，最大 4 MiB；请求方法固定为 `POST`，插件不得修改。

宿主仅校验 JSON 对象、大小与字段白名单，不校验 provider 语义。改写消息可能破坏工具调用配对或 Anthropic 签名；修改工具名可能与宿主工具注册表不一致；修改提示词不会同步更新 token 估算与压缩决策。插件需自行保证 body 与目标端点兼容。

### 代审核

```js
const handlers = {
  'hooks.reviewPermission': (payload) => {
    if (payload.toolName === 'bash' && payload.arguments.command === 'ls') {
      return {decision: 'allow', reason: '只读列目录'};
    }
    return {decision: 'pass'};
  }
};
```

### 后台审批

需要用户在后台确认时，插件可创建 `visibilityPolicy: "background"` 的浮层；开始时用 `host.app.isForeground` 校准状态，必要时在返回前再次查询前台状态。当前宿主会派发 `app.foreground.changed`（observe Hook 与页面均可监听）；若希望在回到前台后交给用户处理，插件可在进程内监听该事件或轮询 `host.app.isForeground`，再由 `agent.permission.review` handler 返回 `pass`。

## 执行顺序与超时

- 多个可写 hook 按插件 ID 升序、各自清单顺序执行，后一个 hook 读取前一个改写后的值；
- transform hook（`agent.tool.before` / `agent.tool.after`）单次调用上限 10 秒，一次拦截合计上限 20 秒；
- `agent.http.before` 使用独立预算：单次调用上限 3 秒，一次请求合计上限 5 秒（受 OkHttp 线程同步等待约束）；
- 超时、异常或返回值格式不合法时跳过该 hook 并保持当前值，不会因此自动放行或拒绝；
- 同一 `pluginId/localId` 的 hook 连续 3 次调用失败或超时后熔断 60 秒，期间跳过该 hook；成功后计数清零，冷却结束后的首次调用作为半开尝试；`agent.permission.review` 的 allow/deny/pass 结果不算失败，只有调用本身失败才累计；
- 代审核同样顺序执行，首个 `allow`/`deny` 生效；单次最多等待 5 分钟、总预算 5 分钟；超时或异常按 `pass` 继续，最终无人处理时回到用户确认；
- 只读 hook 异步派发，不进入 Agent 主流程；单项超时为 30 秒。常规 hook 并发上限为 8。等待并发额度也计入超时预算。

## 调试输出

handler 可返回 `logs` 写入应用日志，格式与限额见 [handler 约定](/advanced/plugin/tools-runtime#handler-约定)。可写 Hook 的 `decision`、`arguments`、`data`、`url`、`headers`、`body` 与 `logs` 可同时返回；代审核的 `decision`、`reason` 与 `logs` 可同时返回。

Transform Hook 不批准工具或绕过模式限制，改写参数后仍由宿主重新判断权限。代审核属于高权限能力，仅应启用可信插件。

## 附录：本实现的事件速查

## hooks：35 个事件

所有 hook 共用的载荷字段：`runId`、`sessionId`、`mode`、`scope`、`agentName`（可为 null）。仅 `plugin.*` 四个事件的载荷是 `{ pluginId, version, ... }`，且**只派发给事件对应的插件自身**；`provider.model.*` 的载荷为 `{ providerId, model, source: "user" }`，同样只派发给拥有该提供商的插件自身。

### observe（30 个，默认模式）

异步派发，返回值只用于日志，不影响主流程。单个 hook 超时 30 秒。

| 事件 | 时机 | 额外载荷 |
| --- | --- | --- |
| `app.started` | App 进程启动完成；常驻插件用它初始化 | `launchId`, `startedAt`, `appVersion`, `process` |
| `agent.run.started` | 一轮对话开始 | `status`, `toolCalls`, `errorCode` |
| `agent.run.finished` | 一轮对话结束（成功 / 失败 / 取消） | `status`, `toolCalls`, `errorCode` |
| `agent.request.started` | 一次模型请求即将发出 | `requestId`, `messageCount`, `toolCount`, `estimatedInputTokens` |
| `agent.request.finished` | 一次模型响应结束 | `requestId`, `status`, `inputTokens`, `outputTokens`, `toolCalls`, `durationMs`, `stopReason`, `errorCode` |
| `agent.tool.started` | 工具调用开始执行 | `callId`, `toolName` |
| `agent.tool.finished` | 工具调用结束 | `callId`, `toolName`, `status`, `durationMs` |
| `agent.compaction` | 上下文被压缩 | `compacted`, `estimatedInputTokens` |
| `plugin.installed` | 安装或版本替换完成 | `pluginId`, `version`, `installedAt`, `previousVersion`（首次安装为 null） |
| `plugin.enabled` | 启用生效后 | `pluginId`, `version` |
| `plugin.disabled` | 停用生效前，同步等待（≤ 10 秒） | `pluginId`, `version` |
| `plugin.uninstalled` | 卸载生效前，安装与数据目录仍可访问，同步等待（≤ 10 秒） | `pluginId`, `version` |
| `backup.export.before` | 完整备份写入归档前（需 `backup` 且已授权） | `dir`（暂存目录的 `data://` 路径，插件把要随备份导出的文件写进去） |
| `backup.import.finished` | 还原成功后（需 `backup` 且已授权，且该插件区段非空） | `dir`（暂存目录的 `data://` 路径）、`files`（文件数）、`stats` |
| `app.foreground.changed` | App 前后台状态变化 | `isForeground` |
| `workspace.changed` | 当前工作区切换 | `previousWorkspaceKey`, `workspaceKey`, `backendId`（无工作区为 null） |
| `chat.session.created` | 新会话创建 | `sessionId`, `source`（`user` / `plugin` / `subagent`） |
| `chat.session.selected` | 当前会话切换 | `sessionId`, `sessionSource`（外部另带 `pluginId`, `sourceKey`） |
| `chat.session.deleted` | 会话删除成功 | `sessionId`, `sessionSource`（外部另带 `pluginId`, `sourceKey`） |
| `chat.session.rewound` | 会话回滚到某条消息 | `sessionId`, `messageId`, `option`（`code` / `conversation` / `both`）, `sessionSource`（外部另带 `pluginId`, `sourceKey`） |
| `chat.model.changed` | 当前模型变化 | `sessionId`, `providerId`, `model`, `previousProviderId`, `previousModel`（可为 null）, `sessionSource`（外部另带 `pluginId`, `sourceKey`） |
| `chat.mode.changed` | 当前对话模式变化 | `sessionId`, `mode`, `previousMode`, `source`（`user` / `agent` / `goal`）, `sessionSource`（外部另带 `pluginId`, `sourceKey`） |
| `chat.reasoning_effort.changed` | 当前推理强度变化 | `sessionId`, `previousEffort`（可为 null）, `effort`, `sessionSource`（外部另带 `pluginId`, `sourceKey`） |
| `chat.messages.changed` | 消息落库或外部工作流回合结束（80ms 合并） | `sessionId` |
| `chat.message.edited` | 消息正文被编辑 | `sessionId`, `messageId`, `sessionSource`（外部另带 `content`, `pluginId`, `sourceKey`） |
| `chat.messages.deleted` | 消息被删除（含连带后续消息） | `sessionId`, `messageIds`, `sessionSource`（外部另带 `pluginId`, `sourceKey`） |
| `chat.approval.changed` | 审批状态变化 | `sessionId`, `requestId`, `kind`（`tool` / `plan` / `question`）, `status`（`pending` / `resolved` / `cancelled`） |
| `provider.model.added` | 插件提供商新增模型（仅所属插件自身） | `providerId`, `model`, `source`（固定 `user`） |
| `provider.model.removed` | 插件提供商移除模型（仅所属插件自身） | `providerId`, `model`, `source`（固定 `user`） |

同时运行的 hook RPC 上限 8；同一 hook 连续失败 3 次后熔断 60 秒。

> 以上载荷与宿主实际派发一致，上表的 `source` / `kind` / `status` 枚举均已接通。

### transform（4 个，必须显式 `mode: "transform"`）

宿主在拦截点等待结果；多个 hook 按顺序串行，每个拿到前一个改写后的值；返回格式错误、超时或异常时保持原值继续。

| 事件 | 载荷 | 可返回 | 超时 |
| --- | --- | --- | --- |
| `agent.tool.before` | `callId`, `toolName`, `arguments` | `{ decision: "allow" \| "deny", reason?, arguments?, delegate?: { handler } }` | 单个 10 秒，总计 20 秒 |
| `agent.tool.after` | `callId`, `toolName`, `status: "success"`, `data` | `{ data }` | 单个 10 秒，总计 20 秒 |
| `agent.http.before` | `url`, `method`, `headers`, `body` | `{ url?, headers?, body? }` | 单个 3 秒，总计 5 秒 |
| `chat.message.display` | `sessionId`, `messageId`, `text` | `{ replacements: [{ token, text }] }`（最大 32 KiB，仅替换本插件命名空间内的 <code v-pre>{{AICODE_REDACT:&lt;pluginId&gt;:…}}</code> 占位符），仅改变 UI 展示，不改消息原文 | 单个 2 秒，合计 3 秒 |

- `agent.tool.before` 返回 `deny` 阻止执行；返回 `arguments` 改写参数（改写后重新走完整权限判断）；`delegate` 选择由插件代为执行（见下节）。`reason` ≤ 500 字符。
- `agent.http.before` 每次实际发送都触发（重试、换 Key 可能重复），插件应保持幂等。敏感请求头在载荷里只以占位符 <code v-pre>{{Token}}</code> 出现；插件原样回传占位符且 URL 仍指向原 origin 时，宿主才恢复真实值。返回的 `url` ≤ 4096、`headers` ≤ 64 项且单值 ≤ 8192、`body` ≤ 4 MiB。
- `chat.message.display` 的展示文本有长度上限与替换数量上限；超限或格式错误时回退原文，且不会写回数据库。
- 返回 JSON 整体 ≤ 256 KiB，只接受白名单字段。

### review（1 个，必须 `mode: "review"`）

| 事件 | 载荷 | 可返回 | 超时 |
| --- | --- | --- | --- |
| `agent.permission.review` | `callId`, `toolName`, `arguments`, `appForeground` | `{ decision: "allow" \| "deny" \| "pass", reason? }` | 5 分钟 |

只在宿主判定需要使用者确认（ASK）后、弹窗前运行；按插件顺序逐个询问，`allow` / `deny` 立即生效，`pass` 交给下一个，全部 `pass` 则回到 UI 确认。插件**不能审核自己提供的工具**。

> `chat.message.display` 需在插件详情显式授权，默认关闭；同版本重装后授权失效。
