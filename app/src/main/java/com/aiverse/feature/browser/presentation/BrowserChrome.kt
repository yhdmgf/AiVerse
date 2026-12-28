package com.aiverse.feature.browser.presentation

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiverse.R
import com.aiverse.core.theme.Spacing
import com.aiverse.core.ui.AppTextField
import com.aiverse.core.ui.SwipeToDeleteRow
import com.aiverse.core.ui.dialogTextFieldColors
import com.aiverse.feature.agent.domain.tool.browser.BrowserDialog
import com.aiverse.feature.agent.domain.tool.browser.BrowserBookmark
import com.aiverse.feature.agent.domain.tool.browser.BrowserScreenshotResult
import com.aiverse.feature.agent.domain.tool.browser.BrowserSslWarning
import com.aiverse.feature.agent.domain.tool.browser.BrowserTabState
import compose.icons.FeatherIcons
import compose.icons.feathericons.ArrowLeft
import compose.icons.feathericons.Bookmark
import compose.icons.feathericons.ChevronLeft
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.Globe
import compose.icons.feathericons.Menu
import compose.icons.feathericons.Plus
import compose.icons.feathericons.RefreshCw
import compose.icons.feathericons.X
import java.io.File

/**
 * 顶部栏独立组件：将输入态和文字变化隔离在此处，避免打字导致整屏重组卡顿。
 */
@Composable
internal fun BrowserTopBar(
    tabId: String,
    title: String,
    url: String,
    loading: Boolean,
    isEditing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    embedded: Boolean,
    onNavigateBack: () -> Unit,
    onReload: () -> Unit,
    onNavigate: (String) -> Unit
) {
    var addressInput by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(url))
    }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // 标签页切换或新建时，重置输入框内容
    LaunchedEffect(tabId) {
        addressInput = TextFieldValue(url, selection = TextRange(0, url.length))
    }

    // 当非编辑态下 URL 变更时同步
    LaunchedEffect(url, isEditing) {
        if (!isEditing) {
            addressInput = TextFieldValue(url, selection = TextRange(0, url.length))
        }
    }

    // 处理编辑态切换聚焦与键盘
    LaunchedEffect(isEditing) {
        if (isEditing) {
            addressInput = TextFieldValue(url, selection = TextRange(0, url.length))
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {}
        } else {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧：返回 / 取消编辑
                IconButton(onClick = {
                    if (isEditing) {
                        onEditingChange(false)
                    } else {
                        onNavigateBack()
                    }
                }) {
                    Icon(
                        if (isEditing || embedded) FeatherIcons.X else FeatherIcons.ArrowLeft,
                        contentDescription = stringResource(
                            if (isEditing || embedded) R.string.common_close else R.string.common_back
                        )
                    )
                }

                // 中间：标题与输入胶囊框
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f))
                        .clickable(!isEditing) { onEditingChange(true) }
                        .padding(horizontal = Spacing.sm),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (!isEditing) {
                        val displayTitle = when {
                            title.isNotBlank() -> title
                            url.isNotBlank() -> url.removePrefix("https://").removePrefix("http://")
                            else -> stringResource(R.string.browser_title)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                FeatherIcons.Globe,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (title.isNotBlank() || url.isNotBlank()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                FeatherIcons.Globe,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            BasicTextField(
                                value = addressInput,
                                onValueChange = { addressInput = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focusRequester),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = {
                                    val input = addressInput.text.trim()
                                    if (input.isNotEmpty()) {
                                        onEditingChange(false)
                                        onNavigate(input)
                                    }
                                }),
                                decorationBox = { innerTextField ->
                                    if (addressInput.text.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.browser_address_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                            if (addressInput.text.isNotEmpty()) {
                                IconButton(
                                    onClick = { addressInput = TextFieldValue("") },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        FeatherIcons.X,
                                        contentDescription = stringResource(R.string.common_clear),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 右侧：刷新按钮
                IconButton(
                    onClick = onReload,
                    enabled = !loading,
                    modifier = Modifier.size(40.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            FeatherIcons.RefreshCw,
                            contentDescription = stringResource(R.string.browser_reload),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = loading,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * 底部操作栏独立组件
 */
@Composable
internal fun BrowserBottomBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabsCount: Int,
    hasActiveSettings: Boolean,
    embedded: Boolean,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    onNewTab: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = DividerDefaults.color.copy(alpha = 0.5f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = Spacing.md),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. 后退
                IconButton(
                    onClick = onGoBack,
                    enabled = canGoBack
                ) {
                    Icon(
                        FeatherIcons.ChevronLeft,
                        contentDescription = stringResource(R.string.browser_back),
                        modifier = Modifier.size(24.dp)
                    )
                }

                // 2. 前进
                IconButton(
                    onClick = onGoForward,
                    enabled = canGoForward
                ) {
                    Icon(
                        FeatherIcons.ChevronRight,
                        contentDescription = stringResource(R.string.browser_forward),
                        modifier = Modifier.size(24.dp)
                    )
                }

                // 3. 新建标签页
                IconButton(onClick = onNewTab) {
                    Icon(
                        FeatherIcons.Plus,
                        contentDescription = stringResource(R.string.browser_new_tab),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // 4. 标签页管理按钮（数字方框徽标）
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .border(
                            1.8.dp,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable(onClick = onOpenTabs),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$tabsCount",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 5. 更多更改菜单（三条杠图标）
                IconButton(onClick = onOpenMenu) {
                    Box {
                        Icon(
                            FeatherIcons.Menu,
                            contentDescription = stringResource(R.string.browser_menu),
                            tint = if (hasActiveSettings) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BrowserBookmarkItemRow(
    bookmark: BrowserBookmark,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    SwipeToDeleteRow(
        onDelete = onDelete,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = FeatherIcons.Bookmark,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )

            Spacer(Modifier.width(Spacing.md))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bookmark.title.ifBlank { bookmark.url },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = bookmark.url,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun BrowserCustomUaDialog(
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var uaText by rememberSaveable { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.browser_ua_custom_dialog_title))
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                AppTextField(
                    value = uaText,
                    onValueChange = { uaText = it },
                    placeholder = stringResource(R.string.browser_ua_custom_input_hint),
                    singleLine = false,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    colors = dialogTextFieldColors()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(uaText.trim()) },
                enabled = uaText.isNotBlank()
            ) {
                Text(stringResource(R.string.common_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

/**
 * 标签页管理列表行：集成 [SwipeToDeleteRow] 支持左滑删除与点击切换，
 * 采用全局统一卡片行风格。
 */
@Composable
internal fun BrowserTabItemRow(
    tab: BrowserTabState,
    selected: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit
) {
    val title = when {
        tab.title.isNotBlank() -> tab.title
        tab.url.isNotBlank() -> tab.url.removePrefix("https://").removePrefix("http://")
        else -> stringResource(R.string.browser_tab_default_title)
    }

    SwipeToDeleteRow(
        onDelete = onClose,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = FeatherIcons.Globe,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )

            Spacer(Modifier.width(Spacing.md))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tab.url.isNotBlank()) {
                    Text(
                        text = tab.url,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (tab.loading) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(16.dp)
                        .padding(end = Spacing.xs),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    FeatherIcons.X,
                    contentDescription = stringResource(R.string.browser_close_tab),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * SSL 证书警告对话框：展示目标主机与证书错误原因（点击原因可展开证书详情）。
 * 确认后继续加载，勾选「本次浏览过程中不再询问」时该主机在当前浏览会话内直接放行。
 */
@Composable
internal fun BrowserSslWarningDialog(
    warning: BrowserSslWarning,
    onCancel: () -> Unit,
    onConfirm: (rememberHost: Boolean) -> Unit
) {
    var rememberHost by remember(warning) { mutableStateOf(false) }
    var showDetails by remember(warning) { mutableStateOf(false) }
    val validity = listOf(warning.validFrom, warning.validTo)
        .filter { it.isNotBlank() }
        .joinToString(" - ")

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(text = stringResource(R.string.browser_ssl_warning_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.browser_ssl_warning_connection, warning.host),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(Spacing.xs))
                Text(
                    text = warning.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable { showDetails = !showDetails }
                )
                if (showDetails) {
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    if (warning.issuedTo.isNotBlank()) {
                        CertDetailLine(stringResource(R.string.browser_ssl_cert_issued_to, warning.issuedTo))
                    }
                    if (warning.issuedBy.isNotBlank()) {
                        CertDetailLine(stringResource(R.string.browser_ssl_cert_issued_by, warning.issuedBy))
                    }
                    if (validity.isNotBlank()) {
                        CertDetailLine(stringResource(R.string.browser_ssl_cert_validity, validity))
                    }
                }
                Spacer(modifier = Modifier.height(Spacing.md))
                Text(
                    text = stringResource(R.string.browser_ssl_warning_continue),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(Spacing.xs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { rememberHost = !rememberHost },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = rememberHost,
                        onCheckedChange = { rememberHost = it }
                    )
                    Text(
                        text = stringResource(R.string.browser_ssl_warning_remember_session),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(rememberHost) }) {
                Text(stringResource(R.string.common_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@Composable
private fun CertDetailLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * 网页弹出的 alert/confirm/prompt。只在浏览器面板可见时展示，且必须由用户显式选择：
 * 点击外部不关闭，否则 JsResult 一直悬空，页面 JS 会持续阻塞到 30 秒超时。
 */
@Composable
internal fun BrowserJsDialog(
    dialog: BrowserDialog,
    onResolve: (accept: Boolean, text: String?) -> Unit
) {
    var text by remember(dialog) { mutableStateOf(dialog.defaultValue.orEmpty()) }

    val title = when (dialog.type) {
        "confirm" -> stringResource(R.string.browser_dialog_confirm_title)
        "prompt" -> stringResource(R.string.browser_dialog_prompt_title)
        else -> stringResource(R.string.browser_dialog_alert_title)
    }

    AlertDialog(
        onDismissRequest = { },
        title = { Text(text = title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = dialog.message,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (dialog.type == "prompt") {
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    AppTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodyMedium,
                        colors = dialogTextFieldColors()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onResolve(true, text) }) {
                Text(stringResource(R.string.common_confirm))
            }
        },
        dismissButton = if (dialog.type == "alert") {
            null
        } else {
            {
                TextButton(onClick = { onResolve(false, null) }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
    )
}

/**
 * 截图分享：FileProvider 授权 URI 走系统分享（ACTION_SEND）。
 * 截图保存在工作区目录（filesDir 内，通常可直接授权）；外部目录/远程临时副本无法直接授权时
 * 复制进 cacheDir 再授权（cache-path 已在 file_paths.xml 声明）。不申请存储权限。
 */
internal fun shareBrowserScreenshot(context: Context, result: BrowserScreenshotResult) {
    val file = result.localFile
    if (file == null || !file.isFile) {
        Toast.makeText(context, context.getString(R.string.browser_share_failed), Toast.LENGTH_SHORT).show()
        return
    }

    val authority = "${context.packageName}.fileprovider"
    var uri = runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
    var shareFile = file
    if (uri == null) {
        // 无法直接授权（外部本地目录/远程副本）：复制进 cacheDir 再授权
        shareFile = runCatching {
            val dir = File(File(context.cacheDir, "browser_share"), file.absolutePath.hashCode().toString())
            dir.mkdirs()
            val target = File(dir, file.name)
            file.copyTo(target, overwrite = true)
            target
        }.getOrNull() ?: run {
            Toast.makeText(context, context.getString(R.string.browser_share_failed), Toast.LENGTH_SHORT).show()
            return
        }
        uri = runCatching { FileProvider.getUriForFile(context, authority, shareFile) }.getOrNull()
    }

    if (uri == null) {
        Toast.makeText(context, context.getString(R.string.browser_share_failed), Toast.LENGTH_SHORT).show()
        return
    }

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, shareFile.name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.browser_share)))
    } catch (e: Exception) {
        Toast.makeText(context, context.getString(R.string.browser_share_failed), Toast.LENGTH_SHORT).show()
    }
}

