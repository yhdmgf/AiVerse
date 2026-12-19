---
description: "AiVerse Docs — Toolchain, SDK & Sample Plugins: plugins/template/ is a minimal TypeScript template (one echo tool + one config page); plugins/schema/plugi…"
---

# Toolchain, SDK & Sample Plugins

## Build toolchain and SDK

### In-repo tooling

```bash
cd plugins
npm install
node build.mjs                      # build all samples: runtime → dist/main.js, src/pages/*.vue → pages/*.html
node build.mjs --plugin capability-demo
node build.mjs --watch
npm run typecheck:plugins
npm run check:host-methods          # host host.* ↔ SDK HostMethodMap
npm run check:page-bridge           # page bridge branches ↔ page SDK types
npm run check:manifests             # sample manifests ↔ schema
```

`plugins/template/` is a minimal TypeScript template (one echo tool + one config page); `plugins/schema/plugin.schema.json` is for editor validation of `plugin.json`.

### SDK `@jieapi/plugin-sdk`

```ts
import { definePlugin, hostCall, emit, log, permissions, sessionSource, toolDelegate } from '@jieapi/plugin-sdk';

definePlugin({
  handlers: {
    'tools.echo': async (args) => ({ message: String(args.text) }),
    'hooks.runFinished': async (payload) => { log(`run ${payload.status}`); },
    'actions.sync': async () => { const r = await hostCall('host.fs.read', { path: 'data://notes.md' }); return { message: 'ok' }; }
  }
});
```

| Export | Purpose |
| --- | --- |
| `definePlugin({ handlers })` | starts the stdin loop and routes `tool.invoke` / `hook.invoke` / `ui.invoke` by `params.handler`; once per process. **0.2.0 does not yet support `backend.invoke` / `workflow.invoke`** and replies `METHOD_UNKNOWN`; execution-backend/workflow plugins must handle stdin JSON-RPC themselves |
| `hostCall(method, params)` | calls a host method; params and return type inferred from `HostMethodMap` |
| `emit(name, payload)` | pushes an event to the same plugin's open pages (`plugin.event`) |
| `log(message)` | writes to stderr, forwarded to the app log |
| `permissions.request(options)` / `cancel(requestId)` | native permission card |
| `sessionSource.setMessages(options)` / `pushEvent(options)` | session source pushes |
| `toolDelegate(generator)` | wraps a delegated-execution handler |

The SDK covers the process side only; page-side types come from `@jieapi/plugin-sdk/page` and `@jieapi/plugin-sdk/page/vue`.

## Sample plugins

| Directory | Contributions | Demonstrates |
| --- | --- | --- |
| `community.demo-kit` | skills, agents, hooks, tools, workspaceTools | minimal declarative kit + project snapshot page |
| `capability-demo` | tools, uiEntries, shizuku, configPage | tool schemas, settings page, Shizuku |
| `ui-gallery` | uiEntries, configPage | host UI component library usage |
| `dev-tools` | workspaceTools | project tools drawer: build APK, clear cache |
| `memory-manager` | uiEntries | memory panel inside Settings |
| `chat-bridge` | uiEntries, hooks | page ↔ process events |
| `background-approval` | overlay, hooks | overlay + permission review |
| `backup-helper` | backup, hooks, uiEntries | backup events and `backup.data` |
| `provider-demo` | hooks, tools, configPage | resident process running a local OpenAI-compatible service and registering the provider at runtime |
| `external-api` | tools, configPage | tool calling an external API |
| `ssh-manager` | hooks, uiEntries, tools | connects servers on `app.started` and exposes tools |
| `team-chat` | modelAccess, uiEntries | group chat using the user's providers |

### Online plugin repository: let the AI copy a ready-made package

The sample sources above live in `plugins/samples/` of the AiVerse repository, while **the packages actually distributed by the plugin store** live in a separate repository, [yhdmgf/aiverseRules](https://github.com/yhdmgf/aiverserules):

| Content | Location |
| --- | --- |
| Store index (JSON with each plugin's `id` / `version` / `package_url`) | `https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json` (a CDN prefix can be configured in the plugin store mirror setting for mainland China) |
| Packaged plugin zips | the repository's `packages/` directory, e.g. `aiverse.dev-tools_1.1.1.zip` |
| Plugin icons | the repository's `icons/` directory |

A package is exactly what gets installed on the phone (`plugin.json` at the root), so its structure is more direct than the source repository and works well for "unzip one, adapt it". In the local container's terminal, or by asking the AI directly:

```bash
# 1. Fetch the index and pick the plugin closest to what you want
curl -L https://cdn.gh-proxy.org/https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json

# 2. Download and unzip into the dev directory (dev-tools here); the folder name is up to you
mkdir -p ~/.aiverse/plugin-dev/my-plugin && cd ~/.aiverse/plugin-dev/my-plugin
curl -L -o pkg.zip https://cdn.gh-proxy.org/https://raw.githubusercontent.com/yhdmgf/aiverserules/main/packages/aiverse.dev-tools_1.1.1.zip
unzip -o pkg.zip && rm pkg.zip

# 3. Change id / name / version in plugin.json (the id must differ from the original), then edit main.js and pages as needed
```

After saving, open "Settings → Plugins → Dev" and tap "Reload" (see [Developer sideloading](./start#developer-sideloading)). Note: the runtime inside a package is a build artifact (`main.js` compiled from TypeScript / Vue); editing it directly works, but for source-level changes use the `plugins/template/` template and rebuild with `node build.mjs`.

To browse everything at once you can also clone the repository: `git clone https://github.com/yhdmgf/aiverserules`.
