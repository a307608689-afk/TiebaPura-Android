package com.tiebapura.app.data.repository

import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.net.HttpClient
import org.json.JSONObject

/** 当前登录账号资料（登录后取 uid/昵称，供收藏等按账号隔离的功能使用） */
data class SelfUserInfo(
    val userId: String,
    val name: String,
    val avatar: String,
)

/**
 * 当前登录账号资料解析（对齐鸿蒙 `TiebaService.fetchUserInfo`）。
 *
 * 主路径：`GET mo/q/newmoindex?need_user=1`（带 Cookie）→ `data.{id|user_id|uid, name_show|name, portrait}`；
 * 兜底：`GET home/main` 网页个人页正则提取昵称 + 数字 uid。
 * 失败返回 null（调用方静默处理，不阻断"BDUSS 已到手"的登录成功态）。
 */
class UserInfoRepository {

    suspend fun fetchSelf(): SelfUserInfo? {
        if (!AuthManager.isLoggedIn) return null

        // 主路径：移动端用户接口
        try {
            val raw = HttpClient.get(
                url = "https://tieba.baidu.com/mo/q/newmoindex?need_user=1",
                headers = mapOf(
                    "Accept" to "application/json, text/plain, */*",
                    "Referer" to "https://tieba.baidu.com/mo/q/newmoindex",
                    "User-Agent" to "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
                ),
                withCookie = true,
            )
            val payload = JSONObject(raw)
            val data = payload.optJSONObject("data")
            if (data != null) {
                val uid = readString(data, "id", "user_id", "uid").trim()
                val rawNick = readString(data, "name_show", "nameShow", "nickname", "nick_name").trim()
                val rawUser = readString(data, "name", "user_name", "userName").trim()
                val name = if (rawNick.isNotEmpty() && rawNick != "贴吧用户" &&
                    !rawNick.startsWith("贴吧用户_") && !rawNick.startsWith("吧友")
                ) {
                    rawNick
                } else {
                    rawUser
                }
                val portrait = readString(
                    data, "portrait", "portraith", "avatar", "avatar_url", "bimg_url", "new_icon_url",
                ).trim()
                if (uid.isNotEmpty() || name.isNotEmpty()) {
                    return SelfUserInfo(uid, name, normalizePortrait(portrait))
                }
            }
        } catch (e: Exception) {
            // 移动接口失败 → 网页个人页兜底
        }

        // 兜底：网页个人页
        try {
            val html = HttpClient.get(
                url = "https://tieba.baidu.com/home/main",
                headers = mapOf(
                    "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                    "User-Agent" to "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
                ),
                withCookie = true,
            )
            val uid = Regex("""(?:user_id|uid)["'=：:]\s*["']?(\d{2,})""")
                .find(html)?.groupValues?.getOrNull(1).orEmpty()
            val name = (
                Regex("""<a[^>]*class=["'][^"']*(?:user_name|userinfo_username|u_username)[^"']*["'][^>]*>([\s\S]*?)</a>""")
                    .find(html)?.groupValues?.getOrNull(1)
                    ?: Regex("""<span[^>]*class=["'][^"']*(?:user_name|userinfo_username|u_username)[^"']*["'][^>]*>([\s\S]*?)</span>""")
                        .find(html)?.groupValues?.getOrNull(1)
                    ?: Regex("""["'](?:name_show|nameShow|user_name|userName|nickname)["']\s*:\s*["']([^"']+)["']""")
                        .find(html)?.groupValues?.getOrNull(1)
                )
                .orEmpty().replace(Regex("<[^>]+>"), "").trim()
            if (uid.isNotEmpty()) {
                return SelfUserInfo(uid, if (name == "贴吧" || name.contains("百度贴吧")) "" else name, "")
            }
        } catch (e: Exception) {
            // ignore
        }
        return null
    }

    private fun readString(o: JSONObject, vararg keys: String): String {
        for (k in keys) {
            if (o.has(k) && !o.isNull(k)) {
                val s = o.opt(k)?.toString().orEmpty()
                if (s.isNotEmpty() && s != "null") return s
            }
        }
        return ""
    }

    private fun normalizePortrait(portrait: String): String {
        if (portrait.isEmpty()) return ""
        if (portrait.startsWith("http://") || portrait.startsWith("https://")) {
            return portrait.replaceFirst("http://", "https://")
        }
        if (portrait.startsWith("//")) return "https:$portrait"
        if (portrait.startsWith("tb.") || portrait.contains("portraith")) {
            return "https://himg.bdimg.com/sys/portraith/item/$portrait"
        }
        return "https://tb.himg.baidu.com/sys/portrait/item/$portrait"
    }
}
