---
description: "AiVerse Docs — Packaging, Import and Troubleshooting: Runtime and page plugins can be verified with developer sideload first, then delivered as a .zip con…"
---

# Packaging, Import and Troubleshooting

Runtime and page plugins can be verified with [developer sideload](/en/advanced/plugin/quick-start#3-developer-sideload) first, then delivered as a `.zip` containing the manifest and runtime files. Build conventions are in [TypeScript + Vue Development and Build](/en/advanced/plugin/source-build).

## Packaging

### Standalone project

In the plugin project root, typecheck and build first, then package the runtime files. The commands below match the default layout of the standalone template:

```bash
npm run typecheck
npm run build
zip -r ../my-plugin-1.0.0.zip plugin.json dist schemas
```

Add directories according to the manifest:

| Content | Include in the package |
| --- | --- |
| `plugin.json`, runtime entry, page HTML and assets | Required: every file the manifest references plus its dependencies |
| `skills/`, `agents/`, `mcp/`, `schemas/` and similar | Include when the matching capability is declared |
| `package.json` / lockfile, `requirements.txt` | Keep when using `runtime.dependencies` |
| `src/`, dev typings, build scripts | Not used at runtime, may stay in the source repository |
| `node_modules`, virtualenv, `.git`, caches, fixtures, secrets | Exclude |

`plugin.json` must sit directly at the archive root, never `my-plugin/plugin.json`. Page assets must ship too, never the HTML alone.

### Pure-resource theme pack

Write `plugin.json` and the theme JSON according to the [theme manifest](/en/advanced/plugin/manifest#theme-packs), then put the referenced images in the ZIP. For example, with themes under `themes/` and images under `images/`:

```bash
zip -r ../paper-theme-1.0.0.zip plugin.json themes images
```

Omit `images` when you only provide colors. Theme packs need no build and can be used via developer sideload, ZIP import, or the plugin store like any other plugin. After confirming the install, enable the plugin, then open **Settings → Appearance → Customization → Theme packs** to pick the whole theme or per-slot sources; enabling does not change the current appearance automatically. On update, selected themes continue by the same local ID and only the appearance parts still provided by the new version are kept. Disabling or uninstalling the pack revokes only selections that came from it, without changing sources from other places.

Word-list completion plugins are pure resource packages as well: declare `contributes.completions` and drop the JSON word list into the ZIP; no `runtime`, no build. See `plugins/samples/editor-completions/`.

Local LSP server declarations (`contributes.languageServers`) also need no `runtime` or build; never bundle the server binary into the ZIP, install it on the using side into the container `PATH` instead. A plugin may declare an install command via `install` so the user can one-tap install from the plugin detail or the editor status bar. See `plugins/samples/lsp-gopls/`.

### In-repository projects

Projects under `plugins/samples/` can be packaged from the repository root with the packaging script, replacing `<dir>` with the actual directory name:

```bash
python3 scripts/package-plugins.py <dir>
```

The script builds first, then writes `plugin-packages/<plugin-id>-<version>.zip`; omit the directory name to package every project. It skips `node_modules`, `.git` and similar, and checks archive size and file count.

## Install limits

Any violation rejects the whole package, and sideload is subject to the same limits:

| Item | Limit |
| --- | --- |
| Archive size | 64 MiB |
| File count | 2000 |
| Single file | 32 MiB |
| Total uncompressed size | 128 MiB |
| Paths | No absolute paths, no `..`, `.`, empty segments or backslashes, max 200 characters and 8 levels deep |
| Duplicate files | Not allowed, including case-only differences |

These caps let a package carry compiled binaries and front-end build output. Note the archive cap counts **compressed** bytes while a statically linked executable is already a compressed container with a poor ratio, so plan sizes against the uncompressed budget.

Declared files have their own per-file caps:

| Content | Limit |
| --- | --- |
| `plugin.json` | 256 KiB |
| Runtime entry | 2 MiB |
| Skill / subagent Markdown | 512 KiB |
| Page HTML | 2 MiB |
| Editor completion vocabulary JSON | 256 KiB |
| Editor TextMate grammar JSON | 2 MiB |
| Tool JSON Schema | 256 KiB |
| MCP configuration | 256 KiB |
| Theme JSON | 128 KiB |
| Theme icon / glyph image | 256 KiB |
| Theme background image | 4 MiB |

## Import and update

Transfer the `.zip` to the phone, open **Settings → Plugins** and tap "**+**" in the top-right corner to import a local file, or import from a repository / link: repository mode accepts `owner/repo`, GitHub repository URLs and their Releases / tree pages, reading `{id}_{version}.zip` assets from Releases; link mode accepts direct plugin package links and Release asset links. The confirmation page lists the capabilities the plugin provides; confirm to finish installing, and the plugin stays disabled until you enable it in the list or on the detail page. Opening a `.zip` plugin package with "Open with" in a file manager, opening a plugin link (direct package link, GitHub repository or Release page) with "Open with" from a browser or another app, or sharing a `.zip` package or text containing a plugin link to AiVerse from another app also enters the same import flow directly.

- A package with the same `id` replaces the previous install directory, even at an identical version; every import needs a fresh confirmation.
- Repository import only resolves `{id}_{version}.zip` assets in non-draft Releases: for each plugin it prefers a stable version (the Release is not marked prerelease and the version has no prerelease suffix), falls back to a prerelease release only when no stable asset exists, then picks the highest version; the manifest `id` / `version` / `repository` must match the selected asset and repository, otherwise the install is refused.
- Disabling only turns capabilities off; uninstalling clears the plugin directory and its `data://` data.
- Plugin data, grants and runtime state live in host storage and are never written back into the package.
- Sideloaded projects never take part in online updates; ordinary `.zip` imports still work.

## Import failure checklist

| Message | What to check |
| --- | --- |
| No plugin.json at the archive root | Did packaging add an extra directory level |
| plugin.json has missing / invalid fields | Match the field path in the error against the [manifest reference](/en/advanced/plugin/manifest) |
| Unsupported field / content type for this version | Does the host support that capability; unknown fields reject the install |
| Handler declared without a runtime | Tools, hooks and actions with handlers all require `runtime` |
| Invalid uiEntries declaration | Check the `slot` and `page` / `handler` combination per [slot rules](/en/advanced/plugin/manifest#contribution-types); `backup.data` is a data option |
| Backup events declared without contributes.backup | Add the [backup declaration](/en/advanced/plugin/manifest#contribution-types) |
| Invalid content | Is the Markdown body empty, does a subagent specify `provider` / `model`, is the schema root an object, is the MCP configuration valid |
| A file referenced by the manifest is missing | Check paths, build output and letter case |
| Duplicate ids within one type | Do skills, tools or pages repeat a name inside their own type |
| Unsafe path / file too large / duplicate files | Check the package against [install limits](#install-limits) |

For example `contributes.tools[0].inputSchema` points at the parameter file of the first tool, so you can go straight there to fix it.

## Logging and debugging

The host records each plugin's interactions with the app by default: process start and exit, stderr output, tool / hook / action calls with timing, every page and overlay call to host capabilities with error codes, page `console.error` / `console.warn`, and main-frame load failures. Plugins do not need to report these themselves.

- **Per-plugin view**: open a plugin's detail page under **Settings → Plugins** and tap the log button in the top-right corner to jump to Logs filtered to that plugin only. The chip at the top clears the filter in one tap.
- **Manual lookup**: enter the plugin ID in **Settings → Logs**. Plugin log tags are always `plugin:<id>`; tap the tag on any line to filter to it.
- **Page button does nothing**: first check the plugin log for `console error` (script errors), `页面 xxx 失败: METHOD_UNKNOWN` / `PARAM_INVALID` (rejected host capability calls) or `页面主框架加载失败` (main-frame load failure), then check whether the manifest is missing the matching `handler`.
- **Your own logs**: runtimes can use the SDK's `log(message)`, pages can call `aicode.log.write`, and handlers can return `logs` (rules in [handler conventions](/en/advanced/plugin/tools-runtime#handler-conventions)); they share the `plugin:<id>` tag with host records.
- When the runtime fails to start, check whether the local container has a Node.js / Python environment and whether runtime dependencies are installed.
- When a page stays blank, check that the build finished, that manifest page paths and assets exist, and verify bridge calls on a real AiVerse device.
- When sideload does not refresh, confirm **Developer sideload** is still on and the build output reached the sideload directory; reload manually from the project detail if needed.
- When Shizuku, SSH or backup events fail, check the separate grant on the plugin detail; when overlay creation fails, check that the app has the system "display over other apps" permission; when a provider call fails, check that the compatible service is ready.

## Pre-release checklist

- Identity, version and repository in the manifest are correct, every referenced file exists and letter case matches.
- Runtime and pages are rebuilt and every file is within limits.
- Markdown bodies, tool schemas and MCP configuration pass their rules.
- The package contains page assets and required dependency files, and excludes secrets and dev caches.
- On a real device, verify install, enable, tool calls, page interaction, disable and uninstall.
- When publishing to a GitHub Release, name the asset `{id}_{version}.zip`; several plugins may share one source repository but each needs its own asset; update `repository` and `version` in the plugin index.
