package com.tiebapura.app.data.repository

import android.os.Build
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaSession
import org.json.JSONArray
import org.json.JSONObject

/** 全站搜贴结果项（对齐鸿蒙 `GlobalPostResult`，B5） */
data class GlobalPostResult(
    val tid: Long,
    val pid: String = "",
    val forumId: String = "",
    val forumName: String = "",
    val title: String = "",
    /** 正文摘要（截 120 字） */
    val content: String = "",
    /** 发帖/回复时间（秒级时间戳） */
    val createTime: Long = 0L,
    val replyNum: Int = 0,
    val authorId: String = "",
    val authorName: String = "",
    val authorShowName: String = "",
    val authorAvatar: String = "",
) {
    val authorDisplay: String
        get() = authorShowName.ifEmpty { authorName }.ifEmpty { "贴吧用户" }
}

data class GlobalPostSearchPage(
    val list: List<GlobalPostResult>,
    val hasMore: Boolean,
    val page: Int,
)

/**
 * 全站搜贴（M5 B5，对齐鸿蒙 `TiebaService.searchPostGlobalClient`）：
 * `POST https://tiebac.baidu.com/c/s/searchpost`（客户端 form + `tiebaclient!!!` 签名），
 * **不带 `kw`**（带上就是吧内搜索，不带即全吧）；`word=关键词、pn 1基、rn=20、only_thread=1`；
 * 公共参数同 `fetchUserAgreeThreads` 模板 + BDUSS。
 *
 * 响应容错：`post_list` 挂顶层或 data 节点两处都找；`has_more` 缺失按满页推断；
 * 结果字段缺失全容错（仅 tid 必需），content 兼容字符串 / 分段数组（拼 type=0 的 text）。
 */
class GlobalThreadSearchRepository {

    suspend fun searchPostGlobal(keyword: String, page: Int = 1, pageSize: Int = 20): GlobalPostSearchPage {
        val kw = keyword.trim()
        if (kw.isEmpty()) return GlobalPostSearchPage(emptyList(), false, page)
        val cuid = TiebaSession.clientCuid()
        val userId = AuthManager.userId
        val form = linkedMapOf(
            "BDUSS" to AuthManager.bduss.orEmpty(),
            "_client_type" to "2",
            "_client_version" to "12.41.7.1",
            "cuid" to cuid,
            "cuid_galaxy2" to cuid,
            "cuid_gid" to "",
            "from" to "tieba",
            "timestamp" to (System.currentTimeMillis() / 1000).toString(),
            "model" to Build.MODEL,
            "net_type" to "1",
            "word" to kw,
            "pn" to page.coerceAtLeast(1).toString(),
            "rn" to pageSize.coerceAtLeast(1).toString(),
            "only_thread" to "1",
        )
        form["sign"] = Sign.clientSign(form)
        val resp = HttpClient.postForm(
            url = "https://tiebac.baidu.com/c/s/searchpost",
            form = form,
            headers = mapOf(
                "Accept" to "application/json, text/plain, */*",
                "User-Agent" to "tieba/12.41.7.1",
                "Referer" to "https://tieba.baidu.com/",
                "cuid" to cuid,
                "client_user_token" to userId,
            ),
            withCookie = false,
        )
        val trimmed = resp.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("<")) {
            throw IllegalStateException("搜索服务返回异常，请稍后重试")
        }
        val payload = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw IllegalStateException("搜索帖子返回格式异常，请稍后重试")
        }
        val errCode = payload.optInt("no", payload.optInt("error_code", payload.optInt("errno", 0)))
        if (errCode != 0) {
            val msg = payload.optString("error_msg").ifEmpty { payload.optString("error") }
            throw IllegalStateException(msg.ifEmpty { "搜索失败($errCode)，请稍后重试" })
        }
        val data = payload.optJSONObject("data") ?: JSONObject()
        var listNode = payload.optJSONArray("post_list")
        var pageNode = payload.optJSONObject("page")
        if (listNode == null) {
            listNode = data.optJSONArray("post_list")
            pageNode = pageNode ?: data.optJSONObject("page")
        }
        val list = ArrayList<GlobalPostResult>()
        if (listNode != null) {
            for (i in 0 until listNode.length()) {
                mapPost(listNode.optJSONObject(i) ?: continue)?.let { list.add(it) }
            }
        }
        val hasMoreRaw = pageNode?.opt("has_more") ?: pageNode?.opt("hasMore")
        val hasMore = if (hasMoreRaw == null || hasMoreRaw == JSONObject.NULL) {
            list.size >= pageSize.coerceAtLeast(1)
        } else {
            when (val v = hasMoreRaw) {
                is Number -> v.toInt() != 0
                is Boolean -> v
                else -> v.toString().trim().lowercase().let { it == "1" || it == "true" || it == "yes" }
            }
        }
        return GlobalPostSearchPage(list = list, hasMore = hasMore, page = page.coerceAtLeast(1))
    }

    private fun mapPost(o: JSONObject): GlobalPostResult? {
        val tidStr = readString(o, listOf("tid", "thread_id", "id"))
        val tid = tidStr.toLongOrNull() ?: 0L
        if (tid <= 0) return null
        val author = o.optJSONObject("author")
        val authorId = author?.let { readString(it, listOf("id", "user_id", "uid")) }.orEmpty()
            .ifEmpty { readString(o, listOf("author_id", "user_id")) }
        val authorName = author?.let { readString(it, listOf("name")) }.orEmpty()
            .ifEmpty { readString(o, listOf("author_name", "user_name")) }
        val authorShow = author?.let { readString(it, listOf("name_show")) }.orEmpty()
            .ifEmpty { readString(o, listOf("name_show", "author_name_show")) }
        val portrait = author?.let { readString(it, listOf("portrait")) }.orEmpty()
            .ifEmpty { readString(o, listOf("portrait")) }
        return GlobalPostResult(
            tid = tid,
            pid = readString(o, listOf("pid", "post_id")),
            forumId = readString(o, listOf("fid", "forum_id")),
            forumName = readString(o, listOf("fname", "forum_name")),
            title = readString(o, listOf("title")),
            content = readContent(o),
            createTime = readLong(o, listOf("time", "create_time")),
            replyNum = readLong(o, listOf("reply_num", "reply_count")).toInt(),
            authorId = authorId,
            authorName = authorName,
            authorShowName = authorShow,
            authorAvatar = TiebaAvatars.normalizeSources(
                listOf(portrait),
                authorId.toLongOrNull() ?: 0L,
            ),
        )
    }

    /** content 兼容字符串 / 段数组（[{type,text}] 拼 type=0）；统一折叠空白并截 120 字 */
    private fun readContent(o: JSONObject): String {
        val raw = o.opt("content") ?: return ""
        val text = when (raw) {
            is String -> raw
            is JSONArray -> {
                val sb = StringBuilder()
                for (i in 0 until raw.length()) {
                    val seg = raw.optJSONObject(i) ?: continue
                    val type = seg.optInt("type", 0)
                    if (type == 0) sb.append(seg.optString("text"))
                }
                sb.toString()
            }
            else -> ""
        }
        return text.replace(Regex("\\s+"), " ").trim().take(120)
    }

    private fun readString(o: JSONObject, keys: List<String>): String {
        for (k in keys) {
            if (!o.has(k) || o.isNull(k)) continue
            val v = o.opt(k)?.toString().orEmpty().trim()
            if (v.isNotEmpty() && v != "null" && v != "undefined") return v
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
                else -> null
            }
            if (n != null) return n
        }
        return 0L
    }
}
