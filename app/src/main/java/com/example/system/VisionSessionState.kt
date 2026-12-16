package com.example.system

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object VisionSessionState {
    private val _isRunning = MutableStateFlow(false)
    val isRunning = _isRunning.asStateFlow()

    private val _recognizedText = MutableStateFlow("")
    val recognizedText = _recognizedText.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused = _isPaused.asStateFlow()

    private val _status = MutableStateFlow("Screen understanding is off.")
    val status = _status.asStateFlow()

    fun started(paused: Boolean = false) {
        _isRunning.value = true
        _isPaused.value = paused
        _status.value = if (paused) {
            "Vision is ready. Switch to another app to read its screen."
        } else {
            "Screen understanding is active. OCR runs on this device."
        }
        _recognizedText.value = ""
    }

    fun paused() {
        _isPaused.value = true
        _recognizedText.value = ""
        _status.value = "Paused while Rembrandt is open. Switch to another app to read its screen."
    }

    fun resumed() {
        _isPaused.value = false
        _recognizedText.value = ""
        _status.value = "Reading the other app's screen on this device."
    }

    fun updateText(text: String) {
        if (text.isNotBlank()) _recognizedText.value = text.take(6000)
    }

    fun clearText() {
        _recognizedText.value = ""
    }

    fun failed(message: String) {
        _isRunning.value = false
        _isPaused.value = false
        _status.value = message
    }

    fun warning(message: String) {
        _status.value = message
    }

    fun stopped() {
        _isRunning.value = false
        _isPaused.value = false
        _recognizedText.value = ""
        _status.value = "Screen understanding is off."
    }
}
