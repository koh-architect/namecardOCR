package com.example.namecardocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.max

object ImageCorrectionUtils {

    fun decodeBitmap(context: Context, uri: Uri, maxDimension: Int = 2200): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOptions)
        }

        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

        val sampleSize = calculateInSampleSize(
            boundsOptions.outWidth,
            boundsOptions.outHeight,
            maxDimension
        )

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        return context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        }
    }

    fun applyPerspectiveCrop(bitmap: Bitmap, sourcePoints: FloatArray): Bitmap {
        val topWidth = distance(sourcePoints[0], sourcePoints[1], sourcePoints[2], sourcePoints[3])
        val bottomWidth = distance(sourcePoints[6], sourcePoints[7], sourcePoints[4], sourcePoints[5])
        val leftHeight = distance(sourcePoints[0], sourcePoints[1], sourcePoints[6], sourcePoints[7])
        val rightHeight = distance(sourcePoints[2], sourcePoints[3], sourcePoints[4], sourcePoints[5])

        val outputWidth = max(((topWidth + bottomWidth) / 2f).toInt(), 1)
        val outputHeight = max(((leftHeight + rightHeight) / 2f).toInt(), 1)

        val destinationPoints = floatArrayOf(
            0f, 0f,
            outputWidth.toFloat(), 0f,
            outputWidth.toFloat(), outputHeight.toFloat(),
            0f, outputHeight.toFloat()
        )

        val matrix = Matrix().apply {
            setPolyToPoly(sourcePoints, 0, destinationPoints, 0, 4)
        }

        val outputBitmap = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outputBitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, matrix, paint)
        return outputBitmap
    }

    fun saveCorrectedBitmap(context: Context, bitmap: Bitmap): Uri {
        val directory = File(context.getExternalFilesDir("Pictures"), "cards").also { it.mkdirs() }
        val outputFile = File(directory, "corrected_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outputFile).use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)
        }
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outputFile
        )
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sampleSize = 1
        var currentWidth = width
        var currentHeight = height
        while (currentWidth > maxDimension || currentHeight > maxDimension) {
            currentWidth /= 2
            currentHeight /= 2
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun distance(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        return hypot(x2 - x1, y2 - y1)
    }
}
