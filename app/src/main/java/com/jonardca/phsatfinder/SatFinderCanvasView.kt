package com.jonardca.phsatfinder

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.abs

class SatFinderCanvasView(context: Context) : View(context) {

    var currentAzimuth: Float = 0f
    var currentElevation: Float = 0f
    var currentRoll: Float = 0f

    var targetSatellite: SatelliteTarget = SatelliteMath.PH_SATELLITES[0]
    var alignment: DishAlignment = SatelliteMath.calculateAlignment(8.4542, 124.6319, 108.2) // Default CDO coords hanggang mag-lock GPS
    var gpsStatus: String = "GPS: Searching (Default CDO)..."
    var isCameraMode: Boolean = false

    private val bgPaint = Paint().apply { color = Color.parseColor("#0D1117") }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#30363D")
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF5252")
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 42f
        typeface = Typeface.MONOSPACE
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8B949E")
        textSize = 32f
        typeface = Typeface.MONOSPACE
    }

    var onLockedStateChanged: ((Boolean) -> Unit)? = null
    private var wasLocked = false

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f

        if (!isCameraMode) {
            canvas.drawRect(0f, 0f, w, h, bgPaint)
        }

        // Compute angular differences (-180 to +180)
        var diffAz = ((alignment.azimuth.toFloat() - currentAzimuth + 540f) % 360f) - 180f
        val diffEl = alignment.elevation.toFloat() - currentElevation

        val isLocked = abs(diffAz) < 2.5f && abs(diffEl) < 2.5f
        if (isLocked != wasLocked) {
            wasLocked = isLocked
            onLockedStateChanged?.invoke(isLocked)
        }

        val activeColor = if (isLocked) Color.parseColor("#00E676") else Color.parseColor("#FF5252")
        targetPaint.color = activeColor
        crosshairPaint.color = if (isLocked) Color.parseColor("#00E676") else Color.WHITE

        // Outer Radar Rings
        val radius = w * 0.36f
        canvas.drawCircle(cx, cy, radius, ringPaint)
        canvas.drawCircle(cx, cy, radius * 0.5f, ringPaint)

        // Center Crosshair
        canvas.drawLine(cx - 60f, cy, cx + 60f, cy, crosshairPaint)
        canvas.drawLine(cx, cy - 60f, cx, cy + 60f, crosshairPaint)
        canvas.drawCircle(cx, cy, 45f, crosshairPaint)

        // Satellite Target Ball position (8 pixels per degree)
        val pxPerDeg = 8f
        val targetX = (cx + diffAz * pxPerDeg).coerceIn(cx - radius, cx + radius)
        val targetY = (cy - diffEl * pxPerDeg).coerceIn(cy - radius, cy + radius)

        canvas.drawCircle(targetX, targetY, 28f, targetPaint)

        // Top HUD Info
        val pad = 48f
        textPaint.color = Color.parseColor("#58A6FF")
        canvas.drawText("${targetSatellite.provider} - ${targetSatellite.name}", pad, 170f, textPaint)
        canvas.drawText(gpsStatus, pad, 220f, subTextPaint)

        // Bottom Telemetry Panel
        val bottomY = h - 260f
        textPaint.color = activeColor
        val statusLabel = if (isLocked) "LOCKED! SIGNAL ALIGNED" else "MOVE DISH TOWARD DOT"
        canvas.drawText(statusLabel, pad, bottomY, textPaint)

        textPaint.color = Color.WHITE
        canvas.drawText(
            String.format("AZIMUTH  : %.1f° (Target: %.1f°)", currentAzimuth, alignment.azimuth),
            pad, bottomY + 55f, textPaint
        )
        canvas.drawText(
            String.format("ELEVATION: %.1f° (Target: %.1f°)", currentElevation, alignment.elevation),
            pad, bottomY + 110f, textPaint
        )
        canvas.drawText(
            String.format("LNB SKEW : %.1f° | TILT: %.1f°", alignment.lnbSkew, currentRoll),
            pad, bottomY + 165f, textPaint
        )
    }
}
