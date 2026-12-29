package com.example.htmlreader

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile

/** 递归扫描书库目录，收集所有 .html / .htm */
object DocScanner {

    private const val MAX_DEPTH = 6
    private const val TITLE_PEEK_BYTES = 8192

    fun scan(context: Context, rootUri: Uri): List<DocEntry> {
        val root = DocumentFile.fromTreeUri(context, rootUri) ?: return emptyList()
        val out = ArrayList<DocEntry>()
        walk(context, rootUri, root, "", out, 0)
        return out.sortedBy { it.path.lowercase() }
    }

    private fun walk(
        context: Context,
        rootUri: Uri,
        dir: DocumentFile,
        prefix: String,
        out: MutableList<DocEntry>,
        depth: Int,
    ) {
        if (depth > MAX_DEPTH) return
        val children = try {
            dir.listFiles()
        } catch (e: Exception) {
            Log.w("DocScanner", "列目录失败: $prefix", e)
            return
        }

        for (child in children) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            val path = if (prefix.isEmpty()) name else "$prefix/$name"

            when {
                child.isDirectory -> {
                    // 图片外置目录不进去扫
                    if (name.endsWith("_files", ignoreCase = true)) continue
                    walk(context, rootUri, child, path, out, depth + 1)
                }
                name.endsWith(".html", ignoreCase = true) ||
                    name.endsWith(".htm", ignoreCase = true) -> {
                    out.add(
                        DocEntry(
                            name = name,
                            path = path,
                            title = readTitle(context, child.uri).orEmpty(),
                            rootUri = rootUri,
                        )
                    )
                }
            }
        }
    }

    /** 只读文件头 8KB 取 <title>，取不到就回落到文件名 */
    private fun readTitle(context: Context, uri: Uri): String? = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(TITLE_PEEK_BYTES)
            val read = input.read(buffer)
            if (read <= 0) {
                null
            } else {
                val head = String(buffer, 0, read, Charsets.UTF_8)
                TITLE_REGEX.find(head)?.groupValues?.get(1)
                    ?.replace(WHITESPACE_REGEX, " ")
                    ?.trim()
            }
        }
    } catch (e: Exception) {
        null
    }

    private val TITLE_REGEX =
        Regex("<title[^>]*>([\\s\\S]{0,200}?)</title>", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("\\s+")
}
