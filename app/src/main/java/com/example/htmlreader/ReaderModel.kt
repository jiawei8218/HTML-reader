package com.example.htmlreader

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.WebViewAssetLoader
import com.example.htmlreader.data.AnnotationEntity

/**
 * WebViewAssetLoader 的默认域名。所有本地文档都从
 * https://appassets.androidplatform.net/reports/... 加载，
 * 这样文档和它的图片/字体/脚本处于同一个 origin，localStorage、fetch 才可用。
 */
internal val APP_HOST: String = WebViewAssetLoader.DEFAULT_DOMAIN

/** 注册给 WebViewAssetLoader 的路径前缀，必须首尾都带斜杠 */
internal const val REPORTS_PREFIX = "/reports/"

/** 一篇 HTML 文档。path 是相对于书库根目录的路径，用 "/" 分隔。 */
data class DocEntry(
    val name: String,
    val path: String,
    val title: String,
    val rootUri: Uri,
    val sizeBytes: Long = 0L,
    val lastModified: Long = 0L,
) {
    val display: String
        get() = title.ifBlank { name.substringBeforeLast('.') }

    /** 拼出给 WebView 的 https 地址，逐段编码，中文文件名也能正确加载 */
    fun url(): String {
        val builder = Uri.Builder()
            .scheme("https")
            .authority(APP_HOST)
            .appendPath(REPORTS_PREFIX.trim('/'))
        path.split('/').forEach { builder.appendPath(it) }
        return builder.build().toString()
    }
}

/** 书库排序方式 */
enum class LibrarySort(val label: String) {
    RECENT("最近阅读"),
    NAME("按名称"),
}

/** 书库视图方式：图标视图（封面栅格）或文件列表视图 */
enum class LibraryView(val label: String) {
    ICON("图标视图"),
    LIST("文件列表视图"),
}

/** 顶层页面：书库与笔记共用顶部胶囊分段切换 */
enum class AppSection(val label: String) {
    LIBRARY("书库"),
    ANNOTATIONS("笔记"),
}

/** 大纲节点 */
data class OutlineNode(
    val id: String,
    val level: Int,
    val text: String,
)

/**
 * 阅读页的运行时状态。
 * lastHeadingId / lastRatio 记录「章节 + 章节内位置」，折叠或展开后按它恢复，
 * 不能存 scrollY 像素值 —— 宽度一变，段落整体位移，像素值就完全错位了。
 */
class ReaderState {
    var outline by mutableStateOf<List<OutlineNode>>(emptyList())
    var activeId by mutableStateOf<String?>(null)

    /** 文档加载并且注入脚本跑完了，才允许下发标注和恢复位置 */
    var pageReady by mutableStateOf(false)

    var annotations by mutableStateOf<List<AnnotationEntity>>(emptyList())
    var selection by mutableStateOf<SelectionDraft?>(null)
    var editing by mutableStateOf<AnnotationEntity?>(null)

    /** 文档内搜索的命中情况，由注入脚本回传 */
    var searchTotal by mutableStateOf(0)
    var searchIndex by mutableStateOf(-1)

    /** 命中数撞到脚本上限，界面上的计数要加个「+」 */
    var searchCapped by mutableStateOf(false)

    /** 整篇阅读进度 0..1，顶部进度条用 */
    var overall by mutableStateOf(0f)

    /** 待恢复的阅读位置，页面就绪后消费掉。headingId 为空串表示按整篇比例恢复 */
    var pendingRestore by mutableStateOf<Pair<String, Float>?>(null)

    /** 上次的进度已从 DB 读完。没读完之前页面的「顶部位置上报」不许落库，否则会覆盖旧进度 */
    var initialPositionLoaded = false

    var lastHeadingId: String? = null
    var lastHeadingText: String? = null
    var lastRatio: Float = 0f
}

/**
 * 阅读主题。AUTO 跟随系统，SEPIA 是暖色护眼。
 * 深色和护眼都靠 CSS 滤镜整页转换 —— 书库里是各种渠道生成的 HTML，
 * 逐个选择器改颜色覆盖不全，滤镜能连图表、代码块、表格一起处理。
 */
enum class ReaderTheme(val label: String) {
    AUTO("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
    SEPIA("护眼"),
    ;

    /** 页面上的 data-reader-theme 值，AUTO 在这一层就解析成实际主题 */
    fun cssName(systemDark: Boolean): String = when (this) {
        AUTO -> if (systemDark) "dark" else "light"
        LIGHT -> "light"
        DARK -> "dark"
        SEPIA -> "sepia"
    }

    fun isDark(systemDark: Boolean): Boolean = cssName(systemDark) == "dark"

    /** WebView 控件底色，补上滤镜覆盖不到的区域，避免切换和加载时闪白 */
    fun windowBackground(systemDark: Boolean): Int = when (cssName(systemDark)) {
        "dark" -> 0xFF1A1C20.toInt()
        "sepia" -> 0xFFF3E7C9.toInt()
        else -> 0xFFFFFFFF.toInt()
    }
}

/** 系统深色模式。直接读资源配置，WebView 加载时也能拿到当前值 */
fun Context.systemInDark(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

/** 页面里当前选中的一段文字 */
data class SelectionDraft(
    val quote: String,
    val prefix: String,
    val suffix: String,
    val start: Int,
)
