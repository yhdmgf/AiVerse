# AiVerse 开发指南（从零开始）

[中文](development-guide.md) · [English](development-guide.en.md)

这份文档讲清楚一件事：**从一台空电脑到能构建、提 PR、发版，AiVerse 仓库里每一样东西分别是干什么的**——构建配置、签名、仓库 Secrets、`.github/workflows/` 下的每个工作流，以及它们之间怎么衔接。

如果你是第一次接触仓库，先读[贡献指南](../CONTRIBUTING.md)，再按本文第 2 节把项目跑起来。日常改代码、提 PR 不需要配置任何签名密钥或仓库 Secrets；第 5、6 节面向需要本地出正式包，或维护发版、Nightly 与镜像同步的场景。

代码架构、分层约定和改动流程见仓库根目录的 [CLAUDE.md](../CLAUDE.md)，本文不重复。

---

## 目录

- [1. 技术栈与工具链](#1-技术栈与工具链)
- [2. 把项目跑起来](#2-把项目跑起来)
- [3. 构建类型与产物](#3-构建类型与产物)
- [4. 版本号是怎么来的](#4-版本号是怎么来的)
- [5. 签名：本地与 CI](#5-签名本地与-ci)
- [6. 仓库 Secrets 一览](#6-仓库-secrets-一览)
- [7. 工作流一览](#7-工作流一览)
- [8. 各工作流详解](#8-各工作流详解)
- [9. data 分支是什么](#9-data-分支是什么)
- [10. 发版流程](#10-发版流程)
- [11. Fork 贡献者须知](#11-fork-贡献者须知)
- [12. 常用脚本](#12-常用脚本)

---

## 1. 技术栈与工具链

| 项目 | 要求 |
|---|---|
| 语言 / UI | Kotlin、Jetpack Compose、Hilt、Coroutines/Flow、Room |
| JDK | **17**（Temurin），CI 与本地保持一致 |
| Android SDK | compileSdk **36** |
| NDK | **27.0.12077973**（`app/build.gradle.kts` 的 `ndkVersion`，CI 缺失时会自动安装） |
| Gradle | **8.14**，用仓库自带的 `gradlew`，不要用系统全局 Gradle |
| AGP | 8.9.3 |
| Node.js | 仅改插件相关内容时需要（`scripts/check-*.mjs`、`plugins/sdk` 的 `npm run build`） |
| Python | 3.11+，仅同步脚本与迁移对账需要 |

两个硬约束：

- `minSdk = 26`、`targetSdk = 28`。targetSdk **故意不升**，原因见 `app/build.gradle.kts` 的注释，代价是不能上 Google Play。
- 模块：`:app`（主应用）、`:terminal-emulator` / `:terminal-view`（Termux 终端组件）。

---

## 2. 把项目跑起来

这一节从第一次参与者的视角出发：拿到仓库后先做什么、哪些配置可以暂时不管、构建出来的包在哪里。

### 2.1 先判断你需要配置什么

| 你的目标 | 需要签名密钥（第 5 节） | 需要仓库 Secrets（第 6 节） |
|---|---|---|
| 改代码、改文档并提 PR | 不需要 | 不需要 |
| 本地编译安装 debug 包体验 | 不需要 | 不需要 |
| 在本地生成与 CI 相同签名的 debug 包，或构建 release / beta 包 | 需要 | 不需要 |
| 触发 Nightly、正式发版、镜像同步 | 发版 / Nightly 需要 | 需要对应 Secrets |

第一次参与建议只走前两行，不要在本地折腾正式签名和令牌。

### 2.2 准备工具

1. 安装 **JDK 17**，确认 `java -version` 输出 17；
2. 安装 Android Studio（推荐）或 Android SDK Command-line Tools，并在 SDK Manager 中安装：
   - Android SDK Platform **36**；
   - Android SDK Build-Tools **35.0.1**；
   - NDK **27.0.12077973**（没装的话首次 Gradle 构建也会尝试自动下载）；
3. 安装 Git；改插件 SDK 时再安装 Node.js，跑同步或迁移脚本时再安装 Python 3.11+；
4. 运行 `./gradlew --version`，确认使用的是仓库自带 Gradle（8.14），不要用系统全局 Gradle。

### 2.3 获取代码并创建分支

只在自己电脑试跑可以直接克隆主仓库：

```bash
git clone https://github.com/yhdmgf/AiVerse.git
cd AiVerse
```

准备提交 PR 时，先 Fork 仓库，再克隆自己的 Fork 并关联上游：

```bash
git clone https://github.com/<你的 GitHub 账号>/AiVerse.git
cd AiVerse
git remote add upstream https://github.com/yhdmgf/AiVerse.git
git fetch upstream
git checkout -b feat/your-change upstream/main
```

### 2.4 配置 SDK 并构建

在仓库根目录新建 `local.properties`，写一行（该文件已 gitignore）：

```properties
sdk.dir=/path/to/Android/Sdk
```

然后用 Android Studio 打开并 Sync，选择 `universalDebug` 变体运行；或者命令行构建：

```bash
# 编译冒烟（最常用，只编一个 flavor）
./gradlew :app:assembleUniversalDebug

# 单元测试
./gradlew :app:testUniversalDebugUnitTest
```

内存较小的机器（≤ 8 GB）请限制堆，否则 Kotlin 编译会被 OOM 杀掉：

```bash
./gradlew :app:assembleUniversalDebug \
  -Dorg.gradle.jvmargs="-Xmx3072m -XX:MaxMetaspaceSize=768m -XX:+UseParallelGC"
```

不要跑 `assembleDebug`、`build`、`test` 这类聚合任务，它们会跨三个 flavor 全跑。构建完成后，debug APK 默认在：

```text
app/build/outputs/apk/universal/debug/app-universal-debug.apk
```

安装到已连接的模拟器或真机：

```bash
adb install -r app/build/outputs/apk/universal/debug/app-universal-debug.apk
```

### 2.5 第一次启动 App

- debug 包使用 `com.aiverse.debug`，可与正式版共存，但两者的数据目录隔离；
- 首次启动同意协议后，到「设置 → AI 供应商」配置自己的模型 API Key，才能进行对话和调用 AI Agent；
- 仅查看界面或调试本地功能时可以不配置 Key；
- debug 版本号与其他构建一样由 git 派生，同样可以参与应用内更新检查。

第一次构建不需要任何签名文件：没有 `keystore.properties` 时，debug 包会自动使用 Android Studio 的默认 debug 证书，应用照样能装、能用；只是它与 CI 产出的 debug 包签名不同，互相覆盖安装会报「签名不一致」。如果你要安装 CI 的 `app-universal-debug.apk`，先卸载本地 debug 包再安装即可。release / beta 变体在没有正式签名配置时不会自动换用 debug 证书，需要按第 5 节配置正式密钥。

---

## 3. 构建类型与产物

### 三个 flavor（按容器镜像的 CPU 架构分）

| flavor | ABI | 对应任务 | 产物 |
|---|---|---|---|
| `universal` | arm64-v8a + x86_64 | `assembleUniversal<BuildType>` | `app-universal-<buildType>.apk`，体积约为单架构两倍 |
| `armsolo` | arm64-v8a | `assembleArmsolo<BuildType>` | `app-armsolo-<buildType>.apk` |
| `x86solo` | x86_64 | `assembleX86solo<BuildType>` | `app-x86solo-<buildType>.apk` |

flavor 只影响 ABI 和随包的容器镜像（`assets/container/...`），代码完全相同，所以 CI 只对 `universalDebug` 做编译冒烟和单测。

### 三个 buildType

| buildType | 包名 | 用途 | 签名 | 混淆 |
|---|---|---|---|---|
| `debug` | `com.aiverse.debug` | 本地开发、PR 验证包 | 有 `keystore.properties` 时用正式证书，否则用默认 debug 证书 | 否 |
| `beta` | `com.aiverse.beta` | 每日自动构建的测试版 | 正式证书 | 是（R8） |
| `release` | `com.aiverse` | 正式版 / rc 预发布 | 正式证书 | 是（R8） |

三个包名互不相同，可以在同一台手机上并存。debug 包由 git 派生版本号并支持检查应用内更新，便于验证更新链路；beta 测试包仍不参与检查更新。

---

## 4. 版本号是怎么来的

`app/build.gradle.kts` 里的 `versionName` 与 `versionCode` 都**不从文件里读**，全部由 git 派生：

- `versionName = git describe --tags --always` 解析结果：
  - 当前提交正好打了 tag → `1.0.7` 或 `1.0.7-rc1`
  - 比上个 tag 多 N 个提交 → `1.0.7-dev.N+g<短哈希>`
  - 没有 git 环境 → `1.7.0-dev`
- `versionCode` 由 `versionName` 推导：`major×1,000,000 + minor×10,000 + patch×100 + 通道位`

| 通道 | 通道位 | 例 |
|---|---|---|
| dev / pre / alpha / snapshot | 0–29 | `1.7.0-dev.2` → 1700002 |
| beta | 30–42 | `1.7.0-beta.1` → 1700031 |
| rc | 43–49 | `1.7.0-rc1` → 1700044 |
| 正式版 | 50 | `1.7.0` → 1700050 |

这样同一版本内 `dev < beta < rc < 正式版`，设备永远不会被「升级」到更旧的通道。

CI 构建时可以用 `-PversionNameOverride=1.0.7` 强行指定版本号（发版和测试版工作流都是这样做的），`versionCode` 会跟着重新推导。

---

## 5. 签名：本地与 CI

签名密钥决定 APK 能否覆盖安装旧版本。AiVerse 的正式版、RC、Beta 以及 CI 产出的签名 debug 包使用同一把 release keystore；本地没有密钥时，只影响需要正式签名的场景。

### 5.1 什么时候需要 keystore

- **只改代码 / 提 PR / 本地跑 universalDebug**：不需要，默认 debug 证书已经够用；
- **想覆盖安装 CI 的 `app-universal-debug.apk`**：需要与 CI 相同的正式 keystore；
- **本地构建 release / beta、发版或还原签名问题**：需要正式 keystore。

### 5.2 本地配置步骤

配置文件固定在 `app/keystore.properties`，格式四行：

```properties
storeFile=AiVerse.jks
storePassword=<keystore 密码>
keyAlias=<别名>
keyPassword=<key 密码>
```

把 `AiVerse.jks` 和 `keystore.properties` 一起放到 `app/` 目录即可，debug / beta / release 都会自动使用这把钥匙。`*.jks`、`*.keystore`、`keystore.properties` 都已 gitignore，**任何情况下都不要提交**；提交前可用 `git status --short` 确认它们没有被跟踪。

检查 keystore 信息：

```bash
keytool -list -v -keystore app/AiVerse.jks -alias <别名>
```

构建后检查 APK 签名：

```bash
apksigner verify --print-certs app/build/outputs/apk/universal/debug/app-universal-debug.apk
```

### 5.3 从零生成新 keystore（仅新仓库）

已发布的正式版必须一直使用同一把钥匙，换了钥匙老用户无法覆盖安装。因此只有在新建仓库，或明确接受用户必须卸载重装时，才生成新钥匙：

```bash
keytool -genkeypair -v -keystore app/AiVerse.jks -alias <别名> \
  -keyalg RSA -keysize 2048 -validity 10000
```

按提示设置密码和证书信息，然后把同样的别名与密码写入 `app/keystore.properties`。请离线备份 keystore 和密码：丢失后将无法再发布可覆盖安装的更新；如果怀疑泄露，先联系维护者评估影响，不要直接换钥匙发布，以免所有老用户无法升级。

### 5.4 CI 如何还原签名

每次 CI 运行都会从仓库 Secrets 还原出 `app/AiVerse.jks` 和 `app/keystore.properties`，用完即弃（PR 检查会在签名后删除）。需要配置的 Secret 见第 6 节。

构建期还会读取证书并计算 MD5 / SHA-256，切成随机片段写进 `BuildConfig`（`SIG_MD5_SEGMENTS` / `SIG_SHA256_SEGMENTS`），运行时由 `SignatureGuard` 还原比对，用于识别被二次签名的包。没有 `keystore.properties` 时这两个数组为空，运行期跳过校验。

---

## 6. 仓库 Secrets

位置：仓库 **Settings → Secrets and variables → Actions → New repository secret**。仓库级 Secret 对所有有权限的运行环境可见，请遵循最小权限原则，不要复用个人主令牌。

### 6.1 一览

| Secret 名 | 用在哪 | 作用 | 怎么来 |
|---|---|---|---|
| `ANDROID_KEYSTORE_BASE64` | `pr-check` / `nightly-build` / `android-release` | 正式签名 keystore 的 base64 文本 | `base64 < app/AiVerse.jks \| tr -d '\n'` |
| `ANDROID_KEYSTORE_PASSWORD` | 同上 | keystore 密码 | 生成 keystore 时设定 |
| `ANDROID_KEY_ALIAS` | 同上 | 密钥别名 | 同上 |
| `ANDROID_KEY_PASSWORD` | 同上 | 密钥密码 | 同上 |
| `BETA_RELEASE_TOKEN` | `nightly-build` | 向测试版仓库 `yhdmgf/aiverse-beta` 读写 Release 的 PAT | GitHub Fine-grained PAT，仅授权 `aiverse-beta` 的 Contents 读写 |
| `GITEE_TOKEN` | `sync-mirror` | 推送代码与 Release 到 Gitee 镜像 | Gitee 个人令牌，需对 `yhdmgf/aiverse` 有仓库与 Releases 读写权限 |
| `GITCODE_TOKEN` | `sync-mirror` | 推送代码与 Release 到 GitCode 镜像 | GitCode 个人令牌，需对 `aiverse/aiverse` 有仓库与 Releases 读写权限 |

另外有一个不用配置的 `secrets.GITHUB_TOKEN`，GitHub 自动注入，用于读 Release 列表、删旧 Release、触发其他工作流。

**Fork PR 拿不到这些 Secrets。** 从 fork 发起的 PR 在 CI 里读到的是空值，工作流对此都有降级处理（见第 11 节）。

### 6.2 怎么创建每一项

#### Android 签名四项

先按第 5 节生成或拿到 `app/AiVerse.jks`，生成单行 base64：

```bash
base64 < app/AiVerse.jks | tr -d '\n'
```

把输出粘贴到 `ANDROID_KEYSTORE_BASE64`；另外三项分别填写 `keystore.properties` 里的密码、别名和密钥密码。更推荐用 `gh` CLI 写入，密码通过交互输入，避免进入 shell 历史：

```bash
gh auth login

gh secret set ANDROID_KEYSTORE_BASE64 --repo yhdmgf/AiVerse \
  < <(base64 < app/AiVerse.jks | tr -d '\n')
gh secret set ANDROID_KEYSTORE_PASSWORD --repo yhdmgf/AiVerse
gh secret set ANDROID_KEY_ALIAS --repo yhdmgf/AiVerse
gh secret set ANDROID_KEY_PASSWORD --repo yhdmgf/AiVerse
```

Windows 或没有 `gh` 时直接在 GitHub 页面逐项添加即可，注意不要截断 base64 文本。

#### `BETA_RELEASE_TOKEN`

1. 打开 GitHub → Settings → Developer settings → Personal access tokens → **Fine-grained tokens** → Generate new token；
2. Resource owner 选 `yhdmgf`，Repository access 只选 `yhdmgf/aiverse-beta`；
3. Repository permissions 至少给 **Contents: Read and write**（Metadata 会自动只读）；
4. 生成后只显示一次，立刻复制并写入仓库 Secret `BETA_RELEASE_TOKEN`。

不要给这个令牌主仓库写权限，也不要用拥有所有仓库权限的经典 PAT。

#### `GITEE_TOKEN`

1. 登录 Gitee，进入个人设置 → 安全设置 → 私人令牌，生成新令牌；
2. 勾选仓库 / 项目相关的读写权限，确保对应账号对 `yhdmgf/aiverse` 有推送和 Release 管理权限；
3. 写入 `GITEE_TOKEN` 后可用 API 验证：

```bash
curl -sf -H "Authorization: Bearer $GITEE_TOKEN" \
  https://gitee.com/api/v5/repos/yhdmgf/aiverse
```

#### `GITCODE_TOKEN`

1. 登录 GitCode，进入个人设置 → 访问令牌，新建令牌；
2. 授予 `aiverse/aiverse` 的仓库内容与 Release 读写权限；
3. 写入 `GITCODE_TOKEN` 后可用 API 验证：

```bash
curl -sf -H "Authorization: Bearer $GITCODE_TOKEN" \
  https://api.gitcode.com/api/v5/repos/aiverse/aiverse
```

### 6.3 如何确认 Secrets 生效

- **签名四项**：手动触发一次 `PR 检查` 或查看任意 PR 的 build / sign job，日志应显示从 Secrets 还原签名成功并产出 `app-universal-debug`；fork PR 没有 Secrets 时只告警，不代表配置错误。
- **`BETA_RELEASE_TOKEN`**：Actions → **Nightly Build** → Run workflow，`prepare` 能读取 `aiverse-beta` 的 tag / release 并进入构建；若令牌无效，这一步会失败。
- **`GITEE_TOKEN` / `GITCODE_TOKEN`**：Actions → **Sync Mirror** → Run workflow，分别查看 `sync-gitee`、`sync-gitcode` 两个 job 的日志。

### 6.4 保管与轮换

- GitHub Secrets 会在日志中自动脱敏，但仍不要把令牌、base64 文本或密码复制到代码、Issue、PR、聊天或截图中；
- 怀疑某个令牌泄露时，立即在对应平台撤销旧令牌、生成新令牌，并更新 GitHub Secret；
- keystore 泄露无法通过普通撤销解决，需要先联系维护者评估发布影响；
- 离开维护团队或权限变更时，及时撤销旧令牌并删除对应 Secret。

---

## 7. 工作流一览

全部位于 `.github/workflows/`。

| 文件 | 名称 | 触发 | 干什么 |
|---|---|---|---|
| `pr-check.yml` | PR 检查 | 提 PR / 推新提交；可手动 | 门禁：各项对账 + 编译冒烟 + 签名 + 单元测试 |
| `nightly-build.yml` | Nightly Build | 每天 4 次（北京 0/6/12/18 点）；可手动 | 用最新 `main` 构建测试版并发布到 `aiverse-beta` |
| `android-release.yml` | Android Release | **仅手动** | 按输入的版本号构建正式版 / rc，发布 GitHub Release，并触发镜像同步 |
| `sync-mirror.yml` | Sync Mirror | 发版后；每天 2 次（北京 0/12 点）；可手动 | 把代码、Tag、Release 同步到 Gitee 与 GitCode |
| `sync-models.yml` | Sync Models Metadata | 每天 1 次（北京 12:00）；可手动 | 抓取 models.dev 元数据写到 `data` 分支 |
| `sync-container-images.yml` | Sync Container Image Catalog | 每天 1 次（北京 12:30）；可手动 | 抓取上游容器镜像目录写到 `data` 分支 |
| `sync-contributors.yml` | Sync Contributors | 每天 2 次（北京 0/12 点）；可手动 | 从提交历史生成贡献者名单写到 `data` 分支 |

时间关系：**PR 检查**守合入；**Nightly** 给测试者；**Release** 是正式出口；**四个 sync** 负责镜像站和 App 内拉取的在线数据。

---

## 8. 各工作流详解

### 8.1 `pr-check.yml` — PR 检查

合入前的门禁，两个 job 并行，再由一个 gate 汇总：

```
build (Build universal debug) ─┐
                               ├─→ gate (Gate)
unit-test (Unit tests) ────────┘
```

**只在相关路径变动时触发**：`app/**`、`terminal-*/**`、`plugins/**`、`scripts/**`、`*.gradle.kts`、`gradle.properties`、`gradlew*` 和该工作流自身。只改 `docs/`、`docs-site/`、`README` 等 Markdown 不会触发，所以纯文档 PR 上没有检查项是正常的。

`build` job 的步骤顺序：

1. 完整克隆（`fetch-depth: 0`，因为版本号要数提交数）+ JDK 17 + NDK
2. `scripts/select-gradle-mirror.sh`：按「官方 → GitCode 自建分发 → 腾讯云」顺序实测完整下载分发包，优先使用官方；官方 3 秒内连不上或 60 秒内未完整下载则自动切换下一个源
3. 从 Secrets 还原签名；没有 Secrets（fork PR）只告警
4. 六项秒级对账：
   - `check_migrations.py` — Room 迁移编号连续、`SCHEMA_VERSION` 一致、已发布迁移未被篡改
   - `check-host-methods.mjs` — 宿主 `host.*` 方法表与插件 SDK 类型声明一一对应
   - `check-page-bridge.mjs` — 插件页面桥调用名与 dispatch 分支一一对应
   - `check-plugin-manifests.mjs` — 所有 `plugin.json` 符合 schema
   - `check-ui-tokens.mjs` — 下拉菜单走统一的 `AppMenu`，不裸用 M3 组件
   - `sync-container-images.py --self-test` — 容器镜像同步脚本的离线自测
5. `./gradlew :app:assembleUniversalDebug`
6. 用 `apksigner` 以 **v1 + v2 + v3** 三套方案签名（显式 `--min-sdk-version 23` 强制写 v1）
7. 验签，上传两个 artifact：`app-universal-debug`（APK）、`apk-signature-info`（验签报告）

`unit-test` job 跑 `:app:testUniversalDebugUnitTest`；首次失败会自动重跑一次，用来排除 Robolectric 从 Maven 下载依赖时的网络抖动。失败时上传 `unit-test-reports`。

`gate` 只有在 `build` 和 `unit-test` 都成功（或被跳过）时才通过。同一个 PR 新推送会取消旧的运行。

### 8.2 `nightly-build.yml` — 每日测试版

三个 job：

- **prepare**：读 `aiverse-beta` 仓库现有 tag，取最大的 `beta-x.y.z` 加一得到新版本号；再把上次发布的 commit 与当前 `main` HEAD 比较，相同就整轮跳过；接着做迁移对账和三项插件对账。
- **build**：matrix 并行构建 `universal` / `armsolo` / `x86solo` 的 `beta` 变体（正式签名 + R8），每个 runner 各自从 Secrets 还原签名。APK 与 R8 mapping 一并上传。
- **release**：汇总三个 APK，生成 `README.txt`，用 `BETA_RELEASE_TOKEN` 发布到 `yhdmgf/aiverse-beta` 的 Releases。正文列出上个测试版以来的提交，按 Conventional Commits 类型分组。

### 8.3 `android-release.yml` — 正式发版

**纯手动触发**，在 Actions 页选「Android Release → Run workflow」，填三个输入：

| 输入 | 说明 |
|---|---|
| `version` | 版本号，如 `1.0.7` |
| `rc` | 留空 = 正式版；填数字 `1` = `1.0.7-rc1` 预发布 |
| `notes` | 可选的一句话说明；多行公告请写中文到 `docs-site/release-notes/zh/<版本号>.md`、英文到 `docs-site/release-notes/en/<版本号>.md` |

三个 job：

- **prepare**：解析版本号（输出 `full` 和 `prerelease`）、迁移对账、还原签名。
- **build**：matrix 并行构建三个 `release` 变体，带 `-PversionNameOverride=<版本号>`；APK 与 mapping 一并上传。
- **release**：严格检查三个 APK 齐全（缺一个就失败），重命名为 `AiVerse-{universal|arm64|x86_64}-v<版本>.apk`；删除同名旧 Release；拼正文（输入的 notes 优先，否则读 `docs-site/release-notes/zh/<版本号>.md`）；发布 GitHub Release；最后调用 `gh workflow run sync-mirror.yml` 触发镜像同步。

推送 `main` 或打 `v*` tag 都**不会**自动触发发版。

### 8.4 `sync-mirror.yml` — 镜像同步

两个并行 job：

- `sync-gitee`：用 `GITEE_TOKEN` 比对 Gitee 上 `main` 的 HEAD，不同则强推 `main` 和所有 tag；再运行 `scripts/sync-gitee-releases.py --all`。Gitee 个人 / 社区版单仓库附件总容量为 **1GiB**（单文件 100MB），脚本会按「1GiB 扣除 32MiB 安全余量」从最新版本向前保留能完整放下的 Release，整版清理更早版本的 APK（公告与源码包保留）；上传前预检容量，单版本上传失败会回滚，避免留下半截版本。可用 `python3 scripts/sync-gitee-releases.py --all --dry-run` 只读预览清理与上传计划。
- `sync-gitcode`：同样逻辑，目标是 GitCode，用 `GITCODE_TOKEN` 和 `scripts/sync-gitcode-releases.py`；目前没有 Gitee 那样的 1GiB 附件限制，会同步全部 Release 的 APK。

Release 同步是幂等的，已存在的会跳过。同一时刻只跑一份，避免重复上传附件。

### 8.5 `sync-models.yml` / `sync-container-images.yml` / `sync-contributors.yml` — 在线数据

三者结构相同：生成一个 JSON → 以「单个无父提交」强推到 `data` 分支。

| 工作流 | 脚本 | 产物 |
|---|---|---|
| `sync-models.yml` | `scripts/sync-models-dev.py` | `data/models.json` |
| `sync-container-images.yml` | `scripts/sync-container-images.py` | `data/container-images.json` |
| `sync-contributors.yml` | `scripts/update-contributors.py` | `data/contributors.json` |

`sync-contributors.yml` 手动运行时可以填 `extra_contributors`（JSON 数组），把提交历史里看不到的贡献者（设计、翻译等）补进去。

---

## 9. data 分支是什么

`data` 是一个**孤儿分支**，永远只有一个提交，只放上面三个 JSON。App 在运行时从该分支的 raw 地址拉取这些文件，拉不到就用 APK 内置的副本。

这样做的目的：模型价格、容器镜像版本、贡献者名单可以随时更新，**不需要发新版 App**。

三个同步工作流共用 `concurrency.group: sync-data-branch` 串行执行，并且发布前会先拉取远端 `data` 分支的现有内容、只覆盖自己负责的那个文件。如果确认不了远端分支状态，脚本会直接中止，而不是推一个空快照把别的文件删掉。

---

## 10. 发版流程

### 正式版 / rc

1. 确认要进的改动都已合入 `main`。
2. 在 `docs-site/release-notes/zh/<版本号>.md` 与 `docs-site/release-notes/en/<版本号>.md` 写好中英文公告（格式要求见 CLAUDE.md 5.8），并合入 `main`。
3. 打开 Actions → **Android Release** → Run workflow，填 `version`（和 `rc`）。
4. 等三个 job 跑完，到 Releases 页确认三个 APK 和正文。
5. `sync-mirror` 会被自动触发；若失败可在 Actions 页手动运行。

### 测试版（beta）

不需要任何操作。只要 `main` 有新提交，下一个定时点会自动构建并发布到 [aiverse-beta](https://github.com/yhdmgf/aiverse-beta/releases)。需要立刻出一个测试版时，在 Actions 页手动运行 **Nightly Build**。

### 线上崩溃还原

Release 与测试版都开了 R8 混淆，崩溃栈里只有 `a.b.c`。到对应工作流运行页下载 `mapping-<flavor>` artifact，然后：

```bash
./scripts/retrace-release-crash.sh <mapping.txt> <crash.txt>
```

mapping 必须是**同一次构建**的，不同构建之间不能混用。

---

## 11. Fork 贡献者须知

- **不需要任何 Secrets 就能提 PR。** 本地构建用默认 debug 证书即可，应用默认直连 GitHub。
- fork 发起的 PR 在 CI 里读不到仓库 Secrets，`pr-check` 会保留 AGP 原始产物、只打一条告警，不会失败；但这样产出的 debug 包签名与官方不同，覆盖安装会冲突，需要先卸载。
- PR 从哪个账号提交，版本号里的提交数、公告里的署名就归谁；提交前确认 git 作者信息正确。
- CI 构建用的 JDK / NDK / Gradle 版本以工作流文件为准，本地请对齐，避免「本地能编、CI 编不过」。
- **合并后进入贡献者墙**：App 内打开「设置 → 关于 → 贡献者墙」可以看到贡献者提交用户名、GitHub ID、头像、提交数和参与领域。数据由 `sync-contributors.yml` 根据 `main` 提交历史生成（每天北京时间 0:00 / 12:00，也可手动触发）。贡献者按提交时的 Git 作者名（`git config user.name`）归属，同一用户名使用多个邮箱会自动合并；提交邮箱绑定到 GitHub 账号后才能识别 GitHub ID 和头像；设计、翻译、反馈等非代码贡献可由维护者通过 `extra_contributors` 补录。

---

## 12. 常用脚本

| 脚本 | 用途 |
|---|---|
| `scripts/select-gradle-mirror.sh` | 选择可用的 Gradle 分发镜像（CI 每次构建前都跑） |
| `scripts/check_migrations.py` | Room 迁移对账 |
| `scripts/check-host-methods.mjs` | 插件宿主方法表对账 |
| `scripts/check-page-bridge.mjs` | 插件页面桥对账 |
| `scripts/check-plugin-manifests.mjs` | 插件清单 schema 校验 |
| `scripts/check-ui-tokens.mjs` | 菜单 / 分隔线 UI token 守卫 |
| `scripts/sync-models-dev.py` | 同步 models.dev 元数据 |
| `scripts/sync-container-images.py` | 同步容器镜像目录（`--self-test` 为离线自测） |
| `scripts/update-contributors.py` | 生成贡献者快照 |
| `scripts/sync-gitee-releases.py` / `sync-gitcode-releases.py` | 同步 Release 到镜像站 |
| `scripts/retrace-release-crash.sh` | 用 mapping 还原混淆后的崩溃栈 |
| `scripts/build-vscode-themes.py` | 生成内置编辑器主题 |
