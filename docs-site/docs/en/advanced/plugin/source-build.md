---
description: "AiVerse Docs — TypeScript + Vue Development and Build: The recommended setup is TypeScript for plugin logic and Vue 3 single-file components for pages: th…"
---

# TypeScript + Vue Development and Build

The recommended setup is **TypeScript for plugin logic and Vue 3 single-file components for pages**: the runtime is bundled by esbuild, pages are compiled by Vite, and the host loads the resulting JavaScript and HTML. For first-time setup and sideload see [Quick Start](/en/advanced/plugin/quick-start); this page covers source layout and build conventions.

## Project structure

The main files of the standalone template `plugins/template/`:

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
│       ├── config.html
│       ├── config.ts
│       └── config.vue
└── dist/
    ├── main.js
    └── pages/
        ├── config.html
        └── assets/
```

- `src/`, `types/` and the build scripts are for development; `dist/` is generated, so rebuild after editing source.
- `runtime.entry` in `plugin.json` points at `dist/main.js`, page entries point at `dist/pages/*.html`.
- Markdown, JSON Schema and MCP configuration are edited directly and shipped as the manifest references them.

## Runtime and SDK

Standalone projects use the `@jieapi/plugin-sdk` npm package, contract version `0.2.0`, dependency range `^0.2.0`; the standalone template's `engines.pluginApi` is `^1.0.0` (it still includes the host's current 1.1.0 and remains valid), and should be changed to `^1.1.0` when using newer capabilities such as the new sessions protocol or workflows. The SDK package version and the host plugin API version use different numbering. Register handlers in `src/index.ts`:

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

Each page is three files of the same name in `src/pages/`:

| File | Role |
| --- | --- |
| `config.html` | HTML shell loading host assets and the `.ts` entry |
| `config.ts` | Creates the Vue app and registers the component library |
| `config.vue` | Interface written with `<template>`, `<script setup lang="ts">` and `<style>` |

### HTML shell

`src/pages/config.html`:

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
  <script type="module" src="./config.ts"></script>
</body>
</html>
```

`/__aicode/*` is served by the host and never bundled: `theme.css` provides theme variables and `aicode.js` injects the page bridge. Vue, Vue Router, the component library and page business code are all bundled with the plugin.

### Vue entry

`src/pages/config.ts`:

```ts
import { createApp } from 'vue';
import { AicodeUI } from '@jieapi/plugin-sdk/ui';
import '@jieapi/plugin-sdk/ui.css';
import App from './config.vue';

createApp(App).use(AicodeUI).mount('#app');
```

Vue and the component library are resolved from the plugin project's dependencies and bundled into the page output; the host does not provide a built-in Vue runtime.

### Single-file component

`src/pages/config.vue` can call the typed page bridge directly:

```vue
<template>
  <main class="aicode-page">
    <aicode-field label="Name">
      <aicode-input v-model="name" placeholder="Enter a name" />
    </aicode-field>
    <aicode-button @click="save">Save</aicode-button>
    <p>{{ status }}</p>
  </main>
</template>

<script setup lang="ts">
import { ref } from 'vue';

const name = ref('');
const status = ref('');

async function save(): Promise<void> {
  try {
    await aicode.fs.write('data://config.json', JSON.stringify({ name: name.value }));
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

| Type entry | What it provides |
| --- | --- |
| `@jieapi/plugin-sdk/page` | `window.aicode` and the global `aicode`, `AicodeUI`, plus bridge methods, return values and event payloads |
| `@jieapi/plugin-sdk/page/vue` | `aicode-*` components in Vue `GlobalComponents`, their props and event types including `v-model` updates |

Type declarations are development only and never reach page output. `npm run typecheck` in the template runs `tsc` over the `.ts` files; Vue SFCs still need editor type hints, a page build and verification on a device.

## Build commands

Run these from a standalone project root:

| Command | Purpose |
| --- | --- |
| `npm run build` | Build runtime and pages |
| `npm run watch` | Watch source and rebuild |
| `npm run typecheck` | Typecheck TypeScript |
| `npm run build -- --minify` | Minify the output |

Verify through [developer sideload](/en/advanced/plugin/quick-start#3-developer-sideload); when the development and sideload directories differ, sync the latest output. Published files and size limits are all in the [packaging guide](/en/advanced/plugin/packaging).

## Third-party dependencies

Pure JavaScript dependencies can be installed with `npm install <pkg>` and `import`ed; esbuild bundles them into the runtime.

Packages with native binaries, dynamic `require` or runtime resources must stay runtime dependencies:

1. Declare the dependency files in `runtime.dependencies`, see [dependency preparation](/en/advanced/plugin/tools-runtime#dependency-preparation).
2. Mark those packages as esbuild `external` at build time. Configure it in `build.mjs` for standalone projects; the in-repository toolchain reads plugins with `runtime.dependencies` and marks their `package.json` `dependencies` as external automatically.
3. Ship the dependency files, and let users tap **Prepare dependencies** on the plugin detail before running.
