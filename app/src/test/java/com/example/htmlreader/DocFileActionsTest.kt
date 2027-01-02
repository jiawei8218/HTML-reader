package com.example.htmlreader

import android.net.Uri
import com.example.htmlreader.data.DocProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocFileActionsTest {

    @Test
    fun safeShareFileName_stripsPathsAndKeepsHtmlExtension() {
        assertEquals("年度报告.html", safeShareFileName("年度报告.html"))
        assertEquals("a_b_c.html", safeShareFileName("a/b\\c.html"))
        assertEquals("page.htm", safeShareFileName(".page.HTM"))
        assertEquals("index.html", safeShareFileName("index"))
        assertEquals("document.html", safeShareFileName("  ...  "))
        assertEquals("document.html", safeShareFileName(""))

        val longName = safeShareFileName("很".repeat(200) + ".html")
        assertTrue(longName.endsWith(".html"))
        assertTrue(longName.length <= 85)
    }

    @Test
    fun isSafeRelativePath_blocksTraversalAndAbsolutePaths() {
        assertTrue(isSafeRelativePath("报告.html"))
        assertTrue(isSafeRelativePath("设计/2026/指南.html"))
        assertFalse(isSafeRelativePath("../secret.html"))
        assertFalse(isSafeRelativePath("设计/../secret.html"))
        assertFalse(isSafeRelativePath("/sdcard/secret.html"))
        assertFalse(isSafeRelativePath("设计\\报告.html"))
        assertFalse(isSafeRelativePath("设计//报告.html"))
        assertFalse(isSafeRelativePath("./报告.html"))
        assertFalse(isSafeRelativePath(""))
    }

    @Test
    fun formatFileSize_formatsReadableUnits() {
        assertEquals("0 B", formatFileSize(0L))
        assertEquals("512 B", formatFileSize(512L))
        assertEquals("1 KB", formatFileSize(1024L))
        assertEquals("1.5 KB", formatFileSize(1536L))
        assertEquals("2 MB", formatFileSize(2L * 1024 * 1024))
        assertEquals("3.5 GB", formatFileSize((3.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun parentFolderLabel_handlesRootAndNestedPaths() {
        assertEquals("根目录", parentFolderLabel("a.html"))
        assertEquals("设计/规范", parentFolderLabel("设计/规范/a.html"))
    }

    @Test
    fun libraryView_enumValuesMatchPersistedContract() {
        assertEquals("图标视图", LibraryView.ICON.label)
        assertEquals("文件列表视图", LibraryView.LIST.label)
        assertEquals(LibraryView.LIST, LibraryView.valueOf("LIST"))
        assertEquals(2, LibraryView.entries.size)
    }

    @Test
    fun filterAndSortDocs_matchesFileNameAndPathInBothViews() {
        val root = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocs")
        val docs = listOf(
            DocEntry("alpha.html", "工作/alpha.html", "接口说明", root),
            DocEntry("beta.html", "beta.html", "视觉走查", root),
            DocEntry("gamma.html", "归档/gamma.html", "旧版备份", root),
        )
        val progress = mapOf(
            "beta.html" to DocProgress("beta.html", "h1", "一", 0.5f, 200L),
            "工作/alpha.html" to DocProgress("工作/alpha.html", "h1", "一", 0.2f, 100L),
        )

        val recent = filterAndSortDocs(docs, progress, "", LibrarySort.RECENT)
        assertEquals(listOf("beta.html", "工作/alpha.html", "归档/gamma.html"), recent.map { it.path })

        // 搜索文件名也能命中，不要求标题一致
        val byFileName = filterAndSortDocs(docs, progress, "alpha.html", LibrarySort.RECENT)
        assertEquals(listOf("工作/alpha.html"), byFileName.map { it.path })

        val byFolder = filterAndSortDocs(docs, progress, "归档", LibrarySort.NAME)
        assertEquals(listOf("归档/gamma.html"), byFolder.map { it.path })
    }
}
