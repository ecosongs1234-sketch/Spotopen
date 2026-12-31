package com.spotopen.s23.data

import android.content.Context
import java.util.Locale

enum class SpotLang { KO, EN }

object SpotStrings {
    fun resolveLang(context: Context): SpotLang {
        val pref = SpotPrefs.load(context).appLanguage
        return when (pref) {
            "ko" -> SpotLang.KO
            "en" -> SpotLang.EN
            else -> if (Locale.getDefault().language.startsWith("ko")) SpotLang.KO else SpotLang.EN
        }
    }

    fun t(context: Context, ko: String, en: String): String {
        return if (resolveLang(context) == SpotLang.KO) ko else en
    }

    fun isKo(context: Context): Boolean = resolveLang(context) == SpotLang.KO
}
