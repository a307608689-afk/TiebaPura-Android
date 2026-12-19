@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.tiebapura.app.ui.page

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.data.model.CommentItem
import com.tiebapura.app.data.model.FloorItem
import com.tiebapura.app.data.repository.FloorRepository
import com.tiebapura.app.data.repository.PostActionRepository
import com.tiebapura.app.data.repository.UserInfoRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.AvatarPlaceholder
import com.tiebapura.app.ui.component.DetailImageGrid
import com.tiebapura.app.ui.component.DetailStatusBar
import com.tiebapura.app.ui.component.ImagePreviewLayer
import com.tiebapura.app.ui.component.MentionCandidate
import com.tiebapura.app.ui.component.MorphHost
import com.tiebapura.app.ui.component.MorphLayer
import com.tiebapura.app.ui.component.MorphPhase
import com.tiebapura.app.ui.component.PreviewBarGuard
import com.tiebapura.app.ui.component.PreviewMorphController
import com.tiebapura.app.ui.component.PreviewRect
import com.tiebapura.app.ui.component.PreviewSession
import com.tiebapura.app.ui.component.ReplyKind
import com.tiebapura.app.ui.component.ReplyNoticeOverlay
import com.tiebapura.app.ui.component.ReplySheet
import com.tiebapura.app.ui.component.ReplyTarget
import com.tiebapura.app.ui.component.RichText
import com.tiebapura.app.ui.component.TpAsyncImage
import com.tiebapura.app.ui.component.TpTopBar
import com.tiebapura.app.ui.theme.BottomBarGap
import com.tiebapura.app.ui.theme.GlassCapsule
import com.tiebapura.app.ui.theme.GlassEdge
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.ReplyLayoutSwitch
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.immersiveBlockWhenHidden
import com.tiebapura.app.ui.theme.immersiveChromeSink
import com.tiebapura.app.ui.theme.immersiveScrollConnection
import com.tiebapura.app.ui.theme.levelColor
import com.tiebapura.app.ui.theme.rememberFormFactor
import com.tiebapura.app.ui.theme.rememberImmersiveRead
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.pow

/** 楼中楼详情路由目标（F-136~F-145） */
data class SubPostDetailTarget(
    val tid: Long,
    val parentPid: String,
    val parentFloor: Int,
    val forumName: String,
    val forumId: String,
    val focusCommentId: String = "",
    /** 消息跳转兜底（M5 B4）：评论 pid 未命中时按发送者 + 正文片段匹配 */
    val notifyReplyerId: String = "",
    val notifyReplyerName: String = "",
    val notifyContent: String = "",
)

/** 楼中楼详情 → 帖子详情回写（回复成功后同步父楼层评论数/列表） */
object SubPostDetailSync {
    var onFloorUpdated: ((FloorItem) -> Unit)? = null
}

/**
 * 楼中楼详情页（F-136~F-145，对齐鸿蒙 `SubPostDetail`）：
 * - 父楼层摘要 + 该楼层全部楼中楼评论；列数按形态分档（`FormFactor.subPostReplyColumns()`：手机 1 / 大折叠 1 / 阔折叠 1 / 平板竖 2 横 3）；
 * - 入口定位：`focusCommentId` 不在已加载列表时按需翻页直至命中，并滚动到该评论；
 * - 底部回复胶囊 → 复用 `ReplySheet`（常驻挂载 + show 驱动）；回复目标为当前父楼层（COMMENT），
 *   点某条评论回复带 `subPostPid/replyUid/replyToName`；成功后本地追加 + 回写父楼层到详情页；
 * - 评论图片预览（`ImagePreviewLayer`，host = SUBPOST）。
 */
@Composable
fun SubPostDetailScreen(
    target: SubPostDetailTarget,
    onBack: () -> Unit,
    /** F-134 作者入口：点父楼层 / 评论作者头像或昵称进用户主页（M5 B3a） */
    onOpenUserProfile: (userId: String, userName: String) -> Unit = { _, _ -> },
    /** B8 表情管理入口：ReplySheet 表情面板齿轮 → 顶层路由 */
    onOpenMemeManager: () -> Unit = {},
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val form = rememberFormFactor()
    val config = LocalConfiguration.current
    val repo = remember { FloorRepository() }
    val actionRepo = remember { PostActionRepository() }

    DisposableEffect(onOpenUserProfile) {
        UserProfileEntry.subPostHandler = { uid, name -> onOpenUserProfile(uid, name) }
        onDispose { UserProfileEntry.subPostHandler = null }
    }

    var likeBusy by remember { mutableStateOf(false) }

    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var parent by remember { mutableStateOf<FloorItem?>(null) }
    var comments by remember { mutableStateOf<List<CommentItem>>(emptyList()) }
    var total by remember { mutableStateOf(0) }
    var page by remember { mutableStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var focusScrolled by remember { mutableStateOf(false) }

    // ---- 回复面板 ----
    var replyShow by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<ReplyTarget?>(null) }
    var replyAnchor by remember { mutableStateOf<PreviewRect?>(null) }
    var replyPillAnchor by remember { mutableStateOf<PreviewRect?>(null) }
    var showNotice by remember { mutableStateOf(false) }
    var previewSession by remember { mutableStateOf<PreviewSession?>(null) }

    val listState = rememberLazyStaggeredGridState()
    val progress by rememberMaterialProgress(listState)
    ReplyLayoutSwitch.rev // 订阅：个性化页切换「平板帖子回复单列」后已挂载楼中楼即时重组
    val tabletReplySingle = SettingsStore.tabletReplySingleColumn()
    val cols = form.subPostReplyColumns(tabletReplySingle)
    val replySingleActive = form.replySingleColumnActive(tabletReplySingle)
    val split = form.isSplitMode()
    val dockWidth = form.threadDetailDockWidth().dp
    val dockHeight = form.threadDetailDockHeight().dp
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    // 回复面板宽固定 `min(屏宽−48, 343)`（对齐鸿蒙 SubPostDetail 口径）
    val panelWidth = minOf(maxOf(240f, config.screenWidthDp - 48f), 343f).dp

    // 沉浸滚动隐藏顶底栏（对齐详情页同款传感器）；状态栏在预览/图墙期间吃冻结值
    val stableStatusTopPx = WindowInsets.statusBarsIgnoringVisibility.getTop(density)
    LaunchedEffect(stableStatusTopPx) {
        DetailStatusBar.recordStable(stableStatusTopPx, with(density) { 1.dp.roundToPx() })
    }
    val liveStatusTopPx = WindowInsets.statusBars.getTop(density)
    val statusTop = with(density) { (DetailStatusBar.frozenTopPx ?: liveStatusTopPx).toDp() }
    val view = LocalView.current
    fun freezeStatusBar() {
        if (DetailStatusBar.frozen) return
        DetailStatusBar.visible =
            ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.statusBars()) ?: true
        DetailStatusBar.freeze()
    }
    val topSinkPx = with(density) { (statusTop + 44.dp).toPx() }
    val bottomSinkPx = with(density) { (dockHeight + 30.dp).toPx() }
    val immersiveUi = rememberImmersiveRead(
        enabled = SettingsStore.immersiveRead(),
        locked = loading || error != null,
        resetKey = target,
        atTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 8 },
    )

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    // 自愈当前账号资料（头像用于回复本地热刷新）
    LaunchedEffect(Unit) {
        if (AuthManager.isLoggedIn && (AuthManager.avatar.isEmpty() || AuthManager.userName.isEmpty())) {
            val info = runCatching { UserInfoRepository().fetchSelf() }.getOrNull()
            if (info != null) {
                if (info.userId.isNotEmpty()) AuthManager.userId = info.userId
                if (info.name.isNotEmpty() && AuthManager.userName.isEmpty()) AuthManager.userName = info.name
                if (info.avatar.isNotEmpty()) AuthManager.avatar = info.avatar
            }
        }
    }

    suspend fun loadPage(p: Int, append: Boolean): Boolean {
        val pidLong = target.parentPid.toLongOrNull()
        if (pidLong == null || pidLong <= 0L) {
            error = "缺少楼层信息"
            loading = false
            return false
        }
        val res = runCatching {
            repo.fetchSubPostDetail(target.tid, pidLong, target.parentFloor, p)
        }
        res.onSuccess { d ->
            parent = d.parent
            val incoming = d.comments
            comments = if (append) {
                val existing = comments.mapTo(HashSet()) { it.commentId }
                comments + incoming.filter { it.commentId !in existing }
            } else incoming
            total = d.total
            hasMore = d.hasMore
            page = p
            error = null
        }.onFailure { e ->
            if (!append) error = e.message ?: "加载失败，请稍后重试"
        }
        return res.isSuccess
    }

    /** 定位目标评论：优先 commentId；消息跳转兜底按发送者 + 正文片段匹配 */
    fun matchesFocus(c: CommentItem): Boolean {
        val focusId = target.focusCommentId
        if (focusId.isNotEmpty() && c.commentId == focusId) return true
        val text = target.notifyContent.trim()
        if (text.isEmpty()) return false
        val snippet = text.take(20)
        val contentHit = c.content.trim().contains(snippet)
        if (!contentHit) return false
        val byId = target.notifyReplyerId.trim()
        val byName = target.notifyReplyerName.trim()
        if (byId.isNotEmpty() && c.authorId == byId) return true
        if (byName.isNotEmpty() && c.author == byName) return true
        return false
    }

    LaunchedEffect(target) {
        loading = true
        error = null
        comments = emptyList()
        parent = null
        page = 1
        focusScrolled = false
        loadPage(1, false)
        // 按需翻页定位：focusCommentId 不在已加载列表时继续翻页（上限 10 页）
        val focusId = target.focusCommentId
        if (focusId.isNotEmpty() || target.notifyContent.isNotEmpty()) {
            var guard = 0
            while (comments.none { matchesFocus(it) } && hasMore && guard < 10) {
                guard++
                if (!loadPage(page + 1, true)) break
            }
        }
        loading = false
    }

    // 定位到目标评论
    LaunchedEffect(comments, target.focusCommentId) {
        if (focusScrolled) return@LaunchedEffect
        val focusId = target.focusCommentId
        if (focusId.isEmpty() && target.notifyContent.isEmpty()) {
            focusScrolled = true
            return@LaunchedEffect
        }
        val idx = comments.indexOfFirst { matchesFocus(it) }
        if (idx >= 0) {
            focusScrolled = true
            listState.animateScrollToItem(idx + 2) // 1 = 父楼层卡，2 = 评论头
        }
    }

    // 滚到底自动加载更多
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { last ->
                if (hasMore && !loadingMore && comments.isNotEmpty() && last >= comments.size - 2) {
                    loadingMore = true
                    loadPage(page + 1, true)
                    loadingMore = false
                }
            }
    }

    // ---- 图片预览 morph 飞行（对齐详情页：宫格矩形 → 全屏 fitRect，关闭反向收回） ----
    var morphBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val morphAnim = remember { Animatable(0f) }
    val gridTargetPx = with(density) { 110.dp.roundToPx() }
    val windowW = with(density) { config.screenWidthDp.dp.toPx() }
    val windowH = with(density) { config.screenHeightDp.dp.toPx() }
    var closeHasSource by remember { mutableStateOf(false) }

    fun fitRect(aspect: Float): PreviewRect {
        val pageW = minOf(windowW, windowH * aspect)
        val pageH = pageW / aspect
        return PreviewRect((windowW - pageW) / 2f, (windowH - pageH) / 2f, pageW, pageH)
    }

    fun openPreview(
        images: List<String>,
        origins: List<String>,
        index: Int,
        ownerId: String,
        singlePreview: Boolean = false,
    ) {
        if (images.isEmpty()) return
        val session = PreviewSession(
            images = images,
            origins = origins,
            startIndex = index.coerceIn(0, images.lastIndex),
            host = MorphHost.SUBPOST,
            ownerId = ownerId,
            singlePreview = singlePreview,
        )
        val url = session.images.getOrNull(session.startIndex) ?: return
        val anchor = PreviewMorphController.anchorOfSession(session, session.startIndex)
        freezeStatusBar()
        scope.launch {
            // 起飞前确保飞行位图就绪（最多等 160ms）；拿不到则降级无飞行层
            var bmp = ImageCache.cached(url, ImageCache.namespaceOf(original = false, preview = false), gridTargetPx)
            if (bmp == null && anchor != null) {
                bmp = runCatching {
                    withTimeoutOrNull(160) {
                        ImageCache.load(url, ImageCache.namespaceOf(original = false, preview = false), gridTargetPx, false)
                    }
                }.getOrNull()
            }
            val source = if (bmp != null) anchor else null
            morphBitmap = bmp
            val aspect = bmp?.let { if (it.height > 0) it.width.toFloat() / it.height else 1f } ?: 1f
            PreviewMorphController.beginOpen(session, source, fitRect(aspect))
            previewSession = session
            if (source == null) return@launch
            morphAnim.snapTo(0f)
            PreviewMorphController.progress = 0f
            morphAnim.animateTo(1f, tween(260, easing = LinearOutSlowInEasing)) {
                PreviewMorphController.progress = value
            }
            PreviewMorphController.markVisible()
        }
    }

    fun closePreviewInstant() {
        previewSession = null
        PreviewMorphController.cancel()
    }

    fun closePreview() {
        val session = previewSession ?: return
        val idx = PreviewMorphController.currentIndex
        val owner = PreviewMorphController.currentAnchorOwner
        val localIdx = PreviewMorphController.currentAnchorIndex
        val source = if (owner.isNotEmpty() && localIdx >= 0) {
            PreviewMorphController.anchorOf(session.host, owner, localIdx)
        } else null
        closeHasSource = source != null
        // 关闭飞行图与目标矩形跟随当前页（切页后退出不用首图）
        val curUrl = PreviewMorphController.currentUrl.ifEmpty { session.images.getOrNull(idx).orEmpty() }
        val curBmp = if (curUrl.isNotEmpty()) {
            ImageCache.cached(curUrl, ImageCache.namespaceOf(original = false, preview = false), gridTargetPx)
                ?: ImageCache.cached(curUrl, ImageCache.namespaceOf(original = false, preview = true), 720)
        } else null
        if (curBmp != null) {
            morphBitmap = curBmp
            val aspect = if (curBmp.height > 0) curBmp.width.toFloat() / curBmp.height else 1f
            PreviewMorphController.setTarget(fitRect(aspect))
        }
        PreviewMorphController.beginClose(source)
        PreviewBarGuard.restoreIfLast()
        scope.launch {
            morphAnim.snapTo(1f)
            PreviewMorphController.progress = 1f
            morphAnim.animateTo(0f, tween(220, easing = FastOutLinearInEasing)) {
                PreviewMorphController.progress = value
            }
            previewSession = null
            PreviewMorphController.finishClose()
            delay(320)
            if (previewSession == null) DetailStatusBar.unfreeze()
        }
    }

    val morphPhase = PreviewMorphController.phase
    val morphProgress = PreviewMorphController.progress
    val previewBgAlpha = when (morphPhase) {
        MorphPhase.Opening -> morphProgress
        MorphPhase.Closing -> if (PreviewMorphController.sourceRect == null) {
            morphProgress.coerceIn(0f, 1f).pow(0.7f)
        } else morphProgress
        else -> 1f
    }
    val previewImageAlpha = when (morphPhase) {
        MorphPhase.Opening -> 0f
        MorphPhase.Closing -> if (closeHasSource) 0f else morphProgress
        else -> 1f
    }
    val previewChromeAlpha = when (morphPhase) {
        MorphPhase.Opening, MorphPhase.Closing -> 0f
        else -> 1f
    }

    fun baseReplyTarget(): ReplyTarget = ReplyTarget(
        kind = ReplyKind.COMMENT,
        tid = target.tid.toString(),
        forumName = target.forumName,
        forumId = target.forumId,
        floorPid = target.parentPid,
        floorNum = if (target.parentFloor > 0) target.parentFloor.toString() else "",
    )

    fun openReplyToFloor() {
        replyTarget = baseReplyTarget()
        replyAnchor = replyPillAnchor
        replyShow = true
    }

    fun openReplyToComment(c: CommentItem, anchor: PreviewRect?) {
        replyTarget = baseReplyTarget().copy(
            subPostPid = c.commentId,
            replyUid = c.authorId,
            replyToName = c.author,
        )
        replyAnchor = anchor ?: replyPillAnchor
        replyShow = true
    }

    fun onReplyEntryTap() {
        if (!AuthManager.isLoggedIn) {
            toast("请先登录贴吧账号")
            return
        }
        if (SettingsStore.replyNoticeOff()) {
            openReplyToFloor()
            return
        }
        showNotice = true
    }

    fun toggleCommentLike(c: CommentItem) {
        if (likeBusy) return
        if (!AuthManager.isLoggedIn) {
            toast("请先登录贴吧账号")
            return
        }
        // 合成 id（非纯数字）无法点赞（对齐鸿蒙）
        if (!Regex("^\\d+$").matches(c.commentId)) {
            toast("该回复暂时无法点赞")
            return
        }
        likeBusy = true
        val prev = c.isLiked
        val next = !prev
        val delta = if (next) 1 else -1
        fun update(like: Boolean, d: Int): FloorItem? {
            comments = comments.map {
                if (it.commentId == c.commentId) {
                    it.copy(isLiked = like, likeCount = (it.likeCount + d).coerceAtLeast(0))
                } else it
            }
            val p = parent ?: return null
            val updated = p.copy(
                comments = p.comments.map {
                    if (it.commentId == c.commentId) {
                        it.copy(isLiked = like, likeCount = (it.likeCount + d).coerceAtLeast(0))
                    } else it
                },
            )
            parent = updated
            return updated
        }
        update(next, delta)?.let { SubPostDetailSync.onFloorUpdated?.invoke(it) }
        scope.launch {
            val res = runCatching {
                actionRepo.toggleAgree(target.tid.toString(), c.commentId, next, 2)
            }
            likeBusy = false
            if (res.isFailure) {
                update(prev, -delta)?.let { SubPostDetailSync.onFloorUpdated?.invoke(it) }
                toast(res.exceptionOrNull()?.message ?: "操作失败")
            }
        }
    }

    fun onSent(kind: ReplyKind, newPid: String, content: String, images: List<String>) {
        val me = AuthManager.userName.ifEmpty { "我" }
        val myAvatar = AuthManager.avatar
        val t = replyTarget
        val newComment = CommentItem(
            commentId = newPid.ifEmpty { "local_${System.currentTimeMillis()}" },
            author = me,
            authorAvatar = myAvatar,
            authorId = AuthManager.userId,
            parentPostId = target.parentPid,
            replyToId = t?.subPostPid.orEmpty(),
            content = content,
            images = images,
            imageOrigins = images,
            fragments = buildLocalFragments(content),
            floor = comments.size + 1,
            createTime = "刚刚",
            isAuthor = false,
            level = 0,
            likeCount = 0,
            isLiked = false,
            rawCreateTime = System.currentTimeMillis() / 1000,
        )
        comments = comments + newComment
        total = total + 1
        // 回写父楼层到帖子详情页（返回后立即可见）
        val p = parent
        if (p != null) {
            val updated = p.copy(comments = p.comments + newComment, commentsTotal = p.commentsTotal + 1)
            parent = updated
            SubPostDetailSync.onFloorUpdated?.invoke(updated)
        }
    }

    val mentionCandidates = remember(parent, comments) {
        buildList {
            parent?.let { add(MentionCandidate(it.author, it.authorAvatar)) }
            comments.forEach { add(MentionCandidate(it.author, it.authorAvatar)) }
        }.filter { it.name.isNotEmpty() }.distinctBy { it.name }
    }

    BackHandler(enabled = previewSession != null || showNotice || replyShow) {
        when {
            previewSession != null -> closePreview()
            showNotice -> showNotice = false
            replyShow -> replyShow = false
        }
    }
    BackHandler(enabled = previewSession == null && !showNotice && !replyShow) { onBack() }

    Box(Modifier.fillMaxSize().background(colors.bg)) {
        PageShell(
            progress = progress,
            background = colors.bg,
            topBarContentHeight = 44.dp,
            topBarGap = 8.dp,
            bottomBarHeight = dockHeight,
            bottomBarGap = BottomBarGap,
            frozenStatusTop = statusTop,
            topBar = { p, backdrop, materialHeight ->
                Box(
                    Modifier
                        .immersiveChromeSink(immersiveUi.sink, topSinkPx)
                        .immersiveBlockWhenHidden(immersiveUi.hidden),
                ) {
                    TpTopBar(
                        progress = p,
                        backdrop = backdrop,
                        materialHeight = materialHeight,
                        title = if (target.parentFloor > 0) "楼中楼 · ${target.parentFloor} 楼" else "楼中楼",
                        leadingIcon = TpIcons.Back,
                        onLeading = onBack,
                    )
                }
            },
            bottomBar = { _, bd ->
                Box(
                    modifier = Modifier
                        .immersiveChromeSink(immersiveUi.sink, bottomSinkPx, down = true)
                        .immersiveBlockWhenHidden(immersiveUi.hidden)
                        .fillMaxWidth()
                        .padding(bottom = BottomBarGap + navBottom, start = 16.dp, end = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassCapsule(
                        backdrop = bd,
                        edge = GlassEdge.Highlight,
                        modifier = Modifier.width(dockWidth).height(dockHeight),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val pillShape = RoundedCornerShape(23.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .onGloballyPositioned { coords ->
                                        val r = coords.boundsInWindow()
                                        replyPillAnchor = PreviewRect(r.left, r.top, r.width, r.height)
                                    }
                                    .tpClickable(pillShape) { onReplyEntryTap() },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    "写回复…",
                                    fontSize = fs(15),
                                    color = colors.textTertiary,
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(colors.brand)
                                    .tpClickable(CircleShape) { onReplyEntryTap() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(TpIcons.Send, "回复", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            },
        ) { padding ->
            when {
                loading && comments.isEmpty() && parent == null -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        Text("正在加载楼中楼…", fontSize = fs(14), color = colors.textSecondary)
                    }
                }
                error != null && parent == null -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(error ?: "加载失败", fontSize = fs(14), color = colors.textSecondary)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "点击重试",
                            fontSize = fs(14),
                            color = colors.brand,
                            modifier = Modifier
                                .tpClickable(RoundedCornerShape(10.dp)) {
                                    scope.launch {
                                        loading = true
                                        loadPage(1, false)
                                        loading = false
                                    }
                                }
                                .padding(8.dp),
                        )
                    }
                }
                else -> {
                    val gridItems: LazyStaggeredGridScope.() -> Unit = {
                        if (!split) {
                            parent?.let { p ->
                                item(span = StaggeredGridItemSpan.FullLine, key = "subpost_parent") {
                                    SubPostParentCard(
                                        parent = p,
                                        onImageClick = { idx ->
                                            openPreview(p.images, p.imageOrigins, idx, "sp_parent")
                                        },
                                    )
                                }
                            }
                        }
                        item(span = StaggeredGridItemSpan.FullLine, key = "subpost_header") {
                            Text(
                                "共 $total 条楼中楼回复",
                                fontSize = fs(13),
                                fontWeight = FontWeight.Medium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                        }
                        items(comments, key = { it.commentId }) { c ->
                            SubPostCommentCard(
                                comment = c,
                                onImageClick = { idx ->
                                    openPreview(c.images, c.imageOrigins, idx, "sp_${c.commentId}", singlePreview = true)
                                },
                                onReply = { anchor -> openReplyToComment(c, anchor) },
                                onLike = { toggleCommentLike(c) },
                            )
                        }
                        item(span = StaggeredGridItemSpan.FullLine, key = "subpost_footer") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    loadingMore -> Text("正在加载…", fontSize = fs(13), color = colors.textSecondary)
                                    hasMore -> Text(
                                        "加载更多回复",
                                        fontSize = fs(13),
                                        color = colors.brand,
                                        modifier = Modifier
                                            .tpClickable(RoundedCornerShape(10.dp)) {
                                                if (!loadingMore) {
                                                    scope.launch {
                                                        loadingMore = true
                                                        loadPage(page + 1, true)
                                                        loadingMore = false
                                                    }
                                                }
                                            }
                                            .padding(8.dp),
                                    )
                                    else -> Text(
                                        if (comments.isEmpty()) "还没有楼中楼回复" else "已经到底啦",
                                        fontSize = fs(12),
                                        color = colors.textTertiary,
                                    )
                                }
                            }
                        }
                    }
                    if (split) {
                        // 横屏分栏（对齐鸿蒙 §17.4）：左栏 420 放父楼层，右栏回复列数按形态分档；
                        // 「平板帖子回复单列」生效：回复区单列 + 左栏改 weight(1f)，与右栏 50/50 平分
                        Row(Modifier.fillMaxSize()) {
                            LazyColumn(
                                modifier = if (replySingleActive) {
                                    Modifier.weight(1f).fillMaxHeight()
                                } else {
                                    Modifier.width(420.dp).fillMaxHeight()
                                },
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 8.dp,
                                    top = padding.calculateTopPadding(),
                                    bottom = 20.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                parent?.let { p ->
                                    item(key = "subpost_parent") {
                                        SubPostParentCard(
                                            parent = p,
                                            onImageClick = { idx ->
                                                openPreview(p.images, p.imageOrigins, idx, "sp_parent")
                                            },
                                        )
                                    }
                                }
                            }
                            LazyVerticalStaggeredGrid(
                                columns = StaggeredGridCells.Fixed(cols),
                                state = listState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .immersiveScrollConnection(immersiveUi),
                                contentPadding = PaddingValues(
                                    start = 8.dp,
                                    end = 16.dp,
                                    top = padding.calculateTopPadding(),
                                    bottom = 20.dp,
                                ),
                                verticalItemSpacing = 8.dp,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                content = gridItems,
                            )
                        }
                    } else {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(cols),
                            state = listState,
                            modifier = Modifier.fillMaxSize().immersiveScrollConnection(immersiveUi),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = padding.calculateTopPadding(),
                                bottom = padding.calculateBottomPadding(),
                            ),
                            verticalItemSpacing = 8.dp,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            content = gridItems,
                        )
                    }
                }
            }
        }

        // 回复须知弹窗
        ReplyNoticeOverlay(
            visible = showNotice,
            onDismiss = { showNotice = false },
            onConfirm = { dontShow ->
                showNotice = false
                if (dontShow) SettingsStore.setReplyNoticeOff(true)
                openReplyToFloor()
            },
        )

        // 回复面板（常驻挂载 + show 驱动）
        ReplySheet(
            show = replyShow,
            anchor = replyAnchor,
            panelWidth = panelWidth,
            target = replyTarget,
            candidates = mentionCandidates,
            onDismiss = { replyShow = false },
            onSent = { kind, pid, content, images -> onSent(kind, pid, content, images) },
            onOpenMemeManager = onOpenMemeManager,
        )

        // 图片预览（楼中楼图：host = SUBPOST，带 morph 飞行）
        ImagePreviewLayer(
            visible = previewSession != null,
            session = previewSession,
            bgAlpha = previewBgAlpha,
            imageAlpha = previewImageAlpha,
            chromeAlpha = previewChromeAlpha,
            initialBitmap = morphBitmap,
            galleryEnabled = false,
            onContentReady = {
                if (PreviewMorphController.phase == MorphPhase.Preparing) {
                    PreviewMorphController.markVisible()
                }
            },
            onDismiss = { closePreview() },
        )
        MorphLayer(
            bitmap = morphBitmap,
            cornerRadiusPx = with(density) { 18.dp.toPx() },
        )
    }
}

/** 观察瀑布流最后一个可见项下标（触底加载更多用） */

@Composable
private fun SubPostParentCard(
    parent: FloorItem,
    onImageClick: (Int) -> Unit,
) {
    val colors = TpTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        // 头部结构与楼层卡片一致：头像顶对齐 + 名称/等级/楼主徽章 + 信息行
        Row(verticalAlignment = Alignment.Top) {
            SubAvatar(parent.authorAvatar, parent.author, 36, parent.authorId)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        parent.author.ifEmpty { "贴吧用户" },
                        fontSize = fs(15),
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .tpClickable(RoundedCornerShape(4.dp)) {
                                UserProfileEntry.subPostHandler?.invoke(parent.authorId, parent.author)
                            },
                    )
                    if (parent.level > 0) SubLevelBadge(parent.level)
                    if (parent.isAuthor) SubAuthorBadge()
                }
                val meta = buildString {
                    if (parent.createTime.isNotEmpty()) append(parent.createTime)
                    if (parent.floor > 0) {
                        if (isNotEmpty()) append(" · ")
                        append("第${parent.floor}楼")
                    }
                    if (parent.ipLocation.isNotEmpty()) {
                        if (isNotEmpty()) append(" · ")
                        append("来自${parent.ipLocation}")
                    }
                }
                if (meta.isNotEmpty()) {
                    Text(meta, fontSize = fs(11), color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (hasVisibleText(parent.fragments, parent.contentText) || parent.images.isEmpty()) {
            RichText(
                fragments = parent.fragments,
                fallbackText = parent.contentText.ifEmpty { "（该楼层无文字内容）" },
                fontSize = 16,
                lineHeight = 26,
                textColor = colors.textPrimary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (parent.images.isNotEmpty()) {
            DetailImageGrid(
                images = parent.images,
                cellHeight = 120.dp,
                host = MorphHost.SUBPOST,
                ownerId = "sp_parent",
                onImageClick = onImageClick,
            )
        }
    }
}

@Composable
private fun SubPostCommentCard(
    comment: CommentItem,
    onImageClick: (Int) -> Unit,
    onReply: (PreviewRect?) -> Unit,
    onLike: () -> Unit,
) {
    val colors = TpTheme.colors
    var cardRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    fun replyWithCardAnchor() {
        val r = cardRect
        onReply(if (r != null) PreviewRect(r.left, r.top, r.width, r.height) else null)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { cardRect = it.boundsInWindow() }
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            // 整卡点击 = 回复该条评论（对齐鸿蒙 A2 整卡方案：子组件各自消费点击，不冒泡）
            .tpClickable(RoundedCornerShape(Radius.card)) { replyWithCardAnchor() }
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        // 头部结构与楼层卡片一致：头像顶对齐 + 名称/等级/楼主徽章 + 信息行 + 行尾点赞
        Row(verticalAlignment = Alignment.Top) {
            SubAvatar(comment.authorAvatar, comment.author, 36, comment.authorId)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        comment.author.ifEmpty { "贴吧用户" },
                        fontSize = fs(15),
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .tpClickable(RoundedCornerShape(4.dp)) {
                                UserProfileEntry.subPostHandler?.invoke(comment.authorId, comment.author)
                            },
                    )
                    if (comment.level > 0) SubLevelBadge(comment.level)
                    if (comment.isAuthor) SubAuthorBadge()
                }
                val meta = buildString {
                    if (comment.createTime.isNotEmpty()) append(comment.createTime)
                    if (comment.floor > 0) {
                        if (isNotEmpty()) append(" · ")
                        append("楼${comment.floor}")
                    }
                }
                if (meta.isNotEmpty()) {
                    Text(meta, fontSize = fs(11), color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .tpClickable(RoundedCornerShape(18.dp)) { onLike() }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    TpIcons.Heart,
                    "点赞",
                    tint = if (comment.isLiked) colors.brand else colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    "${comment.likeCount}",
                    fontSize = fs(12),
                    fontWeight = FontWeight.Medium,
                    color = if (comment.isLiked) colors.brand else colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
        if (hasVisibleText(comment.fragments, comment.content) || comment.images.isEmpty()) {
            RichText(
                fragments = comment.fragments,
                fallbackText = comment.content.ifEmpty { "（无文字内容）" },
                fontSize = 16,
                lineHeight = 26,
                textColor = colors.textPrimary,
                modifier = Modifier.fillMaxWidth(),
                onTap = { replyWithCardAnchor() },
            )
        }
        if (comment.images.isNotEmpty()) {
            DetailImageGrid(
                images = comment.images,
                cellHeight = 120.dp,
                host = MorphHost.SUBPOST,
                ownerId = "sp_${comment.commentId}",
                onImageClick = onImageClick,
            )
        }
    }
}

@Composable
private fun SubLevelBadge(level: Int) {
    Text(
        "$level",
        fontSize = fs(10),
        color = Color.White,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(levelColor(level), RoundedCornerShape(Radius.sm))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
private fun SubAuthorBadge() {
    val colors = TpTheme.colors
    Text(
        "楼主",
        fontSize = fs(10),
        color = Color.White,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(colors.brand, RoundedCornerShape(Radius.sm))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
private fun SubAvatar(url: String, name: String, size: Int, authorId: String = "") {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(colors.skeletonBase)
            // F-134 作者入口（M5 B3a）
            .tpClickable(CircleShape) { UserProfileEntry.subPostHandler?.invoke(authorId, name) },
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNotEmpty()) {
            TpAsyncImage(
                url = url,
                contentDescription = name,
                targetWidth = size.dp,
                allowPlaceholder = true,
                modifier = Modifier.fillMaxSize(),
                fallback = { AvatarPlaceholder(size.dp) },
            )
        } else {
            AvatarPlaceholder(size.dp)
        }
    }
}
