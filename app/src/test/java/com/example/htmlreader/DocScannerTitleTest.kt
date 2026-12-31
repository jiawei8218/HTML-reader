package com.example.htmlreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.Charset

class DocScannerTitleTest {

    @Test
    fun utf8WithMetaCharset() {
        val html = """<!DOCTYPE html><html><head><meta charset="utf-8"><title>深度阅读报告</title></head>"""
        assertEquals("深度阅读报告", extractTitle(html.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun defaultsToUtf8WithoutMeta() {
        val html = "<html><head><title>折叠屏适配指南</title></head>"
        assertEquals("折叠屏适配指南", extractTitle(html.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun decodesGbkTitleUsingMetaCharset() {
        val gbk = Charset.forName("GBK")
        val html = "<html><head><meta http-equiv=\"Content-Type\" content=\"text/html; charset=gb2312\"><title>年度报告</title></head>"
        val bytes = html.toByteArray(gbk)
        assertEquals("年度报告", extractTitle(bytes))
    }

    @Test
    fun decodesSingleQuotedMetaCharset() {
        val gbk = Charset.forName("GBK")
        val html = "<html><head><meta charset='gbk'><title>架构演进</title></head>"
        assertEquals("架构演进", extractTitle(html.toByteArray(gbk)))
    }

    @Test
    fun utf8BomWinsOverMetaGuess() {
        val body = "<html><title>带 BOM 的标题</title></html>".toByteArray(Charsets.UTF_8)
        val withBom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body
        assertEquals("带 BOM 的标题", extractTitle(withBom))
    }

    @Test
    fun collapsesWhitespaceInTitle() {
        val html = "<title>\n   我的    报告 \n</title>"
        assertEquals("我的 报告", extractTitle(html.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun returnsNullWhenTitleMissing() {
        assertNull(extractTitle(ByteArray(0)))
        assertNull(extractTitle("<html><head></head></html>".toByteArray()))
        assertNull(extractTitle("<title>   </title>".toByteArray()))
    }

    @Test
    fun readUpToKeepsReadingShortChunks() {
        // 模拟慢流：每次 read 最多只吐 3 个字节
        val slow = object : InputStream() {
            private val data = ByteArray(20) { it.toByte() }
            private var pos = 0
            override fun read(): Int = if (pos < data.size) data[pos++].toInt() else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= data.size) return -1
                val n = minOf(3, len, data.size - pos)
                System.arraycopy(data, pos, b, off, n)
                pos += n
                return n
            }
        }
        val result = readUpTo(slow, 10)
        assertEquals(10, result.size)
        assertEquals(9.toByte(), result[9])
    }
}
