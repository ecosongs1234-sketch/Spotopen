package com.spotopen.s23

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.spotopen.s23.data.SpotHistoryStore
import com.spotopen.s23.data.SpotPrefs
import com.spotopen.s23.service.DynamicIslandOverlayService
import com.spotopen.s23.service.SpotNotificationListener

/**
 * SpotOpen 설정 화면 (Samsung One UI 다크 포커스 블록 스타일)
 */
class MainActivity : AppCompatActivity() {

    private data class AppEntry(val packageName: String, val label: String)

    private val bgBlack = Color.parseColor("#000000")
    private val surfaceBlockHex = "#17171A"
    private val surfaceNestedHex = "#232328"
    private val navBarBg = Color.parseColor("#0A0A0C")
    private val navDividerColor = Color.parseColor("#1C1C20")
    private val rowDividerHex = "#26262B"

    private val textPrimary = Color.parseColor("#F4F4F6")
    private val textSecondary = Color.parseColor("#8E8E93")
    private val textTertiary = Color.parseColor("#68686E")

    private val accentBlueHex = "#3E91FF"
    private val accentBlue = Color.parseColor(accentBlueHex)
    private val activeChipBgHex = "#1B3554"
    private val activeChipText = Color.parseColor("#6EB0FF")
    private val statusOk = Color.parseColor("#34C759")
    private val statusWarn = Color.parseColor("#FF453A")

    private val appAccentSwatches = listOf<String?>(
        null,
        "#3E91FF",
        "#34C759",
        "#FF9F0A",
        "#AF52DE",
        "#FF453A",
        "#FFD60A",
    )

    private enum class NavKind { SETTINGS, LAB, APPS, INFO }

    private data class BottomTabViews(
        val container: LinearLayout,
        val icon: ImageView,
        val label: TextView,
        val kind: NavKind,
    )

    private var currentTab = "settings" // "settings" | "lab" | "apps" | "info"
    private lateinit var scrollView: ScrollView
    private lateinit var contentContainer: LinearLayout
    private lateinit var headerBadge: TextView
    private lateinit var tabSettings: BottomTabViews
    private lateinit var tabLab: BottomTabViews
    private lateinit var tabApps: BottomTabViews
    private lateinit var tabInfo: BottomTabViews

    private var cachedApps: List<AppEntry>? = null
    private var appSearchQuery: String = ""
    private var appListContainer: LinearLayout? = null
    private var appsLoading = false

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
                if (ok) "설정을 저장했습니다" else "파일 저장에 실패했습니다",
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
                Toast.makeText(this, "설정을 복원했습니다", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "올바른 백업 파일이 아닙니다", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgBlack)
        }

        // ---- 상단 헤더 ----
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(12))
        }

        val logo = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                marginEnd = dp(10)
            }
        }

        val titleText = TextView(this).apply {
            text = "SpotOpen"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        headerBadge = TextView(this).apply {
            text = "권한 설정"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(statusWarn)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = tonalShape("#291618", 6)
            visibility = View.GONE
            setOnClickListener {
                currentTab = "info"
                renderTabs(scrollTop = true)
            }
        }

        header.addView(logo)
        header.addView(titleText)
        header.addView(headerBadge)
        root.addView(header)

        // ---- 스크롤 본문 ----
        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(24))
        }

        scrollView = ScrollView(this).apply {
            setBackgroundColor(bgBlack)
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
            addView(contentContainer)
        }
        root.addView(scrollView)

        // ---- 하단 네비게이션 바 ----
        root.addView(View(this).apply {
            setBackgroundColor(navDividerColor)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        })

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(navBarBg)
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }

        tabSettings = createBottomTab("설정", NavKind.SETTINGS) {
            currentTab = "settings"
            renderTabs(scrollTop = true)
        }
        tabLab = createBottomTab("실험실", NavKind.LAB) {
            currentTab = "lab"
            renderTabs(scrollTop = true)
        }
        tabApps = createBottomTab("앱 및 기록", NavKind.APPS) {
            currentTab = "apps"
            renderTabs(scrollTop = true)
        }
        tabInfo = createBottomTab("정보", NavKind.INFO) {
            currentTab = "info"
            renderTabs(scrollTop = true)
        }

        bottomBar.addView(tabSettings.container)
        bottomBar.addView(tabLab.container)
        bottomBar.addView(tabApps.container)
        bottomBar.addView(tabInfo.container)
        root.addView(bottomBar)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            header.setPadding(
                dp(20) + bars.left,
                bars.top + dp(14),
                dp(20) + bars.right,
                dp(12),
            )
            scrollView.setPadding(bars.left, 0, bars.right, 0)
            bottomBar.setPadding(
                dp(8) + bars.left,
                dp(8),
                dp(8) + bars.right,
                bars.bottom + dp(10),
            )
            windowInsets
        }

        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        renderTabs(scrollTop = true)
    }

    override fun onResume() {
        super.onResume()
        renderTabs(scrollTop = false)
    }

    private fun renderTabs(scrollTop: Boolean = false) {
        val notifGranted = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val accessGranted = DynamicIslandOverlayService.instance != null
        headerBadge.visibility = if (notifGranted && accessGranted) View.GONE else View.VISIBLE

        styleBottomTab(tabSettings, currentTab == "settings")
        styleBottomTab(tabLab, currentTab == "lab")
        styleBottomTab(tabApps, currentTab == "apps")
        styleBottomTab(tabInfo, currentTab == "info")

        appListContainer = null
        contentContainer.removeAllViews()
        when (currentTab) {
            "settings" -> renderSettingsTab()
            "lab" -> renderLabTab()
            "apps" -> renderAppsAndHistoryTab()
            else -> renderInfoTab()
        }
        if (scrollTop) {
            scrollView.post { scrollView.scrollTo(0, 0) }
        }
    }

    private fun renderSettingsTab() {
        val cfg = SpotPrefs.load(this)

        // 마스터 스위치 블록
        val masterBlock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(18), dp(16))
            background = tonalShape(if (cfg.enabled) activeChipBgHex else surfaceBlockHex, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        val masterLabel = TextView(this).apply {
            text = if (cfg.enabled) "사용 중" else "사용 안 함"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val masterSwitch = createStyledSwitch(cfg.enabled) { checked ->
            SpotPrefs.saveBoolean(this, "enabled", checked)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
            renderTabs()
        }
        masterBlock.setOnClickListener { masterSwitch.toggle() }
        masterBlock.addView(masterLabel)
        masterBlock.addView(masterSwitch)
        contentContainer.addView(masterBlock)

        // 미리보기 (단색 사각 버튼 가로 스크롤)
        addSectionTitle("미리보기")
        val previewBlock = createFocusBlock()
        val previewScroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val previewRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val previewItems = listOf(
            "메시지" to "message",
            "음악" to "music",
            "타이머" to "timer",
            "통화" to "call",
            "녹음" to "recording",
            "손전등" to "flashlight",
            "배달" to "delivery",
        )
        previewItems.forEachIndexed { idx, (label, kind) ->
            val chip = TextView(this).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT
                setTextColor(textPrimary)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = tonalShape(surfaceNestedHex, 6)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    if (idx > 0) marginStart = dp(6)
                }
                setOnClickListener {
                    DynamicIslandOverlayService.instance?.previewSample(kind)
                }
            }
            previewRow.addView(chip)
        }
        previewScroller.addView(previewRow)
        previewBlock.addView(previewScroller)
        contentContainer.addView(previewBlock)

        // 기본 동작
        addSectionTitle("동작")
        val mainBlock = createFocusBlock()
        addToggleRow(mainBlock, "인라인 빠른 답장", "확장 카드 안에서 바로 답장 전송", cfg.inlineReplyEnabled) { v ->
            SpotPrefs.saveBoolean(this, "inline_reply_enabled", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(mainBlock)
        addToggleRow(mainBlock, "두 개의 팝업 허용", "여러 알림이 있을 때 옆에 보조 아이콘 표시", cfg.allowTwoPopups) { v ->
            SpotPrefs.saveBoolean(this, "allow_two_popups", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        addDivider(mainBlock)
        addToggleRow(mainBlock, "메시지 알림 자동 확장", "메시지 도착 시 바로 펼쳐서 보기", cfg.autoExpandMessages) { v ->
            SpotPrefs.saveBoolean(this, "auto_expand_messages", v)
        }
        addDivider(mainBlock)
        addSliderRow(
            mainBlock,
            "확장 알림 자동 축소 시간",
            cfg.labAutoCollapseSec,
            30,
            unit = "초",
            zeroLabel = "사용 안 함 (수동)",
        ) { v ->
            SpotPrefs.saveInt(this, "lab_auto_collapse_sec", v)
            DynamicIslandOverlayService.instance?.applyAutoCollapseSetting()
        }
        addDivider(mainBlock)
        addToggleRow(mainBlock, "항상 펀치홀 표시", "알림이 없을 때도 상단 알약을 유지", cfg.alwaysShowCutout) { v ->
            SpotPrefs.saveBoolean(this, "always_show_cutout", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        contentContainer.addView(mainBlock)

        // 실시간 표시
        addSectionTitle("실시간 표시")
        val liveBlock = createFocusBlock()
        addToggleRow(liveBlock, "통화 경과 시간", "통화 중 경과 시간 표시", cfg.showLiveCallTimer) { v ->
            SpotPrefs.saveBoolean(this, "show_live_call_timer", v)
        }
        addDivider(liveBlock)
        addToggleRow(liveBlock, "음성 녹음", "녹음 중 상태 점과 경과 시간 표시", cfg.showLiveRecording) { v ->
            SpotPrefs.saveBoolean(this, "show_live_recording", v)
        }
        addDivider(liveBlock)
        addToggleRow(liveBlock, "손전등 켜짐", "플래시 켜짐 시 탭해서 바로 끄기", cfg.showLiveFlashlight) { v ->
            SpotPrefs.saveBoolean(this, "show_live_flashlight", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(liveBlock)
        addToggleRow(liveBlock, "모바일 핫스팟", "핫스팟 켜짐 상태 표시", cfg.showLiveHotspot) { v ->
            SpotPrefs.saveBoolean(this, "show_live_hotspot", v)
        }
        contentContainer.addView(liveBlock)

        // 제스처 및 빈 노치 숏컷
        addSectionTitle("제스처")
        val gestureBlock = createFocusBlock()
        val gestureOptions = listOf(
            "dismiss" to "닫기",
            "collapse" to "접기",
            "open" to "열기",
            "mute_1h" to "1시간숨김",
        )
        addChoiceRow(gestureBlock, "좌우 스와이프", gestureOptions, cfg.swipeAction) { picked ->
            SpotPrefs.saveString(this, "swipe_action", picked)
            renderTabs()
        }
        addDivider(gestureBlock)
        addChoiceRow(gestureBlock, "길게 누르기 (축소 상태)", gestureOptions, cfg.longPressAction) { picked ->
            SpotPrefs.saveString(this, "long_press_action", picked)
            renderTabs()
        }
        contentContainer.addView(gestureBlock)

        addSectionTitle("빈 노치 숏컷")
        val idleBlock = createFocusBlock()
        val idleOptions = listOf(
            "none" to "없음",
            "torch" to "손전등",
            "sound_toggle" to "진동전환",
            "camera" to "카메라",
            "preview" to "테스트",
        )
        addChoiceRow(idleBlock, "더블탭", idleOptions, cfg.idleDoubleTapAction) { picked ->
            SpotPrefs.saveString(this, "idle_double_tap_action", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(idleBlock)
        addChoiceRow(idleBlock, "길게 누르기", idleOptions, cfg.idleLongPressAction) { picked ->
            SpotPrefs.saveString(this, "idle_long_press_action", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        contentContainer.addView(idleBlock)

        // 진동 · 보안 · 진행률
        addSectionTitle("진동 및 잠금화면")
        val feedbackBlock = createFocusBlock()
        addToggleRow(feedbackBlock, "햅틱 피드백", "확장, 스와이프, 숏컷 작동 시 짧은 진동", cfg.hapticEnabled) { v ->
            SpotPrefs.saveBoolean(this, "haptic_enabled", v)
        }
        addDivider(feedbackBlock)
        val hapticOptions = listOf(
            "light" to "약",
            "medium" to "중",
            "strong" to "강",
        )
        addChoiceRow(feedbackBlock, "진동 강도", hapticOptions, cfg.hapticStrength) { picked ->
            SpotPrefs.saveString(this, "haptic_strength", picked)
            renderTabs()
        }
        addDivider(feedbackBlock)
        val lockOptions = listOf(
            "normal" to "일반",
            "icon_only" to "아이콘만",
            "hide" to "숨김",
        )
        addChoiceRow(feedbackBlock, "잠금화면 표시 방식", lockOptions, cfg.lockscreenMode) { picked ->
            SpotPrefs.saveString(this, "lockscreen_mode", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(feedbackBlock)
        addToggleRow(feedbackBlock, "내비·배달 진행률", "길안내 및 배달 알림에 진행 막대와 퍼센트 표시", cfg.showProgressSummary) { v ->
            SpotPrefs.saveBoolean(this, "show_progress_summary", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(feedbackBlock)

        // 배터리 절약 및 시간대 자동 전환
        addSectionTitle("배터리 절약")
        val saverBlock = createFocusBlock()
        addToggleRow(
            saverBlock,
            "전체 배터리 절약 모드",
            "애니메이션, 이퀄라이저, 손전등 감지, 대기 표시를 중지",
            cfg.overallBatterySaver,
        ) { v ->
            SpotPrefs.saveBoolean(this, "overall_battery_saver", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(saverBlock)
        addToggleRow(
            saverBlock,
            "갤럭시 절전 모드 연동",
            "시스템 절전 모드가 켜지면 자동으로 절약 모드 적용",
            cfg.followSystemPowerSave,
        ) { v ->
            SpotPrefs.saveBoolean(this, "follow_system_power_save", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(saverBlock)

        addSectionTitle("시간대 자동 전환")
        val inSchedule = SpotPrefs.isInQuietSchedule(cfg)
        val scheduleBlock = createFocusBlock()
        addToggleRow(
            scheduleBlock,
            "예약 시간 사용",
            if (inSchedule) "${cfg.scheduleStartHour}시 ~ ${cfg.scheduleEndHour}시 적용 중" else "${cfg.scheduleStartHour}시 ~ ${cfg.scheduleEndHour}시",
            cfg.scheduleEnabled,
        ) { v ->
            SpotPrefs.saveBoolean(this, "schedule_enabled", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(scheduleBlock)
        addSliderRow(scheduleBlock, "시작 시각", cfg.scheduleStartHour, 23, unit = "시") { v ->
            SpotPrefs.saveInt(this, "schedule_start_hour", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(scheduleBlock)
        addSliderRow(scheduleBlock, "종료 시각", cfg.scheduleEndHour, 23, unit = "시") { v ->
            SpotPrefs.saveInt(this, "schedule_end_hour", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(scheduleBlock)
        addToggleRow(scheduleBlock, "시간대 내 배터리 절약", "예약 시간 동안 애니메이션과 대기 표시 중지", cfg.scheduleAutoSaver) { v ->
            SpotPrefs.saveBoolean(this, "schedule_auto_saver", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(scheduleBlock)
        addToggleRow(scheduleBlock, "우선 알림만 허용", "통화, 타이머, 음악, VIP 알림만 표시", cfg.schedulePriorityOnly) { v ->
            SpotPrefs.saveBoolean(this, "schedule_priority_only", v)
        }
        contentContainer.addView(scheduleBlock)

        // VIP 키워드
        addSectionTitle("VIP 키워드")
        val vipBlock = createFocusBlock()
        val vipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(12))
        }
        val vipInput = EditText(this).apply {
            hint = "가족,엄마,아빠,배달,도착,입금"
            setHintTextColor(textTertiary)
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setText(cfg.vipKeywords)
            maxLines = 2
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = tonalShape(surfaceNestedHex, 6)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val vipSaveBtn = TextView(this).apply {
            text = "저장"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = tonalShape(accentBlueHex, 6)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                SpotPrefs.saveString(this@MainActivity, "vip_keywords", vipInput.text.toString().trim())
                Toast.makeText(this@MainActivity, "저장했습니다", Toast.LENGTH_SHORT).show()
            }
        }
        vipRow.addView(vipInput)
        vipRow.addView(vipSaveBtn)
        vipBlock.addView(vipRow)
        vipBlock.addView(TextView(this).apply {
            text = "쉼표로 구분한 단어가 포함된 알림은 도배 방지와 예약 모드를 통과합니다."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(textSecondary)
            setPadding(dp(20), 0, dp(20), dp(14))
        })
        addDivider(vipBlock)
        addToggleRow(vipBlock, "VIP 알림 자동 확장", "키워드 포함 알림을 도착 즉시 펼쳐서 표시", cfg.vipAutoExpand) { v ->
            SpotPrefs.saveBoolean(this, "vip_auto_expand", v)
        }
        contentContainer.addView(vipBlock)

        // 모양
        addSectionTitle("모양")
        val styleBlock = createFocusBlock()
        addToggleRow(styleBlock, "노치 형태로 표시", "상단 베젤과 이어지는 노치 스타일 사용", cfg.notchStyle) { v ->
            SpotPrefs.saveBoolean(this, "notch_style", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
            renderTabs()
        }
        addDivider(styleBlock)
        addToggleRow(styleBlock, "음악 비주얼라이저", "재생 중 우측 4단 이퀄라이저 막대 표시", cfg.showVisualizer) { v ->
            SpotPrefs.saveBoolean(this, "show_visualizer", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        addDivider(styleBlock)
        addToggleRow(
            styleBlock,
            "PIP 및 음악 이퀄라이저 고정",
            "영상 PIP나 음악 재생 중 다른 앱에서도 이퀄라이저 유지",
            cfg.pinActiveAudioEq,
        ) { v ->
            SpotPrefs.saveBoolean(this, "pin_active_audio_eq", v)
            SpotNotificationListener.instance?.syncActivePlaybackNow()
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        addDivider(styleBlock)
        addToggleRow(styleBlock, "민감한 알림 숨김", "인증번호 등 보안 문자 내용 가리기", cfg.hideSensitiveContent) { v ->
            SpotPrefs.saveBoolean(this, "hide_sensitive_content", v)
        }
        contentContainer.addView(styleBlock)

        // 위치 및 크기
        addSectionTitle("위치 및 크기")
        val posBlock = createFocusBlock()
        addSliderRow(posBlock, "가로 위치", cfg.offsetXDp + 40, 80, offset = -40, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "offset_x_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posBlock)
        addSliderRow(posBlock, if (cfg.notchStyle) "세로 위치 (노치 내부)" else "세로 위치", cfg.offsetYDp, 40, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "offset_y_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posBlock)
        addSliderRow(posBlock, "가로 크기", cfg.widthDeltaDp + 60, 120, offset = -60, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "width_delta_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posBlock)
        addSliderRow(posBlock, "세로 크기", cfg.heightDeltaDp + 30, 80, offset = -30, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "height_delta_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posBlock)
        addSliderRow(posBlock, "모서리 곡률", cfg.cornerRadiusPct, 100, unit = "%") { v ->
            SpotPrefs.saveInt(this, "corner_radius_pct", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(posBlock)
    }

    private fun renderLabTab() {
        val cfg = SpotPrefs.load(this)

        addSectionTitle("화면 보호 및 터치")
        val protectBlock = createFocusBlock()
        addToggleRow(
            protectBlock,
            "번인 방지 픽셀 이동",
            "주기적으로 오버레이를 1dp씩 이동해 화면 보호",
            cfg.labBurnInShift,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_burn_in_shift", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(protectBlock)
        addToggleRow(
            protectBlock,
            "가로 전체 화면 자동 숨김",
            "영상 시청 및 게임 실행 중 팝업 숨기기",
            cfg.labAutoHideLandscape,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_auto_hide_landscape", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(protectBlock)
        addToggleRow(
            protectBlock,
            "대기 중 상단 터치 통과",
            "알림이 없을 때 상단바 및 뒤로가기 터치 허용",
            cfg.labPassThroughIdle,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_pass_through_idle", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(protectBlock)

        addSectionTitle("알림 정리 및 절전")
        val smartBlock = createFocusBlock()
        addToggleRow(
            smartBlock,
            "배터리 20% 이하 저전력 모드",
            "배터리 부족 시 이퀄라이저 주사율 낮추기",
            cfg.labEcoBatterySaver,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_eco_battery_saver", v)
        }
        addDivider(smartBlock)
        addSliderRow(smartBlock, "연속 알림 쿨다운", cfg.labSpamCooldownSec, 15, unit = "초") { v ->
            SpotPrefs.saveInt(this, "lab_spam_cooldown_sec", v)
        }
        contentContainer.addView(smartBlock)

        addSectionTitle("보안 및 시스템")
        val privacyBlock = createFocusBlock()
        addToggleRow(
            privacyBlock,
            "강화 프라이버시 보호",
            "비밀번호, 계좌, 카드번호 포함 알림 내용 가리기",
            cfg.labStrictPrivacy,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_strict_privacy", v)
        }
        addDivider(privacyBlock)
        addActionRow(
            privacyBlock,
            "삼성 알림 설정 열기",
            "기본 팝업 스타일을 변경하려면 시스템 설정에서 조정하세요",
        ) {
            runCatching {
                startActivity(Intent(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS))
            }
        }
        contentContainer.addView(privacyBlock)
    }

    private fun renderAppsAndHistoryTab() {
        val cfg = SpotPrefs.load(this)
        val history = SpotHistoryStore.load(this)

        val histHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(14), dp(8), dp(8))
        }
        histHeader.addView(TextView(this).apply {
            text = "최근 알림 기록 (${history.size}/20)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (history.isNotEmpty()) {
            histHeader.addView(TextView(this).apply {
                text = "비우기"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(statusWarn)
                setPadding(dp(8), dp(4), dp(4), dp(4))
                setOnClickListener {
                    SpotHistoryStore.clear(this@MainActivity)
                    renderTabs()
                }
            })
        }
        contentContainer.addView(histHeader)

        val histBlock = createFocusBlock()
        if (history.isEmpty()) {
            histBlock.addView(TextView(this).apply {
                text = "닫거나 열어본 알림이 최대 20건까지 기기에 저장됩니다. 민감한 알림은 기록되지 않습니다."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setLineSpacing(dp(4).toFloat(), 1f)
                setTextColor(textSecondary)
                setPadding(dp(20), dp(18), dp(20), dp(18))
            })
        } else {
            history.forEachIndexed { idx, entry ->
                if (idx > 0) addDivider(histBlock)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(18), dp(14), dp(18), dp(14))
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
                    layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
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
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(textPrimary)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                if (entry.text.isNotBlank()) {
                    col.addView(TextView(this).apply {
                        text = entry.text
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        setTextColor(textSecondary)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, dp(2), 0, 0)
                    })
                }
                col.addView(TextView(this).apply {
                    text = "${entry.appName}, ${entry.timeLabel} (${entry.reason})"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setTextColor(textTertiary)
                    setPadding(0, dp(3), 0, 0)
                })
                row.addView(dot)
                row.addView(col)
                histBlock.addView(row)
            }
        }
        contentContainer.addView(histBlock)

        val appsHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(22), dp(8), dp(8))
        }
        appsHeader.addView(TextView(this).apply {
            text = if (cfg.excludedPackages.isEmpty()) "앱별 알림 설정" else "앱별 알림 설정 (제외 ${cfg.excludedPackages.size}개)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (cfg.excludedPackages.isNotEmpty()) {
            appsHeader.addView(TextView(this).apply {
                text = "모두 켜기"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(accentBlue)
                setPadding(dp(8), dp(4), dp(4), dp(4))
                setOnClickListener {
                    SpotPrefs.clearExcludedPackages(this@MainActivity)
                    renderTabs()
                }
            })
        }
        contentContainer.addView(appsHeader)

        val searchBox = EditText(this).apply {
            hint = "앱 검색"
            setHintTextColor(textTertiary)
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setText(appSearchQuery)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = tonalShape(surfaceBlockHex, 8)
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

        val listBlock = createFocusBlock()
        appListContainer = listBlock
        contentContainer.addView(listBlock)

        if (cachedApps != null) {
            populateAppFilterRows()
        } else {
            listBlock.addView(TextView(this).apply {
                text = "앱 목록 불러오는 중..."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTextColor(textSecondary)
                setPadding(dp(20), dp(18), dp(20), dp(18))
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
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTextColor(textSecondary)
                setPadding(dp(20), dp(18), dp(20), dp(18))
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
                setPadding(dp(20), 0, dp(20), dp(14))
            }
            swatchRow.addView(TextView(this).apply {
                text = "강조색"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(textTertiary)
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
                    contentDescription = hex ?: "기본"
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(5).toFloat()
                        setColor(if (hex == null) Color.parseColor(surfaceNestedHex) else Color.parseColor(hex))
                        when {
                            isSelected -> setStroke(dp(2), Color.WHITE)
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

        addSectionTitle("권한 상태")
        val statusBlock = createFocusBlock()
        addStatusRow(statusBlock, "알림 접근", if (notifGranted) "허용됨" else "필요", notifGranted)
        addDivider(statusBlock)
        addStatusRow(statusBlock, "접근성 오버레이", if (accessGranted) "실행 중" else "꺼짐", accessGranted)
        contentContainer.addView(statusBlock)

        addSectionTitle("권한 및 배터리")
        val permBlock = createFocusBlock()
        addActionRow(permBlock, "알림 접근 권한", "모든 앱 알림 수신에 필요") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        addDivider(permBlock)
        addActionRow(permBlock, "접근성 오버레이", "펀치홀 위 팝업 표시에 필요") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        addDivider(permBlock)
        addActionRow(permBlock, "배터리 제한 없음", "백그라운드 종료 방지") {
            runCatching {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        contentContainer.addView(permBlock)

        addSectionTitle("백업 및 복원")
        val backupBlock = createFocusBlock()
        addActionRow(backupBlock, "설정 내보내기", "현재 설정을 JSON 파일로 저장") {
            runCatching {
                createBackupLauncher.launch("spotopen-s23-backup.json")
            }
        }
        addDivider(backupBlock)
        addActionRow(backupBlock, "설정 가져오기", "저장한 파일에서 설정 복원") {
            runCatching {
                openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        }
        contentContainer.addView(backupBlock)

        addSectionTitle("기타 안내")
        val noteBlock = createFocusBlock()
        noteBlock.addView(TextView(this).apply {
            text = "상단 빠른 설정창 편집(+)에서 SpotOpen, Spot 절약 타일을 추가해 바로 제어할 수 있습니다."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(textSecondary)
            setPadding(dp(20), dp(16), dp(20), dp(12))
        })
        addDivider(noteBlock)
        noteBlock.addView(TextView(this).apply {
            text = "네트워크 권한을 사용하지 않으며 알림 데이터는 기기 외부로 전송되지 않습니다."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(textSecondary)
            setPadding(dp(20), dp(12), dp(20), dp(16))
        })
        contentContainer.addView(noteBlock)
    }

    private fun createBottomTab(title: String, kind: NavKind, onClick: () -> Unit): BottomTabViews {
        val icon = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(21), dp(21))
        }
        val label = TextView(this).apply {
            text = title
            gravity = Gravity.CENTER
            maxLines = 1
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(3), 0, 0)
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(6), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(icon)
            addView(label)
            setOnClickListener { onClick() }
        }
        return BottomTabViews(box, icon, label, kind)
    }

    private fun styleBottomTab(tab: BottomTabViews, active: Boolean) {
        val color = if (active) textPrimary else textTertiary
        tab.icon.setImageDrawable(NavIconDrawable(tab.kind, if (active) accentBlue else textTertiary))
        tab.label.setTextColor(color)
        tab.label.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun addSectionTitle(text: String) {
        contentContainer.addView(TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textSecondary)
            setPadding(dp(8), dp(20), dp(8), dp(8))
        })
    }

    private fun createFocusBlock(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = tonalShape(surfaceBlockHex, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
    }

    private fun addDivider(parent: LinearLayout) {
        parent.addView(View(this).apply {
            setBackgroundColor(Color.parseColor(rowDividerHex))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1),
            ).apply {
                marginStart = dp(18)
                marginEnd = dp(18)
            }
        })
    }

    private fun addStatusRow(parent: LinearLayout, label: String, statusText: String, ok: Boolean) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(15), dp(18), dp(15))
        }
        row.addView(TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT
            setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(this).apply {
            text = statusText
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (ok) statusOk else statusWarn)
        })
        parent.addView(row)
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
            setPadding(dp(18), dp(14), dp(16), dp(14))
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
            typeface = Typeface.DEFAULT
            setTextColor(textPrimary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT
            setTextColor(textSecondary)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
        })

        val sw = createStyledSwitch(initial, onToggle)
        row.setOnClickListener { sw.toggle() }

        row.addView(textCol)
        row.addView(sw)
        parent.addView(row)
    }

    private fun createStyledSwitch(initial: Boolean, onToggle: (Boolean) -> Unit): Switch {
        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(-android.R.attr.state_checked),
        )
        return Switch(this).apply {
            isChecked = initial
            thumbTintList = ColorStateList(states, intArrayOf(Color.WHITE, Color.WHITE))
            trackTintList = ColorStateList(states, intArrayOf(accentBlue, Color.parseColor("#424249")))
            setOnCheckedChangeListener { _, checked -> onToggle(checked) }
        }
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
            setPadding(dp(18), dp(14), dp(18), dp(15))
        }
        box.addView(TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT
            setTextColor(textPrimary)
            setPadding(0, 0, 0, dp(10))
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val textSp = if (options.size >= 5) 11.5f else 12.5f
        options.forEachIndexed { idx, (value, title) ->
            val active = value == selectedValue
            val chip = TextView(this).apply {
                text = title
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (active) activeChipText else textSecondary)
                setPadding(dp(4), dp(9), dp(4), dp(9))
                background = tonalShape(if (active) activeChipBgHex else surfaceNestedHex, 6)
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

    private fun addActionRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        onClick: () -> Unit,
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(15), dp(18), dp(15))
            setOnClickListener { onClick() }
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT
            setTextColor(textPrimary)
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT
            setTextColor(textSecondary)
            setPadding(0, dp(2), 0, 0)
        })
        val chevron = TextView(this).apply {
            text = "›"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.DEFAULT
            setTextColor(textTertiary)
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
        zeroLabel: String? = null,
        onChange: (Int) -> Unit,
    ) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8))
        }
        val caption = TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT
            setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val formatVal: (Int) -> String = { real ->
            if (zeroLabel != null && real == 0) zeroLabel else "$real$unit"
        }
        val valueText = TextView(this).apply {
            text = formatVal(initialProgress + offset)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(accentBlue)
        }
        topRow.addView(caption)
        topRow.addView(valueText)

        val bar = SeekBar(this).apply {
            max = maxVal
            progress = initialProgress.coerceIn(0, maxVal)
            progressTintList = ColorStateList.valueOf(accentBlue)
            thumbTintList = ColorStateList.valueOf(accentBlue)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#323238"))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val real = progress + offset
                    valueText.text = formatVal(real)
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

    /** 테두리 선 없는 순수 톤 블록 배경 (One UI Focus Block) */
    private fun tonalShape(fillHex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.parseColor(fillHex))
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    /** 하단 네비게이션용 심플 선형 아이콘 */
    private class NavIconDrawable(
        private val kind: NavKind,
        color: Int,
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        private val rect = RectF()
        private val path = Path()

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            paint.strokeWidth = w * 0.085f
            when (kind) {
                NavKind.SETTINGS -> {
                    rect.set(w * 0.16f, h * 0.25f, w * 0.84f, h * 0.75f)
                    canvas.drawRoundRect(rect, h * 0.25f, h * 0.25f, paint)
                    canvas.drawCircle(w * 0.63f, h * 0.50f, w * 0.11f, paint)
                }
                NavKind.LAB -> {
                    path.reset()
                    path.moveTo(w * 0.36f, h * 0.20f)
                    path.lineTo(w * 0.64f, h * 0.20f)
                    path.moveTo(w * 0.42f, h * 0.20f)
                    path.lineTo(w * 0.42f, h * 0.42f)
                    path.lineTo(w * 0.22f, h * 0.78f)
                    path.lineTo(w * 0.78f, h * 0.78f)
                    path.lineTo(w * 0.58f, h * 0.42f)
                    path.lineTo(w * 0.58f, h * 0.20f)
                    canvas.drawPath(path, paint)
                }
                NavKind.APPS -> {
                    val r = w * 0.07f
                    rect.set(w * 0.18f, h * 0.18f, w * 0.44f, h * 0.44f)
                    canvas.drawRoundRect(rect, r, r, paint)
                    rect.set(w * 0.56f, h * 0.18f, w * 0.82f, h * 0.44f)
                    canvas.drawRoundRect(rect, r, r, paint)
                    rect.set(w * 0.18f, h * 0.56f, w * 0.44f, h * 0.82f)
                    canvas.drawRoundRect(rect, r, r, paint)
                    rect.set(w * 0.56f, h * 0.56f, w * 0.82f, h * 0.82f)
                    canvas.drawRoundRect(rect, r, r, paint)
                }
                NavKind.INFO -> {
                    canvas.drawCircle(w * 0.50f, h * 0.50f, w * 0.34f, paint)
                    canvas.drawLine(w * 0.50f, h * 0.44f, w * 0.50f, h * 0.67f, paint)
                    canvas.drawPoint(w * 0.50f, h * 0.32f, paint)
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

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
