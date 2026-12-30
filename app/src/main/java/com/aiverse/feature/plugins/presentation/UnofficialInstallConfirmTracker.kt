package com.aiverse.feature.plugins.presentation

/** 确认后允许免重复确认的重试窗口：超过 30 秒恢复两步确认。 */
private const val RETRY_WINDOW_MS = 30_000L

/** 清理阈值：只有确认记录累积到一定数量才顺带清过期项，平时不做任何遍历或定时任务。 */
private const val PRUNE_THRESHOLD = 32

/**
 * 非官方插件安装确认的短期免重复确认记录。
 *
 * 只按插件 ID 记录内存时间戳，不写盘、不启动定时器/协程；UI 点击时做一次 O(1) 查表，
 * 过期项在命中或记录量大时顺带移除，避免给手机带来额外负担。
 */
internal class UnofficialInstallConfirmTracker(
    private val retryWindowMs: Long = RETRY_WINDOW_MS
) {
    private val confirmedUntilMs = HashMap<String, Long>()

    fun markConfirmed(pluginId: String, nowMs: Long) {
        confirmedUntilMs[pluginId] = nowMs + retryWindowMs
        if (confirmedUntilMs.size > PRUNE_THRESHOLD) {
            confirmedUntilMs.entries.removeAll { it.value <= nowMs }
        }
    }

    fun canSkip(pluginId: String, nowMs: Long): Boolean {
        val expiresAt = confirmedUntilMs[pluginId] ?: return false
        if (expiresAt > nowMs) return true
        confirmedUntilMs.remove(pluginId)
        return false
    }
}
