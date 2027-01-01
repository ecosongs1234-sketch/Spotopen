package com.spotopen.s23.service

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.spotopen.s23.R
import com.spotopen.s23.data.SpotPrefs
import com.spotopen.s23.data.SpotStrings
import com.spotopen.s23.data.SystemHeadsUpHelper

/**
 * 상단 빠른 설정 패널(Quick Settings) SpotOpen 켜기/끄기 타일
 */
class SpotToggleTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val nextEnabled = !SpotPrefs.load(this).enabled
        SpotPrefs.saveBoolean(this, "enabled", nextEnabled)
        SystemHeadsUpHelper.syncWithServiceActive(this)
        DynamicIslandOverlayService.instance?.refreshOverlay(false)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val enabled = SpotPrefs.load(this).enabled
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_spot_toggle)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = "SpotOpen"
            tile.subtitle = if (enabled) SpotStrings.t(this, "켜짐", "On") else SpotStrings.t(this, "꺼짐", "Off")
        } else {
            tile.label = if (enabled) {
                SpotStrings.t(this, "SpotOpen 켜짐", "SpotOpen On")
            } else {
                SpotStrings.t(this, "SpotOpen 꺼짐", "SpotOpen Off")
            }
        }
        tile.updateTile()
    }
}
