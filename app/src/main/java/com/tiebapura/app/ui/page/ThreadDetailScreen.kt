@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.tiebapura.app.ui.page

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.tiebapura.app.ui.component.AvatarPlaceholder
import com.tiebapura.app.ui.component.DetailStatusBar
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.data.model.CommentItem
import com.tiebapura.app.data.model.ContentFragment
import com.tiebapura.app.data.model.FragmentType
import com.tiebapura.app.data.model.FloorItem
import com.tiebapura.app.data.model.LocalMemeItem
import com.tiebapura.app.data.model.PostDetail
import com.tiebapura.app.data.model.PersonalThreadItem
import com.tiebapura.app.data.model.ThreadDetailResult
import com.tiebapura.app.data.net.TiebaSession
import com.tiebapura.app.data.repository.CATEGORY_DEFAULT_ID
import com.tiebapura.app.data.repository.DetailContentMapper
import com.tiebapura.app.data.repository.EmojiCatalog
import com.tiebapura.app.data.repository.UserInfoRepository
import com.tiebapura.app.data.repository.FavCategory
import com.tiebapura.app.data.repository.FavoriteCache
import com.tiebapura.app.data.repository.FavoriteStore
import com.tiebapura.app.data.repository.FavoriteThread
import com.tiebapura.app.data.repository.FloorRepository
import com.tiebapura.app.data.repository.HistoryStore
import com.tiebapura.app.data.repository.LocalMemeStore
import com.tiebapura.app.data.repository.PostActionRepository
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.CollectMemeOverlay
import com.tiebapura.app.ui.component.DetailImageGrid
import com.tiebapura.app.ui.component.DetailGridImage
import com.tiebapura.app.ui.component.DetailSkeleton
import com.tiebapura.app.ui.component.FavoritePickerSheet
import com.tiebapura.app.ui.component.GalleryWall
import com.tiebapura.app.ui.component.ImagePreviewLayer
import com.tiebapura.app.ui.component.ImageSaver
import com.tiebapura.app.ui.component.JumpFloorOverlay
import com.tiebapura.app.ui.component.LinkConfirmOverlay
import com.tiebapura.app.ui.component.MorphHost
import com.tiebapura.app.ui.component.MorphLayer
import com.tiebapura.app.ui.component.MorphPhase
import com.tiebapura.app.ui.component.PreviewMorphController
import com.tiebapura.app.ui.component.PreviewBarGuard
import com.tiebapura.app.ui.component.PreviewRect
import com.tiebapura.app.ui.component.PreviewSession
import com.tiebapura.app.ui.component.PreviewStreamContext
import com.tiebapura.app.ui.component.ReplyNoticeOverlay
import com.tiebapura.app.ui.component.ReplySheet
import com.tiebapura.app.ui.component.ReplyKind
import com.tiebapura.app.ui.component.ReplyTarget
import com.tiebapura.app.ui.component.MentionCandidate
import com.tiebapura.app.ui.component.RichText
import com.tiebapura.app.ui.component.TpAsyncImage
import com.tiebapura.app.ui.theme.BottomBarGap
import com.tiebapura.app.ui.theme.BottomShade
import com.tiebapura.app.ui.theme.GlassCapsule
import com.tiebapura.app.ui.theme.GlassEdge
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.ReplyLayoutSwitch
import com.tiebapura.app.ui.theme.SolidSurface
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
import com.tiebapura.app.ui.theme.tpCombinedClickable
import com.tiebapura.app.ui.util.ShareUtil
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlin.math.pow
import java.util.Calendar

private class DetailUiState {
    var detail by mutableStateOf<PostDetail?>(null)
    var floors by mutableStateOf<List<FloorItem>>(emptyList())
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var currentPage by mutableStateOf(1)
    var hasMore by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var loadMoreFailed by mutableStateOf(false)
    var loadingHintVisible by mutableStateOf(false)
    var sortType by mutableStateOf(0)
    var seeLz by mutableStateOf(false)
    var showSkeleton by mutableStateOf(false)
    var skeletonShownAt by mutableLongStateOf(0L)
    var generation by mutableStateOf(0)
    var highlightFloorId by mutableStateOf("")
}

/**
 * 帖子详情页（M4 批 2：单列 / 竖屏多列 / 横屏分栏 + 状态机 + 分页 + 骨架 + 沉浸 + 分享）。
 *
 * 批 2 边界：正文纯文本、基础宫格展示；富文本/复制/链接/楼中楼预览/点赞收藏写操作/预览/回复面板
 * 分别留待批 3~5；底栏点赞/收藏/回复先 toast 占位。
 */
@Composable
fun ThreadDetailScreen(
    target: ThreadOpenTarget,
    onBack: () -> Unit,
    onOpenForum: (forumName: String, forumId: String) -> Unit = { _, _ -> },
    onOpenSubPostDetail: (SubPostDetailTarget) -> Unit = {},
    /** F-134 作者入口：点主楼 / 楼层 / 楼中楼评论作者头像或昵称进用户主页（M5 B3a） */
    onOpenUserProfile: (userId: String, userName: String) -> Unit = { _, _ -> },
    /** B8 表情管理入口：ReplySheet 表情面板齿轮 → 顶层路由 */
    onOpenMemeManager: () -> Unit = {},
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val form = rememberFormFactor()
    val scope = rememberCoroutineScope()

    DisposableEffect(onOpenUserProfile) {
        UserProfileEntry.detailHandler = { uid, name -> onOpenUserProfile(uid, name) }
        onDispose { UserProfileEntry.detailHandler = null }
    }
    val repo = ThreadDetailRepository.shared
    val floorRepo = remember { FloorRepository() }
    val actionRepo = remember { PostActionRepository() }

    val ui = remember(target.tid) { DetailUiState() }

    // 楼中楼详情回复成功 → 回写父楼层（返回本页立即看到新评论）
    DisposableEffect(Unit) {
        val prev = SubPostDetailSync.onFloorUpdated
        SubPostDetailSync.onFloorUpdated = { updated ->
            ui.floors = ui.floors.map { if (it.floorId == updated.floorId) updated else it }
        }
        onDispose { SubPostDetailSync.onFloorUpdated = prev }
    }
    val stableStatusTopPx = WindowInsets.statusBarsIgnoringVisibility.getTop(density)
    LaunchedEffect(stableStatusTopPx) {
        DetailStatusBar.recordStable(stableStatusTopPx, with(density) { 1.dp.roundToPx() })
    }
    val liveStatusTopPx = WindowInsets.statusBars.getTop(density)
    // 预览/图墙一镜到底期间吃冻结值（系统栏 inset 回归动画不会传导成顶栏位移）
    val statusTop = with(density) { (DetailStatusBar.frozenTopPx ?: liveStatusTopPx).toDp() }
    val view = LocalView.current
    fun freezeStatusBar() {
        // 幂等：已冻结时不再用当前显隐覆盖 visible（从图片墙进预览时状态栏已隐藏，
        // 若覆盖成 false，restoreNow 只恢复导航栏 → 状态栏永久隐藏）
        if (DetailStatusBar.frozen) return
        DetailStatusBar.visible =
            ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.statusBars()) ?: true
        DetailStatusBar.freeze()
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val dockWidth = form.threadDetailDockWidth().dp
    val dockHeight = form.threadDetailDockHeight().dp
    ReplyLayoutSwitch.rev // 订阅：个性化页切换「平板帖子回复单列」后已挂载详情即时重组
    val tabletReplySingle = SettingsStore.tabletReplySingleColumn()
    val replyColumns = form.threadDetailReplyColumns(tabletReplySingle)
    val isSplit = form.isSplitMode()
    // 分栏切换过渡（对齐鸿蒙 §17.4：100ms 淡出 → 切结构 → 160ms 淡入）。
    // 结构由 renderedSplit 决定（过渡期内外层逻辑与已渲染结构保持一致，避免滚动/进度读到未挂载的 state）。
    var renderedSplit by remember { mutableStateOf(isSplit) }
    var splitFadeTarget by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(isSplit) {
        if (renderedSplit != isSplit) {
            splitFadeTarget = 0f
            delay(100)
            renderedSplit = isSplit
            splitFadeTarget = 1f
        }
    }
    val splitAlpha by animateFloatAsState(
        targetValue = splitFadeTarget,
        animationSpec = tween(if (splitFadeTarget > 0f) 160 else 100),
        label = "splitSwitchAlpha",
    )
    val splitMainWidth = form.threadDetailSplitMainWidth(tabletReplySingle).dp
    val gridCellHeight = form.threadDetailGridCellHeight().dp
    val forumIdLong = target.forumId.toLongOrNull() ?: 0L

    val restored = ThreadDetailSession.tid == target.tid && ThreadDetailSession.detail != null
    val singleListState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (restored) ThreadDetailSession.singleIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) ThreadDetailSession.singleOffset else 0,
    )
    val portraitGridState = rememberLazyStaggeredGridState(
        initialFirstVisibleItemIndex = if (restored) ThreadDetailSession.portraitIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) ThreadDetailSession.portraitOffset else 0,
    )
    val leftListState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (restored) ThreadDetailSession.leftIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) ThreadDetailSession.leftOffset else 0,
    )
    val rightGridState = rememberLazyStaggeredGridState(
        initialFirstVisibleItemIndex = if (restored) ThreadDetailSession.rightIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) ThreadDetailSession.rightOffset else 0,
    )
    val rightListState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (restored) ThreadDetailSession.rightIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) ThreadDetailSession.rightOffset else 0,
    )

    val skeletonAlpha = remember { Animatable(0f) }
    val contentAlpha = remember { Animatable(0f) }
    val contentRise = remember { Animatable(14f) }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    var collected by remember(target.tid) { mutableStateOf(false) }
    var likeBusy by remember { mutableStateOf(false) }
    var linkUrl by remember { mutableStateOf("") }
    var showLinkDialog by remember { mutableStateOf(false) }
    var collectMemeFrag by remember { mutableStateOf<ContentFragment?>(null) }
    var showCollectMeme by remember { mutableStateOf(false) }
    var showReplyNotice by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showFavoritePicker by remember { mutableStateOf(false) }
    var locatedTarget by remember(target) { mutableStateOf(false) }
    val subLikesFetched = remember(target.tid) { mutableSetOf<String>() }

    // ---- 批 4：预览 / 图墙 / 一镜到底 ----
    var previewSession by remember { mutableStateOf<PreviewSession?>(null) }
    var showGallery by remember { mutableStateOf(false) }
    var galleryUnderlay by remember { mutableStateOf(false) }
    var galleryOrigin by remember { mutableStateOf<PreviewRect?>(null) }

    // ---- 批 5：回复面板 ----
    var replyShow by remember { mutableStateOf(false) }
    var replyReloadTick by remember { mutableStateOf(0) }
    var replyTarget by remember { mutableStateOf<ReplyTarget?>(null) }
    var replyAnchor by remember { mutableStateOf<PreviewRect?>(null) }
    var replyPillAnchor by remember { mutableStateOf<PreviewRect?>(null) }

    fun openReply(t: ReplyTarget, anchor: PreviewRect?) {
        replyTarget = t
        replyAnchor = anchor
        replyShow = true
    }

    val replyPanelWidth = if (form.isWideFormDevice) dockWidth else {
        maxOf(240f, LocalConfiguration.current.screenWidthDp - 48f).dp
    }
    val mentionCandidates = remember(ui.detail, ui.floors) {
        buildList {
            ui.detail?.let { add(MentionCandidate(it.author, it.authorAvatar)) }
            ui.floors.forEach { add(MentionCandidate(it.author, it.authorAvatar)) }
        }.filter { it.name.isNotEmpty() }.distinctBy { it.name }
    }
    var morphBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val morphAnim = remember { Animatable(0f) }
    val gridTargetPx = with(density) { 110.dp.roundToPx() }
    val config = LocalConfiguration.current
    val windowW = with(density) { config.screenWidthDp.dp.toPx() }
    val windowH = with(density) { config.screenHeightDp.dp.toPx() }
    val allImages = remember(ui.detail, ui.floors) {
        buildList {
            ui.detail?.images?.let { addAll(it) }
            ui.floors.forEach { addAll(it.images) }
        }
    }
    val allOrigins = remember(ui.detail, ui.floors) {
        buildList {
            ui.detail?.imageOrigins?.let { addAll(it) }
            ui.floors.forEach { addAll(it.imageOrigins) }
        }
    }
    // 跨楼层预览映射：全局下标 → (来源 ownerId, 局部下标)；主楼 "main" + 各楼层 floorId（与 allImages 同序）
    val previewOwners = remember(ui.detail, ui.floors) {
        buildList {
            ui.detail?.images?.indices?.forEach { add("main") }
            ui.floors.forEach { f -> f.images.indices.forEach { add(f.floorId) } }
        }
    }
    val previewLocalIndices = remember(ui.detail, ui.floors) {
        buildList {
            ui.detail?.images?.indices?.forEach { add(it) }
            ui.floors.forEach { f -> f.images.indices.forEach { add(it) } }
        }
    }

    fun fitRect(aspect: Float): PreviewRect {
        val pageW = minOf(windowW, windowH * aspect)
        val pageH = pageW / aspect
        return PreviewRect((windowW - pageW) / 2f, (windowH - pageH) / 2f, pageW, pageH)
    }

    var closeHasSource by remember { mutableStateOf(false) }

    fun openPreview(session: PreviewSession) {
        val url = session.images.getOrNull(session.startIndex) ?: return
        val anchor = PreviewMorphController.anchorOfSession(session, session.startIndex)
        freezeStatusBar()
        scope.launch {
            // 起飞前确保飞行位图就绪（最多等 160ms，对齐 Inkvol Preparing 超时）；拿不到则降级无飞行层
            var bmp = ImageCache.cached(url, ImageCache.namespaceOf(original = false, preview = false), gridTargetPx)
            if (bmp == null && anchor != null) {
                bmp = runCatching {
                    withTimeoutOrNull(160) {
                        ImageCache.load(url, ImageCache.namespaceOf(original = false, preview = false), gridTargetPx, false)
                    }
                }.getOrNull()
            }
            // 位图拿不到就不做飞行层（避免黑块飞行），直接走预览内容淡入路径
            val source = if (bmp != null) anchor else null
            morphBitmap = bmp
            val aspect = bmp?.let { if (it.height > 0) it.width.toFloat() / it.height else 1f } ?: 1f
            PreviewMorphController.beginOpen(session, source, fitRect(aspect))
            previewSession = session
            if (source == null) {
                // 无源锚点：保持 Preparing，等预览内容就绪回调再 markVisible（避免黑屏/闪一下）
                return@launch
            }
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
        // 当前页信息由预览层实时回报（支持跨楼层/流式追加页的锚点映射）
        val owner = PreviewMorphController.currentAnchorOwner
        val localIdx = PreviewMorphController.currentAnchorIndex
        val anchor = if (owner.isNotEmpty() && localIdx >= 0) {
            PreviewMorphController.anchorOf(session.host, owner, localIdx)
        } else null
        // 关闭飞行图与目标矩形跟随「当前页」：切页后退出不再用首图位图/首图比例
        val curUrl = PreviewMorphController.currentUrl.ifEmpty { session.images.getOrNull(idx).orEmpty() }
        val gNs = ImageCache.namespaceOf(original = false, preview = false)
        val pvNs = ImageCache.namespaceOf(original = false, preview = true)
        val oNs = ImageCache.namespaceOf(original = true, preview = false)
        // 全档位查找链（对齐 FeedImagePreviewHost）：任一已缓存档位都可做飞行图
        fun cachedAny(u: String, ns: String): Bitmap? = if (u.isEmpty()) null else
            ImageCache.cached(u, ns, gridTargetPx)
                ?: ImageCache.cached(u, ns, 0)
                ?: ImageCache.cached(u, ns, 240)
                ?: ImageCache.cached(u, ns, 360)
                ?: ImageCache.cached(u, ns, 480)
                ?: ImageCache.cached(u, ns, 580)
                ?: ImageCache.cached(u, ns, 720)
                ?: ImageCache.cached(u, ns, 960)
        val curBmp = cachedAny(curUrl, gNs) ?: cachedAny(curUrl, pvNs) ?: cachedAny(curUrl, oNs)
        if (curBmp != null) {
            morphBitmap = curBmp
            val aspect = if (curBmp.height > 0) curBmp.width.toFloat() / curBmp.height else 1f
            PreviewMorphController.setTarget(fitRect(aspect))
        }
        // 目标格子预热：飞行收尾前把 360 档拉进缓存，交接帧不露格子底色黑块（fire-and-forget）
        if (curUrl.isNotEmpty()) {
            scope.launch { runCatching { ImageCache.load(curUrl, gNs, gridTargetPx, false) } }
        }
        // 无源或取不到飞行位图时走无锚点降级（淡出），避免用过期位图/黑块飞行（对齐 FeedImagePreviewHost）
        val effectiveSource = if (anchor != null && curBmp != null) anchor else null
        closeHasSource = effectiveSource != null
        PreviewMorphController.beginClose(effectiveSource)
        // 关闭一开始就恢复系统栏（对齐 Inkvol）：inset 回归动画落在 Closing 期间，由冻结让位吸收
        PreviewBarGuard.restoreIfLast()
        scope.launch {
            morphAnim.snapTo(1f)
            PreviewMorphController.progress = 1f
            morphAnim.animateTo(0f, tween(220, easing = FastOutLinearInEasing)) {
                PreviewMorphController.progress = value
            }
            previewSession = null
            PreviewMorphController.finishClose()
            // 等 inset 回归动画落定后再解冻（预览退出是黑底全程覆盖，恢复在起始帧不可见）
            delay(320)
            if (previewSession == null && !showGallery) DetailStatusBar.unfreeze()
        }
    }

    // 预览三通道透明度：morph 期间只让飞行层承担图像，预览图片/顶栏不叠加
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
        // 飞行层在场期间预览图片一律不画（飞行层与预览同源同矩形，交接帧无差异）
        MorphPhase.Opening -> 0f
        MorphPhase.Closing -> if (closeHasSource) 0f else morphProgress
        else -> 1f
    }
    val previewChromeAlpha = when (morphPhase) {
        MorphPhase.Opening, MorphPhase.Closing -> 0f
        else -> 1f
    }

    val openMainPreview: (Int) -> Unit = { idx ->
        ui.detail?.let { d ->
            if (allImages.isNotEmpty()) {
                val streamCtx = if (ui.hasMore) {
                    PreviewStreamContext(
                        tid = target.tid,
                        sortType = ui.sortType,
                        seeLz = ui.seeLz,
                        forumId = forumIdLong,
                        loadedPage = ui.currentPage,
                        totalPage = maxOf(ui.currentPage + 1, ui.detail?.totalPage ?: 0),
                    )
                } else null
                openPreview(
                    PreviewSession(
                        images = allImages,
                        origins = allOrigins,
                        startIndex = idx.coerceIn(0, allImages.lastIndex),
                        host = MorphHost.DETAIL,
                        ownerId = "main",
                        title = d.title,
                        anchorOwners = previewOwners,
                        anchorIndices = previewLocalIndices,
                        stream = streamCtx,
                    ),
                )
            }
        }
    }
    val openFloorPreview: (FloorItem, Int) -> Unit = { floor, idx ->
        // 跨楼层互通：预览列表 = 主楼 + 已加载楼层的全部图片，起始下标 = 点击图全局位置
        val base = ui.detail?.images?.size ?: 0
        var global = base
        for (f in ui.floors) {
            if (f.floorId == floor.floorId) break
            global += f.images.size
        }
        global += idx
        if (allImages.isNotEmpty()) {
            val streamCtx = if (ui.hasMore) {
                PreviewStreamContext(
                    tid = target.tid,
                    sortType = ui.sortType,
                    seeLz = ui.seeLz,
                    forumId = forumIdLong,
                    loadedPage = ui.currentPage,
                    totalPage = maxOf(ui.currentPage + 1, ui.detail?.totalPage ?: 0),
                )
            } else null
            openPreview(
                PreviewSession(
                    images = allImages,
                    origins = allOrigins,
                    startIndex = global.coerceIn(0, allImages.lastIndex),
                    host = MorphHost.DETAIL,
                    ownerId = floor.floorId,
                    anchorOwners = previewOwners,
                    anchorIndices = previewLocalIndices,
                    stream = streamCtx,
                ),
            )
        }
    }
    val openCommentPreview: (CommentItem, Int) -> Unit = { c, idx ->
        // 楼中楼图单张预览（对齐鸿蒙 singlePreview：不可左右滑）
        openPreview(
            PreviewSession(
                images = c.images,
                origins = c.imageOrigins,
                startIndex = idx.coerceIn(0, (c.images.size - 1).coerceAtLeast(0)),
                host = MorphHost.SUBPOST,
                ownerId = c.commentId,
                singlePreview = true,
            ),
        )
    }

    // 弹窗打开时系统返回键优先关弹窗，不直接退详情（后注册的 BackHandler 优先级更高）
    val overlayOpen = previewSession != null || showGallery ||
        showLinkDialog || showCollectMeme || showReplyNotice || showJumpDialog || showFavoritePicker
    BackHandler(enabled = overlayOpen) {
        when {
            previewSession != null -> closePreview()
            showGallery -> showGallery = false
            showFavoritePicker -> showFavoritePicker = false
            showJumpDialog -> showJumpDialog = false
            showReplyNotice -> showReplyNotice = false
            showCollectMeme -> showCollectMeme = false
            showLinkDialog -> showLinkDialog = false
        }
    }

    fun refreshCollected() {
        val uid = AuthManager.userId
        val tidStr = target.tid.toString()
        collected = uid.isNotEmpty() &&
            FavoriteCache.loadThreads(uid).orEmpty().any { it.tid == tidStr }
    }

    fun copyToClipboard(label: String, text: String) {
        if (text.isEmpty()) {
            toast("没有可复制的内容")
            return
        }
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
        }.onSuccess { toast("复制成功") }.onFailure { toast("复制失败") }
    }

    fun openExternalLink(url: String) {
        showLinkDialog = false
        val ok = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.isSuccess
        if (!ok) {
            copyToClipboard("链接", url)
            toast("无法打开链接，已复制")
        }
    }

    fun onLinkClick(url: String) {
        linkUrl = url
        showLinkDialog = true
    }

    fun onMemeLongPress(frag: ContentFragment) {
        collectMemeFrag = frag
        showCollectMeme = true
    }

    fun confirmCollectMeme() {
        showCollectMeme = false
        val frag = collectMemeFrag ?: return
        val origin = frag.memeOriginUrl?.ifEmpty { frag.imageUrl } ?: frag.imageUrl
        if (origin.isEmpty()) {
            toast("收藏失败，请重试")
            return
        }
        runCatching {
            LocalMemeStore.add(
                LocalMemeItem(
                    url = origin,
                    thumb = frag.imageUrl.ifEmpty { origin },
                    width = frag.memeWidth ?: 0,
                    height = frag.memeHeight ?: 0,
                    addedAt = System.currentTimeMillis(),
                ),
            )
        }.onSuccess { toast("已收藏到本地") }.onFailure { toast("收藏失败，请重试") }
    }

    fun toggleMainLike() {
        if (likeBusy) return
        val d = ui.detail ?: return
        if (!AuthManager.isLoggedIn) {
            toast("请先登录贴吧账号")
            return
        }
        likeBusy = true
        val prev = d.isLiked
        val next = !prev
        val delta = if (next) 1 else -1
        ui.detail = d.copy(isLiked = next, likeCount = (d.likeCount + delta).coerceAtLeast(0))
        scope.launch {
            val res = runCatching { actionRepo.toggleAgree(target.tid.toString(), "0", next, 3) }
            if (res.isFailure) {
                val cur = ui.detail
                if (cur != null) {
                    ui.detail = cur.copy(isLiked = prev, likeCount = (cur.likeCount - delta).coerceAtLeast(0))
                }
                toast(res.exceptionOrNull()?.message ?: "点赞失败，已恢复原状态")
            }
            likeBusy = false
        }
    }

    fun toggleFloorLike(floor: FloorItem) {
        if (likeBusy) return
        if (!AuthManager.isLoggedIn) {
            toast("请先登录贴吧账号")
            return
        }
        likeBusy = true
        val prev = floor.isLiked
        val next = !prev
        val delta = if (next) 1 else -1
        fun update(like: Boolean, d: Int) {
            ui.floors = ui.floors.map {
                if (it.floorId == floor.floorId) it.copy(isLiked = like, likeCount = (it.likeCount + d).coerceAtLeast(0)) else it
            }
        }
        update(next, delta)
        scope.launch {
            val res = runCatching { actionRepo.toggleAgree(target.tid.toString(), floor.floorId, next, 1) }
            if (res.isFailure) {
                update(prev, -delta)
                toast(res.exceptionOrNull()?.message ?: "操作失败")
            }
            likeBusy = false
        }
    }

    fun toggleCommentLike(parentFloorId: String, comment: CommentItem) {
        if (likeBusy) return
        if (!AuthManager.isLoggedIn) {
            toast("请先登录贴吧账号")
            return
        }
        if (!Regex("^\\d+$").matches(comment.commentId)) {
            toast("该回复暂时无法点赞")
            return
        }
        likeBusy = true
        val prev = comment.isLiked
        val next = !prev
        val delta = if (next) 1 else -1
        fun update(like: Boolean, d: Int) {
            ui.floors = ui.floors.map { floor ->
                if (floor.floorId != parentFloorId) floor else floor.copy(
                    comments = floor.comments.map { c ->
                        if (c.commentId == comment.commentId) c.copy(isLiked = like, likeCount = (c.likeCount + d).coerceAtLeast(0)) else c
                    },
                )
            }
        }
        update(next, delta)
        scope.launch {
            val res = runCatching { actionRepo.toggleAgree(target.tid.toString(), comment.commentId, next, 2) }
            if (res.isFailure) {
                update(prev, -delta)
                toast(res.exceptionOrNull()?.message ?: "操作失败")
            }
            likeBusy = false
        }
    }

    fun toggleCollect() {
        val d = ui.detail ?: return
        if (!AuthManager.isLoggedIn) {
            toast("请先登录后再收藏")
            return
        }
        val uid = AuthManager.userId
        if (uid.isEmpty()) {
            toast("请先登录后再收藏")
            return
        }
        val tidStr = target.tid.toString()
        val was = collected
        val next = !was
        val cached = FavoriteCache.loadThreads(uid).orEmpty()
        collected = next
        val newList = if (next) {
            val item = FavoriteThread(
                tid = tidStr,
                pid = d.postId,
                title = d.title,
                abstractText = d.contentText,
                forumName = d.forumName,
                author = d.author,
                authorId = d.authorId,
                replyNum = d.replyNum,
                createTime = d.createTime,
                accountId = uid,
            )
            listOf(item) + cached.filter { it.tid != tidStr }
        } else {
            cached.filter { it.tid != tidStr }
        }
        FavoriteCache.saveThreads(uid, newList)
        if (next) FavoriteStore.recordCollectTime(uid, tidStr) else FavoriteStore.removeCollectTime(uid, tidStr)
        FavoriteRefresh.notifyChanged()
        scope.launch {
            val res = runCatching {
                val tbs = TiebaSession.fetchTbs()
                if (next) {
                    actionRepo.addThreadCollection(tidStr, d.forumId, uid, tbs, d.postId, d.forumName)
                } else {
                    actionRepo.removeThreadCollection(tidStr, d.forumId, uid, tbs, d.forumName)
                }
            }
            if (res.isFailure) {
                collected = was
                FavoriteCache.saveThreads(uid, cached)
                if (next) FavoriteStore.removeCollectTime(uid, tidStr) else FavoriteStore.recordCollectTime(uid, tidStr)
                FavoriteRefresh.notifyChanged()
                toast(res.exceptionOrNull()?.message ?: "收藏同步失败")
            } else {
                toast(if (next) "已收藏" else "已取消收藏")
            }
        }
    }

    fun applyFavoritePicker(checked: List<String>, categories: List<FavCategory>) {
        showFavoritePicker = false
        val d = ui.detail ?: return
        val uid = AuthManager.userId
        if (uid.isEmpty()) {
            toast("请先登录后再收藏归类")
            return
        }
        val tidStr = target.tid.toString()
        val targets = checked.filter { it != CATEGORY_DEFAULT_ID }
        val was = collected
        scope.launch {
            if (!was) {
                collected = true
                val cached = FavoriteCache.loadThreads(uid).orEmpty()
                val item = FavoriteThread(
                    tid = tidStr,
                    pid = d.postId,
                    title = d.title,
                    abstractText = d.contentText,
                    forumName = d.forumName,
                    author = d.author,
                    authorId = d.authorId,
                    replyNum = d.replyNum,
                    createTime = d.createTime,
                    accountId = uid,
                )
                FavoriteCache.saveThreads(uid, listOf(item) + cached.filter { it.tid != tidStr })
                FavoriteStore.recordCollectTime(uid, tidStr)
                FavoriteRefresh.notifyChanged()
                val cloud = runCatching {
                    val tbs = TiebaSession.fetchTbs()
                    actionRepo.addThreadCollection(tidStr, d.forumId, uid, tbs, d.postId, d.forumName)
                }
                if (cloud.isFailure) {
                    toast("已记录收藏，云端同步失败：${cloud.exceptionOrNull()?.message ?: "未知错误"}")
                }
            }
            runCatching { FavoriteStore.setThreadCategories(uid, tidStr, d.forumName, targets) }
            FavoriteRefresh.notifyChanged()
            val label = if (targets.isEmpty()) {
                "未分类"
            } else {
                targets.joinToString("、") { id -> categories.firstOrNull { it.id == id }?.name ?: "" }.ifEmpty { "未分类" }
            }
            toast(if (was) "已归类到「$label」" else "已收藏并归类到「$label」")
        }
    }

    val replyForumName = ui.detail?.forumName?.ifEmpty { target.forumName } ?: target.forumName
    val replyForumId = ui.detail?.forumId?.ifEmpty { target.forumId } ?: target.forumId
    val openFloorReply: (FloorItem, PreviewRect?) -> Unit = { floor, anchor ->
        openReply(
            ReplyTarget(
                kind = ReplyKind.COMMENT,
                tid = target.tid.toString(),
                forumName = replyForumName,
                forumId = replyForumId,
                floorPid = floor.floorId,
                floorNum = floor.floor.toString(),
            ),
            anchor,
        )
    }
    val openCommentReply: (FloorItem, CommentItem, PreviewRect?) -> Unit = { floor, c, anchor ->
        openReply(
            ReplyTarget(
                kind = ReplyKind.COMMENT,
                tid = target.tid.toString(),
                forumName = replyForumName,
                forumId = replyForumId,
                floorPid = floor.floorId,
                subPostPid = c.commentId,
                replyUid = c.authorId,
                replyToName = c.author,
            ),
            anchor,
        )
    }

    fun mainReplyTarget() = ReplyTarget(
        kind = ReplyKind.POST,
        tid = target.tid.toString(),
        forumName = ui.detail?.forumName?.ifEmpty { target.forumName } ?: target.forumName,
        forumId = ui.detail?.forumId?.ifEmpty { target.forumId } ?: target.forumId,
    )

    fun onReplyEntryTap() {
        if (!AuthManager.isLoggedIn) {
            toast("请先登录贴吧账号")
            return
        }
        if (SettingsStore.replyNoticeOff()) {
            openReply(mainReplyTarget(), replyPillAnchor)
            return
        }
        showReplyNotice = true
    }

    // 自愈当前账号资料（老登录态可能只有 Cookie，没有 uid/昵称/头像）：回复本地热刷新需要头像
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

    fun onReplySent(kind: ReplyKind, newPid: String, content: String, images: List<String>) {
        val me = AuthManager.userName.ifEmpty { "我" }
        val myAvatar = AuthManager.avatar
        val frags = buildLocalFragments(content)
        val t = replyTarget
        if (kind == ReplyKind.POST) {
            val lastFloor = ui.floors.lastOrNull()?.floor ?: 0
            ui.floors = ui.floors + FloorItem(
                floorId = newPid.ifEmpty { "local_${System.currentTimeMillis()}" },
                floor = lastFloor + 1,
                author = me,
                authorAvatar = myAvatar,
                authorId = AuthManager.userId,
                contentText = content,
                images = images,
                imageOrigins = images,
                fragments = frags,
                createTime = "刚刚",
                isAuthor = false,
                comments = emptyList(),
                likeCount = 0,
                isLiked = false,
                commentsTotal = 0,
                commentsHasMore = false,
                level = 0,
                ipLocation = "",
                rawCreateTime = System.currentTimeMillis() / 1000,
            )
            ui.detail = ui.detail?.let { it.copy(replyNum = it.replyNum + 1) }
        } else {
            val pid = t?.floorPid ?: return
            var matched = false
            ui.floors = ui.floors.map { f ->
                if (f.floorId != pid) f else {
                    matched = true
                    val newComment = CommentItem(
                        commentId = newPid.ifEmpty { "local_${System.currentTimeMillis()}" },
                        author = me,
                        authorAvatar = myAvatar,
                        authorId = AuthManager.userId,
                        parentPostId = f.floorId,
                        replyToId = t.subPostPid,
                        content = content,
                        images = images,
                        imageOrigins = images,
                        fragments = frags,
                        floor = f.comments.size + 1,
                        createTime = "刚刚",
                        isAuthor = false,
                        level = 0,
                        likeCount = 0,
                        isLiked = false,
                        rawCreateTime = System.currentTimeMillis() / 1000,
                    )
                    f.copy(comments = f.comments + newComment, commentsTotal = f.commentsTotal + 1)
                }
            }
            // 目标楼层不在当前已加载列表（分页外）→ 兜底整帖刷新（对齐鸿蒙）
            if (!matched) {
                replyReloadTick++
            }
        }
    }

    suspend fun scrollActiveToFloor(idx: Int) {
        if (renderedSplit) {
            val targetIdx = idx + 1
            if (replyColumns > 1) rightGridState.scrollToItem(targetIdx) else rightListState.scrollToItem(targetIdx)
        } else {
            val targetIdx = idx + 2
            if (replyColumns > 1) portraitGridState.scrollToItem(targetIdx) else singleListState.scrollToItem(targetIdx)
        }
    }

    fun highlightFloor(floorId: String) {
        ui.highlightFloorId = floorId
        scope.launch {
            delay(2600)
            if (ui.highlightFloorId == floorId) ui.highlightFloorId = ""
        }
    }

    fun locateFloor(query: String) {
        if (query.isEmpty()) {
            toast("请输入楼层号或 pid")
            return
        }
        val floorNum = query.toIntOrNull()
        val idx = ui.floors.indexOfFirst { it.floorId == query || (floorNum != null && it.floor == floorNum) }
        if (idx < 0) {
            toast("未能在本帖定位到该楼层，可能已被删除")
            return
        }
        showJumpDialog = false
        scope.launch {
            delay(350)
            var ok = false
            for (i in 0 until 20) {
                if (i > 0) delay(220)
                if (runCatching { scrollActiveToFloor(idx) }.isSuccess) {
                    ok = true
                    break
                }
            }
            if (ok) highlightFloor(ui.floors[idx].floorId) else toast("未能在本帖定位到该楼层，可能已被删除")
        }
    }

    fun saveSession() {
        ThreadDetailSession.save(
            newTid = target.tid,
            newDetail = ui.detail,
            newFloors = ui.floors,
            newPage = ui.currentPage,
            newHasMore = ui.hasMore,
            newSort = ui.sortType,
            newSeeLz = ui.seeLz,
            sIndex = singleListState.firstVisibleItemIndex,
            sOffset = singleListState.firstVisibleItemScrollOffset,
            pIndex = portraitGridState.firstVisibleItemIndex,
            pOffset = portraitGridState.firstVisibleItemScrollOffset,
            lIndex = leftListState.firstVisibleItemIndex,
            lOffset = leftListState.firstVisibleItemScrollOffset,
            rIndex = if (renderedSplit && replyColumns > 1) rightGridState.firstVisibleItemIndex else rightListState.firstVisibleItemIndex,
            rOffset = if (renderedSplit && replyColumns > 1) rightGridState.firstVisibleItemScrollOffset else rightListState.firstVisibleItemScrollOffset,
        )
    }

    fun applyResult(res: ThreadDetailResult) {
        ui.detail = res.detail
        ui.floors = res.floors
        ui.currentPage = res.detail.page.coerceAtLeast(1)
        ui.hasMore = if (res.detail.totalPage > 0) res.detail.page < res.detail.totalPage else res.floors.isNotEmpty()
        // 浏览历史埋点（M5 B2，对齐鸿蒙 ThreadDetail.recordThreadHistory）：
        // 首屏成功（含内存/磁盘缓存直出）记录一次；账号 ID / 浏览时间 / 同帖去重置顶 / 上限 50 由 HistoryStore 处理
        val d = res.detail
        runCatching {
            HistoryStore.record(
                PersonalThreadItem(
                    id = target.tid.toString(),
                    tid = target.tid.toString(),
                    title = d.title,
                    forumName = d.forumName.ifEmpty { target.forumName },
                    forumId = d.forumId.ifEmpty { target.forumId },
                    forumAvatar = d.forumAvatar,
                    author = d.author,
                    authorId = d.authorId,
                    abstract = d.contentText,
                    replyNum = d.replyNum,
                    createTime = d.createTime,
                ),
            )
        }
    }

    suspend fun revealWithSkeletonIfNeeded() {
        if (ui.showSkeleton) {
            val elapsed = SystemClock.uptimeMillis() - ui.skeletonShownAt
            val hold = (180L - elapsed).coerceAtLeast(0L)
            if (hold > 0) delay(hold)
            // 骨架淡出与内容淡入并行（原为串行 180ms + 240ms，数据到达后多等近半秒）
            coroutineScope {
                launch {
                    skeletonAlpha.animateTo(0f, tween(180, easing = FastOutLinearInEasing))
                    ui.showSkeleton = false
                }
                launch {
                    contentAlpha.animateTo(1f, tween(240, easing = LinearOutSlowInEasing))
                    contentRise.animateTo(0f, tween(240, easing = LinearOutSlowInEasing))
                }
            }
        } else {
            skeletonAlpha.snapTo(0f)
            contentAlpha.snapTo(1f)
            contentRise.snapTo(0f)
        }
        ui.loading = false
    }

    suspend fun loadFirst() {
        val gen = ++ui.generation
        ui.loading = true
        ui.error = null
        ui.detail = null
        ui.floors = emptyList()
        ui.currentPage = 1
        ui.hasMore = false
        ui.sortType = 0
        ui.seeLz = false
        ui.showSkeleton = false
        skeletonAlpha.snapTo(0f)
        contentAlpha.snapTo(0f)
        contentRise.snapTo(14f)

        val mem = repo.getMemory(target.tid, 0, false)
        if (mem != null) {
            applyResult(mem)
            ui.loading = false
            contentAlpha.snapTo(1f)
            contentRise.snapTo(0f)
            if (ui.hasMore) repo.prefetchNextPage(target.tid, 1, 0, false, forumIdLong, 3)
            return
        }

        coroutineScope {
            val skeletonJob = launch {
                delay(160)
                if (gen == ui.generation && ui.loading && ui.detail == null) {
                    ui.showSkeleton = true
                    ui.skeletonShownAt = SystemClock.uptimeMillis()
                    skeletonAlpha.animateTo(1f, tween(220, easing = LinearOutSlowInEasing))
                }
            }
            val netDeferred = async {
                runCatching { repo.fetchThreadDetailCoalesced(target.tid, 1, 0, false, forumIdLong, 3) }
            }
            val disk = withContext(Dispatchers.IO) { repo.loadDisk(target.tid, 0, false) }
            if (gen == ui.generation && disk != null && !DetailContentMapper.isShell(disk)) {
                applyResult(disk)
                skeletonJob.cancel()
                revealWithSkeletonIfNeeded()
                if (ui.hasMore) repo.prefetchNextPage(target.tid, 1, 0, false, forumIdLong, 3)
            }
            val netResult = netDeferred.await()
            if (gen != ui.generation) {
                skeletonJob.cancel()
                return@coroutineScope
            }
            val res = netResult.getOrNull()
            if (res != null && !DetailContentMapper.isShell(res)) {
                val hadContent = ui.detail != null
                applyResult(res)
                if (!hadContent) {
                    skeletonJob.cancel()
                    revealWithSkeletonIfNeeded()
                } else {
                    ui.loading = false
                    contentAlpha.snapTo(1f)
                }
                if (ui.hasMore) repo.prefetchNextPage(target.tid, 1, 0, false, forumIdLong, 3)
            } else if (ui.detail != null) {
                skeletonJob.cancel()
                ui.loading = false
                if (contentAlpha.value < 1f) {
                    skeletonAlpha.snapTo(0f)
                    ui.showSkeleton = false
                    contentAlpha.snapTo(1f)
                    contentRise.snapTo(0f)
                }
            } else {
                skeletonJob.cancel()
                if (ui.showSkeleton) {
                    skeletonAlpha.animateTo(0f, tween(180, easing = FastOutLinearInEasing))
                    ui.showSkeleton = false
                }
                ui.loading = false
                ui.error = netResult.exceptionOrNull()?.message ?: "加载失败，请稍后重试"
            }
        }
    }

    suspend fun reloadKeepOld(newSort: Int, newSeeLz: Boolean) {
        if (ui.detail == null) return
        if (ui.sortType == newSort && ui.seeLz == newSeeLz) return
        val oldSort = ui.sortType
        val oldSee = ui.seeLz
        val gen = ++ui.generation
        ui.sortType = newSort
        ui.seeLz = newSeeLz
        ui.loading = true
        ui.error = null
        ui.loadMoreFailed = false
        val skeletonTimer = scope.launch {
            delay(300)
            if (gen == ui.generation && ui.detail != null) {
                ui.showSkeleton = true
                ui.skeletonShownAt = SystemClock.uptimeMillis()
                skeletonAlpha.animateTo(1f, tween(160, easing = LinearOutSlowInEasing))
                contentAlpha.animateTo(0f, tween(160, easing = LinearOutSlowInEasing))
            }
        }
        try {
            val res = repo.fetchThreadDetailCoalesced(target.tid, 1, newSort, newSeeLz, forumIdLong, 3)
            skeletonTimer.cancel()
            if (gen != ui.generation) return
            applyResult(res)
            if (ui.showSkeleton) {
                skeletonAlpha.animateTo(0f, tween(180, easing = FastOutLinearInEasing))
                ui.showSkeleton = false
                contentAlpha.animateTo(1f, tween(240, easing = LinearOutSlowInEasing))
            } else {
                contentAlpha.snapTo(1f)
            }
            contentRise.snapTo(0f)
            ui.loading = false
            if (ui.hasMore) repo.prefetchNextPage(target.tid, 1, newSort, newSeeLz, forumIdLong, 3)
            scope.launch {
                runCatching { singleListState.scrollToItem(0) }
                runCatching { portraitGridState.scrollToItem(0) }
                runCatching { leftListState.scrollToItem(0) }
                runCatching { rightGridState.scrollToItem(0) }
                runCatching { rightListState.scrollToItem(0) }
            }
        } catch (e: Exception) {
            skeletonTimer.cancel()
            if (gen != ui.generation) return
            ui.sortType = oldSort
            ui.seeLz = oldSee
            ui.loading = false
            if (ui.showSkeleton) {
                skeletonAlpha.animateTo(0f, tween(180, easing = FastOutLinearInEasing))
                ui.showSkeleton = false
                contentAlpha.animateTo(1f, tween(200, easing = LinearOutSlowInEasing))
            } else {
                contentAlpha.snapTo(1f)
            }
            toast("加载失败：${e.message ?: "请稍后重试"}")
        }
    }

    // 楼中楼回复目标楼层未加载时的兜底刷新
    LaunchedEffect(replyReloadTick) {
        if (replyReloadTick > 0) reloadKeepOld(ui.sortType, ui.seeLz)
    }

    suspend fun loadMore() {
        if (ui.loadingMore || !ui.hasMore || ui.detail == null) return
        val gen = ui.generation
        val next = ui.currentPage + 1
        ui.loadingMore = true
        ui.loadMoreFailed = false
        ui.loadingHintVisible = false
        val hintJob = scope.launch {
            delay(1200)
            if (gen == ui.generation && ui.loadingMore) ui.loadingHintVisible = true
        }
        try {
            val cached = repo.takeNextPage(target.tid, ui.sortType, ui.seeLz, next)
            val res = cached ?: repo.fetchThreadDetailCoalesced(
                target.tid, next, ui.sortType, ui.seeLz, forumIdLong, 3,
            )
            hintJob.cancel()
            if (gen != ui.generation) return
            val existing = ui.floors.mapTo(HashSet()) { it.floorId }
            val added = res.floors.filter { existing.add(it.floorId) }
            ui.floors = ui.floors + added
            ui.currentPage = next
            ui.hasMore = if (res.detail.totalPage > 0) next < res.detail.totalPage else added.isNotEmpty()
            if (added.isEmpty()) ui.hasMore = false
            if (ui.hasMore) repo.prefetchNextPage(target.tid, next, ui.sortType, ui.seeLz, forumIdLong, 3)
        } catch (e: Exception) {
            hintJob.cancel()
            if (gen == ui.generation) ui.loadMoreFailed = true
        } finally {
            hintJob.cancel()
            if (gen == ui.generation) {
                ui.loadingMore = false
                ui.loadingHintVisible = false
            }
        }
    }

    LaunchedEffect(target.tid) {
        val s = ThreadDetailSession
        if (s.tid == target.tid && s.detail != null) {
            ui.detail = s.detail
            ui.floors = s.floors
            ui.currentPage = s.page
            ui.hasMore = s.hasMore
            ui.sortType = s.sortType
            ui.seeLz = s.seeLz
            ui.loading = false
            skeletonAlpha.snapTo(0f)
            contentAlpha.snapTo(1f)
            contentRise.snapTo(0f)
            if (ui.hasMore) repo.prefetchNextPage(target.tid, ui.currentPage, ui.sortType, ui.seeLz, forumIdLong, 3)
        } else {
            ThreadDetailSession.reset(target.tid)
            loadFirst()
        }
    }

    LaunchedEffect(ui.detail?.tid, target.tid) {
        if (ui.detail != null) refreshCollected()
    }

    // 消息跳转目标解析：post_id 在已加载楼层中未命中时只探测一次（楼中楼评论 pid 探测）
    var notifyProbed by remember(target) { mutableStateOf(false) }
    var notifyPageLoads by remember(target) { mutableStateOf(0) }

    // 指定楼层定位（F-131 / M5 B4 消息跳转）：未命中先探测是否楼中楼评论 pid，再按楼层页翻找；命中后滚动 + 高亮
    LaunchedEffect(ui.detail, ui.floors, target) {
        if (locatedTarget || ui.detail == null) return@LaunchedEffect
        val q = target.targetPid.ifEmpty { target.targetFloor.takeIf { it > 0 }?.toString().orEmpty() }
        if (q.isEmpty()) return@LaunchedEffect
        suspend fun scrollAndHighlight(floor: FloorItem) {
            val idx = ui.floors.indexOfFirst { it.floorId == floor.floorId }
            if (idx < 0) return
            delay(350)
            var ok = false
            for (i in 0 until 20) {
                if (i > 0) delay(220)
                if (runCatching { scrollActiveToFloor(idx) }.isSuccess) {
                    ok = true
                    break
                }
            }
            if (ok) highlightFloor(floor.floorId)
        }
        val direct = ui.floors.firstOrNull {
            it.floorId == q || (target.targetFloor > 0 && it.floor == target.targetFloor)
        }
        if (direct != null) {
            locatedTarget = true
            scrollAndHighlight(direct)
            return@LaunchedEffect
        }
        // 未命中：消息场景下 post_id 多数是楼中楼评论 pid（楼层列表里永远不存在）——先探测一次
        if (!notifyProbed && (target.notifyReplyerId.isNotEmpty() || target.focusSubPostId.isNotEmpty())) {
            notifyProbed = true
            val probePid = target.focusSubPostId.ifEmpty { target.targetPid }
            var sub: com.tiebapura.app.data.model.SubPostDetail? = null
            for (attempt in 0 until 2) {
                sub = runCatching {
                    floorRepo.fetchSubPostDetail(target.tid, probePid.toLongOrNull() ?: 0L, 0, 1)
                }.getOrNull()
                if (sub != null) break
                delay(400)
            }
            if (sub != null && sub.comments.any { it.commentId == target.targetPid }) {
                locatedTarget = true
                val parentFloor = ui.floors.firstOrNull { it.floorId == probePid }
                    ?: ui.floors.firstOrNull { f -> sub.parent != null && f.floor == sub.parent.floor }
                val fName = ui.detail?.forumName?.ifEmpty { target.forumName } ?: target.forumName
                val fId = ui.detail?.forumId?.ifEmpty { target.forumId } ?: target.forumId
                val openTarget = SubPostDetailTarget(
                    tid = target.tid,
                    parentPid = parentFloor?.floorId ?: probePid,
                    parentFloor = parentFloor?.floor ?: (sub.parent?.floor ?: 0),
                    forumName = fName,
                    forumId = fId,
                    focusCommentId = target.targetPid,
                    notifyReplyerId = target.notifyReplyerId,
                    notifyReplyerName = target.notifyReplyerName,
                    notifyContent = target.highlightText,
                )
                // 自动拉起楼中楼用**独立协程**（绑页面 scope）：本 effect 的 key 含 ui.floors，
                // 父楼层滚动/预加载续页都会改 ui.floors 导致 effect 重启，若在 effect 内 delay 会被取消；
                // locatedTarget=true 保证只拉起一次。
                scope.launch {
                    delay(900)
                    onOpenSubPostDetail(openTarget)
                }
                if (parentFloor != null) {
                    // 父楼层已在帖内：滚动过去（高亮）后由上面的定时任务拉起楼中楼详情精准定位评论
                    scrollAndHighlight(parentFloor)
                }
                return@LaunchedEffect
            }
        }
        // 兜底：按楼层页继续翻找（上限 15 页防失控）
        if (ui.hasMore && !ui.loadingMore && !ui.loading && notifyPageLoads < 15) {
            notifyPageLoads += 1
            loadMore()
        } else if (!ui.hasMore && !ui.loadingMore && !ui.loading) {
            locatedTarget = true
            toast("未能定位到对应楼层")
        }
    }

    // 楼中楼预览点赞补齐：只补前 6 个可见候选楼层（串行 120ms、失败静默；已补不重复）
    LaunchedEffect(ui.floors) {
        val candidates = ui.floors.filter { f ->
            f.comments.isNotEmpty() && Regex("^\\d+$").matches(f.floorId) && !subLikesFetched.contains(f.floorId)
        }.take(6)
        if (candidates.isEmpty()) return@LaunchedEffect
        delay(400)
        for (f in candidates) {
            subLikesFetched.add(f.floorId)
            val pid = f.floorId.toLongOrNull() ?: continue
            val res = runCatching { floorRepo.fetchSubPostDetail(target.tid, pid, f.floor, 1) }.getOrNull() ?: continue
            val byId = res.comments.associateBy { it.commentId }
            if (byId.isEmpty()) continue
            ui.floors = ui.floors.map { floor ->
                if (floor.floorId != f.floorId) floor else floor.copy(
                    comments = floor.comments.map { c ->
                        byId[c.commentId]?.let { fetched ->
                            if (fetched.likeCount == c.likeCount && fetched.isLiked == c.isLiked) c
                            else c.copy(likeCount = fetched.likeCount, isLiked = fetched.isLiked)
                        } ?: c
                    },
                )
            }
            delay(120)
        }
    }

    DisposableEffect(target.tid) {
        onDispose {
            saveSession()
            ImageCache.cancelPendingPrefetch()
        }
    }

    val topThresholdPx = with(density) { 8.dp.toPx() }
    val atTop: () -> Boolean = {
        when {
            renderedSplit && replyColumns > 1 ->
                rightGridState.firstVisibleItemIndex == 0 && rightGridState.firstVisibleItemScrollOffset <= topThresholdPx
            renderedSplit ->
                rightListState.firstVisibleItemIndex == 0 && rightListState.firstVisibleItemScrollOffset <= topThresholdPx
            replyColumns > 1 ->
                portraitGridState.firstVisibleItemIndex == 0 && portraitGridState.firstVisibleItemScrollOffset <= topThresholdPx
            else ->
                singleListState.firstVisibleItemIndex == 0 && singleListState.firstVisibleItemScrollOffset <= topThresholdPx
        }
    }
    val immersiveUi = rememberImmersiveRead(
        enabled = SettingsStore.immersiveRead(),
        locked = ui.detail == null || ui.loading,
        resetKey = Triple(target.tid, ui.sortType, ui.seeLz),
        atTop = atTop,
    )

    val pSingle by rememberMaterialProgress(singleListState)
    val pPortrait by rememberMaterialProgress(portraitGridState)
    val pLeft by rememberMaterialProgress(leftListState)
    val pRightGrid by rememberMaterialProgress(rightGridState)
    val pRightList by rememberMaterialProgress(rightListState)
    // 分栏时主楼（左栏）与回复区（右栏）任一滚动都要驱动顶栏渐显带：取两者较大值
    val topProgress = when {
        renderedSplit -> maxOf(pLeft, if (replyColumns > 1) pRightGrid else pRightList)
        replyColumns > 1 -> pPortrait
        else -> pSingle
    }

    val topSinkPx = with(density) { (statusTop + 44.dp).toPx() }
    val bottomSinkPx = with(density) { (dockHeight + 30.dp).toPx() }
    val forumLabel = ui.detail?.forumName?.ifEmpty { target.forumName }?.ifEmpty { "" } ?: target.forumName
    val onImageClick: (Int) -> Unit = { toast("图片预览将在批 4 接入") }
    val onOpenSubPost: (FloorItem) -> Unit = { floor ->
        onOpenSubPostDetail(
            SubPostDetailTarget(
                tid = target.tid,
                parentPid = floor.floorId,
                parentFloor = floor.floor,
                forumName = replyForumName,
                forumId = replyForumId,
            ),
        )
    }

    Box(Modifier.fillMaxSize()) {
    PageShell(
        progress = topProgress,
        background = colors.bg,
        topBarContentHeight = 44.dp,
        topBarGap = 8.dp,
        bottomBarHeight = dockHeight,
        bottomBarGap = BottomBarGap,
        frozenStatusTop = statusTop,
        topBar = { p, bd, materialHeight ->
            Box(
                Modifier
                    .immersiveChromeSink(immersiveUi.sink, topSinkPx)
                    .immersiveBlockWhenHidden(immersiveUi.hidden),
            ) {
                ProgressiveTopBarMaterial(progress = p, backdrop = bd, height = materialHeight) {
                    Column(Modifier.fillMaxSize().padding(top = statusTop)) {
                        Box(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = Spacing.lg)) {
                            SolidSurface(
                                modifier = Modifier
                                    .size(44.dp)
                                    .align(Alignment.CenterStart)
                                    .tpClickable(CircleShape) {
                                        saveSession()
                                        onBack()
                                    },
                                shape = CircleShape,
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(TpIcons.Back, "返回", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                            val capsuleShape = RoundedCornerShape(22.dp)
                            SolidSurface(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .width((form.windowWidthDp * 0.58f).dp)
                                    .height(44.dp)
                                    .tpClickable(capsuleShape) {
                                        val name = ui.detail?.forumName?.ifEmpty { target.forumName } ?: target.forumName
                                        if (name.isNotEmpty()) {
                                            onOpenForum(name, ui.detail?.forumId ?: target.forumId)
                                        } else {
                                            toast("贴吧信息暂不可用")
                                        }
                                    },
                                shape = capsuleShape,
                            ) {
                                Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        if (forumLabel.isEmpty()) "帖子" else "${forumLabel}吧",
                                        fontSize = fs(16),
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            SolidSurface(
                                modifier = Modifier
                                    .size(44.dp)
                                    .align(Alignment.CenterEnd)
                                    .tpClickable(CircleShape) {
                                        ShareUtil.shareThread(
                                            context,
                                            target.tid,
                                            ui.detail?.title ?: "贴吧帖子",
                                            ui.detail?.forumName ?: target.forumName,
                                        )
                                    },
                                shape = CircleShape,
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(TpIcons.Share, "分享帖子", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        bottomBar = { _, bd ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .immersiveChromeSink(immersiveUi.sink, bottomSinkPx, down = true)
                    .immersiveBlockWhenHidden(immersiveUi.hidden),
            ) {
                BottomShade(
                    alpha = 1f,
                    height = dockHeight + BottomBarGap + navBottom,
                    color = colors.bg,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = BottomBarGap + navBottom)
                        .width(dockWidth),
                    horizontalAlignment = Alignment.Start,
                ) {
                    if (ui.detail != null) {
                        Row(
                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SortPill(
                                label = if (ui.sortType == 0) "正序" else "倒序",
                                active = ui.sortType == 0,
                                backdrop = bd,
                            ) {
                                scope.launch { reloadKeepOld(if (ui.sortType == 0) 1 else 0, ui.seeLz) }
                            }
                            SortPill(
                                label = if (ui.seeLz) "只看楼主" else "只看全部",
                                active = ui.seeLz,
                                backdrop = bd,
                            ) {
                                scope.launch { reloadKeepOld(ui.sortType, !ui.seeLz) }
                            }
                        }
                    }
                    GlassCapsule(
                        backdrop = bd,
                        modifier = Modifier.fillMaxWidth().height(dockHeight),
                        edge = GlassEdge.Highlight,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val liked = ui.detail?.isLiked == true
                            Row(
                                modifier = Modifier
                                    .height(42.dp)
                                    .tpClickable(RoundedCornerShape(21.dp)) { toggleMainLike() }
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    TpIcons.Heart,
                                    "点赞",
                                    tint = if (liked) colors.brand else colors.textSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    "${ui.detail?.likeCount ?: 0}",
                                    fontSize = fs(12),
                                    fontWeight = FontWeight.Medium,
                                    color = if (liked) colors.brand else colors.textSecondary,
                                    maxLines = 1,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .height(42.dp)
                                    .tpCombinedClickable(
                                        shape = RoundedCornerShape(21.dp),
                                        onLongClick = {
                                            if (!AuthManager.isLoggedIn) toast("请先登录后再收藏归类")
                                            else showFavoritePicker = true
                                        },
                                    ) { toggleCollect() }
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    TpIcons.Star,
                                    "收藏",
                                    tint = if (collected) colors.brand else colors.textSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            val replyShape = RoundedCornerShape(23.dp)
                            SolidSurface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .onGloballyPositioned { coords ->
                                        val r = coords.boundsInWindow()
                                        replyPillAnchor = PreviewRect(r.left, r.top, r.width, r.height)
                                    }
                                    .tpCombinedClickable(
                                        shape = replyShape,
                                        onLongClick = { showJumpDialog = true },
                                    ) { onReplyEntryTap() },
                                shape = replyShape,
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        "写回复…",
                                        fontSize = fs(14),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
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
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            if (ui.detail != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = contentAlpha.value * splitAlpha
                            translationY = with(density) { contentRise.value.dp.toPx() }
                        },
                ) {
                    val detail = ui.detail!!
                    when {
                        renderedSplit -> {
                            Row(Modifier.fillMaxSize()) {
                                LazyColumn(
                                    state = leftListState,
                                    modifier = Modifier.width(splitMainWidth).fillMaxHeight(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 8.dp,
                                        top = padding.calculateTopPadding() + 8.dp,
                                        bottom = padding.calculateBottomPadding(),
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    item(key = "main_post") {
                                        DetailMainPostCard(
                                            detail = detail,
                                            cellHeight = gridCellHeight,
                                            onLinkClick = { onLinkClick(it) },
                                            onCopyTitle = { copyToClipboard("标题", detail.title) },
                                            onCopyBody = { copyToClipboard("正文", detail.contentText) },
                                            onMemeLongPress = { onMemeLongPress(it) },
                                            onImageClick = openMainPreview,
                                        )
                                    }
                                    if (allImages.isNotEmpty()) {
                                        item(key = "album_card") {
                                            DetailAlbumCard(
                                                images = allImages,
                                                origins = allOrigins,
                                                onImageClick = { idx ->
                                                    val streamCtx = if (ui.hasMore) {
                                                        PreviewStreamContext(
                                                            tid = target.tid,
                                                            sortType = ui.sortType,
                                                            seeLz = ui.seeLz,
                                                            forumId = forumIdLong,
                                                            loadedPage = ui.currentPage,
                                                            totalPage = maxOf(ui.currentPage + 1, ui.detail?.totalPage ?: 0),
                                                        )
                                                    } else null
                                                    openPreview(
                                                        PreviewSession(
                                                            images = allImages,
                                                            origins = allOrigins,
                                                            startIndex = idx.coerceIn(0, allImages.lastIndex),
                                                            host = MorphHost.ALBUM,
                                                            ownerId = "album",
                                                            stream = streamCtx,
                                                        ),
                                                    )
                                                },
                                                onViewAll = { r ->
                                                    freezeStatusBar()
                                                    galleryOrigin = PreviewRect(r.left, r.top, r.width, r.height)
                                                    showGallery = true
                                                },
                                            )
                                        }
                                    }
                                    // 本帖数据卡（对齐鸿蒙分栏左栏 SideStatsCard：本地现算、零网络）
                                    item(key = "stats_card") {
                                        DetailStatsCard(
                                            floors = ui.floors,
                                            onJumpToFloor = { floor ->
                                                val idx = ui.floors.indexOfFirst { it.floorId == floor.floorId }
                                                if (idx >= 0) {
                                                    scope.launch {
                                                        scrollActiveToFloor(idx)
                                                        highlightFloor(floor.floorId)
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .immersiveScrollConnection(immersiveUi),
                                ) {
                                    if (replyColumns > 1) {
                                        LazyVerticalStaggeredGrid(
                                            columns = StaggeredGridCells.Fixed(replyColumns),
                                            state = rightGridState,
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(
                                                start = 8.dp,
                                                end = 16.dp,
                                                top = padding.calculateTopPadding() + 8.dp,
                                                bottom = padding.calculateBottomPadding(),
                                            ),
                                            verticalItemSpacing = 12.dp,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            item(span = StaggeredGridItemSpan.FullLine, key = "reply_header") {
                                                ReplySectionHeader(detail.replyNum)
                                            }
                                            items(ui.floors, key = { it.floorId }) { floor ->
                                                DetailFloorCard(
                                                    floor = floor,
                                                    cellHeight = gridCellHeight,
                                                    highlighted = ui.highlightFloorId == floor.floorId,
                                                    onLinkClick = { onLinkClick(it) },
                                                    onCopy = { copyToClipboard("楼层", floor.contentText) },
                                                    onCopyComment = { c -> copyToClipboard("楼中楼", c.content) },
                                                    onMemeLongPress = { onMemeLongPress(it) },
                                                    onLike = { toggleFloorLike(floor) },
                                                    onImageClick = { idx -> openFloorPreview(floor, idx) },
                                                    onCommentImageClick = openCommentPreview,
                                                    onCommentLike = { c -> toggleCommentLike(floor.floorId, c) },
                                                    onOpenSubPost = { onOpenSubPost(floor) },
                                                    onReply = { anchor -> openFloorReply(floor, anchor) },
                                                    onCommentReply = { c, anchor -> openCommentReply(floor, c, anchor) },
                                                )
                                            }
                                            item(span = StaggeredGridItemSpan.FullLine, key = "footer") {
                                                DetailFooter(
                                                    loadingMore = ui.loadingMore,
                                                    loadingHintVisible = ui.loadingHintVisible,
                                                    loadMoreFailed = ui.loadMoreFailed,
                                                    hasMore = ui.hasMore,
                                                    hasFloors = ui.floors.isNotEmpty(),
                                                    onRetry = { scope.launch { loadMore() } },
                                                )
                                            }
                                        }
                                        LoadMoreGridEffect(rightGridState, ui.floors.size) {
                                            if (ui.hasMore && !ui.loadingMore) scope.launch { loadMore() }
                                        }
                                    } else {
                                        LazyColumn(
                                            state = rightListState,
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(
                                                start = 8.dp,
                                                end = 16.dp,
                                                top = padding.calculateTopPadding() + 8.dp,
                                                bottom = padding.calculateBottomPadding(),
                                            ),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            item(key = "reply_header") {
                                                ReplySectionHeader(detail.replyNum)
                                            }
                                            items(ui.floors, key = { it.floorId }) { floor ->
                                                DetailFloorCard(
                                                    floor = floor,
                                                    cellHeight = gridCellHeight,
                                                    highlighted = ui.highlightFloorId == floor.floorId,
                                                    onLinkClick = { onLinkClick(it) },
                                                    onCopy = { copyToClipboard("楼层", floor.contentText) },
                                                    onCopyComment = { c -> copyToClipboard("楼中楼", c.content) },
                                                    onMemeLongPress = { onMemeLongPress(it) },
                                                    onLike = { toggleFloorLike(floor) },
                                                    onImageClick = { idx -> openFloorPreview(floor, idx) },
                                                    onCommentImageClick = openCommentPreview,
                                                    onCommentLike = { c -> toggleCommentLike(floor.floorId, c) },
                                                    onOpenSubPost = { onOpenSubPost(floor) },
                                                    onReply = { anchor -> openFloorReply(floor, anchor) },
                                                    onCommentReply = { c, anchor -> openCommentReply(floor, c, anchor) },
                                                )
                                            }
                                            item(key = "footer") {
                                                DetailFooter(
                                                    loadingMore = ui.loadingMore,
                                                    loadingHintVisible = ui.loadingHintVisible,
                                                    loadMoreFailed = ui.loadMoreFailed,
                                                    hasMore = ui.hasMore,
                                                    hasFloors = ui.floors.isNotEmpty(),
                                                    onRetry = { scope.launch { loadMore() } },
                                                )
                                            }
                                        }
                                        LoadMoreListEffect(rightListState, ui.floors.size) {
                                            if (ui.hasMore && !ui.loadingMore) scope.launch { loadMore() }
                                        }
                                    }
                                }
                            }
                        }
                        replyColumns > 1 -> {
                            Box(Modifier.fillMaxSize().immersiveScrollConnection(immersiveUi)) {
                            LazyVerticalStaggeredGrid(
                                columns = StaggeredGridCells.Fixed(replyColumns),
                                state = portraitGridState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = padding.calculateTopPadding() + 8.dp,
                                    bottom = padding.calculateBottomPadding(),
                                ),
                                verticalItemSpacing = 12.dp,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                item(span = StaggeredGridItemSpan.FullLine, key = "main_post") {
                                    DetailMainPostCard(
                                        detail = detail,
                                        cellHeight = gridCellHeight,
                                        onLinkClick = { onLinkClick(it) },
                                        onCopyTitle = { copyToClipboard("标题", detail.title) },
                                        onCopyBody = { copyToClipboard("正文", detail.contentText) },
                                        onMemeLongPress = { onMemeLongPress(it) },
                                        onImageClick = openMainPreview,
                                    )
                                }
                                item(span = StaggeredGridItemSpan.FullLine, key = "reply_header") {
                                    ReplySectionHeader(detail.replyNum)
                                }
                                items(ui.floors, key = { it.floorId }) { floor ->
                                    DetailFloorCard(
                                        floor = floor,
                                        cellHeight = gridCellHeight,
                                        highlighted = ui.highlightFloorId == floor.floorId,
                                        onLinkClick = { onLinkClick(it) },
                                        onCopy = { copyToClipboard("楼层", floor.contentText) },
                                        onCopyComment = { c -> copyToClipboard("楼中楼", c.content) },
                                        onMemeLongPress = { onMemeLongPress(it) },
                                        onLike = { toggleFloorLike(floor) },
                                        onImageClick = { idx -> openFloorPreview(floor, idx) },
                                        onCommentImageClick = openCommentPreview,
                                        onCommentLike = { c -> toggleCommentLike(floor.floorId, c) },
                                        onOpenSubPost = { onOpenSubPost(floor) },
                                        onReply = { anchor -> openFloorReply(floor, anchor) },
                                        onCommentReply = { c, anchor -> openCommentReply(floor, c, anchor) },
                                    )
                                }
                                item(span = StaggeredGridItemSpan.FullLine, key = "footer") {
                                    DetailFooter(
                                        loadingMore = ui.loadingMore,
                                        loadingHintVisible = ui.loadingHintVisible,
                                        loadMoreFailed = ui.loadMoreFailed,
                                        hasMore = ui.hasMore,
                                        hasFloors = ui.floors.isNotEmpty(),
                                        onRetry = { scope.launch { loadMore() } },
                                    )
                                }
                            }
                            LoadMoreGridEffect(portraitGridState, ui.floors.size) {
                                if (ui.hasMore && !ui.loadingMore) scope.launch { loadMore() }
                            }
                            }
                        }
                        else -> {
                            Box(Modifier.fillMaxSize().immersiveScrollConnection(immersiveUi)) {
                            LazyColumn(
                                state = singleListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = padding.calculateTopPadding() + 8.dp,
                                    bottom = padding.calculateBottomPadding(),
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                item(key = "main_post") {
                                    DetailMainPostCard(
                                        detail = detail,
                                        cellHeight = gridCellHeight,
                                        onLinkClick = { onLinkClick(it) },
                                        onCopyTitle = { copyToClipboard("标题", detail.title) },
                                        onCopyBody = { copyToClipboard("正文", detail.contentText) },
                                        onMemeLongPress = { onMemeLongPress(it) },
                                        onImageClick = openMainPreview,
                                    )
                                }
                                item(key = "reply_header") {
                                    ReplySectionHeader(detail.replyNum)
                                }
                                items(ui.floors, key = { it.floorId }) { floor ->
                                    DetailFloorCard(
                                        floor = floor,
                                        cellHeight = gridCellHeight,
                                        highlighted = ui.highlightFloorId == floor.floorId,
                                        onLinkClick = { onLinkClick(it) },
                                        onCopy = { copyToClipboard("楼层", floor.contentText) },
                                        onCopyComment = { c -> copyToClipboard("楼中楼", c.content) },
                                        onMemeLongPress = { onMemeLongPress(it) },
                                        onLike = { toggleFloorLike(floor) },
                                        onImageClick = { idx -> openFloorPreview(floor, idx) },
                                        onCommentImageClick = openCommentPreview,
                                        onCommentLike = { c -> toggleCommentLike(floor.floorId, c) },
                                        onOpenSubPost = { onOpenSubPost(floor) },
                                        onReply = { anchor -> openFloorReply(floor, anchor) },
                                        onCommentReply = { c, anchor -> openCommentReply(floor, c, anchor) },
                                    )
                                }
                                item(key = "footer") {
                                    DetailFooter(
                                        loadingMore = ui.loadingMore,
                                        loadingHintVisible = ui.loadingHintVisible,
                                        loadMoreFailed = ui.loadMoreFailed,
                                        hasMore = ui.hasMore,
                                        hasFloors = ui.floors.isNotEmpty(),
                                        onRetry = { scope.launch { loadMore() } },
                                    )
                                }
                            }
                            LoadMoreListEffect(singleListState, ui.floors.size) {
                                if (ui.hasMore && !ui.loadingMore) scope.launch { loadMore() }
                            }
                            }
                        }
                    }
                }
            }

            if (ui.showSkeleton) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = skeletonAlpha.value }
                        .background(colors.bg),
                ) {
                    DetailSkeleton(Modifier.padding(top = padding.calculateTopPadding()))
                }
            }

            if (ui.error != null && ui.detail == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = padding.calculateTopPadding(), start = 32.dp, end = 32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        ui.error ?: "加载失败",
                        fontSize = fs(14),
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    SolidSurface(
                        modifier = Modifier
                            .height(40.dp)
                            .tpClickable(RoundedCornerShape(20.dp)) { scope.launch { loadFirst() } },
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Box(Modifier.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                            Text("点击重试", fontSize = fs(14), fontWeight = FontWeight.Medium, color = colors.brand)
                        }
                    }
                }
            }
        }
    }

        // ---- 批 3 页内浮层（链接确认 / 收藏表情 / 回复须知 / 跳楼 / 收藏归类）----
        LinkConfirmOverlay(
            visible = showLinkDialog,
            url = linkUrl,
            onDismiss = { showLinkDialog = false },
            onOpen = { openExternalLink(it) },
            onCopy = {
                copyToClipboard("链接", it)
                showLinkDialog = false
            },
        )
        CollectMemeOverlay(
            visible = showCollectMeme,
            onDismiss = { showCollectMeme = false },
            onConfirm = { confirmCollectMeme() },
        )
        ReplyNoticeOverlay(
            visible = showReplyNotice,
            onDismiss = { showReplyNotice = false },
            onConfirm = { dontShow ->
                showReplyNotice = false
                if (dontShow) SettingsStore.setReplyNoticeOff(true)
                openReply(mainReplyTarget(), replyPillAnchor)
            },
        )
        JumpFloorOverlay(
            visible = showJumpDialog,
            onDismiss = { showJumpDialog = false },
            onConfirm = { locateFloor(it) },
        )
        FavoritePickerSheet(
            visible = showFavoritePicker,
            accountId = AuthManager.userId,
            tid = target.tid.toString(),
            onDismiss = { showFavoritePicker = false },
            onApply = { checked, cats -> applyFavoritePicker(checked, cats) },
        )
        // ---- 批 5：回复面板（常驻挂载，层级在详情之上、预览/图墙之下）----
        ReplySheet(
            show = replyShow,
            anchor = replyAnchor,
            panelWidth = replyPanelWidth,
            target = replyTarget,
            candidates = mentionCandidates,
            onDismiss = { replyShow = false },
            onSent = { kind, pid, content, images -> onReplySent(kind, pid, content, images) },
            onOpenMemeManager = onOpenMemeManager,
        )
        // ---- 批 4：图墙 / 预览 / 一镜到底飞行层（层级：图墙 < 预览 < 飞行层）----
        // 图墙入场期间垫一层全屏黑底：从预览点九宫格进来时，避免预览瞬收后露出详情页闪一下
        if (galleryUnderlay) {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }
        if (showGallery) {
            GalleryWall(
                images = allImages,
                origins = allOrigins,
                originRect = galleryOrigin,
                onEnterDone = { galleryUnderlay = false },
                onDismiss = {
                    showGallery = false
                    DetailStatusBar.unfreeze()
                },
                onOpenPreview = { idx ->
                    openPreview(
                        PreviewSession(
                            images = allImages,
                            origins = allOrigins,
                            startIndex = idx,
                            host = MorphHost.WALL,
                            ownerId = "wall",
                        ),
                    )
                },
            )
        }
        ImagePreviewLayer(
            visible = previewSession != null,
            session = previewSession,
            bgAlpha = previewBgAlpha,
            imageAlpha = previewImageAlpha,
            chromeAlpha = previewChromeAlpha,
            initialBitmap = morphBitmap,
            galleryEnabled = previewSession?.host != MorphHost.SUBPOST,
            onContentReady = {
                if (PreviewMorphController.phase == MorphPhase.Preparing) {
                    PreviewMorphController.markVisible()
                }
            },
            onGalleryButtonRect = { r ->
                galleryOrigin = PreviewRect(r.left, r.top, r.width, r.height)
            },
            onOpenGallery = { r ->
                // 预览瞬收（不做飞行），图墙从九宫格钮实时矩形膨胀入场；入场期间垫全屏黑底防闪
                galleryOrigin = PreviewRect(r.left, r.top, r.width, r.height)
                galleryUnderlay = true
                showGallery = true
                closePreviewInstant()
            },            onDismiss = { closePreview() },
        )
        MorphLayer(
            bitmap = morphBitmap,
            cornerRadiusPx = with(density) { 18.dp.toPx() },
        )
    }
}

@Composable
private fun SortPill(label: String, active: Boolean, backdrop: Backdrop?, onClick: () -> Unit) {
    val colors = TpTheme.colors
    GlassCapsule(
        backdrop = backdrop,
        edge = GlassEdge.Highlight,
        highlightAlpha = 0.35f,
        modifier = Modifier
            .height(34.dp)
            .tpClickable(RoundedCornerShape(17.dp)) { onClick() },
    ) {
        Box(Modifier.height(34.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                fontSize = fs(12),
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                color = if (active) colors.brand else colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ReplySectionHeader(replyNum: Int) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text("回复", fontSize = fs(16), fontWeight = FontWeight.Bold, color = colors.textPrimary)
        Text("$replyNum 条", fontSize = fs(12), color = colors.textTertiary)
    }
}

@Composable
private fun DetailMainPostCard(
    detail: PostDetail,
    cellHeight: Dp,
    onLinkClick: (String) -> Unit,
    onCopyTitle: () -> Unit,
    onCopyBody: () -> Unit,
    onMemeLongPress: (ContentFragment) -> Unit,
    onImageClick: (Int) -> Unit,
    gridHost: MorphHost = MorphHost.DETAIL,
    gridOwnerId: String = "main",
) {
    val colors = TpTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DetailAvatar(detail.authorAvatar, detail.author, 38, detail.authorId)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        detail.author.ifEmpty { "贴吧用户" },
                        fontSize = fs(15),
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .tpClickable(RoundedCornerShape(4.dp)) {
                                UserProfileEntry.detailHandler?.invoke(detail.authorId, detail.author)
                            },
                    )
                    if (detail.level > 0) LevelBadge(detail.level)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("楼主", fontSize = fs(11), color = colors.brand)
                    if (detail.createTime.isNotEmpty()) {
                        Text("· ${detail.createTime}", fontSize = fs(11), color = colors.textSecondary, maxLines = 1)
                    }
                }
            }
        }
        Text(
            detail.title,
            fontSize = fs(17),
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            lineHeight = fs(28),
            modifier = Modifier
                .fillMaxWidth()
                .tpCombinedClickable(shape = RoundedCornerShape(8.dp), onLongClick = onCopyTitle) { },
        )
        if (hasVisibleText(detail.fragments, detail.contentText) || detail.images.isEmpty()) {
            RichText(
                fragments = detail.fragments,
                fallbackText = detail.contentText.ifEmpty { "（楼主未提供正文）" },
                fontSize = 17,
                lineHeight = 28,
                textColor = colors.textPrimary,
                modifier = Modifier.fillMaxWidth(),
                onLinkClick = onLinkClick,
                onLongPress = onCopyBody,
                onMemeLongPress = onMemeLongPress,
            )
        }
        if (detail.images.isNotEmpty()) {
            DetailImageGrid(
                images = detail.images,
                cellHeight = cellHeight,
                host = gridHost,
                ownerId = gridOwnerId,
                onImageClick = onImageClick,
            )
        }
    }
}

@Composable
private fun DetailFloorCard(
    floor: FloorItem,
    cellHeight: Dp,
    highlighted: Boolean,
    onLinkClick: (String) -> Unit,
    onCopy: () -> Unit,
    onCopyComment: (CommentItem) -> Unit,
    onMemeLongPress: (ContentFragment) -> Unit,
    onLike: () -> Unit,
    onImageClick: (Int) -> Unit,
    onCommentImageClick: (CommentItem, Int) -> Unit,
    onCommentLike: (CommentItem) -> Unit,
    onOpenSubPost: () -> Unit,
    onReply: (PreviewRect?) -> Unit,
    onCommentReply: (CommentItem, PreviewRect?) -> Unit,
    gridHost: MorphHost = MorphHost.DETAIL,
    gridOwnerId: String = floor.floorId,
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
            .background(
                if (highlighted) colors.brand.copy(alpha = 0.10f) else colors.bgCard,
                RoundedCornerShape(Radius.card),
            )
            // 整卡点击 = 回复该楼层（对齐鸿蒙 FloorCard：子组件各自消费点击，不冒泡）
            .tpClickable(RoundedCornerShape(Radius.card)) { replyWithCardAnchor() }
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            DetailAvatar(floor.authorAvatar, floor.author, 36, floor.authorId)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        floor.author.ifEmpty { "贴吧用户" },
                        fontSize = fs(15),
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .tpClickable(RoundedCornerShape(4.dp)) {
                                UserProfileEntry.detailHandler?.invoke(floor.authorId, floor.author)
                            },
                    )
                    if (floor.level > 0) LevelBadge(floor.level)
                    if (floor.isAuthor) {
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
                }
                val meta = buildString {
                    if (floor.createTime.isNotEmpty()) append(floor.createTime)
                    if (floor.floor > 0) {
                        if (isNotEmpty()) append(" · ")
                        append("第${floor.floor}楼")
                    }
                    if (floor.ipLocation.isNotEmpty()) {
                        if (isNotEmpty()) append(" · ")
                        append("来自${floor.ipLocation}")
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
                    tint = if (floor.isLiked) colors.brand else colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    "${floor.likeCount}",
                    fontSize = fs(12),
                    fontWeight = FontWeight.Medium,
                    color = if (floor.isLiked) colors.brand else colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
        if (hasVisibleText(floor.fragments, floor.contentText) || floor.images.isEmpty()) {
            RichText(
                fragments = floor.fragments,
                fallbackText = floor.contentText.ifEmpty { "（该楼层无文字内容）" },
                fontSize = 16,
                lineHeight = 26,
                textColor = colors.textPrimary,
                modifier = Modifier.fillMaxWidth(),
                onLinkClick = onLinkClick,
                onLongPress = onCopy,
                onMemeLongPress = onMemeLongPress,
                onTap = { replyWithCardAnchor() },
            )
        }
        if (floor.images.isNotEmpty()) {
            DetailImageGrid(
                images = floor.images,
                cellHeight = cellHeight,
                host = gridHost,
                ownerId = gridOwnerId,
                onImageClick = onImageClick,
            )
        }
        if (floor.comments.isNotEmpty() || floor.commentsTotal > 0) {
            DetailCommentList(
                floor = floor,
                cellHeight = cellHeight,
                onLinkClick = onLinkClick,
                onCopy = onCopy,
                onCopyComment = onCopyComment,
                onMemeLongPress = onMemeLongPress,
                onCommentLike = onCommentLike,
                onOpenSubPost = onOpenSubPost,
                onImageClick = onImageClick,
                onCommentImageClick = onCommentImageClick,
                onCommentReply = onCommentReply,
            )
        }
    }
}

@Composable
private fun DetailCommentList(
    floor: FloorItem,
    cellHeight: Dp,
    onLinkClick: (String) -> Unit,
    onCopy: () -> Unit,
    onCopyComment: (CommentItem) -> Unit,
    onMemeLongPress: (ContentFragment) -> Unit,
    onCommentLike: (CommentItem) -> Unit,
    onOpenSubPost: () -> Unit,
    onImageClick: (Int) -> Unit,
    onCommentImageClick: (CommentItem, Int) -> Unit,
    onCommentReply: (CommentItem, PreviewRect?) -> Unit,
) {
    val colors = TpTheme.colors
    val total = maxOf(floor.commentsTotal, floor.comments.size)
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "$total 条楼中楼回复",
            fontSize = fs(13),
            color = colors.textTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        floor.comments.take(3).forEach { comment ->
            DetailCommentRow(
                comment = comment,
                cellHeight = cellHeight,
                onLinkClick = onLinkClick,
                onCopy = { onCopyComment(comment) },
                onMemeLongPress = onMemeLongPress,
                onLike = { onCommentLike(comment) },
                onImageClick = { idx -> onCommentImageClick(comment, idx) },
                onReply = { anchor -> onCommentReply(comment, anchor) },
            )
        }
        val remaining = total - floor.comments.take(3).size
        if (remaining > 0 || floor.commentsHasMore) {
            val count = maxOf(remaining, 0)
            Text(
                if (count > 0) "查看更多 $count 条楼中楼" else "查看更多楼中楼",
                fontSize = fs(13),
                color = colors.brand,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .tpClickable(RoundedCornerShape(10.dp)) { onOpenSubPost() }
                    .padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun DetailCommentRow(
    comment: CommentItem,
    cellHeight: Dp,
    onLinkClick: (String) -> Unit,
    onCopy: () -> Unit,
    onMemeLongPress: (ContentFragment) -> Unit,
    onLike: () -> Unit,
    onImageClick: (Int) -> Unit,
    onReply: (PreviewRect?) -> Unit,
) {
    val colors = TpTheme.colors
    var rowRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowRect = it.boundsInWindow() }
            .tpClickable(RoundedCornerShape(12.dp)) {
                val r = rowRect
                onReply(if (r != null) PreviewRect(r.left, r.top, r.width, r.height) else null)
            },
    ) {
        // 头部结构与 DetailFloorCard 同构：头像顶对齐 + 名称/信息列 + 点赞在行尾顶部
        Row(verticalAlignment = Alignment.Top) {
            DetailAvatar(comment.authorAvatar, comment.author, 36, comment.authorId)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                    UserProfileEntry.detailHandler?.invoke(comment.authorId, comment.author)
                                },
                        )
                        if (comment.level > 0) LevelBadge(comment.level)
                        if (comment.isAuthor) {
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
                if (hasVisibleText(comment.fragments, comment.content) || comment.images.isEmpty()) {
                    RichText(
                        fragments = comment.fragments,
                        fallbackText = comment.content.ifEmpty { "（无文字内容）" },
                        fontSize = 16,
                        lineHeight = 26,
                        textColor = colors.textPrimary,
                        modifier = Modifier.fillMaxWidth(),
                        onLinkClick = onLinkClick,
                        onLongPress = onCopy,
                        onMemeLongPress = onMemeLongPress,
                        onTap = {
                            val r = rowRect
                            onReply(if (r != null) PreviewRect(r.left, r.top, r.width, r.height) else null)
                        },
                    )
                }
                if (comment.images.isNotEmpty()) {
                    DetailImageGrid(
                        images = comment.images,
                        cellHeight = cellHeight,
                        singlePreview = true,
                        host = MorphHost.SUBPOST,
                        ownerId = comment.commentId,
                        onImageClick = onImageClick,
                    )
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
    }
}

@Composable
private fun LevelBadge(level: Int) {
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
private fun DetailAvatar(url: String, name: String, size: Int, authorId: String = "") {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(colors.skeletonBase)
            // F-134 作者入口：点头像进用户主页（M5 B3a）
            .tpClickable(CircleShape) { UserProfileEntry.detailHandler?.invoke(authorId, name) },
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

@Composable
private fun DetailAlbumCard(
    images: List<String>,
    origins: List<String>,
    onImageClick: (Int) -> Unit,
    onViewAll: (androidx.compose.ui.geometry.Rect) -> Unit,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var savedCount by remember { mutableStateOf(0) }
    var viewAllRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val shown = minOf(images.size, 6)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("本帖图片", fontSize = fs(16), fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Spacer(Modifier.width(8.dp))
            Text("${images.size} 张", fontSize = fs(12), color = colors.textTertiary)
            Spacer(Modifier.weight(1f))
            Text(
                if (saving) "保存中…" else "保存全部",
                fontSize = fs(12),
                color = if (saving) colors.textTertiary else colors.brand,
                modifier = Modifier
                    .tpClickable(RoundedCornerShape(8.dp)) {
                        if (saving) return@tpClickable
                        saving = true
                        savedCount = 0
                        scope.launch {
                            var ok = 0
                            images.forEachIndexed { i, url ->
                                val r = ImageSaver.save(context, url, origins.getOrNull(i).orEmpty())
                                if (r.isSuccess) ok++
                                savedCount = i + 1
                            }
                            saving = false
                            Toast.makeText(
                                context,
                                if (ok == images.size) "已保存 $ok 张到相册" else "已保存 $ok/${images.size} 张，部分失败",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    .padding(4.dp),
            )
        }
        // 缩略宫格：最多 6 张（3 列 × 2 行），格高 88、gap 6、圆角 12（对齐鸿蒙 SideAlbumCard）
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val rows = (shown + 2) / 3
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in 0 until 3) {
                        val idx = r * 3 + c
                        if (idx < shown) {
                            val shape = RoundedCornerShape(12.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(88.dp)
                                    .clip(shape)
                                    .background(colors.skeletonBase)
                                    .onGloballyPositioned { coords ->
                                        PreviewMorphController.reportAnchor(
                                            PreviewMorphController.anchorKey(MorphHost.ALBUM, "album", idx),
                                            coords.boundsInWindow(),
                                        )
                                    }
                                    .tpClickable(shape) { onImageClick(idx) },
                            ) {
                                DetailGridImage(url = images[idx], modifier = Modifier.fillMaxSize())
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        if (images.size > 6) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .onGloballyPositioned { viewAllRect = it.boundsInWindow() }
                    .background(colors.divider, RoundedCornerShape(Radius.sm))
                    .tpClickable(RoundedCornerShape(Radius.sm)) { viewAllRect?.let(onViewAll) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text("查看全部 ${images.size} 张", fontSize = fs(12), color = colors.brand)
                Text(" ›", fontSize = fs(14), color = colors.brand)
            }
        }
        if (saving) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.brand)
                Spacer(Modifier.width(8.dp))
                Text("正在保存 $savedCount/${images.size}", fontSize = fs(12), color = colors.textSecondary)
            }
        }
    }
}

/** 楼层时间 → 小时（0~23）：绝对时刻取 HH；相对时间（刚刚/N分钟前/N小时前/N天前）反推；无法识别返回 -1 */
private fun floorHourOf(time: String): Int {
    val t = time.trim()
    if (t.isEmpty()) return -1
    val abs = Regex("[ T](\\d{1,2}):\\d{2}").find(t)
    if (abs != null) {
        val h = abs.groupValues[1].toIntOrNull() ?: -1
        return if (h in 0..23) h else -1
    }
    val cal = Calendar.getInstance()
    if (t == "刚刚") return cal.get(Calendar.HOUR_OF_DAY)
    val m = Regex("(\\d+)\\s*(分钟|小时|天)前").find(t)
    if (m != null) {
        val n = m.groupValues[1].toIntOrNull() ?: 0
        when (m.groupValues[2]) {
            "分钟" -> cal.add(Calendar.MINUTE, -n)
            "小时" -> cal.add(Calendar.HOUR_OF_DAY, -n)
            "天" -> cal.add(Calendar.DAY_OF_MONTH, -n)
        }
        return cal.get(Calendar.HOUR_OF_DAY)
    }
    return -1
}

private fun floorSnippet(floor: FloorItem): String {
    val text = floor.contentText.replace('\n', ' ').trim()
    if (text.isNotEmpty()) return text
    return if (floor.images.isNotEmpty()) "[图片]" else "（无文字）"
}

/**
 * 本帖数据卡（对齐鸿蒙分栏左栏 SideStatsCard，全部本地现算零网络）：
 * 参与人数（已加载楼层作者去重）+ 24h 回复时段柱状（零值留 3dp 底痕）+ 最热楼层 Top3（点击滚动定位右栏）。
 */
@Composable
private fun DetailStatsCard(
    floors: List<FloorItem>,
    onJumpToFloor: (FloorItem) -> Unit,
) {
    val colors = TpTheme.colors
    val participants = remember(floors) {
        floors.map { it.authorId.ifEmpty { it.author } }.filter { it.isNotEmpty() }.toSet().size
    }
    val buckets = remember(floors) {
        val arr = IntArray(24)
        for (f in floors) {
            val h = floorHourOf(f.createTime)
            if (h in 0..23) arr[h]++
        }
        arr
    }
    val peak = buckets.maxOrNull() ?: 0
    val topFloors = remember(floors) {
        floors.filter { it.likeCount > 0 }.sortedByDescending { it.likeCount }.take(3)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("本帖数据", fontSize = fs(16), fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Spacer(Modifier.weight(1f))
            Text("基于已加载 ${floors.size} 条", fontSize = fs(11), color = colors.textTertiary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("参与人数", fontSize = fs(13), color = colors.textSecondary)
            Spacer(Modifier.weight(1f))
            Text("$participants 人", fontSize = fs(13), fontWeight = FontWeight.Medium, color = colors.textPrimary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("回复时段", fontSize = fs(12), color = colors.textSecondary)
                Spacer(Modifier.weight(1f))
                Text("24 小时", fontSize = fs(11), color = colors.textTertiary)
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(44.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                for (h in 0 until 24) {
                    val count = buckets[h]
                    val barH = when {
                        count <= 0 || peak <= 0 -> 3.dp
                        else -> (3f + 41f * count / peak).dp
                    }
                    Box(
                        Modifier.weight(1f).height(44.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(barH)
                                .background(
                                    if (count > 0) colors.brand else colors.divider,
                                    RoundedCornerShape(2.dp),
                                ),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("0", "6", "12", "18", "23").forEachIndexed { i, label ->
                    if (i > 0) Spacer(Modifier.weight(1f))
                    Text(label, fontSize = fs(10), color = colors.textTertiary)
                }
            }
        }
        if (topFloors.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "最热楼层",
                    fontSize = fs(12),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
                topFloors.forEachIndexed { rank, f ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tpClickable(RoundedCornerShape(8.dp)) { onJumpToFloor(f) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Text(
                            "${rank + 1}",
                            fontSize = fs(11),
                            color = colors.brand,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(12.dp),
                        )
                        Text("♥ ${f.likeCount}", fontSize = fs(12), color = colors.brand)
                        Text(
                            f.author,
                            fontSize = fs(12),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 76.dp),
                        )
                        Text(
                            floorSnippet(f),
                            fontSize = fs(12),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailFooter(
    loadingMore: Boolean,
    loadingHintVisible: Boolean,
    loadMoreFailed: Boolean,
    hasMore: Boolean,
    hasFloors: Boolean,
    onRetry: () -> Unit,
) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier.fillMaxWidth().height(56.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> {
                if (loadingHintVisible) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.textSecondary,
                        )
                        Text("正在加载更多回复...", fontSize = fs(13), color = colors.textSecondary)
                    }
                }
            }
            loadMoreFailed -> {
                Text(
                    "加载失败，点击重试",
                    fontSize = fs(13),
                    color = colors.brand,
                    modifier = Modifier
                        .tpClickable(RoundedCornerShape(16.dp)) { onRetry() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            !hasMore && hasFloors -> {
                Text("— 已经到底啦 —", fontSize = fs(12), color = colors.textTertiary)
            }
        }
    }
}

@Composable
private fun LoadMoreListEffect(listState: LazyListState, floorsSize: Int, onLoadMore: () -> Unit) {
    LaunchedEffect(listState, floorsSize) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - 4) onLoadMore()
        }
    }
}

@Composable
private fun LoadMoreGridEffect(gridState: LazyStaggeredGridState, floorsSize: Int, onLoadMore: () -> Unit) {
    LaunchedEffect(gridState, floorsSize) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
            last to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - 4) onLoadMore()
        }
    }
}

/** 是否有可见文字内容（纯图内容里 IMAGE 片段不算文字；避免图片帖显示「无文字内容」占位） */
internal fun hasVisibleText(fragments: List<ContentFragment>, contentText: String): Boolean {
    if (contentText.isNotBlank()) return true
    return fragments.any { f ->
        f.type != FragmentType.IMAGE && (f.text.isNotBlank() || f.imageUrl.isNotBlank() || f.link.isNotBlank())
    }
}

/** 回复成功后的本地热刷新片段：把 `#(名称)` 还原成黄豆表情片段 */
internal fun buildLocalFragments(text: String): List<ContentFragment> {
    val out = ArrayList<ContentFragment>()
    val re = Regex("#\\(([^)]+)\\)")
    var last = 0
    for (m in re.findAll(text)) {
        if (m.range.first > last) {
            out.add(ContentFragment(type = FragmentType.TEXT, text = text.substring(last, m.range.first)))
        }
        val name = m.groupValues[1]
        val url = EmojiCatalog.emojiUrlOfName(name)
        if (url.isEmpty()) {
            out.add(ContentFragment(type = FragmentType.TEXT, text = m.value))
        } else {
            out.add(ContentFragment(type = FragmentType.EMOJI, text = "[$name]", imageUrl = url))
        }
        last = m.range.last + 1
    }
    if (last < text.length) {
        out.add(ContentFragment(type = FragmentType.TEXT, text = text.substring(last)))
    }
    return out
}
