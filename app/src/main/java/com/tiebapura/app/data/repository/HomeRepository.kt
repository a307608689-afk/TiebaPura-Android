package com.tiebapura.app.data.repository

import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaNet
import com.tiebapura.app.data.proto.PbThread
import com.tiebapura.app.data.proto.PbUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/** 首页帖子卡数据（字段口径逐条对齐鸿蒙 `parseModernThreads`） */
data class HomeThread(
    val tid: Long,
    val postId: String,
    val title: String,
    val forumId: String,
    val forumName: String,
    val forumAvatar: String,
    val authorName: String,
    val authorId: String,
    val authorAvatar: String,
    val replyNum: Int,
    val likeCount: Int,
    val isLiked: Boolean,
    val abstractText: String,
    val images: List<String>,
    /**
     * 与 [images] **严格同序**的缩略档（pb `srcPic` / JSON `src_pic`）。
     *
     * 列表宫格只有 30~105dp，下载 960 大图纯属浪费（一屏 36 张 = 3~5MB）；
     * 用协议自带的缩略档可把字节量压到 1/5~1/10，这是「宫格秒出」的关键。
     * 空串 = 该图没有缩略档，显示层回退 [images] 同下标。
     */
    val imageThumbs: List<String> = emptyList(),
    val imageOrigins: List<String>,
    val createTime: String,
    val isTop: Boolean,
    val isGood: Boolean,
    /** 发帖时间（秒），关注流聚合排序用；推荐流为 0 */
    val sortTs: Long = 0,
)

data class HomePage(
    val list: List<HomeThread>,
    val hasMore: Boolean,
    val page: Int,
    val rawLength: Int,
    val rawHead: String,
)

/**
 * 首页推荐流（`c/f/excellent/personalized`，**JSON 通道**，需登录）。
 *
 * 与鸿蒙 `fetchHomeThreads` 同源：
 * - `load_type` 首页 `1`、后续页 `2`；`pn` 传真实页码；`request_time` 传毫秒时间戳；
 * - 作者优先用 `user_list` 按 id 匹配（含 `name_show`），匹配不到回退 thread 内嵌 author；
 * - 图片取 `media[].pic ?? src_pic ?? big_pic ?? origin_pic`，`imageOrigins` **严格同序**取 `origin_pic`；
 * - `hasMore = has_more == "1" || list.size >= 15`。
 */
class HomeRepository {

    private companion object {
        /** 推荐主接口超时：超时即降级网页兜底，不让用户等满 HttpClient 的 15s */
        const val PRIMARY_TIMEOUT_MS = 7_000L

        /**
         * 单次「加载更多」的目标条数。
         *
         * 探针实测（2026-12，`TP_PROBE`）：`load_type=1&pn=1` **固定只回 3 条**，
         * 深页各回 1~8 条，且服务端会对已下发内容去重。3 列瀑布流一屏要 6~9 卡，
         * 所以必须**并行多取几页**凑够 15 条，否则用户滑半屏就要等一次网络。
         */
        const val TARGET_MIN_ITEMS = 15
    }

    /** 关注流聚合用（每吧一页 protobuf 列表） */
    private val frsRepo = FrsRepository()

    /**
     * 网页兜底已失效（2026-12 实测：`/f/index/forumpark` 已改成 CSR 空壳，
     * 45KB HTML 里连一个 `/p/{tid}` 链接都没有，正则怎么改都解析不出帖子）。
     * 一次确认后本会话不再发这个请求 —— 否则每次刷新白等 0.7s。
     */
    @Volatile
    private var webFallbackDead = false

    /**
     * 推荐流（含**兜底链**，对齐鸿蒙 `fetchHomeThreads`）：
     * 1. `c/f/excellent/personalized`（客户端接口）；
     * 2. 空/异常 → **网页首页** `/f/index/forumpark` HTML 解析；
     * 3. 都失败才抛错。
     *
     * 只有第 1 条时，一旦服务端风控空返回，界面就是「一条都没有」——
     * 鸿蒙从不白屏，靠的就是第 2 条。
     */
    suspend fun fetchRecommend(page: Int, pageCount: Int = 15): HomePage {
        // 主接口**短超时**：它一旦抽风，用户不该等满 HttpClient 的 15s readTimeout
        // 才看到降级 —— 7s 拿不到就先走网页兜底，兜底也失败再由上层报错。
        val primary = try {
            // withTimeoutOrNull 只吞自己的超时；外层取消（刷新预算）会继续向上传播
            withTimeoutOrNull(PRIMARY_TIMEOUT_MS) { fetchPersonalized(page, pageCount) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

        // 服务端缩量（只回 3~7 条）时**并行补取**后续页，凑够一屏再返回。
        // 原实现「非空即收工」是「新一页加载很慢」的头号原因：3 条只够半屏，
        // 用户滑半屏就又触底，等于每次都要等一个完整 RTT。
        var merged: HomePage? = null
        if (primary != null && primary.list.isNotEmpty() && primary.list.size < TARGET_MIN_ITEMS) {
            val (extra, lastPage) = fetchExtraPages(page + 1, TARGET_MIN_ITEMS - primary.list.size)
            if (extra.isNotEmpty()) {
                merged = primary.copy(
                    list = (primary.list + extra).distinctBy { it.tid },
                    page = lastPage,
                    hasMore = true,
                )
            }
        }
        val best = merged ?: primary
        if (best != null && best.list.size >= TARGET_MIN_ITEMS) return best

        // 推荐流供给不足 → **用网页首页补量**。
        //
        // 探针实测（`TP_PROBE`）：首屏 `load_type=1&pn=1` 固定只回 **3 条**，
        // 深页各回 0~8 条，且服务端会对已下发内容去重 —— 参数怎么调都凑不满一屏。
        // 这是「打开软件帖子才一点点」的直接原因，只能换供给源。
        // 网页兜底的条目没有头像/点赞数，但至少有标题、作者、摘要和一张图。
        if (!webFallbackDead) {
            val web = try {
                fetchWebHome(page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (web != null && web.list.isNotEmpty()) {
                val base = best?.list.orEmpty()
                val seen = base.mapTo(HashSet()) { it.tid }
                val extra = web.list.filter { seen.add(it.tid) }
                if (extra.isNotEmpty()) {
                    android.util.Log.w(
                        "TP_HOME",
                        "top-up-web page=$page base=${base.size} web=${extra.size}",
                    )
                    return HomePage(
                        list = base + extra,
                        hasMore = true,
                        page = best?.page ?: page,
                        rawLength = web.rawLength,
                        rawHead = web.rawHead,
                    )
                }
            } else {
                // CSR 空壳：解析不出任何帖子，本会话不再尝试（省一次 0.7s 的请求）
                webFallbackDead = true
                android.util.Log.w("TP_HOME", "web fallback dead (CSR shell), disabled for session")
            }
        }
        // **绝不能返回空 HomePage**：上层拿到空列表会把现有内容整体替换成空，
        // 用户看到的就是「下拉刷新后暂时没有内容」。抛错让上层保留旧内容、只提示失败。
        if (best != null && best.list.isNotEmpty()) return best
        throw IllegalStateException("首页暂无内容，请稍后重试")
    }

    /**
     * 并行补取后续页（最多 2 页），返回 `(合并去重后的列表, 实际消费到的页码)`。
     *
     * 并行而不是串行 while：串行是「一个 RTT 后再一个 RTT」，用户等的是两倍；
     * 并行只多花一个 RTT 就能凑够一屏。
     */
    private suspend fun fetchExtraPages(startPage: Int, need: Int): Pair<List<HomeThread>, Int> =
        coroutineScope {
            if (need <= 0) return@coroutineScope emptyList<HomeThread>() to startPage - 1
            // 服务端每页只给 1~8 条（首屏固定 3 条）且会对已下发内容去重 ——
            // 单页根本凑不够一屏，必须**并行取 4 页**。
            val pages = (startPage until startPage + 4).filter { it <= 50 }
            val results = pages.map { p ->
                async {
                    try {
                        withTimeoutOrNull(PRIMARY_TIMEOUT_MS) { fetchPersonalized(p, 15) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                }
            }.awaitAll()

            val out = ArrayList<HomeThread>(need)
            val seen = HashSet<Long>()
            var lastPage = startPage - 1
            for ((idx, r) in results.withIndex()) {
                if (r == null) continue
                lastPage = pages[idx]
                for (t in r.list) {
                    if (!seen.add(t.tid)) continue
                    out.add(t)
                    if (out.size >= need) return@coroutineScope out to lastPage
                }
            }
            out to lastPage
        }

    private suspend fun fetchPersonalized(page: Int, pageCount: Int = 15): HomePage {
        val form = linkedMapOf(
            "load_type" to if (page == 1) "1" else "2",
            "pn" to page.toString(),
            "_client_version" to "11.10.8.6",
            "page_thread_count" to pageCount.toString(),
            "need_tags" to "0",
            "need_forumlist" to "0",
            "q_type" to "1",
            "new_net_type" to "1",
            "new_install" to "0",
            "request_time" to System.currentTimeMillis().toString(),
            "client_type" to "2",
            "_os_version" to "26",
            "_client_type" to "2",
            "scr_dip" to "1",
            "scr_h" to "800",
            "scr_w" to "360",
        )
        // 签名（MD5）+ 参数编码是纯计算：原先跑在主线程，与 JSON 解析叠加就是「翻页卡一下」
        val body = withContext(Dispatchers.Default) {
            Sign.query((form + ("sign" to Sign.clientSign(form))).toSortedMap())
        }

        val netStart = System.currentTimeMillis()
        val raw = HttpClient.postEncoded(
            url = "https://c.tieba.baidu.com/c/f/excellent/personalized",
            body = body,
            headers = mapOf(
                "User-Agent" to "bdtb for Android 11.10.8.6",
                "Accept" to "application/json",
                "Origin" to TiebaNet.BASE,
                "Referer" to "${TiebaNet.BASE}/",
            ),
            withCookie = true,
        )
        val netMs = System.currentTimeMillis() - netStart

        // 解析下沉工作线程：原实现整段（JSON 遍历 + 15 条映射）跑在主线程
        return withContext(Dispatchers.Default) { parsePersonalized(raw, page, netMs) }
    }

    /** 推荐流 JSON 解析（**必须在工作线程调用**） */
    private fun parsePersonalized(raw: String, page: Int, netMs: Long): HomePage {
        val payload = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw IllegalStateException("首页返回格式异常，请稍后重试")
        }
        val errorCode = payload.opt("error_code")?.toString().orEmpty()
        if (errorCode.isNotEmpty() && errorCode != "0" && errorCode != "null") {
            throw IllegalStateException(payload.optString("error_msg").ifEmpty { "首页接口错误 $errorCode" })
        }
        // user_list 索引（JSON 接口的 user_list 带 name_show，比 thread 内嵌 author 完整）
        val userById = HashMap<String, JSONObject>()
        payload.optJSONArray("user_list")?.let { arr ->
            for (i in 0 until arr.length()) {
                val u = arr.optJSONObject(i) ?: continue
                val uid = u.jsonStr("id", "uid")
                if (uid.isNotEmpty() && !userById.containsKey(uid)) userById[uid] = u
            }
        }

        val list = ArrayList<HomeThread>()
        // 探针：media 里到底有哪些字段（决定能不能拿到真正的小图，w/q 不能改，改了就丢签名）
        var mediaKeys = ""
        payload.optJSONArray("thread_list")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val tidStr = item.jsonStr("tid", "thread_id", "threadId", "id")
                if (tidStr.isEmpty()) continue
                val tid = tidStr.toLongOrNull() ?: continue
                // 官方广告位（`is_tiebaplus_ad` = 1）整条剔除；实测正常条目恒为 0，命中即广告。
                if (item.optInt("is_tiebaplus_ad", 0) == 1) {
                    continue
                }

                val embeddedAuthor = item.optJSONObject("author")
                val authorId = embeddedAuthor?.jsonStr("id", "uid")?.takeIf { it.isNotEmpty() }
                    ?: item.jsonStr("author_id", "user_id", "authorId")
                val authorObj = (if (authorId.isNotEmpty()) userById[authorId] else null) ?: embeddedAuthor

                val images = ArrayList<String>()
                val thumbs = ArrayList<String>()
                val origins = ArrayList<String>()
                item.optJSONArray("media")?.let { media ->
                    for (m in 0 until media.length()) {
                        val mo = media.optJSONObject(m) ?: continue
                        if (mediaKeys.isEmpty()) {
                            mediaKeys = mo.keys().asSequence().joinToString(",")
                        }
                        // 大图优先（对齐鸿蒙：bigPic ?? srcPic ?? originPic）：帖子外直开预览需要清晰档，
                        // 若先取 `pic`（小图）预览会被放大发糊
                        val url = mo.jsonStr("big_pic", "pic", "src_pic", "origin_pic")
                        if (url.isEmpty()) continue
                        images.add(url)
                        // 缩略档：`src_pic` 是协议自带的小图（官方列表宫格同源），
                        // 不需要改 w/q 参数（那是签名的一部分，改了会拿到「贴」字占位图）
                        thumbs.add(mo.jsonStr("src_pic"))
                        origins.add(mo.jsonStr("origin_pic"))
                    }
                }

                val abstractText = when (val abs = item.opt("abstract")) {
                    is String -> abs
                    is JSONArray -> abs.optJSONObject(0)?.optString("text").orEmpty()
                    else -> ""
                }

                val agree = item.optJSONObject("agree")
                val likeCount = agree?.jsonNum("agreeNum", "agree_num") ?: 0
                val isLiked = (agree?.jsonNum("hasAgree", "has_agree") ?: 0) == 1 ||
                    (agree?.jsonNum("agreeType", "agree_type") ?: 0) > 0

                val forumInfo = item.optJSONObject("forum_info")
                list.add(
                    HomeThread(
                        tid = tid,
                        postId = item.jsonStr("post_id", "id"),
                        title = item.optString("title").ifEmpty { tidStr },
                        forumId = item.jsonStr("fid", "forum_id").ifEmpty { forumInfo?.jsonStr("id").orEmpty() },
                        forumName = item.jsonStr("fname", "forum_name")
                            .ifEmpty { forumInfo?.jsonStr("name").orEmpty() },
                        forumAvatar = forumInfo?.jsonStr("avatar").orEmpty(),
                        authorName = displayAuthor(authorObj),
                        authorId = authorId,
                        authorAvatar = TiebaAvatars.normalizeSources(
                            sources = listOf(
                                authorObj?.jsonStr("new_icon_url", "newIconUrl").orEmpty(),
                                authorObj?.jsonStr("avatar_url").orEmpty(),
                                authorObj?.jsonStr("bimg_url").orEmpty(),
                                authorObj?.jsonStr("avatar").orEmpty(),
                                authorObj?.jsonStr("portrait_h", "portraitH").orEmpty(),
                                authorObj?.jsonStr("portrait").orEmpty(),
                            ),
                            id = authorId.toLongOrNull() ?: 0L,
                        ),
                        replyNum = item.jsonNum("reply_num"),
                        likeCount = likeCount,
                        isLiked = isLiked,
                        abstractText = abstractText,
                        images = images,
                        imageThumbs = thumbs,
                        imageOrigins = origins,
                        createTime = item.jsonStr("last_time"),
                        isTop = item.jsonStr("is_top") == "1",
                        isGood = item.jsonStr("is_good", "isGood") == "1",
                    ),
                )
            }
        }

        // 判据**严格照鸿蒙**（`TiebaService.parseModernThreads` :4400）：
        //   hasMore = `has_more` === '1' || list.length >= 15
        // 我早先因「实测服务端不返回 has_more、每页只有 10~12 条」擅自改成「非空即还有」，
        // 与鸿蒙偏离；真正的停止由首页的**连续空轮计数**（stalledPages < 3）负责，而不是这里。
        val hasMore = payload.opt("has_more")?.toString() == "1" || list.size >= 15
        // thumbCards = 有缩略档的卡数 / 总数：验证 `src_pic` 是否真的下发（决定宫格能省多少流量）
        val thumbCards = list.count { t -> t.imageThumbs.any { it.isNotEmpty() } }
        // thumbHead：直接看缩略档 URL 的形态（w%3D200 之类），验证它是不是真的小图
        val thumbHead = list.asSequence()
            .flatMap { it.imageThumbs.asSequence() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        return HomePage(list, hasMore, page, raw.length, raw.take(160))
    }

    /**
     * 关注动态（对齐鸿蒙 `fetchForumFeedOnce` 聚合口径）：
     * 关注吧 → 每吧拉一页（`sort_type=1` 最新发帖）→ 合并 → 按发帖时间倒序 → 去重。
     *
     * 与推荐流的区别：这是**多吧聚合**，不是个性化推荐；鸿蒙另有游标池（`FollowFeedStore`）
     * 做水位补货与跨会话去重，M2-3 再补。
     */
    suspend fun fetchFollowingFeed(
        forumNames: List<String>,
        perForum: Int = 8,
        maxForums: Int = 12,
        onProgress: ((List<HomeThread>) -> Unit)? = null,
    ): List<HomeThread> = coroutineScope {
        val targets = forumNames.distinct().take(maxForums)
        if (targets.isEmpty()) return@coroutineScope emptyList()

        val collected = java.util.Collections.synchronizedList(ArrayList<HomeThread>())
        // 12 个吧原并发 4（3 波 ≈ 4s，刷新/页尾补量很慢）；提到 8 后 2 波即可完成
        val semaphore = Semaphore(8)

        targets.map { name ->
            async {
                semaphore.withPermit {
                    val page = try {
                        frsRepo.fetchThreads(kw = name, page = 1, sortType = 1)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    // pb 列表的内嵌 author 常为空 → 必须带 user_list 做作者回退
                    val users = page?.data?.users.orEmpty()
                    val mapped = page?.data?.threads.orEmpty()
                        .take(perForum)
                        .mapNotNull { it.toHomeThread(name, users) }
                    if (mapped.isNotEmpty()) {
                        collected.addAll(mapped)
                        // 流式：每批到达即回调当前全量快照（鸿蒙 onBatch 同语义）
                        onProgress?.invoke(sortAndDedupe(collected.toList()))
                    }
                }
            }
        }.awaitAll()

        sortAndDedupe(collected.toList())
    }

    // ---------------------------------------------------------------- 网页兜底（HTML）

    /**
     * 网页首页兜底（对齐鸿蒙 `parseHomeThreads`）：
     * `GET /f/index/forumpark?cn=0&ci=0&pcn=热门推荐&pci=0&ct=1&rn=30&pn=(page-1)*30`
     * 帖子块 = `<li class="...tl_shadow...">`；再退化到所有 `<a href="/p/{tid}">`。
     */
    private suspend fun fetchWebHome(page: Int): HomePage {
        val pcn = java.net.URLEncoder.encode("热门推荐", "UTF-8")
        val url = "${TiebaNet.BASE}/f/index/forumpark?cn=0&ci=0&pcn=$pcn&pci=0&ct=1&rn=30&pn=${(page - 1) * 30}"
        val html = HttpClient.get(
            url = url,
            headers = mapOf(
                "User-Agent" to "Mozilla/5.0 (Linux; Android 13; K) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
                "Accept" to "text/html,application/xhtml+xml",
                "Referer" to "${TiebaNet.BASE}/",
            ),
        )
        // 网页兜底是多趟全文正则扫描（几百 KB HTML），必须在工作线程
        return withContext(Dispatchers.Default) { parseWebHome(html, page) }
    }

    /** 网页兜底解析（**必须在工作线程调用**） */
    private fun parseWebHome(html: String, page: Int): HomePage {
        if (html.length < 500) {
            android.util.Log.w("TP_HOME", "web page=$page html too short len=${html.length} head=${html.take(120)}")
            return HomePage(emptyList(), false, page, html.length, "")
        }

        val out = ArrayList<HomeThread>()
        val seen = HashSet<Long>()

        val blockRegex = Regex("""<li[^>]*class="[^"]*tl_shadow[^"]*"[\s\S]*?</li>""", RegexOption.IGNORE_CASE)
        for (m in blockRegex.findAll(html)) {
            val block = m.value
            val tid = Regex("""href="/p/(\d+)"""").find(block)?.groupValues?.get(1)?.toLongOrNull() ?: continue
            if (!seen.add(tid)) continue
            val title = htmlText(
                Regex("""class="j_th_tit[^"]*"[^>]*>[\s\S]*?<a[^>]*>([\s\S]*?)</a>""")
                    .find(block)?.groupValues?.get(1)
                    ?: Regex("""<a[^>]*class="[^"]*j_th_tit[^"]*"[^>]*>([\s\S]*?)</a>""")
                        .find(block)?.groupValues?.get(1)
                    ?: Regex("""title="([^"]+)"""").find(block)?.groupValues?.get(1),
            ).ifEmpty { tid.toString() }
            val author = htmlText(
                Regex("""class="tb_icon_author[^"]*"[^>]*>([^<]+)<""").find(block)?.groupValues?.get(1),
            )
            val reply = Regex("""class="threadlist_rep_num[^"]*"[^>]*>\s*(\d+)""")
                .find(block)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val abstract = htmlText(
                Regex("""class="threadlist_abs[^"]*"[^>]*>([\s\S]*?)</div>""")
                    .find(block)?.groupValues?.get(1),
            )
            val img = Regex("""<img[^>]*src="([^"]+)"""").find(block)?.groupValues?.get(1)
                ?.takeIf { it.startsWith("http") }

            out.add(
                HomeThread(
                    tid = tid,
                    postId = "",
                    title = title,
                    forumId = "",
                    forumName = "",
                    forumAvatar = "",
                    authorName = author.ifEmpty { "贴吧用户" },
                    authorId = "",
                    authorAvatar = "",
                    replyNum = reply,
                    likeCount = 0,
                    isLiked = false,
                    abstractText = abstract,
                    images = listOfNotNull(img),
                    imageThumbs = listOfNotNull(img),
                    imageOrigins = listOfNotNull(img),
                    createTime = "",
                    isTop = false,
                    isGood = false,
                    sortTs = 0,
                ),
            )
        }

        // 二级兜底：直接抓所有帖子链接
        if (out.isEmpty()) {
            val linkRegex = Regex("""<a[^>]*href="/p/(\d+)[^"]*"[^>]*>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
            for (m in linkRegex.findAll(html)) {
                val tid = m.groupValues[1].toLongOrNull() ?: continue
                if (!seen.add(tid)) continue
                val title = htmlText(m.groupValues[2]).ifEmpty { tid.toString() }
                out.add(
                    HomeThread(
                        tid = tid, postId = "", title = title, forumId = "", forumName = "",
                        forumAvatar = "", authorName = "贴吧用户", authorId = "", authorAvatar = "",
                        replyNum = 0, likeCount = 0, isLiked = false, abstractText = "",
                        images = emptyList(), imageOrigins = emptyList(), createTime = "",
                        isTop = false, isGood = false, sortTs = 0,
                    ),
                )
            }
        }

        return HomePage(out, out.size >= 20, page, html.length, html.take(160))
    }

    /** 去标签 + 反转义 + 压空白 */
    private fun htmlText(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        return raw
            .replace(Regex("""<[^>]+>"""), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun sortAndDedupe(list: List<HomeThread>): List<HomeThread> =
        list.distinctBy { it.tid }.sortedByDescending { it.sortTs }

    /**
     * 单吧一页（供关注流「池化补货」注入：`FollowFeedStore.refill` 的 fetcher）。
     * [page] 为 1-based 页码（`FrsRepository` 内部把首页转成 pn=0）。
     */
    suspend fun fetchForumFeedOnce(
        bar: String,
        page: Int,
        sortType: Int,
        limit: Int = 8,
    ): List<HomeThread> {
        val resp = runCatching {
            frsRepo.fetchThreads(kw = bar, page = page, sortType = sortType)
        }.getOrNull() ?: return emptyList()
        val users = resp.data?.users.orEmpty()
        return resp.data?.threads.orEmpty().take(limit).mapNotNull { it.toHomeThread(bar, users) }
    }

    private fun PbThread.toHomeThread(kw: String, users: List<PbUser>): HomeThread? {
        val tidValue = if (threadId > 0) threadId else id
        if (tidValue <= 0) return null
        val tsSec = lastTimeInt
        // 作者：user_list 优先（pb 内嵌 author 常只有 id），与详情页同一套回退链
        val fromList = users.firstOrNull { it.id == authorId }
        val resolvedAuthor = fromList ?: author
        // 大图与缩略档**同序配对**后再过滤空值，两张表才不会错位
        val imagePairs = medias.map { it.bigPic.ifEmpty { it.srcPic } to it.srcPic }
            .filter { it.first.isNotEmpty() }
        return HomeThread(
            tid = tidValue,
            postId = id.toString(),
            title = title.ifEmpty { tidValue.toString() },
            forumId = (forumInfo?.id ?: 0L).toString(),
            forumName = forumName.ifEmpty { kw },
            forumAvatar = forumInfo?.avatar.orEmpty(),
            // 名字兜底不能在 UI 层留空：空串会让头像退化成「没有字母的纯色圆」
            authorName = resolvedAuthor?.nameShow?.takeIf { it.isNotEmpty() && !it.startsWith("贴吧用户_") }
                ?: resolvedAuthor?.name?.takeIf { it.isNotEmpty() }
                ?: "贴吧用户",
            authorId = authorId.toString(),
            authorAvatar = TiebaAvatars.normalize(resolvedAuthor),
            replyNum = replyNum,
            likeCount = agreeNum,
            isLiked = false, // 列表级 pb 只给点赞数，不给「我是否已赞」
            abstractText = abstracts.firstOrNull { it.text.isNotEmpty() }?.text.orEmpty(),
            images = imagePairs.map { it.first },
            imageThumbs = imagePairs.map { it.second },
            imageOrigins = medias.map { it.originPic },
            createTime = formatShortDate(tsSec),
            isTop = isTop == 1,
            isGood = isGood == 1,
            sortTs = tsSec,
        )
    }

    private fun formatShortDate(tsSec: Long): String {
        if (tsSec <= 0) return ""
        val ms = if (tsSec < 100_000_000_000L) tsSec * 1000 else tsSec
        return java.text.SimpleDateFormat("MM-dd", java.util.Locale.CHINA).format(java.util.Date(ms))
    }

    /** 作者显示名：`name_show` 优先（占位「贴吧用户_/吧友」跳过），否则用户名，再否则兜底 */
    private fun displayAuthor(u: JSONObject?): String {
        if (u == null) return "贴吧用户"
        val show = u.jsonStr("name_show", "nameShow", "user_nickname", "userNickname")
        if (show.isNotEmpty() && !show.startsWith("贴吧用户_") && !show.startsWith("吧友")) return show
        val name = u.jsonStr("name", "user_name")
        if (name.isNotEmpty()) return name
        return show.ifEmpty { "贴吧用户" }
    }
}

/** 取第一个存在的键（字符串口径） */
internal fun JSONObject.jsonStr(vararg keys: String): String {
    for (k in keys) {
        if (has(k) && !isNull(k)) {
            return when (val v = get(k)) {
                is String -> v
                is Number -> v.toString()
                is Boolean -> v.toString()
                else -> ""
            }
        }
    }
    return ""
}

/** 取第一个存在的键（数字口径） */
internal fun JSONObject.jsonNum(vararg keys: String): Int {
    for (k in keys) {
        if (has(k) && !isNull(k)) {
            return when (val v = get(k)) {
                is Number -> v.toInt()
                is String -> v.toIntOrNull() ?: 0
                else -> 0
            }
        }
    }
    return 0
}
