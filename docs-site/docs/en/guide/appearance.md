---
description: "AiVerse Docs — Appearance and Language: On the \"Settings\" page, tap \"Appearance\" to configure theme packs, theme, bubbles, background, fonts and UI options, code display, file tree display, input bar, and theme pack export/import. Changes take effect immediately."
---

# Appearance and Language

On the "Settings" page, tap "Appearance" to enter the appearance settings page: General (theme, chat bubbles, background image) comes first, followed by a "Theme packs" entry button under Customization, then Fonts and UI (chat / input / code font size, UI scale, interface density, corner radius, UI font), Code display, Files, input box quick bar, theme pack export/import, and Restore Defaults. Changes take effect immediately and are remembered. The "Theme packs" button opens a separate page with the current appearance preview first and the theme pack and per-slot selectors below. The Language entry is a separate row on the Settings home page, not inside Appearance.

**New conversation entries** are not inside Appearance either: they live on the Settings home page under General Settings — see [New Conversation Entries](#new-conversation-entries).

## Plugin Theme Packs

After installing and enabling a pure-resource theme pack plugin with `themes` in **Settings → Plugins**, open **Settings → Appearance → Customization → Theme packs** to choose its colors, icons, terminal colors, editor colors or background on the dedicated page. The page shows the current appearance preview first, then the theme pack and per-slot dropdowns. Enabling the plugin does not change the current appearance automatically; theme resources stay on the device and need no network, SSH or container.

- **Switch the whole set**: tap the first **Theme pack** dropdown and choose a theme pack. The parts it provides take effect immediately; parts it does not provide stay as they are. The first row shows the theme pack name when all five slots use the same pack, **Custom** when sources are mixed or a built-in source is used, and **Default** when everything uses the default built-in appearance.
- **Switch one slot at a time**: each of the five slots has its own dropdown so its source can be changed independently:
  - **App colors**: choose a built-in color scheme, Dynamic color (Android 12+), or the App colors from a theme pack. Choosing a theme pack's App colors turns Dynamic color off; choosing a built-in scheme returns this slot to built-in.
  - **Icons**: choose **Built-in icons** or the icons and icon role colors from a theme pack. A theme pack can override fine-grained icon positions or use `glyphs` to batch-override matching Feather graphics, with `*` as a fallback; it only overrides icons wired into the host, and icons it omits plus brand and warning icons stay built-in. Image-only entries keep their original colors unless `lightColor` / `darkColor` are set.
  - **Terminal colors**: choose a built-in terminal preset or a terminal palette from a theme pack; choosing a built-in preset leaves the theme pack for this slot.
  - **Editor colors**: choose **Built-in (editor settings)** or an editor palette from a theme pack; when a theme pack only provides a light or dark side, the other side falls back to the built-in preset.
  - **Background**: choose **No background**, the saved **Custom background**, or a theme pack background. A theme pack background uses the opacity declared in the pack and is displayed with fill-and-crop, without applying the personal background mask strength; Global display is on by default, so the sidebar and settings pages also show it as a watermark.
- **Current appearance preview**: at the top of the Theme packs page, the live preview shows the active App palette, common home icons, terminal palette, editor palette (when the editor colors come from a theme pack), and a thumbnail when a background is visible, making mixed setups easy to check.
- **Restore defaults**: tapping **Restore Defaults** at the bottom of the Appearance page clears all theme pack slot selections, restores the default HyperOS color scheme, built-in icons, Follow app terminal colors, built-in editor colors and no background, turns off Dynamic color, and hides the personal background currently in use. It also resets the typography and display settings on the Appearance page: chat / input / code block font sizes, UI scale, UI density, UI font, code display (wrap / auto-fold / line numbers), both bubble opacities, chat panel opacity, and file tree display (file name display / hidden files / indent density / muted coloring). Your light/dark mode, bubble styles, corner radius, input quick bar, new chat entries, installed theme packs and saved personal background image are kept; pick the personal background again in the **Background** slot if needed.
- **Plugin lifecycle**: disabling or uninstalling a theme pack only removes selections that came from that pack and leaves other sources untouched. When a theme pack is updated, appearance parts it still provides stay selected at the new version, and parts it no longer provides are removed automatically.

## Appearance Theme

The panel that pops up from "Appearance → Theme" has four sections: light/dark mode, color scheme, Material You color extraction, and colored icons. Choosing doesn't automatically close the panel, making it easy to compare several color schemes in a row.

### Light/Dark Mode

Three choices: follow system, fixed dark, fixed light.

### Color Scheme

Six presets, each with light and dark modes configured:

-   **HyperOS (default)**: the default color scheme, picking colors in the HyperOS style.
-   **HyperOS Glass** (**since 1.0.3**): keeps the HyperOS colors but makes surfaces like cards and pop-up layers a semi-transparent frosted glass texture; on Android 12+, standalone pop-up layers add real background blur for a richer look. The settings top bar uses the same glass base: when a background image is set, the bar draws that image once more behind itself and blurs it, then lays a translucent tint, a top highlight and a hairline on top; with no background image it keeps only the translucent tint. The blur exists only in the glass preset on Android 12+ and costs nothing in other themes.
-   **Blue**: blue tones.
-   **Coffee**: warm terracotta + an off-white paper-feel base.
-   **Graphite**: neutral cool gray with the least color interference.
-   **Forest**: low-saturation green.

The outer ring of a color swatch is that theme's page background and the inner ring is the primary color; the preview follows the current light/dark mode.

Git swimlane colors, log level colors, and the red/green of diff additions/deletions are functional indicators and don't change with the theme, avoiding the same meaning having inconsistent colors across themes. The code editor's syntax highlighting and the terminal color scheme are separate settings of their own.

### Material You Color Extraction

When enabled, colors are extracted from the system wallpaper and the color scheme selected above no longer applies (the swatches turn gray). Off by default.

Requires Android 12 or above; on lower versions the switch is unavailable and the description says so directly. The wallpaper palette is generated by the system, and results vary a lot between phone manufacturers; if you're unhappy with the effect, just turn it off.

### Colored Icons

Settings page icons pick their color by icon name by default (each icon type has a fixed color that doesn't drift with theme presets); when turned off, icons become a uniform gray-white.

## Chat Bubble Style

"Appearance → Chat bubbles" sets the bubble style for **user messages** and **AI replies** separately (**since 1.0.0** they're split into independent configs that don't affect each other). The selection screen shows the send and receive sides side by side for easy comparison. Both sides include: Classic white outline, Soft shadow, Minimal pure white, Dark night, Comic, Fresh green, Heartfelt moment, and Theme color; **the AI reply side additionally has "No bubble"** (**since 1.0.0**, which removes the bubble container so AI replies are laid directly on the page). Choosing either side takes effect immediately and is remembered; the default is Classic white outline.

**Bubble transparency** (**since 1.0.3**): user bubbles and AI bubbles each have their own slider, adjustable from 10% to 100%, defaulting to 100% (fully opaque). While dragging, a preview stays below, rendering live according to the currently selected style and transparency, and only commits on release. Bubble transparency is exported / imported together with the theme pack.

**Chat panel opacity**: the input box, floating panels, and bubble materials share this coefficient, adjustable from 10% to 100%, defaulting to 100%. At 100% it looks identical to before; lowering it makes them fade proportionally to reveal the background image while keeping text and outlines clear. The top bar and scroll fade protection don't use this coefficient — the top bar no longer paints a surface, and the top/bottom content fade protection always runs at full strength regardless of this slider. Permission confirmation, plan approval, follow-up, and goal panels keep a 35% readability floor. This setting is independent of bubble transparency and is exported / imported with backups.

## Fonts

The **Fonts** group on the Appearance page provides four controls, with live preview while dragging and saving on release:

-   **Chat font size**: 16sp by default, adjustable from 12 to 22sp.
-   **Input box font size**: 16sp by default, adjustable from 12 to 22sp.
-   **Code block font size**: 13sp by default, adjustable from 10 to 22sp, independent of chat bubble text.
-   **UI scale**: scales interface text as a whole, 100% by default, adjustable from 85% to 130%; it only scales font size, not spacing or component sizes.

### UI Font

Tap **UI font** to open the font picker. It uses **System default** by default; tap **Import font** at the bottom to pick a local `ttf` / `otf` / `ttc` file (up to 20 MB each). An imported font is copied into the app's private directory and applied to the whole app interface right away. Tap any row to switch; the delete button on the right removes an imported font. Deleting the active font, or losing a font file, falls back to the system default automatically. Unsupported formats, oversized files, or corrupt files show an import-failed toast.

## Input Box Quick Bar

"Appearance → Input box quick bar" controls showing and hiding each button on the quick bar above the input box (**Mode switch is always kept** and isn't in this list). The button order matches the settings page:

-   **Switch model quick button**
-   **Thinking intensity quick button**
-   **Web search toggle**
-   **Switch folder quick button**
-   **MCP quick button**
-   **Optimize input quick button** (**since 1.0.3**, see below)
-   **Plus quick button** (**since 1.0.3**, the attachment upload entry)

**By default four are enabled — switch model, thinking intensity, web search, and switch folder**; MCP and optimize input are off by default, and plus is on by default. Adjust them as you like. Changes sync to the chat page immediately.

A single tap on the "Optimize input" button hands the content already written in the input box to the model to polish and fills it back (tapping does nothing when the input box is empty); long-pressing the button enters the "Optimize input dedicated model" setting (following the current chat model by default), see [Default Models](https://www.aivapp.cn/en/guide/default-models). Once the polished text is filled back, the button turns into a ↺ restore state in place: a single tap restores the text from before polishing, and a long press pops up "Restore original / Continue optimizing"; the restore state disappears once the message is sent.

-   **Sort by usage frequency** (**since 1.0.0**): enabled buttons are arranged from most to least frequently used, so commonly used buttons come first.
-   **Overflow containment** (**since 1.0.0**): buttons that don't fit are tucked into the "···" menu on the right; tap to expand and view.
-   **Two-row layout** (**since 1.0.5**): the first row is the input box and the second row is the tool bar — the current mode shows its name only (tap to pop the mode menu up and pick from auto/build/plan/expert), followed by a thin vertical divider, then the model, workspace, MCP, thinking and other quick entries to its right.
-   **Send button color** (**since 1.0.5**): the sendable state uses the brand color; running is red (stop), queued messages are orange; in auto mode the mode name stays red, which is the safety-hint semantics.

## Interface Density

The **Interface density** row in the Fonts group on the Appearance page switches between three levels (**since 1.0.3**), controlling the scaling of overall spacing, corner radius, and component heights (it doesn't affect font size, which has its own independent slider):

-   **Compact**: scale 0.85, more content per screen.
-   **Standard** (default): scale 1.0, exactly matching the look of the old version.
-   **Comfortable**: scale 1.2, larger and looser spacing.

The density level applies to core areas like the input box, bottom tabs, list rows, and Markdown body, and changes take effect immediately.

## Corner Radius

The **Corner radius** row in the Fonts group on the Appearance page offers three styles (**since 1.0.3**) that apply to five component types at once: cards, buttons, input fields, bubbles, and images.

| Level | Card | Button | Input | Bubble | Image |
| --- | --- | --- | --- | --- | --- |
| Compact | 6dp | 4dp | 6dp | 6dp | 6dp |
| Standard (default) | 12dp | 10dp | 12dp | 10dp | 12dp |
| Comfortable | 18dp | 14dp | 18dp | 16dp | 18dp |

Fine-grained per-component radii can be overridden at runtime by appearance plugins. Corner radius is **not** included in Theme Pack Export, but it is included in full backups.

## Code Display

The **Code display** group on the Appearance page (**since 1.0.3**) controls how code blocks appear in chat (code block font size is adjusted separately in the Fonts group):

-   **Word wrap**: when enabled, long lines don't scroll horizontally and wrap automatically.
-   **Auto-collapse code blocks**: when enabled, code blocks longer than 12 lines show only the first 12 lines; tap "Expand" at the end to show everything.
-   **Show line numbers**: when enabled, line numbers appear on the left of code blocks.

The code font size and the three toggles are all exported / imported with the theme pack.

## Files

The **Files** group on the Appearance page controls the sidebar file tree; changes take effect immediately:

-   **File name display**: **single-line horizontal scroll** (default — no wrapping or truncation, the whole tree shares one horizontal scroll) / **up to two lines** (long names wrap onto a second line) / **single-line ellipsis** (long names end with `…`).
-   **Show hidden files** (on by default): show `.gitignore`, dotfiles, and other hidden entries.
-   **Indent density**: **Compact** (10dp per level) or **Standard** (16dp per level, default).
-   **Muted coloring** (on by default): dim `.gitignore`, hidden files, and ignored entries with color; turn it off to use the normal text color.

## New Conversation Entries

When you start a new blank conversation, a row of clickable **quick entry cards** appears below the welcome message (**since 1.0.3**), for example to open the terminal, view Git changes, or fill a frequently used prompt into the input box in one tap. Four entries are preset by default: Open terminal, View Git changes, Write code for me, and Troubleshoot errors. Each card has the same height and wraps its icon in a rounded tray with a faint brand-colored backing (**since 1.0.5**), with the title and the subtitle each on one line.

In **Settings → New conversation entries** (under General Settings on the Settings home page) you can add, remove, reorder, enable/disable, and customize icons, **up to 6**:

-   Five actions are supported: open terminal, view Git changes, fill a prompt into the input box, open browser, and open conversation history.
-   Icons support vector icons, text, or images.
-   Deleting a single entry and restoring presets both require a second confirmation; restoring presets rebuilds the default four entries and removes any added or modified entries.

## Custom Background Image

**Appearance → Background image** manages two images:

-   **Chat background**: pick one from the system gallery; when Global display is off it sits under the chat page only, and the mask strength controls readability.
-   **Global display**: the same sheet adds a "Global display" switch, on by default. When a background image is set (including theme pack backgrounds), the image is overlaid as a low-opacity watermark across the whole app, covering the sidebar and settings pages; cards and the sidebar keep their opaque backgrounds so text never overlaps. When off, the image appears only on the chat page (and on settings pages when enabled separately below).
-   **Settings background** (**since 1.0.7**): the lower half of the same sheet has a "Show background in settings" switch, off by default so existing users keep their current look. Once on, every settings page is filled with the image, which shows around cards and in page margins; only cards in the glass theme become translucent, while other themes keep solid cards. When global display is on, settings pages are already covered by the global watermark, so this switch is not needed.
-   **Settings-only image** (**since 1.0.7**): import a second image used only by settings pages; the two files are stored separately and never overwrite each other. Without one, settings pages reuse the chat image.
-   **Display mode** (**since 1.0.3**): fill and crop (default), fit entirely, or bottom portrait with a clean top area.
-   **Portrait height** (only for bottom portrait, **since 1.0.3**): 20% to 80% of the screen, 45% by default.
-   **Mask strength**: the slider reads 0%–100% and maps to 0%–85% opacity so text stays readable; 35% by default and applied live. Settings pages share the same mask.
-   **Remove**: each image has its own remove button and only clears that one.

Background files live in the app's private directory and are **not exported with backups**, so a new device needs them set again.

## Theme Pack Export and Import

"Appearance → Export Theme Package / Import Theme Package" (**since 1.0.3**) bundles the whole set of appearance settings for export, or imports from a file to apply in one tap:

-   **Export theme pack**: bundles the current appearance settings as JSON to share or back up.
-   **Import theme pack**: reads JSON from a file and applies it in one tap; if applying fails it shows "The theme pack may be invalid".

It covers light/dark mode, color scheme, Material You color extraction, colored icons, both sides' bubble styles, chat / input / code font sizes, UI scale, the UI font path, interface density, code display (wrap / collapse / line numbers), and both sides' bubble transparency. It **does not include** the custom background image, corner radius, chat panel opacity, file tree display, input box quick bar, or new conversation entries (those go through full backups). The theme pack only stores the current UI font path and does not bundle the font file; on another device, if that font is missing, the UI falls back to system default until you import and select the font again.

## Transition Motion

**Since 1.0.6**, page switches, sidebar opening, group expand/collapse and the full-screen image/video/PDF viewers share one set of durations and easings instead of each screen hard-coding its own numbers:

-   **Page switches**: the page slides 260ms while the new page fades in over 200ms (60ms delay), and the old page fades out within 90ms; the easing starts fast and settles slowly, so the push direction is clear.
-   **Sidebar**: on phones, tapping Settings/Favorites in the sidebar first lets the drawer close, then starts the page transition, so the two animations no longer fight over the same frame; the tablet sidebar is permanent and switches directly.
-   **Expand/collapse**: the same kind of fold (input-bar expansion, top usage popup, permission groups, etc.) consistently uses 220ms height growth + 200ms fade-in when opening, and 200ms shrink + 140ms fade-out when closing, with the arrow rotation and content in sync; session/plugin groups fade and shift their rows in instead of hard-cutting.
-   **Full-screen viewers**: images, sketches, videos and PDFs open with a slight scale-up and fade-in, and close with a fade-out and slight scale-down; the dialog **only really closes after the exit animation finishes**, so pressing back no longer makes it vanish abruptly.

When the system "Remove animations" accessibility setting is on, these transitions shorten or skip automatically.
## Language

You can follow the system language or directly specify one of the supported languages.

## Terminal Appearance

The terminal's color theme, font, font size, and cursor style are a separate set of settings; see [Terminal](https://www.aivapp.cn/en/guide/terminal#appearance-settings).
