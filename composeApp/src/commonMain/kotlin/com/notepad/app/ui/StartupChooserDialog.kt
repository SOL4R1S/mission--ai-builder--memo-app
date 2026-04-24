package com.notepad.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notepad.app.core.AppStrings
import com.notepad.app.core.StringKey

@Composable
fun StartupChooserDialog(
    strings: AppStrings,
    skipStartupDialog: Boolean,
    onSkipStartupDialogChange: (Boolean) -> Unit,
    onOpenFile: () -> Unit,
    onNewMarkdown: () -> Unit,
    onNewText: () -> Unit,
    onNewHtml: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val blockerInteraction = remember { MutableInteractionSource() }
    val actions = listOf(
        StartupAction(
            label = strings[StringKey.StartupOpenLabel],
            description = strings[StringKey.StartupOpenDescription],
            symbol = "[]",
            primary = true,
            onClick = onOpenFile,
        ),
        StartupAction(
            label = strings[StringKey.StartupMarkdownLabel],
            description = strings[StringKey.StartupMarkdownDescription],
            symbol = "#",
            onClick = onNewMarkdown,
        ),
        StartupAction(
            label = strings[StringKey.StartupTextLabel],
            description = strings[StringKey.StartupTextDescription],
            symbol = "TXT",
            onClick = onNewText,
        ),
        StartupAction(
            label = strings[StringKey.StartupHtmlLabel],
            description = strings[StringKey.StartupHtmlDescription],
            symbol = "<>",
            onClick = onNewHtml,
        ),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.66f))
            .clickable(
                interactionSource = blockerInteraction,
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 860.dp),
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 12.dp,
            shadowElevation = 16.dp,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val buttonRows = if (maxWidth >= 640.dp) {
                        listOf(actions)
                    } else {
                        actions.chunked(2)
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        buttonRows.forEach { rowActions ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                rowActions.forEach { action ->
                                    StartupActionTile(
                                        action = action,
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .sizeIn(minHeight = 150.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Checkbox(
                        checked = skipStartupDialog,
                        onCheckedChange = { onSkipStartupDialogChange(it) },
                    )
                    Text(
                        text = strings[StringKey.StartupDontShowAgain],
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun StartupActionTile(
    action: StartupAction,
    modifier: Modifier = Modifier,
) {
    if (action.primary) {
        Button(
            onClick = action.onClick,
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
        ) {
            StartupActionTileContent(action = action)
        }
    } else {
        FilledTonalButton(
            onClick = action.onClick,
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
        ) {
            StartupActionTileContent(action = action)
        }
    }
}

private data class StartupAction(
    val label: String,
    val description: String,
    val symbol: String,
    val primary: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun StartupActionTileContent(
    action: StartupAction,
) {
    val contentColor = LocalContentColor.current

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = action.symbol,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = contentColor,
            textAlign = TextAlign.Center,
        )
        Text(
            text = action.label,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            textAlign = TextAlign.Center,
        )
        Text(
            text = action.description,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = contentColor.copy(alpha = 0.78f),
            textAlign = TextAlign.Center,
        )
    }
}
