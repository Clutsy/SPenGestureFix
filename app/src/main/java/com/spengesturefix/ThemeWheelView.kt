package com.spengesturefix

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.vectordrawable.graphics.drawable.VectorDrawableCompat
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Geometry of the classic Samsung Air Command theme artwork, expressed in dp
 * on the original 196 dp (588 px at xxhdpi) square canvas.
 *
 * The center button sits at (95, 103.5) dp — measured on the original theme
 * previews and on the hollow ring of the Note 4 style artwork — with an
 * 88 dp center button image.  The action buttons follow the authentic stops
 * measured on the reference Air Command layout: five evenly spaced stops at
 * a radius of 66.7 dp from 159° down to -8° (left arm, over the top, to the
 * lower-right arm).  The wheel spreads 4–7 configured actions over that same
 * arc, exactly like [RetroWheelLayout] does for the SpenCommand fan.
 */
object ThemeWheelLayout {
    const val CANVAS_DP = 196f
    const val CENTER_X_DP = 95f
    const val CENTER_Y_DP = 103.5f
    const val CENTER_IMAGE_DP = 88f
    const val RING_RADIUS_DP = 66.7f
    const val FIRST_ANGLE_DEG = 159f
    const val LAST_ANGLE_DEG = -8f
    const val ICON_DP = 26f
    const val CHIP_RADIUS_DP = 17.5f
    const val SLOT_HIT_DP = 19f
    const val ANCHOR_HIT_DP = 43f
    const val EMPTY_CENTER_RADIUS_DP = 24f
    const val READOUT_WIDTH_DP = 76f
    const val READOUT_HEIGHT_DP = 42f
    const val READOUT_MARGIN_DP = 6f

    /** Slot angle in degrees (standard math orientation, Y up). */
    fun slotAngleDeg(index: Int, count: Int): Float {
        if (count <= 1) return (FIRST_ANGLE_DEG + LAST_ANGLE_DEG) / 2f
        return FIRST_ANGLE_DEG +
            (LAST_ANGLE_DEG - FIRST_ANGLE_DEG) * index / (count - 1).toFloat()
    }

    /** Slot center in design dp, relative to the 196 dp canvas. Pure math. */
    fun slotCenterDp(index: Int, count: Int): Pair<Float, Float> {
        val theta = Math.toRadians(slotAngleDeg(index, count).toDouble())
        val x = CENTER_X_DP + RING_RADIUS_DP * cos(theta).toFloat()
        val y = CENTER_Y_DP - RING_RADIUS_DP * sin(theta).toFloat()
        return x to y
    }
}

/**
 * Air Command wheel skinned with one embedded theme (see [WheelTheme]).
 *
 * Rendering layers, bottom to top:
 *  1. the theme fan artwork (background WebP, drawn at its native aspect);
 *  2. the center close button (theme image, hollow-theme close glyph, or the
 *     baked center artwork with a close glyph only while selected);
 *  3. the action icons on the authentic Air Command arc — tinted glyphs for
 *     clean/outline themes, dark disc buttons for baked themes;
 *  4. the accent selection ring/glow and a compact readout pill with the
 *     selected action's icon and name (also shown for the close target);
 *  5. the same 18-frame clockwise sweep opening as the classic wheel,
 *     reversed on close.
 *
 * Touch behavior matches the other wheel styles: press and drag with a
 * haptic tick per target, release to run, tap outside to dismiss.
 */
class ThemeWheelView(
    context: Context,
    private val theme: WheelTheme,
    slots: List<PenAction>,
    private val accent: Int,
    private val onSlotTapped: (PenAction) -> Unit,
    private val onDismiss: () -> Unit
) : View(context) {
    private val appContext = context.applicationContext

    /** Actions follow one even arc; 4–7 stops like the original layout. */
    private val arcCount: Int = slots.size.coerceIn(4, 7)
    private val visibleSlots: List<PenAction> = slots.take(7)

    private val bgBitmap: Bitmap? = WheelThemeCatalog.loadArtwork(appContext, theme.bgFile)
    private val centerBitmap: Bitmap? = theme.centerFile?.let {
        WheelThemeCatalog.loadArtwork(appContext, it)
    }

    /** Clockwise (start°, span°) of the artwork around the anchor, measured once. */
    private val sweepRange: Pair<Float, Float> = measureSweep(bgBitmap)

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val discPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    /** Contrast colors: dark icons on bright fans, white icons elsewhere. */
    private val glyphFill: Int
    private val glyphOutline: Int?

    init {
        if (theme.isPlain) {
            glyphFill = if (theme.light) Color.rgb(24, 26, 36) else Color.WHITE
            glyphOutline = if (theme.light) Color.argb(210, 255, 255, 255)
            else Color.argb(150, 0, 0, 0)
        } else {
            glyphFill = Color.WHITE
            glyphOutline = Color.argb(170, 0, 0, 0)
        }
    }

    private val closeLabel: String = context.getString(R.string.wheel_action_close)
    private val positionsPx = Array(7) { PointF() }
    private val labels: List<String> = visibleSlots.map { compactReadout(it.label) }
    private val icons: List<Drawable?> = visibleSlots.map { loadIcon(it.type.iconResId) }
    private val closeIcon: Drawable? = loadIcon(R.drawable.ic_act_none)
    private val iconBounds = Rect()
    private val dstRect = RectF()
    private val anchor = PointF()

    private var density = 1f
    private var scale = 1f
    private var frameIndex = 0f
    private val sweepPath = Path()
    private val sweepRect = RectF()
    private var selectedSlot = -1
    private var tracking = false
    private var interactive = false
    private var animator: ValueAnimator? = null

    init {
        setBackgroundColor(Color.TRANSPARENT)
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = context.getString(R.string.section_wheel)
    }

    private fun loadIcon(resId: Int): Drawable? = try {
        val drawable = appContext.getDrawable(resId)
            ?: VectorDrawableCompat.create(appContext.resources, resId, appContext.theme)
        drawable
    } catch (_: Exception) {
        null
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        density = resources.displayMetrics.density
        // Everything is authored for the 196 dp square: the window is always
        // square, so one scale factor keeps artwork, icons and touches aligned.
        scale = (width.toFloat() / (ThemeWheelLayout.CANVAS_DP * density)).coerceAtLeast(0.01f)
        anchor.set(
            ThemeWheelLayout.CENTER_X_DP * density * scale,
            ThemeWheelLayout.CENTER_Y_DP * density * scale
        )
        val shown = visibleSlots.size.coerceAtMost(positionsPx.size)
        repeat(shown) { index ->
            val (x, y) = ThemeWheelLayout.slotCenterDp(index, arcCount)
            positionsPx[index].set(x * density * scale, y * density * scale)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (frameIndex <= 0f) return
        // Same opening as the classic SpenCommand wheel: 18 frames over 360 ms.
        val step = (frameIndex / (RetroWheelLayout.FRAME_COUNT - 1).toFloat())
            .coerceIn(0f, 1f)
        if (step >= 1f) {
            drawArtwork(canvas)
            drawSlots(canvas)
            drawCenter(canvas)
            drawReadout(canvas)
            return
        }
        // Fan unfolding: a clockwise angular wipe around the center button,
        // starting at the artwork's own hinge (right after its widest empty
        // gap) — the same clockwise motion as the classic SpenCommand wheel.
        // The center button stays fixed on top while the fan sweeps open.
        val layer = canvas.save()
        val radius = hypot(width.toFloat(), height.toFloat()) * 1.02f
        sweepRect.set(
            anchor.x - radius, anchor.y - radius,
            anchor.x + radius, anchor.y + radius
        )
        sweepPath.reset()
        sweepPath.moveTo(anchor.x, anchor.y)
        sweepPath.arcTo(sweepRect, sweepRange.first, sweepRange.second * step, false)
        sweepPath.close()
        canvas.clipPath(sweepPath)
        drawArtwork(canvas)
        drawSlots(canvas)
        canvas.restoreToCount(layer)
        drawCenter(canvas)
    }

    private fun drawArtwork(canvas: Canvas) {
        val bitmap = bgBitmap ?: return
        // Keep the artwork aspect: the crop theme is 588x486 instead of square
        // and maps 1:1 onto the same 196 dp design grid from its top-left.
        val height = (bitmap.height.toFloat() * width / bitmap.width)
            .roundToInt().coerceAtMost(height)
        dstRect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawBitmap(bitmap, null, dstRect, bitmapPaint)
    }

    private fun drawSlots(canvas: Canvas) {
        visibleSlots.indices.forEach { index ->
            val point = positionsPx[index]
            val selected = selectedSlot == index
            val icon = icons.getOrNull(index)
            if (theme.isBaked) {
                drawBakedSlot(canvas, point, icon, selected)
            } else {
                val ringRadius = ThemeWheelLayout.CHIP_RADIUS_DP * density * scale
                if (selected) {
                    glowPaint.color = accent.withAlpha(80)
                    canvas.drawCircle(point.x, point.y, ringRadius + dp(4f) * scale, glowPaint)
                    ringPaint.strokeWidth = dp(2.4f) * scale
                    ringPaint.color = accent
                    canvas.drawCircle(point.x, point.y, ringRadius, ringPaint)
                }
                val iconSize = ThemeWheelLayout.ICON_DP * density * scale
                drawGlyph(
                    canvas = canvas,
                    glyph = icon,
                    centerX = point.x,
                    centerY = point.y,
                    size = iconSize,
                    fill = glyphFill,
                    outline = glyphOutline
                )
            }
        }
    }

    /** Baked themes: a dark disc button covers the painted icon underneath. */
    private fun drawBakedSlot(canvas: Canvas, point: PointF, icon: Drawable?, selected: Boolean) {
        val radius = ThemeWheelLayout.CHIP_RADIUS_DP * density * scale
        if (selected) {
            glowPaint.color = accent.withAlpha(90)
            canvas.drawCircle(point.x, point.y, radius + dp(4f) * scale, glowPaint)
            discPaint.color = accent.withAlpha(245)
            canvas.drawCircle(point.x, point.y, radius, discPaint)
            ringPaint.strokeWidth = dp(2f) * scale
            ringPaint.color = Color.WHITE
            canvas.drawCircle(point.x, point.y, radius, ringPaint)
            drawGlyph(canvas, icon, point.x, point.y, radius * 1.20f, Color.rgb(12, 14, 22), null)
        } else {
            discPaint.color = Color.argb(228, 13, 15, 23)
            canvas.drawCircle(point.x, point.y, radius, discPaint)
            ringPaint.strokeWidth = dp(1.2f) * scale
            ringPaint.color = accent.withAlpha(190)
            canvas.drawCircle(point.x, point.y, radius, ringPaint)
            drawGlyph(
                canvas, icon, point.x, point.y, radius * 1.20f,
                Color.WHITE, Color.argb(120, 0, 0, 0)
            )
        }
    }

    private fun drawCenter(canvas: Canvas) {
        val cx = anchor.x
        val cy = anchor.y
        val selected = selectedSlot == CLOSE_SLOT
        val bitmap = centerBitmap
        if (bitmap != null) {
            val radius = ThemeWheelLayout.CENTER_IMAGE_DP * density * scale / 2f
            // Soft contact shadow so the center button lifts off the fan.
            shadowPaint.shader = RadialGradient(
                cx, cy + dp(2.5f) * scale,
                radius * 1.07f,
                intArrayOf(Color.argb(120, 0, 0, 0), Color.argb(0, 0, 0, 0)),
                floatArrayOf(0.78f, 1f),
                Shader.TileMode.CLAMP
            )
            shadowPaint.isDither = true
            canvas.drawCircle(cx, cy + dp(2f) * scale, radius * 1.07f, shadowPaint)
            shadowPaint.shader = null
            dstRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
            canvas.drawBitmap(bitmap, null, dstRect, bitmapPaint)
            if (selected) drawAccentRing(canvas, cx, cy, radius + dp(1.5f) * scale)
            return
        }

        // No separate center artwork.
        val radius = ThemeWheelLayout.EMPTY_CENTER_RADIUS_DP * density * scale
        if (theme.isOutline) {
            // Hollow fan: the center ring is empty, so the close glyph always
            // lives there (like the original Note 4 style Air Command).
            discPaint.color = Color.argb(150, 14, 16, 24)
            canvas.drawCircle(cx, cy, radius, discPaint)
            ringPaint.strokeWidth = dp(1.2f) * scale
            ringPaint.color = Color.argb(160, 255, 255, 255)
            canvas.drawCircle(cx, cy, radius, ringPaint)
            drawGlyph(canvas, closeIcon, cx, cy, radius * 1.0f, Color.WHITE, Color.argb(150, 0, 0, 0))
        } else if (selected) {
            // Baked artwork: keep the painted center clean, show the close
            // glyph only while the close target is held.
            discPaint.color = Color.argb(200, 12, 14, 22)
            canvas.drawCircle(cx, cy, radius, discPaint)
            drawGlyph(canvas, closeIcon, cx, cy, radius * 1.0f, Color.WHITE, null)
        }
        if (selected) {
            if (theme.isBaked) {
                glowPaint.color = accent.withAlpha(80)
                canvas.drawCircle(cx, cy, radius + dp(5f) * scale, glowPaint)
            }
            drawAccentRing(canvas, cx, cy, radius + dp(3f) * scale)
        }
    }

    private fun drawAccentRing(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        ringPaint.strokeWidth = dp(2.4f) * scale
        ringPaint.color = accent
        canvas.drawCircle(cx, cy, radius, ringPaint)
        ringPaint.strokeWidth = dp(1f) * scale
        ringPaint.color = Color.argb(200, 255, 255, 255)
        canvas.drawCircle(cx, cy, radius + dp(1.6f) * scale, ringPaint)
    }

    /**
     * Draws a vector glyph centered at (centerX, centerY). An optional
     * [outline] color is stamped in 8 directions under the fill so white
     * icons stay readable on bright or busy artwork too.
     */
    private fun drawGlyph(
        canvas: Canvas,
        glyph: Drawable?,
        centerX: Float,
        centerY: Float,
        size: Float,
        fill: Int,
        outline: Int?
    ) {
        if (glyph == null || size <= 0f) return
        val half = size / 2f
        val left = (centerX - half).roundToInt()
        val top = (centerY - half).roundToInt()
        val right = (centerX + half).roundToInt()
        val bottom = (centerY + half).roundToInt()
        if (outline != null) {
            val spread = (size * 0.05f).coerceAtLeast(1.2f).roundToInt().coerceAtLeast(1)
            glyph.setTint(outline)
            for (dx in -1..1) {
                for (dy in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    glyph.bounds = Rect(
                        left + dx * spread, top + dy * spread,
                        right + dx * spread, bottom + dy * spread
                    )
                    glyph.draw(canvas)
                }
            }
        }
        glyph.bounds = Rect(left, top, right, bottom)
        glyph.setTint(fill)
        glyph.draw(canvas)
    }

    private fun drawReadout(canvas: Canvas) {
        val slot = selectedSlot
        val isClose = slot == CLOSE_SLOT
        if (!isClose && slot !in visibleSlots.indices) return

        val pillWidth = ThemeWheelLayout.READOUT_WIDTH_DP * density * scale
        val pillHeight = ThemeWheelLayout.READOUT_HEIGHT_DP * density * scale
        val margin = ThemeWheelLayout.READOUT_MARGIN_DP * density * scale
        val left = width - margin - pillWidth
        val top = height - margin - pillHeight
        val corner = dp(10f) * scale

        pillPaint.color = Color.argb(238, 24, 26, 34)
        canvas.drawRoundRect(left, top, left + pillWidth, top + pillHeight, corner, corner, pillPaint)
        ringPaint.strokeWidth = dp(1.2f) * scale
        ringPaint.color = accent
        canvas.drawRoundRect(left, top, left + pillWidth, top + pillHeight, corner, corner, ringPaint)

        val centerX = left + pillWidth / 2f
        val glyph = if (isClose) closeIcon else icons.getOrNull(slot)
        val label = if (isClose) closeLabel else labels.getOrNull(slot).orEmpty()
        drawGlyph(canvas, glyph, centerX, top + pillHeight * 0.34f, pillHeight * 0.44f, Color.WHITE, null)
        textPaint.textSize = pillHeight * 0.26f
        textPaint.color = Color.WHITE
        val baseline = top + pillHeight * 0.79f -
            (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, centerX, baseline, textPaint)
    }

    private fun hitSlot(x: Float, y: Float): Int {
        val anchorRadius = ThemeWheelLayout.ANCHOR_HIT_DP * density * scale
        if (hypot(x - anchor.x, y - anchor.y) <= anchorRadius) return CLOSE_SLOT
        val hitRadius = ThemeWheelLayout.SLOT_HIT_DP * density * scale
        var best = -1
        var bestDistance = Float.MAX_VALUE
        visibleSlots.indices.forEach { index ->
            val point = positionsPx[index]
            val distance = hypot(x - point.x, y - point.y)
            if (distance <= hitRadius && distance < bestDistance) {
                bestDistance = distance
                best = index
            }
        }
        return best
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> {
                tracking = false
                selectedSlot = -1
                onDismiss()
                return true
            }
            MotionEvent.ACTION_DOWN -> {
                val slot = hitSlot(event.x, event.y)
                if (slot < 0) {
                    onDismiss()
                    return true
                }
                tracking = true
                selectedSlot = slot
                performHaptic()
                invalidate()
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!tracking) return false
                val slot = hitSlot(event.x, event.y)
                if (slot != selectedSlot) {
                    selectedSlot = slot
                    if (slot >= 0) performHaptic()
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!tracking) return false
                val releasedSlot = hitSlot(event.x, event.y)
                tracking = false
                selectedSlot = -1
                invalidate()
                performClick()
                when {
                    releasedSlot == CLOSE_SLOT -> onDismiss()
                    releasedSlot >= 0 -> onSlotTapped(visibleSlots[releasedSlot])
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                tracking = false
                selectedSlot = -1
                invalidate()
                return true
            }
        }
        return true
    }

    private fun performHaptic() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            } else {
                @Suppress("DEPRECATION")
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
        } catch (_: Exception) { }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = ThemeWheelView::class.java.name
        info.isClickable = true
    }

    fun playEnterAnimation() {
        interactive = true
        // Original opening: 18 frames at 20 ms each, like the classic wheel.
        animator?.cancel()
        frameIndex = 0f
        animator = ValueAnimator.ofFloat(
            0f, (RetroWheelLayout.FRAME_COUNT - 1).toFloat()
        ).apply {
            duration = RetroWheelLayout.OPEN_TOTAL_MS
            addUpdateListener {
                frameIndex = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (interactive) {
                        frameIndex = (RetroWheelLayout.FRAME_COUNT - 1).toFloat()
                        invalidate()
                        performHaptic()
                    }
                }
            })
        }
        animator?.start()
    }

    fun playExitAnimation(onFinished: (ThemeWheelView) -> Unit) {
        interactive = false
        tracking = false
        selectedSlot = -1
        animator?.cancel()
        if (frameIndex <= 0.5f) {
            frameIndex = 0f
            onFinished(this)
            return
        }
        // Original closing: the same sweep runs backwards.
        animator = ValueAnimator.ofFloat(frameIndex, 0f).apply {
            duration = RetroWheelLayout.CLOSE_TOTAL_MS
            addUpdateListener {
                frameIndex = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var finished = false
                override fun onAnimationEnd(animation: Animator) {
                    if (!finished) {
                        finished = true
                        frameIndex = 0f
                        onFinished(this@ThemeWheelView)
                    }
                }
            })
        }
        animator?.start()
    }

    private fun compactReadout(value: String): String {
        val normalized = value.replace('\n', ' ').trim()
        return if (normalized.length > 14) normalized.take(13) + '…' else normalized
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics
        )

    private fun Int.withAlpha(alpha: Int): Int = Color.argb(
        alpha.coerceIn(0, 255),
        Color.red(this),
        Color.green(this),
        Color.blue(this)
    )

    companion object {
        /** The center button is the dedicated close target. */
        const val CLOSE_SLOT = 999
    }
}

/**
 * Angular sweep measured from the theme artwork. Pure math so it is unit
 * testable: the view only fills the 360 one-degree bins with the painted
 * pixels of a downscaled copy of the background.
 */
internal object ThemeSweep {
    /** Fallback when the artwork has no empty gap: one full turn from the bottom. */
    private const val FULL_TURN_START_DEG = 90f

    /**
     * [covered] holds 360 one-degree bins (index = canvas angle, 0 = right /
     * 3 o'clock, clockwise positive). Returns (startDeg, spanDeg) of the
     * clockwise sweep: it starts right after the widest empty arc and covers
     * every painted direction — a classic fan opens from its hinge, a full
     * disc sweeps a whole turn.
     */
    fun range(covered: BooleanArray): Pair<Float, Float> {
        if (covered.size != 360) return FULL_TURN_START_DEG to 360f
        var bestGap = 0
        var bestStart = -1
        var run = 0
        for (i in 0 until 360 * 2) {
            if (!covered[i % 360]) {
                run++
                if (run > bestGap) {
                    bestGap = run
                    bestStart = i - run + 1
                }
            } else {
                run = 0
            }
        }
        if (bestGap <= 0 || bestGap >= 360) return FULL_TURN_START_DEG to 360f
        val start = ((bestStart + bestGap) % 360 + 360) % 360
        val span = (360 - bestGap).coerceAtLeast(45).toFloat()
        return start.toFloat() to span
    }
}

/**
 * Measures the clockwise angular range of the theme artwork around the center
 * button: canvas degrees (0 = right, clockwise positive). The bitmap maps 1:1
 * onto the 196 dp design grid from its top-left corner, so the anchor uses the
 * same width-based scale as the view. Runs once on a small downscaled copy.
 */
private fun measureSweep(bg: Bitmap?): Pair<Float, Float> {
    if (bg == null || bg.width <= 0 || bg.height <= 0) return 90f to 360f
    val width = 96
    val height = (bg.height * width / bg.width).coerceAtLeast(1)
    val scaled = try {
        Bitmap.createScaledBitmap(bg, width, height, true)
    } catch (_: Exception) {
        return 90f to 360f
    }
    val ax = ThemeWheelLayout.CENTER_X_DP / ThemeWheelLayout.CANVAS_DP * width
    val ay = ThemeWheelLayout.CENTER_Y_DP / ThemeWheelLayout.CANVAS_DP * width
    val minRadius = width * 0.06f
    val covered = BooleanArray(360)
    val pixels = IntArray(width * height)
    try {
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
    } catch (_: Exception) {
        return 90f to 360f
    } finally {
        if (scaled !== bg) scaled.recycle()
    }
    for (y in 0 until height) {
        for (x in 0 until width) {
            val alpha = (pixels[y * width + x] ushr 24) and 0xFF
            if (alpha < 48) continue
            val dx = x + 0.5f - ax
            val dy = y + 0.5f - ay
            if (dx * dx + dy * dy < minRadius * minRadius) continue
            var angle = Math.toDegrees(Math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
            if (angle < 0f) angle += 360f
            val bin = angle.toInt().coerceIn(0, 359)
            covered[bin] = true
            covered[(bin + 359) % 360] = true
            covered[(bin + 1) % 360] = true
        }
    }
    return ThemeSweep.range(covered)
}
