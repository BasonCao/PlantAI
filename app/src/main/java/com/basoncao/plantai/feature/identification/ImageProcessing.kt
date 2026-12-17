package com.basoncao.plantai.feature.identification

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Pure resize math, unit-tested without Android. */
object ImageMath {
    /** Scales (width,height) so the longest side is at most [maxSide]; never upscales. */
    fun resizedDimensions(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        require(width > 0 && height > 0 && maxSide > 0)
        val longest = max(width, height)
        if (longest <= maxSide) return width to height
        val scale = maxSide.toDouble() / longest
        return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
    }

    /** Largest power-of-two sample size keeping both sides >= [minSide] when possible. */
    fun sampleSize(width: Int, height: Int, minSide: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= minSide && height / (sample * 2) >= minSide) {
            sample *= 2
        }
        return sample
    }
}

class InvalidImageException(message: String) : Exception(message)

/**
 * Decodes a picked/captured image, applies EXIF orientation, resizes to at
 * most 1280 px on the longest side and writes a JPEG the APIs accept.
 */
object ImageProcessor {
    const val MAX_SIDE = 1280

    suspend fun processUri(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw InvalidImageException("Không đọc được ảnh đã chọn.")
        processBytes(context, bytes)
    }

    suspend fun processFile(context: Context, file: File): File = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) {
            throw InvalidImageException("Ảnh chụp bị rỗng hoặc không tồn tại.")
        }
        processBytes(context, file.readBytes())
    }

    private fun processBytes(context: Context, bytes: ByteArray): File {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw InvalidImageException("File không phải ảnh hợp lệ (cần JPEG hoặc PNG).")
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = ImageMath.sampleSize(bounds.outWidth, bounds.outHeight, MAX_SIDE)
        }
        var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: throw InvalidImageException("Không giải mã được ảnh.")

        val rotation = runCatching {
            val exif = ExifInterface(bytes.inputStream())
            when (exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (rotation != 0f) {
            val matrix = Matrix().apply { postRotate(rotation) }
            bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }

        val (targetW, targetH) = ImageMath.resizedDimensions(
            bitmap.width, bitmap.height, MAX_SIDE
        )
        if (targetW != bitmap.width || targetH != bitmap.height) {
            bitmap = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        }

        val dir = File(context.cacheDir, "identify").apply { mkdirs() }
        val out = File(dir, "plant_${System.currentTimeMillis()}.jpg")
        FileOutputStream(out).use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)) {
                throw InvalidImageException("Không nén được ảnh.")
            }
        }
        if (out.length() == 0L) throw InvalidImageException("Ảnh sau xử lý bị rỗng.")
        return out
    }

    /** Copies a processed image into app-private storage for history. */
    suspend fun persistForHistory(context: Context, source: File): String =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "identifications").apply { mkdirs() }
            val dest = File(dir, source.name)
            source.copyTo(dest, overwrite = true)
            dest.absolutePath
        }
}
