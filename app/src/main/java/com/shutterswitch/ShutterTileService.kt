package com.shutterswitch

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat

class ShutterTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val isRunning = WakeLockService.isServiceRunning.value
        val intent = Intent(this, WakeLockService::class.java)

        if (isRunning) {
            stopService(intent)
        } else {
            ContextCompat.startForegroundService(this, intent)
        }

        updateTileState(!isRunning)
    }

    private fun updateTileState(forcedState: Boolean? = null) {
        val tile = qsTile ?: return
        val isRunning = forcedState ?: WakeLockService.isServiceRunning.value

        tile.state = if (isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "No Sleep"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (isRunning) "On" else "Off"
        }
        tile.updateTile()
    }
}
