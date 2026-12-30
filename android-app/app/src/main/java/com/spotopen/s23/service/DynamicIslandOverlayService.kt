package com.spotopen.s23.service

import android.accessibilityservice.AccessibilityService
import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.PendingIntent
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
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.spotopen.s23.data.SpotConfig
import com.spotopen.s23.data.SpotPrefs
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 갤럭시 S23+ (중앙 펀치홀) 전용 dynamicSpot 스타일 플랫 오버레이 서비스
 * - 축소 상태: 카메라 홀을 가운데 두고 좌측(원형 아이콘/앨범아트) · 우측(비주얼라이저/상태 점/타이머) 대칭 배치
 * - 확장 상태: 부드러운 스프링 모핑 애니메이션으로 카드 확장 (앱 아이콘, 제목, 본문, 실제 알림 액션 버튼)
 * - 듀얼 팝업: 두 번째 알림이 있으면 우측에 분리된 원형 버블 표시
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
    private var expandedActionsRow: LinearLayout? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val queue = mutableListOf<SpotPayload>()
    private var activePackage: String? = null
    private var expanded = false
    private var morphAnimator: AnimatorSet? = null
    private var autoCollapseTask: Runnable? = null
    private var burnInTask: Runnable? = null
    private var burnInStep = 0
    private var lastActionsSignature: String? = null
    private var previewMusicPlaying = true

    private var currentW = 0
    private var currentH = 0
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var downTime = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createOverlay()
        scheduleBurnInShift()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshOverlay(animate = false)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            activePackage = event.packageName?.toString()
            updateVisibilityOnly()
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        stopEqAnimation()
        burnInTask?.let { mainHandler.removeCallbacks(it) }
        autoCollapseTask?.let { mainHandler.removeCallbacks(it) }
        morphAnimator?.cancel()
        rootWrapper?.let { runCatching { windowManager?.removeView(it) } }
        rootWrapper = null
        instance = null
        super.onDestroy()
    }

    fun pushNotification(payload: SpotPayload) {
        mainHandler.post {
            val cfg = SpotPrefs.load(this)
            queue.removeAll { it.key == payload.key }
            if (cfg.reverseOrder) {
                queue.add(payload)
            } else {
                queue.add(0, payload)
            }
            // 실험실: 단톡방 도배 쿨다운 중이면 조용히 내용만 갱신하고 재확장/바운스 방지
            if (!payload.silentUpdate) {
                if (cfg.autoExpandMessages && !payload.isMedia && !payload.isTimer) {
                    expanded = true
                    if (cfg.labAutoCollapseSec > 0) {
                        scheduleAutoCollapse(cfg.labAutoCollapseSec * 1000L)
                    }
                } else if (!expanded) {
                    pulseCollapsed()
                }
            }
            refreshOverlay(animate = !payload.silentUpdate)
        }
    }

    fun removeNotification(key: String) {
        mainHandler.post {
            queue.removeAll { it.key == key }
            lastActionsSignature = null
            if (queue.isEmpty()) expanded = false
            refreshOverlay(animate = true)
        }
    }

    fun previewSample(kind: String = "message") {
        val sample = when (kind) {
            "music" -> SpotPayload(
                key = "preview-music",
                packageName = packageName,
                appName = "Spotify",
                title = "Night Drive",
                text = "Sora Kim · Late Transit",
                timeLabel = "재생 중",
                isSensitive = false,
                isMedia = true,
                isTimer = false,
                isCall = false,
                largeIcon = null,
                appIcon = createCircleBadgeBitmap("#E53935", "♪"),
                contentIntent = null,
                actions = listOf(SpotAction("이전", null), SpotAction("일시정지", null), SpotAction("다음", null)),
                accentColor = 0xFFE53935.toInt(),
                isClearable = true,
            )
            "timer" -> SpotPayload(
                key = "preview-timer",
                packageName = packageName,
                appName = "시계",
                title = "집중 타이머",
                text = "남은 시간 12:40 · 탭하여 확인",
                timeLabel = "12:40",
                isSensitive = false,
                isMedia = false,
                isTimer = true,
                isCall = false,
                largeIcon = null,
                appIcon = createCircleBadgeBitmap("#1E88E5", "⏱"),
                contentIntent = null,
                actions = listOf(SpotAction("일시정지", null), SpotAction("종료", null)),
                accentColor = 0xFF1E88E5.toInt(),
                isClearable = true,
            )
            else -> SpotPayload(
                key = "preview-msg-${System.currentTimeMillis()}",
                packageName = packageName,
                appName = "카카오톡",
                title = "김민수",
                text = "오늘 저녁 7시에 강남역 10번 출구에서 볼까? 도착하면 메시지 줘.",
                timeLabel = "방금 전",
                isSensitive = false,
                isMedia = false,
                isTimer = false,
                isCall = false,
                largeIcon = null,
                appIcon = createCircleBadgeBitmap("#FBC02D", "M"),
                contentIntent = null,
                actions = listOf(SpotAction("읽음", null), SpotAction("답장", null)),
                accentColor = 0xFFFBC02D.toInt(),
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
                setColor(Color.parseColor("#1E88E5"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(8), dp(8), Gravity.END or Gravity.CENTER_VERTICAL).apply {
                marginEnd = dp(4)
            }
        }

        val cLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#1E88E5"))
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
                    setColor(Color.parseColor("#FBC02D"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(3), dp(6 + (idx % 2) * 5)).apply {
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
            contentDescription = "알림 닫기"
            isClickable = true
            isFocusable = false
            background = null
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                marginEnd = -dp(8)
                topMargin = -dp(8)
                bottomMargin = -dp(8)
            }
            setOnClickListener {
                queue.firstOrNull()?.let { removeNotification(it.key) }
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
                setColor(Color.parseColor("#E53935"))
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

        eCard.addView(headerRow)
        eCard.addView(eBody)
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

        // Touch gesture handler on pill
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
                    when {
                        abs(dx) > dp(46) -> {
                            queue.firstOrNull()?.let { removeNotification(it.key) }
                        }
                        dy < -dp(22) && expanded -> {
                            expanded = false
                            refreshOverlay(animate = true)
                        }
                        dy > dp(22) && !expanded && queue.isNotEmpty() -> {
                            expanded = true
                            refreshOverlay(animate = true)
                        }
                        abs(dx) < dp(12) && abs(dy) < dp(12) -> {
                            if (queue.isEmpty()) {
                                previewSample("message")
                            } else if (dt > 450L && !expanded) {
                                // Long press opens app directly
                                openActiveNotification()
                            } else if (expanded) {
                                openActiveNotification()
                            } else {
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
                setStroke(dp(1), Color.parseColor("#FFFFFF"))
            }
            visibility = View.GONE
            elevation = dp(6).toFloat()
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                if (queue.size >= 2) {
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
        expandedActionsRow = eActions
        windowParams = params

        windowManager?.addView(wrapper, params)
        refreshOverlay(animate = false)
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
        val opened = sendPendingIntent(item.contentIntent)
        if (!opened) {
            packageManager.getLaunchIntentForPackage(item.packageName)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(it)
            }
        }
        // 리디렉션 후 알림 제거 (오버레이 큐 + 제거 가능한 일반 알림은 상태바에서도 제거)
        queue.removeAll { it.key == item.key }
        lastActionsSignature = null
        if (!item.isMedia && !item.isTimer && !item.isCall && item.isClearable) {
            runCatching { SpotNotificationListener.instance?.cancelNotification(item.key) }
        }
        expanded = false
        refreshOverlay(animate = true)
    }

    private fun scheduleAutoCollapse(delayMs: Long) {
        autoCollapseTask?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable {
            if (expanded) {
                expanded = false
                refreshOverlay(animate = true)
            }
        }
        autoCollapseTask = task
        mainHandler.postDelayed(task, delayMs)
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
                burnInStep = (burnInStep + 1) % 4
                refreshOverlay(animate = false)
                mainHandler.postDelayed(this, 60_000L)
            }
        }
        burnInTask = task
        mainHandler.postDelayed(task, 60_000L)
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
        val item = queue.firstOrNull()
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val shouldHide = !cfg.enabled ||
            (cfg.labAutoHideLandscape && isLandscape) ||
            (cfg.hideWhenAppOpen && item != null && item.packageName == activePackage && item.packageName != packageName) ||
            (item == null && !cfg.alwaysShowCutout)
        wrapper.visibility = if (shouldHide) View.GONE else View.VISIBLE
    }

    fun refreshOverlay(animate: Boolean = false) {
        val wrapper = rootWrapper ?: return
        val pill = mainPill ?: return
        val params = windowParams ?: return
        val cfg = SpotPrefs.load(this)
        val item = queue.firstOrNull()
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        // 실험실: 유튜브·게임 가로 전체 화면 자동 숨김
        if (cfg.labAutoHideLandscape && isLandscape) {
            stopEqAnimation()
            wrapper.visibility = View.GONE
            return
        }

        if (!cfg.enabled || (item == null && !cfg.alwaysShowCutout)) {
            stopEqAnimation()
            wrapper.visibility = View.GONE
            return
        }

        if (cfg.hideWhenAppOpen && item != null && item.packageName == activePackage && item.packageName != packageName) {
            stopEqAnimation()
            wrapper.visibility = View.GONE
            return
        }

        wrapper.visibility = View.VISIBLE
        // Concave ears only when collapsed in Notch Mode; expanded Notch turns into a rounded card flush at y=0!
        val isNotchCollapsed = cfg.notchStyle && !expanded
        val notchEarPx = if (isNotchCollapsed) dp(12) else 0
        val notchDropPx = if (isNotchCollapsed) dp(cfg.offsetYDp.coerceIn(0, 32)) else 0
        pill.background = buildSolidBackground(cfg, expanded, item)
        pill.elevation = if (cfg.notchStyle) 0f else dp(6).toFloat()
        pill.setPadding(notchEarPx, 0, notchEarPx, 0)
        applyDisplayCutoutMode(params)

        // 실험실: 대기 중(알림 없음)일 때 상단 터치가 아래 앱으로 통과되도록 설정
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        params.flags = if (cfg.labPassThroughIdle && item == null) {
            baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            baseFlags
        }

        val secondary = if (cfg.allowTwoPopups && !expanded && queue.size >= 2) queue[1] else null
        val leftSpacer = wrapper.findViewWithTag<View>("dual_left_spacer")
        if (secondary != null) {
            secondaryBubble?.visibility = View.VISIBLE
            leftSpacer?.visibility = View.INVISIBLE
            secondaryBubble?.setImageBitmap(circularCrop(secondary.largeIcon ?: secondary.appIcon))
        } else {
            secondaryBubble?.visibility = View.GONE
            leftSpacer?.visibility = View.GONE
        }

        val targetW: Int
        val targetH: Int

        if (item == null) {
            // Idle punch-hole cutout pill
            stopEqAnimation()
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
            collapsedIcon?.setImageBitmap(circularCrop(iconBmp))

            when {
                item.isMedia && cfg.showVisualizer -> {
                    collapsedDot?.visibility = View.GONE
                    collapsedLabel?.visibility = View.GONE
                    eqContainer?.visibility = View.VISIBLE
                    setEqColor(item.accentColor)
                    startEqAnimation()
                    collapsedRightSlot?.layoutParams?.width = dp(24)
                }
                item.isTimer -> {
                    stopEqAnimation()
                    collapsedDot?.visibility = View.GONE
                    eqContainer?.visibility = View.GONE
                    collapsedLabel?.visibility = View.VISIBLE
                    collapsedLabel?.text = item.timeLabel.take(5)
                    collapsedLabel?.setTextColor(item.accentColor)
                    collapsedRightSlot?.layoutParams?.width = dp(38)
                }
                else -> {
                    stopEqAnimation()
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

            val baseCollapsedW = when {
                item.isTimer && cfg.notchStyle -> 160
                item.isTimer -> 148
                cfg.notchStyle -> 144
                else -> 132
            }
            targetW = dp((baseCollapsedW + (cfg.widthDeltaDp * 0.45f).roundToInt()).coerceIn(112, 250)) + notchEarPx * 2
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
            val cardPadTop = cardPadV
            val bodyTopMargin = if (compactDelta < -8) dp(6) else dp(10)
            val actionsTopMargin = if (compactDelta < -8) dp(8) else dp(12)
            val btnHeightPx = dp((38 + (compactDelta * 0.25f).roundToInt()).coerceIn(34, 46))

            expandedCard?.setPadding(dp(16), cardPadTop, dp(16), cardPadV)
            (expandedBody?.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.topMargin = bodyTopMargin
                expandedBody?.layoutParams = it
            }
            (expandedActionsRow?.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.topMargin = actionsTopMargin
                expandedActionsRow?.layoutParams = it
            }

            val iconBmp = item.largeIcon ?: item.appIcon
            expandedIcon?.setImageBitmap(circularCrop(iconBmp))
            expandedTitle?.text = item.title
            expandedMeta?.text = "${item.appName} · ${item.timeLabel}"
            expandedBody?.maxLines = cfg.maxTextLines
            expandedBody?.text = item.text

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
        runCatching { windowManager?.updateViewLayout(wrapper, params) }

        if (expanded && cfg.labAutoCollapseSec > 0) {
            scheduleAutoCollapse(cfg.labAutoCollapseSec * 1000L)
        }

        if (animate) {
            animatePillSize(targetW, targetH, cfg.fastAnimation)
            if (expanded) {
                expandedCard?.alpha = 0f
                expandedCard?.animate()?.alpha(1f)?.setStartDelay(60L)?.setDuration(160L)?.start()
            }
        } else {
            currentW = targetW
            currentH = targetH
            pill.layoutParams = (pill.layoutParams as LinearLayout.LayoutParams).apply {
                width = targetW
                height = targetH
            }
            if (expanded) expandedCard?.alpha = 1f
        }
    }

    private enum class MediaGlyph { PREV, PLAY, PAUSE, NEXT }

    private fun resolveMediaGlyph(title: String, idx: Int, total: Int, isPreview: Boolean): MediaGlyph {
        val l = title.lowercase()
        return when {
            l.contains("prev") || l.contains("이전") || l.contains("rewind") || l.contains("되감") -> MediaGlyph.PREV
            l.contains("pause") || l.contains("일시정지") || l.contains("정지") || l.contains("stop") -> {
                if (isPreview && !previewMusicPlaying) MediaGlyph.PLAY else MediaGlyph.PAUSE
            }
            l.contains("play") || l.contains("재생") -> {
                if (isPreview && previewMusicPlaying) MediaGlyph.PAUSE else MediaGlyph.PLAY
            }
            l.contains("next") || l.contains("다음") || l.contains("skip") || l.contains("forward") -> MediaGlyph.NEXT
            total == 3 && idx == 0 -> MediaGlyph.PREV
            total == 3 && idx == 1 -> MediaGlyph.PAUSE
            total == 3 && idx == 2 -> MediaGlyph.NEXT
            else -> MediaGlyph.PLAY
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

        val buttonsToShow = if (item.actions.isNotEmpty()) {
            item.actions.take(3)
        } else {
            listOf(
                SpotAction("열기", item.contentIntent),
                SpotAction("닫기", null),
            )
        }

        val isPreview = item.key.startsWith("preview-")
        val useMediaIcons = item.isMedia && item.actions.isNotEmpty()
        val signature = "${item.key}|$useMediaIcons|$previewMusicPlaying|$btnHeightPx|${buttonsToShow.joinToString(",") { "${it.title}:${System.identityHashCode(it.intent)}" }}"
        if (signature == lastActionsSignature && row.childCount == buttonsToShow.size) {
            return
        }
        lastActionsSignature = signature
        row.removeAllViews()

        if (useMediaIcons) {
            // Flat circular vector playback controls (|<, ▶/||, >|) instead of text labels!
            row.gravity = Gravity.CENTER
            buttonsToShow.forEachIndexed { idx, action ->
                val glyph = resolveMediaGlyph(action.title, idx, buttonsToShow.size, isPreview)
                val isCenter = glyph == MediaGlyph.PLAY || glyph == MediaGlyph.PAUSE
                val sizePx = if (isCenter) maxOf(btnHeightPx + dp(6), dp(46)) else maxOf(btnHeightPx + dp(2), dp(42))
                val iconColor = if (isCenter) Color.parseColor("#FFFFFF") else Color.parseColor("#FFFFFF")
                val bgColor = if (isCenter) Color.parseColor("#1E88E5") else Color.parseColor("#000000")

                val btn = FrameLayout(this).apply {
                    contentDescription = action.title
                    isClickable = true
                    isFocusable = false
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(bgColor)
                        if (!isCenter) setStroke(dp(1), Color.parseColor("#FFFFFF"))
                    }
                    layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                        if (idx > 0) marginStart = dp(18)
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
                        if (action.intent != null) {
                            sendPendingIntent(action.intent)
                            // Keep expanded music card open so user can skip/toggle effortlessly
                        } else if (isPreview && isCenter) {
                            previewMusicPlaying = !previewMusicPlaying
                            lastActionsSignature = null
                            refreshOverlay(animate = false)
                        } else if (!isPreview) {
                            openActiveNotification()
                        }
                    }
                }
                row.addView(btn)
            }
            return
        }

        row.gravity = Gravity.CENTER_VERTICAL
        buttonsToShow.forEachIndexed { idx, action ->
            val labelLower = action.title.lowercase()
            val isDismissLabel = labelLower == "닫기" || labelLower == "삭제" || labelLower == "delete" || labelLower == "dismiss"
            val isPrimary = idx == buttonsToShow.lastIndex && action.title != "닫기"
            val btn = TextView(this).apply {
                text = action.title
                setTextColor(if (isPrimary) Color.parseColor("#FFFFFF") else Color.parseColor("#FFFFFF"))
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
                    if (isPrimary) {
                        setColor(Color.parseColor("#1E88E5"))
                    } else if (isDismissLabel) {
                        setColor(Color.parseColor("#E53935"))
                    } else {
                        setColor(Color.parseColor("#000000"))
                        setStroke(dp(1), Color.parseColor("#FFFFFF"))
                    }
                }
                layoutParams = LinearLayout.LayoutParams(0, btnHeightPx, 1f).apply {
                    if (idx > 0) marginStart = dp(8)
                }
                setOnClickListener {
                    if (action.title == "닫기") {
                        removeNotification(item.key)
                    } else if (action.intent != null) {
                        val sent = sendPendingIntent(action.intent)
                        if (isDismissLabel) {
                            removeNotification(item.key)
                        } else if (sent) {
                            expanded = false
                            refreshOverlay(animate = true)
                        } else {
                            openActiveNotification()
                        }
                    } else if (isDismissLabel) {
                        removeNotification(item.key)
                    } else {
                        openActiveNotification()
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
                    // Left bar
                    rect.set(w * 0.16f, h * 0.18f, w * 0.28f, h * 0.82f)
                    canvas.drawRoundRect(rect, w * 0.04f, w * 0.04f, paint)
                    // Left-pointing triangle
                    path.reset()
                    path.moveTo(w * 0.82f, h * 0.19f)
                    path.lineTo(w * 0.34f, h * 0.50f)
                    path.lineTo(w * 0.82f, h * 0.81f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                MediaGlyph.NEXT -> {
                    // Right-pointing triangle
                    path.reset()
                    path.moveTo(w * 0.18f, h * 0.19f)
                    path.lineTo(w * 0.66f, h * 0.50f)
                    path.lineTo(w * 0.18f, h * 0.81f)
                    path.close()
                    canvas.drawPath(path, paint)
                    // Right bar
                    rect.set(w * 0.72f, h * 0.18f, w * 0.84f, h * 0.82f)
                    canvas.drawRoundRect(rect, w * 0.04f, w * 0.04f, paint)
                }
                MediaGlyph.PLAY -> {
                    // Optically centered right-pointing play triangle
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

    private fun animatePillSize(targetW: Int, targetH: Int, fast: Boolean) {
        val pill = mainPill ?: return
        morphAnimator?.cancel()

        val duration = if (fast) 140L else 280L
        val wAnim = ValueAnimator.ofInt(currentW, targetW).apply {
            addUpdateListener { va ->
                currentW = va.animatedValue as Int
                val lp = pill.layoutParams as LinearLayout.LayoutParams
                lp.width = currentW
                pill.layoutParams = lp
            }
        }
        val hAnim = ValueAnimator.ofInt(currentH, targetH).apply {
            addUpdateListener { va ->
                currentH = va.animatedValue as Int
                val lp = pill.layoutParams as LinearLayout.LayoutParams
                lp.height = currentH
                pill.layoutParams = lp
            }
        }

        morphAnimator = AnimatorSet().apply {
            playTogether(wAnim, hAnim)
            this.duration = duration
            interpolator = if (expanded) OvershootInterpolator(0.95f) else DecelerateInterpolator()
            start()
        }
    }

    private fun startEqAnimation() {
        if (eqAnimator != null) return
        val cfg = SpotPrefs.load(this)
        val intervalMs = if (isEcoBatteryMode(cfg)) 420L else 160L
        val runner = object : Runnable {
            override fun run() {
                eqBars.forEach { bar ->
                    val h = dp(4 + (Math.random() * 10).roundToInt())
                    bar.layoutParams = (bar.layoutParams as LinearLayout.LayoutParams).apply { height = h }
                }
                mainHandler.postDelayed(this, intervalMs)
            }
        }
        eqAnimator = runner
        mainHandler.post(runner)
    }

    private fun stopEqAnimation() {
        eqAnimator?.let { mainHandler.removeCallbacks(it) }
        eqAnimator = null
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
            "auto" -> if (item != null && item.isMedia) Color.parseColor("#E53935") else Color.parseColor("#000000")
            else -> Color.BLACK
        }
        val maxRadius = if (isExpanded) dp(30) else dp(24)
        val radius = maxRadius * (cfg.cornerRadiusPct / 100f)
        if (cfg.notchStyle && !isExpanded) {
            return NotchBezelDrawable(
                fillColor = bgColor,
                strokeColor = Color.parseColor("#FFFFFF"),
                strokeWidthPx = dp(1).toFloat(),
                earRadiusPx = dp(12).toFloat(),
                bottomRadiusPx = radius,
            )
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(bgColor)
            setStroke(dp(1), Color.parseColor("#FFFFFF"))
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

            // Closed path for flat solid fill (flush along y = 0)
            fillPath.reset()
            fillPath.moveTo(0f, 0f)
            fillPath.lineTo(w, 0f)
            // Right concave outer ear: (w, 0) -> (w - ear, ear) around center (w, ear)
            arcRect.set(w - ear, 0f, w + ear, ear * 2f)
            fillPath.arcTo(arcRect, 270f, -90f)
            // Right vertical wall down to bottom-right curve
            fillPath.lineTo(w - ear, h - br)
            arcRect.set(w - ear - br * 2f, h - br * 2f, w - ear, h)
            fillPath.arcTo(arcRect, 0f, 90f)
            // Bottom edge
            fillPath.lineTo(ear + br, h)
            // Bottom-left curve
            arcRect.set(ear, h - br * 2f, ear + br * 2f, h)
            fillPath.arcTo(arcRect, 90f, 90f)
            // Left vertical wall up to left concave outer ear
            fillPath.lineTo(ear, ear)
            // Left concave outer ear: (ear, ear) -> (0, 0) around center (0, ear)
            arcRect.set(-ear, 0f, ear, ear * 2f)
            fillPath.arcTo(arcRect, 0f, -90f)
            fillPath.close()
            canvas.drawPath(fillPath, fillPaint)

            // Subtle outline ONLY along the visible bottom/side contour (no top bezel seam!)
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
            color = if (hexColor.equals("#FBC02D", ignoreCase = true)) Color.BLACK else Color.WHITE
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
