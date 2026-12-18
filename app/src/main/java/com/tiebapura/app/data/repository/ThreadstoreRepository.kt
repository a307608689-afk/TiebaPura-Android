package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/** 收藏帖子（对齐鸿蒙 PersonalContentItem 字段口径） */
data class FavoriteThread(
    val tid: String,
    val pid: String,
    val title: String,
    val abstractText: String,
    val forumName: String,
    val author: String,
    val authorId: String,
    val replyNum: Int,
    /** threadstore 的 last_time（秒级字符串）；排序时间兜底用 */
    val createTime: String,
    val accountId: String,
)

/** 收藏云同步元数据（按账号隔离持久化）：lastNetAt=最近一次网络同步，fullAt=最近一次全量校正完成 */
data class SyncMeta(
    val lastNetAt: Long = 0L,
    val fullAt: Long = 0L,
)

/**
 * 收藏本地缓存（SharedPreferences）：
 * - `tieba_personal_collected_{accountId}`：云端收藏列表快照（JSON 数组）
 * - `tieba_personal_collected_meta_{accountId}`：同步冷却/全量校正时间戳
 *
 * 秒开语义：进页先读缓存直接渲染，后台静默同步（失败不打扰）。
 */
object FavoriteCache {

    private const val PREF = "favorite_cache"
    private const val KEY_AVATARS = "fav_avatar_urls_v1"
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    private fun keyThreads(accountId: String) = "tieba_personal_collected_$accountId"
    private fun keyMeta(accountId: String) = "tieba_personal_collected_meta_$accountId"

    /** 收藏夹吧头像 URL 持久缓存（吧名 → 归一化 URL；全局，不按账号隔离） */
    fun loadAvatarUrls(): Map<String, String> {
        val p = prefs ?: return emptyMap()
        val raw = p.getString(KEY_AVATARS, null) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            val out = HashMap<String, String>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = o.optString(k, "")
                if (k.isNotEmpty() && v.isNotEmpty()) out[k] = v
            }
            out
        }.getOrDefault(emptyMap())
    }

    fun saveAvatarUrls(map: Map<String, String>) {
        val p = prefs ?: return
        runCatching {
            val o = JSONObject()
            for ((k, v) in map) if (k.isNotEmpty() && v.isNotEmpty()) o.put(k, v)
            p.edit().putString(KEY_AVATARS, o.toString()).apply()
        }
    }

    /** 缓存非空返回列表；无缓存/空数组/解析失败返回 null（对齐 upstream localCacheEmpty 语义） */
    fun loadThreads(accountId: String): List<FavoriteThread>? {
        val p = prefs ?: return null
        if (accountId.isEmpty()) return null
        val raw = p.getString(keyThreads(accountId), null) ?: return null
        if (raw.isEmpty()) return null
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<FavoriteThread>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val tid = o.optString("tid").ifEmpty { o.optString("id") }
                if (tid.isEmpty()) continue
                out.add(
                    FavoriteThread(
                        tid = tid,
                        pid = o.optString("id", tid).ifEmpty { tid },
                        title = o.optString("title"),
                        abstractText = o.optString("abstract"),
                        forumName = o.optString("forumName", "贴吧").ifEmpty { "贴吧" },
                        author = o.optString("author"),
                        authorId = o.optString("authorId"),
                        replyNum = o.optInt("replyNum", 0),
                        createTime = o.optString("createTime"),
                        accountId = accountId,
                    ),
                )
            }
            out.ifEmpty { null }
        }.getOrNull()
    }

    fun saveThreads(accountId: String, list: List<FavoriteThread>) {
        val p = prefs ?: return
        if (accountId.isEmpty()) return
        runCatching {
            val arr = JSONArray()
            for (t in list) {
                arr.put(
                    JSONObject()
                        .put("id", t.pid)
                        .put("tid", t.tid)
                        .put("title", t.title)
                        .put("forumName", t.forumName)
                        .put("author", t.author)
                        .put("authorId", t.authorId)
                        .put("abstract", t.abstractText)
                        .put("replyNum", t.replyNum)
                        .put("createTime", t.createTime)
                        .put("accountId", t.accountId),
                )
            }
            p.edit().putString(keyThreads(accountId), arr.toString()).apply()
        }
    }

    fun loadMeta(accountId: String): SyncMeta {
        val p = prefs ?: return SyncMeta()
        if (accountId.isEmpty()) return SyncMeta()
        val raw = p.getString(keyMeta(accountId), null) ?: return SyncMeta()
        return runCatching {
            val o = JSONObject(raw)
            SyncMeta(
                lastNetAt = o.optLong("lastNetAt", 0L),
                fullAt = o.optLong("fullAt", 0L),
            )
        }.getOrDefault(SyncMeta())
    }

    fun saveMeta(accountId: String, meta: SyncMeta) {
        val p = prefs ?: return
        if (accountId.isEmpty()) return
        runCatching {
            p.edit().putString(
                keyMeta(accountId),
                JSONObject().put("lastNetAt", meta.lastNetAt).put("fullAt", meta.fullAt).toString(),
            ).apply()
        }
    }
}

/**
 * 云端收藏仓库（`c/f/post/threadstore` 拉取 + `c/c/post/rmstore` 取消）。
 *
 * 协议与容错对齐鸿蒙 `TiebaService.fetchCollectedThreadsInternal`：
 * - 缺 STOKEN → 人话错误；响应以 `<` 开头（登录态失效返回网页）→ 提示重新登录；
 * - `error_code / errno / no` 顶层与 `data` 嵌套双重校验；
 * - 列表多级容错：`data.store_thread / store_list / thread_list` 及嵌套对象内 `thread_list/list/post_list`；
 * - 昵称占位时尽力用 ProfileRepository 校准（失败静默、限时 3.5s，不阻塞分页）。
 */
class ThreadstoreRepository {

    private val profileRepo = ProfileRepository()

    suspend fun fetchPage(userId: String, offset: Int = 0, pageSize: Int = 20): List<FavoriteThread> {
        val uid = userId.trim()
        if (uid.isEmpty()) throw IllegalStateException("缺少用户 ID，无法加载云端收藏")
        val stoken = AuthManager.stoken.orEmpty()
        if (stoken.isEmpty()) throw IllegalStateException("当前登录态缺少 STOKEN，请重新登录后再查看收藏")
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) throw IllegalStateException("请先登录后再查看收藏")
        val cuid = TiebaSession.clientCuid()

        val form = linkedMapOf(
            "BDUSS" to bduss,
            "_client_type" to "2",
            "_client_version" to "12.41.7.1",
            "cuid" to cuid,
            "cuid_galaxy2" to cuid,
            "cuid_gid" to "",
            "from" to "tieba",
            "timestamp" to (System.currentTimeMillis() / 1000).toString(),
            "model" to "HarmonyOS",
            "net_type" to "1",
            "rn" to maxOf(1, pageSize).toString(),
            "offset" to maxOf(0, offset).toString(),
            "user_id" to uid,
            "stoken" to stoken,
        )
        form["sign"] = Sign.clientSign(form)
        val raw = HttpClient.postForm(
            url = "https://c.tieba.baidu.com/c/f/post/threadstore",
            form = form,
            headers = mapOf(
                "Accept" to "application/json",
                "User-Agent" to "bdtb for Android 12.41.7.1",
                "Cookie" to "ka=open;CUID=$cuid",
                "cuid" to cuid,
                "cuid_galaxy2" to cuid,
                "cuid_gid" to "",
                "client_type" to "2",
                "Charset" to "UTF-8",
                "client_user_token" to uid,
                "force_login" to "true",
            ),
        )

        val trimmed = raw.trim()
        if (trimmed.startsWith("<")) {
            throw IllegalStateException("收藏接口返回了网页内容，登录态可能已失效，请重新登录")
        }
        val payload = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw IllegalStateException("收藏接口返回格式异常，请稍后重试")
        }
        val data = payload.optJSONObject("data") ?: payload
        val errTop = readNumber(payload, "error_code", "errno", "no")
        val errNested = readNumber(data, "error_code", "errno", "no")
        if (errTop != 0 || errNested != 0) {
            val msg = readString(payload, "error_msg", "errmsg", "error", "message").ifEmpty {
                readString(data, "error_msg", "errmsg", "error", "message")
            }.ifEmpty { "云端收藏加载失败" }
            throw IllegalStateException(msg)
        }

        val arr: JSONArray? = firstArray(
            data,
            payload,
        )
        if (arr == null) return emptyList()

        val collected = ArrayList<FavoriteThread>(arr.length())
        for (i in 0 until arr.length()) {
            val record = arr.optJSONObject(i) ?: continue
            val authorObj = record.optJSONObject("author") ?: JSONObject()
            val tid = readString(record, "thread_id", "tid", "id")
            if (tid.isEmpty()) continue
            collected.add(
                FavoriteThread(
                    tid = tid,
                    pid = tid,
                    title = readString(record, "title", "thread_title").ifEmpty { "未命名帖子" },
                    abstractText = readString(record, "abstract", "content", "post_no_msg", "last_reply_content"),
                    forumName = readString(record, "forum_name", "fname", "forum").ifEmpty { "贴吧" },
                    author = readString(authorObj, "name_show", "name", "user_name").ifEmpty { "贴吧用户" },
                    authorId = readString(authorObj, "id", "user_id", "uid"),
                    replyNum = readNumber(record, "count", "reply_num", "reply_count"),
                    createTime = readString(record, "last_time", "create_time", "collect_time"),
                    accountId = uid,
                ),
            )
        }
        return enrichAuthors(collected)
    }

    /**
     * 批量取消收藏（编辑态批量删除）：按吧名解析一次 fid，逐帖走 rmstore。
     * 返回失败 tid 列表；tbs 获取失败直接抛出（调用方整体回滚）。
     */
    suspend fun removeThreadCollections(forumName: String, tids: List<String>, userId: String): List<String> {
        val failed = ArrayList<String>()
        if (tids.isEmpty()) return failed
        val uid = userId.trim()
        if (uid.isEmpty()) throw IllegalStateException("缺少用户 ID，无法取消收藏")
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) throw IllegalStateException("请先登录后再取消收藏")
        val stoken = AuthManager.stoken.orEmpty()
        if (stoken.isEmpty()) throw IllegalStateException("当前登录态缺少 STOKEN，请重新登录后再取消收藏")
        val tbs = TiebaSession.fetchTbs()
        val fid = resolveForumId(forumName)
        for (tid in tids) {
            val ok = runCatching { removeOne(tid, fid, uid, tbs, bduss, stoken) }.getOrDefault(false)
            if (!ok) failed.add(tid)
        }
        return failed
    }

    private suspend fun removeOne(
        tid: String,
        fid: String,
        uid: String,
        tbs: String,
        bduss: String,
        stoken: String,
    ): Boolean {
        val cuid = TiebaSession.clientCuid()
        val form = linkedMapOf(
            "BDUSS" to bduss,
            "_client_type" to "2",
            "_client_version" to "12.41.7.1",
            "cuid" to cuid,
            "cuid_galaxy2" to cuid,
            "cuid_gid" to "",
            "from" to "tieba",
            "timestamp" to (System.currentTimeMillis() / 1000).toString(),
            "model" to "HarmonyOS",
            "net_type" to "1",
            "tid" to tid,
            "fid" to fid.ifEmpty { "null" },
            "tbs" to tbs,
            "stoken" to stoken,
            "user_id" to uid,
        )
        form["sign"] = Sign.clientSign(form)
        val headers = mapOf(
            "Accept" to "application/json",
            "User-Agent" to "bdtb for Android 12.41.7.1",
            "Cookie" to "ka=open;CUID=$cuid",
            "cuid" to cuid,
            "cuid_galaxy2" to cuid,
            "cuid_gid" to "",
            "client_type" to "2",
            "Charset" to "UTF-8",
            "client_user_token" to uid,
            "force_login" to "true",
        )
        val raw = try {
            HttpClient.postForm("https://tiebac.baidu.com/c/c/post/rmstore", form, headers)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            HttpClient.postForm("https://c.tieba.baidu.com/c/c/post/rmstore", form, headers)
        }
        return isClientApiSuccess(raw)
    }

    private fun resolveForumId(forumName: String): String {
        if (forumName.isEmpty()) return ""
        return runCatching {
            FollowForumCache.load(allowStale = true)
                ?.firstOrNull { it.forumName == forumName }
                ?.forumId
                .orEmpty()
        }.getOrDefault("")
    }

    /** 昵称校准（仅占位昵称触发；失败静默，限时防阻塞分页） */
    private suspend fun enrichAuthors(items: List<FavoriteThread>): List<FavoriteThread> {
        if (items.isEmpty()) return items
        val targets = ArrayList<Pair<Int, Long>>()
        for (i in items.indices) {
            val t = items[i]
            if (isPlaceholderName(t.author)) {
                val uid = t.authorId.toLongOrNull()
                if (uid != null && uid > 0) targets.add(i to uid)
            }
        }
        if (targets.isEmpty()) return items
        val names = withTimeoutOrNull(3500L) {
            val sem = Semaphore(3)
            coroutineScope {
                targets.map { (_, uid) ->
                    async {
                        sem.withPermit {
                            runCatching { profileRepo.fetchUser(uid)?.first }.getOrNull()
                        }
                    }
                }.awaitAll()
            }
        } ?: return items
        val out = items.toMutableList()
        for (i in targets.indices) {
            val name = names[i]
            if (!name.isNullOrBlank()) {
                val idx = targets[i].first
                out[idx] = out[idx].copy(author = name)
            }
        }
        return out
    }

    private fun isPlaceholderName(name: String): Boolean =
        name.isEmpty() || name.startsWith("贴吧用户") || name.startsWith("吧友")

    /** 列表多级容错：data.store_thread/store_list/thread_list → 嵌套对象内 thread_list/store_list/list/post_list */
    private fun firstArray(data: JSONObject, payload: JSONObject): JSONArray? {
        for (key in listOf("store_thread", "store_list", "thread_list")) {
            data.optJSONArray(key)?.let { return it }
        }
        for (key in listOf("store_thread", "store_list")) {
            val nested = data.optJSONObject(key) ?: continue
            for (inner in listOf("thread_list", "store_list", "list", "post_list")) {
                nested.optJSONArray(inner)?.let { return it }
            }
        }
        payload.optJSONArray("store_thread")?.let { return it }
        return null
    }

    private fun readNumber(o: JSONObject, vararg keys: String): Int {
        for (k in keys) {
            if (o.has(k) && !o.isNull(k)) {
                val raw = o.opt(k)
                return when (raw) {
                    is Number -> raw.toInt()
                    is String -> raw.toIntOrNull() ?: 0
                    else -> 0
                }
            }
        }
        return 0
    }

    private fun readString(o: JSONObject, vararg keys: String): String {
        for (k in keys) {
            if (o.has(k) && !o.isNull(k)) {
                val s = o.opt(k)?.toString().orEmpty()
                if (s.isNotEmpty() && s != "null") return s
            }
        }
        return ""
    }

    private fun isClientApiSuccess(rawIn: String): Boolean {
        val raw = rawIn.trim()
        if (raw.isEmpty() || raw.startsWith("<")) return false
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return false
        val hasCode = o.has("error_code") || o.has("errno") || o.has("no")
        if (!hasCode) return false
        if (readNumber(o, "error_code", "errno", "no") != 0) return false
        val err = o.optJSONObject("error") ?: return true
        return readNumber(err, "errno", "error_code", "no") == 0
    }
}
