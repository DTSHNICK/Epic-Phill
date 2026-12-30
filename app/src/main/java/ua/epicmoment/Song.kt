package ua.epicmoment

import java.util.Locale

/** Впізнає потрібну пісню серед того, що показує YouTube Music. */
object Song {
    fun isLink(text: String) = Regex("^https://(music\\.youtube\\.com|www\\.youtube\\.com|youtu\\.be)/\\S+$").matches(text)

    /** "In the Air Tonight (2015 Remastered)" відповідає запиту "Phil Collins In the Air Tonight". */
    fun matches(title: String?, query: String): Boolean {
        val wanted = words(query)
        val found = words(title.orEmpty().replace(Regex("[(\\[].*?[)\\]]"), " "))
        return found.isNotEmpty() && " ${wanted.joinToString(" ")} ".contains(" ${found.joinToString(" ")} ")
    }

    private fun words(text: String) =
        text.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
}
