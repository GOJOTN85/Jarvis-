package com.gojo.assistant.screen

/** Latest OCR result from an explicit, user-started screen share. */
object ScreenTextBus {
    @Volatile
    var lastText: String = ""
        private set

    @Volatile
    var capturing: Boolean = false
        private set

    fun publish(text: String) {
        lastText = text
    }

    fun markCapturing(on: Boolean) {
        capturing = on
        if (!on) lastText = lastText
    }

    fun clear() {
        lastText = ""
    }
}
