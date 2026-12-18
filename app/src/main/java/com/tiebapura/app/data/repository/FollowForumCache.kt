package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.tiebapura.app.data.auth.AuthManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * 关注吧列表快照（对齐鸿蒙 `CACHE_TTL.FORUM_LIST` 5 分钟「命中即秒开，再后台刷新」）。
 *
 * 作用：冷启动 / 切 Tab 回来时**先有内容**，不出现整页转圈；
 * 网络回来静默替换（失败也不打扰用户）。
 */
object FollowForumCache {

    private const val PREF = "follow_forum_cache"
    /** 旧版无账号维度键（一次性迁移到当前作用域） */
    private const val LEGACY_LIST = "list_v1"
    private const val LEGACY_TS = "ts_v1"
    private const val TTL_MS = 5L * 60 * 1000

    /** 账号作用域后缀：当前 uid，游客态 `guest`（M5 B1：换号不串关注吧） */
    private fun scope(): String = AuthManager.userId.trim().ifEmpty { "guest" }
    private fun keyList(): String = "${LEGACY_LIST}_${scope()}"
    private fun keyTs(): String = "${LEGACY_TS}_${scope()}"

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    /** TTL 内返回（过期也返回旧值，由调用方决定是否后台刷新）—— 这里给「有就用」语义 */
    fun load(allowStale: Boolean = true): List<FollowForum>? {
        val p = prefs ?: return null
        var raw = p.getString(keyList(), null)
        var ts = p.getLong(keyTs(), 0)
        if (raw == null) {
            val legacy = p.getString(LEGACY_LIST, null)
            if (legacy != null) {
                raw = legacy
                ts = p.getLong(LEGACY_TS, 0)
                if (scope() != "guest") {
                    p.edit().putString(keyList(), legacy).putLong(keyTs(), ts)
                        .remove(LEGACY_LIST).remove(LEGACY_TS).apply()
                }
            }
        }
        if (raw == null) return null
        if (!allowStale && System.currentTimeMillis() - ts > TTL_MS) return null
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<FollowForum>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name")
                if (name.isEmpty()) continue
                out.add(
                    FollowForum(
                        forumId = o.optString("fid"),
                        forumName = name,
                        level = o.optInt("level"),
                        levelName = o.optString("levelName"),
                        avatar = o.optString("avatar"),
                        isSign = o.optBoolean("signed"),
                        hotValue = o.optString("hot"),
                    ),
                )
            }
            out.ifEmpty { null }
        }.getOrNull()
    }

    fun save(list: List<FollowForum>) {
        val p = prefs ?: return
        if (list.isEmpty()) return
        runCatching {
            val arr = JSONArray()
            for (f in list) {
                arr.put(
                    JSONObject()
                        .put("fid", f.forumId)
                        .put("name", f.forumName)
                        .put("level", f.level)
                        .put("levelName", f.levelName)
                        .put("avatar", f.avatar)
                        .put("signed", f.isSign)
                        .put("hot", f.hotValue),
                )
            }
            p.edit().putString(keyList(), arr.toString()).putLong(keyTs(), System.currentTimeMillis()).apply()
        }
    }
}
