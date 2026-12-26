---
description: "AiVerse Docs — Page Styles, Components and Events: Plugin pages can use the host theme, the Vue component library and file subscriptions, so the interface…"
---

# Page Styles, Components and Events

Plugin pages can use the host theme, the Vue component library and file subscriptions, so the interface matches the app and refreshes when data changes.

## Theme

Theme variables are provided by the host through `/__aicode/theme.css`; component library styles are imported in the page entry via `@jieapi/plugin-sdk/ui.css`:

```html
<link rel="stylesheet" href="/__aicode/theme.css">
```

```ts
import '@jieapi/plugin-sdk/ui.css';
```

Available CSS variables:

| Variable | Use |
| --- | --- |
| `--aicode-bg` | Page background |
| `--aicode-surface` | Card and input surface |
| `--aicode-on-surface` | Body text |
| `--aicode-primary` | Accent color |
| `--aicode-error` | Error color |
| `--aicode-success` | Success color |
| `--aicode-warning` | Warning color |
| `--aicode-radius-*` | Corner radii |
| `--aicode-space-*` | Spacing |
| `--aicode-font-scale` | Font scale |

On light/dark switches the host updates the variables in place without reloading the page; always read CSS variables instead of caching concrete colors in script. `aicode.applyTheme(variables)` temporarily overrides variables and also emits `aicode:theme`.

### Layout

When the content area must be centered with a maximum width, set `box-sizing: border-box; width: 100%; max-width: 860px; margin: 0 auto;` together so it fills the available width from first paint. Setting only a max width and auto margins makes it shrink to content inside a column flex layout and expand only after async data arrives.

```css
.page {
  box-sizing: border-box;
  width: 100%;
  max-width: 860px;
  margin: 0 auto;
  padding: 16px;
}
```

## Vue component library

The component library ships as an npm package; import and register it in the page entry to use `aicode-*` in single-file components:

```ts
import { createApp } from 'vue';
import { AicodeUI } from '@jieapi/plugin-sdk/ui';
import '@jieapi/plugin-sdk/ui.css';
import App from './config.vue';

createApp(App).use(AicodeUI).mount('#app');
```

Component code and styles are bundled into the page output and do not depend on the host's built-in component library. Individual components can also be used directly in script:

```ts
import { AicodeButton, renderMarkdown } from '@jieapi/plugin-sdk/ui';

const html = renderMarkdown('**bold**');
```

`AicodeUI` also provides `icons` (the built-in SVG icon table).

```vue
<template>
  <aicode-field label="Description">
    <aicode-textarea v-model="description" placeholder="Enter a description" />
  </aicode-field>
</template>

<script setup lang="ts">
import { ref } from 'vue';

const description = ref('');
</script>
```

Component names and prop type hints are in [page type hints](/en/advanced/plugin/source-build#page-type-hints).

### Built-in component list

`@jieapi/plugin-sdk/ui` ports the complete component set and works across panels, config pages and overlay pages. Import `AicodeUI` from `@jieapi/plugin-sdk/ui` and `@jieapi/plugin-sdk/ui.css`, then use them directly; no third-party component library is needed (the host-bundled `aicode-ui-vue.js` and `/__aicode/ui.css` are kept only for legacy pages):

| Component | Purpose |
| --- | --- |
| `aicode-page` | Page root container: background and vertical layout |
| `aicode-group` / `aicode-group-header` | Settings-style group and group header |
| `aicode-card` | Card container, radius 14, no border |
| `aicode-row` | List row with icon, title, subtitle and trailing chevron |
| `aicode-info-row` | Key/value info row |
| `aicode-field` | Form row hosting one input component |
| `aicode-input` / `aicode-textarea` | Single-line and multi-line inputs, floating label, app-matching focus states |
| `aicode-select` | Dropdown select |
| `aicode-switch` | Toggle switch |
| `aicode-checkbox` | Checkbox |
| `aicode-segmented` | Segmented control with sliding thumb |
| `aicode-button` | Primary button |
| `aicode-icon-button` | Icon button |
| `aicode-badge` | Status badge |
| `aicode-divider` | Divider, with a `flat` variant without insets |
| `aicode-empty` | Empty state placeholder |
| `aicode-markdown` | Markdown renderer matching the chat page |
| `aicode-dialog` | Centered dialog with text confirmation and form slot |
| `aicode-bottom-sheet` | Bottom sheet: bottom-anchored on phones, centered on wide screens |
| `aicode-swipe-row` | Swipe-to-reveal action row |

Component names use the `aicode-` prefix; props and events follow Vue 3 conventions. Colors, radii and font sizes all come from `--aicode-*` variables, so light/dark switching needs no extra work.

### Inputs

`aicode-input` and `aicode-textarea` look identical to app inputs, including corner radius, stroke, letter spacing, light/dark, focus and disabled states.

- Put one input component in each `aicode-field`;
- when empty and unfocused the label sits inside the box; on focus or with content it floats to the border and the placeholder appears after it floats;
- tapping the label also focuses the input;
- with `disabled` the background stays, text and border fade;
- `type="password"` hides content by default and shows a reveal toggle on the right; toggling only changes the display while keeping content and caret position, and the toggle is disabled together with the input.

### Dialogs

`aicode-dialog` matches the app's centered dialog: title, content and bottom text buttons in separate areas, cancel left and confirm right.

Text confirmation:

```html
<aicode-dialog v-model="confirmOpen" title="Confirm action"
  message="Continue with this operation?" @confirm="runAction"></aicode-dialog>
```

Input form:

```html
<aicode-dialog v-model="editOpen" title="Rename" confirm-text="Save"
  :confirm-disabled="!name.trim()" @confirm="saveName">
  <aicode-field label="Name">
    <aicode-input v-model="name" placeholder="Enter a name"></aicode-input>
  </aicode-field>
</aicode-dialog>
```

- text confirmation shows its description through `message`;
- input dialogs place the input in the default slot, and the input surface shows the dialog color through;
- long content scrolls only the content area, keeping the bottom buttons visible;
- `confirm-disabled` set to `true` blocks confirmation;
- confirming fires `confirm` and closes; the cancel button, scrim, back key or Escape fires `cancel` and closes;
- the page owns the input value via `v-model`, and the page decides whether to restore it on cancel.

`aicode-bottom-sheet` hosts bottom sheet content, expanding from the bottom on narrow screens and centering on wide ones. Simple inputs and text confirmations should use `aicode-dialog` directly.

### Custom fullscreen overlays

A page that draws its own fullscreen layer must call `aicode.ui.setOverlay` as a pair on open and close, letting the host punch a rectangular hole in the global background:

```js
const rect = element.getBoundingClientRect();
await aicode.ui.setOverlay(true, {
  left: rect.left,
  top: rect.top,
  width: rect.width,
  height: rect.height,
  topRadius: 16,
  bottomRadius: 16,
  coversBottom: false
});

// on close
await aicode.ui.setOverlay(false);
```

`AicodeBottomSheet` and `AicodeDialog` report their rectangle and call `setOverlay(true, rect)` automatically when opening, restoring on close. Hand-drawn layers must not rely on that behavior.

## Plugin events

The plugin process pushes events through the SDK:

```ts
import { emit } from '@jieapi/plugin-sdk';

emit('records.changed', {count: 4});
```

On the page side:

```js
const off = aicode.events.on((event) => {
  if (event.name === 'records.changed') {
    console.log(event.payload);
    refreshRecords();
  }
});
```

- events reach only currently loaded pages of the same plugin;
- with no page loaded they are dropped, never queued;
- they never cross plugins, and never inject a conversation or start AI inference;
- call `off()` when the page closes or the host is destroyed.

Good fits: a background task finishing, timer state, overlay interaction results.

## File subscriptions

Every plugin HTML page can subscribe to file sources it reads, without a runtime or hook declaration. A subscription only says "data may have changed"; the page decides what to re-read, and the host never reloads the WebView.

```js
const stopWatching = await aicode.fs.watch('data://records', {recursive: false}, (change) => {
  if (change.error) {
    console.error(change.error.code, change.error.message);
    return;
  }
  refreshRecords();
});

const stopLifecycle = aicode.events.on((event) => {
  if (event.name === 'ui.lifecycle' && event.payload.visible) {
    refreshRecords();
  }
});

await refreshRecords();

// clean up when the page unmounts; the host pauses watching while the page is away
await stopWatching();
stopLifecycle();
```

Rules:

- `watch(path, options?, handler)` returns a promise resolving to an unsubscribe function; that function returns a promise and may be called repeatedly;
- `watch(path, handler)` is also supported;
- the path is a real absolute path of the current execution environment, `data://` maps to the plugin's own data directory; a container path in local mode, a remote path over SSH;
- `recursive` defaults to `false`; a missing path is awaited as a directory, so to watch a file that does not exist yet subscribe to its parent;
- the callback receives `{subscriptionId, path, contextKey, changes: [{path, kind}], truncated}` with `kind` being `created`, `modified` or `deleted`;
- paths come back exactly as the plugin passed them and never expose host-private directories;
- the first successful remote scan also delivers a calibration notification with `changes: []`, so never refresh only when the detail list is non-empty;
- with `truncated` set to `true`, re-read the whole subscription scope; an `error` means the subscription failed, and must not be used to clear existing data;
- locally this reuses filesystem notifications, batching around every 300ms with a snapshot check as fallback around every 2 seconds;
- SSH workspaces and config directories use an on-demand remote snapshot about every 2 seconds; subscriptions inside one remote workspace share a single poll of the workspace root, then filter events by each sub-path using mtime and size; consecutive rewrites within the same timestamp precision and identical size cannot be told apart, so recalibrate when the page shows again;
- watching runs while the page is visible, pauses when the page is left or the app goes to background, and resumes on return; it is rebuilt when the workspace, execution mode or SSH server changes;
- each page may hold at most 16 subscriptions and exceeding this throws `TOO_MANY_WATCHES`; subscription IDs must match `^[A-Za-z0-9_-]{1,64}$` and be unique within the page, otherwise `PARAM_INVALID` is thrown; a closed page throws `PAGE_CLOSED`; pick narrow, necessary scopes instead of recursively watching a whole workspace;
- when setup or watching fails, the callback receives a `{error: {code, message}}` event with `subscriptionId` and `path` (the host uses `WATCH_FAILED` when no specific code is available) and never fabricates `changes`;
- file subscriptions are scope-limited too: you cannot recursively subscribe the whole filesystem, the home directory or the `~/.aiverse` root, avoiding a full-tree scan.

File subscriptions only cover the given file source and never infer changes in databases, HTTP APIs or other plugin data. The plugin process pushes those through `plugin.event`, or the page recalibrates when shown.

## Page lifecycle

`ui.lifecycle` carries `{visible, reason, contextKey}` where `reason` is:

| Value | Meaning |
| --- | --- |
| `shown` | Page displayed for the first time |
| `resumed` | Returned to foreground from background or hidden |
| `hidden` | Page hidden or app moved to background |
| `contextChanged` | Workspace, execution mode or SSH server changed |

The first load must still fetch data itself; re-showing, returning to foreground and context switches are for recalibrating caches. Never rely on a single Vue `mounted`.

## Run events

After a page starts an AI turn it also receives the host's `chat.run.started` and `chat.run.finished` events:

```js
aicode.events.on((event) => {
  if (event.name === 'chat.run.finished') {
    console.log(event.payload.sessionId, event.payload.status, event.payload.error);
  }
});
```

`status` is `running` / `success` / `error` / `cancelled`; these events only describe turn state, and message bodies still come from `aicode.chat.listMessages`.

Besides file-change, lifecycle and run-status events, pages also receive the host's read-only observation events: `app.foreground.changed`, `workspace.changed`, `chat.session.created`, `chat.session.selected`, `chat.session.deleted`, `chat.session.rewound`, `chat.model.changed`, `chat.mode.changed`, `chat.reasoning_effort.changed`, `chat.messages.changed`, `chat.message.edited`, `chat.messages.deleted`, `chat.approval.changed`, plus custom `plugin.event` messages pushed by the plugin process. Observation payloads match the `observe` hooks of the same name (see [Hooks](/en/advanced/plugin/hooks)); `provider.model.added` / `provider.model.removed` are delivered only to the owning plugin's process hook and are never pushed to pages. The host delivers them only to visible pages in the current workspace (`app.foreground.changed` excepted), dropping events without queueing while hidden or in another workspace. On first open or resume the page should still read the current state itself.

`aicode.context()` returns the current `contextKey` and `visible`. File methods accept `{contextKey}` in their last `options` argument; when the context has changed the request returns `STALE_CONTEXT`, blocking operations of an old project still queued. Async results should still be checked against the context on the page side, and refreshes must never overwrite input being edited.

```js
let loading = false;

async function refreshRecords() {
  if (loading) return;
  loading = true;
  try {
    const ctx = await aicode.context();
    const result = await aicode.fs.read('data://records.json', {contextKey: ctx.contextKey});
    const current = await aicode.context();
    if (!current.visible || current.contextKey !== ctx.contextKey) return;
    render(JSON.parse(result.content));
  } catch (error) {
    if (error.code === 'STALE_CONTEXT') return;
    console.error(error.code, error.message);
  } finally {
    loading = false;
  }
}
```

The page bridge, file access and security boundaries are collected in [Plugin Pages and Host Interfaces](/en/advanced/plugin/ui-pages).
