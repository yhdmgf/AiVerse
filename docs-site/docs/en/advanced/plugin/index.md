# Plugin Development

This document is derived from the current AiVerse source (`feature/plugins/`) and describes the **`plugin.json` manifest + JSON-RPC process protocol + page bridge** plugin system. Every number, field name, limit and behaviour below comes from the host implementation. The host validates the manifest against a whitelist: one misspelled field rejects the whole package, so check each item carefully.

::: tip Conventions
Code and identifiers are in English. "Host" means the AiVerse app itself; "process" means the Node / Python child process started by the plugin's `runtime`; "page" means an HTML file inside the plugin package, loaded by the host WebView.
:::

## At a Glance

| Item | Count | Notes |
| --- | --- | --- |
| Keys allowed at the top level of `plugin.json` | 15 | Includes optional `$schema`, `configPage`, `styleTokens`, `icon` |
| Keys allowed in `contributes` | 16 | 9 arrays + 5 authorization objects + `styleTokens` + `configPage` |
| Host slots (`slot`) | 13 | 12 UI slots + 1 data slot |
| Hook events | 18 | 14 observe, 3 transform, 1 review |
| Process-side `host.*` methods | 101 | Issued by the plugin process over stdout, including 6 upstream aliases and 4 placeholder methods |
| Page bridge branches | 99 | Includes 7 page-only capabilities and 3 `style.*` runtime appearance tokens |
| Style token fields | 20 | 6 radius, 5 opacity, 1 size, 1 shadow, 7 colors |
| Bundled sample plugins | 12 | `plugins/samples/` |

A plugin's lifecycle:

```text
plugin.zip
  → extract and validate (size / paths / duplicate entries)
  → parse plugin.json (whitelisted fields, formats, referenced paths)
  → read referenced files (HTML / Markdown / JSON existence and size)
  → install preview → user confirms → written to plugins/<id>/
  → once enabled, each contribution type takes effect separately:
      tools / hooks / sessionSources / action entries → process started on demand (JSON-RPC over stdio)
      page entries → host WebView loads the HTML, calls the host through the page bridge
      skills / agents / mcp / styleTokens → purely declarative, registered directly
      providers → registered at runtime via host.providers.register, added and removed with the plugin
```

## Recommended Stack: TypeScript + Vue

| Part | Recommendation | Deliverable |
| --- | --- | --- |
| Plugin logic | TypeScript + plugin SDK | esbuild produces the JavaScript runtime entry |
| Page interface | Vue 3 single-file components + TypeScript, preferring host `aicode-*` components | Vite produces HTML, JavaScript and CSS |
| Starting point | The standalone `plugins/template/` in the repository | Manifest, runtime and pages packaged together |

The host runs build output only and the developer owns the source. For skills, subagents or MCP configuration alone, plain Markdown / JSON is enough and neither a runtime nor a page is needed.

## Three Orthogonal Extension Axes

For remote environments, external agent engines and external session hosting, the plugin system splits three responsibilities into orthogonal axes that work alone or together:

| Axis | Manifest field | Responsibility | What the host takes over |
| --- | --- | --- | --- |
| Execution backend | `contributes.executionBackends` | File read/write, command execution, optional terminal PTY and workspace discovery | Workspace file tree, editor, Git, built-in tools and workspace switching |
| Agent workflow | `contributes.workflows` | Receives this turn's input and context, drives reasoning and the tool loop, produces stream events | Run hosting, background keep-alive, concurrency exclusion, abort and permission approval |
| External session source | `contributes.sessions` | Syncs session lists, pages history, handles create/delete/rename/pin | Sidebar grouping and incremental refresh, without binding a transport |

Common combinations: with `executionBackends` alone, the host still provides file browsing and the reasoning loop for a remote machine, cloud sandbox or custom container; with `workflows` alone, an external agent engine runs on the existing workspace while sessions and messages stay in the host database; declaring all three wires in the external runtime's workspaces, historical sessions and streaming execution completely.

## Reading Path

| Stage | What to read |
| --- | --- |
| Get it running | [Getting Started](./start)<br>package layout, install limits, packaging & sideloading, store updates and troubleshooting |
| Create and verify a project | [Quick Start](./quick-start)<br>[TypeScript + Vue Development and Build](./source-build) |
| Write the manifest | [Manifest Fields & Contribution Types](./manifest)<br>[Contributions & Authorization Declarations](./contributions) |
| Wire up the runtime | [Runtime Protocol & Delegated Execution](./runtime)<br>[AI Tools and Plugin Runtime](./tools-runtime)<br>[Process-side host.* API](./host-api) |
| Build pages | [Plugin Pages and Host Interfaces](./ui-pages)<br>[Page Styles, Components and Events](./ui-components)<br>[Page Bridge & Slot Entries](./page) |
| Specific capabilities | [Lifecycle Hooks](./hooks)<br>[Model Handles and Streaming Calls](./model-handles)<br>[System Overlays](./overlay)<br>[Shizuku and Plugin Providers](./shizuku-providers)<br>[Skills, Subagents and MCP](./skills-agents-mcp) |
| Sessions and toolchain | [External Session Source Protocol](./session)<br>[Toolchain, SDK & Sample Plugins](./sdk) |
| Ship it | [Packaging, Import and Troubleshooting](./packaging) |

## Capability Index

| Goal | Declaration / API | Reference |
| --- | --- | --- |
| Add rules, review roles or external tool services | `skills`, `agents`, `mcp` | [Skills, Subagents and MCP](./skills-agents-mcp)<br>[Contributions & Authorization Declarations](./contributions) |
| Let the AI call plugin logic | `tools` + `runtime` | [AI Tools and Plugin Runtime](./tools-runtime)<br>[Runtime Process Protocol](./runtime)<br>[Process-side host.* API](./host-api) |
| Observe runs, intercept requests, review on behalf, or extend backup | `hooks`, `backup` + `runtime` | [Lifecycle Hooks](./hooks) |
| Add workspace tools, settings pages, menu actions or a config page | `workspaceTools`, `uiEntries`, `configPage` | [Plugin Pages and Host Interfaces](./ui-pages)<br>[Page Bridge & Slot Entries](./page) |
| Read/write files, run commands, manage sessions, store secrets or make network requests | process `host.*` / page bridge | [Process-side host.* API](./host-api)<br>[Page Bridge & Slot Entries](./page) |
| Use themes, components, plugin events and file watching | `aicode-*`, `events`, `fs.watch` | [Page Styles, Components and Events](./ui-components)<br>[Page Bridge & Slot Entries](./page) |
| Call configured models directly and orchestrate tool loops | `modelAccess` + `model.*` | [Model Handles and Streaming Calls](./model-handles) |
| Create floating windows outside the app | `overlay` | [System Overlays](./overlay) |
| Run Android commands or connect upstream model services | `shizuku` + `host.providers.register` | [Shizuku and Plugin Providers](./shizuku-providers) |
| Connect external session lists and history messages | `sessionSources` + `runtime` | [External Session Source Protocol](./session) |

## Trust & Authorization

- Once enabled, all declared capabilities of the plugin take effect together; the plugin process has file, network and command capabilities inside the container, and pages can also operate the current execution environment through the host bridge.
- Sending messages to a session consumes tokens as usual and goes through the host's mode and tool permission checks; model handle requests count against the corresponding provider quota.
- Shizuku, system overlay, backup and restore events require separate authorization in the plugin details.
- Review handlers can approve pending calls, and HTTP hooks can read and rewrite request bodies; see [Lifecycle Hooks](./hooks) for the exact boundaries.

## Sample Plugins

The repository's `plugins/samples/` directory provides sample plugins to read through. The packages actually distributed by the plugin store live in [yhdmgf/aiverseRules](https://github.com/yhdmgf/aiverserules). For setup steps and troubleshooting, see [Getting Started](./start).
