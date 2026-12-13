package com.aiverse.core.net

import com.aiverse.BuildConfig
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Test

class GhProxyTest {

    /** 固定向量：8 段乱序 + 掩码，按索引还原后必须还是同一把 64 位密钥。 */
    @Test
    fun assembleSecret_restores_shuffled_segments() {
        val segments = listOf(
            "3:24a8a420",
            "0:599d511d",
            "7:e064e864",
            "1:468e460e",
            "6:f37bfb73",
            "2:37bfb73f",
            "5:024a8a42",
            "4:15599551"
        )

        assertEquals(SECRET, GhProxy.assembleSecret(segments))
    }

    /** 没注入密钥（本地构建、fork PR）时拼出来是空串，等同于未配置，请求走直连。 */
    @Test
    fun assembleSecret_empty_when_not_injected() {
        assertEquals("", GhProxy.assembleSecret(emptyList()))
    }

    /** 碎片被改坏（缺索引、非十六进制）时不抛异常，返回空串让调用方退回直连。 */
    @Test
    fun assembleSecret_empty_when_segments_corrupted() {
        assertEquals("", GhProxy.assembleSecret(listOf("no-index", "1:zzzz", ":1234")))
    }

    /** 请求头：AppId 固定、版本号取 BuildConfig、签名是 SHA-256 的 Base64（32 字节 → 44 字符）。 */
    @Test
    fun headers_carry_app_id_version_and_signature() {
        val headers = GhProxy.headers("get", "/repos/x/y/releases/download/v1/a.apk", nowSeconds = 1765600000L)

        assertEquals("AiVerse", headers["X-AppId"])
        assertEquals(BuildConfig.VERSION_CODE.toString(), headers["X-App-Version"])
        assertEquals("1765600000", headers["X-Timestamp"])
        assertEquals(32, Base64.getDecoder().decode(headers["X-Signature"]).size)
    }

    private companion object {
        const val SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    }
}
