---
description: "AiVerse Docs — Quick Start: From system requirements and installation to permissions and model setup, this guide gets you to your first AI conversation and covers the basics."
---

# Quick Start

From installation to your first AI conversation.

## System Requirements

- Android 8.0 (API 26) or higher
- arm64-v8a or x86_64 device

## Download & Install

**Website first**: the [official download page](https://www.aivapp.cn/download) (recommended) offers the latest stable build and historical versions. You can also download from [GitHub Releases](https://github.com/yhdmgf/AiVerse/releases/latest). Pick the package that fits your device:

| Package | Best for |
| --- | --- |
| `armsolo` | Real devices (arm64), smallest size |
| `x86solo` | Emulators and Chromebooks (x86_64) |
| `universal` | Both architectures in one package, larger size |

::: warning Pick the right architecture
A mismatched architecture will break the built-in container. If you are not sure, use `universal`.
:::

## Choosing a Version

AiVerse ships three kinds of builds for different purposes. Pick the one you need:

| Build | For | Version form | Notes |
| --- | --- | --- | --- |
| **Stable** | You want reliability | A clean version number, e.g. `1.0.3` | A verified release; day-to-day maintenance and iteration are based on it |
| **Preview (rc)** | You want new features early but still want something usable | The stable version plus an `rc` suffix, e.g. `1.0.3-rc3` | A candidate release, more stable than the beta build; good for trying new features |
| **Beta** | Testing only — **not recommended** | Its own numbering, one version ahead of stable plus a beta sequence number | Watermarked, excluded from in-app update checks; not suited to long-term use |

- **Want stability? Use the stable build**: see the [official download page](https://www.aivapp.cn/download) above.
- **Want to try new features? Use the preview (rc) build**: see the `rc` builds on [GitHub Releases](https://github.com/yhdmgf/AiVerse/releases).
- **Do not use the beta build for regular work**: it is built on a daily schedule from the latest code on the server, to verify that the newest code works. Its version number differs from both stable and preview, it is not maintained or iterated normally, and it may be unstable or contain high-risk issues; App screens also show a **Beta** watermark, and it is excluded from in-app update checks.

::: tip Where the beta build comes from
Beta builds are published to [aiverse-beta Releases](https://github.com/yhdmgf/aiverse-beta/releases). If your commit has not been built on the schedule yet, wait for the next scheduled run (00:00 / 06:00 / 12:00 / 18:00 Beijing time).
:::

## 1. Configure an AI Vendor

::: tip Setup wizard and onboarding on first launch
The first launch walks through a 4/5-page setup wizard: agreement, system permissions, appearance, an extra release-data import page on Beta, and a final page to star the project. After tapping "Get started", it asks whether to enter onboarding: choose "Start onboarding" for the spotlight walkthrough, or "Skip for now" and restart it later via "Settings → Re-run onboarding". The permissions page lists only notifications and background running at first; storage, app installs, overlay and auto-start are under "More permissions".
:::

AiVerse does not provide models itself; you need to connect a model service first.

1. Tap the menu button at the top-left of the home page to open the sidebar, then tap "Settings" at the bottom.
2. Go to "AI Config → AI Vendors" and tap the + at the top-right to create one; fill in four fields on the "Config" tab:
   - **Name**: an alias, e.g. "OpenAI Official".
   - **Upstream Format**: pick one of `OpenAI` / `Anthropic` / `Gemini`. Third-party relay services usually use `OpenAI`.
   - **API Key**: your key, like `sk-xxx`.
   - **Base URL**: the API root. **Leave it blank to use the official URL for the selected upstream format**; when using a third-party relay, enter the relay service's address.
3. Switch to the "Models" tab at the bottom to add models:
   - Tap "Fetch models" to sync the available list from the server, tap the "+" on the right of each row to add one by one, or tap "Add all" at the top-right to add them all at once.
   - Tap + at the top-right to type a model name manually (e.g. `gpt-4o`). Use this when a relay doesn't return the full model list.
   - Optional: tap a model row to edit its metadata (context window, pricing, and capability toggles like image input and tool calls).

The entry saves automatically when you leave the edit page — there is no separate save button.

## 2. Select a Model

Back on the chat home, tap the model button in the toolbar below the input box and pick the model you just added. The search box at the top filters models; models are grouped by vendor and tapping a group title collapses or expands it.

## 3. Prepare the Execution Environment

The built-in local container is used by default and needs no configuration. On first use, open the terminal from the home page: the app prepares the current execution environment automatically (extracting the system, installing base tools); wait for it to finish as prompted, and then the AI can run commands normally.

To use a remote server as the execution backend, see [Remote SSH Mode](https://www.aivapp.cn/en/guide/remote-ssh); for detailed container and image settings, see [Container & Images](https://www.aivapp.cn/en/guide/container).

## 4. Start a Conversation

Type in the input box and hit send. The mode button on the left of the toolbar below the input box switches between BUILD, PLAN, AUTO and EXPERT — see [Four Modes](https://www.aivapp.cn/en/guide/modes) for the differences. To allow tool authorization automatically, switch to AUTO with the same mode button; for first-time use, confirm the current workspace and execution environment first.

## Useful Tips

- The model selected in an empty conversation on the home page is recorded as the default model for new conversations and reused automatically.
- Image recognition, image generation and title summarization can each have a dedicated model; see [Default & Dedicated Models](https://www.aivapp.cn/en/guide/default-models).
- The AI records a snapshot before modifying code, so you can roll back safely with one tap; see [Checkpoints & Undo](https://www.aivapp.cn/en/guide/checkpoint).
- Before long-running tasks like compilation, enable background keep-alive in [Background Running](https://www.aivapp.cn/en/guide/background-run) to prevent the system from killing the process when switching away.