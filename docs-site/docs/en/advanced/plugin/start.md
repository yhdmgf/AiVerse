---
description: "AiVerse Docs — Getting Started: Install, Packaging & Troubleshooting: A plugin is a directory with plugin.json at its root:"
---

# Getting Started: Install, Packaging & Troubleshooting

## Package layout and install limits

A plugin is a directory with `plugin.json` at its root:

```text
demo-kit/
├── plugin.json          # the only entry declaration
├── dist/main.js         # runtime entry (needed for tools / hooks / sessionSources / sessions / action entries)
├── schemas/echo.input.json
├── pages/panel.html     # page entry
├── skills/hello/SKILL.md
├── agents/reviewer.md
└── mcp/context.json
```

The directory name is free, but the **install directory is named after the manifest `id`**, and all referenced paths are relative to the package root.

### Path constraints

Every value in the manifest that points at a file inside the package (`runtime.entry`, `dependencies.file`, `inputSchema`, `file`, `page`, `pageFile`, image paths in `icon`, `configPage`, overlay `page`, plus theme JSON and theme image paths) must:

- be non-empty, ≤ 200 characters, and at most 8 levels deep when split on `/`;
- not start with `/` and contain no `\` or control characters;
- have no empty segment and no `.` or `..` segment.

Extensions are also fixed per type: pages `.html` / `.htm`, skills and agents `.md`, tool schemas, MCP and theme JSON `.json`, JavaScript entries `.js` / `.mjs` / `.cjs`, Python entries `.py`, npm dependency files `.json`, pip dependency files `.txt`, theme icons and glyphs `.png` / `.webp`, and theme backgrounds `.png` / `.jpg` / `.jpeg` / `.webp`. At install time the host also checks that the file exists and lies inside the package.

### Archive limits

Each item is checked during install; exceeding any one rejects the whole package:

| Item | Limit |
| --- | --- |
| Archive | 64 MiB |
| Entries | 2000 |
| Single entry | 32 MiB |
| Total extracted size | 128 MiB |
| Entry names | No duplicates (case-insensitive); no escaping paths |

Symbolic links and permission bits in the ZIP are ignored; every entry is written as a plain file. Per-content-type limits:

| Content | Limit |
| --- | --- |
| `plugin.json` | 256 KiB |
| Runtime entry | 2 MiB |
| Page HTML (workspace tool / slot / overlay / config page) | 2 MiB |
| Editor completion vocabulary JSON | 256 KiB |
| Editor TextMate grammar JSON | 2 MiB |
| Skill / agent Markdown | 512 KiB |
| Tool JSON Schema | 256 KiB |
| MCP config | 256 KiB |
| Manifest icon bitmap | 256 KiB |
| Theme JSON | 128 KiB |
| Theme icon / glyph image | 256 KiB |
| Theme background image | 4 MiB |

## Packaging, install, sideloading and dependencies

### Packaging

```bash
cd demo-kit
zip -r ../demo-kit-1.0.0.zip .          # note the trailing .
python3 -c "import shutil; shutil.make_archive('../demo-kit-1.0.0', 'zip', '.')"
```

`plugin.json` must sit directly at the archive root; if opening the zip shows `demo-kit/plugin.json`, you nested one level too deep. Exclude `node_modules`, `.git`, `.venv`, build caches and local test data.

### Install

"Settings → Plugins → + (top right)" imports a local `.zip`, resolves `{id}_{version}.zip` assets from a GitHub repository address (`owner/repo` or repository URL), or downloads a direct plugin package / Release asset link: extract and validate → install preview (lists every contribution and authorization) → confirm → written to `plugins/<id>/`. A new version with the same `id` replaces the old one; disabling only turns capabilities off and keeps data; uninstalling removes the plugin directory and `plugins/data/<id>/` (i.e. `data://`). You can also open a `.zip` plugin package via "Open with" in a file manager, open a plugin link (direct package link, GitHub repository or Release page) from a browser or another app, or share a `.zip` package or text containing a plugin link to AiVerse from another app, to enter the same import flow directly. Repository import only uses `{id}_{version}.zip` assets from non-draft Releases: for each plugin it prefers a stable version (the Release is not marked prerelease and the version has no prerelease suffix), falls back to prerelease releases only when no stable asset exists, and picks the highest version in the selected group; after download it verifies that the manifest `id` / `version` / `repository` match the selected asset and repository, refusing the install otherwise.

### Developer sideloading

1. "Settings → Plugins → settings icon (top right)" → enable "Developer sideloading";
2. Put the project directory in the container at `~/.aiverse/plugin-dev/<project>/` (host side: `filesDir/aiverse/plugin-dev/`, always on the device); each directory must contain `plugin.json`. In local mode you can simply let the AI create the project in this directory;
3. Back on the plugins page, open the "Developing" tab and turn on the switch in the list: an unregistered project is registered from the dev directory, has dependencies installed with the package manager selected in plugin settings (npm by default, pnpm optional) and the build run if needed, then is enabled; projects with an invalid manifest keep the switch disabled. On the project detail page the button is "Install" before registration, and "Reload" plus "Uninstall" afterwards. Saving files reloads automatically, pull to refresh rescans.

Development plugins read the dev directory directly without packaging a zip; `.git`, `node_modules`, `.venv`, `dist` and similar directories are ignored for change detection. Sideloaded plugins do not participate in online updates. This directory always lives in the local container; in remote SSH mode you must still sync the project there rather than to the remote server's home.

### Preparing dependencies

When `runtime.dependencies` is declared, "Prepare dependencies" appears in the plugin detail. The host runs fixed (never plugin-supplied) commands in `dependencies/.staging/`, then places the dependency directory according to the tool:

| tool | Preparation |
| --- | --- |
| `npm` | Writes a `package.json` with production `dependencies` only. npm is the default: runs `npm install --no-save --package-lock=false --no-audit --no-fund`, caches under `aiverseDir/dependencies/<pluginId>/<fingerprint>` and links it into the plugin directory. When switched to pnpm, runs `pnpm install --prod --no-frozen-lockfile` (runs `pnpm import` first when a sibling `package-lock.json` exists without `pnpm-lock.yaml`), then moves `node_modules` directly into the plugin install directory and records the dependency fingerprint there; package files are hard-linked through the container global pnpm store. |
| `pip` | Runs `python3 -m venv .venv && .venv/bin/pip install --disable-pip-version-check -r <file>`, caches `.venv` by plugin and fingerprint, then links it into the plugin directory. |

The plugin setting "Plugin package manager" defaults to npm, and existing users without the setting also use npm; it can be switched to pnpm to share packages through the container global store. Switching only affects later dependency preparation and dev builds; existing installed plugins are not reinstalled automatically. In pnpm mode, `node_modules` in the plugin install directory is a real directory (not a symlink into host cache); after the plugin version is replaced, tap "Prepare dependencies" again, and the warm container global store is reused without downloading again in most cases. In npm mode, `node_modules` may be a symlink into host cache. Never include `node_modules` / `.venv` in the release zip. If the container lacks Node.js or python3 / venv, the UI points to the terminal's environment setup. Environment setup installs pnpm automatically with Node.js; when pnpm is selected but missing or not executable, the host also tries installing it with the existing npm (pinned to pnpm 10 and verified with `pnpm --version`; pnpm 12+ native binaries may fail to execute in Android PRoot containers); then tries corepack to prepare pnpm 10; if that still fails, it suggests switching back to npm. See [dependency preparation](/en/advanced/plugin/tools-runtime#preparing-dependencies) for the full rules.

## Store, index and updates

### Index sources

Store index URLs can be added in plugin settings (multiple allowed); the default is `https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json`. The index is fetched directly without a mirror; `index.json` ≤ 2 MiB, `schema_version` must be 1, ≤ 5000 entries, `id` unique and valid.

| Entry field | Constraint |
| --- | --- |
| `id` | valid plugin ID; unique across the index |
| `name` / `description` | localized text, ≤ 120 / 2000; a string or a language map (≤ 16 locales) |
| `author` | regex `^[\p{L}][\p{L}\p{N}_-]{0,31}$`, Chinese allowed; the manifest `publisher` must equal it at install time |
| `repository` | `https` with host `github.com` |
| `version` | valid semver, no `v` prefix |
| `min_app_version` | valid semver; when higher than the current app version the store marks the entry "Incompatible" and refuses to install |
| `min_plugin_api_version` | optional valid semver; shown as "Minimum plugin API version" on the store detail page |
| `logo` / `homepage` | must be `https` |
| `icon` | optional, built-in icon name |
| `license` | optional |
| `tags` | ≤ 4, no duplicates; the current app recognizes `provider` / `tool` / `skill` / `agent` / `mcp` / `ui` / `integration` / `other`; unknown tags (including `editor` in the index repository schema) normalize to `other` instead of rejecting the index |
| `package_url` | optional, direct package URL; skips repository Release lookup when present |

> The index repository `yhdmgf/aiverserules` also enforces `schema/index.schema.json`: field lengths, ASCII lowercase `id` / `author`, repository URL format, and a tag enum (which includes `editor`, and requires at least 1 tag when present). Publishing follows that schema and `scripts/validate_index.py`. The app parser is more permissive for Unicode `author`, `icon`, and unknown tags, but still validates `version` / `min_app_version` / `min_plugin_api_version` as valid semver; any invalid value fails parsing of the whole index.

The "official" mark is decided by whether `author` is on the official allowlist, not by a tag.

### Download and install

If the entry has `package_url` it is downloaded directly; otherwise the host tries two layers in order: first it looks for `{id}_{version}.zip` among the repository's release assets via the GitHub Releases API (this covers the AiCode plugin ecosystem's publishing style, whatever the tag format), and only if that misses does it fall back to the **`packages/` directory on the plugin repository's `main` branch** via the Contents API (when the entry has no `version`, the highest `{id}_*.zip`). Package downloads are accelerated through the mirror prefix configured in the plugin store: the CDN node by default, falling back to a backup mirror then direct access; leave the mirror blank to connect directly. Archives are ≤ 64 MiB. Before installing, the manifest `publisher` must equal the entry `author`, and the manifest `repository` must match the entry; otherwise the install is refused.

### Uploading to the store

Plugins are published by opening a Pull Request against the index repository [yhdmgf/aiverseRules](https://github.com/yhdmgf/aiverseRules); the app has no in-app upload entry. The index repository **only maintains `index.json`** and does not store plugin source, packages, or icons. Plugin source and packages live in each plugin's own repository and are published there as Release assets named `{id}_{version}.zip`. The first segment of `id` in the file name must be the author name and must not start with `aiverse`; official plugins are published in Releases of [yhdmgf/aiverse-plugins](https://github.com/yhdmgf/aiverse-plugins).

**Repository layout**

```text
aiverseRules/
├── index.json                    # plugin index (schema_version + plugins array)
├── schema/index.schema.json      # JSON Schema for the index
├── scripts/
│   ├── validate_index.py         # local and CI index validator
│   ├── sync_upstream.py          # sync versions from the upstream index (never downgrade)
│   ├── update_stats.py           # collect hot-list snapshots into the data branch
│   └── test_*.py                 # tests
└── .github/workflows/
    ├── validate-index.yml        # validate on push / PR
    ├── sync-upstream.yml         # scheduled upstream sync
    └── update-stats.yml          # scheduled hot-list refresh
```

`main` only contains the index and tooling; hot-list data lives in the separate `data` branch (`stats.json` for the client, `stats-state.json` for the collector) and does not change with `main`.

**Submission flow**

1. Prepare code in your plugin's own repository, package it as `{id}_{version}.zip` per `runtime.entry` (zip root contains `plugin.json` directly; do not nest an extra directory), tag a GitHub Release, and upload the archive as a Release asset.
2. Fork the index repository and clone it locally:

   ```bash
   git clone https://github.com/<your-username>/aiverseRules.git
   cd aiverseRules
   ```

3. Add or update one entry in `plugins` in `index.json` (field constraints: [Index sources](#index-sources)). New entries must be appended to the end of the array; one listing PR may add, update, or remove at most one plugin.
4. Branch, commit and push, then open a PR against `main`:

   ```bash
   git checkout -b feat/add-<plugin-id>
   git add index.json
   git commit -m "feat(plugin): add <plugin-id> v1.0.0"
   git push origin feat/add-<plugin-id>
   ```

**CI checks**

On pushes to `main` and pull requests, `.github/workflows/validate-index.yml` runs `scripts/validate_index.py`:

| Check | What it verifies |
| --- | --- |
| Index format | `index.json` ≤ 2 MiB; matches `schema/index.schema.json`; `schema_version` is 1; `plugins` is an array; `id` is unique |
| Entry constraints | `id` / `author` / `repository` formats; non-empty `name` / `description` with valid language tags; `tags` ≤ 4 without duplicates; semver versions |
| Repository and Release | `repository` points to a GitHub repo; the Release asset `{id}_{version}.zip` for `version` exists |
| Manifest comparison | The package's `plugin.json` `id` / `version` / `publisher` / `repository` must match the index entry; direct-link entries (`package_url`) compare `repository` too |

Locally, run `python3 -m pip install jsonschema`, set `GITHUB_TOKEN`, then execute `python3 scripts/validate_index.py`.

**Publishing requirements**

- The first segment of the index `id` is `author`; the package's `plugin.json` `publisher` must equal `author`, and its `repository` must equal the index `repository` (the client compares both during install and refuses mismatches).
- Release assets are named `{id}_{version}.zip`; one repository may host assets for multiple plugins.
- Declare only the capabilities the plugin actually needs; do not request unrelated permissions.
- See `README.md` and `schema/index.schema.json` in the index repository for the full publishing contract.


### Updates

On app start the host silently checks all installed plugins (per source; a failing source is skipped). When upgrades are found, a "N plugin updates available" banner appears at the bottom of the chat; the "Installed" tab offers "Update all", which serially downloads → previews → validates → installs each, and a single failure does not block the rest. Online updates rely on the `version` changing, so always bump it. After the store index changes, pull to refresh.

## Troubleshooting

| Symptom | Common cause |
| --- | --- |
| No `plugin.json` at the archive root | the zip has an extra nested directory |
| `UNSUPPORTED_FIELD` / `UNSUPPORTED_CONTRIBUTION` | a key in the manifest does not exist; the host never ignores unknown fields |
| `FIELD_MISSING: runtime` | tools / hooks / sessionSources / sessions / executionBackends / workflows present, or a uiEntry has a handler, but no `runtime` |
| `FIELD_INVALID: contributes` | `contributes` written but every contribution item is empty |
| `FIELD_INVALID: *.mode` | hook `mode` does not match the event's mode |
| `FIELD_MISSING: contributes.backup` | `backup.*` events or the `backup.data` slot declared without `backup` |
| `FIELD_MISSING: contributes.hooks` | `backup.data` declared without a `backup.export.before` hook |
| `FIELD_INVALID: uiEntries[i]` | `page` / `handler` not exactly one; `settings.*` with a handler; an action slot with `page`; `backup.data` with page / handler / confirm |
| `FIELD_INVALID: uiEntries[i].slot` | more than 2 entries in one slot (1 for `backup.data`) |
| `API_INCOMPATIBLE` | the `pluginApi` range does not include `1.1.0` |
| `FILE_MISSING` | a referenced file does not exist or is outside the package; check case |
| `CONTENT_INVALID` | empty skill / agent body; agent declares `provider` / `model`; schema root is not `type: object`; MCP file has no server; file over its type limit |
| `PLUGIN_RUNTIME_UNAVAILABLE` | container not installed / initialized; initialize it from "Terminal" first |
| `METHOD_UNKNOWN` | a nonexistent `host.*` was called; reconcile with `npm run check:host-methods` |
| `MODEL_ACCESS_NOT_DECLARED` / `SHIZUKU_NOT_DECLARED` / `SSH_NOT_DECLARED` / `OVERLAY_NOT_DECLARED` | the corresponding authorization declaration is missing |
| `SHIZUKU_NOT_READY` / `SHIZUKU_NOT_AUTHORIZED` / `SSH_NOT_AUTHORIZED` / `OVERLAY_SYSTEM_PERMISSION_MISSING` | not granted in the plugin detail, or a system precondition is missing (Shizuku not running, no system overlay permission) |
| `OVERLAY_LIMIT` / `OVERLAY_DENIED` / `OVERLAY_NOT_FOUND` / `SURFACE_NOT_FOUND` | more than 3 overlay windows for this plugin or 8 globally, the window belongs to another plugin, the overlayId does not exist, or the surface id does not exist |
| `TOO_LARGE` / `PATH_DENIED` / `PATH_INVALID` | file over the read/write limit, attempt to modify a root, illegal path segment |
| `TOOL_NOT_ALLOWED` | `plugin__` tool or session-bound tool invoked via `tools.execute` |
| `REPOSITORY_MISMATCH` / publisher check failed | store entry and packaged manifest disagree on `repository` / `author` |

Logs: process start, call failures, hook timeouts and circuit breaks, overlay failures all land in the app log — search the plugin ID or `Plugin` under "Settings → Logs". Handlers can return `logs` to write entries explicitly. After editing `plugin.json`, reload or re-import; the host does not watch installed plugins' manifests.
