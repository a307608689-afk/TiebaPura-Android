package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.model.PersonalThreadItem
import com.tiebapura.app.data.repository.PersonalContentRepository
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.data.repository.UserLikeItem
import com.tiebapura.app.data.repository.UserProfileModel
import com.tiebapura.app.data.repository.UserProfileRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.AccountAvatar
import com.tiebapura.app.ui.component.ConfirmDialog
import com.tiebapura.app.ui.component.OptionSheet
import com.tiebapura.app.ui.component.SettingsSwitchRow
import com.tiebapura.app.ui.theme.BottomBarGap
import com.tiebapura.app.ui.theme.BottomShade
import com.tiebapura.app.ui.theme.GlassCapsule
import com.tiebapura.app.ui.theme.Motion
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberFormFactor
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PROFILE_PAGE_SIZE = 20
private const val ST_LOADING = 0
private const val ST_READY = 1
private const val ST_EMPTY = 2
private const val ST_ERROR = 3

private fun parsePostTs(raw: String): Long {
    val t = raw.trim()
    if (t.isEmpty()) return 0L
    t.toLongOrNull()?.let { return if (it < 100_000_000_000L) it * 1000 else it }
    return 0L
}

/**
 * 用户主页（M5 B3a，对齐鸿蒙 `pages/UserProfile.ets`）。
 *
 * - 顶栏：返回 44 / 仅帖子段显示排序 44 / 非本人：黑名单 44（已拉黑 danger）+ 关注胶囊（`+ 关注` / `已关注 ✓`）；
 * - Header：76 头像、昵称 18 Bold、`ID: xxx · ♂ · IP属地 xx`、简介 13 两行、`关注 N · 粉丝 N · 获赞 N`；
 * - 两段 `发布的帖子 / 关注的吧`：底部悬浮玻璃胶囊（高 74 / 圆角 37 / 宽 max(240, w-48) 大屏 400 封顶）+ BottomShade，
 *   对滑 320ms `Motion.SpringTranslate`（上游 springMotion(0.72,0.86)）、手势拖动 25% 或速度 700 提交、回弹 220ms、第二段懒加载；
 * - 帖子排序 2 项（`user_posts_sort_{uid}`）；关注乐观更新 + 失败回滚；取关确认；拉黑弹窗三开关（成功写 `blacklist_perm_{uid}` 并连带取关）。
 */
@Composable
fun UserProfileScreen(
    userId: String,
    userName: String,
    onBack: () -> Unit,
    onOpenThread: (ThreadOpenTarget) -> Unit,
    onOpenForum: (forumName: String, forumId: String) -> Unit,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val repo = remember { UserProfileRepository() }
    val postsRepo = remember { PersonalContentRepository() }
    val form = rememberFormFactor()
    val columns = remember(form) { form.listColumns(SettingsStore.columnModeOverride()) }
    val narrow = form.isWideBarDevice && columns > 1
    val uid = userId.trim()
    val isSelf = AuthManager.userId.isNotEmpty() && AuthManager.userId == uid
    val pageWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    val slopPx = with(density) { 12.dp.toPx() }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // ---- 资料 ----
    var profile by remember { mutableStateOf<UserProfileModel?>(null) }
    var profileLoading by remember { mutableStateOf(true) }
    var profileError by remember { mutableStateOf<String?>(null) }
    var isFollowed by remember { mutableStateOf(false) }
    var isBlocked by remember { mutableStateOf(false) }
    var followBusy by remember { mutableStateOf(false) }
    var blockBusy by remember { mutableStateOf(false) }
    var showUnfollow by remember { mutableStateOf(false) }
    var showBlock by remember { mutableStateOf(false) }
    var blockChat by remember { mutableStateOf(true) }
    var blockFollow by remember { mutableStateOf(true) }
    var blockInteract by remember { mutableStateOf(true) }

    // ---- 帖子段 ----
    var posts by remember { mutableStateOf<List<PersonalThreadItem>>(emptyList()) }
    var postsState by remember { mutableIntStateOf(ST_LOADING) }
    var postsError by remember { mutableStateOf("") }
    var postsPage by remember { mutableIntStateOf(1) }
    var postsHasMore by remember { mutableStateOf(false) }
    var postsLoadingMore by remember { mutableStateOf(false) }
    val postsToken = remember { intArrayOf(0) }
    var sortMode by remember { mutableIntStateOf(SettingsStore.userPostsSort(uid)) }
    var showSort by remember { mutableStateOf(false) }

    // ---- 关注的吧段 ----
    var likes by remember { mutableStateOf<List<UserLikeItem>>(emptyList()) }
    var likesState by remember { mutableIntStateOf(ST_LOADING) }
    var likesError by remember { mutableStateOf("") }
    var likesPage by remember { mutableIntStateOf(1) }
    var likesHasMore by remember { mutableStateOf(false) }
    var likesLoadingMore by remember { mutableStateOf(false) }
    var likesRequested by remember { mutableStateOf(false) }
    val likesToken = remember { intArrayOf(0) }

    // ---- 双页平移（0 = 帖子，1 = 关注的吧）----
    val pager = remember { Animatable(0f) }
    var activeTab by remember { mutableIntStateOf(0) }
    var animLock by remember { mutableStateOf(false) }
    var likesMounted by remember { mutableStateOf(false) }

    val postsGrid = rememberLazyStaggeredGridState()
    val likesGrid = rememberLazyStaggeredGridState()

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    val displayName = profile?.name?.ifEmpty { userName }?.ifEmpty { "贴吧用户" } ?: userName.ifEmpty { "贴吧用户" }

    // ------------------------------------------------------------ 数据加载

    suspend fun loadPostsFirst() {
        val myToken = ++postsToken[0]
        postsState = ST_LOADING
        postsPage = 1
        postsHasMore = false
        try {
            val list = postsRepo.fetchUserPosts(uid, 1)
            if (myToken != postsToken[0]) return
            posts = list
            postsHasMore = list.size >= PROFILE_PAGE_SIZE
            postsState = if (list.isNotEmpty()) ST_READY else ST_EMPTY
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (myToken != postsToken[0]) return
            postsError = e.message?.trim().orEmpty().ifEmpty { "帖子加载失败，请稍后重试" }
            postsState = ST_ERROR
        }
    }

    suspend fun loadPostsMore() {
        if (postsLoadingMore || !postsHasMore || postsState != ST_READY) return
        postsLoadingMore = true
        val myToken = postsToken[0]
        try {
            val next = postsPage + 1
            val list = postsRepo.fetchUserPosts(uid, next)
            if (myToken != postsToken[0]) return
            val seen = posts.mapTo(HashSet()) { it.tid }
            posts = posts + list.filter { seen.add(it.tid) }
            postsPage = next
            postsHasMore = list.size >= PROFILE_PAGE_SIZE
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (myToken == postsToken[0]) toast("更多帖子加载失败，请稍后重试")
        } finally {
            postsLoadingMore = false
        }
    }

    suspend fun loadLikesFirst() {
        val myToken = ++likesToken[0]
        likesRequested = true
        likesState = ST_LOADING
        likesPage = 1
        likesHasMore = false
        try {
            val result = repo.fetchUserLikeList(uid, 1, PROFILE_PAGE_SIZE)
            if (myToken != likesToken[0]) return
            likes = result.list
            likesHasMore = result.hasMore
            likesState = if (result.list.isNotEmpty()) ST_READY else ST_EMPTY
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (myToken != likesToken[0]) return
            likesError = e.message?.trim().orEmpty().ifEmpty { "关注的吧加载失败，请稍后重试" }
            likesState = ST_ERROR
        }
    }

    suspend fun loadLikesMore() {
        if (likesLoadingMore || !likesHasMore || likesState != ST_READY) return
        likesLoadingMore = true
        val myToken = likesToken[0]
        try {
            val next = likesPage + 1
            val result = repo.fetchUserLikeList(uid, next, PROFILE_PAGE_SIZE)
            if (myToken != likesToken[0]) return
            val seen = likes.mapTo(HashSet()) { it.forumId.ifEmpty { it.forumName } }
            likes = likes + result.list.filter { seen.add(it.forumId.ifEmpty { it.forumName }) }
            likesPage = next
            likesHasMore = result.hasMore
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (myToken == likesToken[0]) toast("更多关注的吧加载失败，请稍后重试")
        } finally {
            likesLoadingMore = false
        }
    }

    suspend fun loadProfile() {
        profileLoading = true
        profileError = null
        try {
            val p = repo.fetchProfile(uid)
            profile = p
            isFollowed = p.isFollowed
            profileLoading = false
            loadPostsFirst()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            profileError = e.message?.trim().orEmpty().ifEmpty { "用户资料加载失败，请稍后重试" }
            profileLoading = false
        }
    }

    LaunchedEffect(uid) {
        if (uid.isEmpty()) {
            profileLoading = false
            profileError = "缺少用户 ID，无法打开用户主页"
        } else {
            loadProfile()
        }
    }

    // 触底加载更多（距末尾 4 项内触发）
    LaunchedEffect(postsGrid) {
        snapshotFlow {
            val info = postsGrid.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to posts.size
        }.distinctUntilChanged().collect { (last, size) ->
            if (last >= 0 && size > 0 && last >= size - 3 && postsHasMore && !postsLoadingMore && postsState == ST_READY) {
                scope.launch { loadPostsMore() }
            }
        }
    }
    LaunchedEffect(likesGrid) {
        snapshotFlow {
            val info = likesGrid.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to likes.size
        }.distinctUntilChanged().collect { (last, size) ->
            if (last >= 0 && size > 0 && last >= size - 4 && likesHasMore && !likesLoadingMore && likesState == ST_READY) {
                scope.launch { loadLikesMore() }
            }
        }
    }

    // ------------------------------------------------------------ 关注 / 取关 / 拉黑

    fun requestToggleFollow() {
        if (!AuthManager.isLoggedIn) {
            toast("请先登录后再关注用户")
            return
        }
        if (isSelf || followBusy) return
        if (isFollowed) {
            showUnfollow = true
        } else {
            scope.launch {
                if (followBusy) return@launch
                followBusy = true
                val prev = isFollowed
                isFollowed = true
                try {
                    val ok = repo.followUser(profile?.portrait.orEmpty())
                    if (!ok) {
                        isFollowed = prev
                        toast("关注失败，请稍后重试")
                    } else {
                        UserProfileRepository.invalidate(uid)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        toast("关注成功")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    isFollowed = prev
                    toast(e.message ?: "关注失败，请稍后重试")
                } finally {
                    followBusy = false
                }
            }
        }
    }

    fun confirmUnfollow() {
        showUnfollow = false
        scope.launch {
            if (followBusy) return@launch
            followBusy = true
            val prev = isFollowed
            isFollowed = false
            try {
                val ok = repo.unfollowUser(profile?.portrait.orEmpty())
                if (!ok) {
                    isFollowed = prev
                    toast("取消关注失败，请稍后重试")
                } else {
                    UserProfileRepository.invalidate(uid)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    toast("已取消关注")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                isFollowed = prev
                toast(e.message ?: "取消关注失败，请稍后重试")
            } finally {
                followBusy = false
            }
        }
    }

    fun openBlockConfirm() {
        if (isBlocked) {
            toast("已加入黑名单")
            return
        }
        // 每次打开弹窗重置为全开（对齐官方 App 默认行为）
        blockChat = true
        blockFollow = true
        blockInteract = true
        showBlock = true
    }

    fun confirmBlock() {
        scope.launch {
            if (blockBusy) return@launch
            blockBusy = true
            try {
                val ok = repo.blockUser(
                    userId = uid,
                    follow = blockFollow,
                    interact = blockInteract,
                    chat = blockChat,
                )
                if (!ok) {
                    toast("拉黑失败，请稍后重试")
                    return@launch
                }
                isBlocked = true
                showBlock = false
                UserProfileRepository.invalidate(uid)
                // 拉黑连带自动取消关注（跟随贴吧云端行为；取关失败仅本地态更新）
                if (isFollowed) {
                    isFollowed = false
                    runCatching { repo.unfollowUser(profile?.portrait.orEmpty()) }
                }
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                toast("已加入黑名单")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.message ?: "拉黑失败，请稍后重试")
            } finally {
                blockBusy = false
            }
        }
    }

    // ------------------------------------------------------------ Tab 切换

    fun ensureLikesRequested() {
        likesMounted = true
        if (!likesRequested) scope.launch { loadLikesFirst() }
    }

    fun animateToTab(target: Int, durationMs: Int) {
        animLock = true
        if (target == 1) ensureLikesRequested()
        activeTab = target
        scope.launch {
            pager.animateTo(target.toFloat(), tween(durationMs, easing = Motion.SpringTranslate))
            animLock = false
        }
    }

    fun switchTab(target: Int) {
        if (target == activeTab || animLock) return
        animateToTab(target, 320)
    }

    val sortedPosts = remember(posts, sortMode) {
        val asc = posts.sortedWith(compareBy<PersonalThreadItem> { parsePostTs(it.createTime) })
        if (sortMode == 0) asc.asReversed() else asc
    }
    val progress by rememberMaterialProgress(if (activeTab == 0) postsGrid else likesGrid)

    Box(Modifier.fillMaxSize()) {
        PageShell(
            progress = progress,
            background = colors.bg,
            bottomBarHeight = 0.dp,
            bottomBarGap = 0.dp,
            topBar = { p, bd, materialHeight ->
                ProgressiveTopBarMaterial(
                    progress = p,
                    backdrop = bd,
                    height = materialHeight,
                ) {
                    // 与 TpTopBar 同构：Column 吃状态栏 inset，Row 固定 44dp 贴状态栏下方。
                    // 不能在大块材质高度（statusTop+44+8+40）里 fillMaxSize + CenterVertically，
                    // 否则按钮会被按整块材质高度居中、整体下沉约 24dp。
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .padding(horizontal = Spacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ProfileRoundButton(TpIcons.Back, "返回", colors.textPrimary) { onBack() }
                            Spacer(Modifier.weight(1f))
                            if (activeTab == 0) {
                                ProfileRoundButton(TpIcons.Sort, "排序", colors.textPrimary) { showSort = true }
                                Spacer(Modifier.width(Spacing.sm))
                            }
                            if (!isSelf) {
                                ProfileRoundButton(
                                    TpIcons.Shield,
                                    if (isBlocked) "已加入黑名单" else "加入黑名单",
                                    if (isBlocked) colors.danger else colors.textPrimary,
                                ) { openBlockConfirm() }
                                Spacer(Modifier.width(Spacing.sm))
                                // 关注胶囊（未关注：中性底 + 主文字；已关注：品牌浅底 + 品牌字）
                                Box(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .background(
                                            if (isFollowed) colors.brandBg else colors.bgElevated,
                                            CircleShape,
                                        )
                                        .tpClickable(CircleShape) { requestToggleFollow() }
                                        .padding(horizontal = 20.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        if (isFollowed) "已关注 ✓" else "+ 关注",
                                        fontSize = fs(14),
                                        fontWeight = FontWeight.Medium,
                                        color = if (isFollowed) colors.brand else colors.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = { _, bd ->
                ProfileSegBar(
                    backdrop = bd,
                    activeTab = activeTab,
                    navBottom = navBottom,
                    onSelect = { switchTab(it) },
                )
            },
        ) { padding ->
            val contentTop = padding.calculateTopPadding()
            val contentBottom = padding.calculateBottomPadding() + 74.dp + BottomBarGap + 24.dp
            when {
                profileLoading -> ProfileCenterState { CircularProgressIndicator(Modifier.size(28.dp), color = colors.brand, strokeWidth = 3.dp); Spacer(Modifier.height(Spacing.md)); Text("正在加载用户资料...", fontSize = fs(13), color = colors.textSecondary) }
                profileError != null -> ProfileCenterState {
                    Text(profileError!!, fontSize = fs(14), color = colors.textSecondary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(Spacing.md))
                    ProfilePillButton("重试", colors.brand) { scope.launch { loadProfile() } }
                }
                else -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val tracker = VelocityTracker()
                                tracker.addPosition(down.uptimeMillis, down.position)
                                var dragging = false
                                var last = down
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!dragging) {
                                        val dx = change.position.x - down.position.x
                                        val dy = change.position.y - down.position.y
                                        if (abs(dx) > slopPx && abs(dx) > abs(dy)) {
                                            dragging = !animLock
                                        } else if (abs(dy) > slopPx) {
                                            // 纵向为主：让位给列表滚动，本次手势不参与切段
                                            break
                                        }
                                    }
                                    if (dragging) {
                                        change.consume()
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        val deltaPages = (change.position.x - last.position.x) / size.width
                                        val cur = pager.value
                                        var next = cur + deltaPages
                                        // 边缘阻尼：已在最外侧仍向外拖只跟 35% 行程
                                        if ((activeTab == 0 && next < 0f) || (activeTab == 1 && next > 1f)) {
                                            next = cur + deltaPages * 0.35f
                                        }
                                        val clamped = next.coerceIn(-0.35f, 1.35f)
                                        scope.launch { pager.snapTo(clamped) }
                                    }
                                    last = change
                                    if (!change.pressed) break
                                }
                                if (dragging) {
                                    val v = tracker.calculateVelocity().x
                                    val delta = pager.value - activeTab
                                    val target = when {
                                        delta <= -0.25f || v <= -700f -> activeTab + 1
                                        delta >= 0.25f || v >= 700f -> activeTab - 1
                                        else -> activeTab
                                    }.coerceIn(0, 1)
                                    if (target == activeTab) {
                                        // 未达阈值 / 方向越界 → 回弹归位
                                        scope.launch {
                                            pager.animateTo(activeTab.toFloat(), tween(220, easing = Motion.SpringTranslate))
                                        }
                                    } else {
                                        animateToTab(target, 320)
                                    }
                                }
                            }
                        },
                ) {
                    // 帖子页（常驻；隐藏时保留滚动位置）
                    Box(
                        Modifier
                            .fillMaxSize()
                            .offset { IntOffset((-pager.value * pageWidthPx).roundToInt(), 0) },
                    ) {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(columns),
                            state = postsGrid,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = Spacing.lg,
                                end = Spacing.lg,
                                top = contentTop + Spacing.md,
                                bottom = contentBottom,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                            verticalItemSpacing = Spacing.md,
                        ) {
                            item(span = StaggeredGridItemSpan.FullLine) {
                                ProfileHeader(profile = profile, fallbackName = displayName)
                            }
                            when (postsState) {
                                ST_LOADING -> item(span = StaggeredGridItemSpan.FullLine) {
                                    ProfileInlineState {
                                        CircularProgressIndicator(Modifier.size(26.dp), color = colors.brand, strokeWidth = 3.dp)
                                    }
                                }
                                ST_ERROR -> item(span = StaggeredGridItemSpan.FullLine) {
                                    ProfileInlineState {
                                        Text(postsError, fontSize = fs(14), color = colors.textSecondary, textAlign = TextAlign.Center)
                                        Spacer(Modifier.height(Spacing.md))
                                        ProfilePillButton("重试", colors.brand) { scope.launch { loadPostsFirst() } }
                                    }
                                }
                                ST_EMPTY -> item(span = StaggeredGridItemSpan.FullLine) {
                                    ProfileInlineState {
                                        Text("还没有发布过主题帖", fontSize = fs(14), color = colors.textTertiary)
                                    }
                                }
                            }
                            items(sortedPosts, key = { "${it.tid}_${it.id}" }) { item ->
                                PersonalContentCard(
                                    item = item,
                                    isHistory = false,
                                    narrow = narrow,
                                    onClick = {
                                        val tidLong = item.tid.toLongOrNull()
                                        if (tidLong == null || tidLong <= 0) {
                                            toast("帖子信息异常，无法打开")
                                        } else {
                                            scope.launch {
                                                ThreadDetailRepository.shared.prefetchThreadDetail(
                                                    tidLong,
                                                    item.forumId.toLongOrNull() ?: 0L,
                                                )
                                            }
                                            onOpenThread(
                                                ThreadOpenTarget(
                                                    tid = tidLong,
                                                    forumName = item.forumName,
                                                    forumId = item.forumId,
                                                ),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // 关注的吧页（懒加载；首次切段/拖拽时挂载）
                    if (likesMounted) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .offset { IntOffset(((1f - pager.value) * pageWidthPx).roundToInt(), 0) },
                        ) {
                            LazyVerticalStaggeredGrid(
                                columns = StaggeredGridCells.Fixed(columns),
                                state = likesGrid,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = Spacing.lg,
                                    end = Spacing.lg,
                                    top = contentTop + Spacing.sm,
                                    bottom = contentBottom,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                                verticalItemSpacing = Spacing.md,
                            ) {
                                when (likesState) {
                                    ST_LOADING -> item(span = StaggeredGridItemSpan.FullLine) {
                                        ProfileInlineState {
                                            CircularProgressIndicator(Modifier.size(26.dp), color = colors.brand, strokeWidth = 3.dp)
                                        }
                                    }
                                    ST_ERROR -> item(span = StaggeredGridItemSpan.FullLine) {
                                        ProfileInlineState {
                                            Text(likesError, fontSize = fs(14), color = colors.textSecondary, textAlign = TextAlign.Center)
                                            Spacer(Modifier.height(Spacing.md))
                                            ProfilePillButton("重试", colors.brand) { scope.launch { loadLikesFirst() } }
                                        }
                                    }
                                    ST_EMPTY -> item(span = StaggeredGridItemSpan.FullLine) {
                                        ProfileInlineState {
                                            Text("对方隐藏了关注的吧信息", fontSize = fs(14), color = colors.textTertiary)
                                        }
                                    }
                                }
                                items(likes, key = { it.forumId.ifEmpty { it.forumName } }) { item ->
                                    ProfileLikeCard(
                                        item = item,
                                        onClick = {
                                            ThreadListPrefetch.start(item.forumName)
                                            onOpenForum(item.forumName, item.forumId)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 帖子排序菜单（页内覆盖层，2 项）
        if (showSort) {
            OptionSheet(
                title = "帖子排序",
                options = listOf(
                    "最新时间" to "按发布时间倒序",
                    "最早时间" to "按发布时间正序",
                ),
                selectedIndex = sortMode,
                onSelect = { idx ->
                    if (idx != sortMode) {
                        sortMode = if (idx == 1) 1 else 0
                        SettingsStore.setUserPostsSort(uid, sortMode)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        toast(if (sortMode == 0) "已切换为最新时间" else "已切换为最早时间")
                    }
                },
                onDismiss = { showSort = false },
            )
        }

        // 取消关注确认（已关注再点击，防误触）
        if (showUnfollow) {
            ConfirmDialog(
                title = "取消关注",
                message = "取消关注「$displayName」？",
                confirmText = "取消关注",
                danger = false,
                onConfirm = { confirmUnfollow() },
                onDismiss = { showUnfollow = false },
            )
        }

        // 拉黑确认弹窗（危险操作；三个精细化开关）
        if (showBlock) {
            ProfileBlockOverlay(
                name = displayName,
                chat = blockChat,
                follow = blockFollow,
                interact = blockInteract,
                busy = blockBusy,
                onChat = { blockChat = it },
                onFollow = { blockFollow = it },
                onInteract = { blockInteract = it },
                onCancel = { showBlock = false },
                onConfirm = { confirmBlock() },
            )
        }
    }
}

// ---------------------------------------------------------------- 组件

@Composable
private fun ProfileRoundButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    SolidSurface(
        modifier = Modifier.size(44.dp).tpClickable(CircleShape) { onClick() },
        shape = CircleShape,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, description, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

/** 底部悬浮分段胶囊（对齐鸿蒙 BottomSegTabs：高 74 / 圆角 37 / 宽 max(240, w-48) 大屏 400 封顶 + BottomShade） */
@Composable
private fun ProfileSegBar(
    backdrop: Backdrop?,
    activeTab: Int,
    navBottom: Dp,
    onSelect: (Int) -> Unit,
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val pillWidth = minOf((screenWidth - 48).dp, 400.dp).coerceAtLeast(240.dp)
    Box(
        modifier = Modifier.fillMaxWidth().padding(bottom = navBottom + BottomBarGap),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // 不叠 BottomShade：底色渐变条会在胶囊上方盖出一层白色渐变（真机反馈），内容被洗白；
        // 胶囊本身是真玻璃采样（内容从胶囊下穿过），不需要额外遮罩。
        GlassCapsule(
            backdrop = backdrop,
            modifier = Modifier.width(pillWidth).height(74.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ProfileSegButton(
                    label = "发布的帖子",
                    icon = TpIcons.Message,
                    active = activeTab == 0,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(0) },
                )
                ProfileSegButton(
                    label = "关注的吧",
                    icon = TpIcons.Heart,
                    active = activeTab == 1,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(1) },
                )
            }
        }
    }
}

@Composable
private fun ProfileSegButton(
    label: String,
    icon: ImageVector,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    Column(
        modifier = modifier
            .height(62.dp)
            .tpClickable(RoundedCornerShape(31.dp)) { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            label,
            tint = if (active) colors.brand else colors.textPrimary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = fs(13),
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) colors.brand else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Header：76 头像 / 昵称 18 Bold / `ID: xxx · ♂ · IP属地 xx` 13 / 简介 13 两行 / 关注·粉丝·获赞 13 */
@Composable
private fun ProfileHeader(profile: UserProfileModel?, fallbackName: String) {
    val colors = TpTheme.colors
    val name = profile?.name?.ifEmpty { fallbackName } ?: fallbackName
    val metaParts = ArrayList<String>()
    metaParts.add("ID: ${profile?.userId ?: ""}")
    val sex = profile?.sex ?: 0
    if (sex == 1) metaParts.add("♂") else if (sex == 2) metaParts.add("♀")
    if (!profile?.ip.isNullOrEmpty()) metaParts.add("IP属地 ${profile!!.ip}")
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        AccountAvatar(url = profile?.avatar.orEmpty(), name = name, size = 76.dp)
        Text(
            name,
            fontSize = fs(18),
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            metaParts.joinToString(" · "),
            fontSize = fs(13),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        val intro = profile?.intro.orEmpty()
        if (intro.isNotEmpty()) {
            Text(
                intro,
                fontSize = fs(13),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("关注 ${profile?.concernNum ?: 0}", fontSize = fs(13), color = colors.textPrimary)
            Text("  ·  ", fontSize = fs(13), color = colors.textTertiary)
            Text("粉丝 ${profile?.fansNum ?: 0}", fontSize = fs(13), color = colors.textPrimary)
            Text("  ·  ", fontSize = fs(13), color = colors.textTertiary)
            Text("获赞 ${profile?.agreeNum ?: 0}", fontSize = fs(13), color = colors.textPrimary)
        }
    }
}

/** 关注的吧卡片（对齐鸿蒙 LikeCard）：48 头像圆角 12 / 吧名 16 / 简介或 `N 个帖子` / chevron / 圆角 26 */
@Composable
private fun ProfileLikeCard(item: UserLikeItem, onClick: () -> Unit) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .tpClickable(RoundedCornerShape(Radius.card)) { onClick() }
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.brandBg),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                item.forumName.take(1).ifEmpty { "吧" },
                fontSize = fs(20),
                fontWeight = FontWeight.Bold,
                color = colors.brand,
            )
            if (item.avatar.isNotEmpty()) {
                com.tiebapura.app.ui.component.TpAsyncImage(
                    url = item.avatar,
                    contentDescription = item.forumName,
                    targetWidth = 48.dp,
                    allowPlaceholder = true,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                    fallback = {},
                )
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                item.forumName,
                fontSize = fs(16),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.intro.isNotEmpty()) {
                Text(
                    item.intro,
                    fontSize = fs(13),
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    if (item.postCount > 0) "${item.postCount} 个帖子" else "贴吧",
                    fontSize = fs(13),
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }
        }
        Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ProfileCenterState(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun ProfileInlineState(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun ProfilePillButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .background(color, RoundedCornerShape(19.dp))
            .tpClickable(RoundedCornerShape(19.dp)) { onClick() }
            .padding(horizontal = Spacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = fs(14), color = Color.White, fontWeight = FontWeight.Medium)
    }
}

/** 拉黑确认（页内覆盖层；危险操作红色标题 + 三开关 + 取消/加入黑名单） */
@Composable
private fun ProfileBlockOverlay(
    name: String,
    chat: Boolean,
    follow: Boolean,
    interact: Boolean,
    busy: Boolean,
    onChat: (Boolean) -> Unit,
    onFollow: (Boolean) -> Unit,
    onInteract: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
            .background(Color.Black.copy(alpha = 0.06f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCancel() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 200.dp, max = 400.dp)
                .fillMaxWidth()
                .background(colors.bgElevated, RoundedCornerShape(32.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { }
                .padding(Spacing.lg),
        ) {
            Text(
                "加入黑名单",
                fontSize = fs(17),
                fontWeight = FontWeight.Medium,
                color = colors.danger,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "确定将「$name」加入黑名单吗？可分别设置禁止私信、关注与互动。",
                fontSize = fs(13),
                color = colors.textSecondary,
                lineHeight = fs(18),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Spacing.xs))
            SettingsSwitchRow("禁止私信", "开启后对方无法给你发私信", checked = chat, onCheckedChange = onChat)
            SettingsSwitchRow("禁止关注", "开启后对方无法关注你", checked = follow, onCheckedChange = onFollow)
            SettingsSwitchRow("禁止互动", "开启后对方无法评论、点赞、转发、@你", checked = interact, onCheckedChange = onInteract)
            Spacer(Modifier.height(Spacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(colors.bgCard, RoundedCornerShape(22.dp))
                        .tpClickable(RoundedCornerShape(22.dp)) { onCancel() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", fontSize = fs(15), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(colors.danger, RoundedCornerShape(22.dp))
                        .tpClickable(RoundedCornerShape(22.dp)) { onConfirm() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (busy) "处理中..." else "加入黑名单",
                        fontSize = fs(15),
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
            }
        }
    }
}
