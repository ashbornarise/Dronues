package com.dronecontroller.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Indicateur de direction (boussole) simplifié.
 * Affiche une rose des vents avec une aiguille orientée selon le cap.
 */
class CompassView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var currentHeading = 0f
    private var displayHeading = 0f
    private var animator: ValueAnimator? = null

    // ── Paints ──
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0D1526")
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1A2F55")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A4070")
        strokeWidth = 2f
        strokeCap = Paint.Cap.ROUND
    }

    private val cardinalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8899BB")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-bold", Typeface.BOLD)
    }

    private val northPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF1744")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-bold", Typeface.BOLD)
    }

    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E5FF")
        style = Paint.Style.FILL
    }

    private val needleShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0088AA")
        style = Paint.Style.FILL
        alpha = 100
    }

    private val headingTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E5FF")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-bold", Typeface.BOLD)
    }

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    private val cardinals = arrayOf("N", "E", "S", "O")

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cx = w / 2f
        cy = h / 2f
        radius = min(w, h) / 2f * 0.85f
        cardinalPaint.textSize = radius * 0.28f
        northPaint.textSize = radius * 0.28f
        headingTextPaint.textSize = radius * 0.32f
    }

    /**
     * Mettre à jour le cap en degrés (0 = Nord, 90 = Est).
     */
    fun setHeading(heading: Float) {
        val target = heading % 360f
        animator?.cancel()

        // Calculer le plus court chemin angulaire
        var delta = target - displayHeading
        if (delta > 180) delta -= 360
        if (delta < -180) delta += 360
        val from = displayHeading
        val to = from + delta

        animator = ValueAnimator.ofFloat(from, to).apply {
            duration = 300
            interpolator = LinearInterpolator()
            addUpdateListener {
                displayHeading = (it.animatedValue as Float) % 360f
                if (displayHeading < 0) displayHeading += 360f
                invalidate()
            }
            start()
        }
        currentHeading = target
    }

    override fun onDraw(canvas: Canvas) {
        // ── Fond ──
        canvas.drawCircle(cx, cy, radius, bgPaint)
        canvas.drawCircle(cx, cy, radius, borderPaint)

        // ── Rotation inverse (la rose tourne, le drone reste fixe) ──
        canvas.save()
        canvas.rotate(-displayHeading, cx, cy)

        // ── Graduations ──
        for (i in 0 until 36) {
            val angle = Math.toRadians((i * 10).toDouble())
            val inner = if (i % 9 == 0) radius * 0.65f else radius * 0.78f
            val outer = radius * 0.88f
            tickPaint.strokeWidth = if (i % 9 == 0) 3f else 1.5f
            canvas.drawLine(
                cx + (inner * sin(angle)).toFloat(),
                cy - (inner * cos(angle)).toFloat(),
                cx + (outer * sin(angle)).toFloat(),
                cy - (outer * cos(angle)).toFloat(),
                tickPaint
            )
        }

        // ── Lettres cardinales ──
        val textR = radius * 0.52f
        for (i in cardinals.indices) {
            val angle = Math.toRadians((i * 90).toDouble())
            val tx = cx + (textR * sin(angle)).toFloat()
            val ty = cy - (textR * cos(angle)).toFloat() + cardinalPaint.textSize * 0.35f
            val paint = if (i == 0) northPaint else cardinalPaint
            canvas.drawText(cardinals[i], tx, ty, paint)
        }

        canvas.restore()

        // ── Aiguille fixe (pointe vers le haut = direction du drone) ──
        val needleLen = radius * 0.35f
        val needleW = radius * 0.08f
        val path = Path().apply {
            moveTo(cx, cy - needleLen)             // pointe
            lineTo(cx - needleW, cy + needleLen * 0.2f)
            lineTo(cx + needleW, cy + needleLen * 0.2f)
            close()
        }
        canvas.drawPath(path, needleShadowPaint)
        canvas.drawPath(path, needlePaint)

        // ── Point central ──
        canvas.drawCircle(cx, cy, radius * 0.06f, needlePaint)

        // ── Texte du cap ──
        canvas.drawText("%.0f°".format(displayHeading), cx, cy + radius * 0.85f, headingTextPaint)
    }
}
