package com.example.system

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object VisionSessionState {
    private val _isRunning = MutableStateFlow(false)
    val isRunning = _isRunning.asStateFlow()

    private val _recognizedText = MutableStateFlow("")
    val recognizedText = _recognizedText.asStateFlow()

    private val _status = MutableStateFlow("Screen understanding is off.")
    val status = _status.asStateFlow()

    fun started() {
        _isRunning.value = true
        _status.value = "Screen understanding is active. OCR runs on this device."
        _recognizedText.value = ""
    }

    fun updateText(text: String) {
        if (text.isNotBlank()) _recognizedText.value = text.take(6000)
    }

    fun clearText() {
        _recognizedText.value = ""
    }

    fun failed(message: String) {
        _isRunning.value = false
        _status.value = message
    }

    fun warning(message: String) {
        _status.value = message
    }

    fun stopped() {
        _isRunning.value = false
        _status.value = "Screen understanding is off."
    }
}
