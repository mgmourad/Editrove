// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.ui.home

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import news.openwire.EditroveActivity
import news.openwire.OpenWireApp
import news.openwire.R
import news.openwire.i18n.tr

/**
 * Keeps a story read aloud from Audio News going with the screen off or the app in the
 * background, like the briefing: a media session (lock screen, notification shade,
 * headset buttons) with the story's headline, play / pause and stop.
 */
class StoryAudioService : Service() {

    private val narrator get() = (application as OpenWireApp).container.storyNarrator
    private lateinit var session: MediaSession
    private var wake: PowerManager.WakeLock? = null
    private var foreground = false
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    private var stopping: kotlinx.coroutines.Job? = null
    private val art: Bitmap? by lazy { BitmapFactory.decodeResource(resources, R.drawable.briefing_art) }

    private val noisy = object : BroadcastReceiver() {
        // Headphones unplugged: pause rather than carry on through the speaker.
        override fun onReceive(context: Context, intent: Intent) { if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) narrator.pause() }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, tr(R.string.page_audio), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        session = MediaSession(this, "EditroveStory").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = narrator.resume()
                override fun onPause() = narrator.pause()
                override fun onStop() = narrator.stop()
            })
            setSessionActivity(openApp())
            isActive = true
        }
        narrator.onChange = { update() }
        registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), RECEIVER_NOT_EXPORTED)
        goForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        when (intent?.action) {
            ACTION_TOGGLE -> narrator.current?.let { narrator.toggle(it) }
            ACTION_STOP -> narrator.stop()
        }
        update()
        return START_NOT_STICKY
    }

    private fun goForeground() {
        runCatching {
            val n = notification()
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(ID, n)
            foreground = true
        }
    }

    private fun update() {
        val n = narrator
        if (!n.active) {
            // A new story starts with a stop of the old one: wait a moment before going away.
            if (stopping?.isActive == true) return
            stopping = scope.launch {
                kotlinx.coroutines.delay(600)
                if (narrator.active) return@launch
                releaseWake()
                stopForeground(STOP_FOREGROUND_REMOVE)
                foreground = false
                session.isActive = false
                stopSelf()
            }
            return
        }
        stopping?.cancel()
        val a = n.current ?: return
        session.isActive = true
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, a.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Editrove · " + (a.source ?: a.domain).orEmpty())
                .putString(MediaMetadata.METADATA_KEY_ALBUM, tr(R.string.page_audio))
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
                .putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, art)
                .build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP)
                .setState(if (n.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build(),
        )
        val note = notification()
        if (n.playing) {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(ID, note)
            foreground = true
            acquireWake()
        } else {
            // Paused: the controls stay, but can be swiped away.
            if (foreground) { stopForeground(STOP_FOREGROUND_DETACH); foreground = false }
            getSystemService(NotificationManager::class.java)?.notify(ID, note)
            releaseWake()
        }
    }

    private fun notification(): Notification {
        val n = narrator
        val a = n.current
        fun action(icon: Int, label: String, act: String) = Notification.Action.Builder(Icon.createWithResource(this, icon), label, service(act)).build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(news.openwire.notifications.R.drawable.ic_stat_openwire)
            .setLargeIcon(art)
            .setContentTitle(a?.title ?: tr(R.string.page_audio))
            .setContentText("${tr(R.string.audio_now_reading)} · ${(a?.source ?: a?.domain).orEmpty()} · ${(n.progress * 100).toInt()}%")
            .setSubText(tr(R.string.page_audio))
            .setContentIntent(openApp())
            .setDeleteIntent(service(ACTION_STOP))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(n.playing)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(
                if (n.playing) action(android.R.drawable.ic_media_pause, tr(R.string.cd_pause_briefing), ACTION_TOGGLE)
                else action(android.R.drawable.ic_media_play, tr(R.string.briefing_play), ACTION_TOGGLE),
            )
            .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, tr(R.string.audio_stop), ACTION_STOP))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1))
            .build()
    }

    private fun service(action: String): PendingIntent =
        PendingIntent.getService(this, action.hashCode(), Intent(this, StoryAudioService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun openApp(): PendingIntent =
        PendingIntent.getActivity(
            this, 8, Intent(this, EditroveActivity::class.java).putExtra(EditroveActivity.EXTRA_TAB, NavTab.AUDIO.name).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Keeps the CPU awake to read on while the screen is off. */
    private fun acquireWake() {
        if (wake?.isHeld == true) return
        wake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Editrove:story")?.apply { acquire(60 * 60 * 1000L) }
    }

    private fun releaseWake() {
        wake?.takeIf { it.isHeld }?.release()
        wake = null
    }

    override fun onDestroy() {
        scope.cancel()
        running = false
        narrator.onChange = null
        runCatching { unregisterReceiver(noisy) }
        releaseWake()
        session.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "story_audio"
        private const val ID = 4202
        private const val ACTION_TOGGLE = "news.editrove.story.TOGGLE"
        private const val ACTION_STOP = "news.editrove.story.STOP"

        @Volatile private var running = false

        /** Starts the service if it isn't running (it then follows the narrator on its own). */
        fun start(context: Context) {
            if (running) return
            runCatching { context.startForegroundService(Intent(context, StoryAudioService::class.java)) }
        }
    }
}
