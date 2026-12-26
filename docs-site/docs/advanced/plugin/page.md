---
description: "AiVerse 文档「页面桥与槽位入口」：插件页面（槽位 page、workspaceTools.pageFile、configPage、overlay page）由宿主 WebView 加载，资源只经虚拟域提供："
---

# 页面桥与槽位入口

## 页面桥（宿主 100 个分支）

插件页面（槽位 `page`、`workspaceTools.pageFile`、`configPage`、overlay `page`）由宿主 WebView 加载，资源只经虚拟域提供：

- `https://appassets.androidplatform.net/plugin/` → 插件安装目录；
- `https://appassets.androidplatform.net/__aicode/` → 宿主 UI 资产；
- 不暴露本地文件系统。

页面 CSP：脚本只允许包内与内联；样式、图片、字体允许 https；`connect-src` 允许 http / https；**禁止 iframe、object、远程脚本**；页面资源不走浏览器缓存，插件更新后不会继续用旧内容。

### 引入与调用

```html
<script src="/__aicode/aicode.js"></script>
<script src="/__aicode/vue.global.prod.js"></script>
<script src="/__aicode/aicode-ui-vue.js"></script>
<link rel="stylesheet" href="/__aicode/ui.css">
```

宿主统一暴露 `window.aicode`。桥调用返回 Promise（`events.on`、`ui.onBack`、`fs.watch` 等返回注销函数或订阅函数的 API，以及同步的 `applyTheme` 除外）；底层入口是 `window.aicode.call(method, params)`，没有专属封装的分支（如 `webview.login`）也通过它调用。失败时 reject 的 Error 带 `code`（与进程侧错误码一致）。

```js
const ctx = await window.aicode.context();
await window.aicode.toast('已同步');
const out = await window.aicode.bash('ls -1', { timeout: 10 });
await window.aicode.ui.openUrl('https://example.com');
window.aicode.events.on((event) => console.log(event.name, event.payload));
```

### 宿主 UI 资产

| 资源 | 用途 |
| --- | --- |
| `aicode.js` | 页面桥脚本 |
| `vue.global.prod.js` | 全局 Vue 构建 |
| `aicode-ui-vue.js` | 宿主 UI 组件库（先加载 Vue） |
| `ui.css` | 宿主 UI 样式 |
| `theme.css` | 虚拟路径 `/__aicode/theme.css`，由 App 按当前主题实时生成的 CSS 变量（见下节） |
| `eruda.min.js` | 页面内调试控制台 |
| `markdown/` | Markdown 渲染资源 |

### 页面样式与主题变量

页面加载 `ui.css` 后，用下面这套类名就能得到与 App 设置页一致的观感（尺寸对齐 Compose 组件，无需自己写缩进和方框大小）：

| 层级 | 类名 | 宿主给定的样式 |
| --- | --- | --- |
| 页面根 | `.aicode-page` | 纵向 flex，最小高度 100%，背景取页面底色；**本身没有内边距** |
| 顶栏 | `.aicode-page-header` / `.aicode-page-title` | 吸顶，高 64，标题 22（随字号缩放）单行省略 |
| 分组 | `.aicode-group` / `.aicode-group-header` | 纵向 flex，分组标题 13 |
| 卡片 | `.aicode-card` | 卡片底色，圆角 14，无边框，溢出裁切 |
| 列表行 | `.aicode-row` | 内边距 上下 11 / 左右 16；图标 16，标题 16，副标题 14，分隔线左右缩进 16 |
| Markdown | `.aicode-markdown` | 内边距 上下 12 / 左右 16，字号 14 × 缩放，行高 1.6；`pre` 内边距 10、圆角 8 |
| 表单 | `.aicode-field` / `.aicode-input` / `.aicode-textarea` | 描边输入框，触控目标最小 44 |

因为 `.aicode-page` 不带内边距，建议自己套一层容器决定页面缩进，官方示例统一用：

```css
main {
  display: flex;
  flex-direction: column;
  gap: 12px;            /* 分组之间的间隔 */
  max-width: 860px;     /* 平板 / 横屏时限制正文宽度并居中 */
  margin: 0 auto;
  padding: 12px 16px 36px;
}
```

颜色、间距、圆角、字体全部来自宿主在页面加载时注入的 `/__aicode/theme.css`（虚拟路径，由 App 按当前主题实时生成，不是包内文件）。它写入 `:root`，每个变量统一使用 `--aicode-*` 前缀，主题切换（明暗、主题色、字号缩放）时由 `aicode.js` 重新应用到根元素：

| 类别 | 变量 | 取值来源 |
| --- | --- | --- |
| 表面与文字 | `page-bg` `card-surface` `surface` `surface-variant` `on-surface` `on-surface-variant` `subtle-text` `subtle-border` | 当前配色方案 |
| 强调色 | `primary` `on-primary` `primary-container` `primary-soft`（12% 透明） `tertiary` `tertiary-soft` | 主题色 |
| 语义色 | `error` `success` `success-soft` `warning` `warning-soft` | 固定语义色 |
| 描边 | `outline` `outline-soft` `text-field-border` `text-field-focused-bg` `text-field-disabled-border` `text-field-disabled-text` | 主题 + 输入框状态 |
| 间距 | `space-xs` 4 / `space-sm` 8 / `space-md` 12 / `space-lg` 16 / `space-xl` 24 | 固定基准值 |
| 圆角 | `radius-xs` 4 / `radius-sm` 8 / `radius-md` 10 / `radius-md-large` 12 / `radius-lg` 14 / `radius-xl` 16 | 固定基准值 |
| 其它 | `font-scale`（跟随 App 字号缩放） `font-sans` `font-mono` `touch-target` 44 `switch-track` `switch-thumb` `dialog-surface` | — |

写样式时用 `var(--aicode-space-md)`、`var(--aicode-radius-lg)` 这类变量，而不是写死像素值，这样页面会随 App 的主题与密度一起变化；只有确实需要固定值的地方（如示例里的 `gap: 12px`）才直接写数字。

### 页面专属分支（11）

| 调用 | 说明 |
| --- | --- |
| `aicode.context()` | `{ pluginId, pageId, slot?, sessionId?, path?, isDirectory?, selection?, language?, lineStart?, lineEnd?, version, languageTag, theme, workspaceName, contextKey, visible, home, workspace, dataDir }` |
| `aicode.toast(message)` | 系统 Toast |
| `aicode.ui.close()` | 关闭当前页面 |
| `aicode.ui.onBack(handler)` | 注册返回键处理；后注册先执行，返回 `true` 表示已消费 |
| `aicode.ui.setOverlay(visible, rect)` | 页面内全屏弹层 |
| `aicode.invoke(handler, args)` | 调用同一插件进程的 handler（`ui.invoke`）；不支持跨插件；`handler` 须匹配 `^[A-Za-z][A-Za-z0-9_.-]{0,63}$`，`args` JSON 文本 ≤ 256 KiB，单次超时 60 秒 |
| `aicode.sheet.setHeight(height)` | 仅 `presentation: "sheet"` 抽屉：上报内容高度（相对屏幕高度 0.1–1 比例），低于 0.1 会被钳到 0.1，宿主据此收敛抽屉高度；超 `max` 部分交 WebView 内部滚动 |
| `aicode.fs.watch(path, options?, handler)` | 订阅文件来源变化；`options` 可含 `{ recursive: true, contextKey? }`，也支持 `watch(path, handler)` 重载；Promise 解析为取消订阅函数，页面关闭自动取消 |
| `aicode.style.getTokens()` | 读本插件当前生效的运行时外观覆盖值；没写过时 `tokens` 为空对象 |
| `aicode.style.setTokens(tokens)` | 写入覆盖值，立刻生效并落盘；传空对象等价于清除 |
| `aicode.style.clearTokens()` | 清除覆盖值，回到只用清单声明 |

### 与进程同名的页面能力

页面桥覆盖下列与进程共享的能力，入参、返回值与限制与同名 `host.*` 方法相同，只是前缀换成 `aicode.`。并非所有方法都存在页面封装：**页面没有端口映射（`host.ports.*` 仅进程侧）**，日志只有 `aicode.log.write`；`webview.login` 等没有专属封装的分支通过通用 `aicode.call` 调用。完整映射如下：

| 命名空间 | 方法 |
| --- | --- |
| `aicode.app` | `info()`、`isForeground()` |
| `aicode.fs` | `read`、`write`、`append`、`list`、`stat`、`mkdir`、`delete`、`rename`、`copy`、`readBinary`、`writeBinary` |
| `aicode.bash` | `bash(command, options)`，同 `host.bash` |
| `aicode.terminal` | `run`、`poll`、`write`、`stop`、`close`、`list` |
| `aicode.shizuku` | `exec(command, options)` |
| `aicode.ssh` | `list()`、`exec(options)` |
| `aicode.chat` | `listSessions`、`createSession`、`listMessages`、`sendMessage`、`setDraft`、`stop`、`openSession`、`getSession`、`renameSession`、`pinSession`、`deleteSession`、`getRunState`、`waitForRun`、`listApprovals`、`resolveToolApproval`、`resolveQuestion`、`resolvePlanApproval` |
| `aicode.model` | `listProviders`、`listModels`、`create`、`close`、`start`、`read`、`cancel`，另有页面专属便捷方法 `stream` |
| `aicode.providers` | `register`、`unregister`、`setBaseUrl`、`listModels`、`addModel`、`deleteModel`、`setModelContext`、`setApiKey` |
| `aicode.sessionSource` | `setMessages`、`pushEvent` |
| `aicode.tools` | `list`、`execute`、`pending`、`resolve` |
| `aicode.mcp` | `status()` |
| `aicode.http` | `request(options)` |
| `aicode.clipboard` | `read()`、`write(text)` |
| `aicode.share` | `text(text, options)`、`image(path, options)`、`file(path, options)` |
| `aicode.secrets` | `get`、`set`、`delete`、`list` |
| `aicode.permissions` | `request(options)`、`cancel(requestId)` |
| `aicode.askUser` | `pick(options)`：宿主渲染单选选择器，选中返回 `{ selected }`，取消返回 `{ canceled: true }`；`options` 为 `{ sessionId, title?, options: [{ id, label, description? }], version? }`，`title` ≤ 200；`options` 为 1–20 项，`id` 非空、≤ 100 且在本次内唯一，`label` 非空、≤ 200，`description` ≤ 500；`version` 默认 1，大于 1 时返回 `{ status: "UNSUPPORTED" }` |
| `aicode.overlay` | `create`、`update`、`close`、`postMessage`，另有浮层页面专属 `self()`、`moveBy(dx, dy)`、`resize(width, height, options)`、`setDragRegion(rect)`、`setVisibilityPolicy(policy)`、`onMessage(handler)` |
| `aicode.tip(options)` | 聊天内提示条 |
| `aicode.call` | `call('webview.login', options)`；SDK 没有 `aicode.webview` 封装，应用内登录只能走通用 `call` |
| `aicode.log` | `write(level, message, options)` |
| `aicode.ui` | `openUrl(url)` |
| `aicode.applyTheme(variables)` | 把宿主主题变量写到 `document.documentElement` |

页面**没有**端口映射（`host.ports.*` 仅进程侧）。

### 事件

进程用 SDK `emit(name, payload)`（即 `plugin.event` 通知）推送的事件，宿主转发给同插件已打开的页面：`aicode.events.on(handler)` 收到 `{ name, payload }`。宿主还会推送：

- 运行状态：`chat.run.started` / `chat.run.finished`；
- 页面生命周期：`ui.lifecycle`；
- 只读观察事件：`app.foreground.changed`、`workspace.changed`、`chat.session.created`、`chat.session.selected`、`chat.session.deleted`、`chat.session.rewound`、`chat.model.changed`、`chat.mode.changed`、`chat.reasoning_effort.changed`、`chat.messages.changed`、`chat.message.edited`、`chat.messages.deleted`、`chat.approval.changed`。

观察事件与同名的进程侧 `observe` Hook 共用 payload（见 [Hooks](./hooks#只读观察事件)）；`provider.model.added` / `provider.model.removed` 只派发给所属插件进程 Hook，不会推送给页面。宿主只把事件投递给当前可见且属于当前工作区的页面（`app.foreground.changed` 不受工作区限制）。页面隐藏或工作区不匹配时事件会被丢弃、不排队，恢复显示后应重新读取当前状态。返回取消订阅函数。

## 槽位与入口渲染

`uiEntries[].slot` 只接受以下 14 个值：

| `slot` | 位置 | 接受的入口 | 每插件上限 |
| --- | --- | --- | --- |
| `settings.general` | 设置页「通用」分组末尾 | 只接受 `page` | 2 |
| `settings.ai` | 设置页「AI 配置」分组末尾 | 只接受 `page` | 2 |
| `settings.environment` | 设置页「运行环境」分组末尾 | 只接受 `page` | 2 |
| `settings.permissions` | 设置页「权限与后台」分组末尾 | 只接受 `page` | 2 |
| `settings.data` | 设置页「数据与诊断」分组末尾 | 只接受 `page` | 2 |
| `settings.help` | 设置页「帮助与关于」分组末尾 | 只接受 `page` | 2 |
| `drawer.footer` | 侧栏底部，浏览器与设置之上 | `page` 或 `handler` | 2 |
| `chat.header.menu` | 聊天顶栏「更多」菜单底部 | `page` 或 `handler` | 2 |
| `chat.input.toolbar` | 聊天输入框工具栏「+」左侧 | 仅 `handler` | 2 |
| `chat.welcome` | 聊天空态建议区 | `page` 或 `handler` | 2 |
| `chat.session.menu` | 会话长按菜单 | `page` 或 `handler` | 2 |
| `files.tree.menu` | 文件树文件 / 目录长按菜单 | 只接受 `handler` | 2 |
| `editor.selection.menu` | 代码编辑器选中文本后的浮动菜单 | 只接受 `handler` | 2 |
| `backup.data` | 备份页「选择导出数据」 | 只接受数据选项（仅 `id` / `title` / `icon`） | 1 |

13 个界面槽位已全部接入宿主 UI；入口只在插件启用时出现，排序由宿主决定。`chat.input.toolbar` 的动作可返回 Adaptive Card（整体返回或放在 `card` 字段），宿主用底部弹层渲染，卡片内 `submit` 按钮以同一 handler 回调并带 `kind: "action"`、`action.id`、`formValues`。`files.tree.menu` 与 `editor.selection.menu` 的动作会带上下文：前者 `path` / `isDirectory`，后者除了 `selection` / `language` / `lineStart` / `lineEnd`，还带编辑器结构化字段，并可返回 `edits` 回写文档，见[编辑器动作上下文与回写](#编辑器动作上下文与回写)。

### 编辑器动作上下文与回写（edits）

`editor.selection.menu` 的动作入口（`handler`）在原有 `path`、`selection`、`language`、`lineStart`、`lineEnd` 之外新增字段：

| 字段 | 说明 |
|---|---|
| `editorSessionId` | 发起动作的编辑器会话 id（插件原样回传用） |
| `documentVersion` | 动作发起时的文档版本号；回写时版本不一致会拒绝（`STALE`） |
| `startColumn` / `endColumn` | 选区起止列号（1 基；end 半开） |
| `selectionTruncated` | 选区超过 16,000 字符时 `selection` 被截断（`MAX_PLUGIN_SELECTION_CHARS`） |
| `documentText` | 当前文档全文；超过 1,048,576 字符时为 `null`（`MAX_PLUGIN_DOCUMENT_CHARS`） |
| `documentTruncated` | 全文是否因过大未传递 |
| `lineCount` | 当前文档行数 |
| `dirty` | 编辑器是否有未保存修改 |

动作 handler 的返回值除 `message` 外可带 `edits`，把文本替换直接写回发起动作的编辑器：

```json
{
  "message": "已整理 2 处",
  "edits": [
    { "startLine": 3, "startColumn": 1, "endLine": 3, "endColumn": 12, "newText": "new line start" }
  ]
}
```

- 行列都是 **1 基**，`end` 为**半开**区间（替换到 `endLine` / `endColumn` 之前）；`newText` 可为空字符串表示删除。
- 限制：最多 **100** 条 edit；单条 `newText` ≤ 1 MiB；全部 `newText` 字符合计 ≤ 2 MiB；所有字段缺失或 `edits` 为 `null` / 空数组视为不修改；声明了 `edits` 但结构非法（缺字段、非整数行列、行列 < 1、end 早于 start、超限）整批作废。
- 宿主按区间从后往前应用 edits；任一区间越界（行/列超出文档）或区间彼此重叠，**整批放弃、不做部分写入**；写入前校验 `documentVersion` 是否仍等于当前版本，过期返回失败。编辑器浮层/离开后找不到会话则 `NO_SESSION`。
- 失败时界面提示 `plugin_runtime_failed`；成功时若返回 `message` 会以 Toast 展示。
- `edits` 只对 `editor.selection.menu` 的动作入口生效；其他槽位动作返回 `edits` 会被忽略（`onEdits` 未提供时视为失败提示）。

动作入口可在清单里带 `picker: { "items": [{ "id", "label", "description?" }] }`：点击入口先弹宿主单选选择器，选中后把 `selected`（选中项 id）作为 handler 参数传入；取消则不执行。清单 `items` 只是出厂静态兜底，运行时也可经 `aicode.askUser.pick` / `host.askUser.pick` 现生成选项。

页面入口可用 `"presentation": "sheet"` 装进原生底部抽屉；缺省 `"fullscreen"`，不写时行为与现在完全一致。仅 `page` 入口可声明抽屉，配合：

```json
"presentation": "sheet",
"sheet": { "height": { "mode": "content", "initial": 0.4, "max": 0.92 } }
```

- `mode: "content"`：页面 ready 后调 `aicode.sheet.setHeight(height)` 上报一次内容高度（相对屏幕高度 0.1–1 比例；运行时低于 0.1 会被钳到 0.1），抽屉随内容铺开、不超过 `max`；超出部分交 WebView 内部滚动。
- `mode: "fixed"`：按 `initial` 比例固定抽屉高度。
- 关闭路径：点遮罩、返回键，或页面调 `aicode.ui.close()`；抽屉不响应拖拽手势，顶部拖拽手柄只作视觉提示，既不能拖动也不能点击，不要把它当关闭入口。竖向滑动全部交给 WebView，避免原生滚动被抽屉手势吞掉。抽屉直接按清单高度展开，没有「先半屏、上滑再展开」的中间态。

`backup.data` 是数据槽：授权后会显示在备份页「选择导出数据」中并参与导出/还原。声明它还有两个前置条件：同时声明 `contributes.backup`，且 hooks 里有 `backup.export.before`。
