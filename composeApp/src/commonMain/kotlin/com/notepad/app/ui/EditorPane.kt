package com.notepad.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notepad.app.core.AutocompleteSuggestion
import com.notepad.app.core.applyAutocompleteSuggestion
import com.notepad.app.core.autocompleteSuggestions
import com.notepad.app.core.EditorMode
import com.notepad.app.core.HtmlEditCommand
import com.notepad.app.core.applyHtmlEditCommand
import com.notepad.app.core.defaultSyntaxHighlightPalette
import com.notepad.app.core.highlightSyntax
import com.notepad.app.core.logicalLineCount
import com.notepad.app.core.logicalLineStartOffsets
import com.notepad.app.core.SyntaxLanguage
import kotlin.math.max

private val EditorPaddingHorizontal = 18.dp
private val EditorPaddingVertical = 14.dp

@Composable
fun EditorPane(
    editorMode: EditorMode,
    syntaxLanguage: SyntaxLanguage,
    editorValue: TextFieldValue,
    onEditorValueChange: (TextFieldValue) -> Unit,
    searchMatches: List<TextRange>,
    currentSearchMatchIndex: Int,
    softWrap: Boolean,
    fontSizeSp: Int,
    tabSize: Int,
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
    var autocompleteState by remember { mutableStateOf<AutocompleteMenuState?>(null) }
    val text = editorValue.text
    val safeSelection = remember(editorValue.selection, text) {
        editorValue.selection.coerceInText(text.length)
    }
    val safeCursorOffset = safeSelection.end
    val lineStarts = remember(text) { logicalLineStartOffsets(text) }
    val lineCount = remember(text) { logicalLineCount(text) }
    val currentSelection = safeSelection

    val editorTextStyle = TextStyle(
        color = MaterialTheme.colorScheme.onSurface,
        fontFamily = FontFamily.Monospace,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp + 8).sp,
    )
    val gutterTextStyle = editorTextStyle.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = (fontSizeSp - 2).coerceAtLeast(10).sp,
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

    val measuredContentWidthPx = remember(text, softWrap, textMeasurer, editorTextStyle) {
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

    val colorScheme = MaterialTheme.colorScheme
    val searchHighlightColor = colorScheme.secondary.copy(alpha = 0.18f)
    val currentSearchHighlightColor = colorScheme.primary.copy(alpha = 0.26f)
    val syntaxPalette = remember(colorScheme) {
        defaultSyntaxHighlightPalette(
            default = SpanStyle(color = colorScheme.onSurface),
            accentColor = colorScheme.primary,
            stringColor = colorScheme.secondary,
            numberColor = colorScheme.primary.copy(alpha = 0.9f),
            commentColor = colorScheme.onSurfaceVariant,
            tagColor = colorScheme.primary.copy(alpha = 0.82f),
            attributeColor = colorScheme.secondary.copy(alpha = 0.92f),
        )
    }
    val highlightedText = remember(text, syntaxLanguage, syntaxPalette) {
        highlightSyntax(
            text = text,
            language = syntaxLanguage,
            palette = syntaxPalette,
        )
    }
    val decoratedText = remember(
        highlightedText,
        searchMatches,
        currentSearchMatchIndex,
        searchHighlightColor,
        currentSearchHighlightColor,
    ) {
        AnnotatedString.Builder(highlightedText).apply {
            searchMatches.forEachIndexed { index, range ->
                if (range.start >= range.end || range.start !in highlightedText.text.indices) {
                    return@forEachIndexed
                }
                addStyle(
                    style = SpanStyle(
                        background = if (index == currentSearchMatchIndex) {
                            currentSearchHighlightColor
                        } else {
                            searchHighlightColor
                        }
                    ),
                    start = range.start,
                    end = range.end.coerceAtMost(highlightedText.text.length),
                )
            }
        }.toAnnotatedString()
    }
    val syntaxTransformation = remember(decoratedText) {
        VisualTransformation { input ->
            TransformedText(
                text = if (input.text == decoratedText.text) decoratedText else AnnotatedString(input.text),
                offsetMapping = OffsetMapping.Identity,
            )
        }
    }

    val currentLineIndex = remember(currentSelection, layoutResult) {
        val result = layoutResult ?: return@remember 0
        val offset = currentSelection.end.coerceIn(0, result.layoutInput.text.length)
        result.getLineForOffset(offset)
    }

    fun refreshAutocomplete(
        value: TextFieldValue,
        manualTrigger: Boolean = false,
    ) {
        val selection = value.selection.coerceInText(value.text.length)
        if (!selection.collapsed) {
            autocompleteState = null
            return
        }
        val result = autocompleteSuggestions(
            language = syntaxLanguage,
            text = value.text,
            cursor = selection.end,
            manualTrigger = manualTrigger,
        )
        autocompleteState = result?.let {
            AutocompleteMenuState(
                range = it.range,
                suggestions = it.suggestions,
            )
        }
    }

    fun acceptAutocompleteSuggestion(suggestion: AutocompleteSuggestion) {
        val state = autocompleteState ?: return
        onEditorValueChange(applyAutocompleteSuggestion(editorValue, state.range, suggestion))
        autocompleteState = null
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(editorValue.selection, editorValue.text, syntaxLanguage) {
        val visibleAutocomplete = autocompleteState
        if (!editorValue.selection.collapsed) {
            autocompleteState = null
        } else if (
            visibleAutocomplete != null &&
            editorValue.selection.end !in visibleAutocomplete.range.min..visibleAutocomplete.range.max
        ) {
            autocompleteState = null
        }
    }

    LaunchedEffect(safeCursorOffset, softWrap, layoutResult, viewportWidthPx, viewportHeightPx, text) {
        val result = layoutResult ?: return@LaunchedEffect
        val caretOffset = safeCursorOffset.coerceIn(0, result.layoutInput.text.length)
        if (caretOffset !in 0..result.layoutInput.text.length) {
            return@LaunchedEffect
        }
        val caretRect = result.getCursorRect(caretOffset)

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
                    onValueChange = { updatedValue ->
                        onEditorValueChange(updatedValue)
                        refreshAutocomplete(updatedValue)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onPreviewKeyEvent { event ->
                            val visibleAutocomplete = autocompleteState
                            when {
                                visibleAutocomplete != null &&
                                    event.type == KeyEventType.KeyDown &&
                                    event.key == Key.Escape -> {
                                    autocompleteState = null
                                    true
                                }

                                visibleAutocomplete != null &&
                                    event.type == KeyEventType.KeyDown &&
                                    event.key == Key.DirectionDown -> {
                                    autocompleteState = visibleAutocomplete.copy(
                                        selectedIndex = (visibleAutocomplete.selectedIndex + 1)
                                            .coerceAtMost(visibleAutocomplete.suggestions.lastIndex)
                                    )
                                    true
                                }

                                visibleAutocomplete != null &&
                                    event.type == KeyEventType.KeyDown &&
                                    event.key == Key.DirectionUp -> {
                                    autocompleteState = visibleAutocomplete.copy(
                                        selectedIndex = (visibleAutocomplete.selectedIndex - 1).coerceAtLeast(0)
                                    )
                                    true
                                }

                                visibleAutocomplete != null &&
                                    event.type == KeyEventType.KeyDown &&
                                    (event.key == Key.Enter || event.key == Key.Tab) -> {
                                    acceptAutocompleteSuggestion(
                                        visibleAutocomplete.suggestions[visibleAutocomplete.selectedIndex]
                                    )
                                    true
                                }

                                event.type == KeyEventType.KeyDown &&
                                    event.isCtrlPressed &&
                                    event.key == Key.Spacebar -> {
                                    refreshAutocomplete(editorValue, manualTrigger = true)
                                    true
                                }

                                else -> handleHtmlEditorKeyCommand(
                                    editorMode = editorMode,
                                    editorValue = editorValue,
                                    onEditorValueChange = onEditorValueChange,
                                    tabSize = tabSize,
                                    event = event,
                                )
                            }
                        }
                        .testTag("editorField"),
                    textStyle = editorTextStyle,
                    visualTransformation = syntaxTransformation,
                    singleLine = false,
                    minLines = 1,
                    maxLines = Int.MAX_VALUE,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    onTextLayout = { result ->
                        layoutResult = result
                    },
                )

                val autocompleteMenu = autocompleteState
                val caretRect = layoutResult?.let { result ->
                    val caretOffset = safeCursorOffset.coerceIn(0, result.layoutInput.text.length)
                    if (caretOffset in 0..result.layoutInput.text.length) {
                        result.getCursorRect(caretOffset)
                    } else {
                        null
                    }
                }
                if (autocompleteMenu != null && caretRect != null) {
                    Surface(
                        modifier = Modifier
                            .offset(
                                x = with(density) { caretRect.left.toDp() },
                                y = with(density) { (caretRect.bottom + 8f).toDp() },
                            )
                            .width(220.dp),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        tonalElevation = 6.dp,
                        shadowElevation = 8.dp,
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            autocompleteMenu.suggestions.forEachIndexed { index, suggestion ->
                                val selected = index == autocompleteMenu.selectedIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            }
                                        )
                                        .clickable { acceptAutocompleteSuggestion(suggestion) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = suggestion.label,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    Text(
                                        text = suggestion.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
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

private data class AutocompleteMenuState(
    val range: TextRange,
    val suggestions: List<AutocompleteSuggestion>,
    val selectedIndex: Int = 0,
)

private fun TextRange.normalized(): TextRange = TextRange(min, max)

private fun TextRange.coerceInText(textLength: Int): TextRange {
    if (textLength == 0) {
        return TextRange.Zero
    }
    return TextRange(
        start = start.coerceIn(0, textLength),
        end = end.coerceIn(0, textLength),
    )
}

private fun handleHtmlEditorKeyCommand(
    editorMode: EditorMode,
    editorValue: TextFieldValue,
    onEditorValueChange: (TextFieldValue) -> Unit,
    tabSize: Int,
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
        tabSize = tabSize,
    ) ?: return false

    if (updatedValue != editorValue) {
        onEditorValueChange(updatedValue)
    }
    return true
}
