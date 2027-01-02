package com.example.htmlreader

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.htmlreader.data.AnnotationEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 内屏大纲栏宽度。展开后正文还剩 ~550 CSS px，中文约 34 字/行，读起来正好 */
internal val OutlineWidth = 300.dp

/** 窗口宽度到这个值就走双栏。Material 的 Expanded 断点是 840，这里放宽以免误差导致不触发 */
internal const val DualPaneMinWidthDp = 720

private const val BRIDGE_NAME = "ReaderBridge"

/** 标注颜色，下标必须和 reader.css 里的 reader-c0..c3 对应 */
internal val NoteColors = listOf(
    Color(0xFFF6C445),
    Color(0xFF6FD08C),
    Color(0xFF6FA8F5),
    Color(0xFFF08CB4),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    doc: DocEntry,
    vm: ReaderViewModel,
    onBack: () -> Unit,
    onOpenDoc: (String) -> Unit,
    focusAnnotationId: Long? = null,
    onFocusHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(doc.path) { ReaderState() }

    // Activity 声明了 configChanges，折叠不会重建，这里能读到最新的窗口宽度
    val widthDp = LocalConfiguration.current.screenWidthDp
    val dual = widthDp >= DualPaneMinWidthDp

    var tocOpen by remember { mutableStateOf(false) }
    var annoOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var externalUrl by remember { mutableStateOf<String?>(null) }

    // 同文档内的大纲/标注跳转历史栈：(章节 id（空串表示整篇比例）, 比例)
    val jumpHistory = remember(doc.path) { mutableStateListOf<Pair<String, Float>>() }

    val saveMarkdownLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val md = buildAnnotationsMarkdown(doc.display, state.annotations)
                        val out = context.contentResolver.openOutputStream(uri, "wt")
                            ?: throw IllegalStateException("无法写入")
                        out.use { it.write(md.toByteArray(Charsets.UTF_8)) }
                        true
                    }.getOrDefault(false)
                }
                Toast.makeText(
                    context,
                    if (saved) "已保存 Markdown 文件" else "保存失败，请换个位置重试",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    // 读一次系统深色状态：AUTO 主题据此解析
    val systemDark = isSystemInDarkTheme()

    // 关键：同一篇文档内 WebView 只创建一次。折叠/展开只改布局，不重建实例；
    // 跨文档链接跳转时 doc.path 变了才换实例，避免进度与标注串到旧文档名下。
    val webView = remember(doc.path) {
        createReaderWebView(
            context = context,
            doc = doc,
            state = state,
            // 页面加载完成时才读取，拿到的一定是当时最新的主题
            themeProvider = { vm.theme.cssName(context.systemInDark()) },
            onOpenPath = { rel -> onOpenDoc(rel) },
            onExternalUrl = { url -> externalUrl = url },
            onUnsupportedFile = { name ->
                Toast.makeText(context, "暂不支持打开附件：$name", Toast.LENGTH_SHORT).show()
            },
        ) { id, text, ratio ->
            vm.saveProgress(doc.path, id, text, ratio)
        }
    }

    // 载入上次进度 + 已有标注
    LaunchedEffect(doc.path) {
        vm.progressOf(doc.path)?.let { saved ->
            if (saved.headingId != null) {
                state.pendingRestore = saved.headingId to saved.ratio
            }
        }
        // 进度读完后才允许把页面的上报写库，防止首次「文档顶部」上报覆盖上次的进度
        state.initialPositionLoaded = true
        state.annotations = vm.annotationsOf(doc.path)
    }

    DisposableEffect(webView) {
        onDispose {
            if (state.initialPositionLoaded && state.pendingRestore == null) {
                vm.flushProgress(doc.path, state.lastHeadingId, state.lastHeadingText, state.lastRatio)
            }
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }

    // 页面就绪（大纲已提取）后再恢复位置，否则目标章节还不存在
    LaunchedEffect(state.pageReady, state.pendingRestore) {
        if (!state.pageReady) return@LaunchedEffect
        val (id, ratio) = state.pendingRestore ?: return@LaunchedEffect
        val js = if (id.isEmpty()) {
            "window.__reader && __reader.restoreOverall($ratio)"
        } else {
            "window.__reader && __reader.restore(${JSONObject.quote(id)}, $ratio)"
        }
        webView.evaluateJavascript(js, null)
        state.pendingRestore = null
    }

    // 标注变化后重新渲染高亮
    LaunchedEffect(state.pageReady, state.annotations) {
        if (!state.pageReady) return@LaunchedEffect
        val json = annotationsToJson(state.annotations)
        webView.evaluateJavascript("window.__reader && __reader.setAnnotations($json)", null)
    }

    // 从标注页点「查看原文」进入时，等标注渲染后定位到那一条（脚本会短暂闪烁提示）
    LaunchedEffect(state.pageReady, state.annotations, focusAnnotationId) {
        val target = focusAnnotationId ?: return@LaunchedEffect
        if (!state.pageReady) return@LaunchedEffect
        if (state.annotations.none { it.id == target }) return@LaunchedEffect
        webView.evaluateJavascript(
            "window.__reader && __reader.scrollToAnnotation($target)",
            null,
        )
        onFocusHandled()
    }

    LaunchedEffect(vm.textZoom) {
        webView.settings.textZoom = vm.textZoom
    }

    // 主题切换：先换控件底色（滤镜盖不到的地方），再通知页面改根属性
    LaunchedEffect(vm.theme, systemDark) {
        webView.setBackgroundColor(vm.theme.windowBackground(systemDark))
        webView.evaluateJavascript(
            "window.__reader && __reader.setTheme('${vm.theme.cssName(systemDark)}')",
            null,
        )
    }

    // 文档内搜索：输入停 200ms 再下发，避免每个按键都全文扫一遍
    LaunchedEffect(searchOpen, searchQuery, state.pageReady) {
        if (!state.pageReady) return@LaunchedEffect
        if (!searchOpen || searchQuery.isBlank()) {
            webView.evaluateJavascript("window.__reader && __reader.searchClear()", null)
            return@LaunchedEffect
        }
        delay(200)
        val term = JSONObject.quote(searchQuery)
        webView.evaluateJavascript("window.__reader && __reader.search($term)", null)
    }

    fun searchStep(delta: Int) {
        webView.evaluateJavascript("window.__reader && __reader.searchStep($delta)", null)
    }

    fun closeSearch() {
        searchOpen = false
        searchQuery = ""
        state.searchTotal = 0
        state.searchIndex = -1
        state.searchCapped = false
        webView.evaluateJavascript("window.__reader && __reader.searchClear()", null)
    }

    // 系统返回手势：先关搜索 → 再取消选区 → 再退页内历史（如点过页内锚点）→ 最后回书库，
    // 而不是直接 finish 整个 Activity。弹层打开时由弹层自己的 Dialog 消费返回。
    BackHandler {
        when {
            searchOpen -> closeSearch()
            state.selection != null -> {
                state.selection = null
                webView.evaluateJavascript("window.__reader && __reader.clearSelection()", null)
            }
            webView.canGoBack() -> webView.goBack()
            else -> onBack()
        }
    }

    LaunchedEffect(dual) {
        // 布局切换后按「章节 + 章节内百分比」恢复，避免按像素恢复错位
        val anchor = state.lastHeadingId ?: return@LaunchedEffect
        val js = if (anchor.isEmpty()) {
            "window.__reader && __reader.restoreOverall(${state.lastRatio})"
        } else {
            "window.__reader && __reader.restore(${JSONObject.quote(anchor)}, ${state.lastRatio})"
        }
        webView.evaluateJavascript(js, null)
    }

    fun pushJumpHistory() {
        val id = state.lastHeadingId ?: return
        val ratio = state.lastRatio
        val top = jumpHistory.lastOrNull()
        if (top == null || top.first != id || kotlin.math.abs(top.second - ratio) > 0.02f) {
            jumpHistory.add(id to ratio)
            if (jumpHistory.size > 30) jumpHistory.removeAt(0)
        }
    }

    fun backToPreviousPosition() {
        if (jumpHistory.isEmpty()) return
        val (id, ratio) = jumpHistory.removeAt(jumpHistory.lastIndex)
        state.pendingRestore = id to ratio
    }

    fun createAnnotation(color: Int, openEditor: Boolean) {
        val selection = state.selection ?: return
        state.selection = null
        webView.evaluateJavascript("window.__reader && __reader.clearSelection()", null)
        scope.launch {
            val newId = vm.addAnnotation(doc.path, selection, color)
            state.annotations = vm.annotationsOf(doc.path)
            if (openEditor) {
                state.editing = state.annotations.firstOrNull { it.id == newId }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ReaderTopBar(
                title = doc.display,
                dual = dual,
                textZoom = vm.textZoom,
                theme = vm.theme,
                progress = state.overall,
                onBack = onBack,
                onSearch = { searchOpen = true },
                onAnnotations = { annoOpen = true },
                onToc = { tocOpen = true },
                onZoomIn = { vm.adjustZoom(10) },
                onZoomOut = { vm.adjustZoom(-10) },
                onTheme = { vm.useTheme(it) },
            )
        }
    ) { padding ->
        // 用 Box + 左内边距而不是 Row，是为了让 AndroidView 永远待在同一个槽位。
        // 一旦 WebView 被移出视图树再塞回去，渲染表面会重建，页面可能白屏。
        Box(Modifier.fillMaxSize().padding(padding)) {
            AndroidView(
                factory = { webView },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = if (dual) OutlineWidth else 0.dp),
            )

            if (dual) {
                Row(
                    Modifier
                        .width(OutlineWidth)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    OutlinePane(
                        state = state,
                        modifier = Modifier.weight(1f),
                        onPick = {
                            pushJumpHistory()
                            goTo(webView, it)
                        },
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            if (jumpHistory.isNotEmpty() && state.selection == null && !searchOpen) {
                JumpBackPill(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 22.dp)
                        .padding(start = if (dual) OutlineWidth else 0.dp),
                    onClick = { backToPreviousPosition() },
                    onDismiss = { jumpHistory.clear() },
                )
            }

            if (state.selection != null) {
                SelectionBar(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                    onPickColor = { index -> createAnnotation(index, false) },
                    onNote = { createAnnotation(0, true) },
                    onCancel = {
                        state.selection = null
                        webView.evaluateJavascript("window.__reader && __reader.clearSelection()", null)
                    },
                )
            }

            if (searchOpen) {
                DocSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    total = state.searchTotal,
                    index = state.searchIndex,
                    capped = state.searchCapped,
                    onPrev = { searchStep(-1) },
                    onNext = { searchStep(1) },
                    onClose = { closeSearch() },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(start = if (dual) OutlineWidth else 0.dp),
                )
            }
        }
    }

    /* ---------------- 弹层 ---------------- */

    state.editing?.let { annotation ->
        NoteEditorSheet(
            annotation = annotation,
            onDismiss = { state.editing = null },
            onSave = { note, color ->
                scope.launch {
                    vm.updateNote(annotation.id, note, color)
                    state.editing = null
                    state.annotations = vm.annotationsOf(doc.path)
                }
            },
            onDelete = {
                scope.launch {
                    vm.deleteAnnotation(annotation.id)
                    state.editing = null
                    state.annotations = vm.annotationsOf(doc.path)
                }
            },
        )
    }

    if (tocOpen && state.editing == null) {
        ModalBottomSheet(
            onDismissRequest = { tocOpen = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
                Text(
                    text = "目录",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(8.dp))
                OutlinePane(
                    state = state,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                    onPick = {
                        pushJumpHistory()
                        goTo(webView, it)
                        tocOpen = false
                    },
                )
            }
        }
    }

    if (annoOpen && state.editing == null) {
        AnnotationListSheet(
            annotations = state.annotations,
            onDismiss = { annoOpen = false },
            onJump = { annotation ->
                // 点击列表项只跳回原文并短暂高亮提示，不再弹编辑框挡住正文
                pushJumpHistory()
                annoOpen = false
                webView.evaluateJavascript(
                    "window.__reader && __reader.scrollToAnnotation(${annotation.id})",
                    null,
                )
            },
            onEdit = { annotation ->
                state.editing = annotation
            },
            onSaveToFile = {
                val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault()).format(Date())
                val safeName = doc.display.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60)
                saveMarkdownLauncher.launch("$safeName-笔记-$stamp.md")
            },
            onShare = {
                shareMarkdown(context, doc, state.annotations)
            },
        )
    }

    externalUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { externalUrl = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(24.dp),
            title = { Text("打开外部链接？") },
            text = { Text(url, maxLines = 3, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                TextButton(onClick = {
                    externalUrl = null
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }.onFailure {
                        Toast.makeText(context, "没有找到能打开该链接的应用", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("用浏览器打开") }
            },
            dismissButton = {
                TextButton(onClick = { externalUrl = null }) { Text("取消") }
            },
        )
    }
}

/* ---------------- 子组件 ---------------- */

/**
 * 阅读页顶栏：标题、操作按钮、主题/字号菜单，以及紧贴下沿的整篇进度细条。
 * 抽成独立组件，界面截图测试也能直接渲染它，保证截图和线上长一个样。
 */
@Composable
internal fun ReaderTopBar(
    title: String,
    dual: Boolean,
    textZoom: Int,
    theme: ReaderTheme,
    progress: Float,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onAnnotations: () -> Unit,
    onToc: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onTheme: (ReaderTheme) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val iconTint = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp).padding(start = 4.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onSearch) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = "搜索正文",
                    tint = iconTint,
                    modifier = Modifier.size(21.dp),
                )
            }
            IconButton(onClick = onAnnotations) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = "笔记",
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (!dual) {
                IconButton(onClick = onToc) {
                    Icon(
                        Icons.AutoMirrored.Filled.List,
                        contentDescription = "目录",
                        tint = iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "更多",
                        tint = iconTint,
                        modifier = Modifier.size(21.dp),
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
                        text = { Text("当前字号 ${textZoom}%", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = { },
                        enabled = false,
                    )
                    DropdownMenuItem(
                        text = { Text("放大字号") },
                        onClick = {
                            onZoomIn()
                            menuOpen = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("缩小字号") },
                        onClick = {
                            onZoomOut()
                            menuOpen = false
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ReaderTheme.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            trailingIcon = {
                                if (theme == option) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                            onClick = {
                                onTheme(option)
                                menuOpen = false
                            },
                        )
                    }
                }
            }
        }
        // 2dp 极细进度线贴顶栏下沿，无尾部圆点，像书页里夹的一根细书签线
        SlimProgressBar(
            progress = progress,
            height = 2.dp,
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
        )
    }
}

@Composable
internal fun OutlinePane(
    state: ReaderState,
    modifier: Modifier = Modifier,
    onPick: (String) -> Unit,
) {
    val nodes = state.outline
    if (nodes.isEmpty()) {
        Box(modifier.padding(20.dp)) {
            Text(
                text = if (state.pageReady) {
                    "未提取到大纲，这篇文档可能没有用 h1–h4 标题"
                } else {
                    "正在解析…"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val minLevel = remember(nodes) { nodes.minOf { it.level } }
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val activeBg = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.20f else 0.11f)
    Column(modifier.fillMaxHeight()) {
        Text(
            text = "大纲",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 22.dp, top = 18.dp, bottom = 8.dp),
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(nodes, key = { it.id }) { node ->
                val active = node.id == state.activeId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) activeBg else Color.Transparent)
                        .clickable { onPick(node.id) }
                        .padding(
                            start = (12 + (node.level - minLevel) * 13).dp,
                            end = 12.dp,
                            top = 9.dp,
                            bottom = 9.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = node.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = if (active) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun DocSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    total: Int,
    index: Int,
    capped: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // 打开就弹键盘；个别机型焦点还没挂上，晚一帧再试不会出错
        runCatching { focusRequester.requestFocus() }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp).height(50.dp),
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
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onNext() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "搜索正文",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) {
                Surface(
                    color = if (total == 0) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = searchCounterText(total, index, capped),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (total == 0) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
                IconButton(onClick = onPrev, enabled = total > 0) {
                    Icon(
                        Icons.Filled.KeyboardArrowUp,
                        contentDescription = "上一个",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onNext, enabled = total > 0) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "下一个",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "关闭搜索",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun searchCounterText(total: Int, index: Int, capped: Boolean): String = when {
    total == 0 -> "无结果"
    else -> buildString {
        append(index.coerceAtLeast(0) + 1).append('/').append(total)
        if (capped) append('+')
    }
}

@Composable
internal fun SelectionBar(
    modifier: Modifier = Modifier,
    onPickColor: (Int) -> Unit,
    onNote: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(
        modifier = modifier.wrapContentWidth(),
        shape = RoundedCornerShape(30.dp),
        shadowElevation = 14.dp,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoteColors.forEachIndexed { index, color ->
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable { onPickColor(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(25.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(1.dp, Color.Black.copy(alpha = 0.06f), CircleShape)
                    )
                }
            }
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .width(1.dp)
                    .height(22.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onNote)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "感悟",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "取消",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteEditorSheet(
    annotation: AnnotationEntity,
    onDismiss: () -> Unit,
    onSave: (String, Int) -> Unit,
    onDelete: () -> Unit,
) {
    var text by remember(annotation.id) { mutableStateOf(annotation.note) }
    var color by remember(annotation.id) { mutableStateOf(annotation.color) }
    var confirmDelete by remember(annotation.id) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("笔记", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(
                        Modifier
                            .width(4.dp)
                            .fillMaxHeight()
                            .background(NoteColors[color % NoteColors.size])
                    )
                    Text(
                        text = annotation.quote,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "颜色",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NoteColors.forEachIndexed { index, c ->
                    val selected = color == index
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable { color = index }
                            .border(
                                width = if (selected) 2.5.dp else 0.dp,
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(c))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("感悟") },
                shape = RoundedCornerShape(14.dp),
                minLines = 3,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onSave(text, color) }, shape = RoundedCornerShape(12.dp)) { Text("保存") }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除这条笔记？") },
            text = { Text("这条笔记的原文高亮和感悟都会被删除，删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun JumpBackPill(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.height(42.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onClick)
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "回到上一位置",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Box(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "关闭跳转历史",
                    tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnotationListSheet(
    annotations: List<AnnotationEntity>,
    onDismiss: () -> Unit,
    onJump: (AnnotationEntity) -> Unit,
    onEdit: (AnnotationEntity) -> Unit,
    onSaveToFile: () -> Unit,
    onShare: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().heightIn(max = 560.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "笔记 ${annotations.size}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onSaveToFile, enabled = annotations.isNotEmpty()) {
                    Text("存为 .md", color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onShare, enabled = annotations.isNotEmpty()) {
                    Text("分享", color = MaterialTheme.colorScheme.primary)
                }
            }

            if (annotations.isEmpty()) {
                Text(
                    text = "长按选择正文文字，就能高亮并写下感悟",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(22.dp),
                )
            } else {
                LazyColumn(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                    items(annotations, key = { it.id }) { annotation ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onJump(annotation) }
                                .padding(start = 22.dp, end = 10.dp, top = 14.dp, bottom = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .width(3.5.dp)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(NoteColors[annotation.color % NoteColors.size])
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = annotation.quote,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (annotation.note.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = annotation.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(onClick = { onEdit(annotation) }) {
                                Icon(
                                    Icons.Filled.Edit,
                                    contentDescription = "编辑笔记",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 38.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                        )
                    }
                }
            }
        }
    }
}

/* ---------------- 辅助 ---------------- */

private fun goTo(webView: WebView, id: String) {
    // JSONObject.quote 处理 id 里可能包含的引号等字符，防止拼出非法 JS
    webView.evaluateJavascript("window.__reader && __reader.goto(${JSONObject.quote(id)})", null)
}

internal fun buildAnnotationsMarkdown(
    docTitle: String,
    annotations: List<AnnotationEntity>,
): String {
    val exportedAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
    val colorNames = listOf("黄", "绿", "蓝", "粉")
    return buildString {
        append("# 《").append(docTitle).append("》阅读笔记\n\n")
        append("- 导出时间：").append(exportedAt).append('\n')
        append("- 笔记数量：").append(annotations.size).append(" 条\n\n")
        append("---\n\n")
        annotations.forEachIndexed { index, a ->
            append("## ").append(index + 1).append(". ").append(colorNames.getOrElse(a.color) { "黄" }).append("色笔记\n\n")
            val quoted = a.quote.trim().lines().joinToString("\n") { "> $it" }
            append(quoted).append("\n\n")
            if (a.note.isNotBlank()) {
                append("**感悟**：").append(a.note.trim()).append("\n\n")
            }
        }
    }
}

private fun shareMarkdown(
    context: Context,
    doc: DocEntry,
    annotations: List<AnnotationEntity>,
) {
    val md = buildAnnotationsMarkdown(doc.display, annotations)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, doc.display)
        putExtra(Intent.EXTRA_TEXT, md)
    }
    context.startActivity(Intent.createChooser(intent, "分享笔记"))
}

private fun annotationsToJson(annotations: List<AnnotationEntity>): String {
    val array = JSONArray()
    annotations.forEach { a ->
        array.put(
            JSONObject().apply {
                put("id", a.id)
                put("quote", a.quote)
                put("prefix", a.prefix)
                put("suffix", a.suffix)
                put("start", a.start)
                put("color", a.color)
            }
        )
    }
    return array.toString()
}

/* ---------------- WebView ---------------- */

@SuppressLint("SetJavaScriptEnabled")
private fun createReaderWebView(
    context: Context,
    doc: DocEntry,
    state: ReaderState,
    themeProvider: () -> String,
    onOpenPath: (String) -> Unit,
    onExternalUrl: (String) -> Unit,
    onUnsupportedFile: (String) -> Unit,
    onPosition: (String, String, Float) -> Unit,
): WebView {
    val loader = WebViewAssetLoader.Builder()
        .addPathHandler(REPORTS_PREFIX, TreePathHandler(context, doc.rootUri))
        .build()

    val css = readAsset(context, "inject/reader.css")
    val outlineJs = readAsset(context, "inject/outline.js")
    val annotateJs = readAsset(context, "inject/annotate.js")
    val searchJs = readAsset(context, "inject/search.js")

    val webView = WebView(context).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            // 只读本地文件，不需要 file:// 和 content:// 直读
            allowFileAccess = false
            allowContentAccess = false
            setSupportZoom(false)
            builtInZoomControls = false
            // 默认 false：布局宽度直接等于控件宽度，文档不会按 980px 桌面宽度渲染成小字
            useWideViewPort = false
            loadWithOverviewMode = false
            mediaPlaybackRequiresUserGesture = false
            // 深色由我们自己的滤镜负责，关掉 WebView 的自动反色，否则会叠两层
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                isAlgorithmicDarkeningAllowed = false
            } else {
                @Suppress("DEPRECATION")
                forceDark = WebSettings.FORCE_DARK_OFF
            }
        }
        setBackgroundColor(android.graphics.Color.WHITE)
    }

    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
        // 只在 appassets 这个 origin 上暴露 JS 桥，外部页面拿不到
        WebViewCompat.addWebMessageListener(
            webView,
            BRIDGE_NAME,
            setOf("https://$APP_HOST"),
            object : WebViewCompat.WebMessageListener {
                override fun onPostMessage(
                    view: WebView,
                    message: WebMessageCompat,
                    sourceOrigin: Uri,
                    isMainFrame: Boolean,
                    replyProxy: JavaScriptReplyProxy,
                ) {
                    message.data?.let { onBridgeMessage(it, state, onPosition) }
                }
            },
        )
    }

    webView.webViewClient = object : WebViewClientCompat() {

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse? = loader.shouldInterceptRequest(request.url)

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            state.outline = emptyList()
            state.activeId = null
            state.pageReady = false
            // 新页面里的脚本状态是全新的，搜索计数先归零
            state.searchTotal = 0
            state.searchIndex = -1
            state.searchCapped = false
        }

        override fun onPageFinished(view: WebView, url: String) {
            // DOM 就绪后依次注入：主题 → 排版兜底 → 大纲 → 标注 → 搜索
            val snippet = buildString {
                append("(function(){var s=document.createElement('style');s.id='__reader_css';")
                append("s.textContent=")
                append(JSONObject.quote(css))
                append(";(document.head||document.documentElement).appendChild(s);")
                // 在首帧就带上主题，避免先白闪一下再变深
                append("document.documentElement.setAttribute('data-reader-theme',")
                append(JSONObject.quote(themeProvider()))
                append(");})();")
                append(outlineJs)
                append(annotateJs)
                append(searchJs)
            }
            view.evaluateJavascript(snippet, null)
        }

        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean {
            val uri = request.url
            val scheme = uri.scheme.orEmpty()

            // 同源（本机书库映射域名）：页内锚点交给 WebView 自己处理，跨到另一篇 HTML 则切换文档打开
            if (scheme.equals("https", true) && uri.host == APP_HOST) {
                val rawPath = uri.path.orEmpty()   // Uri.getPath() 已是解码后的路径，可直接和 doc.path 比
                if (!rawPath.startsWith(REPORTS_PREFIX)) return false
                val rel = rawPath.removePrefix(REPORTS_PREFIX)
                if (rel == doc.path) return false
                val isHtml = rel.endsWith(".html", ignoreCase = true) ||
                    rel.endsWith(".htm", ignoreCase = true)
                if (isHtml) {
                    onOpenPath(rel)
                } else {
                    onUnsupportedFile(rel.substringAfterLast('/'))
                }
                return true
            }

            // 外部链接（http/https/mailto/tel 等）：不静默吞掉，弹确认框后交给浏览器/对应应用
            if (!request.isForMainFrame) return true   // iframe 里的外部跳转直接拒，不弹窗
            onExternalUrl(uri.toString())
            return true
        }
    }

    webView.loadUrl(doc.url())
    return webView
}

private fun onBridgeMessage(
    payload: String,
    state: ReaderState,
    onPosition: (String, String, Float) -> Unit,
) {
    runCatching {
        val json = JSONObject(payload)
        when (json.optString("type")) {
            "outline" -> {
                val array: JSONArray = json.optJSONArray("items") ?: JSONArray()
                val list = ArrayList<OutlineNode>(array.length())
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    list.add(
                        OutlineNode(
                            id = item.optString("id"),
                            level = item.optInt("level", 1),
                            text = item.optString("text"),
                        )
                    )
                }
                state.outline = list
                state.pageReady = true
            }

            "position" -> {
                // 整篇进度独立于章节，没有标题的文档也要能更新进度条
                state.overall = json.optDouble("overall", 0.0)
                    .toFloat()
                    .coerceIn(0f, 1f)
                val id = json.optString("id")
                val text = json.optString("text")
                // 无标题文档时，脚本把整篇比例放在 ratio 字段里回传，headingId 存空串
                val ratio = json.optDouble("ratio", 0.0).toFloat()
                if (id.isNotEmpty()) state.activeId = id else state.activeId = null
                state.lastHeadingId = id
                state.lastHeadingText = text
                state.lastRatio = ratio
                // 旧进度从 DB 读完且恢复流程结束后，才允许落库，避免顶部上报覆盖旧进度
                if (state.initialPositionLoaded && state.pendingRestore == null) {
                    onPosition(id, text, ratio)
                }
            }

            "selection" -> {
                val quote = json.optString("quote")
                if (quote.isNotEmpty()) {
                    state.selection = SelectionDraft(
                        quote = quote,
                        prefix = json.optString("prefix"),
                        suffix = json.optString("suffix"),
                        start = json.optInt("start", 0),
                    )
                }
            }

            "selectionCleared" -> state.selection = null

            "annotationTap" -> {
                val id = json.optLong("id", -1L)
                state.annotations.firstOrNull { it.id == id }?.let { state.editing = it }
            }

            "search" -> {
                state.searchTotal = json.optInt("total", 0)
                state.searchIndex = json.optInt("index", -1)
                state.searchCapped = json.optBoolean("capped", false)
            }
        }
    }
}

private fun readAsset(context: Context, name: String): String =
    context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }
