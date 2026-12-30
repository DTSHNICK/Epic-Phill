package ua.epicmoment

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Handler
import android.os.SystemClock

/**
 * Керує застосунком YouTube Music: чекає, поки він заграє потрібну пісню, перемотує на початок
 * уривка і ставить на паузу в кінці. Якщо пісня там уже відкрита, обходиться без очікування.
 */
class YouTubePlayer(
    private val context: Context,
    private val handler: Handler,
    private val store: Store,
    /** Що грало до того, як ми відкрили пісню; null, якщо відкривати не довелося. */
    private val launch: Launch?,
    private val done: (Int?) -> Unit,
) : EpicPlayer {
    class Launch(val at: Long, val previousTitle: String?)

    private val passage = store.passage
    private val began = SystemClock.elapsedRealtime()
    private var session: MediaController? = null
    private var soughtAt = 0L
    private var reached = false
    private var stopped = false

    private val tick = object : Runnable {
        override fun run() {
            if (stopped) return
            step()
            if (!stopped) handler.postDelayed(this, TICK_MS)
        }
    }

    override fun start() {
        handler.post(tick)
    }

    override fun stop() {
        stopped = true
        handler.removeCallbacks(tick)
        // Пауза, лише якщо гру запустили ми, навіть коли до уривка ще не дійшло
        val started = session ?: if (launch != null) YouTubeMusic.session(context) else null
        started?.transportControls?.pause()
        session = null
    }

    private fun step() {
        val now = SystemClock.elapsedRealtime()
        if (soughtAt == 0L) {
            val found = YouTubeMusic.session(context)
            if (found != null && isOurSong(found)) {
                session = found
                store.known = YouTubeMusic.title(found)
                seek(found)
            } else if (now - began > WAIT_MS) {
                done(R.string.youtube_timeout)
            }
            return
        }

        val current = session ?: return
        val state = current.playbackState
        val position = position(state, now)
        when {
            state == null || state.state == PlaybackState.STATE_NONE || state.state == PlaybackState.STATE_ERROR ->
                if (now - soughtAt > SETTLE_MS) done(R.string.play_failed)
            reached && position >= passage.end -> done(null)
            // Людина сама поставила на паузу або перемотала деінде
            reached && state.state == PlaybackState.STATE_PAUSED -> done(null)
            reached && position < passage.start - SLACK_MS -> done(null)
            reached -> Unit
            position in passage.start - SLACK_MS..passage.end && state.state == PlaybackState.STATE_PLAYING ->
                reached = true
            now - began > WAIT_MS -> done(R.string.youtube_timeout)
            now - soughtAt > SETTLE_MS && state.state != PlaybackState.STATE_BUFFERING -> seek(current)
        }
    }

    private fun seek(target: MediaController) {
        soughtAt = SystemClock.elapsedRealtime()
        target.transportControls.seekTo(passage.start.toLong())
        target.transportControls.play()
    }

    /** Реклама коротша за місце уривка, тож її сюди не беремо. */
    private fun isOurSong(candidate: MediaController): Boolean {
        val title = YouTubeMusic.title(candidate) ?: return false
        val duration = candidate.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
        if (duration in 1 until passage.start + Passage.MIN) return false
        val state = candidate.playbackState ?: return false
        if (launch == null) return true
        if (state.state != PlaybackState.STATE_PLAYING || state.lastPositionUpdateTime < launch.at) return false
        // Поки YouTube Music перемикається, він ще показує попередню пісню
        return title != launch.previousTitle || title == store.known || Song.matches(title, store.query) ||
            position(state, SystemClock.elapsedRealtime()) < FRESH_MS
    }

    private fun position(state: PlaybackState?, now: Long): Int {
        if (state == null) return 0
        val moved = if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0) {
            ((now - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
        } else 0
        return (state.position + moved).toInt()
    }

    companion object {
        private const val TICK_MS = 50L
        private const val WAIT_MS = 45_000L
        private const val SETTLE_MS = 2_500L
        private const val SLACK_MS = 1_500
        private const val FRESH_MS = 10_000

        /** Чи потрібна пісня вже відкрита в YouTube Music, тобто досить перемотати. */
        fun songIsOpen(context: Context, store: Store): Boolean {
            val session = YouTubeMusic.session(context) ?: return false
            val alive = when (session.playbackState?.state) {
                PlaybackState.STATE_PLAYING, PlaybackState.STATE_PAUSED, PlaybackState.STATE_BUFFERING -> true
                else -> false
            }
            val title = YouTubeMusic.title(session)
            return alive && title != null && (title == store.known || Song.matches(title, store.query))
        }
    }
}
