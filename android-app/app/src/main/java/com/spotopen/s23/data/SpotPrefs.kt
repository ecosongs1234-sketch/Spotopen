package com.spotopen.s23.data

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.PowerManager
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class SpotConfig(
    val enabled: Boolean = true,
    val allowTwoPopups: Boolean = true,
    val autoExpandMessages: Boolean = false,
    val hideWhenAppOpen: Boolean = true,
    val landscapeAtCamera: Boolean = true,
    val alwaysShowCutout: Boolean = true,
    val showOnLockscreen: Boolean = true,
    val hideWhenScreenOff: Boolean = true,
    val ignorePersistent: Boolean = true,
    val ignoreInDnd: Boolean = false,
    val hideSensitiveContent: Boolean = true,
    val notchStyle: Boolean = true,
    val showBackgroundActions: Boolean = true,
    val fastAnimation: Boolean = false,
    val reverseOrder: Boolean = false,
    val maxTextLines: Int = 5,
    val defaultColor: Int = Color.parseColor("#000000"),
    val colorMode: String = "default",
    val showVisualizer: Boolean = true,
    val showMusicControls: Boolean = true,
    val offsetXDp: Int = 0,
    val offsetYDp: Int = 0,
    val widthDeltaDp: Int = -60,
    val heightDeltaDp: Int = -30,
    val cornerRadiusPct: Int = 100,
    val maxWidthPct: Int = 96,
    val lockscreenAppsEnabled: Boolean = true,
    val lockscreenBottomMarginDp: Int = 34,
    val lockscreenWidthPct: Int = 58,
    val lockscreenHeightDp: Int = 54,
    val samsungNowBarCompat: Boolean = false,

    // 실험실 (글로벌 리뷰 개선 기능)
    val labBurnInShift: Boolean = true,
    val labAutoHideLandscape: Boolean = true,
    val labSpamCooldownSec: Int = 3,
    val labPassThroughIdle: Boolean = true,
    val labEcoBatterySaver: Boolean = true,
    val labAutoCollapseSec: Int = 3,
    val labStrictPrivacy: Boolean = true,

    // 인라인 답장, 실시간 상태, 제스처, 앱 필터
    val inlineReplyEnabled: Boolean = true,
    val showLiveCallTimer: Boolean = true,
    val showLiveRecording: Boolean = true,
    val showLiveFlashlight: Boolean = true,
    val showLiveHotspot: Boolean = true,
    val swipeAction: String = "dismiss",       // "dismiss" | "collapse" | "mute_1h" | "open"
    val longPressAction: String = "mute_1h",   // "open" | "dismiss" | "mute_1h" | "collapse"
    val excludedPackages: Set<String> = emptySet(),

    // 전체 배터리 절약 모드
    val overallBatterySaver: Boolean = false,
    val followSystemPowerSave: Boolean = true,

    // 신규 기능 (#2 빈 노치 숏컷, #3 햅틱, #4 야간·집중 프로필, #5 VIP 키워드, #6 잠금화면 보안, #7 내비·배달 진행률, #8 앱별 강조색)
    val idleDoubleTapAction: String = "camera", // "none" | "recent_missed" | "torch" | "sound_toggle" | "camera" | "preview"
    val idleLongPressAction: String = "torch",  // "none" | "recent_missed" | "torch" | "sound_toggle" | "camera" | "preview"
    val idleSwipeDownAction: String = "recent_missed", // "none" | "recent_missed" | "torch" | "sound_toggle" | "camera" | "preview"
    val hapticEnabled: Boolean = true,
    val hapticStrength: String = "strong",      // "light" | "medium" | "strong"
    val scheduleEnabled: Boolean = false,
    val scheduleStartHour: Int = 23,
    val scheduleEndHour: Int = 7,
    val scheduleAutoSaver: Boolean = true,
    val schedulePriorityOnly: Boolean = true,
    val vipKeywords: String = "가족,엄마,아빠,배달,도착,입금",
    val vipAutoExpand: Boolean = true,
    val lockscreenMode: String = "icon_only",  // "normal" | "icon_only" | "hide"
    val showProgressSummary: Boolean = true,
    val appAccentColors: Map<String, String> = emptyMap(),

    // PIP 비디오·음악 재생 중 오디오 이퀄라이저 노치 고정
    val pinActiveAudioEq: Boolean = true,

    // 첫 실행 안내/투어/언어/영상 배속
    val onboardingCompleted: Boolean = false,
    val featureTourCompleted: Boolean = false,
    val appLanguage: String = "auto",          // "auto" | "ko" | "en"
    val videoSpeedPct: Int = 100,              // 75 | 100 | 125 | 150 | 200

    // 삼성 시스템 상단 팝업(헤드업) 원클릭 숨김 (WRITE_SECURE_SETTINGS)
    val suppressSystemHeadsUp: Boolean = false,
)

object SpotPrefs {
    private const val PREF_NAME = "spot_open_prefs"
    private const val KEY_EXCLUDED = "excluded_packages"
    private const val KEY_ACCENT_MAP = "app_accent_colors_json"
    private const val KEY_MUTED_PREFIX = "muted_until_"

    fun load(context: Context): SpotConfig {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val base = SpotConfig()
        val excluded = sp.getStringSet(KEY_EXCLUDED, emptySet())?.toSet() ?: emptySet()
        val accentMap = loadAccentMap(sp.getString(KEY_ACCENT_MAP, "{}") ?: "{}")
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
            colorMode = sp.getString("color_mode", base.colorMode) ?: base.colorMode,
            offsetXDp = sp.getInt("offset_x_dp", base.offsetXDp),
            offsetYDp = sp.getInt("offset_y_dp", base.offsetYDp),
            widthDeltaDp = sp.getInt("width_delta_dp", base.widthDeltaDp),
            heightDeltaDp = sp.getInt("height_delta_dp", base.heightDeltaDp),
            cornerRadiusPct = sp.getInt("corner_radius_pct", base.cornerRadiusPct),
            maxWidthPct = sp.getInt("max_width_pct", base.maxWidthPct),
            lockscreenAppsEnabled = sp.getBoolean("lockscreen_apps_enabled", base.lockscreenAppsEnabled),
            samsungNowBarCompat = sp.getBoolean("samsung_now_bar_compat", base.samsungNowBarCompat),
            labBurnInShift = sp.getBoolean("lab_burn_in_shift", base.labBurnInShift),
            labAutoHideLandscape = sp.getBoolean("lab_auto_hide_landscape", base.labAutoHideLandscape),
            labSpamCooldownSec = sp.getInt("lab_spam_cooldown_sec", base.labSpamCooldownSec),
            labPassThroughIdle = sp.getBoolean("lab_pass_through_idle", base.labPassThroughIdle),
            labEcoBatterySaver = sp.getBoolean("lab_eco_battery_saver", base.labEcoBatterySaver),
            labAutoCollapseSec = sp.getInt("lab_auto_collapse_sec", base.labAutoCollapseSec).coerceIn(0, 60),
            labStrictPrivacy = sp.getBoolean("lab_strict_privacy", base.labStrictPrivacy),
            inlineReplyEnabled = sp.getBoolean("inline_reply_enabled", base.inlineReplyEnabled),
            showLiveCallTimer = sp.getBoolean("show_live_call_timer", base.showLiveCallTimer),
            showLiveRecording = sp.getBoolean("show_live_recording", base.showLiveRecording),
            showLiveFlashlight = sp.getBoolean("show_live_flashlight", base.showLiveFlashlight),
            showLiveHotspot = sp.getBoolean("show_live_hotspot", base.showLiveHotspot),
            swipeAction = sp.getString("swipe_action", base.swipeAction) ?: base.swipeAction,
            longPressAction = sp.getString("long_press_action", base.longPressAction) ?: base.longPressAction,
            excludedPackages = excluded,
            overallBatterySaver = sp.getBoolean("overall_battery_saver", base.overallBatterySaver),
            followSystemPowerSave = sp.getBoolean("follow_system_power_save", base.followSystemPowerSave),
            idleDoubleTapAction = sp.getString("idle_double_tap_action", base.idleDoubleTapAction) ?: base.idleDoubleTapAction,
            idleLongPressAction = sp.getString("idle_long_press_action", base.idleLongPressAction) ?: base.idleLongPressAction,
            idleSwipeDownAction = sp.getString("idle_swipe_down_action", base.idleSwipeDownAction) ?: base.idleSwipeDownAction,
            hapticEnabled = sp.getBoolean("haptic_enabled", base.hapticEnabled),
            hapticStrength = sp.getString("haptic_strength", base.hapticStrength) ?: base.hapticStrength,
            scheduleEnabled = sp.getBoolean("schedule_enabled", base.scheduleEnabled),
            scheduleStartHour = sp.getInt("schedule_start_hour", base.scheduleStartHour).coerceIn(0, 23),
            scheduleEndHour = sp.getInt("schedule_end_hour", base.scheduleEndHour).coerceIn(0, 23),
            scheduleAutoSaver = sp.getBoolean("schedule_auto_saver", base.scheduleAutoSaver),
            schedulePriorityOnly = sp.getBoolean("schedule_priority_only", base.schedulePriorityOnly),
            vipKeywords = sp.getString("vip_keywords", base.vipKeywords) ?: base.vipKeywords,
            vipAutoExpand = sp.getBoolean("vip_auto_expand", base.vipAutoExpand),
            lockscreenMode = sp.getString("lockscreen_mode", base.lockscreenMode) ?: base.lockscreenMode,
            showProgressSummary = sp.getBoolean("show_progress_summary", base.showProgressSummary),
            appAccentColors = accentMap,
            pinActiveAudioEq = sp.getBoolean("pin_active_audio_eq", base.pinActiveAudioEq),
            onboardingCompleted = sp.getBoolean("onboarding_completed", base.onboardingCompleted),
            featureTourCompleted = sp.getBoolean("feature_tour_completed", base.featureTourCompleted),
            appLanguage = sp.getString("app_language", base.appLanguage) ?: base.appLanguage,
            videoSpeedPct = sp.getInt("video_speed_pct", base.videoSpeedPct).coerceIn(50, 250),
            suppressSystemHeadsUp = sp.getBoolean("suppress_system_heads_up", base.suppressSystemHeadsUp),
        )
    }

    fun isInQuietSchedule(cfg: SpotConfig): Boolean {
        if (!cfg.scheduleEnabled) return false
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val start = cfg.scheduleStartHour.coerceIn(0, 23)
        val end = cfg.scheduleEndHour.coerceIn(0, 23)
        return when {
            start == end -> false
            start < end -> hour in start until end
            else -> hour >= start || hour < end
        }
    }

    fun isBatterySaverActive(context: Context, cfg: SpotConfig = load(context)): Boolean {
        if (cfg.overallBatterySaver) return true
        if (cfg.scheduleAutoSaver && isInQuietSchedule(cfg)) return true
        if (cfg.followSystemPowerSave) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isPowerSaveMode == true) return true
        }
        return false
    }

    fun saveBoolean(context: Context, key: String, value: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(key, value).apply()
    }

    fun saveInt(context: Context, key: String, value: Int) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putInt(key, value).apply()
    }

    fun saveString(context: Context, key: String, value: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(key, value).apply()
    }

    fun setPackageExcluded(context: Context, pkg: String, excluded: Boolean) {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val next = (sp.getStringSet(KEY_EXCLUDED, emptySet()) ?: emptySet()).toMutableSet()
        if (excluded) next.add(pkg) else next.remove(pkg)
        sp.edit().putStringSet(KEY_EXCLUDED, next).apply()
    }

    fun clearExcludedPackages(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_EXCLUDED, emptySet()).apply()
    }

    fun setAppAccentColor(context: Context, pkg: String, hexColor: String?) {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val map = loadAccentMap(sp.getString(KEY_ACCENT_MAP, "{}") ?: "{}").toMutableMap()
        if (hexColor.isNullOrBlank()) {
            map.remove(pkg)
        } else {
            map[pkg] = hexColor
        }
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        sp.edit().putString(KEY_ACCENT_MAP, obj.toString()).apply()
    }

    private fun loadAccentMap(raw: String): Map<String, String> {
        return runCatching {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, String>()
            val iter = obj.keys()
            while (iter.hasNext()) {
                val key = iter.next()
                val value = obj.optString(key).trim()
                if (key.isNotEmpty() && Regex("^#[0-9A-Fa-f]{6}$").matches(value)) {
                    result[key] = value
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun mutePackageForMs(context: Context, pkg: String, durationMs: Long) {
        val until = System.currentTimeMillis() + durationMs
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putLong(KEY_MUTED_PREFIX + pkg, until).apply()
    }

    fun isPackageTemporarilyMuted(context: Context, pkg: String): Boolean {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val until = sp.getLong(KEY_MUTED_PREFIX + pkg, 0L)
        if (until == 0L) return false
        if (System.currentTimeMillis() >= until) {
            sp.edit().remove(KEY_MUTED_PREFIX + pkg).apply()
            return false
        }
        return true
    }

    fun exportJson(context: Context): String {
        val cfg = load(context)
        val excludedArr = JSONArray()
        cfg.excludedPackages.sorted().forEach { excludedArr.put(it) }
        val accentObj = JSONObject()
        cfg.appAccentColors.forEach { (k, v) -> accentObj.put(k, v) }
        return JSONObject().apply {
            put("app", "SpotOpen")
            put("schemaVersion", 3)
            put("enabled", cfg.enabled)
            put("allow_two_popups", cfg.allowTwoPopups)
            put("auto_expand_messages", cfg.autoExpandMessages)
            put("hide_when_app_open", cfg.hideWhenAppOpen)
            put("landscape_at_camera", cfg.landscapeAtCamera)
            put("always_show_cutout", cfg.alwaysShowCutout)
            put("show_on_lockscreen", cfg.showOnLockscreen)
            put("hide_when_screen_off", cfg.hideWhenScreenOff)
            put("ignore_persistent", cfg.ignorePersistent)
            put("ignore_in_dnd", cfg.ignoreInDnd)
            put("hide_sensitive_content", cfg.hideSensitiveContent)
            put("notch_style", cfg.notchStyle)
            put("show_bg_actions", cfg.showBackgroundActions)
            put("fast_animation", cfg.fastAnimation)
            put("reverse_order", cfg.reverseOrder)
            put("max_text_lines", cfg.maxTextLines)
            put("color_mode", cfg.colorMode)
            put("show_visualizer", cfg.showVisualizer)
            put("show_music_controls", cfg.showMusicControls)
            put("offset_x_dp", cfg.offsetXDp)
            put("offset_y_dp", cfg.offsetYDp)
            put("width_delta_dp", cfg.widthDeltaDp)
            put("height_delta_dp", cfg.heightDeltaDp)
            put("corner_radius_pct", cfg.cornerRadiusPct)
            put("max_width_pct", cfg.maxWidthPct)
            put("lab_burn_in_shift", cfg.labBurnInShift)
            put("lab_auto_hide_landscape", cfg.labAutoHideLandscape)
            put("lab_spam_cooldown_sec", cfg.labSpamCooldownSec)
            put("lab_pass_through_idle", cfg.labPassThroughIdle)
            put("lab_eco_battery_saver", cfg.labEcoBatterySaver)
            put("lab_auto_collapse_sec", cfg.labAutoCollapseSec)
            put("lab_strict_privacy", cfg.labStrictPrivacy)
            put("inline_reply_enabled", cfg.inlineReplyEnabled)
            put("show_live_call_timer", cfg.showLiveCallTimer)
            put("show_live_recording", cfg.showLiveRecording)
            put("show_live_flashlight", cfg.showLiveFlashlight)
            put("show_live_hotspot", cfg.showLiveHotspot)
            put("swipe_action", cfg.swipeAction)
            put("long_press_action", cfg.longPressAction)
            put("overall_battery_saver", cfg.overallBatterySaver)
            put("follow_system_power_save", cfg.followSystemPowerSave)
            put("idle_double_tap_action", cfg.idleDoubleTapAction)
            put("idle_long_press_action", cfg.idleLongPressAction)
            put("idle_swipe_down_action", cfg.idleSwipeDownAction)
            put("haptic_enabled", cfg.hapticEnabled)
            put("haptic_strength", cfg.hapticStrength)
            put("schedule_enabled", cfg.scheduleEnabled)
            put("schedule_start_hour", cfg.scheduleStartHour)
            put("schedule_end_hour", cfg.scheduleEndHour)
            put("schedule_auto_saver", cfg.scheduleAutoSaver)
            put("schedule_priority_only", cfg.schedulePriorityOnly)
            put("vip_keywords", cfg.vipKeywords)
            put("vip_auto_expand", cfg.vipAutoExpand)
            put("lockscreen_mode", cfg.lockscreenMode)
            put("show_progress_summary", cfg.showProgressSummary)
            put("pin_active_audio_eq", cfg.pinActiveAudioEq)
            put("onboarding_completed", cfg.onboardingCompleted)
            put("feature_tour_completed", cfg.featureTourCompleted)
            put("app_language", cfg.appLanguage)
            put("video_speed_pct", cfg.videoSpeedPct)
            put("suppress_system_heads_up", cfg.suppressSystemHeadsUp)
            put(KEY_ACCENT_MAP, accentObj)
            put(KEY_EXCLUDED, excludedArr)
        }.toString(2)
    }

    fun resetToDefaults(context: Context) {
        val current = load(context)
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().clear()
            .putBoolean("onboarding_completed", current.onboardingCompleted)
            .putBoolean("feature_tour_completed", current.featureTourCompleted)
            .putString("app_language", current.appLanguage)
            .apply()
    }

    fun importJson(context: Context, rawJson: String): Boolean {
        return runCatching {
            val obj = JSONObject(rawJson)
            if (obj.optString("app") != "SpotOpen") return false
            val editor = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            val boolKeys = listOf(
                "enabled", "allow_two_popups", "auto_expand_messages", "hide_when_app_open",
                "landscape_at_camera", "always_show_cutout", "show_on_lockscreen",
                "hide_when_screen_off", "ignore_persistent", "ignore_in_dnd",
                "hide_sensitive_content", "notch_style", "show_bg_actions", "fast_animation",
                "reverse_order", "show_visualizer", "show_music_controls",
                "lab_burn_in_shift", "lab_auto_hide_landscape", "lab_pass_through_idle",
                "lab_eco_battery_saver", "lab_strict_privacy", "inline_reply_enabled",
                "show_live_call_timer", "show_live_recording", "show_live_flashlight",
                "show_live_hotspot", "overall_battery_saver", "follow_system_power_save",
                "haptic_enabled", "schedule_enabled", "schedule_auto_saver",
                "schedule_priority_only", "vip_auto_expand", "show_progress_summary",
                "pin_active_audio_eq", "onboarding_completed", "feature_tour_completed",
                "suppress_system_heads_up",
            )
            boolKeys.forEach { k ->
                if (obj.has(k)) editor.putBoolean(k, obj.optBoolean(k))
            }
            val intKeys = listOf(
                "max_text_lines", "offset_x_dp", "offset_y_dp", "width_delta_dp",
                "height_delta_dp", "corner_radius_pct", "max_width_pct",
                "lab_spam_cooldown_sec", "lab_auto_collapse_sec",
                "schedule_start_hour", "schedule_end_hour", "video_speed_pct",
            )
            intKeys.forEach { k ->
                if (obj.has(k)) editor.putInt(k, obj.optInt(k))
            }
            val strKeys = listOf(
                "color_mode", "swipe_action", "long_press_action",
                "idle_double_tap_action", "idle_long_press_action", "idle_swipe_down_action",
                "haptic_strength", "vip_keywords", "lockscreen_mode",
                "app_language",
            )
            strKeys.forEach { k ->
                if (obj.has(k)) editor.putString(k, obj.optString(k))
            }
            if (obj.has(KEY_ACCENT_MAP)) {
                val mapObj = obj.optJSONObject(KEY_ACCENT_MAP)
                if (mapObj != null) {
                    editor.putString(KEY_ACCENT_MAP, mapObj.toString())
                }
            }
            if (obj.has(KEY_EXCLUDED)) {
                val arr = obj.optJSONArray(KEY_EXCLUDED)
                val set = mutableSetOf<String>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val pkg = arr.optString(i).trim()
                        if (pkg.isNotEmpty()) set.add(pkg)
                    }
                }
                editor.putStringSet(KEY_EXCLUDED, set)
            }
            editor.apply()
            true
        }.getOrDefault(false)
    }
}

object SystemHeadsUpHelper {
    const val ADB_GRANT_CMD = "adb shell pm grant com.spotopen.s23 android.permission.WRITE_SECURE_SETTINGS"
    private const val HEADS_UP_KEY = "heads_up_notifications_enabled"

    fun hasPermission(context: Context): Boolean {
        return context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun isSystemHeadsUpHidden(context: Context): Boolean {
        return runCatching {
            Settings.Global.getInt(context.contentResolver, HEADS_UP_KEY, 1) == 0
        }.getOrDefault(false)
    }

    fun setUserSuppressEnabled(context: Context, suppress: Boolean): Boolean {
        if (!hasPermission(context)) return false
        val cfg = SpotPrefs.load(context)
        val hideNow = suppress && cfg.enabled
        val ok = applyGlobalHeadsUp(context, !hideNow)
        if (ok) {
            SpotPrefs.saveBoolean(context, "suppress_system_heads_up", suppress)
        }
        return ok
    }

    fun syncWithServiceActive(context: Context) {
        if (!hasPermission(context)) return
        val cfg = SpotPrefs.load(context)
        if (cfg.suppressSystemHeadsUp) {
            applyGlobalHeadsUp(context, !cfg.enabled)
        }
    }

    fun restoreTemporarily(context: Context) {
        if (!hasPermission(context)) return
        if (SpotPrefs.load(context).suppressSystemHeadsUp) {
            applyGlobalHeadsUp(context, true)
        }
    }

    private fun applyGlobalHeadsUp(context: Context, enabled: Boolean): Boolean {
        return runCatching {
            Settings.Global.putInt(context.contentResolver, HEADS_UP_KEY, if (enabled) 1 else 0)
        }.getOrDefault(false)
    }
}
