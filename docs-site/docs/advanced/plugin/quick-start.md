---
description: "AiVerse 文档「快速开始」：本篇使用独立模板创建一个 TypeScript + Vue 插件，完成构建、侧载和首次验证。源码与构建细节见 TypeScript + Vue 开发与构建。"
---

# 快速开始

本篇使用独立模板创建一个 **TypeScript + Vue** 插件，完成构建、侧载和首次验证。源码与构建细节见 [TypeScript + Vue 开发与构建](/advanced/plugin/source-build)。

## 1. 创建项目

在安装了 Node.js 18+ 和 npm 的开发环境中执行：

```bash
npm create aicode-plugin@latest my-plugin
cd my-plugin
npm install
```

按提示填写插件 ID（两段、以点分隔，例如 `community.demo-kit`）、显示名称和中文名称；不想生成页面示例时在询问时回答 `n`，或直接加参数：

```bash
npm create aicode-plugin@latest my-plugin -- --id community.demo-kit --name "Demo Kit" --no-pages
```

在 AiVerse 自带的终端里，先进入开发目录（`cd ~/.aiverse/plugin-dev`）再执行上面的命令，生成的项目会直接出现在「开发中」列表。

脚手架会把 npm 包 `create-aicode-plugin` 内置的官方模板复制到目标目录并替换示例标识；模板只在该包里维护一份。生成的项目使用已发布的 `@jieapi/plugin-sdk`，可独立开发。

项目标识在以下文件里，需要时自己核对：

| 文件 | 要修改的内容 |
| --- | --- |
| `plugin.json` | `id`、`publisher`、`repository`、`name`、`description`、`version` |
| `package.json` | `name`、`version` |

`publisher` 要与 `id` 的第一段一致，`repository` 填写自己的 HTTPS 仓库地址；用脚手架生成时 `id`、`publisher`、`name`、`package.json` 的 `name` 已按输入填好，`repository` 与 `description` 仍需自己核对。完整字段规则见 [清单参考](/advanced/plugin/manifest)。

## 2. 构建

在项目目录执行：

```bash
npm run typecheck
npm run build
```

模板生成以下运行文件：

```text
my-plugin/
├── plugin.json
├── schemas/
└── dist/
    ├── main.js
    └── pages/
        ├── index.html
        └── assets/
```

清单已将 `runtime.entry` 指向 `dist/main.js`，将 `contributes.configPage` 与 `contributes.uiEntries[].page` 指向 `dist/pages/index.html`。修改输出位置时，清单路径也要一起调整。

## 3. 开发者侧载

侧载用于开发期间验证插件，项目目录根部必须包含 `plugin.json`。

1. 在 AiVerse 的「设置 → 插件」中点击右上角设置按钮，开启「开发者侧载」。
2. 将项目放入 `~/.aiverse/plugin-dev/my-plugin/`，并确保包含最新的构建产物。
3. 回到插件页，在「开发中」标签打开项目右侧的开关：尚未登记的项目会先登记开发目录、按插件设置里选定的包管理器安装依赖（默认 npm，可切换 pnpm）并按需构建，再启用；关闭开关即停用。点击项目可进入与已安装插件相同的管理页，卸载后下次打开开关会重新注册。

「开发中」的插件与「已安装」里的插件是两套完全独立的环境：开发版在应用内使用带 `dev-` 前缀的 ID（例如 `community.demo-kit` 的开发版是 `dev-community.demo-kit`），有自己的数据目录，不会替换或影响同 ID 的已安装插件，两者的工具可以同时启用。开发版登记后会在「开发中」和「已安装」两个列表中共享同一个启停开关，并接管同 ID 正式插件在「已安装」列表中的展示，避免看起来两份状态不同步；管理页顶部多一个「重载」按钮。

侧载目录始终位于手机上的本地容器 `~/.aiverse/plugin-dev/`（宿主侧为 `filesDir/aiverse/plugin-dev/`）；远程 SSH 模式下也要把项目同步到这个本地容器目录，而不是远端服务器的用户 home。开发目录与侧载目录不同时，需要把清单、构建产物和清单引用的其他文件同步过去。

开发版直接读取开发目录，不打包成 zip：运行期直接使用项目目录里已有的依赖。首次登记或点击「重载」时宿主会用插件设置里选定的包管理器安装依赖（默认 npm，可切换 pnpm；容器缺少 node 或所选 npm 时会提示前往终端「环境安装」，选择 pnpm 但缺少或不可执行时会先尝试自动安装），项目声明了 `build` 脚本时再执行对应构建命令（`npm run build` 或 `pnpm run build`）；Python 项目的 `.venv` 需要自己在项目目录中准备好。开发版没有「准备依赖」按钮。已安装插件的依赖准备见[依赖准备](/advanced/plugin/tools-runtime#依赖准备)。侧载项目不参与在线更新，下拉「开发中」列表可重新扫描目录。

## 4. 验证与修改

打开插件详情中的配置页，确认页面可加载、配置可保存、运行时调用可返回结果。再在 AI 对话中调用插件工具，按提示确认工具授权。

按功能修改源码：

| 内容 | 位置 |
| --- | --- |
| 运行时入口与 handler | `src/index.ts`、`src/handlers/*.ts` |
| Vue 页面 | `src/pages/index.vue`、`src/pages/views/*.vue`，以及同目录的 `.ts` 和 `.html` |
| 工具参数 | `schemas/*.json` |
| 能力与入口声明 | `plugin.json` |

开发模式下不需要手动运行 `npm run watch`：保持「开发者侧载」开启，保存源码后应用会自动执行项目的 build 脚本并重载，也可在项目详情手动点击「重载」。页面源码（`src/pages`）保存后，在应用内已打开的页面里直接生效，无需重新构建；远程 SSH 模式下页面仍使用构建产物，修改后需等待自动构建完成再重载。宿主读取构建产物，请编辑 `src/`，不要直接修改生成的 `dist/`。

页面与桥接口需要在 AiVerse 中验证。运行失败时，按[日志与调试](/advanced/plugin/packaging#日志与调试)排查。

## 5. 打包交付

功能验证通过后，按[打包、导入与排错](/advanced/plugin/packaging)准备 `.zip` 并导入真机验证。添加其他能力时，可回到[能力索引](/advanced/plugin/#能力索引)查找对应参考页。
