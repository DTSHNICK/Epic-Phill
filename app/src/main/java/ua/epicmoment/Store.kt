package ua.epicmoment

import android.content.Context
import java.io.File

enum class Source { FILE, YOUTUBE }

/** Звідки береться пісня і де в ній уривок. Межі для файла й YouTube Music зберігаються окремо. */
class Store(private val context: Context) {
    private val prefs = context.getSharedPreferences("epic", Context.MODE_PRIVATE)

    /** Копія вибраного файла в закритій теці застосунку. */
    val track = File(context.filesDir, "track")
    val name: String get() = prefs.getString("name", null).orEmpty()

    /** Чи вміє ця збірка керувати YouTube Music. */
    val hasYouTube = context.resources.getBoolean(R.bool.has_youtube)

    var source: Source
        get() = if (hasYouTube && prefs.getString("source", null) == Source.YOUTUBE.name) Source.YOUTUBE else Source.FILE
        set(value) = prefs.edit().putString("source", value.name).apply()

    /** Що шукати в YouTube Music: назва пісні або посилання на неї. */
    var query: String
        get() = prefs.getString("query", null) ?: context.getString(R.string.youtube_default)
        set(value) {
            // Нова пісня, тож назву, яку YouTube Music показав минулого разу, забуваємо
            if (value != query) prefs.edit().putString("query", value).remove("known").apply()
        }

    /** Назва, під якою YouTube Music востаннє грав цю пісню. */
    var known: String?
        get() = prefs.getString("known", null)
        set(value) = prefs.edit().putString("known", value).apply()

    val ready: Boolean
        get() = when (source) {
            Source.FILE -> prefs.contains("duration") && track.exists()
            Source.YOUTUBE -> query.isNotBlank() && YouTubeMusic.installed(context) && YouTubeMusic.allowed(context)
        }

    var passage: Passage
        get() = when (source) {
            Source.FILE -> Passage(prefs.getInt("start", 0), prefs.getInt("end", 0), prefs.getInt("duration", 0))
            Source.YOUTUBE -> Passage.guess(YOUTUBE_LIMIT).let {
                it.copy(start = prefs.getInt("yt_start", it.start), end = prefs.getInt("yt_end", it.end))
            }
        }
        set(p) = when (source) {
            Source.FILE -> prefs.edit().putInt("start", p.start).putInt("end", p.end).putInt("duration", p.duration)
            Source.YOUTUBE -> prefs.edit().putInt("yt_start", p.start).putInt("yt_end", p.end)
        }.apply()

    fun setTrack(name: String, duration: Int) {
        source = Source.FILE
        prefs.edit().putString("name", name).apply()
        passage = Passage.guess(duration)
    }

    private companion object {
        /** Довжину пісні в YouTube Music наперед не знаємо, тож дозволяємо межі до 15 хвилин. */
        const val YOUTUBE_LIMIT = 15 * 60_000
    }
}
