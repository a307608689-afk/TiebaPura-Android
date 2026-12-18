package com.tiebapura.app.data.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject

/** 账号清单项（对齐鸿蒙 `AccountRecord`）：只放展示与排序字段，凭据/资料另存独立键 */
data class AccountRecord(
    val uid: String,
    val name: String,
    val avatar: String,
    val addedAt: Long,
    val lastActiveAt: Long,
)

/**
 * 多账号登录态（对齐鸿蒙 `AuthManager` + `AccountStore`，M5 B1）。
 *
 * 语义三分：
 * - `switchTo(uid)`：只换活跃指针，不删任何账号；
 * - `logout()`：回游客态（清当前指针），**账号清单与各账号 Cookie 保留**，可随时切回；
 * - `removeAccount(uid)`：删该账号凭据；若删的是当前账号，回落到最近活跃的另一个账号，没有则游客态。
 *
 * 纪律（保留自 M1）：
 * - Cookie / 资料 **加密落盘**（`EncryptedSharedPreferences`，隐私政策承诺）；不可用时退回明文；
 * - 读取时 **tieba 域 Cookie 排最前**（登录页已保证；STOKEN 在 passport 域与 tieba 域值不同）。
 *
 * 存储布局（独立加密库 `tp_auth`，与内容缓存分离）：
 * ```
 * accounts_index      AccountRecord[] JSON
 * active_uid          当前活跃 uid（空串 = 游客态；账号记录仍保留）
 * cookie_<uid>        该账号完整 Cookie（含 BDUSS / STOKEN）
 * user_<uid>          该账号资料 JSON `{name, avatar}`
 * ```
 * 老数据兼容：首次启动（清单为空）把旧单账号键 `cookie/uid/name/avatar` 迁成清单第一项；
 * 若只有 Cookie 没有 uid（登录时资料解析失败），暂存到旧键作匿名登录态，等首次资料自愈拿到 uid 后晋升为账号。
 */
object AuthManager {

    /** 账号数量上限（每个账号一份独立缓存，过多只增体积） */
    const val MAX_ACCOUNTS = 5

    private const val FILE = "tp_auth"
    private const val KEY_INDEX = "accounts_index"
    private const val KEY_ACTIVE = "active_uid"
    private const val PREFIX_COOKIE = "cookie_"
    private const val PREFIX_USER = "user_"

    // 旧版单账号键（首次启动迁移；uid 未知登录态的暂存）
    private const val LEGACY_COOKIE = "cookie"
    private const val LEGACY_UID = "uid"
    private const val LEGACY_NAME = "name"
    private const val LEGACY_AVATAR = "avatar"

    private var prefs: SharedPreferences? = null
    private var accountList: MutableList<AccountRecord> = ArrayList()
    private var active: String = ""

    fun init(context: Context) {
        if (prefs != null) return
        prefs = runCatching {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            ) as SharedPreferences
        }.getOrElse {
            // 加密存储不可用时退回明文（仅影响落盘安全性，不阻断登录）
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        }
        loadState()
    }

    private fun loadState() {
        val p = prefs ?: return
        accountList = parseIndex(p.getString(KEY_INDEX, null))
        active = p.getString(KEY_ACTIVE, "") ?: ""
        if (accountList.isEmpty()) {
            migrateLegacy(p)
            return
        }
        // 有账号记录但活跃指针失效 / 凭据残缺：保持游客态，不擅自切到其它账号（防误登录）
        if (active.isNotEmpty()) {
            val rec = accountList.firstOrNull { it.uid == active }
            if (rec == null || cookieOf(active).isEmpty()) {
                active = ""
                p.edit().putString(KEY_ACTIVE, "").apply()
            }
        }
    }

    private fun parseIndex(raw: String?): MutableList<AccountRecord> {
        val out = ArrayList<AccountRecord>()
        if (raw.isNullOrEmpty()) return out
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val uid = o.optString("uid").trim()
                if (uid.isEmpty()) continue
                if (out.any { it.uid == uid }) continue
                out.add(
                    AccountRecord(
                        uid = uid,
                        name = o.optString("name").ifEmpty { "贴吧用户" },
                        avatar = o.optString("avatar"),
                        addedAt = o.optLong("addedAt", 0L),
                        lastActiveAt = o.optLong("lastActiveAt", 0L),
                    ),
                )
            }
        }
        return out
    }

    private fun indexJson(): String {
        val arr = JSONArray()
        for (a in accountList) {
            arr.put(
                JSONObject()
                    .put("uid", a.uid)
                    .put("name", a.name)
                    .put("avatar", a.avatar)
                    .put("addedAt", a.addedAt)
                    .put("lastActiveAt", a.lastActiveAt),
            )
        }
        return arr.toString()
    }

    private fun sortAccounts() {
        val sorted = accountList.sortedWith(
            compareBy<AccountRecord> { if (it.uid == active) 0 else 1 }.thenByDescending { it.lastActiveAt },
        )
        accountList = sorted.toMutableList()
    }

    private fun cookieOf(uid: String): String = prefs?.getString(PREFIX_COOKIE + uid, "").orEmpty()

    private fun userJsonOf(uid: String): Pair<String, String> {
        val raw = prefs?.getString(PREFIX_USER + uid, null) ?: return "" to ""
        return runCatching {
            val o = JSONObject(raw)
            o.optString("name") to o.optString("avatar")
        }.getOrDefault("" to "")
    }

    /** 旧单账号数据 → 账号清单（仅首次、清单为空时执行；uid 缺失则保留为匿名登录态） */
    private fun migrateLegacy(p: SharedPreferences) {
        val legacyCookie = p.getString(LEGACY_COOKIE, "").orEmpty()
        if (legacyCookie.isEmpty()) return
        val uid = p.getString(LEGACY_UID, "").orEmpty().trim()
        if (uid.isEmpty()) return
        val now = System.currentTimeMillis()
        val name = p.getString(LEGACY_NAME, "").orEmpty().trim()
        val avatar = p.getString(LEGACY_AVATAR, "").orEmpty().trim()
        val rec = AccountRecord(
            uid = uid,
            name = name.ifEmpty { "贴吧用户" },
            avatar = avatar,
            addedAt = now,
            lastActiveAt = now,
        )
        accountList = arrayListOf(rec)
        active = uid
        p.edit()
            .putString(PREFIX_COOKIE + uid, legacyCookie)
            .putString(PREFIX_USER + uid, JSONObject().put("name", rec.name).put("avatar", avatar).toString())
            .putString(KEY_INDEX, indexJson())
            .putString(KEY_ACTIVE, uid)
            .remove(LEGACY_COOKIE)
            .remove(LEGACY_UID)
            .remove(LEGACY_NAME)
            .remove(LEGACY_AVATAR)
            .apply()
    }

    private fun clearLegacy(ed: SharedPreferences.Editor) {
        ed.remove(LEGACY_COOKIE).remove(LEGACY_UID).remove(LEGACY_NAME).remove(LEGACY_AVATAR)
    }

    /** 新增或更新账号（重新授权 / 登录成功 / 匿名态晋升），并设为当前账号 */
    private fun upsertAccount(uid: String, cookie: String, name: String, avatar: String, now: Long) {
        val p = prefs ?: return
        val existing = accountList.firstOrNull { it.uid == uid }
        val finalName = name.trim().ifEmpty { existing?.name?.ifEmpty { "贴吧用户" } ?: "贴吧用户" }
        val finalAvatar = avatar.trim().ifEmpty { existing?.avatar.orEmpty() }
        val rec = existing?.copy(name = finalName, avatar = finalAvatar, lastActiveAt = now)
            ?: AccountRecord(uid, finalName, finalAvatar, now, now)
        if (existing != null) accountList[accountList.indexOf(existing)] = rec else accountList.add(rec)
        active = uid
        sortAccounts()
        val ed = p.edit()
            .putString(PREFIX_COOKIE + uid, cookie)
            .putString(PREFIX_USER + uid, JSONObject().put("name", finalName).put("avatar", finalAvatar).toString())
            .putString(KEY_INDEX, indexJson())
            .putString(KEY_ACTIVE, uid)
        clearLegacy(ed)
        ed.apply()
    }

    private fun updateMeta(uid: String, name: String? = null, avatar: String? = null) {
        val p = prefs ?: return
        val existing = accountList.firstOrNull { it.uid == uid } ?: return
        val finalName = name?.trim()?.takeIf { it.isNotEmpty() } ?: existing.name
        val finalAvatar = avatar?.trim()?.takeIf { it.isNotEmpty() } ?: existing.avatar
        accountList[accountList.indexOf(existing)] = existing.copy(name = finalName, avatar = finalAvatar)
        p.edit()
            .putString(PREFIX_USER + uid, JSONObject().put("name", finalName).put("avatar", finalAvatar).toString())
            .putString(KEY_INDEX, indexJson())
            .apply()
    }

    // ------------------------------------------------------------------ 当前登录态

    /** 完整 Cookie 串（tieba 域优先；游客/未建档时为旧键暂存） */
    var cookie: String
        get() = if (active.isNotEmpty()) cookieOf(active) else prefs?.getString(LEGACY_COOKIE, "").orEmpty()
        set(value) {
            val p = prefs ?: return
            if (active.isNotEmpty()) {
                p.edit().putString(PREFIX_COOKIE + active, value).apply()
            } else {
                p.edit().putString(LEGACY_COOKIE, value).apply()
            }
        }

    /** 当前账号 uid（登录时若资料接口没拿到 uid 则可能为空串；自愈写入后自动建档） */
    var userId: String
        get() = if (active.isNotEmpty()) active else prefs?.getString(LEGACY_UID, "").orEmpty()
        set(value) {
            val p = prefs ?: return
            val v = value.trim()
            if (v.isEmpty()) return
            if (active.isNotEmpty()) {
                // 活跃账号 uid 不可被覆盖（防自愈竞态把账号改坏）
                return
            }
            val pending = p.getString(LEGACY_COOKIE, "").orEmpty()
            if (pending.contains("BDUSS=")) {
                // 匿名登录态拿到 uid → 正式建档
                val name = p.getString(LEGACY_NAME, "").orEmpty()
                val avatar = p.getString(LEGACY_AVATAR, "").orEmpty()
                upsertAccount(v, pending, name, avatar, System.currentTimeMillis())
            } else {
                p.edit().putString(LEGACY_UID, v).apply()
            }
        }

    var userName: String
        get() = if (active.isNotEmpty()) userJsonOf(active).first else prefs?.getString(LEGACY_NAME, "").orEmpty()
        set(value) {
            if (value.isEmpty()) return
            if (active.isNotEmpty()) updateMeta(active, name = value)
            else prefs?.edit()?.putString(LEGACY_NAME, value)?.apply()
        }

    /** 当前账号头像 URL（登录/拉取资料时写入；回复本地热刷新立即显示头像用） */
    var avatar: String
        get() = if (active.isNotEmpty()) userJsonOf(active).second else prefs?.getString(LEGACY_AVATAR, "").orEmpty()
        set(value) {
            if (value.isEmpty()) return
            if (active.isNotEmpty()) updateMeta(active, avatar = value)
            else prefs?.edit()?.putString(LEGACY_AVATAR, value)?.apply()
        }

    val isLoggedIn: Boolean get() = cookie.contains("BDUSS=")

    /** tieba 域 STOKEN（写接口必需）；缺失说明登录后未跳贴吧首页种下 */
    val stoken: String? get() = readCookieValue("STOKEN")

    val bduss: String? get() = readCookieValue("BDUSS")

    private fun readCookieValue(name: String): String? {
        val raw = cookie
        val key = "$name="
        var idx = raw.indexOf(key)
        while (idx >= 0) {
            val start = idx + key.length
            val end = raw.indexOf(';', start).let { if (it < 0) raw.length else it }
            val value = raw.substring(start, end).trim()
            if (value.isNotEmpty()) return value
            idx = raw.indexOf(key, end)
        }
        return null
    }

    // ------------------------------------------------------------------ 账号清单操作

    /** 账号清单（当前账号置顶，其余按最后使用时间倒序） */
    fun accounts(): List<AccountRecord> = accountList.toList()

    /** 当前活跃账号 uid（空串 = 游客态） */
    fun activeUid(): String = active

    fun hasAccount(uid: String): Boolean = accountList.any { it.uid == uid }

    /**
     * 登录页完成登录 / 重新授权 / 添加账号后调用：
     * - uid 已知 → 新增或更新账号并设为当前账号（清掉旧单键暂存）；
     * - uid 未知（资料解析失败）→ 暂存为匿名登录态，等资料自愈拿到 uid 后晋升建档。
     */
    fun loginWith(cookie: String, uid: String?, name: String?, avatar: String?) {
        val p = prefs ?: return
        val c = cookie.trim()
        val u = uid.orEmpty().trim()
        val n = name.orEmpty().trim()
        val a = avatar.orEmpty().trim()
        if (u.isNotEmpty()) {
            upsertAccount(u, c, n, a, System.currentTimeMillis())
        } else {
            active = ""
            sortAccounts()
            val ed = p.edit()
                .putString(KEY_ACTIVE, "")
                .putString(KEY_INDEX, indexJson())
                .putString(LEGACY_COOKIE, c)
                .putString(LEGACY_UID, "")
                .putString(LEGACY_NAME, n)
                .putString(LEGACY_AVATAR, a)
            ed.apply()
        }
    }

    /** 切换当前账号：只换活跃指针，不删除任何账号 */
    fun switchTo(uid: String): Boolean {
        if (uid == active) return true
        val p = prefs ?: return false
        val rec = accountList.firstOrNull { it.uid == uid } ?: return false
        if (cookieOf(uid).isEmpty()) return false
        active = uid
        accountList[accountList.indexOf(rec)] = rec.copy(lastActiveAt = System.currentTimeMillis())
        sortAccounts()
        p.edit()
            .putString(KEY_ACTIVE, uid)
            .putString(KEY_INDEX, indexJson())
            .apply()
        return true
    }

    /**
     * 移除账号（本机凭据）。若移除的是当前账号，回落到最近活跃的另一个账号；没有则游客态。
     */
    fun removeAccount(uid: String): Boolean {
        val p = prefs ?: return false
        val rec = accountList.firstOrNull { it.uid == uid } ?: return false
        val wasActive = uid == active
        accountList.remove(rec)
        val ed = p.edit()
            .remove(PREFIX_COOKIE + uid)
            .remove(PREFIX_USER + uid)
        if (wasActive) {
            active = ""
            ed.putString(KEY_ACTIVE, "")
            clearLegacy(ed)
            sortAccounts()
            val next = accountList.firstOrNull()
            if (next != null && cookieOf(next.uid).isNotEmpty()) {
                active = next.uid
                accountList[accountList.indexOf(next)] = next.copy(lastActiveAt = System.currentTimeMillis())
                sortAccounts()
                ed.putString(KEY_ACTIVE, active)
            }
        }
        ed.putString(KEY_INDEX, indexJson()).apply()
        return true
    }

    /** 退出登录（回游客态）：清空当前凭据，账号清单与各账号 Cookie 保留，可随时切回 */
    fun logout() {
        val p = prefs ?: return
        active = ""
        sortAccounts()
        val ed = p.edit()
            .putString(KEY_ACTIVE, "")
            .putString(KEY_INDEX, indexJson())
        clearLegacy(ed)
        ed.apply()
    }

    /** 彻底清空（仅探针/调试用）：所有账号与凭据全删 */
    fun clear() {
        accountList = ArrayList()
        active = ""
        prefs?.edit()?.clear()?.apply()
    }
}
