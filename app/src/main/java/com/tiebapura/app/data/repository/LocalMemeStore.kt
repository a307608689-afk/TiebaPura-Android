package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.tiebapura.app.data.model.LocalMemeItem
import com.tiebapura.app.data.sync.FavSyncManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本地收藏表情（对齐鸿蒙 `LocalMemeStore`，P4.17/P4.6 源码实况：收藏图片/表情走本地，
 * 不走账号级 `collect` 接口）。
 *
 * B8 对齐：上限 **100**；`importBatch` 按 addedAt 倒序整体重排；`mergeForSync` 本地顺序优先
 * （双端都有仅远端 addedAt 更新时原地更新元数据、位置不动；远端新项按 addedAt 倒序追加尾部）；
 * 用户写操作 `save(notify=true)` 通知 `FavSyncManager.notifyDataChanged()`，同步引擎写回传 `false`
 * 防自触发循环。
 */
object LocalMemeStore {

    private const val PREF = "local_meme_store"
    private const val KEY_ITEMS = "items"
    private const val MAX_COUNT = 100
    private var prefs: SharedPreferences? = null

    /** 写操作版本号（Compose state）：表情面板/管理页可据此刷新 */
    var revision by mutableIntStateOf(0)
        private set

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    private fun ensureInit() {
        if (prefs == null) throw IllegalStateException("LocalMemeStore 未初始化")
    }

    @Synchronized
    fun load(): List<LocalMemeItem> {
        ensureInit()
        val raw = prefs?.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<LocalMemeItem>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url", "")
                if (url.isEmpty()) continue
                out.add(
                    LocalMemeItem(
                        url = url,
                        thumb = o.optString("thumb", url),
                        width = o.optInt("width", 0),
                        height = o.optInt("height", 0),
                        addedAt = o.optLong("addedAt", 0L),
                    ),
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    /**
     * 落盘。`notify=true`（用户操作默认）：通知同步层排 2min 防抖同步；
     * 同步引擎写回（importBatch/mergeForSync）显式传 false。
     */
    @Synchronized
    private fun save(list: List<LocalMemeItem>, notify: Boolean = true) {
        val p = prefs ?: return
        val trimmed = list.take(MAX_COUNT)
        val arr = JSONArray()
        for (it in trimmed) {
            arr.put(
                JSONObject()
                    .put("url", it.url)
                    .put("thumb", it.thumb)
                    .put("width", it.width)
                    .put("height", it.height)
                    .put("addedAt", it.addedAt),
            )
        }
        p.edit().putString(KEY_ITEMS, arr.toString()).apply()
        bumpRevision()
        if (notify) {
            runCatching { FavSyncManager.notifyDataChanged() }
        }
    }

    private fun bumpRevision() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            revision++
        } else {
            mainHandler.post { revision++ }
        }
    }

    /** 新增收藏（同 url 去重 → 置顶，超上限裁剪最旧） */
    @Synchronized
    fun add(item: LocalMemeItem): List<LocalMemeItem> {
        val cur = load().toMutableList()
        cur.removeAll { it.url == item.url }
        cur.add(0, item)
        val next = cur.take(MAX_COUNT)
        save(next)
        return next
    }

    @Synchronized
    fun remove(url: String): List<LocalMemeItem> {
        val cur = load().filter { it.url != url }
        save(cur)
        return cur
    }

    @Synchronized
    fun removeBatch(urls: Collection<String>): List<LocalMemeItem> {
        val set = urls.toSet()
        val cur = load().filter { it.url !in set }
        save(cur)
        return cur
    }

    @Synchronized
    fun reorder(list: List<LocalMemeItem>) {
        save(list)
    }

    fun has(url: String): Boolean = load().any { it.url == url }

    /** 批量导入（备份导入，合并去重）：现有保留，备份新表情追加；按收藏时间倒序，上限 100 裁剪 */
    @Synchronized
    fun importBatch(items: List<LocalMemeItem>): List<LocalMemeItem> {
        val merged = ArrayList<LocalMemeItem>()
        val seen = HashSet<String>()
        for (it in load()) {
            if (it.url.isNotEmpty() && seen.add(it.url)) merged.add(it)
        }
        val now = System.currentTimeMillis()
        for (it in items) {
            if (it.url.isEmpty() || !seen.add(it.url)) continue
            merged.add(
                LocalMemeItem(
                    url = it.url,
                    thumb = it.thumb.ifEmpty { it.url },
                    width = it.width,
                    height = it.height,
                    addedAt = if (it.addedAt != 0L) it.addedAt else now,
                ),
            )
        }
        merged.sortByDescending { it.addedAt }
        val next = merged.take(MAX_COUNT)
        save(next, notify = false)
        return next
    }

    /**
     * 同步合并（WebDAV 双向同步专用，方案 D12：本地顺序优先）。
     * - 远端 url 已存在：仅当远端 addedAt 更新时原地更新元数据（thumb/width/height），位置不动；
     * - 远端 url 不存在：按远端 addedAt 倒序追加到本地末尾；
     * - 上限 100 从尾部裁剪。
     */
    @Synchronized
    fun mergeForSync(remote: List<LocalMemeItem>): List<LocalMemeItem> {
        val local = load().toMutableList()
        val byUrl = HashMap<String, Int>()
        for (i in local.indices) byUrl[local[i].url] = i
        val additions = ArrayList<LocalMemeItem>()
        for (it in remote) {
            if (it.url.isEmpty()) continue
            val idx = byUrl[it.url]
            if (idx != null) {
                val cur = local[idx]
                if (it.addedAt > cur.addedAt) {
                    local[idx] = LocalMemeItem(
                        url = cur.url,
                        thumb = if (it.thumb.isNotEmpty()) it.thumb else cur.thumb,
                        width = it.width,
                        height = it.height,
                        addedAt = it.addedAt,
                    )
                }
            } else {
                byUrl[it.url] = -1
                additions.add(
                    LocalMemeItem(
                        url = it.url,
                        thumb = it.thumb.ifEmpty { it.url },
                        width = it.width,
                        height = it.height,
                        addedAt = it.addedAt,
                    ),
                )
            }
        }
        additions.sortByDescending { it.addedAt }
        val merged = local + additions
        val next = merged.take(MAX_COUNT)
        save(next, notify = false)
        return next
    }
}
