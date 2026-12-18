package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.tiebapura.app.data.auth.AccountRecord
import com.tiebapura.app.data.auth.AccountSwitcher
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.AccountAvatar
import com.tiebapura.app.ui.component.ConfirmDialog
import com.tiebapura.app.ui.component.OptionSheet
import com.tiebapura.app.ui.component.TpTopBar
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun relativeTime(ts: Long): String {
    if (ts <= 0) return ""
    val diff = System.currentTimeMillis() - ts
    return when {
        diff < 60_000 -> "刚刚"
        diff < 3_600_000 -> "${diff / 60_000} 分钟前"
        diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
        else -> "${diff / 86_400_000} 天前"
    }
}

/**
 * 账号管理页（对齐鸿蒙 `AccountManager.ets`，M5 B1）：
 * 当前账号卡 + 账号列表（当前置顶、行高 ≥64、头像 44、分隔线缩进 72）+ 添加账号 + 隐私说明。
 *
 * 交互：
 * - 点非当前账号 → 遮罩「正在切换到 X」→ 成功后 toast + `onExitToTabs()`（关闭设置/账号管理路由回主界面）；
 * - 行尾「⋯」→ 重新登录 / 移除账号（移除保留确认弹窗，A33）；
 * - 添加账号 → 登录页（进页会清 WebView 登录态，避免串回旧号）；上限 5。
 *
 * 入口：我的页「账号管理」（顶层路由）与 设置 → 账号管理（设置栈子页）共用本组件。
 */
@Composable
fun AccountManagerScreen(
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
    onExitToTabs: () -> Unit,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 订阅账号广播：登录页返回 / 移除账号后自动重读清单
    val epoch = AccountSwitcher.epoch

    var accounts by remember { mutableStateOf(AuthManager.accounts()) }
    var activeUid by remember { mutableStateOf(AuthManager.activeUid()) }
    var loggedIn by remember { mutableStateOf(AuthManager.isLoggedIn) }
    var userName by remember { mutableStateOf(AuthManager.userName) }
    var userAvatar by remember { mutableStateOf(AuthManager.avatar) }
    var switching by remember { mutableStateOf(false) }
    var switchTarget by remember { mutableStateOf("") }
    var moreTarget by remember { mutableStateOf<AccountRecord?>(null) }
    var removeTarget by remember { mutableStateOf<AccountRecord?>(null) }

    fun reload() {
        accounts = AuthManager.accounts()
        activeUid = AuthManager.activeUid()
        loggedIn = AuthManager.isLoggedIn
        userName = AuthManager.userName
        userAvatar = AuthManager.avatar
    }

    LaunchedEffect(epoch) { reload() }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun onSwitch(acc: AccountRecord) {
        if (switching || acc.uid == activeUid) return
        switching = true
        switchTarget = acc.name.ifEmpty { "贴吧用户" }
        scope.launch {
            val ok = AccountSwitcher.switchTo(acc.uid)
            if (!ok) {
                switching = false
                toast("切换失败，请重试")
                return@launch
            }
            reload()
            toast("已切换到 ${acc.name.ifEmpty { "贴吧用户" }}")
            switching = false
            onExitToTabs()
        }
    }

    fun onRelogin(acc: AccountRecord) {
        if (acc.uid != activeUid) {
            val ok = AccountSwitcher.switchTo(acc.uid)
            if (!ok) {
                toast("切换失败，请重试")
                return
            }
            reload()
        }
        onOpenLogin()
    }

    fun onRemove(acc: AccountRecord) {
        val wasActive = acc.uid == activeUid
        val ok = AuthManager.removeAccount(acc.uid)
        if (!ok) {
            toast("移除失败，请重试")
            return
        }
        if (wasActive) AccountSwitcher.notifyAccountChanged()
        reload()
        toast("已移除「${acc.name.ifEmpty { "贴吧用户" }}」，可重新登录恢复")
    }

    fun onAddAccount() {
        if (accounts.size >= AuthManager.MAX_ACCOUNTS) {
            toast("最多保存 ${AuthManager.MAX_ACCOUNTS} 个账号，请先移除一个")
            return
        }
        onOpenLogin()
    }

    BackHandler(enabled = !switching) { onBack() }

    val listState = rememberLazyListState()
    val progress by rememberMaterialProgress(listState)

    Box(Modifier.fillMaxSize()) {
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
                    title = "账号管理",
                    leadingIcon = TpIcons.Back,
                    onLeading = { if (!switching) onBack() },
                )
            },
        ) { padding ->
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.lg,
                    end = Spacing.lg,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + Spacing.xl + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item {
                    // 当前账号卡
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                            .padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AccountAvatar(url = userAvatar, name = if (loggedIn) userName else "", size = 56.dp)
                        Spacer(Modifier.width(Spacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (loggedIn) userName.ifEmpty { "贴吧用户" } else "未登录",
                                fontSize = fs(18),
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (loggedIn && activeUid.isNotEmpty()) {
                                    "uid $activeUid · 当前使用中"
                                } else {
                                    "从下方选择一个账号，或添加新账号"
                                },
                                fontSize = fs(12),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                item {
                    // 账号列表卡 + 添加账号行
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                            .padding(vertical = 4.dp),
                    ) {
                        if (accounts.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xl),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    TpIcons.Person,
                                    null,
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(30.dp),
                                )
                                Spacer(Modifier.height(Spacing.sm))
                                Text("还没有保存的账号", fontSize = fs(14), color = colors.textSecondary)
                                Spacer(Modifier.height(4.dp))
                                Text("添加账号后可在此快速切换", fontSize = fs(12), color = colors.textTertiary)
                            }
                        } else {
                            accounts.forEachIndexed { index, acc ->
                                val isActive = acc.uid == activeUid
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 64.dp)
                                        .tpClickable(RoundedCornerShape(Radius.lg)) { onSwitch(acc) }
                                        .padding(start = Spacing.lg, end = Spacing.sm, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AccountAvatar(
                                        url = acc.avatar,
                                        name = acc.name,
                                        size = 44.dp,
                                    )
                                    Spacer(Modifier.width(Spacing.md))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            acc.name.ifEmpty { "贴吧用户" },
                                            fontSize = fs(16),
                                            fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            if (isActive) {
                                                "uid ${acc.uid} · 当前使用中"
                                            } else {
                                                val t = relativeTime(acc.lastActiveAt)
                                                if (t.isEmpty()) "uid ${acc.uid}" else "uid ${acc.uid} · 上次使用 $t"
                                            },
                                            fontSize = fs(12),
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (isActive) {
                                        Text(
                                            "当前",
                                            fontSize = fs(11),
                                            color = colors.brand,
                                            modifier = Modifier
                                                .background(colors.brandBg, RoundedCornerShape(999.dp))
                                                .padding(horizontal = Spacing.sm, vertical = 3.dp),
                                        )
                                    }
                                    // 行尾更多：重新登录 / 移除账号（44×44 独立点击区）
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .tpClickable(CircleShape) { moreTarget = acc },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            TpIcons.More,
                                            "更多操作",
                                            tint = colors.textTertiary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                if (index < accounts.size - 1) {
                                    androidx.compose.material3.HorizontalDivider(
                                        modifier = Modifier.padding(start = 72.dp, end = Spacing.lg),
                                        thickness = 0.5.dp,
                                        color = colors.divider,
                                    )
                                }
                            }
                        }

                        // 添加账号行
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .padding(top = if (accounts.isNotEmpty()) Spacing.sm else 0.dp)
                                .tpClickable(RoundedCornerShape(Radius.lg)) { onAddAccount() },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(TpIcons.Plus, null, tint = colors.brand, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(Spacing.sm))
                            Text("添加账号", fontSize = fs(15), color = colors.brand)
                        }
                    }
                }

                item {
                    Text(
                        "登录凭证只保存在本机应用沙箱内，不会上传或同步到其它设备。",
                        fontSize = fs(11),
                        color = colors.textTertiary,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }

        // 切换账号遮罩（页内浮层；吞触摸防误点）
        if (switching) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(50f)
                    .background(Color(0x06000000))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(36.dp),
                        color = colors.brand,
                        strokeWidth = 3.dp,
                    )
                    Spacer(Modifier.height(Spacing.md))
                    Text("正在切换到 $switchTarget", fontSize = fs(13), color = colors.textSecondary)
                }
            }
        }

        // 行尾更多菜单（页内覆盖层）
        moreTarget?.let { acc ->
            OptionSheet(
                title = acc.name.ifEmpty { "贴吧用户" },
                options = listOf(
                    "重新登录" to "重新授权该账号",
                    "移除账号" to "删除本机保存的登录凭证",
                ),
                selectedIndex = -1,
                onSelect = { idx ->
                    moreTarget = null
                    if (idx == 0) onRelogin(acc) else removeTarget = acc
                },
                onDismiss = { moreTarget = null },
            )
        }

        // 移除账号确认（页内覆盖层；A33 保留确认）
        removeTarget?.let { acc ->
            ConfirmDialog(
                title = "移除账号",
                message = "确定移除「${acc.name.ifEmpty { "贴吧用户" }}」吗？\n本机保存的该账号登录凭证将被删除，可重新登录恢复。",
                confirmText = "移除",
                onConfirm = {
                    removeTarget = null
                    onRemove(acc)
                },
                onDismiss = { removeTarget = null },
            )
        }
    }
}
