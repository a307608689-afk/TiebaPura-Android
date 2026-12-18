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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AccountSwitcher
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.repository.FollowForumCache
import com.tiebapura.app.data.repository.FollowForumRepository
import com.tiebapura.app.data.repository.FollowUserRepository
import com.tiebapura.app.data.repository.ProfileRepository
import com.tiebapura.app.data.repository.UserInfoRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.AccountAvatar
import com.tiebapura.app.ui.component.ConfirmDialog
import com.tiebapura.app.ui.component.TpTopBar
import com.tiebapura.app.ui.theme.DarkSwitch
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 统计刷新最小间隔（对齐鸿蒙 Index：60s；失败回拨 15s 允许更早重试） */
private const val MINE_STATS_MIN_INTERVAL_MS = 60_000L
private const val MINE_STATS_RETRY_HINT_MS = 45_000L

/**
 * 「我的」（Tab 5，M5 B1 重写；对齐鸿蒙 `MineTab.ets` + 宿主 Index 数据脑）：
 * - 用户卡：真实头像/昵称 + 点击进本人主页（未登录 → 登录页）；顶部深色快捷钮；
 * - 三统计：关注的吧 / 关注用户（点击进关注列表）/ 我的贴子（A+ 口径：有值就显示，加载中 `…`，从未取到 `--`）；
 * - 7 入口：我的帖子 / 我的收藏（切收藏 Tab）/ 我的点赞 / 浏览历史 / 创建吧（占位）/ 软件设置 / 账号管理；
 * - 退出登录（保留确认弹窗，A33）：`AuthManager.logout()` 保留账号清单 + 广播 epoch。
 *
 * 数据：`MineSession` 跨卸载缓存（60s 节流）；账号变化（`AccountSwitcher.epoch`）时整段复位重拉。
 */
@Composable
fun MineScreen(
    onTab: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAccountManager: () -> Unit,
    onOpenLogin: () -> Unit,
    /** 本人主页（B3a 接入前由宿主占位提示；uid 为空时宿主提示「用户信息暂不可用」） */
    onOpenProfile: (userId: String, userName: String) -> Unit = { _, _ -> },
    /** 个人内容页（B2 接入前由宿主占位提示）：mode = posts / likes / history */
    onOpenPersonal: (mode: String) -> Unit = {},
    /** 关注列表页（B3b 接入前由宿主占位提示） */
    onOpenFollowList: () -> Unit = {},
    /** 把本页采样层回传给 RootTabs（固定底栏要采同一份） */
    onBackdropCreated: ((com.kyant.backdrop.Backdrop) -> Unit)? = null,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val progress by rememberMaterialProgress(listState)

    val profileRepo = remember { ProfileRepository() }
    val userInfoRepo = remember { UserInfoRepository() }
    val followUserRepo = remember { FollowUserRepository() }
    val followForumRepo = remember { FollowForumRepository() }

    // 订阅账号广播：登录 / 登出 / 切号 / 移除账号后重读登录态并重拉统计
    val epoch = AccountSwitcher.epoch

    var loggedIn by remember { mutableStateOf(AuthManager.isLoggedIn) }
    var accountUid by remember { mutableStateOf(if (AuthManager.isLoggedIn) AuthManager.userId else "") }
    var userName by remember { mutableStateOf(AuthManager.userName) }
    var userAvatar by remember { mutableStateOf(AuthManager.avatar) }
    var postCount by remember { mutableStateOf(MineSession.postCount) }
    var followUserCount by remember { mutableStateOf(MineSession.followUserCount) }
    var followForumCount by remember { mutableStateOf(MineSession.followForumCount) }
    var statsLoading by remember { mutableStateOf(false) }
    var followUserLoading by remember { mutableStateOf(false) }
    var showLogout by remember { mutableStateOf(false) }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun statText(value: Int, loading: Boolean): String = when {
        value >= 0 -> value.toString()
        loading -> "…"
        else -> "--"
    }

    suspend fun loadStatsOnce(uid: String) {
        statsLoading = true
        try {
            val st = profileRepo.fetchUserStats(uid)
            postCount = st.postCount
            MineSession.postCount = st.postCount
            MineSession.agreeCount = st.agreeCount
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A+ 口径：失败保留旧值；15s 后可重试（不锁满 60s）
            MineSession.lastStatsFetchAt = System.currentTimeMillis() - MINE_STATS_RETRY_HINT_MS
        } finally {
            statsLoading = false
        }
    }

    suspend fun loadFollowUserCountOnce() {
        followUserLoading = true
        try {
            val n = followUserRepo.fetchFollowUserCount()
            followUserCount = n
            MineSession.followUserCount = n
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MineSession.lastStatsFetchAt = System.currentTimeMillis() - MINE_STATS_RETRY_HINT_MS
        } finally {
            followUserLoading = false
        }
    }

    suspend fun loadFollowForumCountOnce() {
        try {
            val fromSession = ForumsSession.items.size
            val cached = if (fromSession > 0) fromSession else (FollowForumCache.load()?.size ?: 0)
            if (cached > 0) {
                followForumCount = cached
                MineSession.followForumCount = cached
            } else {
                val n = followForumRepo.fetchPage(1).list.size
                followForumCount = n
                MineSession.followForumCount = n
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 保留旧值
        }
    }

    suspend fun healProfileIfNeeded() {
        if (userName.isNotEmpty() && !ProfileRepository.isPlaceholderName(userName) && userAvatar.isNotEmpty()) return
        val info = runCatching { userInfoRepo.fetchSelf() }.getOrNull() ?: return
        if (info.userId.isNotEmpty()) AuthManager.userId = info.userId
        if (info.name.isNotEmpty() && (userName.isEmpty() || ProfileRepository.isPlaceholderName(userName))) {
            AuthManager.userName = info.name
        }
        if (info.avatar.isNotEmpty()) AuthManager.avatar = info.avatar
        userName = AuthManager.userName
        userAvatar = AuthManager.avatar
        accountUid = AuthManager.userId
    }

    // 关注列表取关后（MineSession.updateFollowUserCount 广播）即时刷新统计数字
    val followCountRev = MineSession.revision
    LaunchedEffect(followCountRev) {
        if (MineSession.followUserCount >= 0) followUserCount = MineSession.followUserCount
    }

    LaunchedEffect(epoch) {
        val nowLogged = AuthManager.isLoggedIn
        val uid = if (nowLogged) AuthManager.userId else ""
        loggedIn = nowLogged
        accountUid = uid
        userName = AuthManager.userName
        userAvatar = AuthManager.avatar
        // 会话归属校验（游客 / 账号）：不一致就复位（换号后旧数字绝不残留）
        MineSession.ensureAccount(if (nowLogged) "uid:$uid" else "guest")
        postCount = MineSession.postCount
        followUserCount = MineSession.followUserCount
        followForumCount = MineSession.followForumCount
        if (!nowLogged) return@LaunchedEffect

        val now = System.currentTimeMillis()
        val fresh = MineSession.lastStatsFetchAt > 0 &&
            now - MineSession.lastStatsFetchAt < MINE_STATS_MIN_INTERVAL_MS &&
            MineSession.postCount >= 0 && MineSession.followUserCount >= 0
        if (!fresh) {
            MineSession.lastStatsFetchAt = now
            coroutineScope {
                // 资料自愈：昵称/头像缺失或占位时用 profile 校准一次
                launch {
                    healProfileIfNeeded()
                    // 匿名登录态拿到 uid 后补拉统计
                    val healedUid = AuthManager.userId
                    if (uid.isEmpty() && healedUid.isNotEmpty()) {
                        launch { loadStatsOnce(healedUid) }
                        launch { loadFollowUserCountOnce() }
                    }
                }
                launch {
                    if (uid.isNotEmpty()) loadStatsOnce(uid)
                }
                launch {
                    if (uid.isNotEmpty()) loadFollowUserCountOnce()
                }
                launch { loadFollowForumCountOnce() }
            }
        } else if (uid.isNotEmpty()) {
            // 节流期内：只补「资料缺失」自愈（不发统计请求）
            healProfileIfNeeded()
        }
    }

    PageShell(
        progress = progress,
        background = colors.bg,
        onBackdropCreated = onBackdropCreated,
        topBar = { p, bd, materialHeight ->
            TpTopBar(
                progress = p,
                backdrop = bd,
                materialHeight = materialHeight,
                title = "我的",
                trailingIcon = if (colors.isDark) TpIcons.Sun else TpIcons.Moon,
                onTrailing = {
                    // 深色快捷钮：显式手动切档（关闭「跟随系统」+ 写手动档），全 App 立即生效
                    DarkSwitch.apply(!colors.isDark)
                },
            )
        },
        // 底栏由 RootTabs 统一渲染（固定不随 Tab 平移）
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = padding.calculateTopPadding() + Spacing.sm,
                bottom = padding.calculateBottomPadding() + 48.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // ---- 用户卡 ----
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                        .tpClickable(RoundedCornerShape(Radius.lg)) {
                            if (loggedIn) {
                                if (accountUid.isEmpty()) toast("用户信息暂不可用")
                                else onOpenProfile(accountUid, userName)
                            } else {
                                onOpenLogin()
                            }
                        }
                        .padding(Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountAvatar(
                        url = if (loggedIn) userAvatar else "",
                        name = if (loggedIn) userName else "",
                        size = 62.dp,
                        filled = true,
                    )
                    Spacer(Modifier.width(Spacing.md))
                    if (loggedIn) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                userName.ifEmpty { "贴吧用户" },
                                fontSize = fs(18),
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(5.dp))
                            Text("已登录 · 个人主页", fontSize = fs(13), color = colors.textTertiary)
                        }
                        Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                    } else {
                        Column(Modifier.weight(1f)) {
                            Text("登录贴吧", fontSize = fs(18), fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Spacer(Modifier.height(5.dp))
                            Text("登录后同步你的关注、收藏与历史", fontSize = fs(13), color = colors.textTertiary)
                        }
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .background(colors.brand, RoundedCornerShape(999.dp))
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("登录", fontSize = fs(13), color = Color.White, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // ---- 三统计 ----
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                        .padding(vertical = Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MineStatItem(
                        value = if (followForumCount < 0) "0" else followForumCount.toString(),
                        label = "关注的吧",
                        modifier = Modifier.weight(1f),
                    )
                    Box(Modifier.width(1.dp).height(28.dp).background(colors.divider))
                    MineStatItem(
                        value = statText(followUserCount, followUserLoading),
                        label = "关注用户",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (!loggedIn) toast("请先登录后查看关注列表") else onOpenFollowList()
                        },
                    )
                    Box(Modifier.width(1.dp).height(28.dp).background(colors.divider))
                    MineStatItem(
                        value = statText(postCount, statsLoading),
                        label = "我的贴子",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // ---- 7 入口（对齐鸿蒙 MineTab：7 行各自独立卡 + 退出登录） ----
            item {
                MineEntryRow(TpIcons.Message, "我的帖子", "查看发布过的主题") {
                    if (!loggedIn) onOpenLogin() else onOpenPersonal("posts")
                }
            }
            item {
                MineEntryRow(TpIcons.Star, "我的收藏", "收藏的帖子与内容") {
                    if (!loggedIn) onOpenLogin() else onTab(2)
                }
            }
            item {
                MineEntryRow(TpIcons.Heart, "我的点赞", "点赞过的内容") {
                    if (!loggedIn) onOpenLogin() else onOpenPersonal("likes")
                }
            }
            item {
                MineEntryRow(TpIcons.Clock, "浏览历史", "最近看过的帖子和吧") {
                    onOpenPersonal("history")
                }
            }
            item {
                MineEntryRow(TpIcons.Plus, "创建吧", "创建并管理贴吧") {
                    toast("创建吧需要贴吧官方接口支持")
                }
            }
            item {
                MineEntryRow(TpIcons.Gear, "软件设置", "通知、缓存、隐私与关于") { onOpenSettings() }
            }
            item {
                MineEntryRow(TpIcons.Person, "账号管理", accountSubtitle()) { onOpenAccountManager() }
            }
            if (loggedIn) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                            .tpClickable(RoundedCornerShape(Radius.lg)) { showLogout = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("退出登录", fontSize = fs(16), fontWeight = FontWeight.Medium, color = colors.danger)
                    }
                }
            }
        }
    }

    if (showLogout) {
        ConfirmDialog(
            title = "退出登录",
            message = "退出后需重新登录才能查看关注、收藏等账号数据。\n本机保存的账号记录会保留，可随时在「账号管理」切回。",
            confirmText = "退出",
            onConfirm = {
                showLogout = false
                AuthManager.logout()
                AccountSwitcher.notifyAccountChanged()
                SettingsStore.clearAccountScoped()
                toast("已退出登录")
            },
            onDismiss = { showLogout = false },
        )
    }
}

/** 账号管理行副标题（对齐鸿蒙 `accountSubtitle()`）：当前账号 + 其它账号数量 */
private fun accountSubtitle(): String {
    val total = AuthManager.accounts().size
    if (!AuthManager.isLoggedIn) {
        return if (total > 0) "未登录 · 已保存 $total 个账号" else "管理登录的账号"
    }
    return if (total > 1) "${AuthManager.userName} · 另有 ${total - 1} 个账号" else "管理登录的账号"
}

@Composable
private fun MineStatItem(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = TpTheme.colors
    Column(
        modifier = if (onClick != null) {
            modifier.tpClickable(RoundedCornerShape(Radius.lg)) { onClick() }
        } else {
            modifier
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(value, fontSize = fs(18), fontWeight = FontWeight.Bold, color = colors.textPrimary)
        Text(label, fontSize = fs(11), color = colors.textSecondary)
    }
}

@Composable
private fun MineEntryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.lg))
            .tpClickable(RoundedCornerShape(Radius.lg)) { onClick() }
            .padding(horizontal = Spacing.lg, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.CenterStart) {
            Icon(icon, null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = fs(16), fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Text(
                subtitle,
                fontSize = fs(13),
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
    }
}
