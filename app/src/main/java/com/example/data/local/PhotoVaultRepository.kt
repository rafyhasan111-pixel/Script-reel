package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.example.data.model.PhotoAnalysisStatus
import com.example.data.model.VaultPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val TAG = "PhotoVaultRepository"
private const val MAX_STORED_DIMENSION = 1440
private const val MAX_ANALYSIS_DIMENSION = 512

/**
 * Stores user-uploaded Gallery photos inside app-private storage (filesDir/photo_vault)
 * and persists AI metadata in Room so photos remain permanently available across restarts
 * and never require broad storage permissions.
 */
class PhotoVaultRepository(
    private val context: Context,
    private val dao: VaultPhotoDao,
) {

    private val vaultDir: File
        get() = File(context.filesDir, "photo_vault").apply { if (!exists()) mkdirs() }

    fun observePhotos(): Flow<List<VaultPhoto>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    suspend fun getAllPhotos(): List<VaultPhoto> = withContext(Dispatchers.IO) {
        dao.getAll().map { it.toDomain() }
    }

    suspend fun getPhoto(photoId: String): VaultPhoto? = withContext(Dispatchers.IO) {
        dao.getById(photoId)?.toDomain()
    }

    /**
     * Copies a Gallery URI into persistent app-private JPEG storage with EXIF rotation applied
     * and downsamples cleanly to avoid excessive memory/storage usage.
     */
    suspend fun importFromUri(uri: Uri): VaultPhoto? = withContext(Dispatchers.IO) {
        val photoId = UUID.randomUUID().toString()
        val destFile = File(vaultDir, "$photoId.jpg")
        try {
            val tempRaw = File(vaultDir, "tmp_$photoId")
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempRaw).use { output -> input.copyTo(output) }
                true
            } ?: false
            if (!copied || !tempRaw.exists() || tempRaw.length() == 0L) {
                tempRaw.delete()
                return@withContext null
            }

            val rotationDeg = readExifRotationDegrees(tempRaw)
            val decoded = decodeSampledBitmap(tempRaw, MAX_STORED_DIMENSION)
            tempRaw.delete()
            if (decoded == null) return@withContext null

            val oriented = if (rotationDeg != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDeg) }
                val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (rotated !== decoded) decoded.recycle()
                rotated
            } else {
                decoded
            }

            val outW = oriented.width
            val outH = oriented.height
            FileOutputStream(destFile).use { fos ->
                oriented.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            oriented.recycle()

            val photo = VaultPhoto(
                id = photoId,
                localPath = destFile.absolutePath,
                title = "New Photo",
                caption = "Analyzing photo content with AI…",
                tags = emptyList(),
                mood = "neutral",
                width = outW,
                height = outH,
                analysisStatus = PhotoAnalysisStatus.ANALYZING,
            )
            dao.upsert(photo.toEntity())
            photo
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import gallery photo from $uri", e)
            runCatching { destFile.delete() }
            null
        }
    }

    suspend fun loadAnalysisBitmap(photo: VaultPhoto): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(photo.localPath)
        if (!file.exists()) return@withContext null
        decodeSampledBitmap(file, MAX_ANALYSIS_DIMENSION)
    }

    suspend fun savePhoto(photo: VaultPhoto) = withContext(Dispatchers.IO) {
        dao.upsert(photo.toEntity())
    }

    suspend fun deletePhoto(photoId: String) = withContext(Dispatchers.IO) {
        val existing = dao.getById(photoId)
        if (existing != null) {
            runCatching { File(existing.localPath).delete() }
        }
        dao.deleteById(photoId)
    }

    private fun readExifRotationDegrees(file: File): Float {
        return runCatching {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
    }

    private fun decodeSampledBitmap(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while ((bounds.outWidth / sample) > maxDim * 2 || (bounds.outHeight / sample) > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val longest = maxOf(raw.width, raw.height)
        if (longest <= maxDim) return raw

        val scale = maxDim.toFloat() / longest.toFloat()
        val targetW = (raw.width * scale).toInt().coerceAtLeast(1)
        val targetH = (raw.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
        if (scaled !== raw) raw.recycle()
        return scaled
    }
}

private fun VaultPhotoEntity.toDomain(): VaultPhoto = VaultPhoto(
    id = id,
    localPath = localPath,
    title = title,
    caption = caption,
    tags = tagsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() },
    mood = mood.ifBlank { "neutral" },
    width = width,
    height = height,
    analysisStatus = runCatching { PhotoAnalysisStatus.valueOf(analysisStatusName) }
        .getOrDefault(PhotoAnalysisStatus.READY),
    errorMessage = errorMessage,
    createdAtMs = createdAtMs,
)

private fun VaultPhoto.toEntity(): VaultPhotoEntity = VaultPhotoEntity(
    id = id,
    localPath = localPath,
    title = title,
    caption = caption,
    tagsCsv = tags.joinToString(", "),
    mood = mood,
    width = width,
    height = height,
    analysisStatusName = analysisStatus.name,
    errorMessage = errorMessage,
    createdAtMs = createdAtMs,
)
