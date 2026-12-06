package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as PlatformPlaybackState
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MediaNotificationState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String = "Lector TTS de Voces",
    val subtitle: String = "Listo para leer",
    val chunkIndex: Int = 0,
    val totalChunks: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f
)

/**
 * Process-local bridge connecting Reader playback controls in MultiTtsViewModel
 * with MediaPlaybackService & Android MediaSession lock-screen / notification actions.
 */
object PlaybackNotificationBridge {
    private val _state = MutableStateFlow(MediaNotificationState())
    val state: StateFlow<MediaNotificationState> = _state.asStateFlow()

    @Volatile
    private var onPlayPauseCallback: (() -> Unit)? = null

    @Volatile
    private var onPreviousCallback: (() -> Unit)? = null

    @Volatile
    private var onNextCallback: (() -> Unit)? = null

    @Volatile
    private var onStopCallback: (() -> Unit)? = null

    fun registerCallbacks(
        onPlayPause: () -> Unit,
        onPrevious: () -> Unit,
        onNext: () -> Unit,
        onStop: () -> Unit
    ) {
        onPlayPauseCallback = onPlayPause
        onPreviousCallback = onPrevious
        onNextCallback = onNext
        onStopCallback = onStop
    }

    fun clearCallbacks() {
        onPlayPauseCallback = null
        onPreviousCallback = null
        onNextCallback = null
        onStopCallback = null
    }

    fun updateState(newState: MediaNotificationState) {
        _state.value = newState
    }

    internal fun dispatchPlayPause() {
        onPlayPauseCallback?.invoke()
    }

    internal fun dispatchPrevious() {
        onPreviousCallback?.invoke()
    }

    internal fun dispatchNext() {
        onNextCallback?.invoke()
    }

    internal fun dispatchStop() {
        onStopCallback?.invoke()
    }
}

class MediaPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateCollectorJob: Job? = null
    private var mediaSession: MediaSession? = null
    private var isForegroundStarted = false

    private var lastVisualSignature: String? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initMediaSession()
        stateCollectorJob = serviceScope.launch {
            PlaybackNotificationBridge.state.collect { snapshot ->
                if (snapshot.isActive) {
                    updateMediaSession(snapshot)
                    val sig = "${snapshot.isPlaying}|${snapshot.title}|${snapshot.subtitle}|${snapshot.chunkIndex}"
                    if (isForegroundStarted && sig != lastVisualSignature) {
                        lastVisualSignature = sig
                        val nm = getSystemService(NotificationManager::class.java)
                        nm.notify(NOTIFICATION_ID, buildMediaNotification(snapshot))
                    }
                } else {
                    lastVisualSignature = null
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> PlaybackNotificationBridge.dispatchPlayPause()
            ACTION_PREV -> PlaybackNotificationBridge.dispatchPrevious()
            ACTION_NEXT -> PlaybackNotificationBridge.dispatchNext()
            ACTION_STOP -> {
                ensureForegroundThenStop()
                PlaybackNotificationBridge.dispatchStop()
                return START_NOT_STICKY
            }
        }

        val current = PlaybackNotificationBridge.state.value
        if (!current.isActive) {
            ensureForegroundThenStop()
            return START_NOT_STICKY
        }

        updateMediaSession(current)
        val notification = buildMediaNotification(current)
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
        isForegroundStarted = true
        return START_STICKY
    }

    private fun ensureForegroundThenStop() {
        if (!isForegroundStarted) {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildMediaNotification(PlaybackNotificationBridge.state.value),
                fgType
            )
            isForegroundStarted = true
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        isForegroundStarted = false
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!PlaybackNotificationBridge.state.value.isPlaying) {
            PlaybackNotificationBridge.dispatchStop()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateCollectorJob?.cancel()
        mediaSession?.apply {
            isActive = false
            release()
        }
        mediaSession = null
        serviceScope.cancel()
        isForegroundStarted = false
        super.onDestroy()
    }

    private fun initMediaSession() {
        val session = MediaSession(this, "LectorTtsMediaSession")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() {
                if (!PlaybackNotificationBridge.state.value.isPlaying) {
                    PlaybackNotificationBridge.dispatchPlayPause()
                }
            }

            override fun onPause() {
                if (PlaybackNotificationBridge.state.value.isPlaying) {
                    PlaybackNotificationBridge.dispatchPlayPause()
                }
            }

            override fun onSkipToNext() {
                PlaybackNotificationBridge.dispatchNext()
            }

            override fun onSkipToPrevious() {
                PlaybackNotificationBridge.dispatchPrevious()
            }

            override fun onStop() {
                PlaybackNotificationBridge.dispatchStop()
            }
        })
        session.isActive = true
        mediaSession = session
    }

    private fun updateMediaSession(snapshot: MediaNotificationState) {
        val session = mediaSession ?: return
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, snapshot.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, snapshot.subtitle)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, snapshot.durationMs)
            .build()
        session.setMetadata(metadata)

        val stateCode = when {
            !snapshot.isActive -> PlatformPlaybackState.STATE_STOPPED
            snapshot.isPlaying -> PlatformPlaybackState.STATE_PLAYING
            else -> PlatformPlaybackState.STATE_PAUSED
        }
        val actions = PlatformPlaybackState.ACTION_PLAY or
            PlatformPlaybackState.ACTION_PAUSE or
            PlatformPlaybackState.ACTION_PLAY_PAUSE or
            PlatformPlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlatformPlaybackState.ACTION_SKIP_TO_NEXT or
            PlatformPlaybackState.ACTION_STOP

        val playbackState = PlatformPlaybackState.Builder()
            .setActions(actions)
            .setState(stateCode, snapshot.positionMs, if (snapshot.isPlaying) snapshot.playbackSpeed else 0f)
            .build()
        session.setPlaybackState(playbackState)
    }

    private fun buildMediaNotification(snapshot: MediaNotificationState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_media_prev),
            "Anterior",
            servicePendingIntent(ACTION_PREV, REQ_PREV)
        ).build()

        val playPauseAction = Notification.Action.Builder(
            Icon.createWithResource(
                this,
                if (snapshot.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
            ),
            if (snapshot.isPlaying) "Pausar" else "Reproducir",
            servicePendingIntent(ACTION_PLAY_PAUSE, REQ_PLAY_PAUSE)
        ).build()

        val nextAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_media_next),
            "Siguiente",
            servicePendingIntent(ACTION_NEXT, REQ_NEXT)
        ).build()

        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_media_stop),
            "Detener",
            servicePendingIntent(ACTION_STOP, REQ_STOP)
        ).build()

        val style = Notification.MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        mediaSession?.sessionToken?.let { style.setMediaSession(it) }

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_audio)
            .setContentTitle(snapshot.title)
            .setContentText(snapshot.subtitle)
            .setContentIntent(contentIntent)
            .setOngoing(snapshot.isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(prevAction)
            .addAction(playPauseAction)
            .addAction(nextAction)
            .addAction(stopAction)
            .setStyle(style)
            .build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, MediaPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Reproducción de Lectura TTS",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controles multimedia para pausar, reproducir y navegar párrafos en segundo plano"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "lector_tts_playback"
        private const val NOTIFICATION_ID = 4101

        private const val ACTION_PLAY_PAUSE = "com.example.action.PLAY_PAUSE"
        private const val ACTION_PREV = "com.example.action.PREV"
        private const val ACTION_NEXT = "com.example.action.NEXT"
        private const val ACTION_STOP = "com.example.action.STOP"

        private const val REQ_OPEN_APP = 100
        private const val REQ_PREV = 101
        private const val REQ_PLAY_PAUSE = 102
        private const val REQ_NEXT = 103
        private const val REQ_STOP = 104

        fun startOrUpdate(context: Context) {
            val intent = Intent(context, MediaPlaybackService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, MediaPlaybackService::class.java))
            }
        }
    }
}
