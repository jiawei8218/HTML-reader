package com.example.htmlreader

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.example.htmlreader.data.AnnotationEntity
import com.example.htmlreader.data.DocProgress
import org.junit.Rule
import org.junit.Test

/* ------------------------------------------------------------------
 * README 用的界面截图：用 Paparazzi 离屏渲染真实的 Compose 组件。
 * 书库页、阅读页顶栏、大纲栏、搜索栏、选区取色条都直接复用线上组件；
 * 正文区由 WebView 承载，离屏环境无法渲染，这里用 Compose 排版模拟
 * HTML 报告的呈现（含进度、笔记、搜索高亮等状态）。
 * ------------------------------------------------------------------ */

private fun sampleDocs(): List<DocEntry> {
    val root = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments")
    return listOf(
        DocEntry("2025 年度技术报告.html", "2025 年度技术报告.html", "2025 年度技术报告", root, 386_240, 1_766_500_000_000L),
        DocEntry("折叠屏适配指南.html", "设计/折叠屏适配指南.html", "折叠屏适配指南", root, 128_400, 1_766_400_000_000L),
        DocEntry("移动端文档阅读体验研究.html", "研究/移动端文档阅读体验研究.html", "移动端文档阅读体验研究", root, 642_100, 1_766_300_000_000L),
        DocEntry("离线同步方案评审.html", "方案/离线同步方案评审.html", "离线同步方案评审", root, 94_720, 1_766_200_000_000L),
        DocEntry("性能优化月度总结.html", "总结/性能优化月度总结.html", "性能优化月度总结", root, 213_800, 1_766_100_000_000L),
        DocEntry("接口设计规范 v2.html", "规范/接口设计规范 v2.html", "接口设计规范 v2", root, 158_200, 1_766_000_000_000L),
        DocEntry("产品路线图 2026.html", "规划/产品路线图 2026.html", "产品路线图 2026", root, 76_500, 1_765_900_000_000L),
        DocEntry("阅读器设计评审记录.html", "设计/阅读器设计评审记录.html", "阅读器设计评审记录", root, 301_400, 1_765_800_000_000L),
    )
}

private fun sampleProgress(): Map<String, DocProgress> = mapOf(
    "2025 年度技术报告.html" to DocProgress(
        "2025 年度技术报告.html", "sec-2", "二、架构演进", 0.42f, 1_766_400_000_000L,
    ),
    "研究/移动端文档阅读体验研究.html" to DocProgress(
        "研究/移动端文档阅读体验研究.html", "sec-1", "一、调研结论", 0.18f, 1_766_300_000_000L,
    ),
    "方案/离线同步方案评审.html" to DocProgress(
        "方案/离线同步方案评审.html", "sec-3", "三、风险评估", 0.67f, 1_766_200_000_000L,
    ),
)

private fun sampleCounts(): Map<String, Int> = mapOf(
    "2025 年度技术报告.html" to 3,
    "设计/折叠屏适配指南.html" to 12,
    "研究/移动端文档阅读体验研究.html" to 1,
    "规划/产品路线图 2026.html" to 2,
)

private fun sampleAnnotations(): List<AnnotationEntity> = listOf(
    AnnotationEntity(
        id = 1,
        docPath = "2025 年度技术报告.html",
        quote = "把最慢的渲染路径交给独立的合成线程，是这一代架构最重要的取舍。",
        prefix = "",
        suffix = "",
        start = 120,
        color = 0,
        note = "和之前读到的「减少主线程阻塞」是同一件事，下次评审可以拿这句话当切入角度。",
        createdAt = 1_766_500_000_000L,
    ),
    AnnotationEntity(
        id = 2,
        docPath = "2025 年度技术报告.html",
        quote = "所有缓存都必须有明确的失效策略，否则它只是把问题延迟暴露出来。",
        prefix = "",
        suffix = "",
        start = 480,
        color = 2,
        note = "",
        createdAt = 1_766_450_000_000L,
    ),
    AnnotationEntity(
        id = 3,
        docPath = "2025 年度技术报告.html",
        quote = "性能优化不是把某个数字压到最低，而是把资源用在用户真正感知得到的地方。",
        prefix = "",
        suffix = "",
        start = 960,
        color = 1,
        note = "记下来提醒自己：别为了基准测试牺牲使用手感。",
        createdAt = 1_766_400_000_000L,
    ),
    AnnotationEntity(
        id = 4,
        docPath = "设计/折叠屏适配指南.html",
        quote = "折叠屏的适配关键不是两套布局，而是同一份状态在不同宽度下的自然延续。",
        prefix = "",
        suffix = "",
        start = 60,
        color = 2,
        note = "正好对应这次做笔记页的思路：折叠时列表到详情，展开后变成左右双栏，状态不能丢。",
        createdAt = 1_766_350_000_000L,
    ),
    AnnotationEntity(
        id = 5,
        docPath = "设计/折叠屏适配指南.html",
        quote = "断点应该由内容决定，而不是由设备型号决定。",
        prefix = "",
        suffix = "",
        start = 340,
        color = 0,
        note = "",
        createdAt = 1_766_300_000_000L,
    ),
    AnnotationEntity(
        id = 6,
        docPath = "研究/移动端文档阅读体验研究.html",
        quote = "读者回看笔记时，最想知道的是「这句话当时为什么打动我」。",
        prefix = "",
        suffix = "",
        start = 210,
        color = 3,
        note = "所以感悟和原文必须放在同一张卡片里，而不是分成两个列表。",
        createdAt = 1_766_250_000_000L,
    ),
)

@Composable
private fun AnnotationPreview(
    dark: Boolean = false,
    dual: Boolean = false,
    selectedPath: String? = null,
    empty: Boolean = false,
    onlyWithNote: Boolean = false,
    colorFilter: Int = -1,
) {
    val docs = sampleDocs()
    val annotations = if (empty) emptyList() else sampleAnnotations()
    val groups = remember(annotations, docs) { groupAnnotationsByDoc(annotations, docs) }
    HtmlReaderTheme(dark = dark) {
        Surface {
            AnnotationContent(
                groups = groups,
                section = AppSection.ANNOTATIONS,
                onSectionChange = {},
                hasFolder = true,
                scanning = false,
                dual = dual,
                selectedPath = selectedPath,
                onSelectDoc = {},
                query = "",
                onQueryChange = {},
                searchOpen = false,
                onSearchOpenChange = {},
                onlyWithNote = onlyWithNote,
                onOnlyWithNoteChange = {},
                colorFilter = colorFilter,
                onColorFilterChange = {},
                onOpenAnnotation = { _, _ -> },
                onEditAnnotation = {},
                onDeleteAnnotation = {},
                onBackFromDetail = {},
                onBackToLibrary = {},
            )
        }
    }
}

@Composable
private fun LibraryPreview(
    dark: Boolean = false,
    viewMode: LibraryView = LibraryView.ICON,
) {
    HtmlReaderTheme(dark = dark) {
        Surface {
            LibraryContent(
                docs = sampleDocs(),
                progress = sampleProgress(),
                annotationCounts = sampleCounts(),
                query = "",
                onQueryChange = {},
                hasFolder = true,
                scanning = false,
                sort = LibrarySort.RECENT,
                onSortChange = {},
                onCleanOrphans = {},
                onPickFolder = {},
                onRefresh = {},
                onOpen = {},
                viewMode = viewMode,
            )
        }
    }
}

/* ---------------- 正文预览 ---------------- */

private data class ArticleColors(
    val bg: Color,
    val ink: Color,
    val muted: Color,
    val heading: Color,
    val rule: Color,
    val codeBg: Color,
    val annotation: Color,
    val searchHit: Color,
    val searchCurrent: Color,
    val selection: Color,
)

private fun articleColors(dark: Boolean): ArticleColors = if (dark) {
    ArticleColors(
        bg = Color(0xFF1A1C20),
        ink = Color(0xFFE4E5EA),
        muted = Color(0xFF9AA0AA),
        heading = Color(0xFFF2F3F7),
        rule = Color(0xFF343841),
        codeBg = Color(0xFF262932),
        annotation = Color(0xFF5A4A1E),
        searchHit = Color(0xFF6B4A12),
        searchCurrent = Color(0xFFB26A00),
        selection = Color(0xFF2C5A47),
    )
} else {
    ArticleColors(
        bg = Color(0xFFFFFFFF),
        ink = Color(0xFF1D1F24),
        muted = Color(0xFF6B7280),
        heading = Color(0xFF111317),
        rule = Color(0xFFE4E6EB),
        codeBg = Color(0xFFF3F4F6),
        annotation = Color(0xFFFBE9A8),
        searchHit = Color(0xFFFFD666),
        searchCurrent = Color(0xFFFF8A00),
        selection = Color(0xFFCBE5D6),
    )
}

private fun annotated(
    text: String,
    colors: ArticleColors,
    searchQuery: String? = null,
    currentHit: String? = null,
    annotations: List<String> = emptyList(),
    selectedPhrase: String? = null,
): AnnotatedString = buildAnnotatedString {
    append(text)

    annotations.forEach { phrase ->
        var i = text.indexOf(phrase)
        while (i >= 0) {
            addStyle(SpanStyle(background = colors.annotation), i, i + phrase.length)
            i = text.indexOf(phrase, i + phrase.length)
        }
    }

    if (!searchQuery.isNullOrEmpty()) {
        var i = text.indexOf(searchQuery)
        while (i >= 0) {
            addStyle(SpanStyle(background = colors.searchHit), i, i + searchQuery.length)
            i = text.indexOf(searchQuery, i + searchQuery.length)
        }
    }

    if (!currentHit.isNullOrEmpty()) {
        val i = text.indexOf(currentHit)
        if (i >= 0) {
            addStyle(
                SpanStyle(background = colors.searchCurrent, color = Color(0xFF1A1A1A)),
                i,
                i + currentHit.length,
            )
        }
    }

    if (!selectedPhrase.isNullOrEmpty()) {
        val i = text.indexOf(selectedPhrase)
        if (i >= 0) {
            addStyle(SpanStyle(background = colors.selection), i, i + selectedPhrase.length)
        }
    }
}

@Composable
private fun ArticleBody(
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    searchQuery: String? = null,
    selected: Boolean = false,
) {
    val c = articleColors(dark)
    val selectedPhrase = if (selected) "从「碎片化浏览」转向「深度阅读」" else null

    Column(
        modifier
            .background(c.bg)
            .padding(horizontal = 30.dp, vertical = 24.dp)
    ) {
        Text(
            text = "2025 年度技术报告",
            fontSize = 25.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            color = c.heading,
        )
        Spacer(Modifier.height(6.dp))
        Text("研发部 · 2025 年 12 月 · 内部文档", fontSize = 12.sp, color = c.muted)
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = c.rule)
        Spacer(Modifier.height(18.dp))

        Text("一、背景与目标", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = c.heading)
        Spacer(Modifier.height(8.dp))
        Text(
            annotated(
                text = "随着折叠屏设备逐步普及，移动端文档阅读场景从「碎片化浏览」转向「深度阅读」。本报告回顾 2025 年的产品迭代，总结关键技术决策，并给出下一阶段的路线图。",
                colors = c,
                searchQuery = searchQuery,
                currentHit = if (searchQuery != null) "深度阅读" else null,
                selectedPhrase = selectedPhrase,
            ),
            fontSize = 14.sp,
            lineHeight = 23.sp,
            color = c.ink,
        )

        Spacer(Modifier.height(16.dp))
        Text("二、架构演进", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = c.heading)
        Spacer(Modifier.height(8.dp))
        Text(
            annotated(
                text = "阅读器采用单 Activity + Compose 架构，正文由 WebView 承载。所有本地文档通过 WebViewAssetLoader 映射为同源 https 请求，既保留了相对路径语义，也避开 file:// 的安全限制。",
                colors = c,
                searchQuery = searchQuery,
                annotations = listOf("WebViewAssetLoader"),
            ),
            fontSize = 14.sp,
            lineHeight = 23.sp,
            color = c.ink,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            annotated(
                text = "进度记录不存像素，而是存「章节 id + 章节内百分比」。折叠屏展开或折叠时版面宽度变化，段落整体位移，像素值会立刻失效，而语义化进度不受影响。",
                colors = c,
                searchQuery = searchQuery,
                annotations = listOf("语义化进度"),
            ),
            fontSize = 14.sp,
            lineHeight = 23.sp,
            color = c.ink,
        )

        Spacer(Modifier.height(14.dp))
        Column {
            listOf(
                "书库：SAF 授权目录，递归扫描 .html 文件",
                "大纲：注入脚本提取 h1–h4，双栏实时高亮",
                "笔记：原文高亮与个人感悟，支持导出 Markdown",
            ).forEach { item ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("•", fontSize = 14.sp, color = c.muted, modifier = Modifier.width(14.dp))
                    Text(item, fontSize = 14.sp, lineHeight = 22.sp, color = c.ink)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Surface(color = c.codeBg, shape = RoundedCornerShape(8.dp)) {
            Text(
                annotated(
                    text = "把阅读器当成一个安静的容器，而不是一个功能堆砌的客户端。",
                    colors = c,
                    searchQuery = searchQuery,
                ),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                fontSize = 14.sp,
                lineHeight = 22.sp,
                color = c.ink,
            )
        }

        Spacer(Modifier.height(16.dp))
        Text("三、关键指标", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = c.heading)
        Spacer(Modifier.height(6.dp))
        Column {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    "指标",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.heading,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "数值",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.heading,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = c.rule)
            listOf(
                "首屏加载" to "320 ms",
                "折叠切换" to "无重建、无闪烁",
                "笔记定位" to "±0 字偏移",
            ).forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(k, fontSize = 13.sp, color = c.ink, modifier = Modifier.weight(1f))
                    Text(v, fontSize = 13.sp, color = c.ink, modifier = Modifier.weight(1f))
                }
                HorizontalDivider(color = c.rule.copy(alpha = 0.5f))
            }
        }

        Spacer(Modifier.height(14.dp))
        Surface(
            color = c.codeBg,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "val loader = WebViewAssetLoader.Builder()\n" +
                    "    .addPathHandler(\"/reports/\", TreePathHandler(context, rootUri))\n" +
                    "    .build()",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 19.sp,
                color = c.ink,
                modifier = Modifier.padding(14.dp),
            )
        }
    }
}

@Composable
private fun ReaderPreview(
    dual: Boolean,
    dark: Boolean = false,
    search: Boolean = false,
    selected: Boolean = false,
) {
    val state = remember {
        ReaderState().apply {
            outline = listOf(
                OutlineNode("h-1", 1, "2025 年度技术报告"),
                OutlineNode("h-2", 2, "一、背景与目标"),
                OutlineNode("h-3", 2, "二、架构演进"),
                OutlineNode("h-4", 3, "2.1 同源映射"),
                OutlineNode("h-5", 3, "2.2 语义化进度"),
                OutlineNode("h-6", 2, "三、关键指标"),
                OutlineNode("h-7", 2, "四、下一步计划"),
            )
            activeId = "h-3"
            pageReady = true
            overall = 0.42f
        }
    }

    HtmlReaderTheme(dark = dark) {
        Surface {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    ReaderTopBar(
                        title = "2025 年度技术报告",
                        dual = dual,
                        textZoom = 100,
                        theme = if (dark) ReaderTheme.DARK else ReaderTheme.LIGHT,
                        progress = state.overall,
                        onBack = {},
                        onSearch = {},
                        onAnnotations = {},
                        onToc = {},
                        onZoomIn = {},
                        onZoomOut = {},
                        onTheme = {},
                    )
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    ArticleBody(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = if (dual) OutlineWidth else 0.dp),
                        dark = dark,
                        searchQuery = if (search) "阅读" else null,
                        selected = selected && !search,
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
                                onPick = {},
                            )
                            VerticalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }

                    if (search) {
                        DocSearchBar(
                            query = "阅读",
                            onQueryChange = {},
                            total = 4,
                            index = 1,
                            capped = false,
                            onPrev = {},
                            onNext = {},
                            onClose = {},
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(start = if (dual) OutlineWidth else 0.dp),
                        )
                    }

                    if (selected && !search) {
                        SelectionBar(
                            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                            onPickColor = {},
                            onNote = {},
                            onCancel = {},
                        )
                    }
                }
            }
        }
    }
}

/* ---------------- 折叠屏内屏（900 × 1200 dp） ---------------- */

class FoldScreenshots {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig(
            screenWidth = 1800,
            screenHeight = 2400,
            density = Density.XHIGH,
        ),
    )

    @Test
    fun libraryFold() {
        paparazzi.snapshot { LibraryPreview() }
    }

    @Test
    fun libraryListFold() {
        paparazzi.snapshot { LibraryPreview(viewMode = LibraryView.LIST) }
    }

    @Test
    fun readerFold() {
        paparazzi.snapshot { ReaderPreview(dual = true) }
    }

    @Test
    fun searchFold() {
        paparazzi.snapshot { ReaderPreview(dual = true, search = true) }
    }

    @Test
    fun darkFold() {
        paparazzi.snapshot { ReaderPreview(dual = true, dark = true) }
    }

    @Test
    fun annotationsFold() {
        paparazzi.snapshot { AnnotationPreview(dual = true) }
    }

    @Test
    fun annotationsDarkFold() {
        paparazzi.snapshot { AnnotationPreview(dual = true, dark = true) }
    }
}

/* ---------------- 手机外屏（约 433 × 900 dp） ---------------- */

class PhoneScreenshots {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig(
            screenWidth = 1300,
            screenHeight = 2700,
            density = Density.XXHIGH,
        ),
    )

    @Test
    fun libraryPhone() {
        paparazzi.snapshot { LibraryPreview() }
    }

    @Test
    fun libraryListPhone() {
        paparazzi.snapshot { LibraryPreview(viewMode = LibraryView.LIST) }
    }

    @Test
    fun readerPhone() {
        paparazzi.snapshot { ReaderPreview(dual = false) }
    }

    @Test
    fun selectionPhone() {
        paparazzi.snapshot { ReaderPreview(dual = false, selected = true) }
    }

    @Test
    fun annotationsListPhone() {
        paparazzi.snapshot { AnnotationPreview(dual = false) }
    }

    @Test
    fun annotationsDetailPhone() {
        paparazzi.snapshot {
            AnnotationPreview(dual = false, selectedPath = "2025 年度技术报告.html")
        }
    }

    @Test
    fun annotationsEmptyPhone() {
        paparazzi.snapshot { AnnotationPreview(dual = false, empty = true) }
    }
}
