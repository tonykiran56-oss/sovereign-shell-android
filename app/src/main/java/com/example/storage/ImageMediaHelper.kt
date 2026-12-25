package com.example.storage

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import com.example.model.AttachedImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

object ImageMediaHelper {

    private const val MAX_VISION_DIMENSION = 1024
    private const val VISION_JPEG_QUALITY = 84

    suspend fun importUriForVision(context: Context, uri: Uri): Result<AttachedImage> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Не удалось прочитать выбранное изображение")
                val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                    ?: throw IllegalStateException("Неподдерживаемый формат изображения")
                saveScaledVisionBitmap(context, bitmap, "vision_${UUID.randomUUID().toString().take(8)}.jpg")
            }
        }

    suspend fun saveCapturedBitmapForVision(context: Context, bitmap: Bitmap): Result<AttachedImage> =
        withContext(Dispatchers.IO) {
            runCatching {
                saveScaledVisionBitmap(context, bitmap, "camera_${UUID.randomUUID().toString().take(8)}.jpg")
            }
        }

    private fun saveScaledVisionBitmap(
        context: Context,
        source: Bitmap,
        fileName: String
    ): AttachedImage {
        val scaled = scaleDownIfNeeded(source, MAX_VISION_DIMENSION)
        val outDir = File(context.filesDir, "vision_attachments").apply { mkdirs() }
        val outFile = File(outDir, fileName)
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, VISION_JPEG_QUALITY, baos)
        val bytes = baos.toByteArray()
        outFile.writeBytes(bytes)
        if (scaled !== source && !source.isRecycled) {
            // Keep source untouched if caller holds it, only recycle our copy if needed later
        }
        return AttachedImage(
            localPath = outFile.absolutePath,
            displayName = fileName,
            width = scaled.width,
            height = scaled.height,
            sizeKb = (bytes.size / 1024L).coerceAtLeast(1L)
        )
    }

    suspend fun encodeFileToBase64(localPath: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(localPath)
            if (!file.exists()) throw IllegalStateException("Файл изображения не найден")
            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        }
    }

    suspend fun saveGeneratedImageBytes(context: Context, imageBytes: ByteArray): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val decoded = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                    ?: throw IllegalStateException("Сервер вернул некорректные данные изображения")
                val outDir = File(context.filesDir, "generated_images").apply { mkdirs() }
                val outFile = File(outDir, "gen_${System.currentTimeMillis()}.png")
                outFile.outputStream().use { stream ->
                    decoded.compress(Bitmap.CompressFormat.PNG, 95, stream)
                }
                outFile
            }
        }

    suspend fun saveImageToGallery(context: Context, localPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(localPath)
                if (!file.exists()) throw IllegalStateException("Файл не найден")
                val displayName = "Sovereign_${System.currentTimeMillis()}.png"
                val mimeType = if (localPath.endsWith(".jpg", true) || localPath.endsWith(".jpeg", true)) {
                    "image/jpeg"
                } else {
                    "image/png"
                }

                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SovereignShell")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Не удалось создать запись в галерее")

                resolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { it.copyTo(out) }
                } ?: throw IllegalStateException("Не удалось записать файл в галерею")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                "Сохранено в Pictures/SovereignShell/$displayName"
            }
        }

    fun decodeThumbnail(localPath: String, maxSizePx: Int = 720): Bitmap? {
        return runCatching {
            val file = File(localPath)
            if (!file.exists()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(localPath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxSizePx * 2 || bounds.outHeight / sample > maxSizePx * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(localPath, opts)
        }.getOrNull()
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
