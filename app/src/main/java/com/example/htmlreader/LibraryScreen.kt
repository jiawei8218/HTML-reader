package com.example.htmlreader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.htmlreader.data.DocProgress
import java.text.Collator
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LibraryScreen(
    vm: ReaderViewModel,
    onPickFolder: () -> Unit,
    onOpen: (DocEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }

    LibraryContent(
        docs = vm.docs,
        progress = vm.progress,
        annotationCounts = vm.annotationCounts,
        query = query,
        onQueryChange = { query = it },
        hasFolder = vm.folderUri != null,
        scanning = vm.scanning,
        sort = vm.sort,
        onSortChange = { vm.useSort(it) },
        onCleanOrphans = { vm.cleanOrphans() },
        onPickFolder = onPickFolder,
        onRefresh = { vm.rescan() },
        onOpen = onOpen,
    )
}

/**
 * 书库界面本身不依赖 ViewModel，方便单独预览和测试。
 * 内屏 856dp 会自动排成两列，外屏 434dp 是单列。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryContent(
    docs: List<DocEntry>,
    progress: Map<String, DocProgress>,
    annotationCounts: Map<String, Int>,
    query: String,
    onQueryChange: (String) -> Unit,
    hasFolder: Boolean,
    scanning: Boolean,
    sort: LibrarySort,
    onSortChange: (LibrarySort) -> Unit,
    onCleanOrphans: () -> Unit,
    onPickFolder: () -> Unit,
    onRefresh: () -> Unit,
    onOpen: (DocEntry) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    // 有进度或标注、但文件已经从书库消失的条目数
    val staleCount = remember(docs, progress, annotationCounts) {
        val alive = docs.mapTo(HashSet()) { it.path }
        (progress.keys + annotationCounts.keys).count { it !in alive }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("书库") },
                actions = {
                    if (hasFolder) {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = "重新扫描")
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("更换文件夹") },
                                onClick = {
                                    menuOpen = false
                                    onPickFolder()
                                },
                            )
                            if (hasFolder) {
                                HorizontalDivider()
                                LibrarySort.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text("排序：${option.label}") },
                                        trailingIcon = {
                                            if (option == sort) {
                                                Icon(Icons.Filled.Check, contentDescription = null)
                                            }
                                        },
                                        onClick = {
                                            menuOpen = false
                                            onSortChange(option)
                                        },
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (staleCount > 0) "清理失效记录（$staleCount）"
                                            else "清理失效记录"
                                        )
                                    },
                                    // 书库为空时清空无从谈起；没有失效记录时也不必点
                                    enabled = staleCount > 0 && docs.isNotEmpty(),
                                    onClick = {
                                        menuOpen = false
                                        onCleanOrphans()
                                    },
                                )
                            }
                        }
                    }
                },
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                !hasFolder -> EmptyHint(
                    title = "还没有选择书库",
                    desc = "选一个存放 HTML 报告的文件夹，允许访问后就会列在这里",
                    actionLabel = "选择文件夹",
                    onAction = onPickFolder,
                )

                scanning && docs.isEmpty() -> CircularProgressIndicator(
                    Modifier.align(Alignment.Center)
                )

                docs.isEmpty() -> EmptyHint(
                    title = "没有找到 HTML",
                    desc = "这个文件夹（含子目录）里没有 .html 文件",
                    actionLabel = "重新扫描",
                    onAction = onRefresh,
                )

                else -> LibraryGrid(
                    docs = docs,
                    progress = progress,
                    annotationCounts = annotationCounts,
                    query = query,
                    onQueryChange = onQueryChange,
                    sort = sort,
                    onOpen = onOpen,
                )
            }
        }
    }
}

@Composable
private fun LibraryGrid(
    docs: List<DocEntry>,
    progress: Map<String, DocProgress>,
    annotationCounts: Map<String, Int>,
    query: String,
    onQueryChange: (String) -> Unit,
    sort: LibrarySort,
    onOpen: (DocEntry) -> Unit,
) {
    // 中文标题按拼音排要靠 Collator，构造有开销，缓存一份
    val collator = remember { Collator.getInstance(Locale.CHINA) }

    // 最近读过的排前面，没读过的按路径排 —— 几百篇的时候这个顺序最有用
    val visible = remember(docs, progress, query, sort) {
        val keyword = query.trim()
        val filtered = if (keyword.isEmpty()) {
            docs
        } else {
            docs.filter {
                it.display.contains(keyword, ignoreCase = true) ||
                    it.path.contains(keyword, ignoreCase = true)
            }
        }
        when (sort) {
            LibrarySort.RECENT -> filtered.sortedWith(
                compareByDescending<DocEntry> { progress[it.path]?.updatedAt ?: 0L }
                    .thenBy { it.path.lowercase() }
            )

            LibrarySort.NAME -> filtered.sortedWith(Comparator { a, b ->
                val byTitle = collator.compare(a.display, b.display)
                if (byTitle != 0) byTitle else a.path.compareTo(b.path)
            })
        }
    }

    val latest = remember(docs, progress) {
        docs.filter { progress[it.path] != null }
            .maxByOrNull { progress[it.path]?.updatedAt ?: 0L }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 320.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            SearchField(query = query, onQueryChange = onQueryChange)
        }

        if (latest != null && query.isBlank()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ContinueCard(
                    doc = latest,
                    progress = progress[latest.path],
                    onOpen = { onOpen(latest) },
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (query.isBlank()) "全部 ${visible.size} 篇" else "找到 ${visible.size} 篇",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(visible, key = { it.path }) { doc ->
            DocCard(
                doc = doc,
                progress = progress[doc.path],
                noteCount = annotationCounts[doc.path] ?: 0,
                onClick = { onOpen(doc) },
            )
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("搜索标题或路径") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "清空")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
    )
}

@Composable
private fun ContinueCard(doc: DocEntry, progress: DocProgress?, onOpen: () -> Unit) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = "继续阅读",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = doc.display,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (progress != null) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress.ratio },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = buildString {
                        append("读到 ${(progress.ratio * 100).roundToInt()}%")
                        if (!progress.headingText.isNullOrBlank()) {
                            append(" · ").append(progress.headingText)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DocCard(
    doc: DocEntry,
    progress: DocProgress?,
    noteCount: Int,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = doc.display,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (noteCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    NoteCountBadge(noteCount)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = doc.path,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            if (progress != null && progress.ratio > 0.01f) {
                LinearProgressIndicator(
                    progress = { progress.ratio },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = buildString {
                        append("读到 ${(progress.ratio * 100).roundToInt()}%")
                        if (!progress.headingText.isNullOrBlank()) {
                            append(" · ").append(progress.headingText)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = "未读",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NoteCountBadge(count: Int) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = CircleShape,
    ) {
        Text(
            text = "$count 条标注",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyHint(
    title: String,
    desc: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            desc,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onAction) { Text(actionLabel) }
    }
}
