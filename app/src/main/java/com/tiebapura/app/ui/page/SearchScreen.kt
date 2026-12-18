package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.repository.ForumItem
import com.tiebapura.app.data.repository.ForumSearchRepository
import com.tiebapura.app.data.repository.GlobalPostResult
import com.tiebapura.app.data.repository.GlobalThreadSearchRepository
import com.tiebapura.app.data.repository.GlobalUserResult
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.data.repository.UserSearchRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.TpAsyncImage
import com.tiebapura.app.ui.theme.BottomBarGap
import com.tiebapura.app.ui.theme.GlassCapsule
import com.tiebapura.app.ui.theme.Motion
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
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
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private const val WS_STALLED_LIMIT = 3
private const val WS_PAGE_SIZE = 20
private val WS_MODULE_LABELS = listOf("搜吧", "搜贴", "搜人")

private val WS_AVATAR_COLORS = listOf(
    Color(0xFF3173FF), Color(0xFF8A5CF6), Color(0xFF2CB883), Color(0xFFF0576B),
    Color(0xFFFF9F0A), Color(0xFF37A2FF), Color(0xFF7C62FF), Color(0xFFFF6FB4),
)

private fun searchFormatAgo(ts: Long): String {
    if (ts <= 0) return ""
    val now = System.currentTimeMillis() / 1000
    val diff = now - ts
    if (diff < 60) return "刚刚"
    if (diff < 3600) return "${diff / 60}分钟前"
    if (diff < 86400) return "${diff / 3600}小时前"
    if (diff < 86400 * 7) return "${diff / 86400}天前"
    val cal = Calendar.getInstance().apply { timeInMillis = ts * 1000 }
    val nowCal = Calendar.getInstance()
    val mo = cal.get(Calendar.MONTH) + 1
    val dd = String.format(Locale.US, "%02d", cal.get(Calendar.DAY_OF_MONTH))
    return if (cal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)) {
        "${mo}月${dd}日"
    } else {
        "${cal.get(Calendar.YEAR)}-${String.format(Locale.US, "%02d", mo)}-$dd"
    }
}

private fun searchFormatCount(num: Int): String {
    if (num <= 0) return ""
    if (num >= 100_000_000) {
        val v = String.format(Locale.US, "%.1f", num / 100_000_000.0)
        return "${v.removeSuffix(".0")}亿"
    }
    if (num >= 10_000) {
        val v = String.format(Locale.US, "%.1f", num / 10_000.0)
        return "${v.removeSuffix(".0")}万"
    }
    return num.toString()
}

/**
 * 全站搜索（M5 B5，对齐鸿蒙 `pages/Search.ets`）。
 *
 * - 顶栏：返回 36 + 玻璃搜索框 40（占位 `搜索贴吧 · 帖子 · 用户`、清除钮）+ 搜索钮 36；`ImeAction.Search`；
 *   单次干净聚焦（一次 requestFocus + keyboard.show，不做 hide→show 循环）+ 整页 `imePadding()`；空词 toast `请输入要搜索的内容`；
 * - 底部悬浮模块胶囊：搜吧 / 搜贴 / 搜人（图标 22 + 文字 11，高 74 / 圆角 37 / 宽 `max(240, w-48)` 大屏 400 封顶，
 *   采样 `PageShell` backdrop、不叠 BottomShade）；模块切换整屏对滑 320ms `Motion.SpringTranslate`（锁 420ms 防连点）；
 * - 三模块独立状态 + 请求代际 token：搜吧 `ForumSearchRepository`、搜贴 `GlobalThreadSearchRepository`
 *   （`c/s/searchpost` 不带 kw + `only_thread=1`）、搜人 `UserSearchRepository`；
 * - 引导态（大放大镜 + `搜索整个百度贴吧` + `输入关键词，一站式搜吧 · 搜贴 · 搜人`）；
 * - 分组标题 `推荐 / 相关吧 / 用户`；卡片 `ForumExactCard` / `ForumRowCard` / `PostCard` / `UserExactCard` / `UserRowCard`；
 *   页脚三态（`加载中...` / `上拉加载更多` / `— 没有更多了 —`）；空态 `没有找到相关贴吧/帖子/用户`；
 *   `正在搜索...` 加载态、错误重试；列数 `listColumns()` 瀑布流；连续空页 3 次判到底；
 * - 点击去向：吧 → 进吧 `ThreadList`；贴 → 预取 + 详情；人 → 用户主页。搜索历史不做。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenForum: (forumName: String, forumId: String) -> Unit,
    onOpenThread: (ThreadOpenTarget) -> Unit,
    onOpenUser: (userId: String, userName: String) -> Unit,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val form = rememberFormFactor()
    val columns = remember(form) { form.listColumns(SettingsStore.columnModeOverride()) }
    val configuration = LocalConfiguration.current
    val pageWidthPx = with(LocalDensity.current) { configuration.screenWidthDp.dp.toPx() }

    val forumRepo = remember { ForumSearchRepository() }
    val postRepo = remember { GlobalThreadSearchRepository() }
    val userRepo = remember { UserSearchRepository() }

    var keyword by remember { mutableStateOf("") }
    var searchedOnce by remember { mutableStateOf(false) }
    var activeModule by remember { mutableIntStateOf(0) }
    var prevModule by remember { mutableIntStateOf(-1) }
    val modulePager = remember { androidx.compose.animation.core.Animatable(0f) }
    var animLock by remember { mutableStateOf(false) }

    // ---- 搜吧（module 0）----
    var forumExact by remember { mutableStateOf<ForumItem?>(null) }
    var forumList by remember { mutableStateOf<List<ForumItem>>(emptyList()) }
    var forumHasMore by remember { mutableStateOf(false) }
    var forumPage by remember { mutableIntStateOf(0) }
    var forumLoadedKw by remember { mutableStateOf("") }
    var forumLoading by remember { mutableStateOf(false) }
    var forumLoadingMore by remember { mutableStateOf(false) }
    var forumError by remember { mutableStateOf("") }
    var forumStalled by remember { mutableIntStateOf(0) }
    val forumToken = remember { intArrayOf(0) }

    // ---- 搜贴（module 1）----
    var postList by remember { mutableStateOf<List<GlobalPostResult>>(emptyList()) }
    var postHasMore by remember { mutableStateOf(false) }
    var postPage by remember { mutableIntStateOf(0) }
    var postLoadedKw by remember { mutableStateOf("") }
    var postLoading by remember { mutableStateOf(false) }
    var postLoadingMore by remember { mutableStateOf(false) }
    var postError by remember { mutableStateOf("") }
    var postStalled by remember { mutableIntStateOf(0) }
    val postToken = remember { intArrayOf(0) }

    // ---- 搜人（module 2）----
    var userExact by remember { mutableStateOf<GlobalUserResult?>(null) }
    var userList by remember { mutableStateOf<List<GlobalUserResult>>(emptyList()) }
    var userHasMore by remember { mutableStateOf(false) }
    var userPage by remember { mutableIntStateOf(0) }
    var userLoadedKw by remember { mutableStateOf("") }
    var userLoading by remember { mutableStateOf(false) }
    var userLoadingMore by remember { mutableStateOf(false) }
    var userError by remember { mutableStateOf("") }
    var userStalled by remember { mutableIntStateOf(0) }
    val userToken = remember { intArrayOf(0) }

    val forumGrid = rememberLazyStaggeredGridState()
    val postGrid = rememberLazyStaggeredGridState()
    val userGrid = rememberLazyStaggeredGridState()
    val progress by rememberMaterialProgress(
        if (activeModule == 0) forumGrid else if (activeModule == 1) postGrid else userGrid,
    )
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    // 单次干净聚焦：进入搜索页聚焦一次 + 弹键盘（不做 hide→show 循环）
    LaunchedEffect(Unit) {
        delay(150)
        runCatching { focusRequester.requestFocus() }
        runCatching { keyboard?.show() }
    }

    fun hasData(module: Int, kw: String): Boolean = when (module) {
        0 -> forumLoadedKw == kw && (forumExact != null || forumList.isNotEmpty())
        1 -> postLoadedKw == kw && postList.isNotEmpty()
        else -> userLoadedKw == kw && (userExact != null || userList.isNotEmpty())
    }

    fun runSearch(module: Int, kw: String, loadMore: Boolean) {
        val token = when (module) { 0 -> forumToken; 1 -> postToken; else -> userToken }
        val myToken = if (loadMore) token[0] else ++token[0]
        val nextPage = when (module) {
            0 -> if (loadMore) forumPage + 1 else 1
            1 -> if (loadMore) postPage + 1 else 1
            else -> if (loadMore) userPage + 1 else 1
        }
        if (!loadMore) {
            when (module) {
                0 -> { forumExact = null; forumList = emptyList(); forumHasMore = false; forumPage = 0; forumLoadingMore = false; forumStalled = 0; forumError = ""; forumLoading = true }
                1 -> { postList = emptyList(); postHasMore = false; postPage = 0; postLoadingMore = false; postStalled = 0; postError = ""; postLoading = true }
                else -> { userExact = null; userList = emptyList(); userHasMore = false; userPage = 0; userLoadingMore = false; userStalled = 0; userError = ""; userLoading = true }
            }
        } else {
            when (module) {
                0 -> forumLoadingMore = true
                1 -> postLoadingMore = true
                else -> userLoadingMore = true
            }
        }
        scope.launch {
            try {
                when (module) {
                    0 -> {
                        val res = forumRepo.searchForum(kw, nextPage, WS_PAGE_SIZE)
                        if (myToken != forumToken[0]) return@launch
                        if (loadMore) {
                            val merged = forumList + res.list
                            forumStalled = if (merged.size > forumList.size) 0 else forumStalled + 1
                            forumList = merged
                            forumHasMore = res.hasMore && forumStalled < WS_STALLED_LIMIT
                            forumPage = nextPage
                        } else {
                            forumExact = res.exact
                            forumList = res.list
                            forumHasMore = res.hasMore
                            forumPage = nextPage
                        }
                        forumLoadedKw = kw
                        forumLoadingMore = false
                        forumLoading = false
                    }
                    1 -> {
                        val res = postRepo.searchPostGlobal(kw, nextPage, WS_PAGE_SIZE)
                        if (myToken != postToken[0]) return@launch
                        if (loadMore) {
                            val merged = postList + res.list
                            postStalled = if (merged.size > postList.size) 0 else postStalled + 1
                            postList = merged
                            postHasMore = res.hasMore && postStalled < WS_STALLED_LIMIT
                            postPage = nextPage
                        } else {
                            postList = res.list
                            postHasMore = res.hasMore
                            postPage = nextPage
                        }
                        postLoadedKw = kw
                        postLoadingMore = false
                        postLoading = false
                    }
                    else -> {
                        val res = userRepo.searchUserGlobal(kw, nextPage, WS_PAGE_SIZE)
                        if (myToken != userToken[0]) return@launch
                        if (loadMore) {
                            val merged = userList + res.list
                            userStalled = if (merged.size > userList.size) 0 else userStalled + 1
                            userList = merged
                            userHasMore = res.hasMore && userStalled < WS_STALLED_LIMIT
                            userPage = nextPage
                        } else {
                            userExact = res.exact
                            userList = res.list
                            userHasMore = res.hasMore
                            userPage = nextPage
                        }
                        userLoadedKw = kw
                        userLoadingMore = false
                        userLoading = false
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (myToken != token[0]) return@launch
                val msg = e.message?.trim().orEmpty().ifEmpty { "搜索失败，请稍后重试" }
                if (loadMore) {
                    when (module) {
                        0 -> forumLoadingMore = false
                        1 -> postLoadingMore = false
                        else -> userLoadingMore = false
                    }
                    toast(msg)
                } else {
                    when (module) {
                        0 -> { forumLoading = false; forumError = msg }
                        1 -> { postLoading = false; postError = msg }
                        else -> { userLoading = false; userError = msg }
                    }
                }
            }
        }
    }

    fun submitSearch() {
        val kw = keyword.trim()
        if (kw.isEmpty()) {
            toast("请输入要搜索的内容")
            return
        }
        searchedOnce = true
        if (!hasData(activeModule, kw)) runSearch(activeModule, kw, loadMore = false)
    }

    fun switchModule(index: Int) {
        if (index == activeModule || animLock) return
        animLock = true
        prevModule = activeModule
        activeModule = index
        scope.launch {
            modulePager.animateTo(index.toFloat(), androidx.compose.animation.core.tween(320, easing = Motion.SpringTranslate))
            delay(100)
            prevModule = -1
            animLock = false
        }
        val kw = keyword.trim()
        if (kw.isNotEmpty()) {
            // 引导态下直接点模块页签也视为「已发起搜索」（对齐上游）
            searchedOnce = true
            if (!hasData(index, kw)) runSearch(index, kw, loadMore = false)
        }
    }

    fun loadMoreIfNeeded(module: Int, lastVisible: Int, size: Int) {
        if (lastVisible < 0 || size == 0 || lastVisible < size - 3) return
        val kw = keyword.trim()
        if (kw.isEmpty()) return
        when (module) {
            0 -> if (kw == forumLoadedKw && forumHasMore && !forumLoadingMore && forumError.isEmpty()) runSearch(0, kw, true)
            1 -> if (kw == postLoadedKw && postHasMore && !postLoadingMore && postError.isEmpty()) runSearch(1, kw, true)
            else -> if (kw == userLoadedKw && userHasMore && !userLoadingMore && userError.isEmpty()) runSearch(2, kw, true)
        }
    }

    fun openForumItem(item: ForumItem) {
        ThreadListPrefetch.start(item.forumName)
        onOpenForum(item.forumName, item.forumId)
    }

    fun openPostItem(item: GlobalPostResult) {
        val tid = item.tid
        if (tid <= 0) {
            toast("帖子信息异常，无法打开")
            return
        }
        scope.launch { ThreadDetailRepository.shared.prefetchThreadDetail(tid, item.forumId.toLongOrNull() ?: 0L) }
        onOpenThread(ThreadOpenTarget(tid = tid, forumName = item.forumName, forumId = item.forumId))
    }

    fun openUserItem(item: GlobalUserResult) {
        val show = item.showName.ifEmpty { item.userName }
        if (item.userId.isEmpty()) {
            toast("用户信息暂不可用")
            return
        }
        onOpenUser(item.userId, show)
    }

    PageShell(
        progress = progress,
        background = colors.bg,
        bottomBarHeight = 0.dp,
        bottomBarGap = 0.dp,
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = { p, bd, materialHeight ->
            ProgressiveTopBarMaterial(progress = p, backdrop = bd, height = materialHeight) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 返回 36 圆钮
                        SolidSurface(
                            modifier = Modifier.size(36.dp).tpClickable(CircleShape) { onBack() },
                            shape = CircleShape,
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(TpIcons.Back, "返回", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        // 玻璃搜索框 40（内含清除钮）
                        SolidSurface(
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(20.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicTextField(
                                    value = keyword,
                                    onValueChange = { keyword = it },
                                    singleLine = true,
                                    textStyle = TextStyle(fontSize = fs(15), color = colors.textPrimary),
                                    cursorBrush = SolidColor(colors.brand),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                                    decorationBox = { inner ->
                                        Box(contentAlignment = Alignment.CenterStart) {
                                            if (keyword.isEmpty()) {
                                                Text(
                                                    "搜索贴吧 · 帖子 · 用户",
                                                    fontSize = fs(14),
                                                    color = colors.textTertiary,
                                                    maxLines = 1,
                                                )
                                            }
                                            inner()
                                        }
                                    },
                                )
                                if (keyword.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .background(colors.textSecondary.copy(alpha = 0.14f), CircleShape)
                                            .tpClickable(CircleShape) { keyword = "" },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(TpIcons.Close, "清除", tint = colors.textSecondary, modifier = Modifier.size(10.dp))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        // 搜索钮 36 圆钮
                        SolidSurface(
                            modifier = Modifier.size(36.dp).tpClickable(CircleShape) { submitSearch() },
                            shape = CircleShape,
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(TpIcons.Search, "搜索", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        },
        bottomBar = { _, bd ->
            SearchModuleBar(
                backdrop = bd,
                activeModule = activeModule,
                navBottom = navBottom,
                screenWidthDp = configuration.screenWidthDp,
                onSelect = { switchModule(it) },
            )
        },
    ) { padding ->
        val contentTop = padding.calculateTopPadding()
        val contentBottom = padding.calculateBottomPadding() + 74.dp + BottomBarGap + 16.dp
        Box(Modifier.fillMaxSize()) {
            if (!searchedOnce) {
                SearchGuide(Modifier.fillMaxSize().padding(top = contentTop))
            } else {
                Box(Modifier.fillMaxSize().clipToBounds()) {
                    for (m in 0..2) {
                        if (m != activeModule && m != prevModule) continue
                        androidx.compose.runtime.key(m) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .offsetX { ((m - modulePager.value) * pageWidthPx).roundToInt() },
                            ) {
                                when (m) {
                                    0 -> SearchForumBody(
                                        exact = forumExact,
                                        list = forumList,
                                        hasMore = forumHasMore,
                                        loading = forumLoading,
                                        loadingMore = forumLoadingMore,
                                        error = forumError,
                                        gridState = forumGrid,
                                        columns = columns,
                                        contentTop = contentTop,
                                        contentBottom = contentBottom,
                                        onRetry = { submitSearch() },
                                        onLoadMore = {
                                            val size = forumList.size
                                            loadMoreIfNeeded(0, size - 1, size)
                                        },
                                        onOpenForum = { openForumItem(it) },
                                    )
                                    1 -> SearchPostBody(
                                        list = postList,
                                        hasMore = postHasMore,
                                        loading = postLoading,
                                        loadingMore = postLoadingMore,
                                        error = postError,
                                        gridState = postGrid,
                                        columns = columns,
                                        contentTop = contentTop,
                                        contentBottom = contentBottom,
                                        onRetry = { submitSearch() },
                                        onLoadMore = {
                                            val size = postList.size
                                            loadMoreIfNeeded(1, size - 1, size)
                                        },
                                        onOpenPost = { openPostItem(it) },
                                    )
                                    else -> SearchUserBody(
                                        exact = userExact,
                                        list = userList,
                                        hasMore = userHasMore,
                                        loading = userLoading,
                                        loadingMore = userLoadingMore,
                                        error = userError,
                                        gridState = userGrid,
                                        columns = columns,
                                        contentTop = contentTop,
                                        contentBottom = contentBottom,
                                        onRetry = { submitSearch() },
                                        onLoadMore = {
                                            val size = userList.size
                                            loadMoreIfNeeded(2, size - 1, size)
                                        },
                                        onOpenUser = { openUserItem(it) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 布局辅助

/** 仅读取动画值做横向位移（读 Animatable.value 在 layout 阶段，每帧重排不重组） */
private fun Modifier.offsetX(offsetPx: () -> Int): Modifier =
    this.then(
        Modifier.offset {
            IntOffset(offsetPx(), 0)
        },
    )

// ---------------------------------------------------------------- 引导态

@Composable
private fun SearchGuide(modifier: Modifier = Modifier) {
    val colors = TpTheme.colors
    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        Column(
            // 键盘弹出时可用高度被压缩（底部模块胶囊会浮到键盘之上）：引导内容收紧上边距避免被胶囊盖住副标题
            modifier = Modifier.fillMaxWidth().padding(top = 56.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 引导态扁平放大镜：品牌色描边圆环 + 斜柄
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.size(84.dp)) {
                    val stroke = 7.dp.toPx()
                    drawCircle(
                        color = colors.brand,
                        radius = 26.dp.toPx(),
                        center = androidx.compose.ui.geometry.Offset(30.dp.toPx(), 27.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
                    )
                    drawLine(
                        color = colors.brand,
                        start = androidx.compose.ui.geometry.Offset(55.dp.toPx(), 51.dp.toPx()),
                        end = androidx.compose.ui.geometry.Offset(76.dp.toPx(), 72.dp.toPx()),
                        strokeWidth = stroke,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
            }
            Text("搜索整个百度贴吧", fontSize = fs(17), fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text("输入关键词，一站式搜吧 · 搜贴 · 搜人", fontSize = fs(13), color = colors.textSecondary)
        }
    }
}

// ---------------------------------------------------------------- 底部模块胶囊

@Composable
private fun SearchModuleBar(
    backdrop: Backdrop?,
    activeModule: Int,
    navBottom: Dp,
    screenWidthDp: Int,
    onSelect: (Int) -> Unit,
) {
    val pillWidth = minOf((screenWidthDp - 48).dp, 400.dp).coerceAtLeast(240.dp)
    val icons: List<ImageVector> = listOf(TpIcons.Forum, TpIcons.Message, TpIcons.Person)
    Box(
        modifier = Modifier.fillMaxWidth().padding(bottom = navBottom + BottomBarGap),
        contentAlignment = Alignment.BottomCenter,
    ) {
        GlassCapsule(
            backdrop = backdrop,
            modifier = Modifier.width(pillWidth).height(74.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (i in 0..2) {
                    SearchModuleButton(
                        label = WS_MODULE_LABELS[i],
                        icon = icons[i],
                        selected = activeModule == i,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelect(i) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchModuleButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    Column(
        modifier = modifier
            .height(58.dp)
            .tpClickable(RoundedCornerShape(29.dp)) { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            label,
            tint = if (selected) colors.brand else colors.textPrimary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            fontSize = fs(11),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.brand else colors.textPrimary,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------- 通用小组件

@Composable
private fun SearchAvatar(url: String, name: String, size: Int) {
    val trimmed = name.trim()
    val initial = if (trimmed.isEmpty()) "?" else trimmed.substring(0, 1).uppercase()
    var sum = 0
    for (c in name) sum += c.code
    val bg = WS_AVATAR_COLORS[Math.floorMod(sum, WS_AVATAR_COLORS.size)]
    Box(
        modifier = Modifier.size(size.dp).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initial,
            fontSize = fs((size * 0.42f).roundToInt().coerceAtLeast(9)),
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        if (url.isNotEmpty()) {
            TpAsyncImage(
                url = url,
                contentDescription = name,
                targetWidth = size.dp,
                allowPlaceholder = true,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                fallback = {},
            )
        }
    }
}

@Composable
private fun SearchSectionHeader(label: String) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 3.dp, height = 14.dp).background(colors.brand, RoundedCornerShape(1.5.dp)))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = fs(15), fontWeight = FontWeight.Bold, color = colors.textPrimary)
    }
}

@Composable
private fun SearchCountText(text: String) {
    Text(text, fontSize = fs(12), color = TpTheme.colors.textSecondary)
}

@Composable
private fun SearchCenterState(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun SearchRetryPill(onRetry: () -> Unit) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier
            .height(38.dp)
            .background(colors.brand, RoundedCornerShape(19.dp))
            .tpClickable(RoundedCornerShape(19.dp)) { onRetry() }
            .padding(horizontal = Spacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text("重试", fontSize = fs(14), color = Color.White, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SearchModuleFooter(hasMore: Boolean, loadingMore: Boolean) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            loadingMore -> {
                CircularProgressIndicator(Modifier.size(16.dp), color = colors.textSecondary, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("加载中...", fontSize = fs(12), color = colors.textTertiary)
            }
            hasMore -> Text("上拉加载更多", fontSize = fs(12), color = colors.textTertiary)
            else -> Text("— 没有更多了 —", fontSize = fs(12), color = colors.textTertiary)
        }
    }
}

// ---------------------------------------------------------------- 搜吧

@Composable
private fun SearchForumBody(
    exact: ForumItem?,
    list: List<ForumItem>,
    hasMore: Boolean,
    loading: Boolean,
    loadingMore: Boolean,
    error: String,
    gridState: LazyStaggeredGridState,
    columns: Int,
    contentTop: Dp,
    contentBottom: Dp,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenForum: (ForumItem) -> Unit,
) {
    val colors = TpTheme.colors
    val empty = exact == null && list.isEmpty()
    Box(Modifier.fillMaxSize()) {
        when {
            loading && empty -> SearchCenterState(Modifier.fillMaxSize().padding(top = contentTop)) {
                CircularProgressIndicator(Modifier.size(28.dp), color = colors.brand, strokeWidth = 3.dp)
                Spacer(Modifier.height(Spacing.md))
                Text("正在搜索...", fontSize = fs(13), color = colors.textSecondary)
            }
            error.isNotEmpty() && empty -> SearchCenterState(Modifier.fillMaxSize().padding(top = contentTop)) {
                Text(error, fontSize = fs(14), color = colors.textSecondary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Spacing.md))
                SearchRetryPill(onRetry)
            }
            empty -> SearchCenterState(Modifier.fillMaxSize().padding(top = contentTop + 90.dp)) {
                Text("没有找到相关贴吧", fontSize = fs(14), color = colors.textTertiary)
            }
            else -> {
                LaunchedEffect(gridState, list, exact) {
                    snapshotFlow {
                        val info = gridState.layoutInfo
                        (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to
                            (list.size + (if (exact != null) 2 else 0))
                    }.distinctUntilChanged().collect { (last, total) ->
                        if (last >= 0 && total > 0 && last >= total - 4) onLoadMore()
                    }
                }
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.md,
                        end = Spacing.md,
                        top = contentTop + Spacing.sm,
                        bottom = contentBottom,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalItemSpacing = Spacing.md,
                ) {
                    if (exact != null) {
                        item(span = StaggeredGridItemSpan.FullLine, key = "forum_exact_hdr") { SearchSectionHeader("推荐") }
                        item(span = StaggeredGridItemSpan.FullLine, key = "forum_exact") {
                            ForumExactCard(exact) { onOpenForum(exact) }
                        }
                    }
                    if (list.isNotEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine, key = "forum_list_hdr") { SearchSectionHeader("相关吧") }
                        items(list, key = { "${it.forumId}_${it.forumName}" }) { item ->
                            ForumRowCard(item) { onOpenForum(item) }
                        }
                    }
                    item(span = StaggeredGridItemSpan.FullLine, key = "forum_footer") {
                        SearchModuleFooter(hasMore, loadingMore)
                    }
                }
            }
        }
    }
}

@Composable
private fun ForumExactCard(item: ForumItem, onClick: () -> Unit) {
    val colors = TpTheme.colors
    val shape = RoundedCornerShape(26.dp)
    val avatarUrl = TiebaAvatars.forumAvatar(listOf(item.avatar), item.forumId.toLongOrNull() ?: 0L)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, shape)
            .border(1.dp, colors.divider.copy(alpha = 0.5f), shape)
            .tpClickable(shape) { onClick() }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchAvatar(avatarUrl, item.forumNameShow, 54)
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        item.forumNameShow,
                        fontSize = fs(18),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.isOfficial) {
                        Text(
                            "官方",
                            fontSize = fs(10),
                            color = Color(0xFF3173FF),
                            modifier = Modifier
                                .background(Color(0x1A3173FF), RoundedCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SearchCountText("成员 ${item.memberNumShow}")
                    Text("·", fontSize = fs(12), color = colors.textTertiary)
                    SearchCountText("帖子 ${item.postNumShow}")
                }
            }
        }
        if (item.slogan.isNotEmpty()) {
            Text(
                item.slogan,
                fontSize = fs(13),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun ForumRowCard(item: ForumItem, onClick: () -> Unit) {
    val colors = TpTheme.colors
    val shape = RoundedCornerShape(26.dp)
    val avatarUrl = TiebaAvatars.forumAvatar(listOf(item.avatar), item.forumId.toLongOrNull() ?: 0L)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, shape)
            .tpClickable(shape) { onClick() }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchAvatar(avatarUrl, item.forumNameShow, 44)
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    item.forumNameShow,
                    fontSize = fs(16),
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SearchCountText("成员 ${item.memberNumShow}")
                    Text("·", fontSize = fs(12), color = colors.textTertiary)
                    SearchCountText("帖子 ${item.postNumShow}")
                }
            }
            Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
        }
        if (item.slogan.isNotEmpty()) {
            Text(
                item.slogan,
                fontSize = fs(12),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- 搜贴

@Composable
private fun SearchPostBody(
    list: List<GlobalPostResult>,
    hasMore: Boolean,
    loading: Boolean,
    loadingMore: Boolean,
    error: String,
    gridState: LazyStaggeredGridState,
    columns: Int,
    contentTop: Dp,
    contentBottom: Dp,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenPost: (GlobalPostResult) -> Unit,
) {
    val colors = TpTheme.colors
    Box(Modifier.fillMaxSize()) {
        when {
            loading && list.isEmpty() -> SearchCenterState(Modifier.fillMaxSize().padding(top = contentTop)) {
                CircularProgressIndicator(Modifier.size(28.dp), color = colors.brand, strokeWidth = 3.dp)
                Spacer(Modifier.height(Spacing.md))
                Text("正在搜索...", fontSize = fs(13), color = colors.textSecondary)
            }
            error.isNotEmpty() && list.isEmpty() -> SearchCenterState(Modifier.fillMaxSize().padding(top = contentTop)) {
                Text(error, fontSize = fs(14), color = colors.textSecondary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Spacing.md))
                SearchRetryPill(onRetry)
            }
            list.isEmpty() -> SearchCenterState(Modifier.fillMaxSize().padding(top = contentTop + 90.dp)) {
                Text("没有找到相关帖子", fontSize = fs(14), color = colors.textTertiary)
            }
            else -> {
                LaunchedEffect(gridState, list) {
                    snapshotFlow {
                        val info = gridState.layoutInfo
                        (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to list.size
                    }.distinctUntilChanged().collect { (last, total) ->
                        if (last >= 0 && total > 0 && last >= total - 4) onLoadMore()
                    }
                }
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.md,
                        end = Spacing.md,
                        top = contentTop + Spacing.sm,
                        bottom = contentBottom,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalItemSpacing = Spacing.md,
                ) {
                    items(list, key = { "${it.tid}_${it.pid}_${it.createTime}" }) { item ->
                        PostCard(item) { onOpenPost(item) }
                    }
                    item(span = StaggeredGridItemSpan.FullLine, key = "post_footer") {
                        SearchModuleFooter(hasMore, loadingMore)
                    }
                }
            }
        }
    }
}

@Composable
private fun PostCard(item: GlobalPostResult, onClick: () -> Unit) {
    val colors = TpTheme.colors
    val shape = RoundedCornerShape(26.dp)
    val headline = item.title.ifEmpty { item.content }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, shape)
            .tpClickable(shape) { onClick() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            headline,
            fontSize = fs(16),
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        if (item.title.isNotEmpty() && item.content.isNotEmpty() && item.title != item.content) {
            Text(
                item.content,
                fontSize = fs(13),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                item.forumName,
                fontSize = fs(11),
                color = Color(0xFF3173FF),
                maxLines = 1,
                modifier = Modifier
                    .background(Color(0x1A3173FF), RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            Text(
                item.authorDisplay,
                fontSize = fs(12),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (item.createTime > 0) {
                Text(searchFormatAgo(item.createTime), fontSize = fs(12), color = colors.textTertiary, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            if (item.replyNum > 0) {
                Text("回复 ${item.replyNum}", fontSize = fs(12), color = colors.textTertiary, maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------- 搜人

@Composable
private fun SearchUserBody(
    exact: GlobalUserResult?,
    list: List<GlobalUserResult>,
    hasMore: Boolean,
    loading: Boolean,
    loadingMore: Boolean,
    error: String,
    gridState: LazyStaggeredGridState,
    columns: Int,
    contentTop: Dp,
    contentBottom: Dp,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenUser: (GlobalUserResult) -> Unit,
) {
    val colors = TpTheme.colors
    val empty = exact == null && list.isEmpty()
    Box(Modifier.fillMaxSize()) {
        when {
            loading && empty -> SearchCenterState(Modifier.fillMaxSize().padding(top = contentTop)) {
                CircularProgressIndicator(Modifier.size(28.dp), color = colors.brand, strokeWidth = 3.dp)
                Spacer(Modifier.height(Spacing.md))
                Text("正在搜索...", fontSize = fs(13), color = colors.textSecondary)
            }
            error.isNotEmpty() && empty -> SearchCenterState(Modifier.fillMaxSize().padding(top = contentTop)) {
                Text(error, fontSize = fs(14), color = colors.textSecondary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Spacing.md))
                SearchRetryPill(onRetry)
            }
            empty -> SearchCenterState(Modifier.fillMaxSize().padding(top = contentTop + 90.dp)) {
                Text("没有找到相关用户", fontSize = fs(14), color = colors.textTertiary)
            }
            else -> {
                LaunchedEffect(gridState, list, exact) {
                    snapshotFlow {
                        val info = gridState.layoutInfo
                        (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to
                            (list.size + (if (exact != null) 2 else 0))
                    }.distinctUntilChanged().collect { (last, total) ->
                        if (last >= 0 && total > 0 && last >= total - 4) onLoadMore()
                    }
                }
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.md,
                        end = Spacing.md,
                        top = contentTop + Spacing.sm,
                        bottom = contentBottom,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalItemSpacing = Spacing.md,
                ) {
                    if (exact != null) {
                        item(span = StaggeredGridItemSpan.FullLine, key = "user_exact_hdr") { SearchSectionHeader("推荐") }
                        item(span = StaggeredGridItemSpan.FullLine, key = "user_exact") {
                            UserExactCard(exact) { onOpenUser(exact) }
                        }
                    }
                    if (list.isNotEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine, key = "user_list_hdr") { SearchSectionHeader("用户") }
                        items(list, key = { "${it.userId}_${it.userName}" }) { item ->
                            UserRowCard(item) { onOpenUser(item) }
                        }
                    }
                    item(span = StaggeredGridItemSpan.FullLine, key = "user_footer") {
                        SearchModuleFooter(hasMore, loadingMore)
                    }
                }
            }
        }
    }
}

@Composable
private fun UserExactCard(item: GlobalUserResult, onClick: () -> Unit) {
    val colors = TpTheme.colors
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, shape)
            .border(1.dp, colors.divider.copy(alpha = 0.5f), shape)
            .tpClickable(shape) { onClick() }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchAvatar(item.avatar, item.showName, 54)
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    item.showName,
                    fontSize = fs(18),
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (item.userName.isNotEmpty() && item.showName != item.userName) {
                        Text("@${item.userName}", fontSize = fs(12), color = colors.textTertiary, maxLines = 1)
                    }
                    if (item.fansNum > 0) {
                        SearchCountText("粉丝 ${searchFormatCount(item.fansNum)}")
                    }
                }
            }
        }
        if (item.intro.isNotEmpty()) {
            Text(
                item.intro,
                fontSize = fs(13),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun UserRowCard(item: GlobalUserResult, onClick: () -> Unit) {
    val colors = TpTheme.colors
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, shape)
            .tpClickable(shape) { onClick() }
            .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchAvatar(item.avatar, item.showName, 44)
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                item.showName,
                fontSize = fs(16),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.userName.isNotEmpty() && item.showName != item.userName) {
                    Text("@${item.userName}", fontSize = fs(12), color = colors.textTertiary, maxLines = 1)
                }
                if (item.fansNum > 0) {
                    SearchCountText("粉丝 ${searchFormatCount(item.fansNum)}")
                }
            }
        }
        Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
    }
}
