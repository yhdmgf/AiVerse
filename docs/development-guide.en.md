# AiVerse Development Guide (From Zero)

[中文](development-guide.md) · [English](development-guide.en.md)

This document answers one question: **what every piece of the AiVerse repository actually does** on the way from an empty machine to building, opening a PR and cutting a release — the build configuration, signing, repository Secrets, every workflow under `.github/workflows/`, and how they connect.

If this is your first time in the repository, read the [Contributing Guide](../CONTRIBUTING.md) first, then use section 2 below to get the project running. Day-to-day code changes and PRs need neither signing keys nor repository Secrets; sections 5 and 6 are for building signed packages locally or maintaining releases, Nightly and mirror sync.

For code architecture, layering rules and the change workflow, see [CLAUDE.md](../CLAUDE.md) at the repository root; this guide does not repeat them.

---

## Contents

- [1. Tech stack and toolchain](#1-tech-stack-and-toolchain)
- [2. Getting the project to run](#2-getting-the-project-to-run)
- [3. Build types and outputs](#3-build-types-and-outputs)
- [4. Where the version number comes from](#4-where-the-version-number-comes-from)
- [5. Signing: local and CI](#5-signing-local-and-ci)
- [6. Repository Secrets](#6-repository-secrets)
- [7. Workflows at a glance](#7-workflows-at-a-glance)
- [8. Workflows in detail](#8-workflows-in-detail)
- [9. The data branch](#9-the-data-branch)
- [10. Release process](#10-release-process)
- [11. Notes for fork contributors](#11-notes-for-fork-contributors)
- [12. Common scripts](#12-common-scripts)

---

## 1. Tech stack and toolchain

| Item | Requirement |
|---|---|
| Language / UI | Kotlin, Jetpack Compose, Hilt, Coroutines/Flow, Room |
| JDK | **17** (Temurin), same in CI and locally |
| Android SDK | compileSdk **36** |
| NDK | **27.0.12077973** (`ndkVersion` in `app/build.gradle.kts`; CI installs it if missing) |
| Gradle | **8.14**, always through the bundled `gradlew`, never a system-wide Gradle |
| AGP | 8.9.3 |
| Node.js | Only for plugin work (`scripts/check-*.mjs`, `npm run build` in `plugins/sdk`) |
| Python | 3.11+, only for the sync scripts and the migration check |

Two hard constraints:

- `minSdk = 26`, `targetSdk = 28`. targetSdk is **deliberately not raised**; see the comments in `app/build.gradle.kts`. The cost is no Google Play distribution.
- Modules: `:app` (the app), `:terminal-emulator` / `:terminal-view` (Termux terminal components).

---

## 2. Getting the project to run

This section starts from a first-time contributor's point of view: what to do after cloning, which configuration you can ignore for now, and where the built APK ends up.

### 2.1 First decide what you need to configure

| Your goal | Signing key (section 5) | Repository Secrets (section 6) |
|---|---|---|
| Change code or docs and open a PR | Not needed | Not needed |
| Build and install a debug package locally | Not needed | Not needed |
| Produce a debug package with the same signature as CI, or build release / beta | Needed | Not needed |
| Trigger Nightly, stable releases or mirror sync | Needed for release / Nightly | Corresponding Secrets needed |

For a first contribution, stick to the first two rows; you do not need to set up the release key or tokens locally.

### 2.2 Prepare the tools

1. Install **JDK 17** and confirm `java -version` reports 17;
2. Install Android Studio (recommended) or Android SDK Command-line Tools, then install in SDK Manager:
   - Android SDK Platform **36**;
   - Android SDK Build-Tools **35.0.1**;
   - NDK **27.0.12077973** (Gradle will also try to download it on the first build if missing);
3. Install Git; install Node.js only for plugin SDK work and Python 3.11+ only for sync or migration scripts;
4. Run `./gradlew --version` to confirm the repository's bundled Gradle (8.14) is used, not a system-wide one.

### 2.3 Get the code and create a branch

To try the project locally you can clone the main repository directly:

```bash
git clone https://github.com/yhdmgf/AiVerse.git
cd AiVerse
```

To open a PR, fork the repository first, clone your fork and add the upstream remote:

```bash
git clone https://github.com/<your-github-login>/AiVerse.git
cd AiVerse
git remote add upstream https://github.com/yhdmgf/AiVerse.git
git fetch upstream
git checkout -b feat/your-change upstream/main
```

### 2.4 Configure the SDK and build

Create `local.properties` in the repository root with one line (the file is gitignored):

```properties
sdk.dir=/path/to/Android/Sdk
```

Open the project in Android Studio, sync, pick the `universalDebug` variant and run; or build from the command line:

```bash
# Compile smoke test (the most common one; builds a single flavor)
./gradlew :app:assembleUniversalDebug

# Unit tests
./gradlew :app:testUniversalDebugUnitTest
```

On machines with limited memory (≤ 8 GB) cap the heap, or the Kotlin compiler gets killed by OOM:

```bash
./gradlew :app:assembleUniversalDebug \
  -Dorg.gradle.jvmargs="-Xmx3072m -XX:MaxMetaspaceSize=768m -XX:+UseParallelGC"
```

Avoid the aggregate tasks `assembleDebug`, `build` and `test`: they run across all three flavors. The debug APK is written to:

```text
app/build/outputs/apk/universal/debug/app-universal-debug.apk
```

Install it on a connected emulator or device:

```bash
adb install -r app/build/outputs/apk/universal/debug/app-universal-debug.apk
```

### 2.5 First launch

- The debug package uses `com.aiverse.debug`, so it can coexist with the stable app, with an isolated data directory;
- After accepting the agreement on first launch, go to Settings → AI Providers and add your own model API key before chatting or running the AI agent;
- You can browse the UI and debug local features without a key;
- The debug version name is derived from git like the other builds, and debug builds take part in in-app update checks.

Nothing needs to be configured for a first build. Without a keystore the debug build uses Android Studio's default debug certificate and installs fine; it just does not share a signature with CI-produced debug builds, so installing one over the other fails with a signature mismatch. Uninstall the local debug build before installing CI's `app-universal-debug.apk`. Release and beta variants do not fall back to the debug certificate; configure the release key as described in section 5.

---

## 3. Build types and outputs

### Three flavors (by CPU architecture of the bundled container image)

| Flavor | ABI | Task | Output |
|---|---|---|---|
| `universal` | arm64-v8a + x86_64 | `assembleUniversal<BuildType>` | `app-universal-<buildType>.apk`, roughly twice the size of a single-ABI build |
| `armsolo` | arm64-v8a | `assembleArmsolo<BuildType>` | `app-armsolo-<buildType>.apk` |
| `x86solo` | x86_64 | `assembleX86solo<BuildType>` | `app-x86solo-<buildType>.apk` |

The flavor only changes the ABI and the bundled container image (`assets/container/...`). The code is identical, which is why CI compiles and unit-tests only `universalDebug`.

### Three build types

| Build type | Application ID | Purpose | Signing | Minified |
|---|---|---|---|---|
| `debug` | `com.aiverse.debug` | Local development, PR verification builds | Release certificate when `keystore.properties` exists, otherwise the default debug certificate | No |
| `beta` | `com.aiverse.beta` | Nightly test builds | Release certificate | Yes (R8) |
| `release` | `com.aiverse` | Stable releases and rc previews | Release certificate | Yes (R8) |

The three application IDs differ, so all three can coexist on one device. Debug builds use a git-derived version name and support in-app update checks for verifying the update flow; beta test builds still do not take part in update checks.

---

## 4. Where the version number comes from

Neither `versionName` nor `versionCode` in `app/build.gradle.kts` is read from a file. Both derive from git:

- `versionName` is parsed from `git describe --tags --always`:
  - the current commit is exactly on a tag → `1.0.7` or `1.0.7-rc1`
  - N commits past the last tag → `1.0.7-dev.N+g<short hash>`
  - no git available → `1.7.0-dev`
- `versionCode` is derived from `versionName`: `major×1,000,000 + minor×10,000 + patch×100 + channel`

| Channel | Channel value | Example |
|---|---|---|
| dev / pre / alpha / snapshot | 0–29 | `1.7.0-dev.2` → 1700002 |
| beta | 30–42 | `1.7.0-beta.1` → 1700031 |
| rc | 43–49 | `1.7.0-rc1` → 1700044 |
| stable | 50 | `1.7.0` → 1700050 |

Within one version `dev < beta < rc < stable`, so a device can never be "upgraded" onto an older channel.

CI builds can force a version name with `-PversionNameOverride=1.0.7` (the release and nightly workflows both do this); `versionCode` is then derived from it.

---

## 5. Signing: local and CI

The signing key decides whether an APK can install as an update over an older one. AiVerse's stable releases, RC builds, betas and the CI-signed debug package all use the same release keystore; without it locally, only builds that need the release signature are affected.

### 5.1 When you need the keystore

- **Code changes / PRs / local `universalDebug`**: not needed, the default debug certificate is enough;
- **Installing over CI's `app-universal-debug.apk`**: you need the same release keystore as CI;
- **Building release / beta locally, cutting a release or debugging signature issues**: you need the release keystore.

### 5.2 Local setup

Signing is read from `app/keystore.properties` with four fixed lines:

```properties
storeFile=AiVerse.jks
storePassword=<keystore password>
keyAlias=<alias>
keyPassword=<key password>
```

Drop `AiVerse.jks` and `keystore.properties` into `app/`; debug, beta and release all pick up the key automatically. `*.jks`, `*.keystore` and `keystore.properties` are all gitignored. **Never commit them.** Run `git status --short` before committing to confirm they are untracked.

Inspect the keystore:

```bash
keytool -list -v -keystore app/AiVerse.jks -alias <alias>
```

Verify the built APK's signature:

```bash
apksigner verify --print-certs app/build/outputs/apk/universal/debug/app-universal-debug.apk
```

### 5.3 Generate a new keystore (new repositories only)

A published stable release must keep using the same key forever; a different key means existing users cannot install updates. Generate a new one only for a new repository, or when you explicitly accept that users must uninstall and reinstall:

```bash
keytool -genkeypair -v -keystore app/AiVerse.jks -alias <alias> \
  -keyalg RSA -keysize 2048 -validity 10000
```

Set the passwords and certificate details when prompted, then write the same alias and passwords into `app/keystore.properties`. Back up the keystore and passwords offline: if the key is lost you can no longer ship updatable releases. If you suspect a leak, contact the maintainers to assess the impact first; do not simply switch keys and publish, or every existing user will be unable to upgrade.

### 5.4 How CI restores signing

Each CI run restores `app/AiVerse.jks` and `app/keystore.properties` from repository Secrets and discards them afterwards (the PR check deletes them right after signing). See section 6 for the Secrets to configure.

At build time the certificate's MD5 and SHA-256 are also computed, split into randomly ordered fragments and written to `BuildConfig` (`SIG_MD5_SEGMENTS` / `SIG_SHA256_SEGMENTS`). `SignatureGuard` reassembles and compares them at runtime to detect re-signed packages. Without `keystore.properties` both arrays are empty and the check is skipped.

---

## 6. Repository Secrets

Location: repository **Settings → Secrets and variables → Actions → New repository secret**. Repository Secrets are visible to every workflow with access, so follow least privilege and never reuse a personal master token.

### 6.1 At a glance

| Secret | Used by | Purpose | How to get it |
|---|---|---|---|
| `ANDROID_KEYSTORE_BASE64` | `pr-check` / `nightly-build` / `android-release` | Base64 text of the release keystore | `base64 < app/AiVerse.jks \| tr -d '\n'` |
| `ANDROID_KEYSTORE_PASSWORD` | same | Keystore password | Set when the keystore was created |
| `ANDROID_KEY_ALIAS` | same | Key alias | Same |
| `ANDROID_KEY_PASSWORD` | same | Key password | Same |
| `BETA_RELEASE_TOKEN` | `nightly-build` | PAT to read and write Releases on the beta repository `yhdmgf/aiverse-beta` | GitHub Fine-grained PAT scoped to `aiverse-beta` with Contents read/write |
| `GITEE_TOKEN` | `sync-mirror` | Push code and Releases to the Gitee mirror | Gitee personal token with repo and Releases access to `yhdmgf/aiverse` |
| `GITCODE_TOKEN` | `sync-mirror` | Push code and Releases to the GitCode mirror | GitCode personal token with repo and Releases access to `aiverse/aiverse` |

There is also `secrets.GITHUB_TOKEN`, which needs no setup: GitHub injects it automatically. It is used to list releases, delete old releases and trigger other workflows.

**PRs from forks cannot read these Secrets.** CI sees empty values and every workflow has a fallback (see section 11).

### 6.2 Creating each Secret

#### The four Android signing Secrets

Generate or obtain `app/AiVerse.jks` as described in section 5, then produce a single-line base64 string:

```bash
base64 < app/AiVerse.jks | tr -d '\n'
```

Paste the output into `ANDROID_KEYSTORE_BASE64`; fill the other three with the password, alias and key password from `keystore.properties`. Using the `gh` CLI is safer because passwords are entered interactively and stay out of shell history:

```bash
gh auth login

gh secret set ANDROID_KEYSTORE_BASE64 --repo yhdmgf/AiVerse \
  < <(base64 < app/AiVerse.jks | tr -d '\n')
gh secret set ANDROID_KEYSTORE_PASSWORD --repo yhdmgf/AiVerse
gh secret set ANDROID_KEY_ALIAS --repo yhdmgf/AiVerse
gh secret set ANDROID_KEY_PASSWORD --repo yhdmgf/AiVerse
```

On Windows or without `gh`, add each Secret in the GitHub UI; do not truncate the base64 text.

#### `BETA_RELEASE_TOKEN`

1. Open GitHub → Settings → Developer settings → Personal access tokens → **Fine-grained tokens** → Generate new token;
2. Set Resource owner to `yhdmgf` and Repository access to only `yhdmgf/aiverse-beta`;
3. Under Repository permissions grant at least **Contents: Read and write** (Metadata becomes read-only automatically);
4. The token is shown once; copy it immediately into the repository Secret `BETA_RELEASE_TOKEN`.

Do not grant write access to the main repository, and do not use a classic PAT with access to all repositories.

#### `GITEE_TOKEN`

1. Sign in to Gitee, open personal settings → Security settings → Private tokens and generate a new token;
2. Grant repository / project read-write permissions and make sure the account can push to and manage Releases on `yhdmgf/aiverse`;
3. Save it as `GITEE_TOKEN` and verify with the API:

```bash
curl -sf -H "Authorization: Bearer $GITEE_TOKEN" \
  https://gitee.com/api/v5/repos/yhdmgf/aiverse
```

#### `GITCODE_TOKEN`

1. Sign in to GitCode, open personal settings → Access tokens and create a token;
2. Grant repository contents and Releases read/write on `aiverse/aiverse`;
3. Save it as `GITCODE_TOKEN` and verify with the API:

```bash
curl -sf -H "Authorization: Bearer $GITCODE_TOKEN" \
  https://api.gitcode.com/api/v5/repos/aiverse/aiverse
```

### 6.3 Confirming the Secrets work

- **The four signing Secrets**: manually trigger **PR check** or inspect the build / sign job of any PR; the log should show signing restored from Secrets and an `app-universal-debug` artifact produced. Fork PRs without Secrets only emit a warning; that is expected.
- **`BETA_RELEASE_TOKEN`**: Actions → **Nightly Build** → Run workflow; `prepare` should read tags and releases from `aiverse-beta` and continue to the build. An invalid token fails at this step.
- **`GITEE_TOKEN` / `GITCODE_TOKEN`**: Actions → **Sync Mirror** → Run workflow and inspect the `sync-gitee` and `sync-gitcode` job logs.

### 6.4 Storage and rotation

- GitHub Secrets are masked in logs, but never copy tokens, base64 text or passwords into code, issues, PRs, chat or screenshots;
- If a token is suspected to have leaked, revoke it on the corresponding platform immediately, create a new one and update the GitHub Secret;
- A leaked keystore cannot be fixed by simple revocation; contact the maintainers to assess the release impact first;
- When leaving the maintainer team or changing permissions, revoke old tokens and delete the corresponding Secrets.

---

## 7. Workflows at a glance

All of them live in `.github/workflows/`.

| File | Name | Trigger | What it does |
|---|---|---|---|
| `pr-check.yml` | PR 检查 (PR check) | PR opened / new commits pushed; manual | Gate: consistency checks + compile smoke test + signing + unit tests |
| `nightly-build.yml` | Nightly Build | 4× daily (00:00 / 06:00 / 12:00 / 18:00 Beijing time); manual | Builds beta packages from the latest `main` and publishes them to `aiverse-beta` |
| `android-release.yml` | Android Release | **Manual only** | Builds the stable release or rc for the given version, publishes a GitHub Release and triggers the mirror sync |
| `sync-mirror.yml` | Sync Mirror | After a release; 2× daily (00:00 / 12:00 Beijing time); manual | Syncs code, tags and releases to Gitee and GitCode |
| `sync-models.yml` | Sync Models Metadata | Daily (12:00 Beijing time); manual | Fetches models.dev metadata onto the `data` branch |
| `sync-container-images.yml` | Sync Container Image Catalog | Daily (12:30 Beijing time); manual | Fetches the upstream container image catalog onto the `data` branch |
| `sync-contributors.yml` | Sync Contributors | 2× daily (00:00 / 12:00 Beijing time); manual | Generates the contributor list from commit history onto the `data` branch |

In short: the **PR check** guards merges, **Nightly** serves testers, **Release** is the stable outlet, and the **four syncs** feed the mirror sites and the online data the app pulls in.

---

## 8. Workflows in detail

### 8.1 `pr-check.yml` — PR check

The gate before merging. Two jobs run in parallel and a gate job aggregates them:

```
build (Build universal debug) ─┐
                               ├─→ gate (Gate)
unit-test (Unit tests) ────────┘
```

**It only runs when relevant paths change**: `app/**`, `terminal-*/**`, `plugins/**`, `scripts/**`, `*.gradle.kts`, `gradle.properties`, `gradlew*` and the workflow itself. Changes limited to `docs/`, `docs-site/`, `README` and other Markdown do not trigger it, so a docs-only PR with no checks listed is expected.

Steps of the `build` job:

1. Full clone (`fetch-depth: 0`, because the version needs the commit count), JDK 17 and NDK
2. `scripts/select-gradle-mirror.sh`: tries the official Gradle distribution first, then the self-hosted GitCode mirror, then Tencent Cloud; each source must connect within 3 seconds and finish downloading the full distribution within 60 seconds, otherwise it falls back to the next one
3. Restore signing from Secrets; without Secrets (fork PRs) only warn
4. Six fast consistency checks:
   - `check_migrations.py` — Room migration numbers are contiguous, `SCHEMA_VERSION` matches, published migrations are untouched
   - `check-host-methods.mjs` — the host's `host.*` method table matches the plugin SDK type declarations one-to-one
   - `check-page-bridge.mjs` — plugin page bridge call names match the dispatch branches one-to-one
   - `check-plugin-manifests.mjs` — every `plugin.json` validates against the schema
   - `check-ui-tokens.mjs` — dropdown menus go through the shared `AppMenu`, no raw M3 components
   - `sync-container-images.py --self-test` — offline self-test of the container image sync script
5. `./gradlew :app:assembleUniversalDebug`
6. Sign with `apksigner` using **v1 + v2 + v3** (`--min-sdk-version 23` forces v1)
7. Verify, then upload two artifacts: `app-universal-debug` (the APK) and `apk-signature-info` (the verification report)

The `unit-test` job runs `:app:testUniversalDebugUnitTest`. On a first failure it retries once to rule out network flakiness while Robolectric downloads its dependencies from Maven. On failure it uploads `unit-test-reports`.

`gate` passes only if both `build` and `unit-test` succeeded (or were skipped). A new push to the same PR cancels the previous run.

### 8.2 `nightly-build.yml` — nightly beta

Three jobs:

- **prepare**: reads existing tags on `aiverse-beta`, takes the highest `beta-x.y.z` and increments it; compares the last published commit with the current `main` HEAD and skips the whole run if they match; then runs the migration check and the three plugin checks.
- **build**: builds the `universal` / `armsolo` / `x86solo` beta variants in parallel (release signing + R8), each runner restoring signing from Secrets on its own. Uploads APKs together with the R8 mapping files.
- **release**: collects the three APKs, writes a `README.txt` and publishes to the Releases of `yhdmgf/aiverse-beta` with `BETA_RELEASE_TOKEN`. The release body lists commits since the previous beta, grouped by Conventional Commits type.

### 8.3 `android-release.yml` — stable release

**Manual trigger only.** In the Actions tab choose "Android Release → Run workflow" and fill in three inputs:

| Input | Description |
|---|---|
| `version` | Version number, e.g. `1.0.7` |
| `rc` | Leave empty for a stable release; enter a number such as `1` for the `1.0.7-rc1` pre-release |
| `notes` | Optional one-line summary; put multi-line Chinese notes in `docs-site/release-notes/zh/<version>.md` and English notes in `docs-site/release-notes/en/<version>.md` |

Three jobs:

- **prepare**: resolves the version (outputs `full` and `prerelease`), runs the migration check and restores signing.
- **build**: builds the three `release` variants in parallel with `-PversionNameOverride=<version>`; uploads APKs and mapping files.
- **release**: strictly verifies all three APKs are present (fails on any missing one) and renames them to `AiVerse-{universal|arm64|x86_64}-v<version>.apk`; deletes any existing release with the same tag; assembles the body (the `notes` input wins, otherwise `docs-site/release-notes/zh/<version>.md`); publishes the GitHub Release; finally calls `gh workflow run sync-mirror.yml` to trigger the mirror sync.

Pushing to `main` or pushing a `v*` tag does **not** trigger a release.

### 8.4 `sync-mirror.yml` — mirror sync

Two parallel jobs:

- `sync-gitee`: compares the Gitee `main` HEAD using `GITEE_TOKEN`; if different, force-pushes `main` and all tags, then runs `scripts/sync-gitee-releases.py --all`. Gitee's personal / community plan allows **1 GiB** of release assets per repository (100 MB per file). The script keeps the newest complete releases that fit within 1 GiB minus a 32 MiB safety margin, and removes APK assets of older releases as whole versions while keeping their release notes and source archives. It checks capacity beforehand and rolls back a release's uploads on failure, so it never leaves a half-synced version. Run `python3 scripts/sync-gitee-releases.py --all --dry-run` to preview the cleanup and upload plan read-only.
- `sync-gitcode`: the same logic targeting GitCode, using `GITCODE_TOKEN` and `scripts/sync-gitcode-releases.py`. GitCode does not have Gitee's 1 GiB asset limit, so every release's APKs are synced.

Release syncing is idempotent; existing releases are skipped. Only one run at a time is allowed, to avoid uploading assets twice.

### 8.5 `sync-models.yml` / `sync-container-images.yml` / `sync-contributors.yml` — online data

All three share the same shape: generate one JSON file, then force-push it to the `data` branch as a single parentless commit.

| Workflow | Script | Output |
|---|---|---|
| `sync-models.yml` | `scripts/sync-models-dev.py` | `data/models.json` |
| `sync-container-images.yml` | `scripts/sync-container-images.py` | `data/container-images.json` |
| `sync-contributors.yml` | `scripts/update-contributors.py` | `data/contributors.json` |

When run manually, `sync-contributors.yml` accepts an `extra_contributors` input (a JSON array) for contributors that commit history cannot see, such as design or translation work.

---

## 9. The data branch

`data` is an **orphan branch** that always holds exactly one commit with the three JSON files above. The app fetches them at runtime from the branch's raw URL and falls back to the copies bundled in the APK when they cannot be fetched.

The point: model prices, container image versions and the contributor list can be updated at any time **without shipping a new app version**.

The three sync workflows share `concurrency.group: sync-data-branch` so they run one after another. Before publishing, each one fetches the existing `data` branch and overwrites only its own file. If the remote branch state cannot be confirmed, the script aborts instead of pushing an empty snapshot that would delete the other files.

---

## 10. Release process

### Stable release / rc

1. Make sure every change intended for the release is merged into `main`.
2. Write the Chinese announcement in `docs-site/release-notes/zh/<version>.md` and the English announcement in `docs-site/release-notes/en/<version>.md` (format rules in CLAUDE.md 5.8), and merge them into `main`.
3. Open Actions → **Android Release** → Run workflow and fill in `version` (and `rc` if applicable).
4. Wait for the three jobs, then check the Releases page for the three APKs and the body.
5. `sync-mirror` is triggered automatically; if it fails, run it manually from the Actions tab.

### Beta builds

Nothing to do. Whenever `main` gets a new commit, the next scheduled run builds and publishes to [aiverse-beta](https://github.com/yhdmgf/aiverse-beta/releases). To produce a beta immediately, run **Nightly Build** manually from the Actions tab.

### Retracing a production crash

Both release and beta builds are minified with R8, so crash stacks only show `a.b.c`. Download the `mapping-<flavor>` artifact from the corresponding workflow run, then:

```bash
./scripts/retrace-release-crash.sh <mapping.txt> <crash.txt>
```

The mapping must come from the **same build**; mappings from different builds cannot be mixed.

---

## 11. Notes for fork contributors

- **No Secrets are needed to open a PR.** Build locally with the default debug certificate; the app connects to GitHub directly by default.
- PRs opened from forks cannot read repository Secrets in CI. `pr-check` keeps the raw AGP output and emits a warning instead of failing. That debug build is signed differently from the official one, so installing it over an official build conflicts; uninstall first.
- The commit count in the version number and the attribution in announcements belong to the account that pushes; check your git author identity before committing.
- The JDK, NDK and Gradle versions used by CI are those in the workflow files. Match them locally to avoid "builds on my machine, fails in CI".
- **Contributor wall after merge**: in the app, open **Settings → About → Contributor Wall** to see contributors' commit author, GitHub ID, avatar, commit count and areas. The data is generated by `sync-contributors.yml` from the `main` commit history (daily at 00:00 / 12:00 Beijing time, or manually). Contributors are grouped by the Git author name used at commit time (`git config user.name`), so multiple emails under the same name are merged; link your commit email to your GitHub account so your GitHub ID and avatar can be resolved. Non-code contributions such as design, translation and feedback can be added by maintainers through `extra_contributors`.

---

## 12. Common scripts

| Script | Purpose |
|---|---|
| `scripts/select-gradle-mirror.sh` | Picks a working Gradle distribution mirror (CI runs it before every build) |
| `scripts/check_migrations.py` | Room migration consistency check |
| `scripts/check-host-methods.mjs` | Plugin host method table check |
| `scripts/check-page-bridge.mjs` | Plugin page bridge check |
| `scripts/check-plugin-manifests.mjs` | Plugin manifest schema validation |
| `scripts/check-ui-tokens.mjs` | Menu / divider UI token guard |
| `scripts/sync-models-dev.py` | Sync models.dev metadata |
| `scripts/sync-container-images.py` | Sync the container image catalog (`--self-test` runs offline) |
| `scripts/update-contributors.py` | Generate the contributor snapshot |
| `scripts/sync-gitee-releases.py` / `sync-gitcode-releases.py` | Sync releases to the mirror sites |
| `scripts/retrace-release-crash.sh` | Retrace a minified crash stack with a mapping file |
| `scripts/build-vscode-themes.py` | Generate the built-in editor themes |
