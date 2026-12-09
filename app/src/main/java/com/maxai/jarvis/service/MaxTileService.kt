package com.maxai.jarvis.service

import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Handler
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.maxai.jarvis.R
import com.maxai.jarvis.util.ServiceUtils
import timber.log.Timber

/**
 * Quick Settings Tile: Provides a quick toggle for the user to activate MAX AI
 * from the Android notification drop-down from anywhere in the OS.
 */
class MaxTileService : TileService() {

    override fun onClick() {
        super.onClick()
        Timber.d("MaxTileService: Tile clicked, sending ACTIVATE_LISTENER broadcast")
        
        // Temporarily highlight the tile
        val tile = qsTile
        if (tile != null) {
            tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_max_ai)
            tile.state = Tile.STATE_ACTIVE
            tile.updateTile()
        }

        // Send broadcast to AccessibilityService to trigger listening state
        val intent = Intent("com.maxai.jarvis.ACTIVATE_LISTENER").apply {
            setPackage(packageName)
        }
        sendBroadcast(intent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
        
        // Reset tile state back to inactive shortly after
        Handler(mainLooper).postDelayed({
            if (qsTile != null) {
                qsTile.icon = Icon.createWithResource(this, R.drawable.ic_qs_max_ai)
                qsTile.state = Tile.STATE_INACTIVE
                qsTile.updateTile()
            }
        }, 1000)
    }

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile
        if (tile != null) {
            tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_max_ai)
            tile.state = Tile.STATE_INACTIVE
            tile.updateTile()
        }
    }
}
