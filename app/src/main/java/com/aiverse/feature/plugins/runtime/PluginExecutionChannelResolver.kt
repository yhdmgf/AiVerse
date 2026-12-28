package com.aiverse.feature.plugins.runtime

import com.aiverse.feature.agent.domain.container.BackendExecutionContext
import com.aiverse.feature.agent.domain.container.RemoteSshConnection
import com.aiverse.feature.plugins.domain.PluginHostException
import com.aiverse.feature.settings.data.repository.ExecutionMode
import com.aiverse.feature.settings.data.repository.ExecutionModeHolder
import com.aiverse.feature.terminal.domain.DelegatingTerminalSessionProvider
import com.aiverse.feature.terminal.domain.TerminalSessionProvider
import com.aiverse.feature.workspace.data.repository.WorkspaceRepository
import com.aiverse.feature.workspace.domain.PathHomeResolver
import com.aiverse.feature.workspace.domain.model.Workspace
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 插件 I/O 请求使用的执行通道：跟随当前后端，或在远程模式下固定到本地/远程。 */
enum class PluginExecutionChannel {
    FOLLOW,
    LOCAL,
    REMOTE;

    companion object {
        fun parse(value: JsonElement?): PluginExecutionChannel {
            if (value == null || value is JsonNull) return FOLLOW
            if (value !is JsonPrimitive) {
                throw PluginHostException("PARAM_INVALID", "channel must be a string")
            }
            val raw = value.contentOrNull?.trim()?.lowercase()
                ?: throw PluginHostException("PARAM_INVALID", "channel must be a string")
            return when (raw) {
                "follow", "current", "default" -> FOLLOW
                "local" -> LOCAL
                "remote" -> REMOTE
                else -> throw PluginHostException(
                    "PARAM_INVALID",
                    "unknown execution channel: $raw; expected follow, local or remote"
                )
            }
        }
    }
}

/** 一次插件请求固定下来的执行环境快照。 */
internal data class PluginExecutionChannelContext(
    val channel: PluginExecutionChannel,
    val mode: ExecutionMode,
    val workspace: Workspace?,
    val homeRoot: String,
    val workspaceRoot: String,
    val nativeWorkspacePath: String?,
    val terminalProvider: TerminalSessionProvider?,
    /** 当前真实模式为远程、但本次调用显式指定 local：不绑定本地工作区，工作区根回退本地容器 HOME。 */
    val localInRemoteMode: Boolean = false
) {
    val isRemote: Boolean get() = mode == ExecutionMode.REMOTE_SSH
}

/**
 * 解析插件 API 的 `channel` 参数，并在当前协程内临时切换执行模式与绑定工作区。
 *
 * 默认 FOLLOW 完全复用当前执行环境；显式 LOCAL/REMOTE 不修改 App 的全局执行模式，
 * 只影响这一次插件调用（包括涉及的文件读写、命令与终端会话）。
 */
@Singleton
class PluginExecutionChannelResolver @Inject constructor(
    private val executionModeHolder: ExecutionModeHolder,
    private val workspaceRepository: WorkspaceRepository,
    private val homeResolver: PathHomeResolver,
    private val remoteSshConnection: RemoteSshConnection,
    private val terminalProviders: DelegatingTerminalSessionProvider
) {

    internal suspend fun <T> withChannel(
        value: JsonElement?,
        block: suspend (PluginExecutionChannelContext) -> T
    ): T {
        val context = resolve(value)
        val elements = executionModeHolder.overrideMode(context.mode) +
            BackendExecutionContext.bind(workspace = context.workspace) +
            callContext.asContextElement(context)
        return withContext(elements) { block(context) }
    }

    internal suspend fun resolve(value: JsonElement?): PluginExecutionChannelContext {
        val requested = PluginExecutionChannel.parse(value)
        val activeMode = executionModeHolder.currentMode()
        val targetMode = when (requested) {
            PluginExecutionChannel.FOLLOW -> activeMode
            PluginExecutionChannel.LOCAL -> ExecutionMode.LOCAL_PROOT
            PluginExecutionChannel.REMOTE -> {
                if (activeMode != ExecutionMode.REMOTE_SSH) {
                    throw PluginHostException(
                        "CHANNEL_UNAVAILABLE",
                        "remote execution channel is available only while the app is in remote mode"
                    )
                }
                ExecutionMode.REMOTE_SSH
            }
        }
        // 远程模式下显式 local：当前会话在远端，不能把不相关的本地工作区绑到 /root/workspace。
        // 只切到本地容器 HOME 执行，不绑定任何工作区，也不因没有本地工作区报错。
        val localInRemoteMode = requested == PluginExecutionChannel.LOCAL &&
            activeMode == ExecutionMode.REMOTE_SSH
        val workspace: Workspace? = if (localInRemoteMode) null else workspaceRepository.current.value
        val homeRoot = when (targetMode) {
            ExecutionMode.LOCAL_PROOT -> (homeResolver.containerHome ?: "/root").trimEnd('/')
            ExecutionMode.REMOTE_SSH -> (remoteSshConnection.remoteHome ?: "/root").trimEnd('/')
        }
        val workspaceRoot = when {
            localInRemoteMode -> homeRoot
            targetMode == ExecutionMode.LOCAL_PROOT -> "$homeRoot/workspace"
            else -> workspace?.path ?: workspaceRepository.currentPath()
        }
        val nativeWorkspacePath = when {
            localInRemoteMode -> null
            else -> workspace?.path ?: workspaceRepository.currentPath()
        }
        return PluginExecutionChannelContext(
            channel = requested,
            mode = targetMode,
            workspace = workspace,
            homeRoot = homeRoot,
            workspaceRoot = workspaceRoot,
            nativeWorkspacePath = nativeWorkspacePath,
            terminalProvider = terminalProviders.providerForMode(targetMode),
            localInRemoteMode = localInRemoteMode
        )
    }

    internal companion object {
        private val callContext = ThreadLocal<PluginExecutionChannelContext>()

        /** 当前协程若处于插件执行通道内，返回本次通道快照。 */
        internal fun currentContext(): PluginExecutionChannelContext? = callContext.get()
    }
}
