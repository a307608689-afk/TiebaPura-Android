package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.tiebapura.app.data.auth.AuthManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * 首页首屏缓存（对齐鸿蒙 `CACHE_TTL.FOLLOW_FEED / THREAD_LIST = 5 分钟`）。
 *
 * 语义是「**命中即秒开，再后台刷新**」，不是「缓存期内不发请求」——
 * 冷启动先拿缓存上屏消除白屏，同时照常请求网络，回来就替换。
 *
 * 只缓存**第一页**（第二页起价值低、体积大）。
 */
object HomeCache {

    private const val PREF = "home_cache"
    /** 旧版无账号维度键（一次性迁移到当前作用域） */
    private const val LEGACY_LIST = "first_page_v1"
    private const val LEGACY_TS = "first_page_ts_v1"

    /** 账号作用域后缀：当前 uid，游客态 `guest`（M5 B1：换号不串首页流） */
    private fun scope(): String = AuthManager.userId.trim().ifEmpty { "guest" }
    private fun keyList(): String = "${LEGACY_LIST}_${scope()}"
    private fun keyTs(): String = "${LEGACY_TS}_${scope()}"
    /**
     * 5 分钟 → **30 分钟**：语义本来就是「先上屏再后台刷新」，缓存旧一点没关系，
     * 但 5 分钟太短 —— 用户隔十几分钟再打开就白屏，而首屏白屏是「慢」的第一印象。
     */
    private const val TTL_MS = 30L * 60 * 1000

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    /**
     * TTL 内返回缓存，否则 null。
     *
     * [allowStale] = true 时忽略 TTL（对齐鸿蒙 `getWithTtlAllowStale`）：冷启动**缓存直出、不自动刷新**，
     * 过期内容也先展示，刷新只由用户下拉 / 换号触发。
     */
    fun load(allowStale: Boolean = false): List<HomeThread>? {
        val p = prefs ?: return null
        var raw = p.getString(keyList(), null)
        var ts = p.getLong(keyTs(), 0)
        if (raw == null) {
            // 旧版无账号维度缓存：迁移到当前作用域（已登录才迁，游客直接沿用旧键但不删除）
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
        if (ts <= 0) return null
        if (!allowStale && System.currentTimeMillis() - ts > TTL_MS) return null
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<HomeThread>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val tid = o.optLong("tid", 0)
                if (tid <= 0) continue
                out.add(
                    HomeThread(
                        tid = tid,
                        postId = o.optString("postId"),
                        title = o.optString("title"),
                        forumId = o.optString("forumId"),
                        forumName = o.optString("forumName"),
                        forumAvatar = o.optString("forumAvatar"),
                        authorName = o.optString("authorName"),
                        authorId = o.optString("authorId"),
                        authorAvatar = o.optString("authorAvatar"),
                        replyNum = o.optInt("replyNum"),
                        likeCount = o.optInt("likeCount"),
                        isLiked = o.optBoolean("isLiked"),
                        abstractText = o.optString("abstractText"),
                        images = readArray(o, "images"),
                        imageThumbs = readArray(o, "imageThumbs"),
                        imageOrigins = readArray(o, "imageOrigins"),
                        createTime = o.optString("createTime"),
                        isTop = o.optBoolean("isTop"),
                        isGood = o.optBoolean("isGood"),
                        sortTs = o.optLong("sortTs"),
                    ),
                )
            }
            out.ifEmpty { null }
        }.getOrNull()
    }

    fun save(list: List<HomeThread>) {
        val p = prefs ?: return
        if (list.isEmpty()) return
        runCatching {
            val arr = JSONArray()
            for (t in list.take(30)) {
                arr.put(
                    JSONObject()
                        .put("tid", t.tid)
                        .put("postId", t.postId)
                        .put("title", t.title)
                        .put("forumId", t.forumId)
                        .put("forumName", t.forumName)
                        .put("forumAvatar", t.forumAvatar)
                        .put("authorName", t.authorName)
                        .put("authorId", t.authorId)
                        .put("authorAvatar", t.authorAvatar)
                        .put("replyNum", t.replyNum)
                        .put("likeCount", t.likeCount)
                        .put("isLiked", t.isLiked)
                        .put("abstractText", t.abstractText)
                        .put("images", JSONArray(t.images))
                        .put("imageThumbs", JSONArray(t.imageThumbs))
                        .put("imageOrigins", JSONArray(t.imageOrigins))
                        .put("createTime", t.createTime)
                        .put("isTop", t.isTop)
                        .put("isGood", t.isGood)
                        .put("sortTs", t.sortTs),
                )
            }
            p.edit()
                .putString(keyList(), arr.toString())
                .putLong(keyTs(), System.currentTimeMillis())
                .apply()
        }
    }

    /** 首页流偏好（仅推荐关注的吧）变更（B10）：清当前作用域首屏缓存，下次冷启动重新拉取 */
    fun clearFeed() {
        prefs?.edit()?.remove(keyList())?.remove(keyTs())?.apply()
    }

    private fun readArray(o: JSONObject, key: String): List<String> {
        val arr = o.optJSONArray(key) ?: return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val v = arr.optString(i)
            if (v.isNotEmpty()) out.add(v)
        }
        return out
    }
}
