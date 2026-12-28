---
description: "AiVerse Docs — Toolchain, SDK & Sample Plugins: create-aicode-plugin provides a minimal TypeScript + Vue project template, and plugins/schema/plugin.schema.json is for editor validation of plugin.json."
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
npm run build:page-sdk              # build the page bridge, Vue component library and page types from plugins/page-sdk/
npm run typecheck:page-sdk          # typecheck the page SDK source
npm run check:page-sdk              # rebuild and verify page SDK artifacts match source
npm run check:host-methods          # host host.* ↔ SDK HostMethodMap
npm run check:page-bridge           # page bridge branches ↔ page SDK types
npm run check:hook-events           # HookEventSpec ↔ schema, hooks docs and types
npm run sync:hook-events            # sync schema and hooks docs from HookEventSpec
npm run check:manifests             # sample manifests ↔ schema
```

`plugins/create-aicode-plugin/` is the official scaffold and built-in template (a minimal TypeScript + Vue project); `plugins/schema/plugin.schema.json` is for editor validation of `plugin.json`. `plugins/page-sdk/` is the source for the host page bridge `/__aicode/aicode.js`, the component library (`@jieapi/plugin-sdk/ui`) and page type declarations; after changing it, run `npm run build:page-sdk` to regenerate `app/src/main/assets/plugin-ui/`, `plugins/sdk/dist/ui/` and `plugins/sdk/types/`.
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
| `definePlugin({ handlers })` | starts the NDJSON + binary IPC loop (prefers `PluginIpcServer`, falls back to NDJSON), routing the seven methods `tool.invoke` / `hook.invoke` / `ui.invoke` / `dashboard.invoke` / `backend.invoke` / `workflow.invoke` / `sessions.invoke` by `params.handler`; `workflow.invoke` handlers may return async generators; once per process |
| `hostCall(method, params)` | calls a host method; params and return type inferred from `HostMethodMap` |
| `emit(name, payload?, rawPayload?)` | pushes an event to the same plugin's open pages (`plugin.event`); an optional third `Uint8Array` rides as a binary event |
| `emitWorkflowEvent(turnId, event)` | sends one workflow event as a `workflow.event` notification |
| `githubMirror()` / `githubUrl(url, mirror?)` | `githubMirror()` reads `AICODE_GITHUB_MIRROR`; `githubUrl` uses it by default or an explicitly passed mirror prefix, and mirrors whitelisted GitHub URLs; never rewrites `api.github.com` |
| `log(message)` | writes to stderr, forwarded to the app log |
| `permissions.request(options)` / `cancel(requestId)` | native permission card |
| `workspaces.upsert/set/remove(backendId, …)` | typed wrapper for `host.workspaces.*` |
| `workspaces.setDefaultModel(backendId, providerId, model, workspaceId?)` | Positional wrapper for `host.workspaces.setDefaultModel`; omitting `workspaceId` sets the backend-wide default |
| `providers.register/setApiKey/listModels/addModel(params)` | Typed wrappers for the plugin runtime provider methods |
| `sessions.upsert/remove/replaceAll/setLoading/setError/setThinking/requestQuestion/cancelQuestion` | typed wrapper for `host.sessions.*` |
| `sessionSource.setMessages(options)` / `pushEvent(options)` | session source pushes |
| `workflows.readAttachment(attachmentId, turnId, options?)` | chunked workflow attachment reader |
| `toolDelegate(generator)` | wraps a delegated-execution handler |
| `createEventCoalescer({windowMs?, send, merge?})` | merges high-frequency `emit` events by key in a time window, returning a `CoalescedEventSender` (`push` / `flush` / `dispose`), default 16 ms, never merges `rawPayload` |
| `PluginIpcServer`, `binaryResult`, `isBinaryResult`, `encodeFrame`, `FrameDecoder`, `PluginRequestContext` | binary IPC server and frame helpers; see [Binary IPC and Streaming](/en/advanced/plugin/binary-ipc) |

The SDK covers the process side only; page-side types come from `@jieapi/plugin-sdk/page` and `@jieapi/plugin-sdk/page/vue`.

> The source has these new capabilities, and the `@jieapi/plugin-sdk` `package.json` version is currently **0.3.0**; `pluginApi` is `^1.1.0`, and authorization declarations follow source capabilities.

## Sample plugins

| Directory | Contributions | Demonstrates |
| --- | --- | --- |
| `community.demo-kit` | skills, agents, hooks, tools, workspaceTools | minimal declarative kit + project snapshot page |
| `capability-demo` | tools, uiEntries, shizuku, configPage | tool schemas, settings page, Shizuku |
| `ui-gallery` | uiEntries, configPage | usage of the bundled UI component library |
| `dev-tools` | workspaceTools | project tools drawer: build APK, clear cache |
| `memory-manager` | uiEntries | memory panel inside Settings |
| `chat-bridge` | uiEntries, hooks | page ↔ process events |
| `background-approval` | overlay, hooks | overlay + permission review |
| `backup-helper` | backup, hooks, uiEntries | backup events and `backup.data` |
| `provider-demo` | hooks, tools, configPage | resident process running a local OpenAI-compatible service and registering the provider at runtime |
| `external-api` | tools, configPage | tool calling an external API |
| `ssh-manager` | hooks, uiEntries, tools | connects servers on `app.started` and exposes tools |
| `team-chat` | modelAccess, uiEntries | group chat using the user's providers |
| `chat-display` | hooks | masks phone numbers in model request bodies and restores them in chat display (`chat.message.display`) |
| `editor-actions` | uiEntries | editor selection actions and whole-file JSON formatting |
| `editor-completions` | completions | resource-only completion word list (Kotlin) |
| `language-demo` | languages | TextMate syntax highlighting demo (`.demo`) |
| `lsp-gopls` | languageServers | registers gopls as the Go language server with one-tap install |
| `lsp-intelephense` | languageServers | registers Intelephense as the PHP language server |
| `theme-demo` | themes | resource-only theme pack: app colors, icons, terminal and background |

### Online plugin repository: let the AI copy a ready-made package

The sample sources above live in `plugins/samples/` of the AiVerse repository; **the plugin store index** lives in a separate repository, [yhdmgf/aiverseRules](https://github.com/yhdmgf/aiverserules), which only maintains `index.json` and its validators. Plugin source and packages live in each plugin repository's Releases:

| Content | Location |
| --- | --- |
| Store index (JSON with each plugin's `id` / `version` / `package_url`) | `https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json` (a CDN prefix can be configured in the plugin store mirror setting for mainland China) |
| Packaged plugin zips | Release assets `{id}_{version}.zip` in each plugin's source repository (e.g. `yhdmgf/aiverse-plugins` for official plugins); index entries may also use a direct `package_url` |
| Plugin icons | shipped in the plugin package or manifest `icon`; not in the index repository |

A package is exactly what gets installed on the phone (`plugin.json` at the root), so its structure is more direct than the source repository and works well for "unzip one, adapt it". In the local container's terminal, or by asking the AI directly:

```bash
# 1. Fetch the index and pick the plugin closest to what you want
curl -L https://cdn.gh-proxy.org/https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json

# 2. Download and unzip into the dev directory (dev-tools here); the folder name is up to you
mkdir -p ~/.aiverse/plugin-dev/my-plugin && cd ~/.aiverse/plugin-dev/my-plugin
# Download {id}_{version}.zip from the GitHub Release of repository + version in the index entry
curl -L -o pkg.zip <Release asset URL>
unzip -o pkg.zip && rm pkg.zip

# 3. Change id / name / version in plugin.json (the id must differ from the original), then edit main.js and pages as needed
```

After saving, open "Settings → Plugins → Dev" and tap "Reload" (see [Developer sideloading](./start#developer-sideloading)). Note: the runtime inside a package is a build artifact (`main.js` compiled from TypeScript / Vue); editing it directly works, but for source-level changes generate a project with `npm create aicode-plugin@latest` and rebuild with `node build.mjs`.

To browse many examples, see `yhdmgf/aiverse-plugins` and the source repositories in each entry's `repository`; the index repository itself only has `index.json`, `schema/` and `scripts/`.
