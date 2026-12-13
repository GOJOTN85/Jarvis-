package com.gojo.assistant.vision

import android.graphics.Bitmap
import android.graphics.Matrix
import java.io.ByteArrayOutputStream

/**
 * The single place the camera hands frames to the rest of the app. Frames live in
 * memory only, are replaced constantly, and are never written to disk unless the user
 * explicitly introduces a person.
 */
object VisionBus {

    @Volatile
    var faceCount: Int = 0
        private set

    @Volatile
    var watching: Boolean = false
        private set

    @Volatile
    private var frame: ByteArray? = null

    fun frame(): ByteArray? = frame

    fun publish(jpeg: ByteArray, faces: Int) {
        frame = jpeg
        faceCount = faces
    }

    fun setWatching(on: Boolean) {
        watching = on
        if (!on) {
            frame = null
            faceCount = 0
        }
    }

    fun clear() {
        frame = null
        faceCount = 0
    }

    /** 640px is plenty to describe a scene, and keeps the upload small. */
    fun downscale(source: Bitmap, maxSide: Int = 640): Bitmap {
        val largest = maxOf(source.width, source.height)
        if (largest <= maxSide) return source
        val ratio = maxSide.toFloat() / largest
        val scaled = Bitmap.createScaledBitmap(
            source,
            (source.width * ratio).toInt().coerceAtLeast(1),
            (source.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled != source) source.recycle()
        return scaled
    }

    fun encode(bitmap: Bitmap, quality: Int = 72): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return stream.toByteArray()
    }

    fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }
}
