package com.tiebapura.app.data.repository

import android.os.Build

import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.proto.FrsPageResponse
import com.tiebapura.app.data.proto.TiebaProtoDecoder
import com.tiebapura.app.data.proto.TiebaProtoSchema

/**
 * 吧主页列表（`c/f/frs/page?cmd=301001`，protobuf）。
 *
 * 与鸿蒙 `fetchForumThreads`（proto 路径）逐字段对齐：
 * - `common` 用真实 Android 设备信息（**不发 `model=HarmonyOS`**，避免设备指纹与平台不符触发风控）；
 * - `pn` 首页传 **0**（不是 1），后续页传真实页码；
 * - `rn=20` / `rn_need=25`；精选档 `is_good=1` 且 `sort_type` 强制 0；
 * - 响应先解 `error`，非 0 即抛错。
 */
class FrsRepository {

    suspend fun fetchThreads(
        kw: String,
        page: Int = 1,
        sortType: Int = 0,
        isGood: Boolean = false,
        /** 精选二级分类 id（>0 时过滤；**请求体 field 5**——上游实测 field 23 不过滤勿用，spec §2.1） */
        cid: Int = 0,
    ): FrsPageResponse {
        val common = TiebaProtoSchema.commonRequest(
            mapOf(
                "_client_type" to 2,
                "_client_version" to "12.64.1.1",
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

        val fields = buildMap<String, Any> {
            put("kw", kw)
            put("rn", 20)
            put("rn_need", 25)
            put("is_good", if (isGood) 1 else 0)
            put("pn", if (page == 1) 0 else page)
            put("sort_type", if (isGood) 0 else sortType)
            if (cid > 0) put("cid", cid)
        }

        val body = TiebaProtoSchema.frsPageRequest(fields, common)

        val bytes = HttpClient.postProtoMultipart(
            url = "https://c.tieba.baidu.com/c/f/frs/page?cmd=301001",
            body = body,
            headers = mapOf(
                "User-Agent" to "tieba/12.64.1.1",
                "Accept" to "application/octet-stream",
                "X-BD-DATA-TYPE" to "protobuf",
                "Client-Type" to "2",
                "Charset" to "UTF-8",
                "Referer" to "https://tieba.baidu.com/",
            ),
        )

        val decoded = TiebaProtoDecoder.decodeFrsPageResponse(bytes)
        val error = decoded.error
        if (error != null && error.errorCode != 0) {
            throw IllegalStateException(
                error.userMsg.ifEmpty { error.errorMsg.ifEmpty { "贴吧列表接口错误 ${error.errorCode}" } },
            )
        }
        val threads = decoded.data?.threads.orEmpty()
        // 官方信息流广告（ThreadInfo field 113 `ala_info` 存在）整条剔除 ——
        // 吧主页四档 / 热度榜 / 首页关注流聚合全部走本出口，一处收口即全覆盖。
        val kept = threads.filter { !it.hasAlaInfo }
        val data = decoded.data ?: return decoded
        return decoded.copy(data = data.copy(threads = kept))
    }
}
