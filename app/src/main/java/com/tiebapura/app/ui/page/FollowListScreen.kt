package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.repository.FollowUserItem
import com.tiebapura.app.data.repository.FollowUserRepository
import com.tiebapura.app.data.repository.UserProfileRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.AccountAvatar
import com.tiebapura.app.ui.component.ConfirmDialog
import com.tiebapura.app.ui.component.OptionSheet
import com.tiebapura.app.ui.theme.BottomBarGap
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

private const val FL_PAGE_SIZE = 20
private const val FL_LOADING = 0
private const val FL_READY = 1
private const val FL_EMPTY = 2
private const val FL_ERROR = 3

private val FL_SORT_LABELS = listOf("名称正序", "名称倒序", "最早关注", "最新关注")

private fun flKeyOf(item: FollowUserItem): String =
    if (item.portrait.isNotEmpty()) item.portrait else "u_${item.userId}"

/**
 * 关注列表（M5 B3b，对齐鸿蒙 `pages/FollowList.ets`）。
 *
 * - 顶栏：返回 44 / 排序 44 / `编辑` 胶囊 / 模式钮 `我的关注`↔`互相关注`（`follow_list_mode_{uid}`）；
 *   编辑态换成 `已选 N 项` + `全选/取消全选`；
 * - 数据：关注列表 `followList`（20/页，页码 0 基）+ 互关 `fans/page` 分页循环（筛 `has_concerned=='1'`，≤10 页）；
 * - 排序 4 项（`follow_list_sort_{uid}`，默认最新关注；名称走拼音 Collator；时间 0 排最后；互关模式按关注我的时间）；
 * - 行：头像 40 + 昵称 16 Medium + `来自贴吧关注 · intro` + `已关注 ✓` 胶囊（点击取关确认）/ 编辑态 22 圆勾；
 * - 批量取关逐个串行（成功项本地移除，部分成功/全成/全败 toast）、自绘下拉刷新（80 阈值，`刷新中…` 指示、`刷新成功`）、
 *   骨架/空态/错误重试、触底预取下一页、`MineSession.followUserCount` 同步。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowListScreen(
    onBack: () -> Unit,
    onOpenUserProfile: (userId: String, userName: String) -> Unit,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val repo = remember { FollowUserRepository() }
    val profileRepo = remember { UserProfileRepository() }
    val uid = AuthManager.userId.trim()
    val listState = rememberLazyListState()
    val progress by rememberMaterialProgress(listState)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var list by remember { mutableStateOf<List<FollowUserItem>>(emptyList()) }
    var mutualList by remember { mutableStateOf<List<FollowUserItem>>(emptyList()) }
    var state by remember { mutableIntStateOf(FL_LOADING) }
    var errorMsg by remember { mutableStateOf("") }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    // 0 = 全部关注，1 = 互相关注（FollowListMode）
    var mode by remember { mutableIntStateOf(if (SettingsStore.followListMode(uid) == "mutual") 1 else 0) }
    // 0 名称正序 / 1 名称倒序 / 2 最早关注 / 3 最新关注（FollowSortMode，默认 3）
    var sortMode by remember { mutableIntStateOf(SettingsStore.followListSort(uid)) }
    var showSort by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var unfollowTarget by remember { mutableStateOf<FollowUserItem?>(null) }
    var deleteBusy by remember { mutableStateOf(false) }
    // 请求代际 holder（非 state）：刷新/重载作废在途加载更多
    val loadToken = remember { intArrayOf(0) }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun displayedList(): List<FollowUserItem> {
        val base = if (mode == 1) mutualList else list
        val out = base.toMutableList()
        when (sortMode) {
            0, 1 -> {
                val collator = Collator.getInstance(Locale.CHINA)
                val desc = sortMode == 1
                out.sortWith(Comparator { a, b ->
                    val na = a.name.ifEmpty { a.userId }
                    val nb = b.name.ifEmpty { b.userId }
                    val c = collator.compare(na, nb)
                    if (desc) -c else c
                })
            }
            else -> {
                val asc = sortMode == 2
                out.sortWith(Comparator { a, b ->
                    val ta = a.followTime
                    val tb = b.followTime
                    when {
                        ta == tb -> 0
                        ta == 0L -> 1
                        tb == 0L -> -1
                        asc -> if (ta < tb) -1 else 1
                        else -> if (ta > tb) -1 else 1
                    }
                })
            }
        }
        return out
    }

    suspend fun loadFirst() {
        if (!AuthManager.isLoggedIn) {
            state = FL_ERROR
            errorMsg = "请先登录后查看关注列表"
            return
        }
        val myToken = ++loadToken[0]
        state = FL_LOADING
        page = 0
        hasMore = true
        try {
            coroutineScope {
                val followDeferred = async { repo.fetchList(0, FL_PAGE_SIZE) }
                val mutualDeferred = async { repo.fetchMutualUsers() }
                val result = followDeferred.await()
                val mutual = mutualDeferred.await()
                if (myToken != loadToken[0]) return@coroutineScope
                list = result.list
                mutualList = mutual
                hasMore = result.hasMore
                total = if (result.total > 0) result.total else result.list.size
                page = 0
                MineSession.updateFollowUserCount(total)
                state = if (list.isNotEmpty()) FL_READY else FL_EMPTY
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (myToken != loadToken[0]) return
            errorMsg = e.message?.trim().orEmpty().ifEmpty { "加载失败，请稍后重试" }
            state = FL_ERROR
        }
    }

    suspend fun onRefresh() {
        ++loadToken[0]
        try {
            val result = repo.fetchList(0, FL_PAGE_SIZE)
            list = result.list
            hasMore = result.hasMore
            total = if (result.total > 0) result.total else result.list.size
            page = 0
            MineSession.updateFollowUserCount(total)
            state = if (list.isNotEmpty()) FL_READY else FL_EMPTY
            mutualList = repo.fetchMutualUsers()
            toast("刷新成功")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast("刷新失败，请稍后重试")
        } finally {
            refreshing = false
        }
    }

    suspend fun loadMore(silent: Boolean) {
        if (loadingMore || !hasMore || state != FL_READY) return
        loadingMore = true
        val myToken = loadToken[0]
        try {
            val next = page + 1
            val result = repo.fetchList(next, FL_PAGE_SIZE)
            if (myToken != loadToken[0]) return
            val seen = list.mapTo(HashSet()) { flKeyOf(it) }
            list = list + result.list.filter { seen.add(flKeyOf(it)) }
            hasMore = result.hasMore
            if (result.total > 0) total = result.total
            page = next
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!silent) toast("更多关注加载失败，请稍后重试")
        } finally {
            loadingMore = false
        }
    }

    fun enterEditMode() {
        editMode = true
        selected = emptySet()
    }

    fun exitEditMode() {
        editMode = false
        selected = emptySet()
    }

    fun allSelected(): Boolean {
        val shown = displayedList()
        return shown.isNotEmpty() && shown.all { flKeyOf(it) in selected }
    }

    fun toggleSelectAll() {
        val shown = displayedList()
        selected = if (allSelected()) emptySet() else shown.map { flKeyOf(it) }.toSet()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun toggleSelect(item: FollowUserItem) {
        val k = flKeyOf(item)
        selected = if (k in selected) selected - k else selected + k
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun requestUnfollowOne(item: FollowUserItem) {
        unfollowTarget = item
        showDeleteConfirm = true
    }

    fun requestDeleteSelected() {
        if (selected.isEmpty()) {
            toast("请先选择要取消关注的用户")
            return
        }
        showDeleteConfirm = true
    }

    fun confirmUnfollowOne() {
        val target = unfollowTarget ?: return
        if (deleteBusy) return
        deleteBusy = true
        scope.launch {
            try {
                profileRepo.unfollowUser(target.portrait)
                val k = flKeyOf(target)
                list = list.filter { flKeyOf(it) != k }
                mutualList = mutualList.filter { flKeyOf(it) != k }
                if (total > 0) total = (total - 1).coerceAtLeast(0)
                MineSession.updateFollowUserCount(if (total > 0) total else (MineSession.followUserCount - 1).coerceAtLeast(0))
                showDeleteConfirm = false
                unfollowTarget = null
                deleteBusy = false
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                toast("已取消关注")
                if (list.isEmpty()) state = FL_EMPTY
            } catch (e: CancellationException) {
                deleteBusy = false
                throw e
            } catch (e: Exception) {
                deleteBusy = false
                toast("取关失败，请稍后重试")
            }
        }
    }

    fun confirmDeleteSelected() {
        if (deleteBusy) return
        val shown = displayedList()
        val targets = shown.filter { flKeyOf(it) in selected }
        if (targets.isEmpty()) {
            showDeleteConfirm = false
            return
        }
        deleteBusy = true
        scope.launch {
            var okCount = 0
            var failCount = 0
            val okSet = HashSet<String>()
            for (item in targets) {
                try {
                    profileRepo.unfollowUser(item.portrait)
                    okSet.add(flKeyOf(item))
                    okCount++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failCount++
                }
            }
            list = list.filter { flKeyOf(it) !in okSet }
            mutualList = mutualList.filter { flKeyOf(it) !in okSet }
            selected = selected - okSet
            showDeleteConfirm = false
            deleteBusy = false
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (total > 0 && okCount > 0) total = (total - okCount).coerceAtLeast(0)
            if (okCount > 0) {
                MineSession.updateFollowUserCount(if (total > 0) total else (MineSession.followUserCount - okCount).coerceAtLeast(0))
            }
            if (list.isEmpty()) state = FL_EMPTY
            if (failCount == 0) {
                toast("已取消关注 $okCount 位用户")
                exitEditMode()
            } else if (okCount > 0) {
                toast("${okCount} 位取消成功，${failCount} 位失败")
            } else {
                toast("取关失败，请稍后重试")
            }
        }
    }

    LaunchedEffect(uid) { loadFirst() }

    // 触底预加载下一页（编辑态不预取；失败静默由其兜底）
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to (if (mode == 1) mutualList.size else list.size)
        }.distinctUntilChanged().collect { (last, size) ->
            if (!editMode && state == FL_READY && loadingMore.not() && hasMore && last >= 0 && size > 0 && last >= size - 4) {
                scope.launch { loadMore(silent = true) }
            }
        }
    }

    BackHandler(enabled = editMode) { exitEditMode() }

    val displayed = displayedList()

    Box(Modifier.fillMaxSize()) {
        PageShell(
            progress = progress,
            background = colors.bg,
            bottomBarHeight = 0.dp,
            bottomBarGap = 0.dp,
            topBar = { p, bd, materialHeight ->
                ProgressiveTopBarMaterial(progress = p, backdrop = bd, height = materialHeight) {
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .padding(horizontal = Spacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            FollowRoundButton(TpIcons.Back, if (editMode) "退出编辑" else "返回") {
                                if (editMode) exitEditMode() else onBack()
                            }
                            if (editMode) {
                                Text(
                                    "已选 ${selected.size} 项",
                                    fontSize = fs(18),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                FollowPillButton(if (allSelected()) "取消全选" else "全选", colors.textPrimary) {
                                    toggleSelectAll()
                                }
                            } else {
                                Spacer(Modifier.weight(1f))
                                FollowRoundButton(TpIcons.Sort, "排序") { showSort = true }
                                FollowPillButton("编辑", colors.textPrimary) { enterEditMode() }
                                FollowPillButton(
                                    if (mode == 1) "互相关注" else "我的关注",
                                    if (mode == 1) colors.brand else colors.textPrimary,
                                    fontSize = 13,
                                ) {
                                    mode = if (mode == 1) 0 else 1
                                    SettingsStore.setFollowListMode(uid, if (mode == 1) "mutual" else "all")
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    }
                }
            },
        ) { padding ->
            val contentTop = padding.calculateTopPadding()
            val extraBottom = if (editMode) 78.dp else 0.dp
            when {
                state == FL_LOADING -> FollowCenterState(Modifier.padding(top = contentTop)) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = colors.brand, strokeWidth = 3.dp)
                }
                state == FL_ERROR -> FollowCenterState(Modifier.padding(top = contentTop)) {
                    Text(errorMsg, fontSize = fs(14), color = colors.textSecondary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(Spacing.md))
                    FollowSolidPill("重试", colors.brand) { scope.launch { loadFirst() } }
                }
                state == FL_EMPTY -> FollowCenterState(Modifier.padding(top = contentTop)) {
                    Text(
                        if (mode == 1) "暂无互相关注的用户" else "还没有关注的用户\n在用户主页点「+ 关注」即可添加",
                        fontSize = fs(14),
                        color = colors.textTertiary,
                        textAlign = TextAlign.Center,
                    )
                }
                mode == 1 && mutualList.isEmpty() -> FollowCenterState(Modifier.padding(top = contentTop)) {
                    Text("暂无互相关注的用户", fontSize = fs(14), color = colors.textTertiary)
                }
                else -> TpPullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = {
                        refreshing = true
                        scope.launch { onRefresh() }
                    },
                    modifier = Modifier.fillMaxSize(),
                    indicatorTopPadding = contentTop + Spacing.xs,
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            top = contentTop + Spacing.sm,
                            bottom = padding.calculateBottomPadding() + extraBottom,
                        ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        items(displayed, key = { flKeyOf(it) }) { item ->
                            FollowUserRow(
                                item = item,
                                editMode = editMode,
                                selected = flKeyOf(item) in selected,
                                onClick = {
                                    if (editMode) toggleSelect(item) else onOpenUserProfile(item.userId, item.name)
                                },
                                onUnfollow = { requestUnfollowOne(item) },
                            )
                        }
                        if (loadingMore && hasMore) {
                            item(key = "__loading_more__") {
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

        // 编辑态底部操作栏
        if (editMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = Spacing.lg, end = Spacing.lg, bottom = navBottom + BottomBarGap)
                    .zIndex(15f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FollowPillButton(if (allSelected()) "取消全选" else "全选", colors.textPrimary) { toggleSelectAll() }
                Spacer(Modifier.weight(1f))
                FollowSolidPill("取关 (${selected.size})", colors.danger, horizontal = 20.dp) { requestDeleteSelected() }
            }
        }

        // 排序菜单（4 项）
        if (showSort) {
            OptionSheet(
                title = "排序",
                options = FL_SORT_LABELS.mapIndexed { idx, label ->
                    label to when (idx) {
                        0 -> "按昵称拼音升序"
                        1 -> "按昵称拼音降序"
                        2 -> "按关注时间从早到晚"
                        else -> "按关注时间从晚到早"
                    }
                },
                selectedIndex = sortMode,
                onSelect = { idx ->
                    if (idx != sortMode) {
                        sortMode = idx
                        SettingsStore.setFollowListSort(uid, idx)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        toast("已切换为${FL_SORT_LABELS[idx]}")
                    }
                },
                onDismiss = { showSort = false },
            )
        }

        // 取关确认（单行 / 批量）
        if (showDeleteConfirm) {
            val target = unfollowTarget
            ConfirmDialog(
                title = if (target != null) "取消关注" else "批量取消关注",
                message = if (target != null) {
                    "确定不再关注「${target.name.ifEmpty { target.userId.ifEmpty { "该用户" } }}」吗？"
                } else {
                    "确定取消关注选中的 ${selected.size} 位用户吗？"
                },
                confirmText = if (deleteBusy) "处理中..." else "取消关注",
                danger = true,
                onConfirm = {
                    if (target != null) confirmUnfollowOne() else confirmDeleteSelected()
                },
                onDismiss = {
                    if (!deleteBusy) {
                        showDeleteConfirm = false
                        unfollowTarget = null
                    }
                },
            )
        }
    }
}

@Composable
private fun FollowRoundButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val colors = TpTheme.colors
    SolidSurface(
        modifier = Modifier.size(44.dp).tpClickable(CircleShape) { onClick() },
        shape = CircleShape,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, description, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

/** 顶栏文字胶囊（高 40 / padding 14 / 圆角 full / 中性玻璃底） */
@Composable
private fun FollowPillButton(
    label: String,
    color: Color,
    fontSize: Int = 14,
    onClick: () -> Unit,
) {
    SolidSurface(
        modifier = Modifier.height(40.dp).tpClickable(CircleShape) { onClick() },
        shape = CircleShape,
    ) {
        // 注意：内层不能 fillMaxSize（在 Row 里会把剩余宽度全吃掉，后面的胶囊被挤出屏幕），
        // 只 fillMaxHeight，宽度随文字 + 左右 14dp padding 自适应
        Box(
            Modifier.fillMaxHeight().padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, fontSize = fs(fontSize), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 实色胶囊按钮（重试 / 危险操作） */
@Composable
private fun FollowSolidPill(
    label: String,
    color: Color,
    horizontal: androidx.compose.ui.unit.Dp = 16.dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(44.dp)
            .background(color, CircleShape)
            .tpClickable(CircleShape) { onClick() }
            .padding(horizontal = horizontal),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = fs(15), fontWeight = FontWeight.Medium, color = Color.White)
    }
}

@Composable
private fun FollowCenterState(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

/** 列表行：头像 40 / 昵称 16 Medium / `来自贴吧关注 · intro` 13 / 非编辑 `已关注 ✓` 胶囊，编辑态 22 圆勾 */
@Composable
private fun FollowUserRow(
    item: FollowUserItem,
    editMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onUnfollow: () -> Unit,
) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.lg))
            .tpClickable(RoundedCornerShape(Radius.lg)) { onClick() }
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (editMode) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .background(if (selected) colors.brand else Color.Transparent, CircleShape)
                    .then(
                        if (selected) Modifier else Modifier.border(2.dp, colors.textTertiary, CircleShape),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Text("✓", fontSize = fs(12), color = Color.White, textAlign = TextAlign.Center)
            }
        }
        AccountAvatar(url = item.avatar, name = item.name, size = 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.name.ifEmpty { item.userId.ifEmpty { "未知用户" } },
                fontSize = fs(16),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = if (item.intro.isNotEmpty()) "来自贴吧关注 · ${item.intro}" else "来自贴吧关注"
            Text(
                sub,
                fontSize = fs(13),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!editMode) {
            Box(
                modifier = Modifier
                    .background(colors.brandBg, CircleShape)
                    .tpClickable(CircleShape) { onUnfollow() }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("已关注 ✓", fontSize = fs(12), color = colors.brand)
            }
        }
    }
}
