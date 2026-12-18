package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.model.PersonalThreadItem
import com.tiebapura.app.data.model.decodePersonalList
import com.tiebapura.app.data.model.encodePersonalList
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaSession
import com.tiebapura.app.data.proto.TiebaProtoDecoder
import com.tiebapura.app.data.proto.TiebaProtoSchema
import com.tiebapura.app.data.proto.userPostRequest
import org.json.JSONArray
import org.json.JSONObject

/** 「我的点赞」本地缓存（`tieba_personal_liked_{uid}`，账号隔离） */
object PersonalCache {

    private const val PREF = "tp_personal"
    private const val PREFIX_LIKED = "tieba_personal_liked_"
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    private fun likedKey(uid: String) = "$PREFIX_LIKED$uid"

    fun loadLiked(uid: String): List<PersonalThreadItem> {
        if (uid.trim().isEmpty()) return emptyList()
        return decodePersonalList(prefs?.getString(likedKey(uid.trim()), null))
    }

    fun saveLiked(uid: String, list: List<PersonalThreadItem>) {
        if (uid.trim().isEmpty()) return
        prefs?.edit()?.putString(likedKey(uid.trim()), encodePersonalList(list))?.apply()
    }
}

data class UserAgreePage(
    val list: List<PersonalThreadItem>,
    val hasMore: Boolean,
    val page: Int,
)

/**
 * 个人内容数据源（对齐鸿蒙 `TiebaService.fetchUserContent / fetchUserAgreeThreads`，M5 B2）：
 * - 「我的帖子」：pb `c/u/feed/userpost?cmd=303002`（20/页，`isThread=true` 只取主题帖）；
 * - 「我的点赞」：JSON `POST tiebac/c/u/feed/userAgree`（`tab_id=0`、`pn` 1 基、`rn=20`）。
 */
class PersonalContentRepository {

    /** 我的帖子（pb userpost）：接口错误或格式异常抛人话错误 */
    suspend fun fetchUserPosts(userId: String, page: Int = 1): List<PersonalThreadItem> {
        val uid = userId.trim()
        if (uid.isEmpty()) throw IllegalStateException("缺少用户 ID，无法加载个人内容")
        val uidLong = uid.toLongOrNull()
            ?: throw IllegalStateException("缺少用户 ID，无法加载个人内容")
        val common = TiebaProtoSchema.commonRequest(
            mapOf(
                "_client_type" to 2,
                "_client_version" to "12.41.7.1",
                "_os_version" to "26",
                "model" to Build.MODEL,
                "brand" to Build.BRAND,
                "net_type" to 1,
                "scr_w" to 360,
                "scr_h" to 800,
                "scr_dip" to 1,
                "pversion" to "1.0.3",
                "BDUSS" to (AuthManager.bduss ?: ""),
            ),
        )
        val body = TiebaProtoSchema.userPostRequest(uidLong, page.coerceAtLeast(1), true, common)
        val bytes = HttpClient.postProtoMultipart(
            url = "https://c.tieba.baidu.com/c/u/feed/userpost?cmd=303002",
            body = body,
            headers = mapOf(
                "User-Agent" to "tieba/12.41.7.1",
                "Accept" to "application/octet-stream",
                "X-BD-DATA-TYPE" to "protobuf",
                "Client-Type" to "2",
                "Charset" to "UTF-8",
                "Referer" to "https://tieba.baidu.com/",
            ),
        )
        val err = TiebaProtoDecoder.decodeUserPostError(bytes)
        if (err != null && err.errorCode != 0) {
            throw IllegalStateException(
                err.userMsg.ifEmpty { err.errorMsg }.ifEmpty { "个人内容接口错误 ${err.errorCode}" },
            )
        }
        val posts = TiebaProtoDecoder.decodeUserPostList(bytes)
        val out = ArrayList<PersonalThreadItem>()
        for (p in posts) {
            val tid = (if (p.threadId > 0) p.threadId else p.postId).toString()
            if (tid == "0") continue
            val author = when {
                p.nameShow.isNotEmpty() && !ProfileRepository.isPlaceholderName(p.nameShow) -> p.nameShow
                p.userName.isNotEmpty() -> p.userName
                else -> "贴吧用户"
            }
            out.add(
                PersonalThreadItem(
                    id = (if (p.postId > 0) p.postId else p.threadId).toString(),
                    tid = tid,
                    title = p.title.ifEmpty { "未命名帖子" },
                    forumName = p.forumName.ifEmpty { "贴吧" },
                    forumId = if (p.forumId > 0) p.forumId.toString() else "",
                    author = author,
                    authorId = if (p.userId > 0) p.userId.toString() else "",
                    abstract = p.abstractText,
                    replyNum = p.replyNum,
                    createTime = if (p.createTime > 0) p.createTime.toString() else "",
                    accountId = uid,
                ),
            )
        }
        return out
    }

    /**
     * 我的点赞（JSON userAgree）：
     * form = BDUSS / _client_type=2 / _client_version=12.41.7.1 / cuid / cuid_galaxy2 / cuid_gid='' /
     * from=tieba / timestamp(秒) / model / net_type=1 / tab_id=0 / pn(1基) / rn / sign；
     * 响应容错对齐上游 `parseUserAgreeList`（`<` 开头=登录态失效；错误码多字段；data 嵌套或顶层）。
     */
    suspend fun fetchUserAgreeThreads(page: Int = 1, pageSize: Int = 20): UserAgreePage {
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) throw IllegalStateException("请先登录后再查看点赞")
        val userId = AuthManager.userId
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
            "model" to Build.MODEL,
            "net_type" to "1",
            "tab_id" to "0",
            "pn" to page.coerceAtLeast(1).toString(),
            "rn" to pageSize.coerceAtLeast(1).toString(),
        )
        form["sign"] = Sign.clientSign(form)
        val resp = HttpClient.postForm(
            url = "https://tiebac.baidu.com/c/u/feed/userAgree",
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
        return parseUserAgreeList(resp, userId, page)
    }

    private fun parseUserAgreeList(resp: String, userId: String, page: Int): UserAgreePage {
        val trimmed = resp.trim()
        if (trimmed.startsWith("<")) {
            throw IllegalStateException("点赞接口返回了网页内容，登录态可能已失效，请重新登录")
        }
        val payload = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw IllegalStateException("点赞接口返回格式异常，请稍后重试")
        }
        val errCode = readLong(payload, listOf("error_code", "errorCode", "errno", "no")).toInt()
        if (errCode != 0) {
            val msg = readString(payload, listOf("error_msg", "errorMsg", "errmsg", "error", "message"))
            throw IllegalStateException(msg.ifEmpty { "云端点赞加载失败" })
        }
        val nested = payload.optJSONObject("data")
        val data = nested ?: payload
        val arr = data.optJSONArray("thread_list") ?: data.optJSONArray("list")
        val list = ArrayList<PersonalThreadItem>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val rec = arr.optJSONObject(i) ?: continue
                val author = rec.optJSONObject("author")
                val tid = readString(rec, listOf("tid", "thread_id", "id"))
                if (tid.isEmpty()) continue
                val authorName = if (author != null) {
                    readString(author, listOf("name_show", "name", "user_name")).ifEmpty { "贴吧用户" }
                } else {
                    readString(rec, listOf("author", "author_name")).ifEmpty { "贴吧用户" }
                }
                val authorId = if (author != null) readString(author, listOf("id", "user_id", "uid")) else ""
                list.add(
                    PersonalThreadItem(
                        id = tid,
                        tid = tid,
                        title = readString(rec, listOf("title", "thread_title")).ifEmpty { "未命名帖子" },
                        forumName = readString(rec, listOf("fname", "forum_name")).ifEmpty { "贴吧" },
                        author = authorName,
                        authorId = authorId,
                        abstract = joinAgreeAbstract(rec),
                        replyNum = readLong(rec, listOf("reply_num", "count", "reply_count")).toInt(),
                        createTime = readString(rec, listOf("last_time", "create_time")),
                        accountId = userId,
                    ),
                )
            }
        }
        val hasMore = readLong(data, listOf("has_more", "hasMore")) != 0L
        return UserAgreePage(list = list, hasMore = hasMore, page = page)
    }

    private fun joinAgreeAbstract(rec: JSONObject): String {
        val a = collectTextSegments(rec, "abstract")
        if (a.isNotEmpty()) return a.joinToString(" ")
        return collectTextSegments(rec, "rich_abstract").joinToString(" ")
    }

    private fun collectTextSegments(rec: JSONObject, key: String): List<String> {
        val out = ArrayList<String>()
        val v = rec.opt(key)
        when (v) {
            is JSONArray -> {
                for (i in 0 until v.length()) {
                    val o = v.optJSONObject(i)
                    val text = if (o != null) o.optString("text") else v.optString(i)
                    if (text.isNotEmpty()) out.add(text)
                }
            }
            is String -> if (v.isNotEmpty()) out.add(v)
        }
        return out
    }

    private fun readString(o: JSONObject, keys: List<String>): String {
        for (k in keys) {
            if (o.has(k) && !o.isNull(k)) {
                val s = o.opt(k)?.toString().orEmpty()
                if (s.isNotEmpty() && s != "null") return s
            }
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
}
