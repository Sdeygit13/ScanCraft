package com.suvam.scancraft.data.local.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query("SELECT * FROM document_folders ORDER BY name COLLATE NOCASE ASC")
    fun observeAllFolders(): Flow<List<DocumentFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: DocumentFolderEntity)

    @Query("UPDATE document_folders SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("DELETE FROM document_folders WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ContainerDao {
    @Query(
        """
        SELECT c.id, c.name, c.folderId, c.createdAt, c.modifiedAt,
               COUNT(p.id) AS pageCount,
               (SELECT sp.thumbnailPath FROM scanned_pages sp
                WHERE sp.containerId = c.id ORDER BY sp.position ASC LIMIT 1) AS coverThumbnailPath
        FROM document_containers c
        LEFT JOIN scanned_pages p ON p.containerId = c.id
        GROUP BY c.id
        ORDER BY c.modifiedAt DESC
        """
    )
    fun observeContainersWithMeta(): Flow<List<ContainerWithMeta>>

    @Query("SELECT * FROM document_containers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DocumentContainerEntity?

    @Query("SELECT * FROM document_containers WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<DocumentContainerEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(container: DocumentContainerEntity)

    @Update
    suspend fun update(container: DocumentContainerEntity)

    @Query("UPDATE document_containers SET name = :name, modifiedAt = :now WHERE id = :id")
    suspend fun rename(id: String, name: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE document_containers SET folderId = :folderId, modifiedAt = :now WHERE id = :id")
    suspend fun moveToFolder(id: String, folderId: String?, now: Long = System.currentTimeMillis())

    @Query("UPDATE document_containers SET modifiedAt = :now WHERE id = :id")
    suspend fun touch(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE document_containers SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolderReference(folderId: String)

    @Query("DELETE FROM document_containers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PageDao {
    @Query("SELECT * FROM scanned_pages WHERE containerId = :containerId ORDER BY position ASC")
    fun observePages(containerId: String): Flow<List<ScannedPageEntity>>

    @Query("SELECT * FROM scanned_pages WHERE containerId = :containerId ORDER BY position ASC")
    suspend fun getPages(containerId: String): List<ScannedPageEntity>

    @Query("SELECT * FROM scanned_pages WHERE id = :pageId LIMIT 1")
    suspend fun getById(pageId: String): ScannedPageEntity?

    @Query("SELECT * FROM scanned_pages WHERE id = :pageId LIMIT 1")
    fun observeById(pageId: String): Flow<ScannedPageEntity?>

    @Query("SELECT COALESCE(MAX(position), -1) FROM scanned_pages WHERE containerId = :containerId")
    suspend fun getMaxPosition(containerId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(page: ScannedPageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(pages: List<ScannedPageEntity>)

    @Update
    suspend fun update(page: ScannedPageEntity)

    @Query("UPDATE scanned_pages SET position = :position WHERE id = :pageId")
    suspend fun updatePosition(pageId: String, position: Int)

    @Query("UPDATE scanned_pages SET containerId = :targetContainerId, position = :position, modifiedAt = :now WHERE id = :pageId")
    suspend fun movePage(pageId: String, targetContainerId: String, position: Int, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM scanned_pages WHERE id = :pageId")
    suspend fun deleteById(pageId: String)

    @Transaction
    suspend fun reorderPages(orderedPageIds: List<String>) {
        orderedPageIds.forEachIndexed { index, id ->
            updatePosition(id, index)
        }
    }
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM page_annotations WHERE pageId = :pageId ORDER BY createdAt ASC")
    fun observeForPage(pageId: String): Flow<List<PageAnnotationEntity>>

    @Query("SELECT * FROM page_annotations WHERE pageId = :pageId ORDER BY createdAt ASC")
    suspend fun getForPage(pageId: String): List<PageAnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PageAnnotationEntity)

    @Query("DELETE FROM page_annotations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM page_annotations WHERE pageId = :pageId AND type = :type")
    suspend fun deleteByPageAndType(pageId: String, type: String)
}

@Dao
interface WatermarkDao {
    @Query("SELECT * FROM page_watermarks WHERE pageId = :pageId ORDER BY createdAt ASC")
    fun observeForPage(pageId: String): Flow<List<PageWatermarkEntity>>

    @Query("SELECT * FROM page_watermarks WHERE pageId = :pageId ORDER BY createdAt ASC")
    suspend fun getForPage(pageId: String): List<PageWatermarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PageWatermarkEntity)

    @Query("DELETE FROM page_watermarks WHERE pageId = :pageId")
    suspend fun clearForPage(pageId: String)
}

@Dao
interface SignatureDao {
    @Query("SELECT * FROM saved_signatures ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedSignatureEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(signature: SavedSignatureEntity)

    @Delete
    suspend fun delete(signature: SavedSignatureEntity)
}

@Dao
interface ExportedDocumentDao {
    @Query("SELECT * FROM exported_documents ORDER BY exportedAt DESC")
    fun observeAll(): Flow<List<ExportedDocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(doc: ExportedDocumentEntity)
}
