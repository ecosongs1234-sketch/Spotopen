package com.spotopen.s23.service

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.spotopen.s23.R
import com.spotopen.s23.data.SamsungDedupHelper
import com.spotopen.s23.data.SpotPrefs

/**
 * 상단 빠른 설정 패널(Quick Settings) 삼성 알림 팝업 중복 방지 원클릭 타일
 */
class SpotDedupTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        if (!SamsungDedupHelper.hasWriteSecureSettings(this)) {
            Toast.makeText(this, "앱에서 ADB 1회 권한을 허용해 주세요", Toast.LENGTH_SHORT).show()
            syncTile()
            return
        }
        val nextSuppress = !SamsungDedupHelper.isHeadsUpSuppressed(this)
        val ok = SamsungDedupHelper.setHeadsUpSuppressed(this, nextSuppress)
        if (ok) {
            SpotPrefs.saveBoolean(this, "samsung_dedup_managed", nextSuppress)
            Toast.makeText(
                this,
                if (nextSuppress) "삼성 팝업 숨김 켜짐" else "삼성 팝업 다시 켜짐",
                Toast.LENGTH_SHORT,
            ).show()
        }
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val hasPerm = SamsungDedupHelper.hasWriteSecureSettings(this)
        val suppressed = SamsungDedupHelper.isHeadsUpSuppressed(this)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_spot_dedup)
        tile.state = when {
            !hasPerm -> Tile.STATE_UNAVAILABLE
            suppressed -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = "중복 방지"
            tile.subtitle = when {
                !hasPerm -> "권한 필요"
                suppressed -> "팝업 숨김"
                else -> "꺼짐"
            }
        } else {
            tile.label = when {
                !hasPerm -> "중복방지(권한)"
                suppressed -> "중복 방지 ON"
                else -> "중복 방지 OFF"
            }
        }
        tile.updateTile()
    }
}
