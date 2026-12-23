---
description: "AiVerse 文档「工具链、SDK 与示例插件」：create-aicode-plugin 脚手架提供最小 TypeScript + Vue 项目模板，plugins/schema/plugin.schema.json 供编辑…"
---

# 工具链、SDK 与示例插件

## 构建工具链与 SDK

### 仓库内的工具

```bash
cd plugins
npm install
node build.mjs                      # 构建全部示例：runtime → dist/main.js，src/pages/*.vue → pages/*.html
node build.mjs --plugin capability-demo
node build.mjs --watch
npm run typecheck:plugins
npm run build:page-sdk              # 从 plugins/page-sdk/ 源码构建页面桥、Vue 组件库与页面类型
npm run typecheck:page-sdk          # 检查页面 SDK 源码类型
npm run check:page-sdk              # 重新构建并核对页面 SDK 产物与源码一致
npm run check:host-methods          # 宿主 host.* ↔ SDK HostMethodMap
npm run check:page-bridge           # 页面桥分支 ↔ 页面 SDK 类型
npm run check:hook-events           # HookEventSpec ↔ schema、hooks 文档与类型一致
npm run sync:hook-events            # 按 HookEventSpec 同步 schema 与 hooks 文档事件表
npm run check:manifests             # 示例清单 ↔ schema
```

`plugins/create-aicode-plugin/` 是官方脚手架与内置模板（最小 TypeScript + Vue 项目），`plugins/schema/plugin.schema.json` 供编辑器校验 `plugin.json`，`plugins/page-sdk/` 是宿主页面桥 `/__aicode/aicode.js`、组件库（`@jieapi/plugin-sdk/ui`）与页面类型声明的源码，修改后运行 `npm run build:page-sdk` 重新生成到 `app/src/main/assets/plugin-ui/`、`plugins/sdk/dist/ui/` 与 `plugins/sdk/types/`。

### SDK `@jieapi/plugin-sdk`

```ts
import { definePlugin, hostCall, emit, log, permissions, sessionSource, toolDelegate } from '@jieapi/plugin-sdk';

definePlugin({
  handlers: {
    'tools.echo': async (args) => ({ message: String(args.text) }),
    'hooks.runFinished': async (payload) => { log(`run ${payload.status}`); },
    'actions.sync': async () => { const r = await hostCall('host.fs.read', { path: 'data://notes.md' }); return { message: 'ok' }; }
  }
});
```

| 导出 | 作用 |
| --- | --- |
| `definePlugin({ handlers })` | 启动 NDJSON + 二进制 IPC 消息循环（优先 IPC `PluginIpcServer`，不可用回退 NDJSON），按 `params.handler` 路由 `tool.invoke` / `hook.invoke` / `ui.invoke` / `dashboard.invoke` / `backend.invoke` / `workflow.invoke` / `sessions.invoke` 七种方法；`workflow.invoke` handler 可返回异步生成器；每进程只能调用一次 |
| `hostCall(method, params)` | 调用宿主方法，入参与返回值按 `HostMethodMap` 自动推导 |
| `emit(name, payload?, rawPayload?)` | 向同插件已打开页面推送事件（`plugin.event`）；第三个参数可带 `Uint8Array` 走二进制事件 |
| `emitWorkflowEvent(turnId, event)` | 以 `workflow.event` 通知发送一个工作流事件 |
| `githubMirror()` / `githubUrl(url, mirror?)` | `githubMirror()` 读取 `AICODE_GITHUB_MIRROR`，`githubUrl` 默认使用它、也可由第二参显式传镜像前缀，把白名单 GitHub 地址套上镜像；`api.github.com` 不改写 |
| `log(message)` | 写 stderr，宿主转入应用日志 |
| `permissions.request(options)` / `cancel(requestId)` | 原生授权卡片 |
| `workspaces.upsert/set/remove(backendId, …)` | `host.workspaces.*` 的类型化封装 |
| `workspaces.setDefaultModel(backendId, providerId, model, workspaceId?)` | `host.workspaces.setDefaultModel` 的位置参数封装；省略 `workspaceId` 时写入后端级默认 |
| `providers.register/setApiKey/listModels/addModel(params)` | 本插件运行时注册的供应商维护封装 |
| `sessions.upsert/remove/replaceAll/setLoading/setError/setThinking/requestQuestion/cancelQuestion` | `host.sessions.*` 类型化封装 |
| `sessionSource.setMessages(options)` / `pushEvent(options)` | 会话源推送 |
| `workflows.readAttachment(attachmentId, turnId, options?)` | 工作流附件分块读取封装 |
| `toolDelegate(generator)` | 包装委托执行 handler |
| `createEventCoalescer({windowMs?, send, merge?})` | 按 key + 时间窗合并高频 `emit` 事件，返回 `CoalescedEventSender`（`push` / `flush` / `dispose`），默认窗口 16ms，带 `rawPayload` 不合并 |
| `PluginIpcServer`、`binaryResult`、`isBinaryResult`、`encodeFrame`、`FrameDecoder`、`PluginRequestContext` | 二进制 IPC 服务与帧工具；详见[二进制 IPC 与流式传输](/advanced/plugin/binary-ipc) |

SDK 只做进程侧；页面侧类型通过 `@jieapi/plugin-sdk/page` 与 `@jieapi/plugin-sdk/page/vue` 引入。

> 源码新增了上述能力，`@jieapi/plugin-sdk` 的 `package.json` 版本号目前是 **0.3.0**；`pluginApi` 对应 `^1.1.0`，权限/授权声明按源码能力写即可。

## 示例插件

| 目录 | 贡献 | 演示内容 |
| --- | --- | --- |
| `community.demo-kit` | skills, agents, hooks, tools, workspaceTools | 最小声明式套件 + 项目快照页 |
| `capability-demo` | tools, uiEntries, shizuku, configPage | 工具 schema、设置页、Shizuku |
| `ui-gallery` | uiEntries, configPage | 随插件打包的 UI 组件库用法 |
| `dev-tools` | workspaceTools | 项目工具抽屉：构建 APK、清缓存 |
| `memory-manager` | uiEntries | 设置页里的记忆管理面板 |
| `chat-bridge` | uiEntries, hooks | 页面与进程互发事件 |
| `background-approval` | overlay, hooks | 浮层 + 代审核 |
| `backup-helper` | backup, hooks, uiEntries | 备份事件与 `backup.data` |
| `provider-demo` | hooks, tools, configPage | 常驻进程启动本地 OpenAI 兼容服务，启动后运行时注册提供商 |
| `external-api` | tools, configPage | 调用外部 API 的工具 |
| `ssh-manager` | hooks, uiEntries, tools | `app.started` 连接服务器并暴露工具 |
| `team-chat` | modelAccess, uiEntries | 用使用者供应商做群聊 |
| `chat-display` | hooks | 在模型请求正文中脱敏手机号，界面还原（`chat.message.display`） |
| `editor-actions` | uiEntries | 编辑器选区动作与整文件 JSON 格式化 |
| `editor-completions` | completions | 纯资源补全词表（Kotlin） |
| `language-demo` | languages | TextMate 语法高亮示例（`.demo`） |
| `lsp-gopls` | languageServers | 注册 gopls 为 Go 语言服务器，支持一键安装 |
| `lsp-intelephense` | languageServers | 注册 Intelephense 为 PHP 语言服务器 |
| `theme-demo` | themes | 纯资源主题包：App 配色、图标、终端与背景 |

### 线上插件仓库：让 AI 照着现成压缩包写

上面的示例源码在 AiVerse 仓库的 `plugins/samples/`；**插件商店索引**在另一个仓库 [yhdmgf/aiverseRules](https://github.com/yhdmgf/aiverserules)，该仓库只维护 `index.json` 与校验脚本，插件源码和压缩包都在各自源码仓库的 Release 中：

| 内容 | 地址 |
| --- | --- |
| 商店索引（JSON，含每个插件的 `id` / `version` / `package_url`） | `https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json`（国内可在插件商店的镜像设置里配置 CDN 前缀） |
| 已打包的插件压缩包 | 各插件源码仓库的 Release 资产 `{id}_{version}.zip`（如官方的 `yhdmgf/aiverse-plugins`）；索引条目也支持 `package_url` 直链 |
| 插件图标 | 随插件包或清单 `icon` 提供，不在索引仓库 |

压缩包就是最终安装到手机里的形态（根目录含 `plugin.json`），结构比源码仓库更直接，适合让 AI「解压一个、照着改」。在本地容器的终端里，或在对话里直接让 AI 执行：

```bash
# 1. 取索引，挑一个和目标功能接近的插件
curl -L https://cdn.gh-proxy.org/https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json

# 2. 下载并解压到开发目录（以 dev-tools 为例），目录名随意
mkdir -p ~/.aiverse/plugin-dev/my-plugin && cd ~/.aiverse/plugin-dev/my-plugin
# 按索引条目的 repository + version，从其 GitHub Release 下载 {id}_{version}.zip
curl -L -o pkg.zip <Release 资产地址>
unzip -o pkg.zip && rm pkg.zip

# 3. 改 plugin.json 里的 id / name / version（id 必须与原插件不同），再按需改 main.js 与页面
```

保存后到「设置 → 插件 → 开发中」点「重载」即可看到效果（见[开发者侧载](./start#开发者侧载)）。注意：压缩包里的运行时是构建产物（`main.js` 由 TypeScript / Vue 编译而来），直接改它可行；要从源码改请用 `npm create aicode-plugin@latest` 脚手架生成项目，再配合 `node build.mjs` 重新构建。

想批量参考，可查看官方插件仓库 `yhdmgf/aiverse-plugins` 与各插件条目 `repository` 指向的源码仓库；索引仓库本身只有 `index.json`、`schema/` 与 `scripts/`。
