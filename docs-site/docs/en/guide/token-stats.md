---
description: "AiVerse Docs — Token Stats and Costs: Data is recorded from when this feature went live; earlier historical calls have no details. The page refreshes in r…"
---

# Token Stats and Costs

"Settings → Token Stats" records the consumption of every AI call, letting you view token usage, costs, and cache hit rates.

Data is recorded from when this feature went live; earlier historical calls have no details. The page refreshes in real time.

## Period Switching and Dimension Filters

Four tabs at the top: Today / Last 7 days / Last 30 days / All. Switching updates all the cards, charts, and lists below together. The trend chart for "Today" is shown by hour, the rest by day.

Below the period is a filter bar for dimensions:

-   **Provider filter**: a dropdown to choose "All providers" or a specific provider.
-   **Model filter**: a dropdown to choose "All models" or a specific model.
-   **Clear filter**: appears once a filter is active; tapping it resets everything back to all data in one tap.
-   In addition, directly tapping any row in "Provider stats" or "Model stats" also quickly sets that item as a filter condition, and tapping it again cancels the filter.

## Overview

The overview cards are laid out in two columns, in order: total consumption (input plus output) and request count, cost and cache hit rate, average output rate and average first-byte latency, launch count and launch days (launch count is **new from 1.0.3**; from 1.0.5 launch days appear to the right of launch count). The first six cards are tallied by the selected period and filters:

-   **Average output rate**: only successful chat calls with output tokens and total duration greater than first-byte latency are included, aggregated as "output tokens ÷ (total duration − first-byte latency)" in `t/s`.
-   **Average first-byte latency**: the average first-token latency of calls in the selected period; shows `-` when there is no data.
-   **Launch count**: the cumulative number of times the App entered the foreground (both cold starts and resuming from the background / recent tasks count as one), and is **unrelated to model calls** — it is unaffected by the period and provider/model filters, and shows the real cumulative value even when there hasn't been a single LLM call; **launch days** to its right count from the first recorded launch.

The cost is an **estimate**. It prefers the custom unit prices you filled in under "Provider → Model", and only falls back to the public prices from models.dev for those left blank: cache reads are priced at the cache price, or estimated at 10% of the input price when there is no cache price; cache writes are priced at the cache-write price, or estimated at 1.25x the input price when there is none. The total cost applies unit prices separately per "channel + model" and then sums them, so the same model called through different providers is priced separately. The cache hit rate is cache reads divided by total input, and the card also lists this period's cache read and write token volumes below it.

Costs Are for Reference Only

This is an estimate based on public unit prices, not a bill. If a relay has changed its prices, offers discounts, or the model you use has no price data, the estimate will differ from the actual charge. Defer to the bill in the provider's dashboard.

## Consumption Trend

The Overview first shows "Recent usage" and the "Request health timeline", with the consumption trend line chart below them. The line chart shows three lines within the period — input, output, and cache hit (blue for input, orange for output, purple for cache) — with a translucent fill under the lines to make the overlapping parts easier to distinguish. The left axis is the token count (abbreviated with k / M).

The time axis is fully expanded across the period, filling in 0 for days or hours with no records, so the trend is still readable even when calls are concentrated on a single day.

## Analysis: Channel and Model Stats

**Channel stats** aggregates by provider, showing the channel name, the number of configured key credentials, the success-rate percentage with a horizontal progress bar, and highlighting the request count and token consumption on the right, sorted by total consumption in descending order.

**Model stats** aggregates by model, with each row showing the model name, input/output consumption, call count, and success rate, sorted by total consumption in descending order.

Tapping any channel or model row quickly applies it as a filter that drives the data across the whole page. Both lists show 5 entries per page with paging at the bottom.

## Recent Usage and Request Health

Two auxiliary views sit above the consumption trend in the **Overview** tab:

- **Recent usage**: usage per time slot shown as color intensity (Less / More), so you can spot at a glance when calls were dense.
- **Request health timeline**: one dot per request, colored by success / error / cancelled, with the success / error / cancelled counts below, to see whether errors cluster in a period.

## Request Log

The **Request Log** tab lists individual calls; filter at the top by **Type** (All / Chat / Compaction / Title generation / Vision) and **Status** (All / Success / Error / Cancelled). A detail table of 10 entries per page with paging at the bottom; swipe left and right to see all fields:

Field

Description

Call time

Year, month, day, hour, minute

Channel / model

Which provider and model were used

Thinking effort

The tier for this call; models without tiers show `-`

Actually sent

The thinking parameter actually sent to the server (e.g. `effort=max`, `thinking=disabled`); when a downgrade happens it shows "original tier → actually sent", so you can tell whether the setting was honored by the server

Status

success / error / cancelled

Input / output / cache read / cache write

The token counts of each kind; when the server returns no usage, the app fills in a local estimate weighted by model family and the row is labeled **Local estimate**

Token source

From server / Local estimate / No usage, so measured numbers and estimates are never mixed up

Cache hit rate

Cache input divided by total input

First-token latency

Time from when the request was sent until the first content event (text, thinking, or tool-call result) arrived

Total duration

Total length of this call

Estimated cost

Models without price data show `-`

Retries

How many times this call was retried; hidden when 0

Tap a record to open its details with the fields above plus "Stop reason" (the stop reason returned by the server, hidden when absent).

The turn containing only tool calls also has its first-token latency counted.

## Context Usage (from 1.0.0)

The chat page's input box has a **context usage ring** around it, reflecting how much of the model's available input budget the current session occupies. **From 1.0.0**:

-   **The usage ring shows a percentage**: the center directly shows the percentage used (formatted as a percentage, without scientific notation).
-   **Usage details**: tap the usage ring to view the breakdown, with a single-line display at the top showing "used / total", and below it each component (system prompt, tool definitions, conversation content, etc.) listed with its usage and share.

The ring's total budget comes from the model's **context window**. If a provider's API only returns a per-request input window (such as `max_input_tokens` / `inputTokenLimit`) and no total-window field, the budget falls back to the built-in catalog or the default value rather than mistaking the input window for the total window, so the percentage isn't inflated.

## Reset

The trash icon in the top-right of the page clears all call records, and the stats reset to zero accordingly. A confirmation dialog pops up — **once cleared, it cannot be recovered**.
