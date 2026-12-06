# Page Bridge & Slot Entries

## Page bridge (91 branches)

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

The host exposes `window.aiverse` and the alias `window.aicode` pointing at the same object (for older pages). Every method returns a Promise; the low-level entry is `window.aicode.call(method, params)`. Rejections carry an Error with a `code` identical to the process-side codes.

```js
const ctx = await window.aiverse.context();
await window.aiverse.toast('Synced');
const out = await window.aiverse.bash('ls -1', { timeout: 10 });
await window.aiverse.ui.openUrl('https://example.com');
window.aiverse.events.on((event) => console.log(event.name, event.payload));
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

Colors, spacing, radii and fonts all come from `/__aicode/theme.css`, which the host injects at page load (a virtual path generated live from the current theme, not a file in the package). It is written into `:root`; every variable exists under both the `--aiverse-*` prefix and the legacy `--aicode-*` prefix, and `aicode.js` re-applies them to the root element when the theme changes (light/dark, theme color, font scale):

| Category | Variables | Source |
| --- | --- | --- |
| Surfaces & text | `page-bg` `card-surface` `surface` `surface-variant` `on-surface` `on-surface-variant` `subtle-text` `subtle-border` | Current color scheme |
| Accent | `primary` `on-primary` `primary-container` `primary-soft` (12% alpha) `tertiary` `tertiary-soft` | Theme color |
| Semantic | `error` `success` `success-soft` `warning` `warning-soft` | Fixed semantic colors |
| Outline | `outline` `outline-soft` `text-field-border` `text-field-focused-bg` `text-field-disabled-border` `text-field-disabled-text` | Theme + input state |
| Spacing | `space-xs` 4 / `space-sm` 8 / `space-md` 12 / `space-lg` 16 / `space-xl` 24 | Fixed base values |
| Radius | `radius-xs` 4 / `radius-sm` 8 / `radius-md` 10 / `radius-md-large` 12 / `radius-lg` 14 / `radius-xl` 16 | Fixed base values |
| Other | `font-scale` (follows the app's font scale) `font-sans` `font-mono` `touch-target` 44 `switch-track` `switch-thumb` `dialog-surface` | — |

Use `var(--aiverse-space-md)` and `var(--aiverse-radius-lg)` instead of hard-coded pixels so the page follows the app's theme and density; only write literal numbers where a fixed value is genuinely intended (like `gap: 12px` in the sample).

### Page-only branches (7)

| Call | Notes |
| --- | --- |
| `aicode.context()` | `{ pluginId, pageId, slot?, sessionId?, path?, isDirectory?, selection?, language?, lineStart?, lineEnd?, version, languageTag, theme, workspaceName, contextKey, visible, home, workspace, dataDir }` |
| `aicode.toast(message)` | system toast |
| `aicode.ui.close()` | closes the current page |
| `aicode.ui.onBack(handler)` | registers a back handler; last registered runs first; returning `true` consumes the event |
| `aicode.ui.setOverlay(visible, rect)` | in-page fullscreen panel |
| `aicode.invoke(handler, args)` | calls a handler of the same plugin's process (`ui.invoke`); no cross-plugin calls |
| `aicode.fs.watch(path, recursive, handler)` / `aicode.fs.unwatch(id)` | subscribes to file changes inside the workspace; cancelled automatically when the page closes |

### The 84 capabilities shared with the process

Page namespaces map one-to-one to process methods with the same params, returns and limits. Under the `window.aiverse` / `window.aicode` object:

| Namespace | Methods |
| --- | --- |
| `aicode.app` | `info()`, `isForeground()` |
| `aicode.fs` | `read`, `write`, `append`, `list`, `stat`, `mkdir`, `delete`, `rename`, `copy`, `readBinary`, `writeBinary` |
| `bash(command, options)` | same as `host.bash` |
| `aicode.terminal` | `run`, `poll`, `write`, `stop`, `close`, `list` |
| `aicode.shizuku` | `exec(command, options)` |
| `aicode.ssh` | `list()`, `exec(options)` |
| `aicode.chat` | `listSessions`, `createSession`, `listMessages`, `sendMessage`, `setDraft`, `stop`, `openSession`, `getSession`, `renameSession`, `pinSession`, `deleteSession`, `getRunState`, `waitForRun`, `listApprovals`, `resolveToolApproval`, `resolveQuestion`, `resolvePlanApproval` |
| `aicode.model` | `listProviders`, `listModels`, `create`, `close`, `start`, `read`, `cancel`, plus the page-only convenience `stream` |
| `aicode.providers` | `listModels`, `addModel`, `deleteModel`, `setModelContext`, `setApiKey` |
| `aicode.sessionSource` | `setMessages`, `pushEvent` |
| `aicode.tools` | `list`, `execute`, `pending`, `resolve` |
| `aicode.mcp` | `status()` |
| `aicode.http` | `request(options)` |
| `aicode.clipboard` | `read()`, `write(text)` |
| `aicode.share` | `text(text, options)`, `image(path, options)`, `file(path, options)` |
| `aicode.secrets` | `get`, `set`, `delete`, `list` |
| `aicode.permissions` | `request(options)`, `cancel(requestId)` |
| `aicode.askUser` | `pick(options)`: host-rendered single-select picker, returns `{ selected }` or `{ canceled: true }`; `options` is `{ sessionId, title?, options: [{ id, label, description? }], version? }` |
| `aicode.overlay` | `create`, `update`, `close`, `postMessage`, plus overlay-page-only `self()`, `moveBy(dx, dy)`, `resize(width, height, options)`, `setDragRegion(rect)`, `setVisibilityPolicy(policy)`, `onMessage(handler)` |
| `tip(options)` | in-chat tip banner |
| `aicode.call` | `call('webview.login', options)`; the SDK has no `aicode.webview` wrapper, so in-app login goes through the generic `call` |
| `aicode.log` | `write(level, message, options)` |
| `aicode.ui` | `openUrl(url)` |
| `applyTheme(variables)` | writes host theme variables onto `document.documentElement` |

Pages do **not** get port mappings (`host.ports.*` is process-only).

### Events

Events pushed by the process via the SDK `emit(name, payload)` (the `plugin.event` notification) are forwarded to the same plugin's open pages: `aicode.events.on(handler)` receives `{ name, payload }`. The host also pushes run-state (`chat.run.started` / `chat.run.finished`) and page-lifecycle (`ui.lifecycle`) events. Returns an unsubscribe function.

## Slots and entry rendering

`uiEntries[].slot` accepts exactly these 13 values:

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
| `chat.welcome` | empty-state suggestion area of the chat | `page` or `handler` | 2 |
| `chat.session.menu` | session long-press menu | `page` or `handler` | 2 |
| `files.tree.menu` | file / directory long-press menu in the file tree | `handler` only | 2 |
| `editor.selection.menu` | floating menu after selecting text in the code editor | `handler` only | 2 |
| `backup.data` | "Choose data to export" on the backup page | data option only (`id` / `title` / `icon`) | 1 |

All 12 UI slots are wired into the host UI; entries appear only while the plugin is enabled, and ordering is decided by the host. Actions in `files.tree.menu` and `editor.selection.menu` receive context: the former `path` / `isDirectory`, the latter `selection` / `language` / `lineStart` / `lineEnd`.

An action entry may declare `picker: { "items": [{ "id", "label", "description?" }] }` in the manifest: tapping the entry first opens the host single-select picker; after a choice, `selected` (the chosen option id) is passed to the handler, and canceling skips execution. Manifest `items` are only the built-in static fallback; options can also be generated at runtime via `aicode.askUser.pick` / `host.askUser.pick`.

`backup.data` is a data slot: manifest parsing and install validation support it, but the host currently has no export item to mount, so declaring it does not show anything on the backup page. Declaring it has two prerequisites: `contributes.backup` must be declared and the hooks must include `backup.export.before`.
