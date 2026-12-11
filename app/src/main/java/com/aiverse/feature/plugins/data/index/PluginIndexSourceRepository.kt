package com.aiverse.feature.plugins.data.index

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aiverse.core.datastore.preferencesCorruptionHandler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.URI
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

private val Context.pluginIndexDataStore by preferencesDataStore(
    name = "plugin_index_sources",
    corruptionHandler = preferencesCorruptionHandler
)

/** 索引来源增删的失败原因；用户可见文案由界面层映射，仓库不持有文案。 */
enum class PluginSourceError {
    /** 地址不是合法的 http/https index.json 地址。 */
    INVALID_URL,

    /** 规范化后与已有来源（含官方索引、内置第三方）重复。 */
    DUPLICATE,

    /** 官方 / 内置索引由宿主常量提供，固定在最前且不可删除。 */
    OFFICIAL_IMMUTABLE
}

/** 把 [PluginSourceError] 透传出 [Result] 的失败异常（[Result] 只能带 Throwable）。 */
class PluginSourceException(val error: PluginSourceError) : IllegalArgumentException(error.name)

/** 一个索引来源。身份由规范化地址派生，改显示名称不会改变来源身份。 */
data class PluginIndexSource(
    val id: String,
    val name: String,
    val indexUrl: String,
    val official: Boolean,
    /** 内置第三方来源：随应用自带、不可删除，但默认关闭，可在设置里开关。 */
    val builtin: Boolean = false,
    /** 是否在商店中展示；官方恒为 true，自添来源默认 true，内置第三方默认 false。 */
    val enabled: Boolean = true,
    /** 来源简介，仅用于设置列表的副标题展示，可空。 */
    val description: String? = null,
    val lastFetchedAt: Long = 0
)

object PluginIndexDefaults {
    const val OFFICIAL_URL = "https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json"
    const val OFFICIAL_NAME = "AiVerse Plugins"
    const val OFFICIAL_ID = "aiverse.official"

    val official = PluginIndexSource(
        id = OFFICIAL_ID,
        name = OFFICIAL_NAME,
        indexUrl = OFFICIAL_URL,
        official = true
    )

    /**
     * 随应用自带的第三方插件仓库。默认关闭，用户在设置里确认隐私风险后才启用；
     * 条目固定展示、不可删除。
     */
    val builtinThirdParty: List<PluginIndexSource> = listOf(
        PluginIndexSource(
            id = "builtin.aicode",
            name = "AiCode 插件仓库",
            indexUrl = "https://raw.githubusercontent.com/jieapi/AiCode-Plugins-Store/main/index.json",
            official = false,
            builtin = true,
            enabled = false,
            description = "jieapi 维护的第三方 AiCode 插件集合"
        ),
        PluginIndexSource(
            id = "builtin.nox",
            name = "Nox 插件仓库",
            indexUrl = "https://raw.githubusercontent.com/xzyy03/Nox-Plugins-Store/main/index.json",
            official = false,
            builtin = true,
            enabled = false,
            description = "xzyy03 维护的第三方 Nox 插件集合"
        ),
        PluginIndexSource(
            id = "builtin.liulei92",
            name = "Liulei92 插件仓库",
            indexUrl = "https://raw.githubusercontent.com/liulei92/aiverse-plugins/main/index.json",
            official = false,
            builtin = true,
            enabled = false,
            description = "liulei92 维护的第三方 AiVerse 插件集合"
        )
    )
}

@Serializable
private data class StoredSource(
    val id: String,
    val name: String,
    val indexUrl: String,
    val lastFetchedAt: Long = 0,
    /** 兼容旧存储：旧版本没有该字段，自添来源视为开启，内置第三方视为关闭。 */
    val enabled: Boolean? = null,
    val builtin: Boolean = false
)

@Serializable
private data class StoredSources(val sources: List<StoredSource> = emptyList())

/**
 * 索引来源的持久化。官方来源永远由宿主常量提供且固定排在最前；内置第三方来源随应用
 * 自带、不可删除，开关状态单独落盘；自定义来源只有一个按行编辑的地址列表，列表顺序就是
 * 商店里各来源条目的叠加顺序。
 */
@Singleton
class PluginIndexSourceRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    val sources: Flow<List<PluginIndexSource>> = context.pluginIndexDataStore.data.map { preferences ->
        val stored = preferences[KEY]?.let { raw ->
            runCatching { PluginIndexJson.decodeFromString<StoredSources>(raw) }.getOrNull()
        } ?: StoredSources()
        val storedById = stored.sources.associateBy { it.id }
        buildList {
            add(
                PluginIndexDefaults.official.copy(
                    lastFetchedAt = storedById[PluginIndexDefaults.OFFICIAL_ID]?.lastFetchedAt ?: 0
                )
            )
            PluginIndexDefaults.builtinThirdParty.forEach { builtin ->
                val persisted = storedById[builtin.id]
                add(
                    builtin.copy(
                        // 内置第三方：首次未写过默认关闭；写过后按用户选择持久化。
                        enabled = persisted?.enabled ?: false,
                        lastFetchedAt = persisted?.lastFetchedAt ?: 0
                    )
                )
            }
            stored.sources
                .filter { it.id != PluginIndexDefaults.OFFICIAL_ID && !it.builtin }
                .map { it.toModel() }
                .forEach(::add)
        }
    }.distinctUntilChanged()

    /**
     * 追加一个自定义来源到列表尾部。
     *
     * 地址非法给 [PluginSourceError.INVALID_URL]，与已有来源（含官方索引、内置第三方）重复给
     * [PluginSourceError.DUPLICATE]；失败时不写盘。自添来源默认即为开启状态。
     */
    suspend fun addSource(rawUrl: String): Result<Unit> {
        val url = runCatching { normalizeIndexUrl(rawUrl) }.getOrNull()
            ?: return Result.failure(PluginSourceException(PluginSourceError.INVALID_URL))
        val custom = sources.first().filterNot { it.official || it.builtin }
        if (isKnownUrl(url) || custom.any { it.indexUrl == url }) {
            return Result.failure(PluginSourceException(PluginSourceError.DUPLICATE))
        }
        return persistCustomSources(custom + newSource(url))
    }

    /**
     * 按规范化地址删除一个自定义来源。
     *
     * 官方 / 内置索引拒绝删除并给 [PluginSourceError.OFFICIAL_IMMUTABLE]；
     * 目标已不存在时视为已删除（幂等成功），避免并发点击报错。
     */
    suspend fun removeSource(indexUrl: String): Result<Unit> {
        val url = runCatching { normalizeIndexUrl(indexUrl) }.getOrNull()
            ?: return Result.failure(PluginSourceException(PluginSourceError.INVALID_URL))
        val current = sources.first()
        val target = current.firstOrNull { it.indexUrl == url }
            ?: return Result.success(Unit)
        if (target.official || target.builtin ||
            target.id == PluginIndexDefaults.OFFICIAL_ID || url == PluginIndexDefaults.OFFICIAL_URL
        ) {
            return Result.failure(PluginSourceException(PluginSourceError.OFFICIAL_IMMUTABLE))
        }
        return persistCustomSources(current.filterNot { !it.official && !it.builtin && it.indexUrl == url })
    }

    /** 开关一个来源；官方来源不可关闭。内置第三方与自定义来源的选择都会落盘。 */
    suspend fun setEnabled(id: String, enabled: Boolean) {
        val current = sources.first().firstOrNull { it.id == id } ?: return
        if (current.official) return
        updateStored { stored ->
            val persisted = stored.sources.firstOrNull { it.id == id }
            val nextEntry = StoredSource(
                id = id,
                name = current.name,
                indexUrl = current.indexUrl,
                lastFetchedAt = persisted?.lastFetchedAt ?: 0,
                enabled = enabled,
                builtin = current.builtin
            )
            val replaced = stored.sources.any { it.id == id }
            stored.copy(
                sources = if (replaced) {
                    stored.sources.map { if (it.id == id) nextEntry else it }
                } else {
                    stored.sources + nextEntry
                }
            )
        }
    }

    /** 记录最近一次成功拉取时间，仅用于离线展示。 */
    suspend fun markFetched(id: String, fetchedAt: Long) {
        updateStored { stored ->
            when {
                stored.sources.any { it.id == id } -> stored.copy(
                    sources = stored.sources.map {
                        if (it.id == id) it.copy(lastFetchedAt = fetchedAt) else it
                    }
                )
                id == PluginIndexDefaults.OFFICIAL_ID -> stored.copy(
                    sources = stored.sources + StoredSource(
                        id = PluginIndexDefaults.OFFICIAL_ID,
                        name = PluginIndexDefaults.OFFICIAL_NAME,
                        indexUrl = PluginIndexDefaults.OFFICIAL_URL,
                        lastFetchedAt = fetchedAt
                    )
                )
                else -> stored
            }
        }
    }

    /**
     * 自定义来源列表的唯一写盘出口：官方 / 内置条目原样保留在最前，其余按给定顺序写回。
     *
     * 按规范化地址复用已有条目，保证 [PluginIndexSource.lastFetchedAt] 不因增删其它来源而丢失。
     */
    private suspend fun persistCustomSources(custom: List<PluginIndexSource>): Result<Unit> = runCatching {
        val existing = sources.first().filterNot { it.official || it.builtin }.associateBy { it.indexUrl }
        val next = custom.map { source -> existing[source.indexUrl] ?: source }
        updateStored { stored ->
            val retained = stored.sources.filter {
                it.id == PluginIndexDefaults.OFFICIAL_ID || it.builtin
            }
            stored.copy(sources = retained + next.map { it.toStored() })
        }
    }

    private fun newSource(indexUrl: String) = PluginIndexSource(
        id = sourceId(indexUrl),
        name = defaultName(indexUrl),
        indexUrl = indexUrl,
        official = false,
        builtin = false,
        enabled = true
    )

    private suspend fun updateStored(block: (StoredSources) -> StoredSources) {
        context.pluginIndexDataStore.edit { preferences ->
            val current = preferences[KEY]?.let { raw ->
                runCatching { PluginIndexJson.decodeFromString<StoredSources>(raw) }.getOrNull()
            } ?: StoredSources()
            preferences[KEY] = PluginIndexJson.encodeToString(block(current))
        }
    }

    private fun StoredSource.toModel() = PluginIndexSource(
        id = id,
        name = name,
        indexUrl = indexUrl,
        official = false,
        builtin = builtin,
        // 旧存储没有 enabled 字段时，自添来源默认开启。
        enabled = enabled ?: true,
        lastFetchedAt = lastFetchedAt
    )

    private fun PluginIndexSource.toStored() = StoredSource(
        id = id,
        name = name,
        indexUrl = indexUrl,
        lastFetchedAt = lastFetchedAt,
        enabled = enabled,
        builtin = builtin
    )

    private fun isKnownUrl(url: String): Boolean {
        if (url == PluginIndexDefaults.OFFICIAL_URL) return true
        return PluginIndexDefaults.builtinThirdParty.any { it.indexUrl == url }
    }

    private companion object {
        val KEY = stringPreferencesKey("sources_json")

        fun normalizeIndexUrl(raw: String): String {
            val text = raw.trim()
            val uri = URI(text)
            require(uri.scheme == "https" || uri.scheme == "http") { "scheme" }
            require(uri.host != null) { "host" }
            require(uri.userInfo == null) { "userInfo" }
            require(!text.contains('#')) { "fragment" }
            return text
        }

        /** 自定义来源没有单独的名称输入，用主机名作展示名。 */
        fun defaultName(indexUrl: String): String =
            runCatching { URI(indexUrl).host }.getOrNull() ?: indexUrl

        fun sourceId(indexUrl: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(indexUrl.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }.take(24)
        }
    }
}
