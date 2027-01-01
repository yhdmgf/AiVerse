---
description: "AiVerse Docs — About and Updates: The card at the top shows the app icon, app name, and a one-line description; the \"Version\" row below it shows the curre…"
---

# About and Updates

"Settings → About" shows app information and is also the entry point for checking updates.

## Version and Checking for Updates

The card at the top shows the app icon, app name, and a one-line description; the "Version" row below it shows the current version number. Official and Debug builds support update checks; the Beta build does not show Update settings and tapping the version row does not check for updates either.

**Tap the version row to check for updates manually**: depending on the mirror source and update channel in Update settings, it queries three sources in order, waiting up to 6 seconds for each (at most 18 seconds if all three fail) — with "Prefer direct GitHub" selected (default) it queries the GitHub release list, the GitCode raw update feed, then `https://dl.aivapp.cn`; with "Prefer mirror source" selected it queries the GitCode raw update feed, `https://dl.aivapp.cn`, then the GitHub release list; if a source times out, fails, or cannot be parsed, it immediately switches to the next one, and only reports an error when all three fail. The GitCode raw update feed and the dl mirror serve the same manifests: the stable channel reads `stable.json` (latest stable release only), and the latest/preview channel reads `rc.json` (latest release only: the latest stable release when stable is newest, otherwise the latest RC release), at `https://raw.gitcode.com/aiverse/aiverse-update/raw/main/stable.json` / `https://raw.gitcode.com/aiverse/aiverse-update/raw/main/rc.json` and `https://dl.aivapp.cn/stable.json` / `https://dl.aivapp.cn/rc.json`; when switching to GitHub, the list is filtered by the update channel you selected. A valid feed array is trusted even if it contains only one entry, so the app stops there without trying the remaining sources. When a new version is found, a dialog pops up saying "New version found" and lists **the complete changelog from your current version to the latest version**; tapping "Download and install" downloads the package matching your device's architecture inside the app (trying the JSON `mirror_download_url` mirror first, then the app's built-in GitCode mirror, then the official GitHub link, switching only on failure or timeout), and once verified it directly launches the system installer — the first time you need to allow the app to "install unknown apps"; after granting, return to the app and tap "Install" once more. The package is already downloaded and won't be downloaded again.

Closing the dialog during the download won't interrupt it; tapping the "Version" row again returns to the progress screen. If the download fails, the dialog explains the reason, and you can tap "Retry" or switch to "Download in browser" to fetch the package yourself from the Release page.

If you're already on the latest version, it shows "Already the latest version"; a network failure shows "Check failed" along with the error message.

If it says **the package signature doesn't match the current app**, the package isn't signed by the current app (for example, a version installed from another channel), so you can only handle it manually via "Download in browser"; the in-app update won't install over it.

## Automatic Update Checks

"Automatic update checks", "Update channel", and "Mirror source" now live under the "Update settings" row on the About page, collapsed by default; tap once to expand.

Enabled by default in release builds and disabled by default in beta and debug builds (you can turn it on manually in "Settings → About"). Once enabled, every time you open the app and reach the home page, it checks asynchronously in the background — **once per launch, with no interval throttling**. When a new version is found, the update dialog pops up automatically; on network failure it fails silently without bothering you.

After turning it off, it no longer checks automatically, but tapping the version row manually still works.

## Update Channel

"Stable" by default:

-   **Stable**: only checks official releases and filters out RC previews.
-   **Preview**: checks both official releases and preview (RC) updates.

Switch to Preview if you want to try new features early; stay on Stable if you prefer stability.

Whichever channel you choose, what gets downloaded is the package for the version shown in the dialog itself: if the Preview channel detects an RC preview, you get that RC's package, not an older stable one; when you tap "Download in browser" it also jumps straight to the corresponding Release page by that version's tag.

## Mirror Source

Defaults to "Prefer direct GitHub", including for existing users who never changed it after upgrading. With that option, update checks try GitHub, the GitCode raw update feed, then `https://dl.aivapp.cn`; with "Prefer mirror source", they try the GitCode raw update feed, `https://dl.aivapp.cn`, then GitHub. Choosing direct GitHub does not disable the mirrors — it only moves both mirrors behind GitHub as ordered fallbacks. Each of the three sources uses a **6-second** timeout, so all three failing takes at most 18 seconds; a timeout or error on one source immediately switches to the next instead of waiting out the full 18 seconds. Tapping the "Mirror source" row opens a bottom-sheet single-choice list, the same interaction as "Update Channel".

## Update Package Download URL

The in-app update package download tries the following addresses in order, switching only on failure or timeout:

1.  **JSON `mirror_download_url`**: used first when provided by the update JSON.
2.  **Built-in GitCode mirror**: replaces the GitHub asset prefix with `https://gitcode.com/aiverse/aiverse` using the same path.
3.  **Official `browser_download_url`**: GitHub Releases `https://github.com/yhdmgf/AiVerse/releases`.

Whether the manifest comes from our update feed or falls back to the GitHub API, the app derives the built-in GitCode mirror from each GitHub asset URL as the second candidate. Each address gets at most **120 seconds**: if it hasn't completed within 120 seconds, or fails (network error, or a mismatched file size or sha256), it automatically switches to the next address; the download is reported as failed only when all addresses fail, and you can tap "Retry" or use "Download in browser".

The "Download mirror source" setting on the settings page is only for configuring a custom acceleration prefix (with presets for the gh-proxy CDN, preferred nodes, and direct GitHub, supporting the `{url}` placeholder syntax — fill it in and tap "Save"). It is separate from the in-app update package download: updates always use the JSON mirror, built-in GitCode mirror and official GitHub URL in order and are unaffected by it, while the plugin store's "Download mirror" setting uses `https://v6.gh-proxy.org/` by default and falls back to direct access on failure, and can be changed to a custom address or left blank to restore the default.

## Other Entries

The "Help & About" group of the main Settings menu also holds **User Guide** (opens this site) and **Re-run onboarding** (restarts the spotlight-style onboarding walkthrough, not the first-launch wizard, see "Onboarding" below). The About page itself contains:

-   **GitHub repository**: opens the source repository in the system browser.
-   **Feedback**: jumps to GitHub to create a new issue, making it easy to report bugs or suggest features.
-   **Open source license**: this project uses GPL-3.0; tap to open the full LICENSE file.
-   **Terms of Service**: opens the [Terms of Service](https://www.aivapp.cn/terms) in the system browser to learn about usage rules, AI and operation risks, third-party fees, and open source rights.
-   **Privacy Policy**: opens the [Privacy Policy](https://www.aivapp.cn/privacy) in the system browser to learn how data storage, network transmission, logs, and backups are handled.

## Contributors

When contributor data is available, the bottom of "Settings → About" has a **Contribute** row ("Contribute on GitHub") that opens the repository's contribution page. It sits above the contributor wall and is always visible, so the one-tap call to action doesn't require expanding anything.

Below it is the **Contributor Wall** row, collapsed by default like the update settings above. Tap it to expand a wall of contributor avatars:

-   **Drag** to pan around the wall and **pinch** to zoom in or out, so a large number of contributors stays browsable.
-   **Tap an avatar** to open a detail card with the contributor's name and handle, how many **commits** they have, a one-line summary of what they contributed (or a general thanks when there's no specific note), and chips for the areas they contributed to — app, build, docs, feedback, terminal, plugins, git, editor, UI, or core. If the contributor has a linked GitHub account, a **View on GitHub** button opens their profile.

The wall loads a snapshot bundled with the app first, so it isn't blank on open, and then quietly refreshes in the background while you're looking at it — new contributors appear without reinstalling or clearing data. The list only ever grows: someone credited once stays on the wall, including contributors with no commits to their name (for example people who filed issues or gave feedback).

## First-Launch Wizard

On first install (or if the wizard was not finished), the app opens a **full-screen launch wizard**; nothing of the main UI is rendered behind it. It has 4 pages (5 on Beta builds), with step dots at the top, "Exit / Back" at bottom left and "Agree and continue / Next / Get started" at bottom right. Middle pages cannot be skipped, only stepped back:

1.  **Agreement**: contains two blue links, "Terms of Service" and "Privacy Policy", each opening the full text in the system browser. Returning to the app, tap "Agree and continue" to save your acceptance and move on; tapping "Exit" on this first page quits the app. After agreeing you can still read both documents under "Settings → About".
2.  **System permissions**: notifications, background running / auto-start, storage, install apps, overlay and more — all optional; you can continue without granting any, and adjust them later under "Settings → App permissions".
3.  **Appearance**: choose the theme mode (follow system / light / dark), theme color and the bubble styles for user messages and AI replies. Changes take effect immediately and can be edited later under "Settings → Appearance".
4.  **Import data from the release version** (Beta builds only): when the release version is installed, import session history, app settings, skills & memory, and MCP servers; you can continue if it is not detected. Manual import/export is always available under "Settings → Backup".
5.  **Star the project**: optionally open GitHub to star the repository; it does not affect usage — tap "Get started" to finish.

After the wizard finishes, a prompt asks "Want to go through onboarding now?": choose "Start onboarding" to begin right away, or "Not now, just start" to enter the main UI; you can restart it later under "Settings → Help & About → Re-run onboarding".

## Onboarding

Onboarding is a step-by-step spotlight walkthrough with 13 steps covering the whole getting-started path:

1.  Set up the container environment (open the terminal)
2.  Return from the terminal to the main UI (with a confirmation if the environment is still installing)
3.  Open the sidebar
4.  Enter Settings
5.  Open AI Vendors
6.  Add a vendor
7.  Fill in the configuration
8.  Fetch models
9.  Add the fetched models
10. Open the model panel
11. Choose a session model
12. Learn about AUTO mode
13. Start chatting (send the first message)

"Settings → Help & About → Re-run onboarding" resets the onboarding progress and starts again from step 1; it does not re-run the agreement, permissions or appearance wizard.
