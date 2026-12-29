package com.example.htmlreader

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

    /** 待恢复的阅读位置，页面就绪后消费掉 */
    var pendingRestore by mutableStateOf<Pair<String, Float>?>(null)

    var lastHeadingId: String? = null
    var lastHeadingText: String? = null
    var lastRatio: Float = 0f
}

/** 页面里当前选中的一段文字 */
data class SelectionDraft(
    val quote: String,
    val prefix: String,
    val suffix: String,
    val start: Int,
)
