package ua.epicmoment

import java.util.Locale

/** Уривок пісні в мілісекундах. Завжди лежить у межах пісні й не коротший за [MIN]. */
data class Passage(val start: Int, val end: Int, val duration: Int) {
    val length: Int get() = end - start

    /** Нове місце початку. Якщо воно за кінцем уривка, кінець їде слідом, а довжина лишається. */
    fun withStart(ms: Int): Passage {
        val s = ms.coerceIn(0, maxOf(0, duration - MIN))
        return if (s + MIN <= end) copy(start = s) else copy(start = s, end = minOf(duration, s + maxOf(length, MIN)))
    }

    /** Нове місце кінця. Якщо воно перед початком, початок їде слідом, а довжина лишається. */
    fun withEnd(ms: Int): Passage {
        val e = ms.coerceIn(minOf(MIN, duration), duration)
        return if (e - MIN >= start) copy(end = e) else copy(start = maxOf(0, e - maxOf(length, MIN)), end = e)
    }

    companion object {
        const val MIN = 500
        private const val GUESS_START = 220_000 // 3:40
        private const val GUESS_LENGTH = 16_000

        /** Перший здогад для нового файла: біля 3:40, а в короткому файлі від самого початку. */
        fun guess(duration: Int): Passage =
            if (duration >= GUESS_START + GUESS_LENGTH) Passage(GUESS_START, GUESS_START + GUESS_LENGTH, duration)
            else Passage(0, minOf(GUESS_LENGTH, duration), duration)

        /** 220400 -> "3:40,4" */
        fun format(ms: Int): String {
            val tenths = ms / 100
            return String.format(Locale.ROOT, "%d:%02d,%d", tenths / 600, tenths / 10 % 60, tenths % 10)
        }
    }
}
