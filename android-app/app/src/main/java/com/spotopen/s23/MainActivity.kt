package com.spotopen.s23

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.spotopen.s23.data.SpotPrefs
import com.spotopen.s23.service.DynamicIslandOverlayService

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = SpotPrefs.load(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#111316"))
            setPadding(48, 64, 48, 48)
        }

        val header = TextView(this).apply {
            text = "SpotOpen · Galaxy S23+"
            textSize = 22f
            setTextColor(Color.parseColor("#F2F4F7"))
        }
        val subtitle = TextView(this).apply {
            text = "모든 기능 무료 · 플랫 다크 UI · 그라데이션 없음"
            textSize = 13f
            setTextColor(Color.parseColor("#9AA3AE"))
            setPadding(0, 8, 0, 32)
        }
        root.addView(header)
        root.addView(subtitle)

        root.addView(actionButton("1. 알림 접근 권한 열기") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        root.addView(actionButton("2. 접근성(오버레이) 권한 열기") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(actionButton("테스트 팝업 띄우기") {
            DynamicIslandOverlayService.instance?.previewSample()
        })

        root.addView(toggleRow("팝업 활성화", cfg.enabled) { checked ->
            SpotPrefs.saveBoolean(this, "enabled", checked)
            DynamicIslandOverlayService.instance?.refreshOverlay()
        })
        root.addView(toggleRow("노치 형태로 표시", cfg.notchStyle) { checked ->
            SpotPrefs.saveBoolean(this, "notch_style", checked)
            DynamicIslandOverlayService.instance?.refreshOverlay()
        })
        root.addView(toggleRow("민감한 알림(OTP) 숨김", cfg.hideSensitiveContent) { checked ->
            SpotPrefs.saveBoolean(this, "hide_sensitive_content", checked)
        })
        root.addView(toggleRow("Samsung Now Bar 호환 모드", cfg.samsungNowBarCompat) { checked ->
            SpotPrefs.saveBoolean(this, "samsung_now_bar_compat", checked)
        })

        root.addView(sliderRow("세로 위치 (dp)", cfg.offsetYDp, 60) { value ->
            SpotPrefs.saveInt(this, "offset_y_dp", value)
            DynamicIslandOverlayService.instance?.refreshOverlay()
        })
        root.addView(sliderRow("모서리 곡률 (%)", cfg.cornerRadiusPct, 100) { value ->
            SpotPrefs.saveInt(this, "corner_radius_pct", value)
            DynamicIslandOverlayService.instance?.refreshOverlay()
        })

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#111316"))
            addView(root)
        }
        setContentView(scroll)
    }

    private fun actionButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setBackgroundColor(Color.parseColor("#5B9FD3"))
            setTextColor(Color.parseColor("#0B1520"))
            setOnClickListener { onClick() }
        }.also {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 20 }
            it.layoutParams = lp
        }
    }

    private fun toggleRow(label: String, initial: Boolean, onToggle: (Boolean) -> Unit): Switch {
        return Switch(this).apply {
            text = label
            isChecked = initial
            setTextColor(Color.parseColor("#F2F4F7"))
            setPadding(16, 28, 16, 28)
            setBackgroundColor(Color.parseColor("#1A1D21"))
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }.also {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 12 }
            it.layoutParams = lp
        }
    }

    private fun sliderRow(label: String, initial: Int, maxVal: Int, onChange: (Int) -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 20, 16, 20)
            setBackgroundColor(Color.parseColor("#1A1D21"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 12 }

            val caption = TextView(this@MainActivity).apply {
                text = "$label: $initial"
                setTextColor(Color.parseColor("#F2F4F7"))
            }
            val bar = SeekBar(this@MainActivity).apply {
                max = maxVal
                progress = initial
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        caption.text = "$label: $progress"
                        onChange(progress)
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
