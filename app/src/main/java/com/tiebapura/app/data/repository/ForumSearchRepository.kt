package com.tiebapura.app.data.repository

import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaNet
import org.json.JSONObject

/** 搜吧结果项（字段口径逐条对齐鸿蒙 `mapGlobalForum`） */
data class ForumItem(
    val forumId: String,
    val forumName: String,
    val forumNameShow: String,
    val avatar: String,
    val memberNum: Int,
    val memberNumShow: String,
    val postNum: Int,
    val postNumShow: String,
    val slogan: String,
    val intro: String,
    val hasConcerned: Boolean,
    val isOfficial: Boolean,
)

data class ForumSearchResult(
    val exact: ForumItem?,
    val list: List<ForumItem>,
    val hasMore: Boolean,
    val page: Int,
    val sign: String,
    val rawLength: Int,
    val rawHead: String,
    val blankTypeRisk: Boolean,
)

/**
 * 全站搜吧（PC 网页端点 `/mo/q/search/forum`，**游客态**，不注入登录 Cookie）。
 *
 * 协议（与鸿蒙 `globalSearchGet` 逐字节同源）：
 * - 参数：word / pn / rn / st / tt=1 / subapp_type=pc / _client_type=20
 * - sign = md5(参数按 key 升序拼 key=value... + SEARCH_PC_SECRET)，小写
 * - 请求头：Accept / Referer(f/search/res?ie=utf-8&qw=word) / 移动 UA
 */
class ForumSearchRepository {

    suspend fun searchForum(keyword: String, page: Int = 1, pageSize: Int = 20): ForumSearchResult {
        val word = keyword.trim()
        require(word.isNotEmpty()) { "请输入要搜索的内容" }

        val form = linkedMapOf(
            "word" to word,
            "pn" to maxOf(1, page).toString(),
            "rn" to (if (pageSize <= 0) 20 else pageSize).toString(),
            "st" to TiebaNet.SEARCH_SORT_DEFAULT,
            "tt" to "1",
            "subapp_type" to "pc",
            "_client_type" to "20",
        )
        val sign = Sign.pcSign(form, TiebaNet.SEARCH_PC_SECRET)
        val url = "${TiebaNet.BASE}/mo/q/search/forum?${Sign.query(form)}&sign=$sign"

        val headers = mapOf(
            "Accept" to "application/json, text/plain, */*",
            "Referer" to "${TiebaNet.BASE}/f/search/res?ie=utf-8&qw=${Sign.query(mapOf("qw" to word)).removePrefix("qw=")}",
            "User-Agent" to TiebaNet.UA_MOBILE_WEB,
        )

        var raw = HttpClient.get(url, headers)
        // 风控空结果（success + 空数据 + blank_type:1）：游客态仍被判空时换 UA/指纹通道重试一次
        // （Android 仅 OkHttp 单通道，等价做法：换桌面 UA + no-cache 重发一次，成功且非空则采用）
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
            throw IllegalStateException("搜索贴吧返回格式异常，请稍后重试")
        }

        val errno = payload.num("no", "error_code", "errno")
        if (errno != 0) {
            throw IllegalStateException("搜索贴吧失败($errno)，请稍后重试")
        }

        val data = payload.optJSONObject("data") ?: JSONObject()
        val exact = data.optJSONObject("exactMatch")?.let { mapForum(it) }
        val list = buildList {
            val arr = data.optJSONArray("fuzzyMatch")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { mapForum(it) }?.let { add(it) }
                }
            }
        }

        return ForumSearchResult(
            exact = exact,
            list = list,
            hasMore = data.num("has_more", "hasMore") != 0,
            page = data.num("pn", "current_page").takeIf { it != 0 } ?: page,
            sign = sign,
            rawLength = raw.length,
            rawHead = raw.take(160),
            // 风控空结果标记：success + 空数据（鸿蒙据此换 http 栈重试）
            blankTypeRisk = Regex("\"blank_type\"\\s*:\\s*1").containsMatchIn(raw),
        )
    }

    private fun mapForum(o: JSONObject): ForumItem? {
        val forumName = o.str("forum_name", "forumName", "name")
        if (forumName.isEmpty()) return null

        val memberNum = o.num("concern_num_ori", "member_num", "concernNum")
        val postNum = o.num("post_num_ori", "thread_num", "postNum")
        val memberShow = o.str("concern_num", "concernNumShow", "member_num_show")
        val postShow = o.str("post_num", "postNumShow", "thread_num_show")

        return ForumItem(
            forumId = o.str("forum_id", "forumId", "id"),
            forumName = forumName,
            forumNameShow = o.str("forum_name_show", "forumNameShow").ifEmpty { forumName },
            avatar = o.str("avatar", "head_url", "headPic", "head_pic"),
            memberNum = memberNum,
            memberNumShow = memberShow.ifEmpty { formatCount(memberNum) },
            postNum = postNum,
            postNumShow = postShow.ifEmpty { formatCount(postNum) },
            slogan = o.str("slogan", "desc", "describe"),
            intro = o.str("intro"),
            hasConcerned = o.num("has_concerned", "hasConcerned") != 0,
            isOfficial = o.num("is_official_forum", "isOfficialForum") != 0,
        )
    }

    private fun formatCount(n: Int): String = when {
        n >= 100_000_000 -> "%.1f亿".format(n / 100_000_000.0)
        n >= 10_000 -> "%.1f万".format(n / 10_000.0)
        else -> n.toString()
    }
}

/** 取第一个存在的键（字符串口径：数字/布尔也转成字符串） */
private fun JSONObject.str(vararg keys: String): String {
    for (k in keys) {
        if (has(k) && !isNull(k)) {
            return when (val v = get(k)) {
                is String -> v
                is Number -> v.toString()
                is Boolean -> v.toString()
                else -> ""
            }
        }
    }
    return ""
}

/** 取第一个存在的键（数字口径：字符串数字也解析） */
private fun JSONObject.num(vararg keys: String): Int {
    for (k in keys) {
        if (has(k) && !isNull(k)) {
            return when (val v = get(k)) {
                is Number -> v.toInt()
                is String -> v.toIntOrNull() ?: 0
                else -> 0
            }
        }
    }
    return 0
}
