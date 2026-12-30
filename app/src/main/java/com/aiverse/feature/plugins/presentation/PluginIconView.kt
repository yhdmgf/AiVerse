package com.aiverse.feature.plugins.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import coil.compose.AsyncImage
import com.aiverse.feature.plugins.data.index.PluginIndexClient
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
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

/**
 * 插件图标槽的内容：包内位图解码成功时填满槽位，否则显示内置图标。
 * 读盘与解码放在 IO 线程，避免插件列表滚动时卡主线程；解码只随路径变化重启，
 * 同一路径文件内容变化需等下次重组或版本变化才反映。
 */
@Composable
internal fun PluginIconContent(
    icon: PluginIcon?,
    tint: Color,
    iconSize: Dp,
    shape: Shape
) {
    val path = icon?.file?.absolutePath
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) {
        value = if (path == null) {
            null
        } else {
            withContext(Dispatchers.IO) { decodeSampledBitmap(path, PLUGIN_ICON_MAX_EDGE) }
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

/** 商店图标槽的三态：加载中垫内置图标、成功用缓存图覆盖、失败永久退内置图标。 */
private enum class StoreLogoState { LOADING, LOADED, FAILED }

/** Composable 里取 [PluginIndexClient]：图标缓存统一由它读写，避免再开一份磁盘缓存。 */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface PluginStoreEntryPoint {
    fun indexClient(): PluginIndexClient
}

/**
 * 商店图标槽的内容：本地图标缓存 → 索引 logo 远程图 → 索引 icon 内置图标 → Package 四级兜底。
 *
 * 与已安装页 [PluginIconContent] 的区别是数据源来自索引（https 图片地址 + 内置图标名）。
 * 图标 URL 不含内容指纹，光靠 Coil 的 URL 缓存换了图客户端看不到更新，因此这里改用
 * [PluginIndexClient] 的本地缓存：先读盘立刻显示，过期或缺图再回源，失败仍留旧图。
 * 远程图是彩色品牌图，不加 tint。
 */
@Composable
internal fun PluginStoreIconContent(
    logo: String?,
    iconName: String?,
    pluginId: String? = null,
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
    var cachedFile by remember(logoUrl) { mutableStateOf<File?>(null) }
    LaunchedEffect(logoUrl) {
        val entry = withContext(Dispatchers.IO) { client.readPluginLogoCache(logoUrl) }
        if (entry != null) cachedFile = entry.file
        if (entry == null || !entry.isFresh) {
            val refreshed = withContext(Dispatchers.IO) { client.refreshPluginLogo(logoUrl, pluginId) }
            if (refreshed != null) cachedFile = refreshed.file
        }
    }
    var state by remember(logoUrl, cachedFile) {
        mutableStateOf(if (cachedFile != null) StoreLogoState.LOADED else StoreLogoState.LOADING)
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // 未成功加载时垫底：加载中显示内置图标，失败后它就是最终形态。
        if (state != StoreLogoState.LOADED) {
            Icon(
                imageVector = fallback,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
        // 只渲染已经按镜像/Gitee 顺序下载好的本地缓存，不绕过候选顺序直接请求原始 GitHub 地址。
        if (state != StoreLogoState.FAILED && cachedFile != null) {
            AsyncImage(
                model = cachedFile,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { state = StoreLogoState.LOADED },
                onError = { state = StoreLogoState.FAILED },
                modifier = Modifier.fillMaxSize().clip(shape)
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
