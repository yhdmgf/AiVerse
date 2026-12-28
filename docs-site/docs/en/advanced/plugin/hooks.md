---
description: "AiVerse Docs — Lifecycle Hooks: Common payload fields for all hooks: runId, sessionId, mode, scope, agentName (may be null). Only the four plugin. events…"
---

# Lifecycle Hooks

## hooks: 35 events

Common payload fields for all hooks: `runId`, `sessionId`, `mode`, `scope`, `agentName` (may be null). Only the four `plugin.*` events carry `{ pluginId, version, ... }` and are **dispatched only to the plugin the event is about**; `provider.model.*` payloads are `{ providerId, model, source: "user" }` and are likewise dispatched only to the plugin that owns the provider.

### observe (30, default mode)

Dispatched asynchronously; the return value is only used for logging and never affects the main flow. Per-hook timeout 30 seconds.

| Event | When | Extra payload |
| --- | --- | --- |
| `app.started` | When the App main process finishes starting; used by resident plugins for initialization | `launchId`, `startedAt`, `appVersion`, `process` |
| `app.foreground.changed` | When the App process switches between foreground and background; not page open/close or App exit | `isForeground` (no common agent fields) |
| `workspace.changed` | When the current workspace identity changes; reconnecting, refreshing, or re-selecting the same workspace does not trigger | `previousWorkspaceKey`, `workspaceKey`, `backendId` (`null` when there is no workspace; no common agent fields) |
| `chat.session.created` | When the user explicitly creates a session or a plugin calls `chat.createSession`, after it is persisted; excludes empty-session reuse, startup backfill, and subagent creation | `sessionId`, `source` (`user` for local chat / Web-route creation, `plugin` for plugin-created sessions, `subagent` for subagent sessions; no common agent fields) |
| `chat.session.selected` | When switching to another readable session in the current workspace; re-selecting does not trigger | `sessionId`, `sessionSource` (`local` / `external`; external sessions also carry `pluginId`, `sourceKey`; no common agent fields) |
| `chat.session.deleted` | After a session is deleted: each child session removed by local cascade deletion is reported individually (including empty-session cleanup and workspace deletion); external sessions deleted by the host are also notified (`sessionSource=external`) | `sessionId`, `sessionSource`; external sessions also carry `pluginId`, `sourceKey` (no common agent fields) |
| `chat.session.rewound` | After the user rewinds a session to a message and the rewind actually runs; `option` is the effective scope: `code` (code only), `conversation` (conversation only) or `both`; external sessions only rewind the conversation, so `option=conversation` | `sessionId`, `messageId`, `option`, `sessionSource`; external sessions also carry `pluginId`, `sourceKey` (no common agent fields) |
| `chat.model.changed` | When the provider or model bound to the same session is changed by the user, after it is persisted; fires for local sessions and external-source sessions; excludes default-model backfill, key switching, and session switching | `sessionId`, `providerId`, `model`, `previousProviderId`, `previousModel` (values may be `null`), `sessionSource`; external sessions also carry `pluginId`, `sourceKey` (no common agent fields) |
| `chat.reasoning_effort.changed` | When the user changes the session reasoning effort, after it is persisted; fires for local sessions and external-source sessions | `sessionId`, `previousEffort` (previous effort, may be `null`), `effort`, `sessionSource`; external sessions also carry `pluginId`, `sourceKey` (no common agent fields) |
| `chat.mode.changed` | When the session mode actually changes; when the AI requests to exit PLAN it waits for user approval, and denial or cancellation does not trigger | `sessionId`, `mode`, `previousMode`, `source` (`user` / `agent` / `goal`), `sessionSource`; external sessions also carry `pluginId`, `sourceKey` (no common agent fields) |
| `chat.messages.changed` | After new messages are persisted, coalesced per session; excludes streaming deltas, history import, edit, delete, and rewind | `sessionId` (no common agent fields) |
| `chat.queue.changed` | After a queued message is enqueued, cancelled, or edited; carries no message body, query `chat.listQueuedMessages` for details | `sessionId` (no common agent fields) |
| `chat.message.edited` | After the user edits a message body; fires for both local sessions and sessions provided by external sources, with the edited body in `content` for external sessions | `sessionId`, `messageId`, `sessionSource`; external sessions also carry `content`, `pluginId`, `sourceKey` (no common agent fields) |
| `chat.messages.deleted` | After the user deletes messages; deleting a user message includes the whole following turn in `messageIds`; fires for both local sessions and sessions provided by external sources | `sessionId`, `messageIds`, `sessionSource`; external sessions also carry `pluginId`, `sourceKey` (no common agent fields) |
| `chat.approval.changed` | When a chat tool authorization, question, or plan approval enters pending, is resolved, or is cancelled; excludes plugin-private authorization | `sessionId`, `requestId`, `kind` (`tool` / `plan` / `question`), `status` (`pending` / `resolved` / `cancelled`; no common agent fields) |
| `plugin.installed` | After a plugin is installed or version-replaced; only the plugin itself is notified | `pluginId`, `version`, `installedAt`, `previousVersion` (`null` on first install) |
| `plugin.uninstalled` | Before uninstall takes effect; install and data directories are still accessible | `pluginId`, `version` |
| `plugin.enabled` | After enabling takes effect; only the plugin itself is notified | `pluginId`, `version` |
| `plugin.disabled` | Before disabling takes effect; the plugin can still run at this point | `pluginId`, `version` |
| `provider.model.added` | When the user adds a model to this plugin's provider in vendor settings; only sent to the plugin that owns the provider | `providerId`, `model`, `source` (always `user`; no common agent fields) |
| `provider.model.removed` | When the user removes a model from this plugin's provider in vendor settings; only sent to the plugin that owns the provider | `providerId`, `model`, `source` (always `user`; no common agent fields) |
| `agent.run.started` | When a conversation turn starts processing | `status`, `toolCalls`, `errorCode` |
| `agent.run.finished` | When a turn ends; built-in and plugin workflows all report success, failure, or cancellation | `status`, `toolCalls`, `errorCode` |
| `agent.request.started` | Just before a model request is sent | `requestId`, `messageCount`, `toolCount`, `estimatedInputTokens` |
| `agent.request.finished` | When a model response ends; sent for success, failure, and cancellation | `requestId`, `status`, `inputTokens`, `outputTokens`, `toolCalls`, `durationMs`, `stopReason`, `errorCode` |
| `agent.tool.started` | When a tool call actually starts executing | `callId`, `toolName` |
| `agent.tool.finished` | When a tool call ends; success or failure | `callId`, `toolName`, `status`, `durationMs` |
| `agent.compaction` | When context is compacted | `compacted`, `estimatedInputTokens` |
| `backup.export.before` | Before a backup is written to the archive; requires `contributes.backup` and user authorization | `dir` (`data://` staging directory) |
| `backup.import.finished` | After a restore finishes and the plugin section is unpacked to its staging directory; requires `contributes.backup` and user authorization | `dir`, `files` (count), `stats` |

At most 8 hook RPCs run concurrently; a hook that fails 3 times in a row is circuit-broken for 60 seconds.

Read-only event payloads never include message bodies, tool arguments, tool results or model output; the only exception is `chat.message.edited` for external sessions, whose `content` carries the edited body so the owning session source can sync its own message store. `chat.*` events are scoped to sessions in the current workspace: local sessions use host-recorded ownership, external sessions use their workspace binding; payloads distinguish them with `sessionSource` and external events also carry `pluginId` and `sourceKey`. Changes originating inside an external session source itself are not treated as local writes. `chat.session.deleted`, `chat.session.rewound`, `chat.message.edited` and `chat.messages.deleted` cover both local sessions and external-source sessions: local payloads omit message bodies (read `chat.listMessages` for the latest state), while for external sessions the host emits the event synchronously to the owning source plugin during the message operation.

`workspace.changed` exposes `previousWorkspaceKey` / `workspaceKey` as opaque SHA-256 digests derived from the workspace's `backendId`, ID and path — never treat them as paths. `providerId` / `model` and their `previous*` fields on `chat.*` may be `null` when unbound or on first change.

For `chat.session.created`, `source` distinguishes local chat and Web-route creation (`user`), plugin-created sessions (`plugin`) and subagent sessions (`subagent`). `chat.session.deleted` fires after successful deletion: child sessions removed by local cascade deletion are reported one by one, and deleted external sessions are still routed by their explicit source identity. For `chat.session.rewound`, `option` is the effective rewind scope: restoring only the code checkpoint is `code`, rewinding only the conversation is `conversation`, and doing both is `both`; external sessions only support conversation rewind, always `conversation`. `chat.message.edited` carries only the message id locally (read the body separately) and additionally carries the edited `content` for external sessions; `chat.messages.deleted` includes messages removed along with a deleted user message. For `chat.mode.changed`, `source` is `user` for explicit user changes, `agent` when the model switches mode through the plan-mode tool, and `goal` when setting a goal forces the session out of PLAN; external plugin sessions also emit `user` on mode switch with the real previous mode (`BUILD` when unset). `chat.approval.changed` covers tool permissions (`tool`), plan approvals (`plan`) and structured questions (`question`); every pending request has its own `requestId`, moves from `pending` to `resolved` or `cancelled` when stopped/cancelled, and queued requests are emitted individually. `chat.messages.changed` fires after messages are persisted (including same-length edits, non-tail updates/regenerations and background persistence) and once after an external workflow turn has been persisted.

`chat.*` observation events are dispatched only for sessions in the current workspace: events for another workspace, or from a background run bound to another workspace, are dropped instead of leaking into the foreground project. Consecutive `chat.messages.changed` notifications for the same session are coalesced within 80ms. Plugin pages can receive the same observation events through `aicode.events.on`, but only while visible and in the matching workspace (see [page bridge events](/en/advanced/plugin/page#events)); `provider.model.added` / `provider.model.removed` are delivered only to the owning plugin's process hook and are never pushed to pages.

`chat.reasoning_effort.changed` fires only when the session reasoning effort actually changes: `previousEffort` is the previous effort (may be `null`) and `effort` is the new one. `provider.model.added` / `provider.model.removed` compare provider models when the user saves a plugin provider configuration and emit one event per changed model; `providerId` is a plugin provider in `plugin:<pluginId>:<localId>` form, `model` is the changed model name and `source` is always `user`.

### transform (4, must declare `mode: "transform"` explicitly)

The host waits at the interception point; multiple hooks run sequentially and each receives the value rewritten by the previous one; malformed returns, timeouts or exceptions keep the current value.

| Event | Payload | May return | Timeout |
| --- | --- | --- | --- |
| `agent.tool.before` | `callId`, `toolName`, `arguments` | `{ decision: "allow" \| "deny", reason?, arguments?, delegate?: { handler } }` | 10 s each, 20 s total |
| `agent.tool.after` | `callId`, `toolName`, `status: "success"`, `data` | `{ data }` | 10 s each, 20 s total |
| `agent.http.before` | `url`, `method`, `headers`, `body` | `{ url?, headers?, body? }` | 3 s each, 5 s total |
| `chat.message.display` | `sessionId`, `messageId`, `text` | `{ replacements: [{ token, text }] }` (≤ 32 KiB, replacing only this plugin's own <code v-pre>{{AICODE_REDACT:&lt;pluginId&gt;:…}}</code> placeholders); changes UI rendering only, never the stored message | 2 s each, 3 s total |

- `agent.tool.before`: `deny` blocks execution; `arguments` rewrites the arguments (the full permission check runs again afterwards); `delegate` hands execution to the plugin (next section). `reason` ≤ 500 characters.
- `agent.http.before` fires on every actual send (retries and key switches may repeat it); keep it idempotent. Sensitive headers appear only as the placeholder <code v-pre>{{Token}}</code>; the host restores the real value only if the plugin returns the placeholder untouched and the URL still targets the original origin. Returned `url` ≤ 4096, `headers` ≤ 64 entries with values ≤ 8192, `body` ≤ 4 MiB.
- The returned JSON as a whole is ≤ 256 KiB and only whitelisted fields are accepted.

> Payloads above match the host's actual dispatch; the `source` / `kind` / `status` enum values listed above are all emitted.

### `chat.message.display` authorization and protocol

`mode: "transform"` replaces **rendered text of local native chat assistant messages only**; it never changes the database, context, title, or model input, and does not apply to user messages or external-session messages. To receive events a plugin must satisfy both:

1. Declare a hook with `event: "chat.message.display"`, `mode: "transform"`, and be enabled;
2. The user explicitly turns on **Chat display authorization** in the plugin detail. Authorization is recorded per `pluginId` + `pluginVersion` + `installRevision` (legacy data falls back to `installedAt` + `archiveSha256`); when version or generation mismatches after upgrade/reinstall the hook is skipped and authorization must be granted again.

Protocol:

- The display transform service only handles assistant messages ≤ 200,000 chars, and skips empty text or text > 32 KiB (`MAX_CHAT_DISPLAY_CHARS = 32 * 1024`) before dispatch. Every declared, authorized plugin receives the **same original** `{sessionId, messageId, text}`, not the previous plugin's output.
- Return <code v-pre>{ "replacements": [{ "token": "{{AICODE_REDACT:&lt;pluginId&gt;:&lt;id&gt;}}", "text": "text to show" }] }</code> (at most **256** replacements; both `token` and `text` must be strings).
- Only placeholders in the plugin's own namespace may be replaced: the token must match `^\{\{AICODE_REDACT:([^:}]+):([^}]+)\}\}$` and capture group 1 must equal this plugin's `pluginId`. Other plugins' placeholders stay untouched; tokens not present in the original text are ignored.
- The sum of replacement `text` values and the final output both must stay ≤ 32 KiB, otherwise the whole result is discarded. Malformed structure or format counts as no replacement. Plugins are applied to the original in order; the projected display text is used only if it differs from the original. At most 200 transformed results are cached per session; failures fall back to the original text.
- No permission dialog is shown; unauthorized plugins never receive the event.
- Timeout: 2 seconds per plugin, 3 seconds total for all plugins; timed-out or failing plugins are skipped without affecting others or the original display.
- Typical use: a plugin writes <code v-pre>{{AICODE_REDACT:&lt;pluginId&gt;:xxx}}</code> placeholders in place of sensitive content in `agent.tool.after` or other hooks, then `chat.message.display` swaps them for safe display text.

### review (1, must be `mode: "review"`)

| Event | Payload | May return | Timeout |
| --- | --- | --- | --- |
| `agent.permission.review` | `callId`, `toolName`, `arguments`, `appForeground` | `{ decision: "allow" \| "deny" \| "pass", reason? }` | 5 minutes |

Runs only after the host decides the user must confirm (ASK) and before the dialog; plugins are asked in order, `allow` / `deny` take effect immediately, `pass` moves to the next plugin, and if all pass the UI dialog is shown. A plugin **cannot review its own tools**.

> `chat.message.display` must be explicitly granted in the plugin detail; off by default and invalidated by reinstall.
