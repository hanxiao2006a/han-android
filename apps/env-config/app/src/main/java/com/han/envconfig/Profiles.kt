package com.han.envconfig

import android.app.AlarmManager
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

/** 一套环境配置方案：时区 + 模拟定位城市 + 备注 */
data class EnvProfile(
    val name: String,
    val timeZoneId: String,
    val cityName: String,
    val lat: Double,
    val lng: Double,
    val note: String
)

/**
 * 配置方案与原始时区的持久化（SharedPreferences）。
 * 首次修改时区前先把原始时区存下来，方便一键还原。
 */
object ProfileStore {

    private const val PREFS = "envconfig"
    private const val KEY_PROFILES = "profiles_json"
    private const val KEY_ORIGINAL_TZ = "original_timezone"

    fun loadProfiles(context: Context): List<EnvProfile> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        val result = mutableListOf<EnvProfile>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                result.add(
                    EnvProfile(
                        name = o.optString("name"),
                        timeZoneId = o.optString("tz"),
                        cityName = o.optString("city"),
                        lat = o.optDouble("lat"),
                        lng = o.optDouble("lng"),
                        note = o.optString("note")
                    )
                )
            }
        } catch (e: Exception) {
            // 数据损坏时返回空列表，避免崩溃
        }
        return result
    }

    fun saveProfiles(context: Context, profiles: List<EnvProfile>) {
        val arr = JSONArray()
        for (p in profiles) {
            val o = JSONObject()
            o.put("name", p.name)
            o.put("tz", p.timeZoneId)
            o.put("city", p.cityName)
            o.put("lat", p.lat)
            o.put("lng", p.lng)
            o.put("note", p.note)
            arr.put(o)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILES, arr.toString())
            .apply()
    }

    /** 第一次改时区前保存原始时区（只保存一次） */
    fun rememberOriginalTimeZone(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_ORIGINAL_TZ)) {
            prefs.edit().putString(KEY_ORIGINAL_TZ, TimeZone.getDefault().id).apply()
        }
    }

    fun originalTimeZone(context: Context): String? {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ORIGINAL_TZ, null)
    }

    fun clearOriginalTimeZone(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ORIGINAL_TZ)
            .apply()
    }
}

/** 时区设置工具（AlarmManager.setTimeZone，需要 SET_TIME_ZONE 权限） */
object TimeZoneHelper {

    fun currentZoneId(): String = TimeZone.getDefault().id

    fun setTimeZone(context: Context, zoneId: String): Boolean {
        return try {
            ProfileStore.rememberOriginalTimeZone(context)
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.setTimeZone(zoneId)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** 还原到首次修改前保存的原始时区；没有记录时返回 false */
    fun restoreOriginal(context: Context): Boolean {
        val original = ProfileStore.originalTimeZone(context) ?: return false
        return try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.setTimeZone(original)
            ProfileStore.clearOriginalTimeZone(context)
            true
        } catch (e: Exception) {
            false
        }
    }
}
