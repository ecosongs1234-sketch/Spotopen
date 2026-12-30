package com.spotopen.s23.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.spotopen.s23.data.SamsungDedupHelper
import com.spotopen.s23.data.SpotPrefs

/**
 * 상단 빠른 설정 패널(Quick Settings) 원탭 SpotOpen 켜기/끄기 타일 (#1)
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
        SamsungDedupHelper.syncOnSpotToggle(this, nextEnabled)
        DynamicIslandOverlayService.instance?.refreshOverlay(false)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val enabled = SpotPrefs.load(this).enabled
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (enabled) "SpotOpen 켜짐" else "SpotOpen 꺼짐"
        tile.updateTile()
    }
}
