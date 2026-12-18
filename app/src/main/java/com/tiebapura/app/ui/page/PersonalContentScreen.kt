package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import com.tiebapura.app.ui.component.TpPullToRefreshBox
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.model.PersonalThreadItem
import com.tiebapura.app.data.model.formatPersonalTime
import com.tiebapura.app.data.repository.HistoryStore
import com.tiebapura.app.data.repository.PersonalCache
import com.tiebapura.app.data.repository.PersonalContentRepository
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.TpTopBar
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.rememberFormFactor
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val PERSONAL_PAGE_SIZE = 20

private fun parseTimeKey(s: String): Long {
    val t = s.trim()
    t.toLongOrNull()?.let { return it }
    // 兼容 "09-21 19:34" / "09-21" 这类展示串：解析失败按 0（与上游 Date.parse 不识别相对时间同效）
    return 0L
}

private fun sortPersonalByCreateTime(list: List<PersonalThreadItem>): List<PersonalThreadItem> =
    list.sortedWith(compareByDescending<PersonalThreadItem> { parseTimeKey(it.createTime) })

/** 按 tid 去重后**原序追加**（已有项保持引用顺序，新项落末尾，不重排） */
private fun appendUniquePersonal(
    existing: List<PersonalThreadItem>,
    incoming: List<PersonalThreadItem>,
): List<PersonalThreadItem> {
    val out = ArrayList<PersonalThreadItem>(existing.size + incoming.size)
    val seen = HashSet<String>()
    for (item in existing) {
        val key = item.tid.trim()
        if (key.isNotEmpty() && seen.add(key)) out.add(item)
    }
    for (item in incoming) {
        val key = item.tid.trim()
        if (key.isEmpty() || !seen.add(key)) continue
        out.add(item)
    }
    return out
}

/**
 * 个人内容页（对齐鸿蒙 `PersonalContent.ets`，M5 B2；单列表页，路由参数 `mode`）：
 * - `posts` 我的帖子：pb `c/u/feed/userpost?cmd=303002`（20/页；上游只取首页，Android 补了下一页追加）；
 * - `likes` 我的点赞：JSON `c/u/feed/userAgree`（本地缓存 `tieba_personal_liked_{uid}` 秒开 + 云端合并；
 *   云端失败但本地有则保留并 toast；翻页/合并**不做排序**，保持服务端顺序）；
 * - `history` 浏览历史：`HistoryStore.load` 按浏览时间倒序（免登录入口，未登录为空）；回页自动重读（订阅 revision）。
 *
 * 卡片 `PersonalContentCard`：标题 16/窄 15 Medium 2 行、摘要 13 `暂无摘要` 2 行/窄 1 行、
 * 底行 吧名 11 brand + `N 回复` + 时间 11；圆角 26/窄 22；点击预取详情 + 进详情页。
 * 列数 `listColumns()` 瀑布流；下拉刷新保留旧列表、失败 toast。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalContentScreen(
    mode: String,
    onBack: () -> Unit,
    onOpenThread: (ThreadOpenTarget) -> Unit,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { PersonalContentRepository() }
    val form = rememberFormFactor()
    val columns = remember(form) { form.listColumns(SettingsStore.columnModeOverride()) }
    val narrowCard = form.isWideBarDevice && columns > 1

    val isLikes = mode == "likes"
    val isHistory = mode == "history"
    val isPosts = !isLikes && !isHistory
    val title = when {
        isLikes -> "我的点赞"
        isHistory -> "浏览历史"
        else -> "我的帖子"
    }
    val emptyMessage = when {
        isLikes -> "暂时没有点赞记录"
        isHistory -> "暂时没有浏览历史"
        else -> "暂时没有发布过主题帖"
    }

    var items by remember { mutableStateOf<List<PersonalThreadItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(1) }
    var likesPage by remember { mutableIntStateOf(0) }
    // 请求代际（普通数组 holder，非 state）：首屏/重载自增作废旧「加载更多」结果
    val loadToken = remember { intArrayOf(0) }
    val gridState = rememberLazyStaggeredGridState()

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    suspend fun loadItems(silent: Boolean) {
        val myToken = ++loadToken[0]
        if (!silent) {
            loading = true
            error = null
        }
        val uid = AuthManager.userId.trim()
        try {
            if (isHistory) {
                items = HistoryStore.load(uid)
                hasMore = false
            } else if (isPosts) {
                if (uid.isEmpty()) throw IllegalStateException("缺少用户 ID，无法加载个人内容")
                val list = repo.fetchUserPosts(uid, 1)
                if (myToken != loadToken[0]) return
                items = sortPersonalByCreateTime(appendUniquePersonal(emptyList(), list))
                hasMore = list.size >= PERSONAL_PAGE_SIZE
                page = 1
            } else {
                if (!AuthManager.isLoggedIn) throw IllegalStateException("请先登录后再查看点赞")
                val cached = PersonalCache.loadLiked(uid)
                items = sortPersonalByCreateTime(cached)
                hasMore = false
                try {
                    val r = repo.fetchUserAgreeThreads(1, PERSONAL_PAGE_SIZE)
                    if (myToken != loadToken[0]) return
                    likesPage = 1
                    items = appendUniquePersonal(cached, r.list)
                    hasMore = r.hasMore
                    PersonalCache.saveLiked(uid, items)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (items.isEmpty()) throw e
                    toast("云端点赞加载失败：${e.message ?: e.toString()}")
                }
            }
            loading = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loading = false
            val msg = e.message?.trim().orEmpty().ifEmpty { "${title}加载失败，请稍后重试" }
            if (silent && items.isNotEmpty()) {
                toast("刷新失败：$msg")
            } else {
                items = emptyList()
                error = msg
            }
        }
    }

    suspend fun loadMore() {
        if (loading || loadingMore || !hasMore) return
        if (!isLikes && !isPosts) return
        loadingMore = true
        val myToken = loadToken[0]
        try {
            if (isLikes) {
                val next = likesPage + 1
                val r = repo.fetchUserAgreeThreads(next, PERSONAL_PAGE_SIZE)
                if (myToken != loadToken[0]) return
                likesPage = next
                items = appendUniquePersonal(items, r.list)
                PersonalCache.saveLiked(AuthManager.userId.trim(), items)
                hasMore = r.hasMore
            } else {
                val next = page + 1
                val list = repo.fetchUserPosts(AuthManager.userId.trim(), next)
                if (myToken != loadToken[0]) return
                page = next
                items = appendUniquePersonal(items, list)
                hasMore = list.size >= PERSONAL_PAGE_SIZE
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast(if (isLikes) "更多点赞加载失败，请稍后重试" else "加载更多失败，请稍后重试")
        } finally {
            loadingMore = false
        }
    }

    // 首屏加载
    LaunchedEffect(mode) { loadItems(silent = false) }

    // 浏览历史实时更新：从历史点开帖子（详情记录 → HistoryStore.revision++）后返回本页自动重读
    val histRev = HistoryStore.revision
    var histSeen by remember { mutableStateOf(histRev) }
    LaunchedEffect(histRev) {
        if (histRev != histSeen) {
            histSeen = histRev
            if (isHistory) loadItems(silent = true)
        }
    }

    // 触底加载更多（距末尾 4 项内触发，防抖由 loadingMore 承担）
    LaunchedEffect(gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to items.size
        }.distinctUntilChanged().collect { (last, size) ->
            if (last >= 0 && size > 0 && last >= size - 4 && hasMore && !loadingMore && !loading) {
                scope.launch { loadMore() }
            }
        }
    }

    val progress by rememberMaterialProgress(gridState)

    PageShell(
        progress = progress,
        background = colors.bg,
        bottomBarHeight = 0.dp,
        bottomBarGap = 0.dp,
        topBar = { p, bd, materialHeight ->
            TpTopBar(
                progress = p,
                backdrop = bd,
                materialHeight = materialHeight,
                title = title,
                leadingIcon = TpIcons.Back,
                onLeading = onBack,
            )
        },
    ) { padding ->
        // 沉浸式：正文层铺满全屏（不按顶栏留白），让列表内容能滚到顶栏材质带之下被模糊渐隐
        // （与首页/吧主页同款）；首项起点由网格 contentPadding 承担
        val contentTop = padding.calculateTopPadding()
        Box(Modifier.fillMaxSize()) {
            when {
                loading && items.isEmpty() -> PersonalStateView(
                    modifier = Modifier.fillMaxSize().padding(top = contentTop),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = colors.brand, strokeWidth = 3.dp)
                    Spacer(Modifier.height(Spacing.md))
                    Text("正在加载$title...", fontSize = fs(13), color = colors.textSecondary)
                }
                error != null && items.isEmpty() -> PersonalStateView(
                    modifier = Modifier.fillMaxSize().padding(top = contentTop),
                ) {
                    Text(error!!, fontSize = fs(14), color = colors.textSecondary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(Spacing.md))
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .background(colors.brand, RoundedCornerShape(19.dp))
                            .tpClickable(RoundedCornerShape(19.dp)) { scope.launch { loadItems(silent = false) } }
                            .padding(horizontal = Spacing.lg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("重试", fontSize = fs(14), color = Color.White, fontWeight = FontWeight.Medium)
                    }
                }
                items.isEmpty() -> PersonalStateView(
                    modifier = Modifier.fillMaxSize().padding(top = contentTop),
                ) {
                    Text(emptyMessage, fontSize = fs(14), color = colors.textTertiary)
                }
                else -> TpPullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = {
                        scope.launch {
                            refreshing = true
                            try {
                                loadItems(silent = true)
                            } finally {
                                refreshing = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    indicatorTopPadding = contentTop + Spacing.xs,
                ) {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(columns),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            top = contentTop + Spacing.sm,
                            bottom = padding.calculateBottomPadding() + Spacing.xl,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        verticalItemSpacing = Spacing.md,
                    ) {
                        items(items, key = { it.tid }) { item ->
                            PersonalContentCard(
                                item = item,
                                isHistory = isHistory,
                                narrow = narrowCard,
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
            }
        }
    }
}

@Composable
private fun PersonalStateView(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

/** 个人内容卡片（「我的帖子 / 我的点赞 / 浏览历史」共用；几何对齐鸿蒙 ContentCard） */
@Composable
internal fun PersonalContentCard(
    item: PersonalThreadItem,
    isHistory: Boolean,
    narrow: Boolean,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    val cardRadius = if (narrow) 22.dp else Radius.card
    val rawTime = item.createTime
    val timeText = when {
        isHistory && item.visitTime > 0 -> formatPersonalTime(item.visitTime).ifEmpty { rawTime }
        // 「我的帖子」pb 返回的是秒级时间戳：转成可读文案（当年 MM-DD HH:mm / 跨年 YYYY-MM-DD）
        rawTime.isNotEmpty() && rawTime.all { it.isDigit() } ->
            formatPersonalTime(rawTime.toLongOrNull() ?: 0L).ifEmpty { rawTime }
        else -> rawTime
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(cardRadius))
            .tpClickable(RoundedCornerShape(cardRadius)) { onClick() }
            .padding(if (narrow) Spacing.md else Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            item.title.ifEmpty { "未命名帖子" },
            fontSize = fs(if (narrow) 15 else 16),
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            item.abstract.ifEmpty { "暂无摘要" },
            fontSize = fs(13),
            color = colors.textSecondary,
            maxLines = if (narrow) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.forumName,
                fontSize = fs(11),
                color = colors.brand,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("${item.replyNum} 回复", fontSize = fs(11), color = colors.textTertiary)
            if (timeText.isNotEmpty()) {
                Text(
                    timeText,
                    fontSize = fs(11),
                    color = colors.textTertiary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}
