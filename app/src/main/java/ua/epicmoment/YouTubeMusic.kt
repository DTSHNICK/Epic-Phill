package ua.epicmoment

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings

/** Усе, що ми знаємо про встановлений на телефоні YouTube Music. */
object YouTubeMusic {
    const val PACKAGE = "com.google.android.apps.youtube.music"

    fun installed(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** Система дає керувати чужим плеєром лише застосунку з доступом до сповіщень. */
    fun allowed(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == listener(context) }
    }

    fun listener(context: Context) = ComponentName(context, SessionAccess::class.java)

    fun session(context: Context): MediaController? = try {
        context.getSystemService(MediaSessionManager::class.java)
            .getActiveSessions(listener(context))
            .firstOrNull { it.packageName == PACKAGE }
    } catch (e: SecurityException) {
        null
    }

    fun title(session: MediaController?): String? =
        session?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)

    /** Відкриває пісню в YouTube Music: посилання напряму, назву через пошук. */
    fun openSong(query: String): Intent {
        val text = query.trim()
        val intent = if (Song.isLink(text)) {
            Intent(Intent.ACTION_VIEW, Uri.parse(text))
        } else {
            Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                .putExtra(SearchManager.QUERY, text)
        }
        return intent.setPackage(PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
