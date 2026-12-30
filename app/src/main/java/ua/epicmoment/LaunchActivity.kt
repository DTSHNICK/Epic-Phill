package ua.epicmoment

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast

/**
 * Невидимий крок для YouTube Music. Чужий застосунок можна відкрити лише з екрана, а не зі служби,
 * тож віджет і кнопка йдуть через нього.
 */
class LaunchActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val store = Store(this)
        val service = EpicService.intent(this)
        if (!EpicService.playing && !YouTubePlayer.songIsOpen(this, store)) {
            service.putExtra(EpicService.LAUNCHED_AT, SystemClock.elapsedRealtime())
            service.putExtra(EpicService.PREVIOUS_TITLE, YouTubeMusic.title(YouTubeMusic.session(this)))
            try {
                startActivity(YouTubeMusic.openSong(store.query))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.youtube_refused, Toast.LENGTH_LONG).show()
                finish()
                return
            }
        }
        startForegroundService(service)
        finish()
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, LaunchActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
