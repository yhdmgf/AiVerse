---
description: "AiVerse Docs — Logs and Troubleshooting: When the app misbehaves, logs are the most direct clue. \"Settings → Logs\" provides app logs, AI requests and crash traces that you can view, filter, share and clear right inside the app."
---

# Logs and Troubleshooting

When the app misbehaves, logs are the most direct clue. "Settings → Logs" lets you view them right inside the app.

## Log categories

Three tabs at the bottom of the page manage records from different sources:

-   **App logs**: regular runtime logs, saved in one file per day.
-   **AI requests**: requests sent to models, including request bodies, response bodies and error details.
-   **Crash traces**: system-recorded tombstones and abnormal-exit information, see "How crashes are handled" below.

All three tabs share the share, refresh and more menus in the top-right corner; switching tabs changes which file "share current file" uses and what "clear" targets.

## App logs

It opens on today's logs by default, and you can do the following on the page:

-   **Log level**: the level pill at the top shows the current level; tap it to choose from a bottom panel (Verbose / Debug / Info / Warn / Error / None). When chasing a bug, set it to `Debug`; keep it at `Info` day to day. Release builds default to `Info`, filtering out debug noise; `None` turns logging off.
-   **Switch files**: tap the file pill at the top left to bring up a date list from the bottom, showing each log file's size, with today selected by default. You can also delete a single file from the list (requires confirmation, irreversible).
-   **Two search modes**: the pill to the right of the search box switches between "Filter" and "Find". Filter keeps only matching log lines; Find keeps the full context and jumps between matches, showing a `current/total` counter next to it (`0/0` when nothing matches). Clear the search box to restore all logs.
-   **Level filters**: the filter row offers "All / Error / Warn+ / Info+", where Warn+ includes Warn and Error.
-   **Source filters**: when you jump here from an MCP server or plugin detail, the filter row carries a source badge (such as "MCP logs: server name" or "Plugin logs: plugin ID") that you clear with ×. In app logs you can also tap a log entry's Tag to "show only this Tag", or choose "Only [Tag] logs" from the long-press menu.
-   **Color-coded levels**: Verbose gray, Debug blue, Info green, Warn orange, Error red.
-   **Copy and long-press menu**: the copy button on the right of the filter row copies the current filtered results in one tap; tap any line to copy that full log entry (with time, level and source); long-press to bring up a menu where you can choose the copy scope (this entry, this entry plus its stack trace, or just the message content), show only this Tag, or "View full details".
-   **Wrap lines**: the "Wrap lines" toggle on the toolbar controls whether long log lines wrap automatically.
-   **Load earlier and follow latest**: the top shows how many of the last lines / total lines are displayed; when only the last portion is loaded, a "+ Load earlier" button appears at the top of the list to fetch more history. With "Follow latest" on, the view scrolls to the newest log automatically; turn it off to stay at your current position.
-   **Refresh**: the refresh button in the top-right corner reloads manually; app logs also auto-refresh every 3 seconds and follow the latest lines by default.

To avoid stuttering on huge logs, the app only shows the last portion of the current file under the current filters; view the full file in the file system or export it via share.

## AI request logs

Switch to the "AI requests" tab at the bottom to view model call records:

-   **Recording switch**: new AI requests are recorded only when the log level is `DEBUG` or `VERBOSE`. The top of the page shows the current level hint (for example "New AI requests are recorded only at DEBUG or VERBOSE (currently Info)"); raise the level and send a new request to see records.
-   **Call list**: each record shows its sequence number `#N`, provider and model, request time, request method and URL; streaming responses carry an `SSE` badge. Listed newest first, with "N calls in total" at the top, and "+ Load earlier" for older records.
-   **Filter and search**: filter by "All / Failed only (error count)"; the search box matches provider model, request URL or `#sequence`.
-   **Expand details**: tap an entry to view "Request body", "Response body" and, on failure, "Error details"; empty content shows "(empty)". Content over 2 MB is truncated with a notice — use "Share current file" in the top-right corner to get the complete file.
-   **Copy**: the copy button in the top-right copies the currently filtered call records; when details are expanded, the raw detail text is copied instead.

## Crash traces

The "Crash traces" tab lists system-recorded tombstone (crash backtrace) files and supports switching by date, search, find, line wrap and loading earlier. Files that fail to parse show "Failed to parse tombstone" with the file name and size; when there are no records it shows "No crash traces yet".

Besides uncaught exceptions, exits that never reach the error page — native crashes, ANRs (not responding), being killed by the system for low memory, or being killed by a signal — are likewise recorded in the crash traces directory, making it easier to investigate "it crashed but I never saw an error page".

## Top-right menus: share, refresh and clear

-   **Share (share icon)**: "Share current file" sends the currently selected log file through the system share sheet; "Package all diagnostic logs (.zip)" packs app logs, AI request logs and crash traces together into a zip for sharing, handy when reporting complex issues. Failures show the reason.
-   **Refresh (refresh icon)**: immediately reloads logs for the current category.
-   **More (three-dot icon)**:
    -   **Log storage paths**: a dialog lists where app logs, AI request logs and crash traces are stored.
    -   **Clear current category logs**: deletes all log files for the current tab after a second confirmation.
    -   **Clear all logs**: deletes app logs, AI request logs and crash trace files after a second confirmation; irreversible.

## Where the Log Files Are

```
/storage/emulated/0/Android/data/com.aiverse/files/logs/
```

AI request logs live at:

```
/storage/emulated/0/Android/data/com.aiverse/files/ai-logs/
```

Crash traces live at:

```
/storage/emulated/0/Android/data/com.aiverse/files/logs/crash-traces/
```

No root is required; you can open them with the phone's built-in file manager. The same paths are shown under "More → Log storage paths" on the page.

Workspace project files and AI configuration are stored in the app's private directory, which ordinary file managers cannot see; for how to access them see [File Browsing and Code Editing](https://www.aivapp.cn/en/guide/files#where-workspace-files-live-on-the-phone).

## Filter by MCP Name or Plugin

When troubleshooting an MCP connection problem, go to "Settings → MCP servers", edit a server, then tap the log button in the top-right corner. It jumps to the Logs page and filters by that server name automatically (a filter badge appears at the top of the page and can be cleared in one tap). The log button in the top-right of the list page shows all logs.

When troubleshooting a plugin (tool calls do nothing, page buttons do nothing, overlay does not show), open the plugin detail under "Settings → Plugins" and tap the log button in the top-right corner. It likewise jumps to Logs showing only that plugin's records. The host records every plugin interaction with the app by default: process start/stop, stderr output, tool / hook calls and timing, page and overlay calls to host capabilities with error codes, and page `console.error`. Logs written by the plugin itself (runtime SDK `log()`, page `aicode.log.write`) appear alongside them.

## How Crashes Are Handled

When the app hits an uncaught exception it **does not crash straight to the home screen**; instead it shows a full-screen crash error page:

-   The page shows the version, device, time, and full stack trace at the moment of the crash.
-   Tapping "Copy error info" copies the complete crash report (with the stack trace and log file path) so you can paste it straight to a developer, without digging through logs yourself.
-   You can choose "Restart app" to return to the main screen, or "Exit app" to quit completely.

Crash logs are likewise written to the `logs/` directory above.

## When Long Tasks Are Interrupted in the Background

If the AI is running a long task (such as compiling or a deep code review) or the terminal is running a time-consuming command and it keeps getting killed when moved to the background, go to "Settings → App permissions" and enable **Keep alive in background**, **Ignore battery optimization**, and **Auto-start management**. See [App Permissions](https://www.aivapp.cn/en/guide/app-permissions) for details.