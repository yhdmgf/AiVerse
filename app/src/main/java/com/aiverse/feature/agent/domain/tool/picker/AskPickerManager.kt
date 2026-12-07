package com.aiverse.feature.agent.domain.tool.picker

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 插件宿主单选选择器（`askUser.pick`，issue #483）的 park-and-resume 流程。
 *
 * 镜像 [com.aiverse.feature.agent.domain.tool.question.AskUserQuestionManager]：
 * 按请求 id 维护待决表，多会话并行互不阻塞；插件侧调用 [awaitPick] 挂起，
 * UI 侧观察 [pendingPicker] 渲染单选面板，用户选择后 [resolve] 唤醒插件侧。
 *
 * 页面关闭 / WebView 销毁 / 插件停用等未决场景由 [cancelAll] 统一 settle 成 `canceled`，
 * 不向插件抛 reject。
 */
@Singleton
class AskPickerManager @Inject constructor() {

    private val pending = LinkedHashMap<String, Entry>()
    private val lock = Any()

    /** 弹窗展示用：当前应展示的单个请求（取最早进入的），解决后自动切到下一个。 */
    private val _pendingPicker = MutableStateFlow<PendingPicker?>(null)
    val pendingPicker: StateFlow<PendingPicker?> = _pendingPicker.asStateFlow()

    /** 插件侧调用：发起选择请求，挂起等待用户选择。 */
    suspend fun awaitPick(request: PendingPicker): PickerAnswer {
        val decision = CompletableDeferred<PickerAnswer>()
        synchronized(lock) {
            pending[request.id] = Entry(request, decision)
            publish()
        }
        try {
            return decision.await()
        } finally {
            synchronized(lock) {
                pending.remove(request.id)
                publish()
            }
        }
    }

    /** UI 侧调用：用户完成选择后回传结果，唤醒对应 id 的挂起请求。 */
    fun resolve(id: String, answer: PickerAnswer) {
        val entry = synchronized(lock) { pending[id] } ?: return
        entry.decision.complete(answer)
    }

    /** 未决兜底：把所有待决请求统一 settle 成 canceled（销毁 / 停用 / 切工作区等）。 */
    fun cancelAll() {
        synchronized(lock) {
            pending.values.forEach { it.decision.complete(PickerAnswer(canceled = true)) }
            pending.clear()
            publish()
        }
    }

    /** 取某会话当前的待决请求（停止单个会话时用，避免误取其它会话）。 */
    fun pendingForSession(sessionId: String): PendingPicker? =
        synchronized(lock) { pending.values.firstOrNull { it.request.sessionId == sessionId }?.request }

    /**
     * 撤销某插件的待决请求并 settle 成 `canceled`。
     *
     * 用于插件侧的调用已经超时/失败、不可能再收到结果的场景：此时面板若继续挂着，
     * 用户选了也没人接，只会挡住后续请求。
     */
    fun cancelForPlugin(pluginId: String) {
        synchronized(lock) {
            val targets = pending.values.filter { it.request.pluginId == pluginId }
            if (targets.isEmpty()) return
            targets.forEach {
                pending.remove(it.request.id)
                it.decision.complete(PickerAnswer(canceled = true))
            }
            publish()
        }
    }

    private fun publish() {
        _pendingPicker.value = pending.values.firstOrNull()?.request
    }

    private class Entry(
        val request: PendingPicker,
        val decision: CompletableDeferred<PickerAnswer>
    )
}
