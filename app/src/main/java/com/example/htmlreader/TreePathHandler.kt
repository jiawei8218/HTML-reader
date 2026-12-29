package com.example.htmlreader

import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.WebResourceResponse
import androidx.documentfile.provider.DocumentFile
import androidx.webkit.WebViewAssetLoader

/**
 * 把 https://appassets.androidplatform.net/reports/<相对路径>
 * 映射到 SAF 授权目录里的真实文件。
 *
 * 为什么不用官方自带的两个 Handler：
 * - AssetsPathHandler 只能读 APK 里的 assets；
 * - InternalStoragePathHandler 只能读 App 私有目录，读不到用户选的书库文件夹。
 */
class TreePathHandler(
    private val context: Context,
    private val root: Uri,
) : WebViewAssetLoader.PathHandler {

    /** 目录名 → 子项，避免同一目录被反复查询（一篇文档常引用几十张图） */
    private val dirCache = HashMap<String, Map<String, DocumentFile>?>()

    override fun handle(path: String): WebResourceResponse? {
        val rel = path.trimStart('/')
        if (rel.isEmpty()) return null

        val parts = rel.split('/')
        // 目录穿越防护：任何一段非法就直接拒绝
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) return null

        val file = resolve(parts)
        if (file == null) {
            Log.w(TAG, "未找到: $rel （检查文件是否还在书库目录里）")
            return null
        }

        val stream = try {
            context.contentResolver.openInputStream(file.uri)
        } catch (e: Exception) {
            Log.w(TAG, "打不开: $rel", e)
            null
        } ?: return null

        val mime = mimeOf(file.name, file.type)
        // 关键：mediaType 给错不会报错，只会「CSS 不生效、script 不执行」
        return WebResourceResponse(mime, encodingOf(mime), stream)
    }

    private fun resolve(parts: List<String>): DocumentFile? {
        var dir = DocumentFile.fromTreeUri(context, root) ?: return null
        var dirPath = ""   // 用「目录自身的相对路径」做缓存键，根目录是空串

        for (i in 0 until parts.size - 1) {
            val children = childrenOf(dir, dirPath) ?: return null
            dir = children[parts[i]]?.takeIf { it.isDirectory } ?: return null
            dirPath = if (dirPath.isEmpty()) parts[i] else "$dirPath/${parts[i]}"
        }

        val children = childrenOf(dir, dirPath) ?: return null
        return children[parts.last()]?.takeIf { it.isFile }
    }

    private fun childrenOf(dir: DocumentFile, key: String): Map<String, DocumentFile>? {
        if (dirCache.containsKey(key)) return dirCache[key]
        val map = try {
            dir.listFiles().associateBy { it.name ?: "" }
        } catch (e: Exception) {
            Log.w(TAG, "列目录失败: $key", e)
            null
        }
        dirCache[key] = map
        return map
    }

    private fun encodingOf(mime: String): String? = when {
        // html 交给 WebView 自己嗅探 <meta charset>，避免猜错编码导致中文乱码
        mime == "text/html" -> null
        mime.startsWith("text/") || mime == "application/json" -> "UTF-8"
        else -> null
    }

    private fun mimeOf(name: String?, type: String?): String {
        if (!type.isNullOrBlank() && type != "application/octet-stream") return type
        return when (name?.substringAfterLast('.', "")?.lowercase()) {
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "js", "mjs" -> "text/javascript"
            "json" -> "application/json"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "ico" -> "image/x-icon"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "mp4" -> "video/mp4"
            else -> "application/octet-stream"
        }
    }

    private companion object {
        const val TAG = "TreePathHandler"
    }
}
