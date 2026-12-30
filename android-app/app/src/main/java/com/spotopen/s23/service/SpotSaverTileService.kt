package com.spotopen.s23.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.spotopen.s23.data.SpotPrefs

/**
 * 상단 빠른 설정 패널(Quick Settings) 전체 배터리 절약 모드 타일 (#1)
 */
class SpotSaverTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val cfg = SpotPrefs.load(this)
        SpotPrefs.saveBoolean(this, "overall_battery_saver", !cfg.overallBatterySaver)
        DynamicIslandOverlayService.instance?.refreshOverlay(false)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val cfg = SpotPrefs.load(this)
        val active = SpotPrefs.isBatterySaverActive(this, cfg)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (active) "Spot 절약 ON" else "Spot 절약 OFF"
        tile.updateTile()
    }
}
