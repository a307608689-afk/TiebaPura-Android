package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.tiebapura.app.data.auth.AuthManager
import org.json.JSONObject

/**
 * 单吧签到状态本地存储（对齐鸿蒙 `ForumSignStore`）：
 *
 * 吧头接口 frs/page 的签到态查询偏重，签到结果统一在此落盘——
 * · 进吧卡据此回显签到态点；吧主页（F-061 吧头）据此回显「已签 N 天」；
 * · 一键签到（批 3）据此过滤「当天已签过的吧」，避免重复请求。
 *
 * key 按「账号 uid + 吧名」隔离，避免多账号切换串状态；
 * date 为北京时间（UTC+8）YYYY-MM-DD —— 贴吧签到按北京时间 0 点重置，
 * 不能跟随设备时区（否则时区不一致时会把「服务端已重置」误判成「今天已签过」）。
 */
object ForumSignStore {

    private const val PREF = "forum_sign_state"
    private const val KEY_PREFIX = "sign_"

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    /** 签到日戳（北京时间 UTC+8） */
    fun todayStamp(): String {
        val beijing = java.util.Date(System.currentTimeMillis() + 8L * 60 * 60 * 1000)
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            time = beijing
        }
        val m = cal.get(java.util.Calendar.MONTH) + 1
        val d = cal.get(java.util.Calendar.DAY_OF_MONTH)
        return "%04d-%02d-%02d".format(cal.get(java.util.Calendar.YEAR), m, d)
    }

    private fun keyOf(forumName: String): String = "$KEY_PREFIX${AuthManager.userId}_$forumName"

    /**
     * 某吧今日签到连续天数（0 = 今日未签到）。仅当记录日期为今天时有效；
     * 天数缺失按 1 兜底（如服务端返回「已经签过」拿不到天数）。
     */
    fun loadSignDays(forumName: String): Int {
        if (forumName.isEmpty()) return 0
        val raw = prefs?.getString(keyOf(forumName), null) ?: return 0
        return parse(raw)
    }

    /** 当前账号下「今日已签到」的吧名集合（一键签到过滤用，避免逐吧查询） */
    fun loadSignedTodaySet(): Set<String> {
        val p = prefs ?: return emptySet()
        val today = todayStamp()
        val uidKey = "${AuthManager.userId}_"
        val out = HashSet<String>()
        p.all.entries.forEach { (k, v) ->
            if (k.startsWith("$KEY_PREFIX$uidKey")) {
                val name = k.removePrefix("$KEY_PREFIX$uidKey")
                if (name.isNotEmpty() && parse(v as? String ?: "") > 0) {
                    out.add(name)
                }
            }
        }
        return out
    }

    /** 写入某吧今日签到记录（天数非法按 1 兜底） */
    fun saveSignDays(forumName: String, days: Int) {
        if (forumName.isEmpty()) return
        val rec = JSONObject().put("date", todayStamp()).put("days", if (days > 0) days else 1)
        prefs?.edit()?.putString(keyOf(forumName), rec.toString())?.apply()
    }

    /** 批量写入（天数未知时按 1 兜底，如官方批量签到结果） */
    fun saveSignDaysBatch(forumNames: Collection<String>, days: Int) {
        forumNames.forEach { saveSignDays(it, days) }
    }

    private fun parse(raw: String): Int {
        if (raw.isEmpty()) return 0
        return runCatching {
            val rec = JSONObject(raw)
            if (rec.optString("date") != todayStamp()) return 0
            val days = rec.optInt("days", 0)
            if (days > 0) days else 1
        }.getOrDefault(0)
    }
}
