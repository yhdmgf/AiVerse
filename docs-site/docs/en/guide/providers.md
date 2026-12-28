---
description: "AiVerse Docs — AI Vendors & Models: AiVerse does not provide models itself — you need to connect at least one model service before you can start chatting.…"
---

# AI Vendors & Models

AiVerse does not provide models itself — you need to connect at least one model service before you can start chatting. This page covers how to set it up.

The entry point is "Settings → AI Vendors".

## Adding a Vendor

Tap + at the top-right to open the add sheet:

- The first entry is **Custom vendor** (configure from scratch).
- Below it are built-in official presets. Picking one pre-fills the name, upstream format and Base URL; add your API Key in the edit page and it is ready to use. Every field can still be changed.

For custom setup, fill these fields:

- **Name**: a recognizable name for this config, e.g. "My relay". The list auto-matches a brand icon by name.
- **Upstream format**: pick `OpenAI` / `Anthropic` / `Gemini` — it decides which protocol is used for requests. For third-party relay services, `OpenAI` is almost always the right choice.
- **API Key**: your key, like `sk-xxx`. Extra spaces or newlines around it are cleaned automatically on save.
- **Base URL**: the API root address. Leaving it empty fills the official address for the upstream format; for a relay, enter the relay's address, with or without `/v1`.

After setup, switch to the "Models" tab to fetch models, then you can head back to the home page and start chatting.

## Subscription Account Vendors

Besides built-in presets, the add sheet offers two subscription-account vendor types, marked **Subscription** in the list:

- **ChatGPT Subscription**: authorizes the Codex backend through your ChatGPT account and requires a valid ChatGPT subscription. Tap **Log in to ChatGPT Subscription** to open the browser for authorization and return to the app; once signed in, the subscription account is shown and you can sign out at any time.
- **Grok Subscription**: tap **Log in to Grok Subscription** for device-code login. The app shows the verification URL and user code; open the URL in a browser, enter the code, and the app polls until login succeeds. The login flow is valid for 10 minutes and can be cancelled.

Credentials are saved automatically and refreshed before expiry; a 401 triggers one forced refresh followed by a retry. Subscription vendors hide API Key, Base URL, custom headers, and multi-key options, keeping only Name, Enabled, Maximum concurrent requests, and similar options. In the model picker, subscription vendor group headers show used percentages for each usage window (for example `1w 12% · 5h 0%`, or `Error` if unavailable); regular vendors show their balance in the same spot.

Subscription tokens are encrypted with the system keystore like other sensitive settings.

## Managing the Vendor List

Each row shows the name, upstream format, model count and enabled status.

- Tap a row to open its edit page.
- **Swipe a row left** to reveal a red delete button.
- **Long-press and drag the name or upstream format area** to reorder; the order survives restart.

**The model picker follows the favorites grouping** (**from 1.0.5**): when you switch models in chat, the sheet groups models by vendor and keeps pinned vendors in the "Favorites" section, matching the vendor list instead of forcing you through one long list.

**Pin a vendor**: each row has a star button on the right. Tap it once to **pin** that vendor to the top, tap again to unpin. As long as any vendor is pinned, the list splits into two sections — a **Favorites** section at the top holding every pinned vendor, and an **Others** section below for the rest — each with its own subheading. When nothing is pinned, the list stays as the single ordering you had before.

Pinning is itself a way to order the list, so drag-to-reorder is disabled while the list is split into sections. To get dragging back, unpin every vendor.

**Sync all**: a **refresh** icon button has been added to the top bar, to the left of the **Select** button. Tapping it refreshes the model list of every **enabled** vendor **in parallel**; one vendor failing does not affect the others. While syncing, the button shows a spinner and can't be tapped again. When everything finishes, a summary toast pops up: N succeeded, N skipped for no key, N failed. "No key" means that vendor has no usable API Key configured, so it was skipped and does not count as a failure. If no vendor is enabled, tapping the button does nothing.

### Batch operations

The **Select** button at the top right (the check-square icon) lets you handle several vendors at once:

1. Tap **Select** to enter multi-select mode: a checkbox appears on the left of each row and tapping anywhere on the row toggles it.
2. An action bar appears on top with "N selected", **Enable / Disable / Delete**, and an **×** on the right to leave multi-select mode (the system back gesture does the same).
3. **Select All** picks every vendor in the list; tap again to deselect all.
4. **Delete** asks for confirmation first, then removes all selected vendors and leaves multi-select mode.

While in multi-select mode, drag-to-reorder is disabled and tapping a row only toggles selection — leave the mode to edit a vendor.

## Multi-Key Mode

::: tip Version note
Multi-key mode is available since 1.0.0.
:::

If you hold multiple keys for the same service, turn on **Multi-Key Mode** in the "Options" of the edit page. When rate-limited or out of quota, the next key is tried automatically. The single-key input hides once enabled, and keys are managed on the "Multi-Key Management" page (the key you had entered automatically becomes the first entry, nothing is lost).

The management page has three sections:

**Bulk import** (**since 1.0.7**): the clipboard icon left of the  button imports dozens of keys at once. One key per line, either `key`, `key,name` or `key,name,weight`; leave the weight empty to get `1` for every key (an even split); `0` disables a key, and you only need the third column when you want uneven traffic. Keys already in the list are skipped and keep their name and weight; new ones are appended to the end. Blank lines are ignored. If any line is invalid (illegal characters in the key, non-integer weight, more than three columns) nothing is imported: the dialog points at the offending line and keeps your input. The dialog looks the same as the "paste mcpServers JSON" importer.

**Key list**: each key is a collapsible card — collapsed it shows a masked preview, tap to expand. Expanded you can edit that key, give it a **name**, and set its **weight**. A non-default weight shows a `· weight N` badge; weight `≤ 0` shows **Disabled** (kept in the list but skipped by both round-robin and first-available lookup; if every key is `0`, the first one is used as a fallback). Swipe a card left to delete it; long-press the card header and drag to reorder (the order survives restart). The eye icon toggles plaintext/masked display per key.

**Scheduling weight**: each key carries its own weight, default `1`, max `1,000,000`; `≤ 0` keeps the key but excludes it from scheduling. Weight only affects the **round robin** strategy — a higher value means new sessions land on that key more often (smooth proportional distribution, e.g. `1:3` is roughly a one-to-three split).

**Pickup strategy**:

- `Sequential`: always use the first key, and only switch to the next when it becomes unavailable.
- `Round robin`: new sessions start from keys in turn, weighted by each key's weight, to spread quota consumption across keys.

To protect server-side prompt caching and keep a session consistent, **one key is kept within a single session** — no frequent switching that would invalidate the server cache.

**Failover**:

- **Auto-switch status codes**: HTTP status codes that trigger an immediate switch and retry; default `401,402,403,429`. Leave blank to use the defaults, or add/remove codes separated by commas.
- **Cooldown**: how long a switched-away key waits before re-joining the candidate pool, default 5 minutes; it can also be set to no cooldown.

A switch happens when a request fails with one of the configured status codes, or with auth failure, insufficient permission, rate limiting, or exhausted balance/quota. If all keys fail, the error says "All N keys failed". Once a streaming reply has started outputting, it is not re-sent — only later requests switch to the next key. When a switch happens, the chat page shows "Switched to key N/M". Server 5xx, timeouts and network issues are not fixed by switching keys and still use the normal network retry path.

After an app restart, key selection returns to the first key and cooldown records are cleared.

## New Protocol Endpoints

The "Options" in the edit page lets you switch to a vendor's newer protocol:

- **Upstream format OpenAI**: optionally enable the "Responses API";
- **Upstream format Gemini**: optionally enable the "Interactions API".

Keep them off by default. Enable only when you've confirmed the official direct service or relay you're using supports the corresponding new protocol.

When the upstream format is OpenAI and the "Responses API" is enabled, an extra **Responses WebSocket** switch appears: it reuses one WebSocket connection for long tasks and resumes response state, reducing repeated context transfer. It is off by default.

## Other Options

- **Maximum concurrent requests** (**since 1.0.6**): the cap on AI requests running at the same time for this vendor; the default `0` means no limit. With a positive number, excess requests wait in FIFO order and go out as slots free up. Chat, fetching and testing models, image generation and plugin-initiated requests all count toward the cap. While queued, the chat page shows "Queued; approximately N request(s) ahead"; time-to-first-token starts when a slot is actually acquired, not while waiting in the queue.
- **Full URL**: when enabled, Base URL is used as the complete request address without appending the default path.
- **OpenAI-compatible cache key**: shown only when the upstream format is OpenAI. When enabled, requests carry `prompt_cache_key` (the current session id) so the server can reuse prefix cache; off by default.
- **Anthropic cache breakpoints**: shown only when the upstream format is Anthropic. When enabled, explicit cache breakpoints are placed on system, tool and message prefixes to reduce repeated input cost; on by default.

::: v-pre
- **Custom request headers**: append custom headers to all requests of this vendor, fully overriding same-named defaults (e.g. setting `User-Agent` replaces the default UA). Values support `{{SESSION_ID}}` (current session id) and `{{API_KEY}}` (the key actually used this time) placeholders, substituted before sending. Only needed when a relay gateway validates specific headers.
- **Custom dashboard script**: show a balance or usage card above the input box for this vendor (see [Custom Dashboard Cards](https://www.aivapp.cn/en/advanced/dashboard-cards)). Scripts live in `~/.aiverse/scripts/`, support Python, Bash and Node, and can be tested with "Run Test" in the edit page.
- **Script arguments**: inject extra environment variable `AIVERSE_KEY_<KEY>` into the dashboard script. Values support placeholders like `{{PROVIDER_API_KEY}}` (current key), `{{BASE_URL}}`, `{{MODEL}}`, substituted before the script runs.
:::

### Balance display

The edit page of a saved vendor has a "Balance display" section (enabled by default for DeepSeek; it does not appear while creating a new vendor — save it and reopen the edit page to configure it), where you configure a custom balance endpoint, so the "Balance" button in the input box quick bar can show this vendor's balance. Fields:

- **URL**: the balance endpoint, supporting `{{baseUrl}}` (vendor base URL) and `{{apiKey}}` (key actually used) placeholders.
- **Request headers**: defaults to `Authorization: Bearer {{apiKey}}`; add or remove headers as needed.
- **Result JSON key**: the field holding the balance, supporting dots and array indexes (e.g. `balance_infos[0].total_balance`).
- **Restore defaults**: reset to the default config for this service type.

Each service type has its own default: DeepSeek is enabled by default, pointing to `/user/balance` with key `balance_infos[0].total_balance`; SiliconFlow is off by default, pointing to `/user/info`; other unknown / relay / custom vendors are off by default and fall back to the generic `data.balance`. Once enabled, the Balance button in the chat page shows the result, or an error state when it cannot be fetched.

## Model Management

Switch to the "Models" tab of the edit page.

**Fetch models**: tap "Fetch Models" to sync the available list from the server (auto-removal of models no longer offered can be turned off in [Preferences](https://www.aivapp.cn/en/guide/general)). Results are grouped by brand, collapsible and searchable. Each model shows capability tags: `Image` for image support, `Tools` for tool calls, `↑` followed by context length, `↓` followed by max output.

**Manual add**: relay model lists are sometimes incomplete — tap + and type the model name.

**Auto-filled from the model name** (**since 1.0.6**): after you type the full model name, the dialog waits a moment and fills in the capability toggles, window sizes and prices from the built-in capability table, so you don't have to fill everything by hand. Once you edit any field, changing the model name no longer overwrites it, so your own values are kept. The ↺ button at the right of the title bar resets the whole form to the name-based defaults at any time; an existing model starts out treated as customized and is never auto-rewritten.

You can also customize the model in the edit dialog:

- **Context window**: total capacity for input plus output; affects when automatic context compression kicks in.
- **Input window**: the maximum input the model accepts, configured independently of the context window.
- **Output window**: the max length of a single reply.
- **Pricing**: input / output / cache-read / cache-write tiers, in USD per million tokens, used for cost statistics.
- **Capability toggles**: image input, image output, tool calls, reasoning.
- **Reasoning levels**: tick the levels this model really accepts and whether thinking can be turned off. Leave empty to use the built-in capability table; filled values win (useful when a relay renamed the model).

Your values take priority; unfilled ones fall back to auto-detected results. If auto-detection can't match the model name, it retries after stripping common suffixes like `-thinking`, `-preview`, `-high` — so most renamed relay models are still recognized.

**Thinking effort**: the lightning icon above the input box controls reasoning depth, and the label right of it always shows the level in effect (e.g. **High**; it reads **Off** when thinking is turned off, or the lowest level actually sent when the model can't be turned off). Tapping it opens a sheet with a **Thinking** switch at the top (only shown for models that can actually turn thinking off) and, below it, only the levels the model really supports (including **Auto**: thinking on, no effort value sent, server default applies) — the provider default is tagged **Default**.

- Pick a level above what the model supports and it clamps to the nearest lower level; the sheet states the outcome, e.g. **Effective: High**.
- For models that always think, the sheet says so and marks the level that will actually be sent.
- When the levels can't be detected (relay renamed the model, or a custom model), every level is listed with a "may not take effect" hint.

The choice is remembered and carried over when a new session uses this model. For the per-family support matrix and how to verify a setting really took effect, see [Reasoning modes](https://www.aivapp.cn/advanced/reasoning-modes).

With OpenAI-format or ChatGPT subscription vendors, the bottom of the effort sheet also shows **Service tier**: Standard (default), Fast, and Ultrafast. Fast responds faster and may cost extra; Ultrafast is supported only by GPT-6 series models. The choice is saved per session and sent with requests.

**Batch operations**: when the model list is not empty, a multi-select button appears on the right of the top bar. In selection mode you can select all / deselect all, batch-test the selected models, or batch-delete them after a confirmation; tap the back arrow or system back to leave.

**Test**: every model row has a "Test" button that sends one real request to verify connectivity, with the result shown below the row.

**Reorder**: long-press and drag the model name area to reorder. Changes take effect immediately (the model picker and default model list both follow this order) and survive restart.

**Delete**: swipe a model row left to delete. If a deleted model is in use (the current vendor's selected model, the new-session default, the image recognition / generation / compression / title model, or a model bound to a historical session), related selections fall back to the default model automatically — no more requests go out with the deleted model.