package com.tiebapura.app.data.repository

import android.os.Build
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.model.PicUploadResult
import com.tiebapura.app.data.model.PublishResult
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.TiebaSession
import com.tiebapura.app.data.proto.TiebaProtoDecoder
import com.tiebapura.app.data.proto.TiebaProtoSchema
import com.tiebapura.app.data.proto.addPostRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 发帖 / 回复 / 带图回复 / 图片上传（对齐鸿蒙 `TiebaService` 写通道）。
 *
 * 协议铁律：
 * - 主楼/楼层回复走 web `/f/commit/post/add`（web tbs + `WEB_WRITE_UA`）；
 * - 楼中楼回复走 pb AddPost（`quote_id` + `repostid` = 父楼层 pid；嵌套再加 `sub_post_id` + `reply_uid`）；
 * - 带图：`cooluploadpic`（base64）→ `apubpost`（`upload_img_info`；web tbs 失败降级 client tbs）；
 * - 错误码人话化（审核类带图片引导）；tbs 失效清缓存不自动重发。
 */
class ReplyRepository {

    private companion object {
        const val TIEBA_BASE = "https://tieba.baidu.com"
        const val ADD_POST_TIMEOUT_MS = 20_000L
    }

    suspend fun publishThread(
        forumName: String,
        title: String,
        content: String,
        forumId: String = "",
    ): PublishResult {
        assertWriteReady(forumName, title, content)
        val fid = resolveForumId(forumName, forumId)
        val form = linkedMapOf(
            "ie" to "utf-8",
            "kw" to forumName,
            "fid" to fid,
            "tid" to "",
            "vcode_md5" to "",
            "title" to title.trim(),
            "content" to content.trim(),
            "rich_text" to "1",
            "anonymous" to "0",
            "__type__" to "thread",
            "tbs" to TiebaSession.fetchTbs(),
        )
        return submitWrite("$TIEBA_BASE/f/commit/thread/add", form, "发帖")
    }

    suspend fun publishReply(
        forumName: String,
        tid: String,
        content: String,
        forumId: String = "",
        floorNum: String = "",
    ): PublishResult {
        assertWriteReady(forumName, "", content)
        if (tid.trim().isEmpty()) throw IllegalStateException("缺少帖子 ID，无法回帖")
        val fid = resolveForumId(forumName, forumId)
        val form = linkedMapOf(
            "ie" to "utf-8",
            "kw" to forumName,
            "fid" to fid,
            "tid" to tid.trim(),
            "content" to content.trim(),
            "rich_text" to "1",
            "anonymous" to "0",
            "tbs" to TiebaSession.fetchTbs(),
        )
        if (floorNum.trim().isNotEmpty()) form["floor_num"] = floorNum.trim()
        return submitWrite("$TIEBA_BASE/f/commit/post/add", form, "回帖")
    }

    /** 楼中楼回复（纯文字）走 protobuf AddPost；返回 newPid 供宿主热刷新本地插入 */
    suspend fun publishComment(
        forumName: String,
        tid: String,
        postPid: String,
        content: String,
        forumId: String = "",
        replyUid: String = "",
        subPostPid: String = "",
        nameShow: String = "",
    ): PublishResult {
        assertWriteReady(forumName, "", content)
        val tidTrim = tid.trim()
        val pidTrim = postPid.trim()
        if (tidTrim.isEmpty() || pidTrim.isEmpty()) throw IllegalStateException("缺少楼层信息，无法回复")
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) throw IllegalStateException("请先登录贴吧账号")
        val showName = nameShow.ifEmpty { AuthManager.userName.ifEmpty { "" } }
        var fid = forumId
        if (fid.isEmpty()) {
            fid = runCatching { resolveForumId(forumName, "") }.getOrDefault("")
        }
        val tbs = runCatching { TiebaSession.fetchTbs() }.getOrElse {
            throw IllegalStateException("回复失败：获取 tbs 失败（${it.message ?: "未知"}）")
        }
        val cuid = runCatching { TiebaSession.clientCuid() }.getOrDefault("")
        val nowSec = System.currentTimeMillis() / 1000
        val common = TiebaProtoSchema.commonRequest(
            mapOf(
                "_client_type" to 2,
                "_client_version" to "22.11.1.0",
                "_phone_imei" to "000000000000000",
                "cuid" to cuid,
                "model" to Build.MODEL,
                "BDUSS" to bduss,
                "tbs" to tbs,
                "pversion" to "1.0.3",
                "_os_version" to "26",
                "brand" to Build.BRAND,
                "cuid_galaxy2" to cuid,
                "_timestamp" to nowSec,
                "net_type" to 1,
            ),
        )
        val request = TiebaProtoSchema.addPostRequest(
            threadId = tidTrim,
            postPid = pidTrim,
            subPostPid = subPostPid.trim(),
            replyUid = replyUid.trim(),
            fid = fid,
            kw = forumName,
            content = content.trim(),
            nameShow = showName,
            common = common,
        )
        val binary = try {
            withTimeout(ADD_POST_TIMEOUT_MS) {
                HttpClient.postProtoMultipart(
                    url = "https://tiebac.baidu.com/c/c/post/add?cmd=309731&format=protobuf",
                    body = request,
                    headers = mapOf(
                        "User-Agent" to "tieba/22.11.1.0",
                        "Accept" to "application/octet-stream",
                        "X-BD-DATA-TYPE" to "protobuf",
                        "Client-Type" to "2",
                        "Charset" to "UTF-8",
                        "Referer" to "https://tieba.baidu.com/",
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException("回复失败：${e.message ?: "接口无响应，可能被风控拦截"}")
        }
        val decoded = TiebaProtoDecoder.decodeAddPostResponse(binary)
        if (decoded.errorCode != 0) {
            val detail = decoded.userMsg.ifEmpty { decoded.errorMsg }
            if (decoded.errorCode == 3 || detail.contains("tbs") || detail.contains("登录")) {
                TiebaSession.clearTbs()
                throw IllegalStateException("回复失败：登录凭证已更新，请再点一次发布")
            }
            throw IllegalStateException(humanizeError(decoded.errorCode, detail))
        }
        return PublishResult(true, "回复成功", newPid = decoded.newPid.ifEmpty { null })
    }

    /** 图片上传（base64 → cooluploadpic）；返回 imageInfo 供 apubpost 的 upload_img_info */
    suspend fun uploadReplyPicture(imageBase64: String, forumName: String): PicUploadResult {
        if (!AuthManager.isLoggedIn) throw IllegalStateException("请先登录贴吧账号")
        val r = Math.random().toString()
        val body = "pic=${URLEncoder.encode(imageBase64, "UTF-8")}"
        val resp = HttpClient.postEncoded(
            url = "$TIEBA_BASE/mo/q/cooluploadpic?type=ajax&r=$r",
            body = body,
            headers = mapOf(
                "Cookie" to TiebaSession.webCookie(),
                "User-Agent" to HttpClient.WEB_WRITE_UA,
                "X-Requested-With" to "XMLHttpRequest",
                "Referer" to "$TIEBA_BASE/",
                "Origin" to TIEBA_BASE,
            ),
        )
        val j = try {
            JSONObject(resp)
        } catch (e: Exception) {
            throw IllegalStateException("图片上传失败：响应格式异常")
        }
        val err = j.optString("errorMsg", "")
        if (err.isNotEmpty()) throw IllegalStateException("图片上传失败：$err")
        val imageInfo = j.optString("imageInfo", "")
        val imageBaseSrc = j.optString("imageBaseSrc", "")
        if (imageInfo.isEmpty()) throw IllegalStateException("图片上传失败：服务端未返回图片信息")
        return PicUploadResult(imageInfo = imageInfo, imageBaseSrc = imageBaseSrc)
    }

    /** 带图回复（web /mo/q/apubpost；允许只发图不发文字） */
    suspend fun publishImageReply(
        forumName: String,
        tid: String,
        postPid: String,
        content: String,
        imageInfos: List<String>,
        forumId: String = "",
        floorNum: String = "",
        replyUid: String = "",
        subPostPid: String = "",
    ): PublishResult {
        if (forumName.trim().isEmpty()) throw IllegalStateException("缺少贴吧名称")
        if (content.trim().length > 10000) throw IllegalStateException("内容过长，请控制在 10000 字以内")
        if (tid.trim().isEmpty()) throw IllegalStateException("缺少帖子 ID，无法回复")
        if (imageInfos.isEmpty()) throw IllegalStateException("缺少图片，无法带图回复")
        if (!AuthManager.isLoggedIn) throw IllegalStateException("请先登录贴吧账号")
        val nickName = AuthManager.userName.ifEmpty { "贴吧用户_${AuthManager.userId}" }
        val tidTrim = tid.trim()
        val fid = resolveForumId(forumName, forumId)
        var webTbs = runCatching { TiebaSession.fetchWebTbs() }.getOrNull().orEmpty()
        if (webTbs.isEmpty()) {
            webTbs = runCatching { TiebaSession.fetchTbs() }.getOrElse {
                throw IllegalStateException("回复失败：获取 tbs 失败（${it.message ?: "未知"}）")
            }
        }
        val now = System.currentTimeMillis().toString()
        val form = linkedMapOf(
            "co" to content.trim(),
            "_t" to now,
            "tag" to "11",
            "upload_img_info" to imageInfos.joinToString(","),
            "fid" to fid,
            "src" to "1",
            "word" to forumName,
            "tbs" to webTbs,
            "z" to tidTrim,
            "lp" to "6026",
            "nick_name" to nickName,
            "_BSK" to "",
        )
        if (postPid.trim().isNotEmpty()) form["pid"] = postPid.trim()
        if (subPostPid.trim().isNotEmpty()) form["lzl_id"] = subPostPid.trim()
        if (floorNum.trim().isNotEmpty()) form["floor"] = floorNum.trim()
        val body = form.entries.joinToString("&") { (k, v) -> "${encode(k)}=${encode(v)}" }
        val resp = try {
            HttpClient.postEncoded(
                url = "$TIEBA_BASE/mo/q/apubpost?_t=$now",
                body = body,
                headers = mapOf(
                    "Cookie" to TiebaSession.webCookie(),
                    "User-Agent" to HttpClient.WEB_WRITE_UA,
                    "X-Requested-With" to "XMLHttpRequest",
                    "Referer" to "$TIEBA_BASE/p/$tidTrim?lp=5028&mo_device=1&is_jingpost=0&pn=1&",
                    "Origin" to TIEBA_BASE,
                    "Content-Type" to "application/x-www-form-urlencoded",
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if (Regex("timeout|network|socket|ECONN|ENET|connect|resolve", RegexOption.IGNORE_CASE).containsMatchIn(msg)) {
                throw IllegalStateException("网络异常，请检查网络后重试")
            }
            throw IllegalStateException("回复失败：${msg.ifEmpty { "接口无响应" }}")
        }
        val j = try {
            JSONObject(resp)
        } catch (e: Exception) {
            throw IllegalStateException("回复失败：响应格式异常，可能触发了验证码或贴吧风控")
        }
        val no = j.optString("no", "")
        if (no == "0") return PublishResult(true, "回复成功")
        val errMsg = j.optString("error", "").ifEmpty { j.optString("error_msg", "") }
        if (no == "3" || errMsg.contains("tbs") || errMsg.contains("登录")) {
            TiebaSession.clearTbs()
            throw IllegalStateException("回复失败：登录凭证已更新，请再点一次发布")
        }
        throw IllegalStateException(humanizeImageError(no.toIntOrNull() ?: -1, errMsg.ifEmpty { "回复失败（错误码 $no）" }))
    }

    // ============================================================ 辅助

    private val fidCache = HashMap<String, String>()

    suspend fun resolveForumId(forumName: String, fallback: String = ""): String {
        if (fallback.trim().isNotEmpty()) return fallback.trim()
        val name = forumName.trim()
        if (name.isEmpty()) throw IllegalStateException("无法获取贴吧 fid，请重新打开贴吧后重试")
        fidCache[name]?.let { if (it.isNotEmpty()) return it }
        val cached = FollowForumCache.load(allowStale = true)
            ?.firstOrNull { it.forumName == name }
            ?.forumId
            .orEmpty()
        if (cached.isNotEmpty()) {
            fidCache[name] = cached
            return cached
        }
        // 对齐鸿蒙 resolveForumId：fnameShareApi 取 fid；失败再从 HTML 里抠 name="fid" value="..."
        val encodedName = URLEncoder.encode(name, "UTF-8")
        val response = runCatching {
            HttpClient.get(
                url = "$TIEBA_BASE/f/commit/share/fnameShareApi?ie=utf-8&fname=$encodedName",
                headers = mapOf(
                    "Accept" to "application/json, text/plain, */*",
                    "User-Agent" to HttpClient.WEB_WRITE_UA,
                    "Referer" to "$TIEBA_BASE/f?kw=$encodedName",
                ),
            )
        }.getOrNull().orEmpty()
        if (response.isNotEmpty()) {
            val j = runCatching { JSONObject(response) }.getOrNull()
            if (j != null) {
                val direct = j.optString("fid", "").ifEmpty { j.optString("forum_id", "") }
                if (direct.isNotEmpty()) {
                    fidCache[name] = direct
                    return direct
                }
                val data = j.optJSONObject("data")
                if (data != null) {
                    val nested = data.optString("fid", "").ifEmpty { data.optString("forum_id", "") }
                    if (nested.isNotEmpty()) {
                        fidCache[name] = nested
                        return nested
                    }
                }
            }
            val m = Regex("name=[\"']fid[\"'][^>]*value=[\"'](\\d+)[\"']", RegexOption.IGNORE_CASE).find(response)
            val htmlFid = m?.groupValues?.getOrNull(1).orEmpty()
            if (htmlFid.isNotEmpty()) {
                fidCache[name] = htmlFid
                return htmlFid
            }
        }
        throw IllegalStateException("无法获取贴吧 fid，请重新打开贴吧后重试")
    }

    /** 发图引用已有图：从 URL 提取 pic hash（对齐鸿蒙 `ReplySheet.extractPicHash`） */
    fun extractPicHash(url: String): String {
        val markers = listOf("/pic/item/", "/abpic/item/")
        for (marker in markers) {
            val startIdx = url.indexOf(marker)
            if (startIdx >= 0) {
                val start = startIdx + marker.length
                var end = start
                while (end < url.length) {
                    val c = url[end]
                    if (c == '.' || c == '?' || c == '/') break
                    end++
                }
                val hash = url.substring(start, end)
                if (hash.length in 20..64) return hash
            }
        }
        val lower = url.lowercase()
        var extIdx = -1
        for (ext in listOf(".jpg", ".jpeg", ".png", ".gif", ".webp")) {
            val idx = lower.lastIndexOf(ext)
            if (idx > extIdx) extIdx = idx
        }
        if (extIdx > 0) {
            var s = extIdx
            while (s > 0) {
                val c = url[s - 1]
                val hex = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
                if (!hex) break
                s--
            }
            val hash = url.substring(s, extIdx)
            if (hash.length in 24..64) return hash
        }
        return ""
    }

    private fun assertWriteReady(forumName: String, title: String, content: String) {
        if (!AuthManager.isLoggedIn) throw IllegalStateException("请先登录贴吧账号")
        if (forumName.trim().isEmpty()) throw IllegalStateException("缺少贴吧名称")
        if (title.trim().length > 100) throw IllegalStateException("标题过长，请控制在 100 字以内")
        if (content.trim().isEmpty()) throw IllegalStateException("内容不能为空")
        if (content.trim().length > 10000) throw IllegalStateException("内容过长，请控制在 10000 字以内")
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    private suspend fun submitWrite(url: String, form: Map<String, String>, actionName: String): PublishResult {
        val body = form.entries.joinToString("&") { (k, v) -> "${encode(k)}=${encode(v)}" }
        val response = try {
            HttpClient.postEncoded(
                url = url,
                body = body,
                headers = mapOf(
                    "Cookie" to TiebaSession.webCookie(),
                    "Content-Type" to "application/x-www-form-urlencoded; charset=UTF-8",
                    "User-Agent" to HttpClient.WEB_WRITE_UA,
                    "Accept" to "application/json, text/plain, */*",
                    "Origin" to TIEBA_BASE,
                    "Referer" to "$TIEBA_BASE/",
                    "X-Requested-With" to "XMLHttpRequest",
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if (Regex("timeout|network|socket|ECONN|ENET|connect|resolve", RegexOption.IGNORE_CASE).containsMatchIn(msg)) {
                throw IllegalStateException("网络异常，请检查网络后重试")
            }
            throw IllegalStateException("${actionName}失败：${msg.ifEmpty { "接口无响应" }}")
        }
        val payload = try {
            JSONObject(response)
        } catch (e: Exception) {
            throw IllegalStateException("${actionName}响应格式异常，可能触发了验证码或贴吧风控")
        }
        val code = readString(payload, "no", "err_code", "errno", "error_code").ifEmpty { "0" }
        val message = readString(payload, "error", "errmsg", "error_msg", "message")
        if (code != "0") {
            if (code == "3" || message.contains("tbs") || message.contains("登录")) {
                TiebaSession.clearTbs()
                throw IllegalStateException("登录凭证已更新，请再点一次发布")
            }
            throw IllegalStateException(humanizeError(code.toIntOrNull() ?: -1, message.ifEmpty { "${actionName}失败，请稍后重试" }))
        }
        val tid = readString(payload, "tid", "thread_id")
        val newPid = readString(payload, "pid", "post_id")
        return PublishResult(
            success = true,
            message = message.ifEmpty { "${actionName}成功" },
            tid = tid.ifEmpty { null },
            newPid = newPid.ifEmpty { null },
        )
    }

    private fun readString(o: JSONObject, vararg keys: String): String {
        for (k in keys) {
            if (o.has(k) && !o.isNull(k)) {
                val v = o.opt(k)?.toString().orEmpty()
                if (v.isNotEmpty() && v != "null") return v
            }
        }
        return ""
    }

    fun humanizeError(code: Int, raw: String): String {
        val msg = raw.trim()
        if (msg.isNotEmpty() && msg.any { it in '\u4e00'..'\u9fa5' }) return msg
        return when (code) {
            4 -> "账号或所在吧被禁言，暂时无法回复"
            3280001 -> "操作太频繁，请稍后再试"
            240004 -> "内容包含敏感信息，请修改后重试"
            else -> msg.ifEmpty { "发布失败（错误码 $code），请稍后重试" }
        }
    }

    fun humanizeImageError(code: Int, raw: String): String {
        val msg = raw.trim()
        if (Regex("不适当|广告|审核|敏感").containsMatchIn(msg)) {
            return "发布被审核拦截：$msg（图片可能未通过审核，换个图片试试）"
        }
        return humanizeError(code, msg)
    }
}
