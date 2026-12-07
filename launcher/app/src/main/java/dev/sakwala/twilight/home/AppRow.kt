package dev.sakwala.twilight.home

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.res.ResourcesCompat
import dev.sakwala.twilight.R
import dev.sakwala.twilight.apps.AppEntry
import dev.sakwala.twilight.apps.Ladder
import dev.sakwala.twilight.apps.GlyphRes
import dev.sakwala.twilight.apps.TileArt
import dev.sakwala.twilight.apps.TileStyle
import dev.sakwala.twilight.media.NowPlayingRules

/**
 * One app tile. Idle it is a small square on the app's dark gradient with a line glyph (or a letter) in the light tint;
 * focused it fills with the mid colour, shows the glyph larger and in white, and wears the focus ring. On the home row
 * ([wide]) the focused tile also grows wide. Size, radius, glyph size and colour follow one animated value [p]
 * (0 idle, 1 focused). Geometry is computed here; colours and sizes come from resources.
 */
class AppTileView(context: Context) : View(context) {
    private val r = resources
    private val cellPad = r.getDimension(R.dimen.app_cell_pad)
    private val wIdle = r.getDimension(R.dimen.app_tile_width)
    private val hIdle = r.getDimension(R.dimen.app_tile_height)
    private val wWide = r.getDimension(R.dimen.app_tile_width_focused)
    private val hWide = r.getDimension(R.dimen.app_tile_height_focused)
    private val letterRatio = ResourcesCompat.getFloat(r, R.dimen.letter_ratio)
    private val glyphFocused = r.getColor(R.color.tile_glyph_focused, null)
    private val radIdle = r.getDimension(R.dimen.app_tile_radius)
    private val radFocus = r.getDimension(R.dimen.app_tile_radius_focused)
    private val iconIdle = r.getDimension(R.dimen.app_tile_icon)
    private val iconFocus = r.getDimension(R.dimen.app_tile_icon_focused)
    private val edgeWidth = r.getDimension(R.dimen.app_tile_edge)
    private val ringWidth = r.getDimension(R.dimen.ring_width)
    private val ringGapGrid = r.getDimension(R.dimen.ring_gap)
    private val ringGapRow = r.getDimension(R.dimen.app_row_ring_gap)
    private val rowPadTop = r.getDimension(R.dimen.app_row_pad_top)
    private val animMs = r.getInteger(R.integer.tile_anim_ms).toLong()
    private val markRoom = r.getDimension(R.dimen.last_opened_room)
    private val markRadius = r.getDimension(R.dimen.last_opened_dot) / 2f
    private val markOffset = r.getDimension(R.dimen.last_opened_dot_offset)
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Accent.color(context) }
    private val eqHeight = r.getDimension(R.dimen.eq_height)
    private val eqBar = r.getDimension(R.dimen.eq_bar)
    private val eqGap = r.getDimension(R.dimen.eq_gap)
    private val eqInset = r.getDimension(R.dimen.eq_inset)
    private val eqPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var eqAnim: ValueAnimator? = null
    private var eqStep = 0

    /**
     * The now-playing mark in the top-right corner (home row only): [EQ_NONE], [EQ_PAUSED] (bars at fixed heights) or
     * [EQ_PLAYING] (bars change height a few times a second, driven by one animator while the tile is attached).
     */
    var eq = EQ_NONE
        set(value) {
            if (field == value) return
            field = value
            updateEqAnim()
            invalidate()
        }

    /** True: this tile's app is the one opened last, and a small accent dot sits under the tile (home row only). */
    var marked = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** Room under the tile for the dot; only the home row has it. */
    /** Room above the tile: tight on the home row (the ring hugs the tile), the usual pad in the grid. */
    private val padTop get() = if (wide) rowPadTop else cellPad
    private val ringGap get() = if (wide) ringGapRow else ringGapGrid

    private val room get() = if (wide) markRoom else 0f

    private val neutral = Ladder(
        r.getColor(R.color.ladder_neutral_dark1, null), r.getColor(R.color.ladder_neutral_dark2, null),
        r.getColor(R.color.ladder_neutral_light, null), r.getColor(R.color.ladder_neutral_mid, null),
        r.getColor(R.color.ladder_neutral_bright, null),
    )

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val midPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = edgeWidth; color = r.getColor(R.color.tile_edge, null)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = ringWidth; color = Accent.color(context)
    }
    private val edgeAlpha = r.getColor(R.color.tile_edge, null) ushr 24
    private val highlightAlpha = r.getColor(R.color.tile_highlight, null) ushr 24
    private val highlightPaint = Paint().apply { color = r.getColor(R.color.tile_highlight, null) }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = r.getFont(R.font.space_grotesk)
        fontVariationSettings = "'wght' 500"
        textAlign = Paint.Align.CENTER
    }
    private val argb = ArgbEvaluator()
    private val textBounds = Rect()
    private val gradMatrix = Matrix()
    private val rect = RectF()
    private val clip = Path()

    private var gradient: LinearGradient? = null
    private var anim: ValueAnimator? = null

    /** The five colours of this app; the neutral ladder until the icon has been read. */
    var ladder: Ladder = neutral
        private set
    private var glyph: Drawable? = null
    private var letter: String? = null

    /** True (home row): the focused tile grows wide. False (All apps grid): it stays square. */
    var wide = true
        set(value) {
            field = value
            settle()
        }
    private val wFocus get() = if (wide) wWide else wIdle
    private val hFocus get() = if (wide) hWide else hIdle

    /** 0 idle .. 1 focused. */
    private var p = 0f

    init {
        isFocusable = true
        isClickable = true
        isLongClickable = true
        defaultFocusHighlightEnabled = false
        setLadder(neutral)
    }

    /** Shows [style]: its glyph or letter, on its colours. */
    fun bind(style: TileStyle) {
        val g = style.look.glyph
        glyph = if (g != null) r.getDrawable(GlyphRes.of(g), context.theme).mutate() else null
        letter = style.look.letter?.toString()
        setLadder(style.ladder)
        invalidate()
    }

    private fun setLadder(l: Ladder) {
        ladder = l
        gradient = LinearGradient(0f, 0f, 0f, 1f, l.dark1, l.dark2, Shader.TileMode.CLAMP)
        bodyPaint.shader = gradient
        midPaint.color = l.mid
    }

    /** Reads the saved accent colour for the ring. */
    fun refreshAccent() {
        ringPaint.color = Accent.color(context)
        markPaint.color = ringPaint.color
        invalidate()
    }

    /** Jump to the focused or idle look at once, stopping any animation. */
    fun settle() {
        anim?.cancel()
        anim = null
        p = if (isFocused) 1f else 0f
        requestLayout()
        invalidate()
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (gainFocus) ringPaint.color = Accent.color(context)
        animateTo(if (gainFocus) 1f else 0f)
    }

    private fun animateTo(target: Float) {
        anim?.cancel()
        if (!isAttachedToWindow) {
            p = target
            return
        }
        val a = ValueAnimator.ofFloat(p, target)
        a.duration = animMs
        a.interpolator = PathInterpolator(0.2f, 0.7f, 0.2f, 1f)
        a.addUpdateListener {
            p = it.animatedValue as Float
            if (wide) requestLayout() else invalidate()
        }
        a.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) { cancelled = true }
            override fun onAnimationEnd(animation: Animator) {
                if (!cancelled && target == 1f) keepVisible()
            }
        })
        anim = a
        a.start()
    }

    /** Scrolls the row so this whole tile is on screen. */
    private fun keepVisible() {
        (parent as? RecyclerView)?.requestChildRectangleOnScreen(this, Rect(0, 0, width, height), false)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateEqAnim()
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        anim = null
        eqAnim?.cancel()
        eqAnim = null
        super.onDetachedFromWindow()
    }

    /** One animator while playing and attached, none otherwise; the tile is redrawn only when the step changes. */
    private fun updateEqAnim() {
        if (eq != EQ_PLAYING || !isAttachedToWindow) {
            eqAnim?.cancel()
            eqAnim = null
            return
        }
        if (eqAnim != null) return
        val a = ValueAnimator.ofInt(0, NowPlayingRules.EQ_STEPS)
        a.duration = NowPlayingRules.EQ_ROUND_MS
        a.repeatCount = ValueAnimator.INFINITE
        a.interpolator = LinearInterpolator()
        a.addUpdateListener {
            val s = it.animatedValue as Int
            if (s != eqStep) {
                eqStep = s
                invalidate()
            }
        }
        eqAnim = a
        a.start()
    }

    private fun drawEq(canvas: Canvas, color: Int) {
        if (eq == EQ_NONE || !wide) return
        val bars = NowPlayingRules.eqBars(eq == EQ_PLAYING, eqStep)
        eqPaint.color = color
        val bottom = rect.top + eqInset + eqHeight
        var x = rect.right - eqInset - bars.size * eqBar - (bars.size - 1) * eqGap
        val round = eqBar / 2f
        for (f in bars) {
            canvas.drawRoundRect(x, bottom - eqHeight * f, x + eqBar, bottom, round, round, eqPaint)
            x += eqBar + eqGap
        }
    }

    private fun lerp(a: Float, b: Float) = a + (b - a) * p

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension((2 * cellPad + lerp(wIdle, wFocus)).toInt(), (padTop + hFocus + cellPad + room).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val tw = lerp(wIdle, wFocus)
        val th = lerp(hIdle, hFocus)
        val rad = lerp(radIdle, radFocus)
        val left = cellPad
        val bottom = height - cellPad - room
        rect.set(left, bottom - th, left + tw, bottom)
        if (marked && wide) canvas.drawCircle(rect.centerX(), bottom + markOffset, markRadius, markPaint)

        if (p < 1f) {
            gradMatrix.setScale(1f, th)
            gradMatrix.postTranslate(0f, rect.top)
            gradient?.setLocalMatrix(gradMatrix)
            canvas.drawRoundRect(rect, rad, rad, bodyPaint)
            val half = edgeWidth / 2f
            edgePaint.alpha = ((1f - p) * edgeAlpha).toInt()
            canvas.drawRoundRect(rect.left + half, rect.top + half, rect.right - half, rect.bottom - half, rad - half, rad - half, edgePaint)
        }
        if (p > 0f) {
            midPaint.alpha = (p * 255f).toInt()
            canvas.drawRoundRect(rect, rad, rad, midPaint)
        }

        canvas.save()
        clip.reset()
        clip.addRoundRect(rect, rad, rad, Path.Direction.CW)
        canvas.clipPath(clip)
        val side = lerp(iconIdle, iconFocus)
        val tint = argb.evaluate(p, ladder.icon, ladder.iconFocused ?: glyphFocused) as Int
        val cx = rect.centerX()
        val cy = rect.centerY()
        val g = glyph
        val l = letter
        if (g != null) {
            g.setBounds((cx - side / 2f).toInt(), (cy - side / 2f).toInt(), (cx + side / 2f).toInt(), (cy + side / 2f).toInt())
            g.setTint(tint)
            g.draw(canvas)
        } else if (l != null) {
            textPaint.color = tint
            textPaint.textSize = side * letterRatio
            textPaint.getTextBounds(l, 0, l.length, textBounds)
            canvas.drawText(l, cx, cy - textBounds.exactCenterY(), textPaint)
        }
        drawEq(canvas, tint)
        if (p > 0f) {
            highlightPaint.alpha = (p * highlightAlpha).toInt()
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + edgeWidth, highlightPaint)
        }
        canvas.restore()

        if (p > 0f) {
            ringPaint.alpha = (p * 255f).toInt()
            val grow = ringGap + ringWidth / 2f
            canvas.drawRoundRect(rect.left - grow, rect.top - grow, rect.right + grow, rect.bottom + grow, rad + grow, rad + grow, ringPaint)
        }
    }

    companion object {
        const val EQ_NONE = 0
        const val EQ_PAUSED = 1
        const val EQ_PLAYING = 2
    }
}

/** The home row's tiles. */
class AppRowAdapter(
    private val art: () -> TileArt?,
    private val onFocused: (Int) -> Unit,
    private val onOpen: (AppEntry) -> Unit,
    private val onMenu: (AppEntry) -> Unit,
    private val onArt: (AppTileView) -> Unit,
) : RecyclerView.Adapter<AppRowAdapter.Holder>() {

    class Holder(val tile: AppTileView) : RecyclerView.ViewHolder(tile) {
        var key: String? = null
    }

    var items: List<AppEntry> = emptyList()
        private set

    /** Position of the tile that carries the "last opened" dot, or -1. */
    var marked = -1
        private set

    /** Moves the "last opened" dot to [index] (-1: none), updating the tiles [rv] shows now. */
    fun mark(rv: RecyclerView, index: Int) {
        marked = index
        for (i in 0 until rv.childCount) {
            val tile = rv.getChildAt(i) as? AppTileView ?: continue
            tile.marked = rv.getChildAdapterPosition(tile) == index
        }
    }

    /** Position of the tile that carries the now-playing mark, or -1; [playing] picks moving or still bars. */
    var playingIndex = -1
        private set
    private var playing = false

    private fun eqFor(position: Int): Int = when {
        position != playingIndex -> AppTileView.EQ_NONE
        playing -> AppTileView.EQ_PLAYING
        else -> AppTileView.EQ_PAUSED
    }

    /** Moves the now-playing mark to [index] (-1: none), updating the tiles [rv] shows now. */
    fun markPlaying(rv: RecyclerView, index: Int, playing: Boolean) {
        playingIndex = index
        this.playing = playing
        for (i in 0 until rv.childCount) {
            val tile = rv.getChildAt(i) as? AppTileView ?: continue
            tile.eq = eqFor(rv.getChildAdapterPosition(tile))
        }
    }

    /** Replaces the list; returns false (and does nothing) when it is equal to the current one. */
    fun submit(list: List<AppEntry>): Boolean {
        if (list == items) return false
        items = list
        notifyDataSetChanged()
        return true
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = AppTileView(parent.context)
        v.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val h = Holder(v)
        v.setOnFocusChangeListener { _, focused ->
            if (focused) h.bindingAdapterPosition.takeIf { it >= 0 }?.let(onFocused)
        }
        v.setOnClickListener {
            val p = h.bindingAdapterPosition
            if (p >= 0) onOpen(items[p])
        }
        v.setOnLongClickListener {
            val p = h.bindingAdapterPosition
            if (p >= 0) onMenu(items[p])
            true
        }
        return h
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: Holder, position: Int) {
        val item = items[position]
        val key = "${item.packageName}/${item.activityClassName}"
        h.key = key
        h.tile.contentDescription = item.label
        h.tile.marked = position == marked
        h.tile.eq = eqFor(position)
        h.tile.settle()
        val tileArt = art() ?: return
        val known = tileArt.peek(item)
        h.tile.bind(known ?: tileArt.provisional(item))
        if (known == null) {
            tileArt.load(item) { style ->
                if (h.key == key) {
                    h.tile.bind(style)
                    onArt(h.tile)
                }
            }
        }
    }
}
