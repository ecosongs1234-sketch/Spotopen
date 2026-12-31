package com.spotopen.s23.service

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.spotopen.s23.R
import com.spotopen.s23.data.SpotPrefs
import com.spotopen.s23.data.SpotStrings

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
            tile.label = SpotStrings.t(this, "Spot 절약", "Spot Saver")
            tile.subtitle = if (active) SpotStrings.t(this, "작동 중", "Active") else SpotStrings.t(this, "꺼짐", "Off")
        } else {
            tile.label = if (active) {
                SpotStrings.t(this, "Spot 절약 ON", "Spot Saver On")
            } else {
                SpotStrings.t(this, "Spot 절약 OFF", "Spot Saver Off")
            }
        }
        tile.updateTile()
    }
}
