package com.tiebapura.app.data.repository

import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.net.Sign
import com.tiebapura.app.data.net.TiebaSession
import com.tiebapura.app.data.proto.FrsPageResponse
import com.tiebapura.app.data.proto.PbForum
import com.tiebapura.app.data.proto.PbThread
import com.tiebapura.app.data.proto.PbUser
import com.tiebapura.app.data.image.TiebaAvatars
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject

/** 吧主页列表页（含 hasMore），列表元素复用首页 [HomeThread]（ThreadCard 直接渲染） */
data class ForumThreadPage(
    val list: List<HomeThread>,
    val page: Int,
    /** 吧信息（F-061 吧头）；首拉响应带回，翻页响应可为 null（由调用方保留旧值） */
    val forum: PbForum?,
)

/** 吧主页排序档（F-051 三档）：hot = 客户端热度榜；latest = 回复时间；create = 发帖时间；good = 本吧精选 */
enum class ThreadSort(val key: String) {
    HOT("hot"), LATEST("0"), CREATE("1"), GOOD("good");

    companion object {
        fun fromKey(key: String): ThreadSort = entries.firstOrNull { it.key == key } ?: HOT
    }
}

/**
 * 吧主页数据仓（F-051/052/053）：
 *
 * · 普通/精选档走 `FrsRepository`（protobuf `frs/page`，sort_type 0/1、精选 is_good=1 且 sort_type 强制 0）；
 * · **热门档 = 客户端热度榜**（上游 `fetchForumHotRank` 同源）：并发 2 页 → 按 threadId 去重 →
 *   `hotScore = replyNum + agreeNum * 2` 降序 → 冷帖过滤（<6，精品免滤）→ 上屏上限 30；
 *   榜后 loadMore 从第 3 页续时间序并过滤已在榜的 tid。
 */
/** 吧内搜索结果页（F-056，区别于全吧搜吧 ForumSearchRepository 的同名语义） */
data class ForumPostSearchResult(
    val list: List<HomeThread>,
    val hasMore: Boolean,
    val page: Int,
)

class ThreadListRepository {

    /** 吧内搜索首个成功 host（会话内固定复用，-1 = 未探测） */
    private var lastSearchHost: Int = -1

    private val frs = FrsRepository()

    /**
     * 吧内搜索（F-056 服务端版，对齐上游 searchPostInForum / TiebaLite 端点）：
     * `POST /c/s/searchpost`（form：word=关键词 kw=吧名 pn/rn/only_thread=1）。
     * host 探测阶梯（c.tieba → tiebac，首个成功组合会话固定复用）+ sign 兜底重试；
     * post_list 挂顶层或 data 节点（版本差异两处都找）；has_more 缺失按满页推断。
     */
    suspend fun search(kw: String, forumName: String, page: Int): ForumPostSearchResult {
        val keyword = kw.trim()
        val forum = forumName.trim()
        if (keyword.isEmpty() || forum.isEmpty()) {
            return ForumPostSearchResult(emptyList(), false, page)
        }
        val form = linkedMapOf(
            "word" to keyword,
            "kw" to forum,
            "pn" to page.coerceAtLeast(1).toString(),
            "rn" to "30",
            "only_thread" to "1",
            "_client_type" to "2",
            "_client_version" to "12.41.7.1",
        )
        AuthManager.bduss?.takeIf { it.isNotEmpty() }?.let { form["BDUSS"] = it }

        val hosts = listOf("https://c.tieba.baidu.com", "https://tiebac.baidu.com")
        val order = if (lastSearchHost in hosts.indices) listOf(lastSearchHost) else hosts.indices.toList()
        var payload: JSONObject? = null
        var lastErr: Exception? = null
        outer@ for (h in order) {
            for (withSign in listOf(false, true)) {
                try {
                    val body = LinkedHashMap(form)
                    if (withSign) body["sign"] = Sign.clientSign(body)
                    val resp = HttpClient.postForm(
                        "${hosts[h]}/c/s/searchpost",
                        body,
                        mapOf(
                            "Accept" to "application/json, text/plain, */*",
                            "User-Agent" to "bdtb for Android 12.41.7.1",
                            "Referer" to "https://tieba.baidu.com/f?kw=" +
                                java.net.URLEncoder.encode(forum, "UTF-8"),
                        ),
                    )
                    val trimmed = resp.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("<")) {
                        throw IllegalStateException("搜索服务返回异常")
                    }
                    val parsed = JSONObject(trimmed)
                    val errno = parsed.optInt("no", parsed.optInt("error_code", parsed.optInt("errno", 0)))
                    if (errno != 0) {
                        val msg = parsed.optString("error_msg").ifEmpty { parsed.optString("error") }
                        throw IllegalStateException(msg.ifEmpty { "搜索失败($errno)，请稍后重试" })
                    }
                    payload = parsed
                    lastSearchHost = h
                    break@outer
                } catch (e: Exception) {
                    lastErr = e
                }
            }
        }
        val root = payload ?: throw lastErr ?: IllegalStateException("吧内搜索服务不可用，请稍后重试")

        // post_list / page：顶层或 data 节点两处都找
        val data = root.optJSONObject("data")
        var listNode = root.optJSONArray("post_list") ?: data?.optJSONArray("post_list")
        var pageNode = root.optJSONObject("page") ?: data?.optJSONObject("page")
        if (listNode == null) {
            listNode = data?.optJSONArray("post_list")
            pageNode = pageNode ?: data?.optJSONObject("page")
        }
        val list = ArrayList<HomeThread>()
        if (listNode != null) {
            for (i in 0 until listNode.length()) {
                mapSearchPost(listNode.optJSONObject(i) ?: continue, forum)?.let { list.add(it) }
            }
        }
        // has_more 缺失按「本页满页」推断（对齐上游，防字段变动导致只出第一页）
        val hasMore = if (pageNode != null && pageNode.has("has_more")) {
            pageNode.optInt("has_more", 0) != 0
        } else {
            list.size >= 30
        }
        return ForumPostSearchResult(list, hasMore, page)
    }

    /** portrait 字符串 → 头像 URL（对齐上游 normalizePortraitAvatar） */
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

    /** 搜索结果项 → HomeThread（字段缺失全容错，仅 tid 必需；对齐上游 mapForumSearchPost） */
    private fun mapSearchPost(o: JSONObject?, fallbackForum: String): HomeThread? {
        if (o == null) return null
        val tid = o.optLong("tid", o.optLong("thread_id", o.optLong("id", 0)))
        if (tid <= 0) return null
        val author = o.optJSONObject("author")
        var authorName = author?.optString("name_show", null)
            ?: author?.optString("name", null) ?: ""
        if (authorName.isNullOrEmpty()) {
            authorName = o.optString("author_name", o.optString("user_name", "贴吧用户"))
        }
        if (authorName.isEmpty()) authorName = "贴吧用户"
        val portrait = author?.optString("portrait", author?.optString("portraith", null) ?: "")
            ?: o.optString("portrait", "")
        val content = (o.optString("content", o.optString("abstract", "")))
            .replace(Regex("\\s+"), " ").trim().take(120)
        return HomeThread(
            tid = tid,
            postId = o.optString("pid", o.optString("post_id", "")),
            title = o.optString("title", ""),
            forumId = o.optString("forum_id", o.optString("fid", "")),
            forumName = o.optString("fname", o.optString("forum_name", fallbackForum)).ifEmpty { fallbackForum },
            forumAvatar = "",
            authorName = authorName,
            authorId = author?.optString("id", author?.optString("user_id", null) ?: "")
                ?: o.optString("author_id", o.optString("user_id", "")),
            authorAvatar = normalizePortrait(portrait ?: ""),
            replyNum = o.optInt("reply_num", o.optInt("reply_count", o.optInt("post_num", 0))),
            likeCount = o.optInt("like_count", o.optInt("agree_num", o.optInt("agree", 0))),
            isLiked = false,
            abstractText = content,
            images = emptyList(),
            imageThumbs = emptyList(),
            imageOrigins = emptyList(),
            createTime = o.optString("time", o.optString("create_time", "")),
            isTop = false,
            isGood = o.optInt("is_good", o.optInt("good", 0)) == 1,
        )
    }

    suspend fun fetch(
        kw: String,
        sort: ThreadSort,
        page: Int,
        exclude: Set<Long> = emptySet(),
        /** 精选二级分类（GOOD 档生效；0=全部） */
        cid: Int = 0,
    ): ForumThreadPage {
        if (sort == ThreadSort.HOT) {
            return if (page <= 1) fetchHotRank(kw) else fetchMoreAfterHot(kw, page, exclude)
        }
        val resp = frs.fetchThreads(
            kw = kw,
            page = page,
            sortType = if (sort == ThreadSort.CREATE) 1 else 0,
            isGood = sort == ThreadSort.GOOD,
            cid = if (sort == ThreadSort.GOOD) cid else 0,
        )
        return toPage(resp, page, exclude, kw, keepForum = true)
    }

    /** 热度榜：并发 2 页（不吃闸门距离），去重 + 打分 + 过滤 + 封顶 */
    private suspend fun fetchHotRank(kw: String): ForumThreadPage = coroutineScope {
        val p1 = async { runCatching { frs.fetchThreads(kw, page = 1) } }
        val p2 = async { runCatching { frs.fetchThreads(kw, page = 2) } }
        val seen = HashSet<Long>()
        val merged = ArrayList<PbThread>()
        listOf(p1, p2).forEach { deferred ->
            deferred.await().getOrNull()?.let { resp ->
                resp.data?.threads?.forEach { t ->
                    val id = if (t.threadId > 0) t.threadId else t.id
                    if (id > 0 && seen.add(id)) merged.add(t)
                }
            }
        }
        val scored = merged
            .map { it to (it.replyNum + it.agreeNum * 2) }
            .filter { (t, score) -> t.isGood != 0 || score >= HOT_MIN_SCORE }
            .sortedByDescending { (_, score) -> score }
            .take(HOT_RANK_CAP)
        val users = p1.await().getOrNull()?.data?.users ?: emptyList()
        ForumThreadPage(
            list = scored.map { (t, _) -> mapThread(t, users, kw) },
            page = 1,
            forum = p1.await().getOrNull()?.data?.forum,
        )
    }

    private fun toPage(
        resp: FrsPageResponse,
        page: Int,
        exclude: Set<Long>,
        kw: String,
        keepForum: Boolean = false,
    ): ForumThreadPage {
        val filtered = resp.data?.threads.orEmpty().filter {
            val id = if (it.threadId > 0) it.threadId else it.id
            id > 0 && id !in exclude
        }
        val users = resp.data?.users ?: emptyList()
        return ForumThreadPage(
            list = filtered.map { mapThread(it, users, kw) },
            page = page,
            forum = if (keepForum) resp.data?.forum else null,
        )
    }

    /** 榜后 loadMore：时间序从 page≥3 续，过滤已在榜的 tid */
    private suspend fun fetchMoreAfterHot(kw: String, page: Int, exclude: Set<Long>): ForumThreadPage {
        val resp = frs.fetchThreads(kw, page = page)
        val filtered = resp.data?.threads.orEmpty().filter {
            val id = if (it.threadId > 0) it.threadId else it.id
            id > 0 && id !in exclude
        }
        val users = resp.data?.users ?: emptyList()
        return ForumThreadPage(
            list = filtered.map { mapThread(it, users, kw) },
            page = page,
            forum = null,
        )
    }

    /**
     * PbThread → HomeThread（ThreadCard 渲染口径）。
     * 作者回退链：user_list 按 id 匹配（nameShow 优先）→ thread 内嵌 author → 「贴吧用户」。
     */
    private fun mapThread(t: PbThread, users: List<PbUser>, forumName: String): HomeThread {
        val fromList = users.firstOrNull { it.id == t.authorId }
        val listUseful = fromList != null && (
            fromList.name.isNotEmpty() || fromList.nameShow.isNotEmpty() ||
                fromList.portrait.isNotEmpty() || fromList.portraith.isNotEmpty() ||
                fromList.bimgUrl.isNotEmpty()
            )
        val author = if (listUseful) fromList else t.author
        val authorName = author?.nameShow?.takeIf { it.isNotEmpty() && !it.startsWith("贴吧用户_") }
            ?: author?.name?.takeIf { it.isNotEmpty() }
            ?: "贴吧用户"
        val images = t.medias.mapNotNull { it.bigPic.takeIf { s -> s.isNotEmpty() } }
        val thumbs = t.medias.map { it.srcPic }
        val origins = t.medias.map { it.originPic }
        val ts = if (t.createTime > 0) t.createTime else t.lastTimeInt
        return HomeThread(
            tid = if (t.threadId > 0) t.threadId else t.id,
            postId = "",
            title = t.title,
            forumId = t.forumInfo?.id?.toString().orEmpty(),
            forumName = forumName,
            forumAvatar = "",
            authorName = authorName,
            authorId = t.authorId.toString(),
            authorAvatar = author?.let { TiebaAvatars.normalize(it) } ?: "",
            replyNum = t.replyNum,
            likeCount = t.agreeNum,
            isLiked = false,
            abstractText = t.abstracts.firstOrNull { it.text.isNotEmpty() }?.text ?: "",
            images = images,
            imageThumbs = thumbs,
            imageOrigins = origins,
            createTime = formatTs(ts),
            isTop = t.isTop != 0,
            isGood = t.isGood != 0,
            sortTs = ts,
        )
    }

    private fun formatTs(ts: Long): String {
        if (ts <= 0) return ""
        val ms = if (ts < 100_000_000_000L) ts * 1000 else ts
        val diff = System.currentTimeMillis() - ms
        return when {
            diff < 60_000 -> "刚刚"
            diff < 3_600_000 -> "${diff / 60_000} 分钟前"
            diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
            diff < 30L * 86_400_000 -> "${diff / 86_400_000} 天前"
            else -> java.text.SimpleDateFormat("MM-dd", java.util.Locale.CHINA)
                .format(java.util.Date(ms))
        }
    }

    private companion object {
        const val HOT_MIN_SCORE = 6
        const val HOT_RANK_CAP = 30
    }
}
