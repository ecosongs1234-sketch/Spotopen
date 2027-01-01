package com.spotopen.s23.service

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.spotopen.s23.data.SpotConfig
import com.spotopen.s23.data.SpotHistoryEntry
import com.spotopen.s23.data.SpotHistoryStore
import com.spotopen.s23.data.SpotPrefs
import com.spotopen.s23.data.SpotStrings
import com.spotopen.s23.data.SystemHeadsUpHelper
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 갤럭시 S23+ (중앙 펀치홀) 전용 dynamicSpot 스타일 플랫 오버레이 서비스
 * - 축소 상태: 카메라 홀을 가운데 두고 좌측(원형 아이콘/앨범아트) · 우측(비주얼라이저/상태 점/타이머·실시간 경과) 대칭 배치
 * - 확장 상태: 스프링 모핑 카드 (앱 아이콘, 제목, 본문, 액션 버튼, 인라인 빠른 답장 RemoteInput)
 * - 실시간 상태: 통화 경과 시간, 음성 녹음, 손전등(탭하여 끄기), 핫스팟
 * - 듀얼 팝업 · 제스처 커스텀 · 놓친 알림 히스토리 자동 기록
 */
class DynamicIslandOverlayService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var rootWrapper: LinearLayout? = null
    private var mainPill: FrameLayout? = null
    private var secondaryBubble: ImageView? = null
    private var windowParams: WindowManager.LayoutParams? = null

    // Collapsed 3-zone views (flanks the Galaxy S23+ punch-hole!)
    private var collapsedRow: LinearLayout? = null
    private var collapsedIcon: ImageView? = null
    private var collapsedRightSlot: FrameLayout? = null
    private var collapsedDot: View? = null
    private var collapsedLabel: TextView? = null
    private var eqContainer: LinearLayout? = null
    private val eqBars = mutableListOf<View>()
    private var eqAnimator: Runnable? = null

    // Expanded card views
    private var expandedCard: LinearLayout? = null
    private var expandedIcon: ImageView? = null
    private var expandedTitle: TextView? = null
    private var expandedMeta: TextView? = null
    private var expandedBody: TextView? = null
    private var progressTrack: LinearLayout? = null
    private var progressFill: View? = null
    private var progressRest: View? = null
    private var expandedActionsRow: LinearLayout? = null

    // Inline RemoteInput reply row (#3)
    private var replyRow: LinearLayout? = null
    private var replyInput: EditText? = null
    private var replySendBtn: TextView? = null
    private var replyOpen = false
    private var replyTargetKey: String? = null

    // Live flashlight torch watcher (#5)
    private var cameraManager: CameraManager? = null
    private var torchCameraId: String? = null
    private var torchEnabled = false
    private var torchRegistered = false
    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (torchCameraId != null && cameraId != torchCameraId) return
            if (torchCameraId == null) torchCameraId = cameraId
            torchEnabled = enabled
            onTorchStateChanged(enabled)
        }
    }

    // Live chronometer tick (#5: call/recording elapsed time, runs ONLY when active!)
    private var chronometerTask: Runnable? = null

    private var closeHitAreaView: FrameLayout? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val queue = mutableListOf<SpotPayload>()
    private var activePackage: String? = null
    private var lastSelfForegroundMs: Long = 0L
    private var expanded = false
    private var morphAnimator: ValueAnimator? = null
    private var autoCollapseTask: Runnable? = null
    private var burnInTask: Runnable? = null
    private var burnInStep = 0
    private var lastActionsSignature: String? = null
    private var lastBgSignature: String? = null
    private var lastCollapsedIconSrc: Bitmap? = null
    private var lastExpandedIconSrc: Bitmap? = null
    private var lastSecondaryIconSrc: Bitmap? = null
    private var lastLayoutParamsHash: Int = 0
    private var previewMusicPlaying = true
    private var optimisticMediaPlaying: Boolean? = null
    private var optimisticMediaKey: String? = null
    private var optimisticMediaUntilMs: Long = 0L

    private var currentW = 0
    private var currentH = 0
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var downTime = 0L
    private var lastIdleTapMs = 0L
    private var missedHistoryIndex = 0

    private fun tr(ko: String, en: String): String = SpotStrings.t(this, ko, en)

    fun markSelfAppTransition() {
        lastSelfForegroundMs = System.currentTimeMillis()
        SpotNotificationListener.instance?.syncActivePlaybackNow()
    }

    fun isSelfPackageForegroundOrRecent(): Boolean {
        return activePackage == packageName || (System.currentTimeMillis() - lastSelfForegroundMs) < 1200L
    }

    fun currentForegroundPackage(): String? = activePackage

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createOverlay()
        scheduleBurnInShift()
        syncTorchWatcher(SpotPrefs.load(this))
        SystemHeadsUpHelper.syncWithServiceActive(this)
        if (SpotPrefs.load(this).pinActiveAudioEq) {
            SpotNotificationListener.instance?.syncActivePlaybackNow()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshOverlay(animate = false)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val prevPkg = activePackage
            val nextPkg = event.packageName?.toString()
            activePackage = nextPkg
            if (nextPkg == packageName || prevPkg == packageName) {
                lastSelfForegroundMs = System.currentTimeMillis()
            }
            updateVisibilityOnly()
            if (SpotPrefs.load(this).pinActiveAudioEq) {
                SpotNotificationListener.instance?.syncActivePlaybackNow()
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        SystemHeadsUpHelper.restoreTemporarily(this)
        stopEqAnimation()
        stopChronometer()
        unregisterTorchWatcher()
        burnInTask?.let { mainHandler.removeCallbacks(it) }
        autoCollapseTask?.let { mainHandler.removeCallbacks(it) }
        morphAnimator?.cancel()
        rootWrapper?.let { runCatching { windowManager?.removeView(it) } }
        rootWrapper = null
        instance = null
        super.onDestroy()
    }

    private fun syncTorchWatcher(cfg: SpotConfig) {
        val wantRegistered = cfg.enabled && cfg.showLiveFlashlight && !SpotPrefs.isBatterySaverActive(this, cfg)
        if (wantRegistered && !torchRegistered) {
            registerTorchWatcher()
        } else if (!wantRegistered && torchRegistered) {
            unregisterTorchWatcher()
        }
    }

    private fun ensureTorchCameraId(): String? {
        torchCameraId?.let { return it }
        return runCatching {
            val cm = cameraManager ?: (getSystemService(Context.CAMERA_SERVICE) as CameraManager).also { cameraManager = it }
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull().also { torchCameraId = it }
    }

    private fun registerTorchWatcher() {
        if (torchRegistered) return
        runCatching {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cameraManager = cm
            ensureTorchCameraId()
            cm.registerTorchCallback(torchCallback, mainHandler)
            torchRegistered = true
        }
    }

    private fun unregisterTorchWatcher() {
        if (!torchRegistered) return
        runCatching {
            cameraManager?.unregisterTorchCallback(torchCallback)
        }
        torchRegistered = false
        cameraManager = null
    }

    private fun onTorchStateChanged(enabled: Boolean) {
        mainHandler.post {
            val cfg = SpotPrefs.load(this)
            if (enabled && cfg.enabled && cfg.showLiveFlashlight) {
                pushNotification(
                    SpotPayload(
                        key = "live-flashlight",
                        packageName = packageName,
                        appName = tr("손전등", "Flashlight"),
                        title = tr("손전등 켜짐", "Flashlight On"),
                        text = tr("탭하거나 끄기 버튼을 눌러 바로 끌 수 있습니다", "Tap or press Turn off to switch it off"),
                        timeLabel = "ON",
                        isSensitive = false,
                        isMedia = false,
                        isTimer = false,
                        isCall = false,
                        largeIcon = null,
                        appIcon = createCircleBadgeBitmap("#E07A3A", "☀"),
                        contentIntent = null,
                        actions = listOf(SpotAction(tr("끄기", "Turn off"), null)),
                        accentColor = 0xFFE07A3A.toInt(),
                        isClearable = true,
                        isFlashlight = true,
                    )
                )
            } else {
                removeNotification("live-flashlight", recordHistory = false)
            }
        }
    }

    private fun turnOffFlashlight() {
        val id = ensureTorchCameraId()
        if (id != null) {
            runCatching {
                val cm = cameraManager ?: (getSystemService(Context.CAMERA_SERVICE) as CameraManager)
                cm.setTorchMode(id, false)
            }
        }
        torchEnabled = false
        removeNotification("live-flashlight", recordHistory = false)
    }

    private fun toggleFlashlight() {
        val id = ensureTorchCameraId()
        if (id == null) {
            Toast.makeText(this, tr("플래시를 사용할 수 없습니다", "Flashlight unavailable"), Toast.LENGTH_SHORT).show()
            return
        }
        val next = !torchEnabled
        val ok = runCatching {
            val cm = cameraManager ?: (getSystemService(Context.CAMERA_SERVICE) as CameraManager)
            cm.setTorchMode(id, next)
            true
        }.getOrDefault(false)
        if (ok) {
            torchEnabled = next
            if (!torchRegistered) {
                Toast.makeText(
                    this,
                    if (next) tr("손전등 켜짐", "Flashlight on") else tr("손전등 꺼짐", "Flashlight off"),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    private fun isDeviceLocked(): Boolean {
        return (getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked == true
    }

    private fun triggerHaptic(cfg: SpotConfig = SpotPrefs.load(this), forceStrong: Boolean = false) {
        if (!cfg.hapticEnabled || SpotPrefs.isBatterySaverActive(this, cfg)) return
        val constant = when {
            forceStrong || cfg.hapticStrength == "strong" -> HapticFeedbackConstants.LONG_PRESS
            cfg.hapticStrength == "medium" -> HapticFeedbackConstants.VIRTUAL_KEY
            else -> HapticFeedbackConstants.CLOCK_TICK
        }
        mainPill?.performHapticFeedback(constant)
    }

    private fun runIdleShortcut(action: String, cfg: SpotConfig) {
        when (action) {
            "torch" -> {
                triggerHaptic(cfg)
                toggleFlashlight()
            }
            "sound_toggle" -> {
                triggerHaptic(cfg)
                val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
                val nextMode = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                    AudioManager.RINGER_MODE_VIBRATE
                } else {
                    AudioManager.RINGER_MODE_NORMAL
                }
                val changed = runCatching {
                    am.ringerMode = nextMode
                    true
                }.getOrDefault(false)
                if (changed) {
                    Toast.makeText(
                        this,
                        if (nextMode == AudioManager.RINGER_MODE_NORMAL) tr("벨소리 모드", "Sound mode") else tr("진동 모드", "Vibrate mode"),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            "camera" -> {
                triggerHaptic(cfg)
                runCatching {
                    val camIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(camIntent)
                }
            }
            "preview" -> {
                triggerHaptic(cfg)
                previewSample("message")
            }
            "recent_missed" -> {
                triggerHaptic(cfg)
                openMissedHistoryPopup(0)
            }
            else -> Unit
        }
    }

    private fun loadAppIconBitmap(pkg: String, fallbackLabel: String, accentColor: Int): Bitmap {
        val drawable = runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
        if (drawable != null) {
            val size = 96
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            return bmp
        }
        val hex = String.format("#%06X", 0xFFFFFF and accentColor)
        val initial = fallbackLabel.trim().take(1).ifEmpty { "!" }
        return createCircleBadgeBitmap(hex, initial)
    }

    private fun openMissedHistoryPopup(index: Int = 0) {
        val cfg = SpotPrefs.load(this)
        if (isDeviceLocked() && cfg.lockscreenMode != "normal") {
            Toast.makeText(
                this,
                tr("잠금 해제 후 놓친 알림을 확인할 수 있습니다", "Unlock to view missed notifications"),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        val entries = SpotHistoryStore.load(this)
        if (entries.isEmpty()) {
            Toast.makeText(
                this,
                tr("놓친 알림 기록이 없습니다", "No missed notifications yet"),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        val safeIdx = ((index % entries.size) + entries.size) % entries.size
        missedHistoryIndex = safeIdx
        val entry = entries[safeIdx]
        val nextIdx = (safeIdx + 1) % entries.size
        val actions = if (entries.size > 1) {
            listOf(
                SpotAction(tr("다음 (${nextIdx + 1}/${entries.size})", "Next (${nextIdx + 1}/${entries.size})"), null),
                SpotAction(tr("열기", "Open"), null),
                SpotAction(tr("닫기", "Close"), null),
            )
        } else {
            listOf(
                SpotAction(tr("열기", "Open"), null),
                SpotAction(tr("닫기", "Close"), null),
            )
        }
        cancelAutoCollapse()
        pushNotification(
            SpotPayload(
                key = "missed-history",
                packageName = entry.packageName,
                appName = entry.appName,
                title = entry.title.ifBlank { entry.appName },
                text = entry.text.ifBlank { tr("내용 없음", "No message body") },
                timeLabel = "${tr("놓친 알림", "Missed")} ${safeIdx + 1}/${entries.size} · ${entry.timeLabel}",
                isSensitive = false,
                isMedia = false,
                isTimer = false,
                isCall = false,
                largeIcon = null,
                appIcon = loadAppIconBitmap(entry.packageName, entry.appName, entry.accentColor),
                contentIntent = null,
                actions = actions,
                accentColor = entry.accentColor,
                isClearable = true,
                silentUpdate = false,
            ),
        )
    }

    fun hasNotificationMediaForPackage(pkg: String): Boolean {
        return queue.any {
            it.isMedia &&
                it.packageName == pkg &&
                !it.key.startsWith("live-session-") &&
                !it.key.startsWith("live-audio-")
        }
    }

    fun hasActivePlayingMedia(): Boolean {
        return queue.any { it.isMedia && resolveMediaPlaying(it) }
    }

    fun hasFallbackAudio(): Boolean {
        return queue.any { it.key == "live-audio-playback" }
    }

    fun promoteMediaForPackage(pkg: String) {
        mainHandler.post {
            val cfg = SpotPrefs.load(this)
            if (!cfg.pinActiveAudioEq) return@post
            val top = queue.firstOrNull() ?: return@post
            // Do not steal index 0 away from incoming notifications, calls, timers, or an expanded card
            if (!top.isMedia || expanded) {
                refreshOverlay(animate = false)
                return@post
            }
            val idx = queue.indexOfFirst { it.isMedia && it.packageName == pkg }
            if (idx > 0) {
                val mediaItem = queue.removeAt(idx)
                queue.add(0, mediaItem)
                refreshOverlay(animate = false)
            }
        }
    }

    fun pushNotification(payload: SpotPayload) {
        mainHandler.post {
            val cfg = SpotPrefs.load(this)
            val prevTopKey = queue.firstOrNull()?.key
            val existingIndex = if (payload.isMedia) {
                queue.indexOfFirst {
                    it.key == payload.key ||
                        (!payload.key.startsWith("live-audio-") && it.key == "live-audio-playback") ||
                        (!payload.key.startsWith("live-session-") && it.key == "live-session-${payload.packageName}")
                }
            } else {
                queue.indexOfFirst { it.key == payload.key }
            }
            val isSameActiveItem = prevTopKey == payload.key ||
                (payload.isMedia && existingIndex == 0)

            val preTopItem = queue.firstOrNull()
            val preTopIsNonMedia = preTopItem != null && !preTopItem.isMedia
            val willStayBehindTop = payload.isMedia && (preTopIsNonMedia || expanded)
            if (!isSameActiveItem && replyOpen && !willStayBehindTop) {
                closeReplyBox(refresh = false)
            }

            // Deduplicate synthetic fallback items when real media/session arrives
            if (payload.isMedia && !payload.key.startsWith("live-audio-")) {
                queue.removeAll { it.key == "live-audio-playback" }
            }
            if (payload.isMedia && !payload.key.startsWith("live-session-")) {
                queue.removeAll { it.key == "live-session-${payload.packageName}" }
            }
            queue.removeAll { it.key == payload.key }

            val topItem = queue.firstOrNull()
            val topIsUrgent = topItem != null && (topItem.isCall || topItem.isRecording || topItem.isFlashlight)
            val topIsNonMedia = topItem != null && !topItem.isMedia
            val incomingIsUrgent = payload.isCall || payload.isRecording || payload.isFlashlight || payload.isVip
            val incomingIsPlayingAudio = cfg.pinActiveAudioEq && payload.isMedia && resolveMediaPlaying(payload)

            var updatedBehindActive = false
            when {
                payload.isMedia && (topIsNonMedia || topIsUrgent || expanded) -> {
                    val targetIdx = if (existingIndex > 0) minOf(existingIndex, queue.size) else minOf(1, queue.size)
                    queue.add(targetIdx, payload)
                    updatedBehindActive = true
                }
                payload.isMedia && existingIndex > 0 -> {
                    queue.add(minOf(existingIndex, queue.size), payload)
                    updatedBehindActive = true
                }
                payload.isMedia && incomingIsPlayingAudio -> {
                    queue.add(0, payload)
                }
                !payload.isMedia && topIsUrgent && !incomingIsUrgent -> {
                    queue.add(minOf(1, queue.size), payload)
                }
                !payload.isMedia && existingIndex > 0 && payload.silentUpdate -> {
                    queue.add(minOf(existingIndex, queue.size), payload)
                    updatedBehindActive = true
                }
                cfg.reverseOrder && !(topItem?.isMedia == true && !payload.isMedia) -> {
                    queue.add(payload)
                }
                else -> {
                    queue.add(0, payload)
                }
            }

            val powerSaving = SpotPrefs.isBatterySaverActive(this, cfg)
            val lockedRestricted = isDeviceLocked() && cfg.lockscreenMode != "normal"
            val wantAutoExpand = !updatedBehindActive && !lockedRestricted && (
                payload.key.startsWith("missed-") ||
                    (cfg.vipAutoExpand && payload.isVip) ||
                    (cfg.autoExpandMessages && !payload.isMedia && !payload.isTimer && !payload.isFlashlight && !payload.isHotspot)
                )
            // Do not re-bounce or hijack focus when media updates behind an active notification
            val shouldAnimate = !updatedBehindActive && !payload.silentUpdate && !isSameActiveItem && !powerSaving
            if (shouldAnimate) {
                if (wantAutoExpand) {
                    expanded = true
                    cancelAutoCollapse()
                } else if (!expanded) {
                    pulseCollapsed()
                }
            } else if (!updatedBehindActive && !payload.silentUpdate && !isSameActiveItem && wantAutoExpand) {
                expanded = true
                cancelAutoCollapse()
            } else if (!updatedBehindActive && expanded && ((!payload.silentUpdate && !isSameActiveItem) || payload.key.startsWith("missed-"))) {
                cancelAutoCollapse()
            }
            refreshOverlay(animate = shouldAnimate)
        }
    }

    fun removeNotification(key: String, recordHistory: Boolean = true, reason: String? = null) {
        val resolvedReason = reason ?: tr("닫음", "Dismissed")
        mainHandler.post {
            val removed = queue.firstOrNull { it.key == key }
            if (removed != null &&
                recordHistory &&
                !removed.key.startsWith("preview-") &&
                !removed.key.startsWith("missed-") &&
                !removed.isFlashlight &&
                !removed.isSensitive
            ) {
                SpotHistoryStore.record(
                    this,
                    SpotHistoryEntry(
                        packageName = removed.packageName,
                        appName = removed.appName,
                        title = removed.title,
                        text = removed.text,
                        timeLabel = removed.timeLabel,
                        timestamp = System.currentTimeMillis(),
                        accentColor = removed.accentColor,
                        reason = resolvedReason,
                    ),
                )
            }
            if (replyTargetKey == key) {
                closeReplyBox(refresh = false)
            }
            queue.removeAll { it.key == key }
            lastActionsSignature = null
            if (queue.isEmpty()) expanded = false
            refreshOverlay(animate = true)
        }
    }

    fun previewSample(kind: String = "message") {
        val now = System.currentTimeMillis()
        val sample = when (kind) {
            "music" -> SpotPayload(
                key = "preview-music",
                packageName = packageName,
                appName = "Spotify",
                title = "Night Drive",
                text = "Sora Kim · Late Transit",
                timeLabel = tr("재생 중", "Playing"),
                isSensitive = false,
                isMedia = true,
                isTimer = false,
                isCall = false,
                largeIcon = null,
                appIcon = createCircleBadgeBitmap("#2EA067", "♪"),
                contentIntent = null,
                actions = listOf(
                    SpotAction(tr("이전", "Prev"), null),
                    SpotAction(tr("일시정지", "Pause"), null),
                    SpotAction(tr("다음", "Next"), null),
                ),
                accentColor = 0xFF2EA067.toInt(),
                isClearable = true,
            )
            "timer" -> SpotPayload(
                key = "preview-timer",
                packageName = packageName,
                appName = tr("시계", "Clock"),
                title = tr("집중 타이머", "Focus Timer"),
                text = tr("남은 시간 12:40 · 탭하여 확인", "12:40 remaining · Tap to view"),
                timeLabel = "12:40",
                isSensitive = false,
                isMedia = false,
                isTimer = true,
                isCall = false,
                largeIcon = null,
                appIcon = createCircleBadgeBitmap("#8B6BD6", "⏱"),
                contentIntent = null,
                actions = listOf(
                    SpotAction(tr("일시정지", "Pause"), null),
                    SpotAction(tr("종료", "Stop"), null),
                ),
                accentColor = 0xFF8B6BD6.toInt(),
                isClearable = true,
            )
            "call" -> SpotPayload(
                key = "preview-call",
                packageName = packageName,
                appName = tr("전화", "Phone"),
                title = tr("김민수", "Alex Kim"),
                text = tr("통화 중 · 스피커폰/음소거 테스트", "In call · Speaker/Mute preview"),
                timeLabel = "00:00",
                isSensitive = false,
                isMedia = false,
                isTimer = false,
                isCall = true,
                largeIcon = null,
                appIcon = createCircleBadgeBitmap("#2EA067", "☎"),
                contentIntent = null,
                actions = listOf(
                    SpotAction(tr("음소거", "Mute"), null),
                    SpotAction(tr("닫기", "Close"), null),
                ),
                accentColor = 0xFF2EA067.toInt(),
                isClearable = true,
                chronometerStartMs = now,
            )
            "recording" -> SpotPayload(
                key = "preview-recording",
                packageName = packageName,
                appName = tr("음성 녹음", "Voice Recorder"),
                title = tr("녹음 진행 중", "Recording in progress"),
                text = tr("회의 메모 녹음이 진행되고 있습니다", "Recording meeting notes"),
                timeLabel = "00:00",
                isSensitive = false,
                isMedia = false,
                isTimer = false,
                isCall = false,
                largeIcon = null,
                appIcon = createCircleBadgeBitmap("#E05252", "●"),
                contentIntent = null,
                actions = listOf(SpotAction(tr("닫기", "Close"), null)),
                accentColor = 0xFFE05252.toInt(),
                isClearable = true,
                isRecording = true,
                chronometerStartMs = now,
            )
            "flashlight" -> SpotPayload(
                key = "preview-flashlight",
                packageName = packageName,
                appName = tr("손전등", "Flashlight"),
                title = tr("손전등 켜짐", "Flashlight On"),
                text = tr("탭하거나 끄기 버튼을 눌러 바로 끌 수 있습니다", "Tap or press Turn off to switch it off"),
                timeLabel = "ON",
                isSensitive = false,
                isMedia = false,
                isTimer = false,
                isCall = false,
                largeIcon = null,
                appIcon = createCircleBadgeBitmap("#E07A3A", "☀"),
                contentIntent = null,
                actions = listOf(SpotAction(tr("끄기", "Turn off"), null)),
                accentColor = 0xFFE07A3A.toInt(),
                isClearable = true,
                isFlashlight = true,
            )
            "delivery" -> SpotPayload(
                key = "preview-delivery",
                packageName = packageName,
                appName = tr("배달의민족", "Delivery"),
                title = tr("라이더가 이동 중이에요", "Courier is on the way"),
                text = tr("도착 예정 약 8분 · 조리 완료 후 출발했습니다", "ETA 8 min · Order picked up"),
                timeLabel = "68%",
                isSensitive = false,
                isMedia = false,
                isTimer = false,
                isCall = false,
                largeIcon = null,
                appIcon = createCircleBadgeBitmap("#E07A3A", if (SpotStrings.isKo(this)) "배" else "D"),
                contentIntent = null,
                actions = listOf(
                    SpotAction(tr("지도 보기", "View Map"), null),
                    SpotAction(tr("닫기", "Close"), null),
                ),
                accentColor = 0xFFE07A3A.toInt(),
                isClearable = true,
                progress = 68,
                progressMax = 100,
                isProgressNavDelivery = true,
            )
            else -> SpotPayload(
                key = "preview-msg-$now",
                packageName = packageName,
                appName = tr("카카오톡", "Messages"),
                title = tr("김민수", "Alex Kim"),
                text = tr(
                    "오늘 저녁 7시에 강남역 10번 출구에서 볼까? 도착하면 메시지 줘.",
                    "Want to meet at 7 PM tonight? Send me a message when you arrive.",
                ),
                timeLabel = tr("방금 전", "Just now"),
                isSensitive = false,
                isMedia = false,
                isTimer = false,
                isCall = false,
                largeIcon = null,
                appIcon = createCircleBadgeBitmap("#E07A3A", "M"),
                contentIntent = null,
                actions = listOf(
                    SpotAction(tr("읽음", "Mark read"), null),
                    SpotAction(tr("답장", "Reply"), null),
                ),
                accentColor = 0xFFE07A3A.toInt(),
                isClearable = true,
            )
        }
        pushNotification(sample)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createOverlay() {
        val cfg = SpotPrefs.load(this)
        currentW = dp(38)
        currentH = dp(28)

        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }

        val pill = FrameLayout(this).apply {
            background = buildSolidBackground(cfg, false, null)
            clipChildren = true
            clipToPadding = true
            elevation = if (cfg.notchStyle) 0f else dp(6).toFloat()
        }

        // ---- 1) COLLAPSED 3-ZONE HORIZONTAL ROW (LEFT ICON | CAMERA GAP | RIGHT INDICATOR) ----
        val cRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), 0, dp(7), 0)
        }

        val cIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
        }

        // 갤럭시 S23+ 중앙 펀치홀 카메라를 위한 빈 공간
        val cameraGap = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        val rSlot = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(22)).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
        }

        val cDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#3B82F6"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(8), dp(8), Gravity.END or Gravity.CENTER_VERTICAL).apply {
                marginEnd = dp(4)
            }
        }

        val cLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#8B6BD6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.CENTER_VERTICAL,
            )
        }

        // 4-bar solid equalizer visualizer (flat, zero gradients)
        val eq = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM or Gravity.END
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(dp(20), dp(14), Gravity.END or Gravity.CENTER_VERTICAL)
        }
        eqBars.clear()
        repeat(4) { idx ->
            val bar = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(2).toFloat()
                    setColor(Color.parseColor("#2EA067"))
                }
                scaleY = if (idx % 2 == 0) 0.45f else 0.85f
                layoutParams = LinearLayout.LayoutParams(dp(3), dp(14)).apply {
                    if (idx > 0) marginStart = dp(2)
                }
            }
            eqBars.add(bar)
            eq.addView(bar)
        }

        rSlot.addView(cDot)
        rSlot.addView(cLabel)
        rSlot.addView(eq)

        cRow.addView(cIcon)
        cRow.addView(cameraGap)
        cRow.addView(rSlot)

        // ---- 2) EXPANDED DYNAMICSPOT CARD ----
        val eCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), dp(14), dp(16), dp(14))
            visibility = View.GONE
            alpha = 0f
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val eIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
        }

        val textStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
                marginEnd = dp(8)
            }
        }

        val eTitle = TextView(this).apply {
            setTextColor(Color.parseColor("#FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val eMeta = TextView(this).apply {
            setTextColor(Color.parseColor("#FFFFFF"))
            alpha = 0.72f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        textStack.addView(eTitle)
        textStack.addView(eMeta)

        // Invisible 48dp circular click zone around the visible 28dp X badge
        val closeHitArea = FrameLayout(this).apply {
            contentDescription = tr("알림 닫기", "Dismiss notification")
            isClickable = true
            isFocusable = false
            background = null
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                marginEnd = -dp(8)
                topMargin = -dp(8)
                bottomMargin = -dp(8)
            }
            setOnClickListener {
                triggerHaptic()
                queue.firstOrNull()?.let { item ->
                    if (item.isFlashlight && !item.key.startsWith("preview-")) {
                        turnOffFlashlight()
                    } else {
                        removeNotification(item.key, recordHistory = true, reason = tr("닫음", "Dismissed"))
                    }
                }
            }
        }
        val closeBtnVisual = TextView(this).apply {
            text = "×"
            setTextColor(Color.parseColor("#FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E05252"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER)
        }
        closeHitArea.addView(closeBtnVisual)

        headerRow.addView(eIcon)
        headerRow.addView(textStack)
        headerRow.addView(closeHitArea)

        val eBody = TextView(this).apply {
            setTextColor(Color.parseColor("#FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(dp(2).toFloat(), 1.0f)
            maxLines = cfg.maxTextLines
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(10)
            }
        }

        val pTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 100f
            visibility = View.GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(3).toFloat()
                setColor(Color.parseColor("#2A2A30"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(5),
            ).apply {
                topMargin = dp(10)
            }
        }
        val pFill = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(3).toFloat()
                setColor(Color.parseColor("#E07A3A"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 50f)
        }
        val pRest = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 50f)
        }
        pTrack.addView(pFill)
        pTrack.addView(pRest)

        val eActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(12)
            }
        }

        // Inline RemoteInput reply box (#3)
        val rRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(10)
            }
        }
        val rInput = EditText(this).apply {
            hint = tr("빠른 답장 입력...", "Write a quick reply...")
            setHintTextColor(Color.parseColor("#71717A"))
            setTextColor(Color.parseColor("#FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            maxLines = 2
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#1E1E22"))
                setStroke(dp(1), Color.parseColor("#2A2A30"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submitInlineReply()
                    true
                } else {
                    false
                }
            }
        }
        val rSend = TextView(this).apply {
            text = tr("전송", "Send")
            setTextColor(Color.parseColor("#FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#3B82F6"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dp(8)
            }
            setOnClickListener { submitInlineReply() }
        }
        rRow.addView(rInput)
        rRow.addView(rSend)

        eCard.addView(headerRow)
        eCard.addView(eBody)
        eCard.addView(pTrack)
        eCard.addView(rRow)
        eCard.addView(eActions)

        pill.addView(
            cRow,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        pill.addView(
            eCard,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        // Touch gesture handler on pill (#6 configurable swipe & long-press)
        pill.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    downTime = System.currentTimeMillis()
                    autoCollapseTask?.let { mainHandler.removeCallbacks(it) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = event.rawX - touchStartX
                    val dy = event.rawY - touchStartY
                    val dt = System.currentTimeMillis() - downTime
                    val curCfg = SpotPrefs.load(this)
                    val lockedIconOnly = isDeviceLocked() && curCfg.lockscreenMode == "icon_only"
                    when {
                        queue.isEmpty() -> {
                            when {
                                dy > dp(18) && abs(dy) > abs(dx) && curCfg.idleSwipeDownAction != "none" -> {
                                    runIdleShortcut(curCfg.idleSwipeDownAction, curCfg)
                                }
                                abs(dx) < dp(12) && abs(dy) < dp(12) -> {
                                    if (dt > 450L && curCfg.idleLongPressAction != "none") {
                                        runIdleShortcut(curCfg.idleLongPressAction, curCfg)
                                    } else {
                                        val now = System.currentTimeMillis()
                                        if (curCfg.idleDoubleTapAction != "none" && now - lastIdleTapMs < 320L) {
                                            lastIdleTapMs = 0L
                                            runIdleShortcut(curCfg.idleDoubleTapAction, curCfg)
                                        } else {
                                            lastIdleTapMs = now
                                        }
                                    }
                                }
                            }
                        }
                        abs(dx) > dp(46) && !replyOpen -> {
                            triggerHaptic(curCfg)
                            runGestureAction(curCfg.swipeAction)
                        }
                        dy < -dp(22) && expanded -> {
                            triggerHaptic(curCfg)
                            closeReplyBox(refresh = false)
                            expanded = false
                            if (queue.firstOrNull()?.key?.startsWith("missed-") == true) {
                                queue.removeAll { it.key.startsWith("missed-") }
                                lastActionsSignature = null
                            }
                            refreshOverlay(animate = true)
                        }
                        dy > dp(22) && !expanded -> {
                            if (!lockedIconOnly) {
                                triggerHaptic(curCfg)
                                expanded = true
                                refreshOverlay(animate = true)
                            }
                        }
                        abs(dx) < dp(12) && abs(dy) < dp(12) -> {
                            if (dt > 450L && !expanded) {
                                triggerHaptic(curCfg, forceStrong = true)
                                runGestureAction(curCfg.longPressAction)
                            } else if (expanded) {
                                if (!replyOpen) {
                                    triggerHaptic(curCfg)
                                    openActiveNotification()
                                }
                            } else if (!lockedIconOnly) {
                                triggerHaptic(curCfg)
                                expanded = true
                                refreshOverlay(animate = true)
                            }
                        }
                    }
                    true
                }
                else -> false
            }
        }

        // Detached secondary dual popup bubble
        val bubble = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#000000"))
                setStroke(dp(1), Color.parseColor("#2A2A30"))
            }
            visibility = View.GONE
            elevation = dp(6).toFloat()
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                if (queue.size >= 2) {
                    triggerHaptic()
                    closeReplyBox(refresh = false)
                    val first = queue.removeAt(0)
                    queue.add(first)
                    refreshOverlay(animate = true)
                }
            }
        }

        val leftSpacer = View(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(1)).apply {
                marginEnd = dp(8)
            }
        }
        leftSpacer.tag = "dual_left_spacer"

        wrapper.addView(leftSpacer)
        wrapper.addView(pill, LinearLayout.LayoutParams(currentW, currentH))
        wrapper.addView(bubble)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = dp(cfg.offsetXDp)
            y = if (cfg.notchStyle) 0 else dp(cfg.offsetYDp)
            applyDisplayCutoutMode(this)
        }

        rootWrapper = wrapper
        mainPill = pill
        secondaryBubble = bubble
        collapsedRow = cRow
        collapsedIcon = cIcon
        collapsedRightSlot = rSlot
        collapsedDot = cDot
        collapsedLabel = cLabel
        eqContainer = eq
        expandedCard = eCard
        expandedIcon = eIcon
        expandedTitle = eTitle
        expandedMeta = eMeta
        expandedBody = eBody
        progressTrack = pTrack
        progressFill = pFill
        progressRest = pRest
        expandedActionsRow = eActions
        closeHitAreaView = closeHitArea
        replyRow = rRow
        replyInput = rInput
        replySendBtn = rSend
        windowParams = params

        windowManager?.addView(wrapper, params)
        refreshOverlay(animate = false)
    }

    private fun runGestureAction(action: String) {
        val item = queue.firstOrNull() ?: return
        when (action) {
            "collapse" -> {
                closeReplyBox(refresh = false)
                expanded = false
                if (item.key.startsWith("missed-")) {
                    queue.removeAll { it.key.startsWith("missed-") }
                    lastActionsSignature = null
                }
                refreshOverlay(animate = true)
            }
            "open" -> openActiveNotification()
            "mute_1h" -> {
                if (!item.key.startsWith("preview-") && !item.key.startsWith("missed-") && !item.isFlashlight) {
                    SpotPrefs.mutePackageForMs(this, item.packageName, 3_600_000L)
                    Toast.makeText(
                        this,
                        tr("${item.appName} 알림 1시간 숨김", "${item.appName} muted for 1 hour"),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                removeNotification(item.key, recordHistory = true, reason = tr("1시간숨김", "Muted 1h"))
            }
            else -> {
                if (item.isFlashlight && !item.key.startsWith("preview-")) {
                    turnOffFlashlight()
                } else {
                    removeNotification(item.key, recordHistory = true, reason = tr("닫음", "Dismissed"))
                }
            }
        }
    }

    private fun openReplyBox(item: SpotPayload) {
        val input = replyInput ?: return
        replyOpen = true
        replyTargetKey = item.key
        replyRow?.visibility = View.VISIBLE
        autoCollapseTask?.let { mainHandler.removeCallbacks(it) }
        input.setText("")
        input.hint = tr("${item.appName}에 바로 답장...", "Reply to ${item.appName}...")
        replySendBtn?.text = tr("전송", "Send")
        lastActionsSignature = null
        refreshOverlay(animate = false)
        input.requestFocus()
        mainHandler.postDelayed({
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }, 80L)
    }

    private fun closeReplyBox(refresh: Boolean = true) {
        if (!replyOpen && replyRow?.visibility == View.GONE) return
        replyOpen = false
        replyTargetKey = null
        replyInput?.let { et ->
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(et.windowToken, 0)
            et.clearFocus()
        }
        replyRow?.visibility = View.GONE
        lastActionsSignature = null
        if (refresh) refreshOverlay(animate = false)
    }

    private fun submitInlineReply() {
        val item = queue.firstOrNull() ?: return
        val text = replyInput?.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        val replyAction = item.replyAction
        if (replyAction != null) {
            val sent = SpotNotificationListener.instance?.sendInlineReply(replyAction, text) == true
            if (sent) {
                Toast.makeText(this, tr("답장을 전송했습니다", "Reply sent"), Toast.LENGTH_SHORT).show()
                closeReplyBox(refresh = false)
                removeNotification(item.key, recordHistory = true, reason = tr("답장", "Replied"))
            } else {
                Toast.makeText(this, tr("답장 전송에 실패해 앱을 엽니다", "Could not send reply; opening app"), Toast.LENGTH_SHORT).show()
                closeReplyBox(refresh = false)
                openActiveNotification()
            }
        } else {
            closeReplyBox(refresh = false)
            openActiveNotification()
        }
    }

    /** Android 14/15(One UI 6+) 백그라운드 액티비티 실행 제한을 허용하여 PendingIntent 전송 */
    private fun sendPendingIntent(pi: PendingIntent?): Boolean {
        pi ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                    )
                    .toBundle()
                pi.send(this, 0, null, null, null, null, opts)
            } else {
                pi.send()
            }
            true
        } catch (_: Throwable) {
            runCatching { pi.send() }.isSuccess
        }
    }

    private fun openActiveNotification() {
        val item = queue.firstOrNull() ?: return
        if (item.isFlashlight && !item.key.startsWith("preview-")) {
            turnOffFlashlight()
            return
        }
        val opened = sendPendingIntent(item.contentIntent)
        if (!opened) {
            if (item.isHotspot) {
                runCatching {
                    val i = Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                }
            } else if (!item.key.startsWith("preview-")) {
                packageManager.getLaunchIntentForPackage(item.packageName)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(it)
                }
            }
        }
        if (!item.key.startsWith("preview-") && !item.key.startsWith("missed-") && !item.isSensitive) {
            SpotHistoryStore.record(
                this,
                SpotHistoryEntry(
                    packageName = item.packageName,
                    appName = item.appName,
                    title = item.title,
                    text = item.text,
                    timeLabel = item.timeLabel,
                    timestamp = System.currentTimeMillis(),
                    accentColor = item.accentColor,
                    reason = tr("열기", "Opened"),
                ),
            )
        }
        closeReplyBox(refresh = false)
        // 리디렉션 후 알림 제거 (오버레이 큐 + 제거 가능한 일반 알림은 상태바에서도 제거)
        queue.removeAll { it.key == item.key }
        lastActionsSignature = null
        if (!item.key.startsWith("missed-") && !item.isMedia && !item.isTimer && !item.isCall && !item.isRecording && !item.isHotspot && item.isClearable) {
            runCatching { SpotNotificationListener.instance?.cancelNotification(item.key) }
        }
        expanded = false
        refreshOverlay(animate = true)
    }

    private fun cancelAutoCollapse() {
        autoCollapseTask?.let { mainHandler.removeCallbacks(it) }
        autoCollapseTask = null
    }

    private fun scheduleAutoCollapse(delayMs: Long) {
        cancelAutoCollapse()
        val task = Runnable {
            autoCollapseTask = null
            if (expanded && !replyOpen) {
                expanded = false
                if (queue.firstOrNull()?.key?.startsWith("missed-") == true) {
                    queue.removeAll { it.key.startsWith("missed-") }
                    lastActionsSignature = null
                }
                refreshOverlay(animate = true)
            }
        }
        autoCollapseTask = task
        mainHandler.postDelayed(task, delayMs)
    }

    fun applyAutoCollapseSetting() {
        mainHandler.post {
            if (expanded && !replyOpen) {
                cancelAutoCollapse()
                refreshOverlay(animate = false)
            }
        }
    }

    private fun pulseCollapsed() {
        val pill = mainPill ?: return
        pill.animate().cancel()
        pill.scaleX = 0.94f
        pill.scaleY = 0.94f
        pill.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(240L)
            .setInterpolator(OvershootInterpolator(1.6f))
            .start()
    }

    private fun scheduleBurnInShift() {
        burnInTask?.let { mainHandler.removeCallbacks(it) }
        val task = object : Runnable {
            override fun run() {
                val cfg = SpotPrefs.load(this@DynamicIslandOverlayService)
                val powerSaving = SpotPrefs.isBatterySaverActive(this@DynamicIslandOverlayService, cfg)
                if (cfg.labBurnInShift && rootWrapper?.visibility == View.VISIBLE) {
                    burnInStep = (burnInStep + 1) % 4
                    refreshOverlay(animate = false)
                }
                mainHandler.postDelayed(this, if (powerSaving) 180_000L else 60_000L)
            }
        }
        burnInTask = task
        mainHandler.postDelayed(task, 60_000L)
    }

    private fun formatElapsed(startMs: Long): String {
        val sec = ((System.currentTimeMillis() - startMs) / 1000L).coerceAtLeast(0L)
        val m = sec / 60L
        val s = sec % 60L
        return if (m >= 60L) {
            String.format("%d:%02d:%02d", m / 60L, m % 60L, s)
        } else {
            String.format("%02d:%02d", m, s)
        }
    }

    private fun startChronometer(item: SpotPayload) {
        if (item.chronometerStartMs <= 0L) {
            stopChronometer()
            return
        }
        if (chronometerTask != null) return
        val task = object : Runnable {
            override fun run() {
                val cur = queue.firstOrNull()
                if (cur == null || cur.chronometerStartMs <= 0L) {
                    stopChronometer()
                    return
                }
                val formatted = formatElapsed(cur.chronometerStartMs)
                if (!expanded) {
                    collapsedLabel?.text = formatted
                } else {
                    expandedMeta?.text = "${cur.appName} · $formatted"
                }
                val saving = SpotPrefs.isBatterySaverActive(this@DynamicIslandOverlayService)
                val nextDelayMs = when {
                    saving && !expanded -> 5_000L
                    saving -> 2_000L
                    else -> 1_000L
                }
                mainHandler.postDelayed(this, nextDelayMs)
            }
        }
        chronometerTask = task
        mainHandler.postDelayed(task, 1_000L)
    }

    private fun stopChronometer() {
        chronometerTask?.let { mainHandler.removeCallbacks(it) }
        chronometerTask = null
    }

    private fun isEcoBatteryMode(cfg: SpotConfig): Boolean {
        if (!cfg.labEcoBatterySaver) return false
        val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return pct in 1..20
    }

    private fun updateVisibilityOnly() {
        val wrapper = rootWrapper ?: return
        val cfg = SpotPrefs.load(this)
        val powerSaving = SpotPrefs.isBatterySaverActive(this, cfg)
        val lockedHide = isDeviceLocked() && cfg.lockscreenMode == "hide"
        val item = queue.firstOrNull()
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val shouldHide = !cfg.enabled ||
            lockedHide ||
            (cfg.labAutoHideLandscape && isLandscape) ||
            (cfg.hideWhenAppOpen && item != null && item.packageName == activePackage && item.packageName != packageName && !item.key.startsWith("missed-")) ||
            (item == null && (!cfg.alwaysShowCutout || powerSaving))
        val wasVisible = wrapper.visibility == View.VISIBLE
        if (shouldHide) {
            if (wasVisible) {
                stopEqAnimation()
                stopChronometer()
                wrapper.visibility = View.GONE
            }
        } else if (!wasVisible) {
            wrapper.visibility = View.VISIBLE
            refreshOverlay(animate = false)
        }
    }

    fun refreshOverlay(animate: Boolean = false) {
        val wrapper = rootWrapper ?: return
        val pill = mainPill ?: return
        val params = windowParams ?: return
        val cfg = SpotPrefs.load(this)
        val powerSaving = SpotPrefs.isBatterySaverActive(this, cfg)
        syncTorchWatcher(cfg)
        closeHitAreaView?.contentDescription = tr("알림 닫기", "Dismiss notification")
        replySendBtn?.text = tr("전송", "Send")
        val item = queue.firstOrNull()
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val isLocked = isDeviceLocked()
        val lockedIconOnly = isLocked && cfg.lockscreenMode == "icon_only"

        // 잠금화면 숨김 모드
        if (isLocked && cfg.lockscreenMode == "hide") {
            stopEqAnimation()
            stopChronometer()
            wrapper.visibility = View.GONE
            return
        }

        if (lockedIconOnly && expanded) {
            closeReplyBox(refresh = false)
            expanded = false
        }

        // 실험실: 유튜브·게임 가로 전체 화면 자동 숨김
        if (cfg.labAutoHideLandscape && isLandscape) {
            stopEqAnimation()
            stopChronometer()
            wrapper.visibility = View.GONE
            return
        }

        if (!cfg.enabled || (item == null && (!cfg.alwaysShowCutout || powerSaving))) {
            stopEqAnimation()
            stopChronometer()
            wrapper.visibility = View.GONE
            return
        }

        if (cfg.hideWhenAppOpen && item != null && item.packageName == activePackage && item.packageName != packageName && !item.key.startsWith("missed-")) {
            stopEqAnimation()
            stopChronometer()
            wrapper.visibility = View.GONE
            return
        }

        wrapper.visibility = View.VISIBLE
        // Concave ears only when collapsed in Notch Mode; expanded Notch turns into a rounded card flush at y=0!
        val isNotchCollapsed = cfg.notchStyle && !expanded
        val notchEarPx = if (isNotchCollapsed) dp(12) else 0
        val notchDropPx = if (isNotchCollapsed) dp(cfg.offsetYDp.coerceIn(0, 32)) else 0
        val bgSig = "${cfg.notchStyle}|$expanded|${cfg.cornerRadiusPct}|${cfg.colorMode}|${item?.accentColor}|${item?.isMedia}|${item?.isVip}"
        if (bgSig != lastBgSignature) {
            lastBgSignature = bgSig
            pill.background = buildSolidBackground(cfg, expanded, item)
        }
        pill.elevation = if (cfg.notchStyle) 0f else dp(6).toFloat()
        if (pill.paddingLeft != notchEarPx || pill.paddingRight != notchEarPx) {
            pill.setPadding(notchEarPx, 0, notchEarPx, 0)
        }
        applyDisplayCutoutMode(params)

        // Allow keyboard focus ONLY while inline reply box is open (#3)
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!replyOpen) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        val hasIdleShortcut = cfg.idleDoubleTapAction != "none" ||
            cfg.idleLongPressAction != "none" ||
            cfg.idleSwipeDownAction != "none"
        if (cfg.labPassThroughIdle && item == null && !hasIdleShortcut) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        params.flags = flags

        val secondary = if (cfg.allowTwoPopups && !powerSaving && !expanded && queue.size >= 2) queue[1] else null
        val leftSpacer = wrapper.findViewWithTag<View>("dual_left_spacer")
        if (secondary != null) {
            secondaryBubble?.visibility = View.VISIBLE
            leftSpacer?.visibility = View.INVISIBLE
            val secSrc = secondary.largeIcon ?: secondary.appIcon
            if (secSrc !== lastSecondaryIconSrc) {
                lastSecondaryIconSrc = secSrc
                secondaryBubble?.setImageBitmap(circularCrop(secSrc))
            }
        } else {
            secondaryBubble?.visibility = View.GONE
            leftSpacer?.visibility = View.GONE
        }

        val targetW: Int
        val targetH: Int

        if (item == null) {
            // Idle punch-hole cutout pill
            stopEqAnimation()
            stopChronometer()
            collapsedRow?.visibility = View.GONE
            expandedCard?.visibility = View.GONE
            targetW = dp((38 + (cfg.widthDeltaDp * 0.4f).roundToInt()).coerceIn(28, 120)) + notchEarPx * 2
            val idleH = dp((28 + (cfg.heightDeltaDp * 0.5f).roundToInt()).coerceIn(24, 58))
            targetH = idleH + notchDropPx + (if (cfg.notchStyle) dp(6) else 0)
        } else if (!expanded) {
            // Collapsed dynamicSpot pill wrapping symmetrically around the Galaxy S23+ camera hole!
            expandedCard?.visibility = View.GONE
            expandedCard?.alpha = 0f
            collapsedRow?.visibility = View.VISIBLE

            val iconBmp = item.largeIcon ?: item.appIcon
            if (iconBmp !== lastCollapsedIconSrc) {
                lastCollapsedIconSrc = iconBmp
                collapsedIcon?.setImageBitmap(circularCrop(iconBmp))
            }

            val hasProgress = cfg.showProgressSummary && item.progress >= 0 && item.progressMax > 0
            when {
                lockedIconOnly -> {
                    stopEqAnimation()
                    stopChronometer()
                    eqContainer?.visibility = View.GONE
                    collapsedLabel?.visibility = View.GONE
                    collapsedDot?.visibility = View.VISIBLE
                    (collapsedDot?.background as? GradientDrawable)?.setColor(item.accentColor)
                    collapsedRightSlot?.layoutParams?.width = dp(20)
                }
                item.isMedia && (cfg.showVisualizer || cfg.pinActiveAudioEq) -> {
                    stopChronometer()
                    collapsedDot?.visibility = View.GONE
                    collapsedLabel?.visibility = View.GONE
                    eqContainer?.visibility = View.VISIBLE
                    setEqColor(item.accentColor)
                    if (resolveMediaPlaying(item) && !powerSaving) {
                        startEqAnimation()
                    } else {
                        stopEqAnimation(resetLow = true)
                    }
                    collapsedRightSlot?.layoutParams?.width = dp(24)
                }
                item.chronometerStartMs > 0L -> {
                    stopEqAnimation()
                    collapsedDot?.visibility = View.GONE
                    eqContainer?.visibility = View.GONE
                    collapsedLabel?.visibility = View.VISIBLE
                    collapsedLabel?.text = formatElapsed(item.chronometerStartMs)
                    collapsedLabel?.setTextColor(item.accentColor)
                    collapsedRightSlot?.layoutParams?.width = dp(42)
                    startChronometer(item)
                }
                hasProgress -> {
                    stopEqAnimation()
                    stopChronometer()
                    collapsedDot?.visibility = View.GONE
                    eqContainer?.visibility = View.GONE
                    collapsedLabel?.visibility = View.VISIBLE
                    val pct = ((item.progress * 100f) / item.progressMax).roundToInt().coerceIn(0, 100)
                    collapsedLabel?.text = "${pct}%"
                    collapsedLabel?.setTextColor(item.accentColor)
                    collapsedRightSlot?.layoutParams?.width = dp(38)
                }
                item.isTimer || item.isFlashlight || item.isHotspot -> {
                    stopEqAnimation()
                    stopChronometer()
                    collapsedDot?.visibility = View.GONE
                    eqContainer?.visibility = View.GONE
                    collapsedLabel?.visibility = View.VISIBLE
                    collapsedLabel?.text = when {
                        item.isFlashlight -> "ON"
                        item.isHotspot -> "AP"
                        else -> item.timeLabel.take(5)
                    }
                    collapsedLabel?.setTextColor(item.accentColor)
                    collapsedRightSlot?.layoutParams?.width = dp(34)
                }
                else -> {
                    stopEqAnimation()
                    stopChronometer()
                    eqContainer?.visibility = View.GONE
                    collapsedLabel?.visibility = View.GONE
                    collapsedDot?.visibility = View.VISIBLE
                    (collapsedDot?.background as? GradientDrawable)?.setColor(item.accentColor)
                    collapsedRightSlot?.layoutParams?.width = dp(20)
                }
            }

            // Generous clearance from concave notch walls and bottom edge even when height is reduced
            val contentH = dp((36 + (cfg.heightDeltaDp * 0.55f).roundToInt()).coerceIn(if (cfg.notchStyle) 30 else 26, 62))
            val padTop = if (cfg.notchStyle) notchDropPx + dp(5) else dp(3)
            val padBottom = if (cfg.notchStyle) dp(5) else dp(3)
            val padH = if (cfg.notchStyle) dp(12) else dp(8)
            collapsedRow?.setPadding(padH, padTop, padH, padBottom)

            val hasWideLabel = !lockedIconOnly && (item.isTimer || item.chronometerStartMs > 0L || hasProgress)
            val baseCollapsedW = when {
                hasWideLabel && cfg.notchStyle -> 166
                hasWideLabel -> 154
                cfg.notchStyle -> 144
                else -> 132
            }
            targetW = dp((baseCollapsedW + (cfg.widthDeltaDp * 0.45f).roundToInt()).coerceIn(112, 260)) + notchEarPx * 2
            targetH = contentH + padTop + padBottom - dp(if (cfg.notchStyle) 2 else 6)

            // Keep collapsed icon proportional with safe margin away from the notch border
            val iconSize = (contentH - dp(12)).coerceIn(dp(16), dp(22))
            collapsedIcon?.layoutParams = (collapsedIcon?.layoutParams as LinearLayout.LayoutParams).apply {
                width = iconSize
                height = iconSize
            }
        } else {
            // Expanded dynamicSpot notification card (NEVER shrink below measured content height!)
            stopEqAnimation()
            collapsedRow?.visibility = View.GONE
            expandedCard?.visibility = View.VISIBLE

            val compactDelta = cfg.heightDeltaDp.coerceIn(-20, 30)
            val cardPadV = when {
                compactDelta < -8 -> dp(10)
                compactDelta > 10 -> dp(18)
                else -> dp(14)
            }
            val bodyTopMargin = if (compactDelta < -8) dp(6) else dp(10)
            val actionsTopMargin = if (compactDelta < -8) dp(8) else dp(12)
            val btnHeightPx = dp((38 + (compactDelta * 0.25f).roundToInt()).coerceIn(34, 46))

            expandedCard?.setPadding(dp(16), cardPadV, dp(16), cardPadV)
            (expandedBody?.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.topMargin = bodyTopMargin
                expandedBody?.layoutParams = it
            }
            (progressTrack?.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.topMargin = bodyTopMargin
                progressTrack?.layoutParams = it
            }
            (expandedActionsRow?.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.topMargin = actionsTopMargin
                expandedActionsRow?.layoutParams = it
            }

            val iconBmp = item.largeIcon ?: item.appIcon
            if (iconBmp !== lastExpandedIconSrc) {
                lastExpandedIconSrc = iconBmp
                expandedIcon?.setImageBitmap(circularCrop(iconBmp))
            }
            expandedTitle?.text = item.title
            if (item.chronometerStartMs > 0L) {
                expandedMeta?.text = "${item.appName} · ${formatElapsed(item.chronometerStartMs)}"
                startChronometer(item)
            } else {
                stopChronometer()
                expandedMeta?.text = if (item.isVip) "VIP · ${item.appName} · ${item.timeLabel}" else "${item.appName} · ${item.timeLabel}"
            }
            expandedBody?.maxLines = cfg.maxTextLines
            expandedBody?.text = item.text

            val showProgress = cfg.showProgressSummary && item.progress >= 0 && item.progressMax > 0
            if (showProgress) {
                val pct = ((item.progress * 100f) / item.progressMax).roundToInt().coerceIn(0, 100)
                val fillW = if (pct == 0) 0f else pct.coerceAtLeast(4).toFloat()
                progressTrack?.visibility = View.VISIBLE
                (progressFill?.background as? GradientDrawable)?.setColor(item.accentColor)
                (progressFill?.layoutParams as? LinearLayout.LayoutParams)?.let {
                    it.weight = fillW
                    progressFill?.layoutParams = it
                }
                (progressRest?.layoutParams as? LinearLayout.LayoutParams)?.let {
                    it.weight = (100f - fillW).coerceAtLeast(0f)
                    progressRest?.layoutParams = it
                }
            } else {
                progressTrack?.visibility = View.GONE
            }

            replyRow?.visibility = if (replyOpen && item.replyAction != null) View.VISIBLE else View.GONE

            rebuildActionButtons(item, cfg, btnHeightPx)

            val screenW = resources.displayMetrics.widthPixels
            val bodyW = ((screenW - dp(24)) * (cfg.maxWidthPct / 100f)).roundToInt().coerceAtLeast(dp(260))
            val innerW = bodyW.coerceAtLeast(dp(236))
            targetW = bodyW

            expandedCard?.measure(
                View.MeasureSpec.makeMeasureSpec(innerW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            val measuredH = expandedCard?.measuredHeight ?: dp(144)
            val extraH = if (cfg.heightDeltaDp > 0) dp((cfg.heightDeltaDp * 0.4f).roundToInt()) else 0
            targetH = measuredH + extraH
        }

        // 실험실: AMOLED 번인 방지 픽셀 시프트 (±1dp 순환)
        val shiftX = if (cfg.labBurnInShift && !expanded) listOf(0, 1, 0, -1)[burnInStep] else 0
        val shiftY = if (cfg.labBurnInShift && !expanded && !cfg.notchStyle) listOf(0, 0, 1, 0)[burnInStep] else 0
        params.x = dp(cfg.offsetXDp + shiftX)
        params.y = when {
            cfg.notchStyle -> 0 // Always flush to top edge (both collapsed notch and rounded expanded card!)
            expanded -> maxOf(dp(cfg.offsetYDp), dp(12))
            else -> dp(cfg.offsetYDp + shiftY)
        }
        val paramsHash = ((params.x * 31 + params.y) * 31 + params.flags) * 31 +
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) params.layoutInDisplayCutoutMode else 0)
        if (paramsHash != lastLayoutParamsHash) {
            lastLayoutParamsHash = paramsHash
            runCatching { windowManager?.updateViewLayout(wrapper, params) }
        }

        if (expanded && !replyOpen && cfg.labAutoCollapseSec > 0 && item != null) {
            if (autoCollapseTask == null) {
                val baseSec = if (item.key.startsWith("missed-")) maxOf(cfg.labAutoCollapseSec, 8) else cfg.labAutoCollapseSec
                val collapseSec = if (powerSaving) minOf(baseSec, 3) else baseSec
                scheduleAutoCollapse(collapseSec * 1000L)
            }
        } else {
            cancelAutoCollapse()
        }

        if (animate && !powerSaving && (currentW != targetW || currentH != targetH)) {
            animatePillSize(targetW, targetH, cfg.fastAnimation)
            if (expanded) {
                expandedCard?.alpha = 0f
                expandedCard?.animate()?.alpha(1f)?.setStartDelay(45L)?.setDuration(150L)?.start()
            }
        } else {
            morphAnimator?.cancel()
            val sizeChanged = currentW != targetW || currentH != targetH
            currentW = targetW
            currentH = targetH
            if (sizeChanged) {
                val lp = pill.layoutParams as LinearLayout.LayoutParams
                lp.width = targetW
                lp.height = targetH
                pill.layoutParams = lp
            }
            if (expanded) expandedCard?.alpha = 1f
        }
    }

    private enum class MediaGlyph { PREV, PLAY, PAUSE, NEXT }

    private fun resolveMediaPlaying(item: SpotPayload): Boolean {
        val isPreview = item.key.startsWith("preview-")
        if (isPreview) return previewMusicPlaying
        val now = System.currentTimeMillis()
        if (item.key == optimisticMediaKey && now < optimisticMediaUntilMs) {
            optimisticMediaPlaying?.let { return it }
        }
        val token = item.mediaToken
        if (token != null) {
            return runCatching {
                val state = MediaController(this, token).playbackState?.state
                state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
            }.getOrDefault(item.isMediaPlaying)
        }
        return item.isMediaPlaying
    }

    private fun buildMediaButton(
        glyph: MediaGlyph,
        label: String,
        sizePx: Int,
        isCenter: Boolean,
        marginStartPx: Int,
        onClick: () -> Unit,
    ): FrameLayout {
        val iconColor = Color.parseColor("#FFFFFF")
        val bgColor = if (isCenter) Color.parseColor("#2EA067") else Color.parseColor("#121215")
        return FrameLayout(this).apply {
            contentDescription = label
            isClickable = true
            isFocusable = false
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bgColor)
                if (!isCenter) setStroke(dp(1), Color.parseColor("#2A2A30"))
            }
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                if (marginStartPx > 0) marginStart = marginStartPx
            }
            val iconView = ImageView(this@DynamicIslandOverlayService).apply {
                setImageDrawable(MediaGlyphDrawable(glyph, iconColor))
                layoutParams = FrameLayout.LayoutParams(
                    if (isCenter) dp(22) else dp(20),
                    if (isCenter) dp(22) else dp(20),
                    Gravity.CENTER,
                )
            }
            addView(iconView)
            setOnClickListener {
                triggerHaptic()
                cancelAutoCollapse()
                onClick()
                refreshOverlay(animate = false)
            }
        }
    }

    private fun rebuildActionButtons(item: SpotPayload, cfg: SpotConfig, btnHeightPx: Int) {
        val row = expandedActionsRow ?: return
        if (!cfg.showBackgroundActions) {
            row.visibility = View.GONE
            lastActionsSignature = null
            return
        }
        row.visibility = View.VISIBLE

        val isPreview = item.key.startsWith("preview-")
        if (item.isMedia) {
            val isPlaying = resolveMediaPlaying(item)
            val centerGlyph = if (isPlaying) MediaGlyph.PAUSE else MediaGlyph.PLAY
            val signature = "media|${item.key}|$isPlaying|$btnHeightPx|${item.mediaToken != null}|${item.actions.size}"
            if (signature == lastActionsSignature && row.childCount == 3) {
                return
            }
            lastActionsSignature = signature
            row.removeAllViews()
            row.gravity = Gravity.CENTER

            val sideSize = maxOf(btnHeightPx + dp(2), dp(42))
            val centerSize = maxOf(btnHeightPx + dp(6), dp(46))
            val token = item.mediaToken

            // Fallback PendingIntents in case an app lacks MediaSession.Token
            val prevAction = item.actions.firstOrNull {
                val l = it.title.lowercase()
                l.contains("prev") || l.contains("이전") || l.contains("rewind") || l.contains("되감")
            } ?: item.actions.getOrNull(0)
            val toggleAction = item.actions.firstOrNull {
                val l = it.title.lowercase()
                l.contains("pause") || l.contains("play") || l.contains("resume") ||
                    l.contains("일시") || l.contains("재생") || l.contains("정지") || l.contains("멈")
            } ?: if (item.actions.size == 3) item.actions.getOrNull(1) else null
            val nextAction = item.actions.firstOrNull {
                val l = it.title.lowercase()
                l.contains("next") || l.contains("다음") || l.contains("skip") || l.contains("forward")
            } ?: item.actions.lastOrNull()

            val prevIntent = prevAction?.intent
            val toggleIntent = toggleAction?.intent
            val nextIntent = nextAction?.intent

            // ALWAYS render all 3 buttons: Previous (|<), Play/Pause (▶/||), Next (>|)
            row.addView(buildMediaButton(MediaGlyph.PREV, tr("이전 곡", "Previous"), sideSize, false, 0) {
                when {
                    token != null -> runCatching {
                        MediaController(this@DynamicIslandOverlayService, token).transportControls.skipToPrevious()
                    }
                    prevIntent != null -> sendPendingIntent(prevIntent)
                    !isPreview -> openActiveNotification()
                }
            })
            row.addView(buildMediaButton(centerGlyph, if (isPlaying) tr("일시정지", "Pause") else tr("재생", "Play"), centerSize, true, dp(18)) {
                val nextPlaying = !isPlaying
                if (isPreview) {
                    previewMusicPlaying = nextPlaying
                } else {
                    optimisticMediaKey = item.key
                    optimisticMediaPlaying = nextPlaying
                    optimisticMediaUntilMs = System.currentTimeMillis() + 900L
                    when {
                        token != null -> runCatching {
                            val tc = MediaController(this@DynamicIslandOverlayService, token).transportControls
                            if (isPlaying) tc.pause() else tc.play()
                        }
                        toggleIntent != null -> sendPendingIntent(toggleIntent)
                        else -> openActiveNotification()
                    }
                }
                lastActionsSignature = null
                refreshOverlay(animate = false)
            })
            row.addView(buildMediaButton(MediaGlyph.NEXT, tr("다음 곡", "Next"), sideSize, false, dp(18)) {
                when {
                    token != null -> runCatching {
                        MediaController(this@DynamicIslandOverlayService, token).transportControls.skipToNext()
                    }
                    nextIntent != null -> sendPendingIntent(nextIntent)
                    !isPreview -> openActiveNotification()
                }
            })
            return
        }

        val buttonsToShow = if (item.actions.isNotEmpty()) {
            item.actions.take(3)
        } else {
            listOf(
                SpotAction(tr("열기", "Open"), item.contentIntent),
                SpotAction(tr("닫기", "Close"), null),
            )
        }

        val langKey = SpotStrings.resolveLang(this).name
        val actionKey = buttonsToShow.joinToString(",") { "${it.title}:${System.identityHashCode(it.intent)}" }
        val signature = "${item.key}|$langKey|$replyOpen|$btnHeightPx|$actionKey"
        if (signature == lastActionsSignature && row.childCount == buttonsToShow.size) {
            return
        }
        lastActionsSignature = signature
        row.removeAllViews()

        row.gravity = Gravity.CENTER_VERTICAL
        buttonsToShow.forEachIndexed { idx, action ->
            val labelLower = action.title.lowercase()
            val isDismissLabel = labelLower == "닫기" || labelLower == "삭제" ||
                labelLower == "delete" || labelLower == "dismiss" || labelLower == "close"
            val isReplyLabel = cfg.inlineReplyEnabled && item.replyAction != null &&
                (labelLower.contains("답장") || labelLower.contains("reply"))
            val isTurnOffTorch = item.isFlashlight &&
                (labelLower == "끄기" || labelLower == "turn off" || labelLower == "off")
            val isPrimary = idx == buttonsToShow.lastIndex && !isDismissLabel
            val isMissedCycleBtn = item.key == "missed-history" &&
                (labelLower.startsWith("다음") || labelLower.startsWith("next"))
            val btn = TextView(this).apply {
                text = if (isReplyLabel && replyOpen) tr("취소", "Cancel") else action.title
                setTextColor(Color.parseColor("#FFFFFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                gravity = Gravity.CENTER
                includeFontPadding = true
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                minHeight = btnHeightPx
                setPadding(dp(10), 0, dp(10), 0)
                isClickable = true
                isFocusable = false
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = (btnHeightPx / 2f)
                    when {
                        isTurnOffTorch -> setColor(Color.parseColor("#E07A3A"))
                        isDismissLabel -> setColor(Color.parseColor("#E05252"))
                        isPrimary -> setColor(Color.parseColor("#3B82F6"))
                        else -> {
                            setColor(Color.parseColor("#1E1E22"))
                            setStroke(dp(1), Color.parseColor("#2A2A30"))
                        }
                    }
                }
                layoutParams = LinearLayout.LayoutParams(0, btnHeightPx, 1f).apply {
                    if (idx > 0) marginStart = dp(8)
                }
                setOnClickListener {
                    triggerHaptic()
                    when {
                        isMissedCycleBtn -> {
                            openMissedHistoryPopup(missedHistoryIndex + 1)
                        }
                        isTurnOffTorch -> {
                            if (isPreview) removeNotification(item.key, recordHistory = false)
                            else turnOffFlashlight()
                        }
                        isReplyLabel -> {
                            if (replyOpen) closeReplyBox(refresh = true)
                            else openReplyBox(item)
                        }
                        isDismissLabel && action.intent == null -> {
                            removeNotification(item.key, recordHistory = true, reason = tr("닫음", "Dismissed"))
                        }
                        action.intent != null -> {
                            val sent = sendPendingIntent(action.intent)
                            if (isDismissLabel) {
                                removeNotification(item.key, recordHistory = true, reason = tr("닫음", "Dismissed"))
                            } else if (sent) {
                                expanded = false
                                refreshOverlay(animate = true)
                            } else {
                                openActiveNotification()
                            }
                        }
                        else -> openActiveNotification()
                    }
                }
            }
            row.addView(btn)
        }
    }

    /** 그라데이션 없는 순수 플랫 벡터 미디어 컨트롤 아이콘 Drawable */
    private class MediaGlyphDrawable(
        private val glyph: MediaGlyph,
        color: Int,
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        private val path = Path()
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            when (glyph) {
                MediaGlyph.PREV -> {
                    rect.set(w * 0.16f, h * 0.18f, w * 0.28f, h * 0.82f)
                    canvas.drawRoundRect(rect, w * 0.04f, w * 0.04f, paint)
                    path.reset()
                    path.moveTo(w * 0.82f, h * 0.19f)
                    path.lineTo(w * 0.34f, h * 0.50f)
                    path.lineTo(w * 0.82f, h * 0.81f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                MediaGlyph.NEXT -> {
                    path.reset()
                    path.moveTo(w * 0.18f, h * 0.19f)
                    path.lineTo(w * 0.66f, h * 0.50f)
                    path.lineTo(w * 0.18f, h * 0.81f)
                    path.close()
                    canvas.drawPath(path, paint)
                    rect.set(w * 0.72f, h * 0.18f, w * 0.84f, h * 0.82f)
                    canvas.drawRoundRect(rect, w * 0.04f, w * 0.04f, paint)
                }
                MediaGlyph.PLAY -> {
                    path.reset()
                    path.moveTo(w * 0.28f, h * 0.16f)
                    path.lineTo(w * 0.84f, h * 0.50f)
                    path.lineTo(w * 0.28f, h * 0.84f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                MediaGlyph.PAUSE -> {
                    val r = w * 0.05f
                    rect.set(w * 0.23f, h * 0.18f, w * 0.42f, h * 0.82f)
                    canvas.drawRoundRect(rect, r, r, paint)
                    rect.set(w * 0.58f, h * 0.18f, w * 0.77f, h * 0.82f)
                    canvas.drawRoundRect(rect, r, r, paint)
                }
            }
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /** Single ValueAnimator updating width+height once per frame to prevent layout thrashing */
    private fun animatePillSize(targetW: Int, targetH: Int, fast: Boolean) {
        val pill = mainPill ?: return
        morphAnimator?.cancel()

        val startW = currentW
        val startH = currentH
        if (startW == targetW && startH == targetH) return

        val duration = if (fast) 130L else 220L
        morphAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            interpolator = if (expanded) OvershootInterpolator(0.75f) else DecelerateInterpolator()
            addUpdateListener { va ->
                val t = va.animatedValue as Float
                val newW = (startW + (targetW - startW) * t).roundToInt()
                val newH = (startH + (targetH - startH) * t).roundToInt()
                if (newW != currentW || newH != currentH) {
                    currentW = newW
                    currentH = newH
                    val lp = pill.layoutParams as LinearLayout.LayoutParams
                    lp.width = newW
                    lp.height = newH
                    pill.layoutParams = lp
                }
            }
            start()
        }
    }

    /** GPU-only scaleY equalizer (zero requestLayout passes while music plays) */
    private fun startEqAnimation() {
        if (eqAnimator != null) return
        val cfg = SpotPrefs.load(this)
        val intervalMs = if (isEcoBatteryMode(cfg)) 420L else 180L
        val runner = object : Runnable {
            override fun run() {
                eqBars.forEach { bar ->
                    if (bar.height > 0) {
                        bar.pivotY = bar.height.toFloat()
                    }
                    val targetScale = 0.28f + (Math.random().toFloat() * 0.72f)
                    bar.animate()
                        .scaleY(targetScale)
                        .setDuration(intervalMs)
                        .start()
                }
                mainHandler.postDelayed(this, intervalMs)
            }
        }
        eqAnimator = runner
        mainHandler.post(runner)
    }

    private fun stopEqAnimation(resetLow: Boolean = false) {
        eqAnimator?.let { mainHandler.removeCallbacks(it) }
        eqAnimator = null
        if (resetLow) {
            eqBars.forEach { bar ->
                bar.animate().cancel()
                if (bar.height > 0) bar.pivotY = bar.height.toFloat()
                bar.scaleY = 0.35f
            }
        }
    }

    private fun setEqColor(color: Int) {
        eqBars.forEach { bar ->
            (bar.background as? GradientDrawable)?.setColor(color)
        }
    }

    /** Android 9+ 디스플레이 컷아웃 영역까지 밀착해 y=0 노치가 상단 베젤과 자연스럽게 연결되도록 설정 */
    private fun applyDisplayCutoutMode(params: WindowManager.LayoutParams) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    /** 그라데이션 없는 순수 플랫 배경 (노치 축소 시 오목 이어 / 확장 시 전체 둥근 테두리) */
    private fun buildSolidBackground(cfg: SpotConfig, isExpanded: Boolean, item: SpotPayload?): Drawable {
        val bgColor = when (cfg.colorMode) {
            "app" -> item?.accentColor ?: Color.parseColor("#000000")
            "auto" -> if (item != null && item.isMedia) Color.parseColor("#162920") else Color.parseColor("#121215")
            else -> Color.BLACK
        }
        val maxRadius = if (isExpanded) dp(30) else dp(24)
        val radius = maxRadius * (cfg.cornerRadiusPct / 100f)
        val strokeColor = if (item?.isVip == true) Color.parseColor("#EAB308") else Color.parseColor("#2A2A30")
        if (cfg.notchStyle && !isExpanded) {
            return NotchBezelDrawable(
                fillColor = bgColor,
                strokeColor = strokeColor,
                strokeWidthPx = dp(1).toFloat(),
                earRadiusPx = dp(12).toFloat(),
                bottomRadiusPx = radius,
            )
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(bgColor)
            setStroke(dp(1), strokeColor)
            cornerRadius = radius
        }
    }

    /**
     * 상단 테두리 이음새 없이 디스플레이 베젤과 C1 연속 곡선으로 이어지는 플랫 노치 Drawable
     */
    private class NotchBezelDrawable(
        fillColor: Int,
        strokeColor: Int,
        private val strokeWidthPx: Float,
        private val earRadiusPx: Float,
        private val bottomRadiusPx: Float,
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = strokeColor
            strokeWidth = strokeWidthPx
        }
        private val fillPath = Path()
        private val contourPath = Path()
        private val arcRect = RectF()

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return

            val ear = earRadiusPx.coerceAtMost(minOf(w / 4f, h / 2f))
            val bodyW = (w - ear * 2f).coerceAtLeast(1f)
            val br = bottomRadiusPx.coerceIn(0f, minOf(bodyW / 2f, (h - ear).coerceAtLeast(0f)))

            fillPath.reset()
            fillPath.moveTo(0f, 0f)
            fillPath.lineTo(w, 0f)
            arcRect.set(w - ear, 0f, w + ear, ear * 2f)
            fillPath.arcTo(arcRect, 270f, -90f)
            fillPath.lineTo(w - ear, h - br)
            arcRect.set(w - ear - br * 2f, h - br * 2f, w - ear, h)
            fillPath.arcTo(arcRect, 0f, 90f)
            fillPath.lineTo(ear + br, h)
            arcRect.set(ear, h - br * 2f, ear + br * 2f, h)
            fillPath.arcTo(arcRect, 90f, 90f)
            fillPath.lineTo(ear, ear)
            arcRect.set(-ear, 0f, ear, ear * 2f)
            fillPath.arcTo(arcRect, 0f, -90f)
            fillPath.close()
            canvas.drawPath(fillPath, fillPaint)

            contourPath.reset()
            contourPath.moveTo(w, 0f)
            arcRect.set(w - ear, 0f, w + ear, ear * 2f)
            contourPath.arcTo(arcRect, 270f, -90f)
            contourPath.lineTo(w - ear, h - br)
            arcRect.set(w - ear - br * 2f, h - br * 2f, w - ear, h)
            contourPath.arcTo(arcRect, 0f, 90f)
            contourPath.lineTo(ear + br, h)
            arcRect.set(ear, h - br * 2f, ear + br * 2f, h)
            contourPath.arcTo(arcRect, 90f, 90f)
            contourPath.lineTo(ear, ear)
            arcRect.set(-ear, 0f, ear, ear * 2f)
            contourPath.arcTo(arcRect, 0f, -90f)
            canvas.drawPath(contourPath, strokePaint)
        }

        override fun setAlpha(alpha: Int) {
            fillPaint.alpha = alpha
            strokePaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fillPaint.colorFilter = colorFilter
            strokePaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun circularCrop(source: Bitmap?): Bitmap? {
        source ?: return null
        val size = minOf(source.width, source.height)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val r = size / 2f
        canvas.drawCircle(r, r, r, paint)
        return output
    }

    private fun createCircleBadgeBitmap(hexColor: String, glyph: String): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hexColor) }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val y = (size / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        canvas.drawText(glyph, size / 2f, y, textPaint)
        return bmp
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    companion object {
        @Volatile
        var instance: DynamicIslandOverlayService? = null
    }
}
