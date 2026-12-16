package com.studio.antiinsta

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

data class TimeWindow(
    val startMinutes: Int, // Minutes from midnight (e.g., 17*60 + 15 = 1035 for 5:15 PM)
    val endMinutes: Int    // Minutes from midnight (e.g., 20*60 + 15 = 1215 for 8:15 PM)
) {
    fun contains(currentMinutes: Int): Boolean {
        return if (startMinutes <= endMinutes) {
            currentMinutes in startMinutes until endMinutes
        } else {
            // Handles overnight windows if user ever sets one (e.g. 11:00 PM to 1:00 AM)
            currentMinutes >= startMinutes || currentMinutes < endMinutes
        }
    }

    fun formatRange(): String {
        return "${formatTime(startMinutes)} – ${formatTime(endMinutes)}"
    }

    companion object {
        fun formatTime(totalMinutes: Int): String {
            val hour24 = (totalMinutes / 60) % 24
            val minute = totalMinutes % 60
            val amPm = if (hour24 >= 12) "PM" else "AM"
            val hour12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            return String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
        }
    }
}

data class ManagedAppRule(
    val packageName: String,
    val appLabel: String,
    val windows: MutableList<TimeWindow>
)

object ScheduleManager {
    private const val PREFS_NAME = "anti_insta_prefs"
    private const val KEY_ACTIVE_RULES = "active_rules_json"
    private const val KEY_PENDING_RULES = "pending_rules_json"
    private const val KEY_PENDING_ACTIVATE_AT = "pending_activate_at_ms"
    const val COOLDOWN_MILLIS = 30L * 60L * 1000L // 30 minutes

    private fun defaultJson(): String {
        val root = JSONArray()
        val insta = JSONObject().apply {
            put("packageName", "com.instagram.android")
            put("appLabel", "Instagram")
            val wins = JSONArray()
            wins.put(JSONObject().apply {
                put("start", 17 * 60 + 15) // 5:15 PM
                put("end", 20 * 60 + 15)   // 8:15 PM
            })
            put("windows", wins)
        }
        root.put(insta)
        return root.toString()
    }

    fun applyPendingIfReady(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val activateAt = prefs.getLong(KEY_PENDING_ACTIVATE_AT, 0L)
        val pendingJson = prefs.getString(KEY_PENDING_RULES, null)

        if (activateAt > 0L && pendingJson != null && System.currentTimeMillis() >= activateAt) {
            prefs.edit()
                .putString(KEY_ACTIVE_RULES, pendingJson)
                .remove(KEY_PENDING_RULES)
                .remove(KEY_PENDING_ACTIVATE_AT)
                .apply()
        }
    }

    fun getActiveRules(context: Context): MutableList<ManagedAppRule> {
        applyPendingIfReady(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_ACTIVE_RULES, null) ?: defaultJson().also {
            prefs.edit().putString(KEY_ACTIVE_RULES, it).apply()
        }
        return parseRules(jsonStr)
    }

    fun getEditableRules(context: Context): MutableList<ManagedAppRule> {
        applyPendingIfReady(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pending = prefs.getString(KEY_PENDING_RULES, null)
        return if (pending != null) {
            parseRules(pending)
        } else {
            getActiveRules(context)
        }
    }

    fun queueRuleUpdate(context: Context, updatedRules: List<ManagedAppRule>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = serializeRules(updatedRules)
        val activateAt = System.currentTimeMillis() + COOLDOWN_MILLIS
        prefs.edit()
            .putString(KEY_PENDING_RULES, jsonStr)
            .putLong(KEY_PENDING_ACTIVATE_AT, activateAt)
            .apply()
    }

    fun getRemainingCooldownMillis(context: Context): Long {
        applyPendingIfReady(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val activateAt = prefs.getLong(KEY_PENDING_ACTIVATE_AT, 0L)
        if (activateAt <= 0L) return 0L
        val remaining = activateAt - System.currentTimeMillis()
        return if (remaining > 0L) remaining else 0L
    }

    fun isAppCurrentlyAllowed(context: Context, packageName: String): Boolean {
        val rules = getActiveRules(context)
        val rule = rules.find { it.packageName == packageName } ?: return true

        if (rule.windows.isEmpty()) return false

        val cal = Calendar.getInstance()
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return rule.windows.any { it.contains(nowMinutes) }
    }

    fun getRuleForPackage(context: Context, packageName: String): ManagedAppRule? {
        return getActiveRules(context).find { it.packageName == packageName }
    }

    private fun parseRules(jsonStr: String): MutableList<ManagedAppRule> {
        val result = mutableListOf<ManagedAppRule>()
        val arr = JSONArray(jsonStr)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val pkg = obj.getString("packageName")
            val label = obj.getString("appLabel")
            val winsArr = obj.getJSONArray("windows")
            val windows = mutableListOf<TimeWindow>()
            for (j in 0 until winsArr.length()) {
                val w = winsArr.getJSONObject(j)
                windows.add(TimeWindow(w.getInt("start"), w.getInt("end")))
            }
            result.add(ManagedAppRule(pkg, label, windows))
        }
        return result
    }

    private fun serializeRules(rules: List<ManagedAppRule>): String {
        val arr = JSONArray()
        for (rule in rules) {
            val obj = JSONObject().apply {
                put("packageName", rule.packageName)
                put("appLabel", rule.appLabel)
                val winsArr = JSONArray()
                for (w in rule.windows) {
                    winsArr.put(JSONObject().apply {
                        put("start", w.startMinutes)
                        put("end", w.endMinutes)
                    })
                }
                put("windows", winsArr)
            }
            arr.put(obj)
        }
        return arr.toString()
    }
}
