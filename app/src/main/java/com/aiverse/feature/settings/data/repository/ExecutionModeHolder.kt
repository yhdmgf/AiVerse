package com.aiverse.feature.settings.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ThreadContextElement
import kotlinx.coroutines.asContextElement

/**
 * 执行模式的同步缓存：App 启动时从 [ExecutionModeRepository] 读首帧模式缓存到内存，
 * 供各委托层（`DelegatingCommandEngine`/`DelegatingFileAccess`/`DelegatingTerminalSessionProvider`）
 * 每次调用时同步读取，决定转发到本地还是远程实现。
 *
 * 模式切换后（设置页）调 [setMode] 更新缓存，切换即时生效，无需重启。
 */
@Singleton
class ExecutionModeHolder @Inject constructor() {
    private val _mode = MutableStateFlow(ExecutionMode.LOCAL_PROOT)
    val mode: StateFlow<ExecutionMode> = _mode.asStateFlow()
    private val override = ThreadLocal<ExecutionMode?>()

    fun setMode(mode: ExecutionMode) {
        _mode.value = mode
    }

    fun currentMode(): ExecutionMode = override.get() ?: _mode.value

    /** 仅在当前协程内临时覆盖执行模式（例如插件单次请求指定 local/remote 通道），不改全局设置。 */
    fun overrideMode(mode: ExecutionMode): ThreadContextElement<ExecutionMode?> =
        override.asContextElement(mode)
}
