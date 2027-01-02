package com.example.htmlreader.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * 阅读进度。按「章节 id + 章内百分比」记录，而不是像素位置 ——
 * 折叠屏宽度一变，像素值就失效了。
 */
@Entity(tableName = "doc_progress")
data class DocProgress(
    @PrimaryKey val path: String,
    val headingId: String?,
    val headingText: String?,
    val ratio: Float,
    val updatedAt: Long,
)

/**
 * 一条标注。
 * 定位靠 quote + 前后文（text quote anchor），start 只是加速用的提示值：
 * 文档改一版，start 会漂，但 quote 通常还能匹配上。
 */
@Entity(tableName = "annotation", indices = [Index("docPath")])
data class AnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val docPath: String,
    val quote: String,
    val prefix: String,
    val suffix: String,
    val start: Int,
    val color: Int,
    val note: String,
    val createdAt: Long,
)

/** 每篇文档的标注数（聚合查询结果） */
data class DocAnnotationCount(
    val docPath: String,
    val count: Int,
)

/**
 * 书库目录扫描结果的缓存。SAF 递归列目录很慢，冷启动先读缓存秒开列表，
 * 再后台扫描刷新；只缓存文件名和标题，失效记录清理仍以真实扫描结果为准。
 */
@Entity(tableName = "cached_doc", primaryKeys = ["folderUri", "path"])
data class CachedDoc(
    val folderUri: String,
    val path: String,
    val name: String,
    val title: String,
)

@Dao
interface ReaderDao {

    @Query("SELECT * FROM doc_progress")
    fun progressFlow(): Flow<List<DocProgress>>

    /** 每篇文档的标注条数，书库卡片上显示 */
    @Query("SELECT docPath, COUNT(*) AS count FROM annotation GROUP BY docPath")
    fun annotationCountFlow(): Flow<List<DocAnnotationCount>>

    @Query("SELECT * FROM doc_progress WHERE path = :path")
    suspend fun progressOf(path: String): DocProgress?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProgress(progress: DocProgress)

    @Query("SELECT * FROM annotation WHERE docPath = :path ORDER BY start ASC")
    suspend fun annotationsOf(path: String): List<AnnotationEntity>

    /** 标注页用：全部标注，按文档和原文位置排序，界面再按文档聚合 */
    @Query("SELECT * FROM annotation ORDER BY docPath ASC, start ASC")
    fun allAnnotationsFlow(): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotation WHERE id = :id")
    suspend fun annotation(id: Long): AnnotationEntity?

    @Insert
    suspend fun insertAnnotation(annotation: AnnotationEntity): Long

    @Query("UPDATE annotation SET note = :note, color = :color WHERE id = :id")
    suspend fun updateNote(id: Long, note: String, color: Int)

    @Query("DELETE FROM annotation WHERE id = :id")
    suspend fun deleteAnnotation(id: Long)

    @Query("SELECT COUNT(*) FROM annotation WHERE docPath = :path")
    suspend fun countOf(path: String): Int

    /** 清理失效记录：书库里已经不存在这些文档时，把对应进度删掉 */
    @Query("DELETE FROM doc_progress WHERE path NOT IN (:paths)")
    suspend fun deleteProgressNotIn(paths: List<String>)

    @Query("DELETE FROM annotation WHERE docPath NOT IN (:paths)")
    suspend fun deleteAnnotationsNotIn(paths: List<String>)

    @Query("DELETE FROM doc_progress WHERE path = :path")
    suspend fun deleteProgressOf(path: String)

    @Query("DELETE FROM annotation WHERE docPath = :path")
    suspend fun deleteAnnotationsOf(path: String)

    @Query("SELECT * FROM doc_progress")
    suspend fun allProgress(): List<DocProgress>

    @Query("SELECT * FROM annotation")
    suspend fun allAnnotations(): List<AnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgress(items: List<DocProgress>)

    @Insert
    suspend fun insertAnnotations(items: List<AnnotationEntity>)

    @Transaction
    suspend fun applyBackup(progress: List<DocProgress>, annotations: List<AnnotationEntity>) {
        if (progress.isNotEmpty()) insertProgress(progress)
        if (annotations.isNotEmpty()) insertAnnotations(annotations)
    }

    @Query("DELETE FROM doc_progress")
    suspend fun clearProgress()

    @Query("DELETE FROM annotation")
    suspend fun clearAnnotations()

    @Query("SELECT * FROM cached_doc WHERE folderUri = :folderUri")
    suspend fun cachedDocs(folderUri: String): List<CachedDoc>

    @Query("DELETE FROM cached_doc WHERE folderUri = :folderUri")
    suspend fun clearCachedDocs(folderUri: String)

    @Query("DELETE FROM cached_doc WHERE folderUri = :folderUri AND path = :path")
    suspend fun deleteCachedDoc(folderUri: String, path: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCachedDocs(items: List<CachedDoc>)

    @Transaction
    suspend fun replaceCachedDocs(folderUri: String, items: List<CachedDoc>) {
        clearCachedDocs(folderUri)
        if (items.isNotEmpty()) insertCachedDocs(items)
    }
}

@Database(
    entities = [DocProgress::class, AnnotationEntity::class, CachedDoc::class],
    version = 2,
    exportSchema = false,
)
abstract class ReaderDatabase : RoomDatabase() {

    abstract fun dao(): ReaderDao

    companion object {
        @Volatile
        private var instance: ReaderDatabase? = null

        /** 1 → 2 只新增书库缓存表，已有进度和标注全部保留 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cached_doc` (" +
                        "`folderUri` TEXT NOT NULL, " +
                        "`path` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "PRIMARY KEY(`folderUri`, `path`))",
                )
            }
        }

        fun get(context: Context): ReaderDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ReaderDatabase::class.java,
                    "reader.db",
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}
