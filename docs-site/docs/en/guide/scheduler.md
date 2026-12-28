---
description: "AiVerse Docs — Scheduled Tasks: Scheduled tasks let you hand a single instruction to the AI and have it run at a chosen time — for example every morning a…"
---

# Scheduled Tasks

Scheduled tasks let you hand a single instruction to the AI and have it run at a chosen time — for example every morning at 8:00 to summarize unread messages, or 30 minutes from now to check a build result. Tasks run inside a bound session, so the output lands in that conversation.

## Two kinds of triggers

### Recurring (cron)

Standard 5-field cron: `minute hour day-of-month month day-of-week`

| Expression | Meaning |
| --- | --- |
| `0 8 * * *` | Every day at 08:00 |
| `*/30 * * * *` | Every 30 minutes |
| `0 9 * * 1-5` | Monday to Friday at 09:00 |
| `0 0 1 * *` | The 1st of every month at 00:00 |
| `30 18 * * 1,3,5` | Mondays, Wednesdays and Fridays at 18:30 |

`*`, `*/n` steps, single values, ranges (`1-5`) and comma lists (`1,3,5`) are supported. The next run is computed in the task's time zone, which follows the system zone by default.

### One-time

| Expression | Meaning |
| --- | --- |
| `in 30m` / `in 2h` / `in 1d` | 30 minutes / 2 hours / 1 day from now |
| `at 2026-12-01 09:30` | A specific date and time |
| `tomorrow 08:00` | Tomorrow at 08:00 |

Any other free-form description is kept as-is and marked as a natural-language trigger, reserved for later model parsing; use the explicit forms above when you need reliable execution.

## Creating and managing

### Slash commands

```text
/schedule create Daily summary | 0 8 * * * | Summarize yesterday's unread messages
/schedule list
/schedule enable <id>
/schedule disable <id>
/schedule delete <id>
/schedule logs <id>
/schedule tag enable <tag>
/schedule tag disable <tag>
/schedule tag delete <tag>
```

`create` takes three pipe-separated parts: name, trigger expression, instruction.

Once the scheduled tasks plugin is turned off, `/schedule` no longer shows up in the `/` menu, and sending it manually reports that scheduled tasks are off.

### Settings page

"Settings → Scheduled Tasks" gives a visual list: create, enable/disable, delete, open task details and execution history — no commands needed.

-   **Create a task**: tap "+" at the top-right, fill in the task name, and choose one of three trigger modes: Periodic / One-time / Custom. Periodic mode offers minute, hour, daily, weekly, and monthly templates where you fill in the interval, date, or time; One-time and Custom let you enter the trigger expression directly. The dialog previews the next run time live and shows a hint when it cannot be parsed; it refuses to create when the name or instruction is empty or the trigger expression is invalid. Separate tags with commas.
-   **Import / export**: the top of the list has "Export tasks JSON" (copies to the clipboard with a confirmation toast) and "Import tasks JSON" (paste a previously exported JSON; same IDs are overwritten).
-   **Batch delete**: long-press a task to enter multi-select; the bottom action bar supports select all and batch delete (with a second confirmation). A task row can also be swiped left to delete or toggled directly.

Turning off the built-in "Scheduled Tasks" row at the top of "Settings → Plugins → Installed" hides the Scheduled Tasks entry in Settings and stops stored tasks from firing while keeping them; turn it on again to restore.

## How execution works

- Due tasks are picked up by a background worker that polls periodically; **scheduling starts as soon as the app launches**, nothing to trigger manually
- Execution reuses the session runner and sends one instruction into the task's bound `sessionId`; without a bound session the current one is used
- Skills and MCP servers can be limited per task, so an automated task can't reach tools it shouldn't use
- The engine records whether the *trigger* succeeded; the final outcome of the reply is reconciled later by the session completion event

## Retry and constraints

| Item | Default | Notes |
| --- | --- | --- |
| Max retries | 3 | Retried with exponential backoff, then given up |
| First backoff | 1 minute | Doubles each attempt |
| Backoff cap | 1 hour | No further growth beyond this |

Execution constraints (set per task):

- **None**: run when due
- **Charging only**: skip this round when not charging
- **Wi-Fi only**: skip when not on Wi-Fi
- **Idle only**: skip while the screen is on (device in use)

When a constraint isn't met, a `MISSED` entry is logged, **not counted as a failure and not retried**, and the task is re-evaluated on the next round.

## History and notifications

- Each task keeps the latest 50 execution records: time, success / failure / skipped, summary, error, attempt count
- After 3 consecutive failures a system notification is pushed once, on a dedicated channel (created lazily on first use)
- Task cards show cumulative run count, success count and failure count

## Import / export and tags

- Tasks can be exported to and imported from JSON; **the same ID overwrites**, which suits device migration or backup
- Tasks can be tagged, and tags support batch enable/disable/delete — the same actions are available as slash commands

## Notes

- Scheduled tasks depend on the app process staying alive; also enable background keep-alive in [App Permissions](https://www.aivapp.cn/en/guide/app-permissions), otherwise the OS may delay a task until the next launch
- One-time tasks finish after a single run and never repeat; recurring tasks keep computing the next cron time
- Each run consumes model quota; for frequent long-running tasks, set the turn count and token budget of the [session goal](https://www.aivapp.cn/en/guide/goal) accordingly
