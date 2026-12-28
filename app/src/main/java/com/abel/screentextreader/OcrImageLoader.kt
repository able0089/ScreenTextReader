package com.abel.screentextreader

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Safely decodes, downsamples, and EXIF-orients user-selected images into a software
 * ARGB_8888 Bitmap suitable for both ImageView preview and Google ML Kit OCR.
 */
object OcrImageLoader {

    private const val MAX_IMAGE_DIMENSION_PX = 2048

    sealed class ImageLoadResult {
        data class Success(val bitmap: Bitmap) : ImageLoadResult()
        data object UnsupportedFormat : ImageLoadResult()
        data object Unreadable : ImageLoadResult()
        data object OutOfMemory : ImageLoadResult()
    }

    fun loadBitmap(contentResolver: ContentResolver, uri: Uri): ImageLoadResult {
        val mimeType = try {
            contentResolver.getType(uri)
        } catch (_: SecurityException) {
            return ImageLoadResult.Unreadable
        } catch (_: IllegalArgumentException) {
            null
        }

        if (!OcrTextFormatter.isSupportedImageMimeType(mimeType)) {
            return ImageLoadResult.UnsupportedFormat
        }

        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }

        try {
            val boundsOpened = contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
                true
            } ?: return ImageLoadResult.Unreadable

            if (!boundsOpened || boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return ImageLoadResult.UnsupportedFormat
            }
        } catch (_: SecurityException) {
            return ImageLoadResult.Unreadable
        } catch (_: IOException) {
            return ImageLoadResult.Unreadable
        } catch (_: IllegalArgumentException) {
            return ImageLoadResult.Unreadable
        }

        val orientation = readExifOrientation(contentResolver, uri)

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = OcrTextFormatter.calculateInSampleSize(
                rawWidth = boundsOptions.outWidth,
                rawHeight = boundsOptions.outHeight,
                maxDimension = MAX_IMAGE_DIMENSION_PX
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = try {
            contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return ImageLoadResult.Unreadable
        } catch (_: OutOfMemoryError) {
            return ImageLoadResult.OutOfMemory
        } catch (_: SecurityException) {
            return ImageLoadResult.Unreadable
        } catch (_: IOException) {
            return ImageLoadResult.Unreadable
        } catch (_: IllegalArgumentException) {
            return ImageLoadResult.Unreadable
        }

        return try {
            val oriented = applyExifOrientation(decoded, orientation)
            val scaled = scaleDownIfNeeded(oriented, MAX_IMAGE_DIMENSION_PX)
            ImageLoadResult.Success(scaled)
        } catch (_: OutOfMemoryError) {
            ImageLoadResult.OutOfMemory
        }
    }

    private fun readExifOrientation(contentResolver: ContentResolver, uri: Uri): Int {
        return try {
            contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        } catch (_: SecurityException) {
            ExifInterface.ORIENTATION_NORMAL
        } catch (_: RuntimeException) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return source
        }

        val transformed = Bitmap.createBitmap(
            source,
            0,
            0,
            source.width,
            source.height,
            matrix,
            true
        )
        if (transformed !== source) {
            source.recycle()
        }
        return transformed
    }

    private fun scaleDownIfNeeded(source: Bitmap, maxDimension: Int): Bitmap {
        val largestSide = max(source.width, source.height)
        if (largestSide <= maxDimension) return source

        val scale = maxDimension.toFloat() / largestSide.toFloat()
        val targetWidth = max(1, (source.width * scale).roundToInt())
        val targetHeight = max(1, (source.height * scale).roundToInt())
        val scaled = Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
        if (scaled !== source) {
            source.recycle()
        }
        return scaled
    }
}
