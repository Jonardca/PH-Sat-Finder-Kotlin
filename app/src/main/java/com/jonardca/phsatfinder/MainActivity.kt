package com.jonardca.phsatfinder

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.hardware.*
import android.hardware.camera2.*
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.*
import android.view.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity(), SensorEventListener, LocationListener {

    private lateinit var sensorManager: SensorManager
    private var rotationSensor: Sensor? = null
    private lateinit var locationManager: LocationManager
    private lateinit var satCanvasView: SatFinderCanvasView
    private lateinit var textureView: TextureView

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var smoothAzimuth = 0f
    private var smoothElevation = 0f
    private val satButtons = mutableListOf<Button>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = FrameLayout(this)
        textureView = TextureView(this).apply { visibility = View.GONE }
        satCanvasView = SatFinderCanvasView(this)

        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        satCanvasView.onLockedStateChanged = { locked ->
            if (locked) {
                vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }

        val topContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 32, 24, 12)
        }

        val networkRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 4f
        }

        val shortNames = listOf("CIGNAL", "GSAT 5A", "GSAT 7", "SKY/ABS2")
        SatelliteMath.PH_SATELLITES.forEachIndexed { index, sat ->
            val btn = Button(this).apply {
                text = shortNames.getOrElse(index) { sat.provider }
                textSize = 11f
                setPadding(4, 8, 4, 8)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(4, 0, 4, 0)
                }
                setOnClickListener {
                    satCanvasView.targetSatellite = sat
                    updateSelectedButton(index)
                    recalculateTarget()
                }
            }
            satButtons.add(btn)
            networkRow.addView(btn)
        }
        updateSelectedButton(0)
