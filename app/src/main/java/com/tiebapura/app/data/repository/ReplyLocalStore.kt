package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.tiebapura.app.data.model.MemePic
import com.tiebapura.app.data.sync.FavSyncManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * 回复面板本地偏好（对齐鸿蒙 ReplySheet 的最近使用 / 收藏键）：
 * - `REPLY_EMOJI_RECENT`：最近黄豆（源码上限 **10**）；
 * - `REPLY_MEME_RECENT`：最近表情包/本地图（上限 **30**，存完整 url/缩略图/宽高）；
 * - `REPLY_EMOJI_FAVS`：收藏黄豆名（上限 50）。
 */
object ReplyLocalStore {

    private const val PREF = "tp_reply_local"
    private const val KEY_EMOJI_RECENT = "REPLY_EMOJI_RECENT"
    private const val KEY_MEME_RECENT = "REPLY_MEME_RECENT"
    private const val KEY_EMOJI_FAVS = "REPLY_EMOJI_FAVS"

    const val RECENT_EMOJI_CAP = 10
    const val RECENT_MEME_CAP = 30
    const val FAV_EMOJI_CAP = 50

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    private fun readStringArray(key: String): List<String> {
        val raw = prefs?.getString(key, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotEmpty()) out.add(s)
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun writeStringArray(key: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs?.edit()?.putString(key, arr.toString())?.apply()
    }

    fun recentEmojiNames(): List<String> = readStringArray(KEY_EMOJI_RECENT)

    @Synchronized
    fun recordRecentEmoji(name: String) {
        if (name.isEmpty()) return
        val list = recentEmojiNames().toMutableList()
        list.remove(name)
        list.add(0, name)
        while (list.size > RECENT_EMOJI_CAP) list.removeAt(list.size - 1)
        writeStringArray(KEY_EMOJI_RECENT, list)
    }

    fun favoriteEmojiNames(): List<String> = readStringArray(KEY_EMOJI_FAVS)

    @Synchronized
    fun toggleFavoriteEmoji(name: String): Boolean {
        if (name.isEmpty()) return false
        val list = favoriteEmojiNames().toMutableList()
        val added = if (list.contains(name)) {
            list.remove(name)
            false
        } else {
            list.add(0, name)
            while (list.size > FAV_EMOJI_CAP) list.removeAt(list.size - 1)
            true
        }
        writeStringArray(KEY_EMOJI_FAVS, list)
        runCatching { FavSyncManager.notifyDataChanged() }
        return added
    }

    /** 同步引擎写回（本地顺序在前 + 远端新增追加，上限 50）：直写不触发同步观察 */
    @Synchronized
    fun writeFavoriteEmojiNamesForSync(list: List<String>) {
        writeStringArray(KEY_EMOJI_FAVS, list.take(FAV_EMOJI_CAP))
    }

    fun recentMemes(): List<MemePic> {
        val raw = prefs?.getString(KEY_MEME_RECENT, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<MemePic>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url", "")
                if (url.isEmpty()) continue
                out.add(
                    MemePic(
                        picId = o.optString("picId", ""),
                        url = url,
                        thumbnail = o.optString("thumbnail", url),
                        width = o.optInt("width", 0),
                        height = o.optInt("height", 0),
                    ),
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun recordRecentMeme(url: String, thumbnail: String, width: Int, height: Int, picId: String = "") {
        if (url.isEmpty()) return
        val list = recentMemes().toMutableList()
        list.removeAll { it.url == url }
        list.add(0, MemePic(picId = picId, url = url, thumbnail = thumbnail.ifEmpty { url }, width = width, height = height))
        while (list.size > RECENT_MEME_CAP) list.removeAt(list.size - 1)
        val arr = JSONArray()
        for (m in list) {
            arr.put(
                JSONObject()
                    .put("picId", m.picId)
                    .put("url", m.url)
                    .put("thumbnail", m.thumbnail)
                    .put("width", m.width)
                    .put("height", m.height),
            )
        }
        prefs?.edit()?.putString(KEY_MEME_RECENT, arr.toString())?.apply()
    }
}
