---
description: "AiVerse Docs — Runtime Process Protocol & Delegated Execution: Host and process talk over single-line JSON-RPC 2.0 on stdin / stdout, one message per line:"
---

# Runtime Process Protocol & Delegated Execution

## runtime: the process protocol

### Launch and environment

- The process runs in the **currently active Linux container** (in remote SSH mode it still runs in the on-device container), with the working directory set to the container mapping of the plugin install directory `/root/.aiverse/plugins/<id>/`, so package files, `node_modules` or `.venv` can be used directly;
- If the container is not initialized the process cannot start and every process-backed call returns `PLUGIN_RUNTIME_UNAVAILABLE`;
- Environment variables injected at launch: `AICODE_PLUGIN_ID`, `AICODE_PLUGIN_VERSION`, `AICODE_DATA_DIR` (container path of the plugin data directory), `AICODE_WORKSPACE` (current workspace root);
- Default commands are `node <entry>` / `python3 <entry>`; override with `runtime.command`;
- Non-resident processes are recycled after 10 idle minutes; on a call timeout a non-resident process is closed and restarted on the next call; resident processes are closed only on disable, uninstall, version replacement or app exit.

### Message format

Host and process talk over **single-line JSON-RPC 2.0 on stdin / stdout**, one message per line:

```text
host → plugin: {"jsonrpc":"2.0","id":"...","method":"tool.invoke","params":{"handler":"tools.echo","args":{...}}}
plugin → host: {"jsonrpc":"2.0","id":"...","result":{...}}
plugin → host: {"jsonrpc":"2.0","id":"host-1","method":"host.fs.read","params":{"path":"data://notes.md"}}
host → plugin: {"jsonrpc":"2.0","id":"host-1","result":{...}}
plugin → host: {"jsonrpc":"2.0","method":"plugin.event","params":{"name":"...","payload":...}}   (notification, no id)
```

The host sends five `method` values to the plugin, all routed by `params.handler` into the process handlers table:

| method | Triggered by | `params.args` |
| --- | --- | --- |
| `tool.invoke` | AI tool calls; slot actions; session-source handlers; overlay messages; tip button callbacks; delegated execution | tool arguments / entry context / session-source request / `{overlayId, payload}` / delegation operation |
| `hook.invoke` | event dispatch | event payload |
| `ui.invoke` | slot action entries, session-source handlers, `sessionSource.follow` / `unfollow` | see each section |
| `backend.invoke` | plugin execution backend `executionBackends` handlers for files, commands, terminals and workspaces | backend arguments (for example `backendId`, `path`, `command`) |
| `workflow.invoke` | plugin workflow `workflows` handlers `startTurn` / `cancelTurn` / `compact` / `generateTitle` | turn context, session request or cancellation reason |

> **SDK 0.2.0 limitation**: `definePlugin()` in `@jieapi/plugin-sdk` 0.2.0 only dispatches `tool.invoke` / `hook.invoke` / `ui.invoke`; it replies `METHOD_UNKNOWN` to `backend.invoke` / `workflow.invoke`. Plugin authors building execution backends or workflows must currently read stdin JSON-RPC directly and dispatch by `params.handler` (see the minimal runtime below) until a later SDK version supports it.

The handler's return value is serialized as `result`; returning `undefined` yields `null` on the host side; a thrown error becomes `error`. Anything the process writes to stderr is forwarded to the app log; a handler may also return a `logs` array (≤ 50 lines, 500 characters each) to write log lines explicitly.

Of the notifications a plugin can send, only `plugin.event` is handled (forwarded to the plugin's open pages); others are ignored.

### Minimal runtime (plain Node, no SDK)

```js
const readline = require('readline');
const send = (msg) => process.stdout.write(JSON.stringify(msg) + '\n');

const handlers = {
  'tools.echo': async (args) => ({ message: `Hello, ${args.name || 'world'}!` }),
  'actions.sync': async () => ({ message: 'Synced' })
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

### Delegation handler protocol (no SDK)

A handler that executes delegated tools receives requests whose `operation` is `start` / `next` / `cancel`; response format: [Delegated tool execution](./runtime#delegated-tool-execution).

## Delegated tool execution

Returning `delegate: { handler: "tools.remote" }` from `agent.tool.before` lets the plugin execute that tool call itself. The before handler only chooses the executor and must not run the tool; the host collects the final arguments, re-runs the permission and mode checks, and only then calls that handler with `tool.invoke`, bounded by the original tool's permission scope — PLAN / DENY are never widened. The first valid delegation is bound to its plugin, version and handler; later hooks may still rewrite arguments or deny but cannot take over execution. Delegation preserves the original tool card, progress and started / finished notifications, and creates no local file-modification checkpoint.

The executing handler receives:

| `operation` | Fields |
| --- | --- |
| `start` | `executionId`, `runId`, `callId`, `toolName`, `arguments` (final) |
| `next` | `executionId`, `runId`, `callId`, `toolName` |
| `cancel` | same as `next` |

Responses must echo the same `executionId`, with `type`:

```json
{ "executionId": "...", "type": "progress", "chunk": "Reading…" }
{ "executionId": "...", "type": "pending" }
{ "executionId": "...", "type": "completed", "data": { ... } }
{ "executionId": "...", "type": "error", "message": "..." }
```

Constraints: `next` long-polls for about 25 seconds with a 35-second per-RPC cap; the same `executionId` must not be started twice or read concurrently; a progress chunk is ≤ 64 Ki characters; the host's overall cap is 30 minutes, and after an exception or cancellation it waits at most 2 seconds before sending `cancel`; a finished execution id is retained in-process for 31 minutes to reject duplicate starts. Plugin disable, update, execution error, timeout or cancellation never falls back to the local tool.

With the SDK, wrap the handler in `toolDelegate`: an async generator that `yield`s progress text, `return`s the final JSON and throws on failure; cancellable network requests or subprocesses should observe `signal`.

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
