package com.example.data.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File
import java.util.UUID

private const val TAG = "AudioRecorderHelper"

class AudioRecorderHelper(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null

    fun startRecording(): File? {
        cancelRecording()
        return runCatching {
            val dir = File(context.filesDir, "custom_voices").apply { mkdirs() }
            val outFile = File(dir, "rec_${UUID.randomUUID().toString().take(8)}.m4a")
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44_100)
                setAudioEncodingBitRate(128_000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            activeFile = outFile
            outFile
        }.onFailure { e ->
            Log.e(TAG, "Failed to start audio recording", e)
            cancelRecording()
        }.getOrNull()
    }

    fun stopRecording(): File? {
        val currentRecorder = recorder
        val currentFile = activeFile
        recorder = null
        activeFile = null

        if (currentRecorder == null || currentFile == null) return null
        return runCatching {
            currentRecorder.stop()
            currentRecorder.release()
            if (currentFile.exists() && currentFile.length() > 512L) {
                currentFile
            } else {
                currentFile.delete()
                null
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed stopping audio recorder", e)
            runCatching { currentRecorder.release() }
            runCatching { currentFile.delete() }
        }.getOrNull()
    }

    fun cancelRecording() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        activeFile?.let { runCatching { it.delete() } }
        activeFile = null
    }
}
