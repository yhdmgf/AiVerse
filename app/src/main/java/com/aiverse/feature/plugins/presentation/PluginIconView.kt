package com.aiverse.feature.plugins.presentation

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.aiverse.feature.plugins.data.index.PluginIndexClient
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import com.aiverse.core.ui.decodeSampledBitmap
import com.aiverse.feature.plugins.domain.newmodel.PluginIcon
import compose.icons.FeatherIcons
import compose.icons.feathericons.Activity
import compose.icons.feathericons.Book
import compose.icons.feathericons.Cloud
import compose.icons.feathericons.Code
import compose.icons.feathericons.FileText
import compose.icons.feathericons.Github
import compose.icons.feathericons.Layers
import compose.icons.feathericons.Monitor
import compose.icons.feathericons.Package
import compose.icons.feathericons.Play
import compose.icons.feathericons.Server
import compose.icons.feathericons.Shield
import compose.icons.feathericons.Sliders
import compose.icons.feathericons.ShoppingBag
import compose.icons.feathericons.Smartphone
import compose.icons.feathericons.Terminal
import compose.icons.feathericons.Tool
import compose.icons.feathericons.Trash2
import compose.icons.feathericons.User
import compose.icons.feathericons.Users
import compose.icons.feathericons.Zap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 插件图标解码后的最大边：列表 40dp、详情 48dp，3 倍屏也不超过 144px。 */
private const val PLUGIN_ICON_MAX_EDGE = 160

/** 插件图标/商店 logo 的内存位图缓存：从详情返回重建列表时同步取回已解码图片，避免兜底图标闪一下。 */
private object PluginBitmapCache {
    private const val MAX_BYTES = 8 * 1024 * 1024
    private val cache = object : LruCache<String, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, value: ImageBitmap) {
        cache.put(key, value)
    }
}

/**
 * 插件图标槽的内容：包内位图解码成功时填满槽位，否则显示内置图标。
 * 读盘与解码放在 IO 线程，避免插件列表滚动时卡主线程；解码后的位图进内存缓存，
 * 从详情返回重建列表时首帧直接命中，不再先显示内置图标再闪回图片。
 */
@Composable
internal fun PluginIconContent(
    icon: PluginIcon?,
    tint: Color,
    iconSize: Dp,
    shape: Shape
) {
    val path = icon?.file?.absolutePath
    val cacheKey = icon?.file?.let { file -> "icon:${file.absolutePath}:${file.lastModified()}" }
    var bitmap by remember(cacheKey) { mutableStateOf(cacheKey?.let(PluginBitmapCache::get)) }
    LaunchedEffect(cacheKey) {
        if (path == null || cacheKey == null) {
            bitmap = null
            return@LaunchedEffect
        }
        if (bitmap != null) return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) { decodeSampledBitmap(path, PLUGIN_ICON_MAX_EDGE) }
        if (decoded != null) {
            PluginBitmapCache.put(cacheKey, decoded)
            bitmap = decoded
        }
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(shape)
        )
    } else {
        Icon(
            imageVector = icon?.name?.let { resolvePluginBuiltinIcon(it) } ?: FeatherIcons.Package,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/** Composable 里取 [PluginIndexClient]：图标缓存统一由它读写，避免再开一份磁盘缓存。 */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface PluginStoreEntryPoint {
    fun indexClient(): PluginIndexClient
}

/**
 * 商店图标槽的内容：本地缓存解码后的位图 → 索引 icon 内置图标 → Package 兜底。
 *
 * 与已安装页 [PluginIconContent] 共用 [PluginBitmapCache]：从详情返回重建列表时第一帧就同步
 * 画出已解码好的 logo，不再先垫内置图标再等磁盘/网络加载而闪一下。
 * 图标 URL 不含内容指纹，靠 [PluginIndexClient] 的本地缓存刷新：先读盘，过期或缺图再回源，
 * 失败仍留旧图。远程图是彩色品牌图，不加 tint。
 */
@Composable
internal fun PluginStoreIconContent(
    pluginId: String,
    logo: String?,
    iconName: String?,
    tint: Color,
    iconSize: Dp,
    shape: Shape
) {
    val fallback = iconName?.let { resolvePluginBuiltinIcon(it) } ?: FeatherIcons.Package
    val logoUrl = logo?.takeIf { it.isNotBlank() }
    if (logoUrl == null) {
        Icon(
            imageVector = fallback,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
        return
    }
    val context = LocalContext.current
    val client = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            PluginStoreEntryPoint::class.java
        ).indexClient()
    }
    val cacheKey = "logo:$logoUrl"
    var bitmap by remember(logoUrl) { mutableStateOf(PluginBitmapCache.get(cacheKey)) }
    LaunchedEffect(logoUrl, pluginId) {
        val hadBitmap = bitmap != null
        var entry = withContext(Dispatchers.IO) { client.readPluginLogoCache(logoUrl) }
        var shouldDecode = !hadBitmap
        if (entry == null || !entry.isFresh) {
            entry = withContext(Dispatchers.IO) { client.refreshPluginLogo(logoUrl, pluginId) }
            shouldDecode = true
        }
        if (entry != null && shouldDecode) {
            val decoded = withContext(Dispatchers.IO) {
                decodeSampledBitmap(entry.file.absolutePath, PLUGIN_ICON_MAX_EDGE)
            }
            if (decoded != null) {
                PluginBitmapCache.put(cacheKey, decoded)
                bitmap = decoded
            }
        }
    }
    val loaded = bitmap
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(shape)
            )
        } else {
            Icon(
                imageVector = fallback,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/** 清单内置图标名到 Feather 图标的映射；未知名称回退 Package。 */
internal fun resolvePluginBuiltinIcon(name: String): ImageVector = when (name.lowercase()) {
    "book", "memory", "brain", "notes" -> FeatherIcons.Book
    "file", "text" -> FeatherIcons.FileText
    "settings", "config", "sliders" -> FeatherIcons.Sliders
    "terminal", "shell" -> FeatherIcons.Terminal
    "code", "format" -> FeatherIcons.Code
    "cloud", "provider", "gateway" -> FeatherIcons.Cloud
    "server", "mcp" -> FeatherIcons.Server
    "shield", "armor", "security" -> FeatherIcons.Shield
    "layers", "stack" -> FeatherIcons.Layers
    "tool", "hammer", "build" -> FeatherIcons.Tool
    "monitor", "overlay" -> FeatherIcons.Monitor
    "users", "agents" -> FeatherIcons.Users
    "user" -> FeatherIcons.User
    "play", "run" -> FeatherIcons.Play
    "zap" -> FeatherIcons.Zap
    "activity", "flask", "test" -> FeatherIcons.Activity
    "android", "phone" -> FeatherIcons.Smartphone
    "trash", "clean" -> FeatherIcons.Trash2
    "github" -> FeatherIcons.Github
    "shop", "store" -> FeatherIcons.ShoppingBag
    else -> FeatherIcons.Package
}
