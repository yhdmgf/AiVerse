package com.aiverse.feature.plugins.runtime

import com.aiverse.feature.agent.domain.container.CommandEngine
import com.aiverse.feature.agent.domain.container.ContainerInstaller
import com.aiverse.feature.agent.domain.container.ContainerProfile
import com.aiverse.feature.agent.domain.container.LinuxContainerEngine
import com.aiverse.feature.plugins.domain.PluginHostException
import com.aiverse.feature.plugins.domain.PluginHostPaths
import com.aiverse.feature.plugins.domain.PluginManager
import com.aiverse.feature.plugins.domain.newmodel.PluginRuntime
import com.aiverse.feature.plugins.data.PluginStoreSettingsRepository
import com.aiverse.feature.plugins.overlay.AppForegroundMonitor
import com.aiverse.feature.plugins.overlay.PluginOverlayException
import com.aiverse.feature.plugins.overlay.PluginOverlayManager
import com.aiverse.feature.settings.data.repository.ContainerSettingsRepository
import com.aiverse.feature.settings.data.repository.ExecutionMode
import com.aiverse.feature.settings.data.repository.ExecutionModeHolder
import com.aiverse.feature.workspace.data.repository.WorkspaceRepository
import com.aiverse.feature.workspace.domain.FileAccessProvider
import com.aiverse.feature.workspace.domain.PathHomeResolver
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * 插件运行时的宿主门面：按插件版本管理容器内进程，把工具/hook 调用转成 JSON-RPC。
 *
 * 进程在本地容器中运行（SSH 模式下同样在手机端），cwd 是插件自己的安装目录，
 * 因此可以直接读取包内文件、`node_modules` 或虚拟环境。插件主动发来的 host API
 * 请求复用 [PluginHostPaths]，与页面桥的文件限制保持一致。
 *
 * host.* 分发按「核心+降级」决策：能映射到 AiVerse 宿主类的方法直接调用；
 * AiVerse 尚未实现的宿主能力抛 [PluginProcessException]（code=METHOD_UNSUPPORTED），不新建基础设施。
 */
/** 插件运行时容器的环境状态：未安装、已安装但未初始化、已就绪。 */
enum class PluginRuntimeStatus {
    NOT_INSTALLED,
    NOT_INITIALIZED,
    READY
}

@Singleton
class PluginRuntimeManager @Inject constructor(
    private val pluginManager: PluginManager,
    private val installer: ContainerInstaller,
    private val engine: LinuxContainerEngine,
    private val containerSettingsRepository: ContainerSettingsRepository,
    private val fileAccess: FileAccessProvider,
    private val homeResolver: PathHomeResolver,
    private val commandEngine: CommandEngine,
    private val workspaceRepository: WorkspaceRepository,
    private val executionModeHolder: ExecutionModeHolder,
    private val eventBus: PluginEventBus,
    private val notifier: PluginNotifier,
    private val terminalRunner: PluginTerminalRunner,
    private val shizukuRunner: PluginShizukuRunner,
    private val sshRunner: PluginSshRunner,
    private val tipManager: PluginTipManager,
    private val chatService: PluginChatService,
    private val modelService: PluginModelService,
    private val sessionSourceHostService: PluginSessionHostService,
    private val secretStore: PluginSecretStore,
    private val systemService: PluginSystemService,
    private val introspectionService: PluginIntrospectionService,
    private val toolService: PluginToolService,
    private val httpService: PluginHttpService,
    private val portService: PluginPortService,
    private val appForegroundMonitor: AppForegroundMonitor,
    private val overlayManager: PluginOverlayManager,
    private val providerService: PluginProviderService,
    private val permissionService: PluginPermissionService,
    private val workflowAttachmentRegistry: PluginWorkflowAttachmentRegistry,
    private val workflowEventBus: PluginWorkflowEventBus,
    private val workspaceHostService: PluginWorkspaceHostService,
    private val storeSettingsRepository: PluginStoreSettingsRepository,
    private val executionChannelResolver: PluginExecutionChannelResolver
) {

    private class Entry(
        val pluginId: String,
        val key: String,
        val transport: PluginProcessTransport,
        var lastUsed: Long,
        var resident: Boolean
    )

    private val processes = ConcurrentHashMap<String, Entry>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // 浮层页面向宿主发来的消息转回插件进程（handler = overlay.message）。
        overlayManager.setEventSink { pluginId, overlayId, payload ->
            scope.launch {
                val plugin = pluginManager.plugins.value.firstOrNull { it.id == pluginId && it.isActive }
                    ?: return@launch
                val runtime = plugin.content?.runtime ?: return@launch
                runCatching {
                    invoke(
                        pluginId = pluginId,
                        version = plugin.record.version,
                        runtime = runtime,
                        handler = "overlay.message",
                        args = buildJsonObject {
                            put("overlayId", overlayId)
                            put("payload", payload)
                        },
                        method = "ui.invoke",
                        timeoutMs = OVERLAY_MESSAGE_TIMEOUT_MS
                    )
                }.onFailure {
                    PluginLog.w(pluginId, "overlay message failed", it)
                }
            }
        }
        scope.launch {
            while (isActive) {
                delay(IDLE_CHECK_MS)
                pruneIdle()
            }
        }
    }

    suspend fun invoke(
        pluginId: String,
        version: String,
        runtime: PluginRuntime,
        handler: String,
        args: JsonObject,
        method: String = "tool.invoke",
        timeoutMs: Long = TOOL_TIMEOUT_MS
    ): JsonElement {
        requireActive(pluginId)
        val entry = getOrCreate(pluginId, version, runtime)
        if (!currentCoroutineContext().isActive) {
            synchronized(processes) { processes.remove(entry.key, entry) }
            entry.transport.close()
            throw PluginProcessException("PLUGIN_INACTIVE", "[$pluginId] 插件已停用或卸载")
        }
        entry.lastUsed = System.currentTimeMillis()
        PluginLog.d(pluginId) { "→ $method handler=$handler" }
        return try {
            entry.transport.request(
                method = method,
                params = buildJsonObject {
                    put("handler", handler)
                    put("args", args)
                },
                timeoutMs = timeoutMs
            )
        } catch (e: PluginProcessException) {
            if (e.code == "PLUGIN_EXITED" || (e.code == "PLUGIN_TIMEOUT" && !entry.resident)) {
                synchronized(processes) { processes.remove(entry.key, entry) }
                entry.transport.close()
            }
            throw e
        }
    }

    /**
     * 通过二进制 IPC 通道调用插件 handler；若二进制通道未建连或不可用，自动回退到 NDJSON，
     * 并在必要时把二进制 [payload] 编码为 `payloadBase64` 随 `args` 传入。
     */
    suspend fun invokeBinary(
        pluginId: String,
        version: String,
        runtime: PluginRuntime,
        handler: String,
        args: JsonObject = JsonObject(emptyMap()),
        payload: ByteArray = BinaryFrame.EMPTY_BYTES,
        method: String = BACKEND_INVOKE_METHOD,
        timeoutMs: Long = TOOL_TIMEOUT_MS
    ): BinaryResult {
        requireActive(pluginId)
        val entry = getOrCreate(pluginId, version, runtime)
        if (!isActive(pluginId)) {
            synchronized(processes) { processes.remove(entry.key, entry) }
            entry.transport.close()
            throw PluginProcessException("PLUGIN_INACTIVE", "[$pluginId] 插件已停用或卸载")
        }
        entry.lastUsed = System.currentTimeMillis()
        val metaParams = buildJsonObject {
            put("handler", handler)
            put("args", args)
        }
        val startedAt = System.nanoTime()
        PluginLog.d(pluginId) { "→ $method handler=$handler (binary)" }
        return try {
            val result = entry.transport.requestBinary(
                method = method,
                metaParams = metaParams,
                payload = payload,
                timeoutMs = timeoutMs
            )
            PluginLog.d(pluginId) { "← $method 完成 (${PluginLog.elapsedMs(startedAt)}ms)" }
            result
        } catch (e: PluginProcessException) {
            if (e !is PluginIpcUnavailableException) {
                PluginLog.w(pluginId, "← $method 失败: ${e.code} ${e.message}")
            }
            if (e is PluginIpcUnavailableException) {
                val fallbackArgs = if (payload.isEmpty() || args.containsKey("payloadBase64")) {
                    args
                } else {
                    buildJsonObject {
                        args.forEach { (k, v) -> put(k, v) }
                        put("payloadBase64", Base64.getEncoder().encodeToString(payload))
                    }
                }
                val result = try {
                    entry.transport.request(
                        method = method,
                        params = buildJsonObject {
                            put("handler", handler)
                            put("args", fallbackArgs)
                        },
                        timeoutMs = timeoutMs
                    )
                } catch (fallbackEx: PluginProcessException) {
                    if (fallbackEx.code == "PLUGIN_EXITED" ||
                        (fallbackEx.code == "PLUGIN_TIMEOUT" && !entry.resident)
                    ) {
                        synchronized(processes) { processes.remove(entry.key, entry) }
                        entry.transport.close()
                    }
                    throw fallbackEx
                }
                decodeJsonToBinaryResult(result)
            } else {
                if (e.code == "PLUGIN_EXITED" || (e.code == "PLUGIN_TIMEOUT" && !entry.resident)) {
                    synchronized(processes) { processes.remove(entry.key, entry) }
                    entry.transport.close()
                }
                throw e
            }
        }
    }

    /** 通过 JSON-RPC 调用插件工作流 handler（`method = "workflow.invoke"`）。 */
    suspend fun invokeWorkflow(
        pluginId: String,
        version: String,
        runtime: PluginRuntime,
        handler: String,
        args: JsonObject = JsonObject(emptyMap()),
        timeoutMs: Long = WORKFLOW_TIMEOUT_MS
    ): JsonElement = invoke(
        pluginId = pluginId,
        version = version,
        runtime = runtime,
        handler = handler,
        args = args,
        method = WORKFLOW_INVOKE_METHOD,
        timeoutMs = timeoutMs
    )

    /** 通过二进制 IPC 通道开启插件工作流流式调用（`method = "workflow.invoke"`）。 */
    fun openWorkflowStream(
        pluginId: String,
        version: String,
        runtime: PluginRuntime,
        handler: String,
        args: JsonObject = JsonObject(emptyMap())
    ): Flow<BinaryStreamChunk> = openBinaryStream(
        pluginId = pluginId,
        version = version,
        runtime = runtime,
        handler = handler,
        args = args,
        method = WORKFLOW_INVOKE_METHOD,
        timeoutMs = WORKFLOW_TIMEOUT_MS
    )

    suspend fun uploadBinary(
        pluginId: String,
        version: String,
        runtime: PluginRuntime,
        handler: String,
        args: JsonObject,
        payload: Flow<ByteArray>,
        method: String = BACKEND_INVOKE_METHOD,
        timeoutMs: Long = TOOL_TIMEOUT_MS
    ): BinaryResult {
        requireActive(pluginId)
        val entry = getOrCreate(pluginId, version, runtime)
        requireActive(pluginId)
        entry.lastUsed = System.currentTimeMillis()
        return entry.transport.uploadBinary(
            method = method,
            metaParams = buildJsonObject {
                put("handler", handler)
                put("args", args)
            },
            payload = payload,
            timeoutMs = timeoutMs
        )
    }

    /** 通过二进制 IPC 通道开启流式调用（默认 `method = "backend.invoke"`）。 */
    fun openBinaryStream(
        pluginId: String,
        version: String,
        runtime: PluginRuntime,
        handler: String,
        args: JsonObject = JsonObject(emptyMap()),
        payload: ByteArray = BinaryFrame.EMPTY_BYTES,
        method: String = BACKEND_INVOKE_METHOD,
        timeoutMs: Long = TOOL_TIMEOUT_MS
    ): Flow<BinaryStreamChunk> = flow {
        requireActive(pluginId)
        val entry = getOrCreate(pluginId, version, runtime)
        if (!isActive(pluginId)) {
            synchronized(processes) { processes.remove(entry.key, entry) }
            entry.transport.close()
            throw PluginProcessException("PLUGIN_INACTIVE", "[$pluginId] 插件已停用或卸载")
        }
        entry.lastUsed = System.currentTimeMillis()
        val metaParams = buildJsonObject {
            put("handler", handler)
            put("args", args)
        }
        try {
            emitAll(
                entry.transport.openBinaryStream(
                    method = method,
                    metaParams = metaParams,
                    payload = payload,
                    timeoutMs = timeoutMs
                )
            )
        } catch (e: PluginProcessException) {
            if (e.code == "PLUGIN_EXITED" || (e.code == "PLUGIN_TIMEOUT" && !entry.resident)) {
                synchronized(processes) { processes.remove(entry.key, entry) }
                entry.transport.close()
            }
            throw e
        }
    }

    private fun decodeJsonToBinaryResult(element: JsonElement): BinaryResult {
        val obj = element as? JsonObject
            ?: return BinaryResult(meta = buildJsonObject { put("result", element) })
        val base64 = (obj["base64"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            ?: (obj["payloadBase64"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        val decoded = if (base64 != null) {
            runCatching { Base64.getDecoder().decode(base64) }.getOrNull()
        } else {
            null
        }
        return if (decoded != null) {
            BinaryResult(meta = obj, payload = decoded)
        } else {
            BinaryResult(meta = obj)
        }
    }

    /** 插件版本替换后关闭旧版本进程，避免 resident 旧进程永远不回收。 */
    fun closeOtherVersions(pluginId: String, currentVersion: String) {
        val keepKey = "$pluginId@$currentVersion"
        synchronized(processes) {
            processes.entries
                .filter { (key, entry) -> entry.pluginId == pluginId && key != keepKey }
                .forEach { (key, entry) ->
                    processes.remove(key, entry)
                    entry.transport.close()
                }
        }
    }

    /** 插件停用、卸载或版本替换时关闭它的进程。 */
    fun closePlugin(pluginId: String) {
        synchronized(processes) {
            processes.entries
                .filter { (_, entry) -> entry.pluginId == pluginId }
                .forEach { (key, entry) ->
                    processes.remove(key, entry)
                    entry.transport.close()
                }
        }
        scope.launch { portService.release(pluginId) }
    }

    private suspend fun getOrCreate(pluginId: String, version: String, runtime: PluginRuntime): Entry {
        val key = "$pluginId@$version"
        processes[key]?.let { entry ->
            entry.resident = runtime.resident
            return entry
        }
        val profile = runtimeProfile()
        engine.notReadyHintFor(profile)?.let {
            PluginLog.w(pluginId, "插件运行时容器未就绪: $it")
            throw PluginProcessException("PLUGIN_RUNTIME_UNAVAILABLE", it)
        }
        val dataDir = dataDirectory(pluginId)
        val wsRoot = workspaceRoot()
        // 上面的挂起调用期间可能已有并发调用创建了同一版本的进程。
        processes[key]?.let { entry ->
            entry.resident = runtime.resident
            return entry
        }
        var createdEntry: Entry? = null
        val ipc = createIpcConfig(pluginId)
        val githubMirror = storeSettingsRepository.downloadMirror.first().trim()
        val extraEnv = buildMap {
            put("AICODE_PLUGIN_ID", pluginId)
            if (githubMirror.isNotEmpty()) put("AICODE_GITHUB_MIRROR", githubMirror)
            put("AICODE_PLUGIN_VERSION", version)
            put("AICODE_DATA_DIR", dataDir)
            put("AICODE_WORKSPACE", wsRoot)
            if (ipc != null) {
                put("AICODE_IPC_SOCKET", ipc.containerSockPath)
                put("AICODE_IPC_TOKEN", ipc.token)
            }
        }
        val transport = PluginProcessTransport(
            pluginId = pluginId,
            engine = engine,
            profile = profile,
            workingDir = containerDir(runtime.installDir),
            program = runtime.command.firstOrNull()
                ?: throw PluginProcessException("PLUGIN_COMMAND_MISSING", "[$pluginId] 运行时没有启动命令"),
            programArgs = runtime.command.drop(1),
            extraEnv = extraEnv,
            onRequest = { method, params -> hostRequest(pluginId, runtime, method, params) },
            onNotification = { method, params -> handleNotification(pluginId, method, params) },
            onExit = {
                createdEntry?.let { entry ->
                    synchronized(processes) { processes.remove(key, entry) }
                }
            },
            closeOnTimeout = !runtime.resident,
            ipcSocketFile = ipc?.hostSockFile,
            ipcToken = ipc?.token
        )
        val entry = Entry(pluginId, key, transport, System.currentTimeMillis(), runtime.resident)
        createdEntry = entry
        val existing = synchronized(processes) { processes.putIfAbsent(key, entry) }
        if (existing != null) {
            transport.close()
            return existing
        }
        return entry
    }

    private suspend fun hostRequest(
        pluginId: String,
        runtime: PluginRuntime,
        method: String,
        params: JsonObject
    ): JsonElement {
        return if (method in CHANNEL_BOUND_METHODS) {
            executionChannelResolver.withChannel(params["channel"]) { context ->
                hostRequestInternal(pluginId, runtime, method, params, context)
            }
        } else {
            hostRequestInternal(pluginId, runtime, method, params, null)
        }
    }

    private suspend fun hostRequestInternal(
        pluginId: String,
        runtime: PluginRuntime,
        method: String,
        params: JsonObject,
        channelContext: PluginExecutionChannelContext?
    ): JsonElement {
        val paths = PluginHostPaths(
            fileAccess = fileAccess,
            homeResolver = homeResolver,
            workspaceRoot = { channelContext?.workspaceRoot ?: workspaceRoot() },
            pluginId = pluginId
        )
        return when (method) {
            "host.fs.read" -> hostCall {
                val (offset, limit) = PluginHostPaths.readWindow(params)
                paths.read(PluginHostPaths.requireString(params, "path"), offset, limit)
            }
            "host.fs.write" -> hostCall {
                paths.write(
                    PluginHostPaths.requireString(params, "path"),
                    PluginHostPaths.requireString(params, "content")
                )
            }
            "host.fs.list" -> hostCall { paths.list(PluginHostPaths.requireString(params, "path")) }
            "host.fs.delete" -> hostCall { paths.delete(PluginHostPaths.requireString(params, "path")) }
            "host.fs.stat" -> hostCall { paths.stat(PluginHostPaths.requireString(params, "path")) }
            "host.fs.mkdir" -> hostCall { paths.mkdir(PluginHostPaths.requireString(params, "path")) }
            "host.fs.rename" -> hostCall {
                paths.rename(
                    PluginHostPaths.requireString(params, "from"),
                    PluginHostPaths.requireString(params, "to")
                )
            }
            "host.fs.copy" -> hostCall {
                paths.copy(
                    PluginHostPaths.requireString(params, "from"),
                    PluginHostPaths.requireString(params, "to"),
                    (params["overwrite"] as? JsonPrimitive)?.booleanOrNull ?: false
                )
            }
            "host.fs.append" -> hostCall {
                paths.append(
                    PluginHostPaths.requireString(params, "path"),
                    PluginHostPaths.requireString(params, "content")
                )
            }
            "host.fs.readBinary" -> hostCall {
                paths.readBinary(PluginHostPaths.requireString(params, "path"))
            }
            "host.fs.writeBinary" -> hostCall {
                paths.writeBinary(
                    PluginHostPaths.requireString(params, "path"),
                    PluginHostPaths.requireString(params, "base64")
                )
            }
            "host.app.isForeground" -> JsonPrimitive(appForegroundMonitor.isForeground.value)
            "host.bash" -> bash(params) {
                if (channelContext != null) channelContext.nativeWorkspacePath else workspaceRepository.currentPath()
            }
            "host.notify" -> notifier.notify(pluginId, params)
            "host.shizuku.exec" -> shizukuExec(pluginId, params)
            "host.ssh.list" -> sshList(pluginId)
            "host.ssh.exec" -> sshExec(pluginId, params)
            "host.overlay.create" -> overlayCreate(pluginId, params)
            "host.overlay.close" -> overlayClose(pluginId, params)
            "host.overlay.postMessage" -> overlayPostMessage(pluginId, params)
            "host.overlay.update" -> overlayUpdate(pluginId, params)
            "host.tip" -> tip(pluginId, params)
            "host.terminal.run" -> terminalRun(pluginId, params, channelContext?.terminalProvider)
            "host.terminal.poll" -> terminalPoll(pluginId, params)
            "host.terminal.stop" -> terminalStop(pluginId, params, close = false)
            "host.terminal.close" -> terminalStop(pluginId, params, close = true)
            "host.terminal.write" -> terminalWrite(pluginId, params)
            "host.terminal.list" -> terminalCall { terminalRunner.list(pluginId) }
            "host.chat.listSessions" -> hostCall { chatService.listSessions(pluginId, params) }
            "host.chat.createSession" -> hostCall { chatService.createSession(pluginId, params) }
            "host.chat.listMessages" -> hostCall { chatService.listMessages(pluginId, params) }
            "host.chat.sendMessage" -> hostCall { chatService.sendMessage(pluginId, params) }
            "host.chat.listQueuedMessages" -> hostCall { chatService.listQueuedMessages(pluginId, params) }
            "host.chat.cancelMessage" -> hostCall { chatService.cancelMessage(pluginId, params) }
            "host.chat.editMessage" -> hostCall { chatService.editMessage(pluginId, params) }
            "host.chat.sendFile" -> hostCall { chatService.sendFile(pluginId, params) }
            "host.chat.setDraft" -> hostCall { chatService.setDraft(pluginId, params) }
            "host.chat.stop" -> hostCall { chatService.stop(pluginId, params) }
            "host.chat.openSession" -> hostCall { chatService.openSession(pluginId, params) }
            "host.chat.getSession" -> hostCall { chatService.getSession(pluginId, params) }
            "host.chat.setModel" -> hostCall { chatService.setModel(pluginId, params) }
            "host.chat.renameSession" -> hostCall { chatService.renameSession(pluginId, params) }
            "host.chat.pinSession" -> hostCall { chatService.pinSession(pluginId, params) }
            "host.chat.deleteSession" -> hostCall { chatService.deleteSession(pluginId, params) }
            "host.chat.getRunState" -> hostCall { chatService.getRunState(pluginId, params) }
            "host.chat.waitForRun" -> hostCall { chatService.waitForRun(pluginId, params) }
            "host.chat.listApprovals" -> hostCall { chatService.listApprovals(pluginId, params) }
            "host.chat.resolveToolApproval" -> hostCall { chatService.resolveToolApproval(pluginId, params) }
            "host.chat.resolveQuestion" -> hostCall { chatService.resolveQuestion(pluginId, params) }
            "host.chat.resolvePlanApproval" -> hostCall { chatService.resolvePlanApproval(pluginId, params) }
            "host.sessionSource.setSessions" -> hostCall { sessionSourceHostService.setSessions(pluginId, params) }
            "host.sessionSource.setLoading" -> hostCall { sessionSourceHostService.setLoading(pluginId, params) }
            "host.sessionSource.setError" -> hostCall { sessionSourceHostService.setError(pluginId, params) }
            "host.sessionSource.setThinking" -> hostCall { sessionSourceHostService.setThinking(pluginId, params) }
            "host.model.listProviders" -> hostCall { modelService.listProviders(pluginId) }
            "host.model.listModels" -> hostCall { modelService.listModels(pluginId, params) }
            "host.model.create" -> hostCall { modelService.create(pluginId, params) }
            "host.model.close" -> hostCall { modelService.close(pluginId, params) }
            "host.model.start" -> hostCall { modelService.start(pluginId, params, PROCESS_ORIGIN) }
            "host.model.read" -> hostCall { modelService.read(pluginId, params) }
            "host.model.cancel" -> hostCall { modelService.cancel(pluginId, params) }
            "host.sessionSource.setMessages" -> hostCall { sessionSourceHostService.setMessages(pluginId, params) }
            "host.sessionSource.pushEvent" -> hostCall { sessionSourceHostService.pushEvent(pluginId, params) }
            "host.providers.register" -> hostCall { providerService.register(pluginId, params) }
            "host.providers.unregister" -> hostCall { providerService.unregister(pluginId, params) }
            "host.providers.setBaseUrl" -> hostCall { providerService.setBaseUrl(pluginId, params) }
            "host.providers.listModels" -> hostCall { providerService.listModels(pluginId, params) }
            "host.providers.addModel" -> hostCall { providerService.addModel(pluginId, params) }
            "host.providers.deleteModel" -> hostCall { providerService.deleteModel(pluginId, params) }
            "host.providers.setModelContext" -> hostCall { providerService.setModelContext(pluginId, params) }
            "host.providers.setApiKey" -> hostCall { providerService.setApiKey(pluginId, params) }
            "host.permissions.request" -> hostCall { permissionService.request(pluginId, params) }
            "host.permissions.cancel" -> hostCall { permissionService.cancel(pluginId, params) }
            "host.askUser.pick" -> hostCall { chatService.askPick(pluginId, params) }
            // 外部会话方法名：与 sessionSource.* 同义，保留别名以便照文档写的插件直接可用。
            "host.sessions.upsert" -> hostCall { sessionSourceHostService.upsertSessions(pluginId, params) }
            "host.sessions.replaceAll" -> hostCall { sessionSourceHostService.setSessions(pluginId, params) }
            "host.sessions.remove" -> hostCall { sessionSourceHostService.removeSessions(pluginId, params) }
            "host.sessions.setLoading" -> hostCall { sessionSourceHostService.setLoading(pluginId, params) }
            "host.sessions.setError" -> hostCall { sessionSourceHostService.setError(pluginId, params) }
            "host.sessions.setThinking" -> hostCall { sessionSourceHostService.setThinking(pluginId, params) }
            // 上游存在但我们尚未移植对应子系统的能力：方法名先占位，调用时给明确错误码，
            // 而不是让插件撞上「方法不存在」。等子系统落地再换成真实实现。
            "host.workflows.readAttachment" -> hostCall {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    workflowAttachmentRegistry.read(pluginId, params)
                }
            }
            "host.workspaces.set" -> hostCall { workspaceHostService.set(pluginId, params) }
            "host.workspaces.upsert" -> hostCall { workspaceHostService.upsert(pluginId, params) }
            "host.workspaces.remove" -> hostCall { workspaceHostService.remove(pluginId, params) }
            "host.workspaces.setDefaultModel" -> hostCall { workspaceHostService.setDefaultModel(pluginId, params) }
            "host.sessions.requestQuestion" -> hostCall { chatService.requestQuestion(pluginId, params) }
            "host.sessions.cancelQuestion" -> hostCall { chatService.cancelQuestion(pluginId, params) }
            "host.clipboard.read" -> hostCall { systemService.clipboardRead(pluginId) }
            "host.clipboard.write" -> hostCall {
                systemService.clipboardWrite(pluginId, PluginHostPaths.requireString(params, "text"))
            }
            "host.share.text" -> hostCall {
                systemService.shareText(
                    pluginId,
                    PluginHostPaths.requireString(params, "text"),
                    (params["title"] as? JsonPrimitive)?.contentOrNull
                )
            }
            "host.share.image" -> hostCall {
                val target = paths.resolveLocalImage(
                    PluginHostPaths.requireString(params, "path"),
                    MAX_SHARE_IMAGE_BYTES
                )
                systemService.shareImage(pluginId, target, (params["title"] as? JsonPrimitive)?.contentOrNull)
            }
            "host.share.file" -> hostCall {
                val target = paths.resolveLocalFile(
                    PluginHostPaths.requireString(params, "path"),
                    MAX_SHARE_IMAGE_BYTES
                )
                systemService.shareFile(pluginId, target, (params["title"] as? JsonPrimitive)?.contentOrNull)
            }
            "host.ui.openUrl" -> hostCall {
                systemService.openUrl(pluginId, PluginHostPaths.requireString(params, "url"))
            }
            "host.webview.login" -> hostCall { systemService.openLoginWebView(pluginId, params) }
            "host.app.info" -> hostCall { systemService.appInfo(pluginId) }
            "host.log" -> hostCall {
                systemService.log(
                    pluginId,
                    PluginHostPaths.requireString(params, "level"),
                    PluginHostPaths.requireString(params, "message"),
                    (params["tag"] as? JsonPrimitive)?.contentOrNull
                )
            }
            "host.log.write" -> hostCall {
                systemService.log(
                    pluginId,
                    PluginHostPaths.requireString(params, "level"),
                    PluginHostPaths.requireString(params, "message"),
                    (params["tag"] as? JsonPrimitive)?.contentOrNull
                )
            }
            "host.secrets.get" -> hostCall {
                secretStore.get(pluginId, PluginHostPaths.requireString(params, "key"))
            }
            "host.secrets.set" -> hostCall {
                secretStore.set(
                    pluginId,
                    PluginHostPaths.requireString(params, "key"),
                    PluginHostPaths.requireString(params, "value")
                )
            }
            "host.secrets.delete" -> hostCall {
                secretStore.delete(pluginId, PluginHostPaths.requireString(params, "key"))
            }
            "host.secrets.list" -> hostCall { secretStore.list(pluginId) }
            "host.tools.list" -> hostCall {
                introspectionService.listTools(
                    pluginId,
                    includeSchema = (params["includeSchema"] as? JsonPrimitive)?.booleanOrNull ?: false
                )
            }
            "host.tools.execute" -> hostCall { toolService.execute(pluginId, params) }
            "host.tools.pending" -> hostCall { toolService.pending(pluginId, params) }
            "host.tools.resolve" -> hostCall { toolService.resolve(pluginId, params) }
            "host.mcp.status" -> hostCall { introspectionService.mcpStatus(pluginId) }
            "host.http.request" -> hostCall { httpService.request(pluginId, params) }
            "host.ports.forward" -> hostCall { portService.forward(pluginId, params) }
            "host.ports.close" -> hostCall { portService.close(pluginId, params) }
            "host.ports.list" -> hostCall { portService.list(pluginId) }
            else -> throw PluginProcessException("METHOD_UNKNOWN", "unknown host method: $method")
        }
    }

    /** 常驻进程创建宿主托管的系统浮层；权限与页面声明由 OverlayManager 校验。 */
    private suspend fun overlayCreate(pluginId: String, params: JsonObject): JsonElement = try {
        val surface = (params["surface"] as? JsonPrimitive)?.contentOrNull
        overlayManager.create(pluginId, surface, params)
    } catch (e: PluginOverlayException) {
        throw PluginProcessException(e.code, e.message.orEmpty())
    }

    private fun overlayClose(pluginId: String, params: JsonObject): JsonElement = try {
        val overlayId = (params["overlayId"] as? JsonPrimitive)?.contentOrNull
        val surfaceId = (params["surface"] as? JsonPrimitive)?.contentOrNull
        when {
            !overlayId.isNullOrBlank() -> overlayManager.close(pluginId, overlayId)
            !surfaceId.isNullOrBlank() -> overlayManager.closeBySurface(pluginId, surfaceId)
            else -> throw PluginProcessException("PARAM_INVALID", "overlayId or surface required")
        }
    } catch (e: PluginOverlayException) {
        throw PluginProcessException(e.code, e.message.orEmpty())
    }

    private fun overlayPostMessage(pluginId: String, params: JsonObject): JsonElement = try {
        val overlayId = (params["overlayId"] as? JsonPrimitive)?.contentOrNull
        val surfaceId = (params["surface"] as? JsonPrimitive)?.contentOrNull
        val payload = params["payload"] ?: JsonNull
        when {
            !overlayId.isNullOrBlank() -> overlayManager.postMessage(pluginId, overlayId, payload)
            !surfaceId.isNullOrBlank() -> overlayManager.postMessageBySurface(pluginId, surfaceId, payload)
            else -> throw PluginProcessException("PARAM_INVALID", "overlayId or surface required")
        }
    } catch (e: PluginOverlayException) {
        throw PluginProcessException(e.code, e.message.orEmpty())
    }

    private fun overlayUpdate(pluginId: String, params: JsonObject): JsonElement = try {
        overlayManager.update(pluginId, PluginHostPaths.requireString(params, "overlayId"), params)
    } catch (e: PluginOverlayException) {
        throw PluginProcessException(e.code, e.message.orEmpty())
    }

    private fun tip(pluginId: String, params: JsonObject): JsonElement = try {
        tipManager.show(pluginId, params)
    } catch (e: PluginTipException) {
        throw PluginProcessException(e.code, e.message.orEmpty())
    }

    private suspend fun shizukuExec(pluginId: String, params: JsonObject): JsonElement {
        val command = PluginHostPaths.requireString(params, "command")
        val timeoutSeconds = (params["timeout"] as? JsonPrimitive)?.longOrNull ?: DEFAULT_SHIZUKU_TIMEOUT_SECONDS
        return try {
            val result = shizukuRunner.exec(pluginId, command, timeoutSeconds)
            buildJsonObject {
                put("output", result.output)
                put("exitCode", result.exitCode)
                put("truncated", result.truncated)
            }
        } catch (e: PluginShizukuException) {
            throw PluginProcessException(e.code, e.message.orEmpty())
        }
    }

    private suspend fun sshList(pluginId: String): JsonElement = try {
        sshRunner.listServers(pluginId)
    } catch (e: PluginHostException) {
        throw PluginProcessException(e.code, e.message)
    } catch (e: PluginSshException) {
        throw PluginProcessException(e.code, e.message.orEmpty())
    }

    private suspend fun sshExec(pluginId: String, params: JsonObject): JsonElement = try {
        sshRunner.exec(pluginId, params)
    } catch (e: PluginHostException) {
        throw PluginProcessException(e.code, e.message)
    } catch (e: PluginSshException) {
        throw PluginProcessException(e.code, e.message.orEmpty())
    }

    private suspend fun bash(
        params: JsonObject,
        projectPath: () -> String?
    ): JsonElement {
        val command = PluginHostPaths.requireString(params, "command")
        if (command.isBlank()) throw PluginProcessException("PARAM_INVALID", "empty command")
        if (command.length > PluginHostPaths.MAX_COMMAND_CHARS) {
            throw PluginProcessException("PARAM_INVALID", "command too long")
        }
        val timeoutSeconds = (params["timeout"] as? JsonPrimitive)?.longOrNull
            ?: PluginHostPaths.DEFAULT_BASH_TIMEOUT_SECONDS
        val timeoutMs = timeoutSeconds.coerceIn(1L, PluginHostPaths.MAX_BASH_TIMEOUT_SECONDS) * 1000L
        // 插件路径不走 AI 工具链的限幅：输出原样返回，只在硬上限处截断。
        val result = commandEngine.runCommandSyncUnbounded(command, projectPath(), timeoutMs)
        return buildJsonObject {
            put("output", result.output)
            put("exitCode", result.exitCode)
            put("truncated", result.outputTruncated)
        }
    }

    private suspend fun terminalRun(
        pluginId: String,
        params: JsonObject,
        channelTerminalProvider: com.aiverse.feature.terminal.domain.TerminalSessionProvider? = null
    ): JsonElement {
        val command = PluginHostPaths.requireString(params, "command").trim()
        val title = (params["title"] as? JsonPrimitive)?.contentOrNull
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(MAX_TERMINAL_TITLE_CHARS)
        return try {
            val tabId = terminalRunner.start(pluginId, command, title, channelTerminalProvider)
            buildJsonObject {
                put("tabId", tabId)
                put("state", "running")
            }
        } catch (e: PluginTerminalException) {
            throw PluginProcessException(e.code, e.message)
        }
    }

    private suspend fun terminalPoll(pluginId: String, params: JsonObject): JsonElement {
        val tabId = PluginHostPaths.requireString(params, "tabId")
        val offset = (params["offset"] as? JsonPrimitive)?.longOrNull ?: 0L
        return try {
            val poll = terminalRunner.poll(pluginId, tabId, offset)
            buildJsonObject {
                put("output", poll.output)
                put("offset", poll.offset)
                put("state", poll.state)
                poll.exitCode?.let { put("exitCode", it) }
                put("truncated", poll.truncated)
            }
        } catch (e: PluginTerminalException) {
            throw PluginProcessException(e.code, e.message)
        }
    }

    private suspend fun terminalStop(pluginId: String, params: JsonObject, close: Boolean): JsonElement {
        val tabId = PluginHostPaths.requireString(params, "tabId")
        try {
            if (close) terminalRunner.close(pluginId, tabId) else terminalRunner.stop(pluginId, tabId)
        } catch (e: PluginTerminalException) {
            throw PluginProcessException(e.code, e.message)
        }
        return buildJsonObject { put("ok", true) }
    }

    private suspend fun <T> hostCall(block: suspend () -> T): T = try {
        block()
    } catch (e: PluginHostException) {
        throw PluginProcessException(e.code, e.message)
    }

    private suspend fun terminalCall(block: suspend () -> JsonElement): JsonElement = try {
        block()
    } catch (e: PluginTerminalException) {
        throw PluginProcessException(e.code, e.message)
    }

    private suspend fun terminalWrite(pluginId: String, params: JsonObject): JsonElement {
        val tabId = PluginHostPaths.requireString(params, "tabId")
        val text = PluginHostPaths.requireString(params, "text")
        val appendNewline = (params["appendNewline"] as? JsonPrimitive)?.booleanOrNull ?: true
        val written = try {
            terminalRunner.write(pluginId, tabId, text, appendNewline)
        } catch (e: PluginTerminalException) {
            throw PluginProcessException(e.code, e.message)
        }
        return buildJsonObject { put("ok", written) }
    }

    private fun isActive(pluginId: String): Boolean {
        pluginManager.ensureLoaded()
        return pluginManager.plugins.value.any { it.id == pluginId && it.isActive }
    }

    private fun requireActive(pluginId: String) {
        if (!isActive(pluginId)) {
            throw PluginProcessException("PLUGIN_INACTIVE", "[$pluginId] 插件已停用或卸载")
        }
    }

    private fun handleNotification(pluginId: String, method: String, params: JsonObject) {
        if (workflowEventBus.publishNotification(pluginId, method, params)) return
        if (method != "plugin.event") {
            PluginLog.d(pluginId, "忽略插件通知: $method")
            return
        }
        eventBus.publish(pluginId, params)
    }

    /**
     * 当前插件运行时容器的环境状态。插件进程始终跑在本地容器，SSH 模式下也取默认本地容器，
     * 因此这里按 [runtimeProfile] 判断，而不是跟随当前执行后端。
     */
    suspend fun runtimeStatus(): PluginRuntimeStatus {
        val profile = runtimeProfile()
        return when {
            !installer.isInstalledFor(profile) -> PluginRuntimeStatus.NOT_INSTALLED
            !engine.isProvisionedFor(profile) -> PluginRuntimeStatus.NOT_INITIALIZED
            else -> PluginRuntimeStatus.READY
        }
    }

    /** 本地默认容器；SSH 模式下插件进程仍跑在手机端，与 MCP stdio 一致。 */
    /**
     * 插件进程用哪个容器跑。
     *
     * 必须跟终端、工具链用同一个：读 [ContainerSettingsRepository.activeProfileFlow]（当前激活的容器）。
     * 之前读的是 defaultContainerIdFlow（远程模式的默认容器），用户把自定义镜像设成当前容器后，
     * 这里仍指向内置 Alpine，于是终端能进、插件却报「容器尚未初始化」。
     * 非本地 proot（远程 SSH 等）回退内置 Alpine，与旧行为一致。
     */
    private suspend fun runtimeProfile(): ContainerProfile {
        val active = containerSettingsRepository.activeProfileFlow.first()
        return if (active.mode == ExecutionMode.LOCAL_PROOT) active else ContainerProfile.BUILTIN_ALPINE
    }

    /**
     * 宿主文件路径映射到容器内路径：插件目录由 `.aiverse` 绑定挂载到 `/root/.aiverse`。
     *
     * TODO(适配): AiVerse [ContainerInstaller] 尚无 containerPathFor（P2c 补）；按 aiverseDir →
     * `/root/.aiverse` 的等价绑定映射实现，待 P2c 提供 containerPathFor 后改为委托调用。
     */
    private fun containerDir(file: File): String {
        val root = installer.aiverseDir.canonicalFile
        val relative = runCatching { file.canonicalFile.relativeTo(root) }.getOrNull()
            ?: return file.absolutePath
        return "/root/.aiverse/" + relative.invariantSeparatorsPath
    }

    /**
     * 插件数据目录在当前执行环境中的真实路径，并确保目录存在。本地落在
     * `/…/.aiverse/plugins/data/<id>`（与宿主 `aiverseDir/plugins/data/<id>` 同一份），远程落在服务器同名路径。
     */
    private suspend fun dataDirectory(pluginId: String): String {
        val path = PluginHostPaths.dataRoot(homeResolver, pluginId)
        fileAccess.mkdirs(path)
        return path
    }

    /** 当前工作区在插件可见路径空间里的根：远程用远端绝对路径，本地用容器内 `$HOME/workspace`。 */
    private fun workspaceRoot(): String =
        PluginExecutionChannelResolver.currentContext()?.workspaceRoot
            ?: if (executionModeHolder.currentMode() == ExecutionMode.REMOTE_SSH) {
                workspaceRepository.currentPath()
            } else {
                homeResolver.home().trimEnd('/') + "/workspace"
            }

    private fun pruneIdle() {
        val now = System.currentTimeMillis()
        synchronized(processes) {
            processes.entries
                .filter { !it.value.resident && now - it.value.lastUsed > IDLE_TIMEOUT_MS }
                .forEach { (key, entry) ->
                    processes.remove(key, entry)
                    entry.transport.close()
                }
        }
    }

    internal fun createIpcConfig(pluginId: String): IpcConfig? {
        val ipcDir = File(installer.aiverseDir, IPC_DIR).apply { mkdirs() }
        val sockNameBytes = ByteArray(4).also { ipcRandom.nextBytes(it) }
        val sockName = sockNameBytes.joinToString("") { "%02x".format(it) } + ".sock"
        val hostSockFile = File(ipcDir, sockName)
        if (hostSockFile.absolutePath.toByteArray(Charsets.UTF_8).size > MAX_UNIX_SOCKET_PATH_BYTES) {
            PluginLog.w(
                pluginId,
                "IPC socket 路径超过 $MAX_UNIX_SOCKET_PATH_BYTES 字节，回退 NDJSON: ${hostSockFile.absolutePath}"
            )
            return null
        }
        val tokenBytes = ByteArray(IPC_TOKEN_BYTES).also { ipcRandom.nextBytes(it) }
        val token = tokenBytes.joinToString("") { "%02x".format(it) }
        return IpcConfig(
            hostSockFile = hostSockFile,
            containerSockPath = containerDir(hostSockFile),
            token = token
        )
    }

    internal data class IpcConfig(
        val hostSockFile: File,
        val containerSockPath: String,
        val token: String
    )

    private companion object {
        const val TOOL_TIMEOUT_MS = 120_000L
        const val IDLE_TIMEOUT_MS = 10 * 60_000L
        const val IDLE_CHECK_MS = 60_000L
        const val MAX_TERMINAL_TITLE_CHARS = 120
        const val DEFAULT_SHIZUKU_TIMEOUT_SECONDS = 120L
        const val DEFAULT_SSH_TIMEOUT_SECONDS = 120L
        const val OVERLAY_MESSAGE_TIMEOUT_MS = 30_000L
        const val PROCESS_ORIGIN = "process"
        const val BACKEND_INVOKE_METHOD = "backend.invoke"
        const val WORKFLOW_INVOKE_METHOD = "workflow.invoke"
        const val WORKFLOW_TIMEOUT_MS = 30 * 60_000L
        const val IPC_DIR = "ipc"
        const val MAX_UNIX_SOCKET_PATH_BYTES = 100
        const val IPC_TOKEN_BYTES = 16
        val ipcRandom = SecureRandom()
        val CHANNEL_BOUND_METHODS = setOf(
            "host.fs.read", "host.fs.write", "host.fs.list", "host.fs.delete", "host.fs.stat",
            "host.fs.mkdir", "host.fs.rename", "host.fs.copy", "host.fs.append",
            "host.fs.readBinary", "host.fs.writeBinary", "host.bash", "host.terminal.run"
        )
        /** 分享图片/文件的字节上限：与 [PluginSystemService.shareImage] 内部兜底一致，供 resolve 阶段提前校验。 */
        const val MAX_SHARE_IMAGE_BYTES = 20L * 1024 * 1024
    }
}
