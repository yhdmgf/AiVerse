---
description: "AiVerse Docs — Manifest Fields & Contribution Types: complete plugin.json reference covering metadata, runtime, permissions and all supported contribution declarations."
---

# Manifest Fields & Contribution Types

## plugin.json fields

```json
{
  "$schema": "../schema/plugin.schema.json",
  "manifestVersion": 1,
  "id": "community.demo-kit",
  "name": { "default": "Demo Kit", "zh-CN": "演示套件" },
  "version": "1.0.0",
  "publisher": "community",
  "repository": "https://github.com/example/demo-kit",
  "description": { "default": "A demo plugin.", "zh-CN": "演示插件。" },
  "license": "MIT",
  "icon": "icons/icon.png",
  "engines": { "pluginApi": "^1.1.0" },
  "runtime": {
    "type": "javascript",
    "entry": "dist/main.js",
    "dependencies": { "tool": "npm", "file": "package.json" },
    "resident": true
  },
  "contributes": {}
}
```

**Exactly these 15 keys** are allowed at the top level; anything else is rejected with `UNSUPPORTED_FIELD`:

| Field | Required | Notes |
| --- | --- | --- |
| `$schema` | no | Editor hint only; the host ignores its content |
| `manifestVersion` | yes | Integer `1`; any other value is rejected |
| `id` | yes | `publisher.name`, regex below |
| `name` | yes | Localized text, ≤ 80 characters, no newlines |
| `version` | yes | Strict semver; build metadata is dropped |
| `publisher` | yes | Must equal the first segment of `id` |
| `repository` | yes | `https://`, must have a host and a non-empty path, no credentials / query / fragment, ≤ 300 |
| `description` | yes | Localized text, ≤ 600 characters, newlines allowed |
| `license` | yes | ≤ 100 characters |
| `icon` | no | Built-in icon name, or an in-package `.png` / `.webp` path |
| `engines` | yes | Must be `{ "pluginApi": "range" }` |
| `runtime` | conditional | Required when `tools` / `hooks` / `sessionSources` / `sessions` / `executionBackends` / `workflows` / `dashboards` are non-empty, or any `uiEntries` item has a `handler` |
| `contributes` | no | The contribution set; **may be omitted entirely** (e.g. a pure-appearance plugin that only uses top-level `styleTokens`) |
| `configPage` | no | Config page HTML path; may also be written as `contributes.configPage` |
| `styleTokens` | no | Style tokens; may also be written as `contributes.styleTokens` (when both exist, `contributes` wins) |

### id and publisher

- `id` regex: `^[\p{L}][\p{L}\p{N}_-]{0,31}\.[\p{L}][\p{L}\p{N}_-]{0,31}$`, each segment ≤ 32 characters, Unicode letters allowed;
- `publisher` regex: `^[a-z][a-z0-9-]{0,31}$`, lowercase ASCII only, and must equal the first segment of `id`;
- Consequently the first segment of `id` is still restricted by `publisher` to lowercase ASCII such as `yhdmgf`; the second segment (plugin name) may use Chinese;
- Manifest `id` must not start with `dev-` (the host reserves that prefix for development plugins).
- `id` is also the install directory name. On the store side the first segment must be the author name; `aiverse.*` is reserved for official plugins.

### Localized text

`name`, `description` and the `title` / `description` of each contribution all accept two forms:

```json
{ "name": "演示套件" }
```

```json
{ "name": { "default": "Demo Kit", "zh-CN": "演示套件", "en": "Demo Kit" } }
```

Object form: 1–16 keys; keys are `default` or a language tag (regex `^[a-z]{2,3}(-[a-z0-9]{2,8})*$`; `zh_CN` and `zh-cn` normalize to `zh-cn`); values are non-empty and within the length limit; duplicate keys after normalization are invalid. `default` is **not** mandatory.

Lookup order: full tag (`zh-CN`) → language part (`zh`) → `default` → `en` → first entry.

### version and engines.pluginApi

- `version` must be `major.minor.patch`, optionally with `-prerelease` and `+build` (the latter is dropped when parsed); no leading zeros.
- `pluginApi` is one or more whitespace-separated comparators; all must match: `^1.1.0`, `~1.1.0`, `>=1.1.0`, `>1.1.0`, `<=2.0.0`, `<2.0.0`, `=1.1.0`, or a bare `1.1.0` (exact). `1.x`, `*`, `||` and hyphen ranges are not supported. The host's plugin API is `1.1.0`; a range that does not include it is rejected with `API_INCOMPATIBLE`. Plugins using `contributes.executionBackends`, `contributes.workflows`, `contributes.modes`, `contributes.languages`, `contributes.completions`, `contributes.languageServers`, `contributes.dashboards`, or `uiEntries[].when` should require `^1.1.0`.

### Icon

If `icon` ends with `.png` / `.webp` it is treated as an in-package bitmap (must satisfy the path constraints, exist, and be ≤ 256 KiB); otherwise it must be a built-in icon name matching `^[a-z][a-z0-9-]{0,31}$`. `.svg` / `.jpg` are rejected outright rather than treated as names. If omitted, the host default icon is used.

### runtime

```json
{
  "runtime": {
    "type": "javascript",
    "entry": "dist/main.js",
    "command": ["node", "--max-old-space-size=256", "dist/main.js"],
    "dependencies": { "tool": "npm", "file": "package.json" },
    "resident": true
  }
}
```

| Field | Required | Notes |
| --- | --- | --- |
| `type` | yes | `javascript` (default `node <entry>`) or `python` (default `python3 <entry>`) |
| `entry` | yes | In-package entry; extension must match `type`, capped at 2 MiB |
| `command` | no | Overrides the launch command: 1–16 parts, each non-empty, ≤ 200 characters, not starting with `/`, no `..`; passed to `execve` directly, no shell |
| `dependencies` | no | `tool` is `npm` (`file` must be `.json`) or `pip` (`file` must be `.txt`) |
| `resident` | no | When `true` the process is exempt from idle recycling; it is still closed on disable, uninstall, version replacement or app exit |

Only these 5 keys are allowed inside `runtime`. `runtime` is mandatory when: `contributes.tools`, `contributes.hooks`, `contributes.sessionSources`, `contributes.sessions`, `contributes.executionBackends`, `contributes.workflows`, or `contributes.dashboards` is non-empty, or any `uiEntries` item has a `handler`.

## Contribution types

`contributes` is an object whose allowed keys are **exactly these 25**; any other key is rejected with `UNSUPPORTED_CONTRIBUTION`. Writing `contributes` with all items empty is also invalid.

| Key | Shape | Purpose | Needs runtime |
| --- | --- | --- | --- |
| `tools` | array ≤ 64 | AI-callable tools | yes |
| `skills` | array ≤ 64 | Skill Markdown | no |
| `agents` | array ≤ 64 | Sub-agent definitions | no |
| `workspaceTools` | array ≤ 64 | Page entries in the project tools drawer | no |
| `modes` | array ≤ 16 | Plugin working modes shown below the built-in modes in the chat mode menu (separated by a divider) | no |
| `uiEntries` | array ≤ 64 | Entries mounted into 14 host slots | only entries with a `handler` |
| `dashboards` | array ≤ 2 | Custom panels above the chat input | yes |
| `hooks` | array ≤ 64 | Lifecycle hooks | yes |
| `mcp` | array ≤ 64 | MCP server config files | no |
| `sessionSources` | array ≤ 64 | External session sources (legacy protocol) | yes |
| `sessions` | array ≤ 32 | External session sources (new `sessions.invoke` protocol) | yes |
| `executionBackends` | array ≤ 32 | Plugin execution backends (filesystem, command, terminal, workspace) | yes |
| `workflows` | array ≤ 32 | Plugin agent workflows (turns, cancel, compaction, titles) | yes |
| `providers` | array ≤ 64 | OpenAI-compatible upstreams bundled by the plugin | no |
| `languages` | array ≤ 16 | TextMate grammars for the editor | no |
| `completions` | array ≤ 16 | Editor completion word lists | no |
| `languageServers` | array ≤ 16 | Local LSP servers | no |
| `shizuku` | object | Declares Shizuku use for system commands | no |
| `ssh` | object | Declares SSH bridge use | no |
| `backup` | object | Declares receiving backup / restore events | no |
| `modelAccess` | object | Declares calling the user's configured providers | no |
| `overlay` | object | Declares system overlays | no |
| `styleTokens` | object | Purely decorative host appearance | no |
| `themes` | array 1–8 (theme-only plugins) | Theme packs (`schemaVersion: 1` JSON) | no |
| `configPage` | string | Config page inside the plugin detail | no |

Every `id` inside an array is a local ID: regex `^[A-Za-z][A-Za-z0-9_-]{0,63}$`, unique within its array (`DUPLICATE_ID`).

### modes

Each item declares a plugin-defined working mode. A mode adds no new permission semantics: at runtime permissions are still evaluated with the built-in mode mapped from `baseMode`; the plugin only defines the name, icon, prompt and tool filter. Like `configPage`, `modes` needs no `runtime`.

```json
{
  "contributes": {
    "modes": [
      {
        "id": "review",
        "name": { "default": "Code Review", "zh-CN": "代码审查" },
        "description": { "default": "Read-only review.", "zh-CN": "只读审查。" },
        "icon": "shield",
        "baseMode": "plan",
        "prompt": "content/review.md",
        "toolsAllow": ["readFile", "list", "search"],
        "toolsDeny": ["writeFile", "Bash"]
      }
    ]
  }
}
```

| Field | Required | Notes |
| --- | --- | --- |
| `id` | yes | Local ID, unique within the plugin; the session key is `<pluginId>:<localId>` |
| `name` | yes | Localized text, ≤ 80 characters |
| `description` | no | Localized text, ≤ 600 characters, empty by default |
| `icon` | no | Built-in icon short name matching `^[a-z][a-z0-9-]{0,31}$`, default `sliders` |
| `baseMode` | no | `build`, `plan` or `expert`, default `build`; `auto` is rejected with `FIELD_INVALID` |
| `prompt` | no | In-package `.md` relative path; the file must exist and not be blank. The body is injected into the system prompt after the role identity |
| `toolsAllow` | no | Tool allowlist, array ≤ 64; empty (default) means no allowlist restriction. Each item matches `^[A-Za-z][A-Za-z0-9_.-]{0,63}$` |
| `toolsDeny` | no | Tool denylist, array ≤ 64; when a tool is in both lists, deny wins |

Runtime behavior:

- Once the plugin is enabled, its modes appear below the built-in modes in the chat input mode menu (separated by a divider). Selecting one stores the custom mode key on the session and permissions follow `baseMode`.
- The effective tools are: the available tool set filtered by a non-empty `toolsAllow`, then `toolsDeny` removed. Custom modes always remove `planMode` so the session mode and custom mode cannot drift apart.
- Disabling or uninstalling the plugin removes its modes immediately; if a session's stored key no longer resolves, the session falls back to its saved base permission mode.
- A plugin config page can override manifest defaults by writing `data://modes.json` through the existing page bridge `aicode.fs.write`. The override file is `{ "modes": [ ... ] }`; when valid, the whole list replaces the manifest declaration. Up to 16 entries and at most 256 KiB. In override entries, `baseMode` is required (`build` / `plan` / `expert`; a missing or invalid value skips that entry) and `name` is required (string ≤ 200, localized values ≤ 600, unlike the manifest's ≤ 80 limit); `prompt` holds the prompt text inline (strings over 128 KiB characters become an empty string); other fields follow the table above. A missing, unparseable, oversized, or over-16-entry file falls back to manifest defaults, and invalid entries are skipped. The host re-reads the file when opening the mode menu or before sending a message, so saved changes take effect on the next turn.

### dashboards

Mounts a custom panel above the chat input (after provider panels). Its content is an Adaptive Card returned by a runtime handler. Panels don't take up space by default: one appears only after the handler first returns a card; afterwards returning `null` hides it for that refresh (yielding its place), and a later refresh triggered by `refreshOn` that returns a card shows it again — so the plugin decides when it is shown. Panels have no fixed title: the collapsed state shows the card's `compact`, and when expanded `compact` stays as the top row with `body` below it, all determined by the card. For compatibility with older plugins, manifest parsing accepts and ignores a legacy `contributes.dashboards[].title` field instead of rejecting it as an unsupported field. The same handler also receives `submit` callbacks from buttons inside the card, so it can keep state in the process. Requires `runtime`; at most 2 dashboards per plugin and 4 visible at once.

```json
{
  "contributes": {
    "dashboards": [
      {
        "id": "quota",
        "handler": "dashboard.render",
        "refreshOn": ["session", "done", "manual", "button"]
      }
    ]
  }
}
```

| Field | Required | Description |
| --- | --- | --- |
| `id` | yes | Local ID, unique among the plugin's dashboards |
| `handler` | yes | Runtime handler name, invoked via `dashboard.invoke` |
| `refreshOn` | no | Refresh triggers: `session` (session ready) / `llm` (after each model request) / `done` (after one agent turn) / `manual` (manual refresh) / `button` (refresh button inside the card); defaults to `session`, `done`, `manual`, `button` when omitted or empty |

The `chat.input.toolbar` slot only accepts handler entries. Its handler may return an Adaptive Card (as the whole result or in a `card` field); the host shows it in a bottom sheet, and buttons with `action: "submit"` call the same handler with `kind: "action"`, `action.id` and `formValues`. A `chat.input.toolbar` entry appears as an icon button of the same size as built-in buttons, to the left of the "+" attachment button; set `icon` explicitly.

Handler arguments and return values are in [process protocol](/en/advanced/plugin/tools-runtime#custom-dashboard-handler); card syntax and `submit` callbacks are in [custom dashboards](/en/advanced/dashboard-cards#plugin-dashboards). A complete example lives in `plugins/samples/dashboard-demo/`.

`executionBackends` items take `id`, `title` (or legacy `name`), `description?`, `capabilities?` and required `handlers`. Capabilities: `filesystem` (default true), `command` (default true), `terminal`, `fileWatch`, `portForward`, `isRemoteEnvironment` (default true), `workspaceDiscovery` (`scan` / `register` / `hybrid`), `projectConfigLocation` (`workspaceDir` / `appPrivateDir`). Enabling `filesystem`, `command` or `terminal` requires `handlers.fs`, `handlers.exec` or `handlers.terminal` respectively; `isRemoteEnvironment` must be `false` when `projectConfigLocation` is `workspaceDir`; optional handlers include `execStream`, `execHealth`, `workspaceList`, `workspaceCreate`, `workspaceDelete`, `workspaceSelect`.

> **Current support**: `execStream` / `execHealth` are now live; `workspaceList` / `workspaceCreate` / `workspaceDelete` / `workspaceSelect` are wired into `WorkspaceRepository` lifecycle; `fileWatch` / `portForward` pass their manifest values through as capability bits, but the execution-backend protocol has no handler for them yet (file watching still uses page bridge `fs.watch` / local `host.ports.*`). Full protocol: [Plugin Execution Backends](/en/advanced/plugin/execution-backends).

`workflows` items take `id`, `title`, `description?`, `capabilities?` and required `handlers.startTurn` / `handlers.cancelTurn`. Capabilities: `streaming` (default true), `tools` (default true), `compaction`, `titleGeneration`, `attachments`; optional handlers are `compact` and `generateTitle`.

> **Current support**: `workflow.invoke` is dispatched by `definePlugin()` and supports binary-IPC streaming events; `startTurn` receives ordinary files and images, `providerId` / `model` / `reasoningEffort`, and up to 20 `recentMessages`. Attachment handles expire with the turn (reading after the turn ends or `startTurn` returns throws `ATTACHMENT_EXPIRED`). On the binary stream path the host ignores a generator return value, so yield terminal events explicitly. Full protocol: [Plugin Agent Workflows](/en/advanced/plugin/workflows).

### External session sources

Two contributions coexist: legacy `sessionSources` (up to 64 items, `ui.invoke`, requires `handlers.listSessions` and `handlers.readSession`) and new `sessions` (up to 32 items, `sessions.invoke`). Each `sessions` item allows only `id`, `title` (required localized text ≤ 80), `description?` (≤ 600), and required `handlers` with `readMessages` required plus optional `refresh`, `watchMessages`, `readAttachment`, `createSession`, `deleteSession`, `renameSession`, `pinSession`. Both require `runtime`; `sessions` uses `^1.1.0`. `refresh`, `readMessages`, `readAttachment`, `createSession`, `deleteSession`, `renameSession`, and `pinSession` are wired; `watchMessages` remains notification-only. Full protocol, response shapes, limits and push APIs: [External Session Source Protocol](/en/advanced/plugin/session).

### Theme packs

Theme packs provide static appearance resources only and need no `runtime`. A non-empty `contributes.themes` requires the whole manifest to be a **theme-only pack**: 1–8 items, each using `{id, file}`, with a unique local `id` and `file` pointing to a `.json` relative to the ZIP root. It cannot be combined with top-level `runtime`, `configPage` (top-level or `contributes.configPage`) or any other contribution such as `tools` / `hooks` / `uiEntries` / `workflows` / `sessions` / `styleTokens`; such manifests fail with `FIELD_INVALID` / `UNSUPPORTED_CONTRIBUTION`.

```json
{
  "contributes": {
    "themes": [{"id": "paper", "file": "themes/paper.json"}]
  }
}
```

A minimal `themes/paper.json` that only overrides icon colors:

```json
{
  "schemaVersion": 1,
  "name": "Paper Garden",
  "iconColors": {
    "light": {"normal": "#44352D", "selected": "#9A5038"},
    "dark": {"normal": "#F0E0D2", "selected": "#FFB59B"}
  }
}
```

A theme JSON is capped at 128 KiB and rejects unknown fields. `schemaVersion` must be the integer `1`, and `name` is a non-empty single-line name up to 80 characters. Provide at least one of the following appearance parts. Every color is an opaque `#RRGGBB` — no shorthand, alpha channel or color names.

| Field | Format |
| --- | --- |
| `app` | Must provide both `light` and `dark`. Each seed has 10 color fields: `primary`, `secondary`, `tertiary`, `background`, `surface`, `surfaceVariant`, `onSurface`, `onSurfaceVariant`, `outline`, `outlineVariant`. `background` must match the mode (relative luminance at least 0.5 for light, below 0.5 for dark). |
| `icons` | Up to 256 entries. Keys are dot-separated ASCII identifiers such as `chat.menu`; each segment starts with a lowercase letter followed by ASCII letters or digits, up to 80 characters. Each entry contains at least one of `file`, `lightColor` or `darkColor`. Only icons wired into the host are overridden; unknown keys are not shown. |
| `glyphs` | Up to 256 entries. Keys are Feather graphic names such as `search` or `trash-2` (case, underscore, space and hyphen insensitive; normalized to lowercase kebab-case, e.g. `Trash2` → `trash-2`) or the `*` fallback; after normalization they must be a built-in Feather icon name and at most 80 characters. Each entry contains at least one of `file`, `lightColor` or `darkColor`. One graphic entry is shared by every use of that graphic across the app; unknown names fail import validation. |
| `iconColors` | Use `light` and `dark` to supply icon role colors. Roles are `normal`, `muted` and `selected`; declare as needed, but at least one color must be present. |
| `terminal` | Provides `background`, `foreground`, `cursor` and `ansi`. `ansi` must contain 16 colors: the first 8 standard and the last 8 bright variants. |
| `editor` | Provide at least one of `light` / `dark`. Each provides `background`, `foreground`, `comment`, `string`, `keyword`, `number`, `function`, `type`, `variable`, `constant`, `operator`, and optional `selection`. Light backgrounds need relative luminance at least 0.5 and dark below 0.5; a missing side falls back to the built-in editor preset. |
| `background` | `file` points to a background image in the package; `opacity` is optional, defaults to `0.15`, and ranges from `0` to `0.2`. |

Entries in `icons` and `glyphs` with only `file` keep the image's original colors; `lightColor` / `darkColor` tint the icon for the current light or dark mode, and a bitmap keeps its original colors when the current mode has no color configured. Icons resolve in the order `icons` slot key → `glyphs` graphic name → `glyphs["*"]` fallback → `iconColors` role color when called with a slot key → built-in icon; `iconColors` never tints theme bitmaps.

Image `file` paths are also relative to the ZIP root, not the theme JSON's directory. Icons and `glyphs` graphics accept static PNG / WebP with transparency, up to 256 KiB and 256 px per edge; backgrounds accept static PNG / JPEG / WebP, up to 4 MiB, 8192 px per edge and 24 million total pixels. No extra thumbnail is required — the host generates it. Themes never load external URLs or run scripts or pages.

Theme packs need no runtime SDK. TypeScript projects can import `ThemePluginManifest` and `ThemePackSpec` from `@jieapi/plugin-sdk` for type checking. Package and import one as a [pure-resource theme pack](/en/advanced/plugin/packaging#pure-resource-theme-pack); after enabling it, choose the whole theme or per-slot sources in Appearance settings.
