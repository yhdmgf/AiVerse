package com.aiverse.feature.settings.data.local

import android.content.Context
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.settings.domain.model.ModelMetadata
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 模型列表接口自带的元数据持久层（「渠道:模型」复合键）。
 *
 * 拉取模型时把接口声明的上下文/能力落盘，让发送消息时的单条 [com.aiverse.feature.settings.data.remote.ModelMetadataService.resolve]
 * 也能用上——此前接口元数据只存在设置页内存里，重启或换页面后运行期只能回退目录/默认 128K。
 * 优先级低于用户自定义元数据，高于内置目录。
 */
@Singleton
class FetchedModelMetadataStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    suspend fun all(): Map<String, ModelMetadata> = mutex.withLock {
        withContext(Dispatchers.IO) { read() }
    }

    suspend fun get(providerId: String, model: String): ModelMetadata? =
        all()[key(providerId, model)]

    /** 用一次拉取的结果整体替换该渠道的接口层元数据；其他渠道不受影响。 */
    suspend fun replaceProvider(providerId: String, metadata: Map<String, ModelMetadata>) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val prefix = "$providerId:"
            val map = read().toMutableMap()
            map.keys.removeAll { it.startsWith(prefix) }
            metadata.forEach { (model, meta) -> map[key(providerId, model)] = meta }
            write(map)
        }
    }

    /** 某个渠道的接口层元数据（键去渠道前缀），供批量解析一次读盘。 */
    suspend fun forProvider(providerId: String): Map<String, ModelMetadata> {
        val prefix = "$providerId:"
        return all()
            .filterKeys { it.startsWith(prefix) }
            .mapKeys { (key, _) -> key.removePrefix(prefix) }
    }

    /** 删除一个渠道的全部接口层元数据；提供商被删时调用，避免同 id 重建后沿用旧窗口。 */
    suspend fun removeProvider(providerId: String) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val prefix = "$providerId:"
            val map = read().toMutableMap()
            if (map.keys.removeAll { it.startsWith(prefix) }) write(map)
        }
    }

    private fun key(providerId: String, model: String): String = "$providerId:$model"

    private fun read(): Map<String, ModelMetadata> {
        val f = file()
        if (!f.isFile) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, ModelMetadata>>(f.readText(Charsets.UTF_8))
        }.getOrElse {
            FileLogger.w(TAG, "读取接口模型元数据失败", it)
            emptyMap()
        }
    }

    private fun write(map: Map<String, ModelMetadata>) {
        runCatching {
            val text = json.encodeToString(map)
            val target = file()
            val tmp = File(target.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(text, Charsets.UTF_8)
            try {
                // 先写临时文件再原子替换，避免写到一半崩溃留下坏 JSON
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: Exception) {
                // 个别文件系统不支持原子移动，退回直接覆盖；写入失败也要清掉临时文件
                try {
                    target.writeText(text, Charsets.UTF_8)
                } finally {
                    tmp.delete()
                }
            }
        }.onFailure {
            FileLogger.w(TAG, "写入接口模型元数据失败", it)
        }
    }

    private fun file(): File = File(context.filesDir, FILE_NAME)

    private companion object {
        const val TAG = "FetchedModelMetadataStore"
        const val FILE_NAME = "fetched-model-metadata.json"
    }
}