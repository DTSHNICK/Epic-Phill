package ua.epicmoment

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Кругла кнопка на головному екрані: дотик грає уривок, ще один зупиняє. */
class EpicWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context))
    }

    companion object {
        fun refresh(context: Context) {
            AppWidgetManager.getInstance(context)
                ?.updateAppWidget(ComponentName(context, EpicWidget::class.java), views(context))
        }

        private fun views(context: Context): RemoteViews {
            val playing = EpicService.playing
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setImageViewResource(R.id.button, if (playing) R.drawable.widget_playing else R.drawable.widget_idle)
            views.setContentDescription(
                R.id.button,
                context.getString(if (playing) R.string.stop else R.string.play_epic)
            )
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val store = Store(context)
            val tap = when {
                playing -> PendingIntent.getForegroundService(context, 1, EpicService.intent(context), flags)
                // Поки пісні або доступу немає, віджет відкриває застосунок
                !store.ready -> PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java), flags)
                store.source == Source.YOUTUBE ->
                    PendingIntent.getActivity(context, 3, LaunchActivity.intent(context), flags)
                else -> PendingIntent.getForegroundService(context, 1, EpicService.intent(context), flags)
            }
            views.setOnClickPendingIntent(R.id.button, tap)
            return views
        }
    }
}
