# 页面桥与槽位入口

## 页面桥（91 个分支）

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

宿主统一暴露 `window.aiverse`，并提供同对象别名 `window.aicode`（旧页面兼容）。所有方法返回 Promise；底层入口是 `window.aicode.call(method, params)`。失败时 reject 的 Error 带 `code`（与进程侧错误码一致）。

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

颜色、间距、圆角、字体全部来自宿主在页面加载时注入的 `/__aicode/theme.css`（虚拟路径，由 App 按当前主题实时生成，不是包内文件）。它写入 `:root`，每个变量同时提供 `--aiverse-*` 与兼容旧页面的 `--aicode-*` 两个前缀，主题切换（明暗、主题色、字号缩放）时由 `aicode.js` 重新应用到根元素：

| 类别 | 变量 | 取值来源 |
| --- | --- | --- |
| 表面与文字 | `page-bg` `card-surface` `surface` `surface-variant` `on-surface` `on-surface-variant` `subtle-text` `subtle-border` | 当前配色方案 |
| 强调色 | `primary` `on-primary` `primary-container` `primary-soft`（12% 透明） `tertiary` `tertiary-soft` | 主题色 |
| 语义色 | `error` `success` `success-soft` `warning` `warning-soft` | 固定语义色 |
| 描边 | `outline` `outline-soft` `text-field-border` `text-field-focused-bg` `text-field-disabled-border` `text-field-disabled-text` | 主题 + 输入框状态 |
| 间距 | `space-xs` 4 / `space-sm` 8 / `space-md` 12 / `space-lg` 16 / `space-xl` 24 | 固定基准值 |
| 圆角 | `radius-xs` 4 / `radius-sm` 8 / `radius-md` 10 / `radius-md-large` 12 / `radius-lg` 14 / `radius-xl` 16 | 固定基准值 |
| 其它 | `font-scale`（跟随 App 字号缩放） `font-sans` `font-mono` `touch-target` 44 `switch-track` `switch-thumb` `dialog-surface` | — |

写样式时用 `var(--aiverse-space-md)`、`var(--aiverse-radius-lg)` 这类变量，而不是写死像素值，这样页面会随 App 的主题与密度一起变化；只有确实需要固定值的地方（如示例里的 `gap: 12px`）才直接写数字。

### 页面专属分支（7）

| 调用 | 说明 |
| --- | --- |
| `aicode.context()` | `{ pluginId, pageId, slot?, sessionId?, path?, isDirectory?, selection?, language?, lineStart?, lineEnd?, version, languageTag, theme, workspaceName, contextKey, visible, home, workspace, dataDir }` |
| `aicode.toast(message)` | 系统 Toast |
| `aicode.ui.close()` | 关闭当前页面 |
| `aicode.ui.onBack(handler)` | 注册返回键处理；后注册先执行，返回 `true` 表示已消费 |
| `aicode.ui.setOverlay(visible, rect)` | 页面内全屏弹层 |
| `aicode.invoke(handler, args)` | 调用同一插件进程的 handler（`ui.invoke`）；不支持跨插件 |
| `aicode.fs.watch(path, recursive, handler)` / `aicode.fs.unwatch(id)` | 订阅工作区内文件变更；页面关闭自动取消 |

### 与进程同名的 84 个能力

页面命名空间与进程方法一一对应，入参、返回值与限制相同，只是前缀换成 `aicode.`：

| 命名空间 | 方法 |
| --- | --- |
| `aicode.app` | `info()`、`isForeground()` |
| `aicode.fs` | `read`、`write`、`append`、`list`、`stat`、`mkdir`、`delete`、`rename`、`copy`、`readBinary`、`writeBinary` |
| `aicode.bash(command, options)` | 同 `host.bash` |
| `aicode.terminal` | `run`、`poll`、`write`、`stop`、`close`、`list` |
| `aicode.shizuku` | `exec(command, options)` |
| `aicode.ssh` | `list()`、`exec(options)` |
| `aicode.chat` | `listSessions`、`createSession`、`listMessages`、`sendMessage`、`setDraft`、`stop`、`openSession`、`getSession`、`renameSession`、`pinSession`、`deleteSession`、`getRunState`、`waitForRun`、`listApprovals`、`resolveToolApproval`、`resolveQuestion`、`resolvePlanApproval` |
| `aicode.model` | `listProviders`、`listModels`、`create`、`close`、`start`、`read`、`cancel`，另有页面专属便捷方法 `stream` |
| `aicode.providers` | `listModels`、`addModel`、`deleteModel`、`setModelContext`、`setApiKey` |
| `aicode.sessionSource` | `setMessages`、`pushEvent` |
| `aicode.tools` | `list`、`execute`、`pending`、`resolve` |
| `aicode.mcp` | `status()` |
| `aicode.http` | `request(options)` |
| `aicode.clipboard` | `read()`、`write(text)` |
| `aicode.share` | `text(text, options)`、`image(path, options)`、`file(path, options)` |
| `aicode.secrets` | `get`、`set`、`delete`、`list` |
| `aicode.permissions` | `request(options)`、`cancel(requestId)` |
| `aicode.askUser` | `pick(options)`：宿主渲染单选选择器，返回 `{ selected }` 或 `{ canceled: true }`；`options` 为 `{ sessionId, title?, options: [{ id, label, description? }], version? }` |
| `aicode.overlay` | `create`、`update`、`close`、`postMessage`，另有浮层页面专属 `self()`、`moveBy(dx, dy)`、`resize(width, height, options)`、`setDragRegion(rect)`、`setVisibilityPolicy(policy)`、`onMessage(handler)` |
| `aicode.tip(options)` | 聊天内提示条 |
| `aicode.call` | `call('webview.login', options)`；SDK 没有 `aicode.webview` 封装，应用内登录只能走通用 `call` |
| `aicode.log` | `write(level, message, options)` |
| `aicode.ui` | `openUrl(url)` |
| `aicode.applyTheme(variables)` | 把宿主主题变量写到 `document.documentElement` |

页面**没有**端口映射（`host.ports.*` 仅进程侧）。

### 事件

进程用 SDK `emit(name, payload)`（即 `plugin.event` 通知）推送的事件，宿主转发给同插件已打开的页面：`aicode.events.on(handler)` 收到 `{ name, payload }`；宿主也会推送运行状态（`chat.run.started` / `chat.run.finished`）与页面生命周期（`ui.lifecycle`）事件。返回取消订阅函数。

## 槽位与入口渲染

`uiEntries[].slot` 只接受以下 13 个值：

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
| `chat.welcome` | 聊天空态建议区 | `page` 或 `handler` | 2 |
| `chat.session.menu` | 会话长按菜单 | `page` 或 `handler` | 2 |
| `files.tree.menu` | 文件树文件 / 目录长按菜单 | 只接受 `handler` | 2 |
| `editor.selection.menu` | 代码编辑器选中文本后的浮动菜单 | 只接受 `handler` | 2 |
| `backup.data` | 备份页「选择导出数据」 | 只接受数据选项（仅 `id` / `title` / `icon`） | 1 |

12 个界面槽位已全部接入宿主 UI；入口只在插件启用时出现，排序由宿主决定。`files.tree.menu` 与 `editor.selection.menu` 的动作会带上下文：前者 `path` / `isDirectory`，后者 `selection` / `language` / `lineStart` / `lineEnd`。

动作入口可在清单里带 `picker: { "items": [{ "id", "label", "description?" }] }`：点击入口先弹宿主单选选择器，选中后把 `selected`（选中项 id）作为 handler 参数传入；取消则不执行。清单 `items` 只是出厂静态兜底，运行时也可经 `aicode.askUser.pick` / `host.askUser.pick` 现生成选项。

`backup.data` 是数据槽：清单解析与安装校验都支持，但宿主目前没有可挂载的导出项，声明后不会显示在备份页。声明它还有两个前置条件：同时声明 `contributes.backup`，且 hooks 里有 `backup.export.before`。
