---
description: "AiVerse Docs — Plugin Development: This document is derived from the current AiVerse source (feature/plugins/) and describes the plugin.json manifest + JS…"
---

# Plugin Development

This document is derived from the current AiVerse source (`feature/plugins/`) and describes the **`plugin.json` manifest + JSON-RPC process protocol + page bridge** plugin system. Every number, field name, limit and behaviour below comes from the host implementation. The host validates the manifest against a whitelist: one misspelled field rejects the whole package, so check each item carefully.

::: tip Conventions
Code and identifiers are in English. "Host" means the AiVerse app itself; "process" means the Node / Python child process started by the plugin's `runtime`; "page" means an HTML file inside the plugin package, loaded by the host WebView.
:::

## At a Glance

| Item | Count | Notes |
| --- | --- | --- |
| Keys allowed at the top level of `plugin.json` | 15 | Includes optional `$schema`, `configPage`, `styleTokens`, `icon` |
| Keys allowed in `contributes` | 25 | 18 arrays + 6 objects + the `configPage` string |
| Host slots (`slot`) | 14 | 13 UI slots + 1 data slot |
| Hook events | 34 | 29 observe, 4 transform, 1 review |
| Process-side `host.*` methods | 106 | Issued by the plugin process over stdout, including the `host.sessions.*` and `host.log` upstream-compatible aliases |
| Page bridge branches | 100 | Includes 11 page-only capabilities (3 of them `style.*` runtime appearance tokens) |
| Style token fields | 20 | 6 radius, 5 opacity, 1 size, 1 shadow, 7 colors |
| Bundled sample plugins | 20 | `plugins/samples/` |

A plugin's lifecycle:

```text
plugin.zip
  → extract and validate (size / paths / duplicate entries)
  → parse plugin.json (whitelisted fields, formats, referenced paths)
  → read referenced files (HTML / Markdown / JSON existence and size)
  → install preview → user confirms → written to plugins/<id>/
  → once enabled, each contribution type takes effect separately:
      tools / hooks / sessionSources / sessions / executionBackends / workflows / dashboards / action entries → process started on demand (binary IPC first, NDJSON fallback)
      page entries → host WebView loads the HTML, calls the host through the page bridge
      skills / agents / mcp / themes / styleTokens → purely declarative, registered directly
      providers → static contributes.providers entries are written at enable time; runtime host.providers.register updates address, models, and keys
```

## Recommended Stack: TypeScript + Vue

| Part | Recommendation | Deliverable |
| --- | --- | --- |
| Plugin logic | TypeScript + plugin SDK | esbuild produces the JavaScript runtime entry |
| Page interface | Vue 3 single-file components + TypeScript, preferring host `aicode-*` components | Vite produces HTML, JavaScript and CSS |
| Starting point | The standalone `plugins/template/` in the repository | Manifest, runtime and pages packaged together |

The host runs build output only and the developer owns the source. For skills, subagents or MCP configuration alone, plain Markdown / JSON is enough and neither a runtime nor a page is needed.

## Extension Axes

| Axis | Manifest field | Responsibility | What the host takes over |
| --- | --- | --- | --- |
| External session source | `contributes.sessionSources` | Sync session lists, page history, push messages and incremental events | Sidebar grouping and chat-page projection, without binding a transport |
| Custom tools / actions | `contributes.tools`, `contributes.uiEntries[].handler` | The plugin process implements tools or entry actions | On-demand process start, JSON-RPC calls, timeouts and circuit breaking |
| Declarative resources | `contributes.skills`, `agents`, `mcp`, `languages`, `completions`, `languageServers` | Provide skills, subagents, MCP configs, grammars and completions | Install validation, registration and plugin-scoped namespacing |
| Custom working modes | `contributes.modes` | Provide plugin modes (name, icon, system prompt, base mode and tool filters) | Mode menu grouping, session switching and runtime prompt/tool filtering |

`contributes.modes` adds plugin-defined modes to the "Plugin modes" group of the chat mode menu: permissions still come from the `build` / `plan` / `expert` base mode, and the plugin only defines the prompt and tool filters. It needs no `runtime`; see [Contributions & Authorization Declarations](./contributions).

The manifest also provides `contributes.executionBackends` (plugin execution backends), `contributes.workflows` (plugin agent workflows) and `contributes.themes` (plugin theme packs); binary IPC, streaming commands/health checks, the full plugin workspace lifecycle, workflow ordinary attachments and conversation context are wired in (see the [runtime protocol](/en/advanced/plugin/runtime)). External session sources support both `sessionSources` and the newer `sessions` (`sessions.invoke`) protocol.

## Reading Path

| Stage | What to read |
| --- | --- |
| Get it running | [Getting Started](./start)<br>package layout, install limits, packaging & sideloading, store updates and troubleshooting |
| Create and verify a project | [Quick Start](./quick-start)<br>[TypeScript + Vue Development and Build](./source-build) |
| Write the manifest | [Manifest Fields & Contribution Types](./manifest)<br>[Contributions & Authorization Declarations](./contributions) |
| Wire up the runtime | [Runtime Protocol & Delegated Execution](./runtime)<br>[AI Tools and Plugin Runtime](./tools-runtime)<br>[Process-side host.* API](./host-api) |
| Build pages | [Plugin Pages and Host Interfaces](./ui-pages)<br>[Page Styles, Components and Events](./ui-components)<br>[Page Bridge & Slot Entries](./page) |
| Specific capabilities | [Lifecycle Hooks](./hooks)<br>[Model Handles and Streaming Calls](./model-handles)<br>[System Overlays](./overlay)<br>[Shizuku and Plugin Providers](./shizuku-providers)<br>[Skills, Subagents and MCP](./skills-agents-mcp) |
| Sessions and toolchain | [External Session Source Protocol](./session)<br>[Plugin Execution Backends](./execution-backends)<br>[Plugin Agent Workflows](./workflows)<br>[Theme Pack Plugins](./themes)<br>[Binary IPC and Streaming](./binary-ipc)<br>[Toolchain, SDK & Sample Plugins](./sdk) |
| Ship it | [Packaging, Import and Troubleshooting](./packaging) |

## Capability Index

| Goal | Declaration / API | Reference |
| --- | --- | --- |
| Add rules, review roles or external tool services | `skills`, `agents`, `mcp` | [Skills, Subagents and MCP](./skills-agents-mcp)<br>[Contributions & Authorization Declarations](./contributions) |
| Let the AI call plugin logic | `tools` + `runtime` | [AI Tools and Plugin Runtime](./tools-runtime)<br>[Runtime Process Protocol](./runtime)<br>[Process-side host.* API](./host-api) |
| Observe runs, intercept requests, review on behalf, or extend backup | `hooks`, `backup` + `runtime` | [Lifecycle Hooks](./hooks) |
| Add workspace tools, settings pages, menu actions or a config page | `workspaceTools`, `uiEntries`, `configPage` | [Plugin Pages and Host Interfaces](./ui-pages)<br>[Page Bridge & Slot Entries](./page) |
| Read/write files, run commands, manage sessions, store secrets or make network requests | process `host.*` / page bridge | [Process-side host.* API](./host-api)<br>[Page Bridge & Slot Entries](./page) |
| Use style tokens, components, plugin events and file watching | `aicode-*`, `events`, `fs.watch` | [Page Styles, Components and Events](./ui-components)<br>[Page Bridge & Slot Entries](./page) |
| Publish App colors, icons, terminal/editor colors or a background | `themes` (`schemaVersion: 1` JSON) | [Theme Pack Plugins](./themes)<br>[Theme pack manifest](./manifest#theme-packs)<br>[Pure-resource theme pack](./packaging#pure-resource-theme-pack) |
| Let a model read/write remote files, run commands or share terminals | `executionBackends` + `runtime` | [Plugin Execution Backends](./execution-backends)<br>[Process-side host.* API](./host-api) |
| Drive a whole turn from the plugin process and stream workflow events | `workflows` + `runtime` | [Plugin Agent Workflows](./workflows)<br>[Binary IPC and Streaming](./binary-ipc) |
| Call configured models directly and orchestrate tool loops | `modelAccess` + `model.*` | [Model Handles and Streaming Calls](./model-handles) |
| Create floating windows outside the app | `overlay` | [System Overlays](./overlay) |
| Run Android commands or connect upstream model services | `shizuku` + `host.providers.register` | [Shizuku and Plugin Providers](./shizuku-providers) |
| Connect external session lists and history messages | `sessionSources` / `sessions` + `runtime` | [External Session Source Protocol](./session) |

## Trust & Authorization

- Once enabled, all declared capabilities of the plugin take effect together; the plugin process has file, network and command capabilities inside the container, and pages can also operate the current execution environment through the host bridge.
- Sending messages to a session consumes tokens as usual and goes through the host's mode and tool permission checks; model handle requests count against the corresponding provider quota.
- Shizuku, the SSH bridge, backup and restore events, and chat display transforms require separate authorization in the plugin details; system overlays need the app's system "display over other apps" permission, and the first `overlay.create` records the plugin-level grant automatically.
- Review handlers can approve pending calls, and HTTP hooks can read and rewrite request bodies; see [Lifecycle Hooks](./hooks) for the exact boundaries.

## Sample Plugins

The repository's `plugins/samples/` directory provides sample plugins to read through. The store index lives in [yhdmgf/aiverseRules](https://github.com/yhdmgf/aiverserules), while packages are distributed from each plugin repository's Releases. For setup steps and troubleshooting, see [Getting Started](./start).
