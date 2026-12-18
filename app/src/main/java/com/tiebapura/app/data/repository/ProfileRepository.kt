package com.tiebapura.app.data.repository

import android.content.Context
import android.os.Build
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.proto.PbUser
import com.tiebapura.app.data.proto.TiebaProtoDecoder
import com.tiebapura.app.data.proto.TiebaProtoSchema
import com.tiebapura.app.data.proto.profileRequest
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** 个人统计（-1 = 从未取到 / 未知；对齐鸿蒙 Index 的 UserStats 哨兵口径） */
data class UserStats(
    val postCount: Int = -1,
    val agreeCount: Int = -1,
)

/**
 * 用户资料 / 昵称头像校准（`c/u/user/profile?cmd=303012`，protobuf）。
 *
 * 鸿蒙 `enrichHomeAuthors` 的作用：列表接口的作者字段常是占位
 * （「贴吧用户_xxx」「吧友XXX」）或干脆缺失（frs proto 的 thread 内嵌 author 不下发、
 * user_list 只覆盖部分作者），用 profile 实时校准昵称**与头像**，
 * 保证**列表与详情页显示一致**。
 *
 * 缓存三层：内存 → **落盘**（uid→昵称+头像，作者资料极少变——第二次打开同吧零延迟）
 * → 网络（内存/盘未命中才发请求）。并发 3 限流（锦上添花的请求，不与翻页抢并发槽）。
 */
class ProfileRepository {

    private val cache = HashMap<Long, Pair<String, String>>()

    private val semaphore = Semaphore(3)

    companion object {
        @Volatile
        private var prefsRef: android.content.SharedPreferences? = null

        fun init(context: Context) {
            if (prefsRef == null) {
                prefsRef = context.getSharedPreferences("author_profile", Context.MODE_PRIVATE)
            }
        }

        private fun prefs(): android.content.SharedPreferences =
            prefsRef ?: throw IllegalStateException("ProfileRepository 未初始化")

        /**
         * 占位名判定（对齐上游 isPlaceholder）——校准队列筛选 / 骨架条显示统一用此函数。
         * ⚠️ 不能只判 `== "贴吧用户"`：服务端占位还有「贴吧用户_5f4gc9」（带后缀）、「吧友XXX」等变体，
         * 漏判会导致这些卡永远进不了校准队列（用户实测「部分用户名久久加载不出来」的主因）。
         */
        fun isPlaceholderName(name: String): Boolean =
            name.isEmpty() || name == "贴吧用户" ||
                name.startsWith("贴吧用户_") || name.startsWith("吧友")
    }

    // ---- 落盘读写（key = "n$uid" 昵称 / "a$uid" 头像） ----

    private fun readDisk(uid: Long): Pair<String, String>? {
        val p = prefs()
        val n = p.getString("n$uid", null) ?: return null
        return n to (p.getString("a$uid", "") ?: "")
    }

    private fun writeDisk(uid: Long, name: String, avatar: String) {
        prefs().edit()
            .putString("n$uid", name)
            .putString("a$uid", avatar)
            .apply()
    }

    /** 兼容旧调用：只取昵称 */
    suspend fun fetchName(uid: Long): String? = fetchUser(uid)?.first

    /**
     * 拉取用户 (显示昵称, 头像 URL)。昵称拿不到时回退「贴吧用户」占位（调用方据此判断）；
     * 两者都拿不到返回 null（profile 失败 / uid 非法）。
     */
    suspend fun fetchUser(uid: Long): Pair<String, String>? {
        if (uid <= 0) return null
        cache[uid]?.let { return it }
        readDisk(uid)?.let { hit ->
            cache[uid] = hit
            return hit
        }

        return semaphore.withPermit {
            cache[uid]?.let { return@withPermit it }
            readDisk(uid)?.let { hit ->
                cache[uid] = hit
                return@withPermit hit
            }
            val u = try {
                request(uid)
            } catch (e: Exception) {
                null
            } ?: return@withPermit null
            val name = pickName(u) ?: "贴吧用户"
            val avatar = TiebaAvatars.normalize(u)
            val pair = name to avatar
            cache[uid] = pair
            writeDisk(uid, name, avatar)
            pair
        }
    }

    private suspend fun request(uid: Long): PbUser? =
        TiebaProtoDecoder.decodeProfileUser(requestProfileBytes(uid))

    /**
     * 当前账号个人统计（对齐鸿蒙 `fetchUserStats`，M5 B1 我的页用）：
     * - 我的贴子：`threadNum`(主题贴) 优先，缺失回退 `postNum`；
     * - 获赞：`userAgreeInfo.totalAgreeNum` 优先，回退 `user.totalAgreeNum / agreeNum`。
     */
    suspend fun fetchUserStats(uid: String): UserStats {
        val id = uid.trim().toLongOrNull()
            ?: throw IllegalStateException("缺少用户 ID，无法加载个人统计")
        val bytes = requestProfileBytes(id)
        val stats = TiebaProtoDecoder.decodeProfileStats(bytes)
            ?: throw IllegalStateException("个人统计接口返回异常")
        val user = stats.user
        val postCount = when {
            user == null -> 0
            user.threadNum > 0 -> user.threadNum
            else -> user.postNum
        }
        val agreeCount = when {
            stats.agreeTotal > 0 -> stats.agreeTotal
            user != null && user.totalAgreeNum > 0 -> user.totalAgreeNum
            else -> user?.agreeNum ?: 0
        }
        return UserStats(postCount, agreeCount)
    }

    private suspend fun requestProfileBytes(uid: Long): ByteArray {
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
        val body = TiebaProtoSchema.profileRequest(uid, 1, common)
        return HttpClient.postProtoMultipart(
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
    }

    /** 昵称取值：`name_show` 优先（跳过占位），否则用户名（同样跳过占位） */
    private fun pickName(u: PbUser?): String? {
        if (u == null) return null
        val show = u.nameShow.trim()
        if (show.isNotEmpty() && !isPlaceholderName(show)) return show
        val name = u.name.trim()
        if (name.isNotEmpty() && !isPlaceholderName(name)) return name
        return null
    }
}
