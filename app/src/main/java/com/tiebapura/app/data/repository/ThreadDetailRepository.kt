package com.tiebapura.app.data.repository

import android.content.Context
import android.os.Build
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.model.CommentItem
import com.tiebapura.app.data.model.ContentFragment
import com.tiebapura.app.data.model.FloorItem
import com.tiebapura.app.data.model.FragmentType
import com.tiebapura.app.data.model.PostDetail
import com.tiebapura.app.data.model.ThreadDetailResult
import com.tiebapura.app.data.net.HttpClient
import com.tiebapura.app.data.proto.PbPageResponse
import com.tiebapura.app.data.proto.TiebaProtoDecoder
import com.tiebapura.app.data.proto.TiebaProtoSchema
import com.tiebapura.app.data.proto.pbPageRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * 帖子详情（`c/f/pb/page?cmd=302001`，protobuf）+ 缓存 / 预取 / 合流。
 *
 * 与鸿蒙 `fetchThreadDetail` / `ThreadDetail` 缓存口径对齐：
 * - `_client_version` / UA **必须** `22.11.1.0`（楼中楼图门控）；
 * - `pn` 传真实页码（首页不是 0）；`floor_rn=3` 带回楼中楼预览；
 * - 内存 LRU 30 条 / TTL 5 分钟 / 预取项优先淘汰；磁盘 TTL 10 分钟 stale-while-revalidate；
 * - 下一页预取缓存 8 条取出即删；首屏预取在途合流；
 * - 空壳结果（有标题无正文/无楼层）不入缓存不落盘。
 */
class ThreadDetailRepository {

    private data class CacheEntry(
        val result: ThreadDetailResult,
        val time: Long,
        var lastAccess: Long,
        var prefetched: Boolean,
    )

    private val memory = LinkedHashMap<String, CacheEntry>()
    private val diskPrefs: android.content.SharedPreferences? by lazy {
        contextRef?.applicationContext?.getSharedPreferences("thread_detail_disk_cache", Context.MODE_PRIVATE)
    }
    private val nextPageCache = object : LinkedHashMap<String, ThreadDetailResult>(16, 0.75f, true) {}
    private val pendingPrefetch = ConcurrentHashMap<String, Deferred<ThreadDetailResult?>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val MEMORY_MAX = 30
        private const val MEMORY_TTL_MS = 5 * 60 * 1000L
        private const val DISK_TTL_MS = 10 * 60 * 1000L
        private const val NEXT_PAGE_MAX = 8
        private const val DISK_MAX = 20

        @Volatile
        private var contextRef: Context? = null

        /** 进程级共享实例：列表按下预取与详情页首屏必须共用同一份内存/磁盘缓存 */
        val shared: ThreadDetailRepository by lazy { ThreadDetailRepository() }

        fun init(context: Context) {
            contextRef = context.applicationContext
        }
    }

    private fun cacheKey(tid: Long, sortType: Int, seeLz: Boolean): String =
        "${tid}_${sortType}_${if (seeLz) 1 else 0}"

    private fun nextPageKey(tid: Long, sortType: Int, seeLz: Boolean, page: Int): String =
        "${tid}_${sortType}_${if (seeLz) 1 else 0}_$page"

    // ---------------- 原始请求（保留给 M1 探针/旧调用） ----------------

    suspend fun fetchDetail(
        tid: Long,
        page: Int = 1,
        seeLz: Boolean = false,
        sortType: Int = 0,
        forumId: Long = 0,
        commentRn: Int = 10,
        commentSortType: Int = 0,
    ): PbPageResponse {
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
        val fields = buildMap<String, Any> {
            put("kz", tid)
            put("pid", 0)
            put("pn", page)
            put("lz", if (seeLz) 1 else 0)
            put("r", sortType)
            put("st_type", "tb_frslist")
            put("back", 0)
            put("floor_rn", maxOf(1, commentRn))
            put("floor_sort_type", commentSortType)
            put("mark", 0)
            put("rn", 30)
            put("with_floor", 1)
            put("scr_w", 360)
            put("scr_h", 800)
            put("scr_dip", 1)
            put("q_type", 0)
            put("forum_id", forumId)
        }
        val body = TiebaProtoSchema.pbPageRequest(fields, common)
        val bytes = HttpClient.postProtoMultipart(
            url = "https://tiebac.baidu.com/c/f/pb/page?cmd=302001",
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
        // 解码（含 protobuf 解析）放后台线程：调用方多在 Main 调度，避免拖慢进帖首帧
        val decoded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            TiebaProtoDecoder.decodePbPageResponse(bytes)
        }
        val error = decoded.error
        if (error != null && error.errorCode != 0) {
            throw IllegalStateException(
                error.userMsg.ifEmpty { error.errorMsg.ifEmpty { "贴吧详情接口错误 ${error.errorCode}" } },
            )
        }
        return decoded
    }

    // ---------------- 映射 + 缓存 API ----------------

    /** 网络拉取并映射（不读缓存） */
    suspend fun fetchThreadDetailNetwork(
        tid: Long,
        page: Int = 1,
        sortType: Int = 0,
        seeLz: Boolean = false,
        forumId: Long = 0,
        commentRn: Int = 3,
        commentSortType: Int = 0,
    ): ThreadDetailResult {
        val raw = fetchDetail(
            tid = tid,
            page = page,
            seeLz = seeLz,
            sortType = sortType,
            forumId = forumId,
            commentRn = commentRn,
            commentSortType = commentSortType,
        )
        // 映射到展示模型放 Default 线程：冷启动无预取时该路径在 Main 调度上执行
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            DetailContentMapper.mapThreadDetail(raw, tid, page, sortType, seeLz)
        }
    }

    /** 合流版首屏/翻页：同参预取在途时直接等它 */
    suspend fun fetchThreadDetailCoalesced(
        tid: Long,
        page: Int = 1,
        sortType: Int = 0,
        seeLz: Boolean = false,
        forumId: Long = 0,
        commentRn: Int = 3,
        commentSortType: Int = 0,
    ): ThreadDetailResult {
        if (page == 1 && sortType == 0 && !seeLz) {
            val pending = pendingPrefetch[cacheKey(tid, 0, false)]
            if (pending != null) {
                val shared = pending.await()
                if (shared != null) return shared
            }
        }
        val result = fetchThreadDetailNetwork(tid, page, sortType, seeLz, forumId, commentRn, commentSortType)
        if (page == 1 && sortType == 0 && !seeLz) {
            // 写内存/磁盘（整帖 JSON 序列化 + SharedPreferences 写入）放 IO 线程，不阻塞调用方
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                putMemory(cacheKey(tid, sortType, seeLz), result, prefetched = false)
                saveDisk(tid, sortType, seeLz, result)
            }
        }
        return result
    }

    /** 内存缓存读取（touch=true 刷新热度并把预取项升格为普通项；touch=false 纯存在性检查） */
    @Synchronized
    fun getMemory(tid: Long, sortType: Int = 0, seeLz: Boolean = false, touch: Boolean = true): ThreadDetailResult? {
        val key = cacheKey(tid, sortType, seeLz)
        val entry = memory[key] ?: return null
        if (System.currentTimeMillis() - entry.time > MEMORY_TTL_MS) {
            memory.remove(key)
            return null
        }
        if (DetailContentMapper.isShell(entry.result)) {
            memory.remove(key)
            return null
        }
        if (touch) {
            entry.lastAccess = System.currentTimeMillis()
            entry.prefetched = false
        }
        return entry.result
    }

    @Synchronized
    fun putMemory(key: String, result: ThreadDetailResult, prefetched: Boolean = false) {
        if (result.detail.tid <= 0 || DetailContentMapper.isShell(result)) return
        val now = System.currentTimeMillis()
        memory[key] = CacheEntry(result, now, now, prefetched)
        if (memory.size > MEMORY_MAX) evictOne()
    }

    private fun evictOne() {
        var victimKey: String? = null
        var victimPrefetched = false
        var victimAccess = 0L
        for ((k, e) in memory) {
            val wins = victimKey == null ||
                (e.prefetched && !victimPrefetched) ||
                (e.prefetched == victimPrefetched && e.lastAccess < victimAccess)
            if (wins) {
                victimKey = k
                victimPrefetched = e.prefetched
                victimAccess = e.lastAccess
            }
        }
        if (victimKey != null) memory.remove(victimKey)
    }

    fun invalidateMemory(tid: Long, sortType: Int = 0, seeLz: Boolean = false) {
        synchronized(this) { memory.remove(cacheKey(tid, sortType, seeLz)) }
    }

    /** 切号 / 登出：内存与磁盘缓存整段清（详情会带点赞/收藏态，不能跨账号复用） */
    fun clearAllCaches() {
        synchronized(this) {
            memory.clear()
            nextPageCache.clear()
        }
        pendingPrefetch.clear()
        runCatching { diskPrefs?.edit()?.clear()?.apply() }
    }

    // ---------------- 磁盘缓存（stale-while-revalidate） ----------------

    private fun diskKey(tid: Long, sortType: Int, seeLz: Boolean): String =
        "detail_${tid}_${sortType}_${if (seeLz) 1 else 0}"

    /** 读磁盘（stale 也返回；空壳/损坏返回 null） */
    fun loadDisk(tid: Long, sortType: Int = 0, seeLz: Boolean = false): ThreadDetailResult? {
        val p = diskPrefs ?: return null
        val raw = p.getString(diskKey(tid, sortType, seeLz), null) ?: return null
        return runCatching { decodeResultJson(JSONObject(raw)) }.getOrNull()?.takeIf { !DetailContentMapper.isShell(it) }
    }

    fun saveDisk(tid: Long, sortType: Int, seeLz: Boolean, result: ThreadDetailResult) {
        if (DetailContentMapper.isShell(result)) return
        val p = diskPrefs ?: return
        runCatching {
            val key = diskKey(tid, sortType, seeLz)
            val value = encodeResultJson(result).put("_ts", System.currentTimeMillis()).toString()
            p.edit().putString(key, value).apply()
            trimDisk()
        }
    }

    private fun trimDisk() {
        val p = diskPrefs ?: return
        val keys = p.all.keys.filter { it.startsWith("detail_") }
        if (keys.size <= DISK_MAX) return
        val sorted = keys.mapNotNull { k ->
            val ts = runCatching { JSONObject(p.getString(k, "{}") ?: "{}").optLong("_ts", 0L) }.getOrDefault(0L)
            k to ts
        }.sortedBy { it.second }
        val remove = sorted.take(keys.size - DISK_MAX).map { it.first }
        val ed = p.edit()
        remove.forEach { ed.remove(it) }
        ed.apply()
    }

    // ---------------- 下一页预取 ----------------

    fun prefetchNextPage(
        tid: Long,
        currentPage: Int,
        sortType: Int = 0,
        seeLz: Boolean = false,
        forumId: Long = 0,
        commentRn: Int = 3,
    ) {
        val nextPage = currentPage + 1
        val key = nextPageKey(tid, sortType, seeLz, nextPage)
        synchronized(nextPageCache) {
            if (nextPageCache.containsKey(key)) return
        }
        scope.launch {
            runCatching {
                val result = fetchThreadDetailNetwork(tid, nextPage, sortType, seeLz, forumId, commentRn)
                if (result.floors.isNotEmpty()) {
                    synchronized(nextPageCache) {
                        nextPageCache[key] = result
                        while (nextPageCache.size > NEXT_PAGE_MAX) {
                            val oldest = nextPageCache.keys.firstOrNull() ?: break
                            nextPageCache.remove(oldest)
                        }
                    }
                }
            }
        }
    }

    /** 取出预取的下一页（取出即删） */
    fun takeNextPage(tid: Long, sortType: Int, seeLz: Boolean, nextPage: Int): ThreadDetailResult? {
        val key = nextPageKey(tid, sortType, seeLz, nextPage)
        synchronized(nextPageCache) { return nextPageCache.remove(key) }
    }

    // ---------------- 首屏预取（点击卡片/按下触发，与页面首屏请求合流） ----------------

    fun prefetchThreadDetail(tid: Long, forumId: Long = 0) {
        if (tid <= 0) return
        val key = cacheKey(tid, 0, false)
        if (getMemory(tid, 0, false, touch = false) != null) return
        if (pendingPrefetch.containsKey(key)) return
        val task = scope.async<ThreadDetailResult?> {
            runCatching {
                val result = fetchThreadDetailNetwork(tid, 1, 0, false, forumId, 3)
                if (!DetailContentMapper.isShell(result)) {
                    putMemory(key, result, prefetched = true)
                    saveDisk(tid, 0, false, result)
                    result
                } else null
            }.getOrNull()
        }
        val existing = pendingPrefetch.putIfAbsent(key, task)
        if (existing != null) {
            task.cancel()
            return
        }
        task.invokeOnCompletion { pendingPrefetch.remove(key, task) }
    }

    // ---------------- JSON 序列化（磁盘缓存） ----------------

    private fun encodeResultJson(result: ThreadDetailResult): JSONObject {
        val root = JSONObject()
        root.put("detail", encodeDetail(result.detail))
        val floors = JSONArray()
        result.floors.forEach { floors.put(encodeFloor(it)) }
        root.put("floors", floors)
        return root
    }

    private fun encodeFragments(list: List<ContentFragment>): JSONArray {
        val arr = JSONArray()
        for (f in list) {
            val o = JSONObject()
                .put("type", f.type.name)
                .put("text", f.text)
                .put("imageUrl", f.imageUrl)
                .put("link", f.link)
            f.memePckId?.let { o.put("memePckId", it) }
            f.memePicId?.let { o.put("memePicId", it) }
            f.memeWidth?.let { o.put("memeWidth", it) }
            f.memeHeight?.let { o.put("memeHeight", it) }
            f.memeOriginUrl?.let { o.put("memeOriginUrl", it) }
            arr.put(o)
        }
        return arr
    }

    private fun decodeFragments(arr: JSONArray?): List<ContentFragment> {
        if (arr == null) return emptyList()
        val out = ArrayList<ContentFragment>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val type = runCatching { FragmentType.valueOf(o.optString("type", "TEXT")) }.getOrDefault(FragmentType.TEXT)
            out.add(
                ContentFragment(
                    type = type,
                    text = o.optString("text"),
                    imageUrl = o.optString("imageUrl"),
                    link = o.optString("link"),
                    memePckId = if (o.has("memePckId")) o.optInt("memePckId") else null,
                    memePicId = if (o.has("memePicId")) o.optInt("memePicId") else null,
                    memeWidth = if (o.has("memeWidth")) o.optInt("memeWidth") else null,
                    memeHeight = if (o.has("memeHeight")) o.optInt("memeHeight") else null,
                    memeOriginUrl = if (o.has("memeOriginUrl")) o.optString("memeOriginUrl") else null,
                ),
            )
        }
        return out
    }

    private fun encodeStrings(list: List<String>): JSONArray {
        val a = JSONArray()
        list.forEach { a.put(it) }
        return a
    }

    private fun decodeStrings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) out.add(arr.optString(i))
        return out
    }

    private fun encodeDetail(d: PostDetail): JSONObject = JSONObject()
        .put("tid", d.tid).put("postId", d.postId).put("forumId", d.forumId)
        .put("forumAvatar", d.forumAvatar).put("title", d.title).put("forumName", d.forumName)
        .put("author", d.author).put("authorAvatar", d.authorAvatar).put("authorId", d.authorId)
        .put("content", d.content).put("contentText", d.contentText)
        .put("images", encodeStrings(d.images)).put("imageOrigins", encodeStrings(d.imageOrigins))
        .put("fragments", encodeFragments(d.fragments))
        .put("replyNum", d.replyNum).put("likeCount", d.likeCount)
        .put("isLiked", d.isLiked).put("isCollected", d.isCollected)
        .put("createTime", d.createTime).put("level", d.level)
        .put("page", d.page).put("totalPage", d.totalPage).put("rawCreateTime", d.rawCreateTime)

    private fun decodeDetail(o: JSONObject): PostDetail = PostDetail(
        tid = o.optLong("tid"),
        postId = o.optString("postId"),
        forumId = o.optString("forumId"),
        forumAvatar = o.optString("forumAvatar"),
        title = o.optString("title"),
        forumName = o.optString("forumName"),
        author = o.optString("author"),
        authorAvatar = o.optString("authorAvatar"),
        authorId = o.optString("authorId"),
        content = o.optString("content"),
        contentText = o.optString("contentText"),
        images = decodeStrings(o.optJSONArray("images")),
        imageOrigins = decodeStrings(o.optJSONArray("imageOrigins")),
        fragments = decodeFragments(o.optJSONArray("fragments")),
        replyNum = o.optInt("replyNum"),
        likeCount = o.optInt("likeCount"),
        isLiked = o.optBoolean("isLiked"),
        isCollected = o.optBoolean("isCollected"),
        createTime = o.optString("createTime"),
        level = o.optInt("level"),
        page = o.optInt("page"),
        totalPage = o.optInt("totalPage"),
        rawCreateTime = o.optLong("rawCreateTime"),
    )

    private fun encodeComment(c: CommentItem): JSONObject = JSONObject()
        .put("commentId", c.commentId).put("author", c.author).put("authorAvatar", c.authorAvatar)
        .put("authorId", c.authorId).put("parentPostId", c.parentPostId).put("replyToId", c.replyToId)
        .put("content", c.content).put("images", encodeStrings(c.images))
        .put("imageOrigins", encodeStrings(c.imageOrigins)).put("fragments", encodeFragments(c.fragments))
        .put("floor", c.floor).put("createTime", c.createTime).put("isAuthor", c.isAuthor)
        .put("level", c.level).put("likeCount", c.likeCount).put("isLiked", c.isLiked)
        .put("rawCreateTime", c.rawCreateTime)

    private fun decodeComment(o: JSONObject): CommentItem = CommentItem(
        commentId = o.optString("commentId"),
        author = o.optString("author"),
        authorAvatar = o.optString("authorAvatar"),
        authorId = o.optString("authorId"),
        parentPostId = o.optString("parentPostId"),
        replyToId = o.optString("replyToId"),
        content = o.optString("content"),
        images = decodeStrings(o.optJSONArray("images")),
        imageOrigins = decodeStrings(o.optJSONArray("imageOrigins")),
        fragments = decodeFragments(o.optJSONArray("fragments")),
        floor = o.optInt("floor"),
        createTime = o.optString("createTime"),
        isAuthor = o.optBoolean("isAuthor"),
        level = o.optInt("level"),
        likeCount = o.optInt("likeCount"),
        isLiked = o.optBoolean("isLiked"),
        rawCreateTime = o.optLong("rawCreateTime"),
    )

    private fun encodeFloor(f: FloorItem): JSONObject {
        val arr = JSONArray()
        f.comments.forEach { arr.put(encodeComment(it)) }
        return JSONObject()
            .put("floorId", f.floorId).put("floor", f.floor).put("author", f.author)
            .put("authorAvatar", f.authorAvatar).put("authorId", f.authorId)
            .put("contentText", f.contentText).put("images", encodeStrings(f.images))
            .put("imageOrigins", encodeStrings(f.imageOrigins)).put("fragments", encodeFragments(f.fragments))
            .put("createTime", f.createTime).put("isAuthor", f.isAuthor)
            .put("comments", arr).put("likeCount", f.likeCount).put("isLiked", f.isLiked)
            .put("commentsTotal", f.commentsTotal).put("commentsHasMore", f.commentsHasMore)
            .put("level", f.level).put("ipLocation", f.ipLocation).put("rawCreateTime", f.rawCreateTime)
    }

    private fun decodeFloor(o: JSONObject): FloorItem {
        val comments = ArrayList<CommentItem>()
        o.optJSONArray("comments")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { comments.add(decodeComment(it)) }
        }
        return FloorItem(
            floorId = o.optString("floorId"),
            floor = o.optInt("floor"),
            author = o.optString("author"),
            authorAvatar = o.optString("authorAvatar"),
            authorId = o.optString("authorId"),
            contentText = o.optString("contentText"),
            images = decodeStrings(o.optJSONArray("images")),
            imageOrigins = decodeStrings(o.optJSONArray("imageOrigins")),
            fragments = decodeFragments(o.optJSONArray("fragments")),
            createTime = o.optString("createTime"),
            isAuthor = o.optBoolean("isAuthor"),
            comments = comments,
            likeCount = o.optInt("likeCount"),
            isLiked = o.optBoolean("isLiked"),
            commentsTotal = o.optInt("commentsTotal"),
            commentsHasMore = o.optBoolean("commentsHasMore"),
            level = o.optInt("level"),
            ipLocation = o.optString("ipLocation"),
            rawCreateTime = o.optLong("rawCreateTime"),
        )
    }

    private fun decodeResultJson(root: JSONObject): ThreadDetailResult {
        val detail = decodeDetail(root.getJSONObject("detail"))
        val floors = ArrayList<FloorItem>()
        root.optJSONArray("floors")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { floors.add(decodeFloor(it)) }
        }
        return ThreadDetailResult(detail, floors)
    }
}
