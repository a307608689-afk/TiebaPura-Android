package com.tiebapura.app.ui.page

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.tiebapura.app.AutoSignService
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.repository.AutoSignController
import com.tiebapura.app.data.repository.FollowForum
import com.tiebapura.app.data.repository.FollowForumCache
import com.tiebapura.app.data.repository.FollowForumRepository
import com.tiebapura.app.data.repository.ForumSignStore
import com.tiebapura.app.data.repository.HistoryStore
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.AvatarPlaceholder
import com.tiebapura.app.ui.component.ConfirmDialog
import com.tiebapura.app.ui.component.OptionSheet
import com.tiebapura.app.ui.component.TpAsyncImage
import com.tiebapura.app.ui.component.TpBottomBar
import com.tiebapura.app.ui.theme.Breakpoint
import com.tiebapura.app.ui.theme.DarkSwitch
import com.tiebapura.app.ui.theme.Motion
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.immersiveBlockWhenHidden
import com.tiebapura.app.ui.theme.immersiveChromeSink
import com.tiebapura.app.ui.theme.immersiveScrollConnection
import com.tiebapura.app.ui.theme.rememberImmersiveRead
import com.tiebapura.app.ui.theme.tpClickable
import com.tiebapura.app.ui.theme.tpCombinedClickable
import kotlinx.coroutines.launch

/** 足迹项（进吧页顶部「我的足迹」横滑一行；对齐鸿蒙 RecentForumItem） */
private data class RecentForum(val name: String, val forumId: String, val avatar: String)

/**
 * 进吧（M3 第一片 + 批 1 收尾）：关注吧列表。
 *
 * 对齐鸿蒙 `ForumsTab`：
 * - 顶栏「进吧」+ **三个 44 圆钮**（一键签到 / 排序 / 深色）；
 * - 排序四档：名称正序 / 名称倒序 / 最早关注 / 最新关注（默认），**置顶恒顶**，其余按模式排；
 * - 名称比较走**拼音**（`Collator(Locale.CHINA)`），不是字符编码序；
 * - 长按吧卡 → 置顶 / 取消置顶（本地持久化）/ **取关**（乐观移除 + 失败回滚）；
 * - 顶栏渐显带随滚动长出（`rememberMaterialProgress`，与首页同源）；
 * - 深色钮 = 手动切档（关闭「跟随系统」+ 写手动档，立即生效）；
 * - 「我关注的吧 · 全部 ›」行（鸿蒙同款占位文案）；
 * - 末尾「创建吧」占位（鸿蒙也是占位）。
 *
 * 未做（下一片）：一键签到浮层、足迹。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ForumsScreen(
    onTab: (Int) -> Unit,
    onOpenForum: (String) -> Unit,
    /** 未登录时引导页跳登录（F-050） */
    onOpenLogin: () -> Unit = {},
    /** 把本页采样层回传给 RootTabs（固定底栏要采同一份） */
    onBackdropCreated: ((com.kyant.backdrop.Backdrop) -> Unit)? = null,
    /** 沉浸式阅读补全：通知 RootTabs 隐藏/恢复全局底栏 */
    onImmersiveHiddenChanged: (Boolean) -> Unit = {},
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val gridState = rememberLazyGridState(ForumsSession.index, ForumsSession.offset)

    val repo = remember { FollowForumRepository() }
    // FollowForumCache 已在 TiebaApp.onCreate 初始化（M5 B0）

    // 有会话用会话、否则用快照：**切 Tab 回来直接有内容，不转圈**
    var list by remember {
        mutableStateOf(ForumsSession.items.ifEmpty { FollowForumCache.load() ?: emptyList() })
    }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // 账号归属守卫：换号/登录时 AccountSwitcher 已先清空 ForumsSession，旧实例 dispose 不得写回旧号列表
    val forumsSessionOwner = remember { AuthManager.userId.ifEmpty { "guest" } }
    DisposableEffect(Unit) {
        onDispose {
            if (AuthManager.userId.ifEmpty { "guest" } == forumsSessionOwner) {
                ForumsSession.items = list
                ForumsSession.index = gridState.firstVisibleItemIndex
                ForumsSession.offset = gridState.firstVisibleItemScrollOffset
            }
        }
    }
    var sortMode by remember { mutableStateOf(SettingsStore.followForumSort()) }
    var pinned by remember { mutableStateOf(SettingsStore.pinnedForums()) }
    var showSort by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<FollowForum?>(null) }
    // 今日已签集合（ForumSignStore 本地真源；接口 is_sign 字段实测不可靠，故不参与判定）
    var signedToday by remember { mutableStateOf(ForumSignStore.loadSignedTodaySet()) }

    // ---- 我的足迹（M5 B2，对齐鸿蒙 ForumsTab 足迹区块）----
    val haptic = LocalHapticFeedback.current
    var recentForums by remember { mutableStateOf<List<RecentForum>>(emptyList()) }
    var deleteRecentName by remember { mutableStateOf<String?>(null) }

    /** 关注列表里的吧头像（先当前列表，再快照缓存；归一化同吧卡口径） */
    fun findFollowAvatar(forumName: String): String {
        val f = list.firstOrNull { it.forumName == forumName }
            ?: FollowForumCache.load(allowStale = true)?.firstOrNull { it.forumName == forumName }
        return if (f != null) {
            TiebaAvatars.forumAvatar(listOf(f.avatar), f.forumId.toLongOrNull() ?: 0L)
        } else ""
    }

    /** 足迹缺失头像按吧名网络补拉并回写历史缓存（不阻塞首屏；失败静默保留首字兜底） */
    suspend fun enrichRecentAvatars(recents: List<RecentForum>) {
        for (item in recents) {
            if (item.avatar.isNotEmpty()) continue
            val avatar = runCatching { repo.fetchForumAvatarByName(item.name) }.getOrNull().orEmpty()
            if (avatar.isNotEmpty()) {
                recentForums = recentForums.map { if (it.name == item.name) it.copy(avatar = avatar) else it }
                HistoryStore.backfillForumAvatar(item.name, avatar)
            }
        }
    }

    /** 从浏览历史派生足迹：按 forumName 去重、首现顺序、最多 12 个吧 */
    suspend fun loadRecentForums() {
        if (!AuthManager.isLoggedIn || AuthManager.userId.trim().isEmpty()) {
            if (recentForums.isNotEmpty()) recentForums = emptyList()
            return
        }
        val hist = runCatching { HistoryStore.load() }.getOrDefault(emptyList())
        val seen = HashSet<String>()
        val recents = ArrayList<RecentForum>()
        for (item in hist) {
            val fname = item.forumName
            if (fname.isEmpty() || !seen.add(fname)) continue
            var avatar = item.forumAvatar.trim()
            if (avatar.isEmpty()) avatar = findFollowAvatar(fname)
            recents.add(RecentForum(name = fname, forumId = item.forumId, avatar = avatar))
            if (recents.size >= 12) break
        }
        if (recents != recentForums) recentForums = recents
        if (recents.any { it.avatar.isEmpty() }) {
            scope.launch { enrichRecentAvatars(recents) }
        }
    }

    // 浏览历史变化（详情页记录 / 足迹删除）→ 实时刷新足迹；挂载首帧也会执行一次
    val historyRev = HistoryStore.revision
    LaunchedEffect(historyRev) { loadRecentForums() }

    LaunchedEffect(Unit) {
        if (!AuthManager.isLoggedIn) {
            if (list.isEmpty()) error = "登录后可查看关注的吧"
            return@LaunchedEffect
        }
        // 已有内容（会话或快照）→ **静默刷新**：不置 loading，界面保持原样
        val hasContent = list.isNotEmpty()
        if (!hasContent) loading = true
        // F-036 全量翻页：接口按 50/页且顺序与关注时间无关，只拉第 1 页会漏掉第 51 个之后
        runCatching { repo.fetchAll() }
            .onSuccess { fresh ->
                list = fresh
                error = null
                signedToday = ForumSignStore.loadSignedTodaySet()
                FollowForumCache.save(fresh)
                // 关注列表就绪后复核足迹头像（可用关注吧头像补齐历史里没存头像的项）
                loadRecentForums()
            }
            .onFailure {
                // 有内容时失败不打扰（鸿蒙同口径）；无内容才显示错误
                if (!hasContent) error = it.message ?: it.toString()
            }
        loading = false
    }

    // 一键签到结果合并：按 token 就地打勾（免整表刷新），并刷新本地今日已签集合
    val signUi by AutoSignController.ui.collectAsState()
    LaunchedEffect(signUi.resultToken) {
        if (signUi.resultToken > 0 && signUi.signedNames.isNotEmpty()) {
            val done = signUi.signedNames.toSet()
            list = list.map { if (it.forumName in done) it.copy(isSign = true) else it }
            signedToday = ForumSignStore.loadSignedTodaySet()
            FollowForumCache.save(list)
        }
    }

    // 置顶恒顶（按置顶先后），其余按模式；时间档靠「反转接口序」实现（接口=最新关注在前）
    val sorted = remember(list, sortMode, pinned) {
        val collator = java.text.Collator.getInstance(java.util.Locale.CHINA)
        val pinnedItems = pinned.mapNotNull { name -> list.firstOrNull { it.forumName == name } }
        val rest = list.filter { it.forumName !in pinned }
        val sortedRest = when (sortMode) {
            0 -> rest.sortedWith(Comparator { a, b -> collator.compare(a.forumName, b.forumName) })
            1 -> rest.sortedWith(Comparator { a, b -> collator.compare(b.forumName, a.forumName) })
            2 -> rest.reversed() // 最早关注（接口=最新关注在前）
            else -> rest          // 最新关注（接口原序）
        }
        pinnedItems + sortedRest
    }

    val columns = if (LocalConfiguration.current.screenWidthDp < Breakpoint.SM) 2 else 3

    // 顶栏渐显带：与首页同源（snapshotFlow 读真实滚动位置 → smoothstep，280ms 平滑）
    val progress by rememberMaterialProgress(gridState)
    val immersiveTopPx = with(LocalDensity.current) { 8.dp.toPx() }
    val immersiveUi = rememberImmersiveRead(
        enabled = SettingsStore.immersiveReadExtra(),
        locked = showSort || menuTarget != null || signUi.show,
        resetKey = columns,
        atTop = { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset <= immersiveTopPx },
        onHiddenChanged = onImmersiveHiddenChanged,
    )
    DisposableEffect(Unit) {
        onDispose { onImmersiveHiddenChanged(false) }
    }

    PageShell(
        progress = progress,
        background = colors.bg,
        onBackdropCreated = onBackdropCreated,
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
                        .statusBarsPadding()
                        .immersiveBlockWhenHidden(immersiveUi.hidden),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(start = Spacing.lg, end = Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("进吧", fontSize = fs(22), fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Spacer(Modifier.weight(1f))
                        RoundIcon(
                            TpIcons.Check,
                            onClick = {
                                // F-040 一键签到：未登录 toast 引导；已在跑则重开浮层查看进度（控制器兜底）
                                if (!AuthManager.isLoggedIn) {
                                    Toast.makeText(context, "请先登录后再签到", Toast.LENGTH_SHORT).show()
                                } else {
                                    AutoSignController.start(list)
                                }
                            },
                            desc = "一键签到",
                        )
                        Spacer(Modifier.width(12.dp))
                        RoundIcon(TpIcons.Sort, onClick = { showSort = true }, desc = "排序方式")
                        Spacer(Modifier.width(12.dp))
                        RoundIcon(
                            TpIcons.Moon,
                            onClick = {
                                // F-047 深色快捷钮：显式手动切档（关闭「跟随系统」+ 写手动档），全 App 立即生效
                                DarkSwitch.apply(!colors.isDark)
                            },
                            desc = "切换深浅色",
                        )
                    }
                }
            }
        },
        // 底栏由 RootTabs 统一渲染（固定不随 Tab 平移）
    ) { padding ->
        Box(Modifier.fillMaxSize().immersiveScrollConnection(immersiveUi)) {
        when {
            error != null && list.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, fontSize = fs(14), color = colors.textTertiary)
                    // F-050 登录门控：未登录引导 + 登录入口
                    if (!AuthManager.isLoggedIn) {
                        Spacer(Modifier.height(Spacing.md))
                        Button(onClick = onOpenLogin) { Text("去登录") }
                    }
                }
            }
            // 只有「真的没有内容」才转圈；有旧数据一律直接显示
            loading && list.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.lg,
                    end = Spacing.lg,
                    top = padding.calculateTopPadding() + Spacing.sm,
                    bottom = padding.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                // 我的足迹（M5 B2，对齐鸿蒙 ForumsTab：标题 + 横滑 54 圆头像/12 字吧名，长按删除）
                if (recentForums.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    TpIcons.Clock,
                                    null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(Spacing.sm))
                                Text(
                                    "我的足迹",
                                    fontSize = fs(18),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                )
                            }
                            Spacer(Modifier.height(Spacing.md))
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                lazyRowItems(recentForums, key = { it.name }) { recent ->
                                    RecentForumItemView(
                                        name = recent.name,
                                        avatar = recent.avatar,
                                        onClick = {
                                            // 转场期间预取该吧首拉 + 作者校准（与吧卡点击同款）
                                            ThreadListPrefetch.start(recent.name)
                                            onOpenForum(recent.name)
                                        },
                                        onLongClick = {
                                            deleteRecentName = recent.name
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    // 「我关注的吧 · 全部 ›」行（鸿蒙 ForumsTab 同款；全部列表占位文案一致）
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "我关注的吧",
                            fontSize = fs(18),
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.weight(1f))
                        Row(
                            modifier = Modifier.tpClickable(RoundedCornerShape(Radius.sm)) {
                                Toast.makeText(context, "全部关注列表即将开放", Toast.LENGTH_SHORT).show()
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("全部", fontSize = fs(13), color = colors.textSecondary)
                            Spacer(Modifier.width(Spacing.xs))
                            Text("›", fontSize = fs(16), color = colors.textTertiary)
                        }
                    }
                }
                items(sorted, key = { it.forumName }) { forum ->
                    ForumCard(
                        forum = forum,
                        pinned = forum.forumName in pinned,
                        signed = forum.isSign || forum.forumName in signedToday,
                        onClick = {
                            // 转场期间预取该吧首拉+作者校准（进页时大半就绪，掩盖「第一次打开等一会」）
                            com.tiebapura.app.ui.page.ThreadListPrefetch.start(forum.forumName)
                            onOpenForum(forum.forumName)
                        },
                        onLongClick = { menuTarget = forum },
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    // 创建吧：鸿蒙也是占位（「需要贴吧官方接口支持」）
                    SettingsCardLite {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tpClickable(RoundedCornerShape(Radius.card)) {
                                    Toast.makeText(context, "创建吧需要贴吧官方接口支持", Toast.LENGTH_SHORT).show()
                                }
                                .padding(Spacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("＋", fontSize = fs(18), color = colors.textTertiary)
                            Spacer(Modifier.width(Spacing.sm))
                            Text("创建吧", fontSize = fs(15), color = colors.textPrimary)
                            Spacer(Modifier.weight(1f))
                            Text("需要贴吧官方接口支持", fontSize = fs(12), color = colors.textTertiary)
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Spacer(Modifier.height(Spacing.sm))
                }
            }
        }
        }
    }

    // 关注吧排序菜单（对齐收藏页 FavSortMenuOverlay / 鸿蒙 ForumSortMenu：顶栏右下锚定下拉，
    // 宽 210dp、16 圆角 + 阴影 + 分隔线 + Check 勾选；AnimatedVisibility 常驻组合树，开/关均有 150ms 动画）
    ForumSortMenuOverlay(
        visible = showSort,
        sortMode = sortMode,
        onSelect = { idx ->
            sortMode = idx
            SettingsStore.setFollowForumSort(idx)
            showSort = false
        },
        onDismiss = { showSort = false },
    )

    menuTarget?.let { target ->
        val isPinned = target.forumName in pinned
        OptionSheet(
            title = target.forumName,
            options = listOf(
                (if (isPinned) "取消置顶" else "置顶") to "在本页置顶显示",
                "取消关注" to "不再接收该吧更新",
            ),
            selectedIndex = -1,
            onSelect = { idx ->
                if (idx == 0) {
                    pinned = if (isPinned) pinned - target.forumName else pinned + target.forumName
                    SettingsStore.setPinnedForums(pinned)
                } else {
                    // F-046 取关：乐观移除 + 失败回滚（同鸿蒙 ThreadDetail 点赞范式）；成功后清置顶残留
                    scope.launch {
                        val prev = list
                        list = list.filter { it.forumName != target.forumName }
                        runCatching { repo.unfollow(target.forumId, target.forumName) }
                            .onSuccess {
                                pinned = pinned - target.forumName
                                SettingsStore.setPinnedForums(pinned)
                                FollowForumCache.save(list)
                                Toast.makeText(context, "已取关「${target.forumName}」", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { e ->
                                list = prev
                                Toast.makeText(
                                    context,
                                    e.message ?: "取关失败，请稍后重试",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                    }
                }
                menuTarget = null
            },
            onDismiss = { menuTarget = null },
        )
    }

    // 足迹删除确认（页内覆盖层；仅删除本地足迹记录，不影响关注/收藏）
    deleteRecentName?.let { name ->
        ConfirmDialog(
            title = "删除足迹",
            message = "确定删除「$name」的足迹吗？\n仅删除本地浏览记录，不影响关注与收藏。",
            confirmText = "删除",
            onConfirm = {
                deleteRecentName = null
                scope.launch {
                    HistoryStore.removeForum(name)
                    recentForums = recentForums.filter { it.name != name }
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    Toast.makeText(context, "已删除「$name」的足迹", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { deleteRecentName = null },
        )
    }

    // F-040 一键签到浮层（进度十态 / 结果态；引擎在进程级 scope，收起浮层继续跑）
    SignAllOverlay()
}

/**
 * 关注吧排序菜单（四项：名称正序 / 名称倒序 / 最早关注 / 最新关注；锚定顶栏右侧）。
 * 控件几何与收藏页 FavSortMenuOverlay / 吧主页 LatestSortMenuOverlay 逐项同源
 * （210dp 宽 / 16dp 圆角 / 10dp 阴影 / 1dp 分隔线 / 项圆角 12dp / 内边距 16dp / Check 图标 14dp）；
 * 动效 = 150ms 淡入 + scale 0.96→1 / 150ms 淡出；位置 = 顶栏（statusTop + 44dp 行）下 8dp、右 16dp。
 */
@Composable
private fun ForumSortMenuOverlay(
    visible: Boolean,
    sortMode: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TpTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    androidx.activity.compose.BackHandler(enabled = visible) { onDismiss() }
    AnimatedVisibility(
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
                    .padding(top = statusTop + 44.dp + 8.dp, end = Spacing.lg)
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
                listOf(0 to "名称正序", 1 to "名称倒序", 2 to "最早关注", 3 to "最新关注")
                    .forEach { (mode, label) ->
                        val selected = sortMode == mode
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
                                Icon(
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

/**
 * 一键签到浮层（对齐鸿蒙 SignAllDialogCard 几何与文案）：
 * · 运行态：细进度条 + 主文案（官方批量阶段用阶段说明，逐吧阶段「正在签到：吧名（慢速模式）」）
 *   + 进度统计行 + [后台签到][停止签到]；
 * · 结果态：结果文案 + [知道了]；
 * · 遮罩/返回：运行中=停止签到（当前请求返回后中断），结果态=关闭。
 */
@Composable
private fun SignAllOverlay() {
    val ui by AutoSignController.ui.collectAsState()
    if (!ui.show) return
    val colors = TpTheme.colors
    val context = LocalContext.current
    // 通知权限（Android 13+ 运行时授权）：拒绝不阻断后台签到，仅通知发不出（降级文案提示）
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    // 页内覆盖层（不用 Dialog 独立窗口）：Compose Dialog 在本机 ColorOS + 第三方 IME 组合下
    // 输入映射不可靠（实测窗口内 pointerInput 收不到注入触摸）。页内 Box 与页面同窗口，
    // 点击链路与页面一致；遮罩点击 = 运行中停止 / 结果态关闭（对齐鸿蒙 onWillDismiss 语义）。
    // z 序：盖住页面内容；RootTabs 固定底栏 z 更高仍浮在上层（可点，切 Tab 不中断签到）。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(5f)
            .background(Color.Black.copy(alpha = 0.06f))
            .tpClickable {
                if (ui.running) AutoSignController.cancel() else AutoSignController.dismiss()
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .background(colors.bgElevated, RoundedCornerShape(32.dp))
                .padding(Spacing.lg),
        ) {
            Text(
                "一键签到",
                fontSize = fs(17),
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (ui.running) {
                val p = ui.progress
                val percent = if (p.total > 0) {
                    (p.finished.toFloat() / p.total).coerceIn(0f, 1f)
                } else 0f
                Spacer(Modifier.height(Spacing.md))
                // 进度条：细轨道 + 品牌色填充
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(colors.bgSurface, RoundedCornerShape(3.dp)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(percent)
                            .height(6.dp)
                            .background(colors.brand, RoundedCornerShape(3.dp)),
                    )
                }
                Spacer(Modifier.height(Spacing.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.brand,
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    val slowTag = if (SettingsStore.autoSignSlowMode()) "（慢速模式）" else ""
                    val label = when {
                        p.note.isNotEmpty() -> p.note
                        p.forumName.isNotEmpty() -> "正在签到：${p.forumName}$slowTag"
                        else -> "准备中…"
                    }
                    Text(
                        label,
                        fontSize = fs(13),
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    if (p.total > 0) {
                        "进度 ${p.finished}/${p.total} · 成功 ${p.signed} · 失败 ${p.failed}"
                    } else {
                        "正在统计需签到的吧…"
                    },
                    fontSize = fs(12),
                    color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    // 后台签到（F-041）：前台服务保活 + 完成通知；通知未授权时静默降级（toast 提示回浮层查看）
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .background(colors.brand, RoundedCornerShape(22.dp))
                            .tpClickable(RoundedCornerShape(22.dp)) {
                                val granted = Build.VERSION.SDK_INT < 33 ||
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                if (!granted && Build.VERSION.SDK_INT >= 33) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                runCatching {
                                    ContextCompat.startForegroundService(
                                        context,
                                        Intent(context, AutoSignService::class.java),
                                    )
                                }.onFailure {
                                    Toast.makeText(context, "无法启动后台签到服务", Toast.LENGTH_SHORT).show()
                                }
                                AutoSignController.background()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("后台签到", fontSize = fs(15), fontWeight = FontWeight.Medium, color = Color.White)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .background(colors.bgSurface, RoundedCornerShape(22.dp))
                            .tpClickable(RoundedCornerShape(22.dp)) { AutoSignController.cancel() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("停止签到", fontSize = fs(15), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    "后台签到可收起浮层继续签到，完成后在通知栏提醒",
                    fontSize = fs(11),
                    color = colors.textTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Spacer(Modifier.height(Spacing.md))
                Text(
                    ui.resultMessage,
                    fontSize = fs(14),
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.md))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(colors.bgSurface, RoundedCornerShape(22.dp))
                        .tpClickable(RoundedCornerShape(22.dp)) { AutoSignController.dismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("知道了", fontSize = fs(15), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(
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
            Icon(icon, desc, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ForumCard(
    forum: FollowForum,
    pinned: Boolean,
    signed: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = TpTheme.colors
    val avatar = TiebaAvatars.forumAvatar(
        sources = listOf(forum.avatar),
        fid = forum.forumId.toLongOrNull() ?: 0L,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(Spacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.skeletonBase),
                contentAlignment = Alignment.Center,
            ) {
                if (avatar.isNotEmpty()) {
                    TpAsyncImage(
                        url = avatar,
                        contentDescription = forum.forumName,
                        targetWidth = 40.dp,
                        allowPlaceholder = true,
                        modifier = Modifier.fillMaxSize(),
                        fallback = { AvatarPlaceholder(40.dp) },
                    )
                } else {
                    AvatarPlaceholder(40.dp)
                }
            }
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    forum.forumName,
                    fontSize = fs(15),
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOfNotNull(
                            forum.levelName.takeIf { it.isNotEmpty() },
                            "Lv.${forum.level}".takeIf { forum.level > 0 },
                        ).joinToString(" · "),
                        fontSize = fs(11),
                        color = colors.textTertiary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    // 签到态点（对齐鸿蒙 ☑ brand 色 11sp）：ForumSignStore 本地真源
                    if (signed) {
                        Spacer(Modifier.width(Spacing.sm))
                        Text("☑", fontSize = fs(11), color = colors.brand)
                    }
                }
            }
            if (pinned) {
                Text("置顶", fontSize = fs(10), color = colors.brand)
            }
        }
    }
}

@Composable
private fun SettingsCardLite(content: @Composable () -> Unit) {
    val colors = TpTheme.colors
    Box(Modifier.fillMaxWidth().background(colors.bgCard, RoundedCornerShape(Radius.card))) {
        content()
    }
}

@Composable
private fun CenterHint(text: String) {
    val colors = TpTheme.colors
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, fontSize = fs(14), color = colors.textTertiary)
    }
}

/** 足迹项（对齐鸿蒙 RecentForumItem）：54 圆头像（无图首字 brandBg 兜底）+ 吧名 12 宽 72 单行；点进吧 / 长按删 */
@Composable
private fun RecentForumItemView(
    name: String,
    avatar: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = TpTheme.colors
    Column(
        modifier = Modifier
            .width(72.dp)
            .tpCombinedClickable(
                shape = RoundedCornerShape(Radius.lg),
                onLongClick = onLongClick,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(54.dp).clip(CircleShape).background(colors.brandBg),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name.trim().take(1).ifEmpty { "?" },
                fontSize = fs(22),
                fontWeight = FontWeight.Bold,
                color = colors.brand,
            )
            if (avatar.isNotEmpty()) {
                TpAsyncImage(
                    url = avatar,
                    contentDescription = name,
                    targetWidth = 54.dp,
                    allowPlaceholder = true,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    // 加载中/失败都透出底层首字
                    fallback = {},
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            name,
            fontSize = fs(12),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
