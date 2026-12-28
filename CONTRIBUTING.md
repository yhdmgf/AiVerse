# 贡献指南

感谢你愿意为 AiVerse 做出贡献！无论是提交代码、完善文档、反馈问题、测试新版本，还是在社区里帮助其他用户，都是对项目非常重要的支持。

本文面向所有参与者，说明如何报告问题、参与开发、提交 Pull Request，以及合并后如何出现在应用内贡献者墙。开始之前，请先阅读 [行为准则](CODE_OF_CONDUCT.md)；参与本项目即表示你同意遵守该准则。

## 联系方式

- **项目邮箱**：[qlqqyx@qq.com](mailto:qlqqyx@qq.com)
- **GitHub Issues**：<https://github.com/yhdmgf/AiVerse/issues>
- **GitHub Pull Requests**：<https://github.com/yhdmgf/AiVerse/pulls>
- **QQ 交流群**：<https://qm.qq.com/q/468hF5S7Ek>（群号：1139652342）
- **安全问题**：请勿公开提交，按 [安全政策](SECURITY.md) 私密报告，或发送邮件至 [qlqqyx@qq.com](mailto:qlqqyx@qq.com)

一般使用问题、功能讨论可以先在 Issue 或 QQ 群中沟通；涉及账号、密钥、漏洞细节或行为准则举报的内容，请使用私密渠道。

## 你可以如何贡献

- **代码**：修复 Bug、实现功能、补充单元测试、改进性能与稳定性；
- **文档**：修正错别字、补充使用说明、完善开发文档、改进中英文翻译；
- **测试**：安装 RC / Beta / PR 构建包，反馈复现步骤、日志和截图；
- **问题整理**：帮助确认重复 Issue、补充环境信息、验证旧问题是否仍然存在；
- **插件与生态**：开发插件、完善插件示例或文档；
- **设计与其他**：界面设计、图标、文案、翻译、社区答疑等。

不确定某件事是否适合贡献？可以先开 Issue 或发邮件讨论，避免做了大量改动后才发现方向不一致。

## 报告问题与提出建议

### Bug 反馈

请使用仓库的 [Bug 反馈模板](https://github.com/yhdmgf/AiVerse/issues/new/choose)，并尽量提供：

- AiVerse 版本号（设置 → 关于 中查看）与安装包类型（`armsolo` / `x86solo` / `universal`）；
- 设备型号、Android 版本，以及使用的是本地容器、远程 SSH 还是 Shizuku；
- 最小复现步骤、预期结果和实际结果；
- 必要的日志、截图或录屏（请先移除 Token、Cookie、账号等敏感信息）；
- 已尝试过的排查方式（例如升级到最新版、切换运行模式、清理缓存）。

提交前请先搜索已有 Issue；如果问题在最新正式版或最新 RC 中已经修复，请先升级后再验证。

### 功能建议

功能建议请先搜索已有 Issue，再说明：

- 你遇到的具体场景和痛点；
- 期望的行为和使用流程；
- 是否可以通过插件实现；
- 是否愿意参与实现或测试。

AiVerse 优先通过插件扩展能力。请在确认功能无法或大部分无法通过插件实现后，再提出主程序改动。

### 安全问题

**不要通过公开 Issue、PR、Discussion 或 QQ 群披露漏洞细节或 PoC。** 请按照 [安全政策](SECURITY.md) 通过 GitHub Security Advisories 私密报告，或发送邮件至 [qlqqyx@qq.com](mailto:qlqqyx@qq.com)。

## 开发环境与第一次运行

### 1. 准备工具

- JDK **17**（推荐 Temurin）；
- Android Studio，或 Android SDK Command-line Tools；
- Android SDK Platform **36**、Build-Tools **35.0.1**、NDK **27.0.12077973**（NDK 可在首次构建时自动下载）；
- Git；只有修改插件 SDK 或脚本时才需要 Node.js / Python；
- 使用仓库自带的 `./gradlew`（Gradle 8.14），不要使用系统全局 Gradle。

更完整的工具链、构建类型、签名和 CI 说明见[开发指南](docs/development-guide.md)（[English](docs/development-guide.en.md)）。

### 2. 获取代码并创建分支

```bash
# 先在 GitHub 上 Fork，然后克隆自己的 Fork
git clone https://github.com/<你的 GitHub 账号>/AiVerse.git
cd AiVerse

# 添加上游仓库，方便以后同步 main
git remote add upstream https://github.com/yhdmgf/AiVerse.git
git fetch upstream
git checkout -b feat/your-change upstream/main
```

如果你只是本地体验，也可以直接克隆主仓库：

```bash
git clone https://github.com/yhdmgf/AiVerse.git
```

### 3. 配置 Android SDK

在仓库根目录创建 `local.properties`（该文件已被 gitignore）：

```properties
sdk.dir=/path/to/Android/Sdk
```

用 Android Studio 打开项目并 Sync，选择 `universalDebug` 变体运行即可；也可以使用命令行：

```bash
# 编译调试包
./gradlew :app:assembleUniversalDebug

# 运行单元测试
./gradlew :app:testUniversalDebugUnitTest
```

内存较小（≤ 8 GB）的机器可以限制 Gradle 堆内存：

```bash
./gradlew :app:assembleUniversalDebug \
  -Dorg.gradle.jvmargs="-Xmx3072m -XX:MaxMetaspaceSize=768m -XX:+UseParallelGC"
```

请避免直接运行 `assembleDebug`、`build`、`test` 等会同时构建三个 flavor 的聚合任务。

### 4. 安装并打开 App

编译产物位于 `app/build/outputs/apk/universal/debug/app-universal-debug.apk`，可以安装到模拟器或真机：

```bash
adb install -r app/build/outputs/apk/universal/debug/app-universal-debug.apk
```

debug 包使用 `com.aiverse.debug`，可以和正式版共存。首次启动后同意协议，在「设置 → AI 供应商」里填写你自己的模型 API Key 才能进行对话和调用 Agent；不配置 Key 时仍可以查看界面和本地功能。

**普通贡献者不需要任何仓库 Secrets，也不需要正式签名密钥。** 没有 `app/keystore.properties` 时，本地 debug 包会自动使用 Android Studio 的默认 debug 证书，正常安装和使用；只是签名与 CI 产物不同，两个 debug 包互相覆盖安装时可能需要先卸载。

## 分支、提交与 PR

### 分支命名

请从最新 `main` 创建独立分支，建议使用：

- `feat/xxx`：新功能；
- `fix/xxx`：Bug 修复；
- `docs/xxx`：文档或文案改动；
- `refactor/xxx` / `test/xxx` / `ci/xxx`：重构、测试或 CI。

### 提交信息

建议沿用仓库现有风格，说明「改了什么、为什么改」，例如：

```text
feat: 支持自定义模型温度
fix: 修复横屏下终端输入框遮挡
docs: 补充本地容器排障说明
```

一个提交尽量只包含一个清晰的逻辑改动；不要把无关格式化、重命名或依赖升级混进同一个 PR。

### PR 要求

1. **一个 PR 聚焦一个问题**：独立 issue 尽量拆分独立 PR，避免把多个无关改动混在一起。
2. **按模板填写**：说明背景、改动内容、关联 Issue（如 `Fixes #123` / `Closes #123`）、影响面和回滚方式。
3. **同步文档**：用户可见功能、交互、工具行为变化，请更新 `docs-site/docs/` 中英文文档；界面文案同步修改 `values/strings.xml` 与 `values-en/strings.xml`。
4. **补充更新公告**：涉及用户可见改动的 PR，按仓库约定补充 `docs-site/release-notes/zh/` 与 `docs-site/release-notes/en/` 的对应公告；版本号以维护者确认为准。
5. **验证结果**：等待 PR CI 完成编译与单元测试；有界面改动的请附修改前后截图或录屏；涉及数据库迁移的请确认迁移编号连续并通过 `check_migrations.py`。
6. **不要提交敏感信息**：`.jks`、keystore、`keystore.properties`、Token、Cookie、密码、未脱敏日志和构建产物都不要提交。
7. **代码审查**：维护者会在 PR 中提出意见，请在本分支继续提交修正；CI 会自动重跑。请保持讨论对事不对人，耐心等待 review。

纯文档修改可以不触发部分 CI 检查，但仍请自行检查链接、路径、代码示例和中英文一致性。

### CI 与真机验证

推送 PR 后，`PR 检查` 工作流会根据改动路径自动运行编译、单元测试、迁移对账、插件对账和签名检查。需要真机验证时，不要依赖本地发布构建，直接从该次 Actions 运行的 Artifacts 下载 `app-universal-debug.apk`（已使用正式证书重签），安装到设备上验证后再到 PR 中反馈步骤和结果。

Fork 发起的 PR 无法读取仓库 Secrets，CI 会保留原始产物并给出告警，不会因此拒绝构建；这种包的签名与官方 debug 包不同，覆盖安装前请先卸载旧包。

## 代码与文档约定

- 先阅读同目录、同模块的已有实现，沿用现有命名、结构、风格和设计 token。
- 不随意重构无关代码，不把局部需求过度泛化，也不为了省事破坏已有架构边界。
- 面向用户的 UI 文案禁止硬编码在 Kotlin 中，必须使用双语 `strings.xml`。
- UI 尺寸、间距和圆角使用统一 token，不随意写死数值。
- `docs-site/docs/` 中英文文档成对更新；新增文档页同步加入侧栏和索引。
- 插件宿主方法、SDK 类型声明、页面桥名称和插件清单需要保持一致。
- 数据库 schema 变更必须同步迁移文件和 `SCHEMA_VERSION`，已发布迁移不可修改。
- 新增依赖前请评估必要性、体积、许可证和安全性，并在 PR 中说明。
- 欢迎使用 AI 工具辅助开发，但提交者需要对内容负责：确保理解改动、通过测试，并且没有引入侵权代码、错误依赖或敏感信息。

## 合并后的贡献者墙

PR 合并到 `main` 后，你的贡献可以在应用内看到：

**打开 AiVerse →「设置」→「关于」→「贡献者墙」**，那里会展示贡献者的**提交用户名、GitHub ID、头像、提交数和参与领域**。

贡献者墙的数据来自仓库 `main` 分支的提交历史，由 `Sync Contributors` 工作流自动生成（每天北京时间 0:00 / 12:00，维护者也可以手动触发）。贡献者按**提交时的 Git 作者名（`git config user.name`）**归属：同一个用户名下使用多个邮箱会自动合并，不同用户名则分开统计。为了让你的信息正确显示，请确认：

- 本地 Git 配置了正确的作者名：`git config user.name`，这就是贡献者墙上显示的名字；
- 提交邮箱已经绑定到你的 GitHub 账号，这样维护者才能通过提交邮箱识别到你的 GitHub ID 和头像；
- 只有合并进 `main` 的提交才会被计入，草稿或未合并的 PR 不会出现在贡献者墙中。

如果合并后发现用户名、GitHub ID 或头像没有正确显示，可以在 PR 中说明，或发送邮件至 [qlqqyx@qq.com](mailto:qlqqyx@qq.com)，提供提交记录和 GitHub 账号。设计、翻译、测试、问题反馈等没有代码提交的贡献，也可以由维护者通过 `Sync Contributors` 的额外贡献者参数补录。

## 许可协议

提交到本仓库的贡献将按项目根目录的 [GPL-3.0](LICENSE) 协议授权。提交前请确认你有权提交相关代码或文档，且没有复制来自不兼容许可协议的内容。

感谢你的参与，让 AiVerse 变得更好！