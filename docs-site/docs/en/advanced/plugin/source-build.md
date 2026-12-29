---
description: "AiVerse Docs — TypeScript + Vue Development and Build: The recommended setup is TypeScript for plugin logic and Vue 3 single-file components for pages: the runtime is bundled by esbuild, pages are compiled by Vite, and the host loads the resulting JavaScript and HTML."
---

# TypeScript + Vue Development and Build

The recommended setup is **TypeScript for plugin logic and Vue 3 single-file components for pages**: the runtime is bundled by esbuild, pages are compiled by Vite, and the host loads the resulting JavaScript and HTML. For first-time setup and sideload see [Quick Start](/en/advanced/plugin/quick-start); this page covers source layout and build conventions.

## Project structure

The scaffold's built-in template (`plugins/create-aicode-plugin/template/`) generates a project with these main files:

```text
my-plugin/
├── plugin.json
├── package.json
├── build.mjs
├── build-pages.mjs
├── tsconfig.json
├── types/
│   └── env.d.ts
├── schemas/
│   └── echo.input.json
├── src/
│   ├── index.ts
│   ├── handlers/
│   │   └── tools.ts
│   └── pages/
│       ├── index.html
│       ├── index.ts
│       ├── index.vue
│       ├── config.ts
│       └── views/
│           ├── HelloView.vue
│           ├── ConfigView.vue
│           └── QuickView.vue
└── dist/
    ├── main.js
    └── pages/
        ├── index.html
        └── assets/
```

- `src/`, `types/` and the build scripts are for development; `dist/` is generated, so rebuild after editing source.
- `runtime.entry` in `plugin.json` points at `dist/main.js`, page entries point at `dist/pages/index.html`.
- Markdown, JSON Schema and MCP configuration are edited directly and shipped as the manifest references them.

## Runtime and SDK

Standalone projects use the `@jieapi/plugin-sdk` npm package, contract version `0.3.0`, dependency range `^0.3.0`; the template's `engines.pluginApi` is `^1.0.0` (it still includes the host's current 1.1.0 and remains valid), and should be changed to `^1.1.0` when using newer capabilities such as the new sessions protocol or workflows. The SDK package version and the host plugin API version use different numbering. Register handlers in `src/index.ts`:

```ts
import { definePlugin } from '@jieapi/plugin-sdk';
import { tools } from './handlers/tools';

definePlugin({ handlers: tools });
```

`src/handlers/tools.ts`:

```ts
import { hostCall, type PluginHandler } from '@jieapi/plugin-sdk';

export const tools: Record<string, PluginHandler> = {
  'tools.echo': async (args) => {
    const text = String(args.text ?? '');
    await hostCall('host.fs.write', {
      path: 'data://echo.txt',
      content: text
    });
    return { text };
  }
};
```

Handler keys must match the `handler` values in the manifest. Tool parameters are described by `inputSchema`, and pages can call the same handler with `aicode.invoke('tools.echo', {text: 'hello'})`.

| SDK export | Purpose |
| --- | --- |
| `definePlugin({ handlers })` | Registers handlers and starts the JSON-RPC message loop, once per process |
| `hostCall<T>(method, params?)` | Calls a `host.*` method and returns `result`; errors reject the promise |
| `emit(name, payload?)` | Pushes an event to loaded pages of the same plugin |
| `log(message)` | Writes stderr, which the host forwards into app logs |
| `PluginHandler` / `PluginArgs` | Handler and argument types |

The runtime builds to a single CommonJS file targeting Node 12; the SDK and any bundlable pure-JavaScript dependencies are inlined. Host methods and runtime conventions are in [AI Tools and Plugin Runtime](/en/advanced/plugin/tools-runtime).

## Page build

The build script treats each `src/pages/*.html` as a page entry, and each entry needs a same-named `.vue` root component; when several pages share one HTML, use routing to switch between views.

| File | Role |
| --- | --- |
| `index.html` | HTML shell loading host assets and the `.ts` entry |
| `index.ts` | Creates the Vue app, registers the component library and router |
| `index.vue` | Root component holding the page skeleton and `<router-view>` |
| `views/*.vue` | Views written with `<template>`, `<script setup lang="ts">` and `<style>` |

### HTML shell

`src/pages/index.html`:

```html
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <link rel="stylesheet" href="/__aicode/theme.css">
</head>
<body>
  <div id="app"></div>
  <script src="/__aicode/aicode.js"></script>
  <script type="module" src="./index.ts"></script>
</body>
</html>
```

`/__aicode/*` is served by the host and never bundled: `theme.css` provides theme variables that follow the app theme, and `aicode.js` is the page bridge. Vue, Vue Router, the component library and page business code are all bundled with the plugin.

### Vue entry

`src/pages/index.ts`:

```ts
import { createApp } from 'vue';
import { createRouter, createWebHashHistory } from 'vue-router';
import { AicodeUI } from '@jieapi/plugin-sdk/ui';
import '@jieapi/plugin-sdk/ui.css';
import App from './index.vue';
import HelloView from './views/HelloView.vue';

// Hash routing is required: paths from createWebHistory are intercepted by the WebView main frame.
const router = createRouter({
  history: createWebHashHistory(),
  routes: [{ path: '/', component: HelloView }]
});

createApp(App).use(AicodeUI).use(router).mount('#app');
```

Vue and the component library are resolved from the plugin project's dependencies and bundled into the page output; the host does not provide a built-in Vue runtime.

Several entries (configuration page, settings section, top-bar menu) can point at one HTML and switch the initial route in the root component according to `aicode.context().pageId`.

### Single-file component

A view file (such as `src/pages/views/ConfigView.vue`) can call the typed page bridge directly:

```vue
<template>
  <aicode-group title="Greeting">
    <aicode-field label="Greeting">
      <aicode-input v-model="greeting" placeholder="Enter a greeting" />
    </aicode-field>
  </aicode-group>
  <aicode-button variant="primary" @click="save">Save</aicode-button>
</template>

<script setup lang="ts">
import { ref } from 'vue';

const greeting = ref('');
const status = ref('');

async function save(): Promise<void> {
  try {
    await aicode.fs.write('data://config.json', JSON.stringify({ greeting: greeting.value }));
    status.value = 'Saved';
  } catch (error) {
    status.value = 'Save failed: ' + (error as Error).message;
  }
}
</script>
```

Vite scans `src/pages/*.html`, and each entry needs a matching `.vue` file. Output HTML references `assets/*.js` and `assets/*.css` by relative path, and a page may span several files. The standalone template writes to `dist/pages/`; the in-repository toolchain writes to `pages/` at the plugin root.

Mount points, bridge interfaces and the back key are in [Plugin Pages and Host Interfaces](/en/advanced/plugin/ui-pages); style tokens and components are in [Page Styles, Components and Events](/en/advanced/plugin/ui-components).

## Page type hints

The template's `types/env.d.ts` already imports:

```ts
import '@jieapi/plugin-sdk/page';
import '@jieapi/plugin-sdk/page/vue';
```

`@jieapi/plugin-sdk/ui` needs no extra type import; types are available from `import` automatically.

| Type entry | What it provides |
| --- | --- |
| `@jieapi/plugin-sdk/page` | `window.aicode` and the global `aicode`, plus bridge methods, return values and event payloads |
| `@jieapi/plugin-sdk/page/vue` | `aicode-*` components in Vue `GlobalComponents`, their props and event types including `v-model` updates |
| `@jieapi/plugin-sdk/ui` | Component library runtime exports: `AicodeUI`, components, `icons` and `renderMarkdown` |

Type declarations are development only and never reach page output. `npm run typecheck` in the template runs `tsc` over the `.ts` files; Vue SFCs still need editor type hints, a page build and verification on a device.

## Build commands

Run these from a standalone project root:

| Command | Purpose |
| --- | --- |
| `npm run build` | Build runtime and pages; output is minified by default |
| `npm run watch` | Watch source and rebuild |
| `npm run typecheck` | Typecheck TypeScript |
| `npm run build -- --no-minify` | Produce unminified page scripts for debugging |

Verify through [developer sideload](/en/advanced/plugin/quick-start#3-developer-sideload); in remote SSH mode sync the latest output to the local dev directory. Published files and size limits are all in the [packaging guide](/en/advanced/plugin/packaging).

With **Developer sideload** enabled, the app runs the project's build script automatically in development mode, so you do not need to run `npm run watch` manually; when page source (`src/pages`) is saved, it takes effect directly in already open pages, while in remote SSH mode pages still use build output.

## Third-party dependencies

Pure JavaScript dependencies can be installed with `npm install <pkg>` and `import`ed; esbuild bundles them into the runtime.

Packages with native binaries, dynamic `require` or runtime resources must stay runtime dependencies:

1. Declare the dependency files in `runtime.dependencies`, see [dependency preparation](/en/advanced/plugin/tools-runtime#preparing-dependencies).
2. Mark those packages as esbuild `external` at build time. Configure it in `build.mjs` for standalone projects; the in-repository toolchain reads plugins with `runtime.dependencies` and marks their `package.json` `dependencies` as external automatically.
3. Ship the dependency files, and let users tap **Prepare dependencies** on the plugin detail before running.
