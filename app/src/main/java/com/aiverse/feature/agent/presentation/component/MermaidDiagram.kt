package com.aiverse.feature.agent.presentation.component

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.WebViewAssetLoader
import com.aiverse.R
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.editor.presentation.component.isPreviewRequestBlocked
import compose.icons.FeatherIcons
import compose.icons.feathericons.X
import java.io.ByteArrayInputStream

internal const val MERMAID_ASSET_HOST = "appassets.androidplatform.net"
private const val MERMAID_ASSET_BASE = "https://$MERMAID_ASSET_HOST/assets/plugin-ui/markdown/"
private const val TAG = "MermaidDiagram"

/**
 * Mermaid WebView 的请求拦截判定：是否应回 404。
 *
 * 主文档由 loadDataWithBaseURL 加载，shouldInterceptRequest 收到的可能是 data: URL（host 为空），
 * 必须像 Markdown 预览一样放行 data:/blob:/about:，只拦外网请求，否则主帧会被自己回 404。
 */
internal fun isMermaidRequestBlocked(scheme: String?, host: String?): Boolean =
    isPreviewRequestBlocked(scheme, host)

internal const val MERMAID_MIN_HEIGHT_DP = 72f
internal const val MERMAID_MAX_HEIGHT_DP = 460f
internal const val MERMAID_FALLBACK_HEIGHT_DP = 140f

/** Mermaid WebView 回传的 CSS px 高度映射到 Compose dp；1 CSS px = 1 dp。 */
internal fun mermaidDiagramHeightDp(heightPx: Int): Float =
    if (heightPx > 0) {
        heightPx.toFloat().coerceIn(MERMAID_MIN_HEIGHT_DP, MERMAID_MAX_HEIGHT_DP)
    } else {
        MERMAID_FALLBACK_HEIGHT_DP
    }

/**
 * 聊天 Markdown 中的 Mermaid 代码块：使用内置 mermaid.min.js 在 WebView 内离线渲染 SVG。
 * 流式期间调用方仅在代码围栏闭合后传入，避免半截代码反复报错闪烁；渲染失败回退显示源码。
 */
@Composable
internal fun MermaidDiagram(
    code: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val zoomLabel = stringResource(R.string.mermaid_view_large)
    var heightPx by remember(code, isDark) { mutableIntStateOf(0) }
    var showZoom by remember(code, isDark) { mutableStateOf(false) }
    // WebView 在 width=device-width、initial-scale=1 下的 CSS px 就是 Android dp；
    // 高度回传的是 CSS px，直接当 dp 用，不能再按屏幕 density 除一次。
    val diagramHeight = mermaidDiagramHeightDp(heightPx).dp

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.semanticColors.mutedSurface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(diagramHeight),
        ) {
            key(code, isDark) {
                MermaidWebView(
                    code = code,
                    isDark = isDark,
                    zoom = false,
                    modifier = Modifier.fillMaxSize(),
                    onHeight = { heightPx = it },
                )
            }
            // 图表正文只负责展示；透明点击层统一承接「点开放大」。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClickLabel = zoomLabel) { showZoom = true }
            )
        }
    }

    if (showZoom) {
        Dialog(
            onDismissRequest = { showZoom = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            BackHandler { showZoom = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .systemBarsPadding()
            ) {
                MermaidWebView(
                    code = code,
                    isDark = isDark,
                    zoom = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    onHeight = null,
                )
                IconButton(
                    onClick = { showZoom = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                ) {
                    Icon(
                        imageVector = FeatherIcons.X,
                        contentDescription = stringResource(R.string.common_close),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MermaidWebView(
    code: String,
    isDark: Boolean,
    zoom: Boolean,
    modifier: Modifier = Modifier,
    onHeight: ((Int) -> Unit)?,
) {
    val context = LocalContext.current
    val html = remember(code, isDark, zoom) { buildMermaidHtml(code, isDark, zoom) }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }
    var loadFailed by remember(code, isDark, zoom) { mutableStateOf(false) }

    if (loadFailed) {
        MermaidSourceFallback(code = code, isDark = isDark, modifier = modifier)
    } else {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.domStorageEnabled = false
                    settings.builtInZoomControls = zoom
                    settings.displayZoomControls = false
                    settings.setSupportZoom(zoom)
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = zoom
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    addJavascriptInterface(
                        MermaidJsBridge(handler) { height ->
                            onHeight?.invoke(height)
                        },
                        "AiVerseMermaid",
                    )
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView,
                            request: WebResourceRequest,
                        ): WebResourceResponse? {
                            val url = request.url
                            if (isMermaidRequestBlocked(url.scheme, url.host)) {
                                return WebResourceResponse(
                                    "text/plain",
                                    "utf-8",
                                    404,
                                    "Not Found",
                                    emptyMap(),
                                    ByteArrayInputStream(ByteArray(0)),
                                )
                            }
                            return assetLoader.shouldInterceptRequest(url)
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError,
                        ) {
                            FileLogger.w(
                                TAG,
                                "mermaid main frame error: code=${error.errorCode} desc=${error.description} url=${request.url}",
                            )
                            if (request.isForMainFrame) {
                                handler.post { loadFailed = true }
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView,
                            request: WebResourceRequest,
                            errorResponse: WebResourceResponse,
                        ) {
                            if (request.isForMainFrame) {
                                FileLogger.w(
                                    TAG,
                                    "mermaid main frame http error: status=${errorResponse.statusCode} url=${request.url}",
                                )
                                handler.post { loadFailed = true }
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean = true
                    }
                    tag = html
                    loadDataWithBaseURL(MERMAID_ASSET_BASE, html, "text/html", "utf-8", null)
                }
            },
            update = { webView ->
                if (webView.tag != html) {
                    webView.tag = html
                    webView.loadDataWithBaseURL(MERMAID_ASSET_BASE, html, "text/html", "utf-8", null)
                }
            },
            onRelease = { webView ->
                webView.removeJavascriptInterface("AiVerseMermaid")
                webView.stopLoading()
                webView.destroy()
            },
        )
    }
}

@Composable
private fun MermaidSourceFallback(
    code: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val textColor = if (isDark) Color(0xFFE6EDF3) else Color(0xFF24292F)
    val backgroundColor = if (isDark) Color(0x14FFFFFF) else Color(0x0D000000)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(backgroundColor, RoundedCornerShape(8.dp))
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
    ) {
        Text(
            text = code,
            color = textColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
    }
}

private class MermaidJsBridge(
    private val handler: Handler,
    private val onHeight: (Int) -> Unit,
) {
    @JavascriptInterface
    fun onRendered(height: Int, ok: Boolean) {
        if (height > 0) handler.post { onHeight(height) }
    }
}

private fun buildMermaidHtml(code: String, isDark: Boolean, zoom: Boolean): String {
    val b64 = Base64.encodeToString(code.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    return MERMAID_HTML_TEMPLATE
        .replace("__VIEWPORT__", if (zoom) {
            "width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes"
        } else {
            "width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"
        })
        .replace("__OVERFLOW__", if (zoom) "auto" else "hidden")
        .replace("__THEME__", if (isDark) "dark" else "default")
        .replace("__ERR_TEXT__", if (isDark) "#e6edf3" else "#24292f")
        .replace("__ERR_BG__", if (isDark) "rgba(255,255,255,0.06)" else "rgba(0,0,0,0.04)")
        .replace("__MAX_H__", if (zoom) "4000" else "400")
        .replace("__ZOOM__", if (zoom) "true" else "false")
        .replace("__B64__", b64)
}

private val MERMAID_HTML_TEMPLATE = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="__VIEWPORT__">
<style>
  html, body { margin: 0; padding: 0; background: transparent; }
  body { overflow: __OVERFLOW__; }
  #wrap { box-sizing: border-box; width: 100%; padding: 12px; display: flex; align-items: center; justify-content: center; }
  #diagram { width: 100%; display: flex; align-items: center; justify-content: center; }
  #diagram svg { display: block; max-width: 100%; }
  #err { box-sizing: border-box; width: 100%; margin: 0; padding: 10px; border-radius: 8px; white-space: pre-wrap; word-break: break-word; font-family: monospace; font-size: 12px; line-height: 1.45; color: __ERR_TEXT__; background: __ERR_BG__; }
</style>
</head>
<body>
<div id="wrap"><div id="diagram"></div></div>
<script id="mermaid-src" type="text/plain">__B64__</script>
<script src="__ASSET_BASE__mermaid.min.js"></script>
<script>
(function () {
  var b64 = document.getElementById('mermaid-src').textContent.trim();
  var bin = atob(b64);
  var bytes = new Uint8Array(bin.length);
  for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  var code = new TextDecoder('utf-8').decode(bytes);
  var holder = document.getElementById('diagram');
  var maxH = __MAX_H__;
  var zoom = __ZOOM__;
  var lastSvg = null;

  function report(height, ok) {
    if (window.AiVerseMermaid) {
      window.AiVerseMermaid.onRendered(Math.ceil(height), !!ok);
    }
  }

  function showError() {
    holder.innerHTML = '';
    var pre = document.createElement('pre');
    pre.id = 'err';
    pre.textContent = code;
    holder.appendChild(pre);
    if (!zoom) document.body.style.height = '';
    report(document.documentElement.scrollHeight, false);
  }

  function fit() {
    if (!lastSvg) return;
    var rect = lastSvg.getBoundingClientRect();
    var vb = lastSvg.viewBox && lastSvg.viewBox.baseVal;
    var naturalW = (vb && vb.width) ? vb.width : (rect.width || 100);
    var naturalH = (vb && vb.height) ? vb.height : (rect.height || 100);
    var availW = Math.max(80, document.documentElement.clientWidth - 24);
    var scale = zoom
      ? (availW / naturalW)
      : Math.min(availW / naturalW, maxH / naturalH);
    var w = Math.max(1, Math.floor(naturalW * scale));
    var h = Math.max(1, Math.floor(naturalH * scale));
    lastSvg.setAttribute('width', w);
    lastSvg.setAttribute('height', h);
    lastSvg.style.width = w + 'px';
    lastSvg.style.height = h + 'px';
    lastSvg.style.maxWidth = '100%';
    if (zoom) {
      document.body.style.height = 'auto';
      report(document.documentElement.scrollHeight, true);
    } else {
      var total = h + 24;
      document.body.style.height = total + 'px';
      report(total, true);
    }
  }

  try {
    if (!window.mermaid) { showError(); return; }
    window.mermaid.initialize({
      startOnLoad: false,
      securityLevel: 'strict',
      suppressErrorRendering: true,
      theme: '__THEME__',
      fontFamily: 'sans-serif'
    });
    window.mermaid.render('mmd-' + Date.now() + '-' + Math.floor(Math.random() * 100000), code)
      .then(function (res) {
        holder.innerHTML = res.svg;
        lastSvg = holder.querySelector('svg');
        if (!lastSvg) { showError(); return; }
        fit();
        window.addEventListener('resize', function () {
          clearTimeout(window.__mermaidTimer);
          window.__mermaidTimer = setTimeout(fit, 120);
        });
      })
      .catch(function () { showError(); });
  } catch (e) {
    showError();
  }
})();
</script>
</body>
</html>
""".replace("__ASSET_BASE__", MERMAID_ASSET_BASE)
