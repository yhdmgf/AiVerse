---
description: "AiVerse Docs — AI Tools and Plugin Runtime: AI tools let the model call a plugin's own code, and the same runtime answers hooks and page calls. Register h…"
---

# AI Tools and Plugin Runtime

AI tools let the model call a plugin's own code, and the same runtime answers hooks and page calls. Register handlers with TypeScript and the SDK; the source style is in [runtime and SDK](/en/advanced/plugin/source-build#runtime-and-sdk). This page covers tool behavior, host interfaces and the wire protocol.

## Declaring tools

Declare `handler` and `inputSchema` under `contributes.tools` and provide a `runtime`; field syntax is in [tool manifest](/en/advanced/plugin/manifest#tools).

`inputSchema` points at a packaged JSON file such as `schemas/echo.input.json`:

```json
{
  "type": "object",
  "properties": {
    "text": {"type": "string", "description": "Text to echo back"}
  },
  "required": ["text"]
}
```

`handler` is a key in the entry script's handler table. The hosted tool name is generated as:

```text
plugin__<sanitized plugin id>__<sanitized tool id>
```

For example `echo` of `demo.hello` appears as `plugin__demo_hello__echo`. Dots and other illegal characters become underscores, and plugins may never shadow built-in tool names.

The first call shows a tool authorization prompt; in PLAN mode plugin tools are treated like external tools. Every call re-evaluates the permission policy and is never waved through because of an earlier approval.

## Runtime entry

`runtime` supports:

| Type | Launch command | Entry suffix |
| --- | --- | --- |
| `javascript` | `node <entry>` | `.js`, `.mjs`, `.cjs` |
| `python` | `python3 <entry>` | `.py` |

`command` overrides the launch command; an array goes straight to `execve` without a shell. Entry files are capped at 2 MiB and the working directory is the plugin's own install directory.

`resident: true` keeps the process out of the 10-minute idle reclamation. Disabling, uninstalling, replacing the version or ending the app process still shuts it down. Resident processes hold memory and container resources continuously, so enable this only for genuine long-running services.

A single tool call times out after 120 seconds. A timeout or process failure ends that call with a tool error; a resident process is not killed just because one call timed out.

## Process protocol

The TypeScript SDK handles messaging; with other languages or a hand-rolled protocol, both sides read and write JSON line by line, one message per line, never spanning lines.

Host to plugin:

| Method | Parameters | Notes |
| --- | --- | --- |
| `tool.invoke` | `{handler, args}` | Runs an AI plugin tool and delegated execution |
| `hook.invoke` | `{handler, args}` | Runs a lifecycle hook |
| `ui.invoke` | `{handler, args}` | Slot actions, page `aicode.invoke`, legacy `sessionSources` handlers, overlay `overlay.message`, tip button callbacks; editor actions may return `edits`; action entries may also return an Adaptive Card |
| `dashboard.invoke` | `{handler, args}` | Renders `contributes.dashboards` panels and handles their `submit` callbacks, see [custom dashboards](/en/advanced/dashboard-cards#plugin-dashboards) |
| `backend.invoke` | `{handler, args}` | Runs execution-backend handlers (`executionBackends`) |
| `workflow.invoke` | `{handler, args}` | Runs workflow handlers (`workflows`) |
| `sessions.invoke` | `{handler, args}` | Runs modern external-session handlers (`sessions`) |

The plugin replies with `result` or `error` under the same `id`:

```json
{"jsonrpc":"2.0","id":1,"result":{"text":"hello"}}
{"jsonrpc":"2.0","id":2,"error":{"code":"PLUGIN_ERROR","message":"something failed"}}
```

Processes call the host with `host.*` requests; the SDK's `hostCall` generates the `id` and matches the response. A hand-rolled protocol must distinguish responses from notifications.

Page events use the SDK `emit`, see [plugin events](/en/advanced/plugin/ui-components#plugin-events). A hand-rolled runtime writes a notification line without `id`:

```json
{"jsonrpc":"2.0","method":"plugin.event","params":{"name":"records.changed","payload":{"count":4}}}
```

## host API details

Processes always call `hostCall('host.<method>', {params})`; some page bridge methods take positional arguments, so their call shapes do not transfer directly.

Method names and parameters are typed in the SDK (`HostMethodMap` in `@jieapi/plugin-sdk`): without an explicit generic, method names autocomplete and typos fail at compile time while parameters and return values are inferred. You may still write `hostCall<T>('host.<method>', {params})` to pin the return type, but that form checks only field names and types, not whether the fields belong to that method, so prefer inference.

A hand-rolled protocol must use names the host actually supports; unknown names return `METHOD_UNKNOWN` at runtime. The tables below match the SDK declarations one to one.

### Deprecation and migration

Before removing a `host.*` method the host marks it deprecated: plugins still compile and calls still work, but editors strike the call through and hovering shows the replacement plus the version slated for removal (such as `1.4.0`). Migrate as soon as you see it, because the host only deletes the branch in a later version, after which calls return `METHOD_UNKNOWN`.

`engines.pluginApi` does not rise with each deprecated method — rejecting plugins over one or two deprecated methods would also reject plugins using only unaffected APIs — so deprecation works per method rather than through a global version gate.

### Files

| Method | Parameters | Returns / limits |
| --- | --- | --- |
| `host.fs.read` | `{path, offset?, limit?}` | `{content, size, returned, nextOffset}`; without `limit` at most 512 KiB (else `TOO_LARGE`); with `limit` reads a byte window from large files |
| `host.fs.write` | `{path, content}` | Atomic write; content up to 1 MiB |
| `host.fs.list` | `{path}` | `{entries: [{name, isDir, size}]}`; up to 500 entries |
| `host.fs.stat` | `{path}` | `{exists, isDir, size}` |
| `host.fs.delete` | `{path}` | Deletes a file or directory |
| `host.fs.mkdir` | `{path}` | Creates a directory including parents |
| `host.fs.rename` | `{from, to}` | Moves or renames; returns `FILE_EXISTS` when the target exists |
| `host.fs.copy` | `{from, to, overwrite?}` | Copies a file or directory; `overwrite` defaults to false |
| `host.fs.append` | `{path, content}` | Appends text; at most 1 MiB total |
| `host.fs.readBinary` | `{path}` | `{base64, size}`; up to 512 KiB per call |
| `host.fs.writeBinary` | `{path, base64}` | Base64 write; up to 1 MiB decoded |

Host file paths follow the same rules as the [page file interface](/en/advanced/plugin/ui-pages#files) and accept real paths, `~` and `data://`. Processes also get `AICODE_DATA_DIR` and `AICODE_WORKSPACE` environment variables; over SSH, `host.fs.*` operates on remote paths by default while the process's own file operations stay inside the phone container. `host.fs.*`, `host.bash`, `host.terminal.run` and `host.chat.sendFile` accept an optional `channel` (`follow` default / `local` phone local / `remote` current SSH server, which requires remote mode) to override the execution channel for that call only without changing global settings; invalid values fail with `PARAM_INVALID`, and unsupported channels fail with `CHANNEL_UNAVAILABLE`. In remote mode `local` binds no local workspace and falls back to the local container HOME as the workspace root.

### Commands and terminal

| Method | Parameters | Returns / limits |
| --- | --- | --- |
| `host.bash` | `{command, timeout?, channel?}` | `{output, exitCode, truncated}`; default 30 seconds, range 1–300; command up to 4000 characters |
| `host.terminal.run` | `{command, title?, channel?}` | `{tabId, state}`; command up to 4000 characters; the tab stays bound to the channel that created it |
| `host.terminal.poll` | `{tabId, offset}` | `{output, offset, state, exitCode?, truncated}`; after the command finishes `state` becomes `finished` with the real `exitCode` (`cancelled` means interrupted by `terminal.stop`); only the latest 128 KiB is kept |
| `host.terminal.stop` | `{tabId}` | Sends Ctrl-C, closes after 2 seconds without exit |
| `host.terminal.close` | `{tabId}` | Closes the tab |
| `host.terminal.write` | `{tabId, text, appendNewline?}` | Writes input; text up to 4000 characters |
| `host.terminal.list` | none | Lists this plugin's own tabs as `{tabId, title, command, state}` |

Terminal tab ownership, visibility and lifecycle match the [page terminal interface](/en/advanced/plugin/ui-pages#commands-and-terminal).

### Sessions and messages

| Method | Parameters | Returns / limits |
| --- | --- | --- |
| `host.chat.listSessions` | `{includeSubagents?, limit?}` | `{sessions}`; current workspace only, `limit` defaults to 50 with a max of 200 |
| `host.chat.createSession` | `{title?, mode?}` | `{session}`; `mode` supports `build` / `plan` / `auto` |
| `host.chat.listMessages` | `{sessionId, limit?, before?, after?}` | `{sessionId, messages, hasMore}`; `before` / `after` are exclusive |
| `host.chat.sendMessage` | `{sessionId, text, interject?}` | `{sessionId, messageId, accepted}`; `text` must be non-empty and up to 32000 characters; starts an ordinary AI turn when idle, queues while busy, and needs a live chat page; `interject: true` delivers a user interjection into a busy session instead |
| `host.chat.listQueuedMessages` | `{sessionId}` | `{sessionId, messages: [{messageId, text, createdAt, position}]}`; inspect the pending queue |
| `host.chat.cancelMessage` | `{sessionId, messageId?}` or `{sessionId, all: true}` | `{sessionId, cancelled}`; `cancelled` is the removed count; specifying an unmatched `messageId` returns `MESSAGE_NOT_FOUND` |
| `host.chat.editMessage` | `{sessionId, messageId, text}` | `{sessionId, messageId, queued, ok}`; `text` must be non-empty and up to 32000 characters; edits a queued message (`queued: true`) or a persisted user message (`queued: false`, `MESSAGE_NOT_EDITABLE` when not editable, `MESSAGE_NOT_FOUND` when missing) |
| `host.chat.sendFile` | `{sessionId, path, name?, mimeType?, text?, channel?}` | `{sessionId, messageId, fileName, path, sizeBytes, accepted}`; reads the source file from the given channel and sends it as an attachment; a missing or non-file path returns `NOT_FOUND`, exceeding the send-file size limit returns `TOO_LARGE`, and an omitted `text` uses the host default file notice |
| `host.chat.setDraft` | `{text, sessionId?, append?, at?}` | `{sessionId?, accepted}`; writes the input box, appends when `append` is true, `at: "cursor"` inserts at the current cursor/selection, needs a live chat page |
| `host.chat.stop` | `{sessionId}` | `{sessionId, accepted}`; stops the session's AI turn |
| `host.chat.openSession` | `{sessionId}` | `{sessionId, accepted}`; switches the chat page session |
| `host.chat.getSession` | `{sessionId}` | `{session}` |
| `host.chat.renameSession` | `{sessionId, title}` | `{ok, session}`; renames, title up to 100 characters |
| `host.chat.pinSession` | `{sessionId, pinned}` | `{ok, session}`; pins or unpins |
| `host.chat.deleteSession` | `{sessionId}` | `{sessionId, accepted}`; queues the delete; needs a live chat page |
| `host.chat.getRunState` | `{sessionId}` | `{sessionId, run, queuedCount}`; `queuedCount` is the pending queue length |
| `host.chat.waitForRun` | `{sessionId, timeoutMs?}` | `{sessionId, timedOut, run}`; default 120 seconds, range 1–600 |
| `host.chat.listApprovals` | `{sessionId}` | `{sessionId, tool, question, plan}`; absent items are `null` |
| `host.chat.resolveToolApproval` | `{sessionId, requestId, choice}` | `{ok}`; `choice` accepts `once` / `allow` / `always` / `reject` / `deny` |
| `host.chat.resolveQuestion` | `{sessionId, requestId, answers}` | Answers `AskUserQuestion` |
| `host.chat.resolvePlanApproval` | `{sessionId, requestId, choice}` | `approve` / `refine` |

Session scope, message shapes, run state and approval behavior are in the [page session interface](/en/advanced/plugin/ui-pages#sessions-and-messages). Processes can wait with `host.chat.waitForRun` or the `agent.run.finished` hook; `sendMessage` only means the request was accepted and never waits for the AI. `sendMessage` / `sendFile` / `setDraft` / `stop` / `openSession` / `deleteSession` need a live chat page, otherwise `CHAT_UI_UNAVAILABLE`.

### System, secrets and network

| Method | Parameters | Returns / limits |
| --- | --- | --- |
| `host.notify` | `{title, body, key?}` | Title up to 100 characters, body up to 1000, `key` up to 64; the same `key` replaces the previous notification |
| `host.tip` | `{title?, text, action?{label, handler}}` | Title up to 80 characters, text up to 500, button label up to 24; one live tip per plugin, queue of 3 |
| `host.app.isForeground` | none | Whether any app Activity is STARTED |
| `host.clipboard.read` / `write` | `{}` / `{text}` | Clipboard text: read returns `{text}` (an empty string when empty or non-text), write returns `{ok}`; capped at 1 MiB of UTF-8 bytes |
| `host.share.text` | `{text, title?}` | Opens the system share sheet; text up to 100000 characters; non-empty `title` is used as both chooser title and subject |
| `host.ui.openUrl` | `{url}` | http/https only, up to 4096 characters |
| `host.app.info` | none | Package name, version, SDK, language, foreground state |
| `host.log` / `host.log.write` | `{level, message, tag?}` | Writes host logs; `level` must be `debug` / `info` / `warn` / `error`, body up to 2000 characters, `tag` defaults to `plugin:<pluginId>` and is capped at 64 characters |
| `host.secrets.get` / `set` / `delete` | `{key}` / `{key, value}` / `{key}` | Encrypted key-value store; `key` must match `^[A-Za-z0-9._-]{1,64}$`, values up to 64 KiB of UTF-8; `get` returns `{value}` (an empty string when missing), `set` / `delete` return `{ok}` |
| `host.secrets.list` | none | `{keys}` with key names only |
| `host.http.request` | `{url, method?, headers?, body?, timeout?}` | `{status, headers, body, truncated}`; no redirect following, no credential injection |

`host.http.request` accepts http/https only; URLs up to 4096 characters; `method` is one of `GET` / `POST` / `PUT` / `PATCH` / `DELETE` / `HEAD` (default `GET`), and `GET` / `HEAD` may not carry a `body`; `timeout` defaults to 30 seconds and accepts 1–60 seconds. At most 64 headers, with names matching `^[A-Za-z0-9-]{1,64}$`, values up to 8192 characters using visible ASCII plus tab only, and `Host` / `Content-Length` / `Connection` / `Transfer-Encoding` / `Expect` / `Upgrade` forbidden; request and response bodies up to 1 MiB each; a request without `Content-Type` is sent as `application/json`, and `POST` / `PUT` / `PATCH` without a `body` send an empty body; multi-value response headers are joined with `, `.

### Tools and MCP

| Method | Parameters | Returns / limits |
| --- | --- | --- |
| `host.tools.list` | `{includeSchema?}` | `{tools}`; up to 200 entries with descriptions up to 500 characters; `includeSchema` true adds parameter schemas |
| `host.tools.execute` | `{name, arguments, sessionId?, context?, timeoutMs?}` | Tool result; built-in / MCP tools only, suspends for approval on ASK |
| `host.tools.pending` | `{sessionId?}` | `{approval}`; `approval` is `null` with no pending request |
| `host.tools.resolve` | `{requestId, choice}` | `{ok}`; `choice` is `once` / `always` / `reject` |
| `host.mcp.status` | none | `{servers}` connection states |

### Specialized interfaces

| Interface | Reference |
| --- | --- |
| `host.model.*`: model lists, handles and streaming requests | [model handles and streaming calls](/en/advanced/plugin/model-handles#page-and-process-interfaces) |
| `host.providers.*`: register this plugin's provider and maintain its models and credentials | [maintaining models and credentials](/en/advanced/plugin/shizuku-providers#models-and-credentials-maintained-by-the-plugin) |
| `host.shizuku.exec`: Android system commands | [Shizuku](/en/advanced/plugin/shizuku-providers#shizuku) |
| `host.overlay.*`: overlay management and messages | [process interface](/en/advanced/plugin/overlay#process-interface) |

### Port forwarding

| Method | Parameters | Returns / limits |
| --- | --- | --- |
| `host.ports.forward` | `{port, localPort?, host?}`; legacy `requestedPort` / `targetHost` / `targetPort` also accepted | `{id, localPort, remoteHost, remotePort, url, direct}` plus legacy `requestedPort` / `targetHost` / `targetPort`; `port` is the target port (1–65535), `host` defaults to `127.0.0.1`, and `localPort` is a preference with the returned value authoritative |
| `host.ports.close` | `{id}`; legacy `port` / `requestedPort` also accepted | `{closed}`; only closes forwards created by this plugin |
| `host.ports.list` | none | `[{id, localPort, remoteHost, remotePort, url, direct, ...}]` |

`host.ports.forward` maps a server-side `host:port` onto `127.0.0.1:localPort` on the phone; the plugin connects to the returned `localPort` (or opens `url`) to reach the remote target. It binds `127.0.0.1` only and never exposes the LAN. Repeating `forward` for the same plugin and `host:port` reuses the existing mapping; calling `close` with `id` or plugin process exit reclaims mappings.

### External session sources

After declaring `sessionSources`, the plugin process maintains the sidebar session groups, message snapshots and deltas through these methods:

| Method | Parameters | Notes |
| --- | --- | --- |
| `host.sessionSource.setSessions` | `{sourceId, sessions}` | Replaces the source's sidebar list; the host diffs by ID |
| `host.sessionSource.setMessages` | `{sourceId, sessionId, page: {messages, hasMore?}, revision?}` | Backfills paged messages for an external session |
| `host.sessionSource.pushEvent` | `{sourceId, sessionId, type, callId?, ...}` | Pushes `message`, `turn-end`, `tool-start`, `tool-output` or `tool-end` events |
| `host.sessionSource.setLoading` | `{sourceId, loading}` | Marks whether the session source group is loading |
| `host.sessionSource.setError` | `{sourceId, error}` | Shows or clears the group error; pass `null` to clear |
| `host.sessionSource.setThinking` | `{sourceId, sessionId, visible, text?}` | Controls the waiting bubble and text |

The upstream alias `host.sessions.upsert` adds or replaces the listed sessions by `sessionId` while preserving other sessions, and `host.sessions.replaceAll` maps to full-replacement `setSessions`; `remove`, `setLoading`, `setError` and `setThinking` map to the corresponding `host.sessionSource.*` methods. `host.workspaces.*` and `host.workflows.readAttachment` are backed by the plugin execution backend and workflow attachment subsystems.

Handler parameters, return shapes and session fields are in the [external session source protocol](/en/advanced/plugin/session#session-source-protocol).

#### Native structured questions (process only)

`host.sessions.requestQuestion` / `host.sessions.cancelQuestion` are process-only; the page bridge offers no counterpart. `sessionId` may be a bare ID or the upstream composite `<sourceKey>|<sessionId>`; questions render as native single/multi select cards, and users may add a free-form "other" answer per question.

| Method | Parameters | Returns |
| --- | --- | --- |
| `host.sessions.requestQuestion` | `{sessionId, requestId, questions, timeoutMs?}` | Waits for the user; `{requestId, sessionId, status, answers?, reason?}` |
| `host.sessions.cancelQuestion` | `{sessionId, requestId}` | `{requestId, sessionId, status, cancelled}` |

- `requestId` is trimmed to 1–200 characters, and `sessionId` is either a bare session ID or the composite `<sourceKey>|<sessionId>` ID. `questions` holds 1–4 questions with 2–4 options each, and `multiSelect` defaults to `false`; `question` is non-empty after trimming and ≤ 500 characters, `header` is trimmed and truncated to 64 characters, option `label` is non-empty after trimming, ≤ 200 characters and unique within its question, and `description` is ≤ 1000 characters. `timeoutMs` is clamped between 5 seconds and 10 minutes, default 5 minutes.
- Requests dedupe by `requestId` within one plugin and session: repeating while still pending ends with `REQUEST_EXISTS`; a retry soon after a terminal state returns the resolved state with `previousStatus` without showing another card or resending answers.
- Answers reach only the original suspended call, once. Tapping "supplement" returns `dismissed`; a timeout returns `timeout`; remote withdrawal, session removal, plugin disable/reinstall returns `cancelled` with `reason`. `cancelled` from `cancelQuestion` says whether this call actually withdrew: repeating a withdrawal or cancelling an answered/timed-out question returns the original terminal state with `cancelled: false`; an unknown `requestId` returns `not_found`.

```ts
import { sessions } from '@jieapi/plugin-sdk';

const sessionId = 'harness|s1';
const requestId = 'deploy-choice-1';
const result = await sessions.requestQuestion({
  sessionId,
  requestId,
  questions: [{
    question: 'Choose a deployment mode',
    header: 'Deploy',
    options: [
      { label: 'Replace', description: 'Swap in the current version directly' },
      { label: 'Canary', description: 'Shift a small slice of traffic first' }
    ]
  }],
  timeoutMs: 120000
});

// Withdraw while not yet terminal:
await sessions.cancelQuestion({ sessionId, requestId });
```

### Tool catalog and delegated execution

`host.tools.list({includeSchema?})` returns host-registered tools: `name`, `description`, `type` (`builtin` / `mcp` / `plugin`), `permissionPolicy` (such as `ask`, `auto_approve`) and `capabilities`. `includeSchema: true` adds `inputSchema`; entries are omitted without error when one schema exceeds 64 KiB or all exceed 256 KiB. At most 200 entries are returned.

`host.tools.execute({name, arguments, sessionId?, context?, timeoutMs?})` hands one tool call to the host:

| Item | Behavior |
| --- | --- |
| Tool scope | Built-in and MCP tools only; the `plugin__` prefix returns `TOOL_NOT_ALLOWED` and unknown tools return `TOOL_NOT_FOUND` |
| Session-bound tools | `askUserQuestion`, `planMode`, `goalStatus`, `todo`, `task`, `messageParent` depend on a chat session and return `TOOL_NOT_ALLOWED` here |
| Shizuku | The `Shizuku` tool and `host.shizuku.exec` share the same plugin-level grant: missing `contributes.shizuku` returns `SHIZUKU_NOT_DECLARED`, and missing plugin-detail authorization returns `SHIZUKU_NOT_AUTHORIZED`; a plugin that fails this check does not enter policy evaluation or suspend for approval |
| Session namespace | `sessionId` defaults to `plugin:<plugin-id>`; only that session or its `:` sub-sessions work, anything else returns `SESSION_FORBIDDEN` |
| Context | `context` accepts `path`, `selection`, `language`; `projectRoot` is always the current workspace |
| Timeout | `timeoutMs` defaults to 120000, range 1000–600000, bounding both the approval wait and execution |
| Result | `{status, data?, message?, code?, images?, imagesTruncated?, dataTruncated?}` with `status` being `success` / `error` / `partial` |

`data` above 256 KiB becomes a truncated string with `dataTruncated: true`; result images are `{mimeType, base64, path?}`, and any image above 1.5 MiB or more than 2 MiB in total is dropped whole with `imagesTruncated: true`. `arguments` above 2 MiB returns `PARAM_INVALID`.

When the policy resolves to ASK, `execute` suspends for confirmation; the request never enters the chat page dialog queue and never lights the sidebar pending indicator. Plugins poll `host.tools.pending({sessionId})` and render `approval` in their own page:

| Field | Notes |
| --- | --- |
| `id` | Request ID to pass to `resolve` |
| `toolName` | Tool name |
| `title` / `summary` | Title and summary |
| `details` / `argsPreview` | Details up to 4000 characters; argument preview `argsPreview` up to 500 characters |
| `sessionId` | The plugin session that raised it |
| `rememberablePatterns` | Rememberable scopes; hide "always allow" when empty |
| `rememberDisabledReason?` | Why remembering is unavailable |

On tap, call `host.tools.resolve({requestId, choice})` with `choice` being `once` / `always` / `reject`; `always` only works with non-empty `rememberablePatterns`. `pending` returns requests of the given session only, and `resolve` accepts requests inside the current plugin's session namespace only.

An approval wait times out with `TOOL_APPROVAL_TIMEOUT`, an execution timeout returns `TOOL_TIMEOUT`, a policy denial returns `TOOL_DENIED`, a user refusal returns `TOOL_USER_REJECTED`, and an expired, handled or foreign request returns `APPROVAL_NOT_FOUND`. If the plugin-level Shizuku grant is revoked while waiting for `Shizuku` approval, execution is checked again and returns `SHIZUKU_NOT_AUTHORIZED`.

A tool call binds the workspace and execution environment captured at dispatch. Switching workspace, local / SSH mode or SSH server during evaluation or the approval wait invalidates the old request; tell the user to re-issue in the new environment and never auto-retry writes. Invalidated requests neither execute nor write "always allow" into the new project.

Pages use `aicode.tools.list` / `execute` / `pending` / `resolve`; call shapes are in the [page tool interface](/en/advanced/plugin/ui-pages#tools-and-mcp). Page approval flows and the model tool loop are in [model handles and streaming calls](/en/advanced/plugin/model-handles#approval-flow).

## Handler conventions

Import `hostCall` from the plugin SDK; registration is in [runtime and SDK](/en/advanced/plugin/source-build#runtime-and-sdk).

Handlers may return strings, numbers, booleans, arrays or objects. Thrown exceptions come back to the AI as tool errors.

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

`logs` accepts up to 50 lines of 500 characters each and goes into app logs, never into the tool result shown to the AI.

How a page calls the same handler is in [process calls](/en/advanced/plugin/ui-pages#process-calls). The SDK already handles `ui.invoke`; a hand-rolled protocol missing that method returns `METHOD_UNKNOWN`.

### Custom dashboard handler

A `contributes.dashboards` handler is called via `dashboard.invoke` with `{kind, id, context, action?, formValues?}`: `kind` is `render` to render the card or `action` to handle a `submit` button callback inside the card, which adds `action.id` and `formValues` (values of `Input.*` nodes in the same card). A `chat.input.toolbar` handler is called via `ui.invoke` with the common action-entry arguments (`entryId`, `slot`, current `sessionId`, etc.) plus `context`; its first invocation and automatic refreshes do not include `kind`, while a `submit` inside the card adds `kind: "action"`, `action.id` and `formValues` (without `id`). `args.context` mirrors the provider dashboard script environment variables (`model`, `sessionId`, `agentState`, `refreshReason`, token fields, plus session aggregates `callCount`, `modelDurationMillis`, `avgTtfbMillis`, `outputTokensPerSecond`, `totalCachedTokens` and context usage `contextUsedTokens` / `contextLimitTokens`); a `chat.input.toolbar` entry receives the current `context` both when tapped and on every automatic refresh afterwards. While the sheet is open, the host silently re-invokes the same handler (without `action`) at session ready, after each model response and at turn end, replacing the content with the returned card while preserving filled form values.

`dashboard.invoke` returns an Adaptive Card object (or its JSON text), or `null` to skip showing the panel for this refresh; a `ui.invoke` action may return the card directly or put it in the result `card` field. A panel handler (`contributes.dashboards`) returning `null` is not rendered and takes no space; a later refresh triggered by `refreshOn` can return a card to show it again. That is how the `demo.dashboard` to-do panel hides itself when the current session has no to-dos. The SDK exports `DashboardArgs` / `DashboardCard` types:

```ts
import { definePlugin, type DashboardArgs, type DashboardCard } from '@jieapi/plugin-sdk';

let note = '';

definePlugin({
  handlers: {
    'dashboard.render': (raw) => {
      const args = raw as DashboardArgs;
      if (args.kind === 'action' && args.action.id === 'save') note = String(args.formValues.note ?? '');
      const card: DashboardCard = {type: 'AdaptiveCard', body: [
        {type: 'InputText', id: 'note', label: 'Note', defaultValue: note},
        {type: 'ActionButton', title: 'Save', action: 'submit', id: 'save'}
      ]};
      return card;
    }
  }
});
```

`dashboard.invoke` rendering times out after 15 seconds and callbacks after 30 seconds; cards over 1 MiB and form values over 256 KiB are rejected. Each `ui.invoke` action invocation (including a `chat.input.toolbar` first call, automatic refresh and submit) times out after 120 seconds.

TypeScript plugins can also use the SDK's `Card` builder instead of hand-writing JSON; see [Build cards with the SDK `Card` builder](/en/advanced/dashboard-cards#build-cards-with-the-sdk-card-builder).

## Preparing dependencies

Never commit `node_modules` or virtualenvs for third-party libraries. Declare dependency inputs instead:

```json
{
  "runtime": {
    "type": "javascript",
    "entry": "dist/main.js",
    "dependencies": {"tool": "npm", "file": "package.json"}
  }
}
```

Or:

```json
{
  "runtime": {
    "type": "python",
    "entry": "main.py",
    "dependencies": {"tool": "pip", "file": "requirements.txt"}
  }
}
```

Tapping **Prepare dependencies** on the plugin detail prepares third-party libraries:

- **Package manager selection**: Node.js dependencies use npm by default; you can switch to pnpm in the plugin settings (top-right settings) under "Plugin package manager". Existing users without the setting also use npm. Switching only affects later dependency preparation and dev builds; existing installed plugins are not reinstalled automatically.
- **Commands and staging**: The host writes a staging `package.json` containing only production `dependencies` in `dependencies/.staging/` and runs fixed (never plugin-supplied) commands.
- **npm (default)**: Runs `npm install --no-save --package-lock=false --no-audit --no-fund`; keeps the host fingerprint cache at `aiverseDir/dependencies/<pluginId>/<fingerprint>` with a `.complete` marker, and links cached `node_modules` into the plugin install directory on a hit. npm and pnpm fingerprints are isolated. Build-time SDKs, TypeScript, bundlers and `devDependencies` never enter runtime; runtime libraries must be listed in `dependencies` and marked external at build time.
- **pnpm (optional)**: When a sibling `package-lock.json` exists without `pnpm-lock.yaml`, runs `pnpm import` first, then `pnpm install --prod --no-frozen-lockfile`. On success, moves the staged `node_modules` directly into the plugin install directory and records the dependency fingerprint there; nothing is written to the host dependency cache. Package files are hard-linked through the container global pnpm store, sharing the same file bodies with dev directories and other pnpm projects. Changes to the manifest or `pnpm-lock.yaml` reinstall by fingerprint; replacing the plugin version replaces the install directory, and tapping **Prepare dependencies** again reinstalls quickly from the warm store.
- **pip**: Runs `python3 -m venv .venv && .venv/bin/pip install --disable-pip-version-check -r <file>`, keeps the host fingerprint cache and links `.venv` into the plugin install directory; the Python runtime prefers the cached virtualenv interpreter.
- **Never include** `node_modules` / `.venv` in the release zip (sideload packaging also skips them); in pnpm mode `node_modules` is a real directory.
- Preparation runs in the plugin's own terminal tab (hidden by default), keeps running after leaving the plugin page, and persists its result across refreshes and restarts; a stale task cannot overwrite a newer install's state. Environment setup installs pnpm automatically with Node.js; when a usable pnpm is missing during preparation or dev builds, the host tries installing it with the existing npm (pinned to pnpm 10 and verified with `pnpm --version`; pnpm 12+ native binaries may fail to execute in Android PRoot containers), then prepares pnpm 10 via corepack, and if that still fails suggests manual installation or switching back to npm.

## Resident and auto start

Long-running services (a local provider or file watcher, for example) should set `resident: true` and declare an `app.started` hook:

```json
{
  "runtime": {"type": "javascript", "entry": "dist/main.js", "resident": true},
  "contributes": {
    "hooks": [{"id": "boot", "event": "app.started", "handler": "hooks.boot"}]
  }
}
```

`app.started` fires once when the main app process finishes starting, so provide a manual entry when something must run immediately after install. The handler should return soon after initialization while the service keeps running in the process; payload and timeout rules are in [hooks](/en/advanced/plugin/hooks#execution-order-and-timeouts). When the container is not initialized or node/python is missing the hook fails and is logged, and later tool or hook calls still start the process on demand.

## Security boundaries

- Plugin processes rank with Bash and hold file, network and command capabilities inside the container;
- page and host interface limits are no sandbox for the plugin process;
- commands and arguments run verbatim, so never splice unvalidated user input into `command`;
- install plugins from trusted sources only.

## Related

- Intercepting and rewriting tool calls: [lifecycle hooks](/en/advanced/plugin/hooks)
- Pushing events from the process to pages: [page styles, components and events](/en/advanced/plugin/ui-components)
- Registering a process-launched local service as a provider: [Shizuku and plugin providers](/en/advanced/plugin/shizuku-providers)
