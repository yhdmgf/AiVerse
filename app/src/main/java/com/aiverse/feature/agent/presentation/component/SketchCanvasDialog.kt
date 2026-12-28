package com.aiverse.feature.agent.presentation.component

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.aiverse.core.ui.ViewerDialog
import com.aiverse.R
import compose.icons.FeatherIcons
import compose.icons.feathericons.Check
import compose.icons.feathericons.Trash2
import compose.icons.feathericons.X
import com.aiverse.core.theme.Brand
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing

private enum class SketchTool { PEN, ERASER }

private data class SketchStroke(
    val tool: SketchTool,
    val color: Color,
    val width: Float,
    /** 归一化到画纸尺寸的相对坐标（0..1），旋转 / 改尺寸后按比例换算，避免错位裁切。 */
    val points: List<Offset>
)

private val SketchColors = listOf(
    Color.Black,
    Brand.Blue,
    Brand.Sky,
    Brand.Orange,
    Color.Red,
    Brand.IconGray
)

/** 画笔粗细档位（dp）。 */
private val PenWidths = listOf(4f, 8f, 14f)

/** 橡皮独立粗细档位（dp），整体比画笔更粗，便于成片擦除。 */
private val EraserWidths = listOf(12f, 24f, 40f)

/**
 * 全屏手绘草图画布（#325）：画笔 / 颜色 / 粗细 / 橡皮 / 撤销重做 / 清空，
 * 有笔迹时退出先确认放弃；确认后由宿主把导出的位图落盘为图片附件。画布本身不自动发送消息。
 */
@Composable
internal fun SketchCanvasDialog(
    onDismiss: () -> Unit,
    onConfirm: (Bitmap) -> Unit
) {
    // 笔迹与工具选择进入可保存状态，配置变化（深浅色 / 字号 / 语言 / 旋转）重建后不丢失。
    var toolName by rememberSaveable { mutableStateOf(SketchTool.PEN.name) }
    val tool = runCatching { SketchTool.valueOf(toolName) }.getOrDefault(SketchTool.PEN)
    var colorArgb by rememberSaveable { mutableStateOf(Brand.Blue.toArgb()) }
    val color = Color(colorArgb)
    var penWidthDp by rememberSaveable { mutableStateOf(8f) }
    var eraserWidthDp by rememberSaveable { mutableStateOf(24f) }
    val savedEncodedState = rememberSaveable { mutableStateOf("") }
    val strokes = remember {
        mutableStateListOf<SketchStroke>().apply { addAll(decodeStrokes(savedEncodedState.value)) }
    }
    val redoStack = remember { mutableStateListOf<SketchStroke>() }

    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    var paperSize by remember { mutableStateOf(IntSize(1080, 1080)) }

    // 笔迹变化后回写可保存状态，供下次重建恢复。
    LaunchedEffect(strokes.size, strokes.lastOrNull()) {
        savedEncodedState.value = encodeStrokes(strokes)
    }

    val hasInk = strokes.isNotEmpty()
    val density = LocalDensity.current
    val currentWidthDp = if (tool == SketchTool.ERASER) eraserWidthDp else penWidthDp

    ViewerDialog(
        onDismissRequest = { if (hasInk) showDiscard = true else onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val lightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f
        androidx.compose.runtime.SideEffect {
            dialogWindow?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBackground
                    isAppearanceLightNavigationBars = lightBackground
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // 顶栏：取消 / 标题 / 清空（破坏性操作，图标化上移）/ 确认
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (hasInk) showDiscard = true else onDismiss() }) {
                        Icon(
                            FeatherIcons.X,
                            contentDescription = stringResource(R.string.common_cancel),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = stringResource(R.string.sketch_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = hasInk,
                        onClick = { showClearConfirm = true }
                    ) {
                        Icon(
                            FeatherIcons.Trash2,
                            contentDescription = stringResource(R.string.sketch_clear),
                            tint = if (hasInk) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        )
                    }
                    IconButton(onClick = { onConfirm(renderBitmap(strokes, paperSize)) }) {
                        Icon(
                            FeatherIcons.Check,
                            contentDescription = stringResource(R.string.sketch_confirm),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // 画纸
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = Spacing.lg)
                        .clip(RoundedCornerShape(Radius.mdLarge))
                        .border(Spacing.xs, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(Radius.mdLarge))
                        .background(Color.White)
                        .onSizeChanged { paperSize = it }
                ) {
                    Canvas(
                        modifier = Modifier.fillMaxSize().pointerInput(tool, color, currentWidthDp) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val w = paperSize.width.coerceAtLeast(1)
                                    val h = paperSize.height.coerceAtLeast(1)
                                    val widthPx = with(density) { currentWidthDp.dp.toPx() }
                                    strokes.add(
                                        SketchStroke(
                                            tool,
                                            color,
                                            widthPx,
                                            listOf(Offset(start.x / w, start.y / h))
                                        )
                                    )
                                    redoStack.clear()
                                },
                                onDrag = { _, delta ->
                                    val index = strokes.lastIndex
                                    if (index < 0) return@detectDragGestures
                                    val w = paperSize.width.coerceAtLeast(1)
                                    val h = paperSize.height.coerceAtLeast(1)
                                    val last = strokes[index]
                                    val frac = Offset(delta.x / w, delta.y / h)
                                    strokes[index] = last.copy(
                                        points = last.points + (last.points.last() + frac)
                                    )
                                },
                                onDragEnd = { },
                                onDragCancel = { }
                            )
                        }
                    ) {
                        strokes.forEach { drawStroke(it) }
                    }
                }

                // 工具条：主排只留撤销 / 重做 / 橡皮 / 画笔
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ToolAction(
                            enabled = strokes.isNotEmpty(),
                            onClick = { redoStack.add(strokes.removeAt(strokes.lastIndex)) },
                            label = stringResource(R.string.sketch_undo)
                        )
                        ToolAction(
                            enabled = redoStack.isNotEmpty(),
                            onClick = { strokes.add(redoStack.removeAt(redoStack.lastIndex)) },
                            label = stringResource(R.string.sketch_redo)
                        )
                        ToolAction(
                            active = tool == SketchTool.ERASER,
                            onClick = { toolName = SketchTool.ERASER.name },
                            label = stringResource(R.string.sketch_eraser)
                        )
                        ToolAction(
                            active = tool == SketchTool.PEN,
                            onClick = { toolName = SketchTool.PEN.name },
                            label = stringResource(R.string.sketch_pen)
                        )
                    }
                    Spacer(Modifier.height(Spacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SketchColors.forEach { swatch ->
                            ColorSwatch(
                                color = swatch,
                                selected = color == swatch,
                                onClick = { colorArgb = swatch.toArgb() }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        val widths = if (tool == SketchTool.ERASER) EraserWidths else PenWidths
                        widths.forEach { width ->
                            WidthSwatch(
                                width = width,
                                selected = currentWidthDp == width,
                                eraser = tool == SketchTool.ERASER,
                                onClick = {
                                    if (tool == SketchTool.ERASER) eraserWidthDp = width else penWidthDp = width
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.sketch_discard_title)) },
            text = { Text(stringResource(R.string.sketch_discard_message)) },
            confirmButton = {
                Text(
                    text = stringResource(R.string.sketch_discard_leave),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .clip(RoundedCornerShape(Radius.sm))
                        .padding(Spacing.sm)
                        .clickable { onDismiss() }
                )
            },
            dismissButton = {
                Text(
                    text = stringResource(R.string.sketch_discard_stay),
                    modifier = Modifier
                        .clip(RoundedCornerShape(Radius.sm))
                        .padding(Spacing.sm)
                        .clickable { showDiscard = false }
                )
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.sketch_clear_title)) },
            text = { Text(stringResource(R.string.sketch_clear_message)) },
            confirmButton = {
                Text(
                    text = stringResource(R.string.sketch_clear_confirm),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .clip(RoundedCornerShape(Radius.sm))
                        .padding(Spacing.sm)
                        .clickable {
                            strokes.clear()
                            redoStack.clear()
                            showClearConfirm = false
                        }
                )
            },
            dismissButton = {
                Text(
                    text = stringResource(R.string.sketch_clear_cancel),
                    modifier = Modifier
                        .clip(RoundedCornerShape(Radius.sm))
                        .padding(Spacing.sm)
                        .clickable { showClearConfirm = false }
                )
            }
        )
    }
}

@Composable
private fun ToolAction(
    label: String,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val tint = when {
        active -> MaterialTheme.colorScheme.primary
        enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = tint,
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.sm))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
    )
}

@Composable
private fun ColorSwatch(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    // 填充始终保留所选颜色本身；选中态靠对比色细环 + 轻微放大弹出分辨，不把圆面染成固定白 / 蓝。
    val ringColor = if (selected) {
        if (color.luminance() > 0.5f) Color.Black else Color.White
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    Box(
        modifier = Modifier
            .size(Spacing.lg)
            .scale(if (selected) 1.12f else 1f)
            .clip(CircleShape)
            .background(color)
            .border(Spacing.xs, ringColor, CircleShape)
            .clickable(onClick = onClick)
    )
}

@Composable
private fun WidthSwatch(
    width: Float,
    selected: Boolean,
    eraser: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(Spacing.lg)
            .clip(CircleShape)
            .border(
                if (selected) Spacing.sm else Spacing.xs,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width.dp)
                .clip(CircleShape)
                .background(
                    if (eraser) MaterialTheme.colorScheme.outlineVariant
                    else MaterialTheme.colorScheme.onSurface
                )
        )
    }
}

private fun DrawScope.drawStroke(stroke: SketchStroke) {
    val paperWidth = size.width
    val paperHeight = size.height
    val path = Path().apply {
        stroke.points.forEachIndexed { index, point ->
            val x = point.x * paperWidth
            val y = point.y * paperHeight
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
    }
    drawPath(
        path = path,
        color = if (stroke.tool == SketchTool.ERASER) Color.White else stroke.color,
        style = androidx.compose.ui.graphics.drawscope.Stroke(
            width = stroke.width,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun renderBitmap(strokes: List<SketchStroke>, size: IntSize): Bitmap {
    val width = size.width.coerceAtLeast(1)
    val height = size.height.coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)
    val paint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    strokes.forEach { stroke ->
        paint.color = if (stroke.tool == SketchTool.ERASER) android.graphics.Color.WHITE else stroke.color.toArgb()
        paint.strokeWidth = stroke.width
        val path = AndroidPath().apply {
            stroke.points.forEachIndexed { index, point ->
                val x = point.x * width
                val y = point.y * height
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        canvas.drawPath(path, paint)
    }
    return bitmap
}

private fun encodeStrokes(strokes: List<SketchStroke>): String =
    strokes.joinToString(";;") { stroke ->
        val points = stroke.points.joinToString(";") { "${it.x},${it.y}" }
        "${stroke.tool.name}|${stroke.color.toArgb()}|${stroke.width}|$points"
    }

private fun decodeStrokes(raw: String): List<SketchStroke> {
    if (raw.isBlank()) return emptyList()
    return raw.split(";;").mapNotNull { entry ->
        val parts = entry.split("|")
        if (parts.size < 4) return@mapNotNull null
        val tool = runCatching { SketchTool.valueOf(parts[0]) }.getOrNull() ?: return@mapNotNull null
        val colorArgb = parts[1].toIntOrNull() ?: return@mapNotNull null
        val width = parts[2].toFloatOrNull() ?: return@mapNotNull null
        val points = parts[3].split(";").mapNotNull { pair ->
            val xy = pair.split(",")
            if (xy.size != 2) return@mapNotNull null
            val x = xy[0].toFloatOrNull() ?: return@mapNotNull null
            val y = xy[1].toFloatOrNull() ?: return@mapNotNull null
            Offset(x, y)
        }
        SketchStroke(tool, Color(colorArgb), width, points)
    }
}
