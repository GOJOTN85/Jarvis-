package com.gojo.assistant.screen

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.gojo.assistant.core.GojoSettings

/**
 * On-device OCR with ML Kit. The bitmap never leaves the phone: OCR runs locally,
 * and only the extracted text may later be sent to the AI if the user asks for a
 * summary with cloud enabled.
 */
class ScreenUnderstanding(
    private val context: Context,
    private val settings: GojoSettings,
) {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun recognize(bitmap: Bitmap, onDone: (String) -> Unit) {
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { onDone(it.text.trim()) }
            .addOnFailureListener { onDone("") }
    }
}
