package ua.epicmoment

/** Грає уривок. Коли він скінчився сам або не вдався, викликає done: null або рядок із причиною. */
interface EpicPlayer {
    fun start()

    /** Зупиняє гру і звільняє все. done після цього не викликається. */
    fun stop()
}
