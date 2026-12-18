package com.tiebapura.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaSession
import com.tiebapura.app.data.proto.TiebaProtoDecoder
import com.tiebapura.app.data.proto.TiebaProtoSchema
import com.tiebapura.app.data.proto.profileRequest
import com.tiebapura.app.data.proto.setUserBlackRequest
import org.json.JSONArray
import org.json.JSONObject

/** 用户主页资料（对齐鸿蒙 `UserProfileModel`） */
data class UserProfileModel(
    val userId: String,
    val name: String,
    val avatar: String,
    /** 原始 portrait hash（关注/取关接口的操作标识） */
    val portrait: String,
    val intro: String,
    val sex: Int,
    val ip: String,
    val fansNum: Int,
    val concernNum: Int,
    val agreeNum: Int,
    val postCount: Int,
    val isFollowed: Boolean,
)

/** 某用户关注的吧条目（对齐鸿蒙 `UserLikeItem`） */
data class UserLikeItem(
    val forumId: String,
    val forumName: String,
    val avatar: String,
    val postCount: Int,
    val intro: String,
)

data class UserLikePage(
    val list: List<UserLikeItem>,
    val hasMore: Boolean,
    val page: Int,
)

/**
 * 用户主页数据源（M5 B3a，对齐鸿蒙 `TiebaService.fetchUserProfile / followUser / unfollowUser / setUserBlack / fetchUserLikeList`）：
 *
 * - 资料：pb `c/u/user/profile?cmd=303012`（扩展解码 intro/sex/ip/fansNum/concernNum/agreeNum/postCount/isFollowed），
 *   缓存 `user_profile_cache_{uid}`（库 `tp_user_profile`，命中即返回；关注/取关/拉黑成功后 [invalidate]）；
 * - 关注 / 取关：JSON `POST tiebac c/c/user/follow|unfollow`（`BDUSS + portrait + tbs + _client_version=12.57.4.2 + sign`，**以 portrait 为标识**）；
 * - 拉黑：pb `c/c/user/setUserBlack?cmd=309697`（follow/interact/chat：1 屏蔽 / 2 不屏蔽），成功后写 `blacklist_perm_{uid}`；
 * - 关注的吧：JSON `POST c/f/forum/like`（**friend_uid=目标、uid=查看者**、pn 1 基、rn=20）。
 */
class UserProfileRepository {

    companion object {
        private const val PREF = "tp_user_profile"
        private const val PREFIX = "user_profile_cache_"

        @Volatile
        private var prefsRef: SharedPreferences? = null

        fun init(context: Context) {
            if (prefsRef == null) {
                prefsRef = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            }
        }

        private fun prefs(): SharedPreferences? = prefsRef

        private fun key(userId: String) = "$PREFIX$userId"

        /** 关注/取关/拉黑成功后调用：丢弃资料缓存（否则回页显示旧的关注态） */
        fun invalidate(userId: String) {
            val uid = userId.trim()
            if (uid.isEmpty()) return
            prefs()?.edit()?.remove(key(uid))?.apply()
        }

        private fun readCache(userId: String): UserProfileModel? {
            val raw = prefs()?.getString(key(userId), null) ?: return null
            return runCatching {
                val o = JSONObject(raw)
                UserProfileModel(
                    userId = o.optString("userId"),
                    name = o.optString("name"),
                    avatar = o.optString("avatar"),
                    portrait = o.optString("portrait"),
                    intro = o.optString("intro"),
                    sex = o.optInt("sex", 0),
                    ip = o.optString("ip"),
                    fansNum = o.optInt("fansNum", 0),
                    concernNum = o.optInt("concernNum", 0),
                    agreeNum = o.optInt("agreeNum", 0),
                    postCount = o.optInt("postCount", 0),
                    isFollowed = o.optBoolean("isFollowed", false),
                )
            }.getOrNull()
        }

        private fun writeCache(userId: String, p: UserProfileModel) {
            val o = JSONObject()
                .put("userId", p.userId)
                .put("name", p.name)
                .put("avatar", p.avatar)
                .put("portrait", p.portrait)
                .put("intro", p.intro)
                .put("sex", p.sex)
                .put("ip", p.ip)
                .put("fansNum", p.fansNum)
                .put("concernNum", p.concernNum)
                .put("agreeNum", p.agreeNum)
                .put("postCount", p.postCount)
                .put("isFollowed", p.isFollowed)
            prefs()?.edit()?.putString(key(userId), o.toString())?.apply()
        }
    }

    // ------------------------------------------------------------------ 资料

    suspend fun fetchProfile(userId: String, force: Boolean = false): UserProfileModel {
        val uid = userId.trim()
        if (uid.isEmpty()) throw IllegalStateException("缺少用户 ID，无法加载用户资料")
        if (!force) {
            readCache(uid)?.let { return it }
        }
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
        val body = TiebaProtoSchema.profileRequest(uid.toLongOrNull() ?: 0L, 1, common)
        val bytes = HttpClient.postProtoMultipart(
            url = "https://c.tieba.baidu.com/c/u/user/profile?cmd=303012",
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
        val err = TiebaProtoDecoder.decodeProfileError(bytes)
        if (err != null && err.errorCode != 0) {
            throw IllegalStateException(
                err.userMsg.ifEmpty { err.errorMsg }.ifEmpty { "用户资料接口错误 ${err.errorCode}" },
            )
        }
        val stats = TiebaProtoDecoder.decodeProfileStats(bytes)
        val user = stats?.user ?: throw IllegalStateException("未获取到用户资料")
        val rawNameShow = user.nameShow.trim()
        val rawName = user.name.trim()
        var name = if (rawNameShow.isNotEmpty() && !ProfileRepository.isPlaceholderName(rawNameShow)) {
            rawNameShow
        } else {
            rawName
        }
        if (name.isEmpty()) name = "贴吧用户"
        val rawPortrait = user.portrait.trim().ifEmpty { user.portraith.trim() }
        val agreeNum = when {
            (stats.agreeTotal) > 0 -> stats.agreeTotal
            user.totalAgreeNum > 0 -> user.totalAgreeNum
            else -> user.agreeNum
        }
        val profile = UserProfileModel(
            userId = if (user.id > 0) user.id.toString() else uid,
            name = name,
            avatar = TiebaAvatars.normalizeSources(
                listOf(user.newIconUrl, user.bimgUrl, user.portraith, user.portrait),
                user.id,
            ),
            portrait = rawPortrait,
            intro = user.intro.trim().ifEmpty { user.displayIntro.trim() },
            sex = if (user.sex != 0) user.sex else user.gender,
            ip = user.ip.trim().ifEmpty { user.ipAddress.trim() },
            fansNum = user.fansNum,
            concernNum = user.concernNum,
            agreeNum = agreeNum,
            postCount = if (user.postNum > 0) user.postNum else user.threadNum,
            isFollowed = user.hasConcerned == 1,
        )
        writeCache(uid, profile)
        return profile
    }

    // ------------------------------------------------------------------ 关注 / 取关

    suspend fun followUser(portrait: String): Boolean = followAction(
        url = "https://tiebac.baidu.com/c/c/user/follow",
        portrait = portrait,
        missingMsg = "缺少用户标识，无法关注",
        failPrefix = "关注失败",
        fallback = "关注失败，请稍后重试",
    )

    suspend fun unfollowUser(portrait: String): Boolean = followAction(
        url = "https://tiebac.baidu.com/c/c/user/unfollow",
        portrait = portrait,
        missingMsg = "缺少用户标识，无法取消关注",
        failPrefix = "取消关注失败",
        fallback = "取消关注失败，请稍后重试",
    )

    private suspend fun followAction(
        url: String,
        portrait: String,
        missingMsg: String,
        failPrefix: String,
        fallback: String,
    ): Boolean {
        if (portrait.isEmpty()) throw IllegalStateException(missingMsg)
        val form = linkedMapOf(
            "BDUSS" to AuthManager.bduss.orEmpty(),
            "portrait" to portrait,
            "tbs" to TiebaSession.fetchTbs(),
            "_client_version" to "12.57.4.2",
        )
        form["sign"] = Sign.clientSign(form)
        return try {
            val resp = HttpClient.postForm(url = url, form = form, withCookie = true)
            val parsed = JSONObject(resp)
            val code = parsed.opt("error_code")?.toString() ?: "0"
            if (code != "0" && code.isNotEmpty() && code != "null") {
                val msg = parsed.optString("error_msg").ifEmpty { "未知错误" }
                throw IllegalStateException("$failPrefix：$msg（$code）")
            }
            true
        } catch (e: IllegalStateException) {
            if (e.message?.startsWith(failPrefix) == true || e.message?.startsWith("缺少") == true) throw e
            throw IllegalStateException(fallback)
        } catch (e: Exception) {
            throw IllegalStateException(fallback)
        }
    }

    // ------------------------------------------------------------------ 拉黑

    /** 拉黑（三项开关；成功写 `blacklist_perm_{uid}` 供黑名单管理回显） */
    suspend fun blockUser(
        userId: String,
        follow: Boolean = true,
        interact: Boolean = true,
        chat: Boolean = true,
    ): Boolean = setUserBlack(userId, follow, interact, chat, "拉黑")

    /** 取消拉黑 = 三个开关全部关闭（成功清 `blacklist_perm_{uid}`） */
    suspend fun unblockUser(userId: String): Boolean = setUserBlack(userId, false, false, false, "取消拉黑")

    private suspend fun setUserBlack(
        userId: String,
        follow: Boolean,
        interact: Boolean,
        chat: Boolean,
        action: String,
    ): Boolean {
        val uid = userId.trim()
        if (uid.isEmpty()) throw IllegalStateException("缺少用户 ID，无法$action")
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
        val request = TiebaProtoSchema.setUserBlackRequest(
            uid = uid.toLongOrNull() ?: 0L,
            follow = if (follow) 1 else 2,
            interact = if (interact) 1 else 2,
            chat = if (chat) 1 else 2,
            common = common,
        )
        return try {
            val bytes = HttpClient.postProtoMultipart(
                url = "https://tiebac.baidu.com/c/c/user/setUserBlack?cmd=309697",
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
            val err = TiebaProtoDecoder.decodeSetUserBlackError(bytes)
            if (err != null && err.errorCode != 0) {
                throw IllegalStateException("${err.errorMsg.ifEmpty { "${action}失败" }}（${err.errorCode}）")
            }
            if (action == "取消拉黑") {
                SettingsStore.clearBlacklistPerm(uid)
            } else {
                SettingsStore.setBlacklistPerm(
                    uid,
                    JSONObject()
                        .put("follow", follow)
                        .put("interact", interact)
                        .put("chat", chat)
                        .toString(),
                )
            }
            BlacklistRepository.bumpRevision()
            true
        } catch (e: IllegalStateException) {
            if (e.message?.contains("（") == true || e.message?.startsWith("缺少") == true) throw e
            throw IllegalStateException("${action}失败，请稍后重试")
        } catch (e: Exception) {
            throw IllegalStateException("${action}失败，请稍后重试")
        }
    }

    // ------------------------------------------------------------------ 关注的吧（他人主页）

    suspend fun fetchUserLikeList(userId: String, page: Int = 1, pageSize: Int = 20): UserLikePage {
        val uid = userId.trim()
        if (uid.isEmpty()) throw IllegalStateException("缺少用户 ID，无法加载关注的吧")
        val cuid = TiebaSession.clientCuid()
        val viewerId = AuthManager.userId
        val bduss = AuthManager.bduss.orEmpty()
        val form = linkedMapOf<String, String>()
        if (bduss.isNotEmpty()) {
            form["BDUSS"] = bduss
            form["is_guest"] = "0"
        } else {
            form["is_guest"] = "1"
        }
        form["_client_type"] = "2"
        form["_client_version"] = "12.41.7.1"
        form["cuid"] = cuid
        form["cuid_galaxy2"] = cuid
        form["cuid_gid"] = ""
        form["from"] = "tieba"
        form["timestamp"] = (System.currentTimeMillis() / 1000).toString()
        form["model"] = Build.MODEL
        form["net_type"] = "1"
        // 带 BDUSS 时服务端忽略 uid 恒回本人列表，查他人必须 friend_uid=目标 uid（uid 传查看者自己）
        form["uid"] = viewerId
        form["friend_uid"] = uid
        form["pn"] = page.coerceAtLeast(1).toString()
        form["rn"] = pageSize.coerceAtLeast(1).toString()
        form["sign"] = Sign.clientSign(form)
        val resp = try {
            HttpClient.postForm(
                url = "https://c.tieba.baidu.com/c/f/forum/like",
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
                    "client_user_token" to viewerId,
                    "force_login" to "true",
                ),
                withCookie = false,
            )
        } catch (e: Exception) {
            throw IllegalStateException("加载关注的吧失败：${e.message ?: "网络异常"}")
        }
        val trimmed = resp.trim()
        if (trimmed.startsWith("<")) {
            throw IllegalStateException("关注的吧接口返回了网页内容，登录态可能已失效，请重新登录")
        }
        val parsed = try {
            // 与鸿蒙同款归一化：服务端返回怪键 "non-gconforum"
            JSONObject(trimmed.replace("\"non-gconforum\"", "\"non_gconforum\""))
        } catch (e: Exception) {
            throw IllegalStateException("关注的吧数据解析失败，请稍后重试")
        }
        val errCode = parsed.opt("error_code")?.toString()
            ?: parsed.opt("errorCode")?.toString()
            ?: "0"
        if (errCode != "0" && errCode.isNotEmpty() && errCode != "undefined" && errCode != "null") {
            throw IllegalStateException(
                parsed.optString("error_msg").ifEmpty { "加载关注的吧失败" },
            )
        }
        if (bduss.isEmpty()) throw IllegalStateException("登录后才能查看用户关注的吧")
        val raw = collectForums(parsed)
        val list = ArrayList<UserLikeItem>()
        for (r in raw) {
            val forumName = r.opt("forum_name")?.toString().orEmpty().ifEmpty { r.opt("name")?.toString().orEmpty() }
            if (forumName.isEmpty()) continue
            val forumId = r.opt("forum_id")?.toString().orEmpty()
                .ifEmpty { r.opt("fid")?.toString().orEmpty() }
                .ifEmpty { r.opt("id")?.toString().orEmpty() }
            val avatarRaw = r.opt("avatar")?.toString().orEmpty()
                .ifEmpty { r.opt("forum_avatar")?.toString().orEmpty() }
            list.add(
                UserLikeItem(
                    forumId = forumId,
                    forumName = forumName,
                    avatar = TiebaAvatars.forumAvatar(listOf(avatarRaw), forumId.toLongOrNull() ?: 0L),
                    postCount = (r.opt("thread_num")?.toString() ?: r.opt("post_num")?.toString() ?: "0")
                        .toIntOrNull() ?: 0,
                    intro = (r.opt("slogan")?.toString() ?: r.opt("intro")?.toString() ?: "").trim(),
                ),
            )
        }
        val hasMore = (parsed.opt("has_more")?.toString() ?: parsed.opt("hasMore")?.toString() ?: "0") == "1"
        return UserLikePage(list = list, hasMore = hasMore, page = page)
    }

    /** 防御形态：顶层 like_forum 直挂数组 / forum_list 分组（non_gconforum） / 分组对象 */
    private fun collectForums(parsed: JSONObject): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        parsed.optJSONArray("like_forum")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(it) }
        }
        if (out.isNotEmpty()) return out
        val groupsValue = parsed.opt("forum_list") ?: return out
        val groups: List<Any?> = when (groupsValue) {
            is JSONArray -> (0 until groupsValue.length()).map { groupsValue.opt(it) }
            else -> listOf(groupsValue)
        }
        for (group in groups) {
            val g = group as? JSONObject ?: continue
            for (key in listOf("non_gconforum", "forum_list", "list")) {
                val arr = g.optJSONArray(key) ?: continue
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(it) }
            }
        }
        return out
    }
}
