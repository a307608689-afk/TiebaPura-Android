package com.tiebapura.app.data.net

import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.diag.DiagBeacon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * HTTP 基座。
 *
 * Cookie 策略（鸿蒙踩过的坑）：
 * - **默认不带登录 Cookie**（游客态）。web 端点（`/mo/q/search/` 系列）对「有 BDUSS 无 STOKEN」
 *   的组合会命中风控恒空，所以搜索类一律 `withCookie = false`；
 * - 客户端端点（`c/f/forum/like`、`c/f/frs/page`、`pb/page`…）显式 `withCookie = true`。
 *
 * 待补（F-011）：图片专用通道（独立并发/超时）、重试与错误分类、网页写通道（web tbs + X-Requested-With）。
 */
object HttpClient {

    /** 网页写通道统一 UA（与鸿蒙 `WEB_WRITE_UA` 逐字一致：apubpost / cooluploadpic / submitWrite 共用） */
    const val WEB_WRITE_UA: String =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"

    /**
     * 接口通道。`maxRequestsPerHost` 从默认 5 提到 10：
     * 翻页请求与「昵称校准（profile）」都打 `c.tieba.baidu.com`，
     * 一页 5 个占位昵称就会**占满并发槽**，让下一页请求排队 —— 这是「翻页忽快忽慢」的来源之一。
     */
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .dispatcher(Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 10
        })
        .build()

    /**
     * 图片专用通道：与接口请求**隔离**。
     *
     * OkHttp 默认 `maxRequestsPerHost = 5`，而首页一屏就有 ~12 个头像 + 若干大图，
     * 全挤在同几个 CDN host 上排队 —— 这是「图都能加载出来但很慢」的主因。
     * 这里放宽到 12/32，并单独连接池，接口请求不会被图片拖慢。
     */
    private val imageClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .dispatcher(Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 12
        })
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .build()

    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        withCookie: Boolean = false,
    ): String {
        val builder = Request.Builder().url(url)
        applyHeaders(builder, headers, withCookie)
        return execute(builder.get().build())
    }

    data class RawResponse(val code: Int, val location: String?, val body: String)

    /**
     * 不自动跟随重定向的 GET（用于 web tbs 探测：服务端可能 302 到 http，OkHttp 默认跟随会触发
     * targetSdk 37 的 CLEARTEXT 拦截；由调用方手动把 Location 升级为 https 后重试）。
     */
    suspend fun getRaw(
        url: String,
        headers: Map<String, String> = emptyMap(),
        withCookie: Boolean = false,
    ): RawResponse = withContext(Dispatchers.IO) {
        val noRedirect = client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        val builder = Request.Builder().url(url)
        applyHeaders(builder, headers, withCookie)
        noRedirect.newCall(builder.get().build()).execute().use { resp ->
            RawResponse(
                code = resp.code,
                location = resp.header("Location"),
                body = if (resp.isSuccessful) resp.body.string() else "",
            )
        }
    }

    /**
     * 二进制 GET（图片专用；不能走 String，否则二进制被 UTF-8 解码破坏）。
     *
     * **随协程取消**：卡片滚出屏幕时 Compose 会取消 `produceState`，这里同步 `call.cancel()`，
     * 把并发槽立刻让给屏上的图 —— 否则快速滑动会把队列塞满，屏上的图反而排队等。
     */
    suspend fun getBytes(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): ByteArray = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
        applyHeaders(builder, headers, false)
        val call = imageClient.newCall(builder.get().build())
        val handle = coroutineContext[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} ${resp.message}")
                resp.body.bytes()
            }
        } finally {
            handle?.dispose()
        }
    }

    suspend fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
        withCookie: Boolean = false,
    ): String {
        val body = FormBody.Builder().apply {
            form.forEach { (k, v) -> add(k, v) }
        }.build()
        val builder = Request.Builder().url(url).post(body)
        applyHeaders(builder, headers, withCookie)
        return execute(builder.build())
    }

    /** 已编码好的 `k=v&k=v` 请求体（客户端端点用，键序由调用方保证已排序） */
    suspend fun postEncoded(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        withCookie: Boolean = false,
    ): String {
        val requestBody = body.toRequestBody("application/x-www-form-urlencoded".toMediaType())
        val builder = Request.Builder().url(url).post(requestBody)
        applyHeaders(builder, headers, withCookie)
        return execute(builder.build())
    }

    /**
     * protobuf 端点专用 multipart（对齐鸿蒙 `postProtoMultipart`）：
     * 边界固定 `--------7da3d81520810*`，部件名 `data`、filename `file`、类型 octet-stream。
     */
    suspend fun postProtoMultipart(
        url: String,
        body: ByteArray,
        headers: Map<String, String> = emptyMap(),
        withCookie: Boolean = true,
    ): ByteArray = withContext(Dispatchers.IO) {
        val boundary = "--------7da3d81520810*"
        val prefix = "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"data\"; filename=\"file\"\r\n" +
            "Content-Type: application/octet-stream\r\n\r\n"
        val suffix = "\r\n--$boundary--\r\n"
        val pre = prefix.toByteArray(Charsets.UTF_8)
        val suf = suffix.toByteArray(Charsets.UTF_8)
        val merged = ByteArray(pre.size + body.size + suf.size)
        System.arraycopy(pre, 0, merged, 0, pre.size)
        System.arraycopy(body, 0, merged, pre.size, body.size)
        System.arraycopy(suf, 0, merged, pre.size + body.size, suf.size)

        val requestBody = merged.toRequestBody("multipart/form-data; boundary=$boundary".toMediaType())
        val builder = Request.Builder().url(url).post(requestBody)
        applyHeaders(builder, headers, withCookie)
        val diag = DiagBeacon.enabled
        val api = if (diag) diagPath(url) else ""
        val t0 = System.currentTimeMillis()
        var logged = false
        try {
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (diag) {
                        DiagBeacon.event(
                            "req", "fail",
                            "api=$api&code=${resp.code}&ms=${System.currentTimeMillis() - t0}&kind=biz&msg=${DiagBeacon.esc("HTTP ${resp.code}".take(60))}",
                        )
                        logged = true
                    }
                    throw IOException("HTTP ${resp.code} ${resp.message}")
                }
                val bytes = resp.body.bytes()
                if (diag) {
                    DiagBeacon.event(
                        "req", "ok",
                        "api=$api&code=${resp.code}&ms=${System.currentTimeMillis() - t0}&len=${bytes.size}",
                    )
                }
                bytes
            }
        } catch (e: IOException) {
            if (diag && !logged) {
                val msg = sanitizeQuery(e.message ?: "网络请求失败，请检查网络连接")
                DiagBeacon.event(
                    "req", "fail",
                    "api=$api&code=-1&ms=${System.currentTimeMillis() - t0}&kind=net&msg=${DiagBeacon.esc(msg.take(60))}",
                )
            }
            throw e
        }
    }

    private fun applyHeaders(
        builder: Request.Builder,
        headers: Map<String, String>,
        withCookie: Boolean,
    ) {
        headers.forEach { (k, v) -> builder.header(k, v) }
        if (withCookie) {
            val cookie = AuthManager.cookie
            if (cookie.isNotEmpty()) builder.header("Cookie", cookie)
        }
    }

    /**
     * 同步执行（OkHttp 阻塞调用）——**随协程取消**。
     *
     * 关键：`withTimeout` 只能中断可挂起点，对 `call.execute()` 这种阻塞调用无效。
     * 这里挂 `invokeOnCompletion { call.cancel() }`，超时/取消时立刻断掉 socket，
     * 首页主接口才能在 7s 准时降级，而不是等满 15s 的 readTimeout。
     */
    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        val call = client.newCall(request)
        val handle = coroutineContext[Job]?.invokeOnCompletion { call.cancel() }
        val diag = DiagBeacon.enabled
        val api = if (diag) diagPath(request.url.toString()) else ""
        val t0 = System.currentTimeMillis()
        var logged = false
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (diag) {
                        val msg = "HTTP ${resp.code} ${resp.message}"
                        DiagBeacon.event(
                            "req", "fail",
                            "api=$api&code=${resp.code}&ms=${System.currentTimeMillis() - t0}&kind=biz&msg=${DiagBeacon.esc(msg.take(60))}",
                        )
                        logged = true
                    }
                    throw IOException("HTTP ${resp.code} ${resp.message}")
                }
                val text = resp.body.string()
                if (diag) {
                    DiagBeacon.event(
                        "req", "ok",
                        "api=$api&code=${resp.code}&ms=${System.currentTimeMillis() - t0}&len=${text.length}",
                    )
                }
                text
            }
        } catch (e: IOException) {
            if (diag && !logged) {
                val msg = sanitizeQuery(e.message ?: "网络请求失败，请检查网络连接")
                DiagBeacon.event(
                    "req", "fail",
                    "api=$api&code=-1&ms=${System.currentTimeMillis() - t0}&kind=net&msg=${DiagBeacon.esc(msg.take(60))}",
                )
            }
            throw e
        } finally {
            handle?.dispose()
        }
    }

    /** §DIAG 诊断用路径：只保留「host + path」，**去掉 query**（可能含 tbs / 搜索词 / 签名） */
    private fun diagPath(url: String): String {
        val s = url.substringBefore('?')
        return if (s.length > 120) s.substring(0, 120) else s
    }

    private fun sanitizeQuery(msg: String): String = msg.replace(Regex("\\?[^\\s]*"), "")

    /** 非 2xx 状态异常（WebDAV 等自定义通道按状态码分类；304 由调用方短路为「远端未变」） */
    class HttpCodeException(val code: Int) : IOException("HTTP $code")

    /** 自定义通道响应：`etag` 供 304 增量拉取 */
    data class CustomResponse(val code: Int, val etag: String, val body: String)

    /** 独立通用通道（不带贴吧 Cookie/UA、独立超时档） */
    private val customClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * 独立通用通道（WebDAV 同步专用）：与接口通道隔离，**不带贴吧 Cookie/UA**，凭据不出域；
     * `method` 任意（PROPFIND / MKCOL / PUT / DELETE / GET…）。随协程取消。
     * 成功（2xx）返回 [CustomResponse]；非 2xx（含 304）抛 [HttpCodeException]。
     */
    suspend fun requestCustom(
        url: String,
        method: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): CustomResponse = withContext(Dispatchers.IO) {
        val m = method.uppercase()
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.header(k, v) }
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        when (m) {
            "GET" -> builder.get()
            "HEAD" -> builder.head()
            "DELETE" -> builder.delete()
            "PUT" -> builder.put((body ?: "").toRequestBody(jsonMedia))
            "POST" -> builder.post((body ?: "").toRequestBody(jsonMedia))
            else -> builder.method(m, body?.toRequestBody(jsonMedia))
        }
        val call = customClient.newCall(builder.build())
        val handle = coroutineContext[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { resp ->
                val etag = resp.header("etag") ?: resp.header("ETag") ?: resp.header("Etag") ?: ""
                val text = resp.body?.string() ?: ""
                if (resp.code !in 200..299) throw HttpCodeException(resp.code)
                CustomResponse(resp.code, etag, text)
            }
        } finally {
            handle?.dispose()
        }
    }
}
