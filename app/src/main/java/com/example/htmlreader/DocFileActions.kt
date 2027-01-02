package com.example.htmlreader

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

/**
 * 书库原文件的删除与分享。
 * 注意：DocEntry 不直接持有子文件 documentUri，而是每次按 rootUri + 相对路径逐段解析，
 * 这样即使外部存储 provider 重建了 documentId，也不会删错或分享错文件。
 */
object DocFileActions {

    const val WECHAT_PACKAGE = "com.tencent.mm"

    /** 微信收到 text/html 容易当成网页/富文本处理；用二进制附件类型确保按原文件发送 */
    internal const val SHARE_FILE_MIME = "application/octet-stream"
    private const val SHARE_CACHE_DIR = "shared"
    private const val STALE_SHARE_AGE_MS = 24L * 60 * 60 * 1000

    enum class DeleteStatus {
        DELETED,
        ALREADY_MISSING,
        NO_WRITE_PERMISSION,
        FAILED,
    }

    data class DeleteResult(
        val status: DeleteStatus,
        val reason: String? = null,
    )

    /** 在书库根目录内按相对路径逐段定位文件；拒绝 ..、绝对路径、反斜杠等越界写法 */
    fun findDocument(context: Context, doc: DocEntry): DocumentFile? =
        findDocument(context, doc.rootUri, doc.path)

    fun findDocument(context: Context, rootUri: Uri, relativePath: String): DocumentFile? {
        if (!isSafeRelativePath(relativePath)) return null
        var current = DocumentFile.fromTreeUri(context, rootUri) ?: return null
        if (!current.isDirectory) return null

        val segments = relativePath.split('/')
        for ((index, segment) in segments.withIndex()) {
            val next = current.findFile(segment) ?: return null
            if (index == segments.lastIndex) {
                return next.takeIf { it.isFile }
            }
            if (!next.isDirectory) return null
            current = next
        }
        return null
    }

    fun delete(context: Context, doc: DocEntry): DeleteResult {
        return try {
            val target = findDocument(context, doc)
                ?: return DeleteResult(DeleteStatus.ALREADY_MISSING)
            val ok = DocumentsContract.deleteDocument(context.contentResolver, target.uri)
            if (ok) {
                DeleteResult(DeleteStatus.DELETED)
            } else {
                DeleteResult(DeleteStatus.FAILED, "存储提供方未确认删除")
            }
        } catch (e: SecurityException) {
            DeleteResult(DeleteStatus.NO_WRITE_PERMISSION)
        } catch (e: FileNotFoundException) {
            DeleteResult(DeleteStatus.ALREADY_MISSING)
        } catch (e: Exception) {
            DeleteResult(DeleteStatus.FAILED, e.message)
        }
    }

    /**
     * 把 SAF 文件复制到 cacheDir/shared/<uuid>/<原文件名>。
     * 保留原文件名交给微信显示；按 uuid 分目录避免同名冲突，FileProvider 只暴露 cacheDir/shared。
     */
    fun stageForShare(context: Context, doc: DocEntry): File {
        val source = findDocument(context, doc)
            ?: throw FileNotFoundException("找不到原文件，可能已被移动或删除")

        val rootDir = File(context.cacheDir, SHARE_CACHE_DIR).apply { mkdirs() }
        cleanStaleShareDirs(rootDir)

        val dir = File(rootDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val outFile = File(dir, safeShareFileName(doc.name))
        try {
            context.contentResolver.openInputStream(source.uri)?.use { input ->
                outFile.outputStream().buffered().use { output ->
                    input.copyTo(output)
                }
            } ?: throw FileNotFoundException("无法读取原文件内容")
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
        return outFile
    }

    private fun cleanStaleShareDirs(rootDir: File) {
        val cutoff = System.currentTimeMillis() - STALE_SHARE_AGE_MS
        rootDir.listFiles()?.forEach { child ->
            if (child.isDirectory && child.lastModified() < cutoff) {
                runCatching { child.deleteRecursively() }
            }
        }
    }

    fun isWeChatInstalled(context: Context): Boolean = try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(WECHAT_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: Exception) {
        false
    }

    fun buildFileShareIntent(
        uri: Uri,
        fileName: String,
        targetPackage: String? = null,
    ): Intent = Intent(Intent.ACTION_SEND).apply {
        type = SHARE_FILE_MIME
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, fileName)
        putExtra(Intent.EXTRA_TITLE, fileName)
        clipData = ClipData.newRawUri(fileName, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (targetPackage != null) setPackage(targetPackage)
    }

    /** 优先直发微信好友；微信未安装或拒绝接收时自动回落系统分享面板 */
    fun startShare(
        context: Context,
        uri: Uri,
        fileName: String,
        toWeChat: Boolean,
    ): Boolean {
        if (toWeChat) {
            val weChatIntent = buildFileShareIntent(uri, fileName, WECHAT_PACKAGE)
            val resolved = try {
                weChatIntent.resolveActivity(context.packageManager)
            } catch (_: Exception) {
                null
            }
            if (resolved != null) {
                try {
                    context.startActivity(weChatIntent)
                    return true
                } catch (_: Exception) {
                    // 回落系统分享面板
                }
            }
        }

        val base = buildFileShareIntent(uri, fileName)
        val chooser = Intent.createChooser(base, "发送 HTML 文件").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(fileName, uri)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }
}

internal fun isSafeRelativePath(path: String): Boolean {
    if (path.isBlank() || path.startsWith('/') || path.contains('\\')) return false
    return path.split('/').all { it.isNotBlank() && it != "." && it != ".." }
}

/** 微信收到的显示名来自 URI 最后一段：去掉路径与非法字符，截断主干但保留 .html/.htm 后缀 */
internal fun safeShareFileName(raw: String): String {
    val cleaned = buildString {
        for (ch in raw) {
            append(if (ch == '/' || ch == '\\' || ch.isISOControl()) '_' else ch)
        }
    }.replace(Regex("\\s+"), " ").trim().trimStart('.')

    val (stemRaw, ext) = when {
        cleaned.endsWith(".html", ignoreCase = true) ->
            cleaned.dropLast(5) to ".html"
        cleaned.endsWith(".htm", ignoreCase = true) ->
            cleaned.dropLast(4) to ".htm"
        else -> cleaned to ".html"
    }
    val stem = stemRaw.trimEnd(' ', '.').ifBlank { "document" }.take(80).trimEnd(' ', '.')
    return stem.ifBlank { "document" } + ext
}

internal fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024
    val gb = mb * 1024
    return when {
        bytes < kb.toLong() -> "$bytes B"
        bytes < mb.toLong() -> String.format(java.util.Locale.CHINA, "%.1f KB", bytes / kb)
            .replace(".0 KB", " KB")
        bytes < gb.toLong() -> String.format(java.util.Locale.CHINA, "%.1f MB", bytes / mb)
            .replace(".0 MB", " MB")
        else -> String.format(java.util.Locale.CHINA, "%.1f GB", bytes / gb)
            .replace(".0 GB", " GB")
    }
}

internal fun parentFolderLabel(path: String): String =
    path.substringBeforeLast('/', "").ifBlank { "根目录" }
