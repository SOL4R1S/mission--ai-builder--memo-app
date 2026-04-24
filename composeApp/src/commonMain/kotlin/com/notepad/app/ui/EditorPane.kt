package com.notepad.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notepad.app.core.EditorMode
import com.notepad.app.core.HtmlEditCommand
import com.notepad.app.core.applyHtmlEditCommand
import com.notepad.app.core.logicalLineCount
import com.notepad.app.core.logicalLineStartOffsets
import kotlin.math.max

private val EditorPaddingHorizontal = 18.dp
private val EditorPaddingVertical = 14.dp

@Composable
fun EditorPane(
    editorMode: EditorMode,
    editorValue: TextFieldValue,
    onEditorValueChange: (TextFieldValue) -> Unit,
    softWrap: Boolean,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }
    val density = LocalDensity.current
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    val text = editorValue.text
    val lineStarts = remember(text) { logicalLineStartOffsets(text) }
    val lineCount = remember(text) { logicalLineCount(text) }
    val currentSelection = editorValue.selection

    val editorTextStyle = TextStyle(
        color = MaterialTheme.colorScheme.onSurface,
        fontFamily = FontFamily.Monospace,
        fontSize = 14.sp,
        lineHeight = 22.sp,
    )
    val gutterTextStyle = editorTextStyle.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
    )
    val currentLineHighlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    val editorLineHeightPx = with(density) { editorTextStyle.lineHeight.toPx() }
    val contentPaddingHorizontalPx = with(density) { EditorPaddingHorizontal.toPx() }
    val contentPaddingTopPx = with(density) { EditorPaddingVertical.toPx() }

    val gutterWidth = remember(lineCount, textMeasurer, gutterTextStyle) {
        val digits = max(1, lineCount.toString().length)
        val gutterText = "9".repeat(digits)
        val measured = textMeasurer.measure(AnnotatedString(gutterText), style = gutterTextStyle)
        with(density) { (measured.size.width + 28).toDp() }
    }

    val measuredContentWidthPx = remember(text, softWrap) {
        if (softWrap) {
            0
        } else {
            (if (text.isEmpty()) listOf("") else text.split('\n'))
                .maxOfOrNull { line ->
                    textMeasurer.measure(
                        text = AnnotatedString(if (line.isEmpty()) " " else line),
                        style = editorTextStyle,
                    ).size.width
                }
                ?.plus(1)
                ?: 0
        }
    }

    val currentLineIndex = remember(currentSelection, layoutResult) {
        val result = layoutResult ?: return@remember 0
        result.getLineForOffset(currentSelection.end)
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(currentSelection, softWrap, layoutResult, viewportWidthPx, viewportHeightPx) {
        val result = layoutResult ?: return@LaunchedEffect
        val caretRect = result.getCursorRect(currentSelection.end)

        if (viewportHeightPx > 0) {
            val caretTop = caretRect.top + contentPaddingTopPx
            val caretBottom = caretRect.bottom + contentPaddingTopPx
            val visibleTop = verticalScrollState.value.toFloat()
            val visibleBottom = visibleTop + viewportHeightPx
            when {
                caretTop < visibleTop -> {
                    verticalScrollState.scrollTo((caretTop - 24f).toInt().coerceAtLeast(0))
                }

                caretBottom > visibleBottom -> {
                    verticalScrollState.scrollTo((caretBottom - viewportHeightPx + 24f).toInt().coerceAtLeast(0))
                }
            }
        }

        if (softWrap || viewportWidthPx == 0) {
            return@LaunchedEffect
        }
        val currentOffset = horizontalScrollState.value.toFloat()
        val viewportEnd = currentOffset + viewportWidthPx
        val caretLeft = caretRect.left + contentPaddingHorizontalPx
        val caretRight = caretRect.right + contentPaddingHorizontalPx
        when {
            caretLeft < currentOffset -> {
                horizontalScrollState.scrollTo((caretLeft - 24f).toInt().coerceAtLeast(0))
            }

            caretRight > viewportEnd -> {
                horizontalScrollState.scrollTo((caretRight - viewportWidthPx + 24f).toInt().coerceAtLeast(0))
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        LineNumberGutter(
            lineStarts = lineStarts,
            layoutResult = layoutResult,
            scrollOffset = verticalScrollState.value,
            gutterWidth = gutterWidth,
            textStyle = gutterTextStyle,
            contentPaddingTopPx = contentPaddingTopPx,
            fallbackLineHeightPx = editorLineHeightPx,
        )

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(1.dp)
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surface)
                .horizontalScroll(horizontalScrollState, enabled = !softWrap)
                .onSizeChanged {
                    viewportWidthPx = it.width
                    viewportHeightPx = it.height
                }
                .testTag("editorSurface")
        ) {
            val widthModifier = if (softWrap) {
                Modifier.fillMaxWidth()
            } else {
                Modifier.width(
                    with(density) {
                        max(viewportWidthPx, measuredContentWidthPx + 48).toDp()
                    }
                )
            }

            Box(
                modifier = widthModifier
                    .heightIn(min = with(density) { viewportHeightPx.toDp() })
                    .verticalScroll(verticalScrollState)
                    .drawBehind {
                        val result = layoutResult ?: return@drawBehind
                        val top = result.getLineTop(currentLineIndex)
                        val bottom = result.getLineBottom(currentLineIndex)
                        drawRect(
                            color = currentLineHighlightColor,
                            topLeft = Offset(0f, top + contentPaddingTopPx),
                            size = Size(size.width, bottom - top),
                        )
                    }
                    .padding(horizontal = EditorPaddingHorizontal, vertical = EditorPaddingVertical)
            ) {
                BasicTextField(
                    value = editorValue,
                    onValueChange = onEditorValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onPreviewKeyEvent { event ->
                            handleHtmlEditorKeyCommand(
                                editorMode = editorMode,
                                editorValue = editorValue,
                                onEditorValueChange = onEditorValueChange,
                                event = event,
                            )
                        }
                        .testTag("editorField"),
                    textStyle = editorTextStyle,
                    singleLine = false,
                    minLines = 1,
                    maxLines = Int.MAX_VALUE,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    onTextLayout = { result ->
                        layoutResult = result
                    },
                )
            }
        }
    }
}

@Composable
private fun LineNumberGutter(
    lineStarts: List<Int>,
    layoutResult: TextLayoutResult?,
    scrollOffset: Int,
    gutterWidth: androidx.compose.ui.unit.Dp,
    textStyle: TextStyle,
    contentPaddingTopPx: Float,
    fallbackLineHeightPx: Float,
) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(
        modifier = Modifier
            .width(gutterWidth)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .testTag("lineNumberGutter")
    ) {
        val textColor = textStyle.color
        val fallback = textMeasurer.measure(AnnotatedString("1"), style = textStyle)
        if (layoutResult == null) {
            drawText(
                textMeasurer = textMeasurer,
                text = "1",
                topLeft = Offset(
                    x = size.width - fallback.size.width - 12f,
                    y = contentPaddingTopPx + centeredOffset(fallbackLineHeightPx, fallback.size.height.toFloat()),
                ),
                style = textStyle.copy(color = textColor),
            )
            return@Canvas
        }

        lineStarts.forEachIndexed { index, startOffset ->
            val visualLine = layoutResult.getLineForOffset(startOffset.coerceAtMost(layoutResult.layoutInput.text.length))
            val top = layoutResult.getLineTop(visualLine) - scrollOffset + contentPaddingTopPx
            val bottom = layoutResult.getLineBottom(visualLine) - scrollOffset + contentPaddingTopPx
            if (bottom < 0 || top > size.height) {
                return@forEachIndexed
            }
            val lineLabel = (index + 1).toString()
            val measured = textMeasurer.measure(AnnotatedString(lineLabel), style = textStyle)
            drawText(
                textMeasurer = textMeasurer,
                text = lineLabel,
                topLeft = Offset(
                    x = size.width - measured.size.width - 12f,
                    y = top + centeredOffset(bottom - top, measured.size.height.toFloat()),
                ),
                style = textStyle.copy(color = textColor),
            )
        }
    }
}

private fun centeredOffset(containerHeight: Float, contentHeight: Float): Float {
    return ((containerHeight - contentHeight) / 2f).coerceAtLeast(0f)
}

private fun handleHtmlEditorKeyCommand(
    editorMode: EditorMode,
    editorValue: TextFieldValue,
    onEditorValueChange: (TextFieldValue) -> Unit,
    event: KeyEvent,
): Boolean {
    if (editorMode != EditorMode.HTML || event.type != KeyEventType.KeyDown) {
        return false
    }
    if (event.isMetaPressed || event.isCtrlPressed || event.isAltPressed) {
        return false
    }

    val command = when (event.key) {
        Key.Enter -> HtmlEditCommand.InsertLineBreak
        Key.Tab -> if (event.isShiftPressed) HtmlEditCommand.Unindent else HtmlEditCommand.Indent
        else -> return false
    }

    val updatedValue = applyHtmlEditCommand(
        value = editorValue,
        command = command,
    ) ?: return false

    if (updatedValue != editorValue) {
        onEditorValueChange(updatedValue)
    }
    return true
}
