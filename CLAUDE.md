# AiVerse AI 编写

> 用途：本文作为系统提示词 / 上下文投喂给 AI。AI 读完应理解 AiVerse 的架构逻辑、代码组织方式、硬规则与改动执行流程。  
> 优先级：本文内联了仓库 `CLAUDE.md` 的硬规则；若仓库 `CLAUDE.md` 后续更新，以仓库最新 `CLAUDE.md` 为准，并同步回本文。  
> 默认语言：**永远使用中文回复。**

---

## 一、项目是什么与平台约束

AiVerse 是一个 **Android 端 AI 编程助手（Agentic Coding Client）**：用户在手机上通过对话驱动 AI Agent，Agent 调用工具（读写文件、终端命令、Git、搜索等）在本地 PRoot 容器或远程 SSH 环境里完成编程任务。对标 Claude Code / RikkaHub 这类移动端 Agent 客户端。

- **技术栈**：Kotlin + Jetpack Compose + Hilt（DI）+ Coroutines/Flow + Room。
- **模块**：`:app`（主应用）、`:terminal-emulator` / `:terminal-view`（Termux 终端组件）。
- **平台硬约束**：`targetSdk` 锁定 28，`minSdk = 26`。PRoot 需在 App 可写目录执行二进制，Android 10+ 的 W^X/SELinux 禁止，**别升 targetSdk**。
- **入口**：`AIEditorApp.kt` 初始化 `FileLogger`、`TerminalKeepaliveService`、`McpManager`。

---

## 二、架构总纲：feature-based 分层 + DDD

代码按**业务功能（feature）垂直切分**，每个 feature 内部再按 **DDD 分层**（domain / data / presentation）横向组织。

```text
com/aiverse/
├── core/          跨 feature 的基础设施（不含业务逻辑）
│   ├── datastore/   DataStore 偏好
│   ├── db/          MigrationLoader（文件式 SQL 迁移）
│   ├── net/         网络基础
│   ├── security/    安全
│   ├── theme/       AIEditorTheme（Spacing/Radius/语义色）+ UIDensity
│   ├── tts/         语音朗读
│   ├── ui/          可复用 Compose 组件（AppTextField / AppSwitch / AdaptiveModalBottomSheet / SwipeToDeleteRow / ListSelection 等）
│   ├── util/        FileLogger 等工具
│   └── watch/       文件监听
├── di/            全局 Hilt 模块
└── feature/       业务功能（每个 feature 自带 domain/data/presentation + DI 模块）
    ├── agent/       ★ AI Agent 核心（最大最复杂）
    ├── terminal/    终端与会话（本地 Termux+PRoot / 远程 sshj）
    ├── workspace/   工作区文件与 DocumentsProvider
    ├── editor/      sora-editor 代码编辑器
    ├── git/         Git 操作
    ├── settings/    设置页（provider / 外观 / 工具授权 / MCP / Skill …）
    ├── backup/      备份恢复与加密
    ├── credentials/ 凭据管理与注入容器
    ├── browser/     内置浏览器
    ├── phonecontrol/ 手机控制（无障碍/Shizuku）
    ├── plugins/     脚本插件
    ├── search/      搜索
    ├── onboarding/  引导
    ├── agreement/   协议
    └── web/         WebView 相关
```

### 一个 feature 内部三层职责

以 `feature/agent` 为例：

| 层 | 目录 | 职责 | 依赖方向 |
|---|---|---|---|
| **domain** | `domain/` | 纯业务逻辑与模型：tool / mcp / prompt / provider / session / skill / subagent / memory / permission / workflow 等子域 | 不依赖 data / presentation |
| **data** | `data/` | 数据源与仓库：`local/`（Room + DAO）、`remote/`（provider 适配 anthropic/openai/gemini）、`repository/`（桥接 domain 与数据源） | 依赖 domain |
| **presentation** | `presentation/` | Compose UI：ViewModel + component/ 可复用 UI 片段 | 依赖 domain，经 ViewModel 拿 data |

**依赖铁律**：`presentation → domain ← data`，domain 是核心、不反向依赖外层。跨 feature 只能依赖 `core/`，不能直接 import 别的 feature 内部；需要共享就提到 `core/`。

---

## 三、核心子系统逻辑

### 3.1 Agent 链路

1. **提示词注入**：`app/src/main/assets/prompts/`（`00-identity` 身份、`60-tools-and-paths` 工具与路径、`15-project-rules` 项目规则等）在会话开始时组装进系统提示词。**改 Agent 行为/工具说明 → 同步改 `prompts/`**（硬规则）。
2. **工具系统**：`feature/agent/domain/tool/` 下每个工具实现 `AgentTool` 接口，经 `ToolRegistry` 统一注册；执行权限由 `ToolPermissionManager` + `ToolPermissionPolicyEngine` 管控（哪些工具要用户确认、哪些可“始终允许”、AUTO 模式 vs 手动确认）。
3. **MCP**：`domain/mcp/`，`McpManager` 连接远端 MCP server 并把工具动态注册进 `ToolRegistry`，与内置工具同台。
4. **Provider 适配**：`data/remote/` 下 `anthropic` / `openai` / `gemini` 适配器，把统一的 Agent 请求转成各家 API。
5. **子代理 / 技能 / 工作流**：`domain/subagent`（派子代理并行干活）、`domain/skill`（可复用技能 = SKILL.md）、`domain/workflow`。
6. **会话持久化**：`data/local/database/AgentDatabase.kt`（Room，`SCHEMA_VERSION` 当前 63）+ 各 DAO；会话、消息、工具调用记录入库。

**接 Agent 行为/工具需求的思考路径**：  
工具增删改 → `domain/tool/` 写工具类 + `ToolRegistry` 注册 + 权限策略 → **同步 `assets/prompts/60-tools-and-paths.md`**（让 Agent 知道工具存在、参数签名）→ 需要持久化则动 Room（走迁移）→ UI 展示在 `presentation/component/`。

### 3.2 终端与远程链路

- **本地模式**：Termux 组件（`:terminal-emulator` / `:terminal-view`）+ PRoot（`LinuxContainerEngine`），在 App 可写目录跑 Linux 二进制。
- **远程模式**：`RemoteSshConnection`（共享 sshj client）+ `RemoteSshEngine`（执行命令）+ `RemoteSftpFileAccess`（文件）+ `RemoteTerminalSessionManager`（终端），四个角色协作。
- **工作区文件**：`feature/workspace` 的 DocumentsProvider 统一本地/远程文件访问，远程走 `RemoteSftpFileAccess`。

### 3.3 UI 编写逻辑（Compose 约定）

- **先复用 `core/ui/` 自定义组件，禁止裸写原生控件**（硬规则）：
  - 输入框：`core/ui/AppTextField.kt`（配套 `appTextFieldColors()`、弹窗专用 `dialogTextFieldColors()`）；禁止业务页无故裸写带长下划线的原生 `TextField`，禁止各模块私自重复包装 OutlinedTextField。
  - 开关：一律 `core/ui/AppSwitch.kt`，禁止原生 M3 `Switch`。
  - 模态底栏：一律 `core/ui/AdaptiveModalBottomSheet.kt`（已集成平板自适应与 fling fix），禁止直接调用原生 `ModalBottomSheet`；长表单容器外层注意 `.imePadding()` 避让软键盘。
  - 左滑删除：一律 `core/ui/SwipeToDeleteRow.kt`。
  - 多选：`ListSelection`；`SelectionActionBar` 被 6 个设置列表页共用。
  - 设置/表单页：复用 `feature/settings/presentation/component/SettingsGroupComponents.kt` 的 `SettingsGroup` / `SettingsRow` / `SettingsDivider` / `SettingsGroupHeader`，保持统一卡片层级。
- **文案双语**：用户可见中文文案必须进 `values/strings.xml`（中文）+ `values-en/strings.xml`（英文），代码用 `stringResource(R.string.xxx)`，**禁止在 `.kt` 硬编码中文 UI 文案**。命名用语义化英文小写下划线，跨页面复用加 `common_` 前缀。
- **危险操作**（批量删除等）一律走确认弹窗（如 `BatchDeleteConfirmDialog`）；溢出收纳一律 ⋯ 菜单 + 菜单项图标带文字。

### 3.4 设计尺寸统一规则（每个 dp 统一，硬规则，重点强调）

> **每个 dp 必须统一来源、统一 token、统一密度缩放；不是“所有数值一样”，而是“所有 dp 都走同一套规则”。**

- **禁止硬编码魔数 dp**：业务 UI 中不得出现随意写死的 `8.dp` / `12.dp` / `16.dp` / `24.dp` 等；所有间距、圆角、尺寸、线宽、图标尺寸、列表行高、卡片内边距等，**统一使用** `core/theme/AIEditorTheme.kt` 的 `Spacing` / `Radius` / `MaterialTheme.semanticColors`，以及 `core/theme/UIDensity.kt` 的 `LocalUIDensityTokens`。
- **每个 dp 统一走密度缩放**：界面密度相关尺寸一律通过 `LocalUIDensityTokens.current` 的 `scale()` 计算，随 xs~xxl 密度统一缩放；同一页面/同一组件内所有间距与圆角必须使用同一套 token 与同一密度来源，不允许一部分用 token、一部分写死 dp。
- **不新增页面级私有 dp 常量**：确需新增尺寸先补到 theme / UIDensity token 中，再全局复用；禁止在页面里就地造 `private val XxxPadding = 13.dp` 这类局部魔数。
- **`LocalUIDensityTokens.current` 只能在 `@Composable` 函数体内读取**，不能在函数签名默认参数里读。
- **主题 token 优先级**：`Spacing` > `Radius`（含 `Radius.mdLarge = 12.dp`）> `semanticColors`；禁止随意硬编码非标魔数与色彩。
- **审查口径**：代码审核时必须检查“每个 dp 是否统一走 token / scale”，发现硬编码 dp、局部包装、重复造组件，按不通过处理。

---

## 四、接到需求时的通用落位方法

1. **定位归属**：改动属于哪个 feature？是跨 feature 基础设施吗（→ `core/`）？
2. **顺分层走**：
   - 纯业务规则 → `domain/`
   - 数据读写 / API / DB → `data/`（repository 桥接）
   - 界面 / 交互 → `presentation/`（ViewModel + Compose component）
3. **先找已有轮子**：用 `rg` 搜同类实现（同款组件、同款工具、同款 repository 模式），能复用就复用，不重复造。
4. **检查硬约束**：
   - 动了 Room schema → 递增 `SCHEMA_VERSION` + 新增迁移文件（编号连续）+ 跑 `check_migrations.py`
   - 动了 Agent 工具/行为 → 同步 `assets/prompts/`
   - 动了 UI/交互/文案 → 同步 `docs-site/docs/` + 双语 `strings.xml`
   - 动了内置供应商 → 只改 `data/providers.json`（不碰 assets 快照）
   - 动了容器镜像 → 不手改生成结果，改脚本配置或 `sources` 表
   - 动了 UI 尺寸 → 检查每个 dp 是否统一走 token / UIDensity scale
5. **验证**：编译型代码改完先写好更新公告（见 5.8），公告与代码一起推分支开 PR；编译冒烟 / 单测 / 迁移对账交由 PR CI 自动跑，并上传 debug APK 产物供真机验证。本地不强制冒烟。
6. **提交**：Conventional Commits（`fix(settings): …`），中文描述；修 issue 末尾每个 issue 单独一行 `Closes #N`。

---

## 五、改动执行流程（工作方式硬规则）

### 5.1 前置自检：默认专家模式与检测方式

- **默认属于专家模式**，但动手前必须先检测当前状态。
- **检测方式**：
  1. 查看当前会话/系统提供的模式标识与能力状态；
  2. 若无法明确确认处于专家模式，**一律视为非专家模式**；
  3. 非专家模式下**只做只读探索、方案设计、影响面分析**，**不写文件、不提交、不构建、不改代码**；
  4. 等用户切换到专家模式后再执行编写与构建。
- 禁止在非专家模式下“先改一点试试”。

### 5.2 异步任务与子代理状态：事件驱动，禁止轮询（硬规则，重点）

> 子代理完成/失败、编译构建、安装依赖、迁移、terminal 任务等异步任务，**完成后系统会自动通知主会话**，不需要手动查询。不要用指令反复查询子代理状态，不要反复拉取“变异状态”。

**禁止动作清单**：

- 禁止用 `task read` 反复轮询子代理状态；
- 禁止向子代理发“完成了吗 / 进度如何 / 好了吗”之类的轮询指令；
- 禁止 `sleep` 后反复读 terminal 输出；
- 禁止用 `Bash` 循环查进程、循环读日志；
- 禁止反复调用 `task list` 刷状态；
- 禁止因为“想确认”而重复拉取同一结果。

**允许动作清单**：

- `task list` 仅**只读列出一次**，用于判断名额与任务归属，不得循环调用；
- 耗时任务用 `terminal` 工具启动：`start` + `notify=true`，结束后自动通知；
- 收到完成通知后，**读取一次**输出/退出码/结果摘要即可；
- 只有“超过预期时间约 2 倍且无任何通知”时，做**一次**进程/日志诊断；仍无结果则向用户说明，不得进入轮询循环；
- 主会话在等待期间应做汇总准备、读代码、整理冲突清单，而不是查询状态。

**变异状态同理**：编译、构建、安装、迁移等状态变化，以通知为准；不要反复读日志、不要循环查进程。`Bash` 只用于短时、一次性查询/检查；常驻服务或交互式任务用 `terminal` 的 `read`/`send` 查看。

### 5.3 子代理调度与 prompt 模板

- 子代理拥有独立上下文，看不到主会话上下文；给它们的 prompt 必须写明目标、已知信息、约束、预期产出与冲突边界。
- 子代理全局**最多同时 5 个**（所有会话共享名额）。
- 四阶段按问题数量派发时，若问题数 > 5，必须**分批并发**：阶段内并发不超过 5，阶段间原则上串行（探索完成再编写）。
- 子代理完成后系统自动通知主会话；**不要轮询**。

**子代理 prompt 固定模板**：

```text
目标：
已知信息：
涉及文件/目录：
必须遵守的硬规则：
冲突边界（不要动哪些文件/编号）：
预期产出：
  - 改动文件列表
  - 关键 diff 摘要
  - 验证命令与结果
  - 遗留风险
禁止事项：
  - 不要轮询主会话
  - 不要改范围外文件
  - 不要手改生成文件
  - 不要硬编码 dp / 中文 UI 文案
```

### 5.4 四阶段干活法

1. **阶段一 · 探索**：先梳理本次任务有几个问题（改动点 / issue 数）。按问题数量派发对应数量子代理并行探索（不超过 5，超出分批）；同时识别可能冲突点（文件/行重叠、Room 迁移编号冲突、prompts 资产同步冲突、并发改同一文件等）。
2. **阶段二 · 编写**：按问题数量派发对应数量子代理并行编写（不超过 5，超出分批）。**把阶段一识别出的冲突点明确告知各子代理**，约定边界，避免各自为政。
3. **阶段三 · 解冲突**：派对应数量子代理解决冲突点（合并、协调、消除重复）。
4. **阶段四 · 审核 + 编译**：派对应数量子代理审核代码；审核发现问题就改，改完再审核，直到通过；最后编译验证。审核范围必须包含：编译、单测、迁移对账、`prompts/` 同步、`docs-site/docs/` 同步、双语 `strings.xml`、`providers.json` / `container-images.json` 是否误改、每个 dp 是否统一走 token / UIDensity scale。

### 5.5 完成定义 DoD

阶段四审核通过必须同时满足：

- PR CI 全绿（单测 + 迁移对账 + 各项对账 + 编译冒烟由 `.github/workflows/pr-check.yml` 自动跑，无需本地重复）；
- `prompts/` 已同步（如动 Agent 工具/行为）；
- `docs-site/docs/` 已同步（如动 UI/功能）；
- 双语 `strings.xml` 已同步（如动用户可见文案）；
- `data/providers.json` / `container-images.json` 未误改；
- 每个 dp 统一走 theme token 与 UIDensity scale，无硬编码魔数；
- 提交格式与 `Closes #N` 正确；
- UI 改动已真机验证（如需要）。

### 5.6 构建约束与失败处理

- **执行方式**：耗时任务（构建、安装依赖、长编译等）用 `terminal` 工具启动（`start` + `notify=true`，结束后自动通知，无需 sleep/轮询），**不要用 `Bash` 一直读输出**。
- 本容器**总内存约 7.6GB，空闲时可用常仅约 3.5GB**。
- 项目 `gradle.properties` 默认 `org.gradle.jvmargs=-Xmx7168m`（按 16GB 机器配置）。在此容器内直接构建会因堆过大触发 OOM：Kotlin 编译任务被 SIGKILL，表现为日志停在编译任务、无 java 进程残留、终端看似“假死”。
- **构建请覆盖堆为 3GB**（命令行覆盖，**不改项目文件**）：

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64 \
ANDROID_HOME=/root/android/sdk \
sh gradlew :app:assembleUniversalDebug \
-Dorg.gradle.jvmargs="-Xmx3072m -XX:MaxMetaspaceSize=768m -XX:+UseParallelGC" \
--stacktrace
```

- **冒烟构建**（本地可选，默认交云端 CI）用 `:app:assembleUniversalDebug`（勿用 `assembleDebug` / `build` 聚合任务，会跨 flavor 全跑）。单测与迁移对账由 PR CI（`.github/workflows/pr-check.yml`）自动触发，本地无需重复跑。
- `gradlew` 无执行位（文件系统限制），容器内一律 `sh gradlew` 调用；`chmod +x` 无效。
- 依赖 Gradle wrapper 8.14、AGP 8.9.3、android-36 已就绪；`local.properties` 的 `sdk.dir=/root/android/sdk`。

**失败处理**：

- **编译 OOM**：按 3GB 堆命令重跑；仍失败则检查是否误用聚合任务（`assembleDebug` / `build` / `test` 等跨 flavor 全跑任务）。
- **迁移失败**：不得手改已发布迁移；新增修正迁移。
- **冲突无法解决**：停下来问用户，不强行合并。
- **审核不通过**：改完再审核，直到通过；不跳过。
- **子代理失败**：主会话读一次失败摘要，决定重派/缩小范围/自己做，不轮询。
- **超时无通知**：只做一次诊断；仍无结果向用户说明，不进入轮询。

### 5.7 提交格式（关 issue）

- Conventional Commits（`fix(settings): …`），中文描述，格式 `<type>(<scope>): <subject>`，正文空行隔开。
- `type` ∈ `feat | fix | refactor | docs | style | chore | ci | build | perf | test`。
- `scope` 可选：`agent | settings | terminal | workspace | git | ui | mcp | db | core | docs | build | deps`。
- `subject` 一行简述，中英文均可，句末不加句号。
- 项目由 `yhdmgf` 与 `aiverse-app` 两位维护者共同维护；提交按受理人分别署名：bug → `aiverse-app`，功能/UI → `yhdmgf`；非 issue 的汇总提交默认 `yhdmgf`。
- 两位维护者使用各自的 GitHub 邮箱署名：`yhdmgf` 用 `225713231+yhdmgf@users.noreply.github.com`，`aiverse-app` 用 `aiverse-app@users.noreply.github.com`；保持独立署名，不交叉使用邮箱。
- 修多个 issue 时，**每个 issue 单独一行** `Closes #N`，**禁止写成一行**：

```text
Closes #72
Closes #73
```

- 仅紧急情况可用 `git commit --no-verify` 跳过校验。

### 5.8 更新公告（release-notes）

**版本号怎么定（硬规则，别猜）：**

- **以 GitHub API 查到的最新 release 为基准**，不要看 `docs-site/release-notes/zh/` 里的文件名猜（那些可能是草稿/超前，也可能是遗留）。也不要用 `git tag` 里杂乱的遗留 tag 判断发布线。
- 查询：`curl -s https://api.github.com/repos/<owner>/<repo>/releases/latest` 取 `tag_name`（如 `v1.0.4`）；需要看预发布线时用 `releases?per_page=N`（含 `prerelease` 标记的 rc）。
- 下一个版本号 = 最新 release 的 patch/minor **加一**（如 `v1.0.4` → `v1.0.5`）。
- **动笔写公告 / 发版构建前，必须先问用户两件事**：① 本次版本号定多少（先给出基于 API 的推测值，如「最新 v1.0.4，下一个应是 v1.0.5」）；② 构建/发布**正式版（release）还是测试版（rc 预发布）**。这两项不确认不动笔、不构建发版产物。
- 若是多任务并行，`zh/<版本号>.md` 可能已存在，先查重再追加，不要盲目新建覆盖。

- 文件：中文公告 `docs-site/release-notes/zh/<版本号>.md`（GitHub Release 正文读取这份），英文公告 `docs-site/release-notes/en/<版本号>.md`；两者同名、逐条一一对应，文件名用纯版本号（如 `1.0.5.md`），不加 `v`。
- **中英文成对（硬规则）**：新增版本公告时 `zh/<版本号>.md` 与 `en/<版本号>.md` 必须同时提交；英文逐条对应中文，不合并、不拆分，行尾 `(#N)` 与 `@用户名` 原样保留。
- 默认不写标题、不写分类；正文直接从 `-` 列表开始，每个改动/每个已解决的问题单独一行。
- **一个编号只占一行（硬规则）**：同一个 issue 或 PR 的多个改动点**合并成一行**，绝不拆成两行（如查看器的动图播放与动态照片角标同属 #198，写一行而不是两行）。合并后若超出下面的字数上限，**精简用词压到上限内，而不是另起一行**。
- 每条 5–13 个汉字，长度自然浮动、不要固定成同一个字数；不写英文、不写括号，括号内也不补充说明（行尾的 `(#N)` 与 `@用户名` 除外，见下两条）。
- 编号放行尾，**必须用井号加数字并套括号 `(#N)`**，默认写对应 issue 编号，例如 `- 修复远端图片 (#173)`；没有对应 issue 的改动可以写本轮 PR 号，**不必强求 issue 编号**；不要把 `#N` 写在行首，不要漏括号。
- **作者署名（硬规则）**：只有「issue 作者本人又提交了实现它的 PR」时才署名 —— 在 `(#N)` 后面空一格直接写 `@用户名`，**不要加括号**，形如 `- 修复远端图片 (#173) @yhdmgf`。
  - 只开 issue、没有对应 PR 的（单纯提问题），保持原样只写 `(#N)`，不署名。
  - 署名就是 issue 作者本人那个账号，不要写别人的名字，也不要把 `@` 套进括号写成 `(@用户名)`。
  - 编号本身是 **PR 号**时不再补署名，避免同一个改动出现两个来源。
  - 用户名必须真实存在，写之前用 `gh api users/<用户名> --jq .login` 核对；拼错会变成 404 死链。
  - 行尾只允许两种后缀：`(#N)` 和 `@用户名`，除此之外不放任何说明文字。
- 默认不写 `> [!NOTE]`；只有确实需要升级提醒（迁移、签名、兼容性、必须手动安装）才加，保持一两行。
- 本轮关闭的 issue / PR 全部写进公告，一个不漏；没有对应 issue 的改动用本轮 PR 号。
- **时机（硬规则，一次推送，不二次推）**：① 改完功能直接写好本轮更新公告；② 核对提交人署名（见 5.7，提交作者 = 受理人）；③ **公告与代码一起 `git push` 开 PR，这一步就结束本地动作**（云端 PR CI 会自动构建冒烟、跑单测/迁移/插件/镜像对账，并把 debug APK 作为 artifact 上传）；④ 从 PR 页面 Artifacts 下载 `app-universal-debug` 交用户真机验证；⑤ **用户确认没问题后由用户手动合并**。顺序不得颠倒：**公告必须随代码一起进 PR**，不要开发中途提前推，也不要本地冒烟验证完才回头写公告。
- **推送前闸门（硬规则，不可跳过）**：**任何带用户可见改动（功能 / UI / 交互 / 工具行为）的代码，推送开 PR 时本轮关闭的 issue / PR 对应的更新公告必须已经写好并随代码一起提交推送。** 没有 `docs-site/release-notes/zh/<版本号>.md`（及对应的 `en/<版本号>.md`）就不得 `git push`、不得开 PR。只改文档 / 纯 typo / CI 配置等无用户可见变化的推送，可豁免本闸门。验收时把「公告已存在且覆盖本轮全部 issue / PR」当作与「CI 绿」同级的必过项；漏写即视为审核不通过，补齐后再推。
- 覆盖范围：上一个正式版本到现在；发版流程按 `zh/<版本号>.md` 读取。

### 5.9 代码质量准则

- **参考其他代码的样式**：编写前先读同目录 / 同 feature / 同 pattern 的已有代码，沿用其命名、格式、组织方式，保持全局一致，不凭空发明新写法。
- 遵循**“不要最简单，要最优解”**，保持**大局观**。
- 当前接到的只是**其中一个问题，并不是所有用户的问题**：通盘考虑整体架构与复用，不为一处改动引入局部最优而破坏整体；同时避免过度泛化，只解决本次问题范围。
- 文件读写用已有的文件工具，不用 `cat` / `sed` / `echo >` 代替。
- UI 尺寸必须“每个 dp 统一”：统一 token、统一密度缩放、禁止硬编码魔数。
- **变体扩展走注册表，枢纽文件冻结**：新增工具、消息卡片、设置分区、Provider 字段、插件清单贡献类型、插件 Hook 事件、App 初始化步骤等「变体」时，优先新增独立文件并在对应注册表登记，不要往 `AIAgentViewModel`、`SettingsViewModel`、`AgentRunManager` 等枢纽文件加分支或状态；确需改动枢纽时，代码审查要确认新逻辑确实属于该文件。修改超过 1,500 行的源码时同样先确认新增逻辑归属，行数由 `scripts/check-file-growth.py` 在 CI 中仅作提示、不作门槛。

---

## 六、数据库与迁移

Room：`feature/agent/data/local/database/AgentDatabase.kt` + 各 DAO。迁移分两套，**一个版本只能二选一**：

- **文件式（默认）**：`core/db/MigrationLoader.kt` 读 `app/src/main/assets/migrations/{VERSION}_description.sql`，由 `SqlScriptSplitter` 按语句切分（识别注释与字符串字面量，字符串里可放心写 `;`）；整段迁移包事务、任一条失败整体回滚，成功记入 `migration_history` 表。
- **AutoMigration**：纯 schema 变更（加列/建表/索引）可用 `@AutoMigration(from = N-1, to = N)` 编译期自动生成；改 entity 忘写迁移会直接编译失败；含数据清理/重命名/改约束的版本必须走文件式。

改 schema 三步：

1. 递增 `AgentDatabase.kt` 的 `SCHEMA_VERSION`（当前 63）。
2. 文件式：在 `app/src/main/assets/migrations/` 新建 `{VERSION}_description.sql`（如 `46_add_provider_multi_key.sql`），**编号必须连续**；AutoMigration：加注解，保证 `to == SCHEMA_VERSION` 且 `from` 衔接文件式最大版本。
3. 写入 DDL/SQL，启动时自动执行并记入 `migration_history` 表。

**跨分支冲突硬规则**：

- **发布即冻结**：已打 `v*` tag 的迁移文件内容与编号不可再改，补丁只能靠新增迁移修正。
- **合流后移**：RC/hotfix 若带数据库迁移，其迁移号一旦随 tag 发布即占用；合回 `main` 时，`main` 上所有编号 ≤ 已发布最大版本号的未发布迁移必须整体重编号到该上限之后（内容一字不改、编号连续），并同步递增 `SCHEMA_VERSION`。已发布号一律不可复用。
- **对账脚本**：`python3 scripts/check_migrations.py`（或 `./gradlew checkMigrations`）校验编号连续、`SCHEMA_VERSION` 一致、已发布迁移未被篡改/复用。**本地调试可跑，推送前闸门已取消，交由云端 PR CI 强制执行**（合流后未后移会被 CI 拦下）。

**迁移失败处理**：不得手改已发布迁移；新增修正迁移。

---

## 七、资产同步（硬规则）与变更影响矩阵

`app/src/main/assets/prompts/`（AI 提示词）与 `docs-site/docs/`（用户文档）是 AI Agent 的知识来源，必须与代码同步：

- **AI 工作流改动 → 同步 `prompts/`**：工具增删改名、参数签名变化、agent 行为或提示词逻辑调整，都要更新 `prompts/` 下对应文件（自行查找，不存在则新建）。
- **功能或工具变化 → 检查 `docs-site/docs/`** 是否有使用文档要更新。
- **UI 变化（新增页面、改交互、调布局、改文案）→ 必须更新 `docs-site/docs/`**；新增文档页同步加进 `docs-site/.vitepress/config.ts` 侧栏与 `docs-site/docs/guide/overview.md` 索引。
- **用户可见中文文案 → 必须进双语 `strings.xml`**：写入 `values/strings.xml`（中文）与 `values-en/strings.xml`（英文），代码用 `stringResource(R.string.xxx)` 引用。**禁止在 `.kt` 中硬编码中文 UI 文案。**
- **提供商预设只在仓库数据文件维护**：新增或调整内置 AI 供应商，**只改 `data/providers.json`**；**不要**同步改 `app/src/main/assets/providers.json`（内置兜底快照，随发版固化）与 `docs-site/` 文档。
- **容器镜像目录由脚本生成，禁止手改**：`data/container-images.json` 由 CI 跑 `scripts/sync-container-images.py` 生成；`app/src/main/assets/container-images.json` 是内置兜底快照，发版前用同一脚本刷新。增删发行版或改镜像源，改脚本配置或 `sources` 表，不要改生成结果。
- **文档目录约定**：`docs-site/docs/` 是文档唯一事实源，`guide/` 放功能说明、`advanced/` 放环境搭建与进阶教程。构建时由 `syncAiDocs` task 复制到 `assets/docs/`，AI 在容器内看到的是 `~/.aiverse/docs/{guide,advanced}/*.md`。**面向用户书写**：讲清怎么做、会看到什么、出错怎么办；变量名、错误码、内部实现路径属于 `prompts/`，别写进用户文档。
- **插件命名（硬规则）**：新建或重命名插件时，插件 ID 默认统一以 `aicode.` 开头，不要使用 `aiverse.` 前缀；历史 `aiverse.*` 插件保持兼容，不强制改名。
- **中英文文档必须同时写（硬规则）**：`docs-site/docs/` 下中文（`guide/`、`advanced/`）与英文（`en/guide/`、`en/`）一一对应，**改中文必须同步改英文，不允许只交一种语言**。改了 `guide/*.md` → 同步 `en/guide/` 对应页；改了隐私/协议 → 同步 `en/privacy.md`、`en/terms.md`；新增文档页 → 中英文成对新建，并同步加进侧栏（`.vitepress/config.ts`）与 `guide/overview.md`、`en/guide/overview.md` 索引。英文要语义对齐、术语一致，不是机翻堆砌。

**变更影响矩阵**：

| 改动类型 | 必须检查 |
|---|---|
| Agent 工具增删改 | `ToolRegistry`、权限策略、`assets/prompts/60-tools-and-paths.md`、docs |
| Room schema | `SCHEMA_VERSION`、迁移文件编号连续、`check_migrations.py` |
| UI/交互/文案 | `core/ui` 组件、theme token、双语 strings、`docs-site/docs/` |
| UI 尺寸/间距/圆角 | 每个 dp 统一走 `Spacing` / `Radius` / `UIDensityTokens.scale()`，禁止硬编码 |
| 内置供应商 | 只改 `data/providers.json` |
| 容器镜像 | 改脚本配置，不手改生成 JSON |
| 新依赖 | `app/build.gradle.kts`、许可证/体积/安全评估 |
| 签名/CI/flavor | 先发 RC，PR 流程中必须问用户 |

---

## 八、构建验证、分支、PR、Issue、发版（摘要）

### 8.1 构建与验证

**改完编译型代码（`.kt` / `.gradle.kts` / `AndroidManifest.xml`）→ 写好本轮更新公告（见 5.8）→ 一起推分支开 PR（或追加到既有 PR，见 8.3 第 0 条）→ 提 PR 后 `.github/workflows/pr-check.yml` 自动跑（也可到 Actions 页手动重跑本分支），跑单测 + 迁移对账 + 各项对账 + universal debug 编译冒烟 + 正式版密钥重签，并把签名后的 debug APK 作为 artifact 上传。本地不再强制冒烟，也不跑推送前闸门。** 本地 3GB 堆冒烟仅作可选的快速反馈。**CI 跟随 PR 自动跑，也可在 Actions 页手动重跑**；只改文档 / 资源文案的改动不强制跑。

**debug 包签名口径**：`pr-check.yml` 里 `build` 出的包只算「原始包」（artifact 名 `app-universal-debug-raw`）——AGP 在 `minSdk 26` 起默认不写 v1，只读 v1 的签名工具会显示「未签名」。同一个 workflow 里的 `sign` job 承接这一步：下载原始包 → 用正式版同一套密钥 `zipalign + apksigner` 重签 v1+v2+v3 → 上传 `app-universal-debug` 与 `apk-signature-info`。因为签名放在同一 workflow 里、跑在基准仓库上下文，Secrets 直接可用，不需要再拆一个 `workflow_run` 的独立 workflow；fork PR 会自动跳过 `sign`。**真机验证一律取 `app-universal-debug`**。

| 用途 | 命令 / 位置 |
| --- | --- |
| **日常验证（默认）** | 提 PR 自动触发 `.github/workflows/pr-check.yml`；要重跑到 Actions 页手动触发并选分支 |
| `PR 检查` 执行内容 | 单测 `:app:testUniversalDebugUnitTest`（`UNIT_TEST_SHARDS` 个分片矩阵并行，每片 `-PkoverDisabled=true`）+ 编译冒烟 `:app:assembleUniversalDebug` + Android lint（`workflow_dispatch` 手动触发时才跑，历史 error 暂不阻断）+ 插件 / Web UI 类型检查与生成物对账（`frontend-checks` job）+ 迁移对账 + 插件 / 镜像脚本对账 + `sign` job 重签，最后上传 `app-universal-debug` / `apk-signature-info` / `unit-test-reports-shard-N` / `android-lint-report`；Kover 覆盖率门禁 `koverVerifyUniversalDebug` CI 不跑（需要时本地手动全量执行） |
| 取真机验证包 | 同一次 `PR 检查` run 的 Artifacts → `app-universal-debug`（已用正式版同一套密钥重签 v1+v2+v3；`apk-signature-info` 是 `apksigner verify` 输出） |
| 本地可选冒烟（仅快速反馈，非闸门） | `./gradlew :app:assembleUniversalDebug`（容器内务必 3GB 堆 + `sh gradlew`） |
| 本地手动跑单测 / 迁移对账（仅调试） | `./gradlew :app:testUniversalDebugUnitTest`（建议也带 3GB 堆）/ `python3 scripts/check_migrations.py` |
| 发版构建 APK / AAB | `./gradlew assembleRelease` / `./gradlew bundleRelease`（由 `android-release.yml` 在打 tag 后执行） |

- **别用聚合任务做日常验证**：`assembleDebug` / `assembleRelease` / `test` / `build` 都会跨三个 flavor 全跑，耗时极长。
- 容器内耗时构建必须用 `terminal` + `notify=true`，不要反复读输出、不要轮询。

### 8.2 分支工作流（硬规则：功能一律走 PR，禁止直推 main）

- **所有功能 / UI / 多文件改动 / 架构重构 / 补单测** → **禁止直接 `git push origin main`**。必须：从最新 `origin/main` 拉一个**独立分支**（命名 `feat/xxx` / `refactor/xxx` / `fix/xxx`，一个功能或一批相关改动一个分支）→ 提交 → `git push` → 从该分支开 PR 合回 `main`。
- **分支命名**：动手前先定分支名，`feat/<模块>-<简述>` 风格；不要把不相关的改动堆进同一个分支。
- **一次任务只创建一个分支**：本轮要处理的多个 issue / 问题，统一在**同一个分支**上完成，**不要为每个问题单独开分支**。多个问题通过**多次提交**区分——每个 issue（或每类相关改动）单独一个 commit（各自 Conventional Commits 中文描述 + 受理人署名 + 单独一行 `Closes #N`），最后从这一个分支统一开**一个 PR** 合回 `main`。
- **日常 bug 修复 / CI 与构建配置 / 纯文档 / 资源文案** → 同样优先走独立分支 + PR；仅**紧急线上修复**（hotfix）且经用户同意才可直推 `main`。
- **预览版热修复** → 从该 RC Tag 拉 `hotfix/xxx`，仍走 PR。
- **分支白名单（清理时永不列为可删候选）**，分两类：
  - **永久白名单（仅这两个，永不删）**：`main`（主干）、`data`。无论何时都不参与清理。
  - **临时白名单（仅一个：当前刚创建的工作分支）**：就是当下正在干活的那个功能分支（例如本轮的 `pr`）。干活期间受保护不删，但 **PR 合并回 `main` 后它就完成使命，应在清理时删掉**（删前仍走 8.2.1 问用户）。
  - 除上述两类（最多三个分支）外，**其余所有分支一律视为可清理候选**，清理时全部列出问用户。

### 8.2.1 分支清理（删分支前必问用户，多选）

- 在**创建新功能分支前**（推荐时机，顺手清理旧分支）或**PR 合并后**，若存在可清理分支，**必须先询问用户**，不得自动删除。
- **罗列候选**：`git branch --format='%(refname:short)'` 与 `git branch -r --format='%(refname:short)'`，**排除**：永久白名单 `main` / `data`、当前临时工作分支、当前所在分支、`HEAD` 指针、`upstream/*`，以及仍被开放 PR / 未合并工作占用的分支，把**剩下的分支全部列出**。
- **用多选让用户挑要删哪些**（`askUserQuestion`，`multiSelect: true`），列出每个分支的最近提交/用途便于判断。未选中的**一律不删**。
- 本地与远程同步清理：选中后 `git branch -d <branch>` + `git push origin --delete <branch>`；仅合并过的分支用 `-d`，未合并需 `-D` 前先向用户确认。

### 8.3 PR 合并流程

**推 PR 前写好公告，验证与合并以云端 CI 为准，不用 `gh pr merge` 在本地强合。**

0. **推送落点：追加到既有 PR，不要另开新 PR（硬规则）**。审核某个 PR 时发现问题、或对本次已推送改动做补充修正，一律 `git push origin <该 PR 的 head 分支>`，把修复追加到**同一个 PR**，不要单独新建 PR。判断口径：改动与该 PR 已有内容**相关**（同一批 issue / 同一主题 / 审核发现的回归或遗漏）→ 追加；改动是**新功能或与现有 PR 无关的新问题** → 才开新分支、新建 PR。**追加的这些补充提交（审核修复、CI 修错、编译报错修、文档/公告补充）不再重复写 `Closes #N`**：`Closes #N` 只出现在本轮真正实现该 issue 的那个主提交里（PR 里有一处即可，合并时自动关闭），后续追加提交的 message 只写改动本身、不带 `Closes #N`，避免每个提交都堆一个 issue 标签。**云端 PR CI 会在推送后自动跑单测 + 迁移对账 + 编译冒烟并上传 APK 产物，有问题会通知，本地不要再跑推送前闸门。**
1. **摸状态**：`git fetch origin` → `gh pr view <N> --json state,mergeable,mergeStateStatus,headRefName,changedFiles` + `gh pr checks <N>` → `git rev-list --left-right --count origin/main...main`。fork PR 的 Vercel 必报 `Authorization required to deploy` 属正常，只看 `Build & Test` 是否 pass。
2. **拉到本地**：`git fetch origin pull/<N>/head:pr-<N>`。勿用 `gh pr checkout`。
3. **审查**：`gh pr diff <N> > /tmp/pr<N>.diff` 通读。PR 描述与 CodeRabbit 结论都不算证据，逐项落地核实：新依赖、`R.string` 双语存在、组件签名与调用点、是否复用既有实现、安全面、资产同步、迁移对账、每个 dp 是否统一走 token、超范围改动。
4. **预演冲突**：`git merge-tree --write-tree --name-only main pr-<N>`。
5. **推送开 PR（本地到此为止，一次推完）**：公告（见 5.8）已随代码写好、提交人署名核对无误（见 5.7）后，`git push origin <功能分支>` 开 PR。**云端 PR CI 自动构建冒烟 + 跑单测/迁移/插件/镜像对账，并把 debug APK 作为 artifact 上传。本地不再临时分支 merge、不冒烟出包、不推 main。**
6. **云端出包 + 真机验证**：推 PR 后云端 CI 自动构建 universal debug APK 并上传 artifact。动了 UI 或交互的 PR，从 PR 页面 CI run 的 Artifacts 下载 `app-universal-debug`，交给用户真机验证，**用户确认无误后才合并**，不要跳过真机直接合。内存紧张时不要本地冒烟出包，直接用云端产物。
7. **CI 结果回传 + 合并（默认用户手动）**：CI 失败时把失败日志回传主会话，定位修复后 `git push origin <该 PR 的 head 分支>` 追加到同一 PR 重跑；**CI 全绿且用户真机通过即结束本轮，由用户在 GitHub 页面手动合并 PR**（远端为合并后的真源，本地不再 `git merge` 推 `main`）。
8. **收尾**：确认 PR 已合并（远端）后，`git pull origin main` 同步本地；如走了本地临时分支 `merge/pr-<N>` / `pr-<N>` 则 `git branch -d` 清理。不动 stash 与未跟踪文件。

**CI 结果回传**：PR CI 跑完会自动通知。**失败时把失败日志 / 报错发给主会话，定位后修复并追加推到同一 PR 重跑；CI 全绿且用户真机验证通过即结束本轮，等用户手动合并。**

**必须停下来问用户**：本地 `main` 有未推提交／预演有冲突／PR 含数据库迁移或构建、CI、签名改动／审查发现超范围改动或质量问题／编译或单测失败。

### 8.4 Issue 审查

1. 通读 issue，提炼诉求、验收标准、模块、优先级；issue 提案只是建议，不得直接采纳。
2. 阅读相关真实代码，确认描述是否属实、影响面多大；事实以核实过的代码为准。拿不准用 `websearch` / `webfetch` 查官方文档与社区实践。
3. 评估是否合适：是否符合分层、是否重复造轮子、是否触碰硬约束、风险面。
4. 给出至少一个平替方案并对比，推荐结论；需要用户取舍时用选择题征询。
5. 输出报告：结论、理由、代码位置、方案对比、下一步；不落盘除非用户要求。

### 8.5 发版（摘要）

- 版本号唯一事实源是 Git Tag / Commit，无需手写。
- 含新功能/行为变化、构建链路/签名/flavor/CI、容器镜像/PRoot/ABI 改动 → **必须先发 RC**；纯文档/typo/资源文案可直接正式；纯 bug 修复小改可直接正式，触碰启动或容器仍先 RC。
- 打 Tag 前按需执行 `python3 scripts/update-models-dev-assets.py`；失败非零退出则跳过，不重试不手改。
- **严禁在 `feat/*` / `refactor/*` 上打 Tag 发版**，必须先合入 `main`。
- hotfix 从 RC Tag 拉，勿从最新 `main` 拉；hotfix 带迁移时发布即冻结，合回 `main` 先跑 `check_migrations.py`。

---

## 九、安全规则（显性化）

- 禁止外发凭据 / token / 私钥 / 签名文件内容。
- 命令拼接必须转义，禁止把用户输入直接拼进 shell。
- 可疑网络请求、上传、遥测、第三方 SDK 必须核实来源与用途。
- 备份、凭据、注入容器、签名、CI 相关改动需额外审查，并在 PR 中标注。
- PR 审查必须检查安全面；发现凭据外发、命令注入、可疑请求，直接不通过并交用户定夺。

---

## 十、工具边界

- 文件读写用已有文件工具，不用 `cat` / `sed` / `echo >` 代替。
- 短时、一次性查询/检查用 `Bash`；长任务、常驻服务、交互式任务用 `terminal`（`start` + `notify=true`；查看用 `read` / `send`）。
- 搜索优先 `rg`。
- 不反复读同一日志；不循环查进程；不轮询子代理状态。
- 子代理完成后自动通知，主会话收到通知后读一次结果即可。

---

## 十一、优先补强与一句话心智模型

**优先补强三条**：

1. **状态查询禁令 + 允许/禁止动作清单 + 超时只诊断一次**；
2. **子代理 prompt 模板 + 预期产出契约 + 最多 5 个分批调度**；
3. **完成定义 DoD + 变更影响矩阵 + 每个 dp 统一规则**。

**一句话心智模型（合并修订）**：

> **垂直按 feature 切、水平按 DDD 分层；domain 是核心不依赖外层；跨 feature 共享下沉到 core；Agent = prompts 注入 + ToolRegistry 注册工具 + 权限引擎管控 + provider 适配 + Room 持久化；UI 一律复用 core/ui 组件与 theme token，每个 dp 统一走 Spacing / Radius / UIDensityTokens.scale()、禁止硬编码魔数；改动先自检专家模式，无法确认即按非专家只读；再按「探索→编写→解冲突→审核+编译」四阶段派子代理并行推进，子代理全局最多 5 个、超出分批；子代理与编译构建等异步任务完成后会自动通知，禁止用指令轮询 task read / 反复读 terminal 输出，超时只诊断一次；构建覆盖 3GB 堆、OOM 重跑仍失败查聚合任务；迁移失败不手改已发布迁移、新增修正迁移；冲突无法解决停下问用户；审核不通过改完再审直到通过；提交每 issue 一行 Closes；代码参考已有样式求最优解保大局观。任何改动先问「这动了哪个 feature 的哪一层，触发哪些资产同步硬规则」。**