package com.spotopen.s23.service

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.spotopen.s23.data.SpotPrefs

data class SpotPayload(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val isSensitive: Boolean,
    val isMediaOrTimer: Boolean,
)

class SpotNotificationListener : NotificationListenerService() {

    private val otpRegex = Regex("""\b\d{4,8}\b""")

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val cfg = SpotPrefs.load(this)
        if (!cfg.enabled) return
        if (sbn.packageName == packageName) return

        // 화면 꺼짐 필터
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (cfg.hideWhenScreenOff && !pm.isInteractive) return

        // 방해 금지 모드 필터
        if (cfg.ignoreInDnd) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) return
        }

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val isMedia = notification.category == Notification.CATEGORY_TRANSPORT
        val isTimer = notification.category == Notification.CATEGORY_ALARM ||
            notification.category == Notification.CATEGORY_STOPWATCH
        val isCall = notification.category == Notification.CATEGORY_CALL

        // 제거할 수 없는 상주 알림 필터 (음악·타이머·통화 제외)
        if (cfg.ignorePersistent && !sbn.isClearable && !isMedia && !isTimer && !isCall) return

        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (rawTitle.isBlank() && rawText.isBlank()) return

        val sensitive = notification.visibility == Notification.VISIBILITY_SECRET ||
            rawText.contains("인증번호") ||
            rawText.contains("OTP", ignoreCase = true) ||
            (rawText.contains("인증") && otpRegex.containsMatchIn(rawText))

        val displayTitle = if (cfg.hideSensitiveContent && sensitive) "보안 알림" else rawTitle
        val displayText = if (cfg.hideSensitiveContent && sensitive) "민감한 콘텐츠 숨김" else rawText

        DynamicIslandOverlayService.instance?.pushNotification(
            SpotPayload(
                key = sbn.key,
                packageName = sbn.packageName,
                title = displayTitle,
                text = displayText,
                isSensitive = sensitive,
                isMediaOrTimer = isMedia || isTimer || isCall,
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        DynamicIslandOverlayService.instance?.removeNotification(sbn.key)
    }
}
