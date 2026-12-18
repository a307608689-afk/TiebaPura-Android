package com.tiebapura.app.data.repository

import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaNet
import org.json.JSONObject

/** 全站搜人结果项（对齐鸿蒙 `GlobalUserResult`） */
data class GlobalUserResult(
    val userId: String,
    val userName: String,
    val userNickname: String,
    val showName: String,
    val avatar: String,
    val intro: String,
    val fansNum: Int,
    val hasConcerned: Boolean,
)

/** 全站搜人响应（对齐鸿蒙 `GlobalUserSearchData`） */
data class GlobalUserSearchData(
    val exact: GlobalUserResult?,
    val list: List<GlobalUserResult>,
    val hasMore: Boolean,
    val page: Int,
)

/**
 * 全站搜人（PC 网页端点 `/mo/q/search/user`，**游客态**，不注入登录 Cookie）。
 *
 * 协议（与鸿蒙 `searchUserGlobal` / `globalSearchGet` 逐字节同源，与 [ForumSearchRepository] 同构）：
 * - 参数：word / pn / rn / st=1 / tt=1 / subapp_type=pc / _client_type=20
 * - sign = md5(参数按 key 升序拼 key=value... + SEARCH_PC_SECRET)，小写
 * - 响应：data.exactMatch（精确）+ data.fuzzyMatch[]（模糊）+ has_more
 */
class UserSearchRepository {

    suspend fun searchUserGlobal(keyword: String, page: Int = 1, pageSize: Int = 20): GlobalUserSearchData {
        val word = keyword.trim()
        require(word.isNotEmpty()) { "请输入要搜索的用户名" }

        val form = linkedMapOf(
            "word" to word,
            "pn" to maxOf(1, page).toString(),
            "rn" to (if (pageSize <= 0) 20 else pageSize).toString(),
            "st" to "1",
            "tt" to "1",
            "subapp_type" to "pc",
            "_client_type" to "20",
        )
        val sign = Sign.pcSign(form, TiebaNet.SEARCH_PC_SECRET)
        val url = "${TiebaNet.BASE}/mo/q/search/user?${Sign.query(form)}&sign=$sign"
        val headers = mapOf(
            "Accept" to "application/json, text/plain, */*",
            "Referer" to "${TiebaNet.BASE}/f/search/res?ie=utf-8&qw=${Sign.query(mapOf("qw" to word)).removePrefix("qw=")}",
            "User-Agent" to TiebaNet.UA_MOBILE_WEB,
        )

        var raw = HttpClient.get(url, headers)
        // 风控空结果（blank_type:1）：换 UA/指纹通道重试一次（同 ForumSearchRepository）
        if (Regex("\"blank_type\"\\s*:\\s*1").containsMatchIn(raw)) {
            val retried = runCatching {
                HttpClient.get(
                    url,
                    headers + mapOf(
                        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                        "Cache-Control" to "no-cache",
                    ),
                )
            }.getOrNull()
            if (!retried.isNullOrBlank() &&
                (!Regex("\"blank_type\"\\s*:\\s*1").containsMatchIn(retried) || retried.length > raw.length)
            ) {
                raw = retried
            }
        }
        val payload = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw IllegalStateException("搜索用户返回格式异常，请稍后重试")
        }
        val errno = payload.optInt("no", payload.optInt("error_code", payload.optInt("errno", 0)))
        if (errno != 0) {
            val msg = payload.optString("error", "").ifEmpty { payload.optString("error_msg", "") }
            throw IllegalStateException(msg.ifEmpty { "搜索用户失败($errno)，请稍后重试" })
        }

        val data = payload.optJSONObject("data") ?: JSONObject()
        val exact = data.optJSONObject("exactMatch")?.let { mapUser(it) }
        val list = buildList {
            val arr = data.optJSONArray("fuzzyMatch")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { mapUser(it) }?.let { add(it) }
                }
            }
        }
        val hasMore = data.optInt("has_more", data.optInt("hasMore", 1)) != 0
        val pn = data.optInt("pn", data.optInt("current_page", 0)).takeIf { it != 0 } ?: page
        return GlobalUserSearchData(exact = exact, list = list, hasMore = hasMore, page = pn)
    }

    private fun mapUser(o: JSONObject): GlobalUserResult? {
        val userId = readString(o, "id", "user_id", "uid")
        val userName = readString(o, "name", "user_name", "userName")
        val nick = readString(o, "user_nickname", "userNickname", "nickname")
        if (userId.isEmpty() && userName.isEmpty() && nick.isEmpty()) return null
        val show = readString(o, "show_nickname", "showNickname")
        val rawAvatar = readString(o, "portrait", "portraith", "avatar")
        return GlobalUserResult(
            userId = userId,
            userName = userName,
            userNickname = nick,
            showName = show.ifEmpty { nick.ifEmpty { userName } },
            avatar = normalizePortrait(rawAvatar),
            intro = readString(o, "intro"),
            fansNum = o.optInt("fans_num", o.optInt("fansNum", 0)),
            hasConcerned = o.optInt("has_concerned", o.optInt("hasConcerned", 0)) != 0,
        )
    }

    private fun normalizePortrait(raw: String): String {
        val r = raw.trim()
        if (r.isEmpty()) return ""
        return when {
            r.startsWith("http://") || r.startsWith("https://") -> r.replace(Regex("^http://"), "https://")
            r.startsWith("//") -> "https:$r"
            r.startsWith("/") -> "https://tieba.baidu.com$r"
            r.contains("portraith") || r.startsWith("tb.") || (r.contains('.') && r.length > 15) ->
                "https://himg.bdimg.com/sys/portrait/item/$r"
            r.all { it.isDigit() } -> "https://tb.himg.baidu.com/sys/portrait/item/$r"
            else -> "https://himg.bdimg.com/sys/portrait/item/$r"
        }
    }

    private fun readString(o: JSONObject, vararg keys: String): String {
        for (k in keys) {
            if (o.has(k) && !o.isNull(k)) {
                val v = o.opt(k)?.toString().orEmpty().trim()
                if (v.isNotEmpty() && v != "null") return v
            }
        }
        return ""
    }
}
