package com.spotopen.s23.service

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.LruCache
import com.spotopen.s23.data.SpotPrefs

data class SpotAction(
    val title: String,
    val intent: PendingIntent?,
)

data class SpotReplyAction(
    val label: String,
    val remoteInput: RemoteInput,
    val intent: PendingIntent,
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
    val mediaToken: MediaSession.Token? = null,
    val isMediaPlaying: Boolean = true,
    val replyAction: SpotReplyAction? = null,
    val isRecording: Boolean = false,
    val isHotspot: Boolean = false,
    val isFlashlight: Boolean = false,
    val chronometerStartMs: Long = 0L,
)

class SpotNotificationListener : NotificationListenerService() {

    private val otpRegex = Regex("""\b\d{4,8}\b""")
    private val lastAlertByPkg = mutableMapOf<String, Long>()
    private val appIconCache = LruCache<String, Bitmap>(24)
    private val appNameCache = LruCache<String, String>(32)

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
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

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
        val mediaToken = extractMediaToken(extras)
        val isMedia = category == Notification.CATEGORY_TRANSPORT || mediaToken != null
        val isTimer = category == Notification.CATEGORY_ALARM ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && category == Notification.CATEGORY_STOPWATCH)
        val isCall = category == Notification.CATEGORY_CALL

        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawText = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()

        val lowerAll = "${rawTitle.lowercase()} ${rawText.lowercase()}"
        val usesChronometer = extras.getBoolean("android.showChronometer", false)
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0

        val isRecording = cfg.showLiveRecording && isOngoing && !isCall && (
            pkg.contains("voicenote") ||
                pkg.contains("recorder") ||
                (usesChronometer && (lowerAll.contains("녹음") || lowerAll.contains("recording")))
            )

        val isHotspot = cfg.showLiveHotspot && isOngoing && !isCall && (
            pkg == "android" ||
                pkg.contains("systemui") ||
                pkg.contains("settings") ||
                pkg.contains("tether")
            ) && (
            lowerAll.contains("핫스팟") ||
                lowerAll.contains("테더링") ||
                lowerAll.contains("hotspot") ||
                lowerAll.contains("tethering")
            )

        // 앱별 켜기/끄기 필터 및 1시간 무음 필터 (통화·녹음·핫스팟 실시간 상태는 예외)
        val isLiveSystem = isCall || isRecording || isHotspot
        if (!isLiveSystem) {
            if (cfg.excludedPackages.contains(pkg)) return
            if (SpotPrefs.isPackageTemporarilyMuted(this, pkg)) return
        }

        val powerSaving = SpotPrefs.isBatterySaverActive(this, cfg)

        // 제거할 수 없는 상주 알림 필터 (전체 절약 모드에서는 상주 알림을 항상 필터링)
        if ((cfg.ignorePersistent || powerSaving) && !sbn.isClearable && !isMedia && !isTimer && !isLiveSystem) return

        if (rawTitle.isBlank() && rawText.isBlank()) return

        // 실험실: 단톡방/도배 알림 쿨다운 체크 (전체 절약 모드에서는 최소 8초 적용)
        val effectiveCooldownSec = if (powerSaving) maxOf(cfg.labSpamCooldownSec, 8) else cfg.labSpamCooldownSec
        val now = System.currentTimeMillis()
        val lastAt = lastAlertByPkg[pkg] ?: 0L
        val isMutedByCooldown = !isMedia && !isTimer && !isLiveSystem &&
            effectiveCooldownSec > 0 &&
            (now - lastAt) < (effectiveCooldownSec * 1000L)
        if (!isMutedByCooldown) {
            lastAlertByPkg[pkg] = now
        }

        val appName = appNameCache.get(pkg) ?: runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg.substringAfterLast('.')).also {
            appNameCache.put(pkg, it)
        }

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

        val appIconBitmap = appIconCache.get(pkg) ?: runCatching {
            drawableToBitmap(packageManager.getApplicationIcon(pkg), 96)
        }.getOrNull()?.also {
            appIconCache.put(pkg, it)
        }

        // 전체 절약 모드에서는 비-미디어 알림의 대용량 비트맵 디코딩을 생략하고 캐시된 앱 아이콘을 재사용
        val largeIconBitmap = if ((cfg.hideSensitiveContent && sensitive) || (powerSaving && !isMedia && !isCall)) {
            null
        } else {
            extractLargeIcon(notification)
        }

        // Preserve icon-only actions too (some media players leave action.title blank)
        val rawActions = notification.actions
        val indexedActions: List<SpotAction> = rawActions
            ?.mapIndexed { idx, action ->
                val rawLabel = action.title?.toString()?.trim().orEmpty()
                val label = if (rawLabel.isNotEmpty()) rawLabel else "action_$idx"
                SpotAction(label, action.actionIntent)
            }
            .orEmpty()

        // Extract inline RemoteInput reply action (#3)
        val replyAction: SpotReplyAction? = if (!shouldHide && cfg.inlineReplyEnabled && rawActions != null) {
            rawActions.firstNotNullOfOrNull { action ->
                val ri = action.remoteInputs?.firstOrNull { input -> input.allowFreeFormInput }
                val pi = action.actionIntent
                if (ri != null && pi != null) {
                    val label = action.title?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: "답장"
                    SpotReplyAction(label, ri, pi)
                } else {
                    null
                }
            }
        } else {
            null
        }

        val isMediaPlaying = if (mediaToken != null && !(powerSaving && isMutedByCooldown)) {
            runCatching {
                val state = MediaController(this, mediaToken).playbackState?.state
                state == null ||
                    state == PlaybackState.STATE_PLAYING ||
                    state == PlaybackState.STATE_BUFFERING
            }.getOrDefault(true)
        } else {
            true
        }

        val actions: List<SpotAction> = if (isMedia) {
            val compactIndices = extras.getIntArray("android.compactActions")
            val fromCompact: List<SpotAction>? = compactIndices
                ?.asList()
                ?.mapNotNull { idx -> indexedActions.getOrNull(idx) }
                ?.takeIf { list -> list.size == 3 }
            if (fromCompact != null) {
                fromCompact
            } else {
                val prev = indexedActions.firstOrNull { isPrevLabel(it.title) }
                val toggle = indexedActions.firstOrNull { isPlayPauseLabel(it.title) }
                val next = indexedActions.firstOrNull { isNextLabel(it.title) }
                val picked = listOfNotNull(prev, toggle, next)
                if (picked.size == 3) picked else indexedActions.take(3)
            }
        } else {
            indexedActions.filterNot { it.title.startsWith("action_") }.take(3)
        }

        val chronometerStartMs = when {
            isCall && cfg.showLiveCallTimer && (usesChronometer || isOngoing) -> {
                if (notification.`when` > 0L) notification.`when` else sbn.postTime
            }
            isRecording -> {
                if (notification.`when` > 0L) notification.`when` else sbn.postTime
            }
            else -> 0L
        }

        val timeFormat = android.text.format.DateFormat.format("HH:mm", sbn.postTime).toString()
        val accent = when {
            isHotspot -> 0xFF3B82F6.toInt()
            isRecording -> 0xFFE05252.toInt()
            isCall -> 0xFF2EA067.toInt()
            notification.color != Notification.COLOR_DEFAULT -> notification.color or 0xFF000000.toInt()
            else -> 0xFF2EA067.toInt()
        }

        DynamicIslandOverlayService.instance?.pushNotification(
            SpotPayload(
                key = sbn.key,
                packageName = pkg,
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
                mediaToken = mediaToken,
                isMediaPlaying = isMediaPlaying,
                replyAction = replyAction,
                isRecording = isRecording,
                isHotspot = isHotspot,
                isFlashlight = false,
                chronometerStartMs = chronometerStartMs,
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        DynamicIslandOverlayService.instance?.removeNotification(sbn.key, recordHistory = false)
    }

    /** Send inline RemoteInput reply directly from the expanded island/notch (#3) */
    fun sendInlineReply(replyAction: SpotReplyAction, message: String): Boolean {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val fillIn = Intent()
            val results = Bundle().apply {
                putCharSequence(replyAction.remoteInput.resultKey, trimmed)
            }
            RemoteInput.addResultsToIntent(arrayOf(replyAction.remoteInput), fillIn, results)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                    )
                    .toBundle()
                replyAction.intent.send(this, 0, fillIn, null, null, null, opts)
            } else {
                replyAction.intent.send(this, 0, fillIn)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun extractMediaToken(extras: Bundle): MediaSession.Token? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
            } else {
                extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) as? MediaSession.Token
            }
        }.getOrNull()
    }

    private fun isPrevLabel(title: String): Boolean {
        val l = title.lowercase()
        return l.contains("prev") || l.contains("이전") || l.contains("rewind") || l.contains("되감")
    }

    private fun isPlayPauseLabel(title: String): Boolean {
        val l = title.lowercase()
        return l.contains("pause") ||
            l.contains("play") ||
            l.contains("resume") ||
            l.contains("toggle") ||
            l.contains("일시") ||
            l.contains("재생") ||
            l.contains("정지") ||
            l.contains("중지") ||
            l.contains("멈") ||
            l.contains("계속")
    }

    private fun isNextLabel(title: String): Boolean {
        val l = title.lowercase()
        return l.contains("next") || l.contains("다음") || l.contains("skip") || l.contains("forward")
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
