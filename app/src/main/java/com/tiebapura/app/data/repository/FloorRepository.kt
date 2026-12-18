package com.tiebapura.app.data.repository

import android.os.Build
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.model.SubPostDetail
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.proto.PbFloorResponse
import com.tiebapura.app.data.proto.TiebaProtoDecoder
import com.tiebapura.app.data.proto.TiebaProtoSchema
import com.tiebapura.app.data.proto.pbFloorRequest

/**
 * 楼中楼详情（`c/f/pb/floor?cmd=302002`，protobuf）。
 *
 * 版本门控同详情页：`_client_version` / UA = `22.11.1.0`（低于此版本楼中楼**图片字段**全空）。
 */
class FloorRepository {

    suspend fun fetchFloor(tid: Long, pid: Long, page: Int = 1): PbFloorResponse {
        val common = TiebaProtoSchema.commonRequest(
            mapOf(
                "_client_type" to 2,
                "_client_version" to "22.11.1.0",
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

        val body = TiebaProtoSchema.pbFloorRequest(tid, pid, page, common)

        val bytes = HttpClient.postProtoMultipart(
            url = "https://tiebac.baidu.com/c/f/pb/floor?cmd=302002",
            body = body,
            headers = mapOf(
                "User-Agent" to "tieba/22.11.1.0",
                "Accept" to "application/octet-stream",
                "X-BD-DATA-TYPE" to "protobuf",
                "Client-Type" to "2",
                "Charset" to "UTF-8",
                "Referer" to "https://tieba.baidu.com/",
            ),
        )

        val decoded = TiebaProtoDecoder.decodePbFloorResponse(bytes)
        val error = decoded.error
        if (error != null && error.errorCode != 0) {
            throw IllegalStateException(
                error.userMsg.ifEmpty { error.errorMsg.ifEmpty { "楼中楼接口错误 ${error.errorCode}" } },
            )
        }
        return decoded
    }

    /** 映射版：楼中楼详情（父楼层 + 评论列表；引用头去冒号 / 楼中楼图同源） */
    suspend fun fetchSubPostDetail(
        tid: Long,
        parentPid: Long,
        parentFloor: Int = 0,
        page: Int = 1,
    ): SubPostDetail {
        val raw = fetchFloor(tid, parentPid, page)
        return DetailContentMapper.mapPbFloorResponse(raw, tid, parentPid.toString(), parentFloor)
    }
}
