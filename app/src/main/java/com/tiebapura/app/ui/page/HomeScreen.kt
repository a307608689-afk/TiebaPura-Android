@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.tiebapura.app.ui.page

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.tiebapura.app.ui.component.TpPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.repository.FollowFeedStore
import com.tiebapura.app.data.repository.FollowForum
import com.tiebapura.app.data.repository.FollowForumRepository
import com.tiebapura.app.data.repository.FollowingFeedRepository
import com.tiebapura.app.data.repository.HomeCache
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.repository.HomeRepository
import com.tiebapura.app.data.repository.PostActionRepository
import com.tiebapura.app.ui.component.FeedImagePreviewController
import com.tiebapura.app.ui.component.DetailStatusBar
import com.tiebapura.app.ui.component.MorphHost
import com.tiebapura.app.ui.component.PreviewSession
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.data.repository.HomeThread
import com.tiebapura.app.data.repository.ProfileRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.ThreadCard
import com.tiebapura.app.ui.component.cardDisplayImageUrl
import com.tiebapura.app.ui.component.TpBottomBar
import com.tiebapura.app.ui.theme.Breakpoint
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** 下拉刷新推荐阶段总预算（原主接口 7s 超时后才走降级，刷新实测 ~8s；现最多等 4s） */
private const val REFRESH_RECOMMEND_BUDGET_MS = 4_000L
/** 刷新时关注吧补量从刷新开始就并行发起，推荐返回后最多再等它 1.5s */
private const val REFRESH_TOPUP_WAIT_MS = 1_500L

/** 首页推荐流水位预取的观测键（data class 保证 distinctUntilChanged 有效） */
private data class RecPrefetchKey(
    val last: Int,
    val size: Int,
    val hasMore: Boolean,
    val loading: Boolean,
    val prefetching: Boolean,
)

/** 单个 feed 的独立状态（推荐 / 关注各一份，切换不销毁、不重拉） */
private class FeedUi {
    var items by mutableStateOf<List<HomeThread>>(emptyList())
    var page by mutableStateOf(1)
    var hasMore by mutableStateOf(true)
    var loading by mutableStateOf(false)
    var refreshing by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var loadedOnce by mutableStateOf(false)

    /**
     * 连续空轮计数（对齐鸿蒙 `HomeTab.homeStalledPages`）。
     *
     * 真正的「到底」不看服务端 hasMore，而是：**有新增就清零、无新增就 +1，累计 3 次才停**。
     * 早先我写成「一次零新增就 hasMore=false」，服务端缩量时立刻把列表锁死 —— 这就是它反复坏的原因。
     */
    var stalledPages by mutableStateOf(0)
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onTab: (Int) -> Unit,
    /** 是否当前选中的底部 Tab（首页常驻后用于在切走时复位沉浸态，不在组合树里卸载） */
    isActive: Boolean = true,
    onOpenThread: (ThreadOpenTarget) -> Unit,
    /** 首页搜索圆钮入口：全站搜索页（M5 B5） */
    onOpenSearch: () -> Unit = {},
    /** 把本页采样层回传给 RootTabs（固定底栏要采同一份，避免自引用递归） */
    onBackdropCreated: ((com.kyant.backdrop.Backdrop) -> Unit)? = null,
    /** 沉浸式阅读补全：通知 RootTabs 隐藏/恢复全局底栏 */
    onImmersiveHiddenChanged: (Boolean) -> Unit = {},
    /** 底栏重复点「首页」广播（对齐鸿蒙 homeRetapRequest）：回顶 + 刷新当前 feed */
    retapTick: Int = 0,
) {
    val colors = TpTheme.colors
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val homeRepo = remember { HomeRepository() }
    val profileRepo = remember { ProfileRepository() }
    val followRepo = remember { FollowForumRepository() }
    val followingRepo = remember { FollowingFeedRepository() }
    val appContext = LocalContext.current
    // 关注吧池化引擎（**只服务于推荐流的「仅推送关注吧」模式**，不是关注 tab）
    val followStore = remember { FollowFeedStore().also { it.init(appContext) } }
    // 全局存储/设置初始化已在 TiebaApp.onCreate 收口（M5 B0）

    // 状态从进程内会话恢复：切 Tab 回来**不重拉**，且回到原滚动位置（对齐鸿蒙 HomeTab）
    val recUi = remember {
        FeedUi().apply {
            if (HomeSession.recItems.isNotEmpty()) {
                items = HomeSession.recItems
                page = HomeSession.recPage
                hasMore = HomeSession.recHasMore
                loadedOnce = true
            }
        }
    }
    val folUi = remember {
        FeedUi().apply {
            if (HomeSession.folItems.isNotEmpty()) {
                items = HomeSession.folItems
                loadedOnce = HomeSession.folLoaded
            }
        }
    }
    val shown = HomeSession.shown

    var feed by remember { mutableStateOf(0) } // 0 推荐 / 1 关注
    /** 后台静默预取标记：不驱动 footer 的「加载中」，用户无感 */
    var prefetching by remember { mutableStateOf(false) }
    /** 在途请求期间用户下拉刷新：排队到当前请求收尾后立刻执行，不能被静默预取吞掉 */
    var pendingRefresh by remember { mutableStateOf(false) }
    /**
     * 关注吧补量的**轮换起点**：每次刷新/加载从不同的吧开始。
     * 否则每次都取前 12 个吧的第 1 页 → 刷新后内容完全相同 → 被 `shown` 去重掉。
     */
    var followRotate by remember { mutableStateOf(0) }
    // 注意：不用 rememberLazyStaggeredGridState（内部 rememberSaveable 的 Saver）：
    // 进程被回收后冷启动时 SavedState 会恢复上一会话的深层索引，但 HomeSession 已清空、
    // 列表从缓存首页重新装填 → 两者不一致会让首页一打开就停在下面。
    // 进程内切 Tab 的位置恢复统一交给 HomeSession（onDispose 写入 / 重进时读初始值）。
    val recGrid = remember {
        LazyStaggeredGridState(HomeSession.recIndex, HomeSession.recOffset)
    }
    // 关注动态是「看最新」：每次进入必须从顶部开始。
    // 注意：不能只靠 scrollToItem(0) —— 首次进入时列表还没数据，跳转到 0 无效，
    // 随后数据到达仍会用 state 里残留的旧位置。这里用 **token 重建 state**，位置必为 0。
    var folGridToken by remember { mutableIntStateOf(0) }
    val folGrid = remember(folGridToken) {
        androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState()
    }
    val scope = rememberCoroutineScope()

    // 离开组合时把内容与位置回写会话（切 Tab、进详情都靠它「回来还在原处」）
    // 账号归属守卫：换号时 AccountSwitcher 已先清空 HomeSession，旧实例 dispose 时不得把旧号内容写回
    val homeSessionOwner = remember { AuthManager.userId.ifEmpty { "guest" } }
    DisposableEffect(Unit) {
        onDispose {
            if (AuthManager.userId.ifEmpty { "guest" } == homeSessionOwner) {
                HomeSession.recItems = recUi.items
                HomeSession.recPage = recUi.page
                HomeSession.recHasMore = recUi.hasMore
                HomeSession.recIndex = recGrid.firstVisibleItemIndex
                HomeSession.recOffset = recGrid.firstVisibleItemScrollOffset
                HomeSession.folItems = folUi.items
                HomeSession.folLoaded = folUi.loadedOnce
                // 不保存关注流滚动位置：下次进入从顶部开始（见上面的说明）
            }
            onImmersiveHiddenChanged(false)
        }
    }

    var follows by remember { mutableStateOf<List<FollowForum>>(emptyList()) }
    val recProgress by rememberMaterialProgress(recGrid)
    val folProgress by rememberMaterialProgress(folGrid)
    val progress = if (feed == 0) recProgress else folProgress
    val immersiveUi = rememberImmersiveRead(
        enabled = SettingsStore.immersiveReadExtra(),
        locked = false,
        resetKey = if (isActive) feed else -1,
        atTop = {
            val st = if (feed == 0) recGrid else folGrid
            val first = st.layoutInfo.visibleItemsInfo.firstOrNull()
            first == null || (first.index == 0 && first.offset.y > 0)
        },
        onHiddenChanged = onImmersiveHiddenChanged,
    )

    fun setRecItems(newItems: List<HomeThread>, source: String, added: List<HomeThread> = emptyList()) {
        recUi.items = newItems
    }

    /**
     * 等待滚动/惯性停稳（若本来静止立即返回 0；滚过一段时间则额外等 60ms 静默窗，
     * 避免落在两次连续手势之间的间隙里改列表）。返回实际等待毫秒数。
     */
    suspend fun awaitScrollIdle(maxMs: Long = 8_000L): Long {
        var waited = 0L
        if (!recGrid.isScrollInProgress) return 0L
        while (recGrid.isScrollInProgress && waited < maxMs) {
            delay(30)
            waited += 30
        }
        if (waited < maxMs) {
            delay(60)
            waited += 60
            while (recGrid.isScrollInProgress && waited < maxMs) {
                delay(30)
                waited += 30
            }
        }
        return waited
    }

    /** 滚动中先挂起、停稳后追加（避免 LazyStaggeredGrid 在 fling 中扩容导致视口锚点跳动） */
    suspend fun appendWhenIdle(added: List<HomeThread>, source: String) {
        if (added.isEmpty()) return
        awaitScrollIdle()
        setRecItems(recUi.items + added, source, added)
    }

    // ---------------------------------------------------------------- 昵称校准
    suspend fun enrich(list: List<HomeThread>): List<HomeThread> = coroutineScope {
        list.map { t ->
            async {
                if (t.authorId.isNotEmpty() && isPlaceholderName(t.authorName)) {
                    val real = profileRepo.fetchName(t.authorId.toLongOrNull() ?: 0L)
                    if (!real.isNullOrEmpty()) t.copy(authorName = real) else t
                } else {
                    t
                }
            }
        }.awaitAll()
    }

    fun enrichInBackground(target: List<HomeThread>, apply: suspend (Map<Long, HomeThread>) -> Unit) {
        if (target.isEmpty()) return
        scope.launch {
            // 等翻页/预取/滚动都停下来再校准：占位昵称是「锦上添花」。
            // 原实现固定 delay(600) 经常正好撞上翻页请求，抢走 maxRequestsPerHost 的槽，
            // 表现为「翻页忽快忽慢」。最多等 6s，避免用户一直滑时永远不校准。
            var waited = 0L
            while ((recUi.loading || prefetching || recGrid.isScrollInProgress) && waited < 6000L) {
                delay(120)
                waited += 120
            }
            apply(enrich(target).associateBy { it.tid })
        }
    }

    /**
     * 把昵称校准结果写回列表：**只在字段真有变化时写一次**（无变化不写，避免无意义整表重组）；
     * 刷新场景顺带覆盖首屏缓存（放 IO，不占主线程）。
     */
    suspend fun applyEnrichment(byTid: Map<Long, HomeThread>, saveCache: Boolean) {
        if (byTid.isEmpty()) return
        // 先在停稳前等待，**等完再读当前列表构建 updated**：若先构建再 await，
        // 等待期间其它追加会把列表变长，回写时会用旧快照把新追加的帖子整段吞掉。
        awaitScrollIdle()
        var changed = false
        val updated = ArrayList<HomeThread>(recUi.items.size)
        for (t in recUi.items) {
            val n = byTid[t.tid]
            if (n != null && n != t) {
                updated.add(n)
                changed = true
            } else {
                updated.add(t)
            }
        }
        if (!changed) return
        setRecItems(updated, "enrich")
        if (saveCache) withContext(Dispatchers.IO) { HomeCache.save(updated) }
    }

    /** 关注吧列表（局部函数必须先声明后使用，故置于推荐/关注两段之前） */
    suspend fun ensureFollows(): List<FollowForum> {
        if (follows.isNotEmpty()) return follows
        follows = try {
            followRepo.fetchPage(1).list
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        return follows
    }

    /** 关注吧轮换补量（推荐流供给不足时使用；刷新/翻页共用一轮起点轮换） */
    suspend fun fetchFollowTopUp(): List<HomeThread> {
        val fs = ensureFollows()
        if (fs.isEmpty()) return emptyList()
        val rot = followRotate % fs.size
        val ordered = fs.drop(rot) + fs.take(rot)
        followRotate = (rot + 12) % fs.size
        return try {
            homeRepo.fetchFollowingFeed(
                forumNames = ordered.map { it.forumName },
                perForum = 8,
                maxForums = 12,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---------------------------------------------------------------- 推荐流
    /**
     * @param silent 后台预取：不置 [FeedUi.loading]（footer 不显示「加载中」），
     *               只置 [prefetching] 防重入。用于「水位预取」——在用户滑到之前把下一页备好。
     */
    fun loadRecommend(targetPage: Int, refresh: Boolean, silent: Boolean = false) {
        if (recUi.loading || prefetching) {
            if (!silent && refresh) {
                // 刷新优先：在途预取/翻页收尾后立刻执行刷新，不能被当作普通翻页吞掉
                pendingRefresh = true
            } else if (!silent && prefetching) {
                // 静默预取在途时用户已滑到底：把**在途请求升级为可见加载**（footer 显示加载中），
                // 不再重复发请求；结果由同一个协程统一收尾。
                recUi.loading = true
            } else {
                // 在途加载中：本次请求被丢弃
            }
            return
        }
        // 标志必须**在 launch 外同步置位**：放进协程里会让并发调用都通过上面的守卫，
        // 同一页被请求两次（实测 page=5 连发两遍，白烧一个 RTT + 抢图片并发槽）。
        if (silent) prefetching = true else recUi.loading = true
        recUi.error = null
        scope.launch {
            if (refresh) recUi.refreshing = true
            try {
                if (refresh || targetPage == 1) {
                    // 刷新/首屏：推荐与关注吧补量**并行**，推荐阶段限时 4s（原主接口 7s 超时才降级，体感 8s）。
                    val followDeferred = scope.async { fetchFollowTopUp() }
                    val result = try {
                        withTimeoutOrNull(REFRESH_RECOMMEND_BUDGET_MS) { homeRepo.fetchRecommend(1) }
                    } catch (e: CancellationException) {
                        followDeferred.cancel()
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    var baseList = result?.list.orEmpty()

                    // 推荐流供给不足 → 取并行发起的关注吧补量（最多再等 1.5s，它已先奔跑整个推荐预算）
                    if (baseList.size < 12) {
                        val extra = try {
                            withTimeoutOrNull(REFRESH_TOPUP_WAIT_MS) { followDeferred.await() } ?: emptyList()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            emptyList()
                        }
                        if (extra.isNotEmpty()) {
                            val existing = baseList.mapTo(HashSet()) { it.tid }
                            val add = extra.filter { existing.add(it.tid) }
                                .take(15 - baseList.size)
                            if (add.isNotEmpty()) {
                                baseList = baseList + add
                            }
                        }
                        if (followDeferred.isActive) followDeferred.cancel()
                    } else {
                        followDeferred.cancel()
                    }
                    // 补量后仍然空：说明未登录 / 无关注吧 / 推荐流完全空
                    if (baseList.isEmpty()) {
                        throw IllegalStateException("首页暂无内容，请稍后重试")
                    }

                    // 「只推送关注吧」开关（HOME_ONLY_FOLLOW）：开启后推荐流只保留关注吧的帖子，
                    // 不足一屏时用关注吧池化引擎补货（这才是 FollowFeedStore 的正确归属）
                    if (SettingsStore.onlyFollowForums()) {
                        val fs = ensureFollows()
                        if (fs.isNotEmpty()) {
                            val ids = fs.map { it.forumId }.filter { it.isNotEmpty() }.toSet()
                            val names = fs.map { it.forumName }.filter { it.isNotEmpty() }.toSet()
                            val hit = baseList.filter {
                                (it.forumId.isNotEmpty() && it.forumId in ids) ||
                                    (it.forumId.isEmpty() && it.forumName in names)
                            }
                            baseList = if (hit.size >= 12) {
                                hit
                            } else {
                                followStore.setBars(fs.map { it.forumName })
                                followStore.refill(FollowFeedStore.POOL_HIGH) { bar, page, sort ->
                                    homeRepo.fetchForumFeedOnce(bar, page, sort, FollowFeedStore.BAR_RN)
                                }
                                (hit + followStore.take(20 - hit.size)).sortedByDescending { it.sortTs }
                            }
                        }
                    }

                    // 「热门去重」真正生效：刷新时排除本会话已展示过的帖子（鸿蒙 shownTids 口径）；
                    // 若过滤后太少（< 6 条）则保留原列表，避免刷新后空屏。
                    val seen = shown.snapshot()
                    val fresh = baseList.filter { !seen.contains(it.tid.toString()) }
                    val finalList = (if (fresh.size >= 6) fresh else baseList).distinctBy { it.tid }
                    // 拿到空列表时**保留旧内容**：直接替换会变成「暂时没有内容」
                    if (finalList.isNotEmpty()) {
                        setRecItems(finalList, "refresh_replace", finalList)
                        // 刷新后明确回到顶部，避免任何深层刷新时沿用旧索引落在新列表中段
                        try {
                            recGrid.scrollToItem(0)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        }
                        recUi.hasMore = true
                        recUi.stalledPages = 0 // 鸿蒙首屏/刷新同样清零
                        // fetchRecommend 内部可能并行补取到第 2/3 页，页码以它为准
                        recUi.page = result?.page ?: 1
                        recUi.loadedOnce = true
                        shown.remember(finalList)
                        withContext(Dispatchers.IO) { HomeCache.save(finalList) }
                    } else if (recUi.items.isEmpty()) {
                        recUi.error = "首页暂无内容，下拉重试"
                    } else {
                        recUi.error = "刷新失败，请稍后重试"
                    }
                    // 校准用**补量后的完整列表**（关注吧补进来的条目也一并校准）
                    enrichInBackground(baseList) { byTid ->
                        // 昵称校准后写回并**再覆盖一次缓存**，否则下次冷启动会显示校准前的占位名
                        applyEnrichment(byTid, saveCache = true)
                    }
                } else {
                    var p = targetPage
                    var fetched = 0
                    var appended = 0
                    val newItems = ArrayList<HomeThread>()
                    val existing = recUi.items.mapTo(HashSet()) { it.tid }
                    // 一次触底最多连取 3 页（鸿蒙同口径）
                    while (fetched < 3 && p <= 50) {
                        // 供给枯竭时 fetchRecommend 会抛错 —— 不能让它中断后面的关注吧补量
                        val result = runCatching { homeRepo.fetchRecommend(p) }.getOrNull() ?: break
                        val added = result.list.filter { existing.add(it.tid) }
                        if (added.isNotEmpty()) {
                            // **推荐结果到了就先上屏**（滚动中先挂起，停稳后追加，避免瀑布流锚点跳动）
                            appendWhenIdle(added, "page_append_recommend")
                            newItems.addAll(added)
                            appended += added.size
                        }
                        // fetchRecommend 内部可能已并行补取到更后面的页，页码以它为准，
                        // 否则下一次会重复取已经补过的页
                        recUi.page = result.page
                        fetched++
                        if (added.isNotEmpty() || !result.hasMore) break
                        p = result.page + 1
                    }
                    // 翻页供给不足（推荐流深页实测 0~8 条）→ **关注吧轮换补量**，
                    // 否则用户滑到底还是只有几条（「帖子才一点点」的另一半）。
                    // 补量在已有内容已上屏后再做，结果只往尾部追加一次。
                    if (appended < 8) {
                        val extra = fetchFollowTopUp()
                        // 以**当前列表**为准重新去重（推荐结果已先 append）
                        val existingNow = recUi.items.mapTo(HashSet()) { it.tid }
                        val add = extra.filter { existingNow.add(it.tid) }.take(12)
                        if (add.isNotEmpty()) {
                            appendWhenIdle(add, "page_append_topup")
                            newItems.addAll(add)
                            appended += add.size
                        }
                    }
                    // 结算严格照鸿蒙：有新增清零、无新增 +1，累计 3 次空轮才停止
                    // （不用服务端 hasMore —— 缩量时它恒为 false，会把列表一次锁死）
                    if (appended > 0) recUi.stalledPages = 0 else recUi.stalledPages += 1
                    recUi.hasMore = recUi.stalledPages < 3
                    if (newItems.isNotEmpty()) shown.remember(newItems)
                    enrichInBackground(newItems) { byTid ->
                        applyEnrichment(byTid, saveCache = false)
                    }
                }
            } catch (e: Exception) {
                if (!silent) {
                    recUi.error = e.message ?: e.toString()
                } else {
                    // 静默预取失败不弹错误，但按空轮计数并设上限，避免水位重评估无限重试
                    recUi.stalledPages += 1
                    recUi.hasMore = recUi.stalledPages < 3
                }
            } finally {
                if (silent) prefetching = false
                recUi.loading = false
                recUi.refreshing = false
                if (pendingRefresh) {
                    pendingRefresh = false
                    loadRecommend(1, refresh = true)
                }
            }
        }
    }

    // ---------------------------------------------------------------- 关注流（关注**用户**的帖子）
    fun loadFollowing(refresh: Boolean) {
        if (folUi.loading) return
        scope.launch {
            folUi.loading = true
            if (refresh) folUi.refreshing = true
            folUi.error = null
            try {
                // 关注动态 = 关注用户的发帖聚合：每人最新一页、到达即合并（流式）。
                // **刷新时不清空旧列表**：先让用户看到上次内容，新数据完整到达后再整体替换，避免闪白。
                val list = followingRepo.fetchFeed(
                    onBatch = { partial ->
                        if (folUi.items.isEmpty()) {
                            folUi.items = partial
                            folUi.loadedOnce = true
                        }
                    },
                )
                folUi.items = list
                folUi.loadedOnce = true
                // **数据整体替换后重建滚动状态**（这是唯一彻底的办法）：
                //
                // 首批（最快那个人的 54 条）上屏时 index=0；全量 680 条按时间序替换后，
                // 那 54 条被新到达的更新帖挤到 index 60。LazyStaggeredGrid 内部持有
                // 「旧第一个可见项」的锚点，会主动保持它不动 → 自动下滚到 60。
                // 试过 scrollToItem(0)：日志显示设成 0 后下一帧 measure 又被锚点拉回 60。
                // 重建 state 没有历史锚点，必然从顶部开始 —— 刷新本来也该回到顶部。
                folGridToken++
                // 每人只取最新一页，属"一次性给完"；后续滚动不追加（鸿蒙同语义）
                folUi.hasMore = false
                if (list.isEmpty()) folUi.error = "还没有关注的人，或对方近期没有发帖"
            } catch (e: Exception) {
                folUi.error = e.message ?: e.toString()
            } finally {
                folUi.loading = false
                folUi.refreshing = false
            }
        }
    }

    LaunchedEffect(Unit) {
        // 会话里已经有内容 → 直接复用，**不自动刷新**（对齐鸿蒙：点回首页不重拉推荐）
        if (HomeSession.hasRecommend()) return@LaunchedEffect
        // 冷启动**缓存直出、不自动刷新**（对齐鸿蒙 `loadHomeThreads(false, false)`）：
        // 过期缓存也先显示（AllowStale），不再后台拉网络替换；刷新只由用户下拉 / 换号触发。
        // 仅当缓存为空（首次安装 / 被清）才走网络兜底。
        // JSON 解析（最多 30 条）放 IO：留在主线程会和首帧渲染抢 CPU，白屏更久。
        val cached = withContext(Dispatchers.IO) { HomeCache.load(allowStale = true) }
        if (!cached.isNullOrEmpty()) {
            setRecItems(cached, "cold_cache", cached)
            // 冷启动兜底：无论恢复状态如何，首次缓存上屏后明确回到顶部
            try {
                recGrid.scrollToItem(0)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            recUi.loadedOnce = true
            recUi.page = 1
            recUi.hasMore = true
            shown.remember(cached)
            return@LaunchedEffect
        }
        loadRecommend(1, refresh = false)
    }

    // B10：首页流偏好（仅推荐关注的吧）在引导 / 设置变更 → 清会话并重载推荐流
    LaunchedEffect(HomeSession.prefRev) {
        if (HomeSession.prefRev > 0) {
            HomeSession.clear()
            loadRecommend(1, refresh = true)
        }
    }

    // 底栏重复点「首页」（对齐鸿蒙 Index.homeRetapRequest → HomeTab.onRetapTick）：
    // 按当前 feed 立即回顶并刷新第 1 页（与下拉刷新同一路径；在途时 load 自带防重入/排队）。
    var seenRetap by remember { mutableStateOf(retapTick) }
    LaunchedEffect(retapTick) {
        if (retapTick != seenRetap) {
            seenRetap = retapTick
            if (feed == 0) {
                scope.launch { runCatching { recGrid.animateScrollToItem(0) } }
                loadRecommend(1, refresh = true)
            } else {
                scope.launch { runCatching { folGrid.animateScrollToItem(0) } }
                loadFollowing(refresh = true)
            }
        }
    }

    // 切到关注页：**先滚回顶部**再刷新。
    // 关键：folGrid 是 HomeScreen 级的同一个 state 实例，切走再回来位置不会自动重置，
    // 只改初始值没用 —— 必须显式 scrollToItem(0)，否则每次进来都停在上次的位置（「在中间」）。
    LaunchedEffect(feed) {
        if (feed == 1) {
            folGridToken++          // 重建滚动状态 → 必然从顶部开始
            if (!folUi.loading) loadFollowing(refresh = true)
        }
    }

    // ---------------------------------------------------------------- 触底 / 水位预取

    // 推荐：触底加载（可见 loading）。若静默预取正在途，则把它**升级为可见加载**（不重复发请求）；
    // 加载结束（loading true→false）会重新评估，空轮最多 3 次后 hasMore=false，不会停在空白 footer。
    LaunchedEffect(recGrid) {
        snapshotFlow {
            val info = recGrid.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            Triple(last, recUi.items.size, recUi.loading)
        }
            .distinctUntilChanged()
            .collect { (last, size, loading) ->
                if (last < 0 || size <= 0 || recUi.items.isEmpty() || recUi.error != null) return@collect
                if (!recUi.hasMore || loading || last < size - 8) return@collect
                if (prefetching) {
                    // 静默预取在途：升级为可见加载（footer 显示「加载中…」，同一请求不重发）
                    recUi.loading = true
                } else {
                    loadRecommend(recUi.page + 1, refresh = false)
                }
            }
    }

    // 水位预取：列表余量不足（≤14 条，约 1.5 屏）就**静默**补下一页（触底区由上面的分支走可见加载）。
    //
    // 这是「滑不到数据边界」的核心：首屏落地后立刻预取第 2 页，
    // 用户滑到第二屏时数据已经在列表里，触底加载几乎永远轮不到。
    // 观测键包含 loading/prefetching：预取结束（含失败计数）后会重新评估，
    // 不会出现「状态没变、再也没人触发」的卡死窗口。
    LaunchedEffect(recGrid) {
        snapshotFlow {
            val info = recGrid.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            RecPrefetchKey(last, recUi.items.size, recUi.hasMore, recUi.loading, prefetching)
        }
            .distinctUntilChanged()
            .collect { s ->
                if (s.last < 0 || s.size <= 0 || !s.hasMore || s.loading || s.prefetching) return@collect
                if (recUi.error != null) return@collect
                // 触底区交给触底分支（可见加载）；这里只补提前量
                if (s.last >= s.size - 8) return@collect
                // 余量 ≤14（约 1.5 屏）：太激进（20）会连拉 2~3 页，
                // 实测服务端会因此缩量（每页只回 1~4 条），反而更慢。
                if (s.size - s.last <= 14) {
                    loadRecommend(recUi.page + 1, refresh = false, silent = true)
                }
            }
    }

    // 关注：触底继续从池里取（不足会自动 refill）
    LaunchedEffect(folGrid, feed) {
        snapshotFlow {
            val info = folGrid.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (last, total) ->
                if (feed == 1 && last >= 0 && total > 0 && last >= total - 4 &&
                    folUi.hasMore && !folUi.loading && folUi.items.isNotEmpty()
                ) {
                    loadFollowing(refresh = false)
                }
            }
    }

    // ---------------------------------------------------------------- 列数 / 卡宽（图片档位真源）
    // 提前到这里：预取的 widthPx 与卡片显示的 targetWidth 必须**同源**，
    // 否则预热的是 960 档、显示时又要下 360 档（白下一遍）。
    val form = rememberFormFactor()
    val screenWidthDp = form.windowWidthDp
    val columns = remember(form) { form.listColumns(SettingsStore.columnModeOverride()) }
    // 卡宽 = (屏宽 - 左右 16×2 - 列间距 12×(列数-1)) / 列数
    val cardWidthDp = ((screenWidthDp - 32 - (columns - 1) * 12) / columns).coerceAtLeast(80)

    // 推荐：停稳后预取下一页数据 + 下一屏图片
    val gridWidthPx = with(LocalDensity.current) {
        (((cardWidthDp - 32 - 12) / 3).coerceAtLeast(16)).dp.roundToPx()
    }
    val singleWidthPx = with(LocalDensity.current) { cardWidthDp.dp.roundToPx() }
    val avatarWidthPx = with(LocalDensity.current) { 36.dp.roundToPx() }
    LaunchedEffect(recGrid) {
        snapshotFlow { recGrid.isScrollInProgress }
            .collect { scrolling ->
                if (scrolling) {
                    // 滚动开始：丢弃尚未开始的排队预取，把图片并发槽/带宽让给可见图
                    ImageCache.cancelPendingPrefetch()
                    return@collect
                }
                delay(300)
                val info = recGrid.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@collect
                // 停歇预取：剩 10 条就发（恢复原阈值；我之前收紧到 4 条并加节流，是改坏加载更多的原因之一）
                if (recUi.hasMore && !recUi.loading && recUi.items.isNotEmpty() &&
                    last >= recUi.items.size - 10
                ) {
                    loadRecommend(recUi.page + 1, refresh = false)
                }
                val end = minOf(last + 9, recUi.items.size - 1)
                for (i in (last + 1)..end) {
                    val t = recUi.items.getOrNull(i) ?: continue
                    val count = minOf(if (i <= last + 3) 3 else 1, t.images.size)
                    for (idx in 0 until count) {
                        // 与 ThreadCard 显示**同源**（单图=大图 / 多图=缩略档优先），否则缓存 key 对不上会白下一份
                        val url = cardDisplayImageUrl(t, idx)
                        if (url.isEmpty()) continue
                        val widthPx = if (t.images.size == 1) singleWidthPx else gridWidthPx
                        ImageCache.prefetch(url, targetWidthPx = widthPx)
                    }
                    if (t.authorAvatar.isNotEmpty()) {
                        ImageCache.prefetch(t.authorAvatar, targetWidthPx = avatarWidthPx, allowPlaceholder = true)
                    }
                }
            }
    }

    // 首屏/换表后**按顺序**预取当前可见区：让第一列先出图，而不是一屏 36 张一起抢带宽。
    // 关键修复：key 用首个 tid（追加下一页不触发），遍历范围只限当前可见窗口 first..last，
    // 不再每次 items.size 变化就从第 0 条重扫全表（旧实现会在深页反复重下已滚过的旧图，
    // 占满 8 个预取槽与图片并发、挤掉当前屏 LRU，导致宫格图很久才出）。
    LaunchedEffect(recUi.items.firstOrNull()?.tid) {
        val items = recUi.items
        if (items.isEmpty()) return@LaunchedEffect
        var info = recGrid.layoutInfo
        var tries = 0
        while (info.visibleItemsInfo.isEmpty() && tries < 5) {
            delay(32)
            info = recGrid.layoutInfo
            tries++
        }
        val vis = info.visibleItemsInfo
        if (vis.isEmpty()) return@LaunchedEffect
        val firstIdx = vis.minOf { it.index }
        val lastIdx = vis.maxOf { it.index }
        val end = minOf(lastIdx, items.size - 1)
        for (i in firstIdx..end) {
            val t = items.getOrNull(i) ?: continue
            val count = minOf(if (t.images.size == 1) 1 else 3, t.images.size)
            for (idx in 0 until count) {
                val url = cardDisplayImageUrl(t, idx)
                if (url.isEmpty()) continue
                ImageCache.prefetch(
                    url,
                    targetWidthPx = if (t.images.size == 1) singleWidthPx else gridWidthPx,
                )
            }
            if (t.authorAvatar.isNotEmpty()) {
                ImageCache.prefetch(t.authorAvatar, targetWidthPx = avatarWidthPx, allowPlaceholder = true)
            }
            if (i - firstIdx >= 3) delay(40) // 前 3 张立刻发，其余轻微错峰
        }
    }

    // ---------------------------------------------------------------- 布局 / 对向平移
    val density = LocalDensity.current
    // 状态栏让位冻结：图片预览会隐藏状态栏，页面不跟随 inset 变化位移（锚点坐标保持稳定）
    val liveStatusTopPx = WindowInsets.statusBars.getTop(density)
    val stableStatusTopPx = WindowInsets.statusBarsIgnoringVisibility.getTop(density)
    LaunchedEffect(stableStatusTopPx) {
        DetailStatusBar.recordStable(stableStatusTopPx, with(density) { 1.dp.roundToPx() })
    }
    val frozenStatusTopPx = DetailStatusBar.frozenTopPx
    val statusTop = with(density) { (frozenStatusTopPx ?: liveStatusTopPx).toDp() }
    val widthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val targetOffset = if (feed == 0) 0f else -widthPx
    val offset by animateFloatAsState(
        targetValue = targetOffset,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "homeFeedSlide",
    )

    PageShell(
        progress = progress,
        background = colors.bg,
        onBackdropCreated = onBackdropCreated,
        frozenStatusTop = statusTop,
        topBarContentHeight = 48.dp,
        topBarGap = 4.dp,
        topBar = { p, bd, materialHeight ->
            val sinkPx = with(LocalDensity.current) { materialHeight.toPx() }
            ProgressiveTopBarMaterial(
                progress = p,
                backdrop = bd,
                height = materialHeight,
                modifier = Modifier.immersiveChromeSink(immersiveUi.sink, sinkPx),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(top = statusTop)
                        .immersiveBlockWhenHidden(immersiveUi.hidden),
                ) {
                    // 鸿蒙首页顶栏**没有标题**：只有「推荐 / 关注」胶囊 + 右侧搜索钮
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FeedTab("推荐", feed == 0) { feed = 0 }
                        FeedTab("关注", feed == 1) { feed = 1 }
                        Spacer(Modifier.weight(1f))
                        SolidSurface(
                            Modifier.size(40.dp).tpClickable(CircleShape) { onOpenSearch() },
                            shape = CircleShape,
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    TpIcons.Search,
                                    "搜索",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        // 底栏由 RootTabs 统一渲染（固定不随 Tab 平移），页面只负责内容
    ) { padding ->
        // 双 feed 常驻：两页并排，一起左移 → 视觉上是「对向平移」
        Box(Modifier.fillMaxSize().immersiveScrollConnection(immersiveUi)) {
            FeedPage(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(offset.roundToInt(), 0) },
                ui = recUi,
                // 读取放在 FooterState 内部（lambda），避免 prefetching 变化驱动整个 feed 重组
                loadingState = { recUi.loading || prefetching },
                gridState = recGrid,
                columns = columns,
                cardWidthDp = cardWidthDp,
                padding = padding,
                morphScope = "home_rec",
                onRefresh = {
                    loadRecommend(1, refresh = true)
                },
                onRetry = { loadRecommend(1, refresh = true) },
                onOpenThread = onOpenThread,
            )
            if (folUi.loadedOnce || feed == 1) {
                FeedPage(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset((offset + widthPx).roundToInt(), 0) },
                    ui = folUi,
                    loadingState = { folUi.loading },
                    gridState = folGrid,
                    columns = columns,
                    cardWidthDp = cardWidthDp,
                    padding = padding,
                    morphScope = "home_fol",
                    onRefresh = { loadFollowing(refresh = true) },
                    onRetry = { loadFollowing(refresh = true) },
                    onOpenThread = onOpenThread,
                    emptyHint = "还没有关注的吧，或关注吧暂无新帖",
                )
            }
        }
    }
}

/**
 * 顶部分类胶囊（推荐 / 关注）。
 *
 * 未选中**复用 `SolidSurface`**（= 搜索钮 / 顶栏圆钮同款：半透明白 + 1dp 描边），
 * 不再用 `bgSurface`（那是「卡片内的次级面」，比页面背景还亮，在灰底上等于消失）。
 * 选中态是 `brand` 实心 + 白字，形成「浮起面 vs 强调态」而不是「白 vs 白」。
 */
/**
 * 顶部分类胶囊（推荐 / 关注；精选分类页复用）。
 *
 * **两态外框完全一致**（同高 34 / 同宽 / 同圆角 17 / 同左右内距 16）：
 * 宽度统一按**非选中（Medium）**字重量宽，选中态的 Bold 文本只在同一宽度内居中绘制，
 * 避免「选中态更宽」的视觉跳动；底色与文字色区分选中与否。
 */
@Composable
internal fun FeedTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = TpTheme.colors
    val shape = RoundedCornerShape(17.dp)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = TextStyle(fontSize = fs(14), fontWeight = FontWeight.Medium)
    val textWidth = remember(label, density, baseStyle) {
        with(density) {
            measurer.measure(AnnotatedString(label), baseStyle).size.width.toDp()
        }
    }
    val capsuleWidth = textWidth + 32.dp

    if (selected) {
        Box(
            modifier = Modifier
                .width(capsuleWidth)
                .height(34.dp)
                .background(colors.brand, shape)
                .tpClickable(shape) { onClick() }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                fontSize = fs(14),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
            )
        }
    } else {
        SolidSurface(
            modifier = Modifier
                .width(capsuleWidth)
                .height(34.dp)
                .tpClickable(shape) { onClick() },
            shape = shape,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = fs(14),
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedPage(
    modifier: Modifier,
    ui: FeedUi,
    /** footer「加载中」状态（在 FooterState 内部读取，状态订阅只落在底部 item） */
    loadingState: () -> Boolean,
    gridState: LazyStaggeredGridState,
    columns: Int,
    /** 卡片实际宽度（dp）：卡片按它决定图片下载档位（CDN 的 w 参数） */
    cardWidthDp: Int,
    padding: PaddingValues,
    /** morph 锚点作用域：推荐/关注双 feed 常驻同屏，需隔离同 tid 锚点 */
    morphScope: String,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOpenThread: (ThreadOpenTarget) -> Unit,
    emptyHint: String = "暂时没有内容",
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val actionRepo = remember { PostActionRepository() }
    var likeBusy by remember { mutableStateOf(false) }

    // 帖子点赞（对齐鸿蒙 HomeTab.handleLike）：乐观更新 ±1，失败回滚 + toast，防连点
    fun toggleLike(thread: HomeThread) {
        if (likeBusy) return
        if (!AuthManager.isLoggedIn) {
            Toast.makeText(context, "请先登录贴吧账号", Toast.LENGTH_SHORT).show()
            return
        }
        likeBusy = true
        val prev = thread.isLiked
        val next = !prev
        val delta = if (next) 1 else -1
        fun apply(like: Boolean, d: Int) {
            ui.items = ui.items.map {
                if (it.tid == thread.tid) {
                    it.copy(isLiked = like, likeCount = (it.likeCount + d).coerceAtLeast(0))
                } else it
            }
        }
        apply(next, delta)
        scope.launch {
            val res = runCatching { actionRepo.toggleAgree(thread.tid.toString(), "0", next, 3) }
            likeBusy = false
            if (res.isFailure) {
                apply(prev, -delta)
                Toast.makeText(context, res.exceptionOrNull()?.message ?: "操作失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    TpPullToRefreshBox(
        isRefreshing = ui.refreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        indicatorTopPadding = padding.calculateTopPadding() + Spacing.xs,
    ) {
        if (ui.items.isEmpty() && ui.loading) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding(), start = Spacing.lg, end = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                repeat(5) { SkeletonCard() }
            }
        } else {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.lg,
                    end = Spacing.lg,
                    top = padding.calculateTopPadding() + Spacing.xs,
                    bottom = padding.calculateBottomPadding(),
                ),
                verticalItemSpacing = Spacing.md,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                items(ui.items, key = { it.tid }) { thread ->
                    ThreadCard(
                        thread = thread,
                        cardWidthDp = cardWidthDp,
                        morphScope = morphScope,
                        scrollPaused = gridState.isScrollInProgress,
                        onClick = { onOpenThread(ThreadOpenTarget(thread.tid, thread.forumName, thread.forumId)) },
                        onPressPrefetch = {
                            ThreadDetailRepository.shared.prefetchThreadDetail(
                                thread.tid,
                                thread.forumId.toLongOrNull() ?: 0L,
                            )
                        },
                        onShare = { shareThread(context, thread) },
                        onComment = { onOpenThread(ThreadOpenTarget(thread.tid, thread.forumName, thread.forumId)) },
                        onLike = { toggleLike(thread) },
                        onImageTap = { idx ->
                            if (thread.images.isNotEmpty()) {
                                FeedImagePreviewController.open(
                                    PreviewSession(
                                        images = thread.images,
                                        origins = thread.imageOrigins,
                                        startIndex = idx.coerceIn(0, thread.images.lastIndex),
                                        host = MorphHost.FEED,
                                        ownerId = "$morphScope:${thread.tid}",
                                        thumbUrls = thread.imageThumbs,
                                    ),
                                )
                            }
                        },
                    )
                }
                item(key = "home_footer", span = StaggeredGridItemSpan.FullLine) {
                    FooterState(
                        loadingState = loadingState,
                        hasMore = ui.hasMore,
                        error = ui.error,
                        empty = ui.items.isEmpty(),
                        emptyHint = emptyHint,
                    )
                }
            }
        }
    }
}

/** 分享帖子：标题 + 帖子链接（走公共 ShareUtil，收藏/首页/吧主页共用） */
private fun shareThread(context: android.content.Context, thread: HomeThread) {
    com.tiebapura.app.ui.util.ShareUtil.shareThread(context, thread.tid, thread.title)
}

private fun isPlaceholderName(name: String): Boolean =
    name.startsWith("贴吧用户_") || name.startsWith("吧友") || name == "贴吧用户" || name.isEmpty()

// SkeletonCard（首拉骨架卡）已上移为 ThreadListScreen.kt 的 internal 共享实现（GoodCategoryScreen 复用）

@Composable
private fun FooterState(
    loadingState: () -> Boolean,
    hasMore: Boolean,
    error: String?,
    empty: Boolean,
    emptyHint: String,
) {
    val colors = TpTheme.colors
    // 在 footer 自己的组合作用域内读 loading（含静默预取）：变化只重组底部 item，
    // 不会驱动整个 feed/卡片重组。固定最小高度：空态/加载中/没有更多切换零高度跳动。
    val loading = loadingState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        when {
            error != null -> Text(
                "加载失败：$error（下拉重试）",
                fontSize = fs(13),
                color = colors.danger,
            )

            empty && !loading -> Text(emptyHint, fontSize = fs(13), color = colors.textTertiary)

            loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(Spacing.sm))
                Text("加载中…", fontSize = fs(12), color = colors.textTertiary)
            }

            !hasMore -> Text("— 没有更多了 —", fontSize = fs(12), color = colors.textTertiary)
            else -> Unit
        }
    }
}


