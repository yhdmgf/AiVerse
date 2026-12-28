---
description: "Theme pack plugins (contributes.themes): manifest declaration, ThemePackSpec schemaVersion 1 fields, limits, slots and selection rules."
---

# Theme Pack Plugins

A plugin can contribute theme packs: the host loads JSON specs from the manifest, validates the theme JSON and asset files, and offers per-slot selection in Settings. Selections are stored in the host's unified `ThemePackSelection` store.

## Manifest declaration

```json
{
  "contributes": {
    "themes": [
      { "id": "midnight", "file": "themes/midnight.json" }
    ]
  }
}
```

- `themes` is an array of references, **1–8** items. Each item allows only `id` (local id regex `^[A-Za-z][A-Za-z0-9_-]{0,63}$`, unique in the array) and `file` (safe relative path inside the package, ending in `.json`); unknown keys fail with `UNSUPPORTED_FIELD`, duplicate ids fail with `DUPLICATE_ID`.
- A non-empty `contributes.themes` requires a **theme-only plugin**: `themes` needs no `runtime`, and the manifest cannot also declare `runtime`, top-level `configPage` / `contributes.configPage`, or any other `contributes` entry (`tools`, `hooks`, `uiEntries`, `workflows`, `sessions`, `styleTokens`, etc.; reported as `FIELD_INVALID` / `UNSUPPORTED_CONTRIBUTION`). The host exposes the id as `<pluginId>:<localId>`.
- Themes are available since `pluginApi 1.1.0`; older hosts reject the contribution as unknown, so declare `"engines": { "pluginApi": "^1.1.0" }`.
- Each theme file is ≤ **128 KiB**. Parse errors, missing assets or validation failures make install/reload fail with `CONTENT_INVALID`.

## Theme JSON (schemaVersion 1)

Top-level keys allowed: `schemaVersion`, `name`, `app`, `icons`, `glyphs`, `iconColors`, `terminal`, `editor`, `background` (unknown keys fail strict kotlinx parsing).

```json
{
  "schemaVersion": 1,
  "name": "Midnight",
  "app": {
    "light": { "primary": "#6750A4", "secondary": "#625B71", "tertiary": "#7D5260", "background": "#FFFBFE", "surface": "#FFFBFE", "surfaceVariant": "#E7E0EC", "onSurface": "#1C1B1F", "onSurfaceVariant": "#49454F", "outline": "#79747E", "outlineVariant": "#CAC4D0" },
    "dark": { "primary": "#D0BCFF", "secondary": "#CCC2DC", "tertiary": "#EFB8C8", "background": "#1C1B1F", "surface": "#1C1B1F", "surfaceVariant": "#49454F", "onSurface": "#E6E1E5", "onSurfaceVariant": "#CAC4D0", "outline": "#938F99", "outlineVariant": "#49454F" }
  },
  "terminal": {
    "background": "#111318", "foreground": "#E6E1E5", "cursor": "#D0BCFF",
    "ansi": ["#1C1B1F", "#F2B8B5", "#A5D6A7", "#FFE082", "#90CAF9", "#CE93D8", "#80DEEA", "#E6E1E5", "#49454F", "#FF8A80", "#C5E1A5", "#FFF59D", "#BBDEFB", "#E1BEE7", "#B2EBF2", "#FFFFFF"]
  },
  "editor": {
    "light": { "background": "#FFFFFF", "foreground": "#1C1B1F", "comment": "#6E7781", "string": "#0A3069", "keyword": "#CF222E", "number": "#0550AE", "function": "#8250DF", "type": "#953800", "variable": "#1C1B1F", "constant": "#0550AE", "operator": "#1C1B1F", "selection": "#B3D7FF" },
    "dark": { "background": "#1C1B1F", "foreground": "#E6E1E5", "comment": "#8B949E", "string": "#A5D6FF", "keyword": "#FF7B72", "number": "#79C0FF", "function": "#D2A8FF", "type": "#FFA657", "variable": "#E6E1E5", "constant": "#79C0FF", "operator": "#E6E1E5" }
  },
  "icons": {
    "chat.menu": { "file": "assets/chat.png", "lightColor": "#1C1B1F", "darkColor": "#E6E1E5" }
  },
  "glyphs": {
    "search": { "file": "assets/search.png" }
  },
  "iconColors": {
    "light": { "normal": "#1C1B1F", "muted": "#79747E", "selected": "#6750A4" },
    "dark": { "normal": "#E6E1E5", "muted": "#938F99", "selected": "#D0BCFF" }
  },
  "background": { "file": "assets/bg.webp", "opacity": 0.15 }
}
```

Field rules:

| Field | Required | Rules |
|---|---|---|
| `schemaVersion` | yes | Must be `1` |
| `name` | yes | 1–80 characters, no ISO control characters |
| `app` | no | `{ light, dark }`, each with 10 `#RRGGBB` seed colors: `primary`, `secondary`, `tertiary`, `background`, `surface`, `surfaceVariant`, `onSurface`, `onSurfaceVariant`, `outline`, `outlineVariant`; `light.background` luminance must be ≥ 0.5 and `dark.background` < 0.5 |
| `icons` | no | Up to 256 entries; key matches `^[a-z][a-zA-Z0-9]*(\.[a-z][a-zA-Z0-9]*)+$` (at least one dot, e.g. `chat.menu`) and ≤ 80 chars; each has `file?` (.png/.webp ≤ 256 KiB, max edge ≤ 256 px, must include an alpha channel), `lightColor?`, `darkColor?`, at least one; colors are `#RRGGBB` |
| `glyphs` | no | Up to 256 entries; keys are Feather graphic names (e.g. `search`, `trash-2`; case, underscore, space and hyphen insensitive; normalized to lowercase kebab-case with `-` inserted before capitals and digits, e.g. `Trash2` → `trash-2`) or the `*` fallback, normalized length ≤ 80; each has `file?` (.png/.webp ≤ 256 KiB, max edge ≤ 256 px, must include an alpha channel), `lightColor?`, `darkColor?`, at least one; colors are `#RRGGBB`; unknown names or keys that collide after normalization fail validation |
| `iconColors` | no | `{ light?, dark? }`, each may set `normal`, `muted`, `selected` as `#RRGGBB`; the two groups cannot both be empty |
| `terminal` | no | `{ background, foreground, cursor, ansi[16] }`, all `#RRGGBB`; `ansi` must have exactly 16 colors |
| `editor` | no | `{ light?, dark? }`, at least one; each requires `background`, `foreground`, `comment`, `string`, `keyword`, `number`, `function`, `type`, `variable`, `constant`, `operator`, optional `selection`; `light.background` luminance ≥ 0.5, `dark.background` < 0.5 |
| `background` | no | `{ file, opacity? }`; image .png/.webp/.jpg/.jpeg ≤ 4 MiB, max edge ≤ 8192 px and total pixels ≤ 24 million; `opacity` 0–0.2, default 0.15 |

- At least one appearance part must be present (`app` / `icons` / `glyphs` / `iconColors` / `terminal` / `editor` / `background`), otherwise `CONTAINS_INVALID` (`theme: no appearance data`).
- Entries in `icons` / `glyphs` with only `file` keep the image's original colors; `lightColor` / `darkColor` tint the icon for the current light or dark mode, and a bitmap keeps its original colors when the current mode has no color configured. This suits monochrome mask icons.
- Icons resolve in this order: `icons` slot key (fine-grained, only wired position keys listed by the host) → `glyphs` graphic name (coarse-grained, shared by every use of the same built-in Feather graphic) → `glyphs["*"]` (fallback for unlisted Feather graphics) → `iconColors` role color when called with a slot key → built-in icon. `iconColors` never tints theme bitmaps; unmatched built-in, brand and warning icons stay built-in.
- Asset paths: length 1–200, at most 8 segments, no backslash/control characters, no empty segment/`.`/`..`, and must resolve inside the theme file's plugin directory; files must exist and be non-empty.
- Colors are always `#RRGGBB` (6 hex digits). The `app` and `editor` background luminance checks let the host classify light/dark.

## Slots and selection

Slot enum `ThemePackSlot`: `APP` (app accent palette), `ICONS` (icon overrides and icon colors), `TERMINAL` (terminal palette), `EDITOR` (editor palette), `BACKGROUND` (background image) — `icons`, `glyphs` and `iconColors` together provide the `ICONS` slot.

- Only themes from **enabled** plugins appear in the list (sorted by `spec.name`). Disabling, uninstalling or updating invalidates old selections whose `revision` no longer matches.
- The **Settings → Appearance → Customization → Theme packs** page supports **independent per-slot selection**; a plugin may supply only some slots. A theme pack's plugin detail switch applies all slots it supplies.
- After selection the host copies the theme JSON and assets into a prepared directory and records `installRevision`; active terminal/editor palettes and background image (including opacity) come from the current slot selection and plugin generation.
- The SDK has no host method to select a theme pack; users enable and choose themes in Settings.
- Theme loading does no runtime process call, so `contributes.themes` needs no `runtime`; themes are an exclusive contribution and cannot share a manifest with process-backed or other contributions — a pure theme plugin declares only `contributes.themes`.
- Appearance UI and priority details: [Appearance Settings](/en/guide/appearance).
