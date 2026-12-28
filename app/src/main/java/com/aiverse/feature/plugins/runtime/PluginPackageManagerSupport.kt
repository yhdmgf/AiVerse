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
    private const val PNPM_PACKAGE = "pnpm@10"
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
        if (!isUsable(engine, manager.executable)) {
            if (manager == PluginPackageManager.PNPM && hasNode) {
                bootstrapPnpm(engine)
            }
            if (!isUsable(engine, manager.executable)) missing += manager.executable
        }
        return missing
    }

    private suspend fun bootstrapPnpm(engine: LinuxContainerEngine) {
        // pnpm 12 起改为原生二进制，在 Android PRoot 容器内可能因解释器不兼容直接报 not found；
        // 固定安装仍走 Node.js 脚本的 pnpm 10。已装有坏掉的 pnpm 时，版本探测会判为不可用并覆盖修复。
        if (hasCommand(engine, "npm")) {
            runCatching {
                engine.runCommandSyncWithExit(
                    "npm install -g $PNPM_PACKAGE --no-audit --no-fund",
                    projectPath = null,
                    timeoutMs = PNPM_INSTALL_TIMEOUT_MS
                )
            }
            if (isUsable(engine, "pnpm")) return
        }
        if (hasCommand(engine, "corepack")) {
            runCatching {
                engine.runCommandSyncWithExit(
                    "corepack enable pnpm",
                    projectPath = null,
                    timeoutMs = COREPACK_ENABLE_TIMEOUT_MS
                )
                engine.runCommandSyncWithExit(
                    "corepack prepare $PNPM_PACKAGE --activate",
                    projectPath = null,
                    timeoutMs = COREPACK_ENABLE_TIMEOUT_MS
                )
            }
        }
    }

    /** 包管理器不仅要在 PATH 中，还要能实际启动；pnpm 12 原生二进制在 PRoot 下会 command -v 成功但执行失败。 */
    private suspend fun isUsable(engine: LinuxContainerEngine, name: String): Boolean {
        if (!hasCommand(engine, name)) return false
        val result = runCatching {
            engine.runCommandSyncWithExit(
                "${shellQuote(name)} --version",
                projectPath = null,
                timeoutMs = CHECK_TIMEOUT_MS
            )
        }.getOrNull()
        return result != null && result.exitCode == 0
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