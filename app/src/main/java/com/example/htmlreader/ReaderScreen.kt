package com.example.htmlreader

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.htmlreader.data.AnnotationEntity
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** 内屏大纲栏宽度。展开后正文还剩 ~550 CSS px，中文约 34 字/行，读起来正好 */
private val OutlineWidth = 300.dp

/** 窗口宽度到这个值就走双栏。Material 的 Expanded 断点是 840，这里放宽以免误差导致不触发 */
private const val DualPaneMinWidthDp = 720

private const val BRIDGE_NAME = "ReaderBridge"

/** 标注颜色，下标必须和 reader.css 里的 reader-c0..c3 对应 */
private val NoteColors = listOf(
    Color(0xFFF6C445),
    Color(0xFF6FD08C),
    Color(0xFF6FA8F5),
    Color(0xFFF08CB4),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(doc: DocEntry, vm: ReaderViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(doc.path) { ReaderState() }

    // Activity 声明了 configChanges，折叠不会重建，这里能读到最新的窗口宽度
    val widthDp = LocalConfiguration.current.screenWidthDp
    val dual = widthDp >= DualPaneMinWidthDp

    var tocOpen by remember { mutableStateOf(false) }
    var annoOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    // 关键：WebView 只创建一次。折叠/展开只改布局，不重建实例，
    // 否则滚动位置、注入脚本、标注高亮全部丢失。
    val webView = remember(doc.path) {
        createReaderWebView(context, doc, state) { id, text, ratio ->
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
        state.annotations = vm.annotationsOf(doc.path)
    }

    DisposableEffect(webView) {
        onDispose {
            vm.flushProgress(doc.path, state.lastHeadingId, state.lastHeadingText, state.lastRatio)
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }

    // 页面就绪（大纲已提取）后再恢复位置，否则目标章节还不存在
    LaunchedEffect(state.pageReady, state.pendingRestore) {
        if (!state.pageReady) return@LaunchedEffect
        val (id, ratio) = state.pendingRestore ?: return@LaunchedEffect
        webView.evaluateJavascript("window.__reader && __reader.restore('$id', $ratio)", null)
        state.pendingRestore = null
    }

    // 标注变化后重新渲染高亮
    LaunchedEffect(state.pageReady, state.annotations) {
        if (!state.pageReady) return@LaunchedEffect
        val json = annotationsToJson(state.annotations)
        webView.evaluateJavascript("window.__reader && __reader.setAnnotations($json)", null)
    }

    LaunchedEffect(vm.textZoom) {
        webView.settings.textZoom = vm.textZoom
    }

    LaunchedEffect(dual) {
        // 布局切换后按「章节 + 章节内百分比」恢复，避免按像素恢复错位
        val anchor = state.lastHeadingId ?: return@LaunchedEffect
        webView.evaluateJavascript(
            "window.__reader && __reader.restore('$anchor', ${state.lastRatio})",
            null,
        )
    }

    fun refreshAnnotations() {
        scope.launch { state.annotations = vm.annotationsOf(doc.path) }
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
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = doc.display,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { annoOpen = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "标注")
                    }
                    if (!dual) {
                        IconButton(onClick = { tocOpen = true }) {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = "目录")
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
                                text = { Text("字号 ${vm.textZoom}%") },
                                onClick = { },
                                enabled = false,
                            )
                            DropdownMenuItem(
                                text = { Text("放大字号") },
                                onClick = {
                                    vm.adjustZoom(10)
                                    menuOpen = false
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("缩小字号") },
                                onClick = {
                                    vm.adjustZoom(-10)
                                    menuOpen = false
                                },
                            )
                        }
                    }
                },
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
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    OutlinePane(
                        state = state,
                        modifier = Modifier.weight(1f),
                        onPick = { goTo(webView, it) },
                    )
                    VerticalDivider()
                }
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
        }
    }

    /* ---------------- 弹层 ---------------- */

    state.editing?.let { annotation ->
        NoteEditorSheet(
            annotation = annotation,
            onDismiss = { state.editing = null },
            onSave = { note ->
                scope.launch {
                    vm.updateNote(annotation.id, note)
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
        ModalBottomSheet(onDismissRequest = { tocOpen = false }) {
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
                    goTo(webView, it)
                    tocOpen = false
                },
            )
        }
    }

    if (annoOpen && state.editing == null) {
        AnnotationListSheet(
            annotations = state.annotations,
            onDismiss = { annoOpen = false },
            onJump = { annotation ->
                annoOpen = false
                state.editing = annotation
                webView.evaluateJavascript(
                    "window.__reader && __reader.scrollToAnnotation(${annotation.id})",
                    null,
                )
            },
            onExport = {
                shareMarkdown(context, doc, state.annotations)
            },
        )
    }
}

/* ---------------- 子组件 ---------------- */

@Composable
private fun OutlinePane(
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
    LazyColumn(modifier.fillMaxHeight()) {
        items(nodes, key = { it.id }) { node ->
            val active = node.id == state.activeId
            Text(
                text = node.text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(node.id) }
                    .background(
                        if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                    )
                    .padding(
                        start = (12 + (node.level - minLevel) * 12).dp,
                        end = 12.dp,
                        top = 10.dp,
                        bottom = 10.dp,
                    ),
            )
        }
    }
}

@Composable
private fun SelectionBar(
    modifier: Modifier = Modifier,
    onPickColor: (Int) -> Unit,
    onNote: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoteColors.forEachIndexed { index, color ->
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(color)
                        .clickable { onPickColor(index) }
                )
                Spacer(Modifier.width(12.dp))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onNote) { Text("笔记") }
            IconButton(onClick = onCancel) {
                Icon(Icons.Filled.Close, contentDescription = "取消")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorSheet(
    annotation: AnnotationEntity,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var text by remember(annotation.id) { mutableStateOf(annotation.note) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("标注", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
            ) {
                Text(
                    text = annotation.quote,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("笔记") },
                minLines = 3,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDelete) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onSave(text) }) { Text("保存") }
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
    onExport: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "标注 ${annotations.size}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onExport, enabled = annotations.isNotEmpty()) {
                    Text("导出")
                }
            }

            if (annotations.isEmpty()) {
                Text(
                    text = "长按选择正文文字，就能加高亮和笔记",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(annotations, key = { it.id }) { annotation ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onJump(annotation) }
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Box(
                                Modifier
                                    .padding(top = 6.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(NoteColors[annotation.color % NoteColors.size])
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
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
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

/* ---------------- 辅助 ---------------- */

private fun goTo(webView: WebView, id: String) {
    webView.evaluateJavascript("window.__reader && __reader.goto('$id')", null)
}

private fun shareMarkdown(
    context: Context,
    doc: DocEntry,
    annotations: List<AnnotationEntity>,
) {
    val md = buildString {
        append("# ").append(doc.display).append("\n\n")
        annotations.forEach { a ->
            append("> ").append(a.quote.replace("\n", " ")).append("\n\n")
            if (a.note.isNotBlank()) {
                append("- 笔记：").append(a.note).append("\n\n")
            }
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, doc.display)
        putExtra(Intent.EXTRA_TEXT, md)
    }
    context.startActivity(Intent.createChooser(intent, "导出标注"))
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
    onPosition: (String, String, Float) -> Unit,
): WebView {
    val loader = WebViewAssetLoader.Builder()
        .addPathHandler(REPORTS_PREFIX, TreePathHandler(context, doc.rootUri))
        .build()

    val css = readAsset(context, "inject/reader.css")
    val outlineJs = readAsset(context, "inject/outline.js")
    val annotateJs = readAsset(context, "inject/annotate.js")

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
        }

        override fun onPageFinished(view: WebView, url: String) {
            // DOM 就绪后依次注入：排版兜底 → 大纲 → 标注
            val snippet = buildString {
                append("(function(){var s=document.createElement('style');s.id='__reader_css';")
                append("s.textContent=")
                append(JSONObject.quote(css))
                append(";(document.head||document.documentElement).appendChild(s);})();")
                append(outlineJs)
                append(annotateJs)
            }
            view.evaluateJavascript(snippet, null)
        }

        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean {
            // 只读本地书库：外部链接一律拦下，避免阅读状态被带走
            return !(request.url.scheme == "https" && request.url.host == APP_HOST)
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
                val id = json.optString("id")
                if (id.isNotEmpty()) {
                    val text = json.optString("text")
                    val ratio = json.optDouble("ratio", 0.0).toFloat()
                    state.activeId = id
                    state.lastHeadingId = id
                    state.lastHeadingText = text
                    state.lastRatio = ratio
                    // 首次加载会上报一次「文档顶部」的位置，等恢复完再落库，
                    // 否则会把上次的进度覆盖成 0
                    if (state.pendingRestore == null) {
                        onPosition(id, text, ratio)
                    }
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
        }
    }
}

private fun readAsset(context: Context, name: String): String =
    context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }
