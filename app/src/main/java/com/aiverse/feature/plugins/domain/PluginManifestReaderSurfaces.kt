package com.aiverse.feature.plugins.domain

import com.aiverse.core.theme.ChatBubbleStyle
import com.aiverse.core.theme.PluginStyleColorTokens
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.domain.newmodel.PluginSheetHeight
import java.net.URI
import java.net.URISyntaxException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

// 从 PluginManifestReader 拆出的扩展函数：Provider、Overlay、样式、工作区工具与 UI 条目

    /** 缺省表示不使用 Shizuku；声明只需给出用途。 */
    internal fun PluginManifestReader.readShizuku(raw: JsonElement?, path: String): PluginShizukuRef? {
        if (raw == null) return null
        val obj = raw as? JsonObject ?: return null.also { invalid(path) }
        obj.keys.filter { it !in SHIZUKU_KEYS }.forEach {
            err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
        }
        val purpose = obj["purpose"]?.stringOrNull()?.trim()
        if (purpose.isNullOrEmpty() || purpose.length > MAX_SHIZUKU_PURPOSE) {
            invalid("$path.purpose")
            return null
        }
        return PluginShizukuRef(purpose)
    }

    /** 缺省表示不使用 SSH 桥；声明只需给出用途，展示在使用者授权界面。 */
    internal fun PluginManifestReader.readSsh(raw: JsonElement?, path: String): PluginSshRef? {
        if (raw == null) return null
        val obj = raw as? JsonObject ?: return null.also { invalid(path) }
        obj.keys.filter { it !in SSH_KEYS }.forEach {
            err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
        }
        val purpose = obj["purpose"]?.stringOrNull()?.trim()
        if (purpose.isNullOrEmpty() || purpose.length > MAX_SSH_PURPOSE) {
            invalid("$path.purpose")
            return null
        }
        return PluginSshRef(purpose)
    }

    /** 缺省表示不接收备份事件；声明只需给出用途，展示在使用者授权界面。 */
    internal fun PluginManifestReader.readBackup(raw: JsonElement?, path: String): PluginBackupRef? {
        if (raw == null) return null
        val obj = raw as? JsonObject ?: return null.also { invalid(path) }
        obj.keys.filter { it !in BACKUP_KEYS }.forEach {
            err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
        }
        val purpose = obj["purpose"]?.stringOrNull()?.trim()
        if (purpose.isNullOrEmpty() || purpose.length > MAX_BACKUP_PURPOSE) {
            invalid("$path.purpose")
            return null
        }
        return PluginBackupRef(purpose)
    }

    /** 缺省表示不调用使用者供应商；声明只需给出用途，安装预览会展示。 */
    internal fun PluginManifestReader.readModelAccess(raw: JsonElement?, path: String): PluginModelAccessRef? {
        if (raw == null) return null
        val obj = raw as? JsonObject ?: return null.also { invalid(path) }
        obj.keys.filter { it !in MODEL_ACCESS_KEYS }.forEach {
            err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
        }
        val purpose = obj["purpose"]?.stringOrNull()?.trim()
        if (purpose.isNullOrEmpty() || purpose.length > MAX_MODEL_ACCESS_PURPOSE) {
            invalid("$path.purpose")
            return null
        }
        return PluginModelAccessRef(purpose)
    }

    /**
     * `contributes.providers`：每项声明一条「插件自带网关」的供应商记录。
     *
     * 只允许 OpenAI 兼容格式（与 schema 一致）；地址必须是绝对 http(s) 且不带账号信息，
     * 否则宿主会把请求发到清单控制不了的地方。局部 ID 在单份清单内唯一。
     */
    internal fun PluginManifestReader.readProviders(raw: JsonElement?, path: String): List<PluginProviderRef>? {
        if (raw == null) return emptyList()
        val array = raw as? JsonArray ?: return null.also { invalid(path) }
        if (array.size > MAX_PROVIDERS) return null.also { invalid(path) }
        val result = mutableListOf<PluginProviderRef>()
        var ok = true
        array.forEachIndexed { index, element ->
            val itemPath = "$path[$index]"
            val item = element as? JsonObject
            if (item == null) {
                invalid(itemPath)
                ok = false
                return@forEachIndexed
            }
            item.keys.filter { it !in PROVIDER_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                ok = false
            }
            val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
            val name = item["name"]?.let { parseLocalized(it, "$itemPath.name", MAX_NAME) }
            val description = item["description"]?.let {
                parseLocalized(it, "$itemPath.description", MAX_DESCRIPTION)
            }
            val format = item["format"]?.stringOrNull()
            val baseUrl = item["baseUrl"]?.stringOrNull()?.trim()
                ?.takeIf { it.length <= MAX_PROVIDER_BASE_URL && isHttpUrl(it) }
            if (id == null) { invalid("$itemPath.id"); ok = false }
            if (name == null) { invalid("$itemPath.name"); ok = false }
            if (description == null) { invalid("$itemPath.description"); ok = false }
            if (format != PluginProviderFormats.OPENAI) { invalid("$itemPath.format"); ok = false }
            if (baseUrl == null) { invalid("$itemPath.baseUrl"); ok = false }
            if (id != null && result.any { it.id == id }) {
                err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                ok = false
            }
            if (id != null && name != null && description != null && baseUrl != null &&
                format == PluginProviderFormats.OPENAI && result.none { it.id == id }
            ) {
                result += PluginProviderRef(
                    id = id,
                    name = name,
                    description = description,
                    format = PluginProviderFormats.OPENAI,
                    baseUrl = baseUrl
                )
            }
        }
        return if (ok) result else null
    }

    internal fun PluginManifestReader.readOverlay(raw: JsonElement?, path: String): PluginOverlayRef? {
        if (raw == null) return null
        val obj = raw as? JsonObject ?: return null.also { invalid(path) }
        var ok = true
        obj.keys.filter { it !in OVERLAY_KEYS }.forEach {
            err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
            ok = false
        }
        val purpose = obj["purpose"]?.stringOrNull()?.trim()
        if (purpose.isNullOrEmpty() || purpose.length > MAX_OVERLAY_PURPOSE) {
            invalid("$path.purpose")
            ok = false
        }
        val surfaces = mutableListOf<PluginOverlaySurfaceRef>()
        val rawSurfaces = obj["surfaces"]
        if (rawSurfaces != null) {
            val array = rawSurfaces as? JsonArray
            if (array == null) {
                invalid("$path.surfaces")
                ok = false
            } else if (array.size > MAX_OVERLAY_SURFACES) {
                invalid("$path.surfaces")
                ok = false
            } else {
                val seen = mutableSetOf<String>()
                array.forEachIndexed { index, element ->
                    val itemPath = "$path.surfaces[$index]"
                    val item = element as? JsonObject
                    if (item == null) {
                        invalid(itemPath)
                        ok = false
                        return@forEachIndexed
                    }
                    item.keys.filter { it !in OVERLAY_SURFACE_KEYS }.forEach {
                        err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                        ok = false
                    }
                    val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
                    if (id == null || !seen.add(id)) {
                        invalid("$itemPath.id")
                        ok = false
                    }
                    val page = item["page"]?.stringOrNull()?.trim()
                    val isHtml = page != null && (
                        page.endsWith(".html", ignoreCase = true) || page.endsWith(".htm", ignoreCase = true)
                        )
                    if (page == null || !PluginManifestParser.isSafeRelativePath(page) || !isHtml) {
                        invalid("$itemPath.page")
                        ok = false
                    }
                    val widthRaw = item["width"]
                    val width = if (widthRaw == null) {
                        240
                    } else {
                        (widthRaw as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
                            ?: run { invalid("$itemPath.width"); ok = false; 0 }
                    }
                    val heightRaw = item["height"]
                    val height = if (heightRaw == null) {
                        320
                    } else {
                        (heightRaw as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
                            ?: run { invalid("$itemPath.height"); ok = false; 0 }
                    }
                    if (width !in MIN_OVERLAY_EDGE..MAX_OVERLAY_WIDTH ||
                        height !in MIN_OVERLAY_EDGE..MAX_OVERLAY_HEIGHT
                    ) {
                        invalid("$itemPath.size")
                        ok = false
                    }
                    val draggableRaw = item["draggable"]
                    val draggable = if (draggableRaw == null) {
                        true
                    } else {
                        (draggableRaw as? JsonPrimitive)?.booleanOrNull
                            ?: run { invalid("$itemPath.draggable"); ok = false; false }
                    }
                    val snapRaw = item["snap"]
                    val snap = if (snapRaw == null) {
                        PluginOverlaySnap.NONE
                    } else {
                        (snapRaw as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                            ?.takeIf { it in PluginOverlaySnap.ALL }
                            ?: run { invalid("$itemPath.snap"); ok = false; PluginOverlaySnap.NONE }
                    }
                    if (id != null && page != null) {
                        surfaces += PluginOverlaySurfaceRef(id, page, width, height, draggable, snap)
                    }
                }
            }
        }
        if (surfaces.isEmpty()) {
            invalid("$path.surfaces")
            ok = false
        }
        return if (ok && purpose != null) PluginOverlayRef(purpose, surfaces) else null
    }

    /** 缺省表示不改外观；每个字段独立可选，越界数值与非法颜色均拒绝。 */
    internal fun PluginManifestReader.readStyleTokens(raw: JsonElement?, path: String): PluginStyleTokensRef? {
        if (raw == null) return null
        val obj = raw as? JsonObject ?: return null.also { invalid(path) }
        var ok = true
        obj.keys.filter { it !in STYLE_TOKEN_KEYS }.forEach {
            err(PluginErrorCode.UNSUPPORTED_FIELD, "$path.$it")
            ok = false
        }
        var radius: Int? = null
        var card: Int? = null
        var button: Int? = null
        var field: Int? = null
        var bubble: Int? = null
        var image: Int? = null
        var userOpacity: Int? = null
        var assistantOpacity: Int? = null
        var panelOpacity: Int? = null
        var topBarOpacity: Int? = null
        var drawerOpacity: Int? = null
        var bubbleUser: String? = null
        var bubbleUserText: String? = null
        var userBubbleStyle: String? = null
        var assistantBubbleStyle: String? = null
        var topBar: String? = null
        var topBarText: String? = null
        var drawer: String? = null
        var drawerText: String? = null
        var icon: String? = null
        var inputMinHeight: Int? = null
        var inputShadow: Int? = null
        for ((key, element) in obj) {
            val fieldPath = "$path.$key"
            when {
                key in STYLE_TOKEN_RANGES -> {
                    val value = (element as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
                    if (value == null || value !in STYLE_TOKEN_RANGES.getValue(key)) {
                        invalid(fieldPath)
                        ok = false
                    } else {
                        when (key) {
                            "chatInputRadius" -> radius = value
                            "cardRadius" -> card = value
                            "buttonRadius" -> button = value
                            "fieldRadius" -> field = value
                            "bubbleRadius" -> bubble = value
                            "imageRadius" -> image = value
                            "userBubbleOpacity" -> userOpacity = value
                            "assistantBubbleOpacity" -> assistantOpacity = value
                            "chatPanelOpacity" -> panelOpacity = value
                            "topBarOpacity" -> topBarOpacity = value
                            "drawerOpacity" -> drawerOpacity = value
                            "chatInputMinHeight" -> inputMinHeight = value
                            "chatInputShadow" -> inputShadow = value
                        }
                    }
                }
                key in STYLE_TOKEN_BUBBLE_STYLE_KEYS -> {
                    val value = (element as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                    if (value == null || !ChatBubbleStyle.isValidId(value)) {
                        invalid(fieldPath)
                        ok = false
                    } else {
                        when (key) {
                            "userBubbleStyle" -> userBubbleStyle = value
                            "assistantBubbleStyle" -> assistantBubbleStyle = value
                        }
                    }
                }
                key in STYLE_TOKEN_COLOR_KEYS -> {
                    val value = element.stringOrNull()?.trim()
                    if (value.isNullOrEmpty() || !PluginStyleColorTokens.isValidColor(value)) {
                        invalid(fieldPath)
                        ok = false
                    } else {
                        when (key) {
                            "bubbleUserColor" -> bubbleUser = value
                            "bubbleUserTextColor" -> bubbleUserText = value
                            "topBarColor" -> topBar = value
                            "topBarTextColor" -> topBarText = value
                            "drawerColor" -> drawer = value
                            "drawerTextColor" -> drawerText = value
                            "iconColor" -> icon = value
                        }
                    }
                }
            }
        }
        return if (ok) PluginStyleTokensRef(
            chatInputRadius = radius,
            cardRadius = card,
            buttonRadius = button,
            fieldRadius = field,
            bubbleRadius = bubble,
            imageRadius = image,
            userBubbleOpacity = userOpacity,
            assistantBubbleOpacity = assistantOpacity,
            chatPanelOpacity = panelOpacity,
            topBarOpacity = topBarOpacity,
            drawerOpacity = drawerOpacity,
            bubbleUserColor = bubbleUser,
            bubbleUserTextColor = bubbleUserText,
            userBubbleStyle = userBubbleStyle,
            assistantBubbleStyle = assistantBubbleStyle,
            topBarColor = topBar,
            topBarTextColor = topBarText,
            drawerColor = drawer,
            drawerTextColor = drawerText,
            iconColor = icon,
            chatInputMinHeight = inputMinHeight,
            chatInputShadow = inputShadow
        ) else null
    }

    internal fun PluginManifestReader.readWorkspaceTools(raw: JsonElement?, path: String): List<PluginWorkspaceToolRef>? {
        if (raw == null) return emptyList()
        val array = raw as? JsonArray ?: return null.also { invalid(path) }
        if (array.size > MAX_IDS_PER_TYPE) return null.also { invalid(path) }
        val result = mutableListOf<PluginWorkspaceToolRef>()
        var ok = true
        array.forEachIndexed { index, element ->
            val itemPath = "$path[$index]"
            val item = element as? JsonObject
            if (item == null) {
                invalid(itemPath)
                ok = false
                return@forEachIndexed
            }
            item.keys.filter { it !in WORKSPACE_TOOL_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                ok = false
            }
            val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
            val titleRaw = item["title"]
            val title = if (titleRaw != null) parseLocalized(titleRaw, "$itemPath.title", MAX_NAME) else null
            val descRaw = item["description"]
            val description = if (descRaw != null) parseLocalized(descRaw, "$itemPath.description", MAX_DESCRIPTION) ?: LocalizedText.single("") else LocalizedText.single("")
            var icon = "play"
            val iconRaw = item["icon"]
            if (iconRaw != null) {
                val text = readWorkspaceToolLabel(iconRaw, "$itemPath.icon", MAX_WORKSPACE_TOOL_ICON)
                if (text == null) {
                    ok = false
                } else {
                    icon = text
                }
            }
            var category = "通用"
            val categoryRaw = item["category"]
            if (categoryRaw != null) {
                val text = readWorkspaceToolLabel(categoryRaw, "$itemPath.category", MAX_WORKSPACE_TOOL_CATEGORY)
                if (text == null) {
                    ok = false
                } else {
                    category = text
                }
            }
            val pageFile = item["pageFile"]?.stringOrNull()
            val isHtmlPage = pageFile != null && (
                pageFile.endsWith(".html", ignoreCase = true) ||
                    pageFile.endsWith(".htm", ignoreCase = true)
                )
            if (id == null) { invalid("$itemPath.id"); ok = false }
            if (title == null) { invalid("$itemPath.title"); ok = false }
            if (pageFile == null || !PluginManifestParser.isSafeRelativePath(pageFile) || !isHtmlPage) {
                invalid("$itemPath.pageFile")
                ok = false
            }
            if (id != null && title != null && pageFile != null && ok) {
                if (result.any { it.id == id }) {
                    err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                    ok = false
                } else {
                    result += PluginWorkspaceToolRef(
                        id = id,
                        title = title,
                        description = description,
                        icon = icon,
                        category = category,
                        pageFile = pageFile
                    )
                }
            }
        }
        return if (ok) result else null
    }

    /** workspaceTools 的 icon/category 是短标签：非空、有长度上限、不含控制字符。 */
    internal fun PluginManifestReader.readWorkspaceToolLabel(raw: JsonElement, path: String, maxLength: Int): String? {
        val text = raw.stringOrNull()?.trim()
        if (text.isNullOrEmpty() || text.length > maxLength || hasControlChars(text)) {
            invalid(path)
            return null
        }
        return text
    }

    /** 缺省视为空列表；每项必须有局部 ID、标题、已知槽位，以及 page / handler 二者之一。 */
    internal fun PluginManifestReader.readUiEntries(raw: JsonElement?, path: String): List<PluginUiEntryRef>? {
        if (raw == null) return emptyList()
        val array = raw as? JsonArray ?: return null.also { invalid(path) }
        if (array.size > MAX_IDS_PER_TYPE) return null.also { invalid(path) }
        val result = mutableListOf<PluginUiEntryRef>()
        var ok = true
        array.forEachIndexed { index, element ->
            val itemPath = "$path[$index]"
            val item = element as? JsonObject
            if (item == null) {
                invalid(itemPath)
                ok = false
                return@forEachIndexed
            }
            item.keys.filter { it !in UI_ENTRY_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                ok = false
            }
            val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
            val titleRaw = item["title"]
            val title = if (titleRaw != null) parseLocalized(titleRaw, "$itemPath.title", MAX_NAME) else null
            val slot = item["slot"]?.stringOrNull()?.takeIf { it in PluginUiSlots.ALL }
            val page = item["page"]?.stringOrNull()
            val handlerRaw = item["handler"]?.stringOrNull()
            val handler = handlerRaw?.trim()?.takeIf { HANDLER_NAME.matches(it) }
            val confirmRaw = item["confirm"]
            val confirm = if (confirmRaw != null) (confirmRaw as? JsonPrimitive)?.booleanOrNull else false
            val icon = item["icon"]?.stringOrNull()?.trim() ?: "book"
            val picker = readPickerOptions(item["picker"], "$itemPath.picker")
            val presentationRaw = item["presentation"]?.stringOrNull()?.trim()
            val presentation = presentationRaw?.takeIf { it == PluginPage.PRESENTATION_SHEET }
            if (presentationRaw != null &&
                presentationRaw != PluginPage.PRESENTATION_FULLSCREEN &&
                presentationRaw != PluginPage.PRESENTATION_SHEET
            ) {
                invalid("$itemPath.presentation")
                ok = false
            }
            val sheet = readSheetHeight(item["sheet"], "$itemPath.sheet", presentation)
            val whenFilter = readUiEntryWhen(item["when"], "$itemPath.when")
            if (item["when"] != null && whenFilter == null) ok = false
            if (id == null) { invalid("$itemPath.id"); ok = false }
            if (title == null) { invalid("$itemPath.title"); ok = false }
            if (slot == null) { invalid("$itemPath.slot"); ok = false }
            if (page != null && (!PluginManifestParser.isSafeRelativePath(page) ||
                    !(page.endsWith(".html", ignoreCase = true) || page.endsWith(".htm", ignoreCase = true)))
            ) {
                invalid("$itemPath.page")
                ok = false
            }
            if (handlerRaw != null && handler == null) { invalid("$itemPath.handler"); ok = false }
            if (confirmRaw != null && confirm == null) { invalid("$itemPath.confirm"); ok = false }
            if (slot != null) {
                if (slot in PluginUiSlots.DATA_ONLY) {
                    // 数据选项由宿主渲染开关，不接受页面、动作或确认框。
                    if (page != null) { invalid("$itemPath.page"); ok = false }
                    if (handlerRaw != null) { invalid("$itemPath.handler"); ok = false }
                    if (confirmRaw != null) { invalid("$itemPath.confirm"); ok = false }
                    if (result.count { it.slot == slot } >= 1) { invalid("$itemPath.slot"); ok = false }
                } else {
                    val kinds = listOfNotNull(page, handler)
                    if (kinds.size != 1) { invalid(itemPath); ok = false }
                    if (confirm == true && handler == null) { invalid("$itemPath.confirm"); ok = false }
                    if (slot in PluginUiSlots.ACTION_ONLY && page != null) {
                        invalid("$itemPath.page")
                        ok = false
                    }
                    if (PluginUiSlots.isSettingsSlot(slot) && handler != null) {
                        invalid("$itemPath.slot")
                        ok = false
                    }
                    if (result.count { it.slot == slot } >= PluginUiSlots.MAX_ENTRIES_PER_PLUGIN) {
                        invalid("$itemPath.slot")
                        ok = false
                    }
                }
            }
            if (icon.isEmpty() || icon.length > 32) {
                invalid("$itemPath.icon")
                ok = false
            }
            if (presentation == PluginPage.PRESENTATION_SHEET) {
                if (page == null) { invalid("$itemPath.presentation"); ok = false }
            }
            if (item["sheet"] != null && presentation != PluginPage.PRESENTATION_SHEET) {
                invalid("$itemPath.sheet")
                ok = false
            }
            if (whenFilter != null && slot != PluginUiSlots.EDITOR_SELECTION_MENU) {
                invalid("$itemPath.when")
                ok = false
            }
            if (ok && id != null && title != null && slot != null) {
                if (result.any { it.id == id }) {
                    err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                    ok = false
                } else {
                    result += PluginUiEntryRef(
                        id = id,
                        slot = slot,
                        title = title,
                        page = page,
                        handler = handler,
                        confirm = confirm == true,
                        icon = icon,
                        picker = picker,
                        presentation = presentation,
                        sheet = sheet,
                        whenFilter = whenFilter
                    )
                }
            }
        }
        return if (ok) result else null
    }

    /** 解析入口静态选择器选项 `picker.items`；非法项跳过并记错误。 */
    internal fun PluginManifestReader.readPickerOptions(raw: JsonElement?, path: String): List<PluginPickerOptionRef> {
        if (raw == null) return emptyList()
        val obj = raw as? JsonObject ?: run { invalid(path); return emptyList() }
        val items = obj["items"] as? JsonArray ?: run { invalid("$path.items"); return emptyList() }
        if (items.size > MAX_PICKER_OPTIONS) { invalid("$path.items"); return emptyList() }
        val result = mutableListOf<PluginPickerOptionRef>()
        val seen = mutableSetOf<String>()
        items.forEachIndexed { i, element ->
            val itemPath = "$path.items[$i]"
            val item = element as? JsonObject
            if (item == null) { invalid(itemPath); return@forEachIndexed }
            val id = item["id"]?.stringOrNull()?.trim().orEmpty()
            val label = item["label"]?.stringOrNull()?.trim().orEmpty()
            val description = item["description"]?.stringOrNull()?.trim().orEmpty()
            val valid = id.isNotEmpty() && id.length <= 100 && label.isNotEmpty() &&
                label.length <= 200 && description.length <= 500 && seen.add(id)
            if (!valid) { invalid(itemPath); return@forEachIndexed }
            result += PluginPickerOptionRef(id, label, description)
        }
        return result
    }

    /**
     * 解析抽屉高度配置；仅 `presentation: "sheet"` 的入口允许携带。
     * 清单形状：`"sheet": { "height": { "mode", "initial", "max" } }`。
     */
    internal fun PluginManifestReader.readSheetHeight(
        raw: JsonElement?,
        path: String,
        presentation: String?
    ): PluginSheetHeightRef? {
        if (raw == null) {
            return if (presentation == PluginPage.PRESENTATION_SHEET) PluginSheetHeightRef() else null
        }
        val sheetObj = raw as? JsonObject ?: run { invalid(path); return null }
        val heightEl = sheetObj["height"]
        if (heightEl == null) {
            return if (presentation == PluginPage.PRESENTATION_SHEET) PluginSheetHeightRef() else null
        }
        val heightObj = heightEl as? JsonObject ?: run { invalid("$path.height"); return null }
        val modeRaw = heightObj["mode"]?.stringOrNull()?.trim()
        val mode = when (modeRaw) {
            null, PluginSheetHeight.SHEET_MODE_CONTENT -> PluginSheetHeight.SHEET_MODE_CONTENT
            PluginSheetHeight.SHEET_MODE_FIXED -> PluginSheetHeight.SHEET_MODE_FIXED
            else -> { invalid("$path.height.mode"); PluginSheetHeight.SHEET_MODE_CONTENT }
        }
        val initial = readSheetRatio(
            heightObj["initial"], "$path.height.initial", PluginSheetHeight.DEFAULT_INITIAL
        )
        val max = readSheetRatio(
            heightObj["max"], "$path.height.max", PluginSheetHeight.DEFAULT_MAX
        ).coerceAtLeast(initial)
        return PluginSheetHeightRef(mode = mode, initial = initial, max = max)
    }

    internal fun PluginManifestReader.readSheetRatio(raw: JsonElement?, path: String, fallback: Float): Float {
        if (raw == null) return fallback
        val value = (raw as? JsonPrimitive)?.content?.toFloatOrNull()
            ?: run { invalid(path); return fallback }
        if (value.isNaN() || value < 0.1f || value > 1f) { invalid(path); return fallback }
        return value
    }

    /** 缺省视为空列表；存在但格式不合法返回 null。 */
    internal fun PluginManifestReader.readContributionList(
        raw: JsonElement?,
        path: String,
        extension: String = ".md"
    ): List<PluginContributionRef>? {
        if (raw == null) return emptyList()
        val array = raw as? JsonArray ?: return null.also { invalid(path) }
        if (array.size > MAX_IDS_PER_TYPE) return null.also { invalid(path) }
        val result = mutableListOf<PluginContributionRef>()
        var ok = true
        array.forEachIndexed { index, element ->
            val itemPath = "$path[$index]"
            val item = element as? JsonObject
            if (item == null) {
                invalid(itemPath)
                ok = false
                return@forEachIndexed
            }
            item.keys.filter { it !in CONTRIBUTION_KEYS }.forEach {
                err(PluginErrorCode.UNSUPPORTED_FIELD, "$itemPath.$it")
                ok = false
            }
            val id = item["id"]?.stringOrNull()?.takeIf { LOCAL_ID.matches(it) }
            val file = item["file"]?.stringOrNull()
            if (id == null) { invalid("$itemPath.id"); ok = false }
            if (file == null || !PluginManifestParser.isSafeRelativePath(file) || !file.endsWith(extension, ignoreCase = true)) {
                invalid("$itemPath.file")
                ok = false
            }
            if (id != null && file != null && ok) {
                if (result.any { it.id == id }) {
                    err(PluginErrorCode.DUPLICATE_ID, "$path.$id")
                    ok = false
                } else {
                    result += PluginContributionRef(id, file)
                }
            }
        }
        return if (ok) result else null
    }
