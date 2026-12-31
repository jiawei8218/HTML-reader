package com.example.htmlreader

import com.example.htmlreader.data.AnnotationEntity
import com.example.htmlreader.data.BackupCodec
import com.example.htmlreader.data.DocProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    @Test
    fun encodeDecodeRoundTripPreservesFields() {
        val progress = listOf(
            DocProgress("a.html", "sec-1", "第一章", 0.42f, 1000L),
            DocProgress("b.html", null, null, 0.8f, 2000L),
        )
        val annotations = listOf(
            AnnotationEntity(7L, "a.html", "重点", "前", "后", 12, 2, "我的笔记", 3000L),
        )

        val decoded = BackupCodec.decode(BackupCodec.encode(progress, annotations))

        assertEquals(2, decoded.progress.size)
        assertEquals(progress.sortedBy { it.path }, decoded.progress)
        assertEquals(1, decoded.annotations.size)
        val a = decoded.annotations.first()
        assertEquals(0L, a.id) // 不沿用原库自增 id
        assertEquals("重点", a.quote)
        assertEquals("前", a.prefix)
        assertEquals("后", a.suffix)
        assertEquals(2, a.color)
        assertEquals("我的笔记", a.note)
    }

    @Test
    fun decodeRejectsNonBackupJsonAndInvalidContent() {
        assertTrue(runCatching { BackupCodec.decode("not json") }.isFailure)
        assertTrue(runCatching { BackupCodec.decode("{\"foo\":1}") }.isFailure)

        val dirty = """
            {
              "progress": [
                {"path": "", "ratio": 0.5},
                {"path": "ok.html", "ratio": 9.5, "headingId": ""},
                {"path": "nan.html", "ratio": 0.3}
              ],
              "annotations": [
                {"docPath": "ok.html", "quote": "", "color": 1},
                {"docPath": "ok.html", "quote": "有效", "color": 99, "start": -5}
              ]
            }
        """.trimIndent()
        val decoded = BackupCodec.decode(dirty)
        assertEquals(2, decoded.progress.size)
        assertEquals(1f, decoded.progress.first { it.path == "ok.html" }.ratio)
        assertEquals(null, decoded.progress.first { it.path == "ok.html" }.headingId)
        assertEquals(1, decoded.annotations.size)
        assertEquals(3, decoded.annotations.first().color)
        assertEquals(0, decoded.annotations.first().start)
    }

    @Test
    fun mergeProgressKeepsNewerTimestamps() {
        val existing = mapOf(
            "a.html" to DocProgress("a.html", "h1", "A", 0.3f, 100L),
            "b.html" to DocProgress("b.html", "h1", "B", 0.9f, 500L),
        )
        val incoming = listOf(
            DocProgress("a.html", "h2", "A2", 0.6f, 200L), // 比本地新 -> 采用
            DocProgress("a.html", "h3", "A3", 0.8f, 250L), // 同一文件里最新的一条 -> 采用它
            DocProgress("b.html", "h1", "B-old", 0.1f, 50L), // 比本地旧 -> 跳过
            DocProgress("c.html", null, null, 0.4f, 10L), // 本地没有 -> 新增
        )

        val merged = BackupCodec.mergeProgress(incoming, existing)
        assertEquals(2, merged.size)
        assertEquals("h3", merged.first { it.path == "a.html" }.headingId)
        assertEquals(0.4f, merged.first { it.path == "c.html" }.ratio)
    }

    @Test
    fun mergeAnnotationsDeduplicatesAgainstExistingAndSelf() {
        val existing = listOf(
            AnnotationEntity(1L, "a.html", "句子", "", "", 10, 0, "", 100L),
        )
        val incoming = listOf(
            AnnotationEntity(99L, "a.html", "句子", "", "", 10, 0, "", 200L), // 完全重复 -> 跳过
            AnnotationEntity(98L, "a.html", "句子", "", "", 10, 1, "", 210L), // 不同颜色 -> 保留
            AnnotationEntity(97L, "a.html", "句子", "", "", 10, 1, "", 220L), // 和上面重复 -> 去重
            AnnotationEntity(50L, "a.html", "新句子", "", "", 30, 2, "笔记", 300L), // 新标注
        )

        val merged = BackupCodec.mergeAnnotations(incoming, existing)
        assertEquals(2, merged.size)
        assertTrue(merged.all { it.id == 0L })
        assertEquals(setOf(1, 2), merged.map { it.color }.toSet())
    }
}
