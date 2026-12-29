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

    @Query("SELECT * FROM annotation WHERE id = :id")
    suspend fun annotation(id: Long): AnnotationEntity?

    @Insert
    suspend fun insertAnnotation(annotation: AnnotationEntity): Long

    @Query("UPDATE annotation SET note = :note WHERE id = :id")
    suspend fun updateNote(id: Long, note: String)

    @Query("DELETE FROM annotation WHERE id = :id")
    suspend fun deleteAnnotation(id: Long)

    @Query("SELECT COUNT(*) FROM annotation WHERE docPath = :path")
    suspend fun countOf(path: String): Int

    /** 清理失效记录：书库里已经不存在这些文档时，把对应进度删掉 */
    @Query("DELETE FROM doc_progress WHERE path NOT IN (:paths)")
    suspend fun deleteProgressNotIn(paths: List<String>)

    @Query("DELETE FROM annotation WHERE docPath NOT IN (:paths)")
    suspend fun deleteAnnotationsNotIn(paths: List<String>)

    @Query("DELETE FROM doc_progress")
    suspend fun clearProgress()

    @Query("DELETE FROM annotation")
    suspend fun clearAnnotations()
}

@Database(
    entities = [DocProgress::class, AnnotationEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class ReaderDatabase : RoomDatabase() {

    abstract fun dao(): ReaderDao

    companion object {
        @Volatile
        private var instance: ReaderDatabase? = null

        fun get(context: Context): ReaderDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ReaderDatabase::class.java,
                    "reader.db",
                ).build().also { instance = it }
            }
    }
}
