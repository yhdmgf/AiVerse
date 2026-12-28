package com.aiverse.feature.plugins.presentation

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.webkit.CookieManagerCompat
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.aiverse.feature.agent.domain.tool.browser.BrowserUserAgentPreset
import compose.icons.feathericons.AlertCircle
import compose.icons.feathericons.Globe
import compose.icons.feathericons.Monitor
import compose.icons.feathericons.X
import com.aiverse.R
import com.aiverse.core.theme.AIEditorTheme
import com.aiverse.core.theme.Spacing
import com.aiverse.core.util.FileLogger
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import com.aiverse.feature.plugins.domain.PluginLoginCookieScope
import compose.icons.FeatherIcons
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 插件应用内登录的承载页（`webview.login`）。
 *
 * 流程：用户在确认弹窗允许 → 加载目标站点登录页（与内置浏览器同走默认 profile）→
 * 用户在登录页完成后点右上角「保存」→ 读取该 URL 的 Cookie（含 HttpOnly，[CookieManager]
 * 不受 HttpOnly 限制）、按目标域二次过滤 → 回传 `{url, cookies}` 给挂起的 [PluginWebBridge.webviewLogin]。
 *
 * 安全边界：
 * - Cookie 仅内存传递：不落盘、不写日志；[FileLogger] 只记 pluginId / 错误码，绝不记 Cookie 值。
 * - resolve/reject 后只按 targetDomain 及本次登录访问过的子域逐个 host 清理本次写入的 Cookie，
 *   不清整盘默认 jar（否则会连带清掉内置浏览器的登录态）。
 *
 * 与 原独立导入 Activity 同构：`@AndroidEntryPoint` + `ComponentActivity` + `AIEditorTheme`。
 * 宿主无关、返回栈干净：系统返回键 / 关闭按钮 → CANCELLED。
 */
@AndroidEntryPoint
class PluginLoginActivity : ComponentActivity() {

    private var requestStage by mutableStateOf(LoginStage.Confirm)
    private var loading by mutableStateOf(true)
    private var loginWebView by mutableStateOf<WebView?>(null)
    private var finished = false

    /** 顶栏「浏览器标识」当前预设：默认桌面电脑，之后按插件各自记忆。 */
    private var userAgentPreset by mutableStateOf(BrowserUserAgentPreset.DESKTOP_PC)
    /** 插件给的默认标识串（没有记忆时才生效）；使用者在顶栏选过预设后置空。 */
    private var customUserAgent by mutableStateOf<String?>(null)
    private var showUserAgentPicker by mutableStateOf(false)

    /** WebView 自带的客户端提示（第一次切桌面时读一次留底，之后每次都能还原）。 */
    private var defaultUserAgentMetadata: UserAgentMetadata? = null

    /** 站点信息 / 证书 / Cookie 三个面板的开关。 */
    private var showSiteInfo by mutableStateOf(false)
    private var showCertificateSheet by mutableStateOf(false)
    private var showCookiesSheet by mutableStateOf(false)
    private var certificateState by mutableStateOf<SiteCertificateState>(SiteCertificateState.Loading)
    /** 最近一次导航到的地址，用来判定安全连接与取证书 / Cookie 的 host。 */
    private var currentUrl by mutableStateOf("")
    /** 当前页面 Cookie 串的明文快照，只在内存里，关闭面板即丢弃。 */
    private var cookieHeader by mutableStateOf("")

    /** 离屏隐藏宿主：WebView 先挂上去触发 onAttachedToWindow，激活光栅化渲染管线（对齐内置浏览器）。 */
    private var hiddenHost: FrameLayout? = null

    /** 可见容器：Compose 界面出现后，把 WebView 从隐藏宿主移到这里铺满显示。 */
    private var visibleHost: FrameLayout? = null

    private val loginUrl by lazy { intent?.getStringExtra(EXTRA_LOGIN_URL).orEmpty() }
    private val targetDomain by lazy { intent?.getStringExtra(EXTRA_TARGET_DOMAIN).orEmpty() }
    private val pluginName by lazy { intent?.getStringExtra(EXTRA_PLUGIN_NAME).orEmpty() }
    /** 发起登录的插件 id：浏览器标识按它记忆，插件之间互不影响。 */
    private val pluginId by lazy { intent?.getStringExtra(EXTRA_PLUGIN_ID).orEmpty() }

    /** 插件在 `webview.login` 里给的默认标识；只是默认值，使用者自己选过的标识优先。 */
    private val pluginDefaultUserAgent by lazy {
        intent?.getStringExtra(EXTRA_USER_AGENT)?.takeIf { it.isNotBlank() }
    }
    private val cookieName by lazy { intent?.getStringExtra(EXTRA_COOKIE_NAME)?.takeIf { it.isNotEmpty() } }
    private val requestId by lazy { intent?.getStringExtra(EXTRA_REQUEST_ID).orEmpty() }
    /** 插件声明要读取的 localStorage 键（已由系统服务校验）；为空则不读取。 */
    private val localStorageKeys by lazy {
        intent?.getStringArrayExtra(EXTRA_LOCAL_STORAGE_KEYS)
            ?.filter { LOCAL_STORAGE_KEY.matches(it) }
            ?.take(MAX_LOCAL_STORAGE_KEYS)
            .orEmpty()
    }

    /** 当前登录 WebView 实际使用的 CookieManager。 */
    private var loginCookieManager: CookieManager? = null

    /**
     * 按主框架导航顺序记录本次登录访问过的 in-scope host，用于关闭时逐个清理。
     *
     * 只按 loginUrl 与 `https://targetDomain/` 两个 URL 取值清理会漏掉子域上的 host-only cookie
     * （例如 `console.bce.baidu.com` 的 `bce-sessionid`），下一个账号就会从脏罐子开始。
     * [LinkedHashSet] 天然去重：同一 URL 会被 `onPageFinished` 与 `doUpdateVisitedHistory` 各上报一次。
     */
    private val visitedHosts = LinkedHashSet<String>()

    /** 与 [visitedHosts] 平行：host → 本次首次访问它的 scheme，只用于拼删除指令与 [WebStorage] origin。 */
    private val visitedHostSchemes = HashMap<String, String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        currentActivity.set(this)
        if (loginUrl.isBlank() || targetDomain.isBlank() || requestId.isBlank()) {
            FileLogger.w(TAG, "缺少登录参数")
            finish()
            return
        }
        // 离屏隐藏宿主（1×1、透明、移出屏），供 WebView 在可见前先挂到窗口上激活渲染管线。
        val host = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(1, 1)
            alpha = 0.001f
            translationX = -10000f
        }
        findViewById<ViewGroup>(android.R.id.content)?.addView(host)
        hiddenHost = host
        // 优先级：使用者上次在这个插件里选的 > 插件本次给的默认串 > 桌面电脑。
        val remembered = PluginLoginPreferences.userAgentPresetOrNull(this, pluginId)
        if (remembered != null) {
            userAgentPreset = remembered
        } else if (pluginDefaultUserAgent != null) {
            customUserAgent = pluginDefaultUserAgent
            userAgentPreset = BrowserUserAgentPreset.CUSTOM
        }
        setContent {
            AIEditorTheme {
                when (requestStage) {
                    LoginStage.Confirm -> ConfirmScreen(
                        pluginName = pluginName,
                        domain = targetDomain,
                        onAllow = ::startLogin,
                        onCancel = { cancel() }
                    )
                    LoginStage.Web -> {
                        LoginScreen(
                            loading = loading,
                            userAgentLabel = stringResource(
                                if (customUserAgent != null) R.string.browser_ua_custom else userAgentPreset.titleRes
                            ),
                            userAgentCustomized = customUserAgent != null ||
                                userAgentPreset != BrowserUserAgentPreset.DEFAULT,
                            onPickUserAgent = { showUserAgentPicker = true },
                            onClose = { cancel() },
                            onSave = ::saveLogin
                        )
                        if (showUserAgentPicker) {
                            UserAgentPicker(
                                selected = userAgentPreset,
                                onSelect = {
                                    showUserAgentPicker = false
                                    applyUserAgentPreset(it)
                                },
                                onDismiss = { showUserAgentPicker = false }
                            )
                        }
                    }
                }
            }
        }
    }

    /** 当前生效的 User-Agent：插件给的串优先，其次预设，兜底桌面电脑。 */
    private val effectiveUserAgent: String
        get() = customUserAgent
            ?: userAgentPreset.userAgentString
            ?: BrowserUserAgentPreset.DESKTOP_PC.userAgentString.orEmpty()

    /**
     * 把当前标识写进 WebView：UA 串和客户端提示要一起改。
     *
     * 只改 UA 串时，WebView 仍会发 `Sec-CH-UA-Mobile: ?1`、`Sec-CH-UA-Platform: "Android"`，
     * 且 `navigator.userAgentData.mobile` 还是 true——站点只要读客户端提示就照样当手机。
     * 桌面模式同时覆盖这两层的做法对齐开源浏览器 EinkBro 的实现。
     */
    private fun applyUserAgentTo(wv: WebView) {
        val ua = effectiveUserAgent
        wv.settings.userAgentString = ua
        applyUserAgentMetadata(wv, mobile = uaLooksMobile(ua))
    }

    /** 覆盖/还原 WebView 的客户端提示；系统 WebView 不支持该能力时静默跳过。 */
    private fun applyUserAgentMetadata(wv: WebView, mobile: Boolean) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) return
        val defaults = defaultUserAgentMetadata
            ?: WebSettingsCompat.getUserAgentMetadata(wv.settings)?.also { defaultUserAgentMetadata = it }
            ?: return
        val metadata = if (mobile) {
            defaults
        } else {
            // 品牌列表每个请求都会带出去，里面的 “Android WebView” 同样会暴露设备。
            val brands = defaults.brandVersionList.map { brandVersion ->
                if (brandVersion.brand.contains("Android")) {
                    UserAgentMetadata.BrandVersion.Builder(brandVersion).setBrand("Google Chrome").build()
                } else {
                    brandVersion
                }
            }
            UserAgentMetadata.Builder(defaults)
                .setBrandVersionList(brands)
                .setMobile(false)
                .setPlatform("Linux")
                .setModel("")
                .setArchitecture("x86")
                .setBitness(64)
                .build()
        }
        WebSettingsCompat.setUserAgentMetadata(wv.settings, metadata)
    }

    private fun uaLooksMobile(ua: String): Boolean =
        UA_MOBILE_TOKEN.containsMatchIn(ua)

    /** 切换到某个预设：先记到该插件名下，再写入 WebView 并刷新，让服务端按新标识重发页面。 */
    private fun applyUserAgentPreset(preset: BrowserUserAgentPreset) {
        customUserAgent = null
        userAgentPreset = preset
        PluginLoginPreferences.saveUserAgentPreset(this, pluginId, preset)
        val wv = loginWebView ?: return
        applyUserAgentTo(wv)
        wv.reload()
        toast(R.string.plugin_webview_login_ua_applied)
    }

    /** 当前页面地址：导航回调里记录的那种，未回调时回落到 WebView 实际地址 / 登录地址。 */
    private val currentPageUrl: String
        get() = currentUrl.ifBlank { loginWebView?.url ?: loginUrl }

    /** HTTPS 才算安全连接；非 HTTPS 时顶栏给警示图标，证书入口置灰。 */
    private val currentPageSecure: Boolean
        get() = currentPageUrl.startsWith("https://", ignoreCase = true)

    private val currentPageHost: String
        get() = runCatching { Uri.parse(currentPageUrl).host }.getOrNull().orEmpty()

    private fun openSiteInfo() {
        showSiteInfo = true
    }

    private fun openCertificate() {
        showSiteInfo = false
        showCertificateSheet = true
        loadCertificate(currentPageHost)
    }

    private fun loadCertificate(host: String) {
        if (host.isBlank()) {
            certificateState = SiteCertificateState.Failed(null)
            return
        }
        certificateState = SiteCertificateState.Loading
        lifecycleScope.launch {
            certificateState = runCatching { SiteCertificateProbe.fetch(host) }
                .fold(
                    onSuccess = { SiteCertificateState.Loaded(it) },
                    onFailure = { SiteCertificateState.Failed(it.message) }
                )
        }
    }

    private fun openCookies() {
        showSiteInfo = false
        cookieHeader = CookieManager.getInstance().getCookie(currentPageUrl).orEmpty()
        showCookiesSheet = true
    }

    /** 删除当前页面主机的 Cookie：逐条写 `Max-Age=0` 让它过期，不动其它站点。 */
    private fun deletePageCookies() {
        val url = currentPageUrl
        val manager = CookieManager.getInstance()
        manager.getCookie(url).orEmpty()
            .split(';')
            .map { it.trim() }
            .filter { it.contains('=') }
            .forEach { pair ->
                manager.setCookie(url, pair.substringBefore('=') + "=; Max-Age=0; Path=/")
            }
        manager.flush()
        cookieHeader = manager.getCookie(url).orEmpty()
        toast(R.string.plugin_webview_login_cookies_deleted)
    }

    private fun copyPageCookies() {
        val manager = getSystemService(ClipboardManager::class.java) ?: return
        manager.setPrimaryClip(ClipData.newPlainText("cookies", cookieHeader))
        toast(R.string.plugin_webview_login_cookies_copied)
    }

    override fun onDestroy() {
        currentActivity.compareAndSet(this, null)
        // 兜底：无论正常 resolve/reject 还是系统回收，离开时都拆掉 WebView 并清 cookie jar。
        cleanupWebView()
        super.onDestroy()
    }

    /** 用户允许后创建登录 WebView（主线程）：先挂隐藏宿主激活渲染管线，再加载登录页。 */
    @SuppressLint("SetJavaScriptEnabled")
    private fun startLogin() {
        if (finished) return
        requestStage = LoginStage.Web
        val wv = PluginWebViewFactory.createLoginWebView(
            context = this,
            onCookieManagerResolved = { loginCookieManager = it },
            // 完成判定仍由右上角保存按钮手动触发；导航回调只用于记录关闭时要清理的 host 范围。
            onNavigation = { url ->
                currentUrl = url.orEmpty()
                trackVisitedHost(url)
            },
            onMainFrameError = { reject("INTERNAL", "sign-in page failed to load") },
            onLoadingChanged = { loading = it }
        )
        // 标识必须在首次请求之前生效：这里设置后再 loadUrl，服务端拿到的就是桌面电脑标识。
        applyUserAgentTo(wv)
        loginWebView = wv
        // 先挂隐藏宿主（已 attach 到窗口）激活光栅化管线，再加载登录页，避免 WebView 未挂窗口时首帧不合成。
        hiddenHost?.addView(wv)
        wv.loadUrl(loginUrl)
    }

    /**
     * 记录一次主框架导航到的 host（只保留落在 targetDomain 范围内的）。
     *
     * 超时/失败后（[finished]）不再记录：此时已进入清理流程，再往集合里加 host 只会被漏清。
     * 达到 [MAX_TRACKED_HOSTS] 后停止新增：清理阶段要对每个 host 主线程同步调 `getCookieInfo`，
     * host 太多会拖慢关闭动画，上限取 32 已覆盖常见登录跳转链（自有登录页 + SSO + 控制台）。
     */
    private fun trackVisitedHost(url: String?) {
        if (finished) return
        val host = PluginLoginCookieScope.scopedHost(url, targetDomain) ?: return
        if (host !in visitedHosts && visitedHosts.size >= MAX_TRACKED_HOSTS) return
        if (visitedHosts.add(host)) {
            visitedHostSchemes[host] = schemeOf(url)
        }
    }

    /**
     * 取 URL 的 scheme（只认 http/https，取不到按 https），用于拼删除指令 URL 与 [WebStorage] origin。
     *
     * 用 `java.net.URI` 而非 `android.net.Uri`：与 [PluginLoginCookieScope] 保持一致，
     * 避免单测 `isReturnDefaultValues = true` 下 `Uri.parse()` 静默返回 null 造成假绿。
     */
    private fun schemeOf(url: String?): String =
        runCatching { java.net.URI(url.orEmpty()).scheme?.lowercase() }
            .getOrNull()
            ?.takeIf { it == "http" || it == "https" }
            ?: "https"

    /**
     * 该 host 本次实际访问用的 origin（拿不到 scheme 时按 https）。
     *
     * WebStorage 按 origin 索引，scheme 必须与页面实际加载时一致，否则 [WebStorage.deleteOrigin] 打不中。
     */
    private fun originOf(host: String): String = "${visitedHostSchemes[host] ?: "https"}://$host"

    /**
     * 用户在登录页完成后手动点「保存」：读取当前页 Cookie，校验目标域与可选 cookieName，
     * 通过后作为成功结果回传；校验不过则留在页面提示，不关闭登录页。
     */
    private fun saveLogin() {
        if (finished) return
        val url = loginWebView?.url ?: loginUrl
        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull()
        if (host == null || !(host == targetDomain || host.endsWith(".$targetDomain"))) {
            toast(R.string.plugin_webview_login_save_domain_mismatch)
            return
        }
        val cookieManager = loginCookieManager ?: CookieManager.getInstance()
        val raw = runCatching { cookieManager.getCookie(url) }.getOrNull()
        if (raw.isNullOrBlank()) {
            toast(R.string.plugin_webview_login_save_no_cookie)
            return
        }
        if (cookieName != null && parseCookies(raw).none { it.first == cookieName }) {
            toast(R.string.plugin_webview_login_save_missing_session)
            return
        }
        val cookies = parseFilteredCookies(raw)
        if (localStorageKeys.isEmpty()) {
            resolve(Result.Success(url, cookies, null))
            return
        }
        // 读取插件声明的 localStorage 键：在登录页自身（目标域）里执行，只取指定键，不遍历。
        val wv = loginWebView
        if (wv == null) {
            resolve(Result.Success(url, cookies, null))
            return
        }
        val keysLiteral = localStorageKeys.joinToString(",") { "\"" + it.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" }
        val script = "(function(){var o={};try{var ks=[$keysLiteral];" +
            "for(var i=0;i<ks.length;i++){var v=window.localStorage.getItem(ks[i]);if(v!==null&&v!==undefined){o[ks[i]]=v;}}}" +
            "catch(e){o.__error=String(e&&e.message||e);}return JSON.stringify(o);})()"
        wv.evaluateJavascript(script) { encoded ->
            if (finished) return@evaluateJavascript
            val values = parseLocalStorageResult(encoded)
            resolve(Result.Success(url, cookies, values))
        }
    }

    /** evaluateJavascript 回调是 JSON 编码后的字符串（或 null）；解出对象，只保留声明过的键。 */
    private fun parseLocalStorageResult(encoded: String?): JsonObject? {
        if (encoded.isNullOrBlank() || encoded == "null") return null
        val text = runCatching {
            (Json.parseToJsonElement(encoded) as? JsonPrimitive)?.content
        }.getOrNull() ?: return null
        val obj = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
        return buildJsonObject {
            obj.forEach { (k, v) ->
                val content = (v as? JsonPrimitive)?.contentOrNull ?: return@forEach
                if (k == "__error" || k in localStorageKeys) put(k, content)
            }
        }
    }

    private fun toast(@StringRes resId: Int) {
        Toast.makeText(this, getString(resId), Toast.LENGTH_LONG).show()
    }

    /**
     * 把 `CookieManager.getCookie(url)` 返回的 `name=value; ...` 串解析成 JSON 对象。
     *
     * 域约束说明：`getCookie(url)` 按 URL 作用域取值，属主域命中 targetDomain 的 cookie 才会
     * 出现在结果里（真正的域约束由 [saveLogin] 的 host 判定保证）。本方法**不再**逐条校验
     * cookie 属主域，只做格式转换并排除可能混入的属性名（Secure / HttpOnly / SameSite），
     * 请勿据本方法名误以为存在一道独立的按域过滤。
     */
    private fun parseFilteredCookies(raw: String) = buildJsonObject {
        parseCookies(raw).forEach { (key, value) ->
            if (!key.equals("Secure", true) && !key.equals("HttpOnly", true) && !key.equals("SameSite", true)) {
                put(key, value)
            }
        }
    }

    private fun parseCookies(raw: String): List<Pair<String, String>> =
        raw.split(';')
            .map { it.trim() }
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) null else pair.substring(0, idx).trim() to pair.substring(idx + 1).trim()
            }

    private fun resolve(result: Result) {
        if (finished) return
        finished = true
        PluginLoginActivity.complete(requestId, result)
        cleanupWebView()
        finish()
    }

    private fun reject(code: String, reason: String) {
        if (finished) return
        FileLogger.w(TAG, "登录未完成: code=$code")
        resolve(Result.Failure(code, reason))
    }

    private fun cancel() {
        if (finished) return
        reject("CANCELLED", "webview login cancelled")
    }

    /**
     * 拆掉登录 WebView 并清理本次登录写入的 Cookie 与 WebStorage。
     *
     * 登录 WebView 与浏览器同走默认 `CookieManager`，不能 `removeAllCookies(null)`，否则会连带
     * 清掉浏览器 / 其它 WebView 的登录态；清理范围限定为 targetDomain 及其本次登录访问过的子域，
     * 逐个 host 分别清理（细节见 [clearCookiesForLogin]）。
     *
     * [loginCookieManager] 置空保证「正常 resolve」与「onDestroy 兜底」两条路径只真正清一次。
     */
    private fun cleanupWebView() {
        loginWebView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            runCatching { view.destroy() }
        }
        loginWebView = null
        visibleHost = null
        hiddenHost?.let { host ->
            (host.parent as? ViewGroup)?.removeView(host)
        }
        hiddenHost = null
        loginCookieManager?.let(::clearCookiesForLogin)
        loginCookieManager = null
    }

    /** 可见容器就绪后，把 WebView 从隐藏宿主移到可见容器，铺满显示。 */
    private fun attachToVisible(host: FrameLayout) {
        val wv = loginWebView ?: return
        visibleHost = host
        if (wv.parent !== host) {
            (wv.parent as? ViewGroup)?.removeView(wv)
            host.addView(
                wv,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
        }
    }

    /**
     * 清理本次登录写进默认 CookieManager 的 Cookie，并按 origin 清掉这些 host 的 WebStorage。
     *
     * 清理范围：targetDomain 及其本次登录访问过的子域（[visitedHosts]）。必须逐 host 清理——
     * Cookie 按 host 分别存储，`getCookie(url)` 只返回该 URL 作用域可见的 Cookie，
     * 只清 loginUrl 与 `https://targetDomain/` 两个 URL 会漏掉子域上的 host-only Cookie。
     *
     * 为什么不能 `removeAllCookies(null)`：登录 WebView 与内置浏览器同走默认 CookieManager，
     * 整盘清理会连带清掉浏览器与其它 WebView 的登录态。
     *
     * 为什么 host-only 与 domain Cookie 要分别发指令（Chromium 语义）：删除指令不带 `Domain=`
     * 只命中 host-only Cookie，带 `Domain=` 只命中 domain Cookie，一条指令清不掉另一类。
     *
     * 不支持 `GET_COOKIE_INFO` 的内核看不到 Cookie 的 domain 属性，退化为「name + 各级父域变体」
     * 双发（[clearCookiesForHostFallback]），会多打几条无效指令但两类都能覆盖。
     *
     * localStorage 不在清理范围：Android WebView 的 [WebStorage.deleteOrigin] 只清 IndexedDB /
     * FileSystem，localStorage 没有对外的按 origin 清理接口（用 evaluateJavascript 清会与 WebView
     * destroy 竞态），属平台限制，不要试图绕过。
     */
    private fun clearCookiesForLogin(cookieManager: CookieManager) {
        val hosts = LinkedHashSet<String>()
        visitedHosts.forEach { host ->
            if (PluginLoginCookieScope.isInScope(host, targetDomain)) hosts.add(host)
        }
        // 登录页 host 与目标域 host 兜底补入：首跳重定向时导航回调可能没来得及记录它们。
        PluginLoginCookieScope.scopedHost(loginUrl, targetDomain)?.let { host ->
            hosts.add(host)
            if (visitedHostSchemes[host] == null) visitedHostSchemes[host] = schemeOf(loginUrl)
        }
        PluginLoginCookieScope.scopedHost("https://$targetDomain/", targetDomain)?.let(hosts::add)
        if (hosts.isEmpty()) {
            visitedHosts.clear()
            visitedHostSchemes.clear()
            return
        }
        val precise = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.GET_COOKIE_INFO)
        }.getOrDefault(false)
        var directives = 0
        hosts.forEach { host ->
            runCatching {
                directives += if (precise) {
                    clearCookiesForHost(cookieManager, host)
                } else {
                    clearCookiesForHostFallback(cookieManager, host)
                }
            }.onFailure { e ->
                // 只记 host 与异常，绝不记 Cookie 名或值。
                FileLogger.w(TAG, "清理登录 Cookie 失败: host=$host", e)
            }
            // WebStorage 按 origin 清（IndexedDB / FileSystem）；API 7 起可用，必须主线程调用
            // （本方法只会从 resolve / onDestroy 进，均在主线程）。
            runCatching { WebStorage.getInstance().deleteOrigin(originOf(host)) }
                .onFailure { FileLogger.w(TAG, "清理登录 WebStorage 失败: host=$host") }
        }
        // flush 是同步等待写入队列排空，末尾调一次即可。
        runCatching { cookieManager.flush() }
        // 只记 host 数量、是否降级与发出的指令数，不记 Cookie 名/值。
        FileLogger.i(
            TAG,
            "登录 Cookie 清理完成: hosts=${hosts.size} precise=$precise directives=$directives"
        )
        visitedHosts.clear()
        visitedHostSchemes.clear()
    }

    /**
     * 精确清理单个 host 的 Cookie：`GET_COOKIE_INFO` 每行带 `domain=` 属性，据此判断 Cookie 是
     * host-only（`domain=` 无前导点）还是 domain Cookie（有前导点），再生成对应形式的删除指令。
     *
     * `getCookieInfo` 按 URL 作用域取值（与 `getCookie` 同一套 domain-match 规则），**必须传 URL**：
     * 某个 host 上的 host-only Cookie 只有用它自己的 host 去取才会出现，因此 [clearCookiesForLogin]
     * 必须逐个 host 调用本方法，这是覆盖子域 host-only 条目的关键。
     *
     * 作用域内仍可能出现 `Domain=.baidu.com` 这类更上层的 domain Cookie（targetDomain 为
     * `bce.baidu.com` 时它 domain-match 得上），必须再用 [PluginLoginCookieScope.isDomainInScope]
     * 挡一次，避免误清内置浏览器在兄弟站点上的登录态。
     *
     * 返回值只用于汇总日志（发出多少条删除指令），不含任何 Cookie 名或值。
     */
    // GET_COOKIE_INFO 的可用性由调用方 [clearCookiesForLogin] 统一判定并选择分支；
    // 本方法只在已确认可用时被调用，单独标注以避开 lint 的跨方法 RequiresFeature 误报。
    @SuppressLint("RequiresFeature")
    private fun clearCookiesForHost(cookieManager: CookieManager, host: String): Int {
        val url = "${originOf(host)}/"
        val infos = runCatching { CookieManagerCompat.getCookieInfo(cookieManager, url) }
            .getOrNull().orEmpty()
        var directives = 0
        infos.forEach { line ->
            val info = PluginLoginCookieScope.parseCookieInfo(line) ?: return@forEach
            if (!PluginLoginCookieScope.isDomainInScope(info.domain, targetDomain)) return@forEach
            val directive = PluginLoginCookieScope.deletionFor(info, host, targetDomain) ?: return@forEach
            if (runCatching { cookieManager.setCookie(url, directive) }.isSuccess) directives++
        }
        return directives
    }

    /**
     * 降级路径（内核不支持 `GET_COOKIE_INFO`）：`getCookie(url)` 只给 `name=value`，看不到 domain 属性，
     * 于是对每个 name 同时发 host-only 与各级父域 `Domain=` 变体的删除指令，把两类 Cookie 都覆盖到。
     */
    private fun clearCookiesForHostFallback(cookieManager: CookieManager, host: String): Int {
        val url = "${originOf(host)}/"
        val names = runCatching {
            parseCookies(cookieManager.getCookie(url).orEmpty()).map { it.first }
        }.getOrDefault(emptyList()).distinct()
        var directives = 0
        names.forEach { name ->
            PluginLoginCookieScope.fallbackDeletions(host, targetDomain, name).forEach { directive ->
                if (runCatching { cookieManager.setCookie(url, directive) }.isSuccess) directives++
            }
        }
        return directives
    }

    @Composable
    @OptIn(ExperimentalMaterial3Api::class)
    private fun ConfirmScreen(
        pluginName: String,
        domain: String,
        onAllow: () -> Unit,
        onCancel: () -> Unit
    ) {
        AdaptiveModalBottomSheet(
            onDismissRequest = onCancel
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Text(
                    text = stringResource(R.string.plugin_webview_login_confirm_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.plugin_webview_login_confirm_body, pluginName, domain),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(Spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.plugin_webview_login_confirm_cancel))
                    }
                    Button(
                        onClick = onAllow,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.plugin_webview_login_confirm_allow))
                    }
                }
                // Spacing 由主题 token 提供；此处仅占位以保持底部安全间距。
                Spacer(modifier = Modifier.height(Spacing.xs))
            }
        }
    }

    @Composable
    private fun LoginScreen(
        loading: Boolean,
        userAgentLabel: String,
        userAgentCustomized: Boolean,
        onPickUserAgent: () -> Unit,
        onClose: () -> Unit,
        onSave: () -> Unit
    ) {
        BackHandler(onBack = onClose)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.sm, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = FeatherIcons.X,
                        contentDescription = stringResource(R.string.plugin_webview_login_confirm_cancel),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.plugin_webview_login_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = Spacing.sm)
                )
                // 站点信息：标题右边，HTTPS 用地球图标、非 HTTPS 用警示色，点开是证书 / Cookies 两个入口。
                IconButton(onClick = ::openSiteInfo) {
                    Icon(
                        imageVector = if (currentPageSecure) FeatherIcons.Globe else FeatherIcons.AlertCircle,
                        contentDescription = stringResource(R.string.plugin_webview_login_site_info),
                        tint = if (currentPageSecure) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                // 浏览器标识：电脑图标，点开选预设；默认桌面电脑，切换后立即刷新页面。
                IconButton(onClick = onPickUserAgent) {
                    Icon(
                        imageVector = FeatherIcons.Monitor,
                        contentDescription = stringResource(R.string.plugin_webview_login_ua, userAgentLabel),
                        tint = if (userAgentCustomized) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Button(onClick = onSave, enabled = !loading) {
                    Text(stringResource(R.string.plugin_webview_login_save))
                }
            }
            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.sm)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val context = LocalContext.current
                val host = remember { FrameLayout(context) }
                loginWebView?.let { view ->
                    AndroidView(
                        factory = {
                            // 显式允许触摸聚焦，避免点击登录输入框不弹输入法。
                            view.isFocusable = true
                            view.isFocusableInTouchMode = true
                            // 可见容器就绪后，把 WebView 从隐藏宿主移到这里铺满显示。
                            attachToVisible(host)
                            host
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        if (showSiteInfo) {
            SiteInfoSheet(
                domain = currentPageHost,
                secure = currentPageSecure,
                onViewCertificate = ::openCertificate,
                onViewCookies = ::openCookies,
                onDismiss = { showSiteInfo = false }
            )
        }
        if (showCertificateSheet) {
            SiteCertificateSheet(
                state = certificateState,
                onRetry = { loadCertificate(currentPageHost) },
                onDismiss = { showCertificateSheet = false }
            )
        }
        if (showCookiesSheet) {
            SiteCookiesSheet(
                cookie = cookieHeader,
                onDelete = ::deletePageCookies,
                onCopy = ::copyPageCookies,
                onDismiss = { showCookiesSheet = false }
            )
        }
    }

    /** 浏览器标识选择器：只列真实可用的预设（CUSTOM 由插件参数直接给串，不出现在这里）。 */
    @Composable
    @OptIn(ExperimentalMaterial3Api::class)
    private fun UserAgentPicker(
        selected: BrowserUserAgentPreset,
        onSelect: (BrowserUserAgentPreset) -> Unit,
        onDismiss: () -> Unit
    ) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.browser_ua_section)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BrowserUserAgentPreset.entries
                        .filter { it.userAgentString != null }
                        .forEach { preset ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(preset) }
                                    .padding(vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = preset == selected,
                                    onClick = { onSelect(preset) }
                                )
                                Column(modifier = Modifier.padding(start = Spacing.sm)) {
                                    Text(
                                        text = stringResource(preset.titleRes),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(preset.descRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.plugin_webview_login_confirm_cancel))
                }
            }
        )
    }

    /** 登录结果：成功带最终 URL、已过滤 Cookie 与插件声明的 localStorage 键值；失败带宿主错误码（不含凭证值）。 */
    sealed interface Result {
        data class Success(val url: String, val cookies: JsonObject, val localStorage: JsonObject?) : Result
        data class Failure(val code: String, val reason: String) : Result
    }

    private enum class LoginStage { Confirm, Web }

    companion object {
        private const val TAG = "PluginLoginActivity"
        const val EXTRA_REQUEST_ID = "requestId"
        const val EXTRA_LOGIN_URL = "loginUrl"
        const val EXTRA_TARGET_DOMAIN = "targetDomain"
        const val EXTRA_PLUGIN_NAME = "pluginName"
        const val EXTRA_PLUGIN_ID = "pluginId"
        const val EXTRA_USER_AGENT = "userAgent"
        const val EXTRA_COOKIE_NAME = "cookieName"
        const val EXTRA_LOCAL_STORAGE_KEYS = "localStorageKeys"
        private const val MAX_LOCAL_STORAGE_KEYS = 10

        /**
         * 关闭时最多逐个清理的 host 数。清理阶段每个 host 都要在主线程同步调 `getCookieInfo`
         * （跨 host 全表扫描），host 数量不设上限会拖慢关闭动画，32 已覆盖常见登录跳转链。
         */
        private const val MAX_TRACKED_HOSTS = 32
        private val LOCAL_STORAGE_KEY = Regex("^[A-Za-z0-9_.:-]{1,64}$")

        /** UA 里出现这些词就算移动端标识，用来决定客户端提示怎么写。 */
        private val UA_MOBILE_TOKEN = Regex("Android|iPhone|iPad|iPod|Mobile", RegexOption.IGNORE_CASE)

        /**
         * pending-result 注册表：bridge 用 requestId 挂起等待，Activity 完成后 set 结果。
         * 仅内存持有，不落盘。
         */
        private val pending = ConcurrentHashMap<String, CompletableDeferred<Result>>()
        private val currentActivity = AtomicReference<PluginLoginActivity?>(null)

        /** 注册一个挂起结果；已存在（并发登录）返回非 null。requestId 由调用方（bridge）生成并显式传入。 */
        fun register(requestId: String, deferred: CompletableDeferred<Result>): CompletableDeferred<Result>? =
            pending.putIfAbsent(requestId, deferred)

        /** bridge 收尾（正常/超时/取消/页面关闭）时移除注册项。 */
        fun unregister(id: String) {
            pending.remove(id)
        }

        /** Activity 完成登录后回填结果。 */
        fun complete(id: String, result: Result) {
            pending[id]?.complete(result)
        }

        /**
         * 插件页面关闭（[PluginWebBridge.close]）时的联动：取消挂起结果、结束登录 Activity。
         * Cookie 清理由 Activity onDestroy 的 [cleanupWebView] 完成。
         */
        fun cancelForBridge() {
            val activity = currentActivity.getAndSet(null) ?: return
            // 以 CANCELLED 回填，令仍在 await 的 bridge 协程立刻恢复并走 finally.unregister；
            // 不 clear() 整表，避免抹掉注册项导致 unregister 语义失效。
            pending.forEach { (_, deferred) ->
                deferred.complete(Result.Failure("CANCELLED", "webview login cancelled"))
            }
            runCatching { activity.finish() }
        }
    }
}
