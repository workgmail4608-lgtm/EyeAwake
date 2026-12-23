package com.eyeawake

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class StartActivity : Activity() {
    private lateinit var statusText: TextView
    private lateinit var toggleButton: Button
    private var monitoringEnabled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("stop", false)) {
            stopService(Intent(this, EyeService::class.java))
            finish()
            return
        }

        statusText = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
        }
        toggleButton = Button(this)
        toggleButton.setOnClickListener {
            if (monitoringEnabled) {
                stopService(Intent(this, EyeService::class.java))
                monitoringEnabled = false
                updateStatus()
            } else {
                startMonitoring()
            }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            addView(TextView(this@StartActivity).apply {
                text = "EyeAwake"
                textSize = 24f
                gravity = Gravity.CENTER
            })
            addView(statusText)
            addView(toggleButton)
        })

        monitoringEnabled = getSharedPreferences(EyeService.PREFERENCES, MODE_PRIVATE)
            .getBoolean(EyeService.KEY_MONITORING_ENABLED, false)
        updateStatus()
        if (intent.getBooleanExtra(EyeService.EXTRA_ENABLED, true)) startMonitoring()
    }

    private fun startMonitoring() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            statusText.text = "Camera access is required to monitor your screen."
            requestPermissions(arrayOf(Manifest.permission.CAMERA), CAMERA_PERMISSION_REQUEST)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                NOTIFICATION_PERMISSION_REQUEST
            )
        }

        startForegroundService(
            Intent(this, EyeService::class.java)
                .setAction(EyeService.ACTION_SET_ENABLED)
                .putExtra(EyeService.EXTRA_ENABLED, true)
        )
        monitoringEnabled = true
        updateStatus()
    }

    @Deprecated("Deprecated in Android")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                startMonitoring()
            } else {
                statusText.text = "Allow camera access, then tap Start monitoring."
                monitoringEnabled = false
                updateStatus()
            }
        }
    }

    private fun updateStatus() {
        statusText.text = if (monitoringEnabled) "Monitoring is on" else "Monitoring is off"
        toggleButton.text = if (monitoringEnabled) "Stop monitoring" else "Start monitoring"
    }

    private companion object {
        const val CAMERA_PERMISSION_REQUEST = 1
        const val NOTIFICATION_PERMISSION_REQUEST = 2
    }
}
