package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.model.formatPersonalTime
import com.tiebapura.app.data.repository.BlacklistItem
import com.tiebapura.app.data.repository.BlacklistRepository
import com.tiebapura.app.data.repository.UserProfileRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.AccountAvatar
import com.tiebapura.app.ui.component.ConfirmDialog
import com.tiebapura.app.ui.component.OptionSheet
import com.tiebapura.app.ui.component.SettingsSwitchRow
import com.tiebapura.app.ui.component.TpTopBar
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.Collator
import java.util.Locale

private const val BL_PAGE_SIZE = 20
private const val BL_LOADING = 0
private const val BL_READY = 1
private const val BL_EMPTY = 2
private const val BL_ERROR = 3

private val BL_SORT_LABELS = listOf("名称正序", "名称倒序", "最早拉黑", "最新拉黑")

/**
 * 屏蔽设置页（对齐鸿蒙 `pages/ShieldSettings.ets`，M5 B3b）：
 * 与设置页同款顶栏/卡片行，仅 1 行「黑名单管理」，副标题取云端黑名单第一页长度：
 * `已拉黑 N 人`（N>0 或 hasMore）/ `管理拉黑的用户`（未加载/空/登录态失效静默降级）。
 * 订阅 [BlacklistRepository.revision]：黑名单变更（拉黑 / 解除 / 编辑）后自动重拉数量。
 */
@Composable
fun ShieldSettingsScreen(
    onBack: () -> Unit,
    onOpenBlacklist: () -> Unit,
) {
    val colors = TpTheme.colors
    val listState = rememberLazyListState()
    val progress by rememberMaterialProgress(listState)
    var blackCount by remember { mutableIntStateOf(-1) }
    val rev = BlacklistRepository.revision

    LaunchedEffect(rev) {
        if (!AuthManager.isLoggedIn) {
            blackCount = -1
            return@LaunchedEffect
        }
        val r = runCatching { BlacklistRepository.fetchPage(0, 20) }.getOrNull()
        blackCount = when {
            r == null -> -1
            r.list.isNotEmpty() || r.hasMore -> r.list.size
            else -> -1
        }
    }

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
                title = "屏蔽设置",
                leadingIcon = TpIcons.Back,
                onLeading = onBack,
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = padding.calculateTopPadding() + Spacing.sm,
                bottom = padding.calculateBottomPadding() + Spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgCard, RoundedCornerShape(Radius.card))
                        .tpClickable(RoundedCornerShape(Radius.card)) { onOpenBlacklist() }
                        .padding(Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(28.dp), contentAlignment = Alignment.CenterStart) {
                        Icon(TpIcons.Shield, null, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text("黑名单管理", fontSize = fs(16), color = colors.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (blackCount >= 0) "已拉黑 $blackCount 人" else "管理拉黑的用户",
                            fontSize = fs(13),
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * 黑名单管理页（对齐鸿蒙 `pages/BlacklistManager.ets`，M5 B3b）：
 * - 顶栏：返回 / 标题 `黑名单`（编辑态 `已选 N 项`）/ 排序 44 / 编辑（非空才显示）；编辑态右侧换 `全选/取消全选`；
 * - 数据：`BlacklistRepository.fetchPage`（page 0 先 JSON `userBlackPage` 带 perm，失败回退 pb `userMuteQuery` 分页）；
 * - 排序 4 项（`blacklist_sort_{uid}`，默认最新拉黑）；行：头像 40 + 昵称 16 Medium + `ID xxx · 解禁于 xx`/`永久屏蔽` + chevron；
 * - 非编辑点击行 → PermDialog（三开关默认行字段 → `blacklist_perm_{uid}` → 全开；
 *   主按钮 `anyOn ? 编辑完成(brand) : 移除黑名单(danger)`；保存 `已更新黑名单设置`；全关 `unblockUser` 移除 + 清缓存 + `已移除黑名单`）；
 * - 编辑态底部 `全选/取消全选` + `解除拉黑 (N)` danger、确认 `确定解除拉黑选中的 N 位用户吗？`、逐个串行；
 * - 下拉刷新（`刷新成功`）、触底翻页、空态 `黑名单还是空的\n在用户主页点击拉黑即可添加`、错误重试、返回先退编辑。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlacklistManagerScreen(onBack: () -> Unit) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val profileRepo = remember { UserProfileRepository() }
    val uid = AuthManager.userId.trim()
    val listState = rememberLazyListState()
    val progress by rememberMaterialProgress(listState)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var list by remember { mutableStateOf<List<BlacklistItem>>(emptyList()) }
    var state by remember { mutableIntStateOf(BL_LOADING) }
    var errorMsg by remember { mutableStateOf("") }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    var sortMode by remember { mutableIntStateOf(SettingsStore.blacklistSort(uid)) }
    var showSort by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteBusy by remember { mutableStateOf(false) }
    // 行点击编辑弹窗（PermDialog）
    var editTarget by remember { mutableStateOf<BlacklistItem?>(null) }
    var editChat by remember { mutableStateOf(true) }
    var editFollow by remember { mutableStateOf(true) }
    var editInteract by remember { mutableStateOf(true) }
    var permBusy by remember { mutableStateOf(false) }
    val loadToken = remember { intArrayOf(0) }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun sortedList(): List<BlacklistItem> {
        val out = list.toMutableList()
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
                    val ta = a.blackTime
                    val tb = b.blackTime
                    when {
                        ta == tb -> 0L
                        ta == 0L -> 1L
                        tb == 0L -> -1L
                        asc -> if (ta < tb) -1L else 1L
                        else -> if (ta > tb) -1L else 1L
                    }.toInt()
                })
            }
        }
        return out
    }

    suspend fun loadFirst() {
        val myToken = ++loadToken[0]
        state = BL_LOADING
        page = 0
        hasMore = true
        try {
            val result = BlacklistRepository.fetchPage(0, BL_PAGE_SIZE)
            if (myToken != loadToken[0]) return
            list = result.list
            hasMore = result.hasMore
            page = 0
            state = if (list.isNotEmpty()) BL_READY else BL_EMPTY
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (myToken != loadToken[0]) return
            errorMsg = e.message?.trim().orEmpty().ifEmpty { "加载失败，请稍后重试" }
            state = BL_ERROR
        }
    }

    suspend fun onRefresh() {
        ++loadToken[0]
        try {
            val result = BlacklistRepository.fetchPage(0, BL_PAGE_SIZE)
            list = result.list
            hasMore = result.hasMore
            page = 0
            state = if (list.isNotEmpty()) BL_READY else BL_EMPTY
            toast("刷新成功")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast("刷新失败，请稍后重试")
        } finally {
            refreshing = false
        }
    }

    suspend fun loadMore() {
        if (loadingMore || !hasMore || state != BL_READY) return
        loadingMore = true
        val myToken = loadToken[0]
        try {
            val next = page + 1
            val result = BlacklistRepository.fetchPage(next, BL_PAGE_SIZE)
            if (myToken != loadToken[0]) return
            val seen = list.mapTo(HashSet()) { it.userId }
            list = list + result.list.filter { seen.add(it.userId) }
            hasMore = result.hasMore
            page = next
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast("更多黑名单加载失败，请稍后重试")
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

    fun allSelected(): Boolean = list.isNotEmpty() && list.all { it.userId in selected }

    fun toggleSelectAll() {
        selected = if (allSelected()) emptySet() else list.map { it.userId }.toSet()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun toggleSelect(userId: String) {
        selected = if (userId in selected) selected - userId else selected + userId
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun requestDeleteSelected() {
        if (selected.isEmpty()) {
            toast("请先选择要解除拉黑的用户")
            return
        }
        showDeleteConfirm = true
    }

    fun confirmDeleteSelected() {
        if (deleteBusy) return
        val ids = selected.toList()
        deleteBusy = true
        scope.launch {
            var okCount = 0
            var failCount = 0
            val okSet = HashSet<String>()
            for (id in ids) {
                try {
                    profileRepo.unblockUser(id)
                    okSet.add(id)
                    okCount++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failCount++
                }
            }
            list = list.filter { it.userId !in okSet }
            selected = selected - okSet
            showDeleteConfirm = false
            deleteBusy = false
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (list.isEmpty()) state = BL_EMPTY
            if (failCount == 0) {
                toast("已解除拉黑 $okCount 位用户")
                exitEditMode()
            } else if (okCount > 0) {
                toast("${okCount} 位解除成功，${failCount} 位失败")
            } else {
                toast("解除拉黑失败，请稍后重试")
            }
        }
    }

    fun openPermDialog(item: BlacklistItem) {
        var follow = item.blockFollow ?: true
        var interact = item.blockInteract ?: true
        var chat = item.blockChat ?: true
        if (item.blockFollow == null || item.blockInteract == null || item.blockChat == null) {
            val raw = SettingsStore.blacklistPerm(item.userId)
            if (!raw.isNullOrEmpty()) {
                runCatching {
                    val saved = JSONObject(raw)
                    if (saved.has("follow")) follow = saved.optBoolean("follow", follow)
                    if (saved.has("interact")) interact = saved.optBoolean("interact", interact)
                    if (saved.has("chat")) chat = saved.optBoolean("chat", chat)
                }
            }
        }
        editFollow = follow
        editInteract = interact
        editChat = chat
        editTarget = item
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun anyPermOn(): Boolean = editChat || editFollow || editInteract

    fun confirmPermDialog() {
        val target = editTarget ?: return
        if (permBusy) return
        permBusy = true
        scope.launch {
            try {
                if (anyPermOn()) {
                    profileRepo.blockUser(
                        userId = target.userId,
                        follow = editFollow,
                        interact = editInteract,
                        chat = editChat,
                    )
                    list = list.map {
                        if (it.userId == target.userId) {
                            it.copy(blockFollow = editFollow, blockInteract = editInteract, blockChat = editChat)
                        } else {
                            it
                        }
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    toast("已更新黑名单设置")
                } else {
                    profileRepo.unblockUser(target.userId)
                    list = list.filter { it.userId != target.userId }
                    if (list.isEmpty()) state = BL_EMPTY
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    toast("已移除黑名单")
                }
                editTarget = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.message ?: "操作失败，请稍后重试")
            } finally {
                permBusy = false
            }
        }
    }

    LaunchedEffect(uid) { loadFirst() }

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to list.size
        }.distinctUntilChanged().collect { (last, size) ->
            if (!editMode && state == BL_READY && !loadingMore && hasMore && last >= 0 && size > 0 && last >= size - 4) {
                scope.launch { loadMore() }
            }
        }
    }

    BackHandler(enabled = editMode) { exitEditMode() }

    val displayed = sortedList()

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
                            BlRoundButton(TpIcons.Back, if (editMode) "退出编辑" else "返回") {
                                if (editMode) exitEditMode() else onBack()
                            }
                            Text(
                                if (editMode) "已选 ${selected.size} 项" else "黑名单",
                                fontSize = fs(18),
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (editMode) {
                                BlPillButton(if (allSelected()) "取消全选" else "全选", colors.textPrimary) {
                                    toggleSelectAll()
                                }
                            } else {
                                BlRoundButton(TpIcons.Sort, "排序") { showSort = true }
                                if (list.isNotEmpty()) {
                                    BlPillButton("编辑", colors.textPrimary) { enterEditMode() }
                                }
                            }
                        }
                    }
                }
            },
        ) { padding ->
            val contentTop = padding.calculateTopPadding()
            val extraBottom = if (editMode) 78.dp else 0.dp
            when (state) {
                BL_LOADING -> BlCenterState(Modifier.padding(top = contentTop)) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = colors.brand, strokeWidth = 3.dp)
                }
                BL_ERROR -> BlCenterState(Modifier.padding(top = contentTop)) {
                    Text(errorMsg, fontSize = fs(14), color = colors.textSecondary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(Spacing.md))
                    BlSolidPill("重试", colors.brand) { scope.launch { loadFirst() } }
                }
                BL_EMPTY -> BlCenterState(Modifier.padding(top = contentTop)) {
                    Text(
                        "黑名单还是空的\n在用户主页点击拉黑即可添加",
                        fontSize = fs(14),
                        color = colors.textTertiary,
                        textAlign = TextAlign.Center,
                    )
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
                        items(displayed, key = { it.userId.ifEmpty { it.name } }) { item ->
                            BlacklistRow(
                                item = item,
                                editMode = editMode,
                                selected = item.userId in selected,
                                onClick = {
                                    if (editMode) toggleSelect(item.userId) else openPermDialog(item)
                                },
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
                BlPillButton(if (allSelected()) "取消全选" else "全选", colors.textPrimary) { toggleSelectAll() }
                Spacer(Modifier.weight(1f))
                BlSolidPill("解除拉黑 (${selected.size})", colors.danger, horizontal = 20.dp) { requestDeleteSelected() }
            }
        }

        // 排序菜单（4 项）
        if (showSort) {
            OptionSheet(
                title = "排序",
                options = BL_SORT_LABELS.mapIndexed { idx, label ->
                    label to when (idx) {
                        0 -> "按昵称拼音升序"
                        1 -> "按昵称拼音降序"
                        2 -> "按拉黑时间从早到晚"
                        else -> "按拉黑时间从晚到早"
                    }
                },
                selectedIndex = sortMode,
                onSelect = { idx ->
                    if (idx != sortMode) {
                        sortMode = idx
                        SettingsStore.setBlacklistSort(uid, idx)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        toast("已切换为${BL_SORT_LABELS[idx]}")
                    }
                },
                onDismiss = { showSort = false },
            )
        }

        // 批量解除拉黑确认
        if (showDeleteConfirm) {
            ConfirmDialog(
                title = "解除拉黑",
                message = "确定解除拉黑选中的 ${selected.size} 位用户吗？",
                confirmText = if (deleteBusy) "处理中..." else "解除拉黑",
                danger = true,
                onConfirm = { confirmDeleteSelected() },
                onDismiss = { if (!deleteBusy) showDeleteConfirm = false },
            )
        }

        // 行点击编辑弹窗（PermDialog）
        val target = editTarget
        if (target != null) {
            BlPermDialog(
                name = target.name,
                chat = editChat,
                follow = editFollow,
                interact = editInteract,
                anyOn = anyPermOn(),
                busy = permBusy,
                onChat = { editChat = it },
                onFollow = { editFollow = it },
                onInteract = { editInteract = it },
                onCancel = { if (!permBusy) editTarget = null },
                onConfirm = { confirmPermDialog() },
            )
        }
    }
}

// ---------------------------------------------------------------- 组件

@Composable
private fun BlRoundButton(icon: ImageVector, description: String, onClick: () -> Unit) {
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

@Composable
private fun BlPillButton(label: String, color: Color, onClick: () -> Unit) {
    SolidSurface(
        modifier = Modifier.height(40.dp).tpClickable(CircleShape) { onClick() },
        shape = CircleShape,
    ) {
        // 内层只 fillMaxHeight：宽度随文字 + 左右 14dp padding 自适应（fillMaxSize 会吃掉整行剩余宽度）
        Box(
            Modifier.fillMaxHeight().padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, fontSize = fs(14), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun BlSolidPill(
    label: String,
    color: Color,
    horizontal: Dp = 16.dp,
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
private fun BlCenterState(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

private fun blSubLine(item: BlacklistItem): String {
    val idPart = if (item.userId.isNotEmpty()) "ID ${item.userId}" else ""
    // 接口返回的 blackTime 是解禁时间戳：>0 显示「解禁于 XXX」，=0 显示「永久屏蔽」
    val timePart = if (item.blackTime > 0) {
        val t = formatPersonalTime(item.blackTime)
        "解禁于 ${t.ifEmpty { item.blackTime.toString() }}"
    } else {
        "永久屏蔽"
    }
    return when {
        idPart.isNotEmpty() && timePart.isNotEmpty() -> "$idPart · $timePart"
        idPart.isNotEmpty() -> idPart
        else -> timePart
    }
}

@Composable
private fun BlacklistRow(
    item: BlacklistItem,
    editMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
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
            Text(
                blSubLine(item),
                fontSize = fs(13),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
    }
}

/** 行点击编辑弹窗：三开关 + 取消 / 移除黑名单(全关) / 编辑完成(有开) */
@Composable
private fun BlPermDialog(
    name: String,
    chat: Boolean,
    follow: Boolean,
    interact: Boolean,
    anyOn: Boolean,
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
                name.ifEmpty { "未知用户" },
                fontSize = fs(17),
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "黑名单屏蔽设置",
                fontSize = fs(13),
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary,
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
                        .background(if (anyOn) colors.brand else colors.danger, RoundedCornerShape(22.dp))
                        .tpClickable(RoundedCornerShape(22.dp)) { onConfirm() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        when {
                            busy -> "处理中..."
                            anyOn -> "编辑完成"
                            else -> "移除黑名单"
                        },
                        fontSize = fs(15),
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
            }
        }
    }
}
