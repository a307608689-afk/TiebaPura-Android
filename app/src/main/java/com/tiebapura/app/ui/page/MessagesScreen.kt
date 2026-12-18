package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AccountSwitcher
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.model.formatPersonalTime
import com.tiebapura.app.data.repository.MessageRepository
import com.tiebapura.app.data.repository.NotifyMessage
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.TpAsyncImage
import com.tiebapura.app.ui.theme.BottomBarGap
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberFormFactor
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private fun notifyTimeText(raw: String): String {
    val t = raw.trim()
    if (t.isEmpty()) return ""
    if (t.all { it.isDigit() }) {
        val n = t.toLongOrNull() ?: 0L
        val formatted = formatPersonalTime(n)
        if (formatted.isNotEmpty()) return formatted
    }
    return t
}

/**
 * 消息（Tab 3，M5 B4，对齐鸿蒙 `pages/MessagesTab.ets`）：
 * - 顶栏：两胶囊复用 `FeedTab` 34dp（`回复` / `提到我的`），无标题；
 * - 数据：`MessageRepository.fetchReplyMe / fetchAtMe`（pn 1 基）；`MessagesSession` 模块级缓存（两子 Tab 列表/页码/状态 + 60s TTL；
 *   进页有旧内容先直出，超 TTL 静默刷新；从没加载过才整屏 Loading；上次失败保留错误态等手动重试）；
 * - 列表：`LazyVerticalStaggeredGrid`（`listColumns()`；阔直屏多列窄卡档：间距 8 / 内距 12 / 圆角 22 / 正文 13 2 行）；
 *   下拉刷新（`PullToRefreshBox`，保列表在场）、触底加载下一页；
 * - 卡片：头像 44（brand 底白字首字 / TpAsyncImage 透出）、昵称 15 Medium、时间 11、标题 14 Medium 1 行、
 *   正文 14 3 行（窄 13 2 行）、引用块 `回复：xxx` 12 bgSurface 圆角 12、吧名 11 tertiary；圆角 26 / 窄 22、内距 16 / 窄 12；
 * - 状态：未登录 `登录后查看消息中心` + 登录钮；`正在加载消息...`；`暂时没有新消息`；错误重试；
 * - 点击卡片：预取详情 + `ThreadOpenTarget(tid, forumName, targetPid=postId, focusSubPostId=quotePid, highlightText=content, notifyReplyer…)`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
    onTab: (Int) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenThread: (ThreadOpenTarget) -> Unit,
    onBackdropCreated: ((Backdrop) -> Unit)? = null,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val form = rememberFormFactor()
    val columns = remember(form) { form.listColumns(SettingsStore.columnModeOverride()) }
    val narrow = form.isWideBarDevice && columns > 1
    val repo = remember { MessageRepository() }
    val uid = AuthManager.userId.trim()
    // 订阅账号广播：登录 / 登出 / 切号后重读登录态
    val epoch = AccountSwitcher.epoch

    var loggedIn by remember { mutableStateOf(AuthManager.isLoggedIn) }
    // 0 = 回复，1 = 提到我的
    var selectedTab by remember { mutableIntStateOf(0) }
    var replyRefreshing by remember { mutableStateOf(false) }
    var atRefreshing by remember { mutableStateOf(false) }
    val replyCache = MessagesSession.reply
    val atCache = MessagesSession.at
    val replyGrid = rememberLazyStaggeredGridState()
    val atGrid = rememberLazyStaggeredGridState()
    val progress by rememberMaterialProgress(if (selectedTab == 0) replyGrid else atGrid)

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun cacheOf(tab: Int): NotifyTabCache = if (tab == 0) replyCache else atCache

    suspend fun loadMessages(tab: Int, refresh: Boolean, silent: Boolean) {
        if (!AuthManager.isLoggedIn) return
        val c = cacheOf(tab)
        if (c.loadState == NOTIFY_LOADING) return
        val prevPage = c.page
        val prevHasMore = c.hasMore
        if (refresh) {
            c.page = 1
            c.hasMore = true
            if (!silent) c.list = emptyList()
        }
        if (!c.hasMore) return
        c.loadState = NOTIFY_LOADING
        c.errorMsg = ""
        try {
            val r = if (tab == 0) repo.fetchReplyMe(c.page) else repo.fetchAtMe(c.page)
            c.list = if (refresh) r.list else (c.list + r.list)
            c.hasMore = r.hasMore
            c.page = r.page + 1
            c.loadState = NOTIFY_IDLE
            c.everLoaded = true
            MessagesSession.loadedAt = System.currentTimeMillis()
        } catch (e: CancellationException) {
            c.loadState = NOTIFY_IDLE
            throw e
        } catch (e: Exception) {
            c.errorMsg = e.message?.trim().orEmpty().ifEmpty { "加载失败" }
            if (c.list.isNotEmpty()) {
                // 已有旧内容：静默/分页失败不打断浏览，恢复刷新前分页位置便于续传
                c.loadState = NOTIFY_IDLE
                if (refresh) {
                    c.page = prevPage
                    c.hasMore = prevHasMore
                }
            } else {
                c.loadState = NOTIFY_ERROR
            }
        }
    }

    fun ensureTabLoaded(tab: Int) {
        if (!AuthManager.isLoggedIn) return
        val c = cacheOf(tab)
        if (c.everLoaded) {
            if (System.currentTimeMillis() - MessagesSession.loadedAt > MessagesSession.TTL_MS) {
                scope.launch { loadMessages(tab, refresh = true, silent = true) }
            }
        } else if (c.loadState != NOTIFY_LOADING) {
            scope.launch { loadMessages(tab, refresh = true, silent = false) }
        }
    }

    fun switchTab(tab: Int) {
        if (selectedTab == tab) return
        selectedTab = tab
        ensureTabLoaded(tab)
    }

    LaunchedEffect(epoch, uid) {
        val nowLogged = AuthManager.isLoggedIn
        loggedIn = nowLogged
        val sameCache = MessagesSession.adopt(if (nowLogged) uid else "")
        if (!nowLogged) return@LaunchedEffect
        val c = cacheOf(selectedTab)
        if (c.everLoaded) {
            // 有旧内容：直接显示；超过 60s 再静默刷新（不换 Loading）
            if (System.currentTimeMillis() - MessagesSession.loadedAt > MessagesSession.TTL_MS) {
                loadMessages(selectedTab, refresh = true, silent = true)
            }
        } else if (sameCache && c.loadState == NOTIFY_ERROR) {
            // 上次加载失败保留错误视图，让用户手动重试
        } else {
            loadMessages(selectedTab, refresh = true, silent = false)
        }
    }

    // 触底加载下一页（每页约 20 条；列表非空时静默续拉，失败保留旧内容）
    LaunchedEffect(replyGrid) {
        snapshotFlow {
            val info = replyGrid.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to replyCache.list.size
        }.distinctUntilChanged().collect { (last, size) ->
            if (loggedIn && last >= 0 && size > 0 && last >= size - 3 &&
                replyCache.hasMore && replyCache.loadState != NOTIFY_LOADING && replyCache.everLoaded
            ) {
                scope.launch { loadMessages(0, refresh = false, silent = false) }
            }
        }
    }
    LaunchedEffect(atGrid) {
        snapshotFlow {
            val info = atGrid.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to atCache.list.size
        }.distinctUntilChanged().collect { (last, size) ->
            if (loggedIn && last >= 0 && size > 0 && last >= size - 3 &&
                atCache.hasMore && atCache.loadState != NOTIFY_LOADING && atCache.everLoaded
            ) {
                scope.launch { loadMessages(1, refresh = false, silent = false) }
            }
        }
    }

    fun openMessage(item: NotifyMessage) {
        val tid = item.threadId.toLongOrNull()
        if (tid == null || tid <= 0) {
            toast("帖子信息异常，无法打开")
            return
        }
        scope.launch {
            ThreadDetailRepository.shared.prefetchThreadDetail(tid, 0L)
        }
        onOpenThread(
            ThreadOpenTarget(
                tid = tid,
                forumName = item.forumName,
                targetPid = item.postId,
                focusSubPostId = item.quotePid,
                highlightText = item.content,
                notifyReplyerId = item.replyer.id,
                notifyReplyerName = item.replyer.displayName(),
            ),
        )
    }

    PageShell(
        progress = progress,
        background = colors.bg,
        onBackdropCreated = onBackdropCreated,
        topBar = { p, bd, materialHeight ->
            ProgressiveTopBarMaterial(progress = p, backdrop = bd, height = materialHeight) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(horizontal = Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        FeedTab("回复", selectedTab == 0) { switchTab(0) }
                        FeedTab("提到我的", selectedTab == 1) { switchTab(1) }
                    }
                }
            }
        },
    ) { padding ->
        val c = if (selectedTab == 0) replyCache else atCache
        val grid = if (selectedTab == 0) replyGrid else atGrid
        val refreshing = if (selectedTab == 0) replyRefreshing else atRefreshing
        val contentTop = padding.calculateTopPadding()
        when {
            !loggedIn -> MessageCenterState(Modifier.padding(top = contentTop)) {
                Text("登录后查看消息中心", fontSize = fs(14), color = colors.textSecondary)
                Spacer(Modifier.height(Spacing.md))
                MessagePillButton("登录", colors.brand) { onOpenLogin() }
            }
            c.loadState == NOTIFY_LOADING && c.list.isEmpty() -> MessageCenterState(Modifier.padding(top = contentTop)) {
                CircularProgressIndicator(Modifier.size(28.dp), color = colors.brand, strokeWidth = 3.dp)
                Spacer(Modifier.height(Spacing.md))
                Text("正在加载消息...", fontSize = fs(13), color = colors.textSecondary)
            }
            c.loadState == NOTIFY_ERROR && c.list.isEmpty() -> MessageCenterState(Modifier.padding(top = contentTop)) {
                Text(
                    c.errorMsg.ifEmpty { "加载失败" },
                    fontSize = fs(14),
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.md))
                MessagePillButton("重试", colors.brand) {
                    scope.launch { loadMessages(selectedTab, refresh = true, silent = false) }
                }
            }
            c.list.isEmpty() -> MessageCenterState(Modifier.padding(top = contentTop)) {
                Text("暂时没有新消息", fontSize = fs(14), color = colors.textTertiary)
            }
            else -> TpPullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    if (selectedTab == 0) replyRefreshing = true else atRefreshing = true
                    scope.launch {
                        try {
                            loadMessages(selectedTab, refresh = true, silent = true)
                        } finally {
                            if (selectedTab == 0) replyRefreshing = false else atRefreshing = false
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                indicatorTopPadding = contentTop + Spacing.xs,
            ) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = grid,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = contentTop + Spacing.sm,
                        bottom = padding.calculateBottomPadding() + BottomBarGap + Spacing.md,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(if (narrow) 8.dp else Spacing.md),
                    verticalItemSpacing = if (narrow) 8.dp else Spacing.md,
                ) {
                    items(c.list, key = { it.id }) { item ->
                        MessageCard(item = item, narrow = narrow) { openMessage(item) }
                    }
                    if (c.loadState == NOTIFY_LOADING && c.hasMore) {
                        item(span = StaggeredGridItemSpan.FullLine, key = "__loading_more__") {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(Modifier.size(20.dp), color = colors.textSecondary, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("正在加载…", fontSize = fs(13), color = colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageCenterState(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun MessagePillButton(label: String, color: Color, onClick: () -> Unit) {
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

/** 消息卡片（对齐鸿蒙 MessageCard；窄卡档：内距 12 / 圆角 22 / 正文 13 2 行 / 头像-内容间距 8） */
@Composable
private fun MessageCard(item: NotifyMessage, narrow: Boolean, onClick: () -> Unit) {
    val colors = TpTheme.colors
    val cardRadius = if (narrow) 22.dp else Radius.card
    val name = item.replyer.displayName()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(cardRadius))
            .tpClickable(RoundedCornerShape(cardRadius)) { onClick() }
            .padding(if (narrow) Spacing.md else Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(if (narrow) Spacing.sm else Spacing.md),
    ) {
        // 头像 44：无图 brand 底白字首字；有图 TpAsyncImage 加载中/失败透出底层首字
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.brand),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name.take(1).ifEmpty { "用" },
                fontSize = fs(16),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            if (item.replyer.avatar.isNotEmpty()) {
                TpAsyncImage(
                    url = item.replyer.avatar,
                    contentDescription = name,
                    targetWidth = 44.dp,
                    allowPlaceholder = true,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    fallback = {},
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    fontSize = fs(15),
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val timeText = notifyTimeText(item.time)
                if (timeText.isNotEmpty()) {
                    Spacer(Modifier.width(Spacing.sm))
                    Text(timeText, fontSize = fs(11), color = colors.textTertiary, maxLines = 1)
                }
            }
            if (item.title.isNotEmpty()) {
                Text(
                    item.title,
                    fontSize = fs(14),
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                item.content,
                fontSize = fs(if (narrow) 13 else 14),
                color = colors.textPrimary,
                maxLines = if (narrow) 2 else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            if (item.quoteContent.isNotEmpty()) {
                Text(
                    "回复：${item.quoteContent}",
                    fontSize = fs(12),
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgSurface, RoundedCornerShape(Radius.md))
                        .border(0.5.dp, colors.divider, RoundedCornerShape(Radius.md))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            if (item.forumName.isNotEmpty()) {
                Text(item.forumName, fontSize = fs(11), color = colors.textTertiary, maxLines = 1)
            }
        }
    }
}
