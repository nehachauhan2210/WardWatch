package com.ward.watch.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

object ImageStampingUtils {

    private const val MAX_SIDE_PIXELS = 2560

    /** Draws [lines] into the pixels of [source] and saves the result as [output]. */
    fun stampImage(source: File, output: File, lines: List<String>) {
        val photo = loadUpright(source)
        val canvas = Canvas(photo)

        // Sizes follow the photo, so the stamp is readable at any resolution.
        val shortSide = minOf(photo.width, photo.height)
        val padding = shortSide / 40f
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = shortSide / 28f
        }
        val widestLine = lines.maxOf { textPaint.measureText(it) }
        val availableWidth = photo.width - 2 * padding
        if (widestLine > availableWidth) textPaint.textSize *= availableWidth / widestLine

        val lineHeight = textPaint.textSize * 1.35f
        val boxTop = photo.height - lines.size * lineHeight - 2 * padding
        val boxPaint = Paint().apply { color = Color.argb(160, 0, 0, 0) }
        canvas.drawRect(0f, boxTop, photo.width.toFloat(), photo.height.toFloat(), boxPaint)
        lines.forEachIndexed { i, line ->
            canvas.drawText(line, padding, boxTop + padding + lineHeight * i + textPaint.textSize, textPaint)
        }

        FileOutputStream(output).use { photo.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    /**
     * Cameras often save the photo sideways plus an EXIF "rotate me" flag. BitmapFactory
     * ignores that flag, so the photo has to be turned upright before drawing on it.
     */
    private fun loadUpright(file: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > MAX_SIDE_PIXELS) sampleSize *= 2

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inMutable = true
        }
        val bitmap = BitmapFactory.decodeFile(file.path, options)
            ?: throw IOException("The photo could not be read")

        val orientation = ExifInterface(file.path)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true
        )
        return if (rotated.isMutable) rotated else rotated.copy(Bitmap.Config.ARGB_8888, true)
    }
}
