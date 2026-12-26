---
description: "AiVerse Docs — Plugin Installation and Usage: Applies to AiVerse 1.0.0 and above. This page covers how to install, manage and use plugins; to write your o…"
---

# Plugin Installation and Usage

> Applies to AiVerse 1.0.0 and above. This page covers how to install, manage and use plugins; to write your own, see the [Plugin Development Guide](../advanced/plugin/).

A plugin is a zip package that extends AiVerse. Once installed it can add new tools, skills and providers to the AI, mount new UI entries in Settings, the sidebar or chat menus, or bring in new MCP servers. Everything is managed under "**Settings → Plugins**".

::: tip Note
Plugins come from third-party developers; make sure you trust the source before installing. A plugin runs as its own process (Node or Python) inside the container and can read/write files, access the network and run commands; only pure-page plugins run inside the WebView sandbox. The store reviews plugins, but the host cannot guarantee what a third-party plugin does.
:::

## What a plugin can add

| Capability | Where it shows up |
| --- | --- |
| New AI tools | In the AI's tool list, named `plugin__pluginId__toolId`; executed only after your confirmation by default |
| Skills and sub-agents | Added automatically to the AI's skill / sub-agent lists |
| UI entries | End of Settings groups, bottom of the sidebar, chat top-bar menu, empty-state suggestions, session long-press menu, file-tree long-press menu, editor selection menu |
| Project tool pages | Project tools drawer on the right |
| MCP servers | "Settings → MCP servers", following the plugin's on/off state |
| AI providers | Entries tagged "plugin" under "Settings → AI providers" |
| External session sources | A new source group in the sidebar |
| Overlay, backup, Shizuku, SSH | Require a separate grant in the plugin detail |
| Appearance | Style tokens change the radius, opacity and colors of the chat input, bubbles, top bar and sidebar; theme pack plugins can also provide App colors, icons, terminal/editor colors and a chat background |

::: info Note
A plugin that only registers tools adds no button anywhere — that is expected; its capability lives directly in the AI's tool list.
:::

## Screen overview

Open "**Settings → Plugins**":

| Location | Contents |
| --- | --- |
| Top tabs | "Installed" and "Plugin store"; "Developing" appears once developer sideloading is on |
| "＋" (top right) | Add plugin: import from local, or from a repository / link |
| Gear (top right) | "Plugin settings": third-party sources, mirror URL, developer sideloading switch |
| Search field | Shown once there are 3 or more installed plugins; filters by name; the store page has its own search |
| Long-press in the installed list | Enters multi-select: batch uninstall, batch share, batch export |

## Four ways to install

### Option 1: from a zip

1. Get the plugin's zip (do not unzip it).
2. Tap "**＋**" (top right) and pick the zip.
3. The host extracts and validates the manifest and shows the **install preview**: "will provide", source, and whether it is a replacement.
4. Tap "Install". The plugin appears in "Installed" and stays disabled by default; turn on the "Enable" switch in the list or detail page to activate it. Updating an existing plugin keeps its previous on/off state.

::: warning Note
The zip root must be the plugin contents (with `plugin.json`), not an outer folder. Limits: 64 MiB per archive, 2000 entries, 32 MiB per file, 128 MiB extracted; exceeding any of them fails the install.
:::

**What the install preview may show**

| Message | Meaning and what to do |
| --- | --- |
| Cannot import this plugin / N more issues | The manifest or package has problems; the preview lists every offending field — report them to the plugin author |
| Replace install | A plugin with the same ID already exists; the new version overwrites it |
| Source changed | A replacement install revokes the plugin's existing Shizuku and overlay grants and closes open overlays; grant them again |
| Confirm plugin source | Only for store plugins from a **non-official index**: you must type the plugin's repository URL by hand, every time you install or update; a mismatch cannot continue |

::: warning Package naming (required for the store)
Zip files submitted to the store must be named:

```text
author.plugin-name_version.zip
```

- **The first segment of the ID must be the author and must not start with `aiverse`**: the plugin `id` looks like `author.plugin-name` (e.g. `yhdmgf.desktop-pet`), and the host enforces that the first segment of `id` equals `publisher`. `aiverse.*` is reserved for official plugins.
- **Author rule**: starts with a lowercase letter, only lowercase letters, digits and hyphens (`^[a-z][a-z0-9-]{0,31}$`); the plugin-name part may use Chinese.
- **Version**: joined with an underscore `_`, semver, no `v` prefix (e.g. `yhdmgf.desktop-pet_1.1.0.zip`).
- Local zip imports are not bound by the file name; store submissions are.
:::

### Option 2: from a repository or link

Tap "**＋**" (top right) and choose "**Import from repository or link**":

- **GitHub repository**: enter `owner/repo` or `https://github.com/owner/repo` (repository Releases / tree page URLs also work). The host reads `{id}_{version}.zip` assets from non-draft Releases and keeps only the highest version per plugin ID, preferring stable releases over prereleases. If the repository publishes several plugins, you choose one; a single match goes straight to the install preview.
- **Direct plugin link**: paste any `http(s)` plugin package download URL or a GitHub Release asset link (`https://github.com/owner/repo/releases/download/...`); the host downloads the zip and runs the same install preview.
- Non-official repositories show a third-party code warning below the input. Only import repositories or links you trust.
- If the repository's Releases contain no package named `{id}_{version}.zip`, the host reports that no installable plugin was found.

### Option 3: from the plugin store

1. Switch to the "**Plugin store**" tab.
2. Browse by group (built-in / custom) or search; entries carry "Official", "Unofficial", "Installed", "Update available" or "Incompatible" badges.
3. Open the detail page to see the description, version, author, repository, tags and license.
4. Tap "Install" (or "Update" if an older version is installed); the host downloads the package, runs the same install preview, and the plugin appears in "Installed".

- "Official" is decided by whether the author is on the official allowlist, not by a tag.
- Each entry shows the plugin's own icon on the left: an image URL from the index if present, otherwise the icon matching its built-in icon name, and a generic package icon when neither exists; if the image cannot be fetched, it falls back to the built-in icon.
- "Incompatible" means the entry's minimum app version is higher than the current one; it cannot be installed.
- The store index refreshes when you open the store, pull to refresh, or on the startup check; offline it shows the last cache, so freshly published plugins may take a moment.
- Packages are hosted on GitHub and downloaded through a mirror; the index itself is fetched directly.
- When an installed version is outdated, store entries and the detail page show a `v old → v new` version transition; a failed download keeps the current version.

#### Store trending

The "**Trending**" chip sits next to "All / Official / Update available" in the filter row and gives new or overlooked plugins a slot:

The filter row is single-select: tapping a chip stays on that chip, and tapping it again keeps it selected instead of jumping back to "All". Use the "All" chip on the left to clear the filter.

- **How it ranks**: heat comes from each plugin's recent download growth — daily downloads are smoothed with a logarithm, then blended as 0.7 × the last-7-day mean plus 0.3 × the last-28-day mean. Plugins with no download growth in the past 30 days are left out.
- **Slots**: the top 10 places hold 6 **trend slots** (pure heat) and 4 **recommendation slots**, pinned at positions 3, 5, 7 and 9; everything after #10 follows by heat. When fewer than 10 entries qualify, no recommendation slots are used.
- **Rotation**: the list changes every 6 hours, four times a day (02:00, 08:00, 14:00, 20:00). While you stay on the page it re-ranks automatically; no manual refresh needed.
- **Ranks**: the list shows a `#number` by place; trend slots use the primary colour, recommendation slots the secondary one, and the rest are neutral. Tap an entry to open its detail page and install.
- **Source**: `stats.json` on the `data` branch of the index repository, produced by the daily stats job. The store first paints the last cached list, and if the network fails the snapshot stays valid for 72 hours, so the tab never goes blank.
- **Period fallback**: if the snapshot lags behind the current period, the previous period's recommendation slots are used; a missing cache does not take a top-10 slot.

#### Detail page

The header shows the plugin name, author and a "Developer" tag on the left, and the version plus a "Version" tag on the right. Below sits a row of metrics — stars, installs, minimum host version — then the "About / Changelog" tabs. Stars, installs and the changelog come from the code repository; when they cannot be fetched the value reads "—", and switching to "Changelog" or tapping "Retry" requests them again.

**Plugin settings (gear, top right)**

| Item | Notes |
| --- | --- |
| Third-party plugin sources | Open it to add or remove third-party index URLs (multiple allowed); removal asks for confirmation; the official index is always kept first and cannot be removed |
| Mirror URL | Speeds up GitHub package downloads; empty means direct; must start with `http://` or `https://` or it is ignored |
| Developer sideloading | See option 3 |

### Option 3: the developing directory (edit and retry)

For writing plugins or editing their source directly:

1. Gear (top right) → open the "Plugin settings" page and enable "**Developer sideloading**". The plugin settings page shows the "dev directory", which is `~/.aiverse/plugin-dev/` inside the container (always on the device at `filesDir/aiverse/plugin-dev/`; even in remote SSH mode the dev directory is not on the remote server). In the local container you can let the AI create projects directly under this directory; the host only protects the directory root itself from being deleted or overwritten, subdirectories are fully writable.
2. Put plugin projects there; each sub-directory must contain `plugin.json`; they appear in the "**Developing**" tab.
3. A project card shows "Not installed", "Installed vX.Y.Z" or "Invalid manifest". Turning on the switch in the list registers an unregistered project, installs dependencies, runs the build if needed and then enables it; turning it off disables it. On the project detail page the button is "Install" before registration, and "Reload" plus "Uninstall" afterwards. While sideloading is on, **saving project files reloads automatically**.
4. A project can be deleted from its card: this removes the project's dev directory and source; the installed plugin is unaffected; this cannot be undone.

::: tip Note
Development plugins read the dev directory directly without packaging a zip; `.git`, `node_modules`, `.venv`, `dist` and similar directories are ignored for change detection; sideloaded plugins do not take part in online updates. To write a plugin, see the [Plugin Development Guide](../advanced/plugin/).
:::

## Enable and disable

Each card in "Installed" has a switch on the right:

- **On**: the plugin's capabilities are live — tools, entries, MCP servers and so on.
- **Off**: all capabilities are withdrawn; registered tools and entries disappear, but the plugin files stay; switching it back on restores everything.

A **grey, untappable** switch means the plugin's manifest or content is unusable (parse failure, missing files, …) and the plugin is in an error state. The import preview lists the exact fields; an installed plugin in this state is a plugin bug the developer must fix.

## Managing installed plugins

Tap a plugin card to open its **detail page**:

| Section | Contents |
| --- | --- |
| Info | Version, publisher, license, repository, origin (local import / index name) |
| Dependencies | Shown when the plugin declares dependencies: "Not prepared / Prepare / Ready"; "Prepare" runs the install command in the container |
| Provides | Every tool, skill, agent, entry, hook, … the plugin declares |
| Permissions | Per-item grants, see below |
| Enable plugin | Same as the list switch |
| Uninstall | Deletes the plugin files and the plugin's data directory; cannot be undone |

**Permissions (granted individually)**

| Item | Plugin must declare | Notes |
| --- | --- | --- |
| Shizuku | `shizuku` | Shows the system Shizuku state; once on, the plugin can run system commands; Shizuku must be running |
| SSH | `ssh` | Commands run only on SSH servers you have already configured |
| Backup & restore events | `backup` | The plugin can take part in full backup export / restore |
| Overlay | `overlay` | Requires "Display over other apps" under "Settings → App permissions" first; a persistent notification is shown while running |
| Model access | `modelAccess` | **No switch** — declaring is enough; calls the AI providers you configured and counts against their usage |

Sections do not appear for capabilities the plugin did not declare. A replacement install from a changed source revokes Shizuku and overlay grants; turn them on again.

**Config page**: plugins with a config page show a "Manage / Config" segmented tab at the top of the detail page.

## Updates

- "Update available vold → vnew" on a store entry or in "Installed" means a new version exists; the app checks silently on start and shows an "N plugin updates available" banner at the bottom of the chat.
- "Update all (N)" in the "Installed" tab serially downloads → previews → validates → installs each one; a single failure does not block the rest.
- A plugin is treated as updated only when its **version changes**; reinstalling the same version is a replacement.

## Troubleshooting

When a plugin does not do what you expect, check in order:

1. **Is it in "Installed"?** If not, the install did not finish; install again and read the reasons in the preview.
2. **Is the switch tappable?** Grey means the manifest failed to parse; the detail page names the field.
3. **Is it switched on?** Off means none of its tools or entries are active.
4. **Are the grants on?** For Shizuku / SSH / overlay / backup plugins, enable each item under "Permissions" in the detail page.
5. **Are dependencies prepared?** When "Dependencies" says "Not prepared", tap "Prepare".
6. **Can't find the entry in the UI?** Tool-only plugins have no UI entry; look in the AI's tool list. For UI plugins, check the slot table in the development guide to see where it is declared.
7. **Plugin missing from the store?** Pull to refresh; check the third-party source URL in "Plugin settings".
8. **Still stuck?** Search the plugin ID under "Settings → Logs" and report it together with the detail page's error to the plugin author.
