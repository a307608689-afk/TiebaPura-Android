package com.tiebapura.app.data.repository

import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.proto.TiebaProtoDecoder
import com.tiebapura.app.data.proto.TiebaProtoSchema
import com.tiebapura.app.data.proto.userMuteQueryRequest
import org.json.JSONObject

/** 黑名单条目（对齐鸿蒙 `BlacklistItem`）：`blockFollow/Interact/Chat` 为 null 表示接口未回显（旧通道） */
data class BlacklistItem(
    val userId: String,
    val name: String,
    val avatar: String,
    /** 解禁时间戳（毫秒）；0 = 永久屏蔽 */
    val blackTime: Long = 0L,
    val blockFollow: Boolean? = null,
    val blockInteract: Boolean? = null,
    val blockChat: Boolean? = null,
)

data class BlacklistPage(
    val list: List<BlacklistItem>,
    val hasMore: Boolean,
    val page: Int,
)

/**
 * 黑名单数据源（M5 B3b，对齐鸿蒙 `TiebaService.fetchBlacklist`）：
 * - `page == 0` 优先 JSON `POST tiebac c/u/user/userBlackPage`（官方 App 回显通道，`user_perm_list` 顶层，
 *   带 `perm_list.follow/interact/chat` 三开关，无分页一次返回全部）；
 * - 失败（或 `page > 0`）回退 pb `tiebac c/u/user/userMuteQuery?cmd=303028`（分页，`mute_time` 秒→毫秒，无 perm）。
 *
 * 拉黑 / 解除拉黑写入在 `UserProfileRepository.blockUser / unblockUser`（成功后 bump [revision]）。
 */
object BlacklistRepository {

    /** 黑名单变更广播（拉黑 / 解除拉黑 / 更新屏蔽项后自增；屏蔽设置页据此刷新数量） */
    var revision by mutableIntStateOf(0)
        private set

    fun bumpRevision() {
        revision++
    }

    private fun isPlaceholderName(s: String): Boolean =
        s.isEmpty() || s == "贴吧用户" || s.startsWith("贴吧用户_") || s.startsWith("吧友")

    suspend fun fetchPage(page: Int, pageSize: Int = 20): BlacklistPage {
        if (!AuthManager.isLoggedIn) throw IllegalStateException("请先登录后查看黑名单")
        if (page == 0) {
            runCatching { fetchUserBlackPageItems() }
                .onSuccess { items ->
                    // 新版通道成功即返回（含空列表：空就是真没拉黑人）
                    return BlacklistPage(list = items, hasMore = false, page = 0)
                }
                .onFailure {
                    // 失败回退旧通道 userMuteQuery（不在这里抛错）
                }
        }
        val common = TiebaProtoSchema.commonRequest(
            mapOf(
                "_client_type" to 2,
                "_client_version" to "12.57.4.2",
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
        val request = TiebaProtoSchema.userMuteQueryRequest(page + 1, pageSize, common)
        return try {
            val bytes = HttpClient.postProtoMultipart(
                url = "https://tiebac.baidu.com/c/u/user/userMuteQuery?cmd=303028",
                body = request,
                headers = mapOf(
                    "User-Agent" to "tieba/12.57.4.2",
                    "Accept" to "application/octet-stream",
                    "X-BD-DATA-TYPE" to "protobuf",
                    "Client-Type" to "2",
                    "Charset" to "UTF-8",
                    "Referer" to "https://tieba.baidu.com/",
                ),
            )
            val decoded = TiebaProtoDecoder.decodeUserMuteQueryResponse(bytes)
            if (decoded.errorCode != 0) {
                throw IllegalStateException(decoded.errorMsg.ifEmpty { "黑名单接口错误 ${decoded.errorCode}" })
            }
            val list = ArrayList<BlacklistItem>()
            for (mu in decoded.list) {
                val rawShow = mu.nameShow.trim()
                val rawName = mu.userName.trim()
                val name = if (!isPlaceholderName(rawShow)) {
                    rawShow
                } else {
                    rawName.ifEmpty { "贴吧用户" }
                }
                val muteT = mu.muteTime
                val ts = if (muteT in 1 until 100_000_000_000L) muteT * 1000 else muteT
                val item = BlacklistItem(
                    userId = mu.userId,
                    name = name,
                    avatar = TiebaAvatars.normalizeSources(
                        listOf(mu.portrait),
                        mu.userId.toLongOrNull() ?: 0L,
                    ),
                    blackTime = ts,
                )
                if (item.userId.isNotEmpty() || item.name.isNotEmpty()) list.add(item)
            }
            val hasMore = decoded.hasMore || list.size >= pageSize
            BlacklistPage(list = list, hasMore = hasMore, page = page)
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException(e.message ?: "拉取黑名单失败")
        }
    }

    /** 新版黑名单列表（JSON userBlackPage：BDUSS + _client_version=12.57.4.2 + sign） */
    private suspend fun fetchUserBlackPageItems(): List<BlacklistItem> {
        val form = linkedMapOf(
            "BDUSS" to AuthManager.bduss.orEmpty(),
            "_client_version" to "12.57.4.2",
        )
        form["sign"] = Sign.clientSign(form)
        val resp = HttpClient.postForm(
            url = "https://tiebac.baidu.com/c/u/user/userBlackPage",
            form = form,
            headers = mapOf(
                "User-Agent" to "tieba/12.57.4.2",
                "Accept" to "application/json, text/plain, */*",
                "Referer" to "https://tieba.baidu.com/",
            ),
            withCookie = true,
        )
        val parsed = JSONObject(resp.trim())
        val errCode = parsed.opt("error_code")?.toString()
            ?: parsed.opt("errorCode")?.toString()
            ?: "0"
        val errMsg = parsed.optString("error_msg").ifEmpty { parsed.optString("errmsg") }
        if (errCode.isNotEmpty() && errCode != "0" && errCode != "undefined" && errCode != "null") {
            throw IllegalStateException(errMsg.ifEmpty { "黑名单接口错误 $errCode" })
        }
        // user_perm_list 位于响应顶层（兼容 data 下）
        val rawList = parsed.optJSONArray("user_perm_list")
            ?: parsed.optJSONObject("data")?.optJSONArray("user_perm_list")
        val list = ArrayList<BlacklistItem>()
        if (rawList != null) {
            for (i in 0 until rawList.length()) {
                val r = rawList.optJSONObject(i) ?: continue
                val userId = (r.opt("uid")?.toString() ?: r.opt("user_id")?.toString() ?: "").trim()
                val perm = r.optJSONObject("perm_list")
                val follow = perm?.opt("follow")?.toString() == "1"
                val interact = perm?.opt("interact")?.toString() == "1"
                val chat = perm?.opt("chat")?.toString() == "1"
                val rawNick = (r.opt("name_show")?.toString() ?: r.opt("nick_name_new")?.toString() ?: "").trim()
                val rawName = (r.opt("user_name")?.toString() ?: "").trim()
                val name = if (!isPlaceholderName(rawNick)) {
                    rawNick
                } else {
                    rawName.ifEmpty { "贴吧用户" }
                }
                val portrait = r.opt("portrait")?.toString().orEmpty()
                list.add(
                    BlacklistItem(
                        userId = userId,
                        name = name,
                        avatar = TiebaAvatars.normalizeSources(
                            listOf(portrait),
                            userId.toLongOrNull() ?: 0L,
                        ),
                        blackTime = 0L,
                        blockFollow = follow,
                        blockInteract = interact,
                        blockChat = chat,
                    ),
                )
            }
        }
        return list
    }
}
