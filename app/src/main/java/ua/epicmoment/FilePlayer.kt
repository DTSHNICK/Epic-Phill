package ua.epicmoment

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.PowerManager
import java.io.File

/** Грає уривок. Коли він скінчився сам або не вдався, викликає done: null або рядок із причиною. */
class FilePlayer(
    private val context: Context,
    private val handler: Handler,
    private val track: File,
    private val passage: Passage,
    private val done: (Int?) -> Unit,
) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null

    private val tick = object : Runnable {
        override fun run() {
            val p = player ?: return
            val left = passage.end - p.currentPosition
            if (left <= 0) {
                done(null)
                return
            }
            if (left < FADE_MS) (left.toFloat() / FADE_MS).let { p.setVolume(it, it) }
            handler.postDelayed(this, TICK_MS)
        }
    }

    fun start() {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener({ change ->
                val lost = change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                if (lost && player != null) done(null)
            }, handler)
            .build()
        focus = request
        // Під час дзвінка система відмовляє, тоді мовчимо
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            done(null)
            return
        }
        val p = MediaPlayer()
        player = p
        try {
            p.setAudioAttributes(attributes)
            p.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            p.setDataSource(track.path)
            p.setOnPreparedListener { it.seekTo(passage.start.toLong(), MediaPlayer.SEEK_CLOSEST) }
            p.setOnSeekCompleteListener {
                it.start()
                handler.post(tick)
            }
            p.setOnCompletionListener { done(null) }
            p.setOnErrorListener { _, _, _ ->
                done(R.string.play_failed)
                true
            }
            p.prepareAsync()
        } catch (e: Exception) {
            done(R.string.play_failed)
        }
    }

    /** Зупиняє гру і звільняє все. done після цього не викликається. */
    fun stop() {
        handler.removeCallbacks(tick)
        player?.release()
        player = null
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }

    private companion object {
        const val TICK_MS = 20L
        const val FADE_MS = 300
    }
}
