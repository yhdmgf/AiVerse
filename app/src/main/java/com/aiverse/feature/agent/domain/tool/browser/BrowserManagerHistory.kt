package com.aiverse.feature.agent.domain.tool.browser

import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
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
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

// 从 BrowserManager 拆出的扩展函数：书签、历史、导航与缓存

    /** 记录一次访问：页面加载完成时调用，去重、限条数，见 [BrowserDataStore]。 */
    internal fun BrowserManager.recordVisit(url: String, title: String) {
        if (url.isBlank()) return
        dataStore.recordHistory(url, title)
    }

    internal fun BrowserManager.listBookmarks(): List<BrowserBookmark> = dataStore.listBookmarks()

    internal fun BrowserManager.addBookmark(url: String, title: String): Boolean = dataStore.addBookmark(url, title)

    internal fun BrowserManager.removeBookmark(url: String): Boolean = dataStore.removeBookmark(url)

    internal fun BrowserManager.isBookmarked(url: String): Boolean = dataStore.isBookmarked(url)

    internal fun BrowserManager.getHistory(): List<BrowserHistoryEntry> = dataStore.getHistory()

    internal fun BrowserManager.clearHistory() = dataStore.clearHistory()

    internal fun BrowserManager.setHomepage(url: String) = dataStore.setHomepage(url)

    internal fun BrowserManager.clearHomepage() = dataStore.clearHomepage()

    internal suspend fun BrowserManager.getViewportInfo(tabId: String? = null): String = withContext(Dispatchers.Main) {
        val tab = resolveTab(tabId)
        val js = "(function(){return JSON.stringify({w:window.innerWidth,h:window.innerHeight,dpr:window.devicePixelRatio||1,scrollY:window.scrollY||0,scrollHeight:document.body?document.body.scrollHeight:0})})()"
        unescapeJsString(tab.webView.evaluateJavascriptSync(js))
    }

    internal suspend fun BrowserManager.goBack(tabId: String? = null): Boolean =
        navigateHistory(tabId, { it.canGoBack() }, { it.goBack() }, step = -1)

    internal suspend fun BrowserManager.goForward(tabId: String? = null): Boolean =
        navigateHistory(tabId, { it.canGoForward() }, { it.goForward() }, step = 1)

    internal suspend fun BrowserManager.navigateHistory(
        tabId: String?,
        canGo: (WebView) -> Boolean,
        action: (WebView) -> Unit,
        step: Int
    ): Boolean = withContext(Dispatchers.Main) {
        val tab = resolveTab(tabId)
        val wv = tab.webView
        if (!canGo(wv)) return@withContext false
        val before = wv.url.orEmpty()
        val targetUrl = historyTargetUrl(wv, step).orEmpty().ifEmpty { tab.url.ifEmpty { before } }
        beginNavigation(tab, targetUrl)
        val deferred = CompletableDeferred<Result<String>>()
        tab.loadDeferred = deferred
        action(wv)

        val urlDeadline = System.currentTimeMillis() + BrowserManager.GO_URL_TIMEOUT_MS
        var after = before
        while (after == before && System.currentTimeMillis() < urlDeadline) {
            delay(BrowserManager.GO_POLL_MS)
            after = wv.url.orEmpty()
        }
        if (after == before) {
            val href = currentHref(tab)
            if (href.isNotEmpty() && href != before) after = href
        }
        if (after == before) {
            if (tab.loadDeferred === deferred) tab.loadDeferred = null
            return@withContext false
        }
        if (tab.loading) {
            try {
                withTimeout(BrowserManager.GO_LOAD_TIMEOUT_MS) { deferred.await() }
            } catch (e: Exception) {
                // 同文档导航不会触发 onPageFinished，超时后直接继续
            }
        }
        if (tab.loadDeferred === deferred) tab.loadDeferred = null
        syncTitle(tab)
        true
    }

    private fun historyTargetUrl(wv: WebView, step: Int): String? {
        val list = wv.copyBackForwardList() ?: return null
        val index = list.currentIndex + step
        if (index < 0 || index >= list.size) return null
        return list.getItemAtIndex(index)?.url?.takeIf { it.isNotBlank() }
    }

    internal suspend fun BrowserManager.currentHref(tab: BrowserManager.TabHolder): String {
        return unescapeJsString(tab.webView.evaluateJavascriptSync("(function(){return location.href})()"))
    }

    internal suspend fun BrowserManager.syncTitle(tab: BrowserManager.TabHolder) {
        val raw = tab.webView.evaluateJavascriptSync("(function(){return document.title})()")
        val title = raw?.trim()?.trim('"') ?: ""
        tab.title = title
        publishState()
    }

    internal suspend fun BrowserManager.reload(tabId: String? = null): String = withContext(Dispatchers.Main) {
        val tab = resolveTab(tabId)
        val deferred = CompletableDeferred<Result<String>>()
        tab.loadDeferred = deferred
        beginNavigation(tab, tab.url)
        tab.webView.reload()
        withTimeout(BrowserManager.NAVIGATE_TIMEOUT_MS) { deferred.await() }.getOrThrow()
    }

    /**
     * 清除浏览器缓存：HTTP 缓存、Cookie（含会话 Cookie）与网站数据（WebStorage，如
     * LocalStorage / IndexDB 等），并在清完后刷新当前激活页让改动立即生效。
     *
     * WebView 相关操作必须在主线程执行，因此整体切到 [Dispatchers.Main]。每一步都用
     * [runCatching] 包裹，单步失败仅记录日志而不中断后续清理，也不向外抛异常；
     * 清理成功后通过 [publishState] 通知界面刷新。
     */
    internal suspend fun BrowserManager.clearBrowserCache(): Boolean = withContext(Dispatchers.Main) {
        var ok = true

        // ① 清各标签页 WebView 的 HTTP 缓存
        tabs.forEach { holder ->
            runCatching { holder.webView.clearCache(true) }
                .onFailure { e ->
                    ok = false
                    FileLogger.w(BrowserManager.TAG, "清除 WebView HTTP 缓存失败", e)
                }
        }

        // ② 清除 Cookie（含会话 Cookie）并落盘
        runCatching {
            CookieManager.getInstance().apply {
                removeAllCookies(null)
                removeSessionCookies(null)
                flush()
            }
        }.onFailure { e ->
            ok = false
            FileLogger.w(BrowserManager.TAG, "清除 Cookie 失败", e)
        }

        // ③ 清除网站数据（WebStorage）
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }.onFailure { e ->
            ok = false
            FileLogger.w(BrowserManager.TAG, "清除网站数据（WebStorage）失败", e)
        }

        // ④ 刷新当前激活页，让清理立即生效（失败不阻塞结果）
        runCatching {
            findTab(activeTabId)?.let { tab ->
                if (tab.url.isNotBlank()) {
                    beginNavigation(tab, tab.url)
                    tab.webView.reload()
                }
            }
        }.onFailure { e ->
            FileLogger.w(BrowserManager.TAG, "清缓存后刷新当前页失败", e)
        }

        publishState()
        ok
    }

    internal fun BrowserManager.getUrl(tabId: String? = null): String = findTab(tabId ?: activeTabId)?.url ?: _state.value.url

    internal fun BrowserManager.getTitle(tabId: String? = null): String = findTab(tabId ?: activeTabId)?.title ?: _state.value.title

    internal fun BrowserManager.parseEvalResult(raw: String?): JsonElement {
        if (raw.isNullOrBlank()) return JsonNull
        return try {
            val element = Json.parseToJsonElement(raw)
            if (element is JsonPrimitive && element.isString) {
                try { Json.parseToJsonElement(element.content) } catch (e: Exception) { element }
            } else {
                element
            }
        } catch (e: Exception) {
            JsonPrimitive(raw)
        }
    }

    /**
     * 判断脚本是否为单个表达式（可直接 `return (script)` 取值）。
     * 仅看顶层（括号/花括号深度 0）是否出现 `;` 或换行——IIFE 内部语句的 `;` 不受影响。
     */
    internal fun BrowserManager.isExpressionScript(script: String): Boolean {
        val s = script.trimEnd().removeSuffix(";").trimEnd()
        if (s.isEmpty()) return false
        val statementStarts = listOf(
            "return", "var", "let", "const", "if", "for", "while", "function",
            "switch", "throw", "try", "do", "class", "import", "export"
        )
        if (statementStarts.any { s == it || s.startsWith("$it ") || s.startsWith("$it(") || s.startsWith("$it{") }) return false
        var depth = 0
        var quote: Char? = null
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                quote != null -> {
                    if (c == '\\') i++ else if (c == quote) quote = null
                }
                c == '\'' || c == '"' || c == '`' -> quote = c
                c == '(' || c == '[' || c == '{' -> depth++
                c == ')' || c == ']' || c == '}' -> depth--
                c == ';' && depth == 0 -> return false
                c == '\n' && depth == 0 -> return false
            }
            i++
        }
        return true
    }

    internal fun BrowserManager.jsStringLiteral(s: String): String {
        val sb = StringBuilder("'")
        for (c in s) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '\'' -> sb.append("\\'")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(c)
            }
        }
        sb.append("'")
        return sb.toString()
    }

    internal fun BrowserManager.unescapeJsString(s: String?): String {
        if (s.isNullOrBlank()) return ""
        var result = s.trim()
        if (result.startsWith("\"") && result.endsWith("\"")) {
            result = result.substring(1, result.length - 1)
        }
        return result
            .replace("\\n", "\n").replace("\\r", "\r").replace("\\t", "\t")
            .replace("\\\"", "\"").replace("\\'", "'").replace("\\\\", "\\")
    }
