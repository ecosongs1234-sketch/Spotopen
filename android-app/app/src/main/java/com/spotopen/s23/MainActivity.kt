package com.spotopen.s23

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import com.spotopen.s23.data.SpotPrefs
import com.spotopen.s23.service.DynamicIslandOverlayService

class MainActivity : AppCompatActivity() {

    private lateinit var notifStatusText: TextView
    private lateinit var accessStatusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = SpotPrefs.load(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#111316"))
            setPadding(44, 60, 44, 60)
        }

        val header = TextView(this).apply {
            text = "SpotOpen · Galaxy S23+"
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.parseColor("#F2F4F7"))
        }
        val subtitle = TextView(this).apply {
            text = "전체 기능 무료 · OLED 플랫 블랙 · dynamicSpot 스타일"
            textSize = 13f
            setTextColor(Color.parseColor("#9AA3AE"))
            setPadding(0, 8, 0, 28)
        }
        root.addView(header)
        root.addView(subtitle)

        // 실시간 권한 상태 표시
        notifStatusText = TextView(this).apply {
            textSize = 13f
            setPadding(24, 20, 24, 8)
            setBackgroundColor(Color.parseColor("#1A1D21"))
        }
        accessStatusText = TextView(this).apply {
            textSize = 13f
            setPadding(24, 8, 24, 20)
            setBackgroundColor(Color.parseColor("#1A1D21"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 20 }
        }
        root.addView(notifStatusText)
        root.addView(accessStatusText)

        root.addView(actionButton("1. 알림 접근 권한 설정") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        root.addView(actionButton("2. 접근성(펀치홀 오버레이) 설정") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        // 알림 종류별 즉시 테스트 버튼
        val testRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 28 }
        }
        listOf("메시지" to "message", "음악" to "music", "타이머" to "timer").forEachIndexed { i, (label, kind) ->
            val btn = Button(this).apply {
                text = label
                setBackgroundColor(Color.parseColor("#22262C"))
                setTextColor(Color.parseColor("#F2F4F7"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i > 0) marginStart = 12
                }
                setOnClickListener {
                    DynamicIslandOverlayService.instance?.previewSample(kind)
                }
            }
            testRow.addView(btn)
        }
        root.addView(testRow)

        root.addView(toggleRow("알림 팝업 활성화", cfg.enabled) { checked ->
            SpotPrefs.saveBoolean(this, "enabled", checked)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        })
        root.addView(toggleRow("두 개의 팝업 허용 (보조 원형 버블)", cfg.allowTwoPopups) { checked ->
            SpotPrefs.saveBoolean(this, "allow_two_popups", checked)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        })
        root.addView(toggleRow("메시지 알림 자동 확장", cfg.autoExpandMessages) { checked ->
            SpotPrefs.saveBoolean(this, "auto_expand_messages", checked)
        })
        root.addView(toggleRow("항상 펀치홀 표시", cfg.alwaysShowCutout) { checked ->
            SpotPrefs.saveBoolean(this, "always_show_cutout", checked)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        })
        root.addView(toggleRow("노치 형태로 표시", cfg.notchStyle) { checked ->
            SpotPrefs.saveBoolean(this, "notch_style", checked)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        })
        root.addView(toggleRow("음악 비주얼라이저", cfg.showVisualizer) { checked ->
            SpotPrefs.saveBoolean(this, "show_visualizer", checked)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        })
        root.addView(toggleRow("민감한 알림(OTP) 숨김", cfg.hideSensitiveContent) { checked ->
            SpotPrefs.saveBoolean(this, "hide_sensitive_content", checked)
        })

        root.addView(sliderRow("가로 위치 보정 (dp)", cfg.offsetXDp + 40, 80, offset = -40) { value ->
            SpotPrefs.saveInt(this, "offset_x_dp", value)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        })
        root.addView(sliderRow("세로 위치 보정 (dp)", cfg.offsetYDp, 40) { value ->
            SpotPrefs.saveInt(this, "offset_y_dp", value)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        })
        root.addView(sliderRow("모서리 곡률 (%)", cfg.cornerRadiusPct, 100) { value ->
            SpotPrefs.saveInt(this, "corner_radius_pct", value)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        })

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#111316"))
            addView(root)
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        val notifGranted = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val accessGranted = DynamicIslandOverlayService.instance != null

        notifStatusText.text = if (notifGranted) "알림 접근 권한: 허용됨" else "알림 접근 권한: 미허용 (아래 1번 눌러주세요)"
        notifStatusText.setTextColor(Color.parseColor(if (notifGranted) "#3BA56A" else "#D9B643"))

        accessStatusText.text = if (accessGranted) "접근성 오버레이: 실행 중" else "접근성 오버레이: 꺼짐 (아래 2번 눌러주세요)"
        accessStatusText.setTextColor(Color.parseColor(if (accessGranted) "#3BA56A" else "#D9B643"))
    }

    private fun actionButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setBackgroundColor(Color.parseColor("#5B9FD3"))
            setTextColor(Color.parseColor("#0B1520"))
            setOnClickListener { onClick() }
        }.also {
            it.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 16 }
        }
    }

    private fun toggleRow(label: String, initial: Boolean, onToggle: (Boolean) -> Unit): Switch {
        return Switch(this).apply {
            text = label
            isChecked = initial
            setTextColor(Color.parseColor("#F2F4F7"))
            setPadding(24, 28, 24, 28)
            setBackgroundColor(Color.parseColor("#1A1D21"))
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }.also {
            it.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 10 }
        }
    }

    private fun sliderRow(
        label: String,
        initialProgress: Int,
        maxVal: Int,
        offset: Int = 0,
        onChange: (Int) -> Unit,
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 20)
            setBackgroundColor(Color.parseColor("#1A1D21"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 10 }

            val caption = TextView(this@MainActivity).apply {
                text = "$label: ${initialProgress + offset}"
                setTextColor(Color.parseColor("#F2F4F7"))
            }
            val bar = SeekBar(this@MainActivity).apply {
                max = maxVal
                progress = initialProgress.coerceIn(0, maxVal)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        val real = progress + offset
                        caption.text = "$label: $real"
                        onChange(real)
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                })
            }
            addView(caption)
            addView(bar)
        }
    }
}
