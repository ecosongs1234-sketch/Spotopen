package com.spotopen.s23

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import com.spotopen.s23.data.SpotPrefs
import com.spotopen.s23.service.DynamicIslandOverlayService

/**
 * SpotOpen · Galaxy S23+ 설정 및 실험실 화면
 * - 검정/차콜 중립 배경 + 삼원색 조합(블루 · 그린 · 오렌지 · 바이올렛 · 레드)을 필요한 곳에만 절제해 사용
 * - 그라데이션 없음, 넉넉한 여백, 3개 탭 (설정 / 실험실 / 권한·정보)
 */
class MainActivity : AppCompatActivity() {

    private val black = Color.parseColor("#000000")
    private val surface = Color.parseColor("#121215")
    private val white = Color.parseColor("#FFFFFF")
    private val muted = Color.parseColor("#A1A1AA")
    private val dividerHex = "#222227"
    private val accentBlue = Color.parseColor("#3B82F6")
    private val accentGreen = Color.parseColor("#2EA067")
    private val accentOrange = Color.parseColor("#E07A3A")
    private val accentViolet = Color.parseColor("#8B6BD6")
    private val accentRed = Color.parseColor("#E05252")

    private var currentTab = "settings" // "settings" | "lab" | "info"
    private lateinit var contentContainer: LinearLayout
    private lateinit var tabSettingsBtn: TextView
    private lateinit var tabLabBtn: TextView
    private lateinit var tabInfoBtn: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(black)
        }

        // ---- 상단 브랜드 헤더 (로고 + 타이틀) ----
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(18))
        }

        val logo = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                marginEnd = dp(14)
            }
        }

        val titleStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        titleStack.addView(TextView(this).apply {
            text = "SpotOpen"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(white)
        })
        titleStack.addView(TextView(this).apply {
            text = "Galaxy S23+ · 모든 기능 무료"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(muted)
            setPadding(0, dp(2), 0, 0)
        })

        header.addView(logo)
        header.addView(titleStack)
        root.addView(header)

        // ---- 깔끔한 3단 세그먼트 탭 ----
        val tabBarWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), 0, dp(20), dp(14))
        }
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = cardDrawable("#121215", "#2A2A30", 14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        tabSettingsBtn = createTabButton("설정") {
            currentTab = "settings"
            renderTabs()
        }
        tabLabBtn = createTabButton("실험실") {
            currentTab = "lab"
            renderTabs()
        }
        tabInfoBtn = createTabButton("권한 · 정보") {
            currentTab = "info"
            renderTabs()
        }

        tabBar.addView(tabSettingsBtn)
        tabBar.addView(tabLabBtn)
        tabBar.addView(tabInfoBtn)
        tabBarWrap.addView(tabBar)
        root.addView(tabBarWrap)

        // ---- 스크롤 본문 ----
        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(6), dp(20), dp(40))
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(black)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
            addView(contentContainer)
        }
        root.addView(scroll)

        setContentView(root)
        renderTabs()
    }

    override fun onResume() {
        super.onResume()
        renderTabs()
    }

    private fun renderTabs() {
        styleTabButton(tabSettingsBtn, currentTab == "settings", "#3B82F6", "#FFFFFF")
        styleTabButton(tabLabBtn, currentTab == "lab", "#8B6BD6", "#FFFFFF")
        styleTabButton(tabInfoBtn, currentTab == "info", "#3B82F6", "#FFFFFF")

        contentContainer.removeAllViews()
        when (currentTab) {
            "settings" -> renderSettingsTab()
            "lab" -> renderLabTab()
            else -> renderInfoTab()
        }
    }

    private fun renderSettingsTab() {
        val cfg = SpotPrefs.load(this)

        // 팝업 미리보기 테스트 카드
        addSectionTitle("미리보기 테스트")
        val testCard = createCard()
        val testRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val testButtons = listOf(
            Triple("메시지", "message", "#E07A3A"),
            Triple("음악", "music", "#2EA067"),
            Triple("타이머", "timer", "#8B6BD6"),
        )
        testButtons.forEachIndexed { idx, (label, kind, accentHex) ->
            val btn = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(Color.parseColor(accentHex))
                setPadding(dp(10), dp(11), dp(10), dp(11))
                background = cardDrawable("#1E1E22", "#2A2A30", 11)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(8)
                }
                setOnClickListener {
                    DynamicIslandOverlayService.instance?.previewSample(kind)
                }
            }
            testRow.addView(btn)
        }
        testCard.addView(testRow)
        contentContainer.addView(testCard)

        // 기본 동작 카드
        addSectionTitle("기본 동작")
        val mainCard = createCard()
        addToggleRow(mainCard, "알림 팝업 활성화", "펀치홀 주변에 알림을 표시합니다", cfg.enabled) { v ->
            SpotPrefs.saveBoolean(this, "enabled", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        addDivider(mainCard)
        addToggleRow(mainCard, "두 개의 팝업 허용", "알림이 여러 개일 때 옆에 원형 버블 표시", cfg.allowTwoPopups) { v ->
            SpotPrefs.saveBoolean(this, "allow_two_popups", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        addDivider(mainCard)
        addToggleRow(mainCard, "메시지 알림 자동 확장", "메시지가 오면 자동으로 펼쳐서 확인", cfg.autoExpandMessages) { v ->
            SpotPrefs.saveBoolean(this, "auto_expand_messages", v)
        }
        addDivider(mainCard)
        addToggleRow(mainCard, "항상 펀치홀 표시", "대기 중에도 작은 알약을 유지합니다", cfg.alwaysShowCutout) { v ->
            SpotPrefs.saveBoolean(this, "always_show_cutout", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        contentContainer.addView(mainCard)

        // 표시 방식 카드
        addSectionTitle("표시 방식")
        val styleCard = createCard()
        addToggleRow(styleCard, "노치 형태로 표시", "축소 시 베젤 노치, 확장 시 상단 밀착 둥근 카드", cfg.notchStyle) { v ->
            SpotPrefs.saveBoolean(this, "notch_style", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
            renderTabs()
        }
        addDivider(styleCard)
        addToggleRow(styleCard, "음악 비주얼라이저", "음악 재생 시 4단 이퀄라이저 막대 표시", cfg.showVisualizer) { v ->
            SpotPrefs.saveBoolean(this, "show_visualizer", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        addDivider(styleCard)
        addToggleRow(styleCard, "민감한 알림(OTP) 숨김", "인증번호 문자를 팝업에서 보호합니다", cfg.hideSensitiveContent) { v ->
            SpotPrefs.saveBoolean(this, "hide_sensitive_content", v)
        }
        contentContainer.addView(styleCard)

        // 위치 및 크기 미세 조정 카드
        addSectionTitle("위치 · 크기 (S23+)")
        val posCard = createCard()
        addSliderRow(posCard, "가로 위치 보정", cfg.offsetXDp + 40, 80, offset = -40, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "offset_x_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posCard)
        addSliderRow(posCard, if (cfg.notchStyle) "세로 위치 보정 (노치 내부)" else "세로 위치 보정", cfg.offsetYDp, 40, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "offset_y_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posCard)
        addSliderRow(posCard, "가로 크기 조절", cfg.widthDeltaDp + 60, 120, offset = -60, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "width_delta_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posCard)
        addSliderRow(posCard, "세로 크기 조절", cfg.heightDeltaDp + 30, 80, offset = -30, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "height_delta_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posCard)
        addSliderRow(posCard, "모서리 곡률", cfg.cornerRadiusPct, 100, unit = "%") { v ->
            SpotPrefs.saveInt(this, "corner_radius_pct", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(posCard)
    }

    private fun renderLabTab() {
        val cfg = SpotPrefs.load(this)

        val introCard = createCard()
        introCard.addView(TextView(this).apply {
            text = "글로벌 Google Play · Reddit · 갤럭시 리뷰에서 반복적으로 지적된 기존 dynamicSpot의 아쉬운 점들을 개선한 실험실 기능입니다."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(muted)
            setPadding(dp(18), dp(16), dp(18), dp(16))
        })
        contentContainer.addView(introCard)

        addSectionTitle("화면 보호 · 방해 방지")
        val protectCard = createCard()
        addToggleRow(
            protectCard,
            "AMOLED 번인 방지",
            "주기적으로 팝업을 ±1dp 미세 이동해 소자 보호",
            cfg.labBurnInShift,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_burn_in_shift", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(protectCard)
        addToggleRow(
            protectCard,
            "유튜브 · 게임 가로 화면 자동 숨김",
            "가로 전체 화면에서 UI 가림과 오터치 방지",
            cfg.labAutoHideLandscape,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_auto_hide_landscape", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(protectCard)
        addToggleRow(
            protectCard,
            "대기 중 상단 터치 통과",
            "알림 없을 때 상태표시줄과 뒤로가기 터치 허용",
            cfg.labPassThroughIdle,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_pass_through_idle", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(protectCard)

        addSectionTitle("알림 피로도 · 배터리 개선")
        val smartCard = createCard()
        addToggleRow(
            smartCard,
            "저전력 절전 모드 (배터리 20% 이하)",
            "배터리 부족 시 이퀄라이저 주사율을 낮춤",
            cfg.labEcoBatterySaver,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_eco_battery_saver", v)
        }
        addDivider(smartCard)
        addSliderRow(smartCard, "단톡방 도배 방지 쿨다운", cfg.labSpamCooldownSec, 15, unit = "초") { v ->
            SpotPrefs.saveInt(this, "lab_spam_cooldown_sec", v)
        }
        addDivider(smartCard)
        addSliderRow(smartCard, "확장 팝업 자동 닫힘 (0=수동)", cfg.labAutoCollapseSec, 10, unit = "초") { v ->
            SpotPrefs.saveInt(this, "lab_auto_collapse_sec", v)
        }
        contentContainer.addView(smartCard)

        addSectionTitle("보안 · One UI 중복 알림")
        val privacyCard = createCard()
        addToggleRow(
            privacyCard,
            "강화 프라이버시 보호",
            "OTP·비밀번호·계좌·카드번호 문구 추가 숨김",
            cfg.labStrictPrivacy,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_strict_privacy", v)
        }
        addDivider(privacyCard)
        addActionRow(
            privacyCard,
            "삼성 기본 팝업 끄기 (중복 방지)",
            "One UI 알림 팝업 스타일 설정 열기",
        ) {
            runCatching {
                startActivity(Intent(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS))
            }
        }
        contentContainer.addView(privacyCard)
    }

    private fun renderInfoTab() {
        val notifGranted = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val accessGranted = DynamicIslandOverlayService.instance != null

        addSectionTitle("필수 권한 상태")
        val statusCard = createCard()
        statusCard.addView(TextView(this).apply {
            text = if (notifGranted) "알림 접근 권한  ·  허용됨" else "알림 접근 권한  ·  미허용"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(if (notifGranted) accentGreen else accentRed)
            setPadding(dp(18), dp(18), dp(18), dp(12))
        })
        addDivider(statusCard)
        statusCard.addView(TextView(this).apply {
            text = if (accessGranted) "접근성 오버레이  ·  실행 중" else "접근성 오버레이  ·  꺼짐"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(if (accessGranted) accentGreen else accentRed)
            setPadding(dp(18), dp(12), dp(18), dp(18))
        })
        contentContainer.addView(statusCard)

        addSectionTitle("빠른 설정 이동")
        val permCard = createCard()
        addActionRow(permCard, "1. 알림 접근 권한 열기", "모든 앱 알림 수신에 필요") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        addDivider(permCard)
        addActionRow(permCard, "2. 접근성 오버레이 열기", "펀치홀 위 팝업 표시에 필요") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        addDivider(permCard)
        addActionRow(permCard, "3. 배터리 제한 없음 설정", "갤럭시 백그라운드 종료 방지") {
            runCatching {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        contentContainer.addView(permCard)

        addSectionTitle("개인정보 안전 안내")
        val aboutCard = createCard()
        aboutCard.addView(TextView(this).apply {
            text = "SpotOpen은 인터넷 권한(INTERNET)을 전혀 요청하지 않아 외부로 어떤 알림이나 개인정보도 전송되지 않는 100% 오프라인 무료 앱입니다."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(muted)
            setPadding(dp(18), dp(18), dp(18), dp(18))
        })
        contentContainer.addView(aboutCard)
    }

    private fun createTabButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(8), dp(11), dp(8), dp(11))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onClick() }
        }
    }

    private fun styleTabButton(btn: TextView, active: Boolean, fillHex: String, textHex: String) {
        if (active) {
            btn.setTextColor(Color.parseColor(textHex))
            btn.background = cardDrawable(fillHex, fillHex, 10)
        } else {
            btn.setTextColor(muted)
            btn.background = null
        }
    }

    private fun addSectionTitle(text: String) {
        contentContainer.addView(TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(muted)
            setPadding(dp(4), dp(22), dp(4), dp(10))
        })
    }

    private fun createCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable("#121215", "#2A2A30", 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
    }

    private fun addDivider(parent: LinearLayout) {
        parent.addView(View(this).apply {
            setBackgroundColor(Color.parseColor(dividerHex))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1),
            ).apply {
                marginStart = dp(18)
                marginEnd = dp(18)
            }
        })
    }

    private fun addToggleRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        initial: Boolean,
        onToggle: (Boolean) -> Unit,
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(16), dp(16))
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(14)
            }
        }
        textCol.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(white)
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(muted)
            setPadding(0, dp(3), 0, 0)
        })

        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(-android.R.attr.state_checked),
        )
        val sw = Switch(this).apply {
            isChecked = initial
            thumbTintList = ColorStateList(states, intArrayOf(white, white))
            trackTintList = ColorStateList(states, intArrayOf(accentBlue, Color.parseColor("#2A2A30")))
            setOnCheckedChangeListener { _, checked -> onToggle(checked) }
        }
        row.setOnClickListener { sw.toggle() }

        row.addView(textCol)
        row.addView(sw)
        parent.addView(row)
    }

    private fun addActionRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        onClick: () -> Unit,
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            setOnClickListener { onClick() }
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(white)
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(muted)
            setPadding(0, dp(3), 0, 0)
        })
        val chevron = TextView(this).apply {
            text = "›"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(muted)
        }
        row.addView(textCol)
        row.addView(chevron)
        parent.addView(row)
    }

    private fun addSliderRow(
        parent: LinearLayout,
        label: String,
        initialProgress: Int,
        maxVal: Int,
        offset: Int = 0,
        unit: String = "",
        onChange: (Int) -> Unit,
    ) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(14))
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        val caption = TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setTextColor(white)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueText = TextView(this).apply {
            text = "${initialProgress + offset} $unit"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.MONOSPACE
            setTextColor(accentBlue)
        }
        topRow.addView(caption)
        topRow.addView(valueText)

        val bar = SeekBar(this).apply {
            max = maxVal
            progress = initialProgress.coerceIn(0, maxVal)
            progressTintList = ColorStateList.valueOf(accentBlue)
            thumbTintList = ColorStateList.valueOf(accentBlue)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2A2A30"))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val real = progress + offset
                    valueText.text = "$real $unit"
                    onChange(real)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        box.addView(topRow)
        box.addView(bar)
        parent.addView(box)
    }

    private fun cardDrawable(fillHex: String, strokeHex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
