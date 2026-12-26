package com.aiverse.feature.plugins.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** 读取 `contributes.modes`：模式提示词、工具过滤与安全的基础模式映射。 */
internal fun PluginManifestReader.readModes(raw: JsonElement?, path: String): List<PluginModeRef>? {
    if (raw == null) return emptyList()
    val array = raw as? JsonArray ?: return null.also { invalid(path) }
    if (array.size > MAX_MODES) return null.also { invalid(path) }
    val result = mutableListOf<PluginModeRef>()
    var ok = true
    array.forEachIndexed { index, element ->
        val itemPath = "$path[$index]"
        val item = element as? JsonObject
        if (item == null) {
            invalid(itemPath)
            ok = false
            return@forEachIndexed
        }
        item.keys.filter { it !in MODE_KEYS }.forEach {
            err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
            ok = false
        }
        val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
        if (item["id"] == null) missing("$itemPath.id") else if (id == null) invalid("$itemPath.id")
        if (id == null) ok = false

        val name = item["name"]?.let { parseLocalized(it, "$itemPath.name", MAX_NAME) }
            ?: run {
                if (item["name"] != null) invalid("$itemPath.name")
                null
            }
        if (name == null) ok = false

        val descriptionRaw = item["description"]
        val description = if (descriptionRaw == null) {
            LocalizedText.single("")
        } else {
            parseLocalized(descriptionRaw, "$itemPath.description", MAX_DESCRIPTION, allowNewlines = true)
                ?: run {
                    ok = false
                    null
                }
        }
        val iconRaw = item["icon"]?.stringOrNull()?.trim()
        val icon = when {
            iconRaw == null && item["icon"] == null -> "sliders"
            iconRaw != null && BUILTIN_ICON.matches(iconRaw) -> iconRaw
            else -> {
                invalid("$itemPath.icon")
                ok = false
                "sliders"
            }
        }
        val baseModeRaw = item["baseMode"]?.stringOrNull()?.trim()?.lowercase()
        val baseMode = when {
            baseModeRaw == null && item["baseMode"] == null -> PluginModeBaseModes.BUILD
            baseModeRaw != null && baseModeRaw in PluginModeBaseModes.ALL -> baseModeRaw
            else -> {
                invalid("$itemPath.baseMode")
                ok = false
                PluginModeBaseModes.BUILD
            }
        }
        val prompt = if (item["prompt"] == null) {
            null
        } else {
            val rawPrompt = item["prompt"]?.stringOrNull()?.trim()
            if (rawPrompt != null && PluginManifestParser.isSafeRelativePath(rawPrompt) &&
                rawPrompt.endsWith(".md", ignoreCase = true)
            ) {
                rawPrompt
            } else {
                invalid("$itemPath.prompt")
                ok = false
                null
            }
        }
        val allow = readModeToolList(item["toolsAllow"], "$itemPath.toolsAllow")
        val deny = readModeToolList(item["toolsDeny"], "$itemPath.toolsDeny")
        if (allow == null || deny == null) ok = false
        if (ok && id != null && name != null && description != null && allow != null && deny != null) {
            if (result.any { it.id == id }) {
                err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                ok = false
            } else {
                result += PluginModeRef(
                    id = id,
                    name = name,
                    description = description,
                    icon = icon,
                    baseMode = baseMode,
                    prompt = prompt,
                    toolsAllow = allow,
                    toolsDeny = deny
                )
            }
        }
    }
    return if (ok) result else null
}

private fun PluginManifestReader.readModeToolList(raw: JsonElement?, path: String): List<String>? {
    if (raw == null) return emptyList()
    val array = raw as? JsonArray ?: return null.also { invalid(path) }
    if (array.size > MAX_MODE_TOOLS) return null.also { invalid(path) }
    val result = LinkedHashSet<String>()
    var ok = true
    array.forEachIndexed { index, element ->
        val text = element.stringOrNull()?.trim()
        if (text == null || !MODE_TOOL_NAME.matches(text)) {
            invalid("$path[$index]")
            ok = false
            return@forEachIndexed
        }
        result += text
    }
    return if (ok) result.toList() else null
}
