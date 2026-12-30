import type { SpotSettings } from '../types/spot';

export interface AndroidSourceFile {
  path: string;
  language: 'kotlin' | 'xml' | 'gradle' | 'yaml' | 'markdown';
  summary: string;
  content: string;
}

export function buildAndroidProjectFiles(settings: SpotSettings): AndroidSourceFile[] {
  const enabledPackages = settings.apps
    .filter((a) => a.enabled)
    .map((a) => `        "${a.packageName}"`)
    .join(',\n');

  const configSnapshotJson = JSON.stringify(
    {
      deviceTarget: 'Galaxy S23+ (SM-S916N, 1080x2340, 393dpi)',
      offsetXDp: settings.offsetX,
      offsetYDp: settings.offsetY,
      widthDeltaDp: settings.widthDelta,
      heightDeltaDp: settings.heightDelta,
      cornerRadiusPct: settings.cornerRadiusPct,
      maxWidthPct: settings.maxWidthPct,
      notchStyle: settings.notchStyle,
      allowTwoPopups: settings.allowTwoPopups,
      autoExpandMessages: settings.autoExpandMessages,
      hideSensitiveContent: settings.hideSensitiveContent,
      hideWhenScreenOff: settings.hideWhenScreenOff,
      ignoreInDnd: settings.ignoreInDnd,
      showOnLockscreen: settings.showOnLockscreen,
      lockscreenAppsEnabled: settings.lockscreenAppsEnabled,
      lockscreenBottomMarginDp: settings.lockscreenBottomMarginDp,
      lockscreenWidthPct: settings.lockscreenWidthPct,
      lockscreenHeightDp: settings.lockscreenHeightDp,
      samsungNowBarCompat: settings.samsungNowBarCompat,
      colorMode: settings.colorMode,
      defaultColor: settings.defaultColor,
      maxTextLines: settings.maxTextLines,
      showVisualizer: settings.showVisualizer,
      showMusicControls: settings.showMusicControls,
      iconSource: settings.iconSource,
    },
    null,
    2,
  );

  return [
    {
      path: 'README.md',
      language: 'markdown',
      summary: '갤럭시 S23+용 APK 빌드 및 설치 안내서 (GitHub Actions 자동 빌드 + Android Studio)',
      content: `# SpotOpen (Galaxy S23+ / All Features Free)

그라데이션 없는 심플한 플랫 디자인과 **전체 기능 무료(광고·결제·잠금 없음)**로 제작된 Android Dynamic Island 클론 프로젝트입니다.
대상 기기 기준: **Samsung Galaxy S23+ (SM-S916N, 1080x2340, 393dpi, 중앙 펀치홀)**

## 방법 1. GitHub Actions로 PC 설치 없이 APK 자동 빌드
1. GitHub에 새 저장소(Repository)를 만들고 이 ZIP의 모든 파일을 업로드합니다.
2. 저장소의 **Actions** 탭 → **Build SpotOpen APK** 워크플로를 선택하고 **Run workflow**를 실행합니다.
3. 빌드가 끝나면 하단 **Artifacts**에서 \`SpotOpen-S23Plus-debug-apk\`를 내려받아 압축 해제 후 \`.apk\` 파일을 갤럭시 S23+로 전송해 설치합니다.

## 방법 2. Android Studio에서 직접 APK 빌드
1. Android Studio(Ladybug 이상)에서 이 폴더를 엽니다.
2. Gradle Sync 완료 후 상단 메뉴 **Build → Build Bundle(s) / APK(s) → Build APK(s)** 클릭.
3. 생성 위치: \`app/build/outputs/apk/debug/app-debug.apk\`

## 갤럭시 S23+ 초기 권한 설정 (최초 1회)
1. **알림 접근 권한**: 설정 → 애플리케이션 → 특별한 접근 → 알림 접근 → SpotOpen 허용
2. **접근성 서비스 (상태표시줄 오버레이)**: 설정 → 접근성 → 설치된 앱 → SpotOpen 켜기
3. **배터리 사용량 최적화 제외**: 설정 → 애플리케이션 → SpotOpen → 배터리 → **제한 없음** (One UI 백그라운드 종료 방지)
4. **One UI Now Bar 충돌 시**: Lockscreen Apps 사용 중 삼성 Now Bar와 위치가 겹치면 앱 설정에서 \`Samsung Now Bar 호환\`을 켜세요.

## 현재 웹 시뮬레이터에서 내보낸 기본 설정값
\`\`\`json
${configSnapshotJson}
\`\`\`
`,
    },
    {
      path: '.github/workflows/build-apk.yml',
      language: 'yaml',
      summary: 'GitHub에서 클릭 한 번으로 실제 app-debug.apk를 생성하는 자동 빌드 워크플로',
      content: `name: Build SpotOpen APK

on:
  push:
    branches: [ main, master ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Prepare Android SDK (API 35)
        run: |
          SDK_DIR="\${ANDROID_HOME:-/usr/local/lib/android/sdk}"
          echo "sdk.dir=\$SDK_DIR" > local.properties
          if [ -x "\$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" ]; then
            yes | "\$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null || true
            "\$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" "platform-tools" "platforms;android-35" "build-tools;35.0.0"
          fi

      - name: Set up Gradle 8.7
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.7'
          validate-wrappers: false

      - name: Build Debug APK
        run: gradle assembleDebug --no-daemon --stacktrace

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: SpotOpen-S23Plus-debug-apk
          path: app/build/outputs/apk/debug/app-debug.apk
`,
    },
    {
      path: 'settings.gradle.kts',
      language: 'gradle',
      summary: 'Gradle 프로젝트 루트 설정',
      content: `pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "SpotOpen"
include(":app")
`,
    },
    {
      path: 'build.gradle.kts',
      language: 'gradle',
      summary: '루트 Android/Kotlin 플러그인 선언',
      content: `plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
}
`,
    },
    {
      path: 'gradle.properties',
      language: 'gradle',
      summary: 'AndroidX 및 JVM 메모리 옵션',
      content: `org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
`,
    },
    {
      path: 'app/build.gradle.kts',
      language: 'gradle',
      summary: 'Galaxy S23+ (Android 13~15, API 26~35) 빌드 및 의존성 설정',
      content: `plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.spotopen.s23"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.spotopen.s23"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
}
`,
    },
    {
      path: 'app/src/main/AndroidManifest.xml',
      language: 'xml',
      summary: '알림 리스너, 접근성 오버레이 서비스, 권한 선언',
      content: `<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
    <uses-permission android:name="android.permission.ACCESS_NOTIFICATION_POLICY" />

    <application
        android:allowBackup="true"
        android:label="SpotOpen"
        android:supportsRtl="true"
        android:theme="@style/Theme.SpotOpen">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:launchMode="singleTop">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <!-- 상태 표시줄 및 펀치홀 위에 팝업을 그리는 접근성 서비스 -->
        <service
            android:name=".service.DynamicIslandOverlayService"
            android:exported="false"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/accessibility_service_config" />
        </service>

        <!-- 모든 앱 알림 및 OTP 민감 알림 감지 서비스 -->
        <service
            android:name=".service.SpotNotificationListener"
            android:exported="false"
            android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
            <intent-filter>
                <action android:name="android.service.notification.NotificationListenerService" />
            </intent-filter>
        </service>

    </application>
</manifest>
`,
    },
    {
      path: 'app/src/main/res/xml/accessibility_service_config.xml',
      language: 'xml',
      summary: '상태 표시줄 오버레이 및 현재 앱 감지용 접근성 설정',
      content: `<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagIncludeNotImportantViews"
    android:canRetrieveWindowContent="false"
    android:description="@string/accessibility_service_desc"
    android:notificationTimeout="100" />
`,
    },
    {
      path: 'app/src/main/res/values/strings.xml',
      language: 'xml',
      summary: '한국어 앱 문자열 리소스',
      content: `<resources>
    <string name="app_name">SpotOpen</string>
    <string name="accessibility_service_desc">갤럭시 S23+ 상단 카메라 홀 주변에 알림 및 음악 팝업을 표시하기 위해 사용됩니다. 화면 내용을 읽거나 외부로 전송하지 않습니다.</string>
</resources>
`,
    },
    {
      path: 'app/src/main/res/values/themes.xml',
      language: 'xml',
      summary: '그라데이션 없는 심플 플랫 다크 테마',
      content: `<resources>
    <style name="Theme.SpotOpen" parent="Theme.Material3.Dark.NoActionBar">
        <item name="android:windowBackground">#111316</item>
        <item name="android:statusBarColor">#111316</item>
        <item name="android:navigationBarColor">#111316</item>
        <item name="colorPrimary">#5B9FD3</item>
        <item name="colorOnPrimary">#0B1520</item>
        <item name="colorSurface">#1A1D21</item>
        <item name="colorOnSurface">#F2F4F7</item>
    </style>
</resources>
`,
    },
    {
      path: 'app/src/main/java/com/spotopen/s23/data/SpotPrefs.kt',
      language: 'kotlin',
      summary: '전체 무료 설정값(위치·크기·제스처·민감 알림·Lockscreen Apps) SharedPreferences 저장소',
      content: `package com.spotopen.s23.data

import android.content.Context
import android.graphics.Color

data class SpotConfig(
    val enabled: Boolean = ${settings.enabled},
    val allowTwoPopups: Boolean = ${settings.allowTwoPopups},
    val autoExpandMessages: Boolean = ${settings.autoExpandMessages},
    val hideWhenAppOpen: Boolean = ${settings.hideWhenAppOpen},
    val landscapeAtCamera: Boolean = ${settings.landscapeAtCamera},
    val alwaysShowCutout: Boolean = ${settings.alwaysShowCutout},
    val showOnLockscreen: Boolean = ${settings.showOnLockscreen},
    val hideWhenScreenOff: Boolean = ${settings.hideWhenScreenOff},
    val ignorePersistent: Boolean = ${settings.ignorePersistent},
    val ignoreInDnd: Boolean = ${settings.ignoreInDnd},
    val hideSensitiveContent: Boolean = ${settings.hideSensitiveContent},
    val notchStyle: Boolean = ${settings.notchStyle},
    val showBackgroundActions: Boolean = ${settings.showBackgroundActions},
    val fastAnimation: Boolean = ${settings.fastAnimation},
    val reverseOrder: Boolean = ${settings.reverseOrder},
    val maxTextLines: Int = ${settings.maxTextLines},
    val defaultColor: Int = Color.parseColor("${settings.defaultColor}"),
    val colorMode: String = "${settings.colorMode}",
    val showVisualizer: Boolean = ${settings.showVisualizer},
    val showMusicControls: Boolean = ${settings.showMusicControls},
    val offsetXDp: Int = ${settings.offsetX},
    val offsetYDp: Int = ${settings.offsetY},
    val widthDeltaDp: Int = ${settings.widthDelta},
    val heightDeltaDp: Int = ${settings.heightDelta},
    val cornerRadiusPct: Int = ${settings.cornerRadiusPct},
    val maxWidthPct: Int = ${settings.maxWidthPct},
    val lockscreenAppsEnabled: Boolean = ${settings.lockscreenAppsEnabled},
    val lockscreenBottomMarginDp: Int = ${settings.lockscreenBottomMarginDp},
    val lockscreenWidthPct: Int = ${settings.lockscreenWidthPct},
    val lockscreenHeightDp: Int = ${settings.lockscreenHeightDp},
    val samsungNowBarCompat: Boolean = ${settings.samsungNowBarCompat},
)

object SpotPrefs {
    private const val PREF_NAME = "spot_open_prefs"

    val defaultEnabledPackages: Set<String> = setOf(
${enabledPackages}
    )

    fun load(context: Context): SpotConfig {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val base = SpotConfig()
        return base.copy(
            enabled = sp.getBoolean("enabled", base.enabled),
            allowTwoPopups = sp.getBoolean("allow_two_popups", base.allowTwoPopups),
            autoExpandMessages = sp.getBoolean("auto_expand_messages", base.autoExpandMessages),
            hideWhenAppOpen = sp.getBoolean("hide_when_app_open", base.hideWhenAppOpen),
            landscapeAtCamera = sp.getBoolean("landscape_at_camera", base.landscapeAtCamera),
            alwaysShowCutout = sp.getBoolean("always_show_cutout", base.alwaysShowCutout),
            showOnLockscreen = sp.getBoolean("show_on_lockscreen", base.showOnLockscreen),
            hideWhenScreenOff = sp.getBoolean("hide_when_screen_off", base.hideWhenScreenOff),
            ignorePersistent = sp.getBoolean("ignore_persistent", base.ignorePersistent),
            ignoreInDnd = sp.getBoolean("ignore_in_dnd", base.ignoreInDnd),
            hideSensitiveContent = sp.getBoolean("hide_sensitive_content", base.hideSensitiveContent),
            notchStyle = sp.getBoolean("notch_style", base.notchStyle),
            showBackgroundActions = sp.getBoolean("show_bg_actions", base.showBackgroundActions),
            fastAnimation = sp.getBoolean("fast_animation", base.fastAnimation),
            reverseOrder = sp.getBoolean("reverse_order", base.reverseOrder),
            maxTextLines = sp.getInt("max_text_lines", base.maxTextLines),
            offsetXDp = sp.getInt("offset_x_dp", base.offsetXDp),
            offsetYDp = sp.getInt("offset_y_dp", base.offsetYDp),
            widthDeltaDp = sp.getInt("width_delta_dp", base.widthDeltaDp),
            heightDeltaDp = sp.getInt("height_delta_dp", base.heightDeltaDp),
            cornerRadiusPct = sp.getInt("corner_radius_pct", base.cornerRadiusPct),
            maxWidthPct = sp.getInt("max_width_pct", base.maxWidthPct),
            lockscreenAppsEnabled = sp.getBoolean("lockscreen_apps_enabled", base.lockscreenAppsEnabled),
            samsungNowBarCompat = sp.getBoolean("samsung_now_bar_compat", base.samsungNowBarCompat),
        )
    }

    fun saveBoolean(context: Context, key: String, value: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(key, value).apply()
    }

    fun saveInt(context: Context, key: String, value: Int) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putInt(key, value).apply()
    }
}
`,
    },
    {
      path: 'app/src/main/java/com/spotopen/s23/service/SpotNotificationListener.kt',
      language: 'kotlin',
      summary: '알림 수신, 방해 금지 필터, 민감한 OTP 마스킹 처리 서비스',
      content: `package com.spotopen.s23.service

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.spotopen.s23.data.SpotPrefs

data class SpotPayload(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val isSensitive: Boolean,
    val isMediaOrTimer: Boolean,
)

class SpotNotificationListener : NotificationListenerService() {

    private val otpRegex = Regex("""\\b\\d{4,8}\\b""")

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val cfg = SpotPrefs.load(this)
        if (!cfg.enabled) return
        if (sbn.packageName == packageName) return

        // 화면 꺼짐 필터
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (cfg.hideWhenScreenOff && !pm.isInteractive) return

        // 방해 금지 모드 필터
        if (cfg.ignoreInDnd) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) return
        }

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val isMedia = notification.category == Notification.CATEGORY_TRANSPORT
        val isTimer = notification.category == Notification.CATEGORY_ALARM ||
            notification.category == Notification.CATEGORY_STOPWATCH
        val isCall = notification.category == Notification.CATEGORY_CALL

        // 제거할 수 없는 상주 알림 필터 (음악·타이머·통화 제외)
        if (cfg.ignorePersistent && !sbn.isClearable && !isMedia && !isTimer && !isCall) return

        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (rawTitle.isBlank() && rawText.isBlank()) return

        val sensitive = notification.visibility == Notification.VISIBILITY_SECRET ||
            rawText.contains("인증번호") ||
            rawText.contains("OTP", ignoreCase = true) ||
            (rawText.contains("인증") && otpRegex.containsMatchIn(rawText))

        val displayTitle = if (cfg.hideSensitiveContent && sensitive) "보안 알림" else rawTitle
        val displayText = if (cfg.hideSensitiveContent && sensitive) "민감한 콘텐츠 숨김" else rawText

        DynamicIslandOverlayService.instance?.pushNotification(
            SpotPayload(
                key = sbn.key,
                packageName = sbn.packageName,
                title = displayTitle,
                text = displayText,
                isSensitive = sensitive,
                isMediaOrTimer = isMedia || isTimer || isCall,
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        DynamicIslandOverlayService.instance?.removeNotification(sbn.key)
    }
}
`,
    },
    {
      path: 'app/src/main/java/com/spotopen/s23/service/DynamicIslandOverlayService.kt',
      language: 'kotlin',
      summary: '갤럭시 S23+ 펀치홀 좌표 기반 플랫 오버레이 팝업 및 탭/롱프레스/스와이프 제스처 처리',
      content: `package com.spotopen.s23.service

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
                key = "preview-\${System.currentTimeMillis()}",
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
`,
    },
    {
      path: 'app/src/main/java/com/spotopen/s23/MainActivity.kt',
      language: 'kotlin',
      summary: '권한 안내, 갤럭시 S23+ 위치/크기 미세 조정, 전체 무료 설정 UI 액티비티',
      content: `package com.spotopen.s23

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
                text = "\$label: \$initial"
                setTextColor(Color.parseColor("#F2F4F7"))
            }
            val bar = SeekBar(this@MainActivity).apply {
                max = maxVal
                progress = initial
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        caption.text = "\$label: \$progress"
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
`,
    },
  ];
}
