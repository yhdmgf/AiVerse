package com.aiverse.feature.agent.presentation.component

import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.aiverse.R
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import com.aiverse.core.ui.MARKDOWN_MAX_EDGE
import com.aiverse.core.ui.THUMBNAIL_MAX_EDGE
import com.aiverse.core.ui.decodeSampledBitmap
import compose.icons.FeatherIcons
import compose.icons.feathericons.Image
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 多图缩略图边长基准（裸 dp）：按密度缩放，避免裸写 dp。 */
private const val PASTE_THUMB_SIZE_BASE_DP = 96

/** 单图预览区最大高度基准（裸 dp）：按密度缩放后作为 heightIn 上限。 */
private const val PASTE_SINGLE_PREVIEW_MAX_HEIGHT_BASE_DP = 320

/** 多图缩略图解码档位：96dp 缩略图在 3x 屏约 288px，留一档余量。 */
private const val PASTE_THUMB_DECODE_MAX_EDGE = THUMBNAIL_MAX_EDGE * 2

/**
 * 粘贴剪贴板图片后的「发送到当前聊天」确认抽屉（issue #432）。
 *
 * 图片在弹出本抽屉前已落盘（容器附件目录 + 宿主副本），这里只做预览确认：
 * 点缩略图进全屏查看器，点「发送」把文件移交给待发送附件列表，点「取消」由调用方清理落盘文件。
 * 偏好里开启「粘贴图片直接上传」时不经过本抽屉。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PasteImageConfirmSheet(
    files: List<UploadedWorkspaceFile>,
    onDismiss: () -> Unit,
    onSend: () -> Unit,
    onPreview: (UploadedWorkspaceFile) -> Unit
) {
    // 空列表不渲染抽屉（正常不会发生：仅当落盘成功且非空时才打开）。
    if (files.isEmpty()) return
    val densityTokens = LocalUIDensityTokens.current
    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.xl)
        ) {
            Text(
                text = stringResource(R.string.chat_paste_image_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.sm)
            )

            if (files.size == 1) {
                val single = files.first()
                PasteImagePreviewBox(
                    file = single,
                    maxEdge = MARKDOWN_MAX_EDGE,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = densityTokens.scale(PASTE_SINGLE_PREVIEW_MAX_HEIGHT_BASE_DP))
                        .padding(horizontal = Spacing.lg),
                    // 单图按宽度铺满、高度随宽高比自适应，小图不会被拉到大块空白里。
                    imageModifier = Modifier.fillMaxWidth(),
                    onClick = { onPreview(single) }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    files.forEach { file ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PasteImagePreviewBox(
                                file = file,
                                maxEdge = PASTE_THUMB_DECODE_MAX_EDGE,
                                modifier = Modifier.size(densityTokens.scale(PASTE_THUMB_SIZE_BASE_DP)),
                                onClick = { onPreview(file) }
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                text = file.fileName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .width(densityTokens.scale(PASTE_THUMB_SIZE_BASE_DP))
                                    .padding(horizontal = Spacing.xs)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.lg))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)
            ) {
                AgentActionButton(
                    text = stringResource(R.string.common_cancel),
                    onClick = onDismiss,
                    tone = AgentActionTone.Neutral,
                    pill = true
                )
                AgentActionButton(
                    text = stringResource(R.string.chat_paste_image_send),
                    onClick = onSend,
                    tone = AgentActionTone.Success,
                    pill = true
                )
            }
        }
    }
}

/**
 * 已落盘图片的预览块：圆角裁切 + 等比展示（[ContentScale.Fit]，不裁剪），整块可点进全屏查看器。
 * 位图解码在 IO 线程，采样统一走 [decodeSampledBitmap]；拿不到图时显示占位图标。
 */
@Composable
private fun PasteImagePreviewBox(
    file: UploadedWorkspaceFile,
    maxEdge: Int,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier.fillMaxSize(),
    onClick: () -> Unit
) {
    val base64Data = file.image?.base64Data.orEmpty()
    val bitmap by produceState<ImageBitmap?>(null, base64Data, maxEdge) {
        if (base64Data.isEmpty()) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                decodeSampledBitmap(Base64.getDecoder().decode(base64Data), maxEdge)
            }.getOrNull()
        }
    }
    val loaded = bitmap
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.mdLarge))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (loaded != null) {
            ComposeImage(
                bitmap = loaded,
                contentDescription = file.fileName.ifBlank { stringResource(R.string.common_image_preview) },
                contentScale = ContentScale.Fit,
                modifier = imageModifier
            )
        } else {
            Icon(
                imageVector = FeatherIcons.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(LocalUIDensityTokens.current.scale(24))
            )
        }
    }
}
