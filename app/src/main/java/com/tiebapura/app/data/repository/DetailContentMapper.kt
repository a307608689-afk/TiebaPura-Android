package com.tiebapura.app.data.repository

import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.model.CommentItem
import com.tiebapura.app.data.model.ContentFragment
import com.tiebapura.app.data.model.FloorItem
import com.tiebapura.app.data.model.FragmentType
import com.tiebapura.app.data.model.FragmentsResult
import com.tiebapura.app.data.model.PostDetail
import com.tiebapura.app.data.model.SubPostDetail
import com.tiebapura.app.data.model.ThreadDetailResult
import com.tiebapura.app.data.proto.PbContent
import com.tiebapura.app.data.proto.PbFloorResponse
import com.tiebapura.app.data.proto.PbPageResponse
import com.tiebapura.app.data.proto.PbPost
import com.tiebapura.app.data.proto.PbSubPost
import com.tiebapura.app.data.proto.PbThread
import com.tiebapura.app.data.proto.PbUser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

/**
 * 详情 / 楼中楼数据映射 + 富文本片段构造（对齐鸿蒙 `buildFragmentsFromPbContent` /
 * `stripQuoteColon` / `parseModernThreadDetail` / `mapFloorPost` / `mapSubPostComment`）。
 */
object DetailContentMapper {

    private const val CARD_IMG_WIDTH = 400

    fun normalizeUrl(url0: String): String {
        var u = url0.trim()
        if (u.isEmpty()) return ""
        if (u.startsWith("//")) u = "https:$u"
        if (u.startsWith("http://")) u = "https://" + u.removePrefix("http://")
        return u
    }

    private fun parseUrlWidth(url: String): Int {
        Regex("/w%3D(\\d+)").find(url)?.let { return it.groupValues[1].toIntOrNull() ?: 0 }
        Regex("/w=(\\d+)").find(url)?.let { return it.groupValues[1].toIntOrNull() ?: 0 }
        return 0
    }

    /** 按 URL 形态择优：优先带宽度参数且 ≥300 的最小档 → 任意带宽度档 → 原图兜底（对齐 `pickImageUrl`） */
    private fun pickImageUrl(candidates: List<String>): String {
        var best = ""
        var bestW = -1
        for (c in candidates) {
            if (c.isEmpty()) continue
            val w = parseUrlWidth(c)
            if (w >= 300 && (bestW < 0 || w < bestW)) {
                best = c
                bestW = w
            }
        }
        if (best.isNotEmpty()) return best
        for (c in candidates) if (c.isNotEmpty() && parseUrlWidth(c) > 0) return c
        for (c in candidates) if (c.isNotEmpty()) return c
        return ""
    }

    private fun pickImage(content: PbContent): Pair<String, String> {
        val candidates = listOf(
            content.bigCdnSrc, content.cdnSrc, content.originSrc,
            content.src, content.bigSrc, content.cdnSrcActive,
        )
        val picked = pickImageUrl(candidates)
        // 说明：Android 侧已验证「改 CDN w/q 参数会被返防盗链占位图」（M2 15.1.3 f），
        // 因此不做 rewriteUrlWidth，仅按 URL 形态择优。
        val imageUrl = normalizeUrl(picked)
        val originUrl = normalizeUrl(content.originSrc)
        return imageUrl to originUrl
    }

    private fun resolveMemePackageUrl(pckId: Int?, picId: Int?): String {
        if (pckId == null || picId == null || pckId <= 0 || picId <= 0) return ""
        return "https://gsp0.baidu.com/5aAHeD3nKhI2p27j8q8nRC2590z/sys/portrait/item/emoji_package/${pckId}_${picId}.jpg"
    }

    /** 文字里的裸 http(s) URL 提为 LINK 片段 */
    private fun expandLinksInFragments(fragments: List<ContentFragment>): List<ContentFragment> {
        val urlRegex = Regex("https?://\\S+")
        val out = ArrayList<ContentFragment>()
        for (f in fragments) {
            if (f.type != FragmentType.TEXT || f.text.isEmpty()) {
                out.add(f)
                continue
            }
            var cursor = 0
            var found = false
            for (m in urlRegex.findAll(f.text)) {
                val raw = m.value
                val clean = raw.trimEnd('，', '。', '；', '、', '！', '？', ',', '.', ';', ':', '\'', '"', '）', '】', '》')
                if (m.range.first > cursor) {
                    out.add(ContentFragment(FragmentType.TEXT, text = f.text.substring(cursor, m.range.first)))
                }
                if (clean.isNotEmpty()) {
                    out.add(ContentFragment(FragmentType.LINK, text = clean, link = clean))
                    found = true
                } else {
                    out.add(ContentFragment(FragmentType.TEXT, text = raw))
                }
                cursor = m.range.last + 1
            }
            if (!found) {
                out.add(f)
            } else if (cursor < f.text.length) {
                out.add(ContentFragment(FragmentType.TEXT, text = f.text.substring(cursor)))
            }
        }
        return out
    }

    /** 对齐鸿蒙 `buildFragmentsFromPbContent`：类型映射 / 表情 URL / 图片档位 / 链接 / origin 同序 */
    fun buildFragments(contentList: List<PbContent>?): FragmentsResult {
        val fragments = ArrayList<ContentFragment>()
        val textParts = ArrayList<String>()
        val images = ArrayList<String>()
        val origins = ArrayList<String>()
        for (item in contentList.orEmpty()) {
            val type = item.type
            val (imageUrl, originUrl) = pickImage(item)
            when {
                type == 0 || type == 9 || type == 18 || type == 27 || type == 40 -> {
                    if (item.text.isNotEmpty()) {
                        fragments.addAll(EmojiCatalog.splitTextWithInlineEmojis(item.text))
                        textParts.add(item.text)
                    }
                }
                type == 2 || type == 11 -> {
                    val rawText = item.text
                    val cField = item.c
                    val emojiText = EmojiCatalog.humanizeEmojiAlt(rawText, cField)
                    val meme = item.memeInfo
                    val memePicUrl = normalizeUrl(
                        meme?.picUrl?.ifEmpty { meme.thumbnail } ?: "",
                    )
                    val pkgUrl = resolveMemePackageUrl(meme?.pckId, meme?.picId)
                    val srcEmojiUrl = memePicUrl.ifEmpty { imageUrl }
                    val textAsFileUrl = EmojiCatalog.resolveCFieldEmojiUrl(rawText)
                    val cFieldUrl = EmojiCatalog.resolveCFieldEmojiUrl(cField)
                    var resolved = pkgUrl
                    if (resolved.isEmpty()) resolved = textAsFileUrl
                    if (resolved.isEmpty()) resolved = cFieldUrl
                    if (resolved.isEmpty()) resolved = srcEmojiUrl
                    if (resolved.isEmpty()) resolved = EmojiCatalog.resolveTextEmojiUrl(rawText)
                    if (resolved.isEmpty()) resolved = EmojiCatalog.resolveTextEmojiUrl(cField)
                    if (resolved.isNotEmpty()) {
                        val pckId = meme?.pckId
                        val picId = meme?.picId
                        val isMeme = pckId != null && picId != null && pckId > 0 && picId > 0
                        fragments.add(
                            ContentFragment(
                                type = FragmentType.EMOJI,
                                text = emojiText,
                                imageUrl = resolved,
                                memePckId = if (isMeme) pckId else null,
                                memePicId = if (isMeme) picId else null,
                                memeWidth = if (isMeme) meme?.width else null,
                                memeHeight = if (isMeme) meme?.height else null,
                                memeOriginUrl = if (isMeme) memePicUrl else null,
                            ),
                        )
                    } else if (emojiText.isNotEmpty()) {
                        fragments.add(ContentFragment(FragmentType.TEXT, text = emojiText))
                    }
                    if (emojiText.isNotEmpty()) textParts.add(emojiText)
                }
                type == 3 || type == 20 -> {
                    if (imageUrl.isNotEmpty()) {
                        fragments.add(ContentFragment(FragmentType.IMAGE, text = item.text, imageUrl = imageUrl))
                        images.add(imageUrl)
                        origins.add(originUrl)
                    }
                    if (item.text.isNotEmpty()) textParts.add(item.text)
                }
                type == 1 -> {
                    val rawLink = item.link.trim()
                    if (rawLink.startsWith("http://") || rawLink.startsWith("https://")) {
                        val display = item.text.ifEmpty { rawLink }
                        fragments.add(ContentFragment(FragmentType.LINK, text = display, link = rawLink))
                        textParts.add(display)
                    } else {
                        val linkText = item.text.ifEmpty { rawLink }
                        if (linkText.isNotEmpty()) {
                            fragments.add(ContentFragment(FragmentType.TEXT, text = linkText))
                            textParts.add(linkText)
                        }
                    }
                }
                type == 4 || type == 5 || type == 10 || type == 34 || type == 35 || type == 36 || type == 37 -> {
                    if (item.text.isNotEmpty()) {
                        fragments.add(ContentFragment(FragmentType.TEXT, text = item.text))
                        textParts.add(item.text)
                    }
                }
                else -> {
                    val t = item.text
                    val cFieldUrl = EmojiCatalog.resolveCFieldEmojiUrl(item.c)
                    val unknownUrl = EmojiCatalog.resolveCFieldEmojiUrl(t).ifEmpty { cFieldUrl }
                    if (unknownUrl.isNotEmpty()) {
                        fragments.add(
                            ContentFragment(
                                FragmentType.EMOJI,
                                text = EmojiCatalog.humanizeEmojiAlt(t, item.c),
                                imageUrl = unknownUrl,
                            ),
                        )
                    } else if (t.isNotEmpty()) {
                        fragments.add(ContentFragment(FragmentType.TEXT, text = t))
                    }
                    if (t.isNotEmpty()) textParts.add(t)
                    if (imageUrl.isNotEmpty()) {
                        images.add(imageUrl)
                        origins.add(originUrl)
                    }
                }
            }
        }
        val expanded = expandLinksInFragments(fragments)
        return FragmentsResult(expanded, textParts.joinToString(""), images, origins)
    }

    /**
     * 楼中楼引用头去冒号（两种服务端形态）：
     * A 嵌套回复：`回复` + type4 用户名 + ` :正文` → 摘除用户名后首个 TEXT 片段开头的冒号；
     * B 直回复：首片段以 ` : ` / `：` 开头 → 摘冒号；仅冒号则整片段移除（纯图回复）。
     */
    fun stripQuoteColon(result: FragmentsResult): FragmentsResult {
        val frags = result.fragments.toMutableList()
        if (frags.isEmpty()) return result
        val headText = frags[0].text
        if (frags[0].type == FragmentType.TEXT && (headText == "回复" || headText == "回复 ")) {
            for (i in 1 until frags.size) {
                val f = frags[i]
                if (f.type != FragmentType.TEXT) continue
                val original = f.text
                val stripped = original.replace(Regex("^\\s*[:：]\\s*"), " ")
                if (stripped != original) {
                    frags[i] = f.copy(text = stripped)
                    val idx = result.text.indexOf(original)
                    val newText = if (idx >= 0) {
                        result.text.substring(0, idx) + stripped + result.text.substring(idx + original.length)
                    } else result.text
                    return result.copy(fragments = frags, text = newText)
                }
                break
            }
            return result
        }
        if (frags[0].type == FragmentType.TEXT) {
            val original = headText
            val match = Regex("^\\s*[:：]").find(original)
            if (match != null) {
                val stripped = original.substring(match.value.length)
                if (stripped.trim().isEmpty()) {
                    frags.removeAt(0)
                } else {
                    frags[0] = frags[0].copy(text = stripped)
                }
                val newText = result.text.replace(Regex("^\\s*[:：]\\s*"), "")
                return result.copy(fragments = frags, text = newText)
            }
        }
        return result
    }

    // ============================================================ 映射

    private fun pickDisplayName(u: PbUser?): String {
        if (u == null) return "贴吧用户"
        val show = u.nameShow.trim()
        if (show.isNotEmpty() && !ProfileRepository.isPlaceholderName(show)) return show
        val name = u.name.trim()
        if (name.isNotEmpty() && !ProfileRepository.isPlaceholderName(name)) return name
        return show.ifEmpty { name.ifEmpty { "贴吧用户" } }
    }

    private fun resolveUser(users: List<PbUser>, embedded: PbUser?, authorId: Long): PbUser? {
        val id = embedded?.id?.takeIf { it > 0 } ?: authorId
        if (id > 0) {
            val match = users.firstOrNull { it.id == id }
            if (match != null && (match.name.isNotEmpty() || match.nameShow.isNotEmpty() || match.portrait.isNotEmpty() || match.bimgUrl.isNotEmpty())) {
                // user_list 优先（比 thread 内嵌 author 完整）；内嵌有而列表缺的字段做兜底
                return match.copy(
                    portrait = match.portrait.ifEmpty { embedded?.portrait ?: "" },
                    portraith = match.portraith.ifEmpty { embedded?.portraith ?: "" },
                    bimgUrl = match.bimgUrl.ifEmpty { embedded?.bimgUrl ?: "" },
                    newIconUrl = match.newIconUrl.ifEmpty { embedded?.newIconUrl ?: "" },
                    levelId = if (match.levelId > 0) match.levelId else embedded?.levelId ?: 0,
                    ip = match.ip.ifEmpty { embedded?.ip ?: "" },
                    ipAddress = match.ipAddress.ifEmpty { embedded?.ipAddress ?: "" },
                )
            }
        }
        return embedded
    }

    private fun formatTime(tsSec: Long): String {
        if (tsSec <= 0) return ""
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        sdf.timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        return sdf.format(Date(tsSec * 1000))
    }

    private fun mapPostToFloor(
        post: PbPost,
        users: List<PbUser>,
        threadAuthorName: String,
        floorOverride: Int? = null,
        pidOverride: String? = null,
        comments: List<CommentItem> = emptyList(),
        commentsTotal: Int = 0,
        commentsHasMore: Boolean = false,
    ): FloorItem {
        val author = resolveUser(users, post.author, post.authorId)
        val authorId = (post.authorId.takeIf { it > 0 } ?: author?.id ?: 0L).toString()
        val authorName = pickDisplayName(author)
        val frag = buildFragments(post.content)
        val floorNum = floorOverride ?: post.floor
        val pid = pidOverride ?: post.id.toString()
        val likeCount = max(post.agreeNum, 0)
        val isLiked = post.hasAgree == 1 || post.agreeType > 0
        return FloorItem(
            floorId = pid,
            floor = floorNum,
            author = authorName,
            authorAvatar = TiebaAvatars.normalize(author?.copy(id = author?.id?.takeIf { it > 0 } ?: post.authorId)),
            authorId = authorId,
            contentText = frag.text,
            images = frag.images,
            imageOrigins = frag.imageOrigins,
            fragments = frag.fragments,
            createTime = formatTime(post.time),
            isAuthor = floorNum == 1 || (threadAuthorName.isNotEmpty() && authorName == threadAuthorName),
            comments = comments,
            likeCount = likeCount,
            isLiked = isLiked,
            commentsTotal = max(commentsTotal, comments.size),
            commentsHasMore = commentsHasMore,
            level = author?.levelId ?: 0,
            ipLocation = (author?.ip ?: "").ifEmpty { author?.ipAddress ?: "" },
            rawCreateTime = post.time,
        )
    }

    private fun mapSubPostToComment(
        sub: PbSubPost,
        users: List<PbUser>,
        parentPid: String,
        index: Int,
        threadAuthorName: String,
    ): CommentItem {
        val author = resolveUser(users, sub.author, sub.authorId)
        val authorId = (sub.authorId.takeIf { it > 0 } ?: author?.id ?: 0L).toString()
        val authorName = pickDisplayName(author)
        val raw = buildFragments(sub.content)
        val stripped = stripQuoteColon(raw)
        val commentId = if (sub.id > 0) sub.id.toString() else "$parentPid-comment-$index"
        return CommentItem(
            commentId = commentId,
            author = authorName,
            authorAvatar = TiebaAvatars.normalize(author?.copy(id = author?.id?.takeIf { it > 0 } ?: sub.authorId)),
            authorId = authorId,
            parentPostId = parentPid,
            replyToId = "",
            content = stripped.text,
            images = stripped.images,
            imageOrigins = stripped.imageOrigins,
            fragments = stripped.fragments,
            floor = sub.floor,
            createTime = formatTime(sub.time),
            isAuthor = threadAuthorName.isNotEmpty() && authorName == threadAuthorName,
            level = author?.levelId ?: 0,
            likeCount = max(sub.agreeNum, 0),
            isLiked = sub.hasAgree == 1 || sub.agreeType > 0,
            rawCreateTime = sub.time,
        )
    }

    fun mapThreadDetail(
        response: PbPageResponse,
        tid: Long,
        page: Int,
        sortType: Int,
        seeLz: Boolean,
    ): ThreadDetailResult {
        val error = response.error
        if (error != null && error.errorCode != 0) {
            throw IllegalStateException(error.userMsg.ifEmpty { error.errorMsg.ifEmpty { "贴吧详情接口错误 ${error.errorCode}" } })
        }
        val data = response.data ?: throw IllegalStateException("帖子详情为空")
        val users = data.users
        val thread = data.thread
        val threadAuthorName = pickDisplayName(resolveUser(users, thread?.author, thread?.authorId ?: 0L))

        val parsed = ArrayList<FloorItem>()
        for (post in data.posts) {
            val comments = post.subPosts.mapIndexed { idx, sub ->
                mapSubPostToComment(sub, users, post.id.toString(), idx, threadAuthorName)
            }
            val subTotal = post.subPostNumber.takeIf { it > 0 } ?: comments.size
            parsed.add(
                mapPostToFloor(
                    post = post,
                    users = users,
                    threadAuthorName = threadAuthorName,
                    comments = comments,
                    commentsTotal = subTotal,
                    commentsHasMore = subTotal > comments.size,
                ),
            )
        }
        val firstFloor = parsed.firstOrNull { it.floor == 1 } ?: parsed.firstOrNull()
        val floors = parsed.filter { it !== firstFloor && it.floor > 1 }
        val firstAuthor = firstFloor?.let { f ->
            users.firstOrNull { it.id.toString() == f.authorId }
        }
        val threadAuthor = resolveUser(users, thread?.author, thread?.authorId ?: 0L)
        val authorName = threadAuthor?.let { pickDisplayName(it) }
            ?.takeIf { it.isNotEmpty() && it != "贴吧用户" }
            ?: firstFloor?.author ?: "贴吧用户"
        val authorAvatar = TiebaAvatars.normalize(threadAuthor)
            .ifEmpty { firstFloor?.authorAvatar ?: "" }
        val authorId = (threadAuthor?.id ?: thread?.authorId ?: firstFloor?.authorId?.toLongOrNull() ?: 0L)
            .takeIf { it > 0 }?.toString() ?: (firstFloor?.authorId ?: "")
        val forumIdLong = thread?.forumInfo?.id ?: data.forum?.id ?: 0L
        val forumAvatar = TiebaAvatars.forumAvatar(listOf(data.forum?.avatar ?: ""), forumIdLong)
        val likeCount = max(firstFloor?.likeCount ?: 0, thread?.agreeNum ?: 0)
        val isLiked = (firstFloor?.isLiked ?: false) || thread?.hasAgree == 1
        val totalPage = data.page?.totalPage?.takeIf { it > 0 }
            ?: if (data.page?.hasMore == 1) page + 1 else page
        val detail = PostDetail(
            tid = tid,
            postId = firstFloor?.floorId ?: (thread?.firstPostId ?: thread?.postId ?: 0L).let { if (it > 0) it.toString() else "" },
            forumId = if (forumIdLong > 0) forumIdLong.toString() else "",
            forumAvatar = forumAvatar,
            title = thread?.title?.ifEmpty { tid.toString() } ?: tid.toString(),
            forumName = thread?.forumName?.ifEmpty { data.forum?.name ?: "" } ?: "",
            author = authorName,
            authorAvatar = authorAvatar,
            authorId = authorId,
            content = firstFloor?.contentText ?: "",
            contentText = firstFloor?.contentText ?: "",
            images = firstFloor?.images ?: emptyList(),
            imageOrigins = firstFloor?.imageOrigins ?: emptyList(),
            fragments = firstFloor?.fragments ?: emptyList(),
            replyNum = thread?.replyNum ?: parsed.size,
            likeCount = likeCount,
            isLiked = isLiked,
            isCollected = thread?.collectStatus == 1,
            createTime = firstFloor?.createTime ?: formatTime(thread?.createTime ?: 0L),
            level = threadAuthor?.levelId ?: firstFloor?.level ?: 0,
            page = page,
            totalPage = totalPage,
            rawCreateTime = thread?.createTime ?: firstFloor?.rawCreateTime ?: 0L,
        )
        return ThreadDetailResult(detail, floors)
    }

    fun mapPbFloorResponse(
        response: PbFloorResponse,
        tid: Long,
        parentPid: String,
        parentFloor: Int,
    ): SubPostDetail {
        val error = response.error
        if (error != null && error.errorCode != 0) {
            throw IllegalStateException(error.userMsg.ifEmpty { error.errorMsg.ifEmpty { "楼中楼接口错误 ${error.errorCode}" } })
        }
        val data = response.data ?: throw IllegalStateException("楼中楼数据为空")
        val post = data.post ?: throw IllegalStateException("楼层数据为空")
        val users = ArrayList<PbUser>()
        // 帖子作者：pb/floor 同响应带 thread（字段 5），用于评论「楼主」徽章判定；
        // 缺失时以父楼层（2 楼起）为楼主兜底（1 楼是主楼，不代表楼主）
        val threadAuthorName = data.thread?.let { pickDisplayName(resolveUser(users, it.author, it.authorId)) }.orEmpty()
        val floorAuthorName = pickDisplayName(resolveUser(users, post.author, post.authorId))
        val opName = threadAuthorName.ifEmpty { if (post.floor > 1) floorAuthorName else "" }
        // pb/floor 的 user_list 可能在 data 里没有单独字段；用 post/subPost 内嵌 author 兜底
        val comments = data.subPosts.mapIndexed { idx, sub ->
            mapSubPostToComment(sub, users, parentPid, idx, opName)
        }
        val parent = mapPostToFloor(
            post = post,
            users = users,
            threadAuthorName = opName,
            floorOverride = parentFloor.takeIf { it > 0 } ?: post.floor,
            pidOverride = parentPid,
            comments = comments,
            commentsTotal = comments.size,
            commentsHasMore = data.page?.hasMore == 1,
        )
        return SubPostDetail(
            tid = tid,
            floorId = parentPid,
            floor = parent.floor,
            parent = parent,
            comments = comments,
            total = comments.size,
            hasMore = data.page?.hasMore == 1,
        )
    }

    /** 详情空壳判定（对齐鸿蒙 `isThreadDetailShell`）：无正文/无图/无 fragment/无楼层 */
    fun isShell(result: ThreadDetailResult?): Boolean {
        val d = result?.detail ?: return true
        val hasText = d.contentText.isNotBlank() || d.content.isNotBlank()
        return !hasText && d.images.isEmpty() && d.fragments.isEmpty() && result.floors.isEmpty()
    }
}
