package com.spotopen.s23.service

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.LruCache
import com.spotopen.s23.data.SpotPrefs
import com.spotopen.s23.data.SpotStrings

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
    val isVip: Boolean = false,
    val progress: Int = -1,
    val progressMax: Int = 0,
    val isProgressNavDelivery: Boolean = false,
)

class SpotNotificationListener : NotificationListenerService() {

    private val otpRegex = Regex("""\b\d{4,8}\b""")
    private val lastAlertByPkg = mutableMapOf<String, Long>()
    private val appIconCache = LruCache<String, Bitmap>(24)
    private val appNameCache = LruCache<String, String>(32)

    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaSessionManager: MediaSessionManager? = null
    private var audioManager: AudioManager? = null
    private val trackedControllers = mutableMapOf<String, Pair<MediaController, MediaController.Callback>>()
    private var clearAudioFallbackTask: Runnable? = null
    private var activeSessionPkg: String? = null
    private var fallbackAudioActive = false

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        syncTrackedControllers(controllers.orEmpty())
    }

    private val audioPlaybackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            syncActiveAudioFallback(configs)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        startPlaybackWatchers()
    }

    override fun onListenerDisconnected() {
        stopPlaybackWatchers()
        instance = null
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        stopPlaybackWatchers()
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun startPlaybackWatchers() {
        runCatching {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaSessionManager = msm
            val cn = ComponentName(this, SpotNotificationListener::class.java)
            msm.addOnActiveSessionsChangedListener(sessionsListener, cn, mainHandler)
            syncTrackedControllers(msm.getActiveSessions(cn))
        }
        runCatching {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager = am
            am.registerAudioPlaybackCallback(audioPlaybackCallback, mainHandler)
            syncActiveAudioFallback(am.activePlaybackConfigurations)
        }
    }

    private fun stopPlaybackWatchers() {
        clearAudioFallbackTask?.let { mainHandler.removeCallbacks(it) }
        clearAudioFallbackTask = null
        runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) }
        trackedControllers.values.forEach { (controller, cb) ->
            runCatching { controller.unregisterCallback(cb) }
        }
        trackedControllers.clear()
        runCatching { audioManager?.unregisterAudioPlaybackCallback(audioPlaybackCallback) }
        activeSessionPkg = null
        fallbackAudioActive = false
    }

    fun syncActivePlaybackNow() {
        mainHandler.post {
            val cn = ComponentName(this, SpotNotificationListener::class.java)
            runCatching {
                mediaSessionManager?.getActiveSessions(cn)?.let { syncTrackedControllers(it) }
            }
            runCatching {
                syncActiveAudioFallback(audioManager?.activePlaybackConfigurations)
            }
        }
    }

    private fun isPlayingState(state: Int?): Boolean {
        return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
    }

    private fun syncTrackedControllers(controllers: List<MediaController>) {
        val currentKeys = controllers.map { "${it.packageName}:${it.sessionToken.hashCode()}" }.toSet()
        val staleKeys = trackedControllers.keys.filter { it !in currentKeys }
        staleKeys.forEach { key ->
            trackedControllers.remove(key)?.let { (ctrl, cb) ->
                runCatching { ctrl.unregisterCallback(cb) }
                DynamicIslandOverlayService.instance?.removeNotification(
                    "live-session-${ctrl.packageName}",
                    recordHistory = false,
                )
            }
        }

        controllers.forEach { controller ->
            val key = "${controller.packageName}:${controller.sessionToken.hashCode()}"
            if (!trackedControllers.containsKey(key)) {
                val cb = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) {
                        pushOrUpdateSessionMedia(controller)
                    }

                    override fun onMetadataChanged(metadata: MediaMetadata?) {
                        pushOrUpdateSessionMedia(controller)
                    }

                    override fun onSessionDestroyed() {
                        DynamicIslandOverlayService.instance?.removeNotification(
                            "live-session-${controller.packageName}",
                            recordHistory = false,
                        )
                        syncActivePlaybackNow()
                    }
                }
                runCatching { controller.registerCallback(cb, mainHandler) }
                trackedControllers[key] = controller to cb
            }
            pushOrUpdateSessionMedia(controller)
        }
    }

    private fun pushOrUpdateSessionMedia(controller: MediaController) {
        val cfg = SpotPrefs.load(this)
        val pkg = controller.packageName ?: return
        val liveKey = "live-session-$pkg"
        val overlay = DynamicIslandOverlayService.instance ?: return
        if (!cfg.enabled || !cfg.pinActiveAudioEq) {
            overlay.removeNotification(liveKey, recordHistory = false)
            return
        }
        if (pkg == packageName || cfg.excludedPackages.contains(pkg)) return

        val playing = isPlayingState(controller.playbackState?.state)
        if (!playing) {
            if (activeSessionPkg == pkg) activeSessionPkg = null
            overlay.removeNotification(liveKey, recordHistory = false)
            return
        }

        activeSessionPkg = pkg
        clearFallbackAudioImmediately()

        // Prefer notification-based media card if one already exists for this package
        if (overlay.hasNotificationMediaForPackage(pkg)) {
            overlay.promoteMediaForPackage(pkg)
            return
        }

        val appName = appNameCache.get(pkg) ?: runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg.substringAfterLast('.')).also {
            appNameCache.put(pkg, it)
        }
        val appIconBitmap = appIconCache.get(pkg) ?: runCatching {
            drawableToBitmap(packageManager.getApplicationIcon(pkg), 96)
        }.getOrNull()?.also {
            appIconCache.put(pkg, it)
        }
        val meta = runCatching { controller.metadata }.getOrNull()
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: appName
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
            ?: SpotStrings.t(this, "오디오 · PIP 재생 중", "Audio · PIP playing")
        val art = runCatching {
            meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        }.getOrNull()
        val customAccent = cfg.appAccentColors[pkg]?.let {
            runCatching { Color.parseColor(it) }.getOrNull()
        }

        overlay.pushNotification(
            SpotPayload(
                key = liveKey,
                packageName = pkg,
                appName = appName,
                title = title,
                text = artist,
                timeLabel = SpotStrings.t(this, "재생 중", "Playing"),
                isSensitive = false,
                isMedia = true,
                isTimer = false,
                isCall = false,
                largeIcon = art,
                appIcon = appIconBitmap,
                contentIntent = runCatching { controller.sessionActivity }.getOrNull(),
                actions = listOf(
                    SpotAction(SpotStrings.t(this, "이전", "Prev"), null),
                    SpotAction(SpotStrings.t(this, "일시정지", "Pause"), null),
                    SpotAction(SpotStrings.t(this, "다음", "Next"), null),
                ),
                accentColor = customAccent ?: 0xFF2EA067.toInt(),
                isClearable = true,
                silentUpdate = true,
                mediaToken = controller.sessionToken,
                isMediaPlaying = true,
            ),
        )
    }

    private fun syncActiveAudioFallback(configs: List<AudioPlaybackConfiguration>?) {
        val cfg = SpotPrefs.load(this)
        val overlay = DynamicIslandOverlayService.instance ?: return
        if (!cfg.enabled || !cfg.pinActiveAudioEq || SpotPrefs.isBatterySaverActive(this, cfg)) {
            clearFallbackAudioImmediately()
            return
        }
        // Do not trigger audio fallback from SpotOpen's own open/close transitions or guide video
        if (overlay.isSelfPackageForegroundOrRecent()) {
            clearFallbackAudioImmediately()
            return
        }

        val isMusicActiveNow = runCatching { audioManager?.isMusicActive }.getOrDefault(false) == true
        val hasMediaUsagePlaying = configs?.any { config ->
            val usage = runCatching { config.audioAttributes?.usage }.getOrNull()
            usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_GAME
        } == true
        val musicActive = isMusicActiveNow && (hasMediaUsagePlaying || configs.isNullOrEmpty())

        if (musicActive) {
            clearAudioFallbackTask?.let { mainHandler.removeCallbacks(it) }
            clearAudioFallbackTask = null
            // Skip generic fallback if a real MediaSession or media notification is already active
            val hasTrackedPlaying = trackedControllers.values.any { (ctrl, _) ->
                isPlayingState(runCatching { ctrl.playbackState?.state }.getOrNull())
            }
            if (hasTrackedPlaying || overlay.hasActivePlayingMedia()) {
                clearFallbackAudioImmediately()
                return
            }
            if (!fallbackAudioActive || !overlay.hasFallbackAudio()) {
                fallbackAudioActive = true
                val fgPkg = overlay.currentForegroundPackage()?.takeIf { it != packageName }
                val fgAppName = fgPkg?.let { p ->
                    appNameCache.get(p) ?: runCatching {
                        packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString()
                    }.getOrNull()?.also { appNameCache.put(p, it) }
                } ?: SpotStrings.t(this, "오디오 재생 중", "Audio Playing")
                val fgIcon = fgPkg?.let { p ->
                    appIconCache.get(p) ?: runCatching {
                        drawableToBitmap(packageManager.getApplicationIcon(p), 96)
                    }.getOrNull()?.also { appIconCache.put(p, it) }
                } ?: createMusicFallbackBitmap()
                overlay.pushNotification(
                    SpotPayload(
                        key = "live-audio-playback",
                        packageName = fgPkg ?: "com.spotopen.audio.fallback",
                        appName = fgAppName,
                        title = SpotStrings.t(this, "오디오 · PIP 재생 중", "Audio · PIP playing"),
                        text = SpotStrings.t(
                            this,
                            "다른 앱을 사용하는 동안 이퀄라이저를 고정합니다",
                            "Equalizer stays pinned while using other apps",
                        ),
                        timeLabel = SpotStrings.t(this, "재생 중", "Playing"),
                        isSensitive = false,
                        isMedia = true,
                        isTimer = false,
                        isCall = false,
                        largeIcon = null,
                        appIcon = fgIcon,
                        contentIntent = null,
                        actions = listOf(SpotAction(SpotStrings.t(this, "닫기", "Close"), null)),
                        accentColor = 0xFF2EA067.toInt(),
                        isClearable = true,
                        silentUpdate = true,
                        mediaToken = null,
                        isMediaPlaying = true,
                    ),
                )
            }
        } else if (fallbackAudioActive && clearAudioFallbackTask == null) {
            // Short debounce so track switches / brief PIP pauses don't flicker the notch
            val task = Runnable {
                clearAudioFallbackTask = null
                fallbackAudioActive = false
                DynamicIslandOverlayService.instance?.removeNotification(
                    "live-audio-playback",
                    recordHistory = false,
                )
            }
            clearAudioFallbackTask = task
            mainHandler.postDelayed(task, 1400L)
        }
    }

    private fun clearFallbackAudioImmediately() {
        clearAudioFallbackTask?.let { mainHandler.removeCallbacks(it) }
        clearAudioFallbackTask = null
        if (fallbackAudioActive) {
            fallbackAudioActive = false
            DynamicIslandOverlayService.instance?.removeNotification(
                "live-audio-playback",
                recordHistory = false,
            )
        }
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

        // VIP 키워드 판별 (#5)
        val vipTerms = cfg.vipKeywords.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val appName = appNameCache.get(pkg) ?: runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg.substringAfterLast('.')).also {
            appNameCache.put(pkg, it)
        }
        val haystack = "$appName $rawTitle $rawText"
        val isVip = vipTerms.any { term -> haystack.contains(term, ignoreCase = true) }

        // 시간대별 자동 프로필: 야간·집중 우선 알림만 통과 (#4)
        val inQuietMode = SpotPrefs.isInQuietSchedule(cfg)
        if (inQuietMode && cfg.schedulePriorityOnly && !isLiveSystem && !isTimer && !isMedia && !isVip) {
            return
        }

        val powerSaving = SpotPrefs.isBatterySaverActive(this, cfg)

        // 제거할 수 없는 상주 알림 필터 (전체 절약 모드에서는 상주 알림을 항상 필터링)
        if ((cfg.ignorePersistent || powerSaving) && !sbn.isClearable && !isMedia && !isTimer && !isLiveSystem) return

        if (rawTitle.isBlank() && rawText.isBlank()) return

        // 실험실: 단톡방/도배 알림 쿨다운 체크 (VIP·음악·타이머·실시간 상태 제외)
        val effectiveCooldownSec = if (powerSaving) maxOf(cfg.labSpamCooldownSec, 8) else cfg.labSpamCooldownSec
        val now = System.currentTimeMillis()
        val lastAt = lastAlertByPkg[pkg] ?: 0L
        val isMutedByCooldown = !isVip && !isMedia && !isTimer && !isLiveSystem &&
            effectiveCooldownSec > 0 &&
            (now - lastAt) < (effectiveCooldownSec * 1000L)
        if (!isMutedByCooldown) {
            lastAlertByPkg[pkg] = now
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
        val displayText = if (shouldHide) SpotStrings.t(this, "민감한 콘텐츠 보호됨", "Sensitive content hidden") else rawText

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
                    val label = action.title?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                        ?: SpotStrings.t(this, "답장", "Reply")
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

        // 내비·배달 진행률 요약 추출 (#7)
        val progressMax = if (cfg.showProgressSummary) extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) else 0
        val progressIndeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val rawProgress = if (cfg.showProgressSummary && progressMax > 0 && !progressIndeterminate) {
            extras.getInt(Notification.EXTRA_PROGRESS, -1).coerceIn(0, progressMax)
        } else {
            -1
        }
        val pkgLower = pkg.lowercase()
        val isProgressNavDelivery = rawProgress >= 0 && progressMax > 0 && (
            pkgLower.contains("tmap") ||
                pkgLower.contains("kakaonavi") ||
                pkgLower.contains("baemin") ||
                pkgLower.contains("coupang") ||
                pkgLower.contains("yogiyo") ||
                pkgLower.contains("naver") ||
                pkgLower.contains("maps") ||
                lowerAll.contains("배달") ||
                lowerAll.contains("내비") ||
                lowerAll.contains("도착") ||
                lowerAll.contains("조리") ||
                lowerAll.contains("km")
            )

        // 앱별 강조색 직접 지정 (#8)
        val customAccentHex = cfg.appAccentColors[pkg]
        val customAccent = customAccentHex?.let {
            runCatching { android.graphics.Color.parseColor(it) }.getOrNull()
        }

        val timeFormat = android.text.format.DateFormat.format("HH:mm", sbn.postTime).toString()
        val accent = when {
            customAccent != null -> customAccent
            isVip -> 0xFFEAB308.toInt()
            isHotspot -> 0xFF3B82F6.toInt()
            isRecording -> 0xFFE05252.toInt()
            isCall -> 0xFF2EA067.toInt()
            isProgressNavDelivery -> 0xFFE07A3A.toInt()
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
                isVip = isVip,
                progress = rawProgress,
                progressMax = progressMax,
                isProgressNavDelivery = isProgressNavDelivery,
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        DynamicIslandOverlayService.instance?.removeNotification(sbn.key, recordHistory = false)
        syncActivePlaybackNow()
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

    private fun createMusicFallbackBitmap(): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2EA067.toInt()
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = size * 0.50f
        }
        val y = (size / 2f) - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("♪", size / 2f, y, textPaint)
        return bmp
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
