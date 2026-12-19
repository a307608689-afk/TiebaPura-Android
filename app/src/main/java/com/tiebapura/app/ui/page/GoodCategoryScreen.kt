package com.tiebapura.app.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import com.tiebapura.app.ui.component.TpPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.proto.PbGoodClassify
import com.tiebapura.app.data.repository.HomeThread
import com.tiebapura.app.data.repository.ThreadListRepository
import com.tiebapura.app.data.repository.ThreadSort
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.ThreadCard
import com.tiebapura.app.ui.component.CardListImagePrefetcher
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberFormFactor
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Brush
import kotlin.math.abs

/** 精选分类页会话（按 吧|cid 隔离）：列表 / 分页 / stalled——切回看过的分类直出（上游双槽零闪语义的数据层等价物） */
object GoodCategorySession {
    val itemsByForumCid = HashMap<String, List<HomeThread>>()
    val pageByForumCid = HashMap<String, Int>()
    val hasMoreByForumCid = HashMap<String, Boolean>()
    val stalledByForumCid = HashMap<String, Int>()
}

/**
 * 精选二级分类页（F-054/055/070，对齐上游 GoodCategoryPage 收敛形态）：
 *
 * · 顶部：渐显带 + 「吧名 · 精选分类」小 chip（左上）+ 分类胶囊行（全部 + 各分类，横滑，无返回钮——
 *   返回靠系统返回/侧滑，BackHandler 退出；转场自下而上 280ms/收回 240ms）；
 * · 内容：瀑布流（与吧主页同款容器）；切分类 `AnimatedContent` 左右对向平移；
 * · 左右滑切分类：外层普通容器挂手势（spec §4.5 铁律：滚动容器上挂 Pan 不触发→Android 侧
 *   pointerInput 与 LazyStaggeredGrid 同挂内容 Box，竖向滚动优先）；滑动阈值 80，边界忽略；
 * · 空分类按 Empty 呈现（上游坑 7）；多列档与吧主页同口径（<600→1、≥600 竖2横3）。
 */
@Composable
fun GoodCategoryScreen(
    forumName: String,
    classifies: List<PbGoodClassify>,
    onBack: () -> Unit,
    onOpenThread: (ThreadOpenTarget) -> Unit = {},
) {
    val colors = TpTheme.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember { ThreadListRepository() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val form = rememberFormFactor()
    val screenWidth = form.windowWidthDp
    val isLandscape = form.isLandscape
    val columns = remember(form) { form.listColumns(SettingsStore.columnModeOverride()) }
    val cardWidthDp = ((screenWidth - 32 - (columns - 1) * 12) / columns).coerceAtLeast(80)

    // 分类序列：服务端 good_classify 已含「全部」（classId=0）时不重复本地加
    val categories = remember(classifies) {
        if (classifies.any { it.classId == 0 }) classifies else listOf(PbGoodClassify(0, "全部")) + classifies
    }
    var selectedCid by remember { mutableStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var listVersion by remember { mutableStateOf(0) }
    // 当前可见分类的滚动状态（供顶栏渐显带 progress 与重复点当前分类回顶使用）。
    // 各分类列表状态在 AnimatedContent 内容里按 cid 各自新建：切换分类 = 新列表从顶部开始（回顶），
    // 且转场期间新旧两棵列表不会共用同一个 state。
    var activeGridState by remember { mutableStateOf(LazyStaggeredGridState()) }

    fun sk(cid: Int) = "$forumName|$cid"

    fun load(cid: Int, page: Int, replace: Boolean) {
        scope.launch {
            if (replace) refreshing = true else loadingMore = true
            runCatching { repo.fetch(forumName, ThreadSort.GOOD, page, cid = cid) }
                .onSuccess { result ->
                    GoodCategorySession.pageByForumCid[sk(cid)] = result.page
                    val prev = if (replace || page <= 1) emptyList() else {
                        GoodCategorySession.itemsByForumCid[sk(cid)] ?: emptyList()
                    }
                    GoodCategorySession.itemsByForumCid[sk(cid)] = prev + result.list
                    val stalled = if (result.list.isEmpty()) {
                        (GoodCategorySession.stalledByForumCid[sk(cid)] ?: 0) + 1
                    } else 0
                    GoodCategorySession.stalledByForumCid[sk(cid)] = stalled
                    GoodCategorySession.hasMoreByForumCid[sk(cid)] = result.list.isNotEmpty() && stalled < 3
                    listVersion++
                    refreshing = false
                    loadingMore = false
                }
                .onFailure {
                    refreshing = false
                    loadingMore = false
                    if ((GoodCategorySession.itemsByForumCid[sk(cid)] ?: emptyList()).isEmpty()) {
                        error = it.message ?: it.toString()
                    }
                }
        }
    }

    fun switchCategory(cid: Int) {
        if (cid == selectedCid) {
            // 重复点当前分类胶囊（对齐鸿蒙 GoodCategoryPage.selectCategory 同 cid）：只回顶，不刷新
            scope.launch { runCatching { activeGridState.animateScrollToItem(0) } }
            return
        }
        selectedCid = cid
        error = null
        listVersion++
        if (GoodCategorySession.itemsByForumCid[sk(cid)] == null) {
            load(cid, 1, replace = true)
        }
    }

    LaunchedEffect(forumName) {
        if ((GoodCategorySession.itemsByForumCid[sk(selectedCid)] ?: emptyList()).isEmpty()) {
            load(selectedCid, 1, replace = true)
        }
    }

    // 渐显带进度（PageShell + ProgressiveTopBarMaterial：模糊渐隐栏与首页/吧主页同构）
    val progress by rememberMaterialProgress(activeGridState)

    PageShell(
        progress = progress,
        background = colors.bg,
        topBarContentHeight = 38.dp,
        topBar = { p, bd, materialHeight ->
            ProgressiveTopBarMaterial(progress = p, backdrop = bd, height = materialHeight) {
                // 分类胶囊行（横滑）：FeedTab 形态与首页顶部对齐——选中 brand 实底白字 / 未选中假玻璃
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(38.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    categories.forEach { c ->
                        FeedTab(c.className.ifEmpty { "全部" }, c.classId == selectedCid) {
                            switchCategory(c.classId)
                        }
                    }
                }
            }
        },
    ) { padding ->
        TpPullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { load(selectedCid, 1, replace = true) },
            modifier = Modifier.fillMaxSize(),
            indicatorTopPadding = padding.calculateTopPadding() + Spacing.xs,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // 左右滑切分类（spec §4.5：挂外层普通容器；阈值 80，边界忽略）
                    .pointerInput(categories.size) {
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
                                    if (abs(dx) > 80f && abs(dx) > abs(dy) * 1.5f) {
                                        val idx = categories.indexOfFirst { it.classId == selectedCid }
                                        val next = idx + if (dx < 0) 1 else -1
                                        if (next in categories.indices) {
                                            switchCategory(categories[next].classId)
                                        }
                                    }
                                    break
                                }
                            }
                        }
                    },
            ) {
            // 切分类对向平移（方向 = 分类序）
            AnimatedContent(
                targetState = selectedCid,
                transitionSpec = {
                    val to = categories.indexOfFirst { it.classId == targetState }
                    val from = categories.indexOfFirst { it.classId == initialState }
                    if (to >= from) {
                        slideInHorizontally { it / 3 } + fadeIn() togetherWith
                            slideOutHorizontally { -it / 3 } + fadeOut()
                    } else {
                        slideInHorizontally { -it / 3 } + fadeIn() togetherWith
                            slideOutHorizontally { it / 3 } + fadeOut()
                    }
                },
                label = "goodCategorySwitch",
                modifier = Modifier.fillMaxSize(),
            ) { cid ->
                // 每个分类各自独立的滚动状态（AnimatedContent 按 cid 分组，切换分类即新 state 从顶开始）
                val gridState = remember(cid) { LazyStaggeredGridState() }
                LaunchedEffect(cid) { activeGridState = gridState }
                val list = remember(cid, listVersion) {
                    GoodCategorySession.itemsByForumCid[sk(cid)] ?: emptyList()
                }
                val hasMore = GoodCategorySession.hasMoreByForumCid[sk(cid)] ?: true
                val stalled = GoodCategorySession.stalledByForumCid[sk(cid)] ?: 0

                val shouldLoadMore by remember(gridState, cid) {
                    derivedStateOf {
                        val info = gridState.layoutInfo
                        val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                        last >= info.totalItemsCount - 6
                    }
                }
                LaunchedEffect(shouldLoadMore, cid, list.size) {
                    if (shouldLoadMore && hasMore && !loadingMore && !refreshing && list.isNotEmpty()) {
                        val page = GoodCategorySession.pageByForumCid[sk(cid)] ?: 1
                        load(cid, page + 1, replace = false)
                    }
                }

                // 持续图片预取（精选分类页此前完全没有）
                CardListImagePrefetcher(
                    gridState = gridState,
                    threads = { list },
                    cardWidthDp = cardWidthDp,
                    listKey = listVersion to cid,
                    indexOffset = 0,
                )

                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = padding.calculateTopPadding() + Spacing.sm,
                        bottom = padding.calculateBottomPadding() + Spacing.sm,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalItemSpacing = Spacing.md,
                ) {
                    when {
                        error != null && list.isEmpty() -> item(span = StaggeredGridItemSpan.FullLine) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) {
                                Text(error!!, fontSize = fs(14), color = colors.textTertiary)
                            }
                        }

                        list.isEmpty() && (refreshing || loadingMore) -> items(columns * 3) { idx ->
                            SkeletonCard()
                        }

                        else -> items(list, key = { "g_${it.tid}" }) { thread ->
                            val fid = ThreadListSession.forumByName[forumName]?.id?.toString().orEmpty()
                            ThreadCard(
                                thread = thread,
                                cardWidthDp = cardWidthDp,
                                onPressPrefetch = {
                                    com.tiebapura.app.data.repository.ThreadDetailRepository.shared.prefetchThreadDetail(
                                        thread.tid,
                                        fid.toLongOrNull() ?: 0L,
                                    )
                                },
                                onClick = { onOpenThread(ThreadOpenTarget(thread.tid, forumName, fid)) },
                                onShare = {},
                                onComment = { onOpenThread(ThreadOpenTarget(thread.tid, forumName, fid)) },
                                onLike = {},
                            )
                        }
                    }
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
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
        }
    }
}
}

