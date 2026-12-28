---
description: "AiVerse 文档「插件开发」：本文按 AiVerse 当前源码（feature/plugins/）整理，描述的是 plugin.json 清单 + JSON-RPC 进程协议 + 页面桥 这一套插件系统。所有数字、字段名、上限与行为均…"
---

# 插件开发

本文按 AiVerse 当前源码（`feature/plugins/`）整理，描述的是 **`plugin.json` 清单 + JSON-RPC 进程协议 + 页面桥** 这一套插件系统。所有数字、字段名、上限与行为均来自宿主实现，不是约定俗成的写法；宿主对清单做白名单校验，写错一个字段名就会拒绝安装，所以请逐项对照。

::: tip 文档约定
代码与标识符用英文，说明用中文。术语统一用「插件」；「宿主」指 AiVerse App 本体；「进程」指插件 `runtime` 启动的 Node / Python 子进程；「页面」指插件包内的 HTML，由宿主 WebView 加载。
:::

## 能力速览

| 项目 | 数量 | 说明 |
| --- | --- | --- |
| `plugin.json` 顶层允许的键 | 15 | 含可选的 `$schema`、`configPage`、`styleTokens`、`icon` |
| `contributes` 允许的键 | 25 | 18 个数组 + 6 个对象 + `configPage` 字符串 |
| 宿主槽位 `slot` | 14 | 13 个界面槽 + 1 个数据槽 |
| hook 事件 | 35 | 30 个 observe、4 个 transform、1 个 review |
| 进程侧 `host.*` 方法 | 110 | 插件进程通过 stdout 发起，含 `host.sessions.*` 与 `host.log` 上游兼容别名 |
| 页面桥分支 | 104 | 含 11 个页面专属能力（其中 3 个为 `style.*` 运行时外观令牌） |
| 样式令牌字段 | 22 | 6 圆角、5 透明度、1 尺寸、1 阴影、7 颜色、2 气泡样式 |
| 内置示例插件 | 20 | `plugins/samples/` |

一份插件的生命周期：

```text
plugin.zip
  → 解压校验（大小 / 路径 / 重复条目）
  → 解析 plugin.json（白名单字段、格式、引用路径）
  → 读取引用文件（HTML / Markdown / JSON 存在性与大小）
  → 安装预览 → 使用者确认 → 写入 plugins/<id>/
  → 启用后按贡献类型分别生效：
      tools / hooks / sessionSources / sessions / executionBackends / workflows / dashboards / 动作入口 → 按需启动插件进程（优先二进制 IPC，回退 NDJSON）
      页面类入口 → 宿主 WebView 加载 HTML，经页面桥调用宿主
      skills / agents / mcp / themes / styleTokens → 纯声明式，直接注册
      提供商 → 清单里的 contributes.providers 由启用时写入；运行时 host.providers.register 再改地址、补模型
```

## 推荐组合：TypeScript + Vue

| 部分 | 推荐方式 | 交付产物 |
| --- | --- | --- |
| 插件逻辑 | TypeScript + 插件 SDK | esbuild 生成 JavaScript 运行时入口 |
| 页面界面 | Vue 3 单文件组件 + TypeScript，使用随插件打包的 `@jieapi/plugin-sdk/ui` 组件 | Vite 生成 HTML、JavaScript 与 CSS || 项目起点 | `npm create aicode-plugin@latest` 脚手架生成的 TypeScript + Vue 项目 | 清单、运行时与页面一起打包 |

宿主只运行构建产物，源码由开发者维护。只提供技能、子代理或 MCP 配置时，可以直接写 Markdown / JSON，不需要运行时与页面。

## 三轴扩展能力

针对远程环境、外部 Agent 引擎与外部会话托管，插件系统把三项职责拆成正交的能力轴，可以单用，也可以组合：

| 能力轴 | 清单字段 | 职责边界 | 宿主接管的部分 |
| --- | --- | --- | --- |
| 外部会话源 | `contributes.sessionSources` | 同步会话列表、分页读取历史、推送消息与增量事件 | 侧栏分组与聊天页投影，不绑定具体传输方式 |
| 自定义工具 / 动作 | `contributes.tools`、`contributes.uiEntries[].handler` | 插件进程实现工具或入口动作 | 进程按需启动、JSON-RPC 调用、超时与熔断 |
| 声明式资源 | `contributes.skills`、`agents`、`mcp`、`languages`、`completions`、`languageServers` | 提供技能、子代理、MCP 配置、语法与词表 | 安装校验、注册与按插件隔离命名 |
| 自定义工作模式 | `contributes.modes` | 提供插件模式（名称、图标、系统提示词、基础权限与工具过滤） | 模式菜单展示、会话切换与运行期提示词/工具过滤 |

`contributes.modes` 提供聊天模式菜单里内置模式下方的插件模式：权限仍由 `build` / `plan` / `expert` 基础模式决定，插件只定义提示词与工具过滤；不需要 `runtime`，详情见[贡献与授权声明](./contributions)。

此外，清单还提供 `contributes.executionBackends`（插件执行后端）、`contributes.workflows`（插件 Agent 工作流）与 `contributes.themes`（插件主题包）等贡献类型；二进制 IPC、流式命令/健康检查、插件工作区完整生命周期、工作流普通附件与历史上下文均已接入，见[运行时协议](/advanced/plugin/runtime)。外部会话源同时支持 `sessionSources` 与新版 `sessions`（`sessions.invoke`）协议。

## 阅读路径

| 阶段 | 阅读内容 |
| --- | --- |
| 跑通项目 | [入门与交付](./start)<br>包结构、安装限制、打包侧载、商店更新与排错 |
| 编写声明 | [清单字段与贡献类型](./manifest)<br>[贡献与授权声明](./contributions) |
| 对接运行时 | [运行时协议与委托执行](./runtime)<br>[进程侧 host.* 接口](./host-api)<br>[页面桥与槽位入口](./page) |
| 专项能力 | [生命周期 Hooks](./hooks)<br>[外部会话源协议](./session)<br>[插件执行后端](./execution-backends)<br>[插件 Agent 工作流](./workflows)<br>[主题包插件](./themes)<br>[二进制 IPC 与流式传输](./binary-ipc)<br>[工具链、SDK 与示例插件](./sdk) |
| 分能力详解 | [AI 工具与运行时](./tools-runtime)<br>[模型句柄与流式调用](./model-handles)<br>[页面与宿主接口](./ui-pages)<br>[页面样式、组件与事件](./ui-components) |
| 专项接入 | [系统浮层](./overlay)<br>[Shizuku 与插件提供商](./shizuku-providers)<br>[技能、子代理与 MCP](./skills-agents-mcp) |
| 工程化 | [TypeScript + Vue 开发与构建](./source-build)<br>[打包、导入与排错](./packaging) |

## 能力索引

| 目标 | 声明或接口 | 参考文档 |
| --- | --- | --- |
| 添加操作规范、审查角色或外部工具服务 | `skills`、`agents`、`mcp` | [技能、子代理与 MCP](./skills-agents-mcp)<br>[贡献与授权声明](./contributions) |
| 让 AI 调用插件逻辑 | `tools` + `runtime` | [AI 工具与运行时](./tools-runtime)<br>[运行时进程协议](./runtime)<br>[进程侧 host.* 接口](./host-api) |
| 监听运行、拦截请求、代审核或扩展备份 | `hooks`、`backup` + `runtime` | [生命周期 Hooks](./hooks) |
| 添加工作区工具、设置页、菜单动作或配置页 | `workspaceTools`、`uiEntries`、`configPage` | [插件页面与宿主接口](./ui-pages)<br>[页面桥与槽位入口](./page) |
| 读写文件、运行命令、管理会话、保存密钥或请求网络 | 进程 `host.*` / 页面桥 | [进程侧 host.* 接口](./host-api)<br>[页面桥与槽位入口](./page) |
| 使用样式令牌、组件、插件事件与文件订阅 | `aicode-*`、`events`、`fs.watch` | [页面样式、组件与事件](./ui-components)<br>[页面桥与槽位入口](./page) |
| 发布 App 配色、图标、终端/编辑器配色或背景 | `themes`（`schemaVersion: 1` JSON） | [插件主题包](./themes)<br>[主题包清单](./manifest#themes)<br>[纯资源主题包](./packaging#纯资源主题包) |
| 让模型读写远端文件、执行命令或共享终端 | `executionBackends` + `runtime` | [插件执行后端](./execution-backends)<br>[进程侧 host.* 接口](./host-api) |
| 用插件进程驱动一整轮对话、流式输出工作流事件 | `workflows` + `runtime` | [插件 Agent 工作流](./workflows)<br>[二进制 IPC 与流式传输](./binary-ipc) |
| 直接调用已配置的模型并编排工具循环 | `modelAccess` + `model.*` | [模型句柄与流式调用](./model-handles) |
| 创建 App 外的悬浮窗口 | `overlay` | [系统浮层](./overlay) |
| 执行 Android 命令或接入上游模型服务 | `shizuku` + `providers`（或 `host.providers.register`） | [Shizuku 与插件提供商](./shizuku-providers) |
| 接入外部会话列表与历史消息 | `sessionSources` / `sessions` + `runtime` | [外部会话源协议](./session) |

## 信任与授权

- 启用后，插件声明的能力一起生效；插件进程具有容器内的文件、网络和命令能力，页面也可通过宿主桥操作当前执行环境。
- 向会话发送消息会正常消耗 token，并经过宿主的模式与工具权限判断；模型句柄请求计入对应供应商用量。
- Shizuku、SSH 桥、备份与还原事件、聊天展示转换需要使用者在插件详情中单独授权；系统浮层需要 App 获得系统「显示在其他应用上层」权限，首次 `overlay.create` 会自动记录插件级授权。
- 代审核可以批准待确认调用，HTTP Hook 可以读取和改写请求体；具体边界见 [生命周期 Hooks](./hooks)。

## 示例插件

仓库的 `plugins/samples/` 目录提供示例插件，可按需查看源码；插件商店索引见 [yhdmgf/aiverseRules](https://github.com/yhdmgf/aiverserules)，实际压缩包由各插件源码仓库的 Release 分发。上手步骤与排错见 [入门与交付](./start)。
