package com.aiverse.feature.plugins.domain

import com.aiverse.core.theme.ChatBubbleStyle
import com.aiverse.core.theme.PluginStyleColorTokens
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * 样式令牌的字段级合并与 JSON 编解码。
 *
 * 清单里的 `contributes.styleTokens` 是静态声明，装上就固定；插件配置页想让使用者用滑块自己调
 * 就必须能写一份「运行时覆盖值」，落盘在插件自己的数据目录里。这里负责两件事：
 *
 * 1. 覆盖值与清单声明按字段合并（覆盖优先，清单兜底），语义与 [PluginStyleTokensRef.mergeStyleTokens]
 *    的「第一个非 null 生效」一致，只是优先级来源不同；
 * 2. 覆盖值的 JSON 读写。字段名、取值范围、颜色写法与清单完全对齐——写进覆盖文件的值要能通过
 *    清单那套校验，否则宿主渲染时会拿到一个清单永远不可能出现的值。
 *
 * 校验失败抛 [PluginHostException]，`code` 用桥的通用错误码，`message` 指出具体字段。
 */
object PluginStyleTokenCodec {

    /** 圆角类：dp。 */
    val RADIUS_RANGE = 0..48

    /** 透明度类：百分比。 */
    val OPACITY_RANGE = 10..100

    /** 输入框最小高度：dp。 */
    val SIZE_RANGE = 0..160

    /** 输入框阴影：dp。 */
    val SHADOW_RANGE = 0..40

    /** 数值类字段与取值范围；颜色字段不在此表。 */
    val NUMERIC_KEYS: Map<String, IntRange> = mapOf(
        "chatInputRadius" to RADIUS_RANGE,
        "cardRadius" to RADIUS_RANGE,
        "buttonRadius" to RADIUS_RANGE,
        "fieldRadius" to RADIUS_RANGE,
        "bubbleRadius" to RADIUS_RANGE,
        "imageRadius" to RADIUS_RANGE,
        "userBubbleOpacity" to OPACITY_RANGE,
        "assistantBubbleOpacity" to OPACITY_RANGE,
        "chatPanelOpacity" to OPACITY_RANGE,
        "topBarOpacity" to OPACITY_RANGE,
        "drawerOpacity" to OPACITY_RANGE,
        "chatInputMinHeight" to SIZE_RANGE,
        "chatInputShadow" to SHADOW_RANGE
    )

    /** 颜色字段：语义令牌名或 `#RRGGBB` / `#AARRGGBB`。 */
    val COLOR_KEYS: Set<String> = setOf(
        "bubbleUserColor",
        "bubbleUserTextColor",
        "topBarColor",
        "topBarTextColor",
        "drawerColor",
        "drawerTextColor",
        "iconColor"
    )

    /** 气泡样式字段：取 ChatBubbleStyle 的样式 id（如 `comic`、`no_bubble`）。 */
    val BUBBLE_STYLE_KEYS: Set<String> = setOf(
        "userBubbleStyle",
        "assistantBubbleStyle"
    )

    /** 覆盖文件与桥参数允许出现的全部键。 */
    val ALL_KEYS: Set<String> = NUMERIC_KEYS.keys + COLOR_KEYS + BUBBLE_STYLE_KEYS

    /** 一个字段都没填：等价于「没有覆盖」，调用方应清除落盘文件。 */
    fun isBlank(tokens: PluginStyleTokensRef): Boolean = toJson(tokens).isEmpty()

    /** 覆盖值优先、清单声明兜底，逐字段取第一个非 null。 */
    fun mergeOver(
        base: PluginStyleTokensRef?,
        override: PluginStyleTokensRef?
    ): PluginStyleTokensRef {
        if (base == null) return override ?: PluginStyleTokensRef.empty()
        if (override == null) return base
        fun pick(a: Int?, b: Int?): Int? = b ?: a
        fun pickText(a: String?, b: String?): String? = b ?: a
        return PluginStyleTokensRef(
            chatInputRadius = pick(base.chatInputRadius, override.chatInputRadius),
            cardRadius = pick(base.cardRadius, override.cardRadius),
            buttonRadius = pick(base.buttonRadius, override.buttonRadius),
            fieldRadius = pick(base.fieldRadius, override.fieldRadius),
            bubbleRadius = pick(base.bubbleRadius, override.bubbleRadius),
            imageRadius = pick(base.imageRadius, override.imageRadius),
            userBubbleOpacity = pick(base.userBubbleOpacity, override.userBubbleOpacity),
            assistantBubbleOpacity = pick(base.assistantBubbleOpacity, override.assistantBubbleOpacity),
            chatPanelOpacity = pick(base.chatPanelOpacity, override.chatPanelOpacity),
            topBarOpacity = pick(base.topBarOpacity, override.topBarOpacity),
            drawerOpacity = pick(base.drawerOpacity, override.drawerOpacity),
            bubbleUserColor = pickText(base.bubbleUserColor, override.bubbleUserColor),
            bubbleUserTextColor = pickText(base.bubbleUserTextColor, override.bubbleUserTextColor),
            userBubbleStyle = pickText(base.userBubbleStyle, override.userBubbleStyle),
            assistantBubbleStyle = pickText(base.assistantBubbleStyle, override.assistantBubbleStyle),
            topBarColor = pickText(base.topBarColor, override.topBarColor),
            topBarTextColor = pickText(base.topBarTextColor, override.topBarTextColor),
            drawerColor = pickText(base.drawerColor, override.drawerColor),
            drawerTextColor = pickText(base.drawerTextColor, override.drawerTextColor),
            iconColor = pickText(base.iconColor, override.iconColor),
            chatInputMinHeight = pick(base.chatInputMinHeight, override.chatInputMinHeight),
            chatInputShadow = pick(base.chatInputShadow, override.chatInputShadow)
        )
    }

    /** 只把有值的字段写出来；空令牌得到空对象。 */
    fun toJson(tokens: PluginStyleTokensRef): JsonObject = buildJsonObject {
        tokens.chatInputRadius?.let { put("chatInputRadius", it) }
        tokens.cardRadius?.let { put("cardRadius", it) }
        tokens.buttonRadius?.let { put("buttonRadius", it) }
        tokens.fieldRadius?.let { put("fieldRadius", it) }
        tokens.bubbleRadius?.let { put("bubbleRadius", it) }
        tokens.imageRadius?.let { put("imageRadius", it) }
        tokens.userBubbleOpacity?.let { put("userBubbleOpacity", it) }
        tokens.assistantBubbleOpacity?.let { put("assistantBubbleOpacity", it) }
        tokens.chatPanelOpacity?.let { put("chatPanelOpacity", it) }
        tokens.topBarOpacity?.let { put("topBarOpacity", it) }
        tokens.drawerOpacity?.let { put("drawerOpacity", it) }
        tokens.bubbleUserColor?.let { put("bubbleUserColor", it) }
        tokens.bubbleUserTextColor?.let { put("bubbleUserTextColor", it) }
        tokens.userBubbleStyle?.let { put("userBubbleStyle", it) }
        tokens.assistantBubbleStyle?.let { put("assistantBubbleStyle", it) }
        tokens.topBarColor?.let { put("topBarColor", it) }
        tokens.topBarTextColor?.let { put("topBarTextColor", it) }
        tokens.drawerColor?.let { put("drawerColor", it) }
        tokens.drawerTextColor?.let { put("drawerTextColor", it) }
        tokens.iconColor?.let { put("iconColor", it) }
        tokens.chatInputMinHeight?.let { put("chatInputMinHeight", it) }
        tokens.chatInputShadow?.let { put("chatInputShadow", it) }
    }

    /**
     * 解析覆盖值。未知键、类型不对、越界、颜色非法都会抛 `PARAM_INVALID` 并指出字段名，
     * 不做「静默丢弃坏字段」——使用者调了半天没生效，比报错更难排查。
     */
    fun fromJson(obj: JsonObject): PluginStyleTokensRef {
        obj.keys.firstOrNull { it !in ALL_KEYS }?.let {
            throw PluginHostException("PARAM_INVALID", "不支持的样式字段: $it")
        }
        fun readInt(key: String): Int? {
            val element = obj[key] ?: return null
            val primitive = element as? JsonPrimitive
                ?: throw PluginHostException("PARAM_INVALID", "$key 必须是整数")
            if (primitive.isString) throw PluginHostException("PARAM_INVALID", "$key 必须是整数，不能是字符串")
            val value = primitive.intOrNull
                ?: throw PluginHostException("PARAM_INVALID", "$key 必须是整数")
            val range = NUMERIC_KEYS.getValue(key)
            if (value !in range) {
                throw PluginHostException("PARAM_INVALID", "$key 超出范围 ${range.first}–${range.last}: $value")
            }
            return value
        }

        fun readColor(key: String): String? {
            val element = obj[key] ?: return null
            val value = (element as? JsonPrimitive)?.contentOrNull?.trim()
            if (value.isNullOrEmpty() || !PluginStyleColorTokens.isValidColor(value)) {
                throw PluginHostException(
                    "PARAM_INVALID",
                    "$key 必须是语义令牌名或 #RRGGBB / #AARRGGBB: ${value ?: ""}"
                )
            }
            return value
        }

        fun readBubbleStyle(key: String): String? {
            val element = obj[key] ?: return null
            val value = (element as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            if (value == null || !ChatBubbleStyle.isValidId(value)) {
                throw PluginHostException(
                    "PARAM_INVALID",
                    "$key 必须是有效的聊天气泡样式 id（${ChatBubbleStyle.entries.joinToString("、") { it.id }}）: ${value ?: ""}"
                )
            }
            return value
        }

        return PluginStyleTokensRef(
            chatInputRadius = readInt("chatInputRadius"),
            cardRadius = readInt("cardRadius"),
            buttonRadius = readInt("buttonRadius"),
            fieldRadius = readInt("fieldRadius"),
            bubbleRadius = readInt("bubbleRadius"),
            imageRadius = readInt("imageRadius"),
            userBubbleOpacity = readInt("userBubbleOpacity"),
            assistantBubbleOpacity = readInt("assistantBubbleOpacity"),
            chatPanelOpacity = readInt("chatPanelOpacity"),
            topBarOpacity = readInt("topBarOpacity"),
            drawerOpacity = readInt("drawerOpacity"),
            bubbleUserColor = readColor("bubbleUserColor"),
            bubbleUserTextColor = readColor("bubbleUserTextColor"),
            userBubbleStyle = readBubbleStyle("userBubbleStyle"),
            assistantBubbleStyle = readBubbleStyle("assistantBubbleStyle"),
            topBarColor = readColor("topBarColor"),
            topBarTextColor = readColor("topBarTextColor"),
            drawerColor = readColor("drawerColor"),
            drawerTextColor = readColor("drawerTextColor"),
            iconColor = readColor("iconColor"),
            chatInputMinHeight = readInt("chatInputMinHeight"),
            chatInputShadow = readInt("chatInputShadow")
        )
    }
}