<p align="center">
  <img src="docs/icon.webp" width="112" alt="AiVerse" />
  <h1 align="center">AiVerse</h1>
  <p align="center">
    Universal AI Coding Agent for Android · Linux dev environment · Local & remote SSH
    <br />
    <a href="README.md">中文</a> · <a href="README.en.md">English</a>
  </p>
  <p align="center">
    <a href="https://www.aivapp.cn/download">Download latest</a> ·
    <a href="https://www.aivapp.cn">Docs</a> ·
    <a href="#getting-started">Quick Start</a> ·
    <a href="#faq">FAQ</a> ·
    <a href="https://github.com/yhdmgf/AiVerse/issues">Feedback</a>
  </p>
  <p align="center">
    <a href="LICENSE"><img src="docs/badges/license.svg" alt="License GPL-3.0" height="20" /></a>&nbsp;<img src="docs/badges/platform-android.svg" alt="Android Platform" height="20" />&nbsp;<a href="https://github.com/yhdmgf/AiVerse/releases"><img src="https://img.shields.io/github/v/release/yhdmgf/AiVerse?display_name=tag&include_prereleases" alt="Latest Release" height="20" /></a>&nbsp;<img src="docs/badges/kotlin.svg" alt="Kotlin" height="20" />
  </p>
</p>

<p align="center">
  <table>
    <tr>
      <td align="center"><img src="docs/screenshots/home.webp" alt="AiVerse home - AI chat with balance and usage panel" width="270"/></td>
      <td align="center"><img src="docs/screenshots/git.webp" alt="AiVerse Git integration - visual commit history and branch management" width="270"/></td>
    </tr>
    <tr>
      <td align="center">Home · AI Chat</td>
      <td align="center">Git · Commit History</td>
    </tr>
    <tr>
      <td align="center"><img src="docs/screenshots/models.webp" alt="AiVerse model list - multi-provider model management and testing" width="270"/></td>
      <td align="center"><img src="docs/screenshots/container.webp" alt="AiVerse container settings - container image management" width="270"/></td>
    </tr>
    <tr>
      <td align="center">Models · List &amp; Test</td>
      <td align="center">Container · Images</td>
    </tr>
  </table>
</p>

---

## Overview

AiVerse is a universal AI coding agent that runs on Android, packing a full Linux development environment into your phone: it bundles an Alpine Linux container and terminal, and the AI agent can read and write files, run shell commands and run build tools, so writing, debugging and building all happen on-device. A remote SSH server can also serve as the execution backend, turning your phone into a mobile workstation for remote projects.

There is nothing to set up beforehand: install the app, configure a model under AI Vendors, and you can start coding — no computer, no environment to build yourself. AiVerse ships no models and locks you into no vendor: it supports the OpenAI / Anthropic / Gemini protocols plus custom providers, with models, keys and endpoints all configured by you.

## Features

### AI Agent

- **AI Agent** — Built-in tools for file read/write/edit, shell execution, background terminal, code & web search, image recognition, todo lists, and more; streaming output with live Markdown rendering and automatic context compression
- **Built-in browser** — A multi-tab WebView browser the AI can drive to navigate, click, fill forms and take screenshots to complete web tasks; supports night mode and local file previews
- **Parallel subagents** — Spawn subagents with their own isolated context to research, review or compare approaches in the background without blocking the current chat; a read-only **Explore** subagent is built in, and you can define your own with a custom model, tool set and prompt
- **Four run modes** — BUILD for normal development, PLAN for read-only planning (writes blocked at the tool layer), AUTO to approve everything without prompts, EXPERT to orchestrate specialist roles and subagents for complex tasks (multi-role division of labor + coordinator synthesis; writes need confirmation like BUILD) — pick the permission scope you trust
- **Checkpoints & Undo** — Snapshots are recorded before the agent edits code; one-tap rollback of code, chat history, or both
- **Skills & Auto Memory** — Global/project-level skills and long-term memory let the AI reuse experience and project conventions across sessions
- **MCP Protocol** — Connect to local (stdio) or remote (HTTP) MCP servers to dynamically extend AI tool capabilities
- **Tool permissions & custom prompts** — Per-tool authorization rules; system prompts can be overridden by the user and survive app upgrades

### Models & Providers

- **Model-agnostic** — No bundled models and no vendor lock-in: models, keys and endpoints are yours to configure
- **Protocol support** — Compatible with the OpenAI / Anthropic / Gemini protocols, with presets for several official providers and support for custom ones; model lists and pricing are customizable
- **Multiple keys** — Configure several keys per provider with sequential or round-robin rotation; reasoning effort is adjustable

### Development Environment

- **Built-in Terminal & Container** — A local Linux container built on Termux and PRoot with a built-in Alpine image; supports custom rootfs images and host directory mounts; multi-tab terminals that can stay alive in the background
- **Remote SSH Mode** — Use a remote SSH server as the execution backend: commands, files and terminal all act on the remote project
- **Remote SSH Tools** — Built-in sshExec, sshRead, sshList, sshTail, sshDownload, sshUpload, sshRm, sshMv tools let the AI directly execute commands, read/write files, tail logs and transfer files on the remote server; supports sudo elevation and automatic high-frequency command mapping
- **Shizuku backend** — With Shizuku, the AI can run shell and adb commands on the host Android system to debug or operate other devices (requires per-call approval)
- **File tree & code editor** — An indented file tree that opens files in a full-screen editor with syntax highlighting for mainstream languages and Markdown preview; `file:line` links in AI replies jump straight to that line, in both local and remote SSH workspaces
- **Git Integration** — Visual management of status, branches, commit history, diffs and tags, plus staging/discarding changes, sign-off and credentials
- **Workspace Sync** — SFTP / FTP synchronization with a built-in FTP server for desktop file management

### Experience

- **Tablet & large screen** — Layout adapts to window width: a persistent sidebar on wide screens with code or terminal beside the chat, falling back to a single pane when narrow
- **Token stats** — Usage and cost estimates per provider and model, with a drill-down into individual calls
- **Appearance & language** — Light/dark themes, preset color schemes, Material You colors, custom background images, and a bilingual (Chinese/English) UI
- **Network proxy** — Configure a global proxy and per-provider proxies separately
- **Backup & Restore** — Encrypted export/import of provider configs, credentials, chat history and workspace files

## Plugin System

AiVerse has a powerful plugin system that allows third-party developers to extend the app with new capabilities. A plugin is a packaged zip file that, once installed, can add new tools, skills, and providers to the AI, create new UI entry points in settings, sidebars, and chat menus, or connect new MCP servers. All plugins are managed under "Settings → Plugins".

### What Plugins Can Do

- **New AI Tools**: Register callable tools that appear in the AI's tool list and are invoked like built-in tools
- **Skills & Sub-agents**: Add standard workflows (skills) or specialized roles (sub-agents) for specific task types
- **New UI Entry Points**: Add entry points in settings, sidebar bottom, chat menus, file tree long-press menus, etc.
- **MCP Servers**: Connect external tools via MCP, started/stopped with the plugin
- **AI Providers**: Add a new provider with a "Plugin" tag in "Settings → AI Providers"
- **Overlay, Backup Integration, etc.**: Some plugins may request overlay windows, participate in backups, or invoke Shizuku

### Three Installation Methods

1. **From zip Package**: Get the plugin zip, go to "Settings → Plugins", tap "+" in the top right, and select the zip
2. **From Plugin Store**: Switch to the "Store" tab, browse or search for plugins, and tap Install
3. **Development Directory (Live Reload)**: Enable developer mode, and plugin directories under `~/.aiverse/plugin-dev/` will automatically appear; file changes are automatically repackaged and replaced

### Plugin Security

Plugins come from third-party developers, so please verify the source is trustworthy before installing. Plugins run as isolated processes (Node or Python) in the container with file read/write, network access, and command execution capabilities. The store performs security audits, and the host provides permission controls (Shizuku commands, overlay windows, and backup read/write can be authorized individually).

### Plugin Development

You can build plugins right inside AiVerse and let the built-in AI follow the official conventions:

1. Open "Settings → Plugins", switch to the "Plugin Store" tab, and search for and install the official "AiVerse Plugin Dev" plugin.
2. After installation, open the "AiVerse Plugin Dev" configuration page, tap "Detect", then tap "Install / Update development rules"; if it reports that Node.js is missing, tap "Install Node.js" first. This installs the `aiverse-plugin-skill` development skill into `~/.aiverse/skills/`.
3. Start a new conversation, type `/` in the input box, and select the newly installed `aiverse-plugin-skill` from the slash command list.
4. Describe the plugin you want directly, for example "build a tool plugin that reads TODOs from the current workspace, with a config page". The AI will develop, sideload-test, and package it using the manifest rules, host APIs, page bridge, and validation tools in the skill.

To update the development rules later, use "Check for updates" or "Update" on the plugin configuration page; the plugin also shows an update prompt at startup when a new version is available. See the [plugin development guide](https://www.aivapp.cn/advanced/plugin/) for more documentation.

## Getting Started

| Item | Description |
|------|-------------|
| System requirements | Android 8.0+ (API 26), arm64-v8a / x86_64 |
| Download | **[Official site](https://www.aivapp.cn/download)** (recommended, primary): latest stable & archived releases<br>[GitHub Releases](https://github.com/yhdmgf/AiVerse/releases/latest): pick `armsolo` for real devices, `x86solo` for emulators, `universal` for both |
| Versions | See [Downloads and Versions](#downloads-and-versions) for the differences between stable, RC preview and Beta builds |
| Quick start | Settings → AI Vendors to add a model → Container & Images to pick local or SSH → new session and chat |
| Changelog | [Releases](https://github.com/yhdmgf/AiVerse/releases) (all versions & notes) |
| User guide | [Online docs](https://www.aivapp.cn): quick start, user manual and advanced guides (same content as the in-app docs) |
| Developer guide | [Developing AiVerse from zero](docs/development-guide.en.md): toolchain, build types, signing, repository Secrets and every workflow explained |

## Downloads and Versions

### Stable releases

| Device | File | Notes |
| :--- | :--- | :--- |
| **ARM64 phones (recommended)** | `AiVerse-arm64-v<version>.apk` | `armsolo` single-architecture build, smallest |
| **Emulator / Chromebook** | `AiVerse-x86_64-v<version>.apk` | `x86solo` single-architecture build for x86_64 devices |
| **Universal (if unsure)** | `AiVerse-universal-v<version>.apk` | Includes both architectures and both container images |

- **Official site (recommended)**: [Download the latest stable release](https://www.aivapp.cn/download) · includes latest and archived versions
- **GitHub Releases**: [Latest stable](https://github.com/yhdmgf/AiVerse/releases/latest) · [Release history](https://github.com/yhdmgf/AiVerse/releases)
- **In-app update**: open Settings → About and tap the version row; it selects the right architecture automatically

> Choosing the wrong architecture can prevent the built-in container from running. Pick `universal` if unsure.

<details>
<summary><b>RC previews (early candidates)</b></summary>
<br />

Before a stable release, a candidate build with an `-rc` suffix may be published on [Releases](https://github.com/yhdmgf/AiVerse/releases) as a Pre-release. RC builds are tagged and fully built, but fixes may still follow.

To try one, download it from the Releases page, or switch Settings → About → Update channel to "Preview" to receive RC builds in-app (the default "Stable" channel filters them out).

</details>

<details>
<summary><b>Beta builds (scheduled main builds, testing only)</b></summary>
<br />

Beta builds include unreleased features and may be unstable; do not use them as your daily driver. They are built from the latest `main` four times a day (00:00 / 06:00 / 12:00 / 18:00 Beijing time) and published to [aiverse-beta Releases](https://github.com/yhdmgf/aiverse-beta/releases) with auto-incrementing versions. Report issues on [Issues](https://github.com/yhdmgf/AiVerse/issues) with the version and build hash.

- **Coexists with stable**: package name `com.aiverse.beta`; it does not overwrite the stable app, but app data is separate (configuration, history and containers must be set up again).
- **Three architectures**: `AiVerse-universal-beta.apk`, `AiVerse-arm64-beta.apk`, and `AiVerse-x86_64-beta.apk`.
- **Testing only**: shows a Beta watermark and is excluded from in-app update checks; regular users should use the stable or RC builds.

</details>

## FAQ

<details>
<summary><b>Do I need a computer or a complex setup?</b></summary>
<br />

No. Install the app, configure a model under Settings → AI Vendors, pick a local container or remote SSH backend, and you are ready to go.

</details>

<details>
<summary><b>Does AiVerse bundle models or lock me into a specific provider?</b></summary>
<br />

No. You configure your own provider, key and endpoint for any model that speaks the OpenAI, Anthropic or Gemini protocol. Presets for several popular providers are built in, and custom providers are supported.

</details>

<details>
<summary><b>Not sure which APK to download?</b></summary>
<br />

Real devices usually use the `armsolo` build, emulators the `x86solo` build; if you are unsure of your device architecture, the `universal` build is the safe choice.

</details>

## Star

If AiVerse is helpful to you, give it a [Star](https://github.com/yhdmgf/AiVerse) — it helps more developers discover the project.

## Star History

<a href="https://www.star-history.com/?repos=yhdmgf%2FAiVerse&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=yhdmgf/AiVerse&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=yhdmgf/AiVerse&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=yhdmgf/AiVerse&type=date&legend=top-left" />
 </picture>
</a>

## Feedback & Contribution

- **Community**: join the [AiVerse QQ group](https://qm.qq.com/q/468hF5S7Ek) (group ID: 1139652342) for usage tips and questions
- **Bug reports**: open an [Issue](https://github.com/yhdmgf/AiVerse/issues) with reproduction steps, device model and OS version
- **Feature requests**: discuss your ideas in [Issues](https://github.com/yhdmgf/AiVerse/issues)
- **Contributing**: submit a [Pull Request](https://github.com/yhdmgf/AiVerse/pulls); read the [developer guide](docs/development-guide.en.md) first
- **Guidelines & policies**: read the [Contributing Guide](CONTRIBUTING.md) and [Code of Conduct](CODE_OF_CONDUCT.md) before participating; report security issues privately per the [Security Policy](SECURITY.md)

## Acknowledgements

- [OpenCode](https://github.com/anomalyco/opencode) — Terminal-based AI coding tool, the core inspiration for this project
- [Termux](https://github.com/termux/termux-app) — Android terminal emulator, provided terminal components and PRoot solution
- [Kelivo](https://github.com/Chevey339/kelivo) — Cross-platform LLM chat client, AI conversation UI design reference
- [AiCode](https://github.com/jieapi/AiCode) — Upstream repository; AiVerse is forked from AiCode, continuously syncing upstream fixes and features to keep the local version consistent with the remote

## Disclaimer

AiVerse is provided "as is", for learning, research and lawful software development only. Using it for any illegal or infringing purpose is strictly prohibited, including but not limited to unauthorized access to, cracking or reverse engineering of others' software or systems, circumventing technological protection measures, stealing or leaking others' data, or distributing malicious code.

You bear all risks and responsibility for your use of this software. The authors and contributors shall not be liable for any loss arising from your use of, or inability to use, this software, nor for any act you perform using it or its consequences.

If you do not agree with this disclaimer, please stop using the software and uninstall it immediately.

## License

This project is licensed under [GPL-3.0](LICENSE).
