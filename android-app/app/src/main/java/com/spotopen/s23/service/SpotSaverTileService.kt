package com.spotopen.s23.service

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.spotopen.s23.R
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
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_spot_saver)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = "Spot 절약"
            tile.subtitle = if (active) "작동 중" else "꺼짐"
        } else {
            tile.label = if (active) "Spot 절약 ON" else "Spot 절약 OFF"
        }
        tile.updateTile()
    }
}
