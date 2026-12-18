package com.tiebapura.app.data.repository

import android.os.Build
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.model.MemePackage
import com.tiebapura.app.data.model.MemePic
import com.tiebapura.app.data.model.MyMemeData
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaSession
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * 表情包协议（对齐鸿蒙 `TiebaService.memeGet / fetchMemeShop / fetchMyMemeData /
 * fetchMemeDetail / collectMeme`）。
 *
 * 注意：收藏图片/收藏表情在 UI 侧走本地 `LocalMemeStore`（P4.17/P4.6 源码实况）；
 * 账号级 `collect` 接口保留完整实现供后续使用，不混入当前收藏交互。
 */
class MemeRepository {

    companion object {
        private const val MEME_UA = "bdtb for Android 22.15.1.1"
        private const val MEME_TIMEOUT_MS = 20_000L
        private const val CACHE_TTL_MS = 5 * 60 * 1000L

        @Volatile
        private var myCache: MyMemeData? = null

        @Volatile
        private var myCacheAt: Long = 0L

        @Volatile
        private var shopCache: List<MemePackage>? = null

        @Volatile
        private var shopCacheAt: Long = 0L

        /** 表情包面板数据缓存（5 分钟）：二次打开/切换 tab 秒出；失败回退旧缓存 */
        suspend fun loadMyMemeCached(force: Boolean = false): MyMemeData? {
            val now = System.currentTimeMillis()
            val cached = myCache
            if (!force && cached != null && now - myCacheAt < CACHE_TTL_MS) return cached
            val fresh = runCatching { MemeRepository().fetchMyMemeData() }.getOrNull() ?: return cached
            myCache = fresh
            myCacheAt = System.currentTimeMillis()
            return fresh
        }

        suspend fun loadMemeShopCached(force: Boolean = false): List<MemePackage>? {
            val now = System.currentTimeMillis()
            val cached = shopCache
            if (!force && cached != null && now - shopCacheAt < CACHE_TTL_MS) return cached
            val fresh = runCatching { MemeRepository().fetchMemeShop() }.getOrNull() ?: return cached
            shopCache = fresh
            shopCacheAt = System.currentTimeMillis()
            return fresh
        }
    }

    private suspend fun memeGet(pathname: String, extra: Map<String, String> = emptyMap()): JSONObject {
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) throw IllegalStateException("请先登录贴吧账号")
        val cuid = TiebaSession.clientCuid()
        val form = linkedMapOf(
            "BDUSS" to bduss,
            "_client_type" to "2",
            "_client_version" to "22.15.1.1",
            "cuid" to cuid,
            "cuid_galaxy2" to cuid,
            "cuid_gid" to "",
            "from" to "tieba",
            "model" to Build.MODEL,
            "net_type" to "1",
            "timestamp" to (System.currentTimeMillis() / 1000).toString(),
        )
        form.putAll(extra)
        form["sign"] = Sign.clientSign(form)
        val url = "https://tiebac.baidu.com$pathname?${Sign.query(form)}"
        val resp = withTimeout(MEME_TIMEOUT_MS) {
            HttpClient.get(
                url = url,
                headers = mapOf(
                    "User-Agent" to MEME_UA,
                    "Accept" to "application/json",
                ),
                withCookie = false,
            )
        }
        val j = JSONObject(resp)
        val code = j.optString("error_code", "")
        if (code.isNotEmpty() && code != "0") {
            val msg = j.optString("error_msg", "").ifEmpty { "表情接口错误 $code" }
            throw IllegalStateException(msg)
        }
        return j
    }

    suspend fun fetchMemeShop(): List<MemePackage> {
        val j = memeGet("/c/e/meme/shop")
        return parseMemePackages(j)
    }

    suspend fun fetchMyMemeIds(): Pair<List<String>, List<String>> {
        val j = memeGet("/c/e/meme/getAllMeme")
        val data = j.optJSONObject("data") ?: JSONObject()
        val picArr = data.optJSONArray("pic_ids")
        val picIds = ArrayList<String>()
        if (picArr != null) {
            for (i in 0 until picArr.length()) picIds.add(picArr.opt(i)?.toString().orEmpty())
        }
        val pkgRaw = data.optString("package_ids", "")
        val packageIds = if (pkgRaw.isEmpty()) emptyList() else pkgRaw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return picIds to packageIds
    }

    suspend fun fetchMemeDetail(picId: String): MemePic? {
        val j = memeGet("/c/e/meme/detail", mapOf("pic_id" to picId))
        val data = j.optJSONObject("data") ?: return null
        val info = data.optJSONObject("pic_info") ?: return null
        return MemePic(
            picId = info.optString("pic_id", picId),
            url = info.optString("pic_url", ""),
            thumbnail = info.optString("thumbnail", info.optString("pic_url", "")),
            width = info.optInt("width", 0),
            height = info.optInt("height", 0),
        )
    }

    /** 我的表情数据（getAllMeme 一次解析；pic_ids 是对象数组） */
    suspend fun fetchMyMemeData(): MyMemeData {
        val j = memeGet("/c/e/meme/getAllMeme")
        val data = j.optJSONObject("data") ?: JSONObject()
        val pics = ArrayList<MemePic>()
        val picArr = data.optJSONArray("pic_ids")
        if (picArr != null) {
            for (i in 0 until picArr.length()) {
                val p = picArr.optJSONObject(i) ?: continue
                val picId = p.optString("pic_id", "")
                if (picId.isEmpty()) continue
                pics.add(
                    MemePic(
                        picId = picId,
                        url = p.optString("pic_url", ""),
                        thumbnail = p.optString("thumbnail", p.optString("pic_url", "")),
                        width = p.optInt("width", 0),
                        height = p.optInt("height", 0),
                        sharpText = p.optString("sharp_text", ""),
                    ),
                )
            }
        }
        val pkgRaw = data.optString("package_ids", "")
        val packageIds = if (pkgRaw.isEmpty()) emptyList() else pkgRaw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return MyMemeData(pics, packageIds)
    }

    private suspend fun pic2id(picUrl: String): JSONObject {
        val j = memeGet("/c/e/meme/pic2id", mapOf("pic_url" to picUrl))
        val picId = j.optString("pic_id", "")
        if (picId.isEmpty()) throw IllegalStateException("图片转表情失败：服务端未返回表情 id")
        return j
    }

    /** 收藏图片/表情（pic2id → collect；当前 UI 收藏走本地 LocalMemeStore，本方法保留完整协议） */
    suspend fun collectMeme(picUrl: String): Boolean {
        val pidInfo = pic2id(picUrl)
        val picId = pidInfo.optString("pic_id", "")
        val bduss = AuthManager.bduss.orEmpty()
        if (bduss.isEmpty()) throw IllegalStateException("请先登录贴吧账号")
        val cuid = TiebaSession.clientCuid()
        val tbs = TiebaSession.fetchTbs()
        val uid = AuthManager.userId
        val emotion = JSONObject()
            .put("pid", picId)
            .put("pkgId", "0")
            .put("picUrl", pidInfo.optString("pic_url", ""))
            .put("thumbnail", pidInfo.optString("thumbnail", ""))
            .put("width", pidInfo.optString("width", ""))
            .put("height", pidInfo.optString("height", ""))
            .put("uid", uid)
            .put("backup", "")
            .toString()
        val form = linkedMapOf(
            "BDUSS" to bduss,
            "_client_type" to "2",
            "_client_version" to "22.15.1.1",
            "cuid" to cuid,
            "cuid_galaxy2" to cuid,
            "cuid_gid" to "",
            "from" to "tieba",
            "model" to Build.MODEL,
            "net_type" to "1",
            "timestamp" to (System.currentTimeMillis() / 1000).toString(),
            "tbs" to tbs,
            "emotions" to "[$emotion]",
        )
        form["sign"] = Sign.clientSign(form)
        val body = form.entries.joinToString("&") { (k, v) -> "${Sign.query(mapOf(k to v))}" }
        val resp = withTimeout(MEME_TIMEOUT_MS) {
            HttpClient.postEncoded(
                url = "https://tiebac.baidu.com/c/e/meme/collect?cmd=UserCollect",
                body = body,
                headers = mapOf(
                    "User-Agent" to MEME_UA,
                    "Cookie" to "ka=open; CUID=$cuid",
                    "Accept" to "application/json",
                ),
            )
        }
        val j = JSONObject(resp)
        val code = j.optString("error_code", "")
        if (code == "0") return true
        throw IllegalStateException(j.optString("error_msg", "").ifEmpty { "收藏失败（错误码 $code）" })
    }

    private fun parseMemePackages(j: JSONObject): List<MemePackage> {
        val data = j.optJSONObject("data") ?: return emptyList()
        val list = data.optJSONArray("package_list") ?: return emptyList()
        val out = ArrayList<MemePackage>(list.length())
        for (i in 0 until list.length()) {
            val p = list.optJSONObject(i) ?: continue
            val pics = ArrayList<MemePic>()
            val rawPics = p.optJSONArray("pics")
            if (rawPics != null) {
                for (k in 0 until rawPics.length()) {
                    val pic = rawPics.optJSONObject(k) ?: continue
                    pics.add(
                        MemePic(
                            picId = pic.optString("id", ""),
                            url = pic.optString("url", ""),
                            thumbnail = pic.optString("thumbnail", pic.optString("url", "")),
                            width = pic.optInt("width", 0),
                            height = pic.optInt("height", 0),
                        ),
                    )
                }
            }
            out.add(
                MemePackage(
                    pckId = p.optString("id", ""),
                    name = p.optString("name", ""),
                    cover = p.optString("cover", ""),
                    count = p.optInt("num", pics.size),
                    pics = pics,
                ),
            )
        }
        return out
    }
}
