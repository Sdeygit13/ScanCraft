package com.suvam.scancraft.data.local.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppFileManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val pagesDir: File get() = File(context.filesDir, "pages").apply { mkdirs() }
    val thumbsDir: File get() = File(context.filesDir, "thumbs").apply { mkdirs() }
    val signaturesDir: File get() = File(context.filesDir, "signatures").apply { mkdirs() }
    val exportsDir: File get() = File(context.filesDir, "exports").apply { mkdirs() }
    val tempDir: File get() = File(context.cacheDir, "temp").apply { mkdirs() }

    fun newTempFile(extension: String): File =
        File(tempDir, "sc_${UUID.randomUUID()}.$extension")

    fun newPageOriginalFile(pageId: String): File =
        File(pagesDir, "${pageId}_orig.jpg")

    fun newPageRenderedFile(pageId: String): File =
        File(pagesDir, "${pageId}_render.jpg")

    fun newPageThumbFile(pageId: String): File =
        File(thumbsDir, "${pageId}_thumb.jpg")

    fun newSignatureFile(): File =
        File(signaturesDir, "sig_${UUID.randomUUID()}.png")

    fun newExportFile(baseName: String, extension: String): File {
        val safe = sanitizeFileName(baseName)
        return File(exportsDir, "${safe}_${System.currentTimeMillis() % 100000}.$extension")
    }

    /** Writes a bitmap atomically via temp file + rename so partial writes never corrupt assets. */
    fun saveBitmapAtomic(bitmap: Bitmap, target: File, format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG, quality: Int = 92) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(tmp).use { out ->
            if (!bitmap.compress(format, quality, out)) {
                tmp.delete()
                throw IOException("Failed to compress bitmap to ${target.name}")
            }
            out.fd.sync()
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    fun copyUriToFile(uri: Uri, target: File): File {
        target.parentFile?.mkdirs()
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open selected file")
        input.use { src ->
            FileOutputStream(target).use { dst ->
                src.copyTo(dst)
            }
        }
        return target
    }

    fun getFileProviderUri(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareFile(file: File, mimeType: String, title: String = "Share via ScanCraft") {
        val uri = getFileProviderUri(file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareMultipleFiles(files: List<File>, mimeType: String, title: String = "Share pages") {
        if (files.isEmpty()) return
        if (files.size == 1) {
            shareFile(files.first(), mimeType, title)
            return
        }
        val uris = ArrayList<Uri>(files.map { getFileProviderUri(it) })
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openFile(file: File, mimeType: String) {
        val uri = getFileProviderUri(file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Saves a document into the user's chosen SAF folder URI if valid,
     * otherwise falls back to MediaStore Documents/ScanCraft/.
     */
    fun saveDocumentToUserDestination(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        treeUriString: String?
    ): Result<Uri> = runCatching {
        val cleanName = sanitizeFileName(displayName.substringBeforeLast("."))
        val ext = sourceFile.extension.ifBlank {
            when (mimeType) {
                "application/pdf" -> "pdf"
                "image/jpeg" -> "jpg"
                else -> "bin"
            }
        }
        val finalName = "$cleanName.$ext"

        if (!treeUriString.isNullOrBlank()) {
            val treeUri = Uri.parse(treeUriString)
            val docTree = DocumentFile.fromTreeUri(context, treeUri)
                ?: throw IOException("Selected output folder is no longer accessible. Please choose a folder again in Settings.")
            if (!docTree.canWrite()) {
                throw IOException("Write permission was revoked for the selected folder. Please re-select it in Settings.")
            }
            val created = docTree.createFile(mimeType, finalName)
                ?: throw IOException("Could not create $finalName in the selected folder.")
            context.contentResolver.openOutputStream(created.uri)?.use { out ->
                sourceFile.inputStream().use { inp -> inp.copyTo(out) }
            } ?: throw IOException("Unable to open destination output stream.")
            return@runCatching created.uri
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val isImage = mimeType.startsWith("image/")
            val collection = if (isImage) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relPath = if (isImage) {
                "${Environment.DIRECTORY_PICTURES}/ScanCraft"
            } else {
                "${Environment.DIRECTORY_DOCUMENTS}/ScanCraft"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(collection, values)
                ?: throw IOException("Android denied creating $finalName in $relPath.")
            context.contentResolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { inp -> inp.copyTo(out) }
            } ?: throw IOException("Unable to write to $finalName.")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            return@runCatching uri
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(
                    if (mimeType.startsWith("image/")) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOCUMENTS
                ),
                "ScanCraft"
            ).apply { mkdirs() }
            val dst = File(dir, finalName)
            sourceFile.copyTo(dst, overwrite = true)
            return@runCatching Uri.fromFile(dst)
        }
    }

    fun deleteSafely(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).takeIf { it.exists() }?.delete() }
    }

    companion object {
        fun sanitizeFileName(raw: String): String {
            val cleaned = raw.trim()
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .replace(Regex("\\s+"), " ")
                .trim('.', ' ')
            return cleaned.ifBlank { "ScanCraft_Doc" }.take(80)
        }
    }
}
