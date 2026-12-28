---
description: "AiVerse Docs — Tool Authorization: The AI needs your authorization before it runs commands or writes files. This page manages tool switches and the authorization rules that have already been saved; the entry point is Settings → Tool authorization."
---

# Tool Authorization

The AI needs your authorization before it runs commands or writes files. This page manages the authorization rules that have already been saved; the entry point is "Settings → Tool authorization".

Automatic tool approval and task authorization take effect separately: even in AUTO mode, operations that are hard to undo or affect shared state (such as force-pushing, modifying a remote, sending messages, or opening/merging a PR) still require your explicit confirmation for that specific operation. Current requirements, long-term memory, and project rules must all respect platform permissions and safety boundaries.

## Where Rules Come From

When the AI requests to call a tool in a conversation, an authorization dialog pops up and you have two choices:

-   **Always allow**: remember an allow rule for the **current project**, and future calls matching the rule are allowed automatically. Rules are exact matches (such as `git pull`, `rm temp.log`). If the command contains a pipe, redirection, or command substitution, it cannot be remembered and can only be allowed once — the dialog states which construct (such as "command substitution `$(...)`") makes it impossible to remember.
-   **Deny**: deny only this once, producing no rule.

When denied by a permission rule, the prompt the AI receives includes the **matched rule** and the **specific fragment** that was blocked (such as "Matched rule: Bash(git push); triggering fragment: git push origin main"), so it can try a different, allowed formulation instead of retrying the whole command over and over.

In addition, the system has a built-in whitelist: a small set of completely harmless, read-only commands that spawn no child processes (`ls`, `pwd`, `cat`, `grep`, `ps`, `top`, `git status`, etc.) are allowed directly without a prompt.

Exceptions: the `Shizuku` tool (operating the host Android system directly) is high-risk — every command pops up for confirmation, "Always allow" is not supported, and the built-in whitelist does not apply; The phone-control tool `PhoneControl` (operating the phone through the accessibility service, e.g. opening apps, reading the screen, tapping, typing) is not governed by this page; its confirmation policy is configured separately under "Settings → Phone Control" (ask every time / skip for this task / never ask), and "Disable safety interception" has no effect on it. See [Shizuku Tools](https://www.aivapp.cn/en/guide/shizuku) for `Shizuku`, and the "Phone Control" section on that page for `PhoneControl`.

## Authorization with Parallel Sessions

When several sessions (including sub-agents) work at the same time, each session can hold its own pending authorization request without blocking the others:

-   The top of the authorization dialog shows the **title of the session that raised the request** (such as "Session 'Refactor login module'"), making it clear which session the dialog belongs to.
-   The dialog is shown in any session's interface, and once handled it moves automatically to the next pending request.
-   In the sidebar session list, the indicator light on the left of a session **waiting for authorization** is **steady orange** (it is a green pulse while running). This lets you spot background sessions suspended waiting for authorization and tap in to handle them.

## Page Structure

Rules are split into "Current project" and "Global" groups, and each title can be tapped to collapse. Each group title has a **+** button on the right: tap it, pick a tool from the bottom sheet, and an **entire-tool deny** rule is added (shown as `tool name · Entire tool · Deny`). A denied tool no longer appears in the AI's tool list — the model cannot see or call it in any mode; swipe left and delete that rule to remove the denial.

-   Tools already added to this group, as well as tools denied globally (in the "Current project" group), cannot be selected again. A global denial applies to every project and cannot be overridden by a project.
-   Global rules are exported and imported together with the "Permission rules" item in backups; project rules live in `<project root>/.aiverse/permissions.json` and are backed up with workspace files.
-   A few base tools are excluded from the add-tool list: `readFile` (reading truncated tool output), `planMode`, `goalStatus`, and `messageParent` (the channels for mode switching, goal loops, and subagent reporting).

Each rule shows a decision icon (a checkmark for allow, a cross for deny), the tool name, the match scope, and the decision, such as `git pull · Allow` or `Entire tool · Allow`.

-   On the right of a project rule there is a plus icon that **promotes the rule to global**, making it apply to all projects; after promotion it disappears from this project's list.
-   Swipe left on a rule row to reveal a red delete button.

## Disable Safety Interception

The "Disable safety interception" switch in the "Safety protection" group under "Settings → Tool authorization" is off by default.

-   Off (default): AUTO mode still blocks catastrophic deletions — `rm` on the root directory, critical system directories (`/etc`, `/usr`, etc.), the workspace root directory, or the user home directory are rejected outright. Commands that cannot be judged statically and look destructive (such as `rm -rf $(...)`, `cat > /etc/xxx`) — those containing command substitution, sub-shells, or absolute-path redirections — are also blocked (the deletion target cannot be confirmed). At the same time, under AUTO the `Shizuku` tool still pops up for confirmation every time (not exempted by "allow everything"); whether `PhoneControl` asks depends only on the "Phone Control" settings. This is the bottom line against accidental deletion.
-   On: in AUTO mode even this layer of interception is removed, all commands are allowed, and the `Shizuku` tool no longer prompts. Note that "Shizuku cannot be remembered" is not affected by this switch: under BUILD mode it is still confirmed one by one and cannot be remembered. `PhoneControl` is not affected by this switch and always follows the confirmation mode set on the "Phone Control" page. Safety interception under BUILD / PLAN modes is unaffected.

Before the switch is turned on, a confirmation dialog pops up, and its confirm button carries a **5-second countdown** that cannot be tapped until the countdown ends, to avoid accidental taps.

Only enable this when truly necessary

Once enabled, destructive commands like `rm` under AUTO mode have no fallback at all. Only turn it on when you fully understand the risk and genuinely need it.

## Allow All Tools with One Tap

The same "Safety protection" group also has an "Allow all tools with one tap" switch (off by default). When on, tool calls in all sessions (terminal, server, MCP, files, etc.) execute directly without asking you one by one; turn it off whenever you no longer need it — turning it off needs no confirmation.

-   Turning it on requires a mandatory confirmation dialog whose confirm button carries a **3-second countdown** and cannot be tapped until it ends.
-   **Still denied**: dangerous operations in PLAN mode remain denied; writes outside the skill [file write whitelist](#skill-file-write-whitelist) remain denied; `PhoneControl` still follows the confirmation policy on the "Phone Control" page and is unaffected by this switch.
-   **Still intercepted**: catastrophic deletions (`rm` on the root directory, critical system directories, the workspace root or the user home directory, etc.) remain blocked, and `Shizuku` still prompts every time and cannot be remembered. Only when "AUTO mode + Disable safety interception" both apply are these two also let through; neither applies under BUILD / PLAN.
-   All other tools are allowed by default, including file-writing tools (as long as the target path is inside the whitelist above). It does not change the session's current mode, and PLAN mode's read-only restriction is not bypassed.

::: danger Only enable when you fully trust the situation
Once on, the AI can call terminal, server, MCP and file-writing tools without asking you. Turn it on temporarily only when you know exactly what the AI will do and need unattended operation.
:::

## Skill File Write Whitelist

Enabled skills can declare paths the AI may write to via `file_whitelist` in the frontmatter of `SKILL.md`. The host takes the **union of all enabled skills' whitelists**: each entry is trimmed, trailing `/` removed, `~` expanded to the container home `/root`, and duplicates removed.

-   **Empty whitelist** (default): no restriction; writes follow the normal authorization flow (confirmation each time by default; file writes under AUTO also ask unless the whole tool is allowed).
-   **Non-empty whitelist**: for `writeFile`, `editFile`, and tools carrying the write-workspace capability with a `path` argument, the target path must equal an entry or lie under one; anything outside is denied, **in every mode without exception** (including AUTO and "Allow all tools with one tap"). Write tools without a `path` argument are not checked at this step.
-   The scope is a union rather than per-skill isolation: if one enabled skill broadens the range, other enabled skills share it too; to tighten it, review the `file_whitelist` of every enabled skill together.
-   The skill editor does not show this field, but saving writes it back unchanged; edit the `SKILL.md` text directly to set it.

Example:

```yaml
---
name: demo-skill
description: Only organize output inside the specified directories
file_whitelist: ["~/workspace/demo", "/root/workspace/shared/out"]
---
```

`~` expands to `/root`, so `~/workspace/demo` is equivalent to `/root/workspace/demo`: writing `/root/workspace/demo/report.md` passes, while writing `/root/workspace/other.md` is denied.

## Elevating High-Risk Commands

Outside PLAN mode, catastrophic operations such as `rm` on the root directory, critical system directories (`/etc`, `/usr`, etc.), the workspace root directory, or the user home directory are rejected outright by the built-in safety guard. If the AI judges that execution is truly necessary, it retries with `elevate: true` — instead of being rejected outright, a dialog asks you to **authorize once** (the dialog title is "High-risk operation elevation confirmation").

-   Available in both BUILD and AUTO modes; the cases where a dialog appears under AUTO are: catastrophic-deletion elevation confirmation, and `Shizuku` tool calls (`PhoneControl` follows its own settings).
-   Elevation applies only to that single call and does not create a remembered rule ("Always allow" is unavailable).
-   PLAN mode remains a hard block and is not affected by elevation.

## About "Deny" Rules

There is no "Deny" option in the authorization dialog (deny only affects a single call), so conversations themselves never produce a deny rule.

Entire-tool deny rules can be added from the **+** button on the "Authorization rules" group title; patterned deny rules (such as `Bash(rm -rf /)`) can still only be created by editing the configuration file by hand: project rules go in `<project root>/.aiverse/permissions.json`, and global rules go in `~/.aiverse/permissions.json`. After you save a manual edit, the app detects it and refreshes the page within a few seconds, and the rules take effect immediately.

Configuration file format:

json

```
{
  "permissions": {
    "allow": ["Bash(git pull)", "writeFile"],
    "deny": ["Bash(rm -rf /)"]
  }
}
```

Global deny takes priority over project allow

A rule in `deny` overrides a same-named rule in `allow`. For example, if `Bash(rm -rf /)` is denied globally, no project can allow that command. For extra safety, you can add rules to the global `deny`.
