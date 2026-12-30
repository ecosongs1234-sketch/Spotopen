package com.spotopen.s23

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import com.spotopen.s23.data.SamsungDedupHelper
import com.spotopen.s23.data.SpotHistoryStore
import com.spotopen.s23.data.SpotPrefs
import com.spotopen.s23.service.DynamicIslandOverlayService
import com.spotopen.s23.service.SpotNotificationListener

/**
 * SpotOpen · Galaxy S23+ 설정 · 실험실 · 앱/기록 · 정보 화면
 * - 검정/차콜 중립 배경 + 삼원색 조합(블루 · 그린 · 오렌지 · 바이올렛 · 레드)을 필요한 곳에만 절제해 사용
 * - 그라데이션 없음, 넉넉한 여백, 4개 탭 (설정 / 실험실 / 앱·기록 / 정보)
 */
class MainActivity : AppCompatActivity() {

    private data class AppEntry(val packageName: String, val label: String)

    private val black = Color.parseColor("#000000")
    private val white = Color.parseColor("#FFFFFF")
    private val muted = Color.parseColor("#A1A1AA")
    private val dividerHex = "#222227"
    private val accentBlue = Color.parseColor("#3B82F6")
    private val accentGreen = Color.parseColor("#2EA067")
    private val accentOrange = Color.parseColor("#E07A3A")
    private val accentViolet = Color.parseColor("#8B6BD6")
    private val accentRed = Color.parseColor("#E05252")
    private val appAccentSwatches = listOf<String?>(
        null,
        "#3B82F6",
        "#2EA067",
        "#E07A3A",
        "#8B6BD6",
        "#E05252",
        "#EAB308",
    )

    private var currentTab = "settings" // "settings" | "lab" | "apps" | "info"
    private lateinit var contentContainer: LinearLayout
    private lateinit var tabSettingsBtn: TextView
    private lateinit var tabLabBtn: TextView
    private lateinit var tabAppsBtn: TextView
    private lateinit var tabInfoBtn: TextView

    private var cachedApps: List<AppEntry>? = null
    private var appSearchQuery: String = ""
    private var appListContainer: LinearLayout? = null
    private var appsLoading = false

    // SAF JSON Backup / Restore launchers (#7 - zero extra storage permissions!)
    private val createBackupLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            uri ?: return@registerForActivityResult
            val ok = runCatching {
                val json = SpotPrefs.exportJson(this)
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            Toast.makeText(
                this,
                if (ok) "설정을 파일로 백업했습니다" else "백업 파일 저장에 실패했습니다",
                Toast.LENGTH_SHORT,
            ).show()
        }

    private val openBackupLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            uri ?: return@registerForActivityResult
            val ok = runCatching {
                val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: return@runCatching false
                SpotPrefs.importJson(this, text)
            }.getOrDefault(false)
            if (ok) {
                DynamicIslandOverlayService.instance?.refreshOverlay(true)
                renderTabs()
                Toast.makeText(this, "설정을 성공적으로 복원했습니다", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "올바른 SpotOpen 백업 파일이 아닙니다", Toast.LENGTH_SHORT).show()
            }
        }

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

        // ---- 깔끔한 4단 세그먼트 탭 ----
        val tabBarWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(18), 0, dp(18), dp(14))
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
        tabAppsBtn = createTabButton("앱·기록") {
            currentTab = "apps"
            renderTabs()
        }
        tabInfoBtn = createTabButton("정보") {
            currentTab = "info"
            renderTabs()
        }

        tabBar.addView(tabSettingsBtn)
        tabBar.addView(tabLabBtn)
        tabBar.addView(tabAppsBtn)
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
        styleTabButton(tabAppsBtn, currentTab == "apps", "#E07A3A", "#FFFFFF")
        styleTabButton(tabInfoBtn, currentTab == "info", "#3B82F6", "#FFFFFF")

        appListContainer = null
        contentContainer.removeAllViews()
        when (currentTab) {
            "settings" -> renderSettingsTab()
            "lab" -> renderLabTab()
            "apps" -> renderAppsAndHistoryTab()
            else -> renderInfoTab()
        }
    }

    private fun renderSettingsTab() {
        val cfg = SpotPrefs.load(this)

        // 팝업 미리보기 테스트 카드 (알림 + 음악 + 타이머 + 실시간 상태)
        addSectionTitle("미리보기 테스트")
        val testCard = createCard()
        val testRow1 = listOf(
            Triple("메시지", "message", "#E07A3A"),
            Triple("음악", "music", "#2EA067"),
            Triple("타이머", "timer", "#8B6BD6"),
        )
        val testRow2 = listOf(
            Triple("통화", "call", "#2EA067"),
            Triple("녹음", "recording", "#E05252"),
            Triple("손전등", "flashlight", "#E07A3A"),
            Triple("배달", "delivery", "#EAB308"),
        )
        testCard.addView(buildPreviewButtonRow(testRow1, topPadDp = 12, bottomPadDp = 4))
        testCard.addView(buildPreviewButtonRow(testRow2, topPadDp = 4, bottomPadDp = 12))
        contentContainer.addView(testCard)

        // 전체 배터리 절약 모드 카드
        val saverActive = SpotPrefs.isBatterySaverActive(this, cfg)
        val inSchedule = SpotPrefs.isInQuietSchedule(cfg)
        addSectionTitle("배터리 절약 모드")
        val saverCard = createCard()
        saverCard.addView(TextView(this).apply {
            text = when {
                cfg.overallBatterySaver -> "현재 작동 중 · 수동 절약 모드"
                cfg.scheduleAutoSaver && inSchedule -> "현재 작동 중 · 야간·집중 프로필 자동 절약"
                saverActive -> "현재 작동 중 · 갤럭시 절전 모드 연동"
                else -> "현재 일반 모드 · 모든 애니메이션 및 감지 활성"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(if (saverActive) accentGreen else muted)
            setPadding(dp(18), dp(14), dp(18), dp(6))
        })
        addToggleRow(
            saverCard,
            "전체 배터리 절약 모드",
            "애니메이션·이퀄라이저·손전등 감지·대기 표시·듀얼 버블을 일괄 중지",
            cfg.overallBatterySaver,
        ) { v ->
            SpotPrefs.saveBoolean(this, "overall_battery_saver", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(saverCard)
        addToggleRow(
            saverCard,
            "갤럭시 절전 모드 자동 연동",
            "One UI 절전 모드가 켜지면 자동으로 절약 동작 적용",
            cfg.followSystemPowerSave,
        ) { v ->
            SpotPrefs.saveBoolean(this, "follow_system_power_save", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        contentContainer.addView(saverCard)

        // 삼성 기본 팝업 중복 방지 (원클릭)
        addSectionTitle("삼성 알림 중복 방지")
        contentContainer.addView(buildSamsungDedupCard(cfg))

        // 기본 동작 카드
        addSectionTitle("기본 동작")
        val mainCard = createCard()
        addToggleRow(mainCard, "알림 팝업 활성화", "펀치홀 주변에 알림을 표시합니다", cfg.enabled) { v ->
            SpotPrefs.saveBoolean(this, "enabled", v)
            SamsungDedupHelper.syncOnSpotToggle(this, v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
            renderTabs()
        }
        addDivider(mainCard)
        addToggleRow(mainCard, "인라인 빠른 답장", "확장 카드 안에서 바로 답장 입력·전송", cfg.inlineReplyEnabled) { v ->
            SpotPrefs.saveBoolean(this, "inline_reply_enabled", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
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

        // 실시간 상태 카드 (#5)
        addSectionTitle("실시간 상태 표시")
        val liveCard = createCard()
        addToggleRow(liveCard, "통화 경과 시간", "통화 중 MM:SS 타이머를 실시간 표시", cfg.showLiveCallTimer) { v ->
            SpotPrefs.saveBoolean(this, "show_live_call_timer", v)
        }
        addDivider(liveCard)
        addToggleRow(liveCard, "음성 녹음 표시", "녹음 앱 실행 중 빨간 점과 경과 시간 표시", cfg.showLiveRecording) { v ->
            SpotPrefs.saveBoolean(this, "show_live_recording", v)
        }
        addDivider(liveCard)
        addToggleRow(liveCard, "손전등 켜짐 표시", "후면 플래시 켜짐 시 탭해서 바로 끄기", cfg.showLiveFlashlight) { v ->
            SpotPrefs.saveBoolean(this, "show_live_flashlight", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(liveCard)
        addToggleRow(liveCard, "모바일 핫스팟 표시", "핫스팟·테더링 사용 중 상태 배지 표시", cfg.showLiveHotspot) { v ->
            SpotPrefs.saveBoolean(this, "show_live_hotspot", v)
        }
        contentContainer.addView(liveCard)

        // 제스처 커스텀 카드 (#6)
        addSectionTitle("제스처 설정")
        val gestureCard = createCard()
        val gestureOptions = listOf(
            "dismiss" to "닫기",
            "collapse" to "접기",
            "open" to "열기",
            "mute_1h" to "1시간숨김",
        )
        addChoiceRow(gestureCard, "좌·우 스와이프 동작", gestureOptions, cfg.swipeAction) { picked ->
            SpotPrefs.saveString(this, "swipe_action", picked)
            renderTabs()
        }
        addDivider(gestureCard)
        addChoiceRow(gestureCard, "길게 누르기 동작 (축소 상태)", gestureOptions, cfg.longPressAction) { picked ->
            SpotPrefs.saveString(this, "long_press_action", picked)
            renderTabs()
        }
        contentContainer.addView(gestureCard)

        // 빈 노치 숏컷 (#2)
        addSectionTitle("빈 노치 숏컷")
        val idleShortcutCard = createCard()
        val idleOptions = listOf(
            "none" to "없음",
            "torch" to "손전등",
            "sound_toggle" to "진동전환",
            "camera" to "카메라",
            "preview" to "테스트",
        )
        addChoiceRow(idleShortcutCard, "더블탭 (대기 상태)", idleOptions, cfg.idleDoubleTapAction) { picked ->
            SpotPrefs.saveString(this, "idle_double_tap_action", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(idleShortcutCard)
        addChoiceRow(idleShortcutCard, "길게 누르기 (대기 상태)", idleOptions, cfg.idleLongPressAction) { picked ->
            SpotPrefs.saveString(this, "idle_long_press_action", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        if (cfg.idleDoubleTapAction != "none" || cfg.idleLongPressAction != "none") {
            idleShortcutCard.addView(TextView(this).apply {
                text = "숏컷 사용 중에는 대기 중 상단 터치 통과보다 노치 숏컷 터치가 우선됩니다."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(muted)
                setPadding(dp(18), 0, dp(18), dp(14))
            })
        }
        contentContainer.addView(idleShortcutCard)

        // 진동 · 보안 · 진행률 (#3, #6, #7)
        addSectionTitle("진동 · 보안 · 진행률")
        val feedbackCard = createCard()
        addToggleRow(
            feedbackCard,
            "미세 햅틱 피드백",
            "확장·접기·스와이프·숏컷 시 부드러운 선형 진동",
            cfg.hapticEnabled,
        ) { v ->
            SpotPrefs.saveBoolean(this, "haptic_enabled", v)
        }
        addDivider(feedbackCard)
        val hapticOptions = listOf(
            "light" to "약",
            "medium" to "중",
            "strong" to "강",
        )
        addChoiceRow(feedbackCard, "진동 강도", hapticOptions, cfg.hapticStrength) { picked ->
            SpotPrefs.saveString(this, "haptic_strength", picked)
            renderTabs()
        }
        addDivider(feedbackCard)
        val lockOptions = listOf(
            "normal" to "일반",
            "icon_only" to "아이콘만",
            "hide" to "숨김",
        )
        addChoiceRow(feedbackCard, "잠금화면 프라이버시", lockOptions, cfg.lockscreenMode) { picked ->
            SpotPrefs.saveString(this, "lockscreen_mode", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(feedbackCard)
        addToggleRow(
            feedbackCard,
            "내비·배달 진행률 표시",
            "배달·길안내 알림에 진행 막대와 % 요약 표시",
            cfg.showProgressSummary,
        ) { v ->
            SpotPrefs.saveBoolean(this, "show_progress_summary", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(feedbackCard)

        // 야간 · 집중 자동 프로필 (#4)
        addSectionTitle("야간 · 집중 자동 프로필")
        val scheduleCard = createCard()
        scheduleCard.addView(TextView(this).apply {
            text = when {
                !cfg.scheduleEnabled -> "현재 꺼짐 · 지정 시간대 자동 전환 비활성"
                inSchedule -> "현재 적용 중 · ${cfg.scheduleStartHour}시 ~ ${cfg.scheduleEndHour}시 야간·집중 모드"
                else -> "대기 중 · 매일 ${cfg.scheduleStartHour}시 ~ ${cfg.scheduleEndHour}시 자동 실행"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(if (inSchedule) accentViolet else muted)
            setPadding(dp(18), dp(14), dp(18), dp(6))
        })
        addToggleRow(
            scheduleCard,
            "자동 프로필 사용",
            "매일 설정한 시간대에 절약·우선 알림 규칙 자동 적용",
            cfg.scheduleEnabled,
        ) { v ->
            SpotPrefs.saveBoolean(this, "schedule_enabled", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(scheduleCard)
        addSliderRow(scheduleCard, "시작 시각", cfg.scheduleStartHour, 23, unit = "시") { v ->
            SpotPrefs.saveInt(this, "schedule_start_hour", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(scheduleCard)
        addSliderRow(scheduleCard, "종료 시각", cfg.scheduleEndHour, 23, unit = "시") { v ->
            SpotPrefs.saveInt(this, "schedule_end_hour", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(scheduleCard)
        addToggleRow(
            scheduleCard,
            "자동 배터리 절약 모드",
            "해당 시간대에 애니메이션과 대기 표시를 자동으로 중지",
            cfg.scheduleAutoSaver,
        ) { v ->
            SpotPrefs.saveBoolean(this, "schedule_auto_saver", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(scheduleCard)
        addToggleRow(
            scheduleCard,
            "우선·실시간 알림만 허용",
            "통화·타이머·음악·VIP 키워드 알림만 팝업 표시",
            cfg.schedulePriorityOnly,
        ) { v ->
            SpotPrefs.saveBoolean(this, "schedule_priority_only", v)
        }
        contentContainer.addView(scheduleCard)

        // VIP 우선 키워드 (#5)
        addSectionTitle("VIP 우선 키워드")
        val vipCard = createCard()
        vipCard.addView(TextView(this).apply {
            text = "쉼표(,)로 구분된 단어가 포함된 알림은 도배 방지와 야간 모드를 통과하며 골드 테두리로 강조됩니다."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setLineSpacing(dp(3).toFloat(), 1f)
            setTextColor(muted)
            setPadding(dp(18), dp(14), dp(18), dp(8))
        })
        val vipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(14))
        }
        val vipInput = EditText(this).apply {
            hint = "가족,엄마,아빠,배달,도착,입금"
            setHintTextColor(Color.parseColor("#71717A"))
            setTextColor(white)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setText(cfg.vipKeywords)
            maxLines = 2
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = cardDrawable("#1E1E22", "#2A2A30", 11)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val vipSaveBtn = TextView(this).apply {
            text = "저장"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(black)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = cardDrawable("#EAB308", "#EAB308", 11)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                SpotPrefs.saveString(this@MainActivity, "vip_keywords", vipInput.text.toString().trim())
                Toast.makeText(this@MainActivity, "VIP 키워드를 저장했습니다", Toast.LENGTH_SHORT).show()
            }
        }
        vipRow.addView(vipInput)
        vipRow.addView(vipSaveBtn)
        vipCard.addView(vipRow)
        addDivider(vipCard)
        addToggleRow(
            vipCard,
            "VIP 알림 자동 확장",
            "VIP 키워드가 포함된 알림은 도착 즉시 펼쳐서 보여줍니다",
            cfg.vipAutoExpand,
        ) { v ->
            SpotPrefs.saveBoolean(this, "vip_auto_expand", v)
        }
        contentContainer.addView(vipCard)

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
        addToggleRow(
            styleCard,
            "PIP · 음악 이퀄라이저 고정",
            "PIP 영상·음악 재생 중 다른 앱에 가도 노치에 이퀄라이저 고정",
            cfg.pinActiveAudioEq,
        ) { v ->
            SpotPrefs.saveBoolean(this, "pin_active_audio_eq", v)
            SpotNotificationListener.instance?.syncActivePlaybackNow()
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

    private fun buildPreviewButtonRow(
        items: List<Triple<String, String, String>>,
        topPadDp: Int,
        bottomPadDp: Int,
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(topPadDp), dp(12), dp(bottomPadDp))
        }
        items.forEachIndexed { idx, (label, kind, accentHex) ->
            val btn = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(Color.parseColor(accentHex))
                setPadding(dp(8), dp(10), dp(8), dp(10))
                background = cardDrawable("#1E1E22", "#2A2A30", 11)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(8)
                }
                setOnClickListener {
                    DynamicIslandOverlayService.instance?.previewSample(kind)
                }
            }
            row.addView(btn)
        }
        return row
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

        addSectionTitle("보안 · 프라이버시")
        val privacyCard = createCard()
        addToggleRow(
            privacyCard,
            "강화 프라이버시 보호",
            "OTP·비밀번호·계좌·카드번호 문구 추가 숨김",
            cfg.labStrictPrivacy,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_strict_privacy", v)
        }
        contentContainer.addView(privacyCard)

        addSectionTitle("One UI 중복 알림 (원클릭)")
        contentContainer.addView(buildSamsungDedupCard(cfg))
    }

    private fun buildSamsungDedupCard(cfg: com.spotopen.s23.data.SpotConfig): LinearLayout {
        val hasPerm = SamsungDedupHelper.hasWriteSecureSettings(this)
        val suppressed = SamsungDedupHelper.isHeadsUpSuppressed(this)
        val card = createCard()
        card.addView(TextView(this).apply {
            text = when {
                suppressed -> "현재 작동 중 · 삼성 상단 팝업 숨김 (SpotOpen만 표시)"
                hasPerm -> "현재 꺼짐 · 삼성 기본 팝업과 함께 표시 중"
                else -> "최초 1회 ADB 권한 허용 필요 · 이후 원클릭 전환"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(
                when {
                    suppressed -> accentGreen
                    hasPerm -> muted
                    else -> accentOrange
                },
            )
            setPadding(dp(18), dp(14), dp(18), dp(6))
        })
        addToggleRow(
            card,
            "삼성 팝업 중복 방지",
            "기본 플로팅 팝업만 원클릭으로 숨깁니다 (알림창 목록 유지)",
            suppressed,
        ) { turnOn ->
            if (!hasPerm) {
                Toast.makeText(
                    this,
                    "아래 'ADB 명령어 복사'로 1회 권한을 허용해 주세요",
                    Toast.LENGTH_SHORT,
                ).show()
                renderTabs()
                return@addToggleRow
            }
            val ok = SamsungDedupHelper.setHeadsUpSuppressed(this, turnOn)
            if (ok) {
                SpotPrefs.saveBoolean(this, "samsung_dedup_managed", turnOn)
                Toast.makeText(
                    this,
                    if (turnOn) "삼성 팝업 숨김 켜짐" else "삼성 팝업 다시 켜짐",
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                Toast.makeText(this, "시스템 설정 변경에 실패했습니다", Toast.LENGTH_SHORT).show()
            }
            renderTabs()
        }
        addDivider(card)
        addToggleRow(
            card,
            "SpotOpen 끌 때 자동 복구",
            "SpotOpen을 끄면 삼성 기본 팝업을 자동으로 다시 켭니다",
            cfg.samsungDedupAutoRestore,
        ) { v ->
            SpotPrefs.saveBoolean(this, "samsung_dedup_auto_restore", v)
        }
        if (!hasPerm) {
            addDivider(card)
            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(14), dp(12), dp(14), dp(8))
            }
            val copyBtn = TextView(this).apply {
                text = "ADB 명령어 복사"
                gravity = Gravity.CENTER
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(white)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = cardDrawable("#3B82F6", "#3B82F6", 10)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    val copied = SamsungDedupHelper.copyAdbCommand(this@MainActivity)
                    Toast.makeText(
                        this@MainActivity,
                        if (copied) "ADB 명령어를 복사했습니다" else "복사에 실패했습니다",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            val openBtn = TextView(this).apply {
                text = "삼성 설정 열기"
                gravity = Gravity.CENTER
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(muted)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = cardDrawable("#1E1E22", "#2A2A30", 10)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(8)
                }
                setOnClickListener {
                    runCatching {
                        startActivity(Intent(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS))
                    }
                }
            }
            btnRow.addView(copyBtn)
            btnRow.addView(openBtn)
            card.addView(btnRow)
            card.addView(TextView(this).apply {
                text = SamsungDedupHelper.ADB_COMMAND
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.MONOSPACE
                setTextColor(Color.parseColor("#71717A"))
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(dp(16), dp(2), dp(16), dp(14))
            })
        }
        return card
    }

    private fun renderAppsAndHistoryTab() {
        val cfg = SpotPrefs.load(this)
        val history = SpotHistoryStore.load(this)

        // ---- 1) 놓친 알림 히스토리 (최근 20건, #6) ----
        val histHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(14), dp(4), dp(10))
        }
        histHeader.addView(TextView(this).apply {
            text = "놓친 알림 히스토리 (${history.size}/20)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(muted)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (history.isNotEmpty()) {
            histHeader.addView(TextView(this).apply {
                text = "전체 비우기"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(accentRed)
                setPadding(dp(8), dp(4), dp(4), dp(4))
                setOnClickListener {
                    SpotHistoryStore.clear(this@MainActivity)
                    renderTabs()
                }
            })
        }
        contentContainer.addView(histHeader)

        val histCard = createCard()
        if (history.isEmpty()) {
            histCard.addView(TextView(this).apply {
                text = "닫거나 열어본 알림이 최근 20건까지 이곳에 로컬로 저장됩니다. (민감 알림·OTP는 자동 제외)"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(dp(4).toFloat(), 1f)
                setTextColor(muted)
                setPadding(dp(18), dp(18), dp(18), dp(18))
            })
        } else {
            history.forEachIndexed { idx, entry ->
                if (idx > 0) addDivider(histCard)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    setOnClickListener {
                        packageManager.getLaunchIntentForPackage(entry.packageName)?.let { launch ->
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(launch)
                        }
                    }
                }
                val dot = View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(entry.accentColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply {
                        marginEnd = dp(12)
                    }
                }
                val col = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                col.addView(TextView(this).apply {
                    text = entry.title.ifBlank { entry.appName }
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    setTextColor(white)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                if (entry.text.isNotBlank()) {
                    col.addView(TextView(this).apply {
                        text = entry.text
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setTextColor(muted)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, dp(2), 0, 0)
                    })
                }
                col.addView(TextView(this).apply {
                    text = "${entry.appName} · ${entry.timeLabel} · ${entry.reason}"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(Color.parseColor("#71717A"))
                    setPadding(0, dp(3), 0, 0)
                })
                row.addView(dot)
                row.addView(col)
                histCard.addView(row)
            }
        }
        contentContainer.addView(histCard)

        // ---- 2) 앱별 켜기/끄기 필터 (#4) ----
        val appsHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(24), dp(4), dp(10))
        }
        appsHeader.addView(TextView(this).apply {
            text = "앱별 켜기/끄기 (제외 ${cfg.excludedPackages.size}개)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(muted)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (cfg.excludedPackages.isNotEmpty()) {
            appsHeader.addView(TextView(this).apply {
                text = "모두 켜기"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(accentGreen)
                setPadding(dp(8), dp(4), dp(4), dp(4))
                setOnClickListener {
                    SpotPrefs.clearExcludedPackages(this@MainActivity)
                    renderTabs()
                }
            })
        }
        contentContainer.addView(appsHeader)

        val searchBox = EditText(this).apply {
            hint = "앱 이름 또는 패키지 검색..."
            setHintTextColor(Color.parseColor("#71717A"))
            setTextColor(white)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setText(appSearchQuery)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = cardDrawable("#121215", "#2A2A30", 13)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(10)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    appSearchQuery = s?.toString().orEmpty()
                    populateAppFilterRows()
                }
            })
        }
        contentContainer.addView(searchBox)

        val listCard = createCard()
        appListContainer = listCard
        contentContainer.addView(listCard)

        if (cachedApps != null) {
            populateAppFilterRows()
        } else {
            listCard.addView(TextView(this).apply {
                text = "설치된 앱 목록을 불러오는 중..."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(muted)
                setPadding(dp(18), dp(18), dp(18), dp(18))
            })
            if (!appsLoading) {
                appsLoading = true
                Thread {
                    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    val resolved = runCatching {
                        packageManager.queryIntentActivities(intent, 0)
                    }.getOrDefault(emptyList())
                    val loaded = resolved
                        .mapNotNull { info ->
                            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                            if (pkg == packageName) return@mapNotNull null
                            val label = runCatching { info.loadLabel(packageManager).toString() }
                                .getOrDefault(pkg.substringAfterLast('.'))
                            AppEntry(pkg, label)
                        }
                        .distinctBy { it.packageName }
                        .sortedBy { it.label.lowercase() }
                    runOnUiThread {
                        appsLoading = false
                        cachedApps = loaded
                        if (currentTab == "apps") populateAppFilterRows()
                    }
                }.start()
            }
        }
    }

    private fun populateAppFilterRows() {
        val container = appListContainer ?: return
        val apps = cachedApps ?: return
        val cfg = SpotPrefs.load(this)
        val excluded = cfg.excludedPackages
        val accentMap = cfg.appAccentColors
        val q = appSearchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) apps else apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
        container.removeAllViews()
        if (filtered.isEmpty()) {
            container.addView(TextView(this).apply {
                text = "검색 결과가 없습니다."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(muted)
                setPadding(dp(18), dp(18), dp(18), dp(18))
            })
            return
        }
        filtered.forEachIndexed { idx, app ->
            if (idx > 0) addDivider(container)
            val isEnabled = !excluded.contains(app.packageName)
            addToggleRow(container, app.label, app.packageName, isEnabled) { enabled ->
                SpotPrefs.setPackageExcluded(this, app.packageName, !enabled)
            }
            val selectedHex = accentMap[app.packageName]
            val swatchRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), 0, dp(18), dp(14))
            }
            swatchRow.addView(TextView(this).apply {
                text = "강조색"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(Color.parseColor("#71717A"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    marginEnd = dp(10)
                }
            })
            appAccentSwatches.forEachIndexed { sIdx, hex ->
                val isSelected = if (hex == null) selectedHex.isNullOrBlank() else selectedHex.equals(hex, ignoreCase = true)
                val dot = View(this).apply {
                    contentDescription = hex ?: "기본 색"
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(if (hex == null) Color.parseColor("#1E1E22") else Color.parseColor(hex))
                        when {
                            isSelected -> setStroke(dp(2), white)
                            hex == null -> setStroke(dp(1), Color.parseColor("#52525B"))
                        }
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                        if (sIdx > 0) marginStart = dp(8)
                    }
                    setOnClickListener {
                        SpotPrefs.setAppAccentColor(this@MainActivity, app.packageName, hex)
                        populateAppFilterRows()
                    }
                }
                swatchRow.addView(dot)
            }
            container.addView(swatchRow)
        }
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

        // 설정 백업 / 복원 (#7)
        addSectionTitle("설정 백업 · 복원")
        val backupCard = createCard()
        addActionRow(backupCard, "설정 파일 저장 (백업)", "노치 크기·위치·앱 필터·실험실을 JSON으로 저장") {
            runCatching {
                createBackupLauncher.launch("spotopen-s23-backup.json")
            }
        }
        addDivider(backupCard)
        addActionRow(backupCard, "설정 파일 불러오기 (복원)", "저장한 JSON 파일로 모든 설정 한 번에 복구") {
            runCatching {
                openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        }
        contentContainer.addView(backupCard)

        addSectionTitle("빠른 설정 타일 안내")
        val tileCard = createCard()
        tileCard.addView(TextView(this).apply {
            text = "상단 빠른 설정창을 내려 편집(+)을 누르면 'SpotOpen', 'Spot 절약', '중복 방지' 타일을 추가해 한 번에 제어할 수 있습니다."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(muted)
            setPadding(dp(18), dp(16), dp(18), dp(16))
        })
        contentContainer.addView(tileCard)

        addSectionTitle("개인정보 안전 안내")
        val aboutCard = createCard()
        aboutCard.addView(TextView(this).apply {
            text = "SpotOpen은 인터넷 권한(INTERNET)을 전혀 요청하지 않아 알림·히스토리·백업 파일이 외부로 전송되지 않는 100% 오프라인 무료 앱입니다."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(muted)
            setPadding(dp(18), dp(18), dp(18), dp(18))
        })
        contentContainer.addView(aboutCard)
    }

    private fun addChoiceRow(
        parent: LinearLayout,
        label: String,
        options: List<Pair<String, String>>,
        selectedValue: String,
        onSelect: (String) -> Unit,
    ) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        box.addView(TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setTextColor(white)
            setPadding(0, 0, 0, dp(10))
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val textSp = if (options.size >= 5) 11f else 12f
        options.forEachIndexed { idx, (value, title) ->
            val active = value == selectedValue
            val chip = TextView(this).apply {
                text = title
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(if (active) white else muted)
                setPadding(dp(4), dp(9), dp(4), dp(9))
                background = cardDrawable(
                    if (active) "#3B82F6" else "#1E1E22",
                    if (active) "#3B82F6" else "#2A2A30",
                    10,
                )
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(6)
                }
                setOnClickListener { onSelect(value) }
            }
            row.addView(chip)
        }
        box.addView(row)
        parent.addView(box)
    }

    private fun createTabButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
            setPadding(dp(4), dp(11), dp(4), dp(11))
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
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(muted)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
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
