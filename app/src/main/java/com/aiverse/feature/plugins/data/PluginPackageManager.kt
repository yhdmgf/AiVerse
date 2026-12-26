package com.aiverse.feature.plugins.data

/**
 * 插件依赖与开发构建使用的 Node.js 包管理器。
 *
 * 默认 [PNPM]；老用户没有该设置时也按 pnpm 处理，需要兼容时可切换为 npm。值以 [id] 持久化。
 */
enum class PluginPackageManager(val id: String, val executable: String) {
    NPM("npm", "npm"),
    PNPM("pnpm", "pnpm");

    companion object {
        fun fromId(value: String?): PluginPackageManager =
            entries.firstOrNull { it.id == value?.trim()?.lowercase() } ?: PNPM
    }
}