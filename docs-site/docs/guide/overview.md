---
description: "AiVerse 文档「功能总览」：本页作为使用手册的快速导览索引，整理了主界面核心工作流与设置页各功能入口对应的文档。"
---

# 功能总览

本页作为使用手册的快速导览索引，整理了主界面核心工作流与设置页各功能入口对应的文档。

::: tip 版本说明
标了版本的条目（如「1.0.0 起」）表示该功能自该版本起引入。
:::

## 核心工作流与主界面

| 功能 | 说明 |
| --- | --- |
| 快速上手 | 从安装、授权、配置模型到跑通第一次对话的完整流程 → [文档](https://www.aivapp.cn/guide/quick-start) |
| 聊天交互与工作区 | 标题栏、侧边栏、工具栏、消息队列、工作区切换、聊天记录搜索、消息收藏 → [文档](https://www.aivapp.cn/guide/chat) |
| 角色系统 | 为会话绑定 AI 人设，可自定义与启停，新建会话沿用上次角色（1.0.3 起） → [文档](https://www.aivapp.cn/guide/roles) |
| 运行模式（四种模式） | Build / Plan / Auto / Expert 的权限控制与场景 → [文档](https://www.aivapp.cn/guide/modes) |
| 会话目标（Goal） | `/goal` 设定目标，AI 自主循环推进至达成或预算耗尽（1.0.0 起）→ [文档](https://www.aivapp.cn/guide/goal) |
| 定时任务 | 按 cron 或一次性时间让 AI 到点自动执行指令，支持失败重试、执行约束、历史记录与标签批量管理（1.0.6 起）→ [文档](https://www.aivapp.cn/guide/scheduler) |
| 检查点与撤销 | AI 修改前自动快照，支持一键安全回滚 → [文档](https://www.aivapp.cn/guide/checkpoint) |
| 终端交互 | 多标签会话、辅助按键栏、配色与字体设置 → [文档](https://www.aivapp.cn/guide/terminal) |
| 内置浏览器 | WebView 浏览器，支持 AI 自动化操作网页（导航、点击、填表、截图等），书签 / 历史记录 / 主页 / 手动截图（书签等 1.0.3 起）→ [文档](https://www.aivapp.cn/guide/browser) |
| 文件浏览与代码编辑 | 缩进树形目录、语法高亮、内置代码编辑器（1.0.0 起），以及工作区文件在手机上的位置与访问 → [文档](https://www.aivapp.cn/guide/files) |
| 手绘画布 | 聊天抽屉里的全屏手绘草图，支持画笔 / 橡皮 / 颜色 / 粗细 / 撤销重做，导出 PNG 作为图片附件发送（1.0.6 起）→ [文档](https://www.aivapp.cn/guide/canvas) |
| Git 版本管理 | 可视化状态管理、分支切换、提交历史、回退与删除、凭据与署名（含 GitHub 设备码快速登录）、GitHub Issues 查看与批量操作（Issues 1.0.0 起，批量分配受理人 1.0.3 起）→ [文档](https://www.aivapp.cn/guide/git) |
| 平板与大屏适配 | 响应式分栏、常驻侧边栏、并排双栏工作台（1.0.0 起）→ [文档](https://www.aivapp.cn/guide/tablet) |

## 设置项与扩展能力速查

### 通用设置

| 入口 | 说明 |
| --- | --- |
| 偏好设置 | 全局偏好：无效模型清理、启动时会话、新会话默认模式、回车发送、首字节与数据块间隔超时、重试次数与退避延迟、自动压缩阈值、sendFile 单文件上限与批量原子校验（1.0.0 起）→ [文档](https://www.aivapp.cn/guide/general) |
| 外观主题、背景图、语言 | 主题明暗、预设配色、动态取色、插件主题包（整套/分项切换）、聊天气泡样式、字号与界面缩放、界面字体、界面密度、圆角、代码显示、文件、输入框快捷栏、自定义背景图、主题包导入导出、多语言 → [文档](https://www.aivapp.cn/guide/appearance) |
| 终端设置 | 终端配色、字体大小与光标样式 → [文档](https://www.aivapp.cn/guide/terminal) |

### AI 配置与扩展

| 入口 | 说明 |
| --- | --- |
| AI 供应商 | 接入模型服务（OpenAI / Anthropic / Gemini 兼容、账号订阅型供应商）、管理模型列表、多 Key（1.0.0 起）与自定义名称 / 权重徽章（1.0.3 起）、思考强度、服务档位 → [文档](https://www.aivapp.cn/guide/providers) |
| 免费供应商 | 无需付费 Key 即可使用的模型服务清单与接入方法 → [文档](https://www.aivapp.cn/guide/free-providers) |
| 模型思考模式 | 各模型真实支持的思考档位、能否关闭思考、怎么判断是否生效 → [文档](https://www.aivapp.cn/advanced/reasoning-modes) |
| 默认与专用模型 | 新会话默认模型，以及识图、生图、子代理档位、标题总结、优化输入与上下文压缩的专用模型 → [文档](https://www.aivapp.cn/guide/default-models) |
| MCP 服务器 | 接入外部工具，全局与项目两级配置 → [文档](https://www.aivapp.cn/guide/mcp) |
| 技能 | 按需加载的专项能力扩展包 → [文档](https://www.aivapp.cn/guide/skills) |
| 插件 | 安装第三方插件给 AI 扩展工具、技能、子代理、供应商与界面入口，含插件商店与应用内登录 → [文档](https://www.aivapp.cn/guide/scripts) |
| 会话管理 | 按工作区分桶管理会话，支持筛选、批量移动 / 删除与导出 → [文档](https://www.aivapp.cn/guide/sessions) |
| 语音朗读 | 系统 TTS（离线免费）或在线 TTS 把 AI 回复读出来 → [文档](https://www.aivapp.cn/guide/tts) |
| 子代理 | 派生独立会话并行执行任务，可在设置内新建、编辑与启停，支持自定义模型与工具集（1.0.0 起）→ [文档](https://www.aivapp.cn/guide/subagent) |
| Shizuku 工具 | AI 的 `Shizuku` 工具：用 Shizuku 执行系统命令（1.0.0 起）→ [文档](https://www.aivapp.cn/guide/shizuku) |
| 手机控制 | AI 通过无障碍服务控制手机，带悬浮条（灵动岛）（1.0.0 起）→ [文档](https://www.aivapp.cn/guide/shizuku) |
| 自定义提示词 | 覆盖与定制 AI 系统的提示词片段 → [文档](https://www.aivapp.cn/guide/custom-prompts) |
| 记忆与项目规则 | 跨会话长期记忆，以及 AGENTS.md / CLAUDE.md 项目规则 → [文档](https://www.aivapp.cn/guide/memory) |

### 运行环境

| 入口 | 说明 |
| --- | --- |
| 容器与镜像 | 本地 Linux 容器、自定义镜像、挂载手机目录 → [文档](https://www.aivapp.cn/guide/container) |
| 远程 SSH 模式 | 把容器后端切到远程主机，在手机上操作服务器里的工作区 → [文档](https://www.aivapp.cn/guide/remote-ssh) |
| 网络代理 | 全局代理与供应商级代理（1.0.0 起）→ [文档](https://www.aivapp.cn/guide/proxy) |
| 连接与同步 | SFTP / FTP 通道、工作区同步、内置 FTP 服务端 → [文档](https://www.aivapp.cn/guide/sync) |
| 网页服务器 | 在手机上启动内嵌 Web 服务，从电脑浏览器管理会话、文件与模型 → [文档](https://www.aivapp.cn/guide/sync#网页服务器) |
| 搜索提供商 | 配置 `websearch` 使用的搜索服务，支持多服务接入（1.0.0 起）→ [文档](https://www.aivapp.cn/guide/browser#搜索提供商-websearch-工具) |

### 权限与后台

| 入口 | 说明 |
| --- | --- |
| 工具授权 | AI 调用工具的授权规则、安全防护（禁用安全拦截、一键允许所有工具）、技能文件写入白名单 → [文档](https://www.aivapp.cn/guide/permissions) |
| 软件权限 | 安装未知应用、存储、电池优化、自启动、Shizuku、悬浮球、手机控制无障碍等系统权限 → [文档](https://www.aivapp.cn/guide/app-permissions) |
| 后台运行 | 后台保活、屏幕常亮、AI 完成通知、实时通知、授权审批通知 → [文档](https://www.aivapp.cn/guide/background-run) |

### 数据与诊断

| 入口 | 说明 |
| --- | --- |
| Token 统计 | 用量、费用估算、调用明细 → [文档](https://www.aivapp.cn/guide/token-stats) |
| 存储空间 | 按类别看聊天、容器、工作区等占用，并清理临时数据（1.0.0 起）→ [文档](https://www.aivapp.cn/guide/storage) |
| 备份与还原 | 加密导出导入配置与工作区 → [文档](https://www.aivapp.cn/guide/backup) |
| 日志 | 应用日志、AI 请求日志、崩溃追踪；搜索过滤、分享单文件、打包全部诊断日志、按分类或全部清空 → [文档](https://www.aivapp.cn/guide/logs) |
| 常见错误提示 | 重试气泡分类含义、常见 HTTP 错误码与排查 → [文档](https://www.aivapp.cn/guide/error-codes) |

### 帮助与关于

| 入口 | 说明 |
| --- | --- |
| 关于 | 版本信息、检查更新、首次启动向导与新手引导 → [文档](https://www.aivapp.cn/guide/about) |
| 用户协议 | 使用规则、AI 与操作风险、第三方费用及开源权利 → [文档](https://www.aivapp.cn/terms) |
| 隐私政策 | 数据保存、联网传输、日志、备份与删除 → [文档](https://www.aivapp.cn/privacy) |

## 进阶教程

| 主题 | 说明 |
| --- | --- |
| 在容器中编译 Android 应用 | 搭 JDK 与 Android SDK，从源码出 APK → [文档](https://www.aivapp.cn/advanced/build-android-app) |
| 在容器中编译 Flutter 应用 | 装 JDK、Android SDK 与 Flutter SDK，构建 Flutter debug APK → [文档](https://www.aivapp.cn/advanced/build-flutter-app) |
| 在容器中构建 Flutter release APK | 用 qemu 转译补齐 AOT 编译器，本地构建 Flutter release 包 → [文档](https://www.aivapp.cn/advanced/build-flutter-release) |
| 安装 Playwright 浏览器自动化 | 容器内装 Chromium 并接入 Playwright MCP，让 AI 操作网页 → [文档](https://www.aivapp.cn/advanced/playwright-mcp) |
| 用 adb 无线调试其他设备 | 在容器里用 adb 连接另一台手机或本机，安装应用、抓日志、截屏 → [文档](https://www.aivapp.cn/advanced/adb-wireless-debug) |
| 自定义面板 | 用脚本在输入框上方画余额或用量卡片 → [文档](https://www.aivapp.cn/advanced/dashboard-cards) |
