package com.dronecontroller.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Jauge circulaire de style cockpit.
 * Affiche une valeur numérique avec un arc coloré et un label.
 *
 * Usage XML :
 *   <com.dronecontroller.ui.GaugeView ... />
 *
 * Appeler setGaugeValue(value, min, max) depuis le code.
 */
class GaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // ── Configuration ──
    var label: String = "LABEL"
        set(value) { field = value; invalidate() }

    var unit: String = ""
        set(value) { field = value; invalidate() }

    var valueText: String = "--"
        private set

    /** Couleur de l'arc de valeur (par défaut cyan) */
    var arcColor: Int = Color.parseColor("#00E5FF")
        set(value) {
            field = value
            arcPaint.color = value
            valuePaint.color = value
            invalidate()
        }

    /** Couleur de l'arc quand valeur basse (par défaut rouge) */
    var lowColor: Int = Color.parseColor("#FF1744")

    /** Seuil en % en dessous duquel on passe en lowColor */
    var lowThreshold: Float = 0.2f

    // ── État interne ──
    private var currentSweep = 0f     // angle actuel de l'arc (0–240°)
    private var targetSweep = 0f
    private var currentPercent = 0f
    private var animator: ValueAnimator? = null

    // ── Dimensions calculées ──
    private var cx = 0f
    private var cy = 0f
    private var radius = 0f
    private val arcRect = RectF()

    // ── Paints ──
    private val bgArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#1A2744")
        strokeCap = Paint.Cap.ROUND
    }

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = arcColor
        strokeCap = Paint.Cap.ROUND
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8899AA")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = arcColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-bold", Typeface.BOLD)
    }

    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#667788")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    // Graduation ticks
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A3F5F")
        strokeWidth = 2f
        strokeCap = Paint.Cap.ROUND
    }

    // Glow effect
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        maskFilter = BlurMaskFilter(12f, BlurMaskFilter.Blur.NORMAL)
    }

    companion object {
        private const val START_ANGLE = 150f   // début de l'arc (en bas à gauche)
        private const val MAX_SWEEP = 240f     // étendue maximale de l'arc
        private const val TICK_COUNT = 24       // nombre de graduations
    }

    init {
        // Désactiver l'accélération matérielle pour le glow
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cx = w / 2f
        cy = h / 2f
        radius = min(w, h) / 2f * 0.82f

        val strokeW = radius * 0.12f
        bgArcPaint.strokeWidth = strokeW
        arcPaint.strokeWidth = strokeW
        glowPaint.strokeWidth = strokeW * 0.6f

        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        labelPaint.textSize = radius * 0.28f
        valuePaint.textSize = radius * 0.52f
        unitPaint.textSize = radius * 0.22f
        tickPaint.strokeWidth = radius * 0.02f
    }

    /**
     * Met à jour la valeur de la jauge.
     * @param value valeur courante
     * @param minVal valeur minimale
     * @param maxVal valeur maximale
     * @param displayText texte à afficher au centre (optionnel, sinon formaté auto)
     */
    fun setGaugeValue(value: Float, minVal: Float = 0f, maxVal: Float = 100f, displayText: String? = null) {
        val pct = ((value - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
        currentPercent = pct
        targetSweep = pct * MAX_SWEEP
        valueText = displayText ?: "%.0f".format(value)

        // Animer vers la nouvelle valeur
        animator?.cancel()
        animator = ValueAnimator.ofFloat(currentSweep, targetSweep).apply {
            duration = 400
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                currentSweep = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        // ── 1. Graduations ──
        for (i in 0..TICK_COUNT) {
            val angle = Math.toRadians((START_ANGLE + (MAX_SWEEP * i / TICK_COUNT)).toDouble())
            val innerR = radius - bgArcPaint.strokeWidth * 1.8f
            val outerR = radius - bgArcPaint.strokeWidth * 1.2f
            canvas.drawLine(
                cx + (innerR * cos(angle)).toFloat(),
                cy + (innerR * sin(angle)).toFloat(),
                cx + (outerR * cos(angle)).toFloat(),
                cy + (outerR * sin(angle)).toFloat(),
                tickPaint
            )
        }

        // ── 2. Arc de fond ──
        canvas.drawArc(arcRect, START_ANGLE, MAX_SWEEP, false, bgArcPaint)

        // ── 3. Arc de valeur avec glow ──
        if (currentSweep > 0.5f) {
            val activeColor = if (currentPercent <= lowThreshold) lowColor else arcColor
            arcPaint.color = activeColor
            glowPaint.color = activeColor
            glowPaint.alpha = 80

            canvas.drawArc(arcRect, START_ANGLE, currentSweep, false, glowPaint)
            canvas.drawArc(arcRect, START_ANGLE, currentSweep, false, arcPaint)
        }

        // ── 4. Label en haut ──
        canvas.drawText(label, cx, cy - radius * 0.15f, labelPaint)

        // ── 5. Valeur au centre ──
        val activeColor = if (currentPercent <= lowThreshold) lowColor else arcColor
        valuePaint.color = activeColor
        canvas.drawText(valueText, cx, cy + radius * 0.22f, valuePaint)

        // ── 6. Unité en bas ──
        if (unit.isNotEmpty()) {
            canvas.drawText(unit, cx, cy + radius * 0.48f, unitPaint)
        }
    }
}
