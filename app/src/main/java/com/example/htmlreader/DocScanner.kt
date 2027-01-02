package com.example.htmlreader

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import java.io.InputStream
import java.nio.charset.Charset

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
                            sizeBytes = runCatching { child.length() }.getOrDefault(0L),
                            lastModified = runCatching { child.lastModified() }.getOrDefault(0L),
                        )
                    )
                }
            }
        }
    }

    /** 只读文件头 8KB 取 <title>，取不到就回落到文件名 */
    private fun readTitle(context: Context, uri: Uri): String? = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            extractTitle(readUpTo(input, TITLE_PEEK_BYTES))
        }
    } catch (e: Exception) {
        null
    }

}

/** input.read 不保证一次读满，循环读满 maxBytes 或直到 EOF */
internal fun readUpTo(input: InputStream, maxBytes: Int): ByteArray {
    val buffer = ByteArray(maxBytes)
    var total = 0
    while (total < maxBytes) {
        val n = input.read(buffer, total, maxBytes - total)
        if (n <= 0) break
        total += n
    }
    return buffer.copyOf(total)
}

/**
 * 按 BOM 或 meta charset 解码文件头再提取 <title>。
 * GBK/GB2312 的中文报告若一律按 UTF-8 解码，书库标题会乱码。
 * 字符集声明里的字母数字都是 ASCII，用 ISO_8859_1 逐字节映射去找不会错位。
 */
internal fun extractTitle(bytes: ByteArray): String? {
    if (bytes.isEmpty()) return null
    val latinHead = String(bytes, Charsets.ISO_8859_1)
    val metaCharset = CHARSET_REGEX_FOR_EXTRACT.find(latinHead)?.groupValues?.get(1)
    val hasUtf8Bom = bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()

    val charset = when {
        hasUtf8Bom -> Charsets.UTF_8
        metaCharset != null -> runCatching { Charset.forName(metaCharset) }.getOrNull() ?: Charsets.UTF_8
        else -> Charsets.UTF_8
    }
    val head = String(bytes, charset)
    return EXTRACT_TITLE_REGEX.find(head)?.groupValues?.get(1)
        ?.replace(EXTRACT_WS_REGEX, " ")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}

private val EXTRACT_TITLE_REGEX =
    Regex("<title[^>]*>([\\s\\S]{0,200}?)</title>", RegexOption.IGNORE_CASE)
private val CHARSET_REGEX_FOR_EXTRACT =
    Regex("<meta[^>]*?charset\\s*=\\s*[\"']?([a-zA-Z0-9_\\-]+)", RegexOption.IGNORE_CASE)
private val EXTRACT_WS_REGEX = Regex("\\s+")
