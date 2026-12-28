---
description: "AiVerse Docs — Process-side host.* API: reference for the 110 host methods available to plugin processes, covering files, terminal, sessions, network, notifications and error codes."
---

# Process-side host.* API

## Process-side host.* methods (110)

The process calls `{"jsonrpc":"2.0","id":"...","method":"host.xxx","params":{...}}`; the host replies with `result` or `error` (`error.code` is a stable code such as `PARAM_MISSING`, `PATH_DENIED`, `TOO_LARGE`, `PLUGIN_INACTIVE`). Method names correspond one-to-one with the SDK `HostMethodMap`, verified by `scripts/check-host-methods.mjs`.

### Files `host.fs.*` (11)

Paths are real absolute paths of the current execution environment: container paths in local mode (same as in the terminal), remote paths in SSH mode; `~` expands to home; bare relative paths attach to the workspace root; `data://` maps to the plugin's own data directory (cleared on uninstall). Per call: read ≤ 512 KiB, write ≤ 1 MiB, list ≤ 500 entries, path ≤ 1024 characters, protected roots cannot be modified. Every `host.fs.*`, `host.bash`, `host.terminal.run` and `host.chat.sendFile` accepts an optional `channel` (`follow` default, following the current environment; `local` fixed to the phone's local backend; `remote` fixed to the current SSH server and requires remote mode). An explicit channel affects only that call and never changes the global execution mode; invalid values fail with `PARAM_INVALID`, and an unavailable channel fails with `CHANNEL_UNAVAILABLE`. In remote mode an explicit `local` switches only to the local container HOME without binding a local workspace, and the workspace root falls back to the local HOME.

| Method | Params | Returns |
| --- | --- | --- |
| `host.fs.read` | `path`, optional `offset` / `limit` (bytes) | `{ content, size, returned, nextOffset }`; without `limit`, a file over 512 KiB fails with `TOO_LARGE` |
| `host.fs.write` | `path`, `content` | `{ ok }` |
| `host.fs.append` | `path`, `content` | `{ ok }` |
| `host.fs.list` | `path` | directory entries |
| `host.fs.stat` | `path` | size, is-directory, mtime, … |
| `host.fs.mkdir` | `path` | `{ ok }` |
| `host.fs.delete` | `path` | `{ ok }` |
| `host.fs.rename` | `from`, `to` | `{ ok }` |
| `host.fs.copy` | `from`, `to`, `overwrite` (default false) | `{ ok }` |
| `host.fs.readBinary` | `path` | `{ base64, size }` |
| `host.fs.writeBinary` | `path`, `base64` | `{ ok }` |

### Shell and terminal (8)

| Method | Params | Returns / notes |
| --- | --- | --- |
| `host.bash` | `command` (≤ 4000 chars), `timeout` (seconds, default 30, max 300), `channel?` | `{ output, exitCode, truncated }`; one-shot command in the workspace |
| `host.terminal.run` | `command`, `title` (≤ 120), `channel?` | `{ tabId, state }`; new tab in the shared terminal, survives page close; the tab stays bound to the channel that created it |
| `host.terminal.poll` | `tabId`, `offset` | `{ output, offset, state, exitCode?, truncated }`; `state` is `running` / `finished` / `cancelled`, and the real `exitCode` is returned once the command finishes |
| `host.terminal.write` | `tabId`, `text`, `appendNewline` (default true) | `{ ok }` |
| `host.terminal.stop` | `tabId` | sends Ctrl-C; closes the tab if it does not exit within 2 seconds |
| `host.terminal.close` | `tabId` | closes the tab |
| `host.terminal.list` | — | tabs created by this plugin and their state |
| `host.shizuku.exec` | `command` (non-empty after trimming, ≤4096 chars), `timeout?` (seconds, default 120, clamped 1–1800) | `{ output, exitCode, truncated }`; output capped at about 400,000 chars (`truncated` is always `false`); requires `shizuku` declared and granted |

### SSH (2, requires `ssh` declared and granted)

| Method | Params | Returns |
| --- | --- | --- |
| `host.ssh.list` | — | `{ servers: [{ id, name }] }`, listing all saved SFTP-protocol SSH connections of the user; declaring `ssh` does not narrow the server scope, so the plugin can see every such connection |
| `host.ssh.exec` | `serverId`, `command` (non-empty after trimming, ≤4096 chars), `timeout?` (seconds, default 120, clamped 1–1800) | `{ output, exitCode, truncated }`; `serverId` must be a saved SFTP connection, otherwise `SSH_SERVER_NOT_FOUND`; stdout and stderr are merged into `output`, with `truncated: true` when capped; dedicated connection, closed afterwards |

### Port mappings (3)

| Method | Params | Returns |
| --- | --- | --- |
| `host.ports.forward` | `port` (required, 1–65535), `localPort?` (desired phone-side port), `host?` (default `127.0.0.1`); legacy fields `requestedPort` / `targetPort` / `targetHost` are also accepted | `{ id, localPort, remoteHost, remotePort, url, direct }` (plus legacy `requestedPort` / `targetHost` / `targetPort`) |
| `host.ports.close` | `id` (mapping id returned by `forward`); legacy `port` / `requestedPort` also accepted | `{ closed }` |
| `host.ports.list` | — | `[{ id, localPort, remoteHost, remotePort, url, direct, ... }]` |

`host.ports.forward` maps a server-side `host:port` to `127.0.0.1:localPort` on the phone; repeating `forward` for the same plugin and `host:port` reuses the existing mapping. `localPort` is a preference: when omitted or occupied, the host assigns the port and the returned value is authoritative. All mappings of a plugin are released when its process exits.

### Chat and sessions `host.chat.*` (22)

All scoped to the current workspace.

| Method | Params | Returns |
| --- | --- | --- |
| `host.chat.listSessions` | `includeSubagents?` (default false), `limit?` (default 50, range 1–200) | `{ sessions: [...] }` |
| `host.chat.createSession` | `title?`, `mode?` (`build` / `plan` / `auto`) | `{ session }` |
| `host.chat.listMessages` | `sessionId`, `limit?` (default 50, range 1–200), `before` / `after` (timestamps, mutually exclusive) | `{ sessionId, messages, hasMore }`; total listed text over 1,000,000 chars is truncated and sets `hasMore: true` |
| `host.chat.sendMessage` | `sessionId`, `text`, `interject?` | `{ sessionId, messageId, accepted }`; `text` must be non-empty and ≤ 32000 characters; sends directly when the session is idle, queues while busy by default, and with `interject: true` is delivered as a user interjection instead of queueing; after a busy call, inspect the queue with `listQueuedMessages` |
| `host.chat.listQueuedMessages` | `sessionId` | `{ sessionId, messages: [{ messageId, text, createdAt, position }] }` |
| `host.chat.cancelMessage` | `sessionId`, `messageId?` or `all?` | `{ sessionId, cancelled }`; `cancelled` is the number of removed queued messages; providing neither `messageId` nor `all` fails with `PARAM_INVALID`, and specifying an unmatched `messageId` fails with `MESSAGE_NOT_FOUND` |
| `host.chat.editMessage` | `sessionId`, `messageId`, `text` | `{ sessionId, messageId, queued, ok }`; `text` must be non-empty and ≤ 32000 characters; edits a queued message (`queued: true`), otherwise edits a persisted user message (`queued: false`; only USER role is allowed, else `MESSAGE_NOT_EDITABLE`, and a missing message fails with `MESSAGE_NOT_FOUND`) |
| `host.chat.sendFile` | `sessionId`, `path`, `name?`, `mimeType?`, `text?`, `channel?` | `{ sessionId, messageId, fileName, path, sizeBytes, accepted }`; reads the source file from the given channel and sends it as an attachment; a missing or non-file path fails with `NOT_FOUND`, exceeding the send-file size limit fails with `TOO_LARGE`, and an omitted `text` uses the host's default file notice |
| `host.chat.setDraft` | `sessionId?`, `text`, `append` (default false), `at?` (`"cursor"` inserts at the current cursor/selection, replaces the selection if any, cursor stops after the inserted text) | `{ sessionId?, accepted }` |
| `host.chat.stop` | `sessionId` | `{ sessionId, accepted }` |
| `host.chat.openSession` | `sessionId` | `{ sessionId, accepted }`; navigates to the session |
| `host.chat.getSession` | `sessionId` | `{ session }` |
| `host.chat.setModel` | `sessionId`, `providerId`, `model` | `{ ok, session }`; switch the model used by that session |
| `host.chat.renameSession` | `sessionId`, `title` | `{ ok, session }` |
| `host.chat.pinSession` | `sessionId`, `pinned` | `{ ok, session }` |
| `host.chat.deleteSession` | `sessionId` | `{ sessionId, accepted }` |
| `host.chat.getRunState` | `sessionId` | `{ sessionId, run, queuedCount }`; `queuedCount` is the number of pending queued messages |
| `host.chat.waitForRun` | `sessionId`, `timeoutMs?` (default 120000, range 1000–600000) | `{ sessionId, timedOut, run }` |
| `host.chat.listApprovals` | `sessionId` | `{ sessionId, tool, question, plan }`, `null` when absent |
| `host.chat.resolveToolApproval` | `sessionId`, `requestId`, `choice` (`once` / `allow` / `always` / `reject` / `deny`) | `{ ok }`; `always` on a non-rememberable request fails with `NOT_REMEMBERABLE` |
| `host.chat.resolveQuestion` | `sessionId`, `requestId`, `answers: [{ question, selected: [...], customText? }]`; `customText` is trimmed, non-empty and ≤ 2000 chars | `{ ok }`; throws `APPROVAL_NOT_FOUND` when no question is pending |
| `host.chat.resolvePlanApproval` | `sessionId`, `requestId`, `choice` (`approve` / `refine`; `reject` is an alias for `refine`) | `{ ok }` |

`sendMessage` / `sendFile` / `setDraft` / `stop` / `openSession` / `deleteSession` require a live chat page (satisfied whenever the app main UI exists), otherwise they fail with `CHAT_UI_UNAVAILABLE`; a full chat request queue fails with `CHAT_BUSY`.

### Model handles `host.model.*` (7, requires `modelAccess`)

The plugin never sees API keys; requests go through the host adapter and count against the channel's usage. Each plugin may hold at most 16 handles and 8 concurrent streams; a `start` request is ≤ 3 Mi characters, and `read` returns at most 500 events per call with a maximum 20-second wait.

| Method | Params | Returns |
| --- | --- | --- |
| `host.model.listProviders` | — | `{ providers: [{ id, name, type, enabled, hasKey, isPlugin, isDefault, defaultModel, selectedModel, modelCount }] }`; no keys, URLs, custom headers or proxies |
| `host.model.listModels` | `providerId` | `{ providerId, models: [...], truncated? }`; offline |
| `host.model.create` | `providerId`, `model?`, `systemPrompt?`, `params?`, `name?` | `{ handle }`; `params` supports `temperature`, `maxOutputTokens`, `reasoningEffort` |
| `host.model.start` | `handleId`, `messages`, `tools?`, `systemPrompt?`, `params?` | `{ streamId }` |
| `host.model.read` | `streamId`, `cursor?` (default 0), `maxEvents?` (default 100, range 1–500), `waitMs?` (default 10000, range 0–20000) | `{ streamId, events, cursor, done, status?, final?, error? }`; event types `text` / `reasoning` / `toolCall` / `retry` / `keySwitch` (`usage` is only returned in the terminal `final.usage`) |
| `host.model.cancel` | `streamId` | `{ ok }` |
| `host.model.close` | `handleId` | `{ ok }` |

### Plugin providers `host.providers.*` (8)

Only affects providers the calling plugin registered itself; `providerId` accepts a local ID or `plugin:<pluginId>:<localId>`.

| Method | Params | Notes |
| --- | --- | --- |
| `host.providers.register` | `providerId`, `name`, `format`, `baseUrl`, `options?` | Registers or refreshes routing fields; returns `{providerId, format, baseUrl, useResponseApi, useResponseWebSocket, created}` |
| `host.providers.unregister` | `providerId` | Removes the entry; returns `{providerId, removed}` |
| `host.providers.setBaseUrl` | `providerId`, `baseUrl` | Updates the URL only |
| `host.providers.listModels` | `providerId` | current model list of that provider |
| `host.providers.addModel` | `providerId`, `model`, plus model metadata | appends a model; duplicates succeed; auto-selected when none is selected |
| `host.providers.deleteModel` | `providerId`, `model` | deletes; falls back if the selected model was removed |
| `host.providers.setModelContext` | `providerId`, `model`, `contextTokens` | sets the context window |
| `host.providers.setApiKey` | `providerId`, `apiKey` | single key; empty string clears; stored encrypted, never echoed |

`format` is `openai` / `anthropic` / `gemini`; `options` only applies to `openai` (both switches) and `gemini` (`useResponseApi` only). Details in [Plugin providers](/en/advanced/plugin/shizuku-providers#register).

### Host tools (4)

| Method | Params | Notes |
| --- | --- | --- |
| `host.tools.list` | `includeSchema` (default false) | returns the host tools currently exposed to the AI as `{ tools }` (up to 200 entries; `includeSchema` adds `inputSchema`; read-only) |
| `host.tools.execute` | `name`, `arguments`, `timeoutMs?`, session context | runs a built-in / MCP tool; `plugin__` tools and session-bound tools are not allowed; subject to the permission policy, suspends for user approval when needed. **The in-app browser is the built-in `browser` tool**: `arguments` looks like `{ "action": "navigate", "url": "https://example.com" }`; actions are `navigate` / `click` (`selector`) / `type` (`selector` + `text`) / `getText` / `screenshot` / `evaluate` (`script`) / `scroll` / `back` / `forward` / `reload`, returning a JSON text result; calls go through tool authorization in the current session exactly like the AI calling the `browser` tool itself |
| `host.tools.pending` | `sessionId` | pending approval requests initiated by this plugin: `{ approval }` |
| `host.tools.resolve` | `requestId`, `choice` | relays the user's choice (only for requests this plugin initiated) |

### Session source pushes `host.sessionSource.*` (6, requires `sessionSources` or `sessions`)

| Method | Params | Behaviour |
| --- | --- | --- |
| `host.sessionSource.setSessions` | `sourceId`, `sessions: [{ sessionId, title, updatedAt?, ... }]` | Replaces this source's session list in the sidebar (up to 1000 items); the host diffs by id and repaints only changed entries |
| `host.sessionSource.setMessages` | `sourceId`, `sessionId`, `page: { messages, hasMore? }`, `revision?` | Backfills one external session's message page; `messages` holds at most 100 entries and ≤ 4 MiB serialized, otherwise `PARAM_INVALID` |
| `host.sessionSource.pushEvent` | `sourceId`, `sessionId`, `type`, `callId?`, ... | Pushes one stream event; `type` is `message`, `turn-end`, `tool-start`, `tool-output`, or `tool-end`; tool events require `callId`; payloads over 1 MiB are rejected |
| `host.sessionSource.setLoading` | `sourceId`, `loading` (boolean) | Marks whether the session source group is loading |
| `host.sessionSource.setThinking` | `sourceId`, `sessionId`, `visible` (boolean), `text?` | Controls the waiting bubble and text |
| `host.sessionSource.setError` | `sourceId`, `error` | Shows or clears the group error (≤ 1000 chars); pass `null` to clear |

Both naming families support legacy `sessionSources` and new `sessions` sources; `sourceId` also accepts a full `sourceKey` (matched by its last segment). Full protocol and limits: [External Session Source Protocol](/en/advanced/plugin/session).

### Upstream session source aliases `host.sessions.*` (6)

Upstream names are supported so plugins written against the upstream docs work unchanged:

- `host.sessions.upsert`: adds or replaces the listed sessions by `sessionId` without dropping other existing sessions; returns `{ ok, count }`.
- `host.sessions.replaceAll`: equivalent to `host.sessionSource.setSessions`, replacing the whole session list.
- `host.sessions.remove`, `setLoading`, `setError`, `setThinking`: same behavior as the matching `host.sessionSource.*` methods.

### System capabilities (14)

| Method | Params | Notes |
| --- | --- | --- |
| `host.clipboard.read` | — | `{ text }` |
| `host.clipboard.write` | `text` | `{ ok }` |
| `host.share.text` | `text`, `title?` | system share, text |
| `host.share.image` | `path`, `title?` | share an image at any currently accessible path (workspace or local file; remote SSH paths are copied to the local cache first; ≤ 20 MiB) |
| `host.share.file` | `path`, `title?` | share a file at any currently accessible path (workspace or local file; remote SSH paths are copied to the local cache first; ≤ 20 MiB) |
| `host.ui.openUrl` | `url` (http / https) | **Opens in the system browser only**, never inside the app; to drive the in-app (sidebar) browser use `host.tools.execute` with the `browser` tool below |
| `host.webview.login` | `loginUrl`, `targetDomain` / `cookieName` / `timeoutMs` / `localStorageKeys` / `userAgent` (or `url` + `cookieUrls`) | opens the login page in-app and captures that domain's cookies (incl. HttpOnly); requires user confirmation and a domain allowlist; cookies live in memory only and, once the login page closes, are cleared host by host under the target domain and its subdomains; cancel throws `CANCELLED`; returns `{ url, finalUrl, cookies, localStorage? }` |
| `host.app.info` | — | `{ packageName, versionName, versionCode, sdkInt, languageTag, isForeground }` |
| `host.app.isForeground` | — | boolean |
| `host.log` / `host.log.write` | `level`, `message`, `tag?` | writes to the app log; `host.log.write` is an alias |
| `host.notify` | `title` (≤ 100), `body` (≤ 1000), `key?` (≤ 64, no control chars) | `{ ok }`; tag is `plugin:<pluginId>[:key]` and the same key replaces the previous one; missing permission or notifications disabled throws `NOTIFICATION_PERMISSION_DENIED` / `NOTIFICATION_DISABLED` |
| `host.tip` | `text` (≤ 500), `title?` (≤ 80), `action?: { label (≤ 24), handler (`^[A-Za-z][A-Za-z0-9_.-]{0,63}$`) }` | in-chat tip banner; queue holds at most 3 tips and one per plugin; the button invokes `handler` via `ui.invoke` (`{tipId, action:"primary"}`, 10s timeout), failures are only logged |
| `host.http.request` | `url`, `method` (default GET), `headers?`, `body?`, `timeout` (seconds) | host-proxied HTTP; no redirects, no host credentials injected; response body capped at 1 MiB; a body without Content-Type is sent as `application/json`; returns `{ status, headers, body, truncated }` |

### In-app login `host.webview.login`

Opens the target site's login page inside the app and hands the site's cookies back to the plugin once the user has signed in, without leaving for the system browser. Use it when a plugin integrates a third-party service that needs an account (cloud drives, forums, model sites, etc.).

**Flow**

1. The plugin calls `host.webview.login`; the host first shows a confirmation dialog naming the plugin and the domain. The login page loads only after the user allows it.
2. The login page opens in-app, sharing the built-in browser's cookie store and theme, so there is no blank frame.
3. After signing in, the user taps "Save" in the top-right corner; the host reads the cookies for the current URL (including HttpOnly) and filters them again by the target domain.
4. The host returns `{ url, finalUrl, cookies }` (plus `localStorage` when `localStorageKeys` was declared); `cookies` is a `{ name: value }` object. These credentials live only in memory: never written to disk or logs.
5. After returning, cookies are cleared host by host for every host under the target domain and its subdomains that the login flow visited (host-only cookies on subdomains included), and site storage is cleared per origin; other sites logged in through the built-in browser are untouched.

System back or the close button → `CANCELLED`; exceeding `timeoutMs` → `TIMEOUT`; only one login request per plugin at a time, otherwise `REQUEST_EXISTS`.

**Parameters**

| Param | Required | Description |
| --- | --- | --- |
| `loginUrl` | yes (or legacy `url`, which takes priority) | Login page URL, must be http / https, and its host must equal the target domain or be a subdomain of it |
| `targetDomain` | no | Domain used to decide login completion; only cookies of this domain and its subdomains are returned. Priority is the first host in `cookieUrls` > `targetDomain` > the login page's own host; when both `cookieUrls` and `targetDomain` are passed, the first `cookieUrls` host still wins |
| `cookieName` | no | Return only the cookie with this name; if it is requested but not found, the call fails so that "not logged in" is never treated as success |
| `timeoutMs` | no | Timeout in milliseconds, default 300000 (5 min), clamped to 10000 – 600000 |
| `localStorageKeys` | no | Array of strings, at most 10, each limited to letters, digits and `_ . : -` (≤ 64 chars). When set, tapping "Save" reads these `localStorage` keys inside the login page and returns them in the `localStorage` field. Use it for sites that keep credentials in localStorage instead of cookies (e.g. DeepSeek web's `userToken`) |

**Return**

| Field | Description |
| --- | --- |
| `url` | Final URL of the login page when "Save" was tapped |
| `finalUrl` | Same as `url`, kept for plugins that read this field name |
| `cookies` | `{ name: value }`, only cookies of the target domain and its subdomains |
| `localStorage` | Only present when `localStorageKeys` was passed: `{ key: value }` with just the declared keys that were read; on failure includes `__error` with the reason |

**Example**

```js
const r = await host.call('host.webview.login', {
  loginUrl: 'https://example.com/login',
  targetDomain: 'example.com',
  cookieName: 'session',
  timeoutMs: 180000
});
// r.cookies.session is the credential; pass it as a Cookie header in later host.http.request calls
```

**Where the cookies live and how the plugin uses them**

The host **does not store** the cookies. When "Save" is tapped, the host reads the current site's cookies from the login WebView's cookie manager, hands them to the plugin once inside the returned `cookies`, and, as soon as the login page closes, clears the cookies of every host under that domain (subdomains included) that the login flow visited. Therefore:

| Question | Answer |
| --- | --- |
| Does the host persist cookies to disk or the system cookie store | No. They are passed in memory to the caller only, never written to disk or logs |
| Will the built-in / sidebar browser be logged in afterwards | No. The login state is cleared host by host under that domain (subdomains included) after returning; the two are not shared |
| Is data the login page wrote to localStorage kept | Yes. Cookies and IndexedDB are cleared per domain, but the system WebView exposes no per-site API for clearing localStorage, so a plugin should avoid keeping credentials there |
| Are cookies attached automatically to later plugin requests | No. `host.http.request` injects no host credentials; the plugin must set the `Cookie` header itself |
| Where should the plugin keep them | Call `host.secrets.set` to store them in the plugin's own encrypted store (isolated by plugin ID) |

Recommended pattern: right after a successful login, serialize `cookies` into `host.secrets`; on every later request, read them back and build the header.

```js
// 1) Log in and persist to the plugin's private encrypted store
const r = await host.call('host.webview.login', {
  loginUrl: 'https://example.com/login',
  targetDomain: 'example.com',
  cookieName: 'session'
});
await host.call('host.secrets.set', {
  key: 'example_cookies',
  value: JSON.stringify(r.cookies)
});

// 2) Later requests: read back → build header → send
async function apiGet(path) {
  const { value } = await host.call('host.secrets.get', { key: 'example_cookies' });
  if (!value) throw new Error('not logged in');
  const cookieHeader = Object.entries(JSON.parse(value))
    .map(([k, v]) => `${k}=${v}`).join('; ');
  return host.call('host.http.request', {
    url: 'https://example.com' + path,
    headers: { Cookie: cookieHeader }
  });
}

// 3) On 401 / 403: drop the stale credential and run step 1 again
await host.call('host.secrets.delete', { key: 'example_cookies' });
```

::: tip Difference from `host.ui.openUrl`
`host.ui.openUrl` only opens a URL in the system browser and cannot read any cookies. Use this method when you need an in-app login and the resulting credential.
:::

### Secret store `host.secrets.*` (4)

Encrypted per-plugin key/value store, isolated by plugin ID.

| Method | Params | Returns |
| --- | --- | --- |
| `host.secrets.get` | `key` | `{ value }`, empty string when missing |
| `host.secrets.set` | `key`, `value` | `{ ok }` |
| `host.secrets.delete` | `key` | `{ ok }` |
| `host.secrets.list` | — | `{ keys: [...] }`, names only |

Before writing, `host.secrets.set` / `delete` validate the existing store file; if it is corrupted or has an unsupported schema version they return `STORAGE_FAILED` and do not overwrite or clear existing data.

### Overlays `host.overlay.*` (4, requires `overlay` declared and the app's system overlay permission; the first create records the plugin grant automatically)

| Method | Params | Notes |
| --- | --- | --- |
| `host.overlay.create` | `surface` (a surface id from the manifest), optional position / size | shows a declared overlay |
| `host.overlay.update` | `overlayId`, size / position | updates |
| `host.overlay.close` | `overlayId` or `surface` | closes |
| `host.overlay.postMessage` | `overlayId` or `surface`, `payload` | sends to the overlay page |

Messages from an overlay page come back to the process as the `overlay.message` handler.

### Host permissions and other interactions (`host.permissions.*`, workspaces, question cards)

| Method | Params | Returns |
| --- | --- | --- |
| `host.permissions.request` | `sessionId` (≤ 1024, must be a session of the current workspace or this plugin's external session), `requestId` (≤ 256, unique per plugin while pending), `title` (≤ 200), `description` (≤ 4000), `operation` (object, ≤ 8000 chars; `kind` ≤ 100 labels the card), `timeoutMs` (1 s – 10 min, default 2 min) | `{ decision }`: `allow` / `deny` / `cancel`; on timeout `reason: "timeout"` |
| `host.permissions.cancel` | `requestId` (≤ 256) | `{ cancelled }`; `false` for unknown or already finished requests |
| `host.askUser.pick` | `sessionId`, `title?` (≤ 200), `options: [{ id, label, description? }]` (1–20 items; non-empty unique `id` ≤ 100, non-empty `label` ≤ 200, `description` ≤ 500), `version?` (default 1) | host-rendered single-select picker; returns `{ selected }` (option id) or `{ canceled: true }`; `version > 1` returns `{ status: "UNSUPPORTED" }` |
| `host.sessions.upsert` | `sourceId`, `sessions` (or `items`): session array, max 1000 items | Adds or replaces the listed sessions by `sessionId`, preserving other existing sessions; returns `{ ok, count }` |
| `host.sessions.replaceAll` / `remove` / `setLoading` / `setError` / `setThinking` | same fields as the matching `host.sessionSource.*` method | upstream naming, identical behavior |
| `host.workspaces.set` / `host.workspaces.upsert` | `backendId`, `items` (or `workspaces`): `[{ id, name, path, type?, available?, group?, capabilities? }]`, up to 500 items | `set` replaces and `upsert` merges by `id` the plugin execution backend's workspaces; `backendId` must be declared in this plugin's `executionBackends`; returns `{ ok, count }` |
| `host.workspaces.remove` | `backendId`, `workspaceIds`: `string[]`, up to 500 items | Deletes workspaces by `id` and syncs the sidebar; returns `{ ok, count }` |
| `host.workspaces.setDefaultModel` | `backendId`, `workspaceId?`, `providerId`, `model` | Sets the default model for a plugin execution backend workspace (`workspaceId` omitted or blank means backend-level); `backendId` must belong to this enabled plugin, `providerId` must be this plugin's provider (`plugin:<pluginId>:<localId>`) and `model` must be non-empty; returns `{ ok: true, backendId, workspaceId?, providerId, model }` |
| `host.workflows.readAttachment` | `attachmentId`, `turnId`, `offset?` (default 0), `maxBytes?` (default and max 256 KiB) | Reads a staged turn attachment in chunks; returns `{ data, offset, size, eof, name, mimeType }` with Base64 `data`; throws `ATTACHMENT_EXPIRED` when the handle is invalid |
| `host.sessions.requestQuestion` | `sessionId`, `requestId`, `questions: [{ question, header?, options: [{ label, description? }], multiSelect? }]`, `timeoutMs?` | shows question cards in the session (same UI the model uses); each question takes 2–4 options and the host appends an "Other" free-text choice. Returns `{ requestId, sessionId, status, answers?, reason? }` with `status` being `answered` / `dismissed` / `cancelled` / `timeout`; a duplicate in-flight `requestId` throws `REQUEST_EXISTS`, and at most 3 requests may wait per session |
| `host.sessions.cancelQuestion` | `sessionId`, `requestId` | withdraws your own unanswered request; returns `{ requestId, sessionId, status, cancelled }`, with `status: "not_found"` when there is nothing to cancel |

The app renders the card with the plugin's name on it; it is valid once, creates no permanent grant and cannot override DENY / PLAN for host tools; it is cancelled on workspace switch, session removal or plugin disable.

### MCP and diagnostics (1)

| Method | Notes |
| --- | --- |
| `host.mcp.status` | MCP server connection status |
| (`host.tools.list` already listed) | — |
