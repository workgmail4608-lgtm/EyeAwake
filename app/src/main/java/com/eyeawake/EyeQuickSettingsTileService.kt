package com.eyeawake

import android.Manifest
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class EyeQuickSettingsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val serviceRunning = isServiceRunning()
        val currentlyEnabled = getSharedPreferences(EyeService.PREFERENCES, MODE_PRIVATE)
            .getBoolean(EyeService.KEY_MONITORING_ENABLED, false)
        val enabled = !serviceRunning || !currentlyEnabled

        if (enabled && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            startActivityAndCollapse(
                Intent(this, StartActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(EyeService.EXTRA_ENABLED, true)
            )
            return
        }

        startForegroundService(
            Intent(this, EyeService::class.java)
                .setAction(EyeService.ACTION_SET_ENABLED)
                .putExtra(EyeService.EXTRA_ENABLED, enabled)
        )
    }

    @Suppress("DEPRECATION")
    private fun isServiceRunning(): Boolean {
        val manager = getSystemService(ActivityManager::class.java)
        return manager.getRunningServices(Int.MAX_VALUE).any {
            it.service.className == EyeService::class.java.name
        }
    }

    private fun updateTileState() {
        val enabled = getSharedPreferences(EyeService.PREFERENCES, MODE_PRIVATE)
            .getBoolean(EyeService.KEY_MONITORING_ENABLED, false)
        qsTile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        qsTile.label = "EyeAwake"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            qsTile.subtitle = if (enabled) "Monitoring" else "Paused"
        }
        qsTile.updateTile()
    }
}