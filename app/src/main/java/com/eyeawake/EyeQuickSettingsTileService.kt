package com.eyeawake

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.os.Build

class EyeQuickSettingsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val enabled = !getSharedPreferences(EyeService.PREFERENCES, MODE_PRIVATE)
            .getBoolean(EyeService.KEY_MONITORING_ENABLED, false)
        qsTile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            qsTile.subtitle = if (enabled) "Monitoring" else "Paused"
        }
        qsTile.updateTile()

        startForegroundService(
            android.content.Intent(this, EyeService::class.java)
                .setAction(EyeService.ACTION_SET_ENABLED)
                .putExtra(EyeService.EXTRA_ENABLED, enabled)
        )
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