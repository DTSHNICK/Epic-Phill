package ua.epicmoment

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast

/**
 * Тримає гру уривка живою, коли застосунок закрито. Викликається кнопкою або віджетом,
 * другий виклик під час гри зупиняє музику.
 */
class EpicService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: FilePlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Після startForegroundService система вимагає startForeground навіть тоді, коли ми лише зупиняємо гру
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(1, notification())
        }
        val store = Store(this)
        if (player != null || !store.ready) finish() else play(store)
        return START_NOT_STICKY
    }

    private fun play(store: Store) {
        val audio = getSystemService(AudioManager::class.java)
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) toast(R.string.muted)
        val done = { problem: Int? ->
            if (problem != null) toast(problem)
            finish()
        }
        val fresh = FilePlayer(this, handler, store.track, store.passage, done)
        player = fresh
        setPlaying(true)
        fresh.start()
    }

    private fun finish() {
        release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun release() {
        player?.stop()
        player = null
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

        /** Чи грає уривок зараз. Читати й міняти лише в головному потоці. */
        var playing = false
            private set

        /** Екран застосунку підписується, поки він відкритий. */
        var onChange: (() -> Unit)? = null

        fun intent(context: Context) = Intent(context, EpicService::class.java)
    }
}
