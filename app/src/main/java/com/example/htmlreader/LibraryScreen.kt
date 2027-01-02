package com.example.htmlreader

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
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
    section: AppSection,
    onSectionChange: (AppSection) -> Unit,
    onPickFolder: () -> Unit,
    onOpen: (DocEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var preparingShare by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        vm.refreshFolderWriteState()
    }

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

    val shareDoc: (DocEntry, Boolean) -> Unit = { doc, toWeChat ->
        if (!preparingShare) {
            preparingShare = true
            scope.launch {
                try {
                    val uri = vm.prepareShareUri(doc)
                    if (uri != null) {
                        val ok = DocFileActions.startShare(context, uri, doc.name, toWeChat)
                        if (!ok) {
                            Toast.makeText(context, "没有找到可接收文件的分享应用", Toast.LENGTH_SHORT).show()
                        }
                    }
                } finally {
                    preparingShare = false
                }
            }
        }
    }

    LibraryContent(
        section = section,
        onSectionChange = onSectionChange,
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
        viewMode = vm.libraryView,
        onViewModeChange = { vm.useLibraryView(it) },
        folderCanWrite = vm.folderCanWrite,
        hasWeChat = vm.wechatInstalled,
        preparingShare = preparingShare,
        onDeleteDocument = { vm.deleteDoc(it) },
        onShareDocument = { shareDoc(it, false) },
        onShareToWeChat = { shareDoc(it, true) },
    )
}

/**
 * 书库界面本身不依赖 ViewModel，方便单独预览和 Paparazzi 截图。
 * 图标视图：自适应封面栅格（手机两列、内屏多列）；
 * 文件列表视图：按文件展示文件名、目录、大小、日期与快捷分享/删除操作。
 */
@Composable
fun LibraryContent(
    section: AppSection = AppSection.LIBRARY,
    onSectionChange: (AppSection) -> Unit = {},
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
    viewMode: LibraryView = LibraryView.ICON,
    onViewModeChange: (LibraryView) -> Unit = {},
    folderCanWrite: Boolean = true,
    hasWeChat: Boolean = true,
    preparingShare: Boolean = false,
    onDeleteDocument: (DocEntry) -> Unit = {},
    onShareDocument: (DocEntry) -> Unit = {},
    onShareToWeChat: (DocEntry) -> Unit = {},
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
            Column(modifier = Modifier.fillMaxWidth()) {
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
                        if (hasFolder && !folderCanWrite) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "开启写入权限",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onPickFolder()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("更换书库文件夹") },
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
                SectionSwitcher(
                    selected = section,
                    onSelect = onSectionChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 16.dp, bottom = 10.dp),
                )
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

                else -> LibraryBrowser(
                    docs = docs,
                    progress = progress,
                    annotationCounts = annotationCounts,
                    query = query,
                    onQueryChange = onQueryChange,
                    sort = sort,
                    onOpen = onOpen,
                    viewMode = viewMode,
                    onViewModeChange = onViewModeChange,
                    folderCanWrite = folderCanWrite,
                    hasWeChat = hasWeChat,
                    preparingShare = preparingShare,
                    onPickFolder = onPickFolder,
                    onResetProgress = onResetProgress,
                    onClearAnnotations = onClearAnnotations,
                    onDeleteDocument = onDeleteDocument,
                    onShareDocument = onShareDocument,
                    onShareToWeChat = onShareToWeChat,
                )
            }
        }
    }
}

@Composable
internal fun CircleActionButton(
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
private fun LibraryBrowser(
    docs: List<DocEntry>,
    progress: Map<String, DocProgress>,
    annotationCounts: Map<String, Int>,
    query: String,
    onQueryChange: (String) -> Unit,
    sort: LibrarySort,
    onOpen: (DocEntry) -> Unit,
    viewMode: LibraryView,
    onViewModeChange: (LibraryView) -> Unit,
    folderCanWrite: Boolean,
    hasWeChat: Boolean,
    preparingShare: Boolean,
    onPickFolder: () -> Unit,
    onResetProgress: (DocEntry) -> Unit,
    onClearAnnotations: (DocEntry) -> Unit,
    onDeleteDocument: (DocEntry) -> Unit,
    onShareDocument: (DocEntry) -> Unit,
    onShareToWeChat: (DocEntry) -> Unit,
) {
    var actionDoc by remember { mutableStateOf<DocEntry?>(null) }
    var detailDoc by remember { mutableStateOf<DocEntry?>(null) }
    var confirmResetDoc by remember { mutableStateOf<DocEntry?>(null) }
    var confirmClearDoc by remember { mutableStateOf<DocEntry?>(null) }
    var confirmDeleteDoc by remember { mutableStateOf<DocEntry?>(null) }

    val collator = remember { Collator.getInstance(Locale.CHINA) }
    val visible = remember(docs, progress, query, sort) {
        filterAndSortDocs(docs, progress, query, sort, collator)
    }

    val latest = remember(docs, progress) {
        docs.filter { progress[it.path] != null }
            .maxByOrNull { progress[it.path]?.updatedAt ?: 0L }
    }

    LazyVerticalGrid(
        columns = if (viewMode == LibraryView.ICON) {
            GridCells.Adaptive(minSize = 164.dp)
        } else {
            GridCells.Fixed(1)
        },
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
            SearchField(query = query, onQueryChange = onQueryChange)
        }

        item(key = "view-switch", span = { GridItemSpan(maxLineSpan) }) {
            LibraryViewSwitcher(viewMode = viewMode, onChange = onViewModeChange)
        }

        if (!folderCanWrite) {
            item(key = "readonly-banner", span = { GridItemSpan(maxLineSpan) }) {
                ReadOnlyBanner(onAuthorize = onPickFolder)
            }
        }

        // 图标视图突出「继续阅读」书架卡；文件列表视图优先把行密度留给文件本身
        if (latest != null && query.isBlank() && viewMode == LibraryView.ICON) {
            item(key = "continue", span = { GridItemSpan(maxLineSpan) }) {
                ContinueCard(
                    doc = latest,
                    progress = progress[latest.path],
                    onOpen = { onOpen(latest) },
                )
            }
        }

        item(key = "section-header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (query.isBlank()) "全部文档" else "搜索结果",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                if (preparingShare) {
                    Text(
                        text = "正在准备文件…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
                Text(
                    text = "${visible.size} 篇",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(visible, key = { it.path }) { doc ->
            when (viewMode) {
                LibraryView.ICON -> DocIconCard(
                    doc = doc,
                    progress = progress[doc.path],
                    noteCount = annotationCounts[doc.path] ?: 0,
                    preparingShare = preparingShare,
                    onClick = { onOpen(doc) },
                    onLongClick = { actionDoc = doc },
                    onMoreClick = { actionDoc = doc },
                    onShareClick = { onShareDocument(doc) },
                )

                LibraryView.LIST -> DocListRow(
                    doc = doc,
                    progress = progress[doc.path],
                    noteCount = annotationCounts[doc.path] ?: 0,
                    preparingShare = preparingShare,
                    onClick = { onOpen(doc) },
                    onLongClick = { actionDoc = doc },
                    onMoreClick = { actionDoc = doc },
                    onShareClick = { onShareDocument(doc) },
                    onDeleteClick = { confirmDeleteDoc = doc },
                )
            }
        }
    }

    actionDoc?.let { doc ->
        ModalBottomSheet(
            onDismissRequest = { actionDoc = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            DocActionSheetContent(
                doc = doc,
                progress = progress[doc.path],
                noteCount = annotationCounts[doc.path] ?: 0,
                hasWeChat = hasWeChat,
                preparingShare = preparingShare,
                onOpenDoc = {
                    actionDoc = null
                    onOpen(doc)
                },
                onShareToWeChat = {
                    actionDoc = null
                    onShareToWeChat(doc)
                },
                onShareDocument = {
                    actionDoc = null
                    onShareDocument(doc)
                },
                onResetProgress = {
                    actionDoc = null
                    confirmResetDoc = doc
                },
                onClearAnnotations = {
                    actionDoc = null
                    confirmClearDoc = doc
                },
                onShowDetails = {
                    actionDoc = null
                    detailDoc = doc
                },
                onDelete = {
                    actionDoc = null
                    confirmDeleteDoc = doc
                },
            )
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
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DetailLine("标题", doc.display)
                    Spacer(Modifier.height(10.dp))
                    DetailLine("文件名", doc.name)
                    Spacer(Modifier.height(10.dp))
                    DetailLine("相对路径", doc.path)
                    if (doc.sizeBytes > 0) {
                        Spacer(Modifier.height(10.dp))
                        DetailLine("文件大小", formatFileSize(doc.sizeBytes))
                    }
                    if (doc.lastModified > 0) {
                        Spacer(Modifier.height(10.dp))
                        DetailLine("最后修改", formatFullDate(doc.lastModified))
                    }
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
                            append(" · ").append(annotationCounts[doc.path] ?: 0).append(" 条笔记")
                        },
                    )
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
            text = { Text("将清除《${doc.display}》的阅读进度，已有笔记会保留。") },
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
            title = { Text("清除该篇全部笔记？") },
            text = { Text("《${doc.display}》的 ${annotationCounts[doc.path] ?: 0} 条笔记会被删除，删除后无法恢复。") },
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

    confirmDeleteDoc?.let { doc ->
        DeleteDocumentDialog(
            doc = doc,
            noteCount = annotationCounts[doc.path] ?: 0,
            folderCanWrite = folderCanWrite,
            onConfirm = { onDeleteDocument(doc) },
            onDismiss = { confirmDeleteDoc = null },
        )
    }
}

@Composable
internal fun DocActionSheetContent(
    doc: DocEntry,
    progress: DocProgress?,
    noteCount: Int,
    hasWeChat: Boolean,
    preparingShare: Boolean,
    onOpenDoc: () -> Unit,
    onShareToWeChat: () -> Unit,
    onShareDocument: () -> Unit,
    onResetProgress: () -> Unit,
    onClearAnnotations: () -> Unit,
    onShowDetails: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
    ) {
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
                    text = doc.path,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "已读 ${((progress?.ratio ?: 0f) * 100).roundToInt()}% · $noteCount 条笔记",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        DocActionRow(
            icon = Icons.AutoMirrored.Filled.ArrowForward,
            title = "打开阅读",
            subtitle = if ((progress?.ratio ?: 0f) > 0.01f) "从上次位置继续阅读" else "从头开始阅读",
            onClick = onOpenDoc,
        )
        if (hasWeChat) {
            DocActionRow(
                icon = AppIcons.WeChat,
                title = "分享到微信",
                subtitle = "把 .html 原文件作为文件发送给微信好友",
                enabled = !preparingShare,
                onClick = onShareToWeChat,
            )
        }
        DocActionRow(
            icon = Icons.Filled.Share,
            title = if (hasWeChat) "通过其他应用分享" else "分享文件",
            subtitle = "调起系统分享面板发送原文件",
            enabled = !preparingShare,
            onClick = onShareDocument,
        )
        DocActionRow(
            icon = Icons.Filled.Refresh,
            title = "从头开始读",
            subtitle = "清除这篇的阅读进度，保留笔记和文件",
            onClick = onResetProgress,
        )
        DocActionRow(
            icon = Icons.Filled.Close,
            title = if (noteCount > 0) "清除该篇笔记（$noteCount 条）" else "清除该篇笔记",
            subtitle = "删除这篇文档的所有笔记",
            enabled = noteCount > 0,
            onClick = onClearAnnotations,
        )
        DocActionRow(
            icon = Icons.Filled.Info,
            title = "查看文件详情",
            subtitle = "路径、大小、阅读进度与笔记统计",
            onClick = onShowDetails,
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        DocActionRow(
            icon = Icons.Filled.Delete,
            title = "删除文件",
            subtitle = "从原文件夹删除 HTML 原文件（不可恢复）",
            danger = true,
            onClick = onDelete,
        )
    }
}

@Composable
internal fun DeleteDocumentDialog(
    doc: DocEntry,
    noteCount: Int,
    folderCanWrite: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(24.dp),
        title = { Text("删除这个 HTML 文件？") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("将从原文件夹永久删除以下文件，同时清除它的阅读进度与 $noteCount 条笔记：")
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = doc.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = doc.path,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "只删除选中的 HTML 文件，不删除同名 _files 资源目录。删除后无法撤销。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!folderCanWrite) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "提示：当前目录是只读授权，删除可能失败；请先在「⋮ → 开启写入权限」中授权。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) { Text("删除原文件", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

internal fun filterAndSortDocs(
    docs: List<DocEntry>,
    progress: Map<String, DocProgress>,
    query: String,
    sort: LibrarySort,
    collator: Collator = Collator.getInstance(Locale.CHINA),
): List<DocEntry> {
    val keyword = query.trim()
    val filtered = if (keyword.isEmpty()) {
        docs
    } else {
        docs.filter {
            it.display.contains(keyword, ignoreCase = true) ||
                it.name.contains(keyword, ignoreCase = true) ||
                it.path.contains(keyword, ignoreCase = true)
        }
    }
    return when (sort) {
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

/** 顶层双页签：书库 / 笔记，与视图切换胶囊保持同一视觉语言 */
@Composable
internal fun SectionSwitcher(
    selected: AppSection,
    onSelect: (AppSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(13.dp),
        modifier = modifier.height(40.dp),
    ) {
        Row(Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            AppSection.entries.forEach { item ->
                val active = item == selected
                val shape = RoundedCornerShape(10.dp)
                Surface(
                    color = if (active) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent,
                    shape = shape,
                    shadowElevation = if (active) 1.dp else 0.dp,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(shape)
                            .clickable { onSelect(item) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryViewSwitcher(
    viewMode: LibraryView,
    onChange: (LibraryView) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(13.dp),
        modifier = Modifier.fillMaxWidth().height(40.dp),
    ) {
        Row(Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            LibraryView.entries.forEach { mode ->
                val selected = mode == viewMode
                val shape = RoundedCornerShape(10.dp)
                Surface(
                    color = if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent,
                    shape = shape,
                    shadowElevation = if (selected) 1.dp else 0.dp,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(shape)
                            .clickable { onChange(mode) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (mode == LibraryView.ICON) AppIcons.Grid else AppIcons.FileList,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadOnlyBanner(onAuthorize: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "当前为只读授权，删除原文件前需开启写入权限",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onAuthorize,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text("去授权", style = MaterialTheme.typography.labelLarge)
            }
        }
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
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = when {
        !enabled -> MaterialTheme.colorScheme.outline
        danger -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    when {
                        !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh
                        danger -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.outline
                    danger -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                },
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
internal fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索标题、文件名或路径",
) {
    Row(
        modifier = modifier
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
                            text = placeholder,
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

/** 图标视图：封面大图居中，配合 2 行标题、目录与进度，像书架也像应用图标墙 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocIconCard(
    doc: DocEntry,
    progress: DocProgress?,
    noteCount: Int,
    preparingShare: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    onShareClick: () -> Unit,
) {
    val hasProgress = progress != null && progress.ratio > 0.01f
    val ratio = if (hasProgress) progress.ratio else 0f

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.width(76.dp).height(98.dp)) {
                BookCover(
                    title = doc.display,
                    path = doc.path,
                    modifier = Modifier.matchParentSize(),
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 1.dp,
                    modifier = Modifier.align(Alignment.BottomEnd).offset(x = 7.dp, y = 2.dp),
                ) {
                    Text(
                        text = if (doc.name.endsWith(".htm", ignoreCase = true)) "HTM" else "HTML",
                        fontSize = 7.5.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(38.dp), contentAlignment = Alignment.TopCenter) {
                Text(
                    text = doc.display,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, lineHeight = 19.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = parentFolderLabel(doc.path),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            SlimProgressBar(
                progress = ratio,
                height = 2.5.dp,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
            )
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        noteCount > 0 -> "$noteCount 条笔记"
                        hasProgress -> "已读 ${(ratio * 100).roundToInt()}%"
                        else -> "未读"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = if (hasProgress) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                CompactRowIcon(
                    icon = Icons.Filled.Share,
                    contentDescription = "分享文件",
                    enabled = !preparingShare,
                    onClick = onShareClick,
                    boxSize = 30,
                )
                CompactRowIcon(
                    icon = Icons.Filled.MoreVert,
                    contentDescription = "更多操作",
                    onClick = onMoreClick,
                    boxSize = 30,
                )
            }
        }
    }
}

/** 文件列表视图：类似文件管理器，直接看到文件名、目录、大小、日期和分享/删除按钮 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocListRow(
    doc: DocEntry,
    progress: DocProgress?,
    noteCount: Int,
    preparingShare: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    onShareClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val hasProgress = progress != null && progress.ratio > 0.01f
    val ratio = if (hasProgress) progress.ratio else 0f
    val meta = remember(doc) {
        buildString {
            append(parentFolderLabel(doc.path))
            if (doc.sizeBytes > 0) append(" · ").append(formatFileSize(doc.sizeBytes))
            if (doc.lastModified > 0) append(" · ").append(formatShortDate(doc.lastModified))
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(start = 12.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HtmlFileBadge(Modifier.width(40.dp).height(48.dp))
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = doc.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp, lineHeight = 20.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SlimProgressBar(
                        progress = ratio,
                        height = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.75f),
                        modifier = Modifier.width(42.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = buildString {
                            append(if (hasProgress) "已读 ${(ratio * 100).roundToInt()}%" else "未读")
                            if (noteCount > 0) append(" · ").append(noteCount).append(" 笔记")
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = if (hasProgress) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(2.dp))
            CompactRowIcon(
                icon = Icons.Filled.Share,
                contentDescription = "分享文件",
                enabled = !preparingShare,
                onClick = onShareClick,
            )
            CompactRowIcon(
                icon = Icons.Filled.Delete,
                contentDescription = "删除文件",
                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.9f),
                onClick = onDeleteClick,
            )
            CompactRowIcon(
                icon = Icons.Filled.MoreVert,
                contentDescription = "更多操作",
                onClick = onMoreClick,
                boxSize = 34,
            )
        }
    }
}

@Composable
private fun CompactRowIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color? = null,
    boxSize: Int = 36,
) {
    Box(
        modifier = Modifier
            .size(boxSize.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                tint != null -> tint
                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            },
            modifier = Modifier.size(17.dp),
        )
    }
}

/** 文件列表用的小号 HTML 文件徽标：右上角折角 + </> 代码符号 */
@Composable
private fun HtmlFileBadge(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                        MaterialTheme.colorScheme.primaryContainer,
                    )
                )
            )
            .border(0.7.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), shape),
    ) {
        Canvas(Modifier.align(Alignment.TopEnd).size(13.dp)) {
            val fold = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(fold, Color.White.copy(alpha = 0.8f))
        }
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "</>",
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "HTML",
                fontSize = 7.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
            )
        }
    }
}

private fun formatShortDate(at: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(at))

private fun formatFullDate(at: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(at))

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
            BookCover(
                title = doc.display,
                path = doc.path,
                coverIndex = 1,
                modifier = Modifier.width(78.dp).height(104.dp),
            )
        }
    }
}

private data class CoverPalette(
    val top: Color,
    val bottom: Color,
    val paper: Color,
    val fold: Color,
    val line: Color,
    val accent: Color,
)

/** 文档图标配色：翠绿、湖蓝的深色底与薄荷、暖沙、苔绿的浅色底搭配，白色纸页都能压住 */
private val CoverPalettes = listOf(
    CoverPalette(Color(0xFF2F8D69), Color(0xFF175C44), Color(0xFFF8FCF9), Color(0xFFD5EADF), Color(0xFF8FBCA8), Color(0xFFF2BE55)),
    CoverPalette(Color(0xFFC2E6D1), Color(0xFF9ACEB4), Color(0xFFFCFFFD), Color(0xFFD6EADD), Color(0xFF7FAE99), Color(0xFFDD9E36)),
    CoverPalette(Color(0xFF4E868C), Color(0xFF2D5E65), Color(0xFFF4FAF9), Color(0xFFC7E0DE), Color(0xFF82ACAF), Color(0xFFF1BA5C)),
    CoverPalette(Color(0xFFF1E4CE), Color(0xFFDAC4A0), Color(0xFFFFFDF8), Color(0xFFE6D4B7), Color(0xFFB39977), Color(0xFFC87848)),
    CoverPalette(Color(0xFF7BA382), Color(0xFF557D5C), Color(0xFFF9FCF8), Color(0xFFD5E4D6), Color(0xFF98B59C), Color(0xFFF0C064)),
)

/**
 * 文档图标：圆角彩色底板 + 白色折角纸页 + 三条文字线，其中一条用琥珀色标出。
 * 所有尺寸共用同一套比例，列表小图标和书库大图标都能保持清晰，不再用大字压封面。
 */
@Composable
internal fun BookCover(
    title: String,
    path: String,
    modifier: Modifier = Modifier,
    coverIndex: Int? = null,
) {
    val hashSource = path.ifEmpty { title }
    val index = coverIndex ?: ((hashSource.hashCode() and 0x7fffffff) % CoverPalettes.size)
    val palette = CoverPalettes[index]
    val shape = RoundedCornerShape(percent = 24)
    Box(
        modifier = modifier
            .shadow(elevation = 2.dp, shape = shape, clip = false)
            .clip(shape)
            .background(Brush.linearGradient(listOf(palette.top, palette.bottom)))
            .border(0.7.dp, Color.Black.copy(alpha = 0.08f), shape),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val left = w * 0.215f
            val right = w * 0.785f
            val top = h * 0.155f
            val bottom = h * 0.845f
            val corner = w * 0.085f
            val fold = minOf(w * 0.18f, h * 0.15f)

            fun paperPath(dx: Float, dy: Float) = Path().apply {
                moveTo(left + dx + corner, top + dy)
                lineTo(right + dx - fold, top + dy)
                lineTo(right + dx, top + dy + fold)
                lineTo(right + dx, bottom + dy - corner)
                arcTo(
                    Rect(right + dx - corner * 2, bottom + dy - corner * 2, right + dx, bottom + dy),
                    0f, 90f, false,
                )
                lineTo(left + dx + corner, bottom + dy)
                arcTo(
                    Rect(left + dx, bottom + dy - corner * 2, left + dx + corner * 2, bottom + dy),
                    90f, 90f, false,
                )
                lineTo(left + dx, top + dy + corner)
                arcTo(
                    Rect(left + dx, top + dy, left + dx + corner * 2, top + dy + corner * 2),
                    180f, 90f, false,
                )
                close()
            }

            // 纸页投影与本体：浅色底板上也能看清边界
            drawPath(paperPath(w * 0.014f, h * 0.022f), Color.Black.copy(alpha = 0.10f))
            drawPath(paperPath(0f, 0f), palette.paper)
            drawPath(paperPath(0f, 0f), Color.Black.copy(alpha = 0.07f), style = Stroke(width = w * 0.012f))

            // 折角：斜切掉的角上叠一层深一档的纸色
            val foldPath = Path().apply {
                moveTo(right - fold, top)
                lineTo(right, top + fold)
                lineTo(right - fold, top + fold)
                close()
            }
            drawPath(foldPath, palette.fold)

            // 文字线：第二行是琥珀色标记线
            val lineLeft = left + (right - left) * 0.18f
            val innerWidth = (right - left) * 0.64f
            val lineHeight = h * 0.052f
            val lineRadius = CornerRadius(lineHeight / 2f, lineHeight / 2f)
            drawRoundRect(
                color = palette.line,
                topLeft = Offset(lineLeft, top + (bottom - top) * 0.32f),
                size = Size(innerWidth * 0.80f, lineHeight),
                cornerRadius = lineRadius,
            )
            drawRoundRect(
                color = palette.accent,
                topLeft = Offset(lineLeft, top + (bottom - top) * 0.51f),
                size = Size(innerWidth * 0.94f, lineHeight * 1.12f),
                cornerRadius = CornerRadius(lineHeight * 0.56f, lineHeight * 0.56f),
            )
            drawRoundRect(
                color = palette.line.copy(alpha = 0.85f),
                topLeft = Offset(lineLeft, top + (bottom - top) * 0.70f),
                size = Size(innerWidth * 0.58f, lineHeight),
                cornerRadius = lineRadius,
            )
        }
    }
}

@Composable
internal fun EmptyHint(
    title: String,
    desc: String,
    actionLabel: String,
    onAction: () -> Unit,
    icon: ImageVector = Icons.AutoMirrored.Filled.List,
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
                icon,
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
