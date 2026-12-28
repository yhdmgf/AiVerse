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
import android.webkit.SslErrorHandler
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

enum class BrowserUserAgentPreset(
    val id: String,
    val titleRes: Int,
    val descRes: Int,
    val userAgentString: String?
) {
    DEFAULT(
        id = "default",
        titleRes = R.string.browser_ua_default,
        descRes = R.string.browser_ua_default_desc,
        userAgentString = null
    ),
    ANDROID_PHONE(
        id = "android_phone",
        titleRes = R.string.browser_ua_android_phone,
        descRes = R.string.browser_ua_android_phone_desc,
        userAgentString = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
    ),
    ANDROID_TABLET(
        id = "android_tablet",
        titleRes = R.string.browser_ua_android_tablet,
        descRes = R.string.browser_ua_android_tablet_desc,
        userAgentString = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
    ),
    DESKTOP_PC(
        id = "desktop_pc",
        titleRes = R.string.browser_ua_desktop_pc,
        descRes = R.string.browser_ua_desktop_pc_desc,
        userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
    ),
    IPHONE(
        id = "iphone",
        titleRes = R.string.browser_ua_iphone,
        descRes = R.string.browser_ua_iphone_desc,
        userAgentString = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1"
    ),
    IPAD(
        id = "ipad",
        titleRes = R.string.browser_ua_ipad,
        descRes = R.string.browser_ua_ipad_desc,
        userAgentString = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15"
    ),
    CUSTOM(
        id = "custom",
        titleRes = R.string.browser_ua_custom,
        descRes = R.string.browser_ua_custom_desc,
        userAgentString = null
    );

    companion object {
        fun fromId(id: String?): BrowserUserAgentPreset =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

data class BrowserTabState(
    val id: String,
    val url: String = "",
    val title: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val errorIsSsl: Boolean = false,
    val devToolsOpen: Boolean = false
)

data class BrowserState(
    val tabs: List<BrowserTabState> = emptyList(),
    val activeTabId: String = "",
    val attached: Boolean = false,
    val nightMode: Boolean = false,
    val userAgentPreset: BrowserUserAgentPreset = BrowserUserAgentPreset.DEFAULT,
    val customUserAgent: String = "",
    val currentUserAgent: String = "",
    /** 面板可见时等待用户处理的网页对话框（alert/confirm/prompt）。 */
    val pendingDialog: BrowserDialog? = null,
    /** 面板可见时等待用户确认的 SSL 证书警告。 */
    val sslWarning: BrowserSslWarning? = null
) {
    val activeTab: BrowserTabState? get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    val url: String get() = activeTab?.url.orEmpty()
    val title: String get() = activeTab?.title.orEmpty()
    val loading: Boolean get() = activeTab?.loading == true
    val error: String? get() = activeTab?.error
    val devToolsOpen: Boolean get() = activeTab?.devToolsOpen == true
}

data class BrowserDialog(
    val type: String,
    val message: String,
    val defaultValue: String?
)

/** 等待用户确认的 SSL 证书警告。 */
data class BrowserSslWarning(
    val host: String,
    val reason: String,
    val issuedTo: String = "",
    val issuedBy: String = "",
    val validFrom: String = "",
    val validTo: String = ""
)

data class BrowserConsoleEntry(
    val level: String,
    val message: String,
    val line: Int,
    val source: String
)

/** 浏览器截图保存结果：容器路径 + 宿主真实文件（供 UI 分享）。 */
data class BrowserScreenshotResult(
    val containerPath: String,
    val localFile: File?
)

@Singleton
class BrowserManager @Inject constructor(
    @param:ApplicationContext internal val appContext: Context,
    internal val fileAccess: FileAccessProvider,
    internal val pathHomeResolver: PathHomeResolver,
    internal val dataStore: BrowserDataStore
) {

    /**
     * 保留为成员函数，实现位于 BrowserManagerDomActions.kt。
     * 成员函数可被测试替身拦截；若直接改成扩展函数，MockK 无法 stub 会直接执行真实实现。
     */
    suspend fun evaluateJavaScript(script: String, tabId: String? = null): String? =
        evaluateJavaScriptImpl(script, tabId)

    /** 用户确认忽略当前标签页的 SSL 证书错误并继续加载；rememberHost 为 true 时本次会话内不再询问该主机。 */
    suspend fun proceedSslError(tabId: String? = null, rememberHost: Boolean = false): Boolean =
        proceedSslErrorInternal(tabId, rememberHost)

    /** 用户取消 SSL 证书警告，阻止本次加载。 */
    suspend fun cancelSslError(tabId: String? = null): Boolean =
        cancelSslErrorInternal(tabId)

    companion object {
        internal const val TAG = "BrowserManager"
        internal const val NAVIGATE_TIMEOUT_MS = 30_000L
        internal const val EVAL_TIMEOUT_MS = 30_000L
        internal const val WAIT_POLL_INTERVAL_MS = 500L
        internal const val SCREENSHOT_QUALITY = 80
        internal const val SCREENSHOT_LOAD_TIMEOUT_MS = 10_000L
        internal const val SCREENSHOT_SETTLE_MS = 250L
        internal const val MAX_CONTENT_CHARS = 100_000
        internal const val MAX_BACKBONE_NODES = 600
        internal const val DOM_STABLE_QUIET_MS = 500L
        internal const val DOM_STABLE_POLL_MS = 200L
        internal const val GO_URL_TIMEOUT_MS = 3_000L
        internal const val GO_POLL_MS = 100L
        internal const val GO_LOAD_TIMEOUT_MS = 10_000L
        internal const val HEADLESS_WIDTH_DP = 412
        internal const val HEADLESS_HEIGHT_DP = 915
        internal const val MAX_CONSOLE_LOGS = 200
        internal const val DIALOG_TIMEOUT_MS = 30_000L
        /** 标签页上限：每 tab 一个 WebView，放宽到 20 需防 OOM，勿再调高。 */
        const val MAX_TABS = 20

        /** 截图落盘目录（容器路径，与 Agent 工具的 browser screenshot 一致）。 */
        internal const val SCREENSHOT_DIR = "~/workspace/.aiverse/browser-screenshots"

        /** 地址栏输入不像网址时，作为关键词交给该搜索引擎（Bing）。 */
        internal const val SEARCH_ENGINE_URL = "https://www.bing.com/search?q="

        internal const val NIGHT_STYLE_ID = "__bicode_night_css__"
        internal val NIGHT_BG_COLOR = 0xFF121212.toInt()

        /** 夜间压暗样式：页面顶层盖一层半透明黑色蒙版，保留原色、只降低亮度（不改色相、不影响 fixed 布局）。 */
        internal const val NIGHT_CSS =
            "html::after{content:'';position:fixed;top:0;left:0;right:0;bottom:0;" +
                "pointer-events:none;z-index:2147483647;background:rgba(0,0,0,0.2)}"
    }

    internal class TabHolder(
        val id: String,
        val webView: WebView,
        val themedContext: ContextThemeWrapper,
        /** WebView context 的基座：有 Activity 时切为 Activity context，
         *  `<select>` 下拉、JS 对话框等依赖 Activity 窗口的能力才不会失效。 */
        val contextWrapper: MutableContextWrapper,
        var url: String = "",
        var title: String = "",
        var loading: Boolean = false,
        var error: String? = null,
        var errorIsSsl: Boolean = false,
        var devToolsOpen: Boolean = false,
        val consoleLogs: ArrayDeque<BrowserConsoleEntry> = ArrayDeque(),
        var pendingDialog: BrowserDialog? = null,
        var pendingDialogResult: JsResult? = null,
        var dialogTimeout: Runnable? = null,
        val pendingJsCalls: ConcurrentHashMap<String, CompletableDeferred<String>> = ConcurrentHashMap(),
        var loadDeferred: CompletableDeferred<Result<String>>? = null,
        /** 面板可见时挂起的 SSL 错误处理器，等待用户选择继续访问或取消。 */
        var pendingSslHandler: SslErrorHandler? = null,
        /** 与 pendingSslHandler 对应的警告信息，供对话框展示。 */
        var pendingSslWarning: BrowserSslWarning? = null,
        /** 当前页面曾由用户放行过证书错误，需在离开时清除 WebView 的按 host 放行记录。 */
        var sslProceeded: Boolean = false
    ) {
        fun toState(): BrowserTabState = BrowserTabState(
            id = id,
            url = url,
            title = title,
            loading = loading,
            error = error,
            errorIsSsl = errorIsSsl,
            devToolsOpen = devToolsOpen
        )
    }

    internal val mainHandler = Handler(Looper.getMainLooper())
    internal val tabs = mutableListOf<TabHolder>()
    /** 本次浏览会话中用户勾选「不再询问」而直接放行的 SSL 主机。 */
    internal val sessionAllowedSslHosts = mutableSetOf<String>()
    internal var activeTabId: String = ""
    internal var tabSeq = 1
    internal var containerView: FrameLayout? = null
    internal var hiddenHost: ViewGroup? = null

    /** 当前等待用户选择文件的回调（onShowFileChooser 传入，UI 选完/取消后回传）。 */
    internal var pendingFilePathCallback: ValueCallback<Array<Uri>>? = null

    /**
     * UI 层注入的选择器启动器。以 [owner] 标识挂载方，配合 [clearFileChooserLauncher]
     * 避免 NavHost 过渡期间旧页面退出时误清掉新页面刚注入的启动器（两实例共用单例）。
     */
    internal var fileChooserLauncher: ((Intent) -> Unit)? = null
    internal var fileChooserLauncherOwner: Any? = null

    /** App 外观是否为深色，由 UI 层通过 [setAppDarkTheme] 推送。 */
    internal var appDarkTheme: Boolean = false

    /** 手动覆盖：null 表示跟随 App 外观，true/false 为用户在浏览器内的显式选择。 */
    internal var nightModeOverride: Boolean? = null

    internal val nightMode: Boolean get() = nightModeOverride ?: appDarkTheme

    internal val prefs by lazy {
        appContext.getSharedPreferences("browser_settings", Context.MODE_PRIVATE)
    }
    internal var currentUaPreset: BrowserUserAgentPreset = BrowserUserAgentPreset.DEFAULT
    internal var currentCustomUa: String = ""
    internal var defaultSystemUserAgent: String = ""

    internal val _state = MutableStateFlow(BrowserState())
    val state: StateFlow<BrowserState> = _state.asStateFlow()

    init {
        val savedPresetId = prefs.getString("ua_preset", BrowserUserAgentPreset.DEFAULT.id)
        currentUaPreset = BrowserUserAgentPreset.fromId(savedPresetId)
        currentCustomUa = prefs.getString("custom_ua", "").orEmpty()
        _state.update {
            it.copy(
                userAgentPreset = currentUaPreset,
                customUserAgent = currentCustomUa,
                currentUserAgent = resolveCurrentUserAgent()
            )
        }
    }

    /** 选择器辅助函数，prepend 到所有需要选择器的 JS 中。支持 ref= / text= / text*= / role= / xpath= / CSS。 */
    internal val selectorHelper = """
        function __resolveSelector(selector){
            if(selector.startsWith('ref=')){
                var id=selector.substring(4);
                var reg=window.__bicodeRefs||{};
                var el=reg[id];
                return (el && el.isConnected) ? el : null;
            }
            if(selector.startsWith('text=')){
                var t=selector.substring(5);
                var els=document.querySelectorAll('*');
                for(var i=els.length-1;i>=0;i--){
                    var own=els[i].childNodes;
                    for(var j=0;j<own.length;j++){
                        if(own[j].nodeType===3&&own[j].textContent.trim()===t)return els[i];
                    }
                }
                for(var i=0;i<els.length;i++){
                    if(els[i].textContent.trim()===t)return els[i];
                }
                return null;
            }
            if(selector.startsWith('text*=')){
                var t=selector.substring(6);
                var els=document.querySelectorAll('*');
                var best=null,bestLen=Infinity;
                for(var i=0;i<els.length;i++){
                    var tag=els[i].tagName;
                    if(tag==='HTML'||tag==='BODY'||tag==='HEAD'||tag==='SCRIPT'||tag==='STYLE')continue;
                    var text=els[i].textContent||'';
                    if(text.includes(t)&&text.length<bestLen){
                        best=els[i];bestLen=text.length;
                    }
                }
                return best;
            }
            if(selector.startsWith('role=')){
                var m=selector.match(/^role=(\w+)(?:\[name="(.+)"\])?$/);
                if(!m)return null;
                var role=m[1],name=m[2];
                var els=document.querySelectorAll('[role="'+role+'"]');
                if(name){
                    for(var i=0;i<els.length;i++){
                        if(els[i].textContent.includes(name))return els[i];
                    }
                    return null;
                }
                return els[0]||null;
            }
            if(selector.startsWith('xpath=')){
                var x=selector.substring(6);
                return document.evaluate(x,document,null,XPathResult.FIRST_ORDERED_NODE_TYPE,null).singleNodeValue;
            }
            return document.querySelector(selector);
        }
    """.trimIndent()

    inner class BrowserJsBridge(internal val tabId: String) {
        @JavascriptInterface
        fun resolve(callId: String, result: String) {
            val tab = findTab(tabId) ?: return
            tab.pendingJsCalls[callId]?.complete(result)
            tab.pendingJsCalls.remove(callId)
        }

        @JavascriptInterface
        fun reject(callId: String, error: String) {
            val tab = findTab(tabId) ?: return
            tab.pendingJsCalls[callId]?.completeExceptionally(RuntimeException(error))
            tab.pendingJsCalls.remove(callId)
        }
    }






    // ================= 文件选择（input[type=file]）支持 =================









    // ================= User-Agent =================




    // ================= 夜间模式 =================





    /**
     * 内核级暗色设置。prefers-color-scheme 实际由 WebView 主题的 isLightTheme 决定（见 [webViewThemeRes]），
     * 这里设置算法调暗并借此触发 WebView 重读偏好——夜间模式切换后需要一次 settings 变更才会下发新偏好。
     */
    // FORCE_DARK 已被 AndroidX 弃用（推荐 setAlgorithmicDarkeningAllowed），但后者要 API 33+，
    // 本项目锁 targetSdk 28，旧 WebView 上这条兜底是唯一可用的开关，故保留并抑制告警。
    @Suppress("DEPRECATION")
    internal fun applyDarkThemeToSettings(wv: WebView) {
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                // 保持原色，不做内核算法调暗；此处借该开关的值变化触发 WebView 重读偏好——
                // 夜间模式切换后必须有一次 settings 变更，新的 prefers-color-scheme 才会下发到渲染进程。
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, true)
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, false)
            } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                WebSettingsCompat.setForceDark(wv.settings, WebSettingsCompat.FORCE_DARK_OFF)
            }
        } catch (e: Throwable) {
            FileLogger.w(TAG, "Failed to apply dark theme to WebSettings", e)
        }
    }


    // ================= 开发者工具 =================

    internal var erudaScriptCache: String? = null











    // ================= 多标签页管理 API =================






    // ================= 浏览器操作 API =================





























    // ================= 书签 / 历史 / 主页（轻量存储） =================








    /** 当前配置的主页（空串表示未设置）。 */
    val homepage: String get() = dataStore.getHomepage()














    internal suspend fun WebView.evaluateJavascriptSync(script: String): String? {
        val deferred = CompletableDeferred<String?>()
        evaluateJavascript(script) { result -> deferred.complete(result) }
        return deferred.await()
    }



}
