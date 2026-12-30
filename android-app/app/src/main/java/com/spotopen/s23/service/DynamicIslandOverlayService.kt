package com.spotopen.s23.service

import android.accessibilityservice.AccessibilityService
import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
            // 실제 dynamicSpot처럼 새 메시지 알림 도착 시 잠깐 자동 펼침 또는 탄성 펄스
            if (cfg.autoExpandMessages && !payload.isMedia && !payload.isTimer) {
                expanded = true
                scheduleAutoCollapse(4200L)
            } else if (!expanded) {
                pulseCollapsed()
            }
            refreshOverlay(animate = true)
        }
    }

    fun removeNotification(key: String) {
        mainHandler.post {
            queue.removeAll { it.key == key }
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
                appIcon = createCircleBadgeBitmap("#3BA56A", "♪"),
                contentIntent = null,
                actions = listOf(SpotAction("이전", null), SpotAction("일시정지", null), SpotAction("다음", null)),
                accentColor = 0xFF3BA56A.toInt(),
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
                appIcon = createCircleBadgeBitmap("#5B9FD3", "⏱"),
                contentIntent = null,
                actions = listOf(SpotAction("일시정지", null), SpotAction("종료", null)),
                accentColor = 0xFF5B9FD3.toInt(),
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
                appIcon = createCircleBadgeBitmap("#D9B643", "M"),
                contentIntent = null,
                actions = listOf(SpotAction("읽음", null), SpotAction("답장", null)),
                accentColor = 0xFFD9B643.toInt(),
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
            elevation = dp(6).toFloat()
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
                setColor(Color.parseColor("#5B9FD3"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(8), dp(8), Gravity.END or Gravity.CENTER_VERTICAL).apply {
                marginEnd = dp(4)
            }
        }

        val cLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#5B9FD3"))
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
                    setColor(Color.parseColor("#3BA56A"))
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
            setPadding(dp(16), dp(14), dp(16), dp(14))
            visibility = View.GONE
            alpha = 0f
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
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
            setTextColor(Color.parseColor("#F5F7FA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val eMeta = TextView(this).apply {
            setTextColor(Color.parseColor("#8E96A3"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        textStack.addView(eTitle)
        textStack.addView(eMeta)

        val closeBtn = TextView(this).apply {
            text = "×"
            setTextColor(Color.parseColor("#B4BCC8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1F2329"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
            setOnClickListener {
                queue.firstOrNull()?.let { removeNotification(it.key) }
            }
        }

        headerRow.addView(eIcon)
        headerRow.addView(textStack)
        headerRow.addView(closeBtn)

        val eBody = TextView(this).apply {
            setTextColor(Color.parseColor("#DCE2EA"))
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
                setStroke(dp(1), Color.parseColor("#242930"))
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

    private fun openActiveNotification() {
        val item = queue.firstOrNull() ?: return
        val opened = runCatching {
            item.contentIntent?.send()
            item.contentIntent != null
        }.getOrDefault(false)
        if (!opened) {
            packageManager.getLaunchIntentForPackage(item.packageName)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(it)
            }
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

    private fun updateVisibilityOnly() {
        val wrapper = rootWrapper ?: return
        val cfg = SpotPrefs.load(this)
        val item = queue.firstOrNull()
        val shouldHide = !cfg.enabled ||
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
        pill.background = buildSolidBackground(cfg, expanded, item)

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
            targetW = dp(38)
            targetH = dp(28)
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

            // Default width 134dp cleanly flanks the ~26dp Galaxy S23+ center camera hole!
            val baseCollapsedW = if (item.isTimer) 148 else 132
            targetW = dp((baseCollapsedW + (cfg.widthDeltaDp * 0.45f).roundToInt()).coerceIn(104, 240))
            targetH = dp((36 + (cfg.heightDeltaDp * 0.4f).roundToInt()).coerceIn(30, 52))
        } else {
            // Expanded dynamicSpot notification card
            stopEqAnimation()
            collapsedRow?.visibility = View.GONE
            expandedCard?.visibility = View.VISIBLE

            val iconBmp = item.largeIcon ?: item.appIcon
            expandedIcon?.setImageBitmap(circularCrop(iconBmp))
            expandedTitle?.text = item.title
            expandedMeta?.text = "${item.appName} · ${item.timeLabel}"
            expandedBody?.maxLines = cfg.maxTextLines
            expandedBody?.text = item.text

            rebuildActionButtons(item, cfg)

            val screenW = resources.displayMetrics.widthPixels
            targetW = ((screenW - dp(24)) * (cfg.maxWidthPct / 100f)).roundToInt().coerceAtLeast(dp(260))

            expandedCard?.measure(
                View.MeasureSpec.makeMeasureSpec(targetW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            targetH = (expandedCard?.measuredHeight ?: dp(136)).coerceAtLeast(dp(112))
        }

        // Update position right on the Galaxy S23+ punch-hole
        params.x = dp(cfg.offsetXDp)
        params.y = if (cfg.notchStyle) 0 else dp(cfg.offsetYDp)
        runCatching { windowManager?.updateViewLayout(wrapper, params) }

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

    private fun rebuildActionButtons(item: SpotPayload, cfg: SpotConfig) {
        val row = expandedActionsRow ?: return
        row.removeAllViews()
        if (!cfg.showBackgroundActions) {
            row.visibility = View.GONE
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

        buttonsToShow.forEachIndexed { idx, action ->
            val isPrimary = idx == buttonsToShow.lastIndex && action.title != "닫기"
            val btn = TextView(this).apply {
                text = action.title
                setTextColor(if (isPrimary) Color.parseColor("#0B1520") else Color.parseColor("#F2F4F7"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(
                        if (isPrimary) Color.parseColor("#5B9FD3")
                        else Color.parseColor("#1F2329"),
                    )
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(8)
                }
                setOnClickListener {
                    if (action.title == "닫기") {
                        removeNotification(item.key)
                    } else if (action.intent != null) {
                        runCatching { action.intent.send() }
                        expanded = false
                        refreshOverlay(animate = true)
                    } else {
                        openActiveNotification()
                    }
                }
            }
            row.addView(btn)
        }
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
        val runner = object : Runnable {
            override fun run() {
                eqBars.forEach { bar ->
                    val h = dp(4 + (Math.random() * 10).roundToInt())
                    bar.layoutParams = (bar.layoutParams as LinearLayout.LayoutParams).apply { height = h }
                }
                mainHandler.postDelayed(this, 160L)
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

    /** 그라데이션 없는 순수 플랫 배경 (기본: 리얼 OLED 블랙 #000000) */
    private fun buildSolidBackground(cfg: SpotConfig, isExpanded: Boolean, item: SpotPayload?): GradientDrawable {
        val bgColor = when (cfg.colorMode) {
            "app" -> item?.accentColor ?: Color.parseColor("#000000")
            "auto" -> if (item != null && item.isMedia) Color.parseColor("#0F1D15") else Color.parseColor("#000000")
            else -> if (cfg.defaultColor == Color.parseColor("#090A0C")) Color.BLACK else cfg.defaultColor
        }
        val maxRadius = if (isExpanded) dp(30) else dp(24)
        val radius = maxRadius * (cfg.cornerRadiusPct / 100f)
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(bgColor)
            setStroke(dp(1), Color.parseColor("#1D2127"))
            cornerRadii = if (cfg.notchStyle) {
                floatArrayOf(0f, 0f, 0f, 0f, radius, radius, radius, radius)
            } else {
                floatArrayOf(radius, radius, radius, radius, radius, radius, radius, radius)
            }
        }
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
            color = Color.parseColor("#0B1520")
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
