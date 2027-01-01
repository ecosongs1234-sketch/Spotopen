package com.spotopen.s23

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.spotopen.s23.data.ShizukuGrantHelper
import com.spotopen.s23.data.SpotHistoryStore
import com.spotopen.s23.data.SpotPrefs
import com.spotopen.s23.data.SpotStrings
import com.spotopen.s23.data.SystemHeadsUpHelper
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

    private data class SetupStatus(
        val notifGranted: Boolean,
        val accessGranted: Boolean,
        val batteryUnrestricted: Boolean,
    ) {
        val hasMissingRequired: Boolean get() = !notifGranted || !accessGranted
        val hasAnyMissing: Boolean get() = !notifGranted || !accessGranted || !batteryUnrestricted
    }

    private var currentTab = "settings" // "settings" | "lab" | "apps" | "info"
    private lateinit var scrollView: ScrollView
    private lateinit var contentContainer: LinearLayout
    private lateinit var headerBadge: TextView
    private lateinit var tabSettings: BottomTabViews
    private lateinit var tabLab: BottomTabViews
    private lateinit var tabApps: BottomTabViews
    private lateinit var tabInfo: BottomTabViews

    private lateinit var guideOverlay: FrameLayout
    private lateinit var guideStepLabel: TextView
    private lateinit var guideLangBtn: TextView
    private lateinit var guideSkipBtn: TextView
    private lateinit var guideProgressBars: List<View>
    private lateinit var guideScrollView: ScrollView
    private lateinit var guideBodyContainer: LinearLayout
    private lateinit var guideBackBtn: TextView
    private lateinit var guideNextBtn: TextView
    private var guideStep = 0
    private var headsUpGuideExpanded: Boolean? = null

    private val guideBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (guideStep > 0) {
                guideStep -= 1
                renderGuideStep()
            } else {
                finishGuide()
            }
        }
    }

    private lateinit var videoOverlay: FrameLayout
    private lateinit var videoTitleText: TextView
    private lateinit var videoCloseBtn: TextView
    private lateinit var videoSummaryText: TextView
    private lateinit var guideVideoView: VideoView
    private var guideMediaPlayer: MediaPlayer? = null
    private var guidePausedByUser = false
    private lateinit var videoPausedChip: TextView
    private lateinit var videoSeekBar: SeekBar
    private lateinit var videoTimeText: TextView
    private lateinit var videoSpeedLabel: TextView
    private val videoSpeedOptions = listOf(75 to "0.75x", 100 to "1.0x", 125 to "1.25x", 150 to "1.5x", 200 to "2.0x")
    private val videoSpeedChips = mutableMapOf<Int, TextView>()
    private lateinit var videoAppInfoBtn: TextView
    private lateinit var videoAccessBtn: TextView
    private var videoSeeking = false
    private val videoHandler = Handler(Looper.getMainLooper())
    private val videoProgressTask = object : Runnable {
        override fun run() {
            if (::videoOverlay.isInitialized && videoOverlay.visibility == View.VISIBLE) {
                val dur = guideVideoView.duration
                val pos = guideVideoView.currentPosition
                if (dur > 0 && !videoSeeking) {
                    videoSeekBar.max = dur
                    videoSeekBar.progress = pos.coerceIn(0, dur)
                    videoTimeText.text = "${formatMmSs(pos)} / ${formatMmSs(dur)}"
                }
                videoHandler.postDelayed(this, 250L)
            }
        }
    }

    private val videoBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            closeVideoGuide()
        }
    }

    private lateinit var tourOverlay: FrameLayout
    private lateinit var tourCard: LinearLayout
    private lateinit var tourStepLabel: TextView
    private lateinit var tourSkipBtn: TextView
    private lateinit var tourProgressBars: List<View>
    private lateinit var tourTagText: TextView
    private lateinit var tourTitleText: TextView
    private lateinit var tourDescText: TextView
    private lateinit var tourPreviewBtn: TextView
    private lateinit var tourBackBtn: TextView
    private lateinit var tourNextBtn: TextView
    private var tourStep = 0

    private val tourBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (tourStep > 0) {
                tourStep -= 1
                renderTourStep()
            } else {
                finishFeatureTour()
            }
        }
    }

    private var cachedApps: List<AppEntry>? = null
    private var appSearchQuery: String = ""
    private var appListContainer: LinearLayout? = null
    private var appsLoading = false

    private fun tr(ko: String, en: String): String = SpotStrings.t(this, ko, en)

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
                if (ok) tr("설정을 저장했습니다", "Settings exported") else tr("파일 저장에 실패했습니다", "Failed to save file"),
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
                Toast.makeText(this, tr("설정을 복원했습니다", "Settings imported"), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, tr("올바른 백업 파일이 아닙니다", "Invalid backup file"), Toast.LENGTH_SHORT).show()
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

        val rootFrame = FrameLayout(this).apply {
            setBackgroundColor(bgBlack)
        }

        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgBlack)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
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
            text = tr("미설정 항목", "Setup needed")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(statusWarn)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = tonalShape("#291618", 6)
            visibility = View.GONE
            setOnClickListener {
                currentTab = "settings"
                renderTabs(scrollTop = true)
            }
        }

        header.addView(logo)
        header.addView(titleText)
        header.addView(headerBadge)
        mainLayout.addView(header)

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
        mainLayout.addView(scrollView)

        // ---- 하단 네비게이션 바 ----
        mainLayout.addView(View(this).apply {
            setBackgroundColor(navDividerColor)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        })

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(navBarBg)
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }

        tabSettings = createBottomTab(tr("설정", "Settings"), NavKind.SETTINGS) {
            currentTab = "settings"
            renderTabs(scrollTop = true)
        }
        tabLab = createBottomTab(tr("실험실", "Lab"), NavKind.LAB) {
            currentTab = "lab"
            renderTabs(scrollTop = true)
        }
        tabApps = createBottomTab(tr("앱 및 기록", "Apps & Log"), NavKind.APPS) {
            currentTab = "apps"
            renderTabs(scrollTop = true)
        }
        tabInfo = createBottomTab(tr("정보", "Info"), NavKind.INFO) {
            currentTab = "info"
            renderTabs(scrollTop = true)
        }

        bottomBar.addView(tabSettings.container)
        bottomBar.addView(tabLab.container)
        bottomBar.addView(tabApps.container)
        bottomBar.addView(tabInfo.container)
        mainLayout.addView(bottomBar)

        rootFrame.addView(mainLayout)

        guideOverlay = buildGuideOverlay()
        rootFrame.addView(guideOverlay)

        tourOverlay = buildTourOverlay()
        rootFrame.addView(tourOverlay)

        videoOverlay = buildVideoOverlay()
        rootFrame.addView(videoOverlay)

        ViewCompat.setOnApplyWindowInsetsListener(rootFrame) { _, windowInsets ->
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
            guideOverlay.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            tourOverlay.setPadding(bars.left, bars.top, bars.right, 0)
            tourCard.setPadding(dp(18), dp(16), dp(18), bars.bottom + dp(16))
            videoOverlay.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            windowInsets
        }

        onBackPressedDispatcher.addCallback(this, guideBackCallback)
        onBackPressedDispatcher.addCallback(this, tourBackCallback)
        onBackPressedDispatcher.addCallback(this, videoBackCallback)
        setContentView(rootFrame)
        ViewCompat.requestApplyInsets(rootFrame)
        renderTabs(scrollTop = true)

        val initCfg = SpotPrefs.load(this)
        if (!initCfg.onboardingCompleted) {
            showGuide(0)
        } else if (!initCfg.featureTourCompleted) {
            showFeatureTour(0)
        }
    }

    override fun onPause() {
        super.onPause()
        DynamicIslandOverlayService.instance?.markSelfAppTransition()
        videoHandler.removeCallbacks(videoProgressTask)
        if (::videoOverlay.isInitialized && videoOverlay.visibility == View.VISIBLE && guideVideoView.isPlaying) {
            guideVideoView.pause()
            videoPausedChip.visibility = View.VISIBLE
        }
    }

    override fun onResume() {
        super.onResume()
        DynamicIslandOverlayService.instance?.markSelfAppTransition()
        renderTabs(scrollTop = false)
        if (::guideOverlay.isInitialized && guideOverlay.visibility == View.VISIBLE && guideStep == 2) {
            renderGuideStep(scrollTop = false)
        }
        if (::videoOverlay.isInitialized && videoOverlay.visibility == View.VISIBLE && !guidePausedByUser) {
            videoPausedChip.visibility = View.GONE
            guideVideoView.start()
            applyVideoPlaybackSpeed(SpotPrefs.load(this).videoSpeedPct)
            videoHandler.removeCallbacks(videoProgressTask)
            videoHandler.post(videoProgressTask)
        }
    }

    override fun onDestroy() {
        videoHandler.removeCallbacks(videoProgressTask)
        guideMediaPlayer = null
        if (::guideVideoView.isInitialized) {
            runCatching { guideVideoView.stopPlayback() }
        }
        super.onDestroy()
    }

    private fun readSetupStatus(): SetupStatus {
        val notif = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val access = DynamicIslandOverlayService.instance != null
        val pm = getSystemService(POWER_SERVICE) as? PowerManager
        val battery = pm?.isIgnoringBatteryOptimizations(packageName) == true
        return SetupStatus(notif, access, battery)
    }

    private fun refreshLocalizedChrome() {
        headerBadge.text = tr("미설정 항목", "Setup needed")
        tabSettings.label.text = tr("설정", "Settings")
        tabLab.label.text = tr("실험실", "Lab")
        tabApps.label.text = tr("앱 및 기록", "Apps & Log")
        tabInfo.label.text = tr("정보", "Info")
        if (::guideSkipBtn.isInitialized) {
            guideSkipBtn.text = tr("건너뛰기", "Skip")
            guideBackBtn.text = tr("이전", "Back")
            guideLangBtn.text = if (SpotStrings.isKo(this)) "KO / EN" else "EN / KO"
        }
        if (::videoTitleText.isInitialized) {
            videoTitleText.text = tr("접근성 설정 동영상 가이드", "Accessibility Setup Video Guide")
            videoCloseBtn.text = tr("닫기", "Close")
            videoSummaryText.text = tr(
                "1. 거부 팝업이 뜨면 아래 [앱 정보 열기] 누르기\n2. 우측 상단 점 3개(⋮) > 제한된 설정 허용\n3. [접근성 열기] > 설치된 앱 > SpotOpen 켜기",
                "1. If restricted, tap [App Info] below\n2. Tap top-right menu (⋮) > Allow restricted settings\n3. Open [Accessibility] > Installed apps > Enable SpotOpen",
            )
            videoPausedChip.text = tr("일시정지 · 탭하여 재생", "Paused · Tap to play")
            videoSpeedLabel.text = tr("배속", "Speed")
            videoAppInfoBtn.text = tr("앱 정보 열기", "App Info")
            videoAccessBtn.text = tr("접근성 열기", "Accessibility")
        }
        if (::tourSkipBtn.isInitialized) {
            tourSkipBtn.text = tr("건너뛰기", "Skip")
            tourBackBtn.text = tr("이전", "Back")
        }
    }

    private fun renderTabs(scrollTop: Boolean = false) {
        val setup = readSetupStatus()
        refreshLocalizedChrome()
        headerBadge.visibility = if (setup.hasMissingRequired) View.VISIBLE else View.GONE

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
            text = if (cfg.enabled) tr("사용 중", "Active") else tr("사용 안 함", "Disabled")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val masterSwitch = createStyledSwitch(cfg.enabled) { checked ->
            SpotPrefs.saveBoolean(this, "enabled", checked)
            SystemHeadsUpHelper.syncWithServiceActive(this)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
            renderTabs()
        }
        masterBlock.setOnClickListener { masterSwitch.toggle() }
        masterBlock.addView(masterLabel)
        masterBlock.addView(masterSwitch)
        contentContainer.addView(masterBlock)

        // 미설정 항목 안내
        val setup = readSetupStatus()
        if (setup.hasAnyMissing) {
            addSectionTitle(if (setup.hasMissingRequired) tr("아직 설정이 필요해요", "Setup required") else tr("권장 설정", "Recommended"))
            val setupBlock = createFocusBlock(if (setup.hasMissingRequired) "#1E1617" else surfaceBlockHex)
            var addedRows = 0
            if (!setup.notifGranted) {
                addMissingSetupRow(
                    setupBlock,
                    tr("알림 접근 권한", "Notification Access"),
                    tr("모든 앱 알림과 음악 정보를 받으려면 허용이 필요합니다", "Required to receive notifications and media info"),
                    isRequired = true,
                ) {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                addedRows++
            }
            if (!setup.accessGranted) {
                if (addedRows > 0) addDivider(setupBlock)
                addMissingSetupRow(
                    setupBlock,
                    tr("접근성 오버레이", "Accessibility Overlay"),
                    tr("설치된 앱에서 SpotOpen을 켜야 펀치홀 위에 팝업이 뜹니다", "Turn on SpotOpen in Installed apps to show the overlay"),
                    isRequired = true,
                ) {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                addDivider(setupBlock)
                addActionRow(
                    setupBlock,
                    tr("접근성이 거부되나요? 동영상 가이드", "Restricted? Watch Video Guide"),
                    tr("제한된 설정 허용 및 접근성 켜는 방법 보기", "See how to allow restricted settings and enable service"),
                ) {
                    openVideoGuide()
                }
                addedRows++
            }
            if (!setup.batteryUnrestricted) {
                if (addedRows > 0) addDivider(setupBlock)
                addMissingSetupRow(
                    setupBlock,
                    tr("배터리 제한 없음", "Unrestricted Battery"),
                    tr("백그라운드에서 끊기지 않도록 배터리 사용량을 제한 없음으로 설정하세요", "Set battery usage to Unrestricted to stay active"),
                    isRequired = false,
                ) {
                    runCatching {
                        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
            }
            contentContainer.addView(setupBlock)
        }

        // 미리보기 (단색 사각 버튼 가로 스크롤)
        addSectionTitle(tr("미리보기", "Preview"))
        val previewBlock = createFocusBlock()
        val previewScroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val previewRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val previewItems = listOf(
            tr("메시지", "Message") to "message",
            tr("음악", "Music") to "music",
            tr("타이머", "Timer") to "timer",
            tr("통화", "Call") to "call",
            tr("녹음", "Record") to "recording",
            tr("손전등", "Torch") to "flashlight",
            tr("배달", "Delivery") to "delivery",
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

        // 언어 설정
        addSectionTitle(tr("언어", "Language"))
        val langBlock = createFocusBlock()
        val langOptions = listOf(
            "auto" to tr("시스템", "System"),
            "ko" to "한국어",
            "en" to "English",
        )
        addChoiceRow(langBlock, tr("표시 언어", "App Language"), langOptions, cfg.appLanguage) { picked ->
            SpotPrefs.saveString(this, "app_language", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        contentContainer.addView(langBlock)

        // 기본 동작
        addSectionTitle(tr("동작", "Behavior"))
        val mainBlock = createFocusBlock()
        addToggleRow(
            mainBlock,
            tr("인라인 빠른 답장", "Inline Quick Reply"),
            tr("확장 카드 안에서 바로 답장 전송", "Send replies directly inside the expanded card"),
            cfg.inlineReplyEnabled,
        ) { v ->
            SpotPrefs.saveBoolean(this, "inline_reply_enabled", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(mainBlock)
        addToggleRow(
            mainBlock,
            tr("두 개의 팝업 허용", "Dual Popups"),
            tr("여러 알림이 있을 때 옆에 보조 아이콘 표시", "Show a secondary bubble beside the notch"),
            cfg.allowTwoPopups,
        ) { v ->
            SpotPrefs.saveBoolean(this, "allow_two_popups", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        addDivider(mainBlock)
        addToggleRow(
            mainBlock,
            tr("메시지 알림 자동 확장", "Auto-Expand Messages"),
            tr("메시지 도착 시 바로 펼쳐서 보기", "Expand incoming messages automatically"),
            cfg.autoExpandMessages,
        ) { v ->
            SpotPrefs.saveBoolean(this, "auto_expand_messages", v)
        }
        addDivider(mainBlock)
        addSliderRow(
            mainBlock,
            tr("확장 알림 자동 축소 시간", "Auto-Collapse Delay"),
            cfg.labAutoCollapseSec,
            30,
            unit = tr("초", "s"),
            zeroLabel = tr("사용 안 함 (수동)", "Off (Manual)"),
        ) { v ->
            SpotPrefs.saveInt(this, "lab_auto_collapse_sec", v)
            DynamicIslandOverlayService.instance?.applyAutoCollapseSetting()
        }
        addDivider(mainBlock)
        addToggleRow(
            mainBlock,
            tr("항상 펀치홀 표시", "Always Show Cutout"),
            tr("알림이 없을 때도 상단 알약을 유지", "Keep the cutout pill visible when idle"),
            cfg.alwaysShowCutout,
        ) { v ->
            SpotPrefs.saveBoolean(this, "always_show_cutout", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        addDivider(mainBlock)
        addSamsungHeadsUpControlRow(mainBlock, cfg.suppressSystemHeadsUp)
        addDivider(mainBlock)
        addInlineHeadsUpGuideBlock(mainBlock)
        contentContainer.addView(mainBlock)

        // 실시간 표시
        addSectionTitle(tr("실시간 표시", "Live Activities"))
        val liveBlock = createFocusBlock()
        addToggleRow(
            liveBlock,
            tr("통화 경과 시간", "Call Elapsed Timer"),
            tr("통화 중 경과 시간 표시", "Show live duration during phone calls"),
            cfg.showLiveCallTimer,
        ) { v ->
            SpotPrefs.saveBoolean(this, "show_live_call_timer", v)
        }
        addDivider(liveBlock)
        addToggleRow(
            liveBlock,
            tr("음성 녹음", "Voice Recording"),
            tr("녹음 중 상태 점과 경과 시간 표시", "Show indicator and elapsed time while recording"),
            cfg.showLiveRecording,
        ) { v ->
            SpotPrefs.saveBoolean(this, "show_live_recording", v)
        }
        addDivider(liveBlock)
        addToggleRow(
            liveBlock,
            tr("손전등 켜짐", "Flashlight Active"),
            tr("플래시 켜짐 시 탭해서 바로 끄기", "Show flashlight status with quick turn-off"),
            cfg.showLiveFlashlight,
        ) { v ->
            SpotPrefs.saveBoolean(this, "show_live_flashlight", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(liveBlock)
        addToggleRow(
            liveBlock,
            tr("모바일 핫스팟", "Mobile Hotspot"),
            tr("핫스팟 켜짐 상태 표시", "Show indicator when mobile hotspot is on"),
            cfg.showLiveHotspot,
        ) { v ->
            SpotPrefs.saveBoolean(this, "show_live_hotspot", v)
        }
        contentContainer.addView(liveBlock)

        // 제스처 및 빈 노치 숏컷
        addSectionTitle(tr("제스처", "Gestures"))
        val gestureBlock = createFocusBlock()
        val gestureOptions = listOf(
            "dismiss" to tr("닫기", "Dismiss"),
            "collapse" to tr("접기", "Collapse"),
            "open" to tr("열기", "Open"),
            "mute_1h" to tr("1시간숨김", "Mute 1h"),
        )
        addChoiceRow(gestureBlock, tr("좌우 스와이프", "Horizontal Swipe"), gestureOptions, cfg.swipeAction) { picked ->
            SpotPrefs.saveString(this, "swipe_action", picked)
            renderTabs()
        }
        addDivider(gestureBlock)
        addChoiceRow(gestureBlock, tr("길게 누르기 (축소 상태)", "Long Press (Collapsed)"), gestureOptions, cfg.longPressAction) { picked ->
            SpotPrefs.saveString(this, "long_press_action", picked)
            renderTabs()
        }
        contentContainer.addView(gestureBlock)

        addSectionTitle(tr("빈 노치 숏컷", "Idle Notch Shortcuts"))
        val idleBlock = createFocusBlock()
        val idleOptions = listOf(
            "none" to tr("없음", "None"),
            "recent_missed" to tr("놓친 알림", "Missed"),
            "torch" to tr("손전등", "Torch"),
            "sound_toggle" to tr("진동전환", "Sound"),
            "camera" to tr("카메라", "Camera"),
            "preview" to tr("테스트", "Test"),
        )
        addChoiceRow(idleBlock, tr("더블탭", "Double Tap"), idleOptions, cfg.idleDoubleTapAction) { picked ->
            SpotPrefs.saveString(this, "idle_double_tap_action", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(idleBlock)
        addChoiceRow(idleBlock, tr("길게 누르기", "Long Press"), idleOptions, cfg.idleLongPressAction) { picked ->
            SpotPrefs.saveString(this, "idle_long_press_action", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(idleBlock)
        addChoiceRow(idleBlock, tr("아래로 스와이프", "Swipe Down"), idleOptions, cfg.idleSwipeDownAction) { picked ->
            SpotPrefs.saveString(this, "idle_swipe_down_action", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        contentContainer.addView(idleBlock)

        // 진동 · 보안 · 진행률
        addSectionTitle(tr("진동 및 잠금화면", "Haptics & Lockscreen"))
        val feedbackBlock = createFocusBlock()
        addToggleRow(
            feedbackBlock,
            tr("햅틱 피드백", "Haptic Feedback"),
            tr("확장, 스와이프, 숏컷 작동 시 짧은 진동", "Tactile vibration on expand, swipe, and shortcuts"),
            cfg.hapticEnabled,
        ) { v ->
            SpotPrefs.saveBoolean(this, "haptic_enabled", v)
        }
        addDivider(feedbackBlock)
        val hapticOptions = listOf(
            "light" to tr("약", "Light"),
            "medium" to tr("중", "Medium"),
            "strong" to tr("강", "Strong"),
        )
        addChoiceRow(feedbackBlock, tr("진동 강도", "Vibration Strength"), hapticOptions, cfg.hapticStrength) { picked ->
            SpotPrefs.saveString(this, "haptic_strength", picked)
            renderTabs()
        }
        addDivider(feedbackBlock)
        val lockOptions = listOf(
            "normal" to tr("일반", "Normal"),
            "icon_only" to tr("아이콘만", "Icon only"),
            "hide" to tr("숨김", "Hide"),
        )
        addChoiceRow(feedbackBlock, tr("잠금화면 표시 방식", "Lockscreen Visibility"), lockOptions, cfg.lockscreenMode) { picked ->
            SpotPrefs.saveString(this, "lockscreen_mode", picked)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(feedbackBlock)
        addToggleRow(
            feedbackBlock,
            tr("내비·배달 진행률", "Navigation & Delivery Progress"),
            tr("길안내 및 배달 알림에 진행 막대와 퍼센트 표시", "Show progress bar and percentage in the pill"),
            cfg.showProgressSummary,
        ) { v ->
            SpotPrefs.saveBoolean(this, "show_progress_summary", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(feedbackBlock)

        // 배터리 절약 및 시간대 자동 전환
        addSectionTitle(tr("배터리 절약", "Battery Saver"))
        val saverBlock = createFocusBlock()
        addToggleRow(
            saverBlock,
            tr("전체 배터리 절약 모드", "Master Battery Saver"),
            tr("애니메이션, 이퀄라이저, 손전등 감지, 대기 표시를 중지", "Pause animations, equalizer, torch watcher, and idle pill"),
            cfg.overallBatterySaver,
        ) { v ->
            SpotPrefs.saveBoolean(this, "overall_battery_saver", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(saverBlock)
        addToggleRow(
            saverBlock,
            tr("갤럭시 절전 모드 연동", "Follow System Power Saving"),
            tr("시스템 절전 모드가 켜지면 자동으로 절약 모드 적용", "Enable battery saver when system power saving turns on"),
            cfg.followSystemPowerSave,
        ) { v ->
            SpotPrefs.saveBoolean(this, "follow_system_power_save", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(saverBlock)

        addSectionTitle(tr("시간대 자동 전환", "Scheduled Quiet Hours"))
        val inSchedule = SpotPrefs.isInQuietSchedule(cfg)
        val scheduleBlock = createFocusBlock()
        addToggleRow(
            scheduleBlock,
            tr("예약 시간 사용", "Enable Schedule"),
            if (inSchedule) {
                tr("${cfg.scheduleStartHour}시 ~ ${cfg.scheduleEndHour}시 적용 중", "Active now (${cfg.scheduleStartHour}:00 - ${cfg.scheduleEndHour}:00)")
            } else {
                tr("${cfg.scheduleStartHour}시 ~ ${cfg.scheduleEndHour}시", "${cfg.scheduleStartHour}:00 - ${cfg.scheduleEndHour}:00")
            },
            cfg.scheduleEnabled,
        ) { v ->
            SpotPrefs.saveBoolean(this, "schedule_enabled", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
            renderTabs()
        }
        addDivider(scheduleBlock)
        addSliderRow(scheduleBlock, tr("시작 시각", "Start Hour"), cfg.scheduleStartHour, 23, unit = tr("시", ":00")) { v ->
            SpotPrefs.saveInt(this, "schedule_start_hour", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(scheduleBlock)
        addSliderRow(scheduleBlock, tr("종료 시각", "End Hour"), cfg.scheduleEndHour, 23, unit = tr("시", ":00")) { v ->
            SpotPrefs.saveInt(this, "schedule_end_hour", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(scheduleBlock)
        addToggleRow(
            scheduleBlock,
            tr("시간대 내 배터리 절약", "Battery Saver During Schedule"),
            tr("예약 시간 동안 애니메이션과 대기 표시 중지", "Pause animations and idle cutout during quiet hours"),
            cfg.scheduleAutoSaver,
        ) { v ->
            SpotPrefs.saveBoolean(this, "schedule_auto_saver", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(scheduleBlock)
        addToggleRow(
            scheduleBlock,
            tr("우선 알림만 허용", "Priority Alerts Only"),
            tr("통화, 타이머, 음악, VIP 알림만 표시", "Show only calls, timers, music, and VIP notifications"),
            cfg.schedulePriorityOnly,
        ) { v ->
            SpotPrefs.saveBoolean(this, "schedule_priority_only", v)
        }
        contentContainer.addView(scheduleBlock)

        // VIP 키워드
        addSectionTitle(tr("VIP 키워드", "VIP Keywords"))
        val vipBlock = createFocusBlock()
        val vipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(12))
        }
        val vipInput = EditText(this).apply {
            hint = tr("가족,엄마,아빠,배달,도착,입금", "family,mom,dad,delivery,urgent")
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
            text = tr("저장", "Save")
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
                Toast.makeText(this@MainActivity, tr("저장했습니다", "Saved"), Toast.LENGTH_SHORT).show()
            }
        }
        vipRow.addView(vipInput)
        vipRow.addView(vipSaveBtn)
        vipBlock.addView(vipRow)
        vipBlock.addView(TextView(this).apply {
            text = tr(
                "쉼표로 구분한 단어가 포함된 알림은 도배 방지와 예약 모드를 통과합니다.",
                "Comma-separated keywords bypass spam cooldown and quiet schedule.",
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(textSecondary)
            setPadding(dp(20), 0, dp(20), dp(14))
        })
        addDivider(vipBlock)
        addToggleRow(
            vipBlock,
            tr("VIP 알림 자동 확장", "Auto-Expand VIP Alerts"),
            tr("키워드 포함 알림을 도착 즉시 펼쳐서 표시", "Expand matching VIP notifications immediately"),
            cfg.vipAutoExpand,
        ) { v ->
            SpotPrefs.saveBoolean(this, "vip_auto_expand", v)
        }
        contentContainer.addView(vipBlock)

        // 모양
        addSectionTitle(tr("모양", "Appearance"))
        val styleBlock = createFocusBlock()
        addToggleRow(
            styleBlock,
            tr("노치 형태로 표시", "Notch Style"),
            tr("상단 베젤과 이어지는 노치 스타일 사용", "Connect seamlessly to the top display bezel"),
            cfg.notchStyle,
        ) { v ->
            SpotPrefs.saveBoolean(this, "notch_style", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
            renderTabs()
        }
        addDivider(styleBlock)
        addToggleRow(
            styleBlock,
            tr("음악 비주얼라이저", "Music Equalizer"),
            tr("재생 중 우측 4단 이퀄라이저 막대 표시", "Show 4-bar animated equalizer during playback"),
            cfg.showVisualizer,
        ) { v ->
            SpotPrefs.saveBoolean(this, "show_visualizer", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        addDivider(styleBlock)
        addToggleRow(
            styleBlock,
            tr("PIP 및 음악 이퀄라이저 고정", "Pin PIP & Music Equalizer"),
            tr("영상 PIP나 음악 재생 중 다른 앱에서도 이퀄라이저 유지", "Keep the equalizer pinned while switching apps during audio/PIP"),
            cfg.pinActiveAudioEq,
        ) { v ->
            SpotPrefs.saveBoolean(this, "pin_active_audio_eq", v)
            SpotNotificationListener.instance?.syncActivePlaybackNow()
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
        }
        addDivider(styleBlock)
        addToggleRow(
            styleBlock,
            tr("민감한 알림 숨김", "Hide Sensitive Content"),
            tr("인증번호 등 보안 문자 내용 가리기", "Mask OTP verification codes and sensitive messages"),
            cfg.hideSensitiveContent,
        ) { v ->
            SpotPrefs.saveBoolean(this, "hide_sensitive_content", v)
        }
        contentContainer.addView(styleBlock)

        // 위치 및 크기
        addSectionTitle(tr("위치 및 크기", "Position & Size"))
        val posBlock = createFocusBlock()
        addSliderRow(posBlock, tr("가로 위치", "Horizontal Offset"), cfg.offsetXDp + 40, 80, offset = -40, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "offset_x_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posBlock)
        addSliderRow(
            posBlock,
            if (cfg.notchStyle) tr("세로 위치 (노치 내부)", "Vertical Offset (Notch)") else tr("세로 위치", "Vertical Offset"),
            cfg.offsetYDp,
            40,
            unit = "dp",
        ) { v ->
            SpotPrefs.saveInt(this, "offset_y_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posBlock)
        addSliderRow(posBlock, tr("가로 크기", "Width Adjust"), cfg.widthDeltaDp + 60, 120, offset = -60, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "width_delta_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posBlock)
        addSliderRow(posBlock, tr("세로 크기", "Height Adjust"), cfg.heightDeltaDp + 30, 80, offset = -30, unit = "dp") { v ->
            SpotPrefs.saveInt(this, "height_delta_dp", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(posBlock)
        addSliderRow(posBlock, tr("모서리 곡률", "Corner Radius"), cfg.cornerRadiusPct, 100, unit = "%") { v ->
            SpotPrefs.saveInt(this, "corner_radius_pct", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(posBlock)
    }

    private fun renderLabTab() {
        val cfg = SpotPrefs.load(this)

        addSectionTitle(tr("화면 보호 및 터치", "Screen Protection & Touch"))
        val protectBlock = createFocusBlock()
        addToggleRow(
            protectBlock,
            tr("번인 방지 픽셀 이동", "AMOLED Burn-in Shift"),
            tr("주기적으로 오버레이를 1dp씩 이동해 화면 보호", "Periodically shift the pill by 1dp to protect the screen"),
            cfg.labBurnInShift,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_burn_in_shift", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(protectBlock)
        addToggleRow(
            protectBlock,
            tr("가로 전체 화면 자동 숨김", "Auto-Hide in Landscape"),
            tr("영상 시청 및 게임 실행 중 팝업 숨기기", "Hide overlay during fullscreen landscape videos & games"),
            cfg.labAutoHideLandscape,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_auto_hide_landscape", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        addDivider(protectBlock)
        addToggleRow(
            protectBlock,
            tr("대기 중 상단 터치 통과", "Pass Through Idle Touches"),
            tr("알림이 없을 때 상단바 및 뒤로가기 터치 허용", "Allow taps behind the idle cutout when idle"),
            cfg.labPassThroughIdle,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_pass_through_idle", v)
            DynamicIslandOverlayService.instance?.refreshOverlay(false)
        }
        contentContainer.addView(protectBlock)

        addSectionTitle(tr("알림 정리 및 절전", "Cooldown & Power"))
        val smartBlock = createFocusBlock()
        addToggleRow(
            smartBlock,
            tr("배터리 20% 이하 저전력 모드", "Eco Mode Below 20%"),
            tr("배터리 부족 시 이퀄라이저 주사율 낮추기", "Reduce equalizer frame rate on low battery"),
            cfg.labEcoBatterySaver,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_eco_battery_saver", v)
        }
        addDivider(smartBlock)
        addSliderRow(smartBlock, tr("연속 알림 쿨다운", "Spam Cooldown"), cfg.labSpamCooldownSec, 15, unit = tr("초", "s")) { v ->
            SpotPrefs.saveInt(this, "lab_spam_cooldown_sec", v)
        }
        contentContainer.addView(smartBlock)

        addSectionTitle(tr("보안 및 시스템", "Privacy & System"))
        val privacyBlock = createFocusBlock()
        addToggleRow(
            privacyBlock,
            tr("강화 프라이버시 보호", "Strict Privacy Filter"),
            tr("비밀번호, 계좌, 카드번호 포함 알림 내용 가리기", "Mask passwords, bank accounts, and card numbers"),
            cfg.labStrictPrivacy,
        ) { v ->
            SpotPrefs.saveBoolean(this, "lab_strict_privacy", v)
        }
        addDivider(privacyBlock)
        addSamsungHeadsUpControlRow(privacyBlock, cfg.suppressSystemHeadsUp)
        addDivider(privacyBlock)
        addActionRow(
            privacyBlock,
            tr("삼성 알림 설정 열기", "Open System Notification Settings"),
            tr("권한 없이 앱별로 '팝업으로 표시'만 끄거나 팝업 스타일 변경", "Disable 'Show as pop-up' per app or adjust style manually"),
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
            text = tr("최근 알림 기록 (${history.size}/20)", "Recent History (${history.size}/20)")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (history.isNotEmpty()) {
            histHeader.addView(TextView(this).apply {
                text = tr("비우기", "Clear")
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
                text = tr(
                    "닫거나 열어본 알림이 최대 20건까지 기기에 저장됩니다. 민감한 알림은 기록되지 않습니다.",
                    "Up to 20 dismissed or opened alerts are stored locally. Sensitive alerts are skipped.",
                )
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
            text = if (cfg.excludedPackages.isEmpty()) {
                tr("앱별 알림 설정", "Per-App Notifications")
            } else {
                tr("앱별 알림 설정 (제외 ${cfg.excludedPackages.size}개)", "Per-App Notifications (${cfg.excludedPackages.size} muted)")
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (cfg.excludedPackages.isNotEmpty()) {
            appsHeader.addView(TextView(this).apply {
                text = tr("모두 켜기", "Enable all")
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
            hint = tr("앱 검색", "Search apps")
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
                text = tr("앱 목록 불러오는 중...", "Loading installed apps...")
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
                text = tr("검색 결과가 없습니다.", "No matching apps found.")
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
                text = tr("강조색", "Accent")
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
                    contentDescription = hex ?: tr("기본", "Default")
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
        val setup = readSetupStatus()

        addSectionTitle(tr("권한 상태", "Permissions Status"))
        val statusBlock = createFocusBlock()
        addStatusRow(
            statusBlock,
            tr("알림 접근", "Notification Access"),
            if (setup.notifGranted) tr("허용됨", "Granted") else tr("미설정", "Missing"),
            setup.notifGranted,
        )
        addDivider(statusBlock)
        addStatusRow(
            statusBlock,
            tr("접근성 오버레이", "Accessibility Overlay"),
            if (setup.accessGranted) tr("실행 중", "Running") else tr("미설정", "Missing"),
            setup.accessGranted,
        )
        addDivider(statusBlock)
        addStatusRow(
            statusBlock,
            tr("배터리 제한 없음", "Unrestricted Battery"),
            if (setup.batteryUnrestricted) tr("해제됨", "Unrestricted") else tr("제한 중", "Restricted"),
            setup.batteryUnrestricted,
        )
        contentContainer.addView(statusBlock)

        addSectionTitle(tr("권한 및 배터리", "Permissions & Battery"))
        val permBlock = createFocusBlock()
        addActionRow(
            permBlock,
            tr("알림 접근 권한", "Notification Access"),
            tr("모든 앱 알림 수신에 필요", "Required to receive notifications"),
        ) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        addDivider(permBlock)
        addActionRow(
            permBlock,
            tr("접근성 오버레이", "Accessibility Overlay"),
            tr("펀치홀 위 팝업 표시에 필요", "Required to draw above the punch-hole"),
        ) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        addDivider(permBlock)
        addActionRow(
            permBlock,
            tr("배터리 제한 없음", "Unrestricted Battery"),
            tr("백그라운드 종료 방지", "Prevent background killing"),
        ) {
            runCatching {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        contentContainer.addView(permBlock)

        addSectionTitle(tr("백업 및 복원", "Backup & Restore"))
        val backupBlock = createFocusBlock()
        addActionRow(
            backupBlock,
            tr("설정 내보내기", "Export Settings"),
            tr("현재 설정을 JSON 파일로 저장", "Save current preferences to a JSON file"),
        ) {
            runCatching {
                createBackupLauncher.launch("spotopen-s23-backup.json")
            }
        }
        addDivider(backupBlock)
        addActionRow(
            backupBlock,
            tr("설정 가져오기", "Import Settings"),
            tr("저장한 파일에서 설정 복원", "Restore preferences from a saved file"),
        ) {
            runCatching {
                openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        }
        addDivider(backupBlock)
        addActionRow(
            backupBlock,
            tr("초기 설정으로 되돌리기", "Reset to Defaults"),
            tr("기본 추천 설정(노치 스타일 · 제스처 등)으로 복원", "Restore initial default layout and gesture presets"),
        ) {
            SystemHeadsUpHelper.setUserSuppressEnabled(this, false)
            SpotPrefs.resetToDefaults(this)
            DynamicIslandOverlayService.instance?.refreshOverlay(true)
            renderTabs()
            Toast.makeText(this, tr("초기 설정으로 되돌렸습니다", "Reset to defaults"), Toast.LENGTH_SHORT).show()
        }
        contentContainer.addView(backupBlock)

        addSectionTitle(tr("안내 및 가이드", "Guides & Info"))
        val noteBlock = createFocusBlock()
        addActionRow(
            noteBlock,
            tr("사용 가이드 다시 보기", "Replay Setup Guide"),
            tr("앱 소개 및 기본 조작법 확인", "Review overview, gestures, and permissions"),
        ) {
            showGuide(0)
        }
        addDivider(noteBlock)
        addActionRow(
            noteBlock,
            tr("기능 투어 다시 보기", "Replay Feature Tour"),
            tr("노치 스타일, 이퀄라이저 고정, 숏컷 투어 체험", "Interactive tour of key features and notch previews"),
        ) {
            showFeatureTour(0)
        }
        addDivider(noteBlock)
        addActionRow(
            noteBlock,
            tr("접근성 설정 동영상 가이드", "Accessibility Video Guide"),
            tr("제한된 설정 해제 및 접근성 켜는 방법 보기", "Watch how to allow restricted settings and enable SpotOpen"),
        ) {
            openVideoGuide()
        }
        addDivider(noteBlock)
        noteBlock.addView(TextView(this).apply {
            text = tr(
                "상단 빠른 설정창 편집(+)에서 SpotOpen, Spot 절약 타일을 추가해 바로 제어할 수 있습니다.",
                "Add SpotOpen and Spot Saver tiles from Quick Settings (+) for instant control.",
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(textSecondary)
            setPadding(dp(18), dp(14), dp(18), dp(12))
        })
        addDivider(noteBlock)
        noteBlock.addView(TextView(this).apply {
            text = tr(
                "네트워크 권한을 사용하지 않으며 알림 데이터는 기기 외부로 전송되지 않습니다.",
                "SpotOpen uses zero network permissions; all notification data stays on your device.",
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(textSecondary)
            setPadding(dp(18), dp(12), dp(18), dp(16))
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

    private fun createFocusBlock(fillHex: String = surfaceBlockHex): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = tonalShape(fillHex, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
    }

    private fun addMissingSetupRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        isRequired: Boolean,
        onClick: () -> Unit,
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(16), dp(14))
            setOnClickListener { onClick() }
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(12)
            }
        }
        textCol.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT
            setTextColor(textSecondary)
            setPadding(0, dp(2), 0, 0)
        })
        val badge = TextView(this).apply {
            text = if (isRequired) tr("필수", "Required") else tr("권장", "Recommended")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (isRequired) statusWarn else activeChipText)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = tonalShape(if (isRequired) "#2D1719" else activeChipBgHex, 4)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(8)
            }
        }
        val chevron = TextView(this).apply {
            text = "›"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.DEFAULT
            setTextColor(textTertiary)
        }
        row.addView(textCol)
        row.addView(badge)
        row.addView(chevron)
        parent.addView(row)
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
        val textSp = if (options.size >= 5) 11.5f else 12.5f
        val rows = if (options.size > 5) options.chunked(3) else listOf(options)
        rows.forEachIndexed { rowIdx, rowOptions ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                if (rowIdx > 0) {
                    setPadding(0, dp(6), 0, 0)
                }
            }
            rowOptions.forEachIndexed { idx, (value, title) ->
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
        }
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

    private fun buildGuideOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(bgBlack)
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }

        // 상단 바: 단계 표시 + 건너뛰기
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(14), dp(16), dp(10))
        }
        guideStepLabel = TextView(this).apply {
            text = "1 / 3"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(12)
            }
        }
        val barRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        guideProgressBars = (0 until 3).map { idx ->
            View(this).apply {
                setBackgroundColor(Color.parseColor("#26262B"))
                layoutParams = LinearLayout.LayoutParams(dp(26), dp(3)).apply {
                    if (idx > 0) marginStart = dp(6)
                }
            }.also { barRow.addView(it) }
        }
        guideLangBtn = TextView(this).apply {
            text = if (SpotStrings.isKo(this@MainActivity)) "KO / EN" else "EN / KO"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(activeChipText)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = tonalShape(activeChipBgHex, 6)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                val nextLang = if (SpotStrings.isKo(this@MainActivity)) "en" else "ko"
                SpotPrefs.saveString(this@MainActivity, "app_language", nextLang)
                DynamicIslandOverlayService.instance?.refreshOverlay(false)
                refreshLocalizedChrome()
                renderGuideStep(scrollTop = false)
                renderTabs(scrollTop = false)
            }
        }
        guideSkipBtn = TextView(this).apply {
            text = tr("건너뛰기", "Skip")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT
            setTextColor(textSecondary)
            setPadding(dp(12), dp(8), dp(8), dp(8))
            setOnClickListener { finishGuide() }
        }
        topBar.addView(guideStepLabel)
        topBar.addView(barRow)
        topBar.addView(guideLangBtn)
        topBar.addView(guideSkipBtn)
        col.addView(topBar)

        // 가운데 스크롤 본문
        guideBodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(24))
        }
        guideScrollView = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
            addView(guideBodyContainer)
        }
        col.addView(guideScrollView)

        // 하단 버튼 바
        col.addView(View(this).apply {
            setBackgroundColor(navDividerColor)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        })
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(navBarBg)
            setPadding(dp(18), dp(12), dp(18), dp(14))
        }
        guideBackBtn = TextView(this).apply {
            text = tr("이전", "Back")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT
            setTextColor(textPrimary)
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = tonalShape(surfaceNestedHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
            setOnClickListener {
                if (guideStep > 0) {
                    guideStep -= 1
                    renderGuideStep()
                }
            }
        }
        guideNextBtn = TextView(this).apply {
            text = tr("다음", "Next")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = tonalShape(accentBlueHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f)
            setOnClickListener {
                if (guideStep < 2) {
                    guideStep += 1
                    renderGuideStep()
                } else {
                    finishGuide()
                }
            }
        }
        footer.addView(guideBackBtn)
        footer.addView(guideNextBtn)
        col.addView(footer)

        overlay.addView(col)
        return overlay
    }

    private fun showGuide(startStep: Int = 0) {
        guideStep = startStep.coerceIn(0, 2)
        guideBackCallback.isEnabled = true
        guideOverlay.visibility = View.VISIBLE
        renderGuideStep(scrollTop = true)
    }

    private fun finishGuide() {
        SpotPrefs.saveBoolean(this, "onboarding_completed", true)
        guideBackCallback.isEnabled = false
        guideOverlay.visibility = View.GONE
        renderTabs(scrollTop = true)
        if (!SpotPrefs.load(this).featureTourCompleted) {
            showFeatureTour(0)
        }
    }

    private fun renderGuideStep(scrollTop: Boolean = true) {
        refreshLocalizedChrome()
        guideStepLabel.text = "${guideStep + 1} / 3"
        guideProgressBars.forEachIndexed { idx, bar ->
            bar.setBackgroundColor(if (idx <= guideStep) accentBlue else Color.parseColor("#26262B"))
        }
        guideBackBtn.visibility = if (guideStep == 0) View.GONE else View.VISIBLE
        guideNextBtn.text = if (guideStep < 2) tr("다음", "Next") else tr("시작하기", "Get Started")

        guideBodyContainer.removeAllViews()
        when (guideStep) {
            0 -> {
                guideBodyContainer.addView(GuideHeroView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(116),
                    ).apply {
                        bottomMargin = dp(18)
                    }
                })
                addGuideHeadline(
                    tr("카메라 펀치홀 주변의 작은 알림 창", "Mini Dynamic Popup Around Your Camera"),
                    tr(
                        "SpotOpen은 갤럭시 상단 카메라 홀 주변에 메시지, 음악 재생, 통화, 타이머, 배달 진행 상황을 띄워주는 알림 앱입니다.",
                        "SpotOpen displays messages, music equalizer, active calls, timers, and delivery progress right around your punch-hole camera.",
                    ),
                )
                val infoBlock = createFocusBlock()
                addGuideRow(
                    infoBlock,
                    tr("작은 캡슐 상태", "Compact Capsule"),
                    tr("알림이 도착하면 상단 카메라 주변에 아이콘과 상태만 짧게 표시합니다.", "Shows compact icons, timers, or an audio equalizer beside the cutout."),
                )
                addDivider(infoBlock)
                addGuideRow(
                    infoBlock,
                    tr("확장 카드 상태", "Expanded Card"),
                    tr("캡슐을 누르면 전체 내용 확인, 빠른 답장, 음악 컨트롤을 바로 쓸 수 있습니다.", "Tap to expand the full message, quick reply, or music controls."),
                )
                addDivider(infoBlock)
                addGuideRow(
                    infoBlock,
                    tr("오프라인 안전 동작", "Offline & Private"),
                    tr("네트워크 권한이 없어 모든 알림 기록은 기기 안에서만 처리됩니다.", "No internet permission — notifications stay 100% on-device."),
                )
                guideBodyContainer.addView(infoBlock)
            }
            1 -> {
                addGuideHeadline(
                    tr("기본 조작법", "Basic Controls"),
                    tr(
                        "상단 캡슐이나 펼쳐진 카드에서 아래 제스처를 사용할 수 있습니다.",
                        "Use these intuitive gestures on the compact pill or expanded card.",
                    ),
                )
                val gestureBlock = createFocusBlock()
                addGuideRow(
                    gestureBlock,
                    tr("가볍게 탭", "Tap"),
                    tr("작은 상태에서는 카드를 펼치고, 펼쳐진 상태에서는 해당 앱을 엽니다.", "Expands the pill when collapsed, or opens the source app when expanded."),
                )
                addDivider(gestureBlock)
                addGuideRow(
                    gestureBlock,
                    tr("좌우로 밀기", "Swipe Left / Right"),
                    tr("닫기, 접기, 앱 열기, 1시간 숨김 중 설정에서 고른 동작을 실행합니다.", "Runs your chosen action: Dismiss, Collapse, Open, or Mute 1h."),
                )
                addDivider(gestureBlock)
                addGuideRow(
                    gestureBlock,
                    tr("위로 쓸어 올리기", "Swipe Up"),
                    tr("펼쳐진 알림 카드를 다시 작은 캡슐 상태로 접습니다.", "Collapses an expanded card back into the compact cutout pill."),
                )
                addDivider(gestureBlock)
                addGuideRow(
                    gestureBlock,
                    tr("길게 누르기", "Long Press"),
                    tr("작은 상태에서 길게 누르면 빠른 실행 동작이 작동합니다.", "Long-press a collapsed alert to run your quick action (e.g. Mute 1h)."),
                )
                addDivider(gestureBlock)
                addGuideRow(
                    gestureBlock,
                    tr("빈 노치 숏컷", "Idle Notch Shortcuts"),
                    tr("알림이 없을 때도 더블탭(카메라)·길게 누르기(손전등)·아래로 스와이프(놓친 알림)를 바로 실행합니다.", "Even when idle, double-tap for Camera, long-press for Flashlight, or swipe down for Missed alerts."),
                )
                guideBodyContainer.addView(gestureBlock)
            }
            else -> {
                val setup = readSetupStatus()
                addGuideHeadline(
                    tr("사용 전 권한 설정", "Required Setup"),
                    tr(
                        "아래 필수 권한을 켜면 바로 작동합니다. 지금 건너뛰고 나중에 설정 탭에서 마칠 수도 있습니다.",
                        "Enable the two required permissions below to start, or skip and finish later in Settings.",
                    ),
                )
                val setupBlock = createFocusBlock()
                if (setup.notifGranted) {
                    addStatusRow(setupBlock, tr("1. 알림 접근 권한 (필수)", "1. Notification Access (Required)"), tr("허용됨", "Granted"), true)
                } else {
                    addMissingSetupRow(
                        setupBlock,
                        tr("1. 알림 접근 권한", "1. Notification Access"),
                        tr("모든 앱 알림과 음악 정보를 받으려면 허용하세요", "Allow to read notifications and active media sessions"),
                        isRequired = true,
                    ) {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                }
                addDivider(setupBlock)
                if (setup.accessGranted) {
                    addStatusRow(setupBlock, tr("2. 접근성 오버레이 (필수)", "2. Accessibility Overlay (Required)"), tr("실행 중", "Running"), true)
                } else {
                    addMissingSetupRow(
                        setupBlock,
                        tr("2. 접근성 오버레이", "2. Accessibility Overlay"),
                        tr("설치된 앱 > SpotOpen을 켜야 화면 상단에 표시됩니다", "Enable SpotOpen in Installed apps to show top overlay"),
                        isRequired = true,
                    ) {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                    addDivider(setupBlock)
                    addActionRow(
                        setupBlock,
                        tr("접근성이 거부되나요? 동영상 가이드", "Restricted? Watch Video Guide"),
                        tr("제한된 설정 허용 및 접근성 켜는 방법 보기", "See how to allow restricted settings and turn on service"),
                    ) {
                        openVideoGuide()
                    }
                }
                addDivider(setupBlock)
                if (setup.batteryUnrestricted) {
                    addStatusRow(setupBlock, tr("3. 배터리 제한 없음 (권장)", "3. Unrestricted Battery (Recommended)"), tr("해제됨", "Unrestricted"), true)
                } else {
                    addMissingSetupRow(
                        setupBlock,
                        tr("3. 배터리 제한 없음", "3. Unrestricted Battery"),
                        tr("백그라운드 종료를 막으려면 제한 없음으로 설정하세요", "Recommended so Android doesn't pause the service"),
                        isRequired = false,
                    ) {
                        runCatching {
                            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    }
                }
                guideBodyContainer.addView(setupBlock)
            }
        }
        if (scrollTop) {
            guideScrollView.post { guideScrollView.scrollTo(0, 0) }
        }
    }

    private fun addGuideHeadline(title: String, body: String) {
        guideBodyContainer.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            setPadding(dp(2), dp(6), dp(2), dp(8))
        })
        guideBodyContainer.addView(TextView(this).apply {
            text = body
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(textSecondary)
            setPadding(dp(2), 0, dp(2), dp(18))
        })
    }

    private fun addGuideRow(parent: LinearLayout, title: String, desc: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        box.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
        })
        box.addView(TextView(this).apply {
            text = desc
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT
            setLineSpacing(dp(3).toFloat(), 1f)
            setTextColor(textSecondary)
            setPadding(0, dp(3), 0, 0)
        })
        parent.addView(box)
    }

    private fun buildTourOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#78000000"))
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            setOnClickListener {
                // Tap backdrop outside card does nothing accidentally
            }
        }

        tourCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#141418"))
                setStroke(dp(1), Color.parseColor("#2A2A32"))
                val r = dp(14).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            setPadding(dp(18), dp(16), dp(18), dp(16))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            )
        }

        // Top step header + skip
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        tourStepLabel = TextView(this).apply {
            text = "1 / 5"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(10)
            }
        }
        val barRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        tourProgressBars = (0 until 5).map { idx ->
            View(this).apply {
                setBackgroundColor(Color.parseColor("#26262B"))
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(3)).apply {
                    if (idx > 0) marginStart = dp(5)
                }
            }.also { barRow.addView(it) }
        }
        tourSkipBtn = TextView(this).apply {
            text = tr("건너뛰기", "Skip")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT
            setTextColor(textSecondary)
            setPadding(dp(10), dp(4), dp(4), dp(4))
            setOnClickListener { finishFeatureTour() }
        }
        topRow.addView(tourStepLabel)
        topRow.addView(barRow)
        topRow.addView(tourSkipBtn)
        tourCard.addView(topRow)

        tourTagText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(activeChipText)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = tonalShape(activeChipBgHex, 5)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(8)
            }
        }
        tourCard.addView(tourTagText)

        tourTitleText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            setPadding(0, 0, 0, dp(6))
        }
        tourCard.addView(tourTitleText)

        tourDescText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(textSecondary)
            setPadding(0, 0, 0, dp(14))
        }
        tourCard.addView(tourDescText)

        tourPreviewBtn = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(activeChipText)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = tonalShape(activeChipBgHex, 8)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(12)
            }
        }
        tourCard.addView(tourPreviewBtn)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        tourBackBtn = TextView(this).apply {
            text = tr("이전", "Back")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT
            setTextColor(textPrimary)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = tonalShape(surfaceNestedHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                if (tourStep > 0) {
                    tourStep -= 1
                    renderTourStep()
                }
            }
        }
        tourNextBtn = TextView(this).apply {
            text = tr("다음", "Next")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = tonalShape(accentBlueHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f)
            setOnClickListener {
                if (tourStep < 4) {
                    tourStep += 1
                    renderTourStep()
                } else {
                    finishFeatureTour()
                }
            }
        }
        btnRow.addView(tourBackBtn)
        btnRow.addView(tourNextBtn)
        tourCard.addView(btnRow)

        overlay.addView(tourCard)
        return overlay
    }

    private fun showFeatureTour(startStep: Int = 0) {
        tourStep = startStep.coerceIn(0, 4)
        tourBackCallback.isEnabled = true
        tourOverlay.visibility = View.VISIBLE
        renderTourStep()
    }

    private fun finishFeatureTour() {
        SpotPrefs.saveBoolean(this, "feature_tour_completed", true)
        tourBackCallback.isEnabled = false
        tourOverlay.visibility = View.GONE
        currentTab = "settings"
        renderTabs(scrollTop = true)
    }

    private fun triggerTourPreview(kind: String) {
        val svc = DynamicIslandOverlayService.instance
        if (svc == null) {
            Toast.makeText(
                this,
                tr("먼저 '설정 > 접근성 오버레이'를 켜주세요", "Enable Accessibility Overlay in Settings first"),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        svc.previewSample(kind)
    }

    private fun renderTourStep() {
        refreshLocalizedChrome()
        tourStepLabel.text = tr("기능 투어 ${tourStep + 1} / 5", "Feature Tour ${tourStep + 1} / 5")
        tourProgressBars.forEachIndexed { idx, bar ->
            bar.setBackgroundColor(if (idx <= tourStep) accentBlue else Color.parseColor("#26262B"))
        }
        tourBackBtn.visibility = if (tourStep == 0) View.GONE else View.VISIBLE
        tourNextBtn.text = if (tourStep < 4) tr("다음", "Next") else tr("완료", "Done")

        when (tourStep) {
            0 -> {
                if (currentTab != "settings") {
                    currentTab = "settings"
                    renderTabs(scrollTop = true)
                }
                tourTagText.text = tr("1. 노치 스타일 기본 적용", "1. Notch Preset Ready")
                tourTitleText.text = tr("펀치홀과 자연스럽게 이어지는 노치", "Seamless Camera Cutout Notch")
                tourDescText.text = tr(
                    "추천 크기(가로 -60dp · 세로 -30dp · 곡률 100%)가 적용되었습니다. 아래 버튼을 누르면 상단에서 메시지 카드가 바로 열립니다.",
                    "Optimized notch dimensions (-60dp width, -30dp height, 100% radius) are ready. Tap below to preview a live message card.",
                )
                tourPreviewBtn.text = tr("상단 메시지 미리보기", "Preview Message Alert")
                tourPreviewBtn.setOnClickListener { triggerTourPreview("message") }
            }
            1 -> {
                if (currentTab != "settings") {
                    currentTab = "settings"
                    renderTabs(scrollTop = false)
                }
                tourTagText.text = tr("2. 오디오 · PIP 고정", "2. Pinned Audio & PIP")
                tourTitleText.text = tr("다른 앱에서도 이퀄라이저 유지", "Equalizer Stays Pinned Across Apps")
                tourDescText.text = tr(
                    "음악이나 유튜브 PIP를 틀고 다른 앱으로 넘어가도 상단 노치에 4단 이퀄라이저가 고정됩니다. 카드를 펼치면 이전·재생·다음 버튼이 나타납니다.",
                    "Keep a 4-bar equalizer visible in the notch while switching apps with music or PIP video. Expand the pill for playback controls.",
                )
                tourPreviewBtn.text = tr("음악 이퀄라이저 미리보기", "Preview Music Equalizer")
                tourPreviewBtn.setOnClickListener { triggerTourPreview("music") }
            }
            2 -> {
                if (currentTab != "settings") {
                    currentTab = "settings"
                    renderTabs(scrollTop = false)
                }
                tourTagText.text = tr("3. 진행률 · 실시간 상태", "3. Live Progress & Timers")
                tourTitleText.text = tr("배달 · 내비 · 통화 실시간 표시", "Live Delivery, Nav & Call Status")
                tourDescText.text = tr(
                    "배달·길안내 알림은 우측에 진행 퍼센트가 표시되고, 통화·음성 녹음·손전등 상태도 한눈에 확인하고 바로 제어할 수 있습니다.",
                    "Delivery and navigation notifications show live progress percentages, while active calls, recordings, and flashlight appear with live status.",
                )
                tourPreviewBtn.text = tr("배달 진행률 미리보기", "Preview Delivery Progress")
                tourPreviewBtn.setOnClickListener { triggerTourPreview("delivery") }
            }
            3 -> {
                if (currentTab != "settings") {
                    currentTab = "settings"
                    renderTabs(scrollTop = false)
                }
                tourTagText.text = tr("4. 제스처 · 빈 노치 숏컷", "4. Gestures & Shortcuts")
                tourTitleText.text = tr("알림 없을 때도 빠른 실행", "Instant Actions Even When Idle")
                tourDescText.text = tr(
                    "빈 노치를 아래로 스와이프하면 놓친 알림을 다시 볼 수 있고, 더블탭(카메라)·길게 누르기(손전등)도 바로 실행됩니다. 알림을 길게 누르면 1시간 숨깁니다.",
                    "Swipe down on the idle cutout to view missed notifications, double-tap for Camera, or long-press for Flashlight. Long-press an alert to mute it for 1h.",
                )
                tourPreviewBtn.text = tr("손전등 상태 미리보기", "Preview Flashlight Alert")
                tourPreviewBtn.setOnClickListener { triggerTourPreview("flashlight") }
            }
            else -> {
                if (currentTab != "apps") {
                    currentTab = "apps"
                    renderTabs(scrollTop = true)
                }
                tourTagText.text = tr("5. 실험실 · 앱별 설정 · 타일", "5. Lab, Per-App & Quick Tiles")
                tourTitleText.text = tr("기록 확인 및 앱별 맞춤 제어", "History Log & Per-App Controls")
                tourDescText.text = tr(
                    "앱 및 기록 탭에서 놓친 알림 확인, 앱별 차단·강조색 지정이 가능합니다. 번인 방지, 3초 스팸 쿨다운, 3초 자동 축소도 이미 켜져 있습니다.",
                    "Check recent alerts, mute specific apps, or pick per-app accent colors in Apps & Log. Burn-in shift, 3s cooldown, and 3s auto-collapse are active.",
                )
                tourPreviewBtn.text = tr("통화 타이머 미리보기", "Preview Call Timer")
                tourPreviewBtn.setOnClickListener { triggerTourPreview("call") }
            }
        }
    }

    private fun buildVideoOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(bgBlack)
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }

        // 상단 바
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(12), dp(16), dp(8))
        }
        videoTitleText = TextView(this).apply {
            text = tr("접근성 설정 동영상 가이드", "Accessibility Setup Video Guide")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        videoCloseBtn = TextView(this).apply {
            text = tr("닫기", "Close")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT
            setTextColor(textSecondary)
            setPadding(dp(12), dp(8), dp(8), dp(8))
            setOnClickListener { closeVideoGuide() }
        }
        topBar.addView(videoTitleText)
        topBar.addView(videoCloseBtn)
        col.addView(topBar)

        // 핵심 순서 요약
        val summaryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = tonalShape(surfaceBlockHex, 10)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dp(16)
                marginEnd = dp(16)
                bottomMargin = dp(10)
            }
        }
        videoSummaryText = TextView(this).apply {
            text = tr(
                "1. 거부 팝업이 뜨면 아래 [앱 정보 열기] 누르기\n2. 우측 상단 점 3개(⋮) > 제한된 설정 허용\n3. [접근성 열기] > 설치된 앱 > SpotOpen 켜기",
                "1. If restricted, tap [App Info] below\n2. Tap top-right menu (⋮) > Allow restricted settings\n3. Open [Accessibility] > Installed apps > Enable SpotOpen",
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT
            setLineSpacing(dp(3).toFloat(), 1f)
            setTextColor(textSecondary)
        }
        summaryCard.addView(videoSummaryText)
        col.addView(summaryCard)

        // 동영상 재생 영역 (무음 + 오디오 포커스 요청 없음으로 이퀄라이저 오작동 방지)
        val stage = FrameLayout(this).apply {
            background = tonalShape("#0C0C0F", 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ).apply {
                marginStart = dp(16)
                marginEnd = dp(16)
            }
        }
        guideVideoView = VideoView(this).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE)
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER,
            )
            setOnPreparedListener { mp ->
                guideMediaPlayer = mp
                mp.setVolume(0f, 0f)
                mp.isLooping = true
                videoSeekBar.max = mp.duration.coerceAtLeast(1)
                videoTimeText.text = "0:00 / ${formatMmSs(mp.duration)}"
                if (!guidePausedByUser) {
                    videoPausedChip.visibility = View.GONE
                    start()
                }
                applyVideoPlaybackSpeed(SpotPrefs.load(this@MainActivity).videoSpeedPct)
                videoHandler.removeCallbacks(videoProgressTask)
                videoHandler.post(videoProgressTask)
            }
            setOnErrorListener { _, _, _ -> true }
        }
        videoPausedChip = TextView(this).apply {
            text = tr("일시정지 · 탭하여 재생", "Paused · Tap to play")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = tonalShape("#CC17171A", 8)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            )
        }
        stage.setOnClickListener {
            if (guideVideoView.isPlaying) {
                guidePausedByUser = true
                guideVideoView.pause()
                videoPausedChip.visibility = View.VISIBLE
            } else {
                guidePausedByUser = false
                videoPausedChip.visibility = View.GONE
                guideVideoView.start()
                applyVideoPlaybackSpeed(SpotPrefs.load(this@MainActivity).videoSpeedPct)
            }
        }
        stage.addView(guideVideoView)
        stage.addView(videoPausedChip)
        col.addView(stage)

        // 타임라인 바
        val scrubRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }
        videoSeekBar = SeekBar(this).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(accentBlue)
            thumbTintList = ColorStateList.valueOf(accentBlue)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#323238"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        videoTimeText.text = "${formatMmSs(progress)} / ${formatMmSs(max)}"
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    videoSeeking = true
                }
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    videoSeeking = false
                    guideVideoView.seekTo(seekBar?.progress ?: 0)
                }
            })
        }
        videoTimeText = TextView(this).apply {
            text = "0:00 / 0:29"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT
            setTextColor(textSecondary)
        }
        scrubRow.addView(videoSeekBar)
        scrubRow.addView(videoTimeText)
        col.addView(scrubRow)

        // 배속 선택 바 (0.75x ~ 2.0x)
        val speedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(2), dp(18), dp(10))
        }
        videoSpeedLabel = TextView(this).apply {
            text = tr("배속", "Speed")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(8)
            }
        }
        speedRow.addView(videoSpeedLabel)
        videoSpeedChips.clear()
        val initialSpeedPct = SpotPrefs.load(this).videoSpeedPct
        videoSpeedOptions.forEachIndexed { idx, (pct, label) ->
            val chip = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(6), dp(6), dp(6), dp(6))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(5)
                }
                setOnClickListener {
                    SpotPrefs.saveInt(this@MainActivity, "video_speed_pct", pct)
                    updateSpeedChipStyles(pct)
                    applyVideoPlaybackSpeed(pct)
                }
            }
            videoSpeedChips[pct] = chip
            speedRow.addView(chip)
        }
        updateSpeedChipStyles(initialSpeedPct)
        col.addView(speedRow)

        // 하단 바로가기 버튼 (앱 정보 열기 / 접근성 열기)
        col.addView(View(this).apply {
            setBackgroundColor(navDividerColor)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        })
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(navBarBg)
            setPadding(dp(16), dp(12), dp(16), dp(14))
        }
        videoAppInfoBtn = TextView(this).apply {
            text = tr("앱 정보 열기", "App Info")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            setPadding(dp(12), dp(13), dp(12), dp(13))
            background = tonalShape(surfaceNestedHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
            setOnClickListener {
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName"),
                        ),
                    )
                }
            }
        }
        videoAccessBtn = TextView(this).apply {
            text = tr("접근성 열기", "Accessibility")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(13), dp(12), dp(13))
            background = tonalShape(accentBlueHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        footer.addView(videoAppInfoBtn)
        footer.addView(videoAccessBtn)
        col.addView(footer)

        overlay.addView(col)
        return overlay
    }

    private fun updateSpeedChipStyles(selectedPct: Int) {
        videoSpeedChips.forEach { (pct, chip) ->
            val active = pct == selectedPct
            chip.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            chip.setTextColor(if (active) activeChipText else textSecondary)
            chip.background = tonalShape(if (active) activeChipBgHex else surfaceNestedHex, 6)
        }
    }

    private fun applyVideoPlaybackSpeed(pct: Int) {
        val speed = (pct / 100f).coerceIn(0.5f, 2.5f)
        val mp = guideMediaPlayer ?: return
        val wasPlaying = runCatching { guideVideoView.isPlaying }.getOrDefault(true)
        runCatching {
            val params = mp.playbackParams
            params.speed = speed
            mp.playbackParams = params
            mp.setVolume(0f, 0f)
            if (!wasPlaying || guidePausedByUser) {
                guideVideoView.pause()
                videoPausedChip.visibility = View.VISIBLE
            }
        }
    }

    private fun openVideoGuide() {
        refreshLocalizedChrome()
        val speedPct = SpotPrefs.load(this).videoSpeedPct
        updateSpeedChipStyles(speedPct)
        guidePausedByUser = false
        videoBackCallback.isEnabled = true
        videoOverlay.visibility = View.VISIBLE
        videoPausedChip.visibility = View.GONE
        val uri = Uri.parse("android.resource://$packageName/${R.raw.accessibility_guide}")
        guideVideoView.setVideoURI(uri)
        guideVideoView.requestFocus()
    }

    private fun closeVideoGuide() {
        videoHandler.removeCallbacks(videoProgressTask)
        guideMediaPlayer = null
        guidePausedByUser = false
        runCatching { guideVideoView.stopPlayback() }
        videoBackCallback.isEnabled = false
        videoOverlay.visibility = View.GONE
    }

    private fun formatMmSs(ms: Int): String {
        val totalSec = (ms.coerceAtLeast(0) / 1000)
        val m = totalSec / 60
        val s = totalSec % 60
        return "%d:%02d".format(m, s)
    }

    /** 온보딩 첫 화면용 펀치홀 + SpotOpen 모식도 뷰 */
    private inner class GuideHeroView(context: android.content.Context) : View(context) {
        private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#131317")
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2A32")
            style = Paint.Style.STROKE
        }
        private val islandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#000000")
            style = Paint.Style.FILL
        }
        private val bluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentBlue
            style = Paint.Style.FILL
        }
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#34C759")
            style = Paint.Style.FILL
        }
        private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#3A3A44")
            style = Paint.Style.FILL
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            strokePaint.strokeWidth = dp(1).toFloat()

            // 폰 상단 영역 박스
            rect.set(0f, 0f, w, h)
            canvas.drawRoundRect(rect, dp(12).toFloat(), dp(12).toFloat(), framePaint)
            canvas.drawRoundRect(rect, dp(12).toFloat(), dp(12).toFloat(), strokePaint)

            // 작은 상태바 알약 (펀치홀 감싼 형태)
            val pillW = minOf(w * 0.44f, dp(156).toFloat())
            val pillH = dp(28).toFloat()
            val pillL = (w - pillW) / 2f
            val pillT = dp(14).toFloat()
            rect.set(pillL, pillT, pillL + pillW, pillT + pillH)
            canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, islandPaint)
            canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, strokePaint)

            // 좌측 앱 점 + 가운데 카메라 홀 + 우측 이퀄라이저 막대
            canvas.drawCircle(pillL + dp(14), pillT + pillH / 2f, dp(5).toFloat(), bluePaint)
            canvas.drawCircle(w / 2f, pillT + pillH / 2f, dpF(4.5f), dimPaint)
            val eqBaseX = pillL + pillW - dp(22)
            val eqMidY = pillT + pillH / 2f
            val heights = floatArrayOf(dp(6).toFloat(), dp(12).toFloat(), dp(8).toFloat())
            heights.forEachIndexed { idx, bh ->
                val x = eqBaseX + idx * dpF(4.5f)
                rect.set(x, eqMidY - bh / 2f, x + dpF(2.5f), eqMidY + bh / 2f)
                canvas.drawRoundRect(rect, dp(1).toFloat(), dp(1).toFloat(), barPaint)
            }

            // 아래쪽 확장 카드 모형
            val cardW = minOf(w * 0.78f, dp(270).toFloat())
            val cardH = dp(46).toFloat()
            val cardL = (w - cardW) / 2f
            val cardT = pillT + pillH + dp(12)
            rect.set(cardL, cardT, cardL + cardW, cardT + cardH)
            canvas.drawRoundRect(rect, dp(10).toFloat(), dp(10).toFloat(), islandPaint)
            canvas.drawRoundRect(rect, dp(10).toFloat(), dp(10).toFloat(), strokePaint)

            canvas.drawRoundRect(
                RectF(cardL + dp(12), cardT + dp(11), cardL + dp(34), cardT + dp(33)),
                dp(6).toFloat(),
                dp(6).toFloat(),
                bluePaint,
            )
            rect.set(cardL + dp(44), cardT + dp(13), cardL + cardW * 0.56f, cardT + dp(19))
            canvas.drawRoundRect(rect, dp(3).toFloat(), dp(3).toFloat(), dimPaint)
            rect.set(cardL + dp(44), cardT + dp(25), cardL + cardW * 0.78f, cardT + dp(30))
            canvas.drawRoundRect(rect, dp(2).toFloat(), dp(2).toFloat(), dimPaint)
        }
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

    private fun addSamsungHeadsUpControlRow(parent: LinearLayout, suppressPref: Boolean) {
        val hasPerm = SystemHeadsUpHelper.hasPermission(this)
        if (hasPerm) {
            val serviceEnabled = SpotPrefs.load(this).enabled
            val isHidden = SystemHeadsUpHelper.isSystemHeadsUpHidden(this)
            val switchChecked = if (serviceEnabled) isHidden else suppressPref
            addToggleRow(
                parent,
                tr("삼성 상단 팝업 원클릭 끄기", "One-Click Hide Samsung Popups"),
                when {
                    !serviceEnabled && suppressPref ->
                        tr("일시 복원됨 · SpotOpen을 켜면 삼성 팝업이 다시 꺼집니다", "Paused · Will hide again when SpotOpen is turned on")
                    isHidden ->
                        tr("적용 중 · 기본 상단 팝업이 꺼져 SpotOpen만 뜹니다", "Active · System popups hidden; SpotOpen only")
                    else ->
                        tr("꺼짐 · 켜면 삼성 기본 상단 팝업을 한 번에 끕니다", "Off · Enable to hide Samsung heads-up popups")
                },
                switchChecked,
            ) { checked ->
                val ok = SystemHeadsUpHelper.setUserSuppressEnabled(this, checked)
                Toast.makeText(
                    this,
                    when {
                        !ok -> tr("시스템 설정 변경에 실패했습니다", "Failed to update system setting")
                        checked -> tr("삼성 기본 상단 팝업을 껐습니다", "Samsung heads-up popups hidden")
                        else -> tr("삼성 기본 상단 팝업을 복원했습니다", "Samsung heads-up popups restored")
                    },
                    Toast.LENGTH_SHORT,
                ).show()
                renderTabs(scrollTop = false)
            }
        } else {
            addActionRow(
                parent,
                tr("삼성 상단 팝업 원클릭 끄기", "One-Click Hide Samsung Popups"),
                tr("1회 허용 필요 · 탭하여 Shizuku 1탭 설정 또는 ADB 보기", "1-time setup · Tap for 1-tap Shizuku or ADB grant"),
            ) {
                showHeadsUpSetupDialog()
            }
        }
    }

    private fun addInlineHeadsUpGuideBlock(parent: LinearLayout) {
        val hasPerm = SystemHeadsUpHelper.hasPermission(this)
        val isOpen = headsUpGuideExpanded ?: !hasPerm
        val shizukuRunning = ShizukuGrantHelper.isShizukuRunning()
        val shizukuInstalled = ShizukuGrantHelper.isShizukuInstalled(this)

        addActionRow(
            parent,
            tr("원클릭 팝업 끄기 설정 가이드", "One-Click Popup Setup Guide"),
            if (isOpen) {
                tr("단계별 안내 접기", "Tap to collapse step-by-step guide")
            } else {
                tr("Shizuku 무선 디버깅 4단계 설정 방법 보기", "View 4-step Shizuku wireless debugging guide")
            },
        ) {
            headsUpGuideExpanded = !isOpen
            renderTabs(scrollTop = false)
        }

        if (!isOpen) return

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = tonalShape("#121216", 10)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dp(14)
                marginEnd = dp(14)
                bottomMargin = dp(14)
            }
        }

        box.addView(TextView(this).apply {
            text = when {
                hasPerm -> tr("권한 허용 완료 · 오프라인 원클릭 토글 가능", "Permission Granted · Works offline anytime")
                shizukuRunning -> tr("Shizuku 실행 중 · 3단계 버튼만 누르면 완료", "Shizuku Running · Tap Grant button below")
                shizukuInstalled -> tr("Shizuku 설치됨 · 실행 후 '시작'을 눌러주세요", "Shizuku Installed · Open & tap Start")
                else -> tr("최초 1회만 Wi-Fi + 무료 Shizuku 앱 사용", "One-time Wi-Fi + free Shizuku setup")
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (hasPerm || shizukuRunning) statusOk else activeChipText)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = tonalShape(if (hasPerm || shizukuRunning) "#13291B" else activeChipBgHex, 6)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(10)
            }
        })

        addHeadsUpGuideSteps(box)

        if (!hasPerm) {
            lateinit var inlineGrantBtn: TextView
            inlineGrantBtn = TextView(this).apply {
                text = tr("Shizuku로 1초 권한 허용", "Grant via Shizuku (1 Tap)")
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(10), dp(11), dp(10), dp(11))
                background = tonalShape(accentBlueHex, 8)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    topMargin = dp(4)
                    bottomMargin = dp(8)
                }
                setOnClickListener {
                    if (!ShizukuGrantHelper.isShizukuRunning()) {
                        Toast.makeText(
                            this@MainActivity,
                            if (ShizukuGrantHelper.isShizukuInstalled(this@MainActivity)) {
                                tr("Shizuku에서 '시작'을 누른 뒤 돌아와서 다시 탭하세요", "Tap Start in Shizuku, then return and tap again")
                            } else {
                                tr("무료 Shizuku 앱을 먼저 설치하고 '시작'을 눌러주세요", "Install free Shizuku first and tap Start")
                            },
                            Toast.LENGTH_LONG,
                        ).show()
                        ShizukuGrantHelper.openOrInstallShizuku(this@MainActivity)
                        return@setOnClickListener
                    }
                    inlineGrantBtn.isEnabled = false
                    inlineGrantBtn.text = tr("Shizuku 권한 처리 중...", "Granting via Shizuku...")
                    ShizukuGrantHelper.grantWriteSecureViaShizuku(this@MainActivity) { ok, msg ->
                        inlineGrantBtn.isEnabled = true
                        inlineGrantBtn.text = tr("Shizuku로 1초 권한 허용", "Grant via Shizuku (1 Tap)")
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        if (ok) {
                            headsUpGuideExpanded = false
                            renderTabs(scrollTop = false)
                        }
                    }
                }
            }
            box.addView(inlineGrantBtn)

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            btnRow.addView(TextView(this).apply {
                text = if (shizukuInstalled) tr("Shizuku 열기", "Open Shizuku") else tr("Shizuku 무료 설치", "Install Shizuku")
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(activeChipText)
                setPadding(dp(8), dp(9), dp(8), dp(9))
                background = tonalShape(activeChipBgHex, 8)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener { ShizukuGrantHelper.openOrInstallShizuku(this@MainActivity) }
            })
            btnRow.addView(TextView(this).apply {
                text = tr("개발자 옵션 열기", "Developer Options")
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(textPrimary)
                setPadding(dp(8), dp(9), dp(8), dp(9))
                background = tonalShape(surfaceNestedHex, 8)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    val opened = runCatching {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                        true
                    }.getOrDefault(false)
                    if (!opened) {
                        runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                    }
                }
            })
            box.addView(btnRow)
        }

        parent.addView(box)
    }

    private fun addHeadsUpGuideSteps(container: LinearLayout) {
        val steps = listOf(
            tr("1단계 · 사전 준비 (최초 1회)", "Step 1 · Prepare Once") to tr(
                "Wi-Fi 연결 후 Play 스토어에서 무료 'Shizuku' 설치. 개발자 옵션이 없으면 설정 > 휴대전화 정보 > 소프트웨어 정보 > 빌드번호 7번 연속 터치.",
                "Connect to Wi-Fi and install free 'Shizuku' from Play Store. If Developer Options is hidden, tap Build number 7 times in Settings > About phone > Software info.",
            ),
            tr("2단계 · Shizuku 실행", "Step 2 · Start Shizuku") to tr(
                "Shizuku 실행(알림 권한 반드시 허용) → '페어링' → '개발자 옵션' → '무선 디버깅' 켜고 글자 터치 → '페어링 코드로 기기 페어링' → 상단 Shizuku 알림에 6자리 입력 후 '시작' 터치.",
                "Open Shizuku (allow notifications) → Pairing → Developer options → enable Wireless debugging, tap its label → Pair with pairing code → enter the 6-digit code in Shizuku's notification → tap Start.",
            ),
            tr("3단계 · 1초 권한 허용", "Step 3 · Grant Permission") to tr(
                "'Shizuku로 1초 권한 허용'을 누르고 팝업에서 '항상 허용'을 선택하면 즉시 삼성 상단 팝업이 꺼집니다.",
                "Tap 'Grant via Shizuku (1 Tap)' and choose 'Allow all the time'. Samsung heads-up popups turn off immediately.",
            ),
            tr("4단계 · 이후 원클릭 끄기/켜기", "Step 4 · Offline 1-Click Toggle") to tr(
                "완료 후엔 Wi-Fi·무선 디버깅·Shizuku를 모두 꺼도 재부팅 후까지 유지됩니다. 위 스위치 하나로 언제든 끄고 켤 수 있으며, SpotOpen을 끄면 기본 팝업이 자동 복원됩니다.",
                "After setup, you can turn off Wi-Fi, Wireless debugging, and Shizuku—even across reboots. Toggle anytime with the switch above; turning SpotOpen off restores system popups automatically.",
            ),
        )
        steps.forEachIndexed { idx, (title, body) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = tonalShape(surfaceNestedHex, 8)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    if (idx < steps.lastIndex) bottomMargin = dp(8)
                    else bottomMargin = dp(10)
                }
            }
            card.addView(TextView(this).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(textPrimary)
                setPadding(0, 0, 0, dp(3))
            })
            card.addView(TextView(this).apply {
                text = body
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f)
                setLineSpacing(dp(3).toFloat(), 1f)
                setTextColor(textSecondary)
            })
            container.addView(card)
        }
    }

    private fun showHeadsUpSetupDialog() {
        var dialogRef: AlertDialog? = null
        val shizukuRunning = ShizukuGrantHelper.isShizukuRunning()
        val shizukuInstalled = ShizukuGrantHelper.isShizukuInstalled(this)

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = tonalShape(surfaceBlockHex, 12)
            setPadding(dp(18), dp(18), dp(18), dp(14))
        }
        outer.addView(TextView(this).apply {
            text = tr("삼성 상단 팝업 원클릭 끄기", "One-Click Hide Samsung Popups")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            setPadding(0, 0, 0, dp(6))
        })
        outer.addView(TextView(this).apply {
            text = when {
                shizukuRunning -> tr("Shizuku 실행 중 · 바로 1초 허용 가능", "Shizuku Running · Ready for 1-tap grant")
                shizukuInstalled -> tr("Shizuku 설치됨 · 실행 후 '시작'을 눌러주세요", "Shizuku Installed · Open & tap Start")
                else -> tr("가장 쉬운 방법: Play 스토어 무료 'Shizuku' 1개만 사용", "Easiest: Free 'Shizuku' app only (no paid shell)")
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (shizukuRunning) statusOk else activeChipText)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = tonalShape(if (shizukuRunning) "#13291B" else activeChipBgHex, 6)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(10)
            }
        })

        val maxScrollH = (resources.displayMetrics.heightPixels * 0.42f).toInt().coerceAtLeast(dp(220))
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                maxScrollH,
            ).apply {
                bottomMargin = dp(10)
            }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        addHeadsUpGuideSteps(root)

        root.addView(View(this).apply {
            setBackgroundColor(Color.parseColor(rowDividerHex))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1),
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(10)
            }
        })

        root.addView(TextView(this).apply {
            text = tr("PC ADB 또는 수동 설정", "PC ADB or Manual Fallback")
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textSecondary)
            setPadding(0, 0, 0, dp(6))
        })
        root.addView(TextView(this).apply {
            text = SystemHeadsUpHelper.ADB_GRANT_CMD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            setTextColor(textSecondary)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = tonalShape(surfaceNestedHex, 6)
            setTextIsSelectable(true)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(8)
            }
        })

        val adbRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        adbRow.addView(TextView(this).apply {
            text = tr("명령어 복사", "Copy ADB")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(textPrimary)
            setPadding(dp(6), dp(9), dp(6), dp(9))
            background = tonalShape(surfaceNestedHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("SpotOpen ADB Command", SystemHeadsUpHelper.ADB_GRANT_CMD))
                Toast.makeText(
                    this@MainActivity,
                    tr("ADB 명령어를 복사했습니다", "ADB command copied"),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        })
        adbRow.addView(TextView(this).apply {
            text = tr("권한 확인", "Verify")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(textPrimary)
            setPadding(dp(6), dp(9), dp(6), dp(9))
            background = tonalShape(surfaceNestedHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                if (SystemHeadsUpHelper.hasPermission(this@MainActivity)) {
                    SystemHeadsUpHelper.setUserSuppressEnabled(this@MainActivity, true)
                    Toast.makeText(
                        this@MainActivity,
                        tr("권한 확인 완료! 삼성 상단 팝업을 껐습니다", "Verified! Samsung popups hidden"),
                        Toast.LENGTH_SHORT,
                    ).show()
                    dialogRef?.dismiss()
                    renderTabs(scrollTop = false)
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        tr("아직 권한이 허용되지 않았습니다", "Permission not granted yet"),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        })
        adbRow.addView(TextView(this).apply {
            text = tr("수동 알림 설정", "Manual")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(textPrimary)
            setPadding(dp(6), dp(9), dp(6), dp(9))
            background = tonalShape(surfaceNestedHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                dialogRef?.dismiss()
                runCatching {
                    startActivity(Intent(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS))
                }
            }
        })
        root.addView(adbRow)
        scroll.addView(root)
        outer.addView(scroll)

        lateinit var shizukuGrantBtn: TextView
        shizukuGrantBtn = TextView(this).apply {
            text = tr("Shizuku로 1초 권한 허용", "Grant via Shizuku (1 Tap)")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = tonalShape(accentBlueHex, 8)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(8)
            }
            setOnClickListener {
                if (!ShizukuGrantHelper.isShizukuRunning()) {
                    Toast.makeText(
                        this@MainActivity,
                        if (ShizukuGrantHelper.isShizukuInstalled(this@MainActivity)) {
                            tr("Shizuku에서 '시작'을 누른 뒤 돌아와서 다시 탭하세요", "Tap Start in Shizuku, then return and tap again")
                        } else {
                            tr("무료 Shizuku 앱을 먼저 설치하고 '시작'을 눌러주세요", "Install free Shizuku first and tap Start")
                        },
                        Toast.LENGTH_LONG,
                    ).show()
                    ShizukuGrantHelper.openOrInstallShizuku(this@MainActivity)
                    return@setOnClickListener
                }
                shizukuGrantBtn.isEnabled = false
                shizukuGrantBtn.text = tr("Shizuku 권한 처리 중...", "Granting via Shizuku...")
                ShizukuGrantHelper.grantWriteSecureViaShizuku(this@MainActivity) { ok, msg ->
                    shizukuGrantBtn.isEnabled = true
                    shizukuGrantBtn.text = tr("Shizuku로 1초 권한 허용", "Grant via Shizuku (1 Tap)")
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                    if (ok) {
                        headsUpGuideExpanded = false
                        dialogRef?.dismiss()
                        renderTabs(scrollTop = false)
                    }
                }
            }
        }
        outer.addView(shizukuGrantBtn)

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(6)
            }
        }
        quickRow.addView(TextView(this).apply {
            text = if (shizukuInstalled) tr("Shizuku 열기", "Open Shizuku") else tr("Shizuku 무료 설치", "Install Shizuku")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(activeChipText)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            background = tonalShape(activeChipBgHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                ShizukuGrantHelper.openOrInstallShizuku(this@MainActivity)
            }
        })
        quickRow.addView(TextView(this).apply {
            text = tr("개발자 옵션 열기", "Developer Options")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(textPrimary)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            background = tonalShape(surfaceNestedHex, 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val opened = runCatching {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                    true
                }.getOrDefault(false)
                if (!opened) {
                    runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                }
            }
        })
        outer.addView(quickRow)

        outer.addView(TextView(this).apply {
            text = tr("닫기", "Close")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(textSecondary)
            setPadding(dp(12), dp(6), dp(12), dp(2))
            setOnClickListener { dialogRef?.dismiss() }
        })

        dialogRef = AlertDialog.Builder(this)
            .setView(outer)
            .create()
        dialogRef?.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialogRef?.show()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun dpF(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}
