package com.spotopen.s23.data

import android.content.Context
import android.graphics.Color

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
    val notchStyle: Boolean = false,
    val showBackgroundActions: Boolean = true,
    val fastAnimation: Boolean = false,
    val reverseOrder: Boolean = false,
    val maxTextLines: Int = 5,
    val defaultColor: Int = Color.parseColor("#000000"),
    val colorMode: String = "default",
    val showVisualizer: Boolean = true,
    val showMusicControls: Boolean = true,
    val offsetXDp: Int = 0,
    val offsetYDp: Int = 6,
    val widthDeltaDp: Int = 0,
    val heightDeltaDp: Int = 0,
    val cornerRadiusPct: Int = 60,
    val maxWidthPct: Int = 96,
    val lockscreenAppsEnabled: Boolean = true,
    val lockscreenBottomMarginDp: Int = 34,
    val lockscreenWidthPct: Int = 58,
    val lockscreenHeightDp: Int = 54,
    val samsungNowBarCompat: Boolean = false,

    // 실험실 (글로벌 리뷰 개선 기능)
    val labBurnInShift: Boolean = true,
    val labAutoHideLandscape: Boolean = true,
    val labSpamCooldownSec: Int = 5,
    val labPassThroughIdle: Boolean = true,
    val labEcoBatterySaver: Boolean = true,
    val labAutoCollapseSec: Int = 5,
    val labStrictPrivacy: Boolean = true,
)

object SpotPrefs {
    private const val PREF_NAME = "spot_open_prefs"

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
            labBurnInShift = sp.getBoolean("lab_burn_in_shift", base.labBurnInShift),
            labAutoHideLandscape = sp.getBoolean("lab_auto_hide_landscape", base.labAutoHideLandscape),
            labSpamCooldownSec = sp.getInt("lab_spam_cooldown_sec", base.labSpamCooldownSec),
            labPassThroughIdle = sp.getBoolean("lab_pass_through_idle", base.labPassThroughIdle),
            labEcoBatterySaver = sp.getBoolean("lab_eco_battery_saver", base.labEcoBatterySaver),
            labAutoCollapseSec = sp.getInt("lab_auto_collapse_sec", base.labAutoCollapseSec),
            labStrictPrivacy = sp.getBoolean("lab_strict_privacy", base.labStrictPrivacy),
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
