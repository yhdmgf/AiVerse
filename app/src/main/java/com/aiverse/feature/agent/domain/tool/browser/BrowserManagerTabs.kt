package com.aiverse.feature.agent.domain.tool.browser

import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.SslErrorHandler
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.ValueCallback
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.aiverse.R
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.agent.domain.model.AgentImage
import com.aiverse.feature.workspace.domain.FileAccessProvider
import com.aiverse.feature.workspace.domain.PathHomeResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.DateFormat
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

// 从 BrowserManager 拆出的扩展函数：WebView 配置、标签页与视图挂载

    internal fun BrowserManager.findTab(tabId: String): BrowserManager.TabHolder? = tabs.firstOrNull { it.id == tabId }

    internal fun BrowserManager.ensureActiveTab(): BrowserManager.TabHolder {
        if (tabs.isEmpty()) {
            return createTabInternal("tab-${tabSeq++}", null)
        }
        return findTab(activeTabId) ?: tabs.first().also { activeTabId = it.id }
    }

    internal fun BrowserManager.resolveTab(tabId: String?): BrowserManager.TabHolder {
        if (tabId.isNullOrBlank()) {
            return ensureActiveTab()
        }
        return findTab(tabId) ?: throw IllegalArgumentException("标签页不存在: $tabId")
    }

    internal fun BrowserManager.configureWebView(wv: WebView, tabId: String) {
        val tabHolderRef = { findTab(tabId) }

        wv.webViewClient = object : WebViewClient() {
            // 页面内点击链接 / JS 跳转时，onPageStarted 在 SSL 握手失败时可能不回调，
            // 这里先记录主框架导航目标，保证证书错误能识别为主框架。
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val tab = tabHolderRef()
                if (tab != null && request?.isForMainFrame == true) {
                    val url = request.url?.toString().orEmpty()
                    if (url.isNotEmpty()) beginNavigation(tab, url)
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val tab = tabHolderRef() ?: return
                cancelPendingSslHandler(tab)
                clearProceededSsl(tab)
                tab.loading = true
                if (!url.isNullOrEmpty()) tab.url = url
                tab.title = ""
                tab.error = null
                tab.errorIsSsl = false
                view?.setBackgroundColor(if (nightMode) BrowserManager.NIGHT_BG_COLOR else Color.WHITE)
                if (view != null && nightMode) applyNightModeTo(view)
                publishState()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val tab = tabHolderRef() ?: return
                tab.loading = false
                if (!url.isNullOrEmpty()) tab.url = url
                if (view != null && nightMode) applyNightModeTo(view)
                if (view != null && tab.devToolsOpen) injectEruda(view, autoShow = false)
                val finish = {
                    tab.loadDeferred?.complete(Result.success(url.orEmpty()))
                    tab.loadDeferred = null
                    publishState()
                }
                if (view == null) {
                    recordVisit(url.orEmpty(), "")
                    finish()
                } else {
                    view.evaluateJavascript("(function(){return document.title})()") { result ->
                        val title = result?.trim()?.trim('"') ?: ""
                        tab.title = title
                        // 页面加载完成即记为一次访问（去重、限条数，见 BrowserDataStore）
                        recordVisit(url.orEmpty(), title)
                        finish()
                    }
                }
            }

            override fun onReceivedError(
                view: WebView?, request: WebResourceRequest?, error: WebResourceError?
            ) {
                val tab = tabHolderRef() ?: return
                if (request?.isForMainFrame == true) {
                    val msg = error?.description?.toString() ?: appContext.getString(R.string.browser_error_unknown)
                    tab.loading = false
                    tab.error = msg
                    tab.errorIsSsl = false
                    tab.loadDeferred?.complete(Result.failure(RuntimeException(msg)))
                    tab.loadDeferred = null
                    publishState()
                }
            }

            // WebView 默认静默取消 SSL 校验失败的请求，既不触发 onReceivedError 也不显示任何内容，
            // 页面直接白屏；这里改为显示具体证书错误，面板可见时弹出警告对话框让用户决定是否继续。
            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                if (handler == null) return
                val tab = tabHolderRef()
                if (tab == null) {
                    handler.cancel()
                    return
                }
                val host = sslHost(error)
                val msg = sslErrorMessage(error)
                if (!isMainFrameSslError(tab, view, error)) {
                    FileLogger.w(BrowserManager.TAG, "子资源 SSL 错误，已阻止: url=${error?.url} primary=${error?.primaryError}")
                    handler.cancel()
                    return
                }
                FileLogger.w(BrowserManager.TAG, "SSL error: url=${error?.url} primary=${error?.primaryError} host=$host msg=$msg")
                if (host.isNotEmpty() && host in sessionAllowedSslHosts) {
                    // 用户已在本会话对该主机选择不再询问，直接放行
                    cancelPendingSslHandler(tab)
                    tab.sslProceeded = true
                    handler.proceed()
                    return
                }
                cancelPendingSslHandler(tab)
                tab.loading = false
                tab.error = msg
                tab.errorIsSsl = true
                tab.loadDeferred?.complete(Result.failure(BrowserSslException(msg)))
                tab.loadDeferred = null
                if (containerView != null) {
                    tab.pendingSslHandler = handler
                    tab.pendingSslWarning = buildSslWarning(error, host, msg)
                } else {
                    handler.cancel()
                }
                publishState()
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (view != null && nightMode && newProgress in 15..30) {
                    applyNightModeTo(view)
                }
            }

            override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                val tab = tabHolderRef() ?: return true
                val level = when (msg.messageLevel()) {
                    ConsoleMessage.MessageLevel.ERROR -> "error"
                    ConsoleMessage.MessageLevel.WARNING -> "warning"
                    ConsoleMessage.MessageLevel.DEBUG -> "debug"
                    else -> "log"
                }
                if (tab.consoleLogs.size >= BrowserManager.MAX_CONSOLE_LOGS) tab.consoleLogs.removeFirst()
                tab.consoleLogs.addLast(BrowserConsoleEntry(level, msg.message(), msg.lineNumber(), msg.sourceId()))
                return true
            }

            override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                val tab = tabHolderRef() ?: return false
                if (result == null) return false
                // 面板可见时弹给用户处理；离屏（AI 后台操作）时直接确认，避免页面阻塞
                if (containerView != null) {
                    holdDialog(tab, "alert", message.orEmpty(), null, result)
                } else {
                    tab.pendingDialog = BrowserDialog("alert", message.orEmpty(), null)
                    tab.pendingDialogResult = null
                    result.confirm()
                }
                return true
            }

            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                val tab = tabHolderRef() ?: return false
                if (result == null) return false
                holdDialog(tab, "confirm", message.orEmpty(), null, result)
                return true
            }

            override fun onJsPrompt(
                view: WebView?, url: String?, message: String?, defaultValue: String?, result: JsPromptResult?
            ): Boolean {
                val tab = tabHolderRef() ?: return false
                if (result == null) return false
                holdDialog(tab, "prompt", message.orEmpty(), defaultValue, result)
                return true
            }

            /**
             * 网页 `input[type=file]`（如 GitHub 的 "Paste, drop, or click to add files" 上传区）点击时回调。
             * 系统默认实现不处理，Android WebView 没有此回调时点击静默无效；这里保存回调、
             * 构造选择 Intent，并通过 UI 层注入的 [fileChooserLauncher] 拉起系统文件/相册选择器。
             */
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: WebChromeClient.FileChooserParams?
            ): Boolean {
                val callback = filePathCallback ?: return false
                val params = fileChooserParams ?: run {
                    callback.onReceiveValue(null)
                    return false
                }
                val intent = try {
                    createFileChooserIntent(params)
                } catch (e: Exception) {
                    FileLogger.e(BrowserManager.TAG, "构造文件选择器 Intent 失败", e)
                    callback.onReceiveValue(null)
                    return false
                }
                // 上一次未决请求若还没回传，先取消，避免旧回调悬挂导致页面 JS 一直等待
                pendingFilePathCallback?.onReceiveValue(null)
                pendingFilePathCallback = callback
                val launcher = fileChooserLauncher
                if (launcher == null) {
                    // 无 UI 挂载（面板离屏 / AI 后台操作）：直接取消，避免页面阻塞，也无法伪装成 App 自身 UI
                    pendingFilePathCallback = null
                    callback.onReceiveValue(null)
                    return false
                }
                launcher(intent)
                return true
            }
        }

        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        // 支持导航/渲染 file:// 本地页面；该默认值随 targetSdk 变化，显式开启避免被静默关闭
        wv.settings.allowFileAccess = true
        wv.settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
        wv.settings.builtInZoomControls = true
        wv.settings.displayZoomControls = false
        wv.settings.loadWithOverviewMode = true
        wv.settings.useWideViewPort = true
        // 混合内容不放行 https 页面加载 http 子资源，避免被 MITM 篡改；allowFileAccess 因浏览器
        // 工具需直接渲染 file:// 本地文件（本地 HTML/Markdown）而保留。
        wv.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        if (defaultSystemUserAgent.isBlank()) {
            defaultSystemUserAgent = wv.settings.userAgentString.orEmpty()
        }
        applyUserAgentTo(wv)
        wv.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        wv.setBackgroundColor(if (nightMode) BrowserManager.NIGHT_BG_COLOR else Color.WHITE)
        applyDarkThemeToSettings(wv)
        wv.addJavascriptInterface(BrowserJsBridge(tabId), "__browserBridge__")

        // 设置 Headless 默认尺寸，保证后台与离屏测试可用
        val density = appContext.resources.displayMetrics.density
        val width = (BrowserManager.HEADLESS_WIDTH_DP * density).toInt()
        val height = (BrowserManager.HEADLESS_HEIGHT_DP * density).toInt()
        wv.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        wv.layout(0, 0, width, height)
    }

    internal fun BrowserManager.holdDialog(tab: BrowserManager.TabHolder, type: String, message: String, defaultValue: String?, result: JsResult) {
        tab.dialogTimeout?.let { mainHandler.removeCallbacks(it) }
        tab.pendingDialog = BrowserDialog(type, message, defaultValue)
        tab.pendingDialogResult = result
        val timeout = Runnable {
            if (tab.pendingDialogResult === result) {
                tab.pendingDialogResult = null
                tab.pendingDialog = null
                result.cancel()
                publishState()
            }
        }
        tab.dialogTimeout = timeout
        mainHandler.postDelayed(timeout, BrowserManager.DIALOG_TIMEOUT_MS)
        publishState()
    }

    /**
     * UI 层在挂载时注入选择器启动器：收到 [Intent] 后交给 ActivityResultLauncher.launch。
     * 由持有 launcher 的 Composable（BrowserScreen）在挂载时设置、卸载时置 null。
     */
    internal fun BrowserManager.setFileChooserLauncher(owner: Any, launcher: (Intent) -> Unit) {
        fileChooserLauncher = launcher
        fileChooserLauncherOwner = owner
    }

    /**
     * UI 层卸载时移除启动器。仅当 [owner] 仍是当前挂载方才真正清空，
     * 避免 NavHost 过渡期间退场页把新页面刚注入的启动器误清掉。
     */
    internal fun BrowserManager.clearFileChooserLauncher(owner: Any) {
        if (fileChooserLauncherOwner !== owner) return
        fileChooserLauncher = null
        fileChooserLauncherOwner = null
        // UI 卸载后若仍有未决请求，取消之，避免页面 JS 永久阻塞
        pendingFilePathCallback?.onReceiveValue(null)
        pendingFilePathCallback = null
    }

    /**
     * UI 层选择文件完成后回传结果（data 为 ActivityResult 携带的 Intent，取消时 data 为 null）。
     * 结果回传给 WebView 的 filePathCallback，网页据此拿到所选 Uri 并上传。
     */
    internal fun BrowserManager.onFileChooserResult(data: Intent?) {
        val callback = pendingFilePathCallback ?: return
        pendingFilePathCallback = null
        callback.onReceiveValue(extractFileUris(data))
    }

    /** 按 input 元素语义构造系统文件选择器 Intent（ACTION_GET_CONTENT，尊重 accept 类型与多选）。 */
    internal fun BrowserManager.createFileChooserIntent(params: WebChromeClient.FileChooserParams): Intent {
        val mimeTypes = resolveMimeTypes(params.acceptTypes)
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            when {
                // 页面未声明 accept（或声明了无法识别的扩展名）：不限类型，显示全部文件
                mimeTypes.isEmpty() -> type = "*/*"
                // 单一类型：直接限定，系统选择器只展示该类型文件
                mimeTypes.size == 1 -> type = mimeTypes[0]
                // 多类型：type 用通配符 + EXTRA_MIME_TYPES 精确过滤，避免只取第一个类型漏掉其它可上传文件
                else -> {
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes.toTypedArray())
                }
            }
        }
        // input[multiple]：允许一次选多个文件，系统选择器返回 ClipData
        if (params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        return intent
    }

    /**
     * 把网页 `accept` 属性中的各项规范化成合法 MIME 类型列表。
     *
     * `WebChromeClient.FileChooserParams.acceptTypes` 是 accept 属性按逗号切分的结果，
     * 可能是 MIME（如 image/ 开头）、文件扩展名（如 .png）或空串。文件扩展名不是合法
     * MIME，直接当作 Intent.type 会导致系统选择器不显示任何文件（或启动失败），
     * 这里统一转成 MIME；无法识别的条目丢弃，保证 Intent 始终携带合法 MIME。
     */
    internal fun BrowserManager.resolveMimeTypes(acceptTypes: Array<String>?): List<String> {
        val normalized = acceptTypes.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { raw ->
                if (raw.contains('/')) {
                    // 已是 MIME（含通配符如 image/*、application/pdf）
                    raw
                } else {
                    // 文件扩展名（如 .png / png）→ MIME；无法识别则丢弃
                    val ext = raw.removePrefix(".").lowercase()
                    if (ext.isEmpty()) null else MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                }
            }
            .distinct()
        // */* 表示不限类型，直接采用并忽略其它细分类型（否则 EXTRA_MIME_TYPES 里混着 */* 无意义）
        if (normalized.any { it == "*/*" }) return listOf("*/*")
        return normalized
    }

    /** 从选择器返回的 Intent 中提取 Uri 数组；取消（data 为 null）时返回 null。 */
    internal fun BrowserManager.extractFileUris(data: Intent?): Array<Uri>? {
        if (data == null) return null
        data.clipData?.let { clip ->
            if (clip.itemCount > 0) {
                return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }.toTypedArray()
            }
        }
        val uri = data.data ?: return null
        return arrayOf(uri)
    }

    internal fun BrowserManager.createTabInternal(id: String, initialUrl: String?): BrowserManager.TabHolder {
        // WebView 依据其上下文主题的 isLightTheme 向网页报告 prefers-color-scheme，必须用专用主题构建；
        // context 基座用 MutableContextWrapper：只有面板可见（用户正在看浏览器）时才挂 Activity context，
        // 让 `<select>` 下拉等依赖 Activity 窗口的能力可用；离屏时退回 Application context，
        // 这样后台页面弹不出原生 UI，无法伪装成 App 自己的弹窗。
        val contextWrapper = MutableContextWrapper(containerView?.context ?: appContext)
        val themedContext = ContextThemeWrapper(contextWrapper, webViewThemeRes(nightMode))
        val wv = WebView(themedContext)
        configureWebView(wv, id)
        val tab = BrowserManager.TabHolder(id = id, webView = wv, themedContext = themedContext, contextWrapper = contextWrapper)
        tabs.add(tab)
        activeTabId = id

        // 若当前前端面板未打开，自动挂到 hiddenHost 激活 Chromium 渲染管线
        if (containerView == null && hiddenHost != null) {
            val density = appContext.resources.displayMetrics.density
            val width = (BrowserManager.HEADLESS_WIDTH_DP * density).toInt().coerceAtLeast(1)
            val height = (BrowserManager.HEADLESS_HEIGHT_DP * density).toInt().coerceAtLeast(1)
            hiddenHost?.addView(wv, ViewGroup.LayoutParams(width, height))
        }

        publishState()
        updateContainerView()
        // 未显式指定初始 url 且配置了主页时自动加载主页（fire-and-forget，不阻塞创建、不抛异常）。
        // 覆盖首次打开、关闭全部标签后的自动重建等所有新建空标签页场景。
        if (initialUrl.isNullOrBlank() && homepage.isNotBlank()) {
            try {
                beginNavigation(tab, homepage)
                tab.webView.loadUrl(homepage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FileLogger.w(BrowserManager.TAG, "加载主页失败: $homepage", e)
            }
        }
        FileLogger.i(BrowserManager.TAG, "Tab created: $id (initialUrl=$initialUrl)")
        return tab
    }

    internal fun BrowserManager.publishState() {
        val active = findTab(activeTabId)
        // 只有面板可见且确实存在未处理的对话框时才交给界面展示；离屏时由 AI 的 dialog action 兜底
        val uiDialog = if (containerView != null && active?.pendingDialogResult != null) active.pendingDialog else null
        val uiSslWarning = if (containerView != null) active?.pendingSslWarning else null
        _state.update {
            it.copy(
                tabs = tabs.map { t -> t.toState() },
                activeTabId = activeTabId,
                attached = containerView != null,
                nightMode = nightMode,
                userAgentPreset = currentUaPreset,
                customUserAgent = currentCustomUa,
                currentUserAgent = resolveCurrentUserAgent(),
                pendingDialog = uiDialog,
                sslWarning = uiSslWarning
            )
        }
    }

    internal fun BrowserManager.resolveCurrentUserAgent(): String {
        return when (currentUaPreset) {
            BrowserUserAgentPreset.DEFAULT -> defaultSystemUserAgent
            BrowserUserAgentPreset.CUSTOM -> currentCustomUa.ifBlank { defaultSystemUserAgent }
            else -> currentUaPreset.userAgentString ?: defaultSystemUserAgent
        }
    }

    internal fun BrowserManager.applyUserAgentTo(wv: WebView) {
        val ua = resolveCurrentUserAgent()
        if (ua.isNotBlank()) {
            wv.settings.userAgentString = ua
        }
    }

    internal suspend fun BrowserManager.setUserAgent(
        preset: BrowserUserAgentPreset,
        customUa: String? = null,
        reloadCurrent: Boolean = true
    ) = withContext(Dispatchers.Main) {
        currentUaPreset = preset
        if (customUa != null) {
            currentCustomUa = customUa.trim()
        }
        prefs.edit()
            .putString("ua_preset", preset.id)
            .putString("custom_ua", currentCustomUa)
            .apply()

        tabs.forEach { tab ->
            applyUserAgentTo(tab.webView)
        }
        publishState()

        if (reloadCurrent) {
            val active = findTab(activeTabId)
            if (active != null && active.url.isNotBlank()) {
                try {
                    beginNavigation(active, active.url)
                    active.webView.reload()
                } catch (e: Throwable) {
                    FileLogger.w(BrowserManager.TAG, "Failed to reload after User-Agent change", e)
                }
            }
        }
    }

    /** App 外观变化时调用，重算并应用到所有标签页。 */
    internal fun BrowserManager.setAppDarkTheme(dark: Boolean) {
        if (appDarkTheme == dark) return
        appDarkTheme = dark
        applyNightMode()
    }

    /** 底栏手动切换；切回与 App 外观一致时自动恢复跟随。 */
    internal fun BrowserManager.toggleNightMode() {
        val next = !nightMode
        nightModeOverride = if (next == appDarkTheme) null else next
        applyNightMode()
    }

    internal fun BrowserManager.applyNightMode() {
        val night = nightMode
        tabs.forEach { tab ->
            // 先更新主题，让随后的 settings 变更触发 WebView 重读 prefers-color-scheme
            tab.themedContext.setTheme(webViewThemeRes(night))
            tab.webView.setBackgroundColor(if (night) BrowserManager.NIGHT_BG_COLOR else Color.WHITE)
            applyDarkThemeToSettings(tab.webView)
            applyNightModeTo(tab.webView)
        }
        publishState()
    }

    /** WebView 主题：isLightTheme 决定网页看到的 prefers-color-scheme（见 values/styles.xml）。 */
    internal fun BrowserManager.webViewThemeRes(night: Boolean): Int =
        if (night) R.style.Theme_AiVerse_WebView_Dark else R.style.Theme_AiVerse_WebView

    /** 注入或移除夜间压暗蒙版。对已支持原生深色的页面（背景为深色）不压暗。 */
    internal fun BrowserManager.applyNightModeTo(wv: WebView) {
        val js = if (nightMode) {
            """
            (function(){
                try {
                    var meta = document.querySelector('meta[name="color-scheme"]');
                    if (!meta) {
                        meta = document.createElement('meta');
                        meta.name = 'color-scheme';
                        meta.content = 'dark';
                        (document.head || document.documentElement).appendChild(meta);
                    } else {
                        meta.content = 'dark';
                    }
                    if (document.documentElement) {
                        document.documentElement.style.colorScheme = 'dark';
                    }
                } catch(e){}

                var bg = '';
                try {
                    var el = document.body || document.documentElement;
                    if (el) bg = window.getComputedStyle(el).backgroundColor;
                } catch(e){}

                function isDark(c) {
                    if (!c || c === 'transparent' || c === 'rgba(0, 0, 0, 0)') return false;
                    var m = c.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/);
                    if (!m) return false;
                    var r = parseInt(m[1]), g = parseInt(m[2]), b = parseInt(m[3]);
                    return (0.299 * r + 0.587 * g + 0.114 * b) < 128;
                }

                var id = '${BrowserManager.NIGHT_STYLE_ID}';
                var styleEl = document.getElementById(id);

                if (isDark(bg)) {
                    if (styleEl && styleEl.parentNode) styleEl.parentNode.removeChild(styleEl);
                    return;
                }

                if (!styleEl) {
                    styleEl = document.createElement('style');
                    styleEl.id = id;
                    styleEl.textContent = ${jsStringLiteral(BrowserManager.NIGHT_CSS)};
                    (document.head || document.documentElement).appendChild(styleEl);
                }
            })()
            """.trimIndent()
        } else {
            """
            (function(){
                var id = '${BrowserManager.NIGHT_STYLE_ID}';
                var el = document.getElementById(id);
                if (el && el.parentNode) el.parentNode.removeChild(el);
                try {
                    var meta = document.querySelector('meta[name="color-scheme"]');
                    if (meta && meta.content === 'dark') meta.content = 'light';
                    if (document.documentElement) document.documentElement.style.colorScheme = '';
                } catch(e){}
            })()
            """.trimIndent()
        }
        wv.evaluateJavascript(js, null)
    }

    internal fun BrowserManager.updateContainerView() {
        val container = containerView
        val active = findTab(activeTabId)

        if (container != null && active != null && active.webView.parent !== container) {
            container.removeAllViews()
            (active.webView.parent as? ViewGroup)?.removeView(active.webView)
            container.addView(
                active.webView,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
        }

        // 离屏的 Tab 一律挂回 hiddenHost：面板未打开时是全部 Tab（含激活 Tab），面板打开时是非激活 Tab。
        // 只有 attached 到窗口的 WebView 才被视为可见，否则页面被判为 hidden、Chromium 不合成，截图会整张空白。
        hiddenHost?.let { host ->
            val density = appContext.resources.displayMetrics.density
            val width = (BrowserManager.HEADLESS_WIDTH_DP * density).toInt().coerceAtLeast(1)
            val height = (BrowserManager.HEADLESS_HEIGHT_DP * density).toInt().coerceAtLeast(1)
            tabs.forEach { t ->
                val offscreen = container == null || t.id != activeTabId
                if (offscreen && t.webView.parent !== host) {
                    (t.webView.parent as? ViewGroup)?.removeView(t.webView)
                    host.addView(t.webView, ViewGroup.LayoutParams(width, height))
                }
            }
        }
    }

    /** 注册 Activity 级的隐藏宿主容器，让离屏 WebView 在后台也能触发 onAttachedToWindow 激活光栅化渲染。 */
    internal fun BrowserManager.attachHiddenHost(host: ViewGroup) {
        hiddenHost = host
        // 面板未打开（离屏）一律用 Application context：WebView 弹不出原生 UI（如下拉列表、对话框），
        // 后台页面就无法把弹窗伪装成 App 自己的界面
        tabs.forEach { it.contextWrapper.baseContext = appContext }
        val density = appContext.resources.displayMetrics.density
        val width = (BrowserManager.HEADLESS_WIDTH_DP * density).toInt().coerceAtLeast(1)
        val height = (BrowserManager.HEADLESS_HEIGHT_DP * density).toInt().coerceAtLeast(1)
        tabs.forEach { tab ->
            if (tab.webView.parent == null) {
                host.addView(tab.webView, ViewGroup.LayoutParams(width, height))
            }
        }
    }

    internal fun BrowserManager.detachHiddenHost() {
        hiddenHost?.removeAllViews()
        hiddenHost = null
        tabs.forEach { it.contextWrapper.baseContext = appContext }
    }

    /**
     * 登记 Compose 侧的挂载容器，并把激活 Tab 的 WebView 移入其中。
     *
     * 容器由 [com.aiverse.feature.browser.presentation.BrowserScreen] 每个页面实例各自 remember：
     * NavHost 过渡期间新旧页面会短暂共存，若共用同一个 FrameLayout，后创建的 AndroidView
     * 会拿到仍挂在旧节点上的容器，`AndroidViewHolder` 构造时 `addView` 抛
     * 「The specified child already has a parent」。各持一份即可彻底避免。
     */
    internal fun BrowserManager.attachContainerView(container: FrameLayout) {
        containerView = container
        // 面板可见时才挂 Activity context，`<select>` 下拉等依赖 Activity 窗口的能力才能生效
        tabs.forEach { it.contextWrapper.baseContext = container.context }
        ensureActiveTab()
        updateContainerView()
        publishState()
    }

    /**
     * 页面退出时解除容器挂载。
     *
     * 仅当该容器仍是当前挂载点时才真正卸载并回退到 hiddenHost，避免过渡期间退场页
     * 把新页面正在使用的容器误清空。
     */
    internal fun BrowserManager.detachContainerView(container: FrameLayout) {
        container.removeAllViews()
        if (containerView !== container) return

        containerView = null
        // 面板已关闭，WebView 退回 Application context，避免离屏页面弹出原生 UI
        tabs.forEach {
            it.contextWrapper.baseContext = appContext
            cancelPendingSslHandler(it)
            clearProceededSsl(it)
        }
        publishState()

        // 前端面板关闭后，把当前激活 Tab 移回 hiddenHost 保持渲染管线激活
        hiddenHost?.let { host ->
            val density = appContext.resources.displayMetrics.density
            val width = (BrowserManager.HEADLESS_WIDTH_DP * density).toInt().coerceAtLeast(1)
            val height = (BrowserManager.HEADLESS_HEIGHT_DP * density).toInt().coerceAtLeast(1)
            findTab(activeTabId)?.let { active ->
                if (active.webView.parent !== host) {
                    (active.webView.parent as? ViewGroup)?.removeView(active.webView)
                    host.addView(active.webView, ViewGroup.LayoutParams(width, height))
                }
            }
        }
    }

    internal fun BrowserManager.destroy() {
        sessionAllowedSslHosts.clear()
        tabs.forEach { tab ->
            cancelPendingSslHandler(tab)
            clearProceededSsl(tab)
            tab.webView.apply {
                stopLoading()
                removeJavascriptInterface("__browserBridge__")
                destroy()
            }
            tab.loadDeferred?.cancel()
            tab.pendingJsCalls.values.forEach { it.cancel() }
            tab.dialogTimeout?.let { mainHandler.removeCallbacks(it) }
            tab.pendingDialogResult?.cancel()
            tab.consoleLogs.clear()
        }
        tabs.clear()
        containerView?.removeAllViews()
        containerView = null
        // 清理未决的文件选择回调，避免页面 JS 永久阻塞
        pendingFilePathCallback?.onReceiveValue(null)
        pendingFilePathCallback = null
        fileChooserLauncher = null
        publishState()
    }

    internal fun BrowserManager.isVisible(tabId: String? = null): Boolean {
        val tab = findTab(tabId ?: activeTabId) ?: return false
        val wv = tab.webView
        return wv.parent != null && wv.width > 0 && wv.height > 0
    }

    internal suspend fun BrowserManager.newTab(url: String? = null): String = withContext(Dispatchers.Main) {
        if (tabs.size >= BrowserManager.MAX_TABS) {
            throw IllegalStateException("已达到最大标签页数量限制 (${BrowserManager.MAX_TABS})")
        }
        val id = "tab-${tabSeq++}"
        val tab = createTabInternal(id, url)
        // 显式指定的 url 正常导航；未指定时由 createTabInternal 处理主页/空白页
        if (!url.isNullOrBlank()) {
            navigate(url, id)
        }
        id
    }

    internal suspend fun BrowserManager.closeTab(tabId: String): Boolean = withContext(Dispatchers.Main) {
        val tab = findTab(tabId) ?: return@withContext false
        val index = tabs.indexOf(tab)
        cancelPendingSslHandler(tab)
        clearProceededSsl(tab)
        tab.webView.apply {
            stopLoading()
            removeJavascriptInterface("__browserBridge__")
            destroy()
        }
        tab.loadDeferred?.cancel()
        tab.pendingJsCalls.values.forEach { it.cancel() }
        tab.dialogTimeout?.let { mainHandler.removeCallbacks(it) }
        tab.pendingDialogResult?.cancel()
        tab.consoleLogs.clear()
        tabs.remove(tab)

        if (tabs.isEmpty()) {
            // 所有标签都被关闭，自动重置为一个新的空白标签页
            createTabInternal("tab-${tabSeq++}", null)
        } else if (activeTabId == tabId) {
            val newIndex = (index - 1).coerceAtLeast(0)
            activeTabId = tabs[newIndex].id
        }

        updateContainerView()
        publishState()
        true
    }

    internal suspend fun BrowserManager.selectTab(tabId: String): Boolean = withContext(Dispatchers.Main) {
        if (findTab(tabId) == null) return@withContext false
        activeTabId = tabId
        updateContainerView()
        publishState()
        true
    }

    internal fun BrowserManager.listTabs(): List<BrowserTabState> = _state.value.tabs

    internal suspend fun BrowserManager.getActiveTabId(): String = withContext(Dispatchers.Main) {
        ensureActiveTab()
        activeTabId
    }

    internal suspend fun BrowserManager.navigate(url: String, tabId: String? = null): String {
        val target = url.trim()
        val resolved: String? = when {
            target.startsWith("http://") || target.startsWith("https://") -> target
            // 本地文件：file:// 或裸容器路径，映射为宿主真实文件后再交给 WebView
            isLocalPathInput(target) -> withContext(Dispatchers.IO) { resolveLocalFileUrl(target) }
            // 无协议头的裸域名：先试 https，SSL/连接失败再回退 http
            looksLikeHost(target) -> null
            // 其余视为搜索关键词，交给内置搜索引擎
            else -> BrowserManager.SEARCH_ENGINE_URL + Uri.encode(target)
        }
        return withContext(Dispatchers.Main) {
            val tab = resolveTab(tabId)
            if (resolved != null) {
                loadInto(tab, resolved)
            } else {
                // 无协议头：优先 https，SSL/连接失败再回退 http（部分站点未配置 SSL）
                // 无协议头：优先 https，连接失败再回退 http（部分站点未配置 SSL）；
                // 证书错误不降级到明文 http，由证书警告弹窗处理。
                try {
                    loadInto(tab, "https://$target")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: BrowserSslException) {
                    throw e
                } catch (e: Exception) {
                    loadInto(tab, "http://$target")
                }
            }
        }
    }

    /**
     * 判断无协议头输入是否为裸主机（→ 当网址处理），否则视为搜索关键词。
     * 含空白一律当搜索词；IPv6 字面量（方括号包裹或含多个冒号）、主机部分含 `.` 或为 `localhost` 时当主机。
     */
    internal fun BrowserManager.looksLikeHost(target: String): Boolean {
        if (target.any { it.isWhitespace() }) return false
        // IPv6 字面量：带方括号，或主机部分含多个冒号（如 ::1、fe80::1）
        if (target.startsWith("[")) return true
        val hostPort = target.substringBefore('/')
        if (hostPort.count { it == ':' } >= 2) return true
        val host = hostPort.substringBefore('?').substringBefore('#').substringBefore(':')
        return host == "localhost" || host.contains('.')
    }

    /** 输入是否为本地文件路径：`file://`，或以 `/`、`~`、`./`、`../` 开头的裸路径。 */
    internal fun BrowserManager.isLocalPathInput(input: String): Boolean =
        input.startsWith("file://") ||
            input.startsWith("/") ||
            input.startsWith("~") ||
            input.startsWith("./") ||
            input.startsWith("../")

    /**
     * 把本地文件输入解析为 WebView 可加载的 `file://` URL。
     *
     * WebView 跑在 App 宿主进程，只能读设备真实文件系统，看不到容器的 PRoot 视图。因此这里先按宿主真实路径
     * 查找（如 `/storage/emulated/0/...`），命中即用；否则经 [FileAccessProvider] 把容器路径（`~/workspace/...`、
     * `/etc/...`）映射为宿主真实文件——本地模式直接落到真实文件（相对子资源可正常加载），远程模式下载到临时文件
     * （仅页面本身可加载，相对子资源会失效）。解析失败时回退为原路径的 `file://`，交由 WebView 报错。
     */
    internal fun BrowserManager.resolveLocalFileUrl(input: String): String {
        val rawPath = if (input.startsWith("file://")) Uri.decode(input.removePrefix("file://")) else input
        if (rawPath.isBlank()) return input
        val expanded = pathHomeResolver.expandHome(rawPath)
        if (expanded.startsWith("/")) {
            val direct = File(expanded)
            if (direct.exists()) return Uri.fromFile(direct).toString()
        }
        val host = try {
            fileAccess.copyToLocal(rawPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FileLogger.w(BrowserManager.TAG, "本地文件路径解析失败，按原路径加载: $rawPath", e)
            return Uri.fromFile(File(expanded)).toString()
        }
        return Uri.fromFile(host).toString()
    }

    internal suspend fun BrowserManager.loadInto(tab: BrowserManager.TabHolder, finalUrl: String): String {
        beginNavigation(tab, finalUrl)
        val deferred = CompletableDeferred<Result<String>>()
        tab.loadDeferred = deferred
        tab.webView.loadUrl(finalUrl)
        return withTimeout(BrowserManager.NAVIGATE_TIMEOUT_MS) { deferred.await() }.getOrThrow()
    }


internal fun cancelPendingSslHandler(tab: BrowserManager.TabHolder) {
    tab.pendingSslHandler?.let { runCatching { it.cancel() } }
    tab.pendingSslHandler = null
    tab.pendingSslWarning = null
}

/** 证书校验失败：与普通网络错误区分，便于上层不做 http 降级重试。 */
internal class BrowserSslException(message: String) : RuntimeException(message)

/** 导航发起前主动重置主框架导航状态（SSL 握手失败时 onPageStarted 可能不会回调）。 */
internal fun BrowserManager.beginNavigation(tab: BrowserManager.TabHolder, url: String) {
    cancelPendingSslHandler(tab)
    clearProceededSsl(tab)
    tab.loading = true
    if (url.isNotEmpty()) tab.url = url
    tab.title = ""
    tab.error = null
    tab.errorIsSsl = false
    publishState()
}

private fun sslHost(error: SslError?): String {
    val raw = error?.url.orEmpty()
    if (raw.isEmpty()) return ""
    return Uri.parse(raw).host?.takeIf { it.isNotEmpty() } ?: raw
}

/**
 * onReceivedSslError 对子资源（如 favicon）也会回调，但 SslError 不带 isForMainFrame。
 * 主框架导航证书失败时 WebView.url 就是失败的 URL（即使首次导航尚未提交），
 * 子资源失败时 WebView.url 仍是当前页面地址；据此区分，避免把子资源错误当主框架处理。
 * 其余视为子资源证书错误，静默阻止，避免在页面已加载完成后再次弹窗或卡住 loading 状态。
 */
private fun isMainFrameSslError(tab: BrowserManager.TabHolder, view: WebView?, error: SslError?): Boolean {
    if (!tab.loading) return false
    if (tab.pendingSslHandler != null) return false
    val failingUrl = error?.url ?: return false
    val topUrl = view?.url?.takeIf { it.isNotBlank() } ?: return false
    return samePageUrl(failingUrl, topUrl)
}

private fun samePageUrl(a: String, b: String): Boolean {
    if (a.equals(b, ignoreCase = true)) return true
    // 兼容尾斜杠差异（如 https://host:port 与 https://host:port/）
    return a.trimEnd('/').equals(b.trimEnd('/'), ignoreCase = true)
}

private fun BrowserManager.buildSslWarning(
    error: SslError?,
    host: String,
    reason: String
): BrowserSslWarning {
    val cert = error?.certificate
    val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)
    return BrowserSslWarning(
        host = host,
        reason = reason,
        issuedTo = cert?.issuedTo?.cName.orEmpty(),
        issuedBy = cert?.issuedBy?.cName.orEmpty(),
        validFrom = cert?.validNotBeforeDate?.let { dateFormat.format(it) }.orEmpty(),
        validTo = cert?.validNotAfterDate?.let { dateFormat.format(it) }.orEmpty()
    )
}

/**
 * Chromium 会按 host 记住 `proceed()` 的放行决定，后续同 host 导航不再回调 onReceivedSslError；
 * 离开当前页面时清除这份记录，让下一次导航重新校验证书。
 */
internal fun clearProceededSsl(tab: BrowserManager.TabHolder) {
    if (!tab.sslProceeded) return
    tab.sslProceeded = false
    runCatching { tab.webView.clearSslPreferences() }
}

private fun BrowserManager.sslErrorMessage(error: SslError?): String {
    val reasonRes = when (error?.primaryError) {
        SslError.SSL_EXPIRED -> R.string.browser_ssl_error_expired
        SslError.SSL_NOTYETVALID -> R.string.browser_ssl_error_not_yet_valid
        SslError.SSL_IDMISMATCH -> R.string.browser_ssl_error_id_mismatch
        SslError.SSL_UNTRUSTED -> R.string.browser_ssl_error_untrusted
        SslError.SSL_DATE_INVALID -> R.string.browser_ssl_error_date_invalid
        else -> R.string.browser_ssl_error_invalid
    }
    return appContext.getString(reasonRes)
}

internal suspend fun BrowserManager.proceedSslErrorInternal(tabId: String?, rememberHost: Boolean): Boolean =
    withContext(Dispatchers.Main) {
        val tab = findTab(tabId ?: activeTabId) ?: return@withContext false
        val handler = tab.pendingSslHandler ?: return@withContext false
        // 面板不可见时不允许继续，避免离屏页面在无人确认的情况下绕过证书校验
        if (containerView == null) return@withContext false
        if (rememberHost) {
            tab.pendingSslWarning?.host?.takeIf { it.isNotEmpty() }?.let { sessionAllowedSslHosts.add(it) }
        }
        tab.pendingSslHandler = null
        tab.pendingSslWarning = null
        tab.sslProceeded = true
        tab.error = null
        tab.errorIsSsl = false
        tab.loading = true
        try {
            handler.proceed()
        } catch (e: Exception) {
            FileLogger.w(BrowserManager.TAG, "SSL proceed failed", e)
            tab.loading = false
            publishState()
            return@withContext false
        }
        publishState()
        true
    }

internal suspend fun BrowserManager.cancelSslErrorInternal(tabId: String?): Boolean =
    withContext(Dispatchers.Main) {
        val tab = findTab(tabId ?: activeTabId) ?: return@withContext false
        if (tab.pendingSslHandler == null) return@withContext false
        cancelPendingSslHandler(tab)
        publishState()
        true
    }
