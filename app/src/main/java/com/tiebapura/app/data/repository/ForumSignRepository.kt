package com.tiebapura.app.data.repository

import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaSession
import kotlinx.coroutines.delay
import org.json.JSONObject

data class SignForumResult(val signDays: Int, val bonusNum: Int)

data class ForumSignState(val signed: Boolean, val days: Int, val rank: Int)

/**
 * 签到协议层（1:1 移植鸿蒙 `TiebaService` 签到三件套，批 3 一键签到直接复用）：
 *
 * - 单吧：POST `c/c/forum/sign`，表单核心 kw + tbs；**固定签名**
 *   `md5(kw=..tbs=..tiebaclient!!!)` 取**大写**——此前改 signTiebaForm（小写）并带入 fid
 *   服务端报签名错误，鸿蒙已实证恢复历史签名方式；160002 =「已签过」按幂等成功处理。
 * - 官方批量：POST `c/c/forum/msign`（对齐 TiebaLite OfficialTiebaApi.mSignFlow），
 *   form：BDUSS + forum_ids + tbs + _client_version + authsid(+stoken/user_id) + sign；
 *   响应 info[]：{ forum_id, forum_name, signed }，signed=='1' 表示服务端已代签；
 *   单批失败不影响整体（该批回落逐吧签到由调用方处理）。
 * - 签到态查询：modern JSON `c/f/frs/page` rn=1 → forum.sign_in_info.user_info
 *   （is_sign_in / cont_sign_num / user_sign_rank）。走 JSON 侧是因为 protobuf schema
 *   不含签到字段；失败返回 null，调用方静默回落 ForumSignStore 本地记录。
 */
class ForumSignRepository {

    suspend fun sign(kw: String, forumId: String = ""): SignForumResult {
        val name = kw.trim()
        if (name.isEmpty()) throw IllegalStateException("缺少吧名，无法签到")
        val tbs = try {
            TiebaSession.fetchTbs()
        } catch (e: Exception) {
            throw IllegalStateException("签到失败：获取凭证失败（${e.message ?: "未知"}）")
        }

        // 固定签名：只取 kw + tbs，追加密钥后取大写 MD5（历史签名方式，勿改 signTiebaForm）
        val sign = Sign.md5Hex("kw=${name}tbs=${tbs}tiebaclient!!!").uppercase()
        val form = linkedMapOf(
            "kw" to name,
            "tbs" to tbs,
            "sign" to sign,
        )
        val raw = HttpClient.postForm(
            url = "https://c.tieba.baidu.com/c/c/forum/sign",
            form = form,
            headers = mapOf(
                "Accept" to "application/json, text/plain, */*",
                "User-Agent" to "tieba/12.41.7.1",
                "Referer" to "https://tieba.baidu.com/",
            ),
            withCookie = true,
        )
        val payload = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw IllegalStateException("签到响应解析失败")
        }
        val errorCode = listOf("error_code", "errno", "no")
            .firstOrNull { payload.has(it) }?.let { payload.opt(it)?.toString().orEmpty() } ?: "0"
        // 160002：服务端返回「已经签过」，属于已完成状态，不按失败处理
        if (errorCode == "160002") return SignForumResult(signDays = 0, bonusNum = 0)
        if (errorCode.isNotEmpty() && errorCode != "0" && errorCode != "null") {
            val msg = listOf("error_msg", "errmsg", "error")
                .firstOrNull { payload.has(it) }?.let { payload.optString(it) }.orEmpty()
            throw IllegalStateException(msg.ifEmpty { "签到失败（$errorCode）" })
        }
        val bonus = listOf("sign_bonus_num", "signBonusNum")
            .firstOrNull { payload.has(it) }?.let { payload.opt(it)?.toString()?.toIntOrNull() } ?: 0
        var days = 0
        payload.optJSONObject("user_sign")?.let { us ->
            days = listOf("sign_days", "signDays", "continuous_sign_days", "continuousSignDays")
                .firstOrNull { us.has(it) }?.let { us.opt(it)?.toString()?.toIntOrNull() } ?: 0
            if (days == 0) {
                days = listOf("bubble_num", "bubbleNum")
                    .firstOrNull { us.has(it) }?.let { us.opt(it)?.toString()?.toIntOrNull() } ?: 0
            }
        }
        if (days == 0) {
            payload.optJSONObject("user_info")?.let { ui ->
                days = listOf("user_sign_days", "userSignDays", "sign_days")
                    .firstOrNull { ui.has(it) }?.let { ui.opt(it)?.toString()?.toIntOrNull() } ?: 0
            }
        }
        return SignForumResult(signDays = days, bonusNum = bonus)
    }

    /** 官方一键签到：返回「服务端已完成签到」的吧 id 列表；单批失败不影响整体 */
    suspend fun signOfficial(forumIds: List<String>): List<String> {
        val ids = LinkedHashSet<String>()
        forumIds.forEach { raw ->
            val id = raw.trim()
            if (id.isNotEmpty()) ids.add(id)
        }
        if (ids.isEmpty()) return emptyList()

        val tbs = try {
            TiebaSession.fetchTbs()
        } catch (e: Exception) {
            throw IllegalStateException("一键签到失败：获取凭证失败（${e.message ?: "未知"}）")
        }
        val stoken = AuthManager.stoken.orEmpty()
        val userId = AuthManager.userId

        val signed = ArrayList<String>()
        var start = 0
        while (start < ids.size) {
            val chunk = ids.toList().subList(start, minOf(start + MSIGN_BATCH_SIZE, ids.size))
            val form = linkedMapOf(
                "BDUSS" to AuthManager.bduss.orEmpty(),
                "forum_ids" to chunk.joinToString(","),
                "tbs" to tbs,
                "_client_version" to "11.10.8.6",
                "authsid" to "null",
            )
            if (stoken.isNotEmpty()) form["stoken"] = stoken
            if (userId.isNotEmpty()) form["user_id"] = userId
            form["sign"] = Sign.clientSign(form)
            runCatching {
                val raw = HttpClient.postForm(
                    url = "https://tiebac.baidu.com/c/c/forum/msign",
                    form = form,
                    headers = mapOf(
                        "Accept" to "application/json, text/plain, */*",
                        "User-Agent" to "tieba/11.10.8.6",
                        "Referer" to "https://tieba.baidu.com/",
                    ),
                    withCookie = true,
                )
                val payload = JSONObject(raw)
                val code = listOf("error_code", "errno", "no")
                    .firstOrNull { payload.has(it) }?.let { payload.opt(it)?.toString().orEmpty() } ?: "0"
                if (code.isNotEmpty() && code != "0" && code != "null") return@runCatching
                val info = payload.optJSONArray("info")
                    ?: payload.optJSONObject("data")?.optJSONArray("info")
                    ?: return@runCatching
                for (i in 0 until info.length()) {
                    val item = info.optJSONObject(i) ?: continue
                    val id = listOf("forum_id", "forumId")
                        .firstOrNull { item.has(it) }?.let { item.opt(it)?.toString().orEmpty() }.orEmpty()
                    if (id.isEmpty()) continue
                    // signed === '1'：服务端已代为签到（含今日此前已签到）
                    if (item.opt("signed")?.toString() == "1") signed.add(id)
                }
            }
            start += MSIGN_BATCH_SIZE
            if (start < ids.size) delay(300)
        }
        return signed
    }

    /**
     * 服务端权威签到态（modern JSON frs/page rn=1）。失败返回 null（静默回落本地记录）。
     */
    suspend fun fetchState(forumName: String): ForumSignState? {
        val kw = forumName.trim()
        if (kw.isEmpty()) return null
        return runCatching {
            val form = linkedMapOf(
                "_client_version" to "11.10.8.6",
                "_client_type" to "2",
                "_os_version" to "26",
                "client_type" to "2",
                "kw" to kw,
                "pn" to "1",
                "rn" to "1",
                "sort_type" to "0",
                "is_good" to "0",
                "q_type" to "2",
                "st_type" to "tb_forumlist",
                "with_group" to "0",
                "scr_dip" to "1",
                "scr_h" to "800",
                "scr_w" to "360",
            )
            form["sign"] = Sign.clientSign(form)
            val raw = HttpClient.postEncoded(
                url = "https://c.tieba.baidu.com/c/f/frs/page",
                body = Sign.query(form.toSortedMap()),
                headers = mapOf(
                    "User-Agent" to "bdtb for Android 11.10.8.6",
                    "Accept" to "application/json",
                    "Origin" to "https://tieba.baidu.com",
                    "Referer" to "https://tieba.baidu.com/",
                ),
                withCookie = true,
            )
            val payload = JSONObject(raw)
            val forum = payload.optJSONObject("forum") ?: return null
            val userInfo = forum.optJSONObject("sign_in_info")?.optJSONObject("user_info")
                ?: return null
            ForumSignState(
                signed = userInfo.opt("is_sign_in")?.toString() == "1",
                days = userInfo.opt("cont_sign_num")?.toString()?.toIntOrNull() ?: 0,
                rank = userInfo.opt("user_sign_rank")?.toString()?.toIntOrNull() ?: 0,
            )
        }.getOrNull()
    }

    private companion object {
        const val MSIGN_BATCH_SIZE = 200
    }
}
