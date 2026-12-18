package com.tiebapura.app.data.repository

import android.os.Build
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaSession
import org.json.JSONArray
import org.json.JSONObject

/** 消息里的用户（对齐鸿蒙 `NotifyUser`） */
data class NotifyUser(
    val id: String = "",
    val name: String = "",
    val nameShow: String = "",
    val avatar: String = "",
) {
    fun displayName(): String = nameShow.ifEmpty { name }.ifEmpty { "贴吧用户" }
}

/** 回复我的 / 提到我的 消息（对齐鸿蒙 `NotifyMessage`） */
data class NotifyMessage(
    val id: String,
    /** reply / at */
    val type: String,
    val title: String = "",
    val content: String = "",
    val quoteContent: String = "",
    val time: String = "",
    val threadId: String,
    val postId: String,
    val quotePid: String = "",
    val forumName: String = "",
    val isFloor: Boolean = false,
    val unread: Boolean = false,
    val replyer: NotifyUser = NotifyUser(),
    val quoteUser: NotifyUser? = null,
)

data class NotifyPage(
    val list: List<NotifyMessage>,
    val hasMore: Boolean,
    val page: Int,
)

/**
 * 消息中心数据源（M5 B4，对齐鸿蒙 `TiebaService.fetchReplyMe / fetchAtMe / parseNotifyList`）：
 * `POST https://c.tieba.baidu.com/c/u/feed/replyme | atme`
 * form：`BDUSS + _client_type=2 + _client_version=12.41.7.1 + cuid/cuid_galaxy2/cuid_gid + from=tieba +
 * timestamp + model + net_type=1 + pn(max(1,page) 1基) + sign`（头同 buildClientApiHeaders）。
 * 响应：`data.reply_list | at_list`（或 `data.at_list`/顶层），`page.has_more`（缺失按 `rawList.size>=20` 推断），
 * 字段 `thread_id/post_id/quote_pid/title/content/quote_content/time/fname/is_floor/unread/replyer/quote_user`；
 * threadId 或 postId 为空丢弃。
 */
class MessageRepository {

    suspend fun fetchReplyMe(page: Int): NotifyPage = fetchNotify("reply", page)

    suspend fun fetchAtMe(page: Int): NotifyPage = fetchNotify("at", page)

    private suspend fun fetchNotify(type: String, page: Int): NotifyPage {
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) throw IllegalStateException("请先登录后再查看消息")
        val cuid = TiebaSession.clientCuid()
        val userId = AuthManager.userId
        val form = linkedMapOf(
            "BDUSS" to bduss,
            "_client_type" to "2",
            "_client_version" to "12.41.7.1",
            "cuid" to cuid,
            "cuid_galaxy2" to cuid,
            "cuid_gid" to "",
            "from" to "tieba",
            "timestamp" to (System.currentTimeMillis() / 1000).toString(),
            "model" to Build.MODEL,
            "net_type" to "1",
            "pn" to page.coerceAtLeast(1).toString(),
        )
        form["sign"] = Sign.clientSign(form)
        val url = if (type == "reply") {
            "https://c.tieba.baidu.com/c/u/feed/replyme"
        } else {
            "https://c.tieba.baidu.com/c/u/feed/atme"
        }
        val resp = HttpClient.postForm(
            url = url,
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
                "client_user_token" to userId,
                "force_login" to "true",
            ),
            withCookie = false,
        )
        return parseNotifyList(resp, type, page)
    }

    private fun parseNotifyList(resp: String, type: String, page: Int): NotifyPage {
        val trimmed = resp.trim()
        if (trimmed.startsWith("<")) throw IllegalStateException("消息接口返回了网页内容，登录态可能已失效")
        val payload = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw IllegalStateException("消息接口返回格式异常")
        }
        val errCode = readLong(payload, listOf("error_code", "errorCode", "errno", "no"))
        if (errCode != 0L) {
            val msg = readString(payload, listOf("error_msg", "errorMsg", "errmsg", "error", "message"))
            throw IllegalStateException(msg.ifEmpty { "消息加载失败" })
        }
        val data = payload.optJSONObject("data") ?: payload
        val listKeys = if (type == "reply") listOf("reply_list", "replyList") else listOf("at_list", "atList")
        val rawList = readObjectArray(data, listKeys)
        val pageInfo = data.optJSONObject("page") ?: JSONObject()
        val list = ArrayList<NotifyMessage>()
        for (i in rawList.indices) {
            val raw = rawList[i]
            val replyer = parseNotifyUser(raw, "replyer", optional = false) ?: NotifyUser()
            val quoteUser = if (type == "reply") parseNotifyUser(raw, "quote_user", optional = true) else null
            val threadId = readString(raw, listOf("thread_id", "threadId"))
            val postId = readString(raw, listOf("post_id", "postId"))
            if (threadId.isEmpty() || postId.isEmpty()) continue
            list.add(
                NotifyMessage(
                    id = "${type}_${postId}_$i",
                    type = type,
                    title = stripHtml(raw.optString("title")),
                    content = stripHtml(raw.optString("content")),
                    quoteContent = stripHtml(
                        raw.optString("quote_content").ifEmpty { raw.optString("quoteContent") },
                    ),
                    time = raw.optString("time").ifEmpty { raw.opt("time")?.toString().orEmpty() },
                    threadId = threadId,
                    postId = postId,
                    quotePid = readString(raw, listOf("quote_pid", "quotePid")),
                    forumName = readString(raw, listOf("fname", "forumName")),
                    isFloor = readBooleanLike(raw, listOf("is_floor", "isFloor")),
                    unread = readBooleanLike(raw, listOf("unread")),
                    replyer = replyer,
                    quoteUser = quoteUser,
                ),
            )
        }
        // has_more 兼容 page 内 / data 内、字符串("1"/"true")/数字/布尔；缺失才退化为整页启发式
        var hm: Any? = readFirst(pageInfo, listOf("has_more", "hasMore"))
        if (hm == null) hm = readFirst(data, listOf("has_more", "hasMore"))
        val hasMore = if (hm == null) {
            rawList.size >= 20
        } else {
            val s = hm.toString().trim().lowercase()
            s == "1" || s == "true" || s == "yes"
        }
        return NotifyPage(list = list, hasMore = hasMore, page = page)
    }

    private fun parseNotifyUser(raw: JSONObject, key: String, optional: Boolean): NotifyUser? {
        val r = raw.optJSONObject(key) ?: return if (optional) null else NotifyUser()
        val portrait = readString(r, listOf("portrait", "portraith", "avatar", "avatar_url"))
        val id = readString(r, listOf("id", "user_id", "uid"))
        return NotifyUser(
            id = id,
            name = readString(r, listOf("name", "user_name", "userName")),
            nameShow = readString(r, listOf("name_show", "nameShow", "nickname", "nick_name")),
            avatar = TiebaAvatars.normalizeSources(listOf(portrait), id.toLongOrNull() ?: 0L),
        )
    }

    private fun readBooleanLike(raw: JSONObject, keys: List<String>): Boolean {
        val v = readFirst(raw, keys) ?: return false
        val s = v.toString().trim().lowercase()
        return s == "1" || s == "true" || s == "yes"
    }

    private fun readObjectArray(raw: JSONObject, keys: List<String>): List<JSONObject> {
        val v = readFirst(raw, keys) ?: return emptyList()
        if (v !is JSONArray) return emptyList()
        val out = ArrayList<JSONObject>(v.length())
        for (i in 0 until v.length()) v.optJSONObject(i)?.let { out.add(it) }
        return out
    }

    private fun readFirst(raw: JSONObject, keys: List<String>): Any? {
        for (k in keys) {
            if (raw.has(k) && !raw.isNull(k)) return raw.opt(k)
        }
        return null
    }

    private fun readString(o: JSONObject, keys: List<String>): String {
        for (k in keys) {
            if (!o.has(k) || o.isNull(k)) continue
            val s = o.opt(k)?.toString().orEmpty()
            if (s.isNotEmpty() && s != "null" && s != "undefined") return s.trim()
        }
        return ""
    }

    private fun readLong(o: JSONObject, keys: List<String>): Long {
        for (k in keys) {
            if (!o.has(k) || o.isNull(k)) continue
            val v = o.opt(k)
            val n = when (v) {
                is Number -> v.toLong()
                is String -> v.trim().toLongOrNull()
                is Boolean -> if (v) 1L else 0L
                else -> null
            }
            if (n != null) return n
        }
        return 0L
    }

    /** 对齐鸿蒙 `stripHtml` + `decodeHtmlEntities`：去 script/style/标签 → 解码常见实体 → trim */
    private fun stripHtml(input: String): String {
        if (input.isEmpty()) return ""
        var s = input.replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("<[^>]+>"), "")
        s = decodeEntities(s)
        return s.trim()
    }

    private fun decodeEntities(s: String): String {
        if (!s.contains('&')) return s
        var out = s
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
        // 数字实体 &#123; / &#x1F600;
        out = Regex("&#(\\d+);").replace(out) { m ->
            runCatching { String(Character.toChars(m.groupValues[1].toInt())) }.getOrDefault(m.value)
        }
        out = Regex("&#[xX]([0-9a-fA-F]+);").replace(out) { m ->
            runCatching { String(Character.toChars(m.groupValues[1].toInt(16))) }.getOrDefault(m.value)
        }
        return out
    }
}
