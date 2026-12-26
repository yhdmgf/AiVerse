package com.aiverse.feature.plugins.runtime

import com.aiverse.feature.agent.domain.container.LinuxContainerEngine
import com.aiverse.feature.plugins.data.PluginPackageManager

/**
 * 插件 Node.js 依赖链路的运行时探测与引导。
 *
 * pnpm 是可选的包管理器；旧容器可能只有 Node.js + npm，因此选择 pnpm 但缺少可执行文件时，
 * 先用现有 npm 自动安装；失败再由上层提示用户切回 npm 或手动安装。
 */
internal object PluginPackageManagerSupport {
    private const val PNPM_INSTALL_TIMEOUT_MS = 180_000L
    private const val COREPACK_ENABLE_TIMEOUT_MS = 60_000L

    /** 返回仍然缺少的命令名；缺 Node.js 时不尝试安装包管理器。 */
    suspend fun ensureAvailable(
        engine: LinuxContainerEngine,
        manager: PluginPackageManager
    ): List<String> {
        val missing = mutableListOf<String>()
        val hasNode = hasCommand(engine, "node")
        if (!hasNode) missing += "node"
        if (!hasCommand(engine, manager.executable)) {
            if (manager == PluginPackageManager.PNPM && hasNode) {
                bootstrapPnpm(engine)
            }
            if (!hasCommand(engine, manager.executable)) missing += manager.executable
        }
        return missing
    }

    private suspend fun bootstrapPnpm(engine: LinuxContainerEngine) {
        if (hasCommand(engine, "npm")) {
            runCatching {
                engine.runCommandSyncWithExit(
                    "npm install -g pnpm --no-audit --no-fund",
                    projectPath = null,
                    timeoutMs = PNPM_INSTALL_TIMEOUT_MS
                )
            }
            if (hasCommand(engine, "pnpm")) return
        }
        if (hasCommand(engine, "corepack")) {
            runCatching {
                engine.runCommandSyncWithExit(
                    "corepack enable pnpm",
                    projectPath = null,
                    timeoutMs = COREPACK_ENABLE_TIMEOUT_MS
                )
            }
        }
    }

    private suspend fun hasCommand(engine: LinuxContainerEngine, name: String): Boolean {
        val result = runCatching {
            engine.runCommandSyncWithExit(
                "command -v ${shellQuote(name)}",
                projectPath = null,
                timeoutMs = CHECK_TIMEOUT_MS
            )
        }.getOrNull()
        return result != null && result.exitCode == 0
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private const val CHECK_TIMEOUT_MS = 30_000L
}