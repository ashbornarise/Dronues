package com.dronecontroller.ui

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/**
 * Joystick virtuel amélioré avec effet de glow, graduations et indicateur de position.
 */
class JoystickView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // ── Callbacks ──
    var onMove: ((x: Float, y: Float) -> Unit)? = null
    var onRelease: (() -> Unit)? = null

    // ── Verrouillage d'axes ──
    var lockHorizontal = false
    var lockVertical = false

    // ── Position du stick ──
    private var stickX = 0f
    private var stickY = 0f
    private var activePointerId = -1
    private var isActive = false

    // ── Dimensions ──
    private var centerX = 0f
    private var centerY = 0f
    private var baseRadius = 0f
    private var stickRadius = 0f

    // ── Paints ──
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0D1930")
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E3A6E")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val borderActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3D5AFE")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }

    private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#152040")
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }

    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E3A6E")
        alpha = 80
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }

    private val stickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val stickBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#5C7CFA")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        maskFilter = BlurMaskFilter(25f, BlurMaskFilter.Blur.NORMAL)
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E3A6E")
        strokeWidth = 2f
        strokeCap = Paint.Cap.ROUND
    }

    private val posIndicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E5FF")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("monospace", Typeface.NORMAL)
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        centerX = w / 2f
        centerY = h / 2f
        baseRadius = min(w, h) / 2f * 0.88f
        stickRadius = baseRadius * 0.30f
        posIndicatorPaint.textSize = baseRadius * 0.12f
    }

    override fun onDraw(canvas: Canvas) {
        // ── Fond ──
        canvas.drawCircle(centerX, centerY, baseRadius, basePaint)
        canvas.drawCircle(centerX, centerY, baseRadius,
            if (isActive) borderActivePaint else borderPaint)

        // ── Anneaux concentriques ──
        canvas.drawCircle(centerX, centerY, baseRadius * 0.5f, innerRingPaint)
        canvas.drawCircle(centerX, centerY, baseRadius * 0.25f, innerRingPaint)

        // ── Réticule ──
        canvas.drawLine(centerX - baseRadius, centerY, centerX + baseRadius, centerY, crossPaint)
        canvas.drawLine(centerX, centerY - baseRadius, centerX, centerY + baseRadius, crossPaint)

        // ── Graduations (8 ticks sur le cercle) ──
        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45).toDouble())
            if (i % 2 == 0) continue // skip cross directions (already drawn)
            val inner = baseRadius * 0.90f
            val outer = baseRadius * 0.98f
            canvas.drawLine(
                centerX + (inner * kotlin.math.cos(angle)).toFloat(),
                centerY + (inner * kotlin.math.sin(angle)).toFloat(),
                centerX + (outer * kotlin.math.cos(angle)).toFloat(),
                centerY + (outer * kotlin.math.sin(angle)).toFloat(),
                tickPaint
            )
        }

        // ── Glow du stick quand actif ──
        if (isActive) {
            glowPaint.color = Color.parseColor("#3D5AFE")
            glowPaint.alpha = 60
            canvas.drawCircle(centerX + stickX, centerY + stickY, stickRadius * 1.4f, glowPaint)
        }

        // ── Stick ──
        val dist = hypot(stickX, stickY) / baseRadius
        val gradient = RadialGradient(
            centerX + stickX, centerY + stickY, stickRadius,
            Color.parseColor("#4A6CF7"),
            Color.parseColor("#2A3F8F"),
            Shader.TileMode.CLAMP
        )
        stickPaint.shader = gradient
        stickPaint.alpha = (180 + (75 * dist)).toInt().coerceIn(0, 255)
        canvas.drawCircle(centerX + stickX, centerY + stickY, stickRadius, stickPaint)
        stickBorderPaint.alpha = if (isActive) 255 else 120
        canvas.drawCircle(centerX + stickX, centerY + stickY, stickRadius, stickBorderPaint)

        // ── Point central du stick ──
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            alpha = if (isActive) 200 else 80
        }
        canvas.drawCircle(centerX + stickX, centerY + stickY, stickRadius * 0.08f, dotPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                if (activePointerId == -1) {
                    activePointerId = event.getPointerId(idx)
                    isActive = true
                    updateStick(event, idx)
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx != -1) updateStick(event, idx)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val idx = event.actionIndex
                if (event.getPointerId(idx) == activePointerId) {
                    resetStick()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateStick(event: MotionEvent, pointerIndex: Int) {
        val dx = if (lockHorizontal) 0f else event.getX(pointerIndex) - centerX
        val dy = if (lockVertical) 0f else event.getY(pointerIndex) - centerY
        val dist = hypot(dx, dy)
        val maxDist = baseRadius - stickRadius

        if (dist > maxDist) {
            stickX = dx / dist * maxDist
            stickY = dy / dist * maxDist
        } else {
            stickX = dx
            stickY = dy
        }

        invalidate()
        onMove?.invoke(stickX / maxDist, stickY / maxDist)
    }

    private fun resetStick() {
        activePointerId = -1
        isActive = false
        stickX = 0f
        stickY = 0f
        invalidate()
        onRelease?.invoke()
    }
}
