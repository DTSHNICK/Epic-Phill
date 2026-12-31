package ua.epicmoment

import android.content.Context
import java.io.File

/** Вибрана пісня (копія в закритій теці застосунку) і межі уривка. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("epic", Context.MODE_PRIVATE)
    val track = File(context.filesDir, "track")

    val ready: Boolean get() = prefs.contains("duration") && track.exists()
    val name: String get() = prefs.getString("name", null).orEmpty()

    var passage: Passage
        get() = Passage(prefs.getInt("start", 0), prefs.getInt("end", 0), prefs.getInt("duration", 0))
        set(p) = prefs.edit().putInt("start", p.start).putInt("end", p.end).putInt("duration", p.duration).apply()

    fun setTrack(name: String, duration: Int) {
        prefs.edit().putString("name", name).apply()
        passage = Passage.guess(duration)
    }
}
