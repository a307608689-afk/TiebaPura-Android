package com.tiebapura.app.data.sync

import android.util.Base64
import com.tiebapura.app.data.net.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * WebDAV 协议客户端（对齐鸿蒙 `WebDavClient.ets`，方案 §4.2）。
 *
 * - 只依赖 `HttpClient.requestCustom`（独立通道，不注入贴吧 Cookie/UA，凭据不出域）；
 * - 成功 = 2xx（含 207 Multi-Status；测试连接只需 2xx 状态即可判定）；
 * - MKCOL 幂等：坚果云对已存在目录返回 405，内部吞掉按成功处理；
 * - GET 带 If-None-Match：远端未变（304）返回 null，`outEtag` 回传服务器 ETag；
 * - 网络异常自动重试一次（间隔 800ms）；服务器明确拒绝（4xx/5xx）不重试。
 */
object WebDavClient {

    /** 错误分类：auth=401/403，notfound=404，network=IO/超时，server=其余 4xx/5xx */
    class DavError(val kind: String, val status: Int, message: String) : IOException(message)

    /** 缺省 WebDAV 端点（坚果云；设置页「服务器地址」可换成任意 WebDAV 网盘） */
    const val DEFAULT_SERVER: String = "https://dav.jianguoyun.com/dav/"

    /** 服务器地址收敛：trim、空回缺省、裸域名补 https 前缀（容错）、保证以 / 结尾 */
    fun normalizeServer(server: String): String {
        var s = server.trim()
        if (s.isEmpty()) s = DEFAULT_SERVER
        if (!s.startsWith("http")) s = "https://$s"
        if (!s.endsWith("/")) s = "$s/"
        return s
    }

    /** Basic Auth 头值（坚果云：账号邮箱 + 应用密码，非登录密码） */
    fun basicAuth(account: String, appPassword: String): String {
        val raw = "$account:$appPassword"
        return "Basic " + Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    /** 路径编码：按 '/' 分段各段 encodeURIComponent（中文目录/账号兼容），空段收敛 */
    fun encodePath(path: String): String =
        path.split('/').filter { it.isNotEmpty() }.joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8") }

    /** 完整文件 URL：server 为 WebDAV 根端点，dir 形如 `/TiebaPura/`，segments 为其下相对路径段 */
    fun fileUrl(server: String, dir: String, segments: List<String>): String =
        "${normalizeServer(server)}${encodePath("${dir.trimEnd('/')}/${segments.joinToString("/")}")}"

    /**
     * 目录 URL（末尾补 '/'，MKCOL / PROPFIND 用）。
     * dir 为 '/' 或空 = 服务器根目录（normalizeServer 已保证尾斜杠），
     * 不再额外拼 '/'——否则拼出 `/dav//` 双斜杠，坚果云对双斜杠返回 404。
     */
    fun dirUrl(server: String, dir: String): String {
        val path = encodePath(dir.trimEnd('/'))
        return if (path.isEmpty()) normalizeServer(server) else "${normalizeServer(server)}$path/"
    }

    /** 写文件（同步推送 / 全量上传）：body 为 JSON 文本 */
    suspend fun put(url: String, body: String, auth: String) {
        request("PUT", url, body, auth)
    }

    /**
     * 读文件（同步拉取）。`etag` 非空时带 If-None-Match：远端未变（304）返回 **null**；
     * `outEtag` 回传本次响应 ETag（200 时为服务器新值、304 时为空串）。
     * 404 抛 [DavError]（kind=notfound）——调用方视为「远端无数据」走全量推送。
     */
    suspend fun get(url: String, auth: String, etag: String? = null, outEtag: MutableList<String>? = null): String? {
        return try {
            val extra = if (!etag.isNullOrEmpty()) mapOf("If-None-Match" to etag) else null
            request("GET", url, null, auth, extra, outEtag)
        } catch (e: HttpCode304) {
            null
        }
    }

    /** 304 内部短路标记（request 统一抛出，get 捕获转 null） */
    private class HttpCode304 : IOException("HTTP 304")

    /** PROPFIND Depth:0 探目录（测试连接专用：2xx 即认证通过且目录可达） */
    suspend fun propfind(url: String, auth: String) {
        request("PROPFIND", url, null, auth, mapOf("Depth" to "0"))
    }

    /** MKCOL 建目录（幂等：201=新建；405=已存在，按成功处理） */
    suspend fun mkcol(url: String, auth: String) {
        try {
            request("MKCOL", url, null, auth)
        } catch (e: DavError) {
            if (e.status == 405) return
            throw e
        }
    }

    /** DELETE（「清除云端同步数据」兜底用；404 视为已清空，幂等成功） */
    suspend fun del(url: String, auth: String) {
        try {
            request("DELETE", url, null, auth)
        } catch (e: DavError) {
            if (e.status == 404) return
            throw e
        }
    }

    /** 统一底层请求（含一次网络重试，间隔 800ms）：Authorization 必带；extra 附加协议头（Depth 等） */
    private suspend fun request(
        method: String,
        url: String,
        body: String?,
        auth: String,
        extra: Map<String, String>? = null,
        outEtag: MutableList<String>? = null,
    ): String = withContext(Dispatchers.IO) {
        try {
            requestOnce(method, url, body, auth, extra, outEtag)
        } catch (e: DavError) {
            if (e.kind != "network") throw e
            delay(800)
            requestOnce(method, url, body, auth, extra, outEtag)
        } catch (e: HttpCode304) {
            throw e
        }
    }

    private suspend fun requestOnce(
        method: String,
        url: String,
        body: String?,
        auth: String,
        extra: Map<String, String>?,
        outEtag: MutableList<String>?,
    ): String {
        val headers = HashMap<String, String>()
        headers["Authorization"] = auth
        if (body != null) headers["Content-Type"] = "application/json; charset=utf-8"
        extra?.forEach { (k, v) -> headers[k] = v }
        return try {
            val resp = HttpClient.requestCustom(url, method, body, headers)
            outEtag?.clear()
            outEtag?.add(resp.etag)
            resp.body
        } catch (e: HttpClient.HttpCodeException) {
            if (e.code == 304) throw HttpCode304()
            val kind = when {
                e.code == 401 || e.code == 403 -> "auth"
                e.code == 404 -> "notfound"
                e.code < 400 || e.code >= 600 -> "network"
                else -> "server"
            }
            throw DavError(kind, e.code, "WebDAV $method HTTP ${e.code}")
        } catch (e: IOException) {
            if (e is DavError) throw e
            throw DavError("network", 0, e.message ?: "network")
        }
    }
}
