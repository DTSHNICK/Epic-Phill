package ua.epicmoment

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val store by lazy { Store(this) }
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var epic: EpicButton
    private lateinit var hint: TextView
    private lateinit var fileTab: TextView
    private lateinit var youtubeTab: TextView
    private lateinit var fileBox: View
    private lateinit var songName: TextView
    private lateinit var pick: TextView
    private lateinit var youtubeBox: View
    private lateinit var query: EditText
    private lateinit var youtubeNote: TextView
    private lateinit var youtubeAccess: View
    private lateinit var finder: View
    private lateinit var passageCard: View
    private lateinit var seek: SeekBar
    private lateinit var position: TextView
    private lateinit var listen: TextView
    private lateinit var startValue: TextView
    private lateinit var endValue: TextView
    private lateinit var length: TextView

    /** Плеєр для пошуку потрібного місця. Сам уривок грає [EpicService]. */
    private var preview: MediaPlayer? = null
    private var copying = false

    private val follow = object : Runnable {
        override fun run() {
            val p = preview ?: return
            showPosition(p.currentPosition)
            if (p.isPlaying) handler.postDelayed(this, 50)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        volumeControlStream = AudioManager.STREAM_MUSIC
        setContentView(build())
    }

    override fun onStart() {
        super.onStart()
        EpicService.onChange = {
            if (EpicService.playing) stopPreview()
            render()
        }
        // Доступ могли щойно дати або забрати в налаштуваннях
        EpicWidget.refresh(this)
        render()
    }

    override fun onStop() {
        EpicService.onChange = null
        saveQuery()
        EpicWidget.refresh(this)
        releasePreview()
        super.onStop()
    }

    // region Екран

    private fun build(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
            // Щоб поле пошуку не відкривало клавіатуру одразу після запуску
            isFocusableInTouchMode = true
        }

        epic = EpicButton(this).apply { setOnClickListener { onEpic() } }
        column.addView(epic, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        hint = text(16f, R.color.text_dim).apply { gravity = Gravity.CENTER }
        column.addView(hint, params(bottom = 24))

        column.addView(buildSongCard(), params(bottom = 16))
        passageCard = buildPassageCard()
        column.addView(passageCard, params(bottom = 16))

        column.addView(button(R.string.add_widget) { addWidget() }, params(bottom = 16))
        column.addView(text(13f, R.color.text_dim).apply {
            setText(R.string.privacy)
            gravity = Gravity.CENTER
        }, params())

        return ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(column)
            // Android 15 і новіші малюють застосунок під системними смугами
            if (Build.VERSION.SDK_INT >= 35) setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
                )
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
    }

    private fun buildSongCard(): View {
        val card = card(R.string.song)
        fileTab = button(R.string.source_file) { choose(Source.FILE) }
        youtubeTab = button(R.string.source_youtube) { choose(Source.YOUTUBE) }
        card.addView(LinearLayout(this).apply {
            addView(fileTab, weighted(right = 4))
            addView(youtubeTab, weighted(left = 4))
            show(this, store.hasYouTube)
        }, params(bottom = 16))

        songName = text(17f, R.color.text).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        pick = button(filled = true) { pickSong() }
        fileBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(songName, params(bottom = 12))
            addView(pick, params())
        }
        card.addView(fileBox, params())

        query = EditText(this).apply {
            setText(store.query)
            setHint(R.string.youtube_hint)
            setTextColor(getColor(R.color.text))
            setHintTextColor(getColor(R.color.text_dim))
            textSize = 17f
            minHeight = dp(48)
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        youtubeNote = text(14f, R.color.text_dim)
        youtubeAccess = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(button(R.string.youtube_grant, filled = true) { openAccess() }, params(bottom = 12))
            addView(text(14f, R.color.text_dim).apply { setText(R.string.youtube_blocked) }, params(bottom = 8))
            addView(button(R.string.youtube_app_info) { openAppInfo() }, params())
        }
        youtubeBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(query, params(bottom = 8))
            addView(youtubeNote, params(bottom = 12))
            addView(youtubeAccess, params())
        }
        card.addView(youtubeBox, params())
        return card
    }

    private fun buildPassageCard(): View {
        val card = card(R.string.passage)
        card.addView(text(14f, R.color.text_dim).apply { setText(R.string.passage_tip) }, params(bottom = 12))

        position = text(30f, R.color.text).apply {
            gravity = Gravity.CENTER
            tabular()
        }
        seek = SeekBar(this).apply {
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) {
                        position.text = Passage.format(value)
                        preview?.seekTo(value.toLong(), MediaPlayer.SEEK_CLOSEST)
                    }
                }

                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
        listen = button(R.string.listen) { togglePreview() }
        // Шукати місце на слух можна лише у своєму файлі
        finder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(position, params())
            addView(seek, params(bottom = 4))
            addView(listen, params(bottom = 8))
            addView(LinearLayout(context).apply {
                addView(button(R.string.start_here) { change { withStart(seek.progress) } }, weighted(right = 4))
                addView(button(R.string.end_here) { change { withEnd(seek.progress) } }, weighted(left = 4))
            }, params(bottom = 16))
        }
        card.addView(finder, params())

        startValue = value()
        endValue = value()
        card.addView(tuner(R.string.start, startValue) { d -> change { withStart(start + d) } }, params(bottom = 8))
        card.addView(tuner(R.string.end, endValue) { d -> change { withEnd(end + d) } }, params(bottom = 12))
        length = text(14f, R.color.text_dim).apply { gravity = Gravity.CENTER }
        card.addView(length, params())
        return card
    }

    /** Рядок із назвою, поточним часом і кроками на 1 та 0,1 секунди. */
    private fun tuner(name: Int, value: TextView, move: (Int) -> Unit): View {
        val label = getString(name)
        fun step(symbol: String, ms: Int) = button { move(ms) }.apply {
            text = symbol
            setPadding(0, 0, 0, 0)
            val seconds = if (ms % 1000 == 0) "1" else "0,1"
            contentDescription = getString(if (ms < 0) R.string.earlier else R.string.later, label, seconds)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(14f, R.color.text_dim).apply { text = label }, params(bottom = 4))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(step("−1", -1000), weighted(right = 4))
                addView(step("−0,1", -100), weighted(right = 4))
                addView(value, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.6f))
                addView(step("+0,1", 100), weighted(left = 4))
                addView(step("+1", 1000), weighted(left = 4))
            }, params())
        }
    }

    private fun render() {
        val ready = store.ready
        val youtube = store.source == Source.YOUTUBE
        epic.playing = EpicService.playing
        epic.alpha = if (ready) 1f else 0.45f
        hint.setText(
            when {
                EpicService.playing -> R.string.hint_playing
                ready -> R.string.hint_ready
                youtube && YouTubeMusic.installed(this) && query.text.isNotBlank() -> R.string.hint_access
                else -> R.string.hint_pick
            }
        )
        mark(fileTab, !youtube)
        mark(youtubeTab, youtube)
        show(fileBox, !youtube)
        show(youtubeBox, youtube)
        show(passageCard, youtube || ready)
        show(finder, !youtube)
        if (youtube) renderYouTube() else renderFile(ready)
        if (youtube || ready) {
            val p = store.passage
            startValue.text = Passage.format(p.start)
            endValue.text = Passage.format(p.end)
            length.text = getString(R.string.length, Passage.format(p.length))
        }
    }

    private fun renderFile(ready: Boolean) {
        songName.text = if (ready) store.name else getString(R.string.song_none)
        pick.setText(
            when {
                copying -> R.string.song_copying
                ready -> R.string.song_change
                else -> R.string.song_pick
            }
        )
        pick.isEnabled = !copying
        if (ready) {
            val p = store.passage
            if (seek.max != p.duration) seek.max = p.duration
            if (preview == null) showPosition(p.start)
        }
        listen.setText(if (preview?.isPlaying == true) R.string.pause else R.string.listen)
    }

    private fun renderYouTube() {
        val installed = YouTubeMusic.installed(this)
        val allowed = YouTubeMusic.allowed(this)
        youtubeNote.setText(
            when {
                !installed -> R.string.youtube_missing
                !allowed -> R.string.youtube_why
                else -> R.string.youtube_ok
            }
        )
        show(youtubeAccess, installed && !allowed)
    }

    private fun show(view: View, visible: Boolean) {
        view.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun mark(tab: TextView, selected: Boolean) {
        tab.isSelected = selected
        tab.background = rounded(if (selected) R.color.text else R.color.chip, 16)
        tab.setTextColor(getColor(if (selected) R.color.night else R.color.text))
    }

    private fun showPosition(ms: Int) {
        if (!seek.isPressed) {
            seek.progress = ms
            position.text = Passage.format(ms)
        }
    }

    // endregion

    // region Дії

    private fun onEpic() {
        saveQuery()
        when {
            EpicService.playing || store.ready -> EpicService.toggle(this)
            copying -> Unit
            store.source == Source.FILE -> pickSong()
            YouTubeMusic.installed(this) && !YouTubeMusic.allowed(this) -> openAccess()
        }
    }

    private fun choose(source: Source) {
        if (store.source == source || copying) return
        if (EpicService.playing) stopService(EpicService.intent(this))
        releasePreview()
        saveQuery()
        store.source = source
        EpicWidget.refresh(this)
        render()
    }

    private fun saveQuery() {
        store.query = query.text.toString()
    }

    private fun openAccess() = open(
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    )

    private fun openAppInfo() = open(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    )

    private fun open(settings: Intent) {
        try {
            startActivity(settings)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.youtube_blocked)
        }
    }

    private fun change(edit: Passage.() -> Passage) {
        store.passage = store.passage.edit()
        val at = seek.progress
        render()
        showPosition(at)
    }

    private fun togglePreview() {
        val current = preview
        if (current != null && current.isPlaying) {
            stopPreview()
            render()
            return
        }
        if (EpicService.playing) stopService(EpicService.intent(this))
        val p = current ?: openPreview() ?: return
        p.seekTo(seek.progress.toLong(), MediaPlayer.SEEK_CLOSEST)
        p.start()
        handler.post(follow)
        render()
    }

    private fun openPreview(): MediaPlayer? = try {
        MediaPlayer().apply {
            setDataSource(store.track.path)
            setOnCompletionListener { render() }
            prepare()
        }.also { preview = it }
    } catch (e: Exception) {
        toast(R.string.play_failed)
        null
    }

    private fun stopPreview() {
        handler.removeCallbacks(follow)
        preview?.let { if (it.isPlaying) it.pause() }
    }

    private fun releasePreview() {
        handler.removeCallbacks(follow)
        preview?.release()
        preview = null
    }

    private fun addWidget() {
        val manager = getSystemService(AppWidgetManager::class.java)
        val asked = manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(ComponentName(this, EpicWidget::class.java), null, null)
        if (!asked) toast(R.string.add_widget_manually)
    }

    private fun pickSong() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("audio/*")
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, PICK)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.song_failed)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val uri = data?.data
        if (request == PICK && result == RESULT_OK && uri != null) import(uri)
    }

    /** Копіює файл до себе, щоб уривок грав, навіть якщо оригінал перенесуть або видалять. */
    private fun import(uri: Uri) {
        copying = true
        render()
        thread {
            val fresh = File(filesDir, "track.new")
            val duration = try {
                contentResolver.openInputStream(uri)!!.use { from -> fresh.outputStream().use { from.copyTo(it) } }
                durationOf(fresh)
            } catch (e: Exception) {
                0
            }
            val name = displayName(uri)
            runOnUiThread {
                copying = false
                if (duration >= Passage.MIN) {
                    if (EpicService.playing) stopService(EpicService.intent(this))
                    releasePreview()
                    fresh.renameTo(store.track)
                    store.setTrack(name, duration)
                    EpicWidget.refresh(this)
                } else {
                    fresh.delete()
                    toast(R.string.song_failed)
                }
                render()
            }
        }
    }

    private fun durationOf(file: File): Int {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.path)
            return reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 0
        } finally {
            reader.release()
        }
    }

    private fun displayName(uri: Uri): String = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (e: Exception) {
        null
    } ?: getString(R.string.song)

    // endregion

    // region Дрібні цеглинки інтерфейсу

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun params(bottom: Int = 0) =
        LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(bottom) }

    private fun weighted(left: Int = 0, right: Int = 0) =
        LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            leftMargin = dp(left)
            rightMargin = dp(right)
        }

    private fun text(size: Float, color: Int) = TextView(this).apply {
        textSize = size
        setTextColor(getColor(color))
    }

    private fun value() = text(20f, R.color.text).apply {
        gravity = Gravity.CENTER
        tabular()
    }

    private fun TextView.tabular() {
        fontFeatureSettings = "tnum"
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun card(title: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(R.color.card, 24)
        setPadding(dp(16), dp(16), dp(16), dp(16))
        addView(text(20f, R.color.text).apply {
            setText(title)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, params(bottom = 8))
    }

    private fun button(label: Int = 0, filled: Boolean = false, action: () -> Unit) = TextView(this).apply {
        if (label != 0) setText(label)
        textSize = 16f
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        setTextColor(getColor(if (filled) R.color.on_ember else R.color.text))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        background = RippleDrawable(
            ColorStateList.valueOf(0x33FFFFFF), rounded(if (filled) R.color.ember else R.color.chip, 16), null
        )
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(getColor(color))
        cornerRadius = dp(radius).toFloat()
    }

    private fun toast(id: Int) = Toast.makeText(this, id, Toast.LENGTH_LONG).show()

    // endregion

    private companion object {
        const val PICK = 1
    }
}
