---
description: "AiVerse Docs — Page Bridge & Slot Entries: Plugin pages (slot page, workspaceTools.pageFile, configPage, overlay page) are loaded by the host WebView; ass…"
---

# Page Bridge & Slot Entries

## Page bridge (100 host branches)

Plugin pages (slot `page`, `workspaceTools.pageFile`, `configPage`, overlay `page`) are loaded by the host WebView; assets are served only through the virtual domain:

- `https://appassets.androidplatform.net/plugin/` → plugin install directory;
- `https://appassets.androidplatform.net/__aicode/` → host UI assets;
- the local filesystem is never exposed.

Page CSP: scripts only from the package or inline; styles, images and fonts may use https; `connect-src` allows http / https; **iframes, objects and remote scripts are blocked**; page assets bypass the browser cache so a plugin update never keeps serving stale content.

### Including and calling

```html
<script src="/__aicode/aicode.js"></script>
<script src="/__aicode/vue.global.prod.js"></script>
<script src="/__aicode/aicode-ui-vue.js"></script>
<link rel="stylesheet" href="/__aicode/ui.css">
```

The host exposes `window.aicode`. Bridge calls return a Promise (except subscription APIs that return an unsubscribe/subscription function such as `events.on`, `ui.onBack`, and `fs.watch`, and the synchronous `applyTheme`); the low-level entry is `window.aicode.call(method, params)`, which also reaches branches without a dedicated wrapper such as `webview.login`. Rejections carry an Error with a `code` identical to the process-side codes.

```js
const ctx = await window.aicode.context();
await window.aicode.toast('Synced');
const out = await window.aicode.bash('ls -1', { timeout: 10 });
await window.aicode.ui.openUrl('https://example.com');
window.aicode.events.on((event) => console.log(event.name, event.payload));
```

### Host UI assets

| Asset | Purpose |
| --- | --- |
| `aicode.js` | page bridge script |
| `vue.global.prod.js` | global Vue build |
| `aicode-ui-vue.js` | host UI component library (load Vue first) |
| `ui.css` | host UI styles |
| `theme.css` | Virtual path `/__aicode/theme.css`: CSS variables generated live from the current theme (see the next section) |
| `eruda.min.js` | in-page debug console |
| `markdown/` | Markdown rendering assets |

### Page Styling and Theme Variables

After loading `ui.css`, the class set below gives pages the same look as the app's settings screens (sizes match the Compose components, so you do not have to invent indentation or box sizes):

| Layer | Class | Styles provided by the host |
| --- | --- | --- |
| Page root | `.aicode-page` | Column flex, min-height 100%, page background; **no padding of its own** |
| Header | `.aicode-page-header` / `.aicode-page-title` | Sticky, 64 high, title 22 (scales with font size), single line with ellipsis |
| Group | `.aicode-group` / `.aicode-group-header` | Column flex, group title 13 |
| Card | `.aicode-card` | Card surface, radius 14, no border, overflow clipped |
| List row | `.aicode-row` | Padding 11 vertical / 16 horizontal; icon 16, title 16, subtitle 14, divider inset 16 |
| Markdown | `.aicode-markdown` | Padding 12 vertical / 16 horizontal, font 14 × scale, line-height 1.6; `pre` padding 10, radius 8 |
| Forms | `.aicode-field` / `.aicode-input` / `.aicode-textarea` | Outlined inputs, 44 minimum touch target |

Because `.aicode-page` has no padding, wrap the content in your own container to decide the page indentation; the official samples all use:

```css
main {
  display: flex;
  flex-direction: column;
  gap: 12px;            /* spacing between groups */
  max-width: 860px;     /* limit body width and center on tablets / landscape */
  margin: 0 auto;
  padding: 12px 16px 36px;
}
```

Colors, spacing, radii and fonts all come from `/__aicode/theme.css`, which the host injects at page load (a virtual path generated live from the current theme, not a file in the package). It is written into `:root`; every variable uses the `--aicode-*` prefix, and `aicode.js` re-applies them to the root element when the theme changes (light/dark, theme color, font scale):

| Category | Variables | Source |
| --- | --- | --- |
| Surfaces & text | `page-bg` `card-surface` `surface` `surface-variant` `on-surface` `on-surface-variant` `subtle-text` `subtle-border` | Current color scheme |
| Accent | `primary` `on-primary` `primary-container` `primary-soft` (12% alpha) `tertiary` `tertiary-soft` | Theme color |
| Semantic | `error` `success` `success-soft` `warning` `warning-soft` | Fixed semantic colors |
| Outline | `outline` `outline-soft` `text-field-border` `text-field-focused-bg` `text-field-disabled-border` `text-field-disabled-text` | Theme + input state |
| Spacing | `space-xs` 4 / `space-sm` 8 / `space-md` 12 / `space-lg` 16 / `space-xl` 24 | Fixed base values |
| Radius | `radius-xs` 4 / `radius-sm` 8 / `radius-md` 10 / `radius-md-large` 12 / `radius-lg` 14 / `radius-xl` 16 | Fixed base values |
| Other | `font-scale` (follows the app's font scale) `font-sans` `font-mono` `touch-target` 44 `switch-track` `switch-thumb` `dialog-surface` | — |

Use `var(--aicode-space-md)` and `var(--aicode-radius-lg)` instead of hard-coded pixels so the page follows the app's theme and density; only write literal numbers where a fixed value is genuinely intended (like `gap: 12px` in the sample).

### Page-only branches (11)

| Call | Notes |
| --- | --- |
| `aicode.context()` | `{ pluginId, pageId, slot?, sessionId?, path?, isDirectory?, selection?, language?, lineStart?, lineEnd?, version, languageTag, theme, workspaceName, contextKey, visible, home, workspace, dataDir }` |
| `aicode.toast(message)` | system toast |
| `aicode.ui.close()` | closes the current page |
| `aicode.ui.onBack(handler)` | registers a back handler; last registered runs first; returning `true` consumes the event |
| `aicode.ui.setOverlay(visible, rect)` | in-page fullscreen panel |
| `aicode.invoke(handler, args)` | calls a handler of the same plugin's process (`ui.invoke`); no cross-plugin calls; `handler` must match `^[A-Za-z][A-Za-z0-9_.-]{0,63}$`, `args` JSON text ≤ 256 KiB, 60-second timeout per call |
| `aicode.sheet.setHeight(height)` | only for `presentation: "sheet"` drawers: reports content height as a 0.1–1 fraction of screen height; values below 0.1 are clamped to 0.1; the host sizes the drawer to it, overflow scrolls inside the WebView |
| `aicode.fs.watch(path, options?, handler)` | subscribes to file source changes; `options` may include `{ recursive: true, contextKey? }`, and `watch(path, handler)` is also supported; the promise resolves to an unsubscribe function and is cancelled automatically when the page closes |
| `aicode.style.getTokens()` | Read this plugin's current runtime appearance override; `tokens` is an empty object when none was written |
| `aicode.style.setTokens(tokens)` | Write an override — takes effect immediately and is persisted; an empty object is equivalent to clearing |
| `aicode.style.clearTokens()` | Drop the override and fall back to the manifest declaration |

### Page capabilities shared with the process

The page bridge exposes the process capabilities below with the same params, returns and limits as the matching `host.*` methods, using the `aicode.` prefix. Not every process method has a page wrapper: **pages do not get port mappings (`host.ports.*` is process-only)**, logging exposes only `aicode.log.write`, and branches without a dedicated wrapper such as `webview.login` go through the generic `aicode.call`. Full mapping:

| Namespace | Methods |
| --- | --- |
| `aicode.app` | `info()`, `isForeground()` |
| `aicode.fs` | `read`, `write`, `append`, `list`, `stat`, `mkdir`, `delete`, `rename`, `copy`, `readBinary`, `writeBinary` |
| `aicode.bash` | `bash(command, options)`, same as `host.bash` |
| `aicode.terminal` | `run`, `poll`, `write`, `stop`, `close`, `list` |
| `aicode.shizuku` | `exec(command, options)` |
| `aicode.ssh` | `list()`, `exec(options)` |
| `aicode.chat` | `listSessions`, `createSession`, `listMessages`, `sendMessage`, `setDraft`, `stop`, `openSession`, `getSession`, `renameSession`, `pinSession`, `deleteSession`, `getRunState`, `waitForRun`, `listApprovals`, `resolveToolApproval`, `resolveQuestion`, `resolvePlanApproval` |
| `aicode.model` | `listProviders`, `listModels`, `create`, `close`, `start`, `read`, `cancel`, plus the page-only convenience `stream` |
| `aicode.providers` | `register`, `unregister`, `setBaseUrl`, `listModels`, `addModel`, `deleteModel`, `setModelContext`, `setApiKey` |
| `aicode.sessionSource` | `setMessages`, `pushEvent` |
| `aicode.tools` | `list`, `execute`, `pending`, `resolve` |
| `aicode.mcp` | `status()` |
| `aicode.http` | `request(options)` |
| `aicode.clipboard` | `read()`, `write(text)` |
| `aicode.share` | `text(text, options)`, `image(path, options)`, `file(path, options)` |
| `aicode.secrets` | `get`, `set`, `delete`, `list` |
| `aicode.permissions` | `request(options)`, `cancel(requestId)` |
| `aicode.askUser` | `pick(options)`: host-rendered single-select picker, returns `{ selected }` when chosen or `{ canceled: true }` when canceled; `options` is `{ sessionId, title?, options: [{ id, label, description? }], version? }` with `title` ≤ 200, 1–20 `options`, non-empty unique `id` ≤ 100, non-empty `label` ≤ 200, `description` ≤ 500; `version` defaults to 1 and a value above 1 returns `{ status: "UNSUPPORTED" }` |
| `aicode.overlay` | `create`, `update`, `close`, `postMessage`, plus overlay-page-only `self()`, `moveBy(dx, dy)`, `resize(width, height, options)`, `setDragRegion(rect)`, `setVisibilityPolicy(policy)`, `onMessage(handler)` |
| `aicode.tip` | `tip(options)` — in-chat tip banner |
| `aicode.call` | `call('webview.login', options)`; the SDK has no `aicode.webview` wrapper, so in-app login goes through the generic `call` |
| `aicode.log` | `write(level, message, options)` |
| `aicode.ui` | `openUrl(url)` |
| `aicode.applyTheme` | `applyTheme(variables)` — writes host theme variables onto `document.documentElement` |

Pages do **not** get port mappings (`host.ports.*` is process-only).

### Events

Events pushed by the process via the SDK `emit(name, payload)` (the `plugin.event` notification) are forwarded to the same plugin's open pages: `aicode.events.on(handler)` receives `{ name, payload }`. The host also pushes:

- Run state: `chat.run.started` / `chat.run.finished`;
- Page lifecycle: `ui.lifecycle`;
- Read-only observation events: `app.foreground.changed`, `workspace.changed`, `chat.session.created`, `chat.session.selected`, `chat.session.deleted`, `chat.session.rewound`, `chat.model.changed`, `chat.mode.changed`, `chat.reasoning_effort.changed`, `chat.messages.changed`, `chat.message.edited`, `chat.messages.deleted`, `chat.approval.changed`.

Observation events share their payload with the process-side `observe` hooks of the same name (see [Hooks](./hooks)); `provider.model.added` / `provider.model.removed` are delivered only to the owning plugin's process hook and are never pushed to pages. The host delivers them only to pages that are currently visible and belong to the current workspace (`app.foreground.changed` is exempt from the workspace check). Events are dropped without queueing while a page is hidden or in another workspace, so pages should re-read current state after becoming visible again. Returns an unsubscribe function.

## Slots and entry rendering

`uiEntries[].slot` accepts exactly these 14 values:

| `slot` | Location | Accepts | Per plugin |
| --- | --- | --- | --- |
| `settings.general` | end of the "General" group in Settings | `page` only | 2 |
| `settings.ai` | end of the "AI config" group in Settings | `page` only | 2 |
| `settings.environment` | end of the "Runtime" group in Settings | `page` only | 2 |
| `settings.permissions` | end of the "Permissions & background" group in Settings | `page` only | 2 |
| `settings.data` | end of the "Data & diagnostics" group in Settings | `page` only | 2 |
| `settings.help` | end of the "Help & about" group in Settings | `page` only | 2 |
| `drawer.footer` | bottom of the sidebar, above Browser and Settings | `page` or `handler` | 2 |
| `chat.header.menu` | bottom of the chat top bar "More" menu | `page` or `handler` | 2 |
| `chat.input.toolbar` | left of the "+" button in the chat input toolbar | `handler` only | 2 |
| `chat.welcome` | empty-state suggestion area of the chat | `page` or `handler` | 2 |
| `chat.session.menu` | session long-press menu | `page` or `handler` | 2 |
| `files.tree.menu` | file / directory long-press menu in the file tree | `handler` only | 2 |
| `editor.selection.menu` | floating menu after selecting text in the code editor | `handler` only | 2 |
| `backup.data` | "Choose data to export" on the backup page | data option only (`id` / `title` / `icon`) | 1 |

All 13 UI slots are wired into the host UI; entries appear only while the plugin is enabled, and ordering is decided by the host. A `chat.input.toolbar` action may return an Adaptive Card as the whole result or in the `card` field; the host renders it in a bottom sheet, and a `submit` button calls the same handler again with `kind: "action"`, `action.id`, and `formValues`. Actions in `files.tree.menu` and `editor.selection.menu` receive context: the former `path` / `isDirectory`; the latter includes `selection` / `language` / `lineStart` / `lineEnd` plus structured editor fields, and may return `edits` to write changes back — see [Editor action context and write-back](#editor-action-context-and-write-back).

### Editor action context and write-back

Besides the original `path`, `selection`, `language`, `lineStart`, `lineEnd`, an `editor.selection.menu` action handler now also receives:

| Field | Meaning |
|---|---|
| `editorSessionId` | Editor session id that triggered the action (pass through unchanged) |
| `documentVersion` | Document version when the action started; write-back rejects mismatched versions (`STALE`) |
| `startColumn` / `endColumn` | Selection start/end columns (1-based; end is half-open) |
| `selectionTruncated` | `selection` is truncated when the selection exceeds 16,000 characters (`MAX_PLUGIN_SELECTION_CHARS`) |
| `documentText` | Full document text; `null` when over 1,048,576 characters (`MAX_PLUGIN_DOCUMENT_CHARS`) |
| `documentTruncated` | Whether full text was omitted due to size |
| `lineCount` | Current document line count |
| `dirty` | Whether the editor has unsaved changes |

The action handler may return `edits` alongside `message` to replace text directly in the originating editor:

```json
{
  "message": "Applied 2 edits",
  "edits": [
    { "startLine": 3, "startColumn": 1, "endLine": 3, "endColumn": 12, "newText": "new line start" }
  ]
}
```

- Lines and columns are **1-based**, and `end` is **half-open** (replace up to but not including `endLine` / `endColumn`); `newText` may be an empty string to delete.
- Limits: at most **100** edits; each `newText` ≤ 1 MiB; total `newText` characters ≤ 2 MiB. Missing `edits`, `null`, or an empty array means no change. If `edits` is present but structurally invalid (missing fields, non-integer rows/columns, values < 1, end before start, over limit), the whole batch is discarded.
- The host applies edits from back to front. If any range is out of bounds (line/column beyond the document) or ranges overlap, **the entire batch is abandoned with no partial write**. Before applying, it checks `documentVersion` still equals the current version; stale writes fail. If the editor overlay/session is gone, it returns `NO_SESSION`.
- Failure shows `plugin_runtime_failed`; on success a returned `message` is shown as a Toast.
- `edits` only applies to `editor.selection.menu` actions; other slots ignore returned `edits` (or treat it as a failure when `onEdits` is not provided).

An action entry may declare `picker: { "items": [{ "id", "label", "description?" }] }` in the manifest: tapping the entry first opens the host single-select picker; after a choice, `selected` (the chosen option id) is passed to the handler, and canceling skips execution. Manifest `items` are only the built-in static fallback; options can also be generated at runtime via `aicode.askUser.pick` / `host.askUser.pick`.

A page entry can declare `"presentation": "sheet"` to render inside a native bottom drawer; the default is `"fullscreen"`, and omitting it keeps the existing behavior. Only `page` entries may declare a drawer, together with:

```json
"presentation": "sheet",
"sheet": { "height": { "mode": "content", "initial": 0.4, "max": 0.92 } }
```

- `mode: "content"`: once the page is ready, call `aicode.sheet.setHeight(height)` to report the content height (0.1–1 fraction of screen height; runtime values below 0.1 are clamped to 0.1); the drawer follows the content up to `max`, and overflow scrolls inside the WebView.
- `mode: "fixed"`: the drawer stays at the `initial` fraction of screen height.
- Dismiss paths: tap the scrim, press the back button, or call `aicode.ui.close()` from the page. The drawer ignores drag gestures, and the top drag handle is purely decorative (it responds to neither dragging nor tapping) — do not use it as a dismiss entry. Vertical scrolling stays with the WebView instead of being swallowed by the drawer. The drawer opens directly at the height declared in the manifest, with no partially-expanded first stage.

`backup.data` is a data slot: once backup permission is granted it appears under "Choose data to export" and participates in export/restore. Declaring it has two prerequisites: `contributes.backup` must be declared and the hooks must include `backup.export.before`.
