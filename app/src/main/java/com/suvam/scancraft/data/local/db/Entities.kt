package com.suvam.scancraft.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    MAGIC_COLOR("Magic Color"),
    LIGHTEN("Lighten"),
    GRAYSCALE("Grayscale"),
    BW("B&W"),
    ECO("Eco");

    companion object {
        fun fromStored(name: String?): ScanFilter {
            if (name == "MAGIC_WHITE") return MAGIC_COLOR
            return entries.firstOrNull { it.name == name } ?: MAGIC_COLOR
        }
    }
}

enum class ImageQualityPreset(
    val label: String,
    val maxEdgePx: Int, // 0 means original resolution
    val jpegQuality: Int
) {
    HIGH("High (Original)", 0, 95),
    STANDARD("Standard", 2200, 85),
    LOW("Low (Compact)", 1400, 65)
}

@Entity(tableName = "document_folders")
data class DocumentFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "document_containers",
    indices = [Index("folderId"), Index("modifiedAt")]
)
data class DocumentContainerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val folderId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
    val coverPageId: String? = null
)

@Entity(
    tableName = "scanned_pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentContainerEntity::class,
            parentColumns = ["id"],
            childColumns = ["containerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("containerId"), Index("position")]
)
data class ScannedPageEntity(
    @PrimaryKey val id: String,
    val containerId: String,
    val position: Int,
    val originalPath: String,
    val renderedPath: String,
    val thumbnailPath: String,
    // Normalized [0f..1f] quadrilateral coordinates: TL, TR, BR, BL
    val cropPointsJson: String = "[0.0,0.0,1.0,0.0,1.0,1.0,0.0,1.0]",
    val rotationDegrees: Int = 0,
    val filter: String = ScanFilter.MAGIC_COLOR.name,
    val filterParamsJson: String = "{}",
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "page_annotations",
    foreignKeys = [
        ForeignKey(
            entity = ScannedPageEntity::class,
            parentColumns = ["id"],
            childColumns = ["pageId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("pageId")]
)
data class PageAnnotationEntity(
    @PrimaryKey val id: String,
    val pageId: String,
    val type: String, // "TEXT", "DOODLE", "SIGNATURE"
    val payloadJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "page_watermarks",
    foreignKeys = [
        ForeignKey(
            entity = ScannedPageEntity::class,
            parentColumns = ["id"],
            childColumns = ["pageId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("pageId")]
)
data class PageWatermarkEntity(
    @PrimaryKey val id: String,
    val pageId: String,
    val type: String, // "TEXT", "IMAGE"
    val payloadJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_signatures")
data class SavedSignatureEntity(
    @PrimaryKey val id: String,
    val name: String,
    val imagePath: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "exported_documents")
data class ExportedDocumentEntity(
    @PrimaryKey val id: String,
    val containerId: String? = null,
    val fileName: String,
    val outputUri: String,
    val mimeType: String,
    val sizeBytes: Long,
    val exportedAt: Long = System.currentTimeMillis()
)

data class ContainerWithMeta(
    val id: String,
    val name: String,
    val folderId: String?,
    val createdAt: Long,
    val modifiedAt: Long,
    val pageCount: Int,
    val coverThumbnailPath: String?
)
