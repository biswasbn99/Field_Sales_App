package com.bnbiswas.fieldsalesapp.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.bnbiswas.fieldsalesapp.core.common.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class ProcessedPhoto(
    val filePath: String,
    val sizeBytes: Long
)

@Singleton
class ImageCompressor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun processAndSaveCheckInPhoto(
        sourceFile: File,
        checkInId: String,
        shopName: String,
        timestampMs: Long,
        lat: Double,
        lng: Double
    ): ProcessedPhoto {
        val rawBitmap = BitmapFactory.decodeFile(sourceFile.absolutePath)
            ?: throw IllegalStateException("Could not decode captured photo")

        val rotated = fixExifOrientation(rawBitmap, sourceFile.absolutePath)
        val scaled = downscaleIfNeeded(rotated, Constants.MAX_PHOTO_DIMENSION_PX)
        val stamped = PhotoStamper.stamp(scaled, shopName, timestampMs, lat, lng)

        var working = stamped
        var bytes = compressToTarget(working)

        // If still > 300 KB at quality 40, downscale further to 960px and re-compress
        if (bytes.size > Constants.MAX_PHOTO_SIZE_BYTES) {
            working = downscaleIfNeeded(working, 960)
            bytes = compressToTarget(working)
        }

        val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
        val outFile = File(photosDir, "$checkInId.jpg")
        outFile.writeBytes(bytes)

        if (rawBitmap !== rotated) rawBitmap.recycle()
        if (rotated !== scaled) rotated.recycle()
        if (scaled !== stamped) scaled.recycle()
        if (stamped !== working) stamped.recycle()
        working.recycle()

        return ProcessedPhoto(filePath = outFile.absolutePath, sizeBytes = outFile.length())
    }

    private fun compressToTarget(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        var quality = 90
        while (quality >= 40) {
            out.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= Constants.MAX_PHOTO_SIZE_BYTES) {
                return out.toByteArray()
            }
            quality -= 10
        }
        return out.toByteArray()
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val maxSide = maxOf(w, h)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun fixExifOrientation(bitmap: Bitmap, path: String): Bitmap {
        val exif = runCatching { ExifInterface(path) }.getOrNull() ?: return bitmap
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
