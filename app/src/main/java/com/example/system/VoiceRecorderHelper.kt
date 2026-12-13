package com.example.system

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.util.UUID

class VoiceRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L

    fun startRecording(): File {
        stopRecording()
        val file = File(MediaStorageHelper.voiceDir(context), "voice_${UUID.randomUUID()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(96_000)
            setAudioSamplingRate(44_100)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        outputFile = file
        startTimeMs = System.currentTimeMillis()
        return file
    }

    fun maxAmplitudeNormalized(): Float {
        val raw = try {
            recorder?.maxAmplitude ?: 0
        } catch (_: Exception) {
            0
        }
        return (raw / 32767f).coerceIn(0.05f, 1f)
    }

    fun stopRecording(): Pair<String, Int>? {
        val file = outputFile
        val durationSec = ((System.currentTimeMillis() - startTimeMs) / 1000L)
            .toInt()
            .coerceAtLeast(1)
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        outputFile = null
        return if (file != null && file.exists() && file.length() > 0L) {
            file.absolutePath to durationSec
        } else {
            null
        }
    }

    fun cancelRecording() {
        val file = outputFile
        stopRecording()
        file?.delete()
    }
}

class AudioPlayerHelper {
    private var player: MediaPlayer? = null
    var activePath: String? = null
        private set

    fun playOrPause(path: String, onCompletion: () -> Unit): Boolean {
        if (activePath == path && player?.isPlaying == true) {
            stop()
            return false
        }
        stop()
        return try {
            val mp = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                setOnCompletionListener {
                    stop()
                    onCompletion()
                }
                start()
            }
            player = mp
            activePath = path
            true
        } catch (_: Exception) {
            stop()
            false
        }
    }

    fun stop() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        activePath = null
    }
}
