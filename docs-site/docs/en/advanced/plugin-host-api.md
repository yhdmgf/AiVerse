# Process-side host.* API

## Process-side host.* methods (87)

The process calls `{"jsonrpc":"2.0","id":"...","method":"host.xxx","params":{...}}`; the host replies with `result` or `error` (`error.code` is a stable code such as `PARAM_MISSING`, `PATH_DENIED`, `TOO_LARGE`, `PLUGIN_INACTIVE`). Method names correspond one-to-one with the SDK `HostMethodMap`, verified by `scripts/check-host-methods.mjs`.

### Files `host.fs.*` (11)

Paths are real absolute paths of the current execution environment: container paths in local mode (same as in the terminal), remote paths in SSH mode; `~` expands to home; bare relative paths attach to the workspace root; `data://` maps to the plugin's own data directory (cleared on uninstall). Per call: read ≤ 512 KiB, write ≤ 1 MiB, list ≤ 500 entries, path ≤ 1024 characters, protected roots cannot be modified.

| Method | Params | Returns |
| --- | --- | --- |
| `host.fs.read` | `path`, optional `offset` / `limit` (bytes) | `{ content, size, returned, nextOffset, truncated }`; without `limit`, a file over 512 KiB fails with `TOO_LARGE` |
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
| `host.bash` | `command` (≤ 4000 chars), `timeout` (seconds, default 30, max 300) | `{ output, exitCode, truncated }`; one-shot command in the current workspace |
| `host.terminal.run` | `command`, `title` (≤ 120) | `{ tabId, state }`; new tab in the shared terminal, survives page close |
| `host.terminal.poll` | `tabId`, `offset` | `{ output, offset, state, exitCode?, truncated }` |
| `host.terminal.write` | `tabId`, `text`, `appendNewline` (default true) | `{ ok }` |
| `host.terminal.stop` | `tabId` | sends Ctrl-C; closes the tab if it does not exit in time |
| `host.terminal.close` | `tabId` | closes the tab |
| `host.terminal.list` | — | tabs created by this plugin and their state |
| `host.shizuku.exec` | `command`, `timeout` (seconds, default 120) | `{ output, exitCode, truncated }`; requires `shizuku` declared and granted |

### SSH (2, requires `ssh` declared and granted)

| Method | Params | Returns |
| --- | --- | --- |
| `host.ssh.list` | — | servers the user configured: `[{ id, name }]` |
| `host.ssh.exec` | `serverId`, `command`, `timeout` (seconds, default 120) | `{ output, exitCode, truncated }`; dedicated connection, closed afterwards |

### Port mappings (3)

| Method | Params | Returns |
| --- | --- | --- |
| `host.ports.forward` | `requestedPort` (required), `targetHost` (default 127.0.0.1), `targetPort` (default = requestedPort) | `{ localPort }` |
| `host.ports.close` | `port` (the requestedPort) | `{ closed }` |
| `host.ports.list` | — | `[{ requestedPort, localPort }]` |

All mappings of a plugin are released when its process exits.

### Chat and sessions `host.chat.*` (17)

All scoped to the current workspace.

| Method | Params | Returns |
| --- | --- | --- |
| `host.chat.listSessions` | `includeSubagents` (default false), `limit` | `{ sessions: [...] }` |
| `host.chat.createSession` | `title?`, `mode?` | `{ session }` |
| `host.chat.listMessages` | `sessionId`, `limit`, `before` / `after` (timestamps, mutually exclusive) | `{ sessionId, messages, hasMore }` |
| `host.chat.sendMessage` | `sessionId`, `text` | `{ sessionId, accepted }`; actually sends a conversational turn |
| `host.chat.setDraft` | `sessionId?`, `text`, `append` (default false) | `{ accepted }` |
| `host.chat.stop` | `sessionId` | `{ accepted }` |
| `host.chat.openSession` | `sessionId` | navigates to the session |
| `host.chat.getSession` | `sessionId` | `{ session }` |
| `host.chat.renameSession` | `sessionId`, `title` | `{ ok, session }` |
| `host.chat.pinSession` | `sessionId`, `pinned` | `{ ok, session }` |
| `host.chat.deleteSession` | `sessionId` | `{ accepted }` |
| `host.chat.getRunState` | `sessionId` | `{ sessionId, run }` |
| `host.chat.waitForRun` | `sessionId`, `timeoutMs` | `{ sessionId, timedOut, run }` |
| `host.chat.listApprovals` | `sessionId` | `{ tool, question, plan }`, `null` when absent |
| `host.chat.resolveToolApproval` | `sessionId`, `requestId`, `choice` (`once` / `allow` / `always` / `reject` / `deny`) | `{ ok }`; `always` on a non-rememberable request fails with `NOT_REMEMBERABLE` |
| `host.chat.resolveQuestion` | `sessionId`, `requestId`, `answers: [{ question, selected: [...], customText? }]` | `{ ok }` |
| `host.chat.resolvePlanApproval` | `sessionId`, `requestId`, `choice` | `{ ok }` |

### Model handles `host.model.*` (7, requires `modelAccess`)

The plugin never sees API keys; requests go through the host adapter and count against the channel's usage. Each plugin may hold at most 16 handles and 8 concurrent streams; a `start` request is ≤ 3 Mi characters, and `read` returns at most 500 events per call with a maximum 20-second wait.

| Method | Params | Returns |
| --- | --- | --- |
| `host.model.listProviders` | — | `{ providers: [{ id, name, type, enabled, hasKey, isPlugin, isDefault, defaultModel, selectedModel, modelCount }] }`; no keys, URLs, custom headers or proxies |
| `host.model.listModels` | `providerId` | `{ providerId, models: [...], truncated? }`; offline |
| `host.model.create` | `providerId`, `model?`, `systemPrompt?`, `params?`, `name?` | `{ handle }`; `params` supports `temperature`, `maxOutputTokens`, `reasoningEffort` |
| `host.model.start` | `handleId`, `messages`, `tools?`, `systemPrompt?`, `params?` | `{ streamId }` |
| `host.model.read` | `streamId`, `cursor` (default 0), `maxEvents`, `waitMs` | `{ streamId, events, cursor, done, status?, final?, error? }`; event types `text` / `reasoning` / `retry` / `keySwitch` / `usage` |
| `host.model.cancel` | `streamId` | `{ ok }` |
| `host.model.close` | `handleId` | `{ ok }` |

### Plugin provider maintenance `host.providers.*` (5)

Only affects providers the calling plugin registered through `contributes.providers`.

| Method | Params | Notes |
| --- | --- | --- |
| `host.providers.listModels` | `providerId` | current model list of that provider |
| `host.providers.addModel` | `providerId`, `model`, `options.contextTokens?` | appends a model; duplicates succeed; auto-selected when none is selected |
| `host.providers.deleteModel` | `providerId`, `model` | deletes; falls back if the selected model was removed |
| `host.providers.setModelContext` | `providerId`, `model`, `contextTokens` | sets the context window |
| `host.providers.setApiKey` | `providerId`, `apiKey` | single key; empty string clears; stored encrypted, never echoed |

### Host tools (4)

| Method | Params | Notes |
| --- | --- | --- |
| `host.tools.list` | `includeSchema` (default false) | host AI tools and MCP server status (read-only) |
| `host.tools.execute` | `name`, `arguments`, `timeoutMs?`, session context | runs a built-in / MCP tool; `plugin__` tools and session-bound tools are not allowed; subject to the permission policy, suspends for user approval when needed. **The in-app browser is the built-in `browser` tool**: `arguments` looks like `{ "action": "navigate", "url": "https://example.com" }`; actions are `navigate` / `click` (`selector`) / `type` (`selector` + `text`) / `getText` / `screenshot` / `evaluate` (`script`) / `scroll` / `back` / `forward` / `reload`, returning a JSON text result; calls go through tool authorization in the current session exactly like the AI calling the `browser` tool itself |
| `host.tools.pending` | `sessionId` | pending approval requests initiated by this plugin: `{ approval }` |
| `host.tools.resolve` | `requestId`, `choice` | relays the user's choice (only for requests this plugin initiated) |

### Session source pushes `host.sessionSource.*` (6, requires `sessionSources`)

See [Session source protocol](plugin-session.md#session-source-protocol).

### System capabilities (13)

| Method | Params | Notes |
| --- | --- | --- |
| `host.clipboard.read` | — | `{ text }` |
| `host.clipboard.write` | `text` | `{ ok }` |
| `host.share.text` | `text`, `title?` | system share, text |
| `host.share.image` | `path`, `title?` | share a workspace image (≤ 20 MiB) |
| `host.share.file` | `path`, `title?` | share a workspace file (≤ 20 MiB) |
| `host.ui.openUrl` | `url` (http / https) | **Opens in the system browser only**, never inside the app; to drive the in-app (sidebar) browser use `host.tools.execute` with the `browser` tool below |
| `host.webview.login` | `loginUrl`, `targetDomain` / `cookieName` / `timeoutMs` / `localStorageKeys` (or `url` + `cookieUrls`) | opens the login page in-app and captures that domain's cookies (incl. HttpOnly); requires user confirmation and a domain allowlist; cookies live in memory only and, once the login page closes, are cleared host by host under the target domain and its subdomains; cancel throws `LOGIN_CANCELED`; returns `{ url, finalUrl, cookies }` |
| `host.app.info` | — | `{ packageName, versionName, versionCode, sdkInt, languageTag }` |
| `host.app.isForeground` | — | boolean |
| `host.log` | `level`, `message`, `tag?` | writes to the app log |
| `host.notify` | `title`, `body`, `key?` | system notification; each plugin has its own tag and never overrides others |
| `host.tip` | `text`, `title?`, `action?: { label, handler }` | in-chat tip banner; bounded queue, one per plugin; the button invokes `handler` via `tool.invoke` |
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
| `loginUrl` | yes (or legacy `url`) | Login page URL, must be http / https, and its host must equal `targetDomain` or be a subdomain of it |
| `targetDomain` | no | Domain used to decide login completion; only cookies of this domain and its subdomains are returned. Defaults to the first host in `cookieUrls`, then to the host of `loginUrl`. Legacy alias `cookieUrls` (array) |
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

### Overlays `host.overlay.*` (4, requires `overlay` declared and granted)

| Method | Params | Notes |
| --- | --- | --- |
| `host.overlay.create` | `surface` (a surface id from the manifest), optional position / size | shows a declared overlay |
| `host.overlay.update` | `overlayId`, size / position | updates |
| `host.overlay.close` | `overlayId` or `surface` | closes |
| `host.overlay.postMessage` | `overlayId` or `surface`, `payload` | sends to the overlay page |

Messages from an overlay page come back to the process as the `overlay.message` handler.

### Native permission card `host.permissions.*` (2)

| Method | Params | Returns |
| --- | --- | --- |
| `host.permissions.request` | `title` (≤ 200), `operation` (object, ≤ 8000 chars; `kind` labels the card), `timeoutMs` (1 s – 10 min, default 2 min) | `{ decision }`: `allow` / `deny` / `cancel`; on timeout `reason: "timeout"` |
| `host.permissions.cancel` | `requestId` | cancels |
| `host.askUser.pick` | `sessionId`, `title?`, `options: [{ id, label, description? }]`, `version?` | host-rendered single-select picker; returns `{ selected }` (option id) or `{ canceled: true }`; `{ status: "UNSUPPORTED" }` when the protocol version is unsupported |

The app renders the card with the plugin's name on it; it is valid once, creates no permanent grant and cannot override DENY / PLAN for host tools; it is cancelled on workspace switch, session removal or plugin disable.

### MCP and diagnostics (2)

| Method | Notes |
| --- | --- |
| `host.mcp.status` | MCP server connection status |
| (`host.tools.list` already listed) | — |
