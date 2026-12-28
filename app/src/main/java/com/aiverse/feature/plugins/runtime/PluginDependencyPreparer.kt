package com.aiverse.feature.plugins.runtime

import android.content.Context
import com.aiverse.R
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.agent.domain.container.ContainerInstaller
import com.aiverse.feature.agent.domain.container.ContainerProfile
import com.aiverse.feature.agent.domain.container.LinuxContainerEngine
import com.aiverse.feature.plugins.data.PluginDependencyStore
import com.aiverse.feature.plugins.data.PluginPackageManager
import com.aiverse.feature.plugins.data.PluginPackageReader
import com.aiverse.feature.plugins.data.PluginStoreSettingsRepository
import com.aiverse.feature.plugins.domain.newmodel.PluginRuntime
import com.aiverse.feature.settings.data.repository.ContainerSettingsRepository
import com.aiverse.feature.settings.data.repository.ExecutionMode
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** 依赖准备结果；UI 按类型展示状态与原因。 */
sealed interface PluginDependencyResult {
    /** 依赖已就绪；[hash] 是依赖输入文件的摘要，文件变化后需要重新准备。 */
    data class Ready(val hash: String) : PluginDependencyResult

    /** 容器里缺少 node/包管理器或 python3/venv，引导用户去终端「环境安装」。 */
    data class MissingRuntime(val message: String) : PluginDependencyResult

    /** 安装命令失败，[message] 带截断后的输出。 */
    data class Failed(val message: String, val code: String? = null) : PluginDependencyResult
}

/**
 * 在本地容器、插件自己的安装目录里准备依赖。
 *
 * 命令完全由宿主构造，不接受插件传入；插件目录在容器内可见（`.aiverse` 绑定）。
 * pnpm 直接使用容器全局 store 的硬链接共享，不写入宿主缓存；npm / pip 继续使用独立缓存。
 */
@Singleton
class PluginDependencyPreparer @Inject constructor(
    private val installer: ContainerInstaller,
    private val engine: LinuxContainerEngine,
    private val containerSettingsRepository: ContainerSettingsRepository,
    private val storeSettingsRepository: PluginStoreSettingsRepository,
    @param:ApplicationContext private val appContext: Context
) {
    private val store: PluginDependencyStore by lazy { PluginDependencyStore(installer.aiverseDir) }

    suspend fun prepare(runtime: PluginRuntime): PluginDependencyResult {
        val dependency = runtime.dependencies
            ?: return PluginDependencyResult.Ready("")
        val packageManager = if (dependency.tool == "npm") {
            storeSettingsRepository.packageManager.first()
        } else {
            PluginPackageManager.NPM
        }
        val fingerprint = runCatching { store.fingerprint(runtime, packageManager.id) }.getOrNull()
        if (fingerprint != null) {
            if (dependency.tool == "npm" && packageManager == PluginPackageManager.PNPM) {
                if (store.isPnpmReady(runtime.installDir, fingerprint)) {
                    return PluginDependencyResult.Ready(sha256(dependency.file))
                }
            } else if (store.isReady(runtime.pluginId, fingerprint)) {
                return runCatching {
                    store.link(runtime.installDir, fingerprint, runtime.pluginId)
                    PluginDependencyResult.Ready(sha256(dependency.file))
                }.getOrElse { PluginDependencyResult.Failed(
                        appContext.getString(R.string.plugin_deps_cache_restore_failed, it.message ?: it.javaClass.simpleName)
                    ) }
            }
        }
        val profile = runtimeProfile()
        engine.notReadyHintFor(profile)?.let {
            return PluginDependencyResult.MissingRuntime(it)
        }

        val missing = if (dependency.tool == "npm") {
            PluginPackageManagerSupport.ensureAvailable(engine, packageManager)
        } else {
            checkCommands("python3")
        }
        if (missing.isNotEmpty()) {
            val message = if (dependency.tool == "npm" &&
                packageManager == PluginPackageManager.PNPM &&
                missing == listOf(PluginPackageManager.PNPM.executable)
            ) {
                appContext.getString(R.string.plugin_deps_missing_pnpm)
            } else {
                appContext.getString(
                    R.string.plugin_deps_missing_tools,
                    missing.joinToString(appContext.getString(R.string.common_list_separator))
                )
            }
            return PluginDependencyResult.MissingRuntime(message)
        }

        val staging = runCatching { store.createStaging(runtime, packageManager.id) }.getOrElse {
            return PluginDependencyResult.Failed(
                appContext.getString(R.string.plugin_deps_staging_create_failed, it.message ?: it.javaClass.simpleName)
            )
        }
        val dir = shellQuote(containerPathOf(staging))
        val command = when (dependency.tool) {
            "npm" -> runCatching {
                File(staging, "package.json").writeText(productionPackageJson(File(staging, dependency.file.name)))
                val install = when (packageManager) {
                    PluginPackageManager.NPM -> "npm install --no-save --package-lock=false --no-audit --no-fund"
                    PluginPackageManager.PNPM -> (
                        "if [ -f package-lock.json ] && [ ! -f pnpm-lock.yaml ]; then " +
                            "pnpm import >/dev/null 2>&1 || true; fi; " +
                            "pnpm install --prod --no-frozen-lockfile"
                        )
                }
                "cd $dir && $install"
            }.getOrElse {
                store.cleanupStaging()
                return PluginDependencyResult.Failed(
                    appContext.getString(R.string.plugin_deps_read_manifest_failed, it.message ?: it.javaClass.simpleName)
                )
            }
            "pip" -> "cd $dir && python3 -m venv .venv && .venv/bin/pip install --disable-pip-version-check -r ${shellQuote(dependency.file.name)}"
            else -> {
                store.cleanupStaging()
                return PluginDependencyResult.Failed(appContext.getString(R.string.plugin_deps_unsupported_tool, dependency.tool))
            }
        }

        FileLogger.i(
            TAG,
            "[${runtime.pluginId}] 准备依赖: ${if (dependency.tool == "npm") packageManager.id else dependency.tool} ${dependency.file.name}"
        )
        val result = runCatching {
            engine.runCommandSyncWithExit(command, projectPath = null, timeoutMs = PREPARE_TIMEOUT_MS)
        }.getOrElse { error ->
            store.cleanupStaging()
            return PluginDependencyResult.Failed(
                appContext.getString(R.string.plugin_deps_install_failed, error.message ?: error.javaClass.simpleName)
            )
        }

        if (result.exitCode != 0) {
            store.cleanupStaging()
            FileLogger.w(TAG, "[${runtime.pluginId}] 依赖安装失败 exitCode=${result.exitCode}")
            return PluginDependencyResult.Failed(withFallbackHint(tail(result.output), dependency.tool, packageManager))
        }
        val saved = runCatching {
            if (fingerprint == null) error(appContext.getString(R.string.plugin_deps_fingerprint_failed))
            if (dependency.tool == "npm" && packageManager == PluginPackageManager.PNPM) {
                store.installPnpmResult(runtime.installDir, staging, fingerprint)
            } else {
                if (!store.dependencyOutput(staging).exists()) {
                    error(appContext.getString(R.string.plugin_deps_no_output_dir))
                }
                store.commit(runtime.pluginId, fingerprint, staging)
                store.link(runtime.installDir, fingerprint, runtime.pluginId)
            }
        }.getOrElse { error ->
            store.cleanupStaging()
            return PluginDependencyResult.Failed(
                withFallbackHint(
                    appContext.getString(R.string.plugin_deps_cache_commit_failed, error.message ?: error.javaClass.simpleName),
                    dependency.tool,
                    packageManager
                )
            )
        }
        FileLogger.i(
            TAG,
            if (dependency.tool == "npm" && packageManager == PluginPackageManager.PNPM) {
                "[${runtime.pluginId}] 依赖准备完成，已写入插件安装目录（pnpm store 共享）"
            } else {
                "[${runtime.pluginId}] 依赖准备完成，已写入缓存"
            }
        )
        return PluginDependencyResult.Ready(sha256(dependency.file))
    }

    fun cleanupCache(knownPluginIds: Set<String>) {
        runCatching {
            store.cleanupStaging()
            store.deletePluginsNotIn(knownPluginIds)
        }
    }

    private fun productionPackageJson(file: File): String {
        val source = Json.parseToJsonElement(file.readText()).jsonObject
        val production = buildJsonObject {
            source["name"]?.let { put("name", it) }
            source["version"]?.let { put("version", it) }
            put("private", true)
            put("dependencies", source["dependencies"] ?: JsonObject(emptyMap()))
        }
        return Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), production)
    }

    private suspend fun checkCommands(vararg commands: String): List<String> {
        val missing = mutableListOf<String>()
        commands.forEach { name ->
            val result = runCatching {
                engine.runCommandSyncWithExit(
                    "command -v ${shellQuote(name)}",
                    projectPath = null,
                    timeoutMs = CHECK_TIMEOUT_MS
                )
            }.getOrNull()
            if (result == null || result.exitCode != 0) missing += name
        }
        return missing
    }

    private fun sha256(file: File): String =
        PluginPackageReader.sha256Hex(file.readBytes())

    /**
     * 宿主文件 → 容器内路径。
     *
     * TODO(适配): ContainerInstaller 没有 containerPathFor(file)。宿主把
     * [ContainerInstaller.aiverseDir] 绑定到容器 /root/.aiverse，故这里按「文件相对 aiverseDir 的路径」
     * 拼出容器路径；仅对 aiverseDir 下的文件（插件安装目录/依赖输入）有效，工作区等其它位置不适用。
     * 若后续需要通用映射，应由 Lead 决定是否给 ContainerInstaller 补 containerPathFor 等价方法。
     */
    private fun containerPathOf(file: File): String {
        val base = installer.aiverseDir
        val relative = runCatching { file.relativeTo(base).path }
            .getOrElse { file.absolutePath.trimStart('/') }
        return "/root/.aiverse/$relative"
    }

    private fun tail(output: String): String {
        val lines = output.trim().lines().takeLast(MAX_TAIL_LINES).joinToString("\n")
        return lines.take(MAX_TAIL_CHARS).ifBlank { appContext.getString(R.string.plugin_deps_no_output) }
    }

    private fun withFallbackHint(message: String, tool: String, packageManager: PluginPackageManager): String =
        if (tool == "npm" && packageManager == PluginPackageManager.PNPM) {
            message + "\n" + appContext.getString(R.string.plugin_deps_pnpm_fallback_hint)
        } else {
            message
        }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private suspend fun runtimeProfile(): ContainerProfile {
        val id = containerSettingsRepository.defaultContainerIdFlow.first()
        val profiles = containerSettingsRepository.customProfilesFlow.first()
        return profiles.firstOrNull { it.id == id && it.mode == ExecutionMode.LOCAL_PROOT }
            ?: ContainerProfile.BUILTIN_ALPINE
    }

    private companion object {
        const val TAG = "PluginDeps"
        const val PREPARE_TIMEOUT_MS = 10 * 60_000L
        const val CHECK_TIMEOUT_MS = 30_000L
        const val MAX_TAIL_LINES = 20
        const val MAX_TAIL_CHARS = 2_000
    }
}
