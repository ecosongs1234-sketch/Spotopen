package com.spotopen.s23.data

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * 삼성 One UI 기본 플로팅 팝업(heads-up) 원클릭 숨김/복원 헬퍼
 * - WRITE_SECURE_SETTINGS 권한이 1회 허용(ADB 또는 Shizuku)되어 있으면
 *   방해금지(DND) 아이콘이나 무음 부작용 없이 상단 팝업만 즉시 켜고 끌 수 있습니다.
 * - 알림창(상태바 내려서 보는 목록)에는 모든 알림이 정상 유지됩니다.
 */
object SamsungDedupHelper {
    const val ADB_COMMAND = "adb shell pm grant com.spotopen.s23 android.permission.WRITE_SECURE_SETTINGS"
    private const val HEADS_UP_KEY = "heads_up_notifications_enabled"

    fun hasWriteSecureSettings(context: Context): Boolean {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
    }

    /** 시스템 헤드업 팝업이 현재 꺼져(중복 방지 ON) 있는지 읽기 (별도 권한 불필요) */
    fun isHeadsUpSuppressed(context: Context): Boolean {
        return runCatching {
            Settings.Global.getInt(context.contentResolver, HEADS_UP_KEY, 1) == 0
        }.getOrDefault(false)
    }

    /** 원클릭으로 헤드업 팝업 숨김(true) / 복원(false) 적용 */
    fun setHeadsUpSuppressed(context: Context, suppress: Boolean): Boolean {
        if (!hasWriteSecureSettings(context)) return false
        return runCatching {
            Settings.Global.putInt(context.contentResolver, HEADS_UP_KEY, if (suppress) 0 else 1)
        }.getOrDefault(false)
    }

    fun copyAdbCommand(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("SpotOpen ADB", ADB_COMMAND))
            true
        }.getOrDefault(false)
    }

    /** SpotOpen 전체 켜기/끄기 전환 시 삼성 팝업 자동 복구/재적용 */
    fun syncOnSpotToggle(context: Context, spotEnabled: Boolean) {
        val cfg = SpotPrefs.load(context)
        if (!cfg.samsungDedupAutoRestore || !cfg.samsungDedupManaged) return
        if (!hasWriteSecureSettings(context)) return
        setHeadsUpSuppressed(context, suppress = spotEnabled)
    }
}
