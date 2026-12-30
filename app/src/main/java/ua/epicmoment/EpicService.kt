package ua.epicmoment

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast

/**
 * Грає уривок від початку до кінця. Викликається кнопкою в застосунку або віджетом,
 * другий виклик під час гри зупиняє музику.
 */
class EpicService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var endMs = 0

    private val tick = object : Runnable {
        override fun run() {
            val p = player ?: return
            val left = endMs - p.currentPosition
            if (left <= 0) {
                finish()
                return
            }
            if (left < FADE_MS) (left.toFloat() / FADE_MS).let { p.setVolume(it, it) }
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Після startForegroundService система вимагає startForeground навіть тоді, коли ми лише зупиняємо гру
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(1, notification())
        }
        if (player != null) finish() else play()
        return START_NOT_STICKY
    }

    private fun play() {
        val store = Store(this)
        if (!store.ready) {
            finish()
            return
        }
        val passage = store.passage
        endMs = passage.end
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener({ change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) finish()
            }, handler)
            .build()
        focus = request
        // Під час дзвінка система відмовляє, тоді мовчимо
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            finish()
            return
        }
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) toast(R.string.muted)

        val p = MediaPlayer()
        player = p
        setPlaying(true)
        try {
            p.setAudioAttributes(attributes)
            p.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            p.setDataSource(store.track.path)
            p.setOnPreparedListener { it.seekTo(passage.start.toLong(), MediaPlayer.SEEK_CLOSEST) }
            p.setOnSeekCompleteListener {
                it.start()
                handler.post(tick)
            }
            p.setOnCompletionListener { finish() }
            p.setOnErrorListener { _, _, _ ->
                fail()
                true
            }
            p.prepareAsync()
        } catch (e: Exception) {
            fail()
        }
    }

    private fun fail() {
        toast(R.string.play_failed)
        finish()
    }

    private fun finish() {
        release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun release() {
        handler.removeCallbacks(tick)
        player?.release()
        player = null
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
        if (playing) setPlaying(false)
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun setPlaying(value: Boolean) {
        playing = value
        onChange?.invoke()
        EpicWidget.refresh(this)
    }

    private fun toast(id: Int) = Toast.makeText(this, id, Toast.LENGTH_LONG).show()

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle(getString(R.string.channel_name))
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val CHANNEL = "epic"
        private const val TICK_MS = 20L
        private const val FADE_MS = 300

        /** Чи грає уривок зараз. Читати й міняти лише в головному потоці. */
        var playing = false
            private set

        /** Екран застосунку підписується, поки він відкритий. */
        var onChange: (() -> Unit)? = null

        fun intent(context: Context) = Intent(context, EpicService::class.java)
    }
}
