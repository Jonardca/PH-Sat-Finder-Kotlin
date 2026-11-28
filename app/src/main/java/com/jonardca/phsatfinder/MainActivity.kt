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

        val camRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(4, 12, 4, 0)
        }

        val btnCameraToggle = Button(this).apply {
            text = "SKY CAM: OFF"
            textSize = 12f
            setBackgroundColor(Color.parseColor("#21262D"))
            setTextColor(Color.parseColor("#58A6FF"))
            setOnClickListener {
                val enable = !satCanvasView.isCameraMode
                if (enable && ActivityCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.CAMERA), 102)
                    return@setOnClickListener
                }
                satCanvasView.isCameraMode = enable
                text = if (enable) "SKY CAM: ON" else "SKY CAM: OFF"
                textureView.visibility = if (enable) View.VISIBLE else View.GONE
                if (enable) startCameraPreview() else stopCameraPreview()
                satCanvasView.invalidate()
            }
        }
        camRow.addView(btnCameraToggle)
        topContainer.addView(networkRow)
        topContainer.addView(camRow)

        root.addView(textureView)
        root.addView(satCanvasView)
        root.addView(topContainer)
        setContentView(root)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        requestPermissionsAndStartGps()
    }

    private fun updateSelectedButton(selectedIndex: Int) {
        satButtons.forEachIndexed { idx, btn ->
            if (idx == selectedIndex) {
                btn.setBackgroundColor(Color.parseColor("#1F6FEB"))
                btn.setTextColor(Color.WHITE)
            } else {
                btn.setBackgroundColor(Color.parseColor("#21262D"))
                btn.setTextColor(Color.parseColor("#8B949E"))
            }
        }
    }

    private fun requestPermissionsAndStartGps() {
        val perms = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.CAMERA)
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, perms, 101)
            return
        }
        try {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 5f, this)
            locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { onLocationChanged(it) }
        } catch (_: Exception) {}
    }

    private var lastLat = 8.4542
    private var lastLon = 124.6319

    override fun onLocationChanged(location: Location) {
        lastLat = location.latitude
        lastLon = location.longitude
        satCanvasView.gpsStatus = String.format("GPS LOCKED: %.4f°N, %.4f°E", lastLat, lastLon)
        recalculateTarget()
    }

    private fun recalculateTarget() {
        val sat = satCanvasView.targetSatellite
        satCanvasView.alignment = SatelliteMath.calculateAlignment(lastLat, lastLon, sat.orbitalLongitude)
        satCanvasView.invalidate()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            val rotMatrix = FloatArray(9)
            val remappedMatrix = FloatArray(9)
            val orientation = FloatArray(3)
            SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
            SensorManager.remapCoordinateSystem(rotMatrix, SensorManager.AXIS_X, SensorManager.AXIS_Z, remappedMatrix)
            SensorManager.getOrientation(remappedMatrix, orientation)

            val rawAzimuth = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
            val rawElevation = (-Math.toDegrees(orientation[1].toDouble())).toFloat()
            val roll = Math.toDegrees(orientation[2].toDouble()).toFloat()

            val alpha = 0.15f
            val azDelta = ((rawAzimuth - smoothAzimuth + 540f) % 360f) - 180f
            smoothAzimuth = (smoothAzimuth + alpha * azDelta + 360f) % 360f
            smoothElevation += alpha * (rawElevation - smoothElevation)

            satCanvasView.currentAzimuth = smoothAzimuth
            satCanvasView.currentElevation = smoothElevation
            satCanvasView.currentRoll = roll
            satCanvasView.invalidate()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun startCameraPreview() {
        if (!textureView.isAvailable) {
            textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = openCamera()
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture) = true
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
        } else openCamera()
    }

    private fun openCamera() {
        val manager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val camId = manager.cameraIdList.firstOrNull() ?: return
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        manager.openCamera(camId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                cameraDevice = camera
                val surface = Surface(textureView.surfaceTexture)
                val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }
                camera.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        session.setRepeatingRequest(builder.build(), null, null)
                    }
                    override fun onConfigureFailed(session: CameraCaptureSession) {}
                }, null)
            }
            override fun onDisconnected(camera: CameraDevice) { camera.close() }
            override fun onError(camera: CameraDevice, error: Int) { camera.close() }
        }, null)
    }

    private fun stopCameraPreview() {
        captureSession?.close(); captureSession = null
        cameraDevice?.close(); cameraDevice = null
    }

    override fun onResume() {
        super.onResume()
        rotationSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        stopCameraPreview()
    }
}
