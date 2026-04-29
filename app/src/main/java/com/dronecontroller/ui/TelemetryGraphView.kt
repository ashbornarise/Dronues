package com.dronecontroller.ui

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

/**
 * Graphique temps réel affichant deux courbes (vitesse et altitude)
 * sur une fenêtre glissante de ~30 secondes.
 */
class TelemetryGraphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // ── Données ──
    private var speedData: List<Float> = emptyList()
    private var altitudeData: List<Float> = emptyList()
    private var timestamps: List<Long> = emptyList()

    // ── Configuration ──
    var speedColor: Int = Color.parseColor("#00E5FF")
    var altitudeColor: Int = Color.parseColor("#FFD600")
    var maxSpeed: Float = 50f    // km/h
    var maxAltitude: Float = 100f // m

    // ── Paints ──
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1A2744")
        strokeWidth = 1f
        style = Paint.Style.STROKE
    }

    private val speedLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = speedColor
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val altitudeLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = altitudeColor
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val speedFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val altitudeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#667788")
        textSize = 20f
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    private val legendSpeedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = speedColor
        textSize = 22f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val legendAltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = altitudeColor
        textSize = 22f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    // ── Paths réutilisables ──
    private val speedPath = Path()
    private val altitudePath = Path()
    private val speedFillPath = Path()
    private val altitudeFillPath = Path()

    // ── Marges ──
    private val marginLeft = 10f
    private val marginRight = 10f
    private val marginTop = 30f
    private val marginBottom = 10f

    /**
     * Met à jour les données du graphique.
     */
    fun setData(speeds: List<Float>, altitudes: List<Float>, times: List<Long>) {
        speedData = speeds
        altitudeData = altitudes
        timestamps = times
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val plotLeft = marginLeft
        val plotRight = w - marginRight
        val plotTop = marginTop
        val plotBottom = h - marginBottom
        val plotW = plotRight - plotLeft
        val plotH = plotBottom - plotTop

        // ── Grille ──
        val gridRows = 4
        val gridCols = 6
        for (i in 0..gridRows) {
            val y = plotTop + plotH * i / gridRows
            canvas.drawLine(plotLeft, y, plotRight, y, gridPaint)
        }
        for (i in 0..gridCols) {
            val x = plotLeft + plotW * i / gridCols
            canvas.drawLine(x, plotTop, x, plotBottom, gridPaint)
        }

        // ── Légende ──
        canvas.drawText("● VIT", plotLeft + 4f, marginTop - 8f, legendSpeedPaint)
        canvas.drawText("● ALT", plotLeft + 90f, marginTop - 8f, legendAltPaint)

        val n = speedData.size
        if (n < 2) return

        // ── Construire les paths ──
        speedPath.reset()
        altitudePath.reset()
        speedFillPath.reset()
        altitudeFillPath.reset()

        for (i in 0 until n) {
            val x = plotLeft + plotW * i / (n - 1).toFloat()
            val sY = plotBottom - (speedData[i].coerceIn(0f, maxSpeed) / maxSpeed) * plotH
            val aY = plotBottom - (altitudeData[i].coerceIn(0f, maxAltitude) / maxAltitude) * plotH

            if (i == 0) {
                speedPath.moveTo(x, sY)
                altitudePath.moveTo(x, aY)
                speedFillPath.moveTo(x, plotBottom)
                speedFillPath.lineTo(x, sY)
                altitudeFillPath.moveTo(x, plotBottom)
                altitudeFillPath.lineTo(x, aY)
            } else {
                speedPath.lineTo(x, sY)
                altitudePath.lineTo(x, aY)
                speedFillPath.lineTo(x, sY)
                altitudeFillPath.lineTo(x, aY)
            }
        }

        // Fermer les fill paths
        val lastX = plotLeft + plotW
        speedFillPath.lineTo(lastX, plotBottom)
        speedFillPath.close()
        altitudeFillPath.lineTo(lastX, plotBottom)
        altitudeFillPath.close()

        // ── Gradient fills ──
        speedFillPaint.shader = LinearGradient(
            0f, plotTop, 0f, plotBottom,
            Color.argb(50, 0, 229, 255),
            Color.argb(0, 0, 229, 255),
            Shader.TileMode.CLAMP
        )
        altitudeFillPaint.shader = LinearGradient(
            0f, plotTop, 0f, plotBottom,
            Color.argb(40, 255, 214, 0),
            Color.argb(0, 255, 214, 0),
            Shader.TileMode.CLAMP
        )

        // ── Dessiner ──
        canvas.drawPath(altitudeFillPath, altitudeFillPaint)
        canvas.drawPath(speedFillPath, speedFillPaint)
        canvas.drawPath(altitudePath, altitudeLinePaint)
        canvas.drawPath(speedPath, speedLinePaint)
    }
}
