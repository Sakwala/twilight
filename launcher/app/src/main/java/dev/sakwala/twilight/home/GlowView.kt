package dev.sakwala.twilight.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import dev.sakwala.twilight.R

/** The soft coloured wash behind the focused item: one ellipse, centre colour fading to nothing at the edge. No blur. */
class GlowView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    /** The wash colour (alpha ignored); the strength comes from resources. */
    var color: Int = Color.WHITE
        set(value) {
            field = value
            paint.colorFilter = PorterDuffColorFilter(value or (0xFF shl 24), PorterDuff.Mode.SRC_IN)
            invalidate()
        }

    /** 0..1: how strong the wash is. */
    var strength: Float = 0f
        set(value) {
            field = value
            paint.alpha = (value.coerceIn(0f, 1f) * 255f).toInt()
            invalidate()
        }

    init {
        val r = resources
        strength = ResourcesCompat.getFloat(r, R.dimen.glow_strength_normal)
        // A unit-radius gradient; onDraw stretches it to the ellipse.
        paint.shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(r.getColor(R.color.glow_0, null), r.getColor(R.color.glow_1, null), r.getColor(R.color.glow_2, null), r.getColor(R.color.glow_3, null)),
            floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP,
        )
        paint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(width / 2f, height / 2f)
        canvas.drawCircle(0f, 0f, 1f, paint)
        canvas.restore()
    }
}
