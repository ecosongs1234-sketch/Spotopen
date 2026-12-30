package com.spotopen.s23.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView
import com.spotopen.s23.data.SpotConfig
import com.spotopen.s23.data.SpotPrefs
import kotlin.math.abs

class DynamicIslandOverlayService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var titleView: TextView? = null
    private var bodyView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val queue = mutableListOf<SpotPayload>()
    private var activePackage: String? = null
    private var expanded = false
    private var touchStartY = 0f
    private var touchStartX = 0f

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createOverlay()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            activePackage = event.packageName?.toString()
            refreshOverlay()
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        rootView?.let { runCatching { windowManager?.removeView(it) } }
        rootView = null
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
            if (cfg.autoExpandMessages) expanded = true
            refreshOverlay()
        }
    }

    fun removeNotification(key: String) {
        mainHandler.post {
            queue.removeAll { it.key == key }
            if (queue.isEmpty()) expanded = false
            refreshOverlay()
        }
    }

    fun previewSample() {
        pushNotification(
            SpotPayload(
                key = "preview-${System.currentTimeMillis()}",
                packageName = packageName,
                title = "SpotOpen 테스트 알림",
                text = "갤럭시 S23+ 펀치홀 위치와 크기가 정상 적용되었습니다.",
                isSensitive = false,
                isMediaOrTimer = false,
            )
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createOverlay() {
        val cfg = SpotPrefs.load(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = solidPillBackground(cfg, false)
        }

        titleView = TextView(this).apply {
            setTextColor(Color.parseColor("#F2F4F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
        }

        bodyView = TextView(this).apply {
            setTextColor(Color.parseColor("#9AA3AE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = cfg.maxTextLines
            visibility = View.GONE
        }

        container.addView(titleView)
        container.addView(bodyView)

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartX = event.x
                    touchStartY = event.y
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = event.x - touchStartX
                    val dy = event.y - touchStartY
                    when {
                        abs(dx) > dp(48) -> {
                            // 좌우 스와이프: 알림 닫기
                            queue.firstOrNull()?.let { removeNotification(it.key) }
                        }
                        dy < -dp(24) && expanded -> {
                            expanded = false
                            refreshOverlay()
                        }
                        abs(dx) < dp(12) && abs(dy) < dp(12) -> {
                            if (expanded) {
                                queue.firstOrNull()?.packageName?.let { pkg ->
                                    packageManager.getLaunchIntentForPackage(pkg)?.let {
                                        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        startActivity(it)
                                    }
                                }
                                expanded = false
                            } else {
                                expanded = !expanded
                            }
                            refreshOverlay()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        val params = WindowManager.LayoutParams(
            dp(156),
            dp(36),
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

        rootView = container
        layoutParams = params
        windowManager?.addView(container, params)
        refreshOverlay()
    }

    fun refreshOverlay() {
        val view = rootView ?: return
        val params = layoutParams ?: return
        val cfg = SpotPrefs.load(this)
        val item = queue.firstOrNull()

        if (!cfg.enabled || (cfg.hideWhenAppOpen && item != null && item.packageName == activePackage)) {
            view.visibility = View.GONE
            return
        }

        if (item == null && !cfg.alwaysShowCutout) {
            view.visibility = View.GONE
            return
        }

        view.visibility = View.VISIBLE
        view.background = solidPillBackground(cfg, expanded)

        if (item == null) {
            titleView?.visibility = View.GONE
            bodyView?.visibility = View.GONE
            params.width = dp(38)
            params.height = dp(26)
        } else {
            titleView?.visibility = View.VISIBLE
            titleView?.text = item.title
            bodyView?.maxLines = cfg.maxTextLines
            bodyView?.text = item.text
            bodyView?.visibility = if (expanded) View.VISIBLE else View.GONE

            val baseW = if (expanded) (resources.displayMetrics.widthPixels * cfg.maxWidthPct / 100) else dp(180 + cfg.widthDeltaDp / 2)
            val baseH = if (expanded) dp(92) else dp((36 + cfg.heightDeltaDp / 2).coerceAtLeast(24))
            params.width = baseW
            params.height = baseH
        }

        params.x = dp(cfg.offsetXDp)
        params.y = if (cfg.notchStyle) 0 else dp(cfg.offsetYDp)
        runCatching { windowManager?.updateViewLayout(view, params) }
    }

    /** 그라데이션 없는 단일 플랫 컬러 배경 */
    private fun solidPillBackground(cfg: SpotConfig, isExpanded: Boolean): GradientDrawable {
        val maxRadius = if (isExpanded) dp(28) else dp(22)
        val radius = (maxRadius * (cfg.cornerRadiusPct / 100f))
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(cfg.defaultColor)
            setStroke(dp(1), Color.parseColor("#2A2F36"))
            cornerRadius = radius
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    companion object {
        @Volatile
        var instance: DynamicIslandOverlayService? = null
    }
}
