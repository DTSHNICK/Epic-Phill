package ua.epicmoment.fake

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.SearchManager
import android.app.Service
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log

/** Приймає пошук пісні так само, як справжній застосунок, і передає його плеєру. */
class FakeActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        onNewIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Log.i("FakeMusic", "search ${intent.getStringExtra(SearchManager.QUERY)}")
        startForegroundService(Intent(this, FakePlayer::class.java))
    }
}

/** Медіасеанс без звуку: три секунди реклами, потім пісня з початку. */
class FakePlayer : Service() {
    private lateinit var session: MediaSession
    private var base = 0L
    private var since = 0L
    private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "fake").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = move(position(), true)
                override fun onPause() {
                    Log.i("FakeMusic", "pause ${position()}")
                    move(position(), false)
                }

                override fun onSeekTo(pos: Long) {
                    Log.i("FakeMusic", "seek $pos")
                    move(pos, running)
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("fake", "fake", NotificationManager.IMPORTANCE_LOW))
        startForeground(
            1, Notification.Builder(this, "fake").setSmallIcon(android.R.drawable.ic_media_play).build()
        )
        show("Реклама", 15_000)
        move(0, true)
        Handler(Looper.getMainLooper()).postDelayed({
            show("In the Air Tonight (2015 Remastered)", 336_000)
            move(0, true)
        }, 3_000)
        return START_NOT_STICKY
    }

    private fun show(title: String, duration: Long) = session.setMetadata(
        MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
            .build()
    )

    private fun position() = if (running) base + SystemClock.elapsedRealtime() - since else base

    private fun move(to: Long, play: Boolean) {
        base = to
        since = SystemClock.elapsedRealtime()
        running = play
        val state = if (play) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SEEK_TO)
                .setState(state, to, 1f)
                .build()
        )
    }
}
