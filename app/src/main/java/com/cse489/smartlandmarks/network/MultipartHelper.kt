package com.cse489.smartlandmarks.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

object MultipartHelper {

    fun buildCreateLandmarkBody(
        context: Context,
        title: String,
        lat: Double,
        lon: Double,
        imageUri: Uri
    ): MultipartBody {
        val tempFile = File(context.cacheDir, "landmark_${System.currentTimeMillis()}.jpg")

        val originalBitmap = context.contentResolver.openInputStream(imageUri)?.use { input ->
            BitmapFactory.decodeStream(input)
        } ?: throw IllegalArgumentException("Unable to read selected image")

        val maxDimension = 480
        val bitmapToSave = if (originalBitmap.width > maxDimension || originalBitmap.height > maxDimension) {
            val scale = minOf(
                maxDimension.toFloat() / originalBitmap.width,
                maxDimension.toFloat() / originalBitmap.height
            )
            val targetW = (originalBitmap.width * scale).toInt()
            val targetH = (originalBitmap.height * scale).toInt()
            Bitmap.createScaledBitmap(originalBitmap, targetW, targetH, true).also {
                if (it != originalBitmap) originalBitmap.recycle()
            }
        } else {
            originalBitmap
        }

        tempFile.outputStream().use { out ->
            bitmapToSave.compress(Bitmap.CompressFormat.JPEG, 70, out)
        }
        bitmapToSave.recycle()

        val imageRequestBody = tempFile.asRequestBody("image/jpeg".toMediaType())

        return MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("title", title)
            .addFormDataPart("lat", lat.toString())
            .addFormDataPart("lon", lon.toString())
            .addFormDataPart("image", "landmark.jpg", imageRequestBody)
            .build()
    }
}