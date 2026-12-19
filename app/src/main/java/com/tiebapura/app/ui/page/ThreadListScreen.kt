@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import com.tiebapura.app.ui.component.TpPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.proto.PbForum
import com.tiebapura.app.data.repository.FollowForumRepository
import com.tiebapura.app.data.repository.ForumSignRepository
import com.tiebapura.app.data.repository.ForumSignStore
import com.tiebapura.app.data.repository.HomeThread
import com.tiebapura.app.data.repository.ProfileRepository
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.data.repository.PostActionRepository
import com.tiebapura.app.ui.component.AvatarPlaceholder
import com.tiebapura.app.ui.component.FeedImagePreviewController
import com.tiebapura.app.ui.component.DetailStatusBar
import com.tiebapura.app.ui.component.MorphHost
import com.tiebapura.app.ui.component.PreviewSession
import com.tiebapura.app.data.repository.ThreadListRepository
import com.tiebapura.app.data.repository.ThreadSort
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.OptionSheet
import com.tiebapura.app.ui.component.ReplyNoticeOverlay
import com.tiebapura.app.ui.component.TpAsyncImage
import com.tiebapura.app.ui.component.ThreadCard
import com.tiebapura.app.ui.component.CardListImagePrefetcher
import com.tiebapura.app.ui.theme.BottomShade
import com.tiebapura.app.ui.theme.GlassCapsule
import com.tiebapura.app.ui.theme.Motion
import com.tiebapura.app.ui.theme.GlassEdge
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberFormFactor
import com.tiebapura.app.ui.theme.immersiveBlockWhenHidden
import com.tiebapura.app.ui.theme.immersiveChromeSink
import com.tiebapura.app.ui.theme.immersiveScrollConnection
import com.tiebapura.app.ui.theme.rememberImmersiveRead
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 吧主页进程级会话（F-069）：**按吧隔离**（key = `吧名|档位`，修复「进其它吧显示上一个吧内容」）
 * + 每档列表 / 滚动位置 / 吧信息快照（F-065 缓存按吧+档隔离，跨吧缓存保留）。
 */
object ThreadListSession {
    val forumByName = HashMap<String, PbForum>()
    val sortKeyByForum = HashMap<String, String>()
    val itemsByForumSort = HashMap<String, List<HomeThread>>()
    val pageByForumSort = HashMap<String, Int>()
    val hasMoreByForumSort = HashMap<String, Boolean>()
    /** 连续无新增页计数（对齐上游 stalledPages：连续 3 页无新增才判翻尽） */
    val stalledByForumSort = HashMap<String, Int>()
    /** 热门榜已上榜的 tid（榜后 loadMore 过滤用，按吧隔离） */
    val hotIdsByForum = HashMap<String, HashSet<Long>>()
    /** 每档滚动位置（切档/退出时存回，重进恢复） */
    val indexByForumSort = HashMap<String, Int>()
    val offsetByForumSort = HashMap<String, Int>()

    /** 换号 / 登出：整段清空（`ThreadListPrefetch` 有在途请求，清掉缓存即可） */
    fun clear() {
        forumByName.clear()
        sortKeyByForum.clear()
        itemsByForumSort.clear()
        pageByForumSort.clear()
        hasMoreByForumSort.clear()
        stalledByForumSort.clear()
        hotIdsByForum.clear()
        indexByForumSort.clear()
        offsetByForumSort.clear()
    }
}

/**
 * 吧主页（M3 片 1 + 多形态列数，F-051/052/053/058/061/062/063/064/065/069 + F-057/060 提前）。
 *
 * 结构：顶栏（返回 + 吧名胶囊 + 分享）→ 排序段（热门/最新/精选 + ⇅ 子排序，常驻吸顶）
 * → 吧头卡（通栏）→ 置顶/普通帖 → 三态页脚。底部三档栏与右下 FAB 随片 2。
 *
 * 多形态：列数**与首页同口径**（用户拍板）——手机/窄窗 1、平板竖 2 横 3；「列数调整」3x4 档
 * 覆盖为竖 3 横 4。容器统一 `LazyVerticalStaggeredGrid`（1 列 = 普通列表）。
 *
 * 翻页判据对齐上游（frs 响应的 page.has_more 实测恒 0，不可用）：
 * 首拉 `hasMore = list.isNotEmpty()`；翻页后 `appended.isNotEmpty() && stalled < 3`（连续 3 页无新增判翻尽）。
 *
 * 切档：`AnimatedContent` 方向滑动（280ms，按档位序定方向）+ **左右滑手势切档**（F-057/060）；
 * 每档独立 `LazyStaggeredGridState`（共享 state 会串滚动位置），位置存回 Session。
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ThreadListScreen(
    forumName: String,
    onBack: () -> Unit,
    onOpenThread: (ThreadOpenTarget) -> Unit = {},
    /** F-070：底栏「精选」长按进入精选分类页（吧名在页面内已知，回调无参） */
    onOpenGoodCategory: () -> Unit = {},
    /** 批 8：发帖入口（FAB 加号圆钮） */
    onCompose: (forumName: String, forumId: String) -> Unit = { _, _ -> },
    onBackdropCreated: ((com.kyant.backdrop.Backdrop) -> Unit)? = null,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { ThreadListRepository() }
    val followRepo = remember { FollowForumRepository() }
    val signRepo = remember { ForumSignRepository() }
    val profileRepo = remember { ProfileRepository() }

    val form = rememberFormFactor()
    val screenWidth = form.windowWidthDp
    val isLandscape = form.isLandscape

    // ---- 列数：统一形态判定（对齐鸿蒙最新：窄窗 1；阔直屏竖 1 横 3；平板/大折叠竖 2 横 3；列数调整仅大屏生效）----
    val columns = remember(form) { form.listColumns(SettingsStore.columnModeOverride()) }
    // 卡宽与图片档位同源（对齐 HomeScreen 口径）
    val cardWidthDp = ((screenWidth - 32 - (columns - 1) * 12) / columns).coerceAtLeast(80)

    // ---- 会话恢复（按吧隔离）----
    var forum by remember { mutableStateOf(ThreadListSession.forumByName[forumName]) }
    var sortKey by remember {
        val restored = ThreadListSession.sortKeyByForum[forumName]
        val mode = SettingsStore.latestSortMode()
        mutableStateOf(
            when (restored) {
                // 旧会话残留 LATEST/CREATE 时按当前子排序模式归一到对应档（对齐鸿蒙「最新」单档语义）
                ThreadSort.LATEST.key, ThreadSort.CREATE.key ->
                    if (mode == 0) ThreadSort.LATEST.key else ThreadSort.CREATE.key
                null -> defaultSortKey()
                else -> restored
            },
        )
    }
    var signedToday by remember { mutableStateOf(ForumSignStore.loadSignedTodaySet()) }
    var isLiked by remember { mutableStateOf(forum?.isLike?.let { it > 0 } ?: false) }
    // 签到天数（上游 restoreSignState 口径：进页本地回显 → 无记录查服务端权威态）
    var signDays by remember { mutableStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    // 重复点当前排序回顶 tick（SortGrid 按 key 判当前档后 animateScrollToItem(0)）
    var retapTick by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    // F-055 精选长按提示（设备级一次）
    var showGoodHint by remember { mutableStateOf(false) }
    // 顶栏「更多」面板 + 跳官方吧主页确认弹窗
    var showMore by remember { mutableStateOf(false) }
    var showJump by remember { mutableStateOf(false) }
    // 发帖风险须知弹窗（对齐回复须知：点加号先弹，复用 replyNoticeOff 开关）
    var showComposeNotice by remember { mutableStateOf(false) }
    // 「最新」档子排序模式（全局持久化，对齐鸿蒙 latestSortMode）：0 = 按回复时间 / 1 = 按发帖时间（缺省）
    var latestSortMode by remember { mutableStateOf(SettingsStore.latestSortMode()) }
    // ⇅ 排序菜单显隐（对齐鸿蒙 showLatestSortMenu：点选即关）
    var showLatestSortMenu by remember { mutableStateOf(false) }
    // 每档 grid state map（吧头联动读当前档滚动偏移）
    val gridStates = remember { HashMap<String, androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState>() }
    val density = LocalDensity.current
    // 顶栏搜索态（对齐上游：默认三钮，点搜索钮才切换出搜索框；服务端搜索 F-056）
    var searchMode by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // 搜索结果（F-056：c/s/searchpost 服务端版）
    var searched by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<HomeThread>>(emptyList()) }
    var searchPage by remember { mutableStateOf(1) }
    var searchHasMore by remember { mutableStateOf(false) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchLoadingMore by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    fun loadSearch(page: Int, replace: Boolean) {
        scope.launch {
            if (replace) searchLoading = true else searchLoadingMore = true
            runCatching { repo.search(searchText, forumName, page) }
                .onSuccess { r ->
                    searchResults = if (replace) r.list else searchResults + r.list
                    searchPage = r.page
                    searchHasMore = r.hasMore
                    searchError = null
                    searched = true
                    searchLoading = false
                    searchLoadingMore = false
                }
                .onFailure {
                    searchLoading = false
                    searchLoadingMore = false
                    searchError = it.message ?: it.toString()
                }
        }
    }

    // 输入防抖（500ms）：文本变化即自动搜索——不依赖 IME 搜索键（adb/部分输入法 Enter 不触发 onSearch）
    var searchDebounceJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun submitSearch() {
        if (searchText.isBlank()) return
        searchResults = emptyList()
        searchError = null
        loadSearch(1, replace = true)
    }

    fun onSearchTextChanged(text: String) {
        searchText = text
        searchDebounceJob?.cancel()
        if (text.isBlank()) {
            searched = false
            searchResults = emptyList()
            return
        }
        searchDebounceJob = scope.launch {
            kotlinx.coroutines.delay(500)
            submitSearch()
        }
    }

    fun exitSearch() {
        searchMode = false
        searchText = ""
        searched = false
        searchResults = emptyList()
        searchError = null
    }

    // 搜索结果作者补齐（对齐上游 enrichSearchDetails）：searchpost 响应的 author 节点实测只有
    // name/name_show（无 id 无 portrait，SPOST 日志实锤）——按 tid 拉详情拿 authorId + users 里的
    // PbUser（portrait 现成），无 profile 数据再走 fetchUser 兜底；并发 3 限流
    val detailRepo = ThreadDetailRepository.shared
    LaunchedEffect(searchResults) {
        val targets = searchResults.filter {
            (ProfileRepository.isPlaceholderName(it.authorName) || it.authorAvatar.isEmpty() || it.authorId.isEmpty())
        }
        if (targets.isEmpty()) return@LaunchedEffect
        val semaphore = Semaphore(3)
        val fixed = kotlinx.coroutines.coroutineScope {
            targets.map { t ->
                async {
                    semaphore.withPermit {
                        var uid = t.authorId.toLongOrNull()
                        var direct: Pair<String, String>? = null
                        if (uid == null || t.authorAvatar.isEmpty()) {
                            val resp = runCatching { detailRepo.fetchDetail(t.tid, 1) }.getOrNull()
                            val author = resp?.data?.thread?.author
                            // thread.author（field 17/18 嵌套 PbUser）自带 id+portrait
                            if (author != null) {
                                uid = author.id.takeIf { it > 0 } ?: uid
                                val nm = if (ProfileRepository.isPlaceholderName(author.nameShow.trim())) {
                                    author.name.trim()
                                } else author.nameShow.trim()
                                if (nm.isNotEmpty()) direct = nm to TiebaAvatars.normalize(author)
                            }
                            // users 列表兜底（按 uid 匹配）
                            if (direct == null && uid != null) {
                                val u = resp?.data?.users?.firstOrNull { it.id == uid }
                                if (u != null) {
                                    val nm = if (ProfileRepository.isPlaceholderName(u.nameShow.trim())) u.name.trim() else u.nameShow.trim()
                                    direct = nm to TiebaAvatars.normalize(u)
                                }
                            }
                        }
                        val pair = direct ?: profileRepo.fetchUser(uid ?: return@withPermit null) ?: return@withPermit null
                        val idStr = uid?.toString() ?: t.authorId
                        if (ProfileRepository.isPlaceholderName(pair.first) && pair.second.isEmpty()) return@withPermit null
                        t.tid to Triple(pair.first, pair.second, idStr)
                    }
                }
            }.awaitAll().filterNotNull()
        }
        if (fixed.isEmpty()) return@LaunchedEffect
        val fixedMap = fixed.toMap()
        searchResults = searchResults.map {
            val f = fixedMap[it.tid]
            if (f != null) {
                it.copy(
                    authorName = f.first,
                    authorAvatar = f.second,
                    authorId = f.third,
                )
            } else it
        }
    }
    // F-066 三档预热一次性开关
    var warmedUp by remember { mutableStateOf(false) }
    // 列表版本号：Session map 非响应式，用版本号触发 SortGrid 重组重读
    var listVersion by remember { mutableStateOf(0) }

    // 帖子点赞（对齐鸿蒙 ThreadList）：乐观更新 ±1，失败回滚 + toast，防连点；同步所有排序档缓存与搜索结果
    val actionRepo = remember { PostActionRepository() }
    var likeBusy by remember { mutableStateOf(false) }
    fun applyThreadLike(tid: Long, like: Boolean, delta: Int) {
        searchResults = searchResults.map {
            if (it.tid == tid) it.copy(isLiked = like, likeCount = (it.likeCount + delta).coerceAtLeast(0)) else it
        }
        for (k in ThreadListSession.itemsByForumSort.keys.toList()) {
            val cur = ThreadListSession.itemsByForumSort[k] ?: continue
            if (cur.any { it.tid == tid }) {
                ThreadListSession.itemsByForumSort[k] = cur.map {
                    if (it.tid == tid) it.copy(isLiked = like, likeCount = (it.likeCount + delta).coerceAtLeast(0)) else it
                }
            }
        }
        listVersion++
    }
    fun toggleThreadLike(thread: HomeThread) {
        if (likeBusy) return
        if (!AuthManager.isLoggedIn) {
            Toast.makeText(context, "请先登录贴吧账号", Toast.LENGTH_SHORT).show()
            return
        }
        likeBusy = true
        val prev = thread.isLiked
        val next = !prev
        val delta = if (next) 1 else -1
        applyThreadLike(thread.tid, next, delta)
        scope.launch {
            val res = runCatching { actionRepo.toggleAgree(thread.tid.toString(), "0", next, 3) }
            likeBusy = false
            if (res.isFailure) {
                applyThreadLike(thread.tid, prev, -delta)
                Toast.makeText(context, res.exceptionOrNull()?.message ?: "操作失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---- 数据装载（跨切档复用；Session key = `吧名|档位` 按吧隔离） ----
    fun sk(sort: String): String = "$forumName|$sort"
    fun hotIds(): HashSet<Long> = ThreadListSession.hotIdsByForum.getOrPut(forumName) { HashSet() }

    fun load(sort: ThreadSort, page: Int, replace: Boolean, onDone: () -> Unit = {}) {
        val alreadyHot = HashSet(hotIds())
        scope.launch {
            if (replace) refreshing = true else loadingMore = true
            runCatching {
                val exclude = if (sort == ThreadSort.HOT) alreadyHot else emptySet()
                repo.fetch(forumName, sort, page, exclude)
            }.onSuccess { result ->
                ThreadListSession.pageByForumSort[sk(sort.key)] = result.page
                // 吧信息：首拉响应带回；翻页响应 null 时保留旧值
                result.forum?.let {
                    forum = it
                    ThreadListSession.forumByName[forumName] = it
                    isLiked = it.isLike > 0
                }
                if (sort == ThreadSort.HOT) {
                    result.list.forEach { if (it.tid > 0) hotIds().add(it.tid) }
                }
                val prev = if (replace || page <= 1) emptyList() else {
                    ThreadListSession.itemsByForumSort[sk(sort.key)] ?: emptyList()
                }
                val merged = if (prev.isEmpty() && replace) {
                    result.list
                } else {
                    prev + result.list
                }
                ThreadListSession.itemsByForumSort[sk(sort.key)] = merged
                // 翻页判据（上游同款）：追加为空计 stalled，连续 3 页无新增判翻尽
                val stalled = if (result.list.isEmpty()) {
                    (ThreadListSession.stalledByForumSort[sk(sort.key)] ?: 0) + 1
                } else {
                    0
                }
                ThreadListSession.stalledByForumSort[sk(sort.key)] = stalled
                ThreadListSession.hasMoreByForumSort[sk(sort.key)] = result.list.isNotEmpty() && stalled < 3
                listVersion++
                refreshing = false
                loadingMore = false
                // F-066 预热：首拉成功后后台拉其余档第 1 页（一次性，失败静默），切档即秒开
                if (replace && page <= 1 && !warmedUp) {
                    warmedUp = true
                    scope.launch {
                        listOf(
                            if (latestSortMode == 0) ThreadSort.LATEST else ThreadSort.CREATE,
                            ThreadSort.GOOD,
                        )
                            .filter { it.key != sort.key }
                            .forEach { s ->
                                if (ThreadListSession.itemsByForumSort[sk(s.key)] == null) {
                                    runCatching { repo.fetch(forumName, s, 1) }.onSuccess { r ->
                                        ThreadListSession.itemsByForumSort[sk(s.key)] = r.list
                                        ThreadListSession.pageByForumSort[sk(s.key)] = r.page
                                        ThreadListSession.hasMoreByForumSort[sk(s.key)] = r.list.isNotEmpty()
                                        // 预热塞的是第 1 页，滚动记录同步清零（保持一致性，防脏值污染吧头判定）
                                        ThreadListSession.indexByForumSort[sk(s.key)] = 0
                                        ThreadListSession.offsetByForumSort[sk(s.key)] = 0
                                    }
                                }
                            }
                    }
                }
                onDone()
            }.onFailure {
                refreshing = false
                loadingMore = false
                onDone()
                // 有内容时失败不打扰（进吧页同口径）；无内容才显示错误
                if ((ThreadListSession.itemsByForumSort[sk(sort.key)] ?: emptyList()).isEmpty()) {
                    error = it.message ?: it.toString()
                }
            }
        }
    }

    /** 「最新」档子排序标签（顶栏钮无障碍 / toast 共用，对齐鸿蒙 latestSortLabel） */
    fun latestSortLabel(mode: Int = latestSortMode): String =
        if (mode == 0) "按回复时间排序" else "按发帖时间排序"

    /** 当前「最新」档对应的 ThreadSort（子模式 0 → LATEST / 1 → CREATE） */
    fun effectiveLatestSort(mode: Int = latestSortMode): ThreadSort =
        if (mode == 0) ThreadSort.LATEST else ThreadSort.CREATE

    fun switchSort(key: String) {
        if (key == sortKey) {
            // 重复点当前排序（对齐鸿蒙 ThreadList.selectSort → refreshByRetap）：立即回顶 + 拉第 1 页刷新；
            // 不动选中态、不播切档动画；已有请求在跑时只回顶不重复发请求
            ThreadListSession.indexByForumSort[sk(key)] = 0
            ThreadListSession.offsetByForumSort[sk(key)] = 0
            retapTick++
            if (!refreshing && !loadingMore) {
                load(ThreadSort.fromKey(key), 1, replace = true)
            }
            return
        }
        // 目标档滚动记录清零（切档=回顶）：脏的非零记录会让吧头初始判定读「已滚出」→
        // 首次左右切档吧头直接消失（用户实测：回热门滑回顶再切才正常、重开又触发——记录污染实锤路径）
        val dirtyIdx = ThreadListSession.indexByForumSort[sk(key)]
        val dirtyOff = ThreadListSession.offsetByForumSort[sk(key)]
        ThreadListSession.indexByForumSort[sk(key)] = 0
        ThreadListSession.offsetByForumSort[sk(key)] = 0
        sortKey = key
        ThreadListSession.sortKeyByForum[forumName] = key
        error = null
        listVersion++
        // 目标档 grid state 强制回顶（state 对象复用时也拉回；新建的 state 读清零后的 Session=0）
        gridStates[sk(key)]?.let { st ->
            scope.launch { runCatching { st.scrollToItem(0, 0) } }
        }
        if (ThreadListSession.itemsByForumSort[sk(key)] == null) {
            load(ThreadSort.fromKey(key), 1, replace = true)
        }
    }

    /** 子排序点选（对齐鸿蒙 applyLatestSort）：关菜单 → 相同直接返回 → 持久化 + toast + 切到对应排序 */
    fun applyLatestSort(mode: Int) {
        showLatestSortMenu = false
        if (latestSortMode == mode) return
        latestSortMode = mode
        SettingsStore.setLatestSortMode(mode)
        Toast.makeText(context, "已切换为${latestSortLabel(mode)}", Toast.LENGTH_SHORT).show()
        switchSort(effectiveLatestSort(mode).key)
    }

    LaunchedEffect(Unit) {
        if ((ThreadListSession.itemsByForumSort[sk(sortKey)] ?: emptyList()).isEmpty()) {
            load(ThreadSort.fromKey(sortKey), 1, replace = true)
        }
    }

    // 作者后台校准（对齐上游 enrichAuthors）：frs proto 的 thread 内嵌 author 常不下发、
    // user_list 只覆盖部分作者——对占位名/无头像的项按 authorId 拉 profile 补齐昵称+头像。
    // 并发跑（fetchUser 内 Semaphore(3) 限流）——串行 for 实际并发 1，首屏十几个要十几秒
    //（用户实测「部分用户名久久加载不出来」的根因之一）；结果一次性替换 + listVersion++ 触发重绘。
    // 占位判定必须用 isPlaceholderName（「贴吧用户_5f4gc9」等变体不进队列=永远不校准，另一根因）。
    LaunchedEffect(sortKey, listVersion) {
        val cur = ThreadListSession.itemsByForumSort[sk(sortKey)] ?: return@LaunchedEffect
        val targets = cur.filter {
            it.authorId.toLongOrNull() != null &&
                (ProfileRepository.isPlaceholderName(it.authorName) || it.authorAvatar.isEmpty())
        }
        if (targets.isEmpty()) return@LaunchedEffect
        val fixed = kotlinx.coroutines.coroutineScope {
            targets.map { t ->
                async {
                    val uid = t.authorId.toLongOrNull() ?: return@async null
                    val u = profileRepo.fetchUser(uid) ?: return@async null
                    if (ProfileRepository.isPlaceholderName(u.first) && u.second.isEmpty()) return@async null
                    t.tid to u
                }
            }.awaitAll().filterNotNull()
        }
        if (fixed.isEmpty()) return@LaunchedEffect
        val fixedMap = fixed.toMap()
        ThreadListSession.itemsByForumSort[sk(sortKey)] =
            (ThreadListSession.itemsByForumSort[sk(sortKey)] ?: emptyList()).map {
                val f = fixedMap[it.tid]
                if (f != null) {
                    it.copy(authorName = f.first, authorAvatar = f.second)
                } else {
                    it
                }
            }
        listVersion++
    }

    // ---- 吧头操作 ----
    fun toggleFollow() {
        val fid = forum?.id?.toString() ?: ""
        if (!AuthManager.isLoggedIn) {
            Toast.makeText(context, "请先登录后再操作", Toast.LENGTH_SHORT).show()
            return
        }
        if (fid.isEmpty()) {
            Toast.makeText(context, "缺少贴吧 ID", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val target = !isLiked
            runCatching {
                if (target) followRepo.follow(fid, forumName) else followRepo.unfollow(fid, forumName)
            }.onSuccess {
                isLiked = target
                Toast.makeText(
                    context,
                    if (target) "已关注「$forumName」" else "已取消关注「$forumName」",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { e ->
                Toast.makeText(context, e.message ?: "操作失败，请稍后重试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 搜索态系统返回 = 退搜索态（子级 BackHandler 优先于 RootTabs 的路由返回）
    androidx.activity.compose.BackHandler(enabled = searchMode) {
        exitSearch()
    }

    // 进搜索态自动聚焦输入框 + 拉起键盘：
    // onClick 里直接 requestFocus 会在重组前静默失败（FocusRequester 未 attach）；
    // 且部分 ROM（本机 ColorOS+wetype）上 Compose 的 keyboard.show() 与单次 show 软失效——
    // 重试三次（等 attach）+ 原生 InputMethodManager 兜底，直到键盘真弹。
    val view = androidx.compose.ui.platform.LocalView.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    // 进页签到态恢复（上游 restoreSignState）：本地记录零请求回显；无记录查一次服务端权威态
    //（官方贴吧等跨客户端签到的同步），已签落盘回显，未签保持原样
    LaunchedEffect(forumName) {
        val local = ForumSignStore.loadSignDays(forumName)
        if (local > 0) {
            signDays = local
            return@LaunchedEffect
        }
        val state = runCatching { signRepo.fetchState(forumName) }.getOrNull()
        if (state?.signed == true) {
            val days = if (state.days > 0) state.days else 1
            signDays = days
            ForumSignStore.saveSignDays(forumName, days)
        }
    }

    // 分享吧（对齐上游 shareForum：系统分享，标题+简介（≤140 截断）+链接；无处理器剪贴板兜底）
    fun shareForum() {
        val url = "https://tieba.baidu.com/f?kw=" + java.net.URLEncoder.encode(forumName, "UTF-8")
        val titleLine = "「$forumName」吧"
        val slogan = forum?.slogan.orEmpty()
        val desc = when {
            slogan.isEmpty() -> ""
            slogan.length > 140 -> slogan.take(140) + "…"
            else -> slogan
        }
        val text = if (desc.isNotEmpty()) "$titleLine\n$desc\n$url" else "$titleLine\n$url"
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
            .onFailure {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                    as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("url", url))
                Toast.makeText(context, "系统分享不可用，已复制链接", Toast.LENGTH_SHORT).show()
            }
    }

    // 跳转官方吧主页（对齐上游 confirmJump：仅携带吧名，确认后浏览器打开）
    fun jumpOfficial() {
        val url = "https://tieba.baidu.com/f?kw=" + java.net.URLEncoder.encode(forumName, "UTF-8")
        runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)),
            )
        }.onFailure {
            Toast.makeText(context, "无法打开浏览器", Toast.LENGTH_SHORT).show()
        }
    }

    fun sign() {
        // 未关注：首点只做关注（关注成功即显示「未签到」），不直接签到——上游同款
        if (!isLiked) {
            toggleFollow()
            return
        }
        scope.launch {
            // 本地已记录今日签到：直接回显，避免重复请求导致连续天数被错误 +1
            val local = ForumSignStore.loadSignDays(forumName)
            if (local > 0) {
                signDays = local
                Toast.makeText(context, "今日已签到，已连续签到${local}天", Toast.LENGTH_SHORT).show()
                return@launch
            }
            // 点击前先查服务端权威态：官方贴吧已签到的情况下直接回显（避免 160002 与天数编造）
            val server = runCatching { signRepo.fetchState(forumName) }.getOrNull()
            if (server?.signed == true) {
                val days = if (server.days > 0) server.days else 1
                signDays = days
                ForumSignStore.saveSignDays(forumName, days)
                Toast.makeText(context, "今日已签到，已连续签到${days}天", Toast.LENGTH_SHORT).show()
                return@launch
            }
            runCatching { signRepo.sign(forumName, forum?.id?.toString() ?: "") }
                .onSuccess { r ->
                    // 天数优先用服务端返回值，拿不到按「已签到」1 天兜底（不基于旧值 +1 编造）
                    val days = if (r.signDays > 0) r.signDays else 1
                    signDays = days
                    ForumSignStore.saveSignDays(forumName, days)
                    signedToday = ForumSignStore.loadSignedTodaySet()
                    val bonus = if (r.bonusNum > 0) "，获得${r.bonusNum}经验" else ""
                    Toast.makeText(context, "签到成功！已连续签到${days}天${bonus}", Toast.LENGTH_SHORT).show()
                }
                .onFailure { e ->
                    Toast.makeText(context, e.message ?: "签到失败，请稍后重试", Toast.LENGTH_SHORT).show()
                }
        }
    }

    val progress by topBarProgress
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 状态栏让位冻结：图片预览会隐藏状态栏，页面不跟随 inset 变化位移（锚点坐标保持稳定）
    val liveStatusTopPx = WindowInsets.statusBars.getTop(density)
    val stableStatusTopPx = WindowInsets.statusBarsIgnoringVisibility.getTop(density)
    LaunchedEffect(stableStatusTopPx) {
        DetailStatusBar.recordStable(stableStatusTopPx, with(density) { 1.dp.roundToPx() })
    }
    val frozenStatusTopPx = DetailStatusBar.frozenTopPx
    val statusTop = with(density) { (frozenStatusTopPx ?: liveStatusTopPx).toDp() }
    var threadAtTop by remember { mutableStateOf(true) }
    val immersiveUi = rememberImmersiveRead(
        enabled = SettingsStore.immersiveReadExtra(),
        locked = searchMode || showMore || showJump || showGoodHint || showLatestSortMenu || showComposeNotice,
        resetKey = Triple(forumName, sortKey, searchMode),
        atTop = { threadAtTop },
    )
    val bottomBarHeightPx = with(density) { (56.dp + 18.dp + navBottom).toPx() }

    PageShell(
        progress = progress,
        background = colors.bg,
        frozenStatusTop = statusTop,
        topBarContentHeight = 44.dp,
        topBarGap = 12.dp,
        bottomBarHeight = 56.dp,
        onBackdropCreated = onBackdropCreated,
        // 底部三档栏（F-051 唯一入口）：玻璃胶囊 + 玻璃加号圆钮**分离并排、同一材质**（上游形态，
        // 用户拍板）；全页唯一真玻璃件（chrome 录制子树外采样）
        bottomBar = { _, bd ->
            val barWidth = minOf((screenWidth - 48).dp, 400.dp)
            // 精选钮长按判定：GlassCapsule 内 pointerInput 失灵（实测），改挂本外层 Box（批 3 实证可收事件）
            // 按位置判定落点是否在「精选」钮 bounds 内；长按期间不消费（click 照常派发切精选档，组合语义无害）
            var goodPillBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
            var barOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
            val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
            Box(
                Modifier
                    .fillMaxWidth()
                    .immersiveChromeSink(immersiveUi.sink, bottomBarHeightPx, down = true)
                    .immersiveBlockWhenHidden(immersiveUi.hidden)
                    .onGloballyPositioned { barOrigin = it.positionInWindow() }
                    .pointerInput(forumName) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // 长按计时器独立于事件流：delay(350) 到点**直接触发**（此前实现靠 move
                            // 事件驱动判定，手静止按住永不触发、右滑一下才开——用户实测抓出两轮）。
                            // PointerInputScope 本身是 CoroutineScope，launch/delay 合法；
                            // 触发后置 consumed，事件循环吞掉后续直到 up（防 click 误派发）
                            var consumed = false
                            var longPressed = false
                            val timer = scope.launch {
                                kotlinx.coroutines.delay(350)
                                longPressed = true
                                consumed = true
                                val b = goodPillBounds
                                if (b != null && b.contains(down.position + barOrigin)) {
                                    haptic.performHapticFeedback(
                                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress,
                                    )
                                    onOpenGoodCategory()
                                }
                            }
                            try {
                                while (true) {
                                    val e = awaitPointerEvent()
                                    if (consumed) {
                                        e.changes.forEach { it.consume() }
                                        if (e.changes.all { !it.pressed }) break
                                    } else if (e.changes.all { !it.pressed }) {
                                        break // up 提前 → 短按（timer 随 finally 取消）
                                    }
                                }
                            } finally {
                                timer.cancel()
                            }
                        }
                    },
            ) {
                BottomShade(
                    alpha = 1f,
                    height = 56.dp + 18.dp + navBottom,
                    color = colors.bg,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp + navBottom)
                        .width(barWidth),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassCapsule(
                        backdrop = bd,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        edge = GlassEdge.Highlight,
                    ) {
                        Row(
                            Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BottomPill(
                                "热门",
                                selected = sortKey == ThreadSort.HOT.key,
                                onClick = { switchSort(ThreadSort.HOT.key) },
                            )
                            BottomPill(
                                "最新",
                                selected = sortKey == ThreadSort.LATEST.key || sortKey == ThreadSort.CREATE.key,
                                onClick = { switchSort(effectiveLatestSort().key) },
                            )
                            // F-055/070：长按 350ms 静默进精选分类页（外层 Box 判定）；首次点「精选」弹一次性提示
                            BottomPill(
                                "精选",
                                selected = sortKey == ThreadSort.GOOD.key,
                                onBounds = { goodPillBounds = it },
                                onClick = {
                                    if (!SettingsStore.goodLongpressHintShown()) {
                                        SettingsStore.setGoodLongpressHintShown()
                                        showGoodHint = true
                                    }
                                    switchSort(ThreadSort.GOOD.key)
                                },
                            )
                        }
                    }
                    // 加号圆钮：与胶囊分离并排、同一玻璃材质（发帖入口）
                    // 发帖风险须知（对齐回复入口）：未登录 toast；已关提醒直进发帖页，否则先弹须知
                    GlassCapsule(
                        backdrop = bd,
                        modifier = Modifier
                            .size(56.dp)
                            .tpClickable(CircleShape) {
                                if (!AuthManager.isLoggedIn) {
                                    Toast.makeText(context, "请先登录贴吧账号", Toast.LENGTH_SHORT).show()
                                } else if (SettingsStore.replyNoticeOff()) {
                                    onCompose(forumName, forum?.id?.toString().orEmpty())
                                } else {
                                    showComposeNotice = true
                                }
                            },
                        edge = GlassEdge.Highlight,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.Icon(
                                TpIcons.Plus,
                                null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        },
        topBar = { p, bd, materialHeight ->
            val sinkPx = with(LocalDensity.current) { materialHeight.toPx() }
            ProgressiveTopBarMaterial(
                progress = p,
                backdrop = bd,
                height = materialHeight,
                modifier = Modifier
                    .immersiveChromeSink(immersiveUi.sink, sinkPx)
                    .immersiveBlockWhenHidden(immersiveUi.hidden),
            ) {
                // ⚠️ 必须固定 44dp 行高：fillMaxSize 会让按钮行「垂直居中于材质带」，
                // 与 PageShell 的 contentTop（statusTop+44+gap）脱节 → 吧头顶部间距失控
                if (searchMode) {
                    // 搜索态：搜索输入框（可实输入）+ 取消；提交提示逻辑随 F-056 逻辑批接入
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = statusTop)
                            .height(44.dp)
                            .padding(start = Spacing.lg, end = Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SolidSurface(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(22.dp),
                        ) {
                            Row(
                                Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.material3.Icon(
                                    TpIcons.Search,
                                    null,
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(Spacing.sm))
                                androidx.compose.foundation.text.BasicTextField(
                                    value = searchText,
                                    onValueChange = { onSearchTextChanged(it) },
                                    singleLine = true,
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        fontSize = fs(14),
                                        color = colors.textPrimary,
                                    ),
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                                    ),
                                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                        onSearch = {
                                            searchDebounceJob?.cancel()
                                            submitSearch()
                                        },
                                    ),
                                    cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.brand),
                                    decorationBox = { inner ->
                                        Box {
                                            if (searchText.isEmpty()) {
                                                Text(
                                                    "搜索本吧内的帖子",
                                                    fontSize = fs(14),
                                                    color = colors.textTertiary,
                                                    maxLines = 1,
                                                )
                                            }
                                            inner()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(searchFocus),
                                )
                            }
                        }
                        // 自动聚焦+拉起键盘：放在输入框**组件内部**（节点 attach 后启动，时机精确）。
                        // ⚠️ 只 show 不 hide——此前的「循环里 hide→show」会制造「弹→收→弹」抽搐
                        //（第二次迭代的 hide 把刚弹出的键盘收回去），单次干净序列无抽搐；
                        // IME 若真卡死（系统级状态异常）属输入法自身问题，重启输入法即可（与其它 App 一致）
                        val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                        val immView = androidx.compose.ui.platform.LocalView.current
                        LaunchedEffect(Unit) {
                            val imm = immView.context.getSystemService(
                                android.content.Context.INPUT_METHOD_SERVICE,
                            ) as android.view.inputmethod.InputMethodManager
                            kotlinx.coroutines.delay(120)
                            runCatching { searchFocus.requestFocus() }
                            runCatching { immView.requestFocus() }
                            kotlinx.coroutines.delay(100)
                            kb?.show()
                            runCatching { imm.showSoftInput(immView, 0) }
                        }
                        Text(
                            "取消",
                            fontSize = fs(15),
                            color = colors.brand,
                            modifier = Modifier
                                .tpClickable { exitSearch() },
                        )
                    }
                } else {
                    // 默认顶栏（上游三钮）：返回（左）+ 弹性空白 + ⇅（仅最新档）/搜索/更多（右）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = statusTop)
                            .height(44.dp)
                            .padding(start = Spacing.lg, end = Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RoundBtn(TpIcons.Back, onClick = { onBack() }, desc = "返回")
                        Spacer(Modifier.weight(1f))
                        // ⇅ 子排序钮（F-053）：仅「最新」档显示；点击弹出排序菜单（对齐鸿蒙 showLatestSortMenu）
                        if (sortKey == ThreadSort.LATEST.key || sortKey == ThreadSort.CREATE.key) {
                            RoundBtn(
                                TpIcons.Sort,
                                onClick = { showLatestSortMenu = true },
                                desc = "最新排序方式：${latestSortLabel()}",
                            )
                        }
                        RoundBtn(TpIcons.Search, onClick = { searchMode = true }, desc = "搜索吧内帖子")
                        RoundBtn(TpIcons.More, onClick = { showMore = true }, desc = "更多")
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().immersiveScrollConnection(immersiveUi)) {
        // 搜索态正文（F-056）：已提交搜索 → 搜索结果列表替换排序内容
        if (searched) {
            SearchResultsContent(
                results = searchResults,
                columns = columns,
                cardWidthDp = cardWidthDp,
                contentTop = padding.calculateTopPadding() + Spacing.sm,
                loading = searchLoading,
                loadingMore = searchLoadingMore,
                error = searchError,
                hasMore = searchHasMore,
                query = searchText,
                onLoadMore = { loadSearch(searchPage + 1, replace = false) },
                onRetry = { loadSearch(1, replace = true) },
                forumName = forumName,
                forumId = forum?.id?.toString().orEmpty(),
                onOpenThread = onOpenThread,
                onLikeThread = { toggleThreadLike(it) },
            )
        } else {
        // 本次转场方向（新档进入方向）：transitionSpec 在转场启动时写入，content lambda 读取。
        // 非 State（普通数组 holder）——transitionSpec 在组合期被调用，不能写 snapshot state
        val transDir = remember { floatArrayOf(1f) }
        TpPullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { load(ThreadSort.fromKey(sortKey), 1, replace = true) },
            modifier = Modifier.fillMaxSize(),
            indicatorTopPadding = padding.calculateTopPadding() + Spacing.xs,
        ) {
            // 切档动画（F-060）：方向 = 档位序（热门→最新→精选），280ms 滑动淡入淡出；
            // 每档独立 staggered state（共享会串滚动位置），随 AnimatedContent 自然并持
            AnimatedContent(
                targetState = sortKey,
                transitionSpec = {
                    val to = ThreadSort.fromKey(targetState).ordinal
                    val from = ThreadSort.fromKey(initialState).ordinal
                    transDir[0] = if (to >= from) 1f else -1f
                    // 纯滑动（无 fade）：content 级 fadeIn/fadeOut 会作用到整个 content（含吧头 item）——
                    // 吧头跟着 0→1 淡入 = 用户看到的「闪一下」。去掉 fade 后 content alpha 恒 1，
                    // 吧头只受位移影响（已有反向抵消钉住）→ 转场中吧头零位移零亮度变化
                    if (to >= from) {
                        slideInHorizontally(animationSpec = tween(280)) { it / 3 } togetherWith
                            slideOutHorizontally(animationSpec = tween(280)) { -it / 3 }
                    } else {
                        slideInHorizontally(animationSpec = tween(280)) { -it / 3 } togetherWith
                            slideOutHorizontally(animationSpec = tween(280)) { it / 3 }
                    }
                },
                label = "threadSortSwitch",
                modifier = Modifier.fillMaxSize(),
            ) { key ->
                // 转场反向抵消（吧头视觉静止而卡片照常滑动）：
                // 读本 content 的 EnterExitState 转场进度 p（新档 PreEnter→Visible = 0→1；
                // 旧档 Visible→PostExit = 1→0，与 slide 同 tween(280)）；
                // 卡片滑动位移 = entryDir × (1-p) × 屏宽/3（与 slideIn/slideOut { it/3 } 同函数）；
                // 吧头反向平移抵消、alpha 交叉淡化——稳定态 p=1 → shift 0 / alpha 1，无额外开销
                val p by transition.animateFloat(
                    transitionSpec = { tween(280) },
                    label = "headerShift",
                ) { st -> if (st == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
                val isIncoming = transition.targetState == androidx.compose.animation.EnterExitState.Visible
                val entryDir = if (isIncoming) transDir[0] else -transDir[0]
                val slidePx = with(density) { screenWidth.dp.toPx() } / 3f
                val contentShift = entryDir * (1f - p) * slidePx
                SortGrid(
                    key = "$forumName|$key",
                    sort = ThreadSort.fromKey(key),
                    version = listVersion,
                    columns = columns,
                    cardWidthDp = cardWidthDp,
                    topPadding = padding.calculateTopPadding(),
                    bottomPadding = padding.calculateBottomPadding(),
                    forum = forum,
                    forumName = forumName,
                    isLiked = isLiked,
                    signDays = signDays,
                    refreshing = refreshing,
                    loadingMore = loadingMore,
                    error = error,
                    onFollow = { toggleFollow() },
                    onSign = { sign() },
                    onOpenThread = onOpenThread,
                    onLoadMore = { sort, page ->
                        load(sort, page, replace = false)
                    },
                    onSwipeSort = { dir -> switchSort(shiftSortKey(sortKey, dir, latestSortMode)) },
                    currentKey = "$forumName|$sortKey",
                    headerShiftX = -contentShift,
                    contentAlpha = p,
                    onAtTopChanged = { threadAtTop = it },
                    onLikeThread = { toggleThreadLike(it) },
                    retapTick = retapTick,
                )
            }
        }
        }
        }
    }

    // F-055 精选长按提示浮层（页内覆盖层，点任意处/3 秒自动消失）
    if (showGoodHint) {
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(3000)
            showGoodHint = false
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(9f)
                .background(Color(0x8C000000))
                .tpClickable { showGoodHint = false },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "「精选」档已切换；精选分类页（含长按入口）随下批接入",
                fontSize = fs(14),
                fontWeight = FontWeight.Medium,
                color = Color.White,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }

    // 顶栏「更多」面板（对齐上游 ForumMoreSheet：关注/取关 · 分享吧 · 跳官方吧主页）
    if (showMore) {
        OptionSheet(
            title = forumName,
            options = listOf(
                (if (isLiked) "取消关注" else "关注") to if (isLiked) "不再接收该吧更新" else "接收该吧更新",
                "分享吧" to "系统分享（无分享渠道时复制链接）",
                "跳转官方吧主页" to "在浏览器中打开本吧（不携带登录信息）",
            ),
            selectedIndex = -1,
            onSelect = { idx ->
                showMore = false
                when (idx) {
                    0 -> toggleFollow()
                    1 -> shareForum()
                    2 -> showJump = true
                }
            },
            onDismiss = { showMore = false },
        )
    }

    // 跳官方吧主页确认弹窗（页内覆盖层，对齐上游 ForumJumpDialogCard 文案）
    if (showJump) {
        val jumpUrl = "https://tieba.baidu.com/f?kw=" + java.net.URLEncoder.encode(forumName, "UTF-8")
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(10f)
                .background(Color(0x8C000000))
                .tpClickable { showJump = false },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .background(colors.bgElevated, RoundedCornerShape(32.dp))
                    .padding(Spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "确认是否跳转官方吧主页",
                    fontSize = fs(17),
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "将在官方贴吧中打开本吧（仅携带吧名，不含登录信息）",
                    fontSize = fs(13),
                    color = colors.textSecondary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    jumpUrl,
                    fontSize = fs(12),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .background(colors.bgSurface, RoundedCornerShape(22.dp))
                            .tpClickable(RoundedCornerShape(22.dp)) { showJump = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("取消", fontSize = fs(15), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .background(colors.brand, RoundedCornerShape(22.dp))
                            .tpClickable(RoundedCornerShape(22.dp)) {
                                showJump = false
                                jumpOfficial()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("确定", fontSize = fs(15), fontWeight = FontWeight.Medium, color = Color.White)
                    }
                }
            }
        }
    }

    // 发帖风险须知弹窗（复用回复须知组件与 replyNoticeOff 开关：勾「不再提示」同步关闭设置项）
    ReplyNoticeOverlay(
        visible = showComposeNotice,
        onDismiss = { showComposeNotice = false },
        onConfirm = { dontShow ->
            showComposeNotice = false
            if (dontShow) SettingsStore.setReplyNoticeOff(true)
            onCompose(forumName, forum?.id?.toString().orEmpty())
        },
        title = "发帖须知",
        message = "发帖内容由贴吧服务端校验。使用第三方客户端高频或异常发帖可能触发风控、禁言甚至封号，请勿批量刷帖或发送违规内容。",
        confirmLabel = "仍要发帖",
    )

    // 「最新」档排序菜单（对齐收藏页 FavSortMenuOverlay / 鸿蒙 LatestSortMenuContent：顶栏右下弹出，
    // 宽 210dp、16 圆角 + 阴影 + 分隔线 + ✓ 勾选；AnimatedVisibility 常驻组合树，开/关都有 150ms 淡入缩放动画）
    LatestSortMenuOverlay(
        visible = showLatestSortMenu,
        latestSortMode = latestSortMode,
        menuTopPadding = statusTop + 44.dp + 8.dp,
        onSelect = { mode -> applyLatestSort(mode) },
        onDismiss = { showLatestSortMenu = false },
    )
}

/**
 * 「最新」档排序菜单（两项：按回复时间排序 / 按发帖时间排序；锚定顶栏右侧）。
 * 控件几何与收藏页 FavSortMenuOverlay 逐项同源（210dp 宽 / 16dp 圆角 / 10dp 阴影 / 1dp 分隔线 /
 * 项圆角 12dp / 内边距 16dp / Check 图标 14dp）；动效 = 150ms 淡入 + scale 0.96→1 / 150ms 淡出。
 */
@Composable
private fun LatestSortMenuOverlay(
    visible: Boolean,
    latestSortMode: Int,
    menuTopPadding: androidx.compose.ui.unit.Dp,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TpTheme.colors
    androidx.activity.compose.BackHandler(enabled = visible) { onDismiss() }
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(Motion.FADE_MINOR_MS, easing = Motion.EaseOut)) +
            scaleIn(tween(Motion.FADE_MINOR_MS, easing = Motion.EaseOut), initialScale = 0.96f),
        exit = fadeOut(tween(Motion.FADE_MINOR_MS, easing = Motion.EaseInOut)),
        modifier = Modifier.fillMaxSize().zIndex(12f),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().tpClickable { onDismiss() })
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = menuTopPadding, end = Spacing.lg)
                    .width(210.dp)
                    .shadow(10.dp, RoundedCornerShape(16.dp))
                    .background(colors.bgElevated, RoundedCornerShape(16.dp))
                    .border(1.dp, colors.divider, RoundedCornerShape(16.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { }
                    .padding(vertical = 6.dp),
            ) {
                listOf(0 to "按回复时间排序", 1 to "按发帖时间排序").forEach { (mode, label) ->
                    val selected = latestSortMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .tpClickable(RoundedCornerShape(12.dp)) { onSelect(mode) }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            label,
                            fontSize = fs(14),
                            fontWeight = FontWeight.Medium,
                            color = if (selected) colors.brand else colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            androidx.compose.material3.Icon(
                                TpIcons.Check,
                                null,
                                tint = colors.brand,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 渐显带进度代理：由当前档的 SortGrid 回写（单一来源） */
private val topBarProgress = androidx.compose.runtime.mutableStateOf(0f)

/** 档位序偏移：hot(0) → 最新(1，按子模式映射 LATEST/CREATE) → 精选(2)，左右滑与动画方向共用 */
private fun shiftSortKey(current: String, dir: Int, latestMode: Int): String {
    val latestKey = if (latestMode == 0) ThreadSort.LATEST.key else ThreadSort.CREATE.key
    val order = listOf(ThreadSort.HOT.key, latestKey, ThreadSort.GOOD.key)
    val idx = order.indexOfFirst { it == current }.coerceAtLeast(0)
    val next = (idx + dir).coerceIn(0, order.size - 1)
    return order[next]
}

/**
 * 单档列表（AnimatedContent 内容）：独立 staggered state（位置存回 Session），
 * 吧头通栏 + 置顶前置卡片 + 三态页脚 + 触底加载 + 左右滑切档手势（F-057）。
 */
@Composable
private fun SortGrid(
    key: String,
    sort: ThreadSort,
    version: Int,
    columns: Int,
    cardWidthDp: Int,
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp,
    forum: PbForum?,
    forumName: String,
    isLiked: Boolean,
    signDays: Int,
    refreshing: Boolean,
    loadingMore: Boolean,
    error: String?,
    onFollow: () -> Unit,
    onSign: () -> Unit,
    onOpenThread: (ThreadOpenTarget) -> Unit,
    onLoadMore: (ThreadSort, Int) -> Unit,
    onSwipeSort: (Int) -> Unit,
    /** 当前选中档的完整 key——渐显带进度回写守卫（转场期间旧档不写，防 alpha 闪跳） */
    currentKey: String,
    /** 转场反向抵消：该档在切档动画中的滑动位移（px）的相反数——吧头视觉静止 */
    headerShiftX: Float = 0f,
    /** 转场进度 p（新档 0→1 / 旧档 1→0）——卡片淡入淡出（吧头豁免、alpha 恒 1） */
    contentAlpha: Float = 1f,
    /** 沉浸式阅读补全：当前档列表是否在顶部（供顶层 atTop 判定） */
    onAtTopChanged: (Boolean) -> Unit = {},
    onLikeThread: (HomeThread) -> Unit = {},
    /** 重复点当前排序广播（仅当前档响应：回顶动画） */
    retapTick: Int = 0,
) {
    val colors = TpTheme.colors
    val state = rememberLazyStaggeredGridState(
        ThreadListSession.indexByForumSort[key] ?: 0,
        ThreadListSession.offsetByForumSort[key] ?: 0,
    )
    // 底栏重复点当前排序：立即回顶（与下拉刷新/刷新成功后回顶同观感）
    var seenRetap by remember(key) { mutableStateOf(retapTick) }
    LaunchedEffect(retapTick) {
        if (retapTick != seenRetap) {
            seenRetap = retapTick
            if (key == currentKey) runCatching { state.animateScrollToItem(0) }
        }
    }
    // Session map 非响应式：version（load 成功 / 切档时自增）触发重组重读
    val list = remember(key, version) { ThreadListSession.itemsByForumSort[key] ?: emptyList() }
    val hasMore = ThreadListSession.hasMoreByForumSort[key] ?: true
    val stalled = ThreadListSession.stalledByForumSort[key] ?: 0
    // 紧凑档（F-068）：卡宽 < 240 切 30/15 胶囊
    val compact = cardWidthDp < 240

    // 滚动位置存回（切档 / 退页都走 onDispose）
    DisposableEffect(key) {
        onDispose {
            ThreadListSession.indexByForumSort[key] = state.firstVisibleItemIndex
            ThreadListSession.offsetByForumSort[key] = state.firstVisibleItemScrollOffset
        }
    }

    // 触底加载（F-062）
    val shouldLoadMore by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= info.totalItemsCount - 6
        }
    }
    LaunchedEffect(shouldLoadMore, key, list.size) {
        if (shouldLoadMore && hasMore && !loadingMore && !refreshing && list.isNotEmpty()) {
            val page = ThreadListSession.pageByForumSort[key] ?: 1
            val nextPage = if (sort == ThreadSort.HOT) (page + 1).coerceAtLeast(3) else page + 1
            onLoadMore(sort, nextPage)
        }
    }

    // 渐显带进度（规范共享实现：smoothstep + 280ms 平滑），回写给 PageShell（单一来源）。
    // ⚠️ 仅当前选中档回写——切档动画 280ms 内新旧两档 SortGrid 同存，若都回写，
    // 旧档（滚动态 progress=1）与新档（顶部 0）互相覆盖 → 渐显带 alpha 闪跳「消失」
    //（吧头/内容裸露，用户看到「吧头在渐显层下面」；首次左右切档必现、回顶后切不现——回写竞争实锤）
    val materialProgress = rememberMaterialProgress(state)
    LaunchedEffect(materialProgress) {
        snapshotFlow { materialProgress.value }.collect { v ->
            if (key == currentKey) topBarProgress.value = v
        }
    }
    val atTop by remember(state) {
        derivedStateOf {
            val first = state.layoutInfo.visibleItemsInfo.firstOrNull()
            first == null || (first.index == 0 && first.offset.y > 0)
        }
    }
    LaunchedEffect(atTop, key) {
        if (key == currentKey) onAtTopChanged(atTop)
    }

    // 持续图片预取（吧主页此前完全没有）：吧头 1 项 + 可选置顶卡 1 项 → 网格下标偏移
    val prefetchOffset = 1 + if (list.any { it.isTop }) 1 else 0
    CardListImagePrefetcher(
        gridState = state,
        threads = { list.filter { !it.isTop } },
        cardWidthDp = cardWidthDp,
        listKey = version to key,
        indexOffset = prefetchOffset,
    )

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(columns),
        state = state,
        modifier = Modifier
            .fillMaxSize()
            // 左右滑切档（F-057）：up 时判定位移，事件被内部消费（点击/横滑）则放弃
            .pointerInput(key) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startY = down.position.y
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.all { it.isConsumed }) break
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (abs(dx) > 96f && abs(dx) > abs(dy) * 1.5f) {
                                onSwipeSort(if (dx < 0) 1 else -1)
                            }
                            break
                        }
                    }
                }
            },
        contentPadding = PaddingValues(
            start = Spacing.lg,
            end = Spacing.lg,
            top = topPadding + Spacing.sm,
            bottom = bottomPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalItemSpacing = Spacing.md,
    ) {
        // 吧头（F-061）：横竖屏恒通栏（上游拍板）。在列表流内（滚动跟随）；
        // 切档转场时由 headerShiftX 反向抵消滑动位移（alpha 恒 1 不淡化——旧档淡出/新档淡入
        // 的亮度变化就是用户看到的「闪一下」；两档吧头内容完全相同，重叠在原点 = 视觉一张没动过）
        item(span = StaggeredGridItemSpan.FullLine, key = "forum_header") {
            ForumHeaderCard(
                forum = forum,
                forumName = forumName,
                isLiked = isLiked,
                signDays = signDays,
                onFollow = onFollow,
                onSign = onSign,
                modifier = Modifier.graphicsLayer {
                    translationX = headerShiftX
                },
            )
        }
        when {
            error != null && list.isEmpty() -> item(span = StaggeredGridItemSpan.FullLine) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = contentAlpha }
                        .padding(vertical = 64.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(error, fontSize = fs(14), color = colors.textTertiary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }

            // 骨架按列铺（消「Loading 单列 → 加载完跳多列」跳变）
            list.isEmpty() && (refreshing || loadingMore) -> items(columns * 3) {
                Box(Modifier.graphicsLayer { alpha = contentAlpha }) { SkeletonCard() }
            }

            else -> {
                // 置顶合并卡（对齐上游 PinnedThreadItem：一张 bgCard 内装全部置顶单行条目）
                // + 普通帖 ThreadCard（置顶项不再重复出现）
                val pinned = list.filter { it.isTop }
                val normal = list.filter { !it.isTop }
                if (pinned.isNotEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine, key = "pinned_card") {
                        Box(Modifier.graphicsLayer { alpha = contentAlpha }) {
                            PinnedCard(pinned, forumName, forum?.id?.toString().orEmpty(), onOpenThread)
                        }
                    }
                }
                items(normal, key = { "t_${it.tid}" }) { thread ->
                    Box(Modifier.graphicsLayer { alpha = contentAlpha }) {
                        ThreadCard(
                            thread = thread,
                            compact = compact,
                            cardWidthDp = cardWidthDp,
                            morphScope = key,
                            onClick = {
                                onOpenThread(ThreadOpenTarget(thread.tid, forumName, forum?.id?.toString().orEmpty()))
                            },
                            onPressPrefetch = {
                                ThreadDetailRepository.shared.prefetchThreadDetail(thread.tid, forum?.id ?: 0L)
                            },
                            onShare = {},
                            onComment = {
                                onOpenThread(ThreadOpenTarget(thread.tid, forumName, forum?.id?.toString().orEmpty()))
                            },
                            onLike = { onLikeThread(thread) },
                            onImageTap = { idx ->
                                if (thread.images.isNotEmpty()) {
                                    FeedImagePreviewController.open(
                                        PreviewSession(
                                            images = thread.images,
                                            origins = thread.imageOrigins,
                                            startIndex = idx.coerceIn(0, thread.images.lastIndex),
                                            host = MorphHost.FEED,
                                            ownerId = "$key:${thread.tid}",
                                            thumbUrls = thread.imageThumbs,
                                        ),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
        // 三态页脚（F-062）
        item(span = StaggeredGridItemSpan.FullLine) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = contentAlpha }
                    .padding(vertical = Spacing.lg),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    loadingMore -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(Spacing.sm))
                        Text("正在加载…", fontSize = fs(12), color = colors.textTertiary)
                    }

                    !hasMore && list.isNotEmpty() && stalled > 0 -> Text(
                        "没有更多了",
                        fontSize = fs(12),
                        color = colors.textTertiary,
                    )

                    else -> Unit
                }
            }
        }
    }
}

/**
 * 吧主页预取（对齐上游 prefetchForumThreads）：进吧页点吧卡的转场期间后台起跑首拉 + 作者校准——
 * 进页时 Session 已有数据（不重复拉）、校准完成大半，「第一次打开等一会」被转场掩盖大半。
 * 自有 scope（进程级，转场不中断）；同吧已有首拉数据时跳过（幂等）。
 */
object ThreadListPrefetch {
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO,
    )
    private val repo = ThreadListRepository()
    private val profileRepo = ProfileRepository()
    private var lastForum: String = ""

    fun start(forumName: String) {
        if (forumName == lastForum) return
        lastForum = forumName
        val key = "$forumName|${ThreadSort.HOT.key}"
        if ((ThreadListSession.itemsByForumSort[key] ?: emptyList()).isNotEmpty()) return
        scope.launch {
            runCatching { repo.fetch(forumName, ThreadSort.HOT, 1) }
                .onSuccess { result ->
                    ThreadListSession.pageByForumSort[key] = result.page
                    ThreadListSession.hasMoreByForumSort[key] = result.list.isNotEmpty()
                    ThreadListSession.stalledByForumSort[key] = 0
                    result.forum?.let { ThreadListSession.forumByName[forumName] = it }
                    val hotIds = ThreadListSession.hotIdsByForum.getOrPut(forumName) { HashSet() }
                    result.list.forEach { if (it.tid > 0) hotIds.add(it.tid) }
                    ThreadListSession.itemsByForumSort[key] = result.list
                    // 顺带并发校准本档缺失作者（判定与主校准链一致：isPlaceholderName 覆盖变体占位）
                    val targets = result.list.filter {
                        it.authorId.toLongOrNull() != null &&
                            (ProfileRepository.isPlaceholderName(it.authorName) || it.authorAvatar.isEmpty())
                    }
                    val fixed = kotlinx.coroutines.coroutineScope {
                        targets.map { t ->
                            async {
                                val uid = t.authorId.toLongOrNull() ?: return@async null
                                val u = profileRepo.fetchUser(uid) ?: return@async null
                                if (ProfileRepository.isPlaceholderName(u.first) && u.second.isEmpty()) return@async null
                                t.tid to u
                            }
                        }.awaitAll().filterNotNull()
                    }
                    if (fixed.isNotEmpty()) {
                        val fixedMap = fixed.toMap()
                        ThreadListSession.itemsByForumSort[key] =
                            (ThreadListSession.itemsByForumSort[key] ?: emptyList()).map {
                                val f = fixedMap[it.tid]
                                if (f != null) it.copy(authorName = f.first, authorAvatar = f.second) else it
                            }
                    }
                }
        }
    }
}
/** 「吧主页默认进入界面」（F-063）：0 热门（缺省）/ 1 最新（使用习惯设置）；最新档按其子排序模式映射 */
private fun defaultSortKey(): String =
    if (SettingsStore.forumDefaultSort() == 1) {
        if (SettingsStore.latestSortMode() == 0) ThreadSort.LATEST.key else ThreadSort.CREATE.key
    } else {
        ThreadSort.HOT.key
    }

/**
 * 置顶合并卡（对齐上游 `PinnedThreadItem` + 合并卡形态）：
 * 一张 bgCard 内装全部置顶帖，每条 = 徽章（置顶黑底 / 精品 brand 底）+ 单行标题，点击进详情。
 */
@Composable
private fun PinnedCard(
    items: List<HomeThread>,
    forumName: String,
    forumId: String,
    onOpenThread: (ThreadOpenTarget) -> Unit,
) {
    val colors = TpTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card)),
    ) {
        items.forEachIndexed { index, thread ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .tpClickable { onOpenThread(ThreadOpenTarget(thread.tid, forumName, forumId)) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (thread.isGood) "精品" else "置顶",
                    fontSize = fs(13),
                    color = Color.White,
                    modifier = Modifier
                        .background(
                            if (thread.isGood) colors.brand else colors.badgePin,
                            RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
                Text(
                    thread.title,
                    fontSize = fs(15),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (index < items.size - 1) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp)
                        .height(0.5.dp)
                        .background(colors.divider),
                )
            }
        }
    }
}

/** 底栏三档钮（选中 = brand 蓝字加粗，无胶囊底——用户拍板去掉选中指示器底） */
@Composable
private fun BottomPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit = {},
    /** 窗口坐标 bounds 上报（精选长按判定用——GlassCapsule 内 pointerInput 失灵，长按挂外层 Box 按位置判定） */
    onBounds: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
) {
    val colors = TpTheme.colors
    var base = Modifier
        .height(36.dp)
        .tpClickable(RoundedCornerShape(18.dp)) { onClick() }
    if (onBounds != null) {
        base = base.onGloballyPositioned { onBounds(it.boundsInWindow()) }
    }
    Box(
        modifier = base.padding(horizontal = Spacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = fs(14),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.brand else colors.textSecondary,
        )
    }
}

/** 首拉骨架卡（按列铺，与 ThreadCard 结构同构；GoodCategoryScreen 复用） */
@Composable
internal fun SkeletonCard() {
    val colors = TpTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .padding(Spacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(colors.skeletonBase))
            Spacer(Modifier.width(Spacing.sm))
            Column {
                Box(
                    Modifier
                        .width(120.dp)
                        .height(10.dp)
                        .background(colors.skeletonBase, RoundedCornerShape(5.dp)),
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .width(80.dp)
                        .height(8.dp)
                        .background(colors.skeletonBase, RoundedCornerShape(4.dp)),
                )
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Box(
            Modifier
                .fillMaxWidth()
                .height(16.dp)
                .background(colors.skeletonBase, RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth(0.7f)
                .height(12.dp)
                .background(colors.skeletonBase, RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.height(Spacing.md))
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(colors.skeletonBase, RoundedCornerShape(Radius.grid)),
        )
    }
}

/**
 * 44 圆钮（顶栏返回/分享/⇅）——SolidSurface 假玻璃。
 * 决策记录（2026-12-13）：真玻璃技术可行（chrome 在录制子树外，无递归、点击链路通），
 * 但列表滚动内容从磨砂底实时穿过 → 顶栏视觉噪音大，用户拍板维持假玻璃。
 */
@Composable
private fun RoundBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    /** 无障碍语义（TalkBack 读出的按钮用途） */
    desc: String? = null,
) {
    val colors = TpTheme.colors
    SolidSurface(
        modifier = Modifier.size(44.dp).tpClickable(CircleShape) { onClick() },
        shape = CircleShape,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(
                icon,
                desc,
                tint = colors.textPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 搜索结果列表（F-056）：瀑布流（列数与吧主页一致）+ 骨架/空态/错误重试 + 触底加载。
 */
@Composable
private fun SearchResultsContent(
    results: List<HomeThread>,
    columns: Int,
    cardWidthDp: Int,
    contentTop: androidx.compose.ui.unit.Dp,
    loading: Boolean,
    loadingMore: Boolean,
    error: String?,
    hasMore: Boolean,
    query: String,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    forumName: String,
    forumId: String,
    onOpenThread: (ThreadOpenTarget) -> Unit,
    onLikeThread: (HomeThread) -> Unit = {},
) {
    val colors = TpTheme.colors
    val state = rememberLazyStaggeredGridState()
    val shouldLoadMore by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= info.totalItemsCount - 6
        }
    }
    LaunchedEffect(shouldLoadMore, results.size) {
        if (shouldLoadMore && hasMore && !loadingMore && !loading && results.isNotEmpty()) {
            onLoadMore()
        }
    }
    // 持续图片预取（吧内搜索结果）
    CardListImagePrefetcher(
        gridState = state,
        threads = { results },
        cardWidthDp = cardWidthDp,
        listKey = results.size,
        indexOffset = 0,
    )
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(columns),
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.lg,
            end = Spacing.lg,
            top = contentTop,
            bottom = 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalItemSpacing = Spacing.md,
    ) {
        when {
            error != null && results.isEmpty() -> item(span = StaggeredGridItemSpan.FullLine) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(error, fontSize = fs(14), color = colors.textTertiary)
                    Spacer(Modifier.height(Spacing.md))
                    Text(
                        "重试",
                        fontSize = fs(14),
                        fontWeight = FontWeight.Medium,
                        color = colors.brand,
                        modifier = Modifier.tpClickable { onRetry() },
                    )
                }
            }

            loading && results.isEmpty() -> items(columns * 3) { SkeletonCard() }

            results.isEmpty() -> item(span = StaggeredGridItemSpan.FullLine) {
                Box(Modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) {
                    Text("本吧没有找到与「$query」相关的帖子", fontSize = fs(14), color = colors.textTertiary)
                }
            }

            else -> items(results, key = { "s_${it.tid}" }) { thread ->
                ThreadCard(
                    thread = thread,
                    cardWidthDp = cardWidthDp,
                    morphScope = "tl_search",
                    onClick = { onOpenThread(ThreadOpenTarget(thread.tid, forumName, forumId)) },
                    onPressPrefetch = {
                        ThreadDetailRepository.shared.prefetchThreadDetail(
                            thread.tid,
                            forumId.toLongOrNull() ?: 0L,
                        )
                    },
                    onShare = {},
                    onComment = { onOpenThread(ThreadOpenTarget(thread.tid, forumName, forumId)) },
                    onLike = { onLikeThread(thread) },
                    onImageTap = { idx ->
                        if (thread.images.isNotEmpty()) {
                            FeedImagePreviewController.open(
                                PreviewSession(
                                    images = thread.images,
                                    origins = thread.imageOrigins,
                                    startIndex = idx.coerceIn(0, thread.images.lastIndex),
                                    host = MorphHost.FEED,
                                    ownerId = "tl_search:${thread.tid}",
                                    thumbUrls = thread.imageThumbs,
                                ),
                            )
                        }
                    },
                )
            }
        }
        item(span = StaggeredGridItemSpan.FullLine) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    loadingMore -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(Spacing.sm))
                        Text("正在加载…", fontSize = fs(12), color = colors.textTertiary)
                    }

                    !hasMore && results.isNotEmpty() -> Text("没有更多了", fontSize = fs(12), color = colors.textTertiary)

                    else -> Unit
                }
            }
        }
    }
}

/**
 * 吧头（F-061，对齐上游 `ForumHeaderBuilder`）：头像 88 圆 / 吧名「XXX吧」19sp /
 * 经验条行（6dp 进度条 + 经验值 + 签到钮 Blank 推右）/ 等级行 `LV{userLevel+1} + levelName`。
 * 背景 = 页面底色（上游非卡片形态）；**无独立关注钮**（未关注时签到钮兼作关注入口，文案「未关注」brand 色）
 * ——关注/取关完整入口在「更多」面板（片 2）。多列档经验条限宽 220（上游 §4.8 T-F）。
 */
@Composable
private fun ForumHeaderCard(
    forum: PbForum?,
    forumName: String,
    isLiked: Boolean,
    signDays: Int,
    onFollow: () -> Unit,
    onSign: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TpTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 吧头像 88 圆（首字 32sp 兜底）
        Box(
            modifier = Modifier.size(88.dp).clip(CircleShape).background(colors.skeletonBase),
            contentAlignment = Alignment.Center,
        ) {
            val avatar = forum?.avatar.orEmpty()
            if (avatar.isNotEmpty()) {
                TpAsyncImage(
                    url = avatar,
                    contentDescription = forumName,
                    targetWidth = 88.dp,
                    allowPlaceholder = true,
                    modifier = Modifier.fillMaxSize(),
                    fallback = { AvatarPlaceholder(88.dp) },
                )
            } else {
                AvatarPlaceholder(88.dp)
            }
        }
        // 吧信息列
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 吧名「XXX吧」
            Text(
                "${forumName}吧",
                fontSize = fs(19),
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // 经验条行：进度条 + 经验值 + 签到钮（Blank 推右）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val curScore = forum?.curScore ?: 0L
                    val levelupScore = forum?.levelupScore ?: 0L
                    val percent = if (levelupScore > 0) {
                        ((curScore.toFloat() / levelupScore) * 100).toInt().coerceIn(0, 100)
                    } else 0
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(colors.bgElevated, RoundedCornerShape(3.dp)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(percent / 100f)
                                .height(6.dp)
                                .background(colors.textPrimary, RoundedCornerShape(3.dp)),
                        )
                    }
                    if (curScore > 0) {
                        Text(
                            "$curScore/${if (levelupScore > 0) levelupScore.toString() else "---"} 经验",
                            fontSize = fs(11),
                            color = colors.textTertiary,
                        )
                    }
                }
                SignButton(
                    isLiked = isLiked,
                    signDays = signDays,
                    onFollow = onFollow,
                    onSign = onSign,
                )
            }
            // 等级行：LV = userLevel + 1（上游口径）
            val levelName = forum?.levelName.orEmpty()
            val lv = (forum?.userLevel ?: 0) + 1
            if (levelName.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("LV$lv", fontSize = fs(14), fontWeight = FontWeight.Medium, color = colors.textTertiary)
                    Text(levelName, fontSize = fs(14), color = colors.textTertiary)
                }
            } else {
                Text("LV$lv", fontSize = fs(14), color = colors.textTertiary)
            }
        }
    }
}

/**
 * 签到钮（上游三态文案）：未关注 → 「未关注」brand 色（点击=关注）；已关注 → 「已签N天」/「未签到」
 * （次要文字色，点击=签到）。假玻璃文字胶囊（页内控件，SolidSurface）。
 */
@Composable
private fun SignButton(
    isLiked: Boolean,
    signDays: Int,
    onFollow: () -> Unit,
    onSign: () -> Unit,
) {
    val colors = TpTheme.colors
    val label = if (!isLiked) "未关注" else if (signDays > 0) "已签${signDays}天" else "未签到"
    val textColor = if (!isLiked) colors.brand else colors.textSecondary
    SolidSurface(
        modifier = Modifier
            .tpClickable(RoundedCornerShape(50)) {
                if (!isLiked) onFollow() else onSign()
            },
        shape = RoundedCornerShape(50),
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Text(label, fontSize = fs(13), color = textColor)
        }
    }
}

/** ≥1 万转「1.2万」 */
private fun shortNum(n: Long): String =
    if (n >= 10_000) String.format(java.util.Locale.CHINA, "%.1f万", n / 10_000f) else n.toString()
