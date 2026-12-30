package com.example.htmlreader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "书库",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            !hasFolder -> "把本地 HTML 文档收进一个安静的地方"
                            scanning -> "正在扫描文件夹…"
                            else -> "共 ${docs.size} 篇 · 本地 HTML 文档"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (hasFolder) {
                    FilledTonalIconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "重新扫描")
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Box {
                    FilledTonalIconButton(onClick = { menuOpen = true }) {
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
            }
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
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
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 一小段墨绿竖条做分组标记
                Box(
                    Modifier
                        .width(4.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(Modifier.width(8.dp))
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
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "搜索标题或路径",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "清空",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueCard(doc: DocEntry, progress: DocProgress?, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onOpen)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1C6A4F), Color(0xFF0E4331))
                )
            )
    ) {
        // 右上角淡色圆做一点层次，避免整块死板
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 36.dp, y = (-44).dp)
                .size(150.dp)
                .background(Color.White.copy(alpha = 0.06f), CircleShape)
        )
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = "继续阅读",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = CircleShape,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.padding(7.dp).size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = doc.display,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (progress != null) {
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { progress.ratio },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = Color(0xFFB8F0D4),
                    trackColor = Color.White.copy(alpha = 0.18f),
                    strokeCap = StrokeCap.Round,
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
                    color = Color.White.copy(alpha = 0.8f),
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
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = doc.display,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (noteCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    NoteCountBadge(noteCount)
                }
            }
            Spacer(Modifier.height(5.dp))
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
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                )
                Spacer(Modifier.height(7.dp))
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
        shape = RoundedCornerShape(50),
    ) {
        Text(
            text = "$count 条标注",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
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
        Box(
            Modifier
                .size(64.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.List,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            desc,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        Button(onClick = onAction, shape = RoundedCornerShape(14.dp)) { Text(actionLabel) }
    }
}
