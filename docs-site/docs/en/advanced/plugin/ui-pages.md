---
description: "AiVerse Docs — Plugin Pages and Host Interfaces: Pages work best in Vue 3 + TypeScript, built to HTML that the WebView loads. Through the host-injected wi…"
---

# Plugin Pages and Host Interfaces

Pages work best in **Vue 3 + TypeScript**, built to HTML that the WebView loads. Through the host-injected `window.aicode` bridge a page reads and writes data, runs commands and subscribes to changes; the source layout is in [page build](/en/advanced/plugin/source-build#page-build).

This page covers entry behavior and the page bridge. Manifest fields and slot values are all in the [plugin.json manifest reference](/en/advanced/plugin/manifest).

## Page entries

| Type | Declared in | Entry point | Typical use |
| --- | --- | --- | --- |
| Workspace tool | `contributes.workspaceTools` | Right-side project tool drawer, opened after the user adds it | Build, clean, deploy, project status |
| Slot entry | `contributes.uiEntries` | Settings group, sidebar footer, chat top bar menu, empty-state suggestions, session long-press, file tree long-press, editor selection menu, backup page | Memory management, quick actions, tool panels |
| Plugin configuration page | `configPage` | Plugin detail under **Settings → Plugins** | The plugin's own parameters, keys, switches |

All three share one bridge and one theme; they differ in where the entry sits and in lifecycle.

### Workspace tools

Declare `pageFile` with `contributes.workspaceTools` per [workspace tool fields](/en/advanced/plugin/manifest#contribution-types). Users add it in the right-side project tool drawer, open the page and trigger the actions it offers.

Use `aicode.bash` for short commands and a shared terminal for long-running work; see [commands and terminal](#commands-and-terminal).

### Slot entries

`contributes.uiEntries` attaches pages or actions to fixed host positions. `page` opens HTML, `handler` calls the runtime's `ui.invoke`; slot values, entry counts and combination rules are in [slot fields](/en/advanced/plugin/manifest#contribution-types). `backup.data` is a data slot for the backup page: it appears under "Choose data to export" after backup permission is granted and participates in export/restore; see [backup and restore events](/en/advanced/plugin/hooks#hooks-35-events).

Actions in `editor.selection.menu` may declare `when` to show only for certain file extensions or names; JSON formatting, for example, only appears for `.json` / `.jsonc` files. Filter fields are in [slot fields](/en/advanced/plugin/manifest#contribution-types), and actions without `when` always show.

Action entries may set `confirm: true` to ask before running. When a handler returns `{message: "..."}` the host shows a toast; failures should throw and the SDK converts them into a JSON-RPC error. Action `args` carry `entryId`, `slot`, plus whatever the slot provides: `sessionId`, `path`, `isDirectory`, `selection`, `language`, `lineStart`, `lineEnd`. Editor selection actions additionally carry `startColumn`, `endColumn`, `selectionTruncated`, `editorSessionId`, `documentVersion`, and the document's `lineCount`, `dirty`, `documentText`; `documentText` is the whole current editor buffer (possibly including unsaved edits) and is omitted with `documentTruncated: true` above 1M characters. Handlers may call `host.*`.

Editor selection actions may also return `edits` to modify the open file directly:

```json
{
  "message": "Formatted",
  "edits": [
    {"startLine": 1, "startColumn": 1, "endLine": 1, "endColumn": 5, "newText": "foo"}
  ]
}
```

Coordinates are 1-based lines and columns with a half-open `end`; at most 100 edits per call, 1M characters per edit and 2M in total. The host validates against the `documentVersion` captured when the action started and rejects out-of-range or overlapping ranges; any failed check abandons the whole batch with a message instead of a partial write. `edits` only change the editor buffer and never touch disk until the user saves; they apply to `editor.selection.menu` actions only.

An action entry in `chat.input.toolbar` may also return an Adaptive Card as the whole result or in a `card` field. The host shows it in a titleless bottom sheet; on the first tap and automatic refreshes the handler receives the common action-entry arguments plus `context` (without `kind`), and buttons with `action: "submit"` call the same handler again with `kind: "action"`, `action.id` and `formValues`, replacing the sheet content with the returned card; `openUrl` / `copy` buttons also work. See [custom dashboard handler](/en/advanced/plugin/tools-runtime#custom-dashboard-handler) for argument details.

The plugin group at the sidebar footer starts collapsed: tap the header to expand, and content beyond the height limit scrolls inside the group; when the top bar menu has no plugin items the whole section hides.

Entries appear right after install and disappear when the plugin is disabled or uninstalled. On large screens, pages opened from the sidebar, top bar, session menu or file tree render in the right-side workbench, settings entries follow the settings page's own split layout, narrow screens use a fullscreen page, and editor selection entries open in the editor's floating menu.

`path` for file tree and editor actions is a real path of the current execution environment: a container path in local mode, a remote server path over SSH, usable directly with `host.fs.*`; directory entries also carry `isDirectory`.

### Plugin configuration pages

Point `configPage` at the page per [configuration page fields](/en/advanced/plugin/manifest#contribution-types).

The configuration page only appears in the plugin detail under **Settings → Plugins**, switched by a segmented control alongside native items such as enable and uninstall, and never mixes into the settings main menu. It fits API keys, switches and options, and loads only when the plugin is enabled and the configuration tab is first opened; scripts never run early while the native tab is showing. Disabling, uninstalling or replacing the install invalidates the old page bridge and cancels its in-flight tasks, file subscriptions and model streams; after re-enabling, reopen the page, since the old bridge never regains authorization.

### One loader, many views

Several entries can share an HTML shell and bootstrap:

1. Point `uiEntries[].page` and `configPage` at the same HTML loader.
2. Distinguish entries with `aicode.context().pageId`, which is `config` for the configuration page.
3. Pick a Vue Router hash route per entry, splitting each view into its own `.vue` file with shared styles.

The host still creates one page bridge and cache per entry, so each entry can open its own view directly.

## Loading assets

The full HTML shell is in [page build](/en/advanced/plugin/source-build#html-shell). `/__aicode/theme.css` provides theme variables and `/__aicode/aicode.js` injects the page bridge; Vue, Vue Router, the component library and styles are all bundled with the plugin.
Page entries use packaged `.html` / `.htm`, and assets load through the host virtual domain; size limits are in [install limits](/en/advanced/plugin/packaging#install-limits).

## Page routing

Pages that need routing install and bundle `vue-router` themselves:
```ts
import { createRouter, createWebHashHistory } from 'vue-router';

const router = createRouter({
  history: createWebHashHistory(),
  routes: [{ path: '/', component: HomeView }]
});
```

Place `<router-view>` in the component. Hash mode is mandatory: paths generated by `createWebHistory()` are intercepted as WebView main frame navigation. Back handling is in [back key](#back-key).

## Security boundaries and asset caching

Plugin pages run under the virtual domain `https://appassets.androidplatform.net`, and the host constrains script origins and bridge visibility:

- Page scripts must ship with the package. HTML responses carry `Content-Security-Policy` with `script-src` limited to the virtual domain and inline scripts; remote scripts, `<iframe>` and `<object>` are blocked outright. For network access use `fetch` / `XMLHttpRequest` (`connect-src` allows http/https) or `aicode.http.request`.
- The `window.aicode` bridge only applies to the virtual domain main frame. When the WebView supports WebMessageListener the host checks `isMainFrame` and the origin scheme/host in the callback, dropping calls from sub frames and other origins; without system support it falls back to `addJavascriptInterface`, where the bridge is visible to every frame and security rests on the CSP above allowing only packaged scripts.
- Package assets and host `/__aicode/` assets cache bytes in-process so each intercepted request avoids disk I/O: package assets key on canonical path + mtime + size, host assets on path, with an LRU cap of about 64 entries / 8 MiB. Responses still carry `Cache-Control: no-store`, so a same-version override and an APK update never hit a stale browser cache; `/__aicode/theme.css` is generated per theme and never cached.

## Host interfaces

Host requests return promises and reject with an Error carrying `code` and `message`. `events.on` returns the unsubscribe function synchronously, while the promise from `ui.onBack` resolves to one. Every host request verifies the page's plugin is still enabled and belongs to the same install, so pages from a disabled or replaced install can no longer use host capabilities.

TypeScript pages can use the SDK's `@jieapi/plugin-sdk/page` entry, which declares `window.aicode` per this page's method table and types payloads for events such as `fs.changed` and `chat.run.finished`; setup is in [page type hints](/en/advanced/plugin/source-build#page-type-hints).

### Basics

| Method | Effect |
| --- | --- |
| `aicode.context()` | Returns `pluginId`, `pageId`, `slot`, `sessionId`, `path`, `isDirectory`, `selection`, `language`, `lineStart`, `lineEnd`, `version`, `languageTag`, `theme`, `workspaceName`, `contextKey`, `visible`, `home`, `workspace`, `dataDir`; unused fields are omitted |
| `aicode.toast(message)` | Lightweight toast |
| `aicode.tip({title?, text, action?{label, handler}})` | Shows a dismissible tip bar in the conversation; the button callback matches the plugin process `handler` |
| `aicode.app.isForeground()` | Whether the app is in the foreground (some Activity is STARTED) |
| `aicode.ui.close()` | Closes the plugin page and returns to where it opened from (settings page, sidebar or chat page of the top bar entry) |
| `aicode.ui.setOverlay(visible, rect)` | Opens or closes an in-page fullscreen layer and reports its rectangle; the host punches that hole in the global background |
| `aicode.ui.onBack(handler)` | Takes over in-page back; `handler` returns `true` synchronously when handled, and the promise resolves to an unregister function |
| `aicode.applyTheme(variables)` | Sets CSS variables and emits an `aicode:theme` event |
| `aicode.style.getTokens()` / `setTokens(tokens)` / `clearTokens()` | Read and write this plugin's runtime appearance tokens (radii, opacity, colors); changes apply to host components immediately — see [style tokens](/en/advanced/plugin/contributions#style-runtime-appearance-tokens-since-108) |

Ordinary pages use the `AicodePageContext` type; overlay pages return `AicodeOverlayContext` with only `pluginId`, `overlayId`, `pageId`, `version`, `density`. In TypeScript, `'overlayId' in context` distinguishes them; overlay capabilities are in [overlay pages](/en/advanced/plugin/overlay#overlay-pages).

### Files

| Method | Effect |
| --- | --- |
| `aicode.fs.read(path, options?)` | Reads a file, returns `{content, size, returned, nextOffset}`; `options.offset` / `options.limit` read a byte window, and omitting `limit` on a file over 512 KiB fails with `TOO_LARGE` |
| `aicode.fs.write(path, content, options?)` | Writes a file atomically |
| `aicode.fs.list(path, options?)` | Lists a directory, returns `{entries: [{name, isDir, size}]}` |
| `aicode.fs.delete(path, options?)` | Deletes a file or directory |
| `aicode.fs.stat(path, options?)` | Returns `{exists, isDir, size}` |
| `aicode.fs.mkdir(path, options?)` | Creates a directory, including parents |
| `aicode.fs.rename(from, to, options?)` | Moves or renames; returns `FILE_EXISTS` when the target exists |
| `aicode.fs.copy(from, to, options?)` | Copies a file or directory; `options.overwrite` defaults to false |
| `aicode.fs.append(path, content, options?)` | Appends text; the file may not exceed 1 MiB in total |
| `aicode.fs.readBinary(path, options?)` | Reads binary, returns `{base64, size}`; capped at 512 KiB |
| `aicode.fs.writeBinary(path, base64, options?)` | Writes Base64 binary; capped at 1 MiB |
| `aicode.fs.watch(path, options?, handler)` | Subscribes to a file source; the promise resolves to an unsubscribe function |

File paths are real absolute paths of the current execution environment: container paths locally, remote server paths over SSH. `~` expands to the current home, and bare relative paths attach to the workspace root. Each plugin has a stable virtual root `data://` for its own data directory, independent of plugin ID and execution environment.

| Location | Path form | Access |
| --- | --- | --- |
| Plugin data directory, cleared on uninstall | `data://…` or `context().dataDir` | Read and write |
| Current workspace | `context().workspace` | Read and write |
| AI configuration directory | `context().home + '/.aiverse'` | Read and write |
| Any other container or server path | The absolute path itself | Read and write |

A single read is capped at 512 KiB, a write at 1 MiB, and directory listings return at most 500 entries. In local mode the host only maps the container rootfs, the workspace and `~/.aiverse`, so other private app directories have no container path and are unreachable.

File methods accept `{contextKey}` and an optional `channel` (`follow` default / `local` local PRoot / `remote` current SSH server, which requires remote mode) in their `options` argument (`options` is the second argument for `fs.watch`), except that the page wrappers `aicode.fs.rename` and `aicode.fs.copy` currently forward only `contextKey` (`copy` also forwards `overwrite`) and not `channel`. When the context has changed the request returns `STALE_CONTEXT`, blocking operations of an old project still queued:

```js
const ctx = await aicode.context();
const file = await aicode.fs.read(ctx.workspace + '/README.md', {contextKey: ctx.contextKey});
```

### Commands and terminal

| Method | Effect |
| --- | --- |
| `aicode.bash(command, options?)` | Runs a one-shot command in the selected channel's workspace, returns `{output, exitCode, truncated}`; `options.timeout` is in seconds, default 30, max 300; `options.channel` optional |
| `aicode.terminal.run(command, options?)` | Creates a shared terminal tab bound to the creating channel, returns `{tabId, state}`; `options.title` and `options.channel` optional |
| `aicode.terminal.poll(tabId, offset)` | Returns `{output, offset, state, exitCode?, truncated}`; `state` is `running` / `finished` / `cancelled` |
| `aicode.terminal.stop(tabId)` | Sends Ctrl-C; closes the tab if it has not exited after 2 seconds |
| `aicode.terminal.close(tabId)` | Closes the tab |
| `aicode.terminal.write(tabId, text, options?)` | Writes input plus a newline; `options.appendNewline` defaults to true, text capped at 4000 characters |
| `aicode.terminal.list()` | Lists tabs created by this plugin as `{tabId, title, command, state}` |

`aicode.bash` fits short commands such as version checks and status queries and must not start resident processes or interactive programs. `options.channel` on file, watch, command and terminal methods (`follow` / `local` / `remote`) affects only that call without changing global execution mode; invalid values fail with `PARAM_INVALID`, and unsupported channels fail with `CHANNEL_UNAVAILABLE`. The terminal page initializes the command environment; before that, the exit code is `null` and the output contains a hint. In remote mode an explicit `local` binds no local workspace and falls back to the local container HOME as the workspace root.

Terminal output polls by offset; the host keeps only the latest 128 KiB and sets `truncated` beyond that. Closing a page never stops a command; disabling or uninstalling the plugin closes every tab it created.

Tabs are hidden from the terminal page by default; users can enable **Settings → Terminal settings → Show plugin runs**. A tab belongs to the plugin that created it, and other plugins and AI terminal tools may not touch it.

### Sessions and messages

Plugins can create sessions in the current workspace, read sessions and messages, and send a user message to start an AI turn. Sent messages take exactly the same path as manual input: they persist, enter context, consume tokens, and pass tool approvals, PLAN/AUTO modes, hooks and queues without bypassing host approval.

| Method | Effect |
| --- | --- |
| `aicode.chat.listSessions(options?)` | Returns `{sessions}`; `options.includeSubagents` defaults to false, `options.limit` defaults to 50 with a max of 200 |
| `aicode.chat.createSession(options?)` | Returns `{session}`; `options.title` up to 100 characters, `options.mode` supports `build` / `plan` / `auto` |
| `aicode.chat.listMessages(sessionId, options?)` | Returns `{sessionId, messages, hasMore}`; `options.limit` defaults to 50 with a max of 200, `options.before` / `options.after` are millisecond timestamps and mutually exclusive |
| `aicode.chat.sendMessage(sessionId, text, options?)` | Appends a user message and starts an AI turn (queues while busy); `text` up to 32000 characters; `options.interject: true` delivers a user interjection into a busy session instead; returns `{sessionId, accepted, messageId}` |
| `aicode.chat.listQueuedMessages(sessionId)` | Returns `{sessionId, messages: [{messageId, text, createdAt, position}]}` for the pending queue |
| `aicode.chat.cancelMessage(sessionId, options?)` | `options.messageId` cancels one queued message, `options.all: true` clears the queue; returns `{sessionId, cancelled}`; providing neither fails with `PARAM_INVALID`, and `MESSAGE_NOT_FOUND` is returned when nothing matches |
| `aicode.chat.editMessage(sessionId, messageId, text)` | `text` must be non-empty and up to 32000 characters; prefers a queued message (`queued: true`), otherwise edits a persisted user message (`queued: false`; fails with `MESSAGE_NOT_EDITABLE` when not editable, `MESSAGE_NOT_FOUND` when missing) |
| `aicode.chat.sendFile(sessionId, path, options?)` | Reads and sends an attachment; optional `options.name` / `options.mimeType` / `options.text` (omitted `text` uses the host default file notice) and `options.channel` (`follow` / `local` / `remote`, default `follow`); returns `{sessionId, messageId, fileName, path, sizeBytes, accepted}`; a missing or non-file path fails with `NOT_FOUND`, exceeding the send-file size limit fails with `TOO_LARGE` |
| `aicode.chat.setDraft(text, options?)` | Writes text into the input box; `options.sessionId` defaults to the current session and `options.append` appends. The page wrapper currently does not forward `options.at: "cursor"` (only process-side `host.chat.setDraft` supports it). Requires a live chat page |
| `aicode.chat.stop(sessionId)` | Stops the running AI turn of that session |
| `aicode.chat.openSession(sessionId)` | Switches the chat page to that session |
| `aicode.chat.getSession(sessionId)` | Returns one session |
| `aicode.chat.renameSession(sessionId, title)` | Renames; title up to 100 characters |
| `aicode.chat.pinSession(sessionId, pinned)` | Pins or unpins |
| `aicode.chat.deleteSession(sessionId)` | Returns `{sessionId, accepted}`, meaning the delete request is queued; the chat page cancels in-flight work and deletes the session and messages |
| `aicode.chat.getRunState(sessionId)` | Returns `{sessionId, run, queuedCount}` where `run` has `running`, `status`, `startedAt`, `finishedAt`, `error?` and `queuedCount` is the pending queue length |
| `aicode.chat.waitForRun(sessionId, options?)` | Waits for the turn to finish; `options.timeoutMs` defaults to 120000, range 1000–600000; returns `{sessionId, timedOut, run}` |
| `aicode.chat.listApprovals(sessionId)` | Returns `{sessionId, tool, question, plan}` for pending tool, question and plan approvals (`null` when absent) |
| `aicode.chat.resolveToolApproval(sessionId, requestId, choice)` | `choice` is `once` / `always` / `reject` (aliases: `allow` = `once`, `deny` = `reject`); `always` only when rememberable, otherwise `NOT_REMEMBERABLE` |
| `aicode.chat.resolveQuestion(sessionId, requestId, answers)` | `answers` is `[{question, selected: [...], customText?}]` |
| `aicode.chat.resolvePlanApproval(sessionId, requestId, choice)` | `choice` is `approve` / `refine` (`reject` is an alias for `refine`) |

Session and message reads are limited to the current workspace; session IDs from other workspaces return `SESSION_FORBIDDEN`. `sendMessage` / `sendFile` / `setDraft` / `stop` / `openSession` / `deleteSession` require a live chat page ViewModel (true whenever the app main UI exists), otherwise `CHAT_UI_UNAVAILABLE`; a full request queue returns `CHAT_BUSY`. Other common codes are `PLUGIN_INACTIVE`, `WORKSPACE_UNAVAILABLE`, `SESSION_NOT_FOUND`, `MODE_UNSUPPORTED` and `PARAM_INVALID`.

`sendMessage` only means the request was accepted and never waits for the AI. `sendFile` also accepts an optional `channel` (`follow` default / `local` / `remote` current SSH server) for reading the source file only; page file, terminal and `sendFile` methods use the same `options.channel` rules (except `rename` / `copy` noted above). Plugins can watch the page `chat.run.finished` event, the existing `agent.run.finished` hook (payload includes `sessionId`), or call `waitForRun` / `listMessages`. Message objects carry `id`, `role`, `content`, `timestamp`, `toolName`, `isError`, compaction markers, token counts, and optionally `reasoning` (up to 8000 characters), `toolCalls` (up to 50, each with arguments up to 4000 characters) and `attachments` (up to 20, without host local paths).

```js
const created = await aicode.chat.createSession({title: 'Plugin quick question', mode: 'build'});
await aicode.chat.openSession(created.session.id);
await aicode.chat.sendMessage(created.session.id, 'Describe the current project in one sentence');
```

AI turns started by `sendMessage` may call tools that need approval. While the plugin page is a fullscreen WebView the chat page dialog is invisible, so the plugin should declare `agent.permission.review` and render allow/deny cards in its page, or use `listApprovals` + `resolveToolApproval` to handle them inline. Plan approvals and `AskUserQuestion` go through `plan` / `question` with their resolve methods. Otherwise the turn stalls waiting for approval until the user acts or it times out.

Pages also receive `chat.run.started` / `chat.run.finished` events (payload with `sessionId`, `status`, `error?`), enough to tell whether a turn ended without any plugin runtime.

### Model handles

After declaring `contributes.modelAccess`, call `aicode.model.*` to use configured models directly. Method tables, message formats, stream events and the tool loop are in [model handles and streaming calls](/en/advanced/plugin/model-handles).

### Plugin providers

Use `aicode.providers.*` to register and maintain this plugin's providers; see [maintaining models and credentials](/en/advanced/plugin/shizuku-providers#models-and-credentials-maintained-by-the-plugin). This differs from `model.*`, which reads configured models, and needs no `contributes.modelAccess`.

### Tools and MCP

| Method | Effect |
| --- | --- |
| `aicode.tools.list(options?)` | Lists host-registered tools; `options.includeSchema` true adds parameter schemas |
| `aicode.tools.execute(name, args, options?)` | Executes one tool call on the plugin's behalf; `options.sessionId` / `context` / `timeoutMs` optional |
| `aicode.tools.pending(sessionId?)` | Returns `{approval}`; `approval` is `null` with no pending request |
| `aicode.tools.resolve(requestId, choice)` | Sends the approval decision, `choice` is `once` / `always` / `reject` |

`execute` accepts built-in and MCP tools only; with an ASK policy it suspends for the page to decide and never pops a chat page dialog. Pages should poll `pending`, render their own approval bar and call `resolve`.

Session namespaces, tool scope, result shapes and error codes are in [tool catalog and delegated execution](/en/advanced/plugin/tools-runtime#tool-catalog-and-delegated-execution); page approval usage is in [approval flow](/en/advanced/plugin/model-handles#approval-flow). `aicode.mcp.status()` returns MCP server connection state.

### System, secrets and network

| Method | Effect |
| --- | --- |
| `aicode.clipboard.read()` / `write(text)` | Reads or writes the system clipboard: read returns `{text}` (empty string when empty or non-text), write returns `{ok}`; capped at 1 MiB of UTF-8 bytes |
| `aicode.share.text(text, {title?})` | Opens the system share sheet; text up to 100000 characters |
| `aicode.share.image(path, {title?})` | Shares an image file from any currently accessible path; ≤ 20 MiB (remote/SSH paths are copied locally first); over limit returns `TOO_LARGE` |
| `aicode.share.file(path, {title?})` | Shares a file from any currently accessible path (no extension restriction); ≤ 20 MiB; missing paths or directories return `NOT_FOUND`, over limit returns `TOO_LARGE` |
| `aicode.ui.openUrl(url)` | Opens an http/https link in the system browser; up to 4096 characters |
| `aicode.app.info()` | Returns package name, version, SDK, language and foreground state |
| `aicode.log.write(level, message, {tag?})` | Writes host logs; `level` is `debug` / `info` / `warn` / `error`, body up to 2000 characters, `tag` defaults to `plugin:<pluginId>` and is capped at 64 characters |
| `aicode.secrets.get(key)` / `set(key, value)` / `delete(key)` / `list()` | Plugin-private encrypted key-value store; `key` must match `^[A-Za-z0-9._-]{1,64}$`, values up to 64 KiB of UTF-8; `get` returns `{value}` (empty string when missing), `set` / `delete` return `{ok}`, `list` returns only key names in `{keys}` |
| `aicode.http.request({url, method?, headers?, body?, timeout?})` | Host-proxied HTTP request; http/https only, no redirect following, no host credentials injected; response body capped at 1 MiB |

Secret values are encrypted with the Android Keystore and stored in the plugin private directory, with plaintext in memory only for the moment of use; never store API keys in plain `data://` files. HTTP headers come from the plugin itself, and plugins must keep secrets out of logs.

### Process calls

| Method | Effect |
| --- | --- |
| `aicode.invoke(handler, args)` | Calls a handler of the same plugin's resident process and returns its `result` |

Only the plugin process belonging to the current page's plugin can be called, never across plugins. `handler` must match `^[A-Za-z][A-Za-z0-9_.-]{0,63}$`; `args` is capped at 256 KiB (about 262144 characters) of JSON text, otherwise `TOO_LARGE`. The host starts the plugin runtime on demand and waits at most 60 seconds per call; a plugin without a runtime returns `RUNTIME_UNAVAILABLE`. Plugin processes must handle `ui.invoke`.

### Shizuku

Use `aicode.shizuku.exec` to run Android commands; declaration, authorization and parameters are in [Shizuku](/en/advanced/plugin/shizuku-providers#shizuku).

### Overlays

Use `aicode.overlay.*` to manage windows, sizes, dragging and messages; interfaces and overlay-specific limits are in [system overlays](/en/advanced/plugin/overlay).

### Events

| Method | Effect |
| --- | --- |
| `aicode.events.on(handler)` | Listens for plugin process events and host lifecycle events, returns an unsubscribe function |

Events cover plugin process pushes, the `fs.changed` file subscription, the `ui.lifecycle` page lifecycle, conversation runs, and host workspace, foreground and session state changes. Details are in [page styles, components and events](/en/advanced/plugin/ui-components).

## Back key

The back key is handled in this order:

1. The WebView's own history (hash routing, for example);
2. Handlers registered with `aicode.ui.onBack`, most recent first;
3. Closing the plugin page.

With multiple view layers, take over back with `onBack` and return `false` at the outermost layer so the host closes the page. A self-drawn top bar back button should call `aicode.ui.close()` on the home view and its own route back on sub views.

```js
const off = await aicode.ui.onBack(() => {
  if (drawerOpen) {
    drawerOpen = false;
    return true;
  }
  return false;
});
```

## Pages and processes

| Page (WebView) | Plugin runtime (container process) |
| --- | --- |
| Has a DOM, good for forms, lists, previews and interaction | No DOM, good for file work, background tasks and cross-page shared state |
| Reaches the execution environment through `aicode.fs` and other host bridges | Handles logic through the SDK's `hostCall` or its own capabilities |
| Calls same-plugin handlers with `aicode.invoke` | Answers `ui.invoke` and may push page events proactively |

Closing a page never stops the runtime; process reclamation and residency are in [runtime entry](/en/advanced/plugin/tools-runtime#runtime-entry). The Vue style for configuration pages is in [single-file components](/en/advanced/plugin/source-build#single-file-component).

Configuration that must survive uninstall belongs under the plugin's own namespace inside `context().home + '/.aiverse'`; `data://` data is cleared on uninstall.
