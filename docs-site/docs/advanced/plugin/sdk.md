---
description: "AiVerse 文档「工具链、SDK 与示例插件」：plugins/template/ 是最小 TypeScript 模板（一个 echo 工具 + 一个配置页），plugins/schema/plugin.schema.json 供编辑…"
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
npm run check:host-methods          # 宿主 host.* ↔ SDK HostMethodMap
npm run check:page-bridge           # 页面桥分支 ↔ 页面 SDK 类型
npm run check:manifests             # 示例清单 ↔ schema
```

`plugins/template/` 是最小 TypeScript 模板（一个 echo 工具 + 一个配置页），`plugins/schema/plugin.schema.json` 供编辑器校验 `plugin.json`。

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
| `definePlugin({ handlers })` | 启动 stdin 消息循环，按 `params.handler` 路由 `tool.invoke` / `hook.invoke` / `ui.invoke`；每进程只能调用一次。**0.2.0 尚不支持 `backend.invoke` / `workflow.invoke`**，收到会回 `METHOD_UNKNOWN`，执行后端/工作流插件需自行处理 stdin JSON-RPC |
| `hostCall(method, params)` | 调用宿主方法，入参与返回值按 `HostMethodMap` 自动推导 |
| `emit(name, payload)` | 向同插件已打开页面推送事件（`plugin.event`） |
| `log(message)` | 写 stderr，宿主转入应用日志 |
| `permissions.request(options)` / `cancel(requestId)` | 原生授权卡片 |
| `sessionSource.setMessages(options)` / `pushEvent(options)` | 会话源推送 |
| `toolDelegate(generator)` | 包装委托执行 handler |

SDK 只做进程侧；页面侧类型通过 `@jieapi/plugin-sdk/page` 与 `@jieapi/plugin-sdk/page/vue` 引入。

## 示例插件

| 目录 | 贡献 | 演示内容 |
| --- | --- | --- |
| `community.demo-kit` | skills, agents, hooks, tools, workspaceTools | 最小声明式套件 + 项目快照页 |
| `capability-demo` | tools, uiEntries, shizuku, configPage | 工具 schema、设置页、Shizuku |
| `ui-gallery` | uiEntries, configPage | 宿主 UI 组件库用法 |
| `dev-tools` | workspaceTools | 项目工具抽屉：构建 APK、清缓存 |
| `memory-manager` | uiEntries | 设置页里的记忆管理面板 |
| `chat-bridge` | uiEntries, hooks | 页面与进程互发事件 |
| `background-approval` | overlay, hooks | 浮层 + 代审核 |
| `backup-helper` | backup, hooks, uiEntries | 备份事件与 `backup.data` |
| `provider-demo` | hooks, tools, configPage | 常驻进程启动本地 OpenAI 兼容服务，启动后运行时注册提供商 |
| `external-api` | tools, configPage | 调用外部 API 的工具 |
| `ssh-manager` | hooks, uiEntries, tools | `app.started` 连接服务器并暴露工具 |
| `team-chat` | modelAccess, uiEntries | 用使用者供应商做群聊 |

### 线上插件仓库：让 AI 照着现成压缩包写

上面的示例源码在 AiVerse 仓库的 `plugins/samples/`，而**插件商店实际分发的压缩包**在另一个仓库 [yhdmgf/aiverseRules](https://github.com/yhdmgf/aiverserules)：

| 内容 | 地址 |
| --- | --- |
| 商店索引（JSON，含每个插件的 `id` / `version` / `package_url`） | `https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json`（国内可在插件商店的镜像设置里配置 CDN 前缀） |
| 已打包的插件压缩包 | 仓库 `packages/` 目录，如 `aicode.dev-tools_1.1.1.zip` |
| 插件图标 | 仓库 `icons/` 目录 |

压缩包就是最终安装到手机里的形态（根目录含 `plugin.json`），结构比源码仓库更直接，适合让 AI「解压一个、照着改」。在本地容器的终端里，或在对话里直接让 AI 执行：

```bash
# 1. 取索引，挑一个和目标功能接近的插件
curl -L https://cdn.gh-proxy.org/https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json

# 2. 下载并解压到开发目录（以 dev-tools 为例），目录名随意
mkdir -p ~/.aiverse/plugin-dev/my-plugin && cd ~/.aiverse/plugin-dev/my-plugin
curl -L -o pkg.zip https://cdn.gh-proxy.org/https://raw.githubusercontent.com/yhdmgf/aiverserules/main/packages/aicode.dev-tools_1.1.1.zip
unzip -o pkg.zip && rm pkg.zip

# 3. 改 plugin.json 里的 id / name / version（id 必须与原插件不同），再按需改 main.js 与页面
```

保存后到「设置 → 插件 → 开发中」点「重载」即可看到效果（见[开发者侧载](./start#开发者侧载)）。注意：压缩包里的运行时是构建产物（`main.js` 由 TypeScript / Vue 编译而来），直接改它可行；要从源码改请用 `plugins/template/` 模板配合 `node build.mjs` 重新构建。

想批量参考，也可以直接克隆整个仓库：`git clone https://github.com/yhdmgf/aiverserules`。
