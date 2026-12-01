# Feature Overview

This page is a quick index of the user manual, mapping the main UI workflows and settings entries to their documentation.

::: tip Version notes
Entries marked with a version (e.g. "since 1.0.0") were introduced in that version.
:::

## Core Workflows & Main UI

| Feature | Description |
| --- | --- |
| [Chat & workspace](https://www.aivapp.cn/en/guide/chat) | Title bar, sidebar, toolbar, message queue, workspace switching, message favorites |
| [Roles](https://www.aivapp.cn/en/guide/roles) | Bind an AI persona to a session, customizable and toggleable; new sessions reuse the last role (since 1.0.3) |
| [Modes (four modes)](https://www.aivapp.cn/en/guide/modes) | Permission control and use cases for Build / Plan / Auto / Expert |
| [Session goal](https://www.aivapp.cn/en/guide/goal) | `/goal` sets a target and the AI loops toward it until done or the budget runs out (since 1.0.0) |
| [Scheduled tasks](https://www.aivapp.cn/en/guide/scheduler) | Run an instruction at a cron or one-time schedule, with retries, execution constraints, history and tag-based batch management (since 1.0.6) |
| [Checkpoints & undo](https://www.aivapp.cn/en/guide/checkpoint) | Automatic snapshot before AI edits, one-tap safe rollback |
| [Terminal](https://www.aivapp.cn/en/guide/terminal) | Multi-tab sessions, auxiliary key bar, color and font settings |
| [Built-in browser](https://www.aivapp.cn/en/guide/browser) | WebView browser the AI can drive (navigate, click, fill forms, screenshot); bookmarks, history, home page and manual screenshots (since 1.0.3) |
| [File browsing & code editing](https://www.aivapp.cn/en/guide/files) | Indented tree view, syntax highlighting, built-in code editor (since 1.0.0), and where workspace files live on the phone |
| [Sketch canvas](https://www.aivapp.cn/en/guide/canvas) | Full-screen sketch from the chat drawer with pen, eraser, color, width and undo/redo; exports PNG as an image attachment (since 1.0.6) |
| [Git version management](https://www.aivapp.cn/en/guide/git) | Visual status management, branch switching, commit history, revert and delete, GitHub Issues browsing with batch actions (Issues since 1.0.0, batch assignee since 1.0.3) |
| [Tablet & large screen](https://www.aivapp.cn/en/guide/tablet) | Responsive split panes, persistent sidebar, side-by-side workbench (since 1.0.0) |

## Settings

### AI Configuration & Extensions

| Entry | Description |
| --- | --- |
| [AI Vendors](https://www.aivapp.cn/en/guide/providers) | Connect model services, manage model lists, multi-key mode (since 1.0.0), custom names / weight badges (since 1.0.3), thinking effort |
| [Default & dedicated models](https://www.aivapp.cn/en/guide/default-models) | Default model for new sessions, plus dedicated models for image recognition, image generation and title summarization |
| [MCP servers](https://www.aivapp.cn/en/guide/mcp) | Connect external tools, global and project-level configuration |
| [Skills](https://www.aivapp.cn/en/guide/skills) | On-demand specialist extension packs |
| [Subagents](https://www.aivapp.cn/en/guide/subagent) | Spawn independent sessions to run tasks in parallel; create, edit, enable and disable in settings, with custom models and tool sets (since 1.0.0) |
| [Shizuku tool](https://www.aivapp.cn/en/guide/shizuku) | The AI's `Shizuku` tool for running system commands (since 1.0.0) |
| [Phone control](https://www.aivapp.cn/en/guide/shizuku) | The AI operates the phone through the accessibility service, with a floating bar (since 1.0.0) |
| [Search providers](https://www.aivapp.cn/en/guide/browser#search-providers-websearch-tool) | Configure the search service used by `websearch`, with multiple providers (since 1.0.0) |
| [Text to speech](https://www.aivapp.cn/en/guide/tts) | Read AI replies aloud with system TTS (offline, free) or an online TTS service |
| [Custom prompts](https://www.aivapp.cn/en/guide/custom-prompts) | Override and customize AI system prompt fragments |
| [Memory & project rules](https://www.aivapp.cn/en/guide/memory) | Cross-session long-term memory, plus AGENTS.md / CLAUDE.md project rules |
| [Plugins](https://www.aivapp.cn/en/guide/scripts) | Install third-party plugins to extend AI tools, skills, subagents, vendors and UI entries; plugin settings cover enable/disable, config pages, permissions and updates; includes a plugin store and in-app login (since 1.0.0) |
| [Plugin development](https://www.aivapp.cn/en/advanced/plugin-dev) | Write your own plugin with the `plugin.json` manifest, JSON-RPC runtime protocol and page bridge: package layout, contribution types, host API, page styling and dev directory, online plugin repository and zip template workflow |

### Runtime

| Entry | Description |
| --- | --- |
| [Container & images](https://www.aivapp.cn/en/guide/container) | Local Linux container, custom images, mounting phone directories, remote SSH backend |
| [Network proxy](https://www.aivapp.cn/en/guide/proxy) | Global proxy and vendor-level proxy (since 1.0.0) |
| [Web server](https://www.aivapp.cn/en/guide/sync#web-server) | Start an embedded web service on the phone and manage sessions, files, and models from a desktop browser → [docs](https://www.aivapp.cn/en/guide/sync#web-server) |
| [Connection & sync](https://www.aivapp.cn/en/guide/sync) | SFTP / FTP channels, workspace sync, built-in FTP server |

### Tools & Permissions

| Entry | Description |
| --- | --- |
| [Tool authorization](https://www.aivapp.cn/en/guide/permissions) | Rules for which tools the AI may call |
| [System permissions](https://www.aivapp.cn/en/guide/app-permissions) | Unknown apps install, storage, battery optimization, auto-start, Shizuku, floating ball, phone-control accessibility |
| [Background running](https://www.aivapp.cn/en/guide/background-run) | Keep-alive, screen always on, completion / realtime / approval notifications |
| [Logs](https://www.aivapp.cn/en/guide/logs) | View runtime logs and crash reports, access the app private directory |
| [Error messages](https://www.aivapp.cn/en/guide/error-codes) | What retry bubbles mean, common HTTP errors and troubleshooting |

### Appearance & Language

| Entry | Description |
| --- | --- |
| [Theme, wallpaper, language](https://www.aivapp.cn/en/guide/appearance) | Light/dark theme, preset colors, Dynamic color extraction, wallpaper, multi-language |

### System

| Entry | Description |
| --- | --- |
| [Token stats](https://www.aivapp.cn/en/guide/token-stats) | Usage, cost estimation, call details |
| [Storage](https://www.aivapp.cn/en/guide/storage) | Per-category usage of chats, containers, workspaces, and cleanup of temporary data (since 1.0.0) |
| [Backup & restore](https://www.aivapp.cn/en/guide/backup) | Encrypted export/import of configuration and workspaces |
| [Session management](https://www.aivapp.cn/en/guide/sessions) | Manage sessions in workspace buckets with filtering, bulk move/delete and export |
| [About](https://www.aivapp.cn/en/guide/about) | Version info and update checks; separate User Agreement and Privacy Policy entries open in the system browser |
| [User Agreement](https://www.aivapp.cn/en/terms) | Usage rules, AI and operational risks, third-party fees, and open-source rights |
| [Privacy Policy](https://www.aivapp.cn/en/privacy) | Data storage, network transfers, logs, backups, and deletion |

## Advanced Tutorials

| Topic | Description |
| --- | --- |
| [Building Android apps in the container](https://www.aivapp.cn/en/advanced/build-android-app) | Set up JDK and Android SDK, build an APK from source |
| [Building Flutter apps in the container](https://www.aivapp.cn/en/advanced/build-flutter-app) | Prepare a Flutter toolchain and run the app inside the container |
| [Building a Flutter release APK](https://www.aivapp.cn/en/advanced/build-flutter-release) | Configure signing and produce a release APK for distribution |
| [Installing Playwright browser automation](https://www.aivapp.cn/en/advanced/playwright-mcp) | Install Chromium inside the container and connect Playwright MCP so the AI can operate web pages |
| [Wireless adb debugging](https://www.aivapp.cn/en/advanced/adb-wireless-debug) | Debug other devices over wireless adb from the container |
| [Thinking effort & reasoning modes](https://www.aivapp.cn/en/advanced/reasoning-modes) | Which effort levels each model really supports and how to tell whether they took effect |
| [Custom dashboard cards](https://www.aivapp.cn/en/advanced/dashboard-cards) | Draw balance or usage cards above the input box with scripts |
| [Plugin development guide](https://www.aivapp.cn/en/advanced/plugin-dev) | Package tools, skills, subagents and UI entries into an installable plugin |
