package com.aiverse.feature.agent.domain.tool.picker

/**
 * 宿主单选选择器的一个选项（issue #483）。
 *
 * @param id 选项稳定标识，选中后原样回传给插件。
 * @param label 选项短标签，主文案。
 * @param description 选项补充说明，可空。
 */
data class PickerOption(
    val id: String,
    val label: String,
    val description: String = ""
)

/**
 * 插件经 `askUser.pick` 发起、挂起等待用户单选的请求。
 *
 * @param id 本次调用唯一标识，用于 resolve 配对。
 * @param title 选择器标题。
 * @param options 可选项；运行时由插件现生成，清单静态 items 仅作兜底。
 * @param sessionId 归属会话 id；多会话并行时用于按会话过滤面板。
 * @param pluginId 发起请求的插件 id，面板标注来源。
 */
data class PendingPicker(
    val id: String,
    val title: String,
    val options: List<PickerOption>,
    val sessionId: String = "",
    val pluginId: String = ""
)

/**
 * 选择器处理结果。
 *
 * @param selected 选中选项的 [PickerOption.id]；取消时为 null。
 * @param canceled 用户关闭/返回/插件停用等未决场景时为 true，插件据此降级，不视为报错。
 */
data class PickerAnswer(
    val selected: String? = null,
    val canceled: Boolean = false
)
