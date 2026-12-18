package com.tiebapura.app.data.net

import com.tiebapura.app.data.auth.AuthManager
import org.json.JSONObject

/**
 * 会话级写接口凭证：cuid（设备标识）+ tbs（操作凭证）。
 *
 * 1:1 移植鸿蒙 `TiebaService.resolveClientCuid` / `fetchTbs`（后续点赞/关注/签到全要吃这两样）：
 * - tbs：POST `c/s/login`（`bdusstoken=BDUSS` + 公共参数 + sign），取 `anti.tbs`；
 *   会话缓存 TTL 8 分钟 + uid 校验（换号/登出自动失效）；服务端判 tbs 失效时 [clearTbs] 重取。
 * - cuid：Cookie 里的真实 CUID 仅当「含 `|V` 且 ≥40 位」（cuid_galaxy2 形态）才直接采用
 *   （网页版 CUID 格式与客户端接口预期不符）；否则从 BDUSS 派生稳定值——
 *   android_id = md5(seed)[0..16]，hex = md5("com.baidu" + androidId) 大写 32 位，
 *   尾 8 位 base32；服务端无法回验随机设备，格式对齐即可。
 */
object TiebaSession {

    private var cuidCache: String = ""

    private var tbsCache: String = ""
    private var tbsAt: Long = 0
    private var tbsUid: String = ""

    private var webTbsCache: String = ""
    private var webTbsAt: Long = 0
    private var webCookieCache: String = ""
    private var webCookieAt: Long = 0

    private const val TBS_TTL_MS = 8 * 60 * 1000L
    private const val WEB_TBS_TTL_MS = 5 * 60 * 1000L
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    /** 服务端判定 tbs/登录态失效时调用：只清缓存，不自动重发 */
    fun clearTbs() {
        tbsCache = ""
        tbsAt = 0
        tbsUid = ""
    }

    /** 清空 web tbs 缓存（重新登录时调用） */
    fun clearWebTbs() {
        webTbsCache = ""
        webTbsAt = 0
        webCookieCache = ""
        webCookieAt = 0
    }

    /** 账号切换 / 登出：全部会话凭证失效（cuid 派生自 BDUSS，也必须清） */
    fun invalidateAll() {
        cuidCache = ""
        clearTbs()
        clearWebTbs()
    }

    suspend fun clientCuid(): String {
        val cookieCuid = cookieValue("CUID")
        if (cookieCuid != null && cookieCuid.contains("|V") && cookieCuid.length >= 40) {
            return cookieCuid
        }
        if (cuidCache.isNotEmpty()) return cuidCache
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) return ""
        val seed = Sign.md5Hex("tieba-harmony-$bduss").lowercase()
        val androidId = seed.substring(0, 16)
        val hexPart = Sign.md5Hex("com.baidu$androidId").uppercase()
        val base32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        var tail = ""
        var i = 16
        while (i < 32 && tail.length < 8) {
            val byteVal = seed.substring(i, i + 2).toInt(16)
            tail += base32[byteVal % 32]
            i += 2
        }
        while (tail.length < 8) tail += "A"
        cuidCache = "$hexPart|V$tail"
        return cuidCache
    }

    /**
     * tbs（写操作凭证）。失败抛 `IllegalStateException`，message 已是人话文案。
     */
    suspend fun fetchTbs(): String {
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) {
            throw IllegalStateException("未登录，请先登录后再进行操作")
        }
        val uid = AuthManager.userId
        if (tbsCache.isNotEmpty() && tbsUid == uid &&
            System.currentTimeMillis() - tbsAt < TBS_TTL_MS
        ) {
            return tbsCache
        }

        val cuid = clientCuid()
        val form = linkedMapOf(
            "BDUSS" to bduss,
            "_client_type" to "2",
            "_client_version" to "12.41.7.1",
            "cuid" to cuid,
            "cuid_galaxy2" to cuid,
            "from" to "1008621y",
            "model" to "HarmonyOS",
            "net_type" to "1",
            "timestamp" to (System.currentTimeMillis() / 1000).toString(),
            "bdusstoken" to bduss,
        )
        // sign 必须包含所有公共参数（对齐 aiotieba pack_form_request）
        form["sign"] = Sign.clientSign(form)

        val resp = HttpClient.postForm(
            "https://c.tieba.baidu.com/c/s/login",
            form,
            mapOf(
                "Accept" to "application/json, text/plain, */*",
                "User-Agent" to "bdtb for Android 12.41.7.1",
            ),
        )
        val payload = JSONObject(resp)
        val code = payload.optString("error_code", "0")
        val anti = payload.optJSONObject("anti")
        val tbs = anti?.optString("tbs").orEmpty()
        if (code == "0" && tbs.isNotEmpty()) {
            tbsCache = tbs
            tbsAt = System.currentTimeMillis()
            tbsUid = uid
            return tbs
        }
        val msg = payload.optString("error_msg", "").ifEmpty { "error_code=$code" }
        throw IllegalStateException("登录凭证获取失败: $msg")
    }

    private fun cookieValue(name: String): String? {
        val raw = AuthManager.cookie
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

    // ==================== web 端写接口凭证（对齐鸿蒙 fetchWebTbs / probeWebCookie） ====================

    /**
     * 规范化 web Cookie：只保留 BDUSS / STOKEN / BAIDUID / TIEBAUID 且每个 key 取第一次出现，
     * 避免多域 STOKEN/BAIDUID 导致 web 写接口鉴权混乱。
     */
    fun normalizeWebCookie(rawCookie: String): String {
        val keys = listOf("BDUSS", "STOKEN", "BAIDUID", "TIEBAUID")
        val result = ArrayList<String>()
        val seen = HashSet<String>()
        for (pair in rawCookie.split(';')) {
            val trimmed = pair.trim()
            if (trimmed.isEmpty()) continue
            val eq = trimmed.indexOf('=')
            val key = if (eq >= 0) trimmed.substring(0, eq).trim() else trimmed
            val value = if (eq >= 0) trimmed.substring(eq + 1).trim() else ""
            if (key !in keys || key in seen) continue
            seen.add(key)
            result.add("$key=$value")
        }
        return result.joinToString("; ")
    }

    private fun stripCookieKeys(cookie: String, removeKeys: List<String>): String {
        val out = ArrayList<String>()
        for (pair in cookie.split(';')) {
            val trimmed = pair.trim()
            if (trimmed.isEmpty()) continue
            val eq = trimmed.indexOf('=')
            val key = if (eq >= 0) trimmed.substring(0, eq).trim() else trimmed
            if (key !in removeKeys) out.add(trimmed)
        }
        return out.joinToString("; ")
    }

    /** 当前可用于 web 写接口的 Cookie（与 fetchWebTbs 探测成功组合一致） */
    fun webCookie(): String {
        if (webCookieCache.isNotEmpty() && System.currentTimeMillis() - webCookieAt < WEB_TBS_TTL_MS) {
            return webCookieCache
        }
        return normalizeWebCookie(AuthManager.cookie)
    }

    private suspend fun tryFetchWebTbsWithCookie(cookie: String): String {
        if (!cookie.contains("BDUSS=")) return ""
        val headers = mapOf(
            "Cookie" to cookie,
            "User-Agent" to DESKTOP_UA,
            "Accept" to "application/json, text/javascript, */*; q=0.01",
            "Referer" to "https://tieba.baidu.com/",
        )
        // 主域 tieba.baidu.com 在部分网络/VPN 下会 301 到 http（明文策略拦截）；
        // 补 c.tieba.baidu.com 同端点（实测直接 200 JSON），主域失败时回退。
        val urls = listOf(
            "https://tieba.baidu.com/dc/common/tbs",
            "https://c.tieba.baidu.com/dc/common/tbs",
        )
        for (url in urls) {
            val r = runCatching { HttpClient.getRaw(url, headers, withCookie = false) }.getOrNull() ?: continue
            if (r.code !in 200..299 || r.body.isEmpty()) continue
            val payload = runCatching { JSONObject(r.body) }.getOrNull() ?: continue
            val tbs = payload.optString("tbs", "")
            val isLogin = payload.optInt("is_login", 0)
            if (tbs.isNotEmpty() && isLogin == 1) {
                webTbsCache = tbs
                webTbsAt = System.currentTimeMillis()
                webCookieCache = cookie
                webCookieAt = System.currentTimeMillis()
                return tbs
            }
        }
        return ""
    }

    /**
     * web 端 tbs（`dc/common/tbs`，与客户端 `/c/s/login` 的 tbs 不同源；web 写接口混用会 error_no:3）。
     * 不同账号对 Cookie 组合要求不同 → 依次尝试 base / 去 STOKEN / 去 STOKEN+TIEBAUID / 再去 BAIDUID。
     */
    suspend fun fetchWebTbs(): String {
        val now = System.currentTimeMillis()
        if (webTbsCache.isNotEmpty() && now - webTbsAt < WEB_TBS_TTL_MS) return webTbsCache
        if (webCookieCache.isNotEmpty() && now - webCookieAt < WEB_TBS_TTL_MS) {
            val cached = tryFetchWebTbsWithCookie(webCookieCache)
            if (cached.isNotEmpty()) return cached
        }
        val base = normalizeWebCookie(AuthManager.cookie)
        if (!base.contains("BDUSS=")) {
            throw IllegalStateException("请先登录贴吧账号")
        }
        val variants = listOf(
            base,
            stripCookieKeys(base, listOf("STOKEN")),
            stripCookieKeys(base, listOf("STOKEN", "TIEBAUID")),
            stripCookieKeys(base, listOf("STOKEN", "TIEBAUID", "BAIDUID")),
        )
        for (cookie in variants) {
            if (!cookie.contains("BDUSS=")) continue
            val tbs = tryFetchWebTbsWithCookie(cookie)
            if (tbs.isNotEmpty()) return tbs
        }
        throw IllegalStateException("获取 web 端 tbs 失败，请尝试重新登录")
    }
}
