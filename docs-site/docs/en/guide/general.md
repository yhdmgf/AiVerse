---
description: "AiVerse Docs — Preferences: Automatically remove invalid models after fetching (enabled by default)"
---

# Preferences

"Settings → General Settings → Preferences" holds the global preference switches that are not tied to a specific provider or a particular purpose. Changes take effect immediately; there is nothing to save.

## Models

**Automatically remove invalid models after fetching** (enabled by default)

When enabled: on the [provider edit page](https://www.aivapp.cn/en/guide/providers), after you tap "Fetch models", as long as the server successfully returns a model list, the models in the local list that the server no longer returns will be removed automatically, and a toast tells you how many were removed.

-   When the request fails or the server returns an empty list, the local list is left untouched, so a network glitch won't wipe out the models you have already added.
-   Manually added models that happen not to be in the server's response are removed as well. If that bothers you, you can turn the switch off.
-   When the switch is off, fetching only lists the new models for you to select and no longer changes the existing list.

**Auto-compression threshold** (85% by default, accepts an integer from 1 to 100)

When the next request is expected to use this proportion of the model's available input budget, context compression is triggered automatically (earlier conversation is summarized into a handoff summary). The budget takes the model's input limit into account and reserves space for the reply, so it is not necessarily equal to the model's advertised total window. A larger value compresses later; a smaller value compresses earlier but summarizes more often. Even set to 100%, it cannot bypass the hard input limit.

## Sessions

**Session on startup** (default "Open recent session")

-   **New session**: every time you open the App you start from a new session. If the current workspace still has an empty session with no messages sent, it is reused directly instead of creating another one.
-   **Open recent session**: you go straight into the most recently updated session in the current workspace and continue where you left off. If the workspace has no session yet, a new one is created. Pinned sessions are not given priority — even if there is a pinned session, you still enter the most recently updated one.

Switching workspaces follows the same preference.

**Default mode for new sessions** (default BUILD)

-   **Remember last choice**: reuse the BUILD, AUTO, or EXPERT mode you last switched to manually in chat; PLAN only applies to that one session. If you have never switched manually, or the last choice was PLAN, new sessions start in BUILD.
-   **Fixed BUILD / PLAN / AUTO / EXPERT**: every new session starts in that mode, ignoring your last manual switch.
-   This only affects sessions created afterward; existing sessions keep their current mode.

**Expand reasoning by default** (disabled by default)

When enabled, the reasoning card in an AI reply is expanded by default; when disabled it's collapsed by default and you can expand it manually as needed.

**Show token throughput stats** (enabled by default)

Controls whether the `1.4s · 36 t/s` line below each reply is shown. When enabled, the first-token latency and average generation speed are shown at the end of a reply; when disabled the line is hidden for a cleaner view. This only affects display — the stats are still recorded, and the speed line reappears on history messages once you turn it back on.

**Message navigation buttons** (enabled by default)

Controls whether a column of navigation buttons appears on the side while you scroll the chat list. When enabled, scrolling the message list brings up a vertically centered column of four round buttons on the right (they move up just enough when the bottom input bar or keyboard would cover them): jump to top, previous message, next message, and scroll to bottom. Previous and next move only between conversation text — your messages and reply bodies — and skip thinking blocks, tool cards and other process content. They slide away about 1.5 seconds after scrolling stops and never cover the content while idle. When disabled the buttons no longer appear; the "Message navigation" timeline in the top-bar "···" menu is unaffected.

**Delete chat history of external workspaces** (disabled by default)

Controls how chat history is handled when you remove an external local workspace added via "Add external workspace". When enabled, removing an external local workspace also deletes its sessions and messages; when disabled, only the association is removed and the chat history is kept, so re-adding the same directory later still shows the history.

Deleting the app's built-in workspaces and remote workspaces is not affected by this switch: when you delete them, both the directory and the chat history are removed together.

## Input

**Enter key sends message** (disabled by default)

When enabled, the Enter key on the soft keyboard becomes a send key — one tap sends the message; when disabled, Enter inserts a newline and the send button sends the message. For multi-line input, keeping it disabled is recommended.

**Paste images directly** (enabled by default)

Controls what happens after you paste an image from the clipboard. When disabled, the pasted image is first saved into the current workspace attachment directory, then a "Send to current chat" sheet opens for you to confirm the preview, and only after confirming does it become a pending attachment; when enabled, the confirmation is skipped and the pasted image shows up as a pending attachment right away. Pasting plain text is unaffected.

## Network

Both timeouts are in seconds — just type a number in the field, and **entering 0 means no limit**. After saving they take effect immediately for subsequent requests, with no restart needed.

**First-token timeout** (300 seconds by default)

The maximum time to wait for the first valid content (body, thinking, or tool call) after a request attempt starts, including the time waiting for the server's response headers. If exceeded, the request is cancelled and retried according to the retry-count setting; each retry restarts the timer. You can increase this for models that start slowly or think for a long time. Once the first valid content is received, this timeout no longer limits the duration of the rest of the reply.

**Chunk interval timeout** (300 seconds by default)

During a streaming reply, the longest allowed wait between two adjacent response chunks. If exceeded, the connection is closed and retried according to the retry-count setting, preventing a round from staying stuck at "running" when the server stops pushing; you can increase it when the model produces chunks slowly.

**Retry count** (6 by default)

The App periodically probes the HTTP/2 connection and disconnects when it finds the connection has stopped responding, handling it according to the retry settings; HTTP/1.1 connections do not support this probing. When the UI shows "retrying", it may be waiting for backoff, or it may already have sent the next request and be waiting for content.

The number of exponential-backoff retries after a network request fails (not counting the first request). The wait starts at **Retry base delay**, doubles on each attempt, and is capped by **Retry max delay**.

**Retry base delay** (500 ms by default, accepts 1–60000)

How long to wait before the first retry. Lower it to retry sooner, or raise it for a more conservative backoff.

**Retry max delay** (10000 ms by default, accepts 1–60000)

The upper bound for a single retry wait. If the base delay is set higher than the current max delay, the max delay is raised to match the base delay so the backoff still has room to grow.

Within the same request, even if the connection drops again after some content has already been output, the network retry count accumulates rather than restarting. Entering 0 means failures report an error directly without retrying. This is also affected by multi-Key automatic switching — failures classified as an invalid Key will first try switching to another Key and resending.

## Tools

**MCP request timeout** (60 seconds by default, accepts an integer from 0 to 3600)

Controls MCP network requests and the connection phase. HTTP initialize, tools/list, tools/call, and notifications are all bounded by this limit; on timeout the call fails and the underlying connection is released instead of hanging in "running" forever. stdio keeps at least 120 seconds because the first launch may need to download dependencies; values below 120 are treated as 120. Entering 0 means unlimited; changes reconnect automatically.

**sendFile per-file limit** (100MB by default, accepts an integer greater than 0)

The maximum size allowed for a single file when the AI sends a file to the chat area with `sendFile`. The tool description carries this limit; increasing the limit allows larger files, but a single file is first copied into the app's private directory before being shown, so very large files may consume considerable storage.

`sendFile` validates the whole batch atomically: one call can send at most 10 files, and every path must exist, be a regular file and stay under the per-file limit. If any check fails, nothing is sent; the AI receives the failure reason listing every failed item (file not found, path is not a file, over the N MB limit with its actual size) and can retry after fixing the paths. The optional `names` parameter sets custom display names one-to-one with `paths` (a different count fails immediately). Only metadata such as path, name, type and size is returned to the model — file contents never enter the model context.

**MCP on-demand tool loading** (disabled by default)

Changes how MCP tools are offered to the model when a server exposes many of them. When enabled, only two entries are given to the model — one to **search** the available tools and one to **call** one by name — instead of listing every tool up front, which keeps them out of the context window until they're actually needed. Built-in tools are unaffected. With few tools there's little benefit, so leave it off unless a server's tool list is large enough to crowd the context.

## Goal

These two limits cap the **[Goal](https://www.aivapp.cn/en/guide/goal)** autonomous loop, which keeps working toward a goal across multiple turns without a new instruction each time.

**Max continuation turns** (50 by default, accepts an integer greater than 0)

The most turns the autonomous loop may run before it stops on its own. Each turn is one round of the model deciding what to do next and acting on it; once the count is reached, the loop halts rather than continuing indefinitely.

**Token budget** (500,000 by default, accepts an integer not less than 1000)

The total input plus output tokens the autonomous loop may consume, counted cumulatively across its turns. When the budget is used up the loop stops, so a runaway goal can't keep burning tokens without end.

## Subagents

**Max concurrent subagents** (20 by default, accepts 1–100)

The maximum number of subagents that may run at the same time under each parent session. The quota is counted per session: filling one session's quota does not affect another session. If a parent session tries to dispatch more subagents than its remaining quota allows, that dispatch fails directly with a limit-reached message instead of queuing; wait for running subagents to finish, or stop some with `stop` first and then create new ones. Raise it if you routinely fan out many subagents in parallel and your device can handle the load; lower it to keep things light. For everything else about subagents, see [Subagents](https://www.aivapp.cn/en/guide/subagent).
