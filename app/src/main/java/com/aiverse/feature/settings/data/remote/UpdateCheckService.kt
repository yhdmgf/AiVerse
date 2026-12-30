package com.aiverse.feature.settings.data.remote

import android.content.Context
import android.os.Build
import com.aiverse.R
import com.aiverse.core.markdown.GithubFlavoredMarkdown
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.settings.data.repository.UpdateChannel
import com.aiverse.feature.settings.presentation.component.compareVersions
import com.aiverse.feature.settings.presentation.component.parseVersionTag
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Release 里的一个更新包资产。 */
data class UpdateAsset(
    val name: String,
    val url: String,
    /** JSON 的 `mirror_download_url`；存在时优先尝试。 */
    val mirrorUrl: String? = null,
    /** 应用内置的 GitCode 镜像地址（按 GitHub 资产地址推导）；JSON 镜像不可用时使用。 */
    val builtInMirrorUrl: String? = null,
    val size: Long,
    /**
     * GitHub API 的 `digest` 字段（形如 `sha256:...`）。较早的 release 可能没有该字段，
     * 缺失时不阻断下载，只跳过摘要校验（签名校验才是安全锚，见 [ApkVerifier]）。
     */
    val sha256: String?
)

/** 单个版本的更新日志与更新包。 */
data class VersionUpdate(
    val tag: String,
    val changelog: String,
    val asset: UpdateAsset? = null
)

/** 拉取到的更新信息：最新版本号 + 从当前版本到最新的更新日志。 */
data class UpdateInfo(
    val latestTag: String,
    val changelog: String,
    val updates: List<VersionUpdate>
) {
    /** 最新版本的更新包（应用内下载用）；该 Release 没挂 APK 资产时为 null。 */
    val latestAsset: UpdateAsset? get() = updates.firstOrNull()?.asset
}

/** 检查更新结果。 */
sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class NewVersion(val info: UpdateInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * 从更新源拉取版本信息并生成更新日志。
 *
 * 正式版通道优先请求自有正式版清单 `stable.json`（仅最新正式版），预览版通道优先请求自有预览清单
 * `rc.json`（仅最新 1 个发布：最新是正式版则返回该正式版，否则返回最新 RC）；
 * 两个源的单次总超时均为 15 秒，按更新设置的镜像源开关决定先查哪个：
 * 开启优先 Gitee 更新源、关闭优先 GitHub；任一源超时、网络/HTTP/解析失败都会立即切换另一个源，
 * 两个源都失败才报错。两者返回同一套 GitHub Release 结构，解析逻辑共用。任一源返回合法数组
 * （包括仅 1 条）即视为成功，不再尝试另一个源。资产下载依次尝试：JSON 的
 * `mirror_download_url`（若有）→ 按 GitHub 资产地址推导的内置 GitCode 镜像 →
 * `browser_download_url` 官方直链，前一个失败或超时才尝试下一个。
 *
 * 稳定版通道过滤预发布（RC），最新版通道包含预发布；只统计严格高于当前版本的 release，
 * 更新日志按版本从高到低拼接（版本号 + 正文，轻量清理 markdown 标题/粗体）。
 * 结果不落盘，由调用方按需展示。
 */
@Singleton
class UpdateCheckService @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    suspend fun checkForUpdate(
        currentVersion: String,
        channel: UpdateChannel,
        useMirror: Boolean = false
    ): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val (array, fetchError) = fetchReleases(channel, useMirror)
                if (array == null) {
                    return@runCatching UpdateCheckResult.Error(
                        fetchError ?: context.getString(R.string.about_parse_version_failed)
                    )
                }

                val releases = array.mapNotNull { el ->
                    val obj = el.asJsonObject
                    val tag = obj.get("tag_name")?.asString ?: return@mapNotNull null
                    val version = parseVersionTag(tag) ?: return@mapNotNull null
                    ReleaseInfo(
                        version = version,
                        rawTag = tag,
                        notes = obj.get("body")?.asString.orEmpty(),
                        prerelease = obj.get("prerelease")?.asBoolean ?: false,
                        assets = parseAssets(obj)
                    )
                }

                val updates = releases
                    .filter { if (channel == UpdateChannel.STABLE) !it.prerelease && !it.rawTag.contains("-rc", ignoreCase = true) else true }
                    .filter { compareVersions(it.version, currentVersion) > 0 }
                    .sortedWith { a, b -> compareVersions(b.version, a.version) }

                if (updates.isEmpty()) {
                    UpdateCheckResult.UpToDate
                } else {
                    val versionUpdates = updates.map { toVersionUpdate(it) }
                    UpdateCheckResult.NewVersion(
                        UpdateInfo(
                            latestTag = versionUpdates.first().tag,
                            changelog = buildInAppChangelog(versionUpdates),
                            updates = versionUpdates
                        )
                    )
                }
            }.getOrElse { UpdateCheckResult.Error(it.message ?: context.getString(R.string.about_network_error)) }
        }

    /**
     * 按更新通道依次尝试自有源与 GitHub Releases API（每个源单次总超时均为 15 秒）：
     * 镜像源开启时先查 `stable.json`/`rc.json`，关闭时先查 GitHub API；任一源超时、返回错误
     * 或解析失败会立即切换另一个源，两个源都失败才返回错误。
     * 任一源返回合法 JSON 数组即成功——即使数组只有 1 条（例如清单固定只输出最新 1 个版本）
     * 也直接信任，不会再继续尝试下一个源；只有网络异常、超时、非 2xx、解析失败才换下一个源。
     */
    private fun fetchReleases(channel: UpdateChannel, useMirror: Boolean): Pair<JsonArray?, String?> {
        var lastError: String? = null
        val totalStart = System.nanoTime()
        for (feedUrl in updateFeedUrls(channel, useMirror)) {
            val source = updateSourceLabel(feedUrl)
            val start = System.nanoTime()
            val req = okhttp3.Request.Builder()
                .url(feedUrl)
                .header("Accept", "application/vnd.github+json")
                .build()
            val array = runCatching {
                FEED_CLIENT.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastError = "HTTP ${resp.code}"
                        return@use null
                    }
                    val body = resp.body?.string().orEmpty()
                    val parsed = parseReleaseFeed(body)
                    if (parsed == null) {
                        lastError = context.getString(R.string.about_parse_version_failed)
                    }
                    parsed
                }
            }.getOrElse {
                lastError = it.message
                null
            }
            val elapsedMs = (System.nanoTime() - start) / 1_000_000
            if (array != null) {
                FileLogger.i(
                    TAG,
                    "检查更新成功 source=$source channel=${channelLabel(channel)} elapsedMs=$elapsedMs"
                )
                return array to null
            }
            FileLogger.i(
                TAG,
                "检查更新失败 source=$source channel=${channelLabel(channel)} elapsedMs=$elapsedMs error=${lastError.orEmpty()}"
            )
        }
        val totalMs = (System.nanoTime() - totalStart) / 1_000_000
        FileLogger.i(
            TAG,
            "检查更新失败 所有源均不可用 channel=${channelLabel(channel)} elapsedMs=$totalMs error=${lastError.orEmpty()}"
        )
        return null to lastError
    }

    private fun updateSourceLabel(url: String): String = when {
        url.startsWith("https://api.github.com/") -> "GitHub API"
        url.contains("/raw/stable.json") -> "Gitee更新源(stable.json)"
        url.contains("/raw/rc.json") -> "Gitee更新源(rc.json)"
        else -> "未知来源"
    }

    private fun channelLabel(channel: UpdateChannel): String =
        if (channel == UpdateChannel.STABLE) "正式版" else "预览版"

    private fun toVersionUpdate(release: ReleaseInfo): VersionUpdate {
        // App 更新弹窗只展示正文公告：GitHub Release 末尾的 APK 下载说明不进入 App。
        val notes = stripApkSummarySection(release.notes).trim()
        return VersionUpdate(
            tag = release.rawTag,
            // GitHub Release 的 body 本身就是 Markdown，这里不再洗成纯文本：
            // 只做 GitHub 扩展语法的补全（告警块、#issue / GH-issue / owner/repo#issue / @user
            // 自动链接），标题、列表、表格、代码块交给渲染器处理。
            changelog = if (notes.isEmpty()) {
                context.getString(R.string.about_no_changelog)
            } else {
                GithubFlavoredMarkdown.prepare(notes, RELEASE_REPO)
            },
            asset = selectUpdateAsset(release.assets, release.rawTag, preferredAbiToken(Build.SUPPORTED_ABIS.toList()))
        )
    }

    private data class ReleaseInfo(
        val version: String,
        val rawTag: String,
        val notes: String,
        val prerelease: Boolean,
        val assets: List<UpdateAsset>
    )

    /**
     * 解析 Release 的资产列表；`digest` 只认 sha256，其它算法（或缺失）一律置 null。
     * 下载地址优先保留 JSON 的 `mirror_download_url`，同时按 GitHub Release 下载前缀
     * 推导应用内置的 GitCode 镜像作为第二候选，最后回退官方直链。
     */
    private fun parseAssets(obj: com.google.gson.JsonObject): List<UpdateAsset> =
        obj.getAsJsonArray("assets")?.mapNotNull { el ->
            val asset = runCatching { el.asJsonObject }.getOrNull() ?: return@mapNotNull null
            val name = asset.get("name")?.asString ?: return@mapNotNull null
            val url = asset.get("browser_download_url")?.asString ?: return@mapNotNull null
            val mirrorUrl = asset.get("mirror_download_url")?.asString?.takeIf { it.isNotBlank() }
            val builtInMirrorUrl = url.takeIf { it.startsWith(GITHUB_DOWNLOAD_PREFIX) }
                ?.replaceFirst(GITHUB_DOWNLOAD_PREFIX, GITCODE_DOWNLOAD_PREFIX)
            UpdateAsset(
                name = name,
                url = url,
                mirrorUrl = mirrorUrl,
                builtInMirrorUrl = builtInMirrorUrl,
                size = asset.get("size")?.asLong ?: 0L,
                sha256 = asset.get("digest")?.asString
                    ?.takeIf { it.startsWith(SHA256_PREFIX, ignoreCase = true) }
                    ?.substring(SHA256_PREFIX.length)
                    ?.takeIf { it.isNotBlank() }
            )
        } ?: emptyList()

    private companion object {
        const val TAG = "UpdateCheckService"
        const val GITHUB_DOWNLOAD_PREFIX = "https://github.com/yhdmgf/AiVerse/releases/download/"
        const val GITCODE_DOWNLOAD_PREFIX = "https://gitcode.com/aiverse/aiverse/releases/download/"

        /** 自有源与 GitHub API 共用同一套单次总超时（15 秒）。 */
        val FEED_CLIENT by lazy {
            SHARED_CLIENT.newBuilder()
                .callTimeout(UPDATE_FEED_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .connectTimeout(UPDATE_FEED_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(UPDATE_FEED_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
        }

        /** 裸 `#123` / `GH-123` 自动链接需要仓库坐标。 */
        val RELEASE_REPO = GithubFlavoredMarkdown.RepoRef("yhdmgf", "AiVerse")
        const val SHA256_PREFIX = "sha256:"
        val SHARED_CLIENT by lazy {
            okhttp3.OkHttpClient.Builder()
                .proxyAuthenticator(com.aiverse.core.net.AppProxy.okHttpAuthenticator)
                .build()
        }
    }
}

/** 正式版通道只读仅含最新正式版的 stable.json；预览版通道读 rc.json（仅最新 1 个发布）。 */
internal const val STABLE_UPDATE_FEED_URL =
    "https://raw.giteeusercontent.com/yhdmgf/aiverse-update/raw/main/stable.json"
internal const val RC_UPDATE_FEED_URL =
    "https://raw.giteeusercontent.com/yhdmgf/aiverse-update/raw/main/rc.json"
internal const val GITHUB_RELEASES_API_URL = "https://api.github.com/repos/yhdmgf/AiVerse/releases?per_page=50"
internal const val UPDATE_FEED_TIMEOUT_SECONDS = 15L

/**
 * 按通道与镜像源开关生成查询顺序：开关只决定哪个源先查，另一个源始终保留为失败回退。
 * - 镜像源开启：先 Gitee 更新源，失败再 GitHub；
 * - 镜像源关闭：先 GitHub，失败再 Gitee 更新源。
 */
internal fun updateFeedUrls(channel: UpdateChannel, useMirror: Boolean = false): List<String> {
    val mirrorUrl = if (channel == UpdateChannel.STABLE) STABLE_UPDATE_FEED_URL else RC_UPDATE_FEED_URL
    return if (useMirror) {
        listOf(mirrorUrl, GITHUB_RELEASES_API_URL)
    } else {
        listOf(GITHUB_RELEASES_API_URL, mirrorUrl)
    }
}

/**
 * 解析自有更新源的数组。单对象（非数组）会解析失败并触发下一个源；
 * 只有 1 条 release 的数组是合法结果，不能因为条目少就回退到 GitHub。
 */
internal fun parseReleaseFeed(body: String): JsonArray? =
    runCatching { JsonParser.parseString(body).asJsonArray }.getOrNull()

/** 去掉 GitHub Release 正文末尾的「APK 说明」章节（标题及后续包体表格），只保留公告。 */
internal fun stripApkSummarySection(notes: String): String {
    if (notes.isBlank()) return notes
    val lines = notes.replace("\r\n", "\n").lines()
    val cut = lines.indexOfFirst { line ->
        Regex("""^(?:#{1,6}\s*)?APK\s*说明(?:\s*#+)?\s*$""").matches(line.trim())
    }
    return (if (cut >= 0) lines.take(cut) else lines).joinToString("\n").trim()
}

/**
 * 拼接 App 内更新日志。
 *
 * 更新弹窗只展示 Notes 正文自带的内容（版本标题也在正文中），App 不再自行生成或补上
 * `v1.0.7-rc3` 这样的版本号标签，避免与正文标题重复显示成两行。
 */
internal fun buildInAppChangelog(updates: List<VersionUpdate>): String =
    updates.joinToString("\n\n") { it.changelog.trim() }.trim()

/**
 * 设备主 ABI 对应的资产名架构段：按 [supportedAbis] 的优先顺序取第一个支持的架构
 * （`arm64-v8a` → `arm64`，`x86_64` → `x86_64`）。都不支持时返回 null，调用方退回 universal 包。
 */
internal fun preferredAbiToken(supportedAbis: List<String>): String? =
    supportedAbis.firstNotNullOfOrNull { abi ->
        when (abi.lowercase()) {
            "arm64-v8a" -> "arm64"
            "x86_64" -> "x86_64"
            else -> null
        }
    }

/**
 * 从 Release 资产里挑出更新包。
 *
 * 资产命名由 CI 决定（`AiVerse-<架构>-<版本>.apk`，见 `.github/workflows/android-release.yml`）。
 * 同一 Release 里还混着 `mapping.txt.gz`，所以只认 `.apk` 结尾；精确名没命中时依次退让为
 * 「含架构段」→ `universal`，都不命中返回 null（该版本没有可用安装包，只能去浏览器下载）。
 * 一律按 API 返回的资产名匹配，不自己拼下载 URL——CI 曾因段序拼错导致资产匹配不上。
 */
internal fun selectUpdateAsset(assets: List<UpdateAsset>, rawTag: String, abiToken: String?): UpdateAsset? {
    val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
    if (abiToken != null) {
        apks.firstOrNull { it.name.equals("AiVerse-$abiToken-$rawTag.apk", ignoreCase = true) }?.let { return it }
        apks.firstOrNull { it.name.startsWith("AiVerse-$abiToken-", ignoreCase = true) }?.let { return it }
    }
    return apks.firstOrNull { it.name.startsWith("AiVerse-universal-", ignoreCase = true) }
}
