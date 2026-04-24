package com.notepad.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notepad.app.desktop.JvmDocumentFileGateway
import kotlinx.coroutines.launch

private data class ExplorerNode(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val isExpanded: Boolean = false,
    val isLoading: Boolean = false,
    val childrenLoaded: Boolean = false,
    val children: List<String> = emptyList(),
)

private data class VisibleExplorerNode(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val isExpanded: Boolean,
    val isLoading: Boolean,
    val depth: Int,
)

@Composable
actual fun FileExplorerPane(
    activeDocumentName: String,
    activePath: String?,
    onOpenPath: (String) -> Unit,
    modifier: Modifier,
) {
    val gateway = remember { JvmDocumentFileGateway() }
    val scope = rememberCoroutineScope()
    val rootPath = remember(activePath) {
        activePath?.let(gateway::parentDirectory)
    }
    var nodes by remember(rootPath) {
        mutableStateOf<Map<String, ExplorerNode>>(
            rootPath?.let { path ->
                mapOf(
                    path to ExplorerNode(
                        path = path,
                        name = directoryLabel(path),
                        isDirectory = true,
                        isExpanded = true,
                        isLoading = true,
                    )
                )
            } ?: emptyMap()
        )
    }

    fun loadChildren(path: String) {
        scope.launch {
            nodes = nodes.toMutableMap().apply {
                val existing = getValue(path)
                put(
                    path,
                    existing.copy(
                        isExpanded = true,
                        isLoading = true,
                    )
                )
            }

            val entriesResult = runCatching { gateway.listDirectory(path) }
            val entries = entriesResult.getOrElse { emptyList() }
            nodes = nodes.toMutableMap().apply {
                entries.forEach { entry ->
                    put(
                        entry.path,
                        this[entry.path] ?: ExplorerNode(
                            path = entry.path,
                            name = entry.name,
                            isDirectory = entry.isDirectory,
                        )
                    )
                }
                val existing = getValue(path)
                put(
                    path,
                    existing.copy(
                        isExpanded = entriesResult.isSuccess,
                        isLoading = false,
                        childrenLoaded = entriesResult.isSuccess,
                        children = if (entriesResult.isSuccess) entries.map { it.path } else existing.children,
                    )
                )
            }
        }
    }

    LaunchedEffect(rootPath) {
        if (rootPath != null && nodes[rootPath]?.childrenLoaded != true) {
            loadChildren(rootPath)
        }
    }

    val visibleNodes = remember(nodes, rootPath) {
        buildVisibleNodes(
            rootPath = rootPath,
            nodes = nodes,
        )
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = rootPath?.let(::directoryLabel) ?: activeDocumentName,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = rootPath ?: activeDocumentName,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (rootPath == null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "-",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = activeDocumentName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(
                    items = visibleNodes,
                    key = { it.path },
                ) { item ->
                    val isActive = item.path == activePath
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                when {
                                    item.isDirectory && item.isExpanded -> {
                                        nodes = nodes.toMutableMap().apply {
                                            val existing = getValue(item.path)
                                            put(item.path, existing.copy(isExpanded = false))
                                        }
                                    }

                                    item.isDirectory -> {
                                        val node = nodes[item.path] ?: return@clickable
                                        if (node.childrenLoaded) {
                                            nodes = nodes.toMutableMap().apply {
                                                put(item.path, node.copy(isExpanded = true))
                                            }
                                        } else {
                                            loadChildren(item.path)
                                        }
                                    }

                                    else -> onOpenPath(item.path)
                                }
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isActive -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surface
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (8 + item.depth * 14).dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = when {
                                    item.isDirectory && item.isLoading -> "..."
                                    item.isDirectory && item.isExpanded -> "v"
                                    item.isDirectory -> ">"
                                    else -> "-"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildVisibleNodes(
    rootPath: String?,
    nodes: Map<String, ExplorerNode>,
): List<VisibleExplorerNode> {
    val root = rootPath?.let(nodes::get) ?: return emptyList()
    return buildList {
        root.children.forEach { childPath ->
            appendVisibleNode(
                target = this,
                path = childPath,
                depth = 0,
                nodes = nodes,
            )
        }
    }
}

private fun appendVisibleNode(
    target: MutableList<VisibleExplorerNode>,
    path: String,
    depth: Int,
    nodes: Map<String, ExplorerNode>,
) {
    val node = nodes[path] ?: return
    target += VisibleExplorerNode(
        path = node.path,
        name = node.name,
        isDirectory = node.isDirectory,
        isExpanded = node.isExpanded,
        isLoading = node.isLoading,
        depth = depth,
    )
    if (!node.isDirectory || !node.isExpanded) {
        return
    }
    node.children.forEach { childPath ->
        appendVisibleNode(
            target = target,
            path = childPath,
            depth = depth + 1,
            nodes = nodes,
        )
    }
}

private fun directoryLabel(path: String): String {
    return path
        .trimEnd('/', '\\')
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .ifBlank { path }
}
