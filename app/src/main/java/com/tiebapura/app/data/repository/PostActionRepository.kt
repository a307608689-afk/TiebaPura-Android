package com.tiebapura.app.data.repository

import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaSession
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * 帖子/楼层/楼中楼 写操作：点赞 + 收藏 / 取消收藏。
 *
 * 逐条对齐鸿蒙 `TiebaService.togglePostAgree / addThreadCollection / removeThreadCollection`：
 * - 点赞：`obj_type` 3 主帖（post_id 必须 `0`）/ 1 楼层 / 2 楼中楼；`3280001` 点赞方向幂等成功、
 *   取消方向抛错回滚；客户端 API 头 `Cookie: ka=open;CUID=…` 不夹带 BDUSS/STOKEN；
 * - 收藏：`addstore` 必须真实首楼 pid + fid（pid=0 会被拒 300000），保留 pid=0 兜底变体；
 *   web `open_storethread` 兜底用 web tbs；`rmstore` 兜底 web `cancel_storethread`（不带 stoken）。
 */
class PostActionRepository {

    private companion object {
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }

    // ============================================================ 点赞

    suspend fun toggleAgree(
        threadId: String,
        postId: String,
        liked: Boolean,
        objType: Int = 3,
    ): Boolean {
        val tid = threadId.trim()
        val pid = if (objType == 3) "0" else postId.trim()
        if (tid.isEmpty() || pid.isEmpty()) throw IllegalStateException("缺少点赞对象信息")
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) throw IllegalStateException("请先登录后再进行点赞操作")
        val tbs = TiebaSession.fetchTbs()
        val cuid = TiebaSession.clientCuid()
        val form = linkedMapOf(
            "BDUSS" to bduss,
            "_client_type" to "2",
            "_client_version" to "12.41.7.1",
            "agree_type" to "2",
            "cuid" to cuid,
            "obj_type" to objType.toString(),
            "op_type" to if (liked) "0" else "1",
            "post_id" to pid,
            "tbs" to tbs,
            "thread_id" to tid,
        )
        form["sign"] = Sign.clientSign(form)
        val headers = mapOf(
            "Accept" to "application/json, text/plain, */*",
            "User-Agent" to "tieba/12.41.7.1",
        )
        val responseText = try {
            HttpClient.postForm("https://tiebac.baidu.com/c/c/agree/opAgree", form, headers)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            HttpClient.postForm("https://c.tieba.baidu.com/c/c/agree/opAgree", form, headers)
        }
        val payload = try {
            JSONObject(responseText)
        } catch (e: Exception) {
            throw IllegalStateException("点赞接口响应异常: ${responseText.take(100)}")
        }
        val code = readString(payload, "error_code", "no", "errno").ifEmpty { "0" }
        if (code != "0") {
            if (code == "3280001") {
                if (liked) return true
                throw IllegalStateException("操作太快啦，请稍后再试")
            }
            val errMsg = readString(payload, "error_msg", "errmsg", "error").ifEmpty { "点赞操作失败" }
            if (code == "3" || errMsg.contains("tbs") || errMsg.contains("登录")) {
                TiebaSession.clearTbs()
            }
            throw IllegalStateException("API错误[$code]: $errMsg (tid=$tid, pid=$pid, obj_type=$objType)")
        }
        return true
    }

    // ============================================================ 收藏

    private fun buildClientApiHeaders(cuid: String, userId: String): Map<String, String> = mapOf(
        "Accept" to "application/json",
        "User-Agent" to "bdtb for Android 12.41.7.1",
        "Cookie" to "ka=open;CUID=$cuid",
        "cuid" to cuid,
        "cuid_galaxy2" to cuid,
        "cuid_gid" to "",
        "client_type" to "2",
        "Charset" to "UTF-8",
        "client_user_token" to userId,
        "force_login" to "true",
    )

    private fun resolveForumId(forumName: String): String {
        if (forumName.isEmpty()) return ""
        return runCatching {
            FollowForumCache.load(allowStale = true)
                ?.firstOrNull { it.forumName == forumName }
                ?.forumId
                .orEmpty()
        }.getOrDefault("")
    }

    /**
     * 收藏帖子。`pid` 为真实首楼 pid（缺失时退回 pid=0 兜底变体）；`fid` 为空时按吧名从关注吧缓存解析。
     */
    suspend fun addThreadCollection(
        tid: String,
        fid: String,
        userId: String,
        tbs: String,
        pid: String = "",
        forumName: String = "",
    ) {
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) throw IllegalStateException("请先登录后再进行收藏操作")
        if (tbs.isEmpty()) throw IllegalStateException("tbs 未初始化，请先登录")
        val tidTrim = tid.trim()
        if (tidTrim.isEmpty()) throw IllegalStateException("缺少帖子 tid，无法收藏")
        val cuid = TiebaSession.clientCuid()
        val stoken = AuthManager.stoken.orEmpty()
        val fidFinal = fid.ifEmpty { resolveForumId(forumName) }
        val headers = buildClientApiHeaders(cuid, userId)

        var clientErr = ""
        if (stoken.isNotEmpty()) {
            val realPid = pid.ifEmpty { "0" }
            val vMain = JSONObject().put("tid", tidTrim).put("pid", realPid).put("status", 1)
            if (fidFinal.isNotEmpty()) vMain.put("fid", fidFinal)
            val vFallback = JSONObject().put("tid", tidTrim).put("pid", "0").put("status", 1)
            val variants = listOf(
                "B-realPid+fid" to JSONArray().put(vMain).toString(),
                "D-pid0原版" to JSONArray().put(vFallback).toString(),
            )
            for ((label, data) in variants) {
                val form = linkedMapOf(
                    "BDUSS" to bduss,
                    "_client_type" to "2",
                    "_client_version" to "12.41.7.1",
                    "cuid" to cuid,
                    "cuid_galaxy2" to cuid,
                    "cuid_gid" to "",
                    "from" to "tieba",
                    "timestamp" to (System.currentTimeMillis() / 1000).toString(),
                    "model" to "HarmonyOS",
                    "net_type" to "1",
                    "data" to data,
                    "stoken" to stoken,
                    "tbs" to tbs,
                )
                form["sign"] = Sign.clientSign(form)
                val resp = try {
                    HttpClient.postForm("https://tiebac.baidu.com/c/c/post/addstore", form, headers)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    runCatching {
                        HttpClient.postForm("https://c.tieba.baidu.com/c/c/post/addstore", form, headers)
                    }.getOrElse { "NETWORK_ERROR: ${it.message}" }
                }
                if (isClientApiSuccess(resp)) return
                clientErr = extractErrMsg(resp).ifEmpty { "客户端收藏接口返回异常" }
                if (clientErr.contains("登录") || clientErr.contains("STOKEN") ||
                    clientErr.contains("BDUSS") || clientErr.contains("未登录") || clientErr.startsWith("<")
                ) {
                    throw IllegalStateException(
                        "云端收藏失败：${if (clientErr.startsWith("<")) "登录态已失效" else clientErr}（请尝试重新登录）",
                    )
                }
            }
        } else {
            clientErr = "当前登录态缺少 STOKEN，跳过客户端接口"
        }

        // web 端点兜底
        val webCookie = TiebaSession.webCookie()
        if (!webCookie.contains("BDUSS=")) throw IllegalStateException("云端收藏失败：当前没有有效的 BDUSS，请重新登录")
        val webTbs = runCatching { TiebaSession.fetchWebTbs() }.getOrNull().orEmpty()
        if (webTbs.isEmpty()) {
            if (stoken.isEmpty()) {
                throw IllegalStateException("云端收藏失败：登录态缺少 STOKEN（收藏必需），且网页端点登录校验失败。请重新登录后重试")
            }
            throw IllegalStateException("云端收藏失败：$clientErr（请尝试重新登录）")
        }
        val webForm = linkedMapOf(
            "tid" to tidTrim,
            "pid" to "0",
            "fid" to fidFinal.ifEmpty { "null" },
            "tbs" to webTbs,
            "ie" to "utf-8",
            "fr" to "index",
        )
        val webHeaders = mapOf(
            "Cookie" to webCookie,
            "User-Agent" to DESKTOP_UA,
            "Accept" to "application/json, text/javascript, */*; q=0.01",
            "Accept-Language" to "zh-CN,zh;q=0.9,en;q=0.8",
            "X-Requested-With" to "XMLHttpRequest",
            "Referer" to "https://tieba.baidu.com/p/$tidTrim",
            "Origin" to "https://tieba.baidu.com",
            "Host" to "tieba.baidu.com",
        )
        val webResp = try {
            HttpClient.postForm("https://tieba.baidu.com/i/submit/open_storethread", webForm, webHeaders)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "NETWORK_ERROR: ${e.message}"
        }
        if (isWebWriteSuccess(webResp)) return
        val webErr = extractWebWriteError(webResp).ifEmpty { "服务端无明确返回" }
        if (stoken.isEmpty()) {
            throw IllegalStateException("云端收藏失败：${webErr.take(80)}。登录态缺少 STOKEN，请重新登录后重试")
        }
        throw IllegalStateException("云端收藏失败：${webErr.take(80)}（请尝试重新登录）")
    }

    suspend fun removeThreadCollection(
        tid: String,
        fid: String,
        userId: String,
        tbs: String,
        forumName: String = "",
    ) {
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) throw IllegalStateException("请先登录后再取消收藏")
        if (tbs.isEmpty()) throw IllegalStateException("tbs 未初始化，请先登录")
        val tidTrim = tid.trim()
        val cuid = TiebaSession.clientCuid()
        val stoken = AuthManager.stoken.orEmpty()
        val fidFinal = fid.ifEmpty { resolveForumId(forumName) }
        if (stoken.isNotEmpty()) {
            val form = linkedMapOf(
                "BDUSS" to bduss,
                "_client_type" to "2",
                "_client_version" to "12.41.7.1",
                "cuid" to cuid,
                "cuid_galaxy2" to cuid,
                "cuid_gid" to "",
                "from" to "tieba",
                "timestamp" to (System.currentTimeMillis() / 1000).toString(),
                "model" to "HarmonyOS",
                "net_type" to "1",
                "tid" to tidTrim,
                "fid" to fidFinal.ifEmpty { "null" },
                "tbs" to tbs,
                "stoken" to stoken,
                "user_id" to userId,
            )
            form["sign"] = Sign.clientSign(form)
            val headers = buildClientApiHeaders(cuid, userId)
            val resp = try {
                HttpClient.postForm("https://tiebac.baidu.com/c/c/post/rmstore", form, headers)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                runCatching {
                    HttpClient.postForm("https://c.tieba.baidu.com/c/c/post/rmstore", form, headers)
                }.getOrElse { "NETWORK_ERROR: ${it.message}" }
            }
            if (isClientApiSuccess(resp)) return
        }

        val webCookie = TiebaSession.webCookie()
        if (!webCookie.contains("BDUSS=")) throw IllegalStateException("云端取消收藏失败：当前没有有效的 BDUSS，请重新登录")
        val webTbs = runCatching { TiebaSession.fetchWebTbs() }.getOrNull().orEmpty()
        if (webTbs.isEmpty()) throw IllegalStateException("云端取消收藏失败：获取 web tbs 失败，请重新登录")
        val webForm = linkedMapOf(
            "tid" to tidTrim,
            "fid" to fidFinal.ifEmpty { "null" },
            "tbs" to webTbs,
            "ie" to "utf-8",
        )
        val webHeaders = mapOf(
            "Cookie" to webCookie,
            "User-Agent" to DESKTOP_UA,
            "Accept" to "application/json, text/javascript, */*; q=0.01",
            "Accept-Language" to "zh-CN,zh;q=0.9,en;q=0.8",
            "X-Requested-With" to "XMLHttpRequest",
            "Referer" to "https://tieba.baidu.com/p/$tidTrim",
            "Origin" to "https://tieba.baidu.com",
            "Host" to "tieba.baidu.com",
        )
        val webResp = try {
            HttpClient.postForm("https://tieba.baidu.com/i/submit/cancel_storethread", webForm, webHeaders)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "NETWORK_ERROR: ${e.message}"
        }
        if (isWebWriteSuccess(webResp)) return
        val errInfo = extractWebWriteError(webResp).ifEmpty { webResp.take(100) }
        throw IllegalStateException("云端取消收藏失败：${errInfo.take(80)}（请尝试重新登录）")
    }

    // ============================================================ 响应工具

    private fun readString(o: JSONObject, vararg keys: String): String {
        for (k in keys) {
            if (o.has(k) && !o.isNull(k)) {
                val v = o.opt(k)?.toString().orEmpty()
                if (v.isNotEmpty() && v != "null") return v
            }
        }
        return ""
    }

    private fun isClientApiSuccess(raw: String): Boolean {
        val s = raw.trim()
        if (s.isEmpty() || s.startsWith("<")) return false
        val o = runCatching { JSONObject(s) }.getOrNull() ?: return false
        val code = readString(o, "error_code", "errno", "no", "error_no").ifEmpty { "0" }
        if (code != "0") return false
        val err = o.optJSONObject("error")
        if (err != null) {
            val nested = readString(err, "errno", "error_code", "no", "error_no").ifEmpty { "0" }
            return nested == "0"
        }
        return true
    }

    private fun extractErrMsg(raw: String): String {
        val s = raw.trim()
        if (s.startsWith("NETWORK_ERROR:")) return s
        val o = runCatching { JSONObject(s) }.getOrNull() ?: return s.take(100)
        var msg = readString(o, "error_msg", "errmsg")
        if (msg.isEmpty()) {
            val err = o.opt("error")
            if (err is String) msg = err
            else if (err is JSONObject) msg = readString(err, "error_msg", "errmsg", "error")
        }
        if (msg.isNotEmpty()) return msg
        val code = readString(o, "errno", "no", "error_no")
        return if (code.isNotEmpty() && code != "0") "errno=$code" else ""
    }

    private fun isWebWriteSuccess(raw: String): Boolean {
        val s = raw.trim()
        if (s.isEmpty() || s.startsWith("NETWORK_ERROR:") || s.startsWith("<")) return false
        val o = runCatching { JSONObject(s) }.getOrNull() ?: return false
        val code = readString(o, "error_no", "errno", "no", "error_code").ifEmpty { "0" }
        if (code == "0") return true
        val done = o.opt("is_done")
        return done == true || done == "true"
    }

    private fun extractWebWriteError(raw: String): String {
        val s = raw.trim()
        if (s.startsWith("NETWORK_ERROR:")) return s
        if (s.startsWith("<")) return "服务端返回了网页内容，登录态可能已失效"
        val o = runCatching { JSONObject(s) }.getOrNull() ?: return s.take(100)
        val code = readString(o, "error_no", "errno", "no", "error_code").ifEmpty { "0" }
        val info = readString(o, "_info", "error_msg", "errmsg", "error")
        if (code == "3" && info.isEmpty()) return "error_no=3(tbs/登录态校验失败，请重新登录)"
        if (code != "0" || info.isNotEmpty()) {
            return "error_no=$code" + if (info.isNotEmpty()) "($info)" else ""
        }
        return ""
    }
}
