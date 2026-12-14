package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_files")
data class CachedFileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val extension: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val uriString: String,
    val mediaContentUri: String = "",
    val parentFolder: String,
    val relativePath: String,
    val categoryName: String,
    val originName: String,
    val isInDownloads: Boolean = false,
    val isStarred: Boolean,
    val isInSafeFolder: Boolean,
    val sourceTag: String
)

@Entity(tableName = "conversion_history")
data class ConversionRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceName: String,
    val sourceFormat: String,
    val targetFormat: String,
    val outputName: String,
    val outputUriString: String,
    val outputSizeBytes: Long,
    val timestamp: Long,
    val notes: String
)

@Dao
interface CachedFileDao {
    @Query("SELECT * FROM cached_files ORDER BY lastModified DESC")
    fun observeAllFiles(): Flow<List<CachedFileEntity>>

    @Query("SELECT * FROM cached_files")
    suspend fun getAllSnapshot(): List<CachedFileEntity>

    @Query("SELECT * FROM cached_files WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CachedFileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(files: List<CachedFileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(file: CachedFileEntity)

    @Query("DELETE FROM cached_files WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM cached_files WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM cached_files WHERE mediaContentUri = :mediaUri OR id = :mediaUri")
    suspend fun deleteByMediaUri(mediaUri: String)

    @Query("DELETE FROM cached_files WHERE isInSafeFolder = 0")
    suspend fun clearNonSafeFiles()

    @Query("UPDATE cached_files SET isStarred = :starred WHERE id = :id")
    suspend fun setStarred(id: String, starred: Boolean)
}

@Dao
interface ConversionHistoryDao {
    @Query("SELECT * FROM conversion_history ORDER BY timestamp DESC LIMIT 50")
    fun observeRecentConversions(): Flow<List<ConversionRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: ConversionRecordEntity)

    @Query("DELETE FROM conversion_history WHERE id = :id")
    suspend fun deleteRecord(id: Long)

    @Query("DELETE FROM conversion_history")
    suspend fun clearHistory()
}

@Database(
    entities = [CachedFileEntity::class, ConversionRecordEntity::class],
    version = 2,
    exportSchema = false
)
abstract class VioletFilesDatabase : RoomDatabase() {
    abstract fun cachedFileDao(): CachedFileDao
    abstract fun conversionHistoryDao(): ConversionHistoryDao
}
