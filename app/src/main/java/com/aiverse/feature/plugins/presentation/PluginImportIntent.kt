package com.aiverse.feature.plugins.presentation

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

/** 从外部意图解析出的插件导入请求：深链直链或分享 / 打开方式传入的 zip 文件。 */
sealed interface PluginImportRequest {
    /** `aiverse://plugin?url=<插件链接>` 深链，或外部打开的 http(s) / 分享文本中的插件链接。 */
    data class Url(val url: String) : PluginImportRequest

    /** 文件管理器「打开方式」或其它应用分享进来的 zip 包 URI。 */
    data class File(val uri: Uri) : PluginImportRequest
}

/**
 * 解析插件导入意图。
 *
 * - `aiverse://plugin?url=` 保持原有链接导入行为；
 * - `ACTION_VIEW` 接收 `content://` / `file://` 的 zip 文件，以及浏览器等「打开方式」传入的 http(s) 插件链接；
 * - `ACTION_SEND` 优先从 `EXTRA_STREAM` / `ClipData` 取 zip，否则从分享文本（`EXTRA_TEXT` / `ClipData`）提取插件链接。
 */
internal fun parsePluginImportRequest(intent: Intent?): PluginImportRequest? {
    if (intent == null) return null
    val data = intent.data
    if (intent.action == Intent.ACTION_VIEW &&
        data?.scheme == "aiverse" &&
        data.host == "plugin"
    ) {
        return parsePluginDeepLink(data)
    }
    return when (intent.action) {
        Intent.ACTION_VIEW -> data?.let { uri ->
            when (uri.scheme?.lowercase()) {
                "content", "file" -> PluginImportRequest.File(uri)
                "http", "https" -> PluginImportRequest.Url(uri.toString())
                else -> null
            }
        }
        Intent.ACTION_SEND -> extractStreamUri(intent)?.let { PluginImportRequest.File(it) }
            ?: extractSharedText(intent)?.let(::parseSharedLink)
        else -> null
    }
}

private fun parsePluginDeepLink(uri: Uri): PluginImportRequest.Url =
    PluginImportRequest.Url(uri.getQueryParameter("url")?.trim().orEmpty())

private fun parseSharedLink(text: String): PluginImportRequest.Url? {
    val match = SHARED_URL_REGEX.find(text) ?: return null
    val link = match.value.trimEnd { it in TRAILING_URL_PUNCTUATION }
    if (link.isEmpty()) return null
    val uri = runCatching { Uri.parse(link) }.getOrNull() ?: return null
    return when {
        uri.scheme.equals("aiverse", true) && uri.host == "plugin" -> parsePluginDeepLink(uri)
        uri.scheme.equals("http", true) || uri.scheme.equals("https", true) ->
            PluginImportRequest.Url(link)
        else -> null
    }
}

private fun extractSharedText(intent: Intent): String? {
    intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        ?.takeIf { it.isNotBlank() }
        ?.let { return it }
    val clip = intent.clipData ?: return null
    for (index in 0 until clip.itemCount) {
        val item = clip.getItemAt(index)
        item.text?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
        item.htmlText?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return null
}

private fun extractStreamUri(intent: Intent): Uri? {
    val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
    if (stream != null) return stream
    val clip = intent.clipData ?: return null
    if (clip.itemCount == 0) return null
    val uri = clip.getItemAt(0).uri ?: return null
    val scheme = uri.scheme?.lowercase()
    return uri.takeIf { scheme == "content" || scheme == "file" }
}

private val SHARED_URL_REGEX = Regex(
    """(?:https?://|aiverse://plugin\?)[^\s<>"'，。；：！？、（）【】《》「」『』“”‘’]+""",
    RegexOption.IGNORE_CASE
)

private val TRAILING_URL_PUNCTUATION = setOf(
    '"', '\'', ')', ']', '}', '>', ',', '.', ';', '!', '?',
    '，', '。', '；', '！', '？', '、', '）', '】', '》', '」', '』', '”', '’'
)
