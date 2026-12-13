package com.aiverse.core.net

import com.aiverse.BuildConfig
import java.security.MessageDigest
import java.util.Base64
import okhttp3.Interceptor
import okhttp3.Response

/**
 * 自建 GitHub 加速镜像 `gh.qlyyz.xyz` 的接入。
 *
 * 镜像按 `BASE + 原始 GitHub 地址` 转发。
 */
object GhProxy {
    /** 默认镜像前缀：末尾斜杠必需，`BASE + url` 才是合法地址。 */
    const val BASE = "https://gh.qlyyz.xyz/"

    /** 镜像主机名。地址改写以它为准，用户手填带/不带尾斜杠均能命中。 */
    const val HOST = "gh.qlyyz.xyz"

    private const val APP_ID = "AiVerse"

    private val EMPTY_BODY_DIGEST: String = sha256Hex(ByteArray(0))

    /** 构建期注入的是碎片，首次用到时拼回整把钥匙；没配置时为空串。 */
    private val secret: String by lazy { assembleSecret(BuildConfig.GH_PROXY_SEGMENTS.toList()) }

    /** 未配置时跳过，请求走直连。 */
    val enabled: Boolean get() = secret.isNotBlank()

    /**
     * 把 GitHub 原始地址改写成镜像地址。已是镜像地址、非 http(s)、或未配置时原样返回。
     */
    fun rewrite(url: String): String {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return url
        if (url.startsWith(BASE)) return url
        if (url.contains("://$HOST/")) return url
        return BASE + url
    }

    /** 请求头；[nowSeconds] 仅测试注入固定时间用。 */
    fun headers(
        method: String,
        encodedPath: String,
        nowSeconds: Long = System.currentTimeMillis() / 1000
    ): Map<String, String> {
        val timestamp = nowSeconds.toString()
        val payload = APP_ID + timestamp + method.uppercase() + encodedPath + EMPTY_BODY_DIGEST + secret
        val signature = Base64.getEncoder().encodeToString(sha256(payload.toByteArray()))
        return mapOf(
            "X-AppId" to APP_ID,
            // 版本号随请求发出：服务端据此挑选验签用的密钥，也用于版本白名单。
            "X-App-Version" to BuildConfig.VERSION_CODE.toString(),
            "X-Timestamp" to timestamp,
            "X-Signature" to signature
        )
    }

    /**
     * 给所有发往 [HOST] 的请求加头。**必须用 `addNetworkInterceptor` 挂载**：
     * Release 资产下载会二次跳转，第二跳 path 已经变了，应用层拦截器每次 Call 只跑一次，
     * 覆盖不到；网络层拦截器逐跳执行才有效。
     */
    val networkInterceptor: Interceptor = Interceptor { chain ->
        val request = chain.request()
        if (!enabled || request.url.host != HOST) {
            chain.proceed(request)
        } else {
            val builder = request.newBuilder()
            headers(request.method, request.url.encodedPath).forEach { (name, value) ->
                builder.header(name, value)
            }
            chain.proceed(builder.build())
        }
    }

    /**
     * 段内掩码：与 `app/build.gradle.kts` 的 `maskNibble` 必须逐位一致，改一边就得同步另一边。
     */
    internal fun maskNibble(seg: Int, pos: Int): Int = (5 + seg * 7 + pos * 3) and 0xF

    /**
     * 把「原索引:掩码段」的碎片还原成整把密钥：按索引排序，再逐字符异或回掩码。
     * 索引或内容不合法（构建期没注入、被人为改过）时返回空串，等同未配置。
     */
    internal fun assembleSecret(segments: List<String>): String =
        segments
            .mapNotNull { item ->
                val split = item.indexOf(':')
                if (split <= 0) return@mapNotNull null
                val index = item.substring(0, split).toIntOrNull() ?: return@mapNotNull null
                index to item.substring(split + 1)
            }
            .sortedBy { it.first }
            .joinToString("") { (index, masked) ->
                masked.mapIndexed { pos, c ->
                    val nibble = c.digitToIntOrNull(16) ?: return ""
                    "%x".format(nibble xor maskNibble(index, pos))
                }.joinToString("")
            }

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun sha256Hex(bytes: ByteArray): String =
        sha256(bytes).joinToString("") { "%02x".format(it) }
}
