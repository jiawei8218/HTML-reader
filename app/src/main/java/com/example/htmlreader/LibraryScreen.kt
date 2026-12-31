package com.example.htmlreader

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.htmlreader.data.DocProgress
import kotlinx.coroutines.launch
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LibraryScreen(
    vm: ReaderViewModel,
    onPickFolder: () -> Unit,
    onOpen: (DocEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(vm.notice) {
        vm.notice?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.consumeNotice()
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) scope.launch { vm.exportBackupTo(uri) }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) scope.launch { vm.importBackupFrom(uri) }
    }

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
        onResetProgress = { vm.resetDocProgress(it.path) },
        onClearAnnotations = { vm.clearDocAnnotations(it.path) },
        onBackup = {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault()).format(Date())
            backupLauncher.launch("html-reader-backup-$stamp.json")
        },
        onRestore = { restoreLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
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
    onResetProgress: (DocEntry) -> Unit = {},
    onClearAnnotations: (DocEntry) -> Unit = {},
    onBackup: () -> Unit = {},
    onRestore: () -> Unit = {},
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
                    .padding(start = 22.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "书库",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = when {
                            !hasFolder -> "把本地 HTML 文档收进一个安静的地方"
                            scanning -> "正在同步书库…"
                            else -> "${docs.size} 篇文档 · 已离线收纳"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (hasFolder) {
                    CircleActionButton(
                        icon = Icons.Filled.Refresh,
                        contentDescription = "重新扫描",
                        onClick = onRefresh,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Box {
                    CircleActionButton(
                        icon = Icons.Filled.MoreVert,
                        contentDescription = "更多",
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        tonalElevation = 0.dp,
                        shadowElevation = 12.dp,
                    ) {
                        DropdownMenuItem(
                            text = { Text("更换文件夹") },
                            onClick = {
                                menuOpen = false
                                onPickFolder()
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        DropdownMenuItem(
                            text = { Text("备份数据") },
                            onClick = {
                                menuOpen = false
                                onBackup()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("恢复数据") },
                            onClick = {
                                menuOpen = false
                                onRestore()
                            },
                        )
                        if (hasFolder) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                            LibrarySort.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text("排序：${option.label}") },
                                    trailingIcon = {
                                        if (option == sort) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    },
                                    onClick = {
                                        menuOpen = false
                                        onSortChange(option)
                                    },
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (staleCount > 0) "清理失效记录（$staleCount）"
                                        else "清理失效记录"
                                    )
                                },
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
        },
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
                    onResetProgress = onResetProgress,
                    onClearAnnotations = onClearAnnotations,
                )
            }
        }
    }
}

@Composable
private fun CircleActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(19.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryGrid(
    docs: List<DocEntry>,
    progress: Map<String, DocProgress>,
    annotationCounts: Map<String, Int>,
    query: String,
    onQueryChange: (String) -> Unit,
    sort: LibrarySort,
    onOpen: (DocEntry) -> Unit,
    onResetProgress: (DocEntry) -> Unit,
    onClearAnnotations: (DocEntry) -> Unit,
) {
    var actionDoc by remember { mutableStateOf<DocEntry?>(null) }
    var detailDoc by remember { mutableStateOf<DocEntry?>(null) }
    var confirmResetDoc by remember { mutableStateOf<DocEntry?>(null) }
    var confirmClearDoc by remember { mutableStateOf<DocEntry?>(null) }

    val collator = remember { Collator.getInstance(Locale.CHINA) }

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
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (query.isBlank()) "全部文档" else "搜索结果",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${visible.size} 篇",
                    style = MaterialTheme.typography.bodySmall,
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
                onLongClick = { actionDoc = doc },
                onMoreClick = { actionDoc = doc },
            )
        }
    }

    actionDoc?.let { doc ->
        val notes = annotationCounts[doc.path] ?: 0
        ModalBottomSheet(
            onDismissRequest = { actionDoc = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp)) {
                Row(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BookCover(
                        title = doc.display,
                        path = doc.path,
                        modifier = Modifier.width(44.dp).height(60.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = doc.display,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = buildString {
                                append("已读 ${((progress[doc.path]?.ratio ?: 0f) * 100).roundToInt()}%")
                                append(" · ").append(notes).append(" 条标注")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                DocActionRow(
                    icon = Icons.Filled.Refresh,
                    title = "从头开始读",
                    subtitle = "清除这篇的阅读进度，保留标注",
                    onClick = {
                        actionDoc = null
                        confirmResetDoc = doc
                    },
                )
                DocActionRow(
                    icon = Icons.Filled.Delete,
                    title = if (notes > 0) "清除该篇标注（$notes 条）" else "清除该篇标注",
                    subtitle = "删除这篇文档的所有高亮与笔记",
                    enabled = notes > 0,
                    onClick = {
                        actionDoc = null
                        confirmClearDoc = doc
                    },
                )
                DocActionRow(
                    icon = Icons.Filled.Info,
                    title = "查看文件详情",
                    subtitle = "路径、阅读进度与标注统计",
                    onClick = {
                        actionDoc = null
                        detailDoc = doc
                    },
                )
            }
        }
    }

    detailDoc?.let { doc ->
        val p = progress[doc.path]
        AlertDialog(
            onDismissRequest = { detailDoc = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(24.dp),
            title = { Text("文件详情") },
            text = {
                Column {
                    DetailLine("标题", doc.display)
                    Spacer(Modifier.height(10.dp))
                    DetailLine("相对路径", doc.path)
                    Spacer(Modifier.height(10.dp))
                    DetailLine(
                        label = "阅读状态",
                        value = buildString {
                            if (p == null || p.ratio <= 0.01f) {
                                append("未读")
                            } else {
                                append("已读 ${(p.ratio * 100).roundToInt()}%")
                                if (!p.headingText.isNullOrBlank()) append(" · ").append(p.headingText)
                            }
                            append(" · ").append(annotationCounts[doc.path] ?: 0).append(" 条标注")
                        },
                    )
                    if (doc.name != doc.display) {
                        Spacer(Modifier.height(10.dp))
                        DetailLine("文件名", doc.name)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailDoc = null }) { Text("知道了") }
            },
        )
    }

    confirmResetDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { confirmResetDoc = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(24.dp),
            title = { Text("从头开始读？") },
            text = { Text("将清除《${doc.display}》的阅读进度，已有标注会保留。") },
            confirmButton = {
                TextButton(onClick = {
                    onResetProgress(doc)
                    confirmResetDoc = null
                }) { Text("从头开始") }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetDoc = null }) { Text("取消") }
            },
        )
    }

    confirmClearDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { confirmClearDoc = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(24.dp),
            title = { Text("清除该篇全部标注？") },
            text = { Text("《${doc.display}》的 ${annotationCounts[doc.path] ?: 0} 条高亮和笔记会被删除，删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    onClearAnnotations(doc)
                    confirmClearDoc = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearDoc = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(2.dp))
    Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun DocActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    if (enabled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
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
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f))
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "清空",
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun ContinueCard(doc: DocEntry, progress: DocProgress?, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val ratio = progress?.ratio ?: 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Color(0xFF165C43).copy(alpha = 0.28f),
                spotColor = Color(0xFF165C43).copy(alpha = 0.32f),
            )
            .clip(shape)
            .clickable(onClick = onOpen)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF237B5C), Color(0xFF103F30))
                )
            ),
    ) {
        // 右上柔光圆层叠，营造纸张般的纵深而不是死板的色块
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 30.dp, y = (-50).dp)
                .size(170.dp)
                .background(Color.White.copy(alpha = 0.055f), CircleShape)
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-18).dp, y = (-70).dp)
                .size(120.dp)
                .background(Color.White.copy(alpha = 0.045f), CircleShape)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "继续阅读",
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                    color = Color(0xFFA8E6C8),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = doc.display,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = progress?.headingText?.takeIf { !it.isNullOrBlank() } ?: doc.path,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(18.dp))
                SlimProgressBar(
                    progress = ratio,
                    height = 3.dp,
                    color = Color(0xFFA8E6C8),
                    trackColor = Color.White.copy(alpha = 0.2f),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "已读 ${(ratio * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFD4F3E4),
                )
            }
            Spacer(Modifier.width(18.dp))
            // 像一本放在书架上的实体书：底部垫一层浅色书页厚度，再压一张奶白纸面封面
            Box(Modifier.width(80.dp).height(110.dp)) {
                Box(
                    Modifier
                        .matchParentSize()
                        .padding(start = 3.dp, top = 4.dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 7.dp, bottomEnd = 7.dp, bottomStart = 3.dp))
                        .background(Color(0xFFD7E5DC))
                )
                BookCover(
                    title = doc.display,
                    path = doc.path,
                    coverIndex = 1,
                    modifier = Modifier
                        .matchParentSize()
                        .padding(bottom = 3.dp)
                        .offset(x = (-1).dp, y = (-1).dp),
                )
            }
        }
    }
}

private data class CoverPalette(
    val top: Color,
    val bottom: Color,
    val ink: Color,
    val accent: Color,
)

private val CoverPalettes = listOf(
    // 0 墨绿
    CoverPalette(Color(0xFF2B7D5F), Color(0xFF164B38), Color(0xFFF4FBF7), Color(0xFFF2C14E)),
    // 1 米白纸面
    CoverPalette(Color(0xFFF6F9F4), Color(0xFFE3EEE5), Color(0xFF165C43), Color(0xFFD39B32)),
    // 2 青灰松绿
    CoverPalette(Color(0xFF3E6D70), Color(0xFF23484C), Color(0xFFEBF6F5), Color(0xFFA8E0CC)),
    // 3 浅燕麦（柔和纸调，不做成沉重棕块）
    CoverPalette(Color(0xFFF3ECDD), Color(0xFFE5D9C2), Color(0xFF4A3822), Color(0xFFC47A4D)),
    // 4 浅鼠尾草绿
    CoverPalette(Color(0xFFDCECE2), Color(0xFFC2DFCE), Color(0xFF14573F), Color(0xFF165C43)),
)

/**
 * 书封缩略块：不对称圆角模拟左侧书脊，叠一条书脊高光与装饰色带。
 * 用标题首字做大字封面字（像精装书封面题字），比塞一长串小字耐看得多。
 */
@Composable
internal fun BookCover(
    title: String,
    path: String,
    modifier: Modifier = Modifier,
    coverIndex: Int? = null,
) {
    val index = coverIndex ?: ((path.hashCode() and 0x7fffffff) % CoverPalettes.size)
    val palette = CoverPalettes[index]
    val shape = RoundedCornerShape(topStart = 3.dp, topEnd = 8.dp, bottomEnd = 8.dp, bottomStart = 3.dp)
    val initial = remember(title) {
        val t = title.trim()
        val year = Regex("^(\\d{4})\\b").find(t)?.groupValues?.get(1)
        year ?: run {
            val ch = t.firstOrNull { it.code in 0x4E00..0x9FFF } ?: t.firstOrNull { it.isLetterOrDigit() }
            ch?.toString() ?: "文"
        }
    }
    val initialSize = if (initial.length > 1) 13.sp else 22.sp

    Box(
        modifier = modifier
            .shadow(elevation = 2.dp, shape = shape, clip = false)
            .clip(shape)
            .background(Brush.linearGradient(listOf(palette.top, palette.bottom)))
            .border(0.7.dp, Color.Black.copy(alpha = 0.07f), shape),
    ) {
        // 书脊高光与压痕
        Box(
            Modifier
                .fillMaxHeight()
                .width(3.dp)
                .background(Color.White.copy(alpha = 0.22f))
        )
        Box(
            Modifier
                .fillMaxHeight()
                .padding(start = 3.dp)
                .width(1.dp)
                .background(palette.ink.copy(alpha = 0.10f))
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 9.dp, end = 7.dp, top = 9.dp, bottom = 8.dp),
        ) {
            Box(
                Modifier
                    .width(12.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.accent)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = initial,
                color = palette.ink,
                fontSize = initialSize,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = if (initial.length > 1) 0.3.sp else 0.sp,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .fillMaxWidth(0.85f)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(palette.ink.copy(alpha = 0.32f))
            )
            Spacer(Modifier.height(3.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.55f)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(palette.ink.copy(alpha = 0.2f))
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocCard(
    doc: DocEntry,
    progress: DocProgress?,
    noteCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onMoreClick: () -> Unit = {},
) {
    val hasProgress = progress != null && progress.ratio > 0.01f
    val ratio = if (hasProgress) progress.ratio else 0f
    val folderLabel = remember(doc.path) {
        val parent = doc.path.substringBeforeLast('/', "")
        if (parent.isEmpty()) "HTML 文档" else parent
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(start = 13.dp, end = 8.dp, top = 13.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCover(
                title = doc.display,
                path = doc.path,
                modifier = Modifier.width(50.dp).height(68.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = doc.display,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, lineHeight = 21.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (hasProgress && !progress?.headingText.isNullOrBlank()) {
                        progress!!.headingText!!
                    } else {
                        folderLabel
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(9.dp))
                SlimProgressBar(
                    progress = ratio,
                    height = 3.dp,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = buildString {
                        append(if (hasProgress) "已读 ${(ratio * 100).roundToInt()}%" else "未读")
                        if (noteCount > 0) append("  ·  ").append(noteCount).append(" 条标注")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasProgress) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMoreClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = "更多操作",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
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
                .size(72.dp)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.List,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            desc,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onAction,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        ) { Text(actionLabel) }
    }
}
