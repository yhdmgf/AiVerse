---
description: "Plugin agent workflows (contributes.workflows): workflow.invoke protocol, startTurn fields, streaming events, attachments, cancellation, compaction and title generation."
---

# Plugin Agent Workflows

A plugin can provide its own agent workflow: once registered, it appears in the workflow registry, and when a user/session binds `workflowId` to `<pluginId>:<localId>`, turns are driven by the plugin process.

## Registration and lifecycle

- On enable, `PluginWorkflowRegistrar` registers each `workflows[]` item in `AgentWorkflowRegistry` with descriptor `id = <pluginId>:<localId>`, `displayName = title.resolve("zh")`, `pluginId` and its `capabilities`.
- The registry always keeps the built-in `builtin:stateful-agent`; `AgentRunManager` resolves by session `workflowId` and falls back to the built-in workflow if the session is unbound or the plugin is disabled. An empty `workflowId` never selects a plugin workflow.
- Disabling/uninstalling or removing the workflow declaration unregisters it and revokes all of the plugin's attachment handles (deleting the cache directory).
- A non-empty `workflows` requires `runtime`.

## Session binding and execution

- The chat header subtitle shows the plugin workflow bound to the current session. When the registry contains more than one workflow, tapping the subtitle opens a menu to switch between the built-in and registered plugin workflows. Selecting the built-in workflow clears the session `workflowId`; selecting a plugin workflow stores `<pluginId>:<localId>`. With only one workflow the menu is not expandable.
- Local session bindings are written to the host session record. External plugin sessions may bind only a registered workflow declared by their own plugin; unknown or cross-plugin workflow ids are rejected and the previous selection stays. The `workflowId` field in an external session summary follows the same ownership check.
- When a local session binds a plugin workflow, the host agent runner executes turns through the registered `AgentWorkflow`; invalid bindings or a disabled plugin fall back to the built-in workflow.
- When an external session binds a valid plugin workflow, sending a message is executed by the host workflow instead of the plugin session `sendMessage` / remote-provider stream: the host converts the loaded external history into `recentMessages`, passes the session mode, and projects streaming events onto the external-session overlay. User prompts, assistant messages and tool messages from the turn are persisted by `sourceKey` + `sessionId` into the host overlay store (JSON files under the app-private `filesDir/plugin-workflow-messages`), reloaded when opening the session, and merged with the plugin page replay by message id or same role + same content (persisted-only user prompts are inserted back before their assistant reply by timestamp); one `chat.messages.changed` is emitted after the turn is persisted. Deleting the external session (`deleteSession` or `host.sessions.remove`) or uninstalling the plugin cleans up the corresponding overlay messages.
- An external session may declare `mode` in its summary (`BUILD` / `PLAN` / `AUTO` / `EXPERT`, trimmed and case-insensitive; absent or invalid defaults to `BUILD`). Switching mode in chat updates the active session summary, so `chat.mode.changed` carries the real `previousMode` instead of always falling back to `BUILD`.

### Attachment admission

- When the bound workflow declares `capabilities.attachments: true`, attachment selection and sending are allowed; the workflow turn packs regular files and images into `inputAttachments` / `inputImages`, passes attachment descriptors in `startTurn`, and reads them in chunks via `host.workflows.readAttachment`.
- When the bound workflow does not enable `attachments` (`false` or absent), both local and external session attachment pickers and send entry points reject attachments: adding an attachment fails with a "workflow does not support attachments; draft kept" toast, sending with attachments is refused, and the input draft plus pending attachments are preserved.
- The built-in workflow is not subject to plugin workflow attachment admission; sessions without a bound plugin workflow keep the existing attachment pipeline.

## Process protocol

The host sends a JSON-RPC request:

```json
{
  "jsonrpc": "2.0",
  "id": "1",
  "method": "workflow.invoke",
  "params": { "handler": "workflow.start", "args": { "...": "see below" } }
}
```

> SDK 0.3.0 already accepts `workflow.invoke`; the host prefers a binary IPC stream for `startTurn` (30-minute timeout), falling back to NDJSON event bus (300 seconds).

### `handlers.startTurn`

`args` fields:

| Field | Meaning |
|---|---|
| `sessionId` | Current session id (may be empty) |
| `turnId` | UUID for this turn; events and attachments use it |
| `userRequest` | User input text |
| `mode` | Current mode in lowercase: `build` / `plan` / `auto` / `expert` |
| `workspacePath` | Current workspace root (may be empty) |
| `providerId?` / `model?` | Selected provider / model for the session (present only if non-empty) |
| `reasoningEffort?` | Session reasoning effort (present only if non-empty) |
| `workflowState?` | Last persisted state; parsed into a structured value if it looks like JSON object/array, otherwise a string |
| `recentMessages` | Most recent history, at most **20** items from the tail; each item's `content` / `reasoning` is truncated to 4,000 chars, serialized tool args to 4,000 chars with `argumentsTruncated: true` |
| `attachments?` | Present only when `capabilities.attachments: true` and this turn has user attachments (regular files + images): `[{ id, name, mimeType, size, isImage }]` |
| `availableTools` | Tool names available in this turn |

`recentMessages` entry shape:

```json
{ "id": "m1", "role": "user", "content": "..." }
{ "id": "m2", "role": "assistant", "content": "...", "reasoning": "...", "toolCalls": [{ "id": "c1", "name": "read_file", "arguments": { "path": "a.ts" } }] }
{ "id": "m3", "role": "tool", "toolName": "read_file", "toolCallId": "c1", "content": "..." }
```

Return forms:

- `{ "events": [ ... ] }`: replay events in order.
- A single event object containing `type`: treated as one event.
- `{ "content": "..." }` or `{ "text": "..." }`: adds an assistant text event when no terminal event was sent.
- `{ "workflowState": ... }`: host emits `WorkflowStateChanged` to persist it (JSON string or raw value).
- If the whole run sends no terminal event (`turn.completed` / `turn.failed`, etc.), the host emits `Completed` automatically.
- A generator's return value is processed as the result above only on the NDJSON fallback path; on the binary stream path put state into yielded events.

`startTurn` timeout is **30 minutes** on binary streaming and **300 seconds** on NDJSON event fallback; yield/push events promptly instead of waiting until return.

### Streaming events: binary stream or `plugin.event`

**Preferred with the SDK**: write `workflow.invoke` handlers as async generators; each `yield` is a workflow event object (`{type: "assistant.delta", ...}`):

```ts
import { definePlugin } from "@jieapi/plugin-sdk";

definePlugin({
  handlers: {
    "workflow.start": async function* (args) {
      yield { type: "assistant.delta", text: "Hello" };
      yield { type: "turn.completed", workflowState: { step: 1 } };
      return { ok: true }; // ignored by the host on the binary stream path
    },
    "workflow.cancel": async () => ({ ok: true })
  }
});
```

- When binary IPC is available, the SDK sends each yielded item as `STREAM_DATA` meta; the host's `openWorkflowStream` parses each chunk as an event. The iterator return value goes to `STREAM_END.meta.result`, but the host currently **does not consume it** — terminal events and `workflowState` must be yielded explicitly.
- Under NDJSON fallback the SDK calls `emitWorkflowEvent(turnId, item)` (a `workflow.event` notification in `plugin.event`) for each item, and the iterator return value becomes the JSON-RPC `result` by normal result rules.
- Non-generator handlers may call `emitWorkflowEvent(args.turnId, event)` or `emit("workflow.event", { turnId, type, ... })`; the host routes by `turnId`.

Notification shape:

```json
{"jsonrpc":"2.0","method":"plugin.event","params":{"name":"workflow.event","payload":{"turnId":"<turnId>","type":"assistant.delta","text":"Hello"}}}
```

`method: "workflow.event"` with `params` directly carrying `turnId` and `type` is also accepted.

| `type` | Key fields | Host mapping |
|---|---|---|
| `assistant.delta` | `text` or `delta` (incremental), or `accumulated` (cumulative); `messageId?` | Streaming assistant text |
| `reasoning.delta` | same as above | Streaming reasoning text |
| `assistant.message` | `content?`, `reasoning?`, `signature?`, `toolCalls?: [{id,name,arguments?}]`, `inputTokens?` / `outputTokens?` / `cachedInputTokens?`, `usage?: {input,output,cachedInput}`, `messageId?`, `workflowState?`, `thinkingBlocksJson?` | Complete assistant message; resets turn buffers/tool progress; persists `workflowState` if present |
| `tool.preparing` | `toolName` | Tool preparing (SDK type says `callId`, host reads only `toolName`) |
| `tool.started` | `callId` or `id`, `toolName`, `argsPreview?` (or `arguments` serialized, ≤ 500 chars) | Tool started |
| `tool.progress` | `callId` or `id`, `toolName?`, `chunk` / `text` or `accumulated` | Tool progress text (accumulated by `callId`) |
| `tool.finished` / `tool.completed` | `callId` or `id`, `toolName?`, `status?`, `isError?`, `error?`, `result?`, `argsPreview?` | Tool finished; `status: "error"` or `isError: true` marks failure; non-string `result` becomes JSON text |
| `retrying` | `attempt` (default 1), `maxRetries` (default 1), `statusCode?`, `kind?` / `code?` | Retry hint; `kind` maps `rate_limit` / `server_overloaded` / `server_error` / `timeout` / `connection_refused` / `dns_failed` / `connection_reset` / `ssl_error` / `network`, or inferred from 429 / 503 / ≥500 |
| `keySwitched` | `newIndex` or `index` (default 1), `total` (default 1) | Key switch hint |
| `contextUsage` | `inputTokens`, `inputBudget` or `contextLimit`, `estimated?` | Context usage |
| `compaction.started` | `estimatedTokens?` | Compaction started |
| `compaction.finished` | optional `workflowState?` | Compaction finished |
| `compaction.failed` | `message` or `reason` | Compaction failed |
| `modeChanged` | `mode` (`build` / `plan` / `auto` / `expert`, case-insensitive) | Mode change |
| `turn.failed` / `workflow.failed` / `failed` / `error` | `error` or `message`, `code?` | Terminal failure (default code from `code`) |
| `turn.completed` / `workflow.completed` / `completed` | optional `workflowState?` | Terminal completion (persists `workflowState` first) |
| `turn.cancelled` / `workflow.cancelled` | `reason?` | Terminal failure with code `CANCELLED` |

- `workflowState` in `assistant.message` / `compaction.finished` / terminal events / `startTurn` return causes `WorkflowStateChanged` to persist it.
- Unknown `type` or events missing required fields (e.g. `tool.started` without `callId` / `toolName`) are ignored.

### `handlers.cancelTurn`

When the user cancels the turn, the host calls `cancelTurn` with a non-cancellable context and **10-second** timeout over normal `workflow.invoke` JSON-RPC:

```json
{ "sessionId": "...", "turnId": "...", "reason": "cancelled" }
```

### `handlers.compact` and `handlers.generateTitle`

- `compact` (optional, when `capabilities.compaction: true`): args `{ sessionId }`, returns `{ compacted?: boolean, workflowState? }`; without the handler the host treats compaction as unsupported (`false`).
- `generateTitle` (optional, when `capabilities.titleGeneration: true`): args `{ sessionId, request }`, returns `{ title: string }`; without the handler returns `null`.
- Both fail softly: treated as not compacted / no title.

## Capability effects

- `streaming`, `tools`, `compaction`, `titleGeneration`, `attachments` become `WorkflowCapabilities`.
- With `attachments: true` the host stages this turn's user attachments and passes descriptors: it **now collects both `context.inputAttachments` (regular files) and `context.inputImages` (images)**, deduplicating images pointing to the same path. Regular files have `isImage: false`; images `isImage: true`. Nothing is staged when the capability is off.
- Staging limits (`PluginWorkflowAttachmentRegistry`): max **8** files per turn, ≤ **16 MiB** per file, ≤ **32 MiB** total per turn, max **16** open turns concurrently. Files live under app `cacheDir/plugin-workflow-attachments/<turnId>/` and are deleted when the turn ends/cancels or the plugin is disabled. Error codes: `ATTACHMENT_TOO_MANY`, `ATTACHMENT_TOO_LARGE`, `ATTACHMENT_EMPTY`, `ATTACHMENT_BUSY`, `ATTACHMENT_IO_ERROR`, `ATTACHMENT_EXPIRED`.

### `host.workflows.readAttachment` (process side)

Use `hostCall("host.workflows.readAttachment", { attachmentId, turnId, offset?, maxBytes? })` or SDK `workflows.readAttachment(attachmentId, turnId, options?)` to read staged attachments in chunks (both regular files and images):

| Item | Meaning |
|---|---|
| `attachmentId` | The descriptor `id`; unknown / other plugin / mismatched turn / ended turn / disabled plugin → `ATTACHMENT_EXPIRED` |
| `turnId` | Current turn id |
| `offset` | Default 0; negative or beyond file size → `PARAM_INVALID` |
| `maxBytes` | Default 256 KiB, clamped to 1 B–256 KiB |
| Return | `{ data: Base64, offset, size, eof, name, mimeType }` |

- Readable only while `startTurn` is synchronously returning or the turn is still running; once the turn ends (including right after returning a result), handles expire.
- This is a regular `host.*` call: it rides IPC when available, otherwise NDJSON.

## Minimal workflow handler (without SDK)

```js
const readline = require("node:readline");
const send = (m) => process.stdout.write(JSON.stringify(m) + "\n");

readline.createInterface({ input: process.stdin }).on("line", (line) => {
  const msg = JSON.parse(line);
  if (msg.method !== "workflow.invoke") return; // host.* responses need separate handling
  const { handler, args } = msg.params;
  if (handler === "workflow.start") {
    send({ jsonrpc: "2.0", method: "plugin.event", params: { name: "workflow.event", payload: { turnId: args.turnId, type: "assistant.delta", text: "Working..." } } });
    send({ jsonrpc: "2.0", id: msg.id, result: { content: "Done", workflowState: { last: args.turnId } } });
  } else if (handler === "workflow.cancel") {
    send({ jsonrpc: "2.0", id: msg.id, result: { ok: true } });
  }
});
```
