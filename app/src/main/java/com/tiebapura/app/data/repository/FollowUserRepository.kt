package com.tiebapura.app.data.repository

import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import org.json.JSONObject

/** 关注用户列表项（对齐鸿蒙 `FollowUserItem`；B1 先用总数，B3b 关注列表页复用同一数据源） */
data class FollowUserItem(
    val userId: String,
    val name: String,
    val avatar: String,
    val portrait: String,
    val intro: String,
    val isFriend: Boolean,
    val followTime: Long,
)

data class FollowListResult(
    val list: List<FollowUserItem>,
    val hasMore: Boolean,
    val page: Int,
    val total: Int,
)

/**
 * 关注用户列表（对齐鸿蒙 `TiebaService.fetchFollowUserList`）：
 * `POST https://tiebac.baidu.com/c/u/follow/followList`
 * form：`BDUSS + _client_version=12.57.4.2 + pn(page+1, 1基) + uid + sign`；
 * 响应：`total_follow_num / total`、`follow_list[]`（`id / name_show / name / portrait / intro / has_concerned`）、`has_more`。
 *
 * B1 只用 `fetchFollowUserCount()`（我的页统计）；B3b 关注列表页在此扩展互关/粉丝接口。
 */
class FollowUserRepository {

    suspend fun fetchList(page: Int, pageSize: Int = 20): FollowListResult {
        if (!AuthManager.isLoggedIn) throw IllegalStateException("请先登录后查看关注列表")
        val uid = AuthManager.userId.trim()
        if (uid.isEmpty()) throw IllegalStateException("缺少用户 ID，无法加载关注列表")
        val form = linkedMapOf(
            "BDUSS" to AuthManager.bduss.orEmpty(),
            "_client_version" to "12.57.4.2",
            "pn" to (page + 1).toString(),
            "uid" to uid,
        )
        form["sign"] = Sign.clientSign(form)
        val raw = HttpClient.postForm(
            url = "https://tiebac.baidu.com/c/u/follow/followList",
            form = form,
            headers = mapOf(
                "Accept" to "application/json",
                "User-Agent" to "bdtb for Android 12.57.4.2",
            ),
            withCookie = true,
        )
        if (!raw.trim().startsWith("{")) {
            throw IllegalStateException("关注列表接口返回异常（登录态可能已失效，请重新登录）")
        }
        val payload = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw IllegalStateException("关注列表接口返回异常（登录态可能已失效，请重新登录）")
        }
        val errCode = payload.opt("error_code")?.toString()
            ?: payload.opt("errorCode")?.toString()
            ?: "0"
        if (errCode.isNotEmpty() && errCode != "0" && errCode != "null" && errCode != "undefined") {
            val msg = payload.optString("error_msg").ifEmpty { payload.optString("errorMsg") }
            throw IllegalStateException(msg.ifEmpty { "拉取关注列表失败" })
        }
        val total = payload.optString("total_follow_num").toIntOrNull()
            ?: payload.optString("total").toIntOrNull() ?: 0
        val rawList = payload.optJSONArray("follow_list")
        val list = ArrayList<FollowUserItem>()
        if (rawList != null) {
            for (i in 0 until rawList.length()) {
                val r = rawList.optJSONObject(i) ?: continue
                val rawPortrait = r.optString("portrait").ifEmpty { r.optString("portraith") }.trim()
                val rawShow = r.optString("name_show").trim()
                val rawName = r.optString("name").trim()
                val name = if (rawShow.isNotEmpty() && !ProfileRepository.isPlaceholderName(rawShow)) {
                    rawShow
                } else {
                    rawName.ifEmpty { "贴吧用户" }
                }
                val userId = r.opt("id")?.toString().orEmpty()
                val idNum = userId.toLongOrNull() ?: 0L
                val item = FollowUserItem(
                    userId = userId,
                    name = name,
                    avatar = TiebaAvatars.normalizeSources(listOf(rawPortrait), idNum),
                    portrait = rawPortrait,
                    intro = r.optString("intro").trim(),
                    isFriend = r.opt("has_concerned")?.toString() == "1",
                    followTime = 0L,
                )
                if (item.userId.isNotEmpty() || item.name.isNotEmpty() || item.portrait.isNotEmpty()) {
                    list.add(item)
                }
            }
        }
        return FollowListResult(
            list = list,
            hasMore = payload.opt("has_more")?.toString() == "1",
            page = page,
            total = total,
        )
    }

    /** 当前账号关注用户总数（我的页统计；`total` 缺失回退首页列表条数） */
    suspend fun fetchFollowUserCount(): Int {
        val r = fetchList(0, 1)
        return if (r.total > 0) r.total else r.list.size
    }

    /**
     * 我的粉丝列表（分页），**仅返回互相关注用户**（`has_concerned == '1'`，即我回关了该粉丝）。
     * 对齐鸿蒙 `fetchFollowUserFansList`：`POST c/u/fans/page`（`BDUSS + _client_version=12.57.4.2 + pn(1基) + uid + sign`）；
     * 响应 `page.has_more / page.total_count / user_list[]`；`follow_time`（秒）→ ms。
     */
    suspend fun fetchFansList(page: Int, pageSize: Int = 100): FollowListResult {
        if (!AuthManager.isLoggedIn) throw IllegalStateException("请先登录后查看粉丝列表")
        val uid = AuthManager.userId.trim()
        val form = linkedMapOf(
            "BDUSS" to AuthManager.bduss.orEmpty(),
            "_client_version" to "12.57.4.2",
            "pn" to (page + 1).toString(),
            "uid" to uid,
        )
        form["sign"] = Sign.clientSign(form)
        val raw = HttpClient.postForm(
            url = "https://tiebac.baidu.com/c/u/fans/page",
            form = form,
            headers = mapOf(
                "Accept" to "application/json",
                "User-Agent" to "bdtb for Android 12.57.4.2",
            ),
            withCookie = true,
        )
        if (!raw.trim().startsWith("{")) {
            throw IllegalStateException("粉丝列表接口返回异常（登录态可能已失效，请重新登录）")
        }
        val payload = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw IllegalStateException("粉丝列表接口返回异常（登录态可能已失效，请重新登录）")
        }
        val errCode = payload.opt("error_code")?.toString()
            ?: payload.opt("errorCode")?.toString()
            ?: "0"
        if (errCode.isNotEmpty() && errCode != "0" && errCode != "null" && errCode != "undefined") {
            val msg = payload.optString("error_msg").ifEmpty { payload.optString("errmsg") }
            throw IllegalStateException(msg.ifEmpty { "拉取粉丝列表失败" })
        }
        val pageObj = payload.optJSONObject("page")
        val total = pageObj?.optString("total_count")?.toIntOrNull() ?: 0
        val hasMore = pageObj?.opt("has_more")?.toString() == "1"
        val rawList = payload.optJSONArray("user_list")
        val list = ArrayList<FollowUserItem>()
        if (rawList != null) {
            for (i in 0 until rawList.length()) {
                val r = rawList.optJSONObject(i) ?: continue
                if (r.opt("has_concerned")?.toString() != "1") continue
                val rawPortrait = r.optString("portrait").ifEmpty { r.optString("portraith") }.trim()
                val rawShow = r.optString("name_show").trim()
                val rawName = r.optString("name").trim()
                val name = if (rawShow.isNotEmpty() && !ProfileRepository.isPlaceholderName(rawShow)) {
                    rawShow
                } else {
                    rawName.ifEmpty { "贴吧用户" }
                }
                val userId = r.opt("id")?.toString().orEmpty()
                val idNum = userId.toLongOrNull() ?: 0L
                val item = FollowUserItem(
                    userId = userId,
                    name = name,
                    avatar = TiebaAvatars.normalizeSources(listOf(rawPortrait), idNum),
                    portrait = rawPortrait,
                    intro = r.optString("intro").trim(),
                    isFriend = true,
                    followTime = (r.opt("follow_time")?.toString()?.toLongOrNull() ?: 0L) * 1000L,
                )
                if (item.userId.isNotEmpty() || item.name.isNotEmpty() || item.portrait.isNotEmpty()) {
                    list.add(item)
                }
            }
        }
        return FollowListResult(list = list, hasMore = hasMore, page = page, total = total)
    }

    /**
     * 拉取全部互相关注用户：粉丝接口分页循环（页大小 100、上限 10 页），`has_concerned=1` 即互关；
     * 失败返回空数组不阻断主列表（对齐鸿蒙 `fetchMutualUsers`）。
     */
    suspend fun fetchMutualUsers(): List<FollowUserItem> {
        return try {
            val all = ArrayList<FollowUserItem>()
            var page = 0
            var hasMore = true
            while (hasMore && page < 10) {
                val r = fetchFansList(page, 100)
                all.addAll(r.list)
                hasMore = r.hasMore
                page++
            }
            all
        } catch (e: Exception) {
            emptyList()
        }
    }
}
