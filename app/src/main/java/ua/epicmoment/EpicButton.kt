package ua.epicmoment

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import android.widget.Button

/** Велика кругла кнопка. Поки уривок грає, від неї розходяться хвилі. */
class EpicButton(context: Context) : View(context) {
    var playing = false
        set(value) {
            field = value
            contentDescription = context.getString(if (value) R.string.stop else R.string.play_epic)
            invalidate()
        }

    private val ember = context.getColor(R.color.ember)
    private val deep = context.getColor(R.color.ember_deep)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ember
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.on_ember)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        letterSpacing = 0.06f
    }

    init {
        isClickable = true
        isFocusable = true
        playing = false
    }

    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val size = minOf(MeasureSpec.getSize(widthSpec), (300 * resources.displayMetrics.density).toInt())
        setMeasuredDimension(size, size)
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        if (w == 0) return
        fill.shader = RadialGradient(w / 2f, h * 0.4f, w * 0.42f, ember, deep, Shader.TileMode.CLAMP)
        label.textSize = w * 0.15f
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val c = width / 2f
        val radius = width * 0.33f * if (isPressed) 0.95f else 1f
        if (playing) {
            val t = SystemClock.uptimeMillis() % WAVE_MS / WAVE_MS.toFloat()
            for (i in 0 until WAVES) {
                val k = (t + i.toFloat() / WAVES) % 1f
                ring.alpha = ((1 - k) * 200).toInt()
                ring.strokeWidth = width * 0.02f * (1 - k) + 1f
                canvas.drawCircle(c, c, radius + (c - radius - ring.strokeWidth) * k, ring)
            }
            postInvalidateOnAnimation()
        }
        canvas.drawCircle(c, c, radius, fill)
        canvas.drawText(
            context.getString(if (playing) R.string.stop else R.string.epic),
            c, c - (label.ascent() + label.descent()) / 2, label
        )
    }

    private companion object {
        const val WAVE_MS = 1500L
        const val WAVES = 3
    }
}
