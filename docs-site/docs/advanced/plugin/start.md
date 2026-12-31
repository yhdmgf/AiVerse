---
description: "AiVerse 文档「入门与交付：安装、打包与排错」：一个插件就是一个目录，根目录放 plugin.json："
---

# 入门与交付：安装、打包与排错

## 包结构与安装限制

一个插件就是一个目录，根目录放 `plugin.json`：

```text
demo-kit/
├── plugin.json          # 唯一入口声明
├── dist/main.js         # runtime 入口（有 tools / hooks / sessionSources / sessions / 动作入口时）
├── schemas/echo.input.json
├── pages/panel.html     # 页面入口
├── skills/hello/SKILL.md
├── agents/reviewer.md
└── mcp/context.json
```

目录名随意，但**安装目录名取清单 `id`**，引用路径一律相对包根。

### 路径约束

清单里所有指向包内文件的值（`runtime.entry`、`dependencies.file`、`inputSchema`、`file`、`page`、`pageFile`、`icon` 图片路径、`configPage`、overlay 的 `page`，以及主题 JSON 和主题图片路径）都必须满足：

- 非空，长度 ≤ 200，以 `/` 分割后层级 ≤ 8；
- 不以 `/` 开头，不含 `\`、控制字符；
- 每一段都不能为空、不能是 `.` 或 `..`。

此外按类型限定后缀：页面 `.html` / `.htm`，技能与子代理 `.md`，工具 schema、MCP 与主题 JSON `.json`，JavaScript 入口 `.js` / `.mjs` / `.cjs`，Python 入口 `.py`，npm 依赖文件 `.json`，pip 依赖文件 `.txt`，主题图标 / 图形 `.png` / `.webp`，主题背景 `.png` / `.jpg` / `.jpeg` / `.webp`。安装时还会检查文件真实存在、且位于包内（不越界）。

### 压缩包限制

安装时逐条校验，任意一项超出即拒绝整个包：

| 项 | 上限 |
| --- | --- |
| 压缩包 | 64 MiB |
| 条目数 | 2000 |
| 单个条目 | 32 MiB |
| 解压后总大小 | 128 MiB |
| 条目名 | 不得重复（含仅大小写不同）；不得越界 |

ZIP 里的符号链接与权限位被忽略，所有条目以普通文件写出。按内容类型的单文件上限：

| 内容 | 上限 |
| --- | --- |
| `plugin.json` | 256 KiB |
| 运行时入口 | 2 MiB |
| 页面 HTML（工作区工具 / 槽位 / 浮层 / 配置页） | 2 MiB |
| 编辑器补全词表 JSON | 256 KiB |
| 编辑器 TextMate 语法 JSON | 2 MiB |
| 技能 / 子代理 Markdown | 512 KiB |
| 工具 JSON Schema | 256 KiB |
| MCP 配置 | 256 KiB |
| 清单图标位图 | 256 KiB |
| 主题 JSON | 128 KiB |
| 主题图标 / 图形图片 | 256 KiB |
| 主题背景图片 | 4 MiB |

## 打包、安装、侧载与依赖

### 打包

```bash
cd demo-kit
zip -r ../demo-kit-1.0.0.zip .          # 注意末尾的 .
python3 -c "import shutil; shutil.make_archive('../demo-kit-1.0.0', 'zip', '.')"
```

压缩包根目录必须直接有 `plugin.json`；若打开后看到的是 `demo-kit/plugin.json`，说明多嵌套一层。建议排除 `node_modules`、`.git`、`.venv`、构建缓存与本地测试数据。

### 安装

「设置 → 插件 → 右上角 +」支持导入本地 `.zip`，也支持从 GitHub 仓库地址（`owner/repo` 或仓库链接）解析 Release 里的 `{id}_{version}.zip` 资产，或直接粘贴插件包 / Release 资产直链：解压校验 → 安装预览（列出全部贡献与授权项）→ 确认 → 写入 `plugins/<id>/`。同一 `id` 的新版本覆盖安装；停用只关闭能力、不删数据；卸载删除插件目录与 `plugins/data/<id>/`（即 `data://`）。也可在文件管理器中用「打开方式」打开 `.zip` 插件包、在浏览器或其它应用中打开插件链接（插件包直链、GitHub 仓库或 Release 页面）、或在其它应用把 `.zip` 插件包或含插件链接的文本分享给 AiVerse，直接进入同一导入流程。从仓库导入时只取非草稿 Release 里的 `{id}_{version}.zip`：同一插件优先正式版（Release 未标预发布且版本号不含预发布后缀），没有正式版才回退预发布版，并在所选范围内取最高版本；下载后还会校验包内清单的 `id` / `version` / `repository` 与所选资产及仓库一致，不一致拒绝安装。

### 开发者侧载

1. 「设置 → 插件 → 右上角设置」开启「开发者侧载」；
2. 把项目目录放进容器的 `~/.aiverse/plugin-dev/<项目目录>/`（宿主侧为 `filesDir/aiverse/plugin-dev/`，始终在本机），每个目录须含 `plugin.json`。本地模式下可以直接让 AI 在这个目录里创建项目；
3. 回到插件页「开发中」标签，打开列表右侧开关：尚未登记的项目会先登记开发目录、按插件设置里选定的包管理器（默认 npm，可切换 pnpm）安装依赖并按需构建，再启用；清单无效的项目开关不可用。项目详情未登记时按钮为「安装」，登记后为「重载」与「卸载」。保存文件自动重载，下拉可重新扫描。

开发版直接读取开发目录，不打包成 zip；`.git`、`node_modules`、`.venv`、`dist` 等目录不参与变更检测。侧载不参与在线更新。该目录始终在本地容器中，远程 SSH 模式下也需把项目同步到这里，而不是远端服务器的 home。

### 准备依赖

声明了 `runtime.dependencies` 时，插件详情出现「准备依赖」。宿主在 `dependencies/.staging/` 中执行固定命令（不接受插件传入），成功后按工具处理依赖目录：

| tool | 准备方式 |
| --- | --- |
| `npm` | 生成仅含生产 `dependencies` 的 `package.json`。默认使用 npm：执行 `npm install --no-save --package-lock=false --no-audit --no-fund`，按 `aiverseDir/dependencies/<pluginId>/<fingerprint>` 缓存并软链到插件目录。切换为 pnpm 后执行 `pnpm install --prod --no-frozen-lockfile`（同目录有 `package-lock.json` 且没有 `pnpm-lock.yaml` 时先执行 `pnpm import`），成功后将 `node_modules` 直接移入插件安装目录，并在其中记录依赖指纹；包文件由容器全局 pnpm store 硬链接共享。 |
| `pip` | `python3 -m venv .venv && .venv/bin/pip install --disable-pip-version-check -r <file>`，按插件与指纹缓存 `.venv` 后软链到插件目录。 |

插件设置里的「插件依赖包管理器」默认是 npm，老用户没有该设置时也按 npm 处理；可切换为 pnpm 以使用容器全局 store 共享。切换只影响之后的依赖准备和开发构建，不会自动重装已安装插件。pnpm 模式下插件安装目录里的 `node_modules` 是真实目录（不是指向宿主缓存的软链），插件版本替换后需要重新点一次「准备依赖」，但会直接复用容器全局 store，通常无需重新下载；npm 模式下 `node_modules` 可能是指向宿主缓存的软链。不要将 `node_modules` / `.venv` 打包进发布 zip。容器缺少 Node.js 或 python3 / venv 时会提示去终端「环境安装」；环境安装会随 Node.js 自动安装 pnpm，选择 pnpm 但缺少或不可执行时也会尝试用现有 npm 自动安装（固定 pnpm 10 并通过 `pnpm --version` 校验；pnpm 12 起的原生二进制在 Android PRoot 容器内可能无法执行），失败再尝试 corepack 准备 pnpm 10，仍失败时提示切回 npm。完整规则见[依赖准备](/advanced/plugin/tools-runtime#依赖准备)。

## 商店、索引与更新

### 索引来源

商店索引地址可在插件设置里添加（支持多个来源），默认指向 `https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json`。索引直连拉取，不套镜像；`index.json` ≤ 2 MiB，`schema_version` 必须为 1，条目 ≤ 5000，`id` 全表唯一且符合插件 ID 规则。

| 条目字段 | 约束 |
| --- | --- |
| `id` | 合法插件 ID；在整份索引中唯一 |
| `name` / `description` | 本地化文本，≤ 120 / 2000；可写字符串或语言映射（≤ 16 种语言） |
| `author` | 正则 `^[\p{L}][\p{L}\p{N}_-]{0,31}$`，允许中文；安装时清单 `publisher` 必须与它一致 |
| `repository` | `https` 且主机为 `github.com` |
| `version` | 合法语义化版本，不带 `v` 前缀 |
| `min_app_version` | 合法语义化版本；高于当前 App 版本时商店标记为「不兼容」、不可安装 |
| `min_plugin_api_version` | 可选，合法语义化版本；商店详情页展示为「最低插件接口版本」 |
| `logo` / `homepage` | 必须 `https` |
| `icon` | 可选，内置图标名 |
| `license` | 可选 |
| `tags` | ≤ 4 个且不重复；当前 App 识别 `provider` / `tool` / `skill` / `agent` / `mcp` / `ui` / `integration` / `other`，未知标签（包括索引仓库 schema 中的 `editor`）会归入 `other` 而不是拒绝索引 |
| `package_url` | 可选，插件包直链；有值时跳过仓库 Release 查询 |

> 索引仓库 `yhdmgf/aiverserules` 的 `schema/index.schema.json` 额外约束了字段长度、`id` / `author` 的 ASCII 小写格式、仓库 URL 和标签枚举（含 `editor`，且填写时至少 1 个）；实际发布时以该 schema 与 `scripts/validate_index.py` 的校验结果为准。App 解析器对正文中的中文 `author`、`icon` 与未知标签更宽容，但 `version` / `min_app_version` / `min_plugin_api_version` 仍会校验为合法语义化版本，任一项非法会使整份索引解析失败。

「官方」标记按 `author` 是否在官方白名单判定，不是 tag。

### 下载与安装

有条目 `package_url` 时直接下载；否则依次尝试两层：先通过 GitHub Releases API 在该插件仓库的 release asset 里找 `{id}_{version}.zip`（兼容 AiCode 插件生态的发布方式，tag 格式不限），找不到再通过 GitHub Contents API 在**该插件仓库 main 分支的 `packages/` 目录**找同名文件（条目无 `version` 时取 `{id}_*.zip` 中最高版本）。包下载按插件商店设置的镜像前缀加速，默认 CDN 节点，失败依次回退备用节点与直连；镜像地址留空则直连，压缩包 ≤ 64 MiB。安装前校验清单 `publisher` 必须等于条目 `author`，清单 `repository` 必须与条目一致，否则拒绝。

### 上传到商店

商店上架通过向索引仓库 [yhdmgf/aiverseRules](https://github.com/yhdmgf/aiverserules) 提交 Pull Request 完成，App 内没有上传入口。索引仓库**只维护 `index.json`**，不存放插件源码、安装包或图标；插件源码与安装包由各插件的源码仓库维护，并通过该仓库的 Release 发布 `{id}_{version}.zip`。文件名中的 `id` 第一段须为作者名、不能以 `aiverse` 开头；官方插件发布到 [yhdmgf/aiverse-plugins](https://github.com/yhdmgf/aiverse-plugins) 的 Release。

**仓库结构**

```text
aiverseRules/
├── index.json                    # 插件索引（schema_version + plugins 数组）
├── schema/index.schema.json      # 索引 JSON Schema
├── scripts/
│   ├── validate_index.py         # 本地与 CI 共用的索引校验
│   ├── sync_upstream.py          # 从上游索引同步版本（只升不降）
│   ├── update_stats.py           # 采集热榜快照到 data 分支
│   └── test_*.py                 # 对应测试
└── .github/workflows/
    ├── validate-index.yml        # 推送 / PR 自动校验索引
    ├── sync-upstream.yml         # 定时同步上游索引
    └── update-stats.yml          # 定时刷新热榜
```

`main` 分支只有索引与校验工具；热榜数据在独立的 `data` 分支（`stats.json` 给客户端、`stats-state.json` 给采集脚本），不随 `main` 变化。

**提交流程**

1. 在插件自己的源码仓库准备代码，按 `runtime.entry` 打包为 `{id}_{version}.zip`（zip 根目录直接是 `plugin.json`，不要多套一层目录），并打 tag 创建 GitHub Release，把包作为 Release 资产上传。
2. Fork 索引仓库并克隆到本地：

   ```bash
   git clone https://github.com/<你的用户名>/aiverseRules.git
   cd aiverseRules
   ```

3. 在 `index.json` 的 `plugins` 数组里新增或更新一条（字段约束见[索引来源](#索引来源)）。新增条目必须追加到数组末尾；一个上架 PR 最多只能新增、更新或删除一个插件。
4. 建分支提交并推送，然后向 `main` 发起 PR：

   ```bash
   git checkout -b feat/add-<插件id>
   git add index.json
   git commit -m "feat(plugin): 新增 <插件id> v1.0.0"
   git push origin feat/add-<插件id>
   ```

**CI 自动检查**

推送到 `main` 或提交 PR 时，`.github/workflows/validate-index.yml` 会运行 `scripts/validate_index.py`：

| 检查项 | 内容 |
| --- | --- |
| 索引格式 | `index.json` ≤ 2 MiB；符合 `schema/index.schema.json`；`schema_version` 固定为 1；`plugins` 为数组；`id` 唯一 |
| 条目约束 | `id` / `author` / `repository` 格式合法；`name` / `description` 非空且语言标签合法；`tags` 数量 ≤ 4 且不重复；版本符合 semver |
| 仓库与 Release | `repository` 指向 GitHub 仓库；`version` 对应的 Release 资产 `{id}_{version}.zip` 存在 |
| 包内清单比对 | 包内 `plugin.json` 的 `id` / `version` / `publisher` / `repository` 必须与索引条目一致；直链条目（`package_url`）同样比对 `repository` |

本地可先运行 `python3 -m pip install jsonschema`，再设置 `GITHUB_TOKEN` 后执行 `python3 scripts/validate_index.py`。

**发布要求**

- 索引 `id` 第一段是 `author`，包内 `plugin.json` 的 `publisher` 必须与 `author` 一致；清单 `repository` 必须与索引 `repository` 一致（客户端安装时也会比对，不一致直接拒绝）。
- Release 资产文件名固定为 `{id}_{version}.zip`；同一个仓库可以发布多个插件资产。
- 只声明插件实际需要的能力，不申请与功能无关的权限。
- 更完整的发布规范见索引仓库的 `README.md` 与 `schema/index.schema.json`。


### 更新

App 启动后静默检查所有已安装插件（逐来源，单个来源失败只跳过）；检测到可升级版本时聊天页底部出现「检测到 N 个插件可更新」提示条；插件管理页「已安装」标签提供「全部更新」，串行完成下载 → 预览 → 校验 → 安装，单个失败不阻断其余。在线更新依赖 `version` 变化，发布新版本务必递增。商店列表变更后需下拉刷新。

## 排错对照表

| 现象 | 常见原因 |
| --- | --- |
| 压缩包根目录里没有 `plugin.json` | 打包多嵌套了一层目录 |
| `UNSUPPORTED_FIELD` / `UNSUPPORTED_CONTRIBUTION` | 清单里有不存在的键；宿主不忽略未知字段 |
| `FIELD_MISSING: runtime` | 有 tools / hooks / sessionSources / sessions / executionBackends / workflows，或 uiEntries 带 handler，却没声明 `runtime` |
| `FIELD_INVALID: contributes` | 写了 `contributes` 但所有贡献项均为空 |
| `FIELD_INVALID: *.mode` | hook 的 `mode` 与事件模式不一致 |
| `FIELD_MISSING: contributes.backup` | 声明了 `backup.*` 事件或 `backup.data` 槽位却没声明 `backup` |
| `FIELD_MISSING: contributes.hooks` | 声明了 `backup.data` 却没有 `backup.export.before` hook |
| `FIELD_INVALID: uiEntries[i]` | `page` 与 `handler` 不是恰好一个；`settings.*` 写了 handler；动作槽写了 page；`backup.data` 带了 page / handler / confirm |
| `FIELD_INVALID: uiEntries[i].slot` | 同一槽位超过 2 条（`backup.data` 超过 1 条） |
| `API_INCOMPATIBLE` | `pluginApi` 范围不包含 `1.1.0` |
| `FILE_MISSING` | 清单引用的文件不存在或不在包内，注意大小写 |
| `CONTENT_INVALID` | 技能 / 子代理正文为空；子代理声明了 `provider` / `model`；schema 根不是 `type: object`；MCP 文件无 server；文件超过类型上限 |
| `PLUGIN_RUNTIME_UNAVAILABLE` | 容器未安装 / 未初始化，先用「终端」初始化 |
| `METHOD_UNKNOWN` | 调用了不存在的 `host.*`；用 `npm run check:host-methods` 对账 |
| `MODEL_ACCESS_NOT_DECLARED` / `SHIZUKU_NOT_DECLARED` / `SSH_NOT_DECLARED` / `OVERLAY_NOT_DECLARED` | 未声明对应授权型贡献 |
| `SHIZUKU_NOT_READY` / `SHIZUKU_NOT_AUTHORIZED` / `SSH_NOT_AUTHORIZED` / `OVERLAY_SYSTEM_PERMISSION_MISSING` | 使用者未在插件详情开启授权，或系统条件不满足（Shizuku 未运行、App 无悬浮窗权限） |
| `OVERLAY_LIMIT` / `OVERLAY_DENIED` / `OVERLAY_NOT_FOUND` / `SURFACE_NOT_FOUND` | 浮层窗口超过每插件 3 个或全局 8 个、窗口不属于本插件、overlayId 不存在，或 surface id 不存在 |
| `TOO_LARGE` / `PATH_DENIED` / `PATH_INVALID` | 文件超过读写上限、试图修改根目录、路径含非法段 |
| `TOOL_NOT_ALLOWED` | 经 `tools.execute` 调用了 `plugin__` 工具或需要会话的工具 |
| `REPOSITORY_MISMATCH` / publisher 校验失败 | 商店条目与包内清单的 `repository` / `author` 不一致 |

日志：进程启动、调用失败、hook 超时与熔断、浮层创建失败都写入应用日志，「设置 → 日志」搜索插件 ID 或 `Plugin`。handler 返回 `logs` 可主动写日志。修改 `plugin.json` 后需重载或重新导入，宿主不监听已安装插件的清单变化。
