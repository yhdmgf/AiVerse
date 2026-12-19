---
description: "AiVerse 文档「运行时进程协议与委托执行」：宿主与进程之间通过 stdin / stdout 单行 JSON-RPC 2.0 通信，一行一条："
---

# 运行时进程协议与委托执行

## runtime：进程协议

### 启动与环境

- 进程在**当前激活的 Linux 容器**里运行（远程 SSH 模式下仍在手机端容器），工作目录是插件安装目录在容器内的映射 `/root/.aiverse/plugins/<id>/`，因此可以直接读包内文件、`node_modules` 或 `.venv`；
- 容器未初始化时进程无法启动，所有经进程的调用返回 `PLUGIN_RUNTIME_UNAVAILABLE`；
- 启动时注入环境变量：`AICODE_PLUGIN_ID`、`AICODE_PLUGIN_VERSION`、`AICODE_DATA_DIR`（插件数据目录的容器路径）、`AICODE_WORKSPACE`（当前工作区根）；
- 默认命令 `node <entry>` / `python3 <entry>`，可用 `runtime.command` 覆盖；
- 非常驻进程空闲 10 分钟后回收；调用超时时，非常驻进程会被关闭，下次调用重启；常驻进程只在停用、卸载、版本替换或 App 退出时关闭。

### 消息格式

宿主与进程之间通过 **stdin / stdout 单行 JSON-RPC 2.0** 通信，一行一条：

```text
宿主 → 插件：{"jsonrpc":"2.0","id":"...","method":"tool.invoke","params":{"handler":"tools.echo","args":{...}}}
插件 → 宿主：{"jsonrpc":"2.0","id":"...","result":{...}}
插件 → 宿主：{"jsonrpc":"2.0","id":"host-1","method":"host.fs.read","params":{"path":"data://notes.md"}}
宿主 → 插件：{"jsonrpc":"2.0","id":"host-1","result":{...}}
插件 → 宿主：{"jsonrpc":"2.0","method":"plugin.event","params":{"name":"...","payload":...}}   （通知，无 id）
```

宿主会向插件下发五种 `method`，都按 `params.handler` 路由到进程的 handlers 表：

| method | 触发 | `params.args` |
| --- | --- | --- |
| `tool.invoke` | AI 调用工具；槽位动作；会话源 handler；浮层消息；tip 按钮回调；委托执行 | 工具参数 / 入口上下文 / 会话源请求 / `{overlayId, payload}` / 委托操作 |
| `hook.invoke` | 事件派发 | 事件载荷 |
| `ui.invoke` | 槽位动作入口、会话源 handler、`sessionSource.follow` / `unfollow` | 见各节 |
| `backend.invoke` | 插件执行后端 `executionBackends` 的文件、命令、终端与工作区 handler | 后端调用参数（如 `backendId`、`path`、`command` 等） |
| `workflow.invoke` | 插件工作流 `workflows` 的 `startTurn` / `cancelTurn` / `compact` / `generateTitle` | 轮次上下文、会话请求或取消原因 |

> **SDK 0.2.0 限制**：`@jieapi/plugin-sdk` 0.2.0 的 `definePlugin()` 内置分流只放行 `tool.invoke` / `hook.invoke` / `ui.invoke`，收到 `backend.invoke` / `workflow.invoke` 会回 `METHOD_UNKNOWN`。编写执行后端或工作流插件时，目前需要像下面「最小 runtime」一样自行读取 stdin JSON-RPC 并按 `params.handler` 分发，等待后续 SDK 版本支持。

handler 返回值序列化为 `result`；返回 `undefined` 时宿主收到 `null`；抛错转成 `error`。进程写到 stderr 的内容会转入应用日志；handler 还可返回 `logs` 数组（≤ 50 行、单行 500 字符）主动写日志。

插件主动发出的通知只有 `plugin.event` 会被处理（转发给同插件已打开的页面），其它通知被忽略。

### 最小 runtime（纯 Node，无 SDK）

```js
const readline = require('readline');
const send = (msg) => process.stdout.write(JSON.stringify(msg) + '\n');

const handlers = {
  'tools.echo': async (args) => ({ message: `Hello, ${args.name || 'world'}!` }),
  'actions.sync': async () => ({ message: '已同步' })
};

readline.createInterface({ input: process.stdin }).on('line', (line) => {
  let msg; try { msg = JSON.parse(line); } catch { return; }
  if (!msg || typeof msg.method !== 'string' || msg.id == null) return;
  const handler = handlers[msg.params?.handler];
  if (!handler) return send({ jsonrpc: '2.0', id: msg.id, error: { code: 'HANDLER_NOT_FOUND', message: msg.params?.handler } });
  Promise.resolve().then(() => handler(msg.params.args || {})).then(
    (result) => send({ jsonrpc: '2.0', id: msg.id, result: result ?? null }),
    (err) => send({ jsonrpc: '2.0', id: msg.id, error: { code: err.code || 'PLUGIN_ERROR', message: String(err.message || err) } })
  );
});
```

### 委托执行的 handler 协议（非 SDK）

被委托执行工具的 handler 会收到 `operation` 为 `start` / `next` / `cancel` 的请求，响应格式见[委托工具执行](./runtime#委托工具执行)。

## 委托工具执行

`agent.tool.before` 返回 `delegate: { handler: "tools.remote" }` 可把这次工具调用交给插件执行。before handler 只选择执行方，不应在这里执行；宿主收齐最终参数并重新完成权限与模式检查后，才以 `tool.invoke` 调用该 handler，受原工具相同的权限边界约束，不扩大 PLAN / DENY 的权限。首个合法委托固定归属其插件、版本与 handler，后续 hook 仍可改参数或拒绝，但不能抢占执行方。委托保留原工具卡片、进度与 started / finished 通知，不创建本地文件修改检查点。

执行 handler 收到的 `args`：

| `operation` | 字段 |
| --- | --- |
| `start` | `executionId`, `runId`, `callId`, `toolName`, `arguments`（最终参数） |
| `next` | `executionId`, `runId`, `callId`, `toolName` |
| `cancel` | 同 `next` |

响应必须回传相同 `executionId`，`type` 取：

```json
{ "executionId": "...", "type": "progress", "chunk": "读取中…" }
{ "executionId": "...", "type": "pending" }
{ "executionId": "...", "type": "completed", "data": { ... } }
{ "executionId": "...", "type": "error", "message": "..." }
```

约束：`next` 长轮询约 25 秒，单次 RPC 上限 35 秒；同一 `executionId` 不得重复启动或并发读取；单条进度 ≤ 64 Ki 字符；宿主总执行上限 30 分钟，异常或取消后最多等 2 秒发 `cancel`；完成后的执行标识在进程内保留 31 分钟用于拒绝重复启动。插件停用、更新、执行错误、超时或取消都不会回退到本地工具。

使用 SDK 的 `toolDelegate` 包装：异步生成器 `yield` 进度文本，`return` 最终 JSON，抛异常表示失败；需要取消的网络请求或子进程应监听 `signal`。

```ts
import { definePlugin, toolDelegate } from '@jieapi/plugin-sdk';

definePlugin({ handlers: {
  'hooks.route': (p) => p.toolName === 'readFile' ? { delegate: { handler: 'tools.remote' } } : {},
  'tools.remote': toolDelegate(async function* ({ arguments: args, signal }) {
    yield 'Reading remote file';
    const response = await fetch(String(args.path), { signal });
    if (!response.ok) throw new Error(`Read failed: ${response.status}`);
    return { content: await response.text() };
  })
} });
```
