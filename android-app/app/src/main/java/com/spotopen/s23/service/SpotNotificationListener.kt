package com.spotopen.s23.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.spotopen.s23.data.SpotPrefs

data class SpotAction(
    val title: String,
    val intent: PendingIntent?,
)

data class SpotPayload(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timeLabel: String,
    val isSensitive: Boolean,
    val isMedia: Boolean,
    val isTimer: Boolean,
    val isCall: Boolean,
    val largeIcon: Bitmap?,
    val appIcon: Bitmap?,
    val contentIntent: PendingIntent?,
    val actions: List<SpotAction>,
    val accentColor: Int,
    val isClearable: Boolean,
    val silentUpdate: Boolean = false,
)

class SpotNotificationListener : NotificationListenerService() {

    private val otpRegex = Regex("""\b\d{4,8}\b""")
    private val lastAlertByPkg = mutableMapOf<String, Long>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        instance = null
        super.onListenerDisconnected()
    }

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

        val category = notification.category
        val isMedia = category == Notification.CATEGORY_TRANSPORT ||
            extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
        val isTimer = category == Notification.CATEGORY_ALARM ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && category == Notification.CATEGORY_STOPWATCH)
        val isCall = category == Notification.CATEGORY_CALL

        // 제거할 수 없는 상주 알림 필터 (음악·타이머·통화 제외)
        if (cfg.ignorePersistent && !sbn.isClearable && !isMedia && !isTimer && !isCall) return

        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawText = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (rawTitle.isBlank() && rawText.isBlank()) return

        // 실험실: 단톡방/도배 알림 쿨다운 체크 (음악·타이머·통화 제외)
        val now = System.currentTimeMillis()
        val lastAt = lastAlertByPkg[sbn.packageName] ?: 0L
        val isMutedByCooldown = !isMedia && !isTimer && !isCall &&
            cfg.labSpamCooldownSec > 0 &&
            (now - lastAt) < (cfg.labSpamCooldownSec * 1000L)
        if (!isMutedByCooldown) {
            lastAlertByPkg[sbn.packageName] = now
        }

        val appName = runCatching {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(sbn.packageName.substringAfterLast('.'))

        val baseSensitive = notification.visibility == Notification.VISIBILITY_SECRET ||
            rawText.contains("인증번호") ||
            rawText.contains("OTP", ignoreCase = true) ||
            (rawText.contains("인증") && otpRegex.containsMatchIn(rawText))
        val strictSensitive = cfg.labStrictPrivacy && (
            rawText.contains("비밀번호") ||
                rawText.contains("계좌") ||
                rawText.contains("카드번호") ||
                rawText.contains("password", ignoreCase = true) ||
                rawText.contains("verification", ignoreCase = true)
            )
        val sensitive = baseSensitive || strictSensitive

        val shouldHide = (cfg.hideSensitiveContent || cfg.labStrictPrivacy) && sensitive
        val displayTitle = if (shouldHide) appName else rawTitle
        val displayText = if (shouldHide) "민감한 콘텐츠 보호됨" else rawText

        val appIconBitmap = runCatching {
            drawableToBitmap(packageManager.getApplicationIcon(sbn.packageName), 96)
        }.getOrNull()

        val largeIconBitmap = if (cfg.hideSensitiveContent && sensitive) {
            null
        } else {
            extractLargeIcon(notification)
        }

        val rawActions = notification.actions
            ?.mapNotNull { action ->
                val label = action.title?.toString()?.trim().orEmpty()
                if (label.isEmpty()) null else SpotAction(label, action.actionIntent)
            }
            .orEmpty()

        val actions = if (isMedia && rawActions.size > 3) {
            val prev = rawActions.firstOrNull { a ->
                val l = a.title.lowercase()
                l.contains("prev") || l.contains("이전") || l.contains("rewind") || l.contains("되감")
            }
            val toggle = rawActions.firstOrNull { a ->
                val l = a.title.lowercase()
                l.contains("pause") || l.contains("play") || l.contains("일시정지") || l.contains("재생") || l.contains("정지")
            }
            val next = rawActions.firstOrNull { a ->
                val l = a.title.lowercase()
                l.contains("next") || l.contains("다음") || l.contains("skip") || l.contains("forward")
            }
            listOfNotNull(prev, toggle, next).ifEmpty { rawActions.take(3) }
        } else {
            rawActions.take(3)
        }

        val timeFormat = android.text.format.DateFormat.format("HH:mm", sbn.postTime).toString()
        val accent = if (notification.color != Notification.COLOR_DEFAULT) {
            notification.color or 0xFF000000.toInt()
        } else {
            0xFF5B9FD3.toInt()
        }

        DynamicIslandOverlayService.instance?.pushNotification(
            SpotPayload(
                key = sbn.key,
                packageName = sbn.packageName,
                appName = appName,
                title = displayTitle,
                text = displayText,
                timeLabel = timeFormat,
                isSensitive = sensitive,
                isMedia = isMedia,
                isTimer = isTimer,
                isCall = isCall,
                largeIcon = largeIconBitmap,
                appIcon = appIconBitmap,
                contentIntent = notification.contentIntent,
                actions = actions,
                accentColor = accent,
                isClearable = sbn.isClearable,
                silentUpdate = isMutedByCooldown,
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        DynamicIslandOverlayService.instance?.removeNotification(sbn.key)
    }

    private fun extractLargeIcon(notification: Notification): Bitmap? {
        return runCatching {
            val icon: Icon? = notification.getLargeIcon()
            val drawable: Drawable? = icon?.loadDrawable(this)
            drawable?.let { drawableToBitmap(it, 128) }
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bmp
    }

    companion object {
        @Volatile
        var instance: SpotNotificationListener? = null
    }
}
