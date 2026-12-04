package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AudioPlayerController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var currentSpeed: Float = 1.0f
    private var currentVolume: Float = 0.85f

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0)
    val currentPositionMs: StateFlow<Int> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(100)
    val durationMs: StateFlow<Int> = _durationMs.asStateFlow()

    fun setVolume(volume: Float, muted: Boolean) {
        currentVolume = if (muted) 0f else volume.coerceIn(0f, 1f)
        try {
            mediaPlayer?.setVolume(currentVolume, currentVolume)
        } catch (_: Exception) {}
    }

    fun setSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.5f, 3.0f)
        val mp = mediaPlayer ?: return
        try {
            if (mp.isPlaying) {
                mp.playbackParams = PlaybackParams().setSpeed(currentSpeed)
            }
        } catch (_: Exception) {}
    }

    fun playFile(
        filePath: String,
        speed: Float = currentSpeed,
        volume: Float = currentVolume,
        onCompletion: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        stopInternal(resetPosition = true)
        currentSpeed = speed.coerceIn(0.5f, 3.0f)
        currentVolume = volume.coerceIn(0f, 1f)

        val mp = MediaPlayer()
        mediaPlayer = mp
        try {
            mp.setWakeMode(context.applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            mp.setDataSource(filePath)
            mp.setVolume(currentVolume, currentVolume)
            mp.setOnPreparedListener { player ->
                try {
                    _durationMs.value = player.duration.coerceAtLeast(100)
                    player.start()
                    if (currentSpeed != 1.0f) {
                        runCatching {
                            player.playbackParams = PlaybackParams().setSpeed(currentSpeed)
                        }
                    }
                    _isPlaying.value = true
                    startProgressTracking()
                } catch (e: Exception) {
                    _isPlaying.value = false
                    onError("Error iniciando reproducción: ${e.message}")
                }
            }
            mp.setOnCompletionListener {
                stopProgressTracking()
                _isPlaying.value = false
                _currentPositionMs.value = _durationMs.value
                onCompletion()
            }
            mp.setOnErrorListener { _, what, extra ->
                stopProgressTracking()
                _isPlaying.value = false
                onError("Error de reproducción ($what/$extra)")
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            stopInternal(resetPosition = true)
            onError("No se pudo abrir el audio: ${e.message}")
        }
    }

    fun pause() {
        val mp = mediaPlayer ?: return
        try {
            if (mp.isPlaying) {
                mp.pause()
            }
        } catch (_: Exception) {}
        _isPlaying.value = false
        stopProgressTracking()
    }

    fun resume(onError: () -> Unit = {}) {
        val mp = mediaPlayer
        if (mp == null) {
            onError()
            return
        }
        try {
            mp.start()
            if (currentSpeed != 1.0f) {
                runCatching {
                    mp.playbackParams = PlaybackParams().setSpeed(currentSpeed)
                }
            }
            _isPlaying.value = true
            startProgressTracking()
        } catch (_: Exception) {
            _isPlaying.value = false
            onError()
        }
    }

    fun stop() {
        stopInternal(resetPosition = true)
    }

    private fun stopInternal(resetPosition: Boolean) {
        stopProgressTracking()
        mediaPlayer?.let { mp ->
            runCatching {
                mp.setOnPreparedListener(null)
                mp.setOnCompletionListener(null)
                mp.setOnErrorListener(null)
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
        mediaPlayer = null
        _isPlaying.value = false
        if (resetPosition) {
            _currentPositionMs.value = 0
            _durationMs.value = 100
        }
    }

    private fun startProgressTracking() {
        stopProgressTracking()
        progressJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null) {
                    runCatching {
                        if (mp.isPlaying) {
                            _currentPositionMs.value = mp.currentPosition
                            _durationMs.value = mp.duration.coerceAtLeast(100)
                        }
                    }
                }
                delay(120L)
            }
        }
    }

    private fun stopProgressTracking() {
        progressJob?.cancel()
        progressJob = null
    }

    fun release() {
        stopInternal(resetPosition = true)
    }
}
