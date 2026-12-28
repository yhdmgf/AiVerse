package com.aiverse.feature.agent.presentation.component

import android.content.ClipboardManager
import android.content.Context
import android.view.ViewTreeObserver
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.aiverse.R
import com.aiverse.core.theme.Brand
import com.aiverse.core.theme.ThemeIcon
import com.aiverse.core.theme.ThemeIconRole
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.theme.LocalInputFontSizeSp
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.ui.rememberImeBottomInset
import compose.icons.FeatherIcons
import compose.icons.feathericons.ArrowUp
import compose.icons.feathericons.Minimize
import compose.icons.feathericons.Box
import compose.icons.feathericons.Square

/**
 * 全屏输入框：底部输入框被高度上限截断、框内滚动时，点右上角「展开」进入这里，
 * 用整屏编辑同一份草稿（内容实时回写，收起后输入框里就是最新文本）。
 */
@Composable
internal fun FullScreenInputDialog(
    value: String,
    onValueChange: (String) -> Unit,
    onPasteLargeText: (String) -> Unit = {},
    placeholder: String,
    onPasteImageFromMenu: () -> Unit = {},
    hasImageAttachment: Boolean = false,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            // 不设则 dialog window 是 WRAP_CONTENT，内容铺不满屏
            usePlatformDefaultWidth = false,
            // 不设则内容被系统栏 inset 挤进安全区，底色在状态栏处断开、露出后面的聊天界面
            decorFitsSystemWindows = false
        )
    ) {
        // dialog 有自己的 window：系统栏图标色要单独按当前主题设置，否则浅色主题下状态栏图标压在浅底上看不见。
        val view = LocalView.current
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val lightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f
        SideEffect {
            dialogWindow?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBackground
                    isAppearanceLightNavigationBars = lightBackground
                }
            }
        }

        val imeInset = rememberImeBottomInset()
        val focusRequester = remember { FocusRequester() }
        var clipboardImageReady by remember { mutableStateOf(false) }
        // 打开即聚焦，键盘不停，可以接着往下写。
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
        // 全屏输入与底部输入框保持一致的「粘贴图片」入口；菜单项文字在组合期取好。
        val pasteImageLabel = stringResource(R.string.chat_paste_image_action)
        val dialogContext = LocalContext.current
        val dialogClipboard = remember(dialogContext) {
            dialogContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        }
        // 弹窗打开即聚焦，等窗口拿到焦点后再读（后台读剪贴板会被系统拦）。
        var dialogWindowHasFocus by remember(view) { mutableStateOf(view.hasWindowFocus()) }
        DisposableEffect(view) {
            val listener = ViewTreeObserver.OnWindowFocusChangeListener { dialogWindowHasFocus = it }
            view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
            dialogWindowHasFocus = view.hasWindowFocus()
            onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
        }
        LaunchedEffect(dialogWindowHasFocus, dialogClipboard) {
            if (dialogWindowHasFocus) clipboardImageReady = dialogClipboard?.primaryHasImage(dialogContext) == true
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(bottom = imeInset)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.chat_input_fullscreen_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    if (clipboardImageReady && !hasImageAttachment) {
                        IconButton(
                            onClick = {
                                clipboardImageReady = false
                                onPasteImageFromMenu()
                            }
                        ) {
                            Icon(
                                Icons.Outlined.ContentPaste,
                                contentDescription = pasteImageLabel,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        ThemeIcon(
                            key = "chat.collapseInput",
                            imageVector = FeatherIcons.Minimize,
                            contentDescription = stringResource(R.string.common_collapse_action),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                CompositionLocalProvider(
                    LocalTextToolbar provides LocalTextToolbar.current
                ) {
                    TextField(
                        value = value,
                        onValueChange = { newText ->
                            val pasted = largePastedFragment(value, newText)
                            if (pasted != null) onPasteLargeText(pasted) else onValueChange(newText)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .focusRequester(focusRequester),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = LocalInputFontSizeSp.current.sp
                        ),
                        placeholder = {
                            Text(
                                placeholder,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = LocalInputFontSizeSp.current.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        )
                    )
                }

            }
        }
    }
}

/** 优化长按菜单的自绘紧凑行：与模式菜单行同一套内距 / 字号，避免 DropdownMenuItem 默认 48dp 行高。 */
@Composable
internal fun RestoreMenuRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
    Row(
        modifier = Modifier
            .wrapContentWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun UploadIconButton(
    enabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    iconKey: String? = null
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(32.dp)
    ) {
        val tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        if (iconKey != null && enabled) {
            ThemeIcon(
                key = iconKey,
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun SendButton(
    canSend: Boolean,
    hasContent: Boolean,
    isBusy: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    val densityTokens = LocalUIDensityTokens.current
    // AI 工作中：输入框为空显示停止按钮；有内容显示橙色发送（消息排队发送）；空闲时按常规发送按钮。
    // 可发送态用主题 primary 而非固定色，自定义主题包下随之推导变化；前景色按态取语义 on* 色。
    val showStop = isBusy && !hasContent
    val clickable = showStop || canSend
    val (buttonColor, iconTint) = when {
        showStop -> MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.onError
        isBusy -> Brand.Orange to MaterialTheme.semanticColors.onWarning
        canSend -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .size(densityTokens.scale(36))
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(densityTokens.scale(36))
                .clip(CircleShape)
                .background(buttonColor)
                .clickable(enabled = clickable, onClick = if (showStop) onStop else onSend),
            contentAlignment = Alignment.Center
        ) {
            if (showStop) {
                Icon(
                    FeatherIcons.Square,
                    contentDescription = stringResource(R.string.chat_stop),
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                ThemeIcon(
                    key = "chat.idleSend",
                    imageVector = FeatherIcons.ArrowUp,
                    contentDescription = stringResource(R.string.chat_send),
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                    role = if (canSend) ThemeIconRole.NORMAL else ThemeIconRole.MUTED
                )
            }
        }
    }
}
