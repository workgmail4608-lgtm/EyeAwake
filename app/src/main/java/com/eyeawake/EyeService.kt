package com.eyeawake

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.service.quicksettings.TileService
import android.util.Log
import android.view.Display
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlin.math.abs

class EyeService : LifecycleService() {

    private var monitoringEnabled = false
    private lateinit var power: PowerManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private var provider: ProcessCameraProvider? = null
    private var lastCheck = 0L

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
    )

    // Camera runs only while the screen is on, to save battery.
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_ON && monitoringEnabled) startCamera()
            else stopCamera()
        }
    }

    @Suppress("DEPRECATION")
    override fun onCreate() {
        super.onCreate()
        monitoringEnabled = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
            .getBoolean(KEY_MONITORING_ENABLED, false)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "EyeAwake", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(NOTIFICATION_ID, buildNotification())

        power = getSystemService(PowerManager::class.java)
        // ON_AFTER_RELEASE restarts the normal screen timeout when we let go.
        wakeLock = power.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE,
            "eyeawake:screen"
        )
        wakeLock.setReferenceCounted(false)

        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        })
        if (monitoringEnabled && power.isInteractive) startCamera()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> setMonitoringEnabled(!monitoringEnabled)
            ACTION_SET_ENABLED -> setMonitoringEnabled(
                intent.getBooleanExtra(EXTRA_ENABLED, false)
            )
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun setMonitoringEnabled(enabled: Boolean) {
        monitoringEnabled = enabled
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
            .putBoolean(KEY_MONITORING_ENABLED, enabled)
            .apply()
        if (enabled && power.isInteractive) startCamera() else stopCamera()
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification())
        TileService.requestListeningState(
            this,
            ComponentName(this, EyeQuickSettingsTileService::class.java)
        )
    }

    private fun buildNotification(): Notification {
        val toggleIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, EyeService::class.java).setAction(ACTION_TOGGLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(if (monitoringEnabled) "EyeAwake is running" else "EyeAwake is paused")
            .setOngoing(true)
            .addAction(
                android.R.drawable.ic_media_pause,
                if (monitoringEnabled) "Pause monitoring" else "Resume monitoring",
                toggleIntent
            )
            .build()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (!power.isInteractive) return@addListener
            val cameras = future.get()
            provider = cameras
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(ContextCompat.getMainExecutor(this)) { analyze(it, analysis) }
            try {
                cameras.unbindAll()
                cameras.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
            } catch (e: Exception) {
                Log.e("EyeAwake", "Camera failed", e)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    private fun analyze(frame: ImageProxy, analysis: ImageAnalysis) {
        // Follow portrait/landscape so the face stays upright.
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            ?.let { analysis.targetRotation = it.rotation }

        val now = System.currentTimeMillis()
        val image = frame.image
        if (image == null || now - lastCheck < 700) {
            frame.close()
            return
        }
        lastCheck = now
        detector.process(InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees))
            .addOnSuccessListener { faces ->
                if (!power.isInteractive) return@addOnSuccessListener
                if (faces.any(::isLooking)) wakeLock.acquire(3000)
                else if (wakeLock.isHeld) wakeLock.release()
            }
            .addOnCompleteListener { frame.close() }
    }

    // Face turned toward the phone and at least one eye open.
    private fun isLooking(face: Face): Boolean {
        val facing = abs(face.headEulerAngleY) < 20 && abs(face.headEulerAngleX) < 25
        val eyesOpen = maxOf(
            face.leftEyeOpenProbability ?: 0f,
            face.rightEyeOpenProbability ?: 0f
        ) > 0.4f
        return facing && eyesOpen
    }

    private fun stopCamera() {
        provider?.unbindAll()
        if (wakeLock.isHeld) wakeLock.release()
    }

    override fun onDestroy() {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
            .putBoolean(KEY_MONITORING_ENABLED, false)
            .apply()
        TileService.requestListeningState(
            this,
            ComponentName(this, EyeQuickSettingsTileService::class.java)
        )
        unregisterReceiver(screenReceiver)
        stopCamera()
        detector.close()
        super.onDestroy()
    }

    companion object {
        const val ACTION_TOGGLE = "com.eyeawake.action.TOGGLE"
        const val ACTION_SET_ENABLED = "com.eyeawake.action.SET_ENABLED"
        const val EXTRA_ENABLED = "com.eyeawake.extra.ENABLED"
        const val PREFERENCES = "eyeawake"
        const val KEY_MONITORING_ENABLED = "monitoring_enabled"
        const val CHANNEL_ID = "eye"
        const val NOTIFICATION_ID = 1
    }
}
