package com.example.htmlreader

import android.net.Uri
import com.example.htmlreader.data.AnnotationEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnotationScreenTest {

    private val root = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocs")

    private fun docs() = listOf(
        DocEntry("alpha.html", "工作/alpha.html", "接口说明", root),
        DocEntry("beta.html", "beta.html", "视觉走查", root),
        DocEntry("gamma.html", "归档/gamma.html", "旧版备份", root),
    )

    private fun annotation(
        id: Long,
        docPath: String,
        start: Int,
        quote: String,
        note: String = "",
        color: Int = 0,
        createdAt: Long = 100L,
    ) = AnnotationEntity(
        id = id,
        docPath = docPath,
        quote = quote,
        prefix = "",
        suffix = "",
        start = start,
        color = color,
        note = note,
        createdAt = createdAt,
    )

    @Test
    fun groupAnnotationsByDoc_ordersDocsByRecentAndAnnotationsByPosition() {
        val annotations = listOf(
            annotation(1, "工作/alpha.html", 300, "后一句", note = "   ", createdAt = 100),
            annotation(2, "工作/alpha.html", 120, "前一句", note = "重要", color = 1, createdAt = 90),
            annotation(3, "beta.html", 50, "另一篇", note = "感悟 B", color = 2, createdAt = 200),
            annotation(4, "归档/gone.html", 10, "已不在书库", note = "孤立", createdAt = 999),
        )

        val groups = groupAnnotationsByDoc(annotations, docs())

        assertEquals(listOf("beta.html", "工作/alpha.html"), groups.map { it.doc.path })
        assertEquals(2, groups[1].annotations.size)
        assertEquals(listOf("前一句", "后一句"), groups[1].annotations.map { it.quote })
        assertEquals(1, groups[1].noteCount)
        assertEquals(1, groups[0].noteCount)
        assertEquals(100L, groups[1].latestAt)
        assertEquals(200L, groups[0].latestAt)
    }

    @Test
    fun groupAnnotationsByDoc_returnsEmptyWhenNothingToShow() {
        assertTrue(groupAnnotationsByDoc(emptyList(), docs()).isEmpty())
        assertTrue(groupAnnotationsByDoc(listOf(annotation(1, "beta.html", 0, "句子")), emptyList()).isEmpty())
        assertTrue(
            groupAnnotationsByDoc(
                listOf(annotation(1, "归档/unknown.html", 0, "不属于书库")),
                docs(),
            ).isEmpty()
        )
    }

    @Test
    fun filterAnnotations_matchesQuoteNoteNoteFlagAndColor() {
        val list = listOf(
            annotation(1, "a", 0, "性能优化不是把数字压到最低", note = "", color = 0),
            annotation(2, "a", 10, "缓存必须有失效策略", note = "和性能无关但要记住", color = 2),
            annotation(3, "a", 20, "折叠屏不是两套布局", note = "状态要连续", color = 2),
            annotation(4, "a", 30, "颜色越界也按取模处理", note = " ", color = 6),
        )

        assertEquals(listOf(1L, 2L), filterAnnotations(list, query = "性能").map { it.id })
        assertEquals(listOf(2L, 3L), filterAnnotations(list, onlyWithNote = true).map { it.id })
        assertEquals(listOf(2L, 3L, 4L), filterAnnotations(list, color = 2).map { it.id })
        assertEquals(listOf(2L), filterAnnotations(list, query = "记住", onlyWithNote = true, color = 2).map { it.id })
        assertEquals(listOf(3L), filterAnnotations(list, query = "折叠屏", color = 2).map { it.id })
        assertEquals(4, filterAnnotations(list).size)
    }

    @Test
    fun searchAnnotations_returnsHitsWithOwningDoc() {
        val annotations = listOf(
            annotation(1, "工作/alpha.html", 0, "折叠屏的断点由内容决定", createdAt = 100),
            annotation(2, "beta.html", 0, "另一句话", note = "折叠屏也可以指状态连续", createdAt = 200),
            annotation(3, "归档/gamma.html", 0, "无关内容", createdAt = 300),
        )
        val groups = groupAnnotationsByDoc(annotations, docs())

        val hits = searchAnnotations(groups, "折叠屏")
        assertEquals(listOf("beta.html", "工作/alpha.html"), hits.map { it.doc.path })
        assertEquals(listOf(2L, 1L), hits.map { it.annotation.id })
        assertTrue(searchAnnotations(groups, " ").isEmpty())
        assertTrue(searchAnnotations(groups, "不存在的关键词").isEmpty())
    }

    @Test
    fun annotationGroupMeta_omitsZeroNotes() {
        assertEquals("4 条笔记 · 2 条感悟", annotationGroupMeta(4, 2))
        assertEquals("3 条笔记", annotationGroupMeta(3, 0))
    }

    @Test
    fun appSection_enumValuesMatchTabContract() {
        assertEquals(listOf("书库", "笔记"), AppSection.entries.map { it.label })
        assertEquals(AppSection.ANNOTATIONS, AppSection.valueOf("ANNOTATIONS"))
    }
}
