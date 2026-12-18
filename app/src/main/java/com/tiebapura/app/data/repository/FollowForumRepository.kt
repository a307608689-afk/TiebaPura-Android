package com.tiebapura.app.data.repository

import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaNet
import com.tiebapura.app.data.net.TiebaSession
import org.json.JSONObject

data class FollowForum(
    val forumId: String,
    val forumName: String,
    val level: Int,
    val levelName: String,
    val avatar: String,
    val isSign: Boolean,
    val hotValue: String,
)

data class FollowPage(
    val list: List<FollowForum>,
    val hasMore: Boolean,
    val page: Int,
    val rawLength: Int,
    val rawHead: String,
)

/**
 * 我关注的吧（`c/f/forum/like`，**需登录**）。
 *
 * 协议要点（与鸿蒙 `requestModernApi` + `fetchAllFollowedForums` 同源）：
 * - 表单**不含 BDUSS**，登录态靠 Cookie 注入；带 BDUSS 时服务端忽略 `uid` 恒回本人列表；
 * - `sign = md5(表单按 key 升序拼 key=value… + "tiebaclient!!!")`，小写；
 * - 请求体按 key 升序 URL 编码；响应里 `non-gconforum` 需归一为 `non_gconforum`；
 * - 列表在 `forum_list.non_gconforum` 与 `common_forum_list.non_gconforum` 两处。
 */
class FollowForumRepository {

    suspend fun fetchPage(page: Int = 1, pageSize: Int = 50): FollowPage {
        val form = linkedMapOf(
            "page_no" to page.toString(),
            "page_size" to pageSize.toString(),
            "uid" to "",
            "friend_uid" to "",
            "is_guest" to "0",
            "_client_version" to "11.10.8.6",
            "client_type" to "2",
            "_os_version" to "26",
            "_client_type" to "2",
        )

        val sign = Sign.clientSign(form)
        // 请求体按 key 升序（含 sign），与鸿蒙 encodedPairs 一致
        val body = Sign.query((form + ("sign" to sign)).toSortedMap())

        val raw = HttpClient.postEncoded(
            url = "https://c.tieba.baidu.com/c/f/forum/like",
            body = body,
            headers = mapOf(
                "User-Agent" to "bdtb for Android 11.10.8.6",
                "Accept" to "application/json",
                "Origin" to TiebaNet.BASE,
                "Referer" to "${TiebaNet.BASE}/",
            ),
            withCookie = true,
        )

        val normalized = raw.replace("\"non-gconforum\"", "\"non_gconforum\"")
        val payload = try {
            JSONObject(normalized)
        } catch (e: Exception) {
            throw IllegalStateException("关注吧返回格式异常，请稍后重试")
        }

        val errorCode = payload.opt("error_code")?.toString().orEmpty()
        if (errorCode.isNotEmpty() && errorCode != "0" && errorCode != "null") {
            throw IllegalStateException(payload.optString("error_msg").ifEmpty { "贴吧接口错误 $errorCode" })
        }

        val records = buildList<JSONObject> {
            payload.optJSONObject("forum_list")?.optJSONArray("non_gconforum")?.let { addAll(it.toList()) }
            payload.optJSONObject("common_forum_list")?.optJSONArray("non_gconforum")?.let { addAll(it.toList()) }
        }

        val seen = HashSet<String>()
        val list = ArrayList<FollowForum>(records.size)
        for (o in records) {
            val name = o.optString("name")
            if (name.isEmpty() || !seen.add(name)) continue
            val rawSign = listOf("is_sign", "isSign", "is_signed", "signed", "sign_status", "has_signed")
                .firstOrNull { o.has(it) }
                ?.let { o.opt(it)?.toString().orEmpty() }
                ?: "0"
            list.add(
                FollowForum(
                    forumId = o.optString("id"),
                    forumName = name,
                    level = o.optString("level_id").toIntOrNull()
                        ?: o.optString("vip_level_id").toIntOrNull() ?: 0,
                    levelName = o.optString("level_name"),
                    avatar = listOf("avatar", "forum_avatar", "head_url", "headPic", "pic", "head_pic", "img")
                        .firstOrNull { o.has(it) }
                        ?.let { o.opt(it)?.toString().orEmpty() }
                        .orEmpty(),
                    isSign = rawSign == "1" || rawSign == "true",
                    hotValue = listOf("hot_num", "hotValue", "member_num")
                        .firstOrNull { o.has(it) && !o.opt(it)?.toString().isNullOrEmpty() }
                        ?.let { o.opt(it)?.toString().orEmpty() }
                        ?: o.optString("level_name"),
                ),
            )
        }

        return FollowPage(
            list = list,
            hasMore = payload.opt("has_more")?.toString() == "1",
            page = page,
            rawLength = raw.length,
            rawHead = raw.take(160),
        )
    }

    /**
     * 拉取全量关注吧列表（跨页合并去重）。接口按 50/页分页且顺序与关注时间无关——
     * 只拉第 1 页时，第 51 个之后的关注吧永远不显示（鸿蒙 2026-09-22 实测 65 个关注、
     * 新关注的吧在第 2 页）。上限 10 页 = 500 个；**单页失败用已拉到的部分兜底**
     * （至少第 1 页在列）；第 1 页就失败才把异常抛给调用方。
     */
    suspend fun fetchAll(): List<FollowForum> {
        val seen = HashSet<String>()
        val all = ArrayList<FollowForum>()
        var page = 1
        var hasMore = true
        var lastError: Exception? = null
        while (hasMore && page <= 10) {
            val batch: List<FollowForum> = try {
                val result = fetchPage(page)
                hasMore = result.hasMore && result.list.isNotEmpty()
                lastError = null
                result.list
            } catch (e: Exception) {
                hasMore = false
                lastError = e
                emptyList()
            }
            for (f in batch) if (seen.add(f.forumName)) all.add(f)
            page++
        }
        if (all.isEmpty()) lastError?.let { throw it }
        return all
    }

    /**
     * 取关 / 关注共用请求体构造：POST `c/c/forum/unfavolike`（取关）或 `c/c/forum/like`（关注）。
     * 参数：BDUSS（表单体）+ tbs + fid + _client_version + sign（tiebaclient!!!）；
     * 失败抛 `IllegalStateException`，message 已是人话文案（含 error_msg 与错误码）。
     */
    suspend fun unfollow(forumId: String, forumName: String) =
        toggleFollowLike(forumId, forumName, follow = false, actionLabel = "取消关注")

    suspend fun follow(forumId: String, forumName: String) =
        toggleFollowLike(forumId, forumName, follow = true, actionLabel = "关注")

    private suspend fun toggleFollowLike(forumId: String, forumName: String, follow: Boolean, actionLabel: String) {
        val fid = forumId.trim()
        if (fid.isEmpty()) {
            throw IllegalStateException("缺少贴吧 ID，无法$actionLabel")
        }
        if (!AuthManager.isLoggedIn) {
            throw IllegalStateException("请先登录后再操作")
        }
        val tbs = try {
            TiebaSession.fetchTbs()
        } catch (e: Exception) {
            throw IllegalStateException("$actionLabel 失败：获取凭证失败（${e.message ?: "未知"}）")
        }
        val form = linkedMapOf(
            "BDUSS" to AuthManager.bduss.orEmpty(),
            "tbs" to tbs,
            "fid" to fid,
            "_client_version" to "12.57.4.2",
        )
        form["sign"] = Sign.clientSign(form)
        val url = if (follow) {
            "https://tiebac.baidu.com/c/c/forum/like"
        } else {
            "https://tiebac.baidu.com/c/c/forum/unfavolike"
        }
        val raw = HttpClient.postForm(
            url = url,
            form = form,
            headers = mapOf(
                "Accept" to "application/json, text/plain, */*",
                "User-Agent" to "tieba/12.57.4.2",
                "Referer" to "https://tieba.baidu.com/f?kw=" +
                    java.net.URLEncoder.encode(forumName, "UTF-8"),
            ),
            withCookie = true,
        )
        val payload = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw IllegalStateException("$actionLabel 失败：响应格式异常")
        }
        val errorCode = payload.opt("error_code")?.toString().orEmpty()
        if (errorCode.isNotEmpty() && errorCode != "0" && errorCode != "null") {
            // tbs / 登录态失效：清会话缓存让下一次点击重取
            if (errorCode == "3" || payload.optString("error_msg").contains("tbs")) {
                TiebaSession.clearTbs()
            }
            val msg = payload.optString("error_msg").ifEmpty { payload.optString("error") }
            throw IllegalStateException("$actionLabel 失败：${msg.ifEmpty { "未知错误" }}（$errorCode）")
        }
    }

    /**
     * 按吧名取吧头像（对齐鸿蒙 `fetchForumAvatarByName`，M5 B2 足迹头像补齐）：
     * 1) pb `frs/page` rn=1 的 `data.forum.avatar`；
     * 2) 兜底全站搜吧（精确同名优先，其次首个结果）。
     * 失败返回空串（调用方回落首字兜底）。
     */
    suspend fun fetchForumAvatarByName(forumName: String): String {
        val name = forumName.trim()
        if (name.isEmpty()) return ""
        runCatching {
            val resp = FrsRepository().fetchThreads(name, page = 1)
            val forum = resp.data?.forum
            val raw = forum?.avatar.orEmpty()
            if (raw.isNotEmpty()) {
                val avatar = TiebaAvatars.forumAvatar(listOf(raw), forum?.id ?: 0L)
                if (avatar.isNotEmpty()) return avatar
            }
        }
        runCatching {
            val res = ForumSearchRepository().searchForum(name)
            val exact = res.exact?.takeIf { it.forumName == name }
            val raw = when {
                exact != null && exact.avatar.isNotEmpty() -> exact.avatar
                else -> res.list.firstOrNull { it.forumName == name && it.avatar.isNotEmpty() }?.avatar.orEmpty()
            }
            if (raw.isNotEmpty()) {
                val avatar = TiebaAvatars.normalizeSources(
                    listOf(raw),
                    exact?.forumId?.toLongOrNull() ?: 0L,
                )
                if (avatar.isNotEmpty()) return avatar
            }
        }
        return ""
    }
}

private fun org.json.JSONArray.toList(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
