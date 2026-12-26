package com.aiverse.feature.plugins.runtime

import android.content.Context
import com.aiverse.R
import com.aiverse.feature.agent.domain.container.ContainerInstaller
import com.aiverse.feature.agent.domain.container.LinuxContainerEngine
import com.aiverse.feature.plugins.data.PluginPackageManager
import com.aiverse.feature.plugins.data.PluginStoreSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** 开发目录命令的结果；[message] 为失败时截断后的终端输出。 */
sealed interface PluginDevCommandResult {
    data object Success : PluginDevCommandResult
    data class Failed(val message: String) : PluginDevCommandResult
}

/**
 * 在开发目录执行开发模式需要的命令：缺少依赖时安装依赖、保存后执行项目自己的 build 脚本。
 * 容器只执行固定的安装命令与项目 package.json 里登记的 build 脚本。
 */
@Singleton
class PluginDevCommandRunner @Inject constructor(
    private val installer: ContainerInstaller,
    private val engine: LinuxContainerEngine,
    private val storeSettingsRepository: PluginStoreSettingsRepository,
    @param:ApplicationContext private val appContext: Context
) {
    /** 项目 package.json 登记了 build 脚本时才需要构建；纯 JS / Python 项目直接读取目录。 */
    fun needsBuild(dir: File): Boolean {
        val file = File(dir, "package.json")
        if (!file.isFile) return false
        val scripts = runCatching {
            Json.parseToJsonElement(file.readText()).jsonObject["scripts"]?.jsonObject
        }.getOrNull() ?: return false
        return scripts["build"]?.toString()?.takeIf { it != "null" }?.isNotBlank() == true
    }

    suspend fun installDependencies(dir: File, pluginId: String): PluginDevCommandResult {
        val packageManager = storeSettingsRepository.packageManager.first()
        val missing = missingCommands("node", packageManager.executable)
        if (missing.isNotEmpty()) {
            return failed(missingToolsMessage(missing, packageManager))
        }
        val install = when (packageManager) {
            PluginPackageManager.NPM -> "npm install --no-audit --no-fund"
            PluginPackageManager.PNPM -> "pnpm install --no-frozen-lockfile"
        }
        return run(
            "cd ${shellQuote(containerPathFor(dir))} && $install",
            appContext.getString(R.string.plugin_dev_deps_tab_title, pluginId)
        )
    }

    suspend fun build(dir: File, pluginId: String, skipPages: Boolean): PluginDevCommandResult {
        val packageManager = storeSettingsRepository.packageManager.first()
        val missing = missingCommands("node", packageManager.executable)
        if (missing.isNotEmpty()) {
            return failed(missingToolsMessage(missing, packageManager))
        }
        val skip = if (skipPages) "AICODE_SKIP_PAGE_BUILD=1 " else ""
        return run(
            "cd ${shellQuote(containerPathFor(dir))} && ${skip}${packageManager.executable} run build",
            appContext.getString(R.string.plugin_dev_build_tab_title, pluginId)
        )
    }

    private fun missingToolsMessage(missing: List<String>, packageManager: PluginPackageManager): String =
        if (packageManager == PluginPackageManager.PNPM &&
            missing == listOf(PluginPackageManager.PNPM.executable)
        ) {
            appContext.getString(R.string.plugin_deps_missing_pnpm)
        } else {
            appContext.getString(
                R.string.plugin_deps_missing_tools,
                missing.joinToString(appContext.getString(R.string.common_list_separator))
            )
        }

    /** 在本地容器执行命令并等待结束；返回非零退出码或超时都视为失败。 */
    private suspend fun run(command: String, title: String): PluginDevCommandResult =
        withContext(Dispatchers.IO) {
            val result = runCatching {
                engine.runCommandSyncWithExit(command, projectPath = null, timeoutMs = COMMAND_TIMEOUT_MS)
            }.getOrElse { error ->
                return@withContext failed(error.message ?: error.javaClass.simpleName)
            }
            if (result.exitCode == 0) {
                PluginDevCommandResult.Success
            } else {
                val tail = result.output.lines().takeLast(MAX_TAIL_LINES).joinToString("\n")
                    .take(MAX_TAIL_CHARS)
                failed(tail.ifBlank { appContext.getString(R.string.plugin_deps_no_output) })
            }
        }

    private fun failed(message: String): PluginDevCommandResult = PluginDevCommandResult.Failed(message)

    private suspend fun missingCommands(vararg commands: String): List<String> =
        commands.filter { name ->
            val result = runCatching {
                engine.runCommandSyncWithExit("command -v ${shellQuote(name)}", projectPath = null, timeoutMs = CHECK_TIMEOUT_MS)
            }.getOrNull()
            result == null || result.exitCode != 0
        }

    /** 宿主文件 → 容器内路径；仅对 aiverseDir 下的文件有效（与依赖准备同一映射）。 */
    private fun containerPathFor(file: File): String {
        val base = installer.aiverseDir
        val relative = runCatching { file.relativeTo(base).path }
            .getOrElse { file.absolutePath.trimStart('/') }
        return "/root/.aiverse/$relative"
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private companion object {
        const val COMMAND_TIMEOUT_MS = 10 * 60_000L
        const val CHECK_TIMEOUT_MS = 30_000L
        const val MAX_TAIL_LINES = 30
        const val MAX_TAIL_CHARS = 2_000
        private const val TAG = "PluginDevCmd"
    }
}
