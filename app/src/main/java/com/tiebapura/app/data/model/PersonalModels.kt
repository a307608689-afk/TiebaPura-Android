package com.tiebapura.app.data.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * 个人内容 / 浏览历史条目（对齐鸿蒙 `PersonalContentItem`，字段一一对应）：
 * 「我的帖子」「我的点赞」「浏览历史」三处共用。
 */
data class PersonalThreadItem(
    val id: String = "",
    val tid: String = "",
    val title: String = "",
    val forumName: String = "",
    val forumId: String = "",
    val forumAvatar: String = "",
    val author: String = "",
    val authorId: String = "",
    val abstract: String = "",
    val replyNum: Int = 0,
    val createTime: String = "",
    val accountId: String = "",
    /** 浏览时间（毫秒，仅历史仓写入；0 = 老记录无时间戳，不伪造） */
    val visitTime: Long = 0L,
)

internal fun PersonalThreadItem.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("tid", tid)
    .put("title", title)
    .put("forumName", forumName)
    .put("forumId", forumId)
    .put("forumAvatar", forumAvatar)
    .put("author", author)
    .put("authorId", authorId)
    .put("abstract", abstract)
    .put("replyNum", replyNum)
    .put("createTime", createTime)
    .put("accountId", accountId)
    .put("visitTime", visitTime)

internal fun personalItemFromJson(o: JSONObject): PersonalThreadItem = PersonalThreadItem(
    id = o.optString("id"),
    tid = o.optString("tid").trim(),
    title = o.optString("title"),
    forumName = o.optString("forumName"),
    forumId = o.optString("forumId"),
    forumAvatar = o.optString("forumAvatar"),
    author = o.optString("author"),
    authorId = o.optString("authorId"),
    abstract = o.optString("abstract"),
    replyNum = o.optInt("replyNum", 0),
    createTime = o.optString("createTime"),
    accountId = o.optString("accountId"),
    visitTime = o.optLong("visitTime", 0L),
)

internal fun encodePersonalList(list: List<PersonalThreadItem>): String {
    val arr = JSONArray()
    for (item in list) arr.put(item.toJson())
    return arr.toString()
}

internal fun decodePersonalList(raw: String?): List<PersonalThreadItem> {
    if (raw.isNullOrEmpty()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        val out = ArrayList<PersonalThreadItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(personalItemFromJson(o))
        }
        out
    }.getOrDefault(emptyList())
}

/**
 * 时间戳 → 展示文案（对齐鸿蒙 `Constants.formatTime`）：
 * 支持秒级（<1e11 自动 ×1000）与毫秒级；<60s 刚刚 / <1h N 分钟前 / <24h N 小时前 /
 * 当年 `MM-DD HH:mm` / 跨年 `YYYY-MM-DD`；异常/未来时间返回空串。
 */
fun formatPersonalTime(inputMs: Long): String {
    if (inputMs <= 0) return ""
    val ts = if (inputMs < 100_000_000_000L) inputMs * 1000 else inputMs
    val now = System.currentTimeMillis()
    val diff = now - ts
    if (diff < 0) return ""
    if (diff < 60_000) return "刚刚"
    if (diff < 3_600_000) return "${diff / 60_000} 分钟前"
    if (diff < 86_400_000) return "${diff / 3_600_000} 小时前"
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = ts }
    val nowCal = java.util.Calendar.getInstance().apply { timeInMillis = now }
    val mo = String.format("%02d", cal.get(java.util.Calendar.MONTH) + 1)
    val day = String.format("%02d", cal.get(java.util.Calendar.DAY_OF_MONTH))
    val h = String.format("%02d", cal.get(java.util.Calendar.HOUR_OF_DAY))
    val mi = String.format("%02d", cal.get(java.util.Calendar.MINUTE))
    return if (cal.get(java.util.Calendar.YEAR) == nowCal.get(java.util.Calendar.YEAR)) {
        "$mo-$day $h:$mi"
    } else {
        "${cal.get(java.util.Calendar.YEAR)}-$mo-$day"
    }
}
