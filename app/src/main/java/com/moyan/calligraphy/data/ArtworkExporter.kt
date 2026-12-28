package com.moyan.calligraphy.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.moyan.calligraphy.model.ArtworkDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportResult(
    val success: Boolean,
    val displayPath: String,
    val uri: Uri? = null,
    val errorMessage: String? = null
)

/**
 * Handles saving HD Xuan paper PNGs, transparent ink-layer PNGs (去底透明墨迹层),
 * and stroke-level `.moyan.json` replay documents.
 */
class ArtworkExporter(private val context: Context) {

    private val archiveDir: File
        get() = File(context.filesDir, "artworks").apply { if (!exists()) mkdirs() }

    suspend fun savePngToGallery(
        bitmap: Bitmap,
        titlePrefix: String,
        transparentInkOnly: Boolean
    ): ExportResult = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
        val suffix = if (transparentInkOnly) "墨迹透明" else "宣纸成作"
        val fileName = "墨研_${titlePrefix}_${suffix}_$stamp.png"

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MoYan")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext ExportResult(false, "", errorMessage = "无法创建相册条目")

                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                ExportResult(true, "Pictures/MoYan/$fileName", uri)
            } else {
                val outDir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "MoYan")
                    .apply { mkdirs() }
                val file = File(outDir, fileName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                ExportResult(true, file.absolutePath, Uri.fromFile(file))
            }
        } catch (t: Throwable) {
            ExportResult(false, "", errorMessage = t.message ?: "导出失败")
        }
    }

    suspend fun saveDocument(doc: ArtworkDocument): File = withContext(Dispatchers.IO) {
        val file = File(archiveDir, "${doc.id}.moyan.json")
        file.writeText(doc.toJsonString(), Charsets.UTF_8)
        file
    }

    suspend fun listDocuments(): List<ArtworkDocument> = withContext(Dispatchers.IO) {
        archiveDir.listFiles { f -> f.name.endsWith(".moyan.json") }
            ?.mapNotNull { file ->
                runCatching { ArtworkDocument.fromJsonString(file.readText(Charsets.UTF_8)) }.getOrNull()
            }
            ?.sortedByDescending { it.updatedAtMs }
            ?: emptyList()
    }

    suspend fun deleteDocument(id: String): Boolean = withContext(Dispatchers.IO) {
        File(archiveDir, "$id.moyan.json").delete()
    }
}
