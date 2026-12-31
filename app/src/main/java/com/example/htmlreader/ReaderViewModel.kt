package com.example.htmlreader

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.htmlreader.data.AnnotationEntity
import com.example.htmlreader.data.BackupCodec
import com.example.htmlreader.data.CachedDoc
import com.example.htmlreader.data.DocProgress
import com.example.htmlreader.data.ReaderDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReaderViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val dao = ReaderDatabase.get(app).dao()

    var docs by mutableStateOf<List<DocEntry>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    var folderUri by mutableStateOf<String?>(null)
        private set

    /** path → 进度，书库列表直接用 */
    var progress by mutableStateOf<Map<String, DocProgress>>(emptyMap())
        private set

    /** path → 标注数 */
    var annotationCounts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    /** 正文字号百分比，WebView 的 textZoom */
    var textZoom by mutableStateOf(prefs.getInt(KEY_ZOOM, 100))
        private set

    /** 阅读主题，默认跟随系统 */
    var theme by mutableStateOf(
        prefs.getString(KEY_THEME, null)
            ?.let { saved -> runCatching { ReaderTheme.valueOf(saved) }.getOrNull() }
            ?: ReaderTheme.AUTO
    )
        private set

    /** 书库排序方式，默认最近阅读在前 */
    var sort by mutableStateOf(
        prefs.getString(KEY_SORT, null)
            ?.let { saved -> runCatching { LibrarySort.valueOf(saved) }.getOrNull() }
            ?: LibrarySort.RECENT
    )
        private set

    /** path → 上次落库时间，用来做写入节流 */
    private val lastSavedAt = HashMap<String, Long>()

    init {
        viewModelScope.launch {
            dao.progressFlow().collect { list ->
                progress = list.associateBy { it.path }
            }
        }

        viewModelScope.launch {
            dao.annotationCountFlow().collect { list ->
                annotationCounts = list.associate { it.docPath to it.count }
            }
        }

        // 恢复上次授权的目录；takePersistableUriPermission 之后重启依然可读
        prefs.getString(KEY_FOLDER, null)?.let { saved ->
            folderUri = saved
            loadCachedThenScan(Uri.parse(saved))
        }
    }

    /* ---------------- 书库 ---------------- */

    fun useFolder(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        try {
            resolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (e: SecurityException) {
            // 个别 ROM 不返回持久权限，本次会话内仍可读，只是重启后要重选
        }
        prefs.edit().putString(KEY_FOLDER, uri.toString()).apply()
        folderUri = uri.toString()
        loadCachedThenScan(uri)
    }

    fun rescan() {
        folderUri?.let { rescanNow(Uri.parse(it)) }
    }

    /**
     * 先读上次的扫描缓存让书库秒开，再在后台跑 SAF 扫描刷新。
     * 没有缓存时才走全屏 loading。
     */
    private fun loadCachedThenScan(uri: Uri) {
        viewModelScope.launch {
            val folder = uri.toString()
            val cached = withContext(Dispatchers.IO) {
                runCatching { dao.cachedDocs(folder) }.getOrDefault(emptyList())
            }
            // 只在列表还没内容时回填，避免旧缓存覆盖已经扫完的新结果
            if (docs.isEmpty() && cached.isNotEmpty() && folderUri == folder) {
                docs = cached
                    .map { DocEntry(name = it.name, path = it.path, title = it.title, rootUri = uri) }
                    .sortedBy { it.path.lowercase() }
            }
            rescanNow(uri)
        }
    }

    private fun rescanNow(uri: Uri) {
        viewModelScope.launch {
            val folder = uri.toString()
            scanning = true
            val result = withContext(Dispatchers.IO) {
                runCatching { DocScanner.scan(getApplication(), uri) }
                    .getOrElse { emptyList() }
            }
            // 扫描期间用户切换了文件夹，丢弃过期结果
            if (folderUri == folder) {
                docs = result
                withContext(Dispatchers.IO) {
                    runCatching {
                        dao.replaceCachedDocs(
                            folder,
                            result.map { CachedDoc(folder, it.path, it.name, it.title) },
                        )
                    }
                }
            }
            scanning = false
        }
    }

    /* ---------------- 书库管理 ---------------- */

    fun useSort(next: LibrarySort) {
        sort = next
        prefs.edit().putString(KEY_SORT, next.name).apply()
    }

    /**
     * 清理失效记录：DB 里还留着进度和标注，但文档已经不在当前书库（被删或换了文件夹）。
     * 只删除 book 里找不到的 path，其余记录原样保留。
     */
    fun cleanOrphans() {
        val paths = docs.map { it.path }
        viewModelScope.launch(Dispatchers.IO) {
            if (paths.isEmpty()) {
                dao.clearProgress()
                dao.clearAnnotations()
            } else {
                dao.deleteProgressNotIn(paths)
                dao.deleteAnnotationsNotIn(paths)
            }
        }
    }

    fun resetDocProgress(path: String) {
        lastSavedAt[path] = 0L
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteProgressOf(path)
        }
    }

    fun clearDocAnnotations(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteAnnotationsOf(path)
        }
    }

    /** 一次性提示消息（Toast 展示后由界面调 consumeNotice 清空） */
    var notice by mutableStateOf<String?>(null)
        private set

    fun consumeNotice() {
        notice = null
    }

    suspend fun exportBackupTo(uri: Uri) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val progress = dao.allProgress()
                val annotations = dao.allAnnotations()
                val json = BackupCodec.encode(progress, annotations)
                val out = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                    ?: throw IllegalStateException("无法写入所选位置")
                out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                Pair(progress.size, annotations.size)
            }
        }
        notice = result.fold(
            onSuccess = { (p, a) -> "已备份：$p 篇进度、$a 条标注" },
            onFailure = { "备份失败：${it.message ?: "无法写入文件"}" },
        )
    }

    suspend fun importBackupFrom(uri: Uri) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?: throw IllegalArgumentException("无法读取所选文件")
                val data = BackupCodec.decode(text)
                val mergedProgress = BackupCodec.mergeProgress(
                    incoming = data.progress,
                    existing = dao.allProgress().associateBy { it.path },
                )
                val mergedAnnotations = BackupCodec.mergeAnnotations(
                    incoming = data.annotations,
                    existing = dao.allAnnotations(),
                )
                dao.applyBackup(mergedProgress, mergedAnnotations)
                lastSavedAt.clear()
                Triple(mergedProgress.size, mergedAnnotations.size, data.progress.size)
            }
        }
        notice = result.fold(
            onSuccess = { (p, a, totalP) ->
                if (p == 0 && a == 0) {
                    "备份已导入：没有新增内容（本地数据均为最新）"
                } else {
                    buildString {
                        append("已恢复：新增 ").append(a).append(" 条标注、更新 ").append(p).append(" 篇进度")
                        if (p < totalP) append("（其余较旧进度已跳过）")
                    }
                }
            },
            onFailure = { "恢复失败：${it.message ?: "文件格式不正确"}" },
        )
    }

    /* ---------------- 进度 ---------------- */

    suspend fun progressOf(path: String): DocProgress? = withContext(Dispatchers.IO) {
        dao.progressOf(path)
    }

    /** 阅读过程中调用，最多每 2.5 秒落一次库，避免每帧写盘 */
    fun saveProgress(path: String, headingId: String?, headingText: String?, ratio: Float) {
        if (headingId == null) return
        val now = System.currentTimeMillis()
        if (now - (lastSavedAt[path] ?: 0L) < 2500L) return
        lastSavedAt[path] = now
        writeProgress(path, headingId, headingText, ratio, now)
    }

    /** 退出阅读页时把最后的位置补写一次 */
    fun flushProgress(path: String, headingId: String?, headingText: String?, ratio: Float) {
        if (headingId == null) return
        lastSavedAt[path] = 0L
        writeProgress(path, headingId, headingText, ratio, System.currentTimeMillis())
    }

    private fun writeProgress(
        path: String,
        headingId: String,
        headingText: String?,
        ratio: Float,
        at: Long,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.saveProgress(
                DocProgress(
                    path = path,
                    headingId = headingId,
                    headingText = headingText,
                    ratio = ratio.coerceIn(0f, 1f),
                    updatedAt = at,
                )
            )
        }
    }

    /* ---------------- 阅读设置 ---------------- */

    fun adjustZoom(step: Int) {
        textZoom = (textZoom + step).coerceIn(80, 160)
        prefs.edit().putInt(KEY_ZOOM, textZoom).apply()
    }

    fun useTheme(next: ReaderTheme) {
        theme = next
        prefs.edit().putString(KEY_THEME, next.name).apply()
    }

    /* ---------------- 标注 ---------------- */

    suspend fun annotationsOf(path: String): List<AnnotationEntity> = withContext(Dispatchers.IO) {
        dao.annotationsOf(path)
    }

    suspend fun annotation(id: Long): AnnotationEntity? = withContext(Dispatchers.IO) {
        dao.annotation(id)
    }

    suspend fun addAnnotation(
        path: String,
        selection: SelectionDraft,
        color: Int,
    ): Long = withContext(Dispatchers.IO) {
        dao.insertAnnotation(
            AnnotationEntity(
                docPath = path,
                quote = selection.quote,
                prefix = selection.prefix,
                suffix = selection.suffix,
                start = selection.start,
                color = color,
                note = "",
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun updateNote(id: Long, note: String, color: Int) = withContext(Dispatchers.IO) {
        dao.updateNote(id, note, color)
    }

    suspend fun deleteAnnotation(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteAnnotation(id)
    }

    private companion object {
        const val PREFS = "reader"
        const val KEY_FOLDER = "folder_uri"
        const val KEY_ZOOM = "text_zoom"
        const val KEY_THEME = "reader_theme"
        const val KEY_SORT = "library_sort"
    }
}
