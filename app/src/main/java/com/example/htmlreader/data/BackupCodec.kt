package com.example.htmlreader.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 备份文件的 JSON 编解码与合并规则（纯 Kotlin，可跑 JVM 单测）。
 * 恢复是「非破坏性合并」：绝不删除现有数据，进度按 updatedAt 取新，标注按内容去重后追加。
 */
object BackupCodec {

    const val SCHEMA_VERSION = 1

    data class BackupData(
        val progress: List<DocProgress>,
        val annotations: List<AnnotationEntity>,
    )

    fun encode(
        progress: Collection<DocProgress>,
        annotations: Collection<AnnotationEntity>,
    ): String {
        val progressArray = JSONArray()
        progress.sortedBy { it.path }.forEach { p ->
            progressArray.put(
                JSONObject().apply {
                    put("path", p.path)
                    put("headingId", p.headingId ?: JSONObject.NULL)
                    put("headingText", p.headingText ?: JSONObject.NULL)
                    put("ratio", p.ratio.toDouble())
                    put("updatedAt", p.updatedAt)
                }
            )
        }

        val annotationArray = JSONArray()
        annotations.sortedWith(compareBy({ it.docPath }, { it.start }, { it.createdAt })).forEach { a ->
            annotationArray.put(
                JSONObject().apply {
                    put("docPath", a.docPath)
                    put("quote", a.quote)
                    put("prefix", a.prefix)
                    put("suffix", a.suffix)
                    put("start", a.start)
                    put("color", a.color)
                    put("note", a.note)
                    put("createdAt", a.createdAt)
                }
            )
        }

        return JSONObject().apply {
            put("app", "html-reader")
            put("version", SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("progress", progressArray)
            put("annotations", annotationArray)
        }.toString(2)
    }

    /**
     * 解析备份文件；格式不合法时抛 [IllegalArgumentException]。
     * 对字段做边界清洗：空 path 丢弃、ratio 收敛到 0..1、颜色下标收敛到 0..3。
     */
    fun decode(json: String): BackupData {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw IllegalArgumentException("文件不是有效的 JSON", e)
        }
        if (!root.has("progress") && !root.has("annotations")) {
            throw IllegalArgumentException("这不是 HTML 阅读器的备份文件")
        }

        val progress = ArrayList<DocProgress>()
        root.optJSONArray("progress")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val path = obj.optString("path", "").trim()
                if (path.isEmpty()) continue
                val rawRatio = obj.optDouble("ratio", 0.0)
                val ratio = if (rawRatio.isNaN() || rawRatio.isInfinite()) 0f else rawRatio.toFloat().coerceIn(0f, 1f)
                val headingId = if (obj.isNull("headingId")) null else obj.optString("headingId").ifEmpty { null }
                val headingText = if (obj.isNull("headingText")) null else obj.optString("headingText")
                progress.add(
                    DocProgress(
                        path = path,
                        headingId = headingId,
                        headingText = headingText,
                        ratio = ratio,
                        updatedAt = obj.optLong("updatedAt", 0L),
                    )
                )
            }
        }

        val annotations = ArrayList<AnnotationEntity>()
        root.optJSONArray("annotations")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val docPath = obj.optString("docPath", "").trim()
                val quote = obj.optString("quote", "")
                if (docPath.isEmpty() || quote.isBlank()) continue
                annotations.add(
                    AnnotationEntity(
                        id = 0L,
                        docPath = docPath,
                        quote = quote,
                        prefix = obj.optString("prefix", ""),
                        suffix = obj.optString("suffix", ""),
                        start = obj.optInt("start", 0).coerceAtLeast(0),
                        color = obj.optInt("color", 0).coerceIn(0, 3),
                        note = obj.optString("note", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    )
                )
            }
        }
        return BackupData(progress = progress, annotations = annotations)
    }

    /**
     * 合并进度：同一篇里 incoming 自身先按 updatedAt 取最新，
     * 再与现有进度比较，只保留「本地没有」或「备份更新」的条目用于覆盖写入。
     */
    fun mergeProgress(
        incoming: List<DocProgress>,
        existing: Map<String, DocProgress>,
    ): List<DocProgress> {
        val newestIncoming = incoming
            .groupBy { it.path }
            .mapNotNull { (_, list) -> list.maxByOrNull { it.updatedAt } }
        return newestIncoming.filter { item ->
            val local = existing[item.path]
            local == null || item.updatedAt > local.updatedAt
        }
    }

    /**
     * 合并标注：按 docPath|quote|start|color|note 去重（同时去 incoming 内部重复和已有库重复）。
     * 返回的标注 id 全部重置为 0，交由 Room 自增分配，避免与本地已有 id 冲突。
     */
    fun mergeAnnotations(
        incoming: List<AnnotationEntity>,
        existing: List<AnnotationEntity>,
    ): List<AnnotationEntity> {
        val seen = HashSet<String>()
        existing.forEach { seen.add(annotationKey(it)) }
        val result = ArrayList<AnnotationEntity>()
        incoming.sortedWith(compareBy({ it.docPath }, { it.start }, { it.createdAt })).forEach { item ->
            val normalized = item.copy(id = 0L)
            if (seen.add(annotationKey(normalized))) {
                result.add(normalized)
            }
        }
        return result
    }

    private fun annotationKey(a: AnnotationEntity): String =
        listOf(a.docPath, a.quote, a.start.toString(), a.color.toString(), a.note)
            .joinToString(separator = "\u0000")
}
