import { defineConfig } from 'vitepress'
import { createHash } from 'node:crypto'
import { readFileSync } from 'node:fs'

// 站点样式带内容哈希：CDN 忽略查询串，只有换文件名才能避开旧缓存。
const customCssHash = createHash('sha1')
  .update(readFileSync(new URL('../docs/public/custom-app.css', import.meta.url)))
  .digest('hex')
  .slice(0, 10)

const siteData = {
  "lang": "en-US",
  "dir": "ltr",
  "title": "AiVerse",
  "titleTemplate": ":title - AiVerse 官网",
  "description": "AiVerse 是一款开源的 Android 端 AI 编程与移动工作站工具。内置 Linux 容器与终端环境，AI Agent 可自主读写文件、执行 Shell 命令与运行构建，深度集成 MCP 协议、Git 版本控制与远程 SSH 开发。",
  "base": "/",
  "head": [],
  "router": {
    "prefetchLinks": true
  },
  "appearance": true,
  "themeConfig": {
    "nav": [
      {
        "text": "使用手册",
        "link": "/guide/quick-start",
        "activeMatch": "/guide/"
      },
      {
        "text": "进阶教程",
        "link": "/advanced/build-android-app",
        "activeMatch": "/advanced/"
      },
      {
        "text": "下载",
        "link": "/download"
      },
      {
        "text": "用户协议",
        "link": "/terms"
      },
      {
        "text": "隐私政策",
        "link": "/privacy"
      }
    ],
    "sidebar": {
      "/guide/": [
        {
          "text": "入门",
          "items": [
            {
              "text": "快速上手",
              "link": "/guide/quick-start"
            },
            {
              "text": "功能总览",
              "link": "/guide/overview"
            },
            {
              "text": "免费供应商",
              "link": "/guide/free-providers"
            }
          ]
        },
        {
          "text": "核心工作流",
          "items": [
            {
              "text": "聊天界面导览",
              "link": "/guide/chat"
            },
            {
              "text": "会话管理",
              "link": "/guide/sessions"
            },
            {
              "text": "角色系统",
              "link": "/guide/roles"
            },
            {
              "text": "四种模式（Build / Plan / Auto / Expert）",
              "link": "/guide/modes"
            },
            {
              "text": "会话目标（Goal）",
              "link": "/guide/goal"
            },
            {
              "text": "定时任务",
              "link": "/guide/scheduler"
            },
            {
              "text": "检查点与撤销",
              "link": "/guide/checkpoint"
            },
            {
              "text": "终端",
              "link": "/guide/terminal"
            },
            {
              "text": "内置浏览器",
              "link": "/guide/browser"
            },
            {
              "text": "文件浏览与代码编辑",
              "link": "/guide/files"
            },
            {
              "text": "手绘画布",
              "link": "/guide/canvas"
            },
            {
              "text": "Git 版本管理",
              "link": "/guide/git"
            },
            {
              "text": "平板与大屏适配",
              "link": "/guide/tablet"
            }
          ]
        },
        {
          "text": "模型与用量",
          "items": [
            {
              "text": "AI 供应商与模型",
              "link": "/guide/providers"
            },
            {
              "text": "默认与专用模型",
              "link": "/guide/default-models"
            },
            {
              "text": "Token 统计与费用",
              "link": "/guide/token-stats"
            }
          ]
        },
        {
          "text": "执行环境",
          "items": [
            {
              "text": "容器与镜像",
              "link": "/guide/container"
            },
            {
              "text": "远程 SSH 模式",
              "link": "/guide/remote-ssh"
            },
            {
              "text": "工作区同步",
              "link": "/guide/sync"
            },
            {
              "text": "网络代理",
              "link": "/guide/proxy"
            }
          ]
        },
        {
          "text": "扩展能力",
          "items": [
            {
              "text": "MCP 服务器",
              "link": "/guide/mcp"
            },
            {
              "text": "技能",
              "link": "/guide/skills"
            },
            {
              "text": "子代理",
              "link": "/guide/subagent"
            },
            {
              "text": "Shizuku 工具",
              "link": "/guide/shizuku"
            },
            {
              "text": "自定义提示词",
              "link": "/guide/custom-prompts"
            },
            {
              "text": "记忆与项目规则",
              "link": "/guide/memory"
            },
            {
              "text": "插件安装与使用",
              "link": "/guide/scripts"
            }
          ]
        },
        {
          "text": "设置与维护",
          "items": [
            {
              "text": "偏好设置",
              "link": "/guide/general"
            },
            {
              "text": "外观与语言",
              "link": "/guide/appearance"
            },
            {
              "text": "语音朗读",
              "link": "/guide/tts"
            },
            {
              "text": "工具授权",
              "link": "/guide/permissions"
            },
            {
              "text": "软件权限",
              "link": "/guide/app-permissions"
            },
            {
              "text": "后台运行",
              "link": "/guide/background-run"
            },
            {
              "text": "日志与故障排查",
              "link": "/guide/logs"
            },
            {
              "text": "常见错误提示",
              "link": "/guide/error-codes"
            },
            {
              "text": "存储空间",
              "link": "/guide/storage"
            },
            {
              "text": "备份与还原",
              "link": "/guide/backup"
            },
            {
              "text": "关于与更新",
              "link": "/guide/about"
            },
            {
              "text": "用户协议",
              "link": "/terms"
            },
            {
              "text": "隐私政策",
              "link": "/privacy"
            }
          ]
        }
      ],
      "/advanced/": [
        {
          "text": "环境搭建",
          "items": [
            {
              "text": "在容器中编译 Android 应用",
              "link": "/advanced/build-android-app"
            },
            {
              "text": "在容器中编译 Flutter 应用",
              "link": "/advanced/build-flutter-app"
            },
            {
              "text": "在容器中构建 Flutter release APK",
              "link": "/advanced/build-flutter-release"
            },
            {
              "text": "安装 Playwright 浏览器自动化",
              "link": "/advanced/playwright-mcp"
            }
          ]
        },
        {
          "text": "设备调试",
          "items": [
            {
              "text": "用 adb 无线调试其他设备",
              "link": "/advanced/adb-wireless-debug"
            }
          ]
        },
        {
          "text": "模型与推理",
          "items": [
            {
              "text": "思考强度与关闭思考",
              "link": "/advanced/reasoning-modes"
            }
          ]
        },
        {
          "text": "扩展开发",
          "items": [
            {
              "text": "自定义面板",
              "link": "/advanced/dashboard-cards"
            },
            {
              "text": "插件开发",
              "collapsed": false,
              "items": [
                {
                  "text": "入门与交付",
                  "collapsed": false,
                  "items": [
                    {
                      "text": "开发总览",
                      "link": "/advanced/plugin/"
                    },
                    {
                      "text": "快速开始",
                      "link": "/advanced/plugin/quick-start"
                    },
                    {
                      "text": "TypeScript + Vue 开发与构建",
                      "link": "/advanced/plugin/source-build"
                    },
                    {
                      "text": "打包、导入与排错",
                      "link": "/advanced/plugin/packaging"
                    }
                  ]
                },
                {
                  "text": "能力参考",
                  "collapsed": false,
                  "items": [
                    {
                      "text": "plugin.json 清单参考",
                      "link": "/advanced/plugin/manifest"
                    },
                    {
                      "text": "AI 工具与插件运行时",
                      "link": "/advanced/plugin/tools-runtime"
                    },
                    {
                      "text": "插件页面与宿主接口",
                      "link": "/advanced/plugin/ui-pages"
                    },
                    {
                      "text": "页面样式、组件与事件",
                      "link": "/advanced/plugin/ui-components"
                    },
                    {
                      "text": "技能、子代理与 MCP",
                      "link": "/advanced/plugin/skills-agents-mcp"
                    },
                    {
                      "text": "模型句柄与流式调用",
                      "link": "/advanced/plugin/model-handles"
                    },
                    {
                      "text": "生命周期 Hooks",
                      "link": "/advanced/plugin/hooks"
                    },
                    {
                      "text": "系统浮层",
                      "link": "/advanced/plugin/overlay"
                    },
                    {
                      "text": "Shizuku 与插件提供商",
                      "link": "/advanced/plugin/shizuku-providers"
                    }
                  ]
                },
                {
                  "text": "本仓库独有能力",
                  "collapsed": false,
                  "items": [
                    {
                      "text": "安装与导入流程",
                      "link": "/advanced/plugin/start"
                    },
                    {
                      "text": "工具链、SDK 与示例插件",
                      "link": "/advanced/plugin/sdk"
                    },
                    {
                      "text": "页面桥与槽位入口",
                      "link": "/advanced/plugin/page"
                    },
                    {
                      "text": "进程侧 host.* 接口",
                      "link": "/advanced/plugin/host-api"
                    },
                    {
                      "text": "贡献与授权声明",
                      "link": "/advanced/plugin/contributions"
                    },
                    {
                      "text": "运行时协议与委托执行",
                      "link": "/advanced/plugin/runtime"
                    },
                    {
                      "text": "外部会话源协议",
                      "link": "/advanced/plugin/session"
                    }
                  ]
                }
              ]
            }
          ]
        }
      ],
      "/en/guide/": [
        {
          "text": "Getting Started",
          "items": [
            {
              "text": "Quick Start",
              "link": "/en/guide/quick-start"
            },
            {
              "text": "Feature Overview",
              "link": "/en/guide/overview"
            },
            {
              "text": "Free Vendors",
              "link": "/en/guide/free-providers"
            }
          ]
        },
        {
          "text": "Core Workflows",
          "items": [
            {
              "text": "Chat Interface Tour",
              "link": "/en/guide/chat"
            },
            {
              "text": "Session Management",
              "link": "/en/guide/sessions"
            },
            {
              "text": "Roles",
              "link": "/en/guide/roles"
            },
            {
              "text": "Four Modes (Build / Plan / Auto / Expert)",
              "link": "/en/guide/modes"
            },
            {
              "text": "Session Goal",
              "link": "/en/guide/goal"
            },
            {
              "text": "Scheduled Tasks",
              "link": "/en/guide/scheduler"
            },
            {
              "text": "Checkpoints & Undo",
              "link": "/en/guide/checkpoint"
            },
            {
              "text": "Terminal",
              "link": "/en/guide/terminal"
            },
            {
              "text": "Built-in Browser",
              "link": "/en/guide/browser"
            },
            {
              "text": "File Browsing & Code Editing",
              "link": "/en/guide/files"
            },
            {
              "text": "Sketch Canvas",
              "link": "/en/guide/canvas"
            },
            {
              "text": "Git Version Control",
              "link": "/en/guide/git"
            },
            {
              "text": "Tablet & Large Screen",
              "link": "/en/guide/tablet"
            }
          ]
        },
        {
          "text": "Models & Usage",
          "items": [
            {
              "text": "AI Vendors & Models",
              "link": "/en/guide/providers"
            },
            {
              "text": "Default & Dedicated Models",
              "link": "/en/guide/default-models"
            },
            {
              "text": "Token Stats & Cost",
              "link": "/en/guide/token-stats"
            }
          ]
        },
        {
          "text": "Runtime Environment",
          "items": [
            {
              "text": "Container & Images",
              "link": "/en/guide/container"
            },
            {
              "text": "Remote SSH Mode",
              "link": "/en/guide/remote-ssh"
            },
            {
              "text": "Workspace Sync",
              "link": "/en/guide/sync"
            },
            {
              "text": "Network Proxy",
              "link": "/en/guide/proxy"
            }
          ]
        },
        {
          "text": "Extensions",
          "items": [
            {
              "text": "MCP Servers",
              "link": "/en/guide/mcp"
            },
            {
              "text": "Skills",
              "link": "/en/guide/skills"
            },
            {
              "text": "Subagents",
              "link": "/en/guide/subagent"
            },
            {
              "text": "Shizuku Tools",
              "link": "/en/guide/shizuku"
            },
            {
              "text": "Custom Prompts",
              "link": "/en/guide/custom-prompts"
            },
            {
              "text": "Memory & Project Rules",
              "link": "/en/guide/memory"
            },
            {
              "text": "Plugin Install & Use",
              "link": "/en/guide/scripts"
            }
          ]
        },
        {
          "text": "Settings & Maintenance",
          "items": [
            {
              "text": "General Settings",
              "link": "/en/guide/general"
            },
            {
              "text": "Appearance & Language",
              "link": "/en/guide/appearance"
            },
            {
              "text": "Text-to-Speech",
              "link": "/en/guide/tts"
            },
            {
              "text": "Tool Authorization",
              "link": "/en/guide/permissions"
            },
            {
              "text": "System Permissions",
              "link": "/en/guide/app-permissions"
            },
            {
              "text": "Background Run",
              "link": "/en/guide/background-run"
            },
            {
              "text": "Logs & Troubleshooting",
              "link": "/en/guide/logs"
            },
            {
              "text": "Common Error Messages",
              "link": "/en/guide/error-codes"
            },
            {
              "text": "Storage",
              "link": "/en/guide/storage"
            },
            {
              "text": "Backup & Restore",
              "link": "/en/guide/backup"
            },
            {
              "text": "About & Updates",
              "link": "/en/guide/about"
            },
            {
              "text": "User Agreement",
              "link": "/en/terms"
            },
            {
              "text": "Privacy Policy",
              "link": "/en/privacy"
            }
          ]
        }
      ],
      "/en/advanced/": [
        {
          "text": "Environment Setup",
          "items": [
            {
              "text": "Build Android Apps in the Container",
              "link": "/en/advanced/build-android-app"
            },
            {
              "text": "Build Flutter Apps in the Container",
              "link": "/en/advanced/build-flutter-app"
            },
            {
              "text": "Build a Flutter Release APK in the Container",
              "link": "/en/advanced/build-flutter-release"
            },
            {
              "text": "Install Playwright Browser Automation",
              "link": "/en/advanced/playwright-mcp"
            }
          ]
        },
        {
          "text": "Device Debugging",
          "items": [
            {
              "text": "Debug Other Devices over Wireless adb",
              "link": "/en/advanced/adb-wireless-debug"
            }
          ]
        },
        {
          "text": "Models & Reasoning",
          "items": [
            {
              "text": "Thinking Effort & Disabling Thinking",
              "link": "/en/advanced/reasoning-modes"
            }
          ]
        },
        {
          "text": "Extension Development",
          "items": [
            {
              "text": "Custom Dashboard Cards",
              "link": "/en/advanced/dashboard-cards"
            },
            {
              "text": "Plugin Development",
              "collapsed": false,
              "items": [
                {
                  "text": "Getting Started & Delivery",
                  "collapsed": false,
                  "items": [
                    {
                      "text": "Overview",
                      "link": "/en/advanced/plugin/"
                    },
                    {
                      "text": "Quick Start",
                      "link": "/en/advanced/plugin/quick-start"
                    },
                    {
                      "text": "TypeScript + Vue Development & Build",
                      "link": "/en/advanced/plugin/source-build"
                    },
                    {
                      "text": "Packaging, Import & Troubleshooting",
                      "link": "/en/advanced/plugin/packaging"
                    }
                  ]
                },
                {
                  "text": "Capability Reference",
                  "collapsed": false,
                  "items": [
                    {
                      "text": "plugin.json Manifest Reference",
                      "link": "/en/advanced/plugin/manifest"
                    },
                    {
                      "text": "AI Tools and Plugin Runtime",
                      "link": "/en/advanced/plugin/tools-runtime"
                    },
                    {
                      "text": "Plugin Pages & Host Interfaces",
                      "link": "/en/advanced/plugin/ui-pages"
                    },
                    {
                      "text": "Page Styles, Components & Events",
                      "link": "/en/advanced/plugin/ui-components"
                    },
                    {
                      "text": "Skills, Subagents & MCP",
                      "link": "/en/advanced/plugin/skills-agents-mcp"
                    },
                    {
                      "text": "Model Handles & Streaming Calls",
                      "link": "/en/advanced/plugin/model-handles"
                    },
                    {
                      "text": "Lifecycle Hooks",
                      "link": "/en/advanced/plugin/hooks"
                    },
                    {
                      "text": "System Overlays",
                      "link": "/en/advanced/plugin/overlay"
                    },
                    {
                      "text": "Shizuku & Plugin Providers",
                      "link": "/en/advanced/plugin/shizuku-providers"
                    }
                  ]
                },
                {
                  "text": "Repository-only Capabilities",
                  "collapsed": false,
                  "items": [
                    {
                      "text": "Install & Import Flow",
                      "link": "/en/advanced/plugin/start"
                    },
                    {
                      "text": "Toolchain, SDK & Sample Plugins",
                      "link": "/en/advanced/plugin/sdk"
                    },
                    {
                      "text": "Page Bridge & Slot Entries",
                      "link": "/en/advanced/plugin/page"
                    },
                    {
                      "text": "Process-side host.* API",
                      "link": "/en/advanced/plugin/host-api"
                    },
                    {
                      "text": "Contributions & Authorization Declarations",
                      "link": "/en/advanced/plugin/contributions"
                    },
                    {
                      "text": "Runtime Protocol & Delegated Execution",
                      "link": "/en/advanced/plugin/runtime"
                    },
                    {
                      "text": "External Session Source Protocol",
                      "link": "/en/advanced/plugin/session"
                    }
                  ]
                }
              ]
            }
          ]
        }
      ]
    },
    "socialLinks": [
      {
        "icon": "github",
        "link": "https://github.com/yhdmgf/AiVerse"
      }
    ],
    "search": {
      "provider": "local"
    },
    "outline": {
      "label": "页面导航",
      "level": [
        2,
        3
      ]
    },
    "docFooter": {
      "prev": "上一页",
      "next": "下一页"
    },
    "lastUpdatedText": "最后更新于",
    "darkModeSwitchLabel": "主题",
    "lightModeSwitchTitle": "切换到浅色模式",
    "darkModeSwitchTitle": "切换到深色模式",
    "sidebarMenuLabel": "菜单",
    "returnToTopLabel": "回到顶部",
    "footer": {
      "message": "基于 GPL-3.0 协议开源",
      "copyright": "Copyright © 2026-至今 AiVerse"
    }
  },
  "locales": {
    "root": {
      "label": "简体中文",
      "lang": "zh-Hans"
    },
    "en": {
      "label": "English",
      "lang": "en",
      "title": "AiVerse",
      "titleTemplate": ":title - AiVerse",
      "description": "AiVerse is an open-source AI coding and mobile workstation tool for Android. It ships with a built-in Linux container and terminal, letting the AI Agent read and write files, run shell commands and builds on its own — with deep integration of the MCP protocol, Git version control and remote SSH development.",
      "head": [
        [
          "meta",
          {
            "name": "keywords",
            "content": "AiVerse, Android AI coding, mobile development, Linux terminal, PRoot, Termux, AI Agent, MCP, code editor, Git client, mobile workstation, remote SSH"
          }
        ],
        [
          "meta",
          {
            "property": "og:title",
            "content": "AiVerse - AI Coding Tool & Linux Terminal on Android"
          }
        ],
        [
          "meta",
          {
            "property": "og:description",
            "content": "An open-source AI coding tool for Android with a built-in Linux container and terminal. AI Agent edits code, runs commands and builds; supports MCP tools, Git and remote SSH."
          }
        ],
        [
          "meta",
          {
            "name": "twitter:title",
            "content": "AiVerse - AI Coding Tool & Linux Terminal on Android"
          }
        ],
        [
          "meta",
          {
            "name": "twitter:description",
            "content": "An open-source AI coding tool for Android with a built-in Linux container and terminal. AI Agent edits code, runs commands and builds; supports MCP tools, Git and remote SSH."
          }
        ]
      ],
      "themeConfig": {
        "nav": [
          {
            "text": "Guide",
            "link": "/en/guide/quick-start",
            "activeMatch": "/en/guide/"
          },
          {
            "text": "Advanced",
            "link": "/en/advanced/build-android-app",
            "activeMatch": "/en/advanced/"
          },
          {
            "text": "Download",
            "link": "/en/download"
          },
          {
            "text": "User Agreement",
            "link": "/en/terms"
          },
          {
            "text": "Privacy",
            "link": "/en/privacy"
          }
        ],
        "sidebar": {
          "/en/guide/": [
            {
              "text": "Getting Started",
              "items": [
                {
                  "text": "Quick Start",
                  "link": "/en/guide/quick-start"
                },
                {
                  "text": "Feature Overview",
                  "link": "/en/guide/overview"
                },
                {
                  "text": "Free Vendors",
                  "link": "/en/guide/free-providers"
                }
              ]
            },
            {
              "text": "Core Workflows",
              "items": [
                {
                  "text": "Chat Interface Tour",
                  "link": "/en/guide/chat"
                },
                {
                  "text": "Session Management",
                  "link": "/en/guide/sessions"
                },
                {
                  "text": "Roles",
                  "link": "/en/guide/roles"
                },
                {
                  "text": "Four Modes (Build / Plan / Auto / Expert)",
                  "link": "/en/guide/modes"
                },
                {
                  "text": "Session Goal",
                  "link": "/en/guide/goal"
                },
                {
                  "text": "Checkpoints & Undo",
                  "link": "/en/guide/checkpoint"
                },
                {
                  "text": "Terminal",
                  "link": "/en/guide/terminal"
                },
                {
                  "text": "Built-in Browser",
                  "link": "/en/guide/browser"
                },
                {
                  "text": "File Browsing & Code Editing",
                  "link": "/en/guide/files"
                },
                {
                  "text": "Git Version Control",
                  "link": "/en/guide/git"
                },
                {
                  "text": "Tablet & Large Screen",
                  "link": "/en/guide/tablet"
                }
              ]
            },
            {
              "text": "Models & Usage",
              "items": [
                {
                  "text": "AI Vendors & Models",
                  "link": "/en/guide/providers"
                },
                {
                  "text": "Default & Dedicated Models",
                  "link": "/en/guide/default-models"
                },
                {
                  "text": "Token Stats & Cost",
                  "link": "/en/guide/token-stats"
                }
              ]
            },
            {
              "text": "Runtime Environment",
              "items": [
                {
                  "text": "Container & Images",
                  "link": "/en/guide/container"
                },
                {
                  "text": "Remote SSH Mode",
                  "link": "/en/guide/remote-ssh"
                },
                {
                  "text": "Workspace Sync",
                  "link": "/en/guide/sync"
                },
                {
                  "text": "Network Proxy",
                  "link": "/en/guide/proxy"
                }
              ]
            },
            {
              "text": "Extensions",
              "items": [
                {
                  "text": "MCP Servers",
                  "link": "/en/guide/mcp"
                },
                {
                  "text": "Skills",
                  "link": "/en/guide/skills"
                },
                {
                  "text": "Subagents",
                  "link": "/en/guide/subagent"
                },
                {
                  "text": "Shizuku Tools",
                  "link": "/en/guide/shizuku"
                },
                {
                  "text": "Custom Prompts",
                  "link": "/en/guide/custom-prompts"
                },
                {
                  "text": "Memory & Project Rules",
                  "link": "/en/guide/memory"
                },
                {
                  "text": "Plugin Install & Use",
                  "link": "/en/guide/scripts"
                }
              ]
            },
            {
              "text": "Settings & Maintenance",
              "items": [
                {
                  "text": "General Settings",
                  "link": "/en/guide/general"
                },
                {
                  "text": "Appearance & Language",
                  "link": "/en/guide/appearance"
                },
                {
                  "text": "Text-to-Speech",
                  "link": "/en/guide/tts"
                },
                {
                  "text": "Tool Authorization",
                  "link": "/en/guide/permissions"
                },
                {
                  "text": "System Permissions",
                  "link": "/en/guide/app-permissions"
                },
                {
                  "text": "Background Run",
                  "link": "/en/guide/background-run"
                },
                {
                  "text": "Logs & Troubleshooting",
                  "link": "/en/guide/logs"
                },
                {
                  "text": "Common Error Messages",
                  "link": "/en/guide/error-codes"
                },
                {
                  "text": "Storage",
                  "link": "/en/guide/storage"
                },
                {
                  "text": "Backup & Restore",
                  "link": "/en/guide/backup"
                },
                {
                  "text": "About & Updates",
                  "link": "/en/guide/about"
                },
                {
                  "text": "User Agreement",
                  "link": "/en/terms"
                },
                {
                  "text": "Privacy Policy",
                  "link": "/en/privacy"
                }
              ]
            }
          ],
          "/en/advanced/": [
            {
              "text": "Environment Setup",
              "items": [
                {
                  "text": "Build Android Apps in the Container",
                  "link": "/en/advanced/build-android-app"
                },
                {
                  "text": "Build Flutter Apps in the Container",
                  "link": "/en/advanced/build-flutter-app"
                },
                {
                  "text": "Build a Flutter Release APK in the Container",
                  "link": "/en/advanced/build-flutter-release"
                },
                {
                  "text": "Install Playwright Browser Automation",
                  "link": "/en/advanced/playwright-mcp"
                }
              ]
            },
            {
              "text": "Device Debugging",
              "items": [
                {
                  "text": "Debug Other Devices over Wireless adb",
                  "link": "/en/advanced/adb-wireless-debug"
                }
              ]
            },
            {
              "text": "Models & Reasoning",
              "items": [
                {
                  "text": "Thinking Effort & Disabling Thinking",
                  "link": "/en/advanced/reasoning-modes"
                }
              ]
            },
            {
              "text": "Extension Development",
              "items": [
                {
                  "text": "Custom Dashboard Cards",
                  "link": "/en/advanced/dashboard-cards"
                },
                {
                  "text": "Plugin Development",
                  "collapsed": false,
                  "items": [
                {
                  "text": "Getting Started & Delivery",
                  "collapsed": false,
                  "items": [
                    {
                      "text": "Overview",
                      "link": "/en/advanced/plugin/"
                    },
                    {
                      "text": "Quick Start",
                      "link": "/en/advanced/plugin/quick-start"
                    },
                    {
                      "text": "TypeScript + Vue Development & Build",
                      "link": "/en/advanced/plugin/source-build"
                    },
                    {
                      "text": "Packaging, Import & Troubleshooting",
                      "link": "/en/advanced/plugin/packaging"
                    }
                  ]
                },
                {
                  "text": "Capability Reference",
                  "collapsed": false,
                  "items": [
                    {
                      "text": "plugin.json Manifest Reference",
                      "link": "/en/advanced/plugin/manifest"
                    },
                    {
                      "text": "AI Tools and Plugin Runtime",
                      "link": "/en/advanced/plugin/tools-runtime"
                    },
                    {
                      "text": "Plugin Pages & Host Interfaces",
                      "link": "/en/advanced/plugin/ui-pages"
                    },
                    {
                      "text": "Page Styles, Components & Events",
                      "link": "/en/advanced/plugin/ui-components"
                    },
                    {
                      "text": "Skills, Subagents & MCP",
                      "link": "/en/advanced/plugin/skills-agents-mcp"
                    },
                    {
                      "text": "Model Handles & Streaming Calls",
                      "link": "/en/advanced/plugin/model-handles"
                    },
                    {
                      "text": "Lifecycle Hooks",
                      "link": "/en/advanced/plugin/hooks"
                    },
                    {
                      "text": "System Overlays",
                      "link": "/en/advanced/plugin/overlay"
                    },
                    {
                      "text": "Shizuku & Plugin Providers",
                      "link": "/en/advanced/plugin/shizuku-providers"
                    }
                  ]
                },
                {
                  "text": "Repository-only Capabilities",
                  "collapsed": false,
                  "items": [
                    {
                      "text": "Install & Import Flow",
                      "link": "/en/advanced/plugin/start"
                    },
                    {
                      "text": "Toolchain, SDK & Sample Plugins",
                      "link": "/en/advanced/plugin/sdk"
                    },
                    {
                      "text": "Page Bridge & Slot Entries",
                      "link": "/en/advanced/plugin/page"
                    },
                    {
                      "text": "Process-side host.* API",
                      "link": "/en/advanced/plugin/host-api"
                    },
                    {
                      "text": "Contributions & Authorization Declarations",
                      "link": "/en/advanced/plugin/contributions"
                    },
                    {
                      "text": "Runtime Protocol & Delegated Execution",
                      "link": "/en/advanced/plugin/runtime"
                    },
                    {
                      "text": "External Session Source Protocol",
                      "link": "/en/advanced/plugin/session"
                    }
                  ]
                }
              ]
                }
              ]
            }
          ]
        },
        "outline": {
          "label": "On this page",
          "level": [
            2,
            3
          ]
        },
        "docFooter": {
          "prev": "Previous",
          "next": "Next"
        },
        "lastUpdatedText": "Last updated",
        "darkModeSwitchLabel": "Theme",
        "lightModeSwitchTitle": "Switch to light mode",
        "darkModeSwitchTitle": "Switch to dark mode",
        "sidebarMenuLabel": "Menu",
        "returnToTopLabel": "Back to top",
        "footer": {
          "message": "Open source under GPL-3.0",
          "copyright": "Copyright © 2026-present AiVerse"
        }
      }
    }
  },
  "scrollOffset": 134,
  "cleanUrls": true
} as const

export default defineConfig({
  srcDir: './docs',
  lang: siteData.lang,
  title: siteData.title,
  titleTemplate: siteData.titleTemplate,
  description: siteData.description,
  cleanUrls: true,
  lastUpdated: true,
  sitemap: {
    hostname: 'https://www.aivapp.cn',
    transformItems(items) {
      // 追加非 Markdown 路由的静态页：下载 / 版本历史（中英成对 hreflang）
      const staticPages = [
        {
          url: '/download',
          links: [
            { url: '/download', lang: 'zh-Hans' },
            { url: '/en/download', lang: 'en' }
          ]
        },
        {
          url: '/versions',
          links: [
            { url: '/versions', lang: 'zh-Hans' },
            { url: '/en/versions', lang: 'en' }
          ]
        },
        {
          url: '/en/download',
          links: [
            { url: '/download', lang: 'zh-Hans' },
            { url: '/en/download', lang: 'en' }
          ]
        },
        {
          url: '/en/versions',
          links: [
            { url: '/versions', lang: 'zh-Hans' },
            { url: '/en/versions', lang: 'en' }
          ]
        },
      ]
      return [...items, ...staticPages]
    }
  },
  head: [
    ['link', { rel: 'icon', href: '/favicon.ico', type: 'image/x-icon' }],
    ['link', { rel: 'stylesheet', href: `/custom-app.${customCssHash}.css` }],
    ['script', { src: '/site-enhance2.js' }]
  ],
  locales: siteData.locales,
  themeConfig: siteData.themeConfig
})
