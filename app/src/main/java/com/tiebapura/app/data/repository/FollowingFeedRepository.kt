package com.tiebapura.app.data.repository

import android.os.Build
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.proto.PbPostInfo
import com.tiebapura.app.data.proto.TiebaProtoDecoder
import com.tiebapura.app.data.proto.TiebaProtoSchema
import com.tiebapura.app.data.proto.userPostRequest
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/** 关注用户（关注动态的作者来源） */
data class FollowUser(
    val userId: String,
    val name: String,
    val avatar: String,
)

/**
 * 关注动态（**关注 tab**，对齐鸿蒙 `fetchFollowingUserFeed`）。
 *
 * 数据源不是「关注的吧」，而是「**关注的用户**」：
 * 1. 取关注用户列表（`c/u/follow/followList`，最多 20 人）；
 * 2. 并发 12 拉每人**最新发帖**（`c/u/feed/userpost`，单人 5s 超时，超时按空处理）；
 * 3. 每人结果**到达即合并**并按发帖时间倒序插入（流式，首屏只等最快的那个）；
 * 4. 作者名/头像直接用关注列表里的值（鸿蒙注释：跳过昵称校准，避免额外 profile 请求）。
 *
 * 注意：**「只推关注吧」是另一个东西**（`FollowFeedStore` + 推荐流开关），别搞混。
 */
class FollowingFeedRepository {

    private val common by lazy {
        TiebaProtoSchema.commonRequest(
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
    }

    /** 关注用户列表（一页 20 人） */
    suspend fun fetchUsers(page: Int = 0, pageSize: Int = 20): List<FollowUser> {
        val form = linkedMapOf(
            "BDUSS" to (AuthManager.bduss ?: ""),
            "_client_version" to "12.57.4.2",
            "pn" to (page + 1).toString(),
            "uid" to "",
        )
        val sign = Sign.clientSign(form)
        val body = Sign.query((form + ("sign" to sign)).toSortedMap())

        val raw = HttpClient.postEncoded(
            url = "https://tiebac.baidu.com/c/u/follow/followList",
            body = body,
            headers = mapOf(
                "User-Agent" to "bdtb for Android 12.57.4.2",
                "Accept" to "application/json",
            ),
            withCookie = true,
        )
        if (!raw.trim().startsWith("{")) return emptyList()
        val payload = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val code = payload.opt("error_code")?.toString().orEmpty()
        if (code.isNotEmpty() && code != "0" && code != "null") return emptyList()

        val arr = payload.optJSONArray("follow_list") ?: return emptyList()
        val out = ArrayList<FollowUser>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val uid = o.jsonStr("user_id", "uid", "id")
            if (uid.isEmpty()) continue
            val show = o.jsonStr("name_show", "nameShow").trim()
            val rawName = o.jsonStr("name", "user_name")
            val name = when {
                show.isNotEmpty() && !isPlaceholder(show) -> show
                rawName.isNotEmpty() -> rawName
                show.isNotEmpty() -> show
                else -> "贴吧用户"
            }
            out.add(
                FollowUser(
                    userId = uid,
                    name = name,
                    avatar = TiebaAvatars.normalizeSources(
                        sources = listOf(
                            o.jsonStr("portrait", "portraith"),
                            o.jsonStr("portraith"),
                        ),
                        id = uid.toLongOrNull() ?: 0L,
                    ),
                ),
            )
        }
        return out.take(pageSize)
    }

    /** 单个用户的最新帖子 */
    suspend fun fetchUserPosts(uid: Long, page: Int = 1): List<PbPostInfo> {
        if (uid <= 0) return emptyList()
        val body = TiebaProtoSchema.userPostRequest(uid, page, isThread = true, common = common)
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
        return TiebaProtoDecoder.decodeUserPostList(bytes)
    }

    /**
     * 聚合：关注用户 → 每人最新一页 → 合并去重 → 按时间倒序；每完成一个人就回调当前全量。
     */
    suspend fun fetchFeed(
        maxUsers: Int = 20,
        concurrency: Int = 12,
        onBatch: (List<HomeThread>) -> Unit = {},
    ): List<HomeThread> {
        val users = runCatching { fetchUsers(0) }.getOrDefault(emptyList())
        if (users.isEmpty()) return emptyList()

        val all = ArrayList<HomeThread>()
        val seen = HashSet<Long>()
        val sem = Semaphore(concurrency)

        coroutineScope {
            val deferred = users.take(maxUsers).map { u ->
                async {
                    sem.withPermit {
                        val posts = runCatching {
                            withTimeout(5000) { fetchUserPosts(u.userId.toLongOrNull() ?: 0L, 1) }
                        }.getOrDefault(emptyList())
                        u to posts
                    }
                }
            }
            for (d in deferred) {
                val (user, posts) = d.await()
                var changed = false
                for (p in posts) {
                    val tid = if (p.threadId > 0) p.threadId else p.postId
                    if (tid <= 0 || !seen.add(tid)) continue
                    all.add(p.toHomeThread(user))
                    changed = true
                }
                if (changed) {
                    onBatch(all.sortedByDescending { it.sortTs })
                }
            }
        }
        return all.sortedByDescending { it.sortTs }
    }

    private fun PbPostInfo.toHomeThread(user: FollowUser): HomeThread {
        val tid = if (threadId > 0) threadId else postId
        return HomeThread(
            tid = tid,
            postId = postId.toString(),
            title = title.ifEmpty { "未命名帖子" },
            forumId = forumId.toString(),
            forumName = forumName.ifEmpty { "贴吧" },
            forumAvatar = "",
            // 关注动态的作者就是关注列表里的人：直接用其昵称/头像（鸿蒙同策略）
            authorName = user.name,
            authorId = user.userId,
            authorAvatar = user.avatar,
            replyNum = replyNum,
            likeCount = agreeNum,
            isLiked = false,
            abstractText = abstractText,
            images = images,
            imageOrigins = imageOrigins,
            createTime = formatShortDate(createTime),
            isTop = false,
            isGood = false,
            sortTs = createTime,
        )
    }

    private fun formatShortDate(tsSec: Long): String {
        if (tsSec <= 0) return ""
        val ms = if (tsSec < 100_000_000_000L) tsSec * 1000 else tsSec
        return java.text.SimpleDateFormat("MM-dd", java.util.Locale.CHINA).format(java.util.Date(ms))
    }

    private fun isPlaceholder(s: String): Boolean =
        s.startsWith("贴吧用户_") || s.startsWith("吧友") || s == "贴吧用户"
}
