package com.example.engine

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class AudioRecorderManager(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var currentRecordingFile: File? = null

    fun startRecording(outputFile: File): Boolean {
        stopRecording()
        return runCatching {
            outputFile.parentFile?.mkdirs()
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(128_000)
            mr.setAudioSamplingRate(44_100)
            mr.setOutputFile(outputFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            currentRecordingFile = outputFile
            true
        }.getOrDefault(false)
    }

    fun getCurrentAmplitudeNormalized(): Float {
        return runCatching {
            val amp = recorder?.maxAmplitude ?: 0
            (amp / 32767f).coerceIn(0f, 1f)
        }.getOrDefault(0f)
    }

    fun stopRecording(): File? {
        val file = currentRecordingFile
        runCatching {
            recorder?.stop()
        }
        runCatching {
            recorder?.release()
        }
        recorder = null
        currentRecordingFile = null
        return if (file != null && file.exists() && file.length() > 0L) file else null
    }

    private var paused: Boolean = false

    fun startVoiceNoteRecording(outputFile: File): Boolean {
        stopRecording()
        return runCatching {
            outputFile.parentFile?.mkdirs()
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(32_000)
            mr.setAudioSamplingRate(22_050)
            mr.setOutputFile(outputFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            currentRecordingFile = outputFile
            true
        }.getOrDefault(false)
    }

    fun playAudio(file: File, onCompletion: () -> Unit = {}) {
        stopPlayback()
        if (!file.exists()) {
            onCompletion()
            return
        }
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    stopPlayback()
                    onCompletion()
                }
                start()
            }
            player = mp
            paused = false
        }.onFailure {
            onCompletion()
        }
    }

    fun pausePlayback(): Boolean {
        return runCatching {
            val mp = player ?: return false
            if (mp.isPlaying) {
                mp.pause()
                paused = true
                true
            } else false
        }.getOrDefault(false)
    }

    fun resumePlayback(): Boolean {
        return runCatching {
            val mp = player ?: return false
            if (paused) {
                mp.start()
                paused = false
                true
            } else false
        }.getOrDefault(false)
    }

    fun isPlaying(): Boolean = runCatching { player?.isPlaying == true }.getOrDefault(false)

    fun isPaused(): Boolean = paused && player != null

    fun getPlaybackPositionMs(): Long = runCatching { player?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)

    fun stopPlayback() {
        paused = false
        runCatching {
            if (player?.isPlaying == true) {
                player?.stop()
            }
            player?.release()
        }
        player = null
    }

    fun getAudioDurationMs(file: File): Long {
        if (!file.exists()) return 0L
        val mp = MediaPlayer()
        return try {
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            mp.duration.toLong().coerceAtLeast(0L)
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { mp.release() }
        }
    }
}
