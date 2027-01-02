package com.example.htmlreader

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.htmlreader.data.AnnotationEntity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* ---------------- 数据聚合与筛选（纯函数，方便单测） ---------------- */

internal data class AnnotationDocGroup(
    val doc: DocEntry,
    val annotations: List<AnnotationEntity>,
    val noteCount: Int,
    val latestAt: Long,
)

internal data class AnnotationHit(
    val doc: DocEntry,
    val annotation: AnnotationEntity,
)

/**
 * 按文档聚合标注：只保留当前书库里还能找到的文档，文档内按原文位置排序，
 * 文档之间按最近标记时间倒序。没有标注的文档不会出现在标注页。
 */
internal fun groupAnnotationsByDoc(
    annotations: List<AnnotationEntity>,
    docs: List<DocEntry>,
): List<AnnotationDocGroup> {
    if (annotations.isEmpty() || docs.isEmpty()) return emptyList()
    val docByPath = docs.associateBy { it.path }
    val buckets = LinkedHashMap<String, MutableList<AnnotationEntity>>()
    annotations.forEach { annotation ->
        if (annotation.docPath in docByPath) {
            buckets.getOrPut(annotation.docPath) { mutableListOf() }.add(annotation)
        }
    }
    return buckets.map { (path, list) ->
        val sorted = list.sortedWith(
            compareBy<AnnotationEntity> { it.start }.thenBy { it.createdAt }
        )
        AnnotationDocGroup(
            doc = docByPath.getValue(path),
            annotations = sorted,
            noteCount = sorted.count { it.note.isNotBlank() },
            latestAt = sorted.maxOfOrNull { it.createdAt } ?: 0L,
        )
    }.sortedWith(
        compareByDescending<AnnotationDocGroup> { it.latestAt }
            .thenBy { it.doc.display.lowercase() }
    )
}

/** 文档详情内筛选：关键词同时匹配原文与感悟；颜色是 NoteColors 下标 */
internal fun filterAnnotations(
    annotations: List<AnnotationEntity>,
    query: String = "",
    onlyWithNote: Boolean = false,
    color: Int? = null,
): List<AnnotationEntity> {
    val keyword = query.trim()
    return annotations.filter { annotation ->
        (!onlyWithNote || annotation.note.isNotBlank()) &&
            (color == null || annotation.color % NoteColors.size == color) &&
            (keyword.isEmpty() ||
                annotation.quote.contains(keyword, ignoreCase = true) ||
                annotation.note.contains(keyword, ignoreCase = true))
    }
}

/** 跨文档搜索：命中结果保留所在文档，界面以扁平卡片展示 */
internal fun searchAnnotations(
    groups: List<AnnotationDocGroup>,
    query: String,
): List<AnnotationHit> {
    val keyword = query.trim()
    if (keyword.isEmpty()) return emptyList()
    return groups.flatMap { group ->
        group.annotations
            .filter {
                it.quote.contains(keyword, ignoreCase = true) ||
                    it.note.contains(keyword, ignoreCase = true)
            }
            .map { AnnotationHit(group.doc, it) }
    }
}

internal fun annotationGroupMeta(count: Int, noteCount: Int): String = buildString {
    append(count).append(" 条笔记")
    if (noteCount > 0) append(" · ").append(noteCount).append(" 条感悟")
}

internal fun formatAnnotationDate(at: Long): String =
    SimpleDateFormat("yyyy年M月d日", Locale.getDefault()).format(Date(at))

/* ---------------- 页面入口 ---------------- */

/**
 * 标注页：按文档聚合展示所有高亮原文与个人感悟。
 * 折叠态：文档列表 → 该文档标注列表；展开态（宽 ≥ 720dp）：左文档、右标注。
 */
@Composable
fun AnnotationScreen(
    vm: ReaderViewModel,
    section: AppSection,
    onSectionChange: (AppSection) -> Unit,
    onOpenAnnotation: (DocEntry, Long) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val groups = remember(vm.docs, vm.allAnnotations) {
        groupAnnotationsByDoc(vm.allAnnotations, vm.docs)
    }

    var selectedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var onlyWithNote by rememberSaveable { mutableStateOf(false) }
    var colorFilter by rememberSaveable { mutableStateOf(-1) }
    var editingId by rememberSaveable { mutableStateOf(-1L) }
    var deletingId by rememberSaveable { mutableStateOf(-1L) }

    val widthDp = LocalConfiguration.current.screenWidthDp
    val dual = widthDp >= DualPaneMinWidthDp
    val foldedDetail = !dual && selectedPath != null &&
        groups.any { it.doc.path == selectedPath } && !searchOpen

    BackHandler(enabled = foldedDetail || searchOpen) {
        when {
            searchOpen -> {
                searchOpen = false
                query = ""
            }
            else -> selectedPath = null
        }
    }

    val editing = vm.allAnnotations.firstOrNull { it.id == editingId }
    val deleting = vm.allAnnotations.firstOrNull { it.id == deletingId }

    AnnotationContent(
        groups = groups,
        section = section,
        onSectionChange = onSectionChange,
        hasFolder = vm.folderUri != null,
        scanning = vm.scanning,
        dual = dual,
        selectedPath = selectedPath,
        onSelectDoc = { doc ->
            selectedPath = doc.path
            onlyWithNote = false
            colorFilter = -1
        },
        query = query,
        onQueryChange = { query = it },
        searchOpen = searchOpen,
        onSearchOpenChange = { open ->
            searchOpen = open
            if (!open) query = ""
        },
        onlyWithNote = onlyWithNote,
        onOnlyWithNoteChange = { onlyWithNote = it },
        colorFilter = colorFilter,
        onColorFilterChange = { colorFilter = it },
        onOpenAnnotation = { doc, annotation -> onOpenAnnotation(doc, annotation.id) },
        onEditAnnotation = { annotation -> editingId = annotation.id },
        onDeleteAnnotation = { annotation -> deletingId = annotation.id },
        onBackFromDetail = { selectedPath = null },
        onBackToLibrary = { onSectionChange(AppSection.LIBRARY) },
    )

    editing?.let { annotation ->
        NoteEditorSheet(
            annotation = annotation,
            onDismiss = { editingId = -1L },
            onSave = { note, color ->
                editingId = -1L
                scope.launch { vm.updateNote(annotation.id, note, color) }
            },
            onDelete = {
                editingId = -1L
                scope.launch {
                    vm.deleteAnnotation(annotation.id)
                    Toast.makeText(context, "已删除笔记", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    deleting?.let { annotation ->
        AlertDialog(
            onDismissRequest = { deletingId = -1L },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除这条笔记？") },
            text = { Text("这条高亮和感悟都会被删除，删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    deletingId = -1L
                    scope.launch {
                        vm.deleteAnnotation(annotation.id)
                        Toast.makeText(context, "已删除笔记", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingId = -1L }) { Text("取消") }
            },
        )
    }
}

/**
 * 标注页界面本身不依赖 ViewModel，方便预览和 Paparazzi 截图。
 * dual 由外部传入宽度判定结果，预览时可以自由指定折叠 / 展开形态。
 */
@Composable
internal fun AnnotationContent(
    groups: List<AnnotationDocGroup>,
    section: AppSection = AppSection.ANNOTATIONS,
    onSectionChange: (AppSection) -> Unit = {},
    hasFolder: Boolean = true,
    scanning: Boolean = false,
    dual: Boolean = false,
    selectedPath: String? = null,
    onSelectDoc: (DocEntry) -> Unit = {},
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    searchOpen: Boolean = false,
    onSearchOpenChange: (Boolean) -> Unit = {},
    onlyWithNote: Boolean = false,
    onOnlyWithNoteChange: (Boolean) -> Unit = {},
    colorFilter: Int = -1,
    onColorFilterChange: (Int) -> Unit = {},
    onOpenAnnotation: (DocEntry, AnnotationEntity) -> Unit = { _, _ -> },
    onEditAnnotation: (AnnotationEntity) -> Unit = {},
    onDeleteAnnotation: (AnnotationEntity) -> Unit = {},
    onBackFromDetail: () -> Unit = {},
    onBackToLibrary: () -> Unit = {},
) {
    val selectedGroup = if (dual) {
        groups.firstOrNull { it.doc.path == selectedPath } ?: groups.firstOrNull()
    } else {
        selectedPath?.let { path -> groups.firstOrNull { it.doc.path == path } }
    }
    val totalCount = remember(groups) { groups.sumOf { it.annotations.size } }
    val totalNotes = remember(groups) { groups.sumOf { it.noteCount } }

    // 列表滚动位置放在这一层，折叠/展开与进出详情页都不丢
    val groupListState = remember { LazyListState() }
    val detailListState = remember(selectedGroup?.doc?.path) { LazyListState() }

    if (!dual && !searchOpen && selectedGroup != null) {
        AnnotationDetailScaffold(
            group = selectedGroup,
            listState = detailListState,
            onlyWithNote = onlyWithNote,
            onOnlyWithNoteChange = onOnlyWithNoteChange,
            colorFilter = colorFilter,
            onColorFilterChange = onColorFilterChange,
            onOpenAnnotation = { onOpenAnnotation(selectedGroup.doc, it) },
            onEditAnnotation = onEditAnnotation,
            onDeleteAnnotation = onDeleteAnnotation,
            onBack = onBackFromDetail,
        )
    } else {
        AnnotationHomeScaffold(
            groups = groups,
            section = section,
            onSectionChange = onSectionChange,
            hasFolder = hasFolder,
            scanning = scanning,
            dual = dual,
            selectedGroup = if (dual) selectedGroup else null,
            groupListState = groupListState,
            detailListState = detailListState,
            onSelectDoc = onSelectDoc,
            query = query,
            onQueryChange = onQueryChange,
            searchOpen = searchOpen,
            onSearchOpenChange = onSearchOpenChange,
            onlyWithNote = onlyWithNote,
            onOnlyWithNoteChange = onOnlyWithNoteChange,
            colorFilter = colorFilter,
            onColorFilterChange = onColorFilterChange,
            totalCount = totalCount,
            totalNotes = totalNotes,
            onOpenAnnotation = onOpenAnnotation,
            onEditAnnotation = onEditAnnotation,
            onDeleteAnnotation = onDeleteAnnotation,
            onBackToLibrary = onBackToLibrary,
        )
    }
}

/* ---------------- 首页 / 展开双栏 ---------------- */

@Composable
private fun AnnotationHomeScaffold(
    groups: List<AnnotationDocGroup>,
    section: AppSection,
    onSectionChange: (AppSection) -> Unit,
    hasFolder: Boolean,
    scanning: Boolean,
    dual: Boolean,
    selectedGroup: AnnotationDocGroup?,
    groupListState: LazyListState,
    detailListState: LazyListState,
    onSelectDoc: (DocEntry) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    searchOpen: Boolean,
    onSearchOpenChange: (Boolean) -> Unit,
    onlyWithNote: Boolean,
    onOnlyWithNoteChange: (Boolean) -> Unit,
    colorFilter: Int,
    onColorFilterChange: (Int) -> Unit,
    totalCount: Int,
    totalNotes: Int,
    onOpenAnnotation: (DocEntry, AnnotationEntity) -> Unit,
    onEditAnnotation: (AnnotationEntity) -> Unit,
    onDeleteAnnotation: (AnnotationEntity) -> Unit,
    onBackToLibrary: () -> Unit,
) {
    val subtitle = when {
        totalCount > 0 -> "$totalCount 条笔记 · $totalNotes 条感悟 · ${groups.size} 篇文档"
        hasFolder -> "读完的句子与写下的感悟会留在这里"
        else -> "选一个书库文件夹，笔记会按文档收在这里"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 22.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "笔记",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    CircleActionButton(
                        icon = if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                        contentDescription = if (searchOpen) "关闭搜索" else "搜索笔记",
                        onClick = { onSearchOpenChange(!searchOpen) },
                    )
                }
                Spacer(Modifier.height(12.dp))
                SectionSwitcher(
                    selected = section,
                    onSelect = onSectionChange,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (searchOpen) {
                SearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 8.dp),
                    placeholder = "搜索原文或感悟",
                )
            }
            when {
                !hasFolder -> EmptyHint(
                    title = "还没有选择书库",
                    desc = "先到书库选一个存放 HTML 文档的文件夹，笔记会按文档收在这里",
                    actionLabel = "去书库",
                    onAction = onBackToLibrary,
                    icon = Icons.Filled.Edit,
                )

                scanning && groups.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                searchOpen && query.isNotBlank() -> SearchResultList(
                    hits = remember(groups, query) { searchAnnotations(groups, query) },
                    onOpen = { hit -> onOpenAnnotation(hit.doc, hit.annotation) },
                    onEdit = onEditAnnotation,
                    onDelete = onDeleteAnnotation,
                )

                groups.isEmpty() -> EmptyHint(
                    title = "还没有笔记",
                    desc = "读到喜欢的句子，长按选中文字就能高亮，并写下你的感悟",
                    actionLabel = "去书库",
                    onAction = onBackToLibrary,
                    icon = Icons.Filled.Edit,
                )

                dual && selectedGroup != null -> DualPane(
                    groups = groups,
                    selectedGroup = selectedGroup,
                    groupListState = groupListState,
                    detailListState = detailListState,
                    onSelectDoc = onSelectDoc,
                    onlyWithNote = onlyWithNote,
                    onOnlyWithNoteChange = onOnlyWithNoteChange,
                    colorFilter = colorFilter,
                    onColorFilterChange = onColorFilterChange,
                    onOpenAnnotation = onOpenAnnotation,
                    onEditAnnotation = onEditAnnotation,
                    onDeleteAnnotation = onDeleteAnnotation,
                )

                else -> DocGroupList(
                    groups = groups,
                    listState = groupListState,
                    onSelectDoc = onSelectDoc,
                )
            }
        }
    }
}

@Composable
private fun DocGroupList(
    groups: List<AnnotationDocGroup>,
    listState: LazyListState,
    onSelectDoc: (DocEntry) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "全部文档",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${groups.size} 篇有笔记",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(groups, key = { it.doc.path }) { group ->
            DocGroupCard(group = group, onClick = { onSelectDoc(group.doc) })
        }
    }
}

@Composable
private fun DocGroupCard(
    group: AnnotationDocGroup,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(onClick = onClick)
                .padding(start = 12.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCover(
                title = group.doc.display,
                path = group.doc.path,
                modifier = Modifier.width(44.dp).height(60.dp),
            )
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = group.doc.display,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = annotationGroupMeta(group.annotations.size, group.noteCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    maxLines = 1,
                )
                val preview = remember(group) { groupPreviewLine(group) }
                if (preview != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

private fun groupPreviewLine(group: AnnotationDocGroup): String? {
    val latest = group.annotations.maxByOrNull { it.createdAt } ?: return null
    val note = latest.note.trim().replace(Regex("\\s+"), " ")
    if (note.isNotEmpty()) return "最新感悟：$note"
    val quote = latest.quote.trim().replace(Regex("\\s+"), " ")
    if (quote.isEmpty()) return null
    return "最新笔记：$quote"
}

@Composable
private fun DualPane(
    groups: List<AnnotationDocGroup>,
    selectedGroup: AnnotationDocGroup,
    groupListState: LazyListState,
    detailListState: LazyListState,
    onSelectDoc: (DocEntry) -> Unit,
    onlyWithNote: Boolean,
    onOnlyWithNoteChange: (Boolean) -> Unit,
    colorFilter: Int,
    onColorFilterChange: (Int) -> Unit,
    onOpenAnnotation: (DocEntry, AnnotationEntity) -> Unit,
    onEditAnnotation: (AnnotationEntity) -> Unit,
    onDeleteAnnotation: (AnnotationEntity) -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(OutlineWidth)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "全部文档",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${groups.size} 篇",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(
                state = groupListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(groups, key = { it.doc.path }) { group ->
                    DocSidebarRow(
                        group = group,
                        selected = group.doc.path == selectedGroup.doc.path,
                        onClick = { onSelectDoc(group.doc) },
                    )
                }
            }
        }
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BookCover(
                    title = selectedGroup.doc.display,
                    path = selectedGroup.doc.path,
                    modifier = Modifier.width(40.dp).height(54.dp),
                )
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = selectedGroup.doc.display,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = annotationGroupMeta(selectedGroup.annotations.size, selectedGroup.noteCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
            AnnotationDetailPane(
                group = selectedGroup,
                listState = detailListState,
                onlyWithNote = onlyWithNote,
                onOnlyWithNoteChange = onOnlyWithNoteChange,
                colorFilter = colorFilter,
                onColorFilterChange = onColorFilterChange,
                onOpenAnnotation = { onOpenAnnotation(selectedGroup.doc, it) },
                onEditAnnotation = onEditAnnotation,
                onDeleteAnnotation = onDeleteAnnotation,
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 28.dp),
            )
        }
    }
}

@Composable
private fun DocSidebarRow(
    group: AnnotationDocGroup,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent,
        shape = shape,
        border = if (selected) BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(onClick = onClick)
                .padding(start = 10.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCover(
                title = group.doc.display,
                path = group.doc.path,
                modifier = Modifier.width(40.dp).height(54.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = group.doc.display,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp, lineHeight = 20.sp),
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = annotationGroupMeta(group.annotations.size, group.noteCount),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/* ---------------- 文档详情（折叠全屏） ---------------- */

@Composable
private fun AnnotationDetailScaffold(
    group: AnnotationDocGroup,
    listState: LazyListState,
    onlyWithNote: Boolean,
    onOnlyWithNoteChange: (Boolean) -> Unit,
    colorFilter: Int,
    onColorFilterChange: (Int) -> Unit,
    onOpenAnnotation: (AnnotationEntity) -> Unit,
    onEditAnnotation: (AnnotationEntity) -> Unit,
    onDeleteAnnotation: (AnnotationEntity) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 12.dp, end = 20.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回笔记列表",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                BookCover(
                    title = group.doc.display,
                    path = group.doc.path,
                    modifier = Modifier.width(40.dp).height(54.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = group.doc.display,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = annotationGroupMeta(group.annotations.size, group.noteCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            AnnotationDetailPane(
                group = group,
                listState = listState,
                onlyWithNote = onlyWithNote,
                onOnlyWithNoteChange = onOnlyWithNoteChange,
                colorFilter = colorFilter,
                onColorFilterChange = onColorFilterChange,
                onOpenAnnotation = onOpenAnnotation,
                onEditAnnotation = onEditAnnotation,
                onDeleteAnnotation = onDeleteAnnotation,
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 32.dp),
            )
        }
    }
}

@Composable
private fun AnnotationDetailPane(
    group: AnnotationDocGroup,
    listState: LazyListState,
    onlyWithNote: Boolean,
    onOnlyWithNoteChange: (Boolean) -> Unit,
    colorFilter: Int,
    onColorFilterChange: (Int) -> Unit,
    onOpenAnnotation: (AnnotationEntity) -> Unit,
    onEditAnnotation: (AnnotationEntity) -> Unit,
    onDeleteAnnotation: (AnnotationEntity) -> Unit,
    contentPadding: PaddingValues,
) {
    val visible = remember(group.annotations, onlyWithNote, colorFilter) {
        filterAnnotations(
            annotations = group.annotations,
            onlyWithNote = onlyWithNote,
            color = colorFilter.takeIf { it >= 0 },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(4.dp))
        AnnotationFilterRow(
            onlyWithNote = onlyWithNote,
            onOnlyWithNoteChange = onOnlyWithNoteChange,
            colorFilter = colorFilter,
            onColorFilterChange = onColorFilterChange,
        )
        Spacer(Modifier.height(6.dp))
        if (visible.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("没有符合筛选的笔记", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "换一个颜色，或点「全部」查看这篇文档的所有笔记",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = {
                    onOnlyWithNoteChange(false)
                    onColorFilterChange(-1)
                }) { Text("清除筛选") }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                items(visible, key = { it.id }) { annotation ->
                    AnnotationCard(
                        doc = group.doc,
                        annotation = annotation,
                        showDocLabel = false,
                        onOpen = { onOpenAnnotation(annotation) },
                        onEdit = { onEditAnnotation(annotation) },
                        onDelete = { onDeleteAnnotation(annotation) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AnnotationFilterRow(
    onlyWithNote: Boolean,
    onOnlyWithNoteChange: (Boolean) -> Unit,
    colorFilter: Int,
    onColorFilterChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextFilterChip(
            label = "全部",
            selected = !onlyWithNote && colorFilter < 0,
            onClick = {
                onOnlyWithNoteChange(false)
                onColorFilterChange(-1)
            },
        )
        TextFilterChip(
            label = "有感悟",
            selected = onlyWithNote,
            onClick = { onOnlyWithNoteChange(!onlyWithNote) },
        )
        Box(
            modifier = Modifier
                .padding(horizontal = 2.dp)
                .width(1.dp)
                .height(18.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
        NoteColors.forEachIndexed { index, color ->
            val selected = colorFilter == index
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable { onColorFilterChange(if (selected) -1 else index) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .border(
                            width = if (selected) 1.5.dp else 0.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (selected) 16.dp else 18.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                }
            }
        }
    }
}

@Composable
private fun TextFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.height(32.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onClick)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/* ---------------- 标注卡片 ---------------- */

@Composable
private fun AnnotationCard(
    doc: DocEntry,
    annotation: AnnotationEntity,
    showDocLabel: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember(annotation.id) { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var quoteOverflow by remember(annotation.id) { mutableStateOf(false) }
    var noteOverflow by remember(annotation.id) { mutableStateOf(false) }
    val noteColor = NoteColors[annotation.color % NoteColors.size]
    val hasNote = annotation.note.isNotBlank()
    val dark = MaterialTheme.colorScheme.surfaceContainerLowest.luminance() < 0.5f
    val quoteTint = noteColor.copy(alpha = if (dark) 0.20f else 0.14f)
    val meta = remember(annotation.createdAt) { formatAnnotationDate(annotation.createdAt) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            if (showDocLabel) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .height(12.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = doc.display,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            // 标记的原文：荧光笔底色 + 左侧色条，点击也能回到原文
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(quoteTint)
                    .clickable(onClick = onOpen),
            ) {
                Row(
                    modifier = Modifier
                        .height(IntrinsicSize.Min)
                        .padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(noteColor)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = annotation.quote.trim(),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 25.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (expanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { if (!expanded) quoteOverflow = it.hasVisualOverflow },
                    )
                }
            }

            if (hasNote) {
                Spacer(Modifier.height(10.dp))
                // 个人感悟：中性卡片与原文区分层级
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "感悟",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = annotation.note.trim(),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 23.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (expanded) Int.MAX_VALUE else 6,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { if (!expanded) noteOverflow = it.hasVisualOverflow },
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onEdit)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "写感悟",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (quoteOverflow || noteOverflow || expanded) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (expanded) "收起" else "展开全文",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "查看原文",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpen)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
                Box {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable { menuOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "更多操作",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        tonalElevation = 0.dp,
                        shadowElevation = 12.dp,
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (hasNote) "编辑感悟与颜色" else "写感悟与颜色") },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("删除笔记", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

/* ---------------- 搜索结果 ---------------- */

@Composable
private fun SearchResultList(
    hits: List<AnnotationHit>,
    onOpen: (AnnotationHit) -> Unit,
    onEdit: (AnnotationEntity) -> Unit,
    onDelete: (AnnotationEntity) -> Unit,
) {
    if (hits.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("没有找到匹配的笔记", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "换个关键词试试，搜索会同时匹配原文和感悟",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            item(key = "search-header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "搜索结果",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${hits.size} 条",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(hits, key = { "${it.doc.path}#${it.annotation.id}" }) { hit ->
                AnnotationCard(
                    doc = hit.doc,
                    annotation = hit.annotation,
                    showDocLabel = true,
                    onOpen = { onOpen(hit) },
                    onEdit = { onEdit(hit.annotation) },
                    onDelete = { onDelete(hit.annotation) },
                )
            }
        }
    }
}
