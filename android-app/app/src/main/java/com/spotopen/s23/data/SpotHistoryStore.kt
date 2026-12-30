package com.spotopen.s23.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SpotHistoryEntry(
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timeLabel: String,
    val timestamp: Long,
    val accentColor: Int,
    val reason: String,
)

/**
 * 100% 오프라인 로컬 알림 히스토리 저장소 (최근 20건 유지)
 */
object SpotHistoryStore {
    private const val PREF_NAME = "spot_open_history"
    private const val KEY_ITEMS = "items_json"
    private const val MAX_ITEMS = 20

    fun load(context: Context): List<SpotHistoryEntry> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ITEMS, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            val result = mutableListOf<SpotHistoryEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                result.add(
                    SpotHistoryEntry(
                        packageName = o.optString("pkg"),
                        appName = o.optString("app"),
                        title = o.optString("title"),
                        text = o.optString("text"),
                        timeLabel = o.optString("time"),
                        timestamp = o.optLong("ts"),
                        accentColor = o.optInt("accent", 0xFF3B82F6.toInt()),
                        reason = o.optString("reason", "닫음"),
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    fun record(context: Context, entry: SpotHistoryEntry) {
        if (entry.packageName.isBlank() || entry.packageName == context.packageName) return
        val current = load(context).toMutableList()
        // Avoid recording consecutive exact duplicates
        val first = current.firstOrNull()
        if (first != null && first.packageName == entry.packageName && first.title == entry.title && first.text == entry.text) {
            return
        }
        current.add(0, entry)
        val trimmed = if (current.size > MAX_ITEMS) current.subList(0, MAX_ITEMS) else current
        val arr = JSONArray()
        trimmed.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("pkg", item.packageName)
                    put("app", item.appName)
                    put("title", item.title)
                    put("text", item.text)
                    put("time", item.timeLabel)
                    put("ts", item.timestamp)
                    put("accent", item.accentColor)
                    put("reason", item.reason)
                }
            )
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ITEMS, "[]").apply()
    }
}
