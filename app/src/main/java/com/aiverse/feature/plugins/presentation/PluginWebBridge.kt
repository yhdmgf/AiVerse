package com.aiverse.feature.plugins.presentation

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.widget.Toast
import com.aiverse.feature.agent.domain.container.CommandEngine
import com.aiverse.feature.agent.domain.session.AgentRunEvent
import com.aiverse.feature.agent.domain.session.AgentRunStateStore
import com.aiverse.feature.plugins.domain.PluginHookEvents
import com.aiverse.feature.plugins.domain.PluginHostException
import com.aiverse.feature.plugins.domain.PluginHostPaths
import com.aiverse.feature.plugins.data.PluginStyleOverrideStore
import com.aiverse.feature.plugins.domain.PluginManager
import com.aiverse.feature.plugins.domain.PluginStyleTokenCodec
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.overlay.AppForegroundMonitor
import com.aiverse.feature.plugins.overlay.PluginOverlayException
import com.aiverse.feature.plugins.runtime.PluginChatService
import com.aiverse.feature.plugins.runtime.PluginEventBus
import com.aiverse.feature.plugins.runtime.PluginExecutionChannelContext
import com.aiverse.feature.plugins.runtime.PluginExecutionChannelResolver
import com.aiverse.feature.plugins.runtime.PluginHttpService
import com.aiverse.feature.plugins.runtime.PluginIntrospectionService
import com.aiverse.feature.plugins.runtime.PluginModelService
import com.aiverse.feature.plugins.runtime.PluginObservationEvents
import com.aiverse.feature.plugins.runtime.PluginLog
import com.aiverse.feature.plugins.runtime.PluginProcessException
import com.aiverse.feature.plugins.runtime.PluginProviderService
import com.aiverse.feature.plugins.runtime.PluginRuntimeManager
import com.aiverse.feature.plugins.runtime.PluginSecretStore
import com.aiverse.feature.plugins.runtime.PluginShizukuException
import com.aiverse.feature.plugins.runtime.PluginShizukuRunner
import com.aiverse.feature.plugins.runtime.PluginSshException
import com.aiverse.feature.plugins.runtime.PluginSshRunner
import com.aiverse.feature.plugins.runtime.PluginSystemService
import com.aiverse.feature.plugins.runtime.PluginTerminalException
import com.aiverse.feature.plugins.runtime.PluginTerminalRunner
import com.aiverse.feature.terminal.domain.TerminalSessionProvider
import com.aiverse.feature.plugins.runtime.PluginTipException
import com.aiverse.feature.plugins.runtime.PluginTipManager
import com.aiverse.feature.plugins.overlay.PluginOverlayManager
import com.aiverse.feature.plugins.runtime.PluginToolService
import com.aiverse.feature.workspace.domain.FileAccessProvider
import com.aiverse.feature.workspace.domain.PathHomeResolver
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * 插件 HTML 页面与宿主之间的桥。
 *
 * 页面通过 `__aicodeBridge.postMessage(json)` 发请求，宿主在 IO 线程处理，
 * 再用 `window.__aicodeResolve(id, payloadJson)` 回传。路径解析与限制由
 * [PluginHostPaths] 统一提供，与插件进程的 host API 共用同一套规则。
 *
 * 桥只由宿主注入到已启用插件的页面；消息可能来自 WebMessageListener 回调或兼容回退的
 * JavaBridge 线程，处理统一切到 IO，不能在这里直接操作 UI。
 *
 * 说明：
 * - `overlay.create/update/close/postMessage` 由 [PluginOverlayManager] 提供（悬浮窗基础设施已接入）；
 *   `app.isForeground` 由 [AppForegroundMonitor] 提供。
 * - `chat.run.started/finished` 通过 [AgentRunStateStore.events] 订阅并推送（见 [runSubscription]）。
 */
class PluginWebBridge(
    private val context: Context,
    private val page: PluginPage,
    private val pluginVersion: String,
    private val languageTag: String,
    private val fileAccess: FileAccessProvider,
    private val homeResolver: PathHomeResolver,
    private val commandEngine: CommandEngine,
    private val workspacePath: () -> String,
    private val eventBus: PluginEventBus,
    private val pluginManager: PluginManager,
    private val pluginRuntimeManager: PluginRuntimeManager,
    private val terminalRunner: PluginTerminalRunner,
    private val shizukuRunner: PluginShizukuRunner,
    private val sshRunner: PluginSshRunner,
    private val tipManager: PluginTipManager,
    private val foregroundMonitor: AppForegroundMonitor,
    private val overlayManager: PluginOverlayManager,
    private val chatService: PluginChatService,
    private val modelService: PluginModelService,
    private val agentRunStateStore: AgentRunStateStore,
    private val secretStore: PluginSecretStore,
    private val systemService: PluginSystemService,
    private val introspectionService: PluginIntrospectionService,
    private val toolService: PluginToolService,
    private val permissionService: com.aiverse.feature.plugins.runtime.PluginPermissionService,
    private val sessionSourceService: com.aiverse.feature.plugins.runtime.PluginSessionHostService,
    private val httpService: PluginHttpService,
    private val providerService: PluginProviderService? = null,
    /** 配置页写入的运行时外观覆盖值（`style.setTokens`）；由 [PluginStyleOverrideStore] 统一落盘与合并。 */
    private val styleOverrideStore: PluginStyleOverrideStore,
    private val pluginObservations: PluginObservationEvents,
    private val environment: PluginPageEnvironment,
    private val executionChannelResolver: PluginExecutionChannelResolver,
    @Volatile private var theme: () -> String,
    @Volatile private var onClosePage: () -> Unit,
    @Volatile private var post: (String) -> Unit,
    /** 页面绑定的入口上下文；缓存复用时由页面宿主刷新。 */
    @Volatile private var pageContext: () -> PluginEntryContext = { PluginEntryContext() },
    @Volatile private var lastPageContext: PluginEntryContext? = null,
    /** sheet 形态下页面上报的内容高度（相对屏幕高度 0..1 比例）；非 sheet 页面不调用。 */
    @Volatile private var onSheetHeight: (Float) -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val installation = pluginManager.plugins.value.firstOrNull { it.id == page.pluginId }?.record
    internal val isActive: Boolean get() = isAuthorized()
    private val hostPaths = PluginHostPaths(
        fileAccess,
        homeResolver,
        environment::workspaceRoot,
        page.pluginId
    )
    @Volatile private var overlayActive = false
    @Volatile private var visible = false
    @Volatile private var visibilityGeneration = 0L
    @Volatile private var closed = false
    @Volatile private var contextKey = environment.contextKey()
    private data class QueuedEvent(
        val script: String,
        val contextKey: String?,
        val canDeliver: (() -> Boolean)? = null
    )
    private val eventLock = Any()
    private val queuedEvents = ArrayDeque<QueuedEvent>()
    private var eventFlushScheduled = false
    private val eventFlush = Runnable { flushEvents() }
    private val fileSubscriptions = PluginFileSubscriptions(
        scope = scope,
        watch = { path, recursive, channel -> environment.watch(hostPaths, path, recursive, channel) },
        emit = { payload -> postEvent("fs.changed", payload) }
    )
    private val eventSubscription = eventBus.subscribe(page.pluginId) { event ->
        postEvent(event)
    }

    /** 订阅 Agent 运行状态，向插件页面推送 chat.run.started / chat.run.finished。 */
    private val runSubscription = scope.launch {
        agentRunStateStore.events.collect { event ->
            when (event) {
                is AgentRunEvent.Started -> postEvent("chat.run.started", buildJsonObject {
                    put("sessionId", event.sessionId)
                    put("startedAt", event.startedAt)
                })
                is AgentRunEvent.Finished -> postEvent("chat.run.finished", buildJsonObject {
                    put("sessionId", event.sessionId)
                    put("status", event.status)
                    event.error?.let { put("error", it) }
                    put("finishedAt", event.finishedAt)
                })
            }
        }
    }

    init {
        // 订阅宿主观察事件并推给插件 HTML 页面；只投递当前可见且属于当前工作区的事件。
        scope.launch {
            pluginObservations.pageChanges.collect(::postObservation)
        }
        // 状态发布时立即关闭旧桥，避免快速停用再启用被 StateFlow 合并后恢复旧授权。
        scope.launch(Dispatchers.Unconfined) {
            pluginManager.plugins.collect {
                if (!isAuthorized()) {
                    val wasVisible = visible
                    close()
                    mainHandler.post {
                        PluginWebViewCache.invalidateBridge(this@PluginWebBridge)
                        if (wasVisible) onClosePage()
                    }
                }
            }
        }
        scope.launch {
            environment.changes.collect {
                val key = environment.contextKey()
                if (contextKey != key) {
                    contextKey = key
                    fileSubscriptions.setActive(visible, restart = true)
                    postLifecycle("contextChanged")
                }
            }
        }
    }

    @JavascriptInterface
    fun postMessage(payload: String) {
        val parsed = runCatching { Json.parseToJsonElement(payload) as? JsonObject }
        val root = parsed.getOrNull()
        if (root == null) {
            PluginLog.w(page.pluginId, "页面桥消息已忽略: ${parsed.exceptionOrNull()?.message ?: "不是 JSON 对象"}")
            return
        }
        val id = (root["id"] as? JsonPrimitive)?.contentOrNull
        val method = (root["method"] as? JsonPrimitive)?.contentOrNull
        if (id == null || method == null) {
            PluginLog.w(page.pluginId, "页面桥消息缺少 id 或 method，已忽略")
            return
        }
        val params = root["params"] as? JsonObject ?: JsonObject(emptyMap())
        val requestContext = environment.contextKey()
        scope.launch {
            val startedAt = System.nanoTime()
            val reply = try {
                if (method.startsWith("fs.") && method != "fs.unwatch") {
                    val expected = (params["contextKey"] as? JsonPrimitive)?.contentOrNull
                    if (requestContext != environment.contextKey() ||
                        (expected != null && expected != requestContext)
                    ) {
                        throw PluginHostException("STALE_CONTEXT", "page context has changed")
                    }
                }
                val data = dispatch(method, params)
                if (method in setOf("fs.read", "fs.list", "fs.stat") &&
                    requestContext != environment.contextKey()
                ) {
                    throw PluginHostException("STALE_CONTEXT", "page context has changed")
                }
                PluginLog.d(page.pluginId) { "页面 $method 完成 (${PluginLog.elapsedMs(startedAt)}ms)" }
                buildJsonObject {
                    put("ok", true)
                    put("data", data)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: PluginHostException) {
                if (e.code == "STALE_CONTEXT") {
                    PluginLog.d(page.pluginId, "页面 $method 已跳过: 页面上下文已切换")
                } else {
                    PluginLog.w(page.pluginId, "页面 $method 失败: ${e.code} ${e.message}")
                }
                errorReply(e.code, e.message)
            } catch (e: Exception) {
                PluginLog.w(page.pluginId, "页面 $method 异常: ${e.message ?: e.javaClass.simpleName}", e)
                errorReply("INTERNAL", e.message ?: e.javaClass.simpleName)
            }
            deliver(id, reply)
        }
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        visible = false
        synchronized(eventLock) {
            queuedEvents.clear()
            eventFlushScheduled = false
            mainHandler.removeCallbacks(eventFlush)
        }
        modelService.closeOrigin("page:${page.cacheKey}")
        fileSubscriptions.close()
        updateOverlay(false, null)
        eventSubscription()
        // 页面关闭时联动登录流程：取消挂起的 deferred（触发 await 抛 CancellationException）、
        // 结束登录 Activity、并清掉独立 profile 的 Cookie，避免 Activity 残留与 Cookie 滞留。
        PluginLoginActivity.cancelForBridge()
        scope.cancel()
    }

    fun setVisible(value: Boolean, reason: String) {
        if (closed || (!value && !visible)) return
        if (visible != value) visibilityGeneration++
        visible = value
        val key = environment.contextKey()
        val changed = contextKey != key
        contextKey = key
        fileSubscriptions.setActive(value, restart = changed)
        if (changed) postLifecycle("contextChanged")
        postLifecycle(reason)
    }

    /**
     * 插件数据目录在当前执行环境中的真实路径。进程侧同一路径通过 AICODE_DATA_DIR 提供；
     * 本地为容器内 `/…/.aicode/plugins/data/<id>`，远程落在服务器同名目录。
     */
    private fun dataDirPath(): String = PluginHostPaths.dataRoot(homeResolver, page.pluginId)

    private fun postLifecycle(reason: String) {
        postEvent("ui.lifecycle", buildJsonObject {
            put("visible", visible)
            put("reason", reason)
            put("contextKey", contextKey)
        })
    }

    internal fun postObservation(event: PluginObservationEvents.PageEvent) {
        val generation = visibilityGeneration
        val canDeliver = {
            visible && generation == visibilityGeneration &&
                (event.name == PluginHookEvents.APP_FOREGROUND_CHANGED ||
                    event.workspaceRef == environment.workspaceRef())
        }
        if (canDeliver()) postEvent(event.name, event.payload, canDeliver)
    }

    private fun postEvent(name: String, payload: JsonObject, canDeliver: (() -> Boolean)? = null) {
        postEvent(buildJsonObject {
            put("name", name)
            put("payload", if (name == "fs.changed" && "contextKey" !in payload) {
                buildJsonObject {
                    payload.forEach { (key, value) -> put(key, value) }
                    put("contextKey", environment.contextKey())
                }
            } else payload)
        }, canDeliver)
    }

    private fun postEvent(event: JsonObject, canDeliver: (() -> Boolean)? = null) {
        if (closed) return
        val payload = event["payload"] as? JsonObject
        val contextual = (event["name"] as? JsonPrimitive)?.contentOrNull in setOf("fs.changed", "ui.lifecycle")
        val key = if (contextual) (payload?.get("contextKey") as? JsonPrimitive)?.contentOrNull else null
        val queued = QueuedEvent(
            "try{window.__aicodeEvent(${jsString(event.toString())})}catch(e){}",
            key,
            canDeliver
        )
        // 合帧：流式 token / 进度这类高频事件先入队，同一窗口内合并成一次 evaluateJavascript，
        // 避免每条事件一次跨 WebView 调用把页面调抖。窗口与上限见 [EVENT_BATCH_WINDOW_MS] / [MAX_EVENT_BATCH_SIZE]。
        synchronized(eventLock) {
            if (closed) return
            queuedEvents.addLast(queued)
            if (!eventFlushScheduled) {
                eventFlushScheduled = true
                mainHandler.postDelayed(eventFlush, EVENT_BATCH_WINDOW_MS)
            }
        }
    }

    private fun flushEvents() {
        val batch = synchronized(eventLock) {
            val events = List(minOf(queuedEvents.size, MAX_EVENT_BATCH_SIZE)) { queuedEvents.removeFirst() }
            if (queuedEvents.isEmpty()) {
                eventFlushScheduled = false
            } else {
                mainHandler.postDelayed(eventFlush, EVENT_BATCH_WINDOW_MS)
            }
            events
        }
        if (batch.isEmpty() || !isAuthorized()) return
        val key = environment.contextKey()
        val script = batch.asSequence()
            .filter { (it.contextKey == null || it.contextKey == key) && it.canDeliver?.invoke() != false }
            .joinToString(";\n") { it.script }
        if (script.isNotEmpty()) runCatching { post(script) }
    }

    /**
     * WebView 缓存复用时页面持有的是同一个桥实例（注入对象只能在页面加载时出现），
     * 重新进入页面要把回调换成当前组合的。
     */
    fun updateCallbacks(
        theme: () -> String,
        onClosePage: () -> Unit,
        post: (String) -> Unit,
        pageContext: () -> PluginEntryContext = { PluginEntryContext() },
        onSheetHeight: (Float) -> Unit = {}
    ) {
        this.theme = theme
        this.onClosePage = onClosePage
        this.post = post
        this.pageContext = pageContext
        this.onSheetHeight = onSheetHeight
        val next = pageContext()
        if (lastPageContext != null && lastPageContext != next) postLifecycle("contextChanged")
        lastPageContext = next
    }

    private fun isAuthorized(): Boolean {
        if (closed) return false
        val expected = installation ?: return false
        val plugin = pluginManager.plugins.value.firstOrNull { it.id == page.pluginId && it.isActive }
            ?: return false
        return plugin.record.version == pluginVersion &&
            plugin.record.version == expected.version &&
            plugin.record.installedAt == expected.installedAt &&
            plugin.record.archiveSha256 == expected.archiveSha256 &&
            plugin.record.installRevision == expected.installRevision
    }

    internal suspend fun dispatch(method: String, params: JsonObject): JsonElement {
        if (!isAuthorized()) {
            throw PluginHostException("PLUGIN_INACTIVE", "plugin page is no longer active: ${page.pluginId}")
        }
        if (method in CHANNEL_BOUND_METHODS) {
            return executionChannelResolver.withChannel(params["channel"]) { context ->
                dispatchInternal(method, params, context)
            }
        }
        return dispatchInternal(method, params, null)
    }

    private suspend fun dispatchInternal(
        method: String,
        params: JsonObject,
        channelContext: PluginExecutionChannelContext?
    ): JsonElement {
        return when (method) {
        "context" -> buildJsonObject {
            put("pluginId", page.pluginId)
            put("pageId", page.localId)
            page.slot?.let { put("slot", it) }
            val ctx = pageContext()
            ctx.sessionId?.let { put("sessionId", it) }
            ctx.path?.let { put("path", it) }
            ctx.isDirectory?.let { put("isDirectory", it) }
            ctx.selection?.let { put("selection", it) }
            ctx.language?.let { put("language", it) }
            ctx.lineStart?.let { put("lineStart", it) }
            ctx.lineEnd?.let { put("lineEnd", it) }
            put("version", pluginVersion)
            put("languageTag", languageTag)
            put("theme", theme())
            put("workspaceName", environment.workspaceName())
            put("contextKey", environment.contextKey())
            put("visible", visible)
            put("home", homeResolver.home())
            put("workspace", environment.workspaceRoot())
            put("dataDir", dataDirPath())
        }

        "app.isForeground" -> JsonPrimitive(foregroundMonitor.isForeground.value)

        "toast" -> {
            val message = PluginHostPaths.requireString(params, "message")
            mainHandler.post { Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
            buildJsonObject { put("ok", true) }
        }

        "ui.close" -> {
            mainHandler.post { onClosePage() }
            buildJsonObject { put("ok", true) }
        }

        "sheet.setHeight" -> {
            val raw = (params["height"] as? JsonPrimitive)?.content?.toFloatOrNull()
                ?: throw PluginHostException("PARAM_INVALID", "height required")
            val ratio = raw.coerceIn(0.1f, 1f)
            mainHandler.post { onSheetHeight(ratio) }
            buildJsonObject { put("ok", true); put("height", ratio) }
        }

        "ui.overlay" -> {
            val visible = (params["visible"] as? JsonPrimitive)?.booleanOrNull
                ?: throw PluginHostException("PARAM_INVALID", "visible required")
            val rect = (params["rect"] as? JsonObject)?.let { readOverlayRect(it) }
            updateOverlay(visible, rect)
            buildJsonObject { put("ok", true) }
        }

        // 运行时外观令牌：配置页用滑块改宿主组件的圆角/透明度/颜色，落盘在插件自己的数据目录。
        // 只影响宿主「长什么样」，碰不到数据与功能，因此不需要额外授权。
        "style.getTokens" -> buildJsonObject {
            val current = styleOverrideStore.current(page.pluginId)
            put("tokens", current?.let { PluginStyleTokenCodec.toJson(it) } ?: JsonObject(emptyMap()))
        }

        "style.setTokens" -> {
            val raw = params["tokens"] as? JsonObject
                ?: throw PluginHostException("PARAM_MISSING", "tokens required")
            val tokens = PluginStyleTokenCodec.fromJson(raw)
            styleOverrideStore.save(page.pluginId, tokens)
            buildJsonObject {
                put("ok", true)
                put("tokens", PluginStyleTokenCodec.toJson(tokens))
            }
        }

        "style.clearTokens" -> {
            styleOverrideStore.save(page.pluginId, null)
            buildJsonObject { put("ok", true) }
        }

        "fs.read" -> {
            val (offset, limit) = PluginHostPaths.readWindow(params)
            hostPaths.read(PluginHostPaths.requireString(params, "path"), offset, limit)
        }
        "fs.write" -> hostPaths.write(
            PluginHostPaths.requireString(params, "path"),
            PluginHostPaths.requireString(params, "content")
        )
        "fs.list" -> hostPaths.list(PluginHostPaths.requireString(params, "path"))
        "fs.delete" -> hostPaths.delete(PluginHostPaths.requireString(params, "path"))
        "fs.stat" -> hostPaths.stat(PluginHostPaths.requireString(params, "path"))
        "fs.mkdir" -> hostPaths.mkdir(PluginHostPaths.requireString(params, "path"))
        "fs.rename" -> hostPaths.rename(
            PluginHostPaths.requireString(params, "from"),
            PluginHostPaths.requireString(params, "to")
        )
        "fs.copy" -> hostPaths.copy(
            PluginHostPaths.requireString(params, "from"),
            PluginHostPaths.requireString(params, "to"),
            (params["overwrite"] as? JsonPrimitive)?.booleanOrNull ?: false
        )
        "fs.append" -> hostPaths.append(
            PluginHostPaths.requireString(params, "path"),
            PluginHostPaths.requireString(params, "content")
        )
        "fs.readBinary" -> hostPaths.readBinary(PluginHostPaths.requireString(params, "path"))
        "fs.writeBinary" -> hostPaths.writeBinary(
            PluginHostPaths.requireString(params, "path"),
            PluginHostPaths.requireString(params, "base64")
        )
        "fs.watch" -> {
            val id = PluginHostPaths.requireString(params, "subscriptionId")
            val path = PluginHostPaths.requireString(params, "path")
            val recursive = params["recursive"]?.let {
                (it as? JsonPrimitive)?.booleanOrNull
                    ?: throw PluginHostException("PARAM_INVALID", "recursive must be a boolean")
            } ?: false
            val channel = params["channel"]
            if (channel != null && channel !is JsonPrimitive) {
                throw PluginHostException("PARAM_INVALID", "channel must be a string")
            }
            environment.validateWatch(hostPaths, path, recursive, channel)
            fileSubscriptions.add(id, path, recursive, channel)
            buildJsonObject { put("subscriptionId", id) }
        }
        "fs.unwatch" -> {
            fileSubscriptions.remove(PluginHostPaths.requireString(params, "subscriptionId"))
            buildJsonObject { put("ok", true) }
        }
        "bash" -> bash(params, channelContext?.nativeWorkspacePath)
        "shizuku.exec" -> shizukuExec(params)
        "ssh.list" -> sshList()
        "ssh.exec" -> sshExec(params)
        "overlay.create" -> overlayCreate(params)
        "overlay.update" -> overlayUpdate(params)
        "overlay.close" -> overlayClose(params)
        "overlay.postMessage" -> overlayPostMessage(params)
        "tip" -> tip(params)
        "plugin.invoke" -> invokePlugin(params)
        "terminal.run" -> terminalRun(params, channelContext?.terminalProvider)
        "terminal.poll" -> terminalPoll(params)
        "terminal.stop" -> terminalStop(params)
        "terminal.close" -> terminalClose(params)
        "terminal.write" -> terminalWrite(params)
        "terminal.list" -> terminalRunner.list(page.pluginId)
        "chat.listSessions" -> chatService.listSessions(page.pluginId, params)
        "chat.createSession" -> chatService.createSession(page.pluginId, params)
        "chat.listMessages" -> chatService.listMessages(page.pluginId, params)
        "chat.sendMessage" -> chatService.sendMessage(page.pluginId, params)
        "chat.listQueuedMessages" -> chatService.listQueuedMessages(page.pluginId, params)
        "chat.cancelMessage" -> chatService.cancelMessage(page.pluginId, params)
        "chat.editMessage" -> chatService.editMessage(page.pluginId, params)
        "chat.sendFile" -> chatService.sendFile(page.pluginId, params)
        "chat.setDraft" -> chatService.setDraft(page.pluginId, params)
        "chat.stop" -> chatService.stop(page.pluginId, params)
        "chat.openSession" -> chatService.openSession(page.pluginId, params)
        "chat.getSession" -> chatService.getSession(page.pluginId, params)
        "chat.renameSession" -> chatService.renameSession(page.pluginId, params)
        "chat.pinSession" -> chatService.pinSession(page.pluginId, params)
        "chat.deleteSession" -> chatService.deleteSession(page.pluginId, params)
        "chat.getRunState" -> chatService.getRunState(page.pluginId, params)
        "chat.waitForRun" -> chatService.waitForRun(page.pluginId, params)
        "chat.listApprovals" -> chatService.listApprovals(page.pluginId, params)
        "chat.resolveToolApproval" -> chatService.resolveToolApproval(page.pluginId, params)
        "chat.resolveQuestion" -> chatService.resolveQuestion(page.pluginId, params)
        "chat.resolvePlanApproval" -> chatService.resolvePlanApproval(page.pluginId, params)
        "model.listProviders" -> modelService.listProviders(page.pluginId)
        "model.listModels" -> modelService.listModels(page.pluginId, params)
        "model.create" -> modelService.create(page.pluginId, params)
        "model.close" -> modelService.close(page.pluginId, params)
        "model.start" -> modelService.start(page.pluginId, params, "page:${page.cacheKey}")
        "model.read" -> modelService.read(page.pluginId, params)
        "model.cancel" -> modelService.cancel(page.pluginId, params)
        // 插件运行时注册与维护自己的提供商（注册 / 注销 / 改地址 / 模型与 Key）；范围严格限定为本插件条目。
        // providerService 由构造方注入；未注入（页面宿主尚未传参）时按方法不支持回退，不致崩溃。
        "providers.register" -> requireProviderService().register(page.pluginId, params)
        "providers.unregister" -> requireProviderService().unregister(page.pluginId, params)
        "providers.setBaseUrl" -> requireProviderService().setBaseUrl(page.pluginId, params)
        "providers.listModels" -> requireProviderService().listModels(page.pluginId, params)
        "providers.addModel" -> requireProviderService().addModel(page.pluginId, params)
        "providers.deleteModel" -> requireProviderService().deleteModel(page.pluginId, params)
        "providers.setModelContext" -> requireProviderService().setModelContext(page.pluginId, params)
        "providers.setApiKey" -> requireProviderService().setApiKey(page.pluginId, params)
        "clipboard.read" -> systemService.clipboardRead(page.pluginId)
        "clipboard.write" -> systemService.clipboardWrite(
            page.pluginId,
            PluginHostPaths.requireString(params, "text")
        )
        "share.text" -> systemService.shareText(
            page.pluginId,
            PluginHostPaths.requireString(params, "text"),
            (params["title"] as? JsonPrimitive)?.contentOrNull
        )
        "share.image" -> {
            val path = PluginHostPaths.requireString(params, "path")
            val target = hostPaths.resolveLocalImage(path, MAX_SHARE_IMAGE_BYTES)
            systemService.shareImage(page.pluginId, target, (params["title"] as? JsonPrimitive)?.contentOrNull)
        }
        "share.file" -> {
            val path = PluginHostPaths.requireString(params, "path")
            val target = hostPaths.resolveLocalFile(path, MAX_SHARE_IMAGE_BYTES)
            systemService.shareFile(page.pluginId, target, (params["title"] as? JsonPrimitive)?.contentOrNull)
        }
        "ui.openUrl" -> systemService.openUrl(
            page.pluginId,
            PluginHostPaths.requireString(params, "url")
        )
        "webview.login" -> webviewLogin(params)
        "app.info" -> systemService.appInfo(page.pluginId)
        "log" -> systemService.log(
            page.pluginId,
            PluginHostPaths.requireString(params, "level"),
            PluginHostPaths.requireString(params, "message"),
            (params["tag"] as? JsonPrimitive)?.contentOrNull
        )
        "log.write" -> systemService.log(
            page.pluginId,
            PluginHostPaths.requireString(params, "level"),
            PluginHostPaths.requireString(params, "message"),
            (params["tag"] as? JsonPrimitive)?.contentOrNull
        )
        "secrets.get" -> secretStore.get(
            page.pluginId,
            PluginHostPaths.requireString(params, "key")
        )
        "secrets.set" -> secretStore.set(
            page.pluginId,
            PluginHostPaths.requireString(params, "key"),
            PluginHostPaths.requireString(params, "value")
        )
        "secrets.delete" -> secretStore.delete(
            page.pluginId,
            PluginHostPaths.requireString(params, "key")
        )
        "secrets.list" -> secretStore.list(page.pluginId)
        "tools.list" -> introspectionService.listTools(
            page.pluginId,
            includeSchema = (params["includeSchema"] as? JsonPrimitive)?.booleanOrNull ?: false
        )
        "tools.execute" -> toolService.execute(page.pluginId, params)
        "tools.pending" -> toolService.pending(page.pluginId, params)
        "tools.resolve" -> toolService.resolve(page.pluginId, params)
        "mcp.status" -> introspectionService.mcpStatus(page.pluginId)
        "http.request" -> httpService.request(page.pluginId, params)
        "sessionSource.setMessages" -> sessionSourceService.setMessages(page.pluginId, params)
        "sessionSource.pushEvent" -> sessionSourceService.pushEvent(page.pluginId, params)
        "permissions.request" -> permissionService.request(page.pluginId, params)
        "permissions.cancel" -> permissionService.cancel(page.pluginId, params)
        "askUser.pick" -> chatService.askPick(page.pluginId, params)
        else -> throw PluginHostException("METHOD_UNKNOWN", "unknown method: $method")
        }
    }

    /** 页面调用自身插件的常驻进程；不允许跨插件。 */
    private suspend fun invokePlugin(params: JsonObject): JsonElement {
        val handler = PluginHostPaths.requireString(params, "handler").trim()
        if (!HANDLER_NAME.matches(handler)) {
            throw PluginHostException("PARAM_INVALID", "invalid handler")
        }
        val args = params["args"] as? JsonObject ?: JsonObject(emptyMap())
        if (args.toString().length > MAX_INVOKE_ARGS_CHARS) {
            throw PluginHostException("TOO_LARGE", "invoke args too large")
        }
        pluginManager.ensureLoaded()
        val plugin = pluginManager.plugins.value.firstOrNull { it.id == page.pluginId && it.isActive }
            ?: throw PluginHostException("PLUGIN_INACTIVE", "plugin is not active: ${page.pluginId}")
        val runtime = plugin.content?.runtime
            ?: throw PluginHostException("RUNTIME_UNAVAILABLE", "plugin has no runtime")
        return try {
            pluginRuntimeManager.invoke(
                pluginId = page.pluginId,
                version = plugin.record.version,
                runtime = runtime,
                handler = handler,
                args = args,
                method = "ui.invoke",
                timeoutMs = UI_INVOKE_TIMEOUT_MS
            )
        } catch (e: PluginProcessException) {
            throw PluginHostException(e.code, e.message)
        }
    }

    /** `providers.*` 依赖的宿主提供商维护服务。 */
    private fun requireProviderService(): PluginProviderService =
        providerService
            ?: throw PluginHostException("METHOD_UNSUPPORTED", "provider maintenance is not wired on this page host")

    /**
     * 从设置页创建宿主托管的系统浮层；权限与页面声明由 [PluginOverlayManager] 校验。
     */
    private suspend fun overlayCreate(params: JsonObject): JsonElement = try {
        val surface = (params["surface"] as? JsonPrimitive)?.contentOrNull
        overlayManager.create(page.pluginId, surface, params)
    } catch (e: PluginOverlayException) {
        throw PluginHostException(e.code, e.message.orEmpty())
    }

    private fun overlayClose(params: JsonObject): JsonElement = try {
        val overlayId = PluginHostPaths.requireString(params, "overlayId")
        overlayManager.close(page.pluginId, overlayId)
    } catch (e: PluginOverlayException) {
        throw PluginHostException(e.code, e.message.orEmpty())
    }

    private fun overlayUpdate(params: JsonObject): JsonElement = try {
        val overlayId = PluginHostPaths.requireString(params, "overlayId")
        overlayManager.update(page.pluginId, overlayId, params)
    } catch (e: PluginOverlayException) {
        throw PluginHostException(e.code, e.message.orEmpty())
    }

    private fun overlayPostMessage(params: JsonObject): JsonElement = try {
        val overlayId = PluginHostPaths.requireString(params, "overlayId")
        val payload = params["payload"] ?: JsonNull
        overlayManager.postMessage(page.pluginId, overlayId, payload)
    } catch (e: PluginOverlayException) {
        throw PluginHostException(e.code, e.message.orEmpty())
    }

    /**
     * `webview.login`：在应用内打开目标站点的登录页（独立 WebView + 独立 cookie jar），
     * 登录完成后把该站点的 Cookie（含 HttpOnly）一次性返回给插件，用后即清。
     *
     * 安全边界：调用方必须传 `targetDomain`（或可派生它的 `cookieUrls`/`loginUrl` host）；
     * 完成条件只在当前 URL host 命中目标域（或其子域）时判成功，返回前再按 domain 二次过滤，
     * 绝不返回第三方域 Cookie；用户先在 [PluginLoginActivity] 确认弹窗允许后才加载登录页；
     * Cookie 仅内存传递，不落盘、不写日志、不进入异常 message。
     * 可选 `localStorageKeys`：点「保存」时在登录页里读取这些键的值，随 `localStorage` 字段一并回传，同样只在内存里传递。
     *
     * 实现统一收敛到 [PluginSystemService.openLoginWebView]，与插件主进程 `host.webview.login`
     * 共用同一套登录会话与 pending 表。成功返回 `{ url, finalUrl, cookies }`，失败抛
     * [PluginHostException]，与其它方法一致。
     */
    private suspend fun webviewLogin(params: JsonObject): JsonElement =
        systemService.openLoginWebView(page.pluginId, params)

    /** 页面请求一条对话内提示；动作按钮会回调页面所属插件的 handler。 */
    private fun tip(params: JsonObject): JsonElement = try {
        tipManager.show(page.pluginId, params)
    } catch (e: PluginTipException) {
        throw PluginHostException(e.code, e.message.orEmpty())
    }

    /** 通过 Shizuku 在宿主 Android 系统上执行命令；范围由插件的清单声明限制。 */
    private suspend fun shizukuExec(params: JsonObject): JsonElement {
        val command = PluginHostPaths.requireString(params, "command")
        val timeoutSeconds = (params["timeout"] as? JsonPrimitive)?.longOrNull
            ?: DEFAULT_SHIZUKU_TIMEOUT_SECONDS
        return try {
            val result = shizukuRunner.exec(page.pluginId, command, timeoutSeconds)
            buildJsonObject {
                put("output", result.output)
                put("exitCode", result.exitCode)
                put("truncated", result.truncated)
            }
        } catch (e: PluginShizukuException) {
            throw PluginHostException(e.code, e.message.orEmpty())
        }
    }

    /** 列出插件清单声明范围内的 SSH 服务器；授权与声明校验由 [PluginSshRunner] 负责。 */
    private suspend fun sshList(): JsonElement = try {
        sshRunner.listServers(page.pluginId)
    } catch (e: PluginSshException) {
        throw PluginHostException(e.code, e.message.orEmpty())
    }

    /** 通过 SSH 桥在声明范围内的服务器上执行操作；范围由插件的清单声明限制。 */
    private suspend fun sshExec(params: JsonObject): JsonElement = try {
        sshRunner.exec(page.pluginId, params)
    } catch (e: PluginSshException) {
        throw PluginHostException(e.code, e.message.orEmpty())
    }

    /** 新建共享终端标签；后续通过 terminal.poll 读取输出。 */
    private suspend fun terminalRun(
        params: JsonObject,
        channelTerminalProvider: TerminalSessionProvider? = null
    ): JsonElement {
        val command = PluginHostPaths.requireString(params, "command").trim()
        val title = (params["title"] as? JsonPrimitive)?.contentOrNull
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(MAX_TERMINAL_TITLE_CHARS)
        return try {
            val tabId = terminalRunner.start(page.pluginId, command, title, channelTerminalProvider)
            buildJsonObject {
                put("tabId", tabId)
                put("state", "running")
            }
        } catch (e: PluginTerminalException) {
            throw PluginHostException(e.code, e.message)
        }
    }

    private suspend fun terminalPoll(params: JsonObject): JsonElement {
        val tabId = PluginHostPaths.requireString(params, "tabId")
        val offset = (params["offset"] as? JsonPrimitive)?.longOrNull ?: 0L
        return try {
            val poll = terminalRunner.poll(page.pluginId, tabId, offset)
            buildJsonObject {
                put("output", poll.output)
                put("offset", poll.offset)
                put("state", poll.state)
                poll.exitCode?.let { put("exitCode", it) }
                put("truncated", poll.truncated)
            }
        } catch (e: PluginTerminalException) {
            throw PluginHostException(e.code, e.message)
        }
    }

    private suspend fun terminalStop(params: JsonObject): JsonElement {
        val tabId = PluginHostPaths.requireString(params, "tabId")
        withTerminalErrors { terminalRunner.stop(page.pluginId, tabId) }
        return buildJsonObject { put("ok", true) }
    }

    private suspend fun terminalClose(params: JsonObject): JsonElement {
        val tabId = PluginHostPaths.requireString(params, "tabId")
        withTerminalErrors { terminalRunner.close(page.pluginId, tabId) }
        return buildJsonObject { put("ok", true) }
    }

    private suspend fun terminalWrite(params: JsonObject): JsonElement {
        val tabId = PluginHostPaths.requireString(params, "tabId")
        val text = PluginHostPaths.requireString(params, "text")
        val appendNewline = (params["appendNewline"] as? JsonPrimitive)?.booleanOrNull ?: true
        val written = withTerminalErrors {
            terminalRunner.write(page.pluginId, tabId, text, appendNewline)
        }
        return buildJsonObject { put("ok", written) }
    }

    private suspend fun <T> withTerminalErrors(block: suspend () -> T): T = try {
        block()
    } catch (e: PluginTerminalException) {
        throw PluginHostException(e.code, e.message)
    }

    /** 一次性 Shell 命令：在本次调用执行通道的工作目录执行，输出与退出码原样返回。 */
    private suspend fun bash(params: JsonObject, projectPath: String?): JsonElement {
        val command = PluginHostPaths.requireString(params, "command")
        if (command.isBlank()) throw PluginHostException("PARAM_INVALID", "empty command")
        if (command.length > PluginHostPaths.MAX_COMMAND_CHARS) {
            throw PluginHostException("PARAM_INVALID", "command too long")
        }
        val timeoutSeconds = (params["timeout"] as? JsonPrimitive)?.longOrNull
            ?: PluginHostPaths.DEFAULT_BASH_TIMEOUT_SECONDS
        val timeoutMs = timeoutSeconds.coerceIn(1L, PluginHostPaths.MAX_BASH_TIMEOUT_SECONDS) * 1000L
        val result = commandEngine.runCommandSyncWithExit(command, projectPath, timeoutMs)
        return buildJsonObject {
            put("output", result.output)
            put("exitCode", result.exitCode)
            put("truncated", result.outputTruncated)
        }
    }

    /** 页面弹层开关与位置；多个页面同时打开时由控制器逐个挖洞。 */
    @Synchronized
    private fun updateOverlay(visible: Boolean, rect: PluginOverlayController.CssRect?) {
        if (!visible && !overlayActive) return
        overlayActive = visible
        PluginOverlayController.setOverlay(page.cacheKey, visible, rect)
    }

    private fun readOverlayRect(obj: JsonObject): PluginOverlayController.CssRect? {
        fun value(key: String): Float? = (obj[key] as? JsonPrimitive)?.floatOrNull
        val left = value("left") ?: return null
        val top = value("top") ?: return null
        val width = value("width") ?: return null
        val height = value("height") ?: return null
        if (width <= 0f || height <= 0f) return null
        return PluginOverlayController.CssRect(
            left = left,
            top = top,
            width = width,
            height = height,
            topRadius = value("topRadius") ?: 0f,
            bottomRadius = value("bottomRadius") ?: 0f,
            coversBottom = (obj["coversBottom"] as? JsonPrimitive)?.booleanOrNull == true
        )
    }

    private fun errorReply(code: String, message: String): JsonObject = buildJsonObject {
        put("ok", false)
        put("error", buildJsonObject {
            put("code", code)
            put("message", message)
        })
    }

    private fun deliver(id: String, payload: JsonObject) {
        val script = "window.__aicodeResolve(${jsString(id)}, ${jsString(payload.toString())})"
        // 预热时 WebView 还没 attach，View.post 会一直排队；直接走主线程 Handler，不依赖窗口。
        mainHandler.post { if (isAuthorized()) post(script) }
    }

    private fun jsString(value: String): String = buildString {
        append('"')
        value.forEach { c ->
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\u2028' -> append("\\u2028")
                '\u2029' -> append("\\u2029")
                else -> if (c < ' ') {
                    append("\\u").append(c.code.toString(16).padStart(4, '0'))
                } else {
                    append(c)
                }
            }
        }
        append('"')
    }

    private companion object {
        /** 事件合帧窗口：16ms ≈ 一帧，窗口内的高频事件合并成一次 evaluateJavascript。 */
        const val EVENT_BATCH_WINDOW_MS = 16L
        /** 单帧最多推送的事件条数；超出部分留到下一帧，避免单次脚本过长卡主线程。 */
        const val MAX_EVENT_BATCH_SIZE = 32
        const val UI_INVOKE_TIMEOUT_MS = 60_000L
        val CHANNEL_BOUND_METHODS = setOf(
            "fs.read", "fs.write", "fs.list", "fs.delete", "fs.stat", "fs.mkdir",
            "fs.rename", "fs.copy", "fs.append", "fs.readBinary", "fs.writeBinary",
            "bash", "terminal.run"
        )
        const val MAX_INVOKE_ARGS_CHARS = 256 * 1024
        const val MAX_TERMINAL_TITLE_CHARS = 120
        const val MAX_SHARE_IMAGE_BYTES = 20L * 1024 * 1024
        const val DEFAULT_SHIZUKU_TIMEOUT_SECONDS = 120L
        val HANDLER_NAME = Regex("^[A-Za-z][A-Za-z0-9_.-]{0,63}$")
    }
}