package com.aiverse.feature.plugins.presentation

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.net.http.SslError
import android.view.ContextThemeWrapper
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewFeature
import com.aiverse.R
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.runtime.PluginDevPageServerState
import com.aiverse.feature.plugins.runtime.PluginLog
import com.aiverse.feature.workspace.domain.FileAccessProvider
import com.aiverse.feature.workspace.domain.PathHomeResolver
import java.io.ByteArrayInputStream
import java.io.File

/**
 * 插件页 WebView 的统一创建入口。
 *
 * 设置页面板与进入设置时的预热共用同一套配置，避免两处各写一份导致行为不一致。
 * 页面资源只经 [WebViewAssetLoader] 的虚拟域加载：`/plugin/` 映射插件安装目录，
 * `/__aicode/` 提供宿主的 `aicode.js` 与动态主题变量，`/workspace-file/` 只读映射当前工作区树
 * （`~/workspace/…` 与 `~/.aiverse/…`，即生图工作台的 attachments / generated-images），
 * 不暴露工作区之外的本地文件系统。
 *
 * HTML 响应附带 CSP，禁止远程脚本、iframe 与 object；资源字节走进程内缓存减少重复读盘，
 * 但响应头保持 `Cache-Control: no-store`，插件覆盖与 APK 更新后 WebView 不会继续用旧内容。
 *
 * 降级说明：当前不内置 `plugin-ui/`（`aicode.js`、`eruda.min.js` 等）宿主基础资产，
 * [hostUiAssetsAvailable] 为 false 时 [`__aicode/`] 路径不提供这些资产（[HostUiAssetHandler] 返回 null），
 * 页面贡献由 [PluginWebPanelScreen] 给出明确的不支持提示。
 */
object PluginWebViewFactory {

    const val PAGE_BASE_URL = "https://appassets.androidplatform.net/plugin/"

    /** 页面加载完成后延迟多久探一次 DOM，给 Vue 挂载留出时间。 */
    private const val MOUNT_CHECK_DELAY_MS = 1_500L

    @Volatile
    private var providerLogged = false

    fun pageUrl(page: PluginPage): String {
        // 开发模式下页面入口由正在运行的页面开发服务器提供；对应源码不存在时回落到构建产物。
        PluginDevPageServerState.urlFor(page.pluginId, page.pageFile)?.let { return it }
        val version = page.pluginVersion.takeIf { it.isNotBlank() }?.let { "?v=$it" }.orEmpty()
        return PAGE_BASE_URL + page.pageFile + version
    }

    /** 请求来自正在运行的页面开发服务器：宿主虚拟域资源（`/__aicode/`）交回原生 WebView 加载。 */
    internal fun shouldPassthroughDevRequest(url: Uri): Boolean {
        val origin = devOrigin(url) ?: return false
        val server = PluginDevPageServerState.get(origin) ?: return false
        return server.origin == origin && url.path?.startsWith("/__aicode/") == true
    }

    private fun devOrigin(url: Uri): String? {
        val scheme = url.scheme ?: return null
        val host = url.host ?: return null
        val port = url.port.takeIf { it != -1 } ?: return null
        return "$scheme://$host:$port"
    }

    /**
     * 页面可用的只读工作区文件来源；供 `/workspace-file/` 虚拟路径解析为可读本地文件。
     * 实现负责把工作区容器路径映射到宿主本地文件并**强制工作区包含关系**（含 canonical 前缀与符号链接逃逸校验），
     * 解析不出本地文件（远程降级）或越出工作区时返回 null。
     * 没有可用工作区后端（如页面浮层）时传 [EmptyWorkspaceFiles]，该路径一律不提供内容。
     */
    interface WorkspaceFiles {
        /** 把工作区容器路径（`~/…` 或裸相对路径）解析为可读本地文件；不在工作区内或不可读时返回 null。 */
        fun resolveFile(workspacePath: String): File?
    }

    object EmptyWorkspaceFiles : WorkspaceFiles {
        override fun resolveFile(workspacePath: String): File? = null
    }

    /**
     * 页面浮层：透明 WebView，禁用滚动条与外部导航，页面资源仍只走虚拟域。
     */
    fun createOverlay(
        context: Context,
        page: PluginPage,
        onPageFinished: (WebView) -> Unit,
        onMainFrameError: () -> Unit,
        onRenderProcessGone: (WebView) -> Unit = {}
    ): WebView = create(
        context = context,
        page = page,
        dark = false,
        backgroundColor = android.graphics.Color.TRANSPARENT,
        themeVariables = { emptyMap() },
        workspaceFiles = EmptyWorkspaceFiles,
        onPageFinished = onPageFinished,
        onMainFrameError = onMainFrameError,
        onRenderProcessGone = onRenderProcessGone,
        onFileChooserRequest = null
    ).apply {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        settings.domStorageEnabled = true
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = android.view.View.OVER_SCROLL_NEVER
        setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
    }

    /**
     * 应用内登录页 WebView（`webview.login`）。
     *
     * 走传统极简配置：默认手机 UA、不开多窗口、不绑定独立 profile；加载远程登录页并跟随
     * 普通导航。登录完成由承载页右上角「保存」按钮触发，读取目标域 Cookie 后回传。
     * 与内置浏览器同源：默认 CookieManager，登录写入的 Cookie 离开时按目标域清理。
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun createLoginWebView(
        context: Context,
        onCookieManagerResolved: (CookieManager) -> Unit,
        onNavigation: (String?) -> Unit,
        onMainFrameError: () -> Unit,
        onLoadingChanged: (Boolean) -> Unit
    ): WebView {
        // 与内置浏览器一致：用 WebView 专用主题包装上下文，保证 prefers-color-scheme 判定正确。
        val themedContext = ContextThemeWrapper(context, webViewThemeRes(false))
        return WebView(themedContext).apply {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)
            onCookieManagerResolved(cookieManager)

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            // 与内置浏览器基线对齐：放行 https 登录页里的 http 子资源，混合内容不被默认拦截。
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            setBackgroundColor(android.graphics.Color.WHITE)
            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
            applyDarkThemeToSettings()

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    onLoadingChanged(newProgress < 100)
                }

                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    FileLogger.d(
                        "PluginLoginWebView",
                        "[console/${message.messageLevel()}] ${message.message()} (${message.sourceId()}:${message.lineNumber()})"
                    )
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    FileLogger.i("PluginLoginWebView", "onPageStarted url=$url")
                }

                override fun onRenderProcessGone(
                    view: WebView,
                    detail: android.webkit.RenderProcessGoneDetail?
                ): Boolean {
                    FileLogger.e(
                        "PluginLoginWebView",
                        "onRenderProcessGone didCrash=${detail?.didCrash()}"
                    )
                    onMainFrameError()
                    return true
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    onLoadingChanged(false)
                    onNavigation(url ?: view.url)
                }

                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    onNavigation(url ?: view.url)
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    FileLogger.w(
                        "PluginLoginWebView",
                        "onReceivedError mainFrame=${request.isForMainFrame} code=${error.errorCode} " +
                            "desc=${error.description} url=${request.url}"
                    )
                    if (request.isForMainFrame) onMainFrameError()
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse
                ) {
                    FileLogger.w(
                        "PluginLoginWebView",
                        "onReceivedHttpError status=${errorResponse.statusCode} url=${request.url}"
                    )
                }

                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                    FileLogger.w("PluginLoginWebView", "onReceivedSslError url=${error.url}")
                    handler.cancel()
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun create(
        context: Context,
        page: PluginPage,
        dark: Boolean,
        backgroundColor: Int,
        themeVariables: () -> Map<String, String>,
        workspaceFiles: WorkspaceFiles,
        onPageFinished: (WebView) -> Unit,
        onMainFrameError: () -> Unit,
        onRenderProcessGone: (WebView) -> Unit = {},
        onFileChooserRequest: ((ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Unit)? = null,
        onPageBlank: (WebView) -> Unit = { onMainFrameError() }
    ): WebView {
        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/plugin/", PluginPageAssetHandler(page.installDir.canonicalFile))
            .addPathHandler("/__aicode/", HostUiAssetHandler(context) { themeVariables() })
            .addPathHandler("/workspace-file/", WorkspaceAssetHandler(workspaceFiles))
            .build()

        return WebView(ContextThemeWrapper(context, webViewThemeRes(dark))).apply {
            logWebViewProvider(page.pluginId)
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.domStorageEnabled = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = false
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            setBackgroundColor(backgroundColor)
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    val text = "console ${message.message()} (${message.sourceId()}:${message.lineNumber()})"
                    when (message.messageLevel()) {
                        ConsoleMessage.MessageLevel.ERROR -> PluginLog.e(page.pluginId, text)
                        ConsoleMessage.MessageLevel.WARNING -> PluginLog.w(page.pluginId, text)
                        else -> PluginLog.d(page.pluginId, text)
                    }
                    return true
                }

                // 网页 `<input type=file>`：转发给宿主选择器（UI 线程，valueCallback 拿到结果后必须调用一次，
                // 成功传 uri 数组、取消传 null）；宿主未接入选择器（onFileChooserRequest 为空实现）时返回 false，
                // 交回 WebView 默认行为。
                override fun onShowFileChooser(
                    webView: WebView,
                    filePathCallback: ValueCallback<Array<Uri>>,
                    fileChooserParams: FileChooserParams
                ): Boolean {
                    val forward = onFileChooserRequest ?: return false
                    return try {
                        forward(filePathCallback, fileChooserParams)
                        true
                    } catch (e: Exception) {
                        PluginLog.e(page.pluginId, "onShowFileChooser failed", e)
                        filePathCallback.onReceiveValue(null)
                        false
                    }
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    if (shouldPassthroughDevRequest(request.url)) return null
                    return assetLoader.shouldInterceptRequest(request.url)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean = true

                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    PluginLog.i(page.pluginId, "页面开始加载: $url")
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    PluginLog.i(page.pluginId, "页面加载完成: $url")
                    onPageFinished(view)
                    view.postDelayed({
                        // hash 路由变化不触发 onPageFinished，但页面仍在当前文档上，不能因此跳过白屏检测。
                        val current = view.url
                        if (url != null && current != null && current.substringBefore('#') != url.substringBefore('#')) {
                            return@postDelayed
                        }
                        runCatching {
                            view.evaluateJavascript(MOUNT_CHECK_SCRIPT) { count ->
                                val raw = count?.trim()?.removeSurrounding("\"")
                                val bodyCount = raw?.substringBefore('/', "")?.toIntOrNull()
                                val appCount = raw?.substringAfter('/', "")?.toIntOrNull()
                                if (bodyCount == 0 || appCount == 0) {
                                    PluginLog.w(
                                        page.pluginId,
                                        "页面挂载检查失败: body/#app 子节点 ${raw ?: "unknown"}，页面可能白屏"
                                    )
                                    onPageBlank(view)
                                } else {
                                    PluginLog.i(page.pluginId, "页面挂载检查 body/#app 子节点: ${raw ?: "unknown"}")
                                }
                            }
                        }
                    }, MOUNT_CHECK_DELAY_MS)
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: android.webkit.WebResourceError
                ) {
                    if (!request.isForMainFrame) {
                        // 浏览器会自动请求 favicon.ico，虚拟域不提供，失败属预期，不记。
                        if (request.url.lastPathSegment == "favicon.ico") return
                        PluginLog.w(
                            page.pluginId,
                            "资源加载失败: ${request.url} errorCode=${error.errorCode} ${error.description}"
                        )
                        return
                    }
                    PluginLog.e(
                        page.pluginId,
                        "页面主框架加载失败: ${request.url} errorCode=${error.errorCode} ${error.description}"
                    )
                    onMainFrameError()
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse
                ) {
                    PluginLog.w(page.pluginId, "资源 HTTP ${errorResponse.statusCode}: ${request.url}")
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: android.webkit.RenderProcessGoneDetail?
                ): Boolean {
                    PluginLog.e(page.pluginId, "渲染进程退出: didCrash=${detail?.didCrash()}")
                    if (view != null) {
                        (view.parent as? android.view.ViewGroup)?.removeView(view)
                        runCatching {
                            view.stopLoading()
                            view.destroy()
                        }
                        onRenderProcessGone(view)
                    }
                    onMainFrameError()
                    return true
                }
            }
        }
    }

    fun webViewThemeRes(dark: Boolean): Int =
        if (dark) R.style.Theme_AiVerse_WebView_Dark else R.style.Theme_AiVerse_WebView

    /** 每个进程只记一次：设备实际使用的 WebView 实现与版本，排查厂商内核白屏时的第一手信息。 */
    private fun logWebViewProvider(pluginId: String) {
        if (providerLogged) return
        providerLogged = true
        val pkg = runCatching { WebView.getCurrentWebViewPackage() }.getOrNull()
        val listener = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
        PluginLog.i(
            pluginId,
            "WebView 实现: ${pkg?.packageName} ${pkg?.versionName}，WebMessageListener=$listener"
        )
    }

    /** 返回 `body/#app` 的子节点数；#app 为 0 说明页面框架没有挂载，-1 表示页面没有 #app 根节点。 */
    private const val MOUNT_CHECK_SCRIPT =
        "(function(){var a=document.getElementById('app');" +
            "return document.body.childElementCount+'/'+(a?a.childElementCount:-1)})()"

    /**
     * 内核级暗色设置（照搬内置浏览器）：借算法调暗开关的值变化触发 WebView 重读偏好；
     * 保持原色不做内核压暗。异常吞掉，不影响登录页加载。
     */
    private fun WebView.applyDarkThemeToSettings() {
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, true)
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, false)
            } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                WebSettingsCompat.setForceDark(settings, WebSettingsCompat.FORCE_DARK_OFF)
            }
        } catch (e: Throwable) {
            FileLogger.w("PluginLoginWebView", "Failed to apply dark theme to WebSettings", e)
        }
    }

    private class PluginPageAssetHandler(private val root: File) : WebViewAssetLoader.PathHandler {
        override fun handle(path: String): WebResourceResponse? {
            val file = File(root, path).canonicalFile
            val prefix = root.path + File.separator
            if (file != root && !file.path.startsWith(prefix)) return null
            if (!file.isFile) return null
            val bytes = cachedBytes(file) ?: return null
            return webResource(mimeOf(path), bytes)
        }

        private fun cachedBytes(file: File): ByteArray? {
            // 键含 canonical path + mtime + size：插件同版本覆盖文件会换键，不会读到旧字节。
            val key = "plugin:${file.path}:${file.lastModified()}:${file.length()}"
            ResourceCache.get(key)?.let { return it }
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
            ResourceCache.put(key, bytes)
            return bytes
        }
    }

    /**
     * 只读映射当前工作区树（`~/workspace/…`、`~/.aiverse/…`）到虚拟域 `/workspace-file/`。
     *
     * 防穿越：拒绝空段 / `.` / `..` / 反斜杠 / 控制字符；包含关系（canonical 前缀 + 符号链接逃逸）
     * 由 [WorkspaceFiles] 实现强制。只提供读；字节走 [ResourceCache]（键含 mtime + size，
     * 工作区文件被覆盖即换键）。
     */
    private class WorkspaceAssetHandler(
        private val workspaceFiles: WorkspaceFiles
    ) : WebViewAssetLoader.PathHandler {
        override fun handle(path: String): WebResourceResponse? {
            if (path.isBlank() || path.contains('\\') || path.any { it.isISOControl() }) return null
            if (path.split('/').any { it.isEmpty() || it == "." || it == ".." }) return null
            val containerPath = path.trim('/').ifEmpty { "~" }
            // 回传的选中文件是宿主绝对路径（已是 copyToLocal 落盘的可信产物，直接用本地 File，
            // 不再走容器映射——远程模式对绝对路径再 copyToLocal 会误当容器路径走 SFTP）；既有图片
            // 引用是 `~/…` 容器路径，仍交 resolveFile 做工作区包含校验。
            val resolved = if (containerPath.startsWith("/")) {
                File(containerPath).takeIf { it.isFile }
            } else {
                workspaceFiles.resolveFile("~/$containerPath")?.takeIf { it.isFile }
            } ?: return null
            val canonical = runCatching { resolved.canonicalFile }.getOrNull() ?: return null
            val bytes = cachedBytes(canonical) ?: return null
            return webResource(mimeOf(path), bytes)
        }

        private fun cachedBytes(file: File): ByteArray? {
            // 键含 canonical path + mtime + size：工作区文件被覆盖会换键，不会读到旧字节。
            val key = "workspace:${file.path}:${file.lastModified()}:${file.length()}"
            ResourceCache.get(key)?.let { return it }
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
            ResourceCache.put(key, bytes)
            return bytes
        }
    }

    private class HostUiAssetHandler(
        private val context: Context,
        private val variables: () -> Map<String, String>
    ) : WebViewAssetLoader.PathHandler {
        override fun handle(path: String): WebResourceResponse? {
            if (path == "theme.css") {
                // 跟随主题动态生成，不进程内缓存，也不让 WebView 复用旧副本。
                val css = PluginThemeTokens.css(variables())
                return WebResourceResponse(
                    "text/css",
                    "utf-8",
                    ByteArrayInputStream(css.toByteArray(Charsets.UTF_8))
                ).apply {
                    setResponseHeaders(mapOf("Cache-Control" to "no-store"))
                }
            }
            // 宿主基础资产（aicode.js / eruda.min.js 等）随 APK 的 assets/plugin-ui 分发；Vue 与组件库不打进 APK。
            if (path.isBlank() || path.startsWith("/") || path.split('/').any { it == ".." || it == "." }) {
                return null
            }
            val bytes = cachedBytes(path) ?: return null
            return webResource(mimeOf(path), bytes)
        }

        private fun cachedBytes(path: String): ByteArray? {
            // 宿主资源随 APK 固定，进程内不会变化，键只用路径。
            val key = "host:$path"
            ResourceCache.get(key)?.let { return it }
            val bytes = runCatching {
                context.assets.open("plugin-ui/$path").use { it.readBytes() }
            }.getOrNull() ?: return null
            ResourceCache.put(key, bytes)
            return bytes
        }
    }

    /**
     * 插件页资源禁用浏览器缓存：APK 更新后 WebView 不能继续用旧版 aicode.js。
     * 内存缓存只省掉重复读盘，不改变这条响应头。
     */
    private fun webResource(mime: String, bytes: ByteArray): WebResourceResponse =
        WebResourceResponse(mime, "utf-8", ByteArrayInputStream(bytes)).apply {
            setResponseHeaders(
                buildMap {
                    put("Cache-Control", "no-store")
                    contentSecurityPolicyForMime(mime)?.let { put("Content-Security-Policy", it) }
                }
            )
        }

    private fun mimeOf(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js", "mjs" -> "application/javascript"
        "json" -> "application/json"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "ttf" -> "font/ttf"
        else -> "application/octet-stream"
    }

    /**
     * 进程内资源缓存，只用于避免每次 shouldInterceptRequest 都读磁盘。
     *
     * LRU 上限约 [MAX_ENTRIES] 项 / [MAX_BYTES] 字节：插件资源键含 mtime 与 size，
     * 宿主资源键只用路径。`theme.css` 是动态生成内容，不经过这里。
     */
    private object ResourceCache {
        private const val MAX_ENTRIES = 64
        private const val MAX_BYTES = 8 * 1024 * 1024

        private class Entry(val bytes: ByteArray)

        private val entries = LinkedHashMap<String, Entry>(16, 0.75f, true)
        private var totalBytes = 0

        @Synchronized
        fun get(key: String): ByteArray? = entries[key]?.bytes

        @Synchronized
        fun put(key: String, bytes: ByteArray) {
            if (bytes.size > MAX_BYTES) return
            entries.remove(key)?.let { totalBytes -= it.bytes.size }
            entries[key] = Entry(bytes)
            totalBytes += bytes.size
            val iterator = entries.entries.iterator()
            while ((entries.size > MAX_ENTRIES || totalBytes > MAX_BYTES) && iterator.hasNext()) {
                val entry = iterator.next()
                totalBytes -= entry.value.bytes.size
                iterator.remove()
            }
        }
    }
}

/** 插件页 HTML 的 CSP：脚本只允许包内与内联，远程脚本、iframe、object 全部阻断。 */
internal const val HTML_CONTENT_SECURITY_POLICY: String =
    "default-src 'self' appassets.androidplatform.net data: blob:; " +
        "script-src 'self' appassets.androidplatform.net 'unsafe-inline' 'unsafe-eval'; " +
        "style-src 'self' appassets.androidplatform.net 'unsafe-inline' https: data:; " +
        "img-src 'self' appassets.androidplatform.net data: blob: https:; " +
        "font-src 'self' appassets.androidplatform.net data: https:; " +
        "media-src 'self' appassets.androidplatform.net data: blob: https:; " +
        "connect-src 'self' appassets.androidplatform.net http: https:; " +
        "frame-src 'none'; " +
        "object-src 'none'; " +
        "base-uri 'none'; " +
        "frame-ancestors 'none'"

/** 只有 HTML 需要 CSP；CSS/JS/图片等子资源不加，避免多余响应头。 */
internal fun contentSecurityPolicyForMime(mime: String): String? =
    if (mime == "text/html") HTML_CONTENT_SECURITY_POLICY else null

/**
 * [PluginWebViewFactory.WorkspaceFiles] 的默认实现：把工作区容器路径映射到宿主本地文件，
 * 并强制结果落在当前工作区根内（canonical 前缀 + 符号链接逃逸校验）。
 *
 * 本地模式（[FileAccessProvider.copyToLocal] 只做路径映射）下严格包含校验；
 * 远程 SSH 模式 `copyToLocal` 会把文件下载到 App cache，落点不在工作区树内，
 * 此时降级为信任后端（返回缓存副本），仍只读，且只能读到工作区树内存在的文件。
 */
internal class PluginWorkspaceFiles(
    private val fileAccess: FileAccessProvider,
    private val homeResolver: PathHomeResolver,
    private val workspacePath: () -> String
) : PluginWebViewFactory.WorkspaceFiles {

    private val rootFile by lazy { runCatching { fileAccess.copyToLocal(workspacePath()) }.getOrNull() }
    private val rootCanonical by lazy { rootFile?.let { runCatching { it.canonicalFile }.getOrNull() } }

    override fun resolveFile(workspacePath: String): File? {
        val root = rootFile ?: return null
        val expanded = homeResolver.expandHome(workspacePath.trim()).ifEmpty { workspacePath() }
        val file = runCatching { fileAccess.copyToLocal(expanded) }.getOrNull() ?: return null
        if (!file.isFile) return null
        val rootCanonical = rootCanonical ?: return null
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return null
        val prefix = rootCanonical.path + File.separator
        if (canonical == rootCanonical || canonical.path.startsWith(prefix)) return canonical
        // 远程模式降级：copyToLocal 的缓存副本不在工作区前缀下，只要后端确认文件存在即可读。
        return if (runCatching { fileAccess.isFile(expanded) }.getOrDefault(false)) file else null
    }
}