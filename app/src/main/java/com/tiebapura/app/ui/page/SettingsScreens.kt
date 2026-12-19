package com.tiebapura.app.ui.page

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.Build
import com.tiebapura.app.BuildConfig
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AccountSwitcher
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.diag.DiagBeacon
import com.tiebapura.app.data.diag.DiagLevel
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.AccountAvatar
import com.tiebapura.app.ui.component.AvatarPlaceholder
import com.tiebapura.app.ui.component.ConfirmDialog
import com.tiebapura.app.ui.component.OptionSheet
import com.tiebapura.app.ui.component.SettingsActionRow
import com.tiebapura.app.ui.component.SettingsCard
import com.tiebapura.app.ui.component.SettingsDivider
import com.tiebapura.app.ui.component.SettingsNavRow
import com.tiebapura.app.ui.component.SettingsStatusRow
import com.tiebapura.app.ui.component.SettingsSwitchRow
import com.tiebapura.app.ui.component.SettingsValueRow
import com.tiebapura.app.ui.component.TpTopBar
import com.tiebapura.app.ui.theme.DarkSwitch
import com.tiebapura.app.ui.theme.FONT_LEVEL_SCALES
import com.tiebapura.app.ui.theme.FontSizeSwitch
import com.tiebapura.app.ui.theme.Motion
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.ReplyLayoutSwitch
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberFormFactor
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PRIVACY_URL =
    "https://github.com/a307608689-afk/TiebaPura/blob/main/docs/05-release/PRIVACY.md"

private val FONT_LABELS = arrayOf("极小", "小", "标准", "中", "大", "极大")

/** 设置域路由（设置页自管栈，不引 NavHost） */
@Composable
fun SettingsHomeScreen(
    onBack: () -> Unit,
    /** 账号管理页内「添加账号 / 重新登录」→ 登录路由（RootTabs 提供） */
    onOpenLogin: () -> Unit = {},
    /** 切号成功后退出整个设置路由回主界面（默认等价 onBack） */
    onExitToTabs: () -> Unit = onBack,
    /** 屏蔽设置 → 黑名单管理（RootTabs 推顶层路由） */
    onOpenBlacklist: () -> Unit = {},
    /** B10 新手指引 · 重看：设置更多页入口 → 全屏覆盖层重放（RootTabs 提供） */
    onReplayOnboarding: () -> Unit = {},
) {
    var stack by remember { mutableStateOf(listOf<String>()) }
    // 子页切换方向：push 前进（新页自右滑入）/ pop 后退（反向）
    var forward by remember { mutableStateOf(true) }

    fun push(page: String) {
        forward = true
        stack = stack + page
    }

    fun pop() {
        forward = false
        if (stack.isEmpty()) onBack() else stack = stack.dropLast(1)
    }

    // 系统返回键：设置栈内有子页时先退子页（空栈时本处理器禁用 → 交给 RootTabs 路由栈关闭设置页）
    androidx.activity.compose.BackHandler(enabled = stack.isNotEmpty()) { pop() }

    val top = stack.lastOrNull()
    // 根 Box：① 页内覆盖层（OptionSheet / ConfirmDialog / 输入弹窗）与页面同级叠加；
    // ② **必须铺不透明页面底色**——子页转场时新旧两页都在做淡入淡出，若根层透明，
    //    下层路由（我的页/底栏）会从半透明的两页之间透出来（真机抓到的「叠上去」观感）。
    Box(Modifier.fillMaxSize().background(TpTheme.colors.bg)) {
        AnimatedContent(
            targetState = top,
            transitionSpec = {
                // 页内 push 语义：**整屏对向滑动**（新页自右整屏推入、旧页向左整屏退出），两页不交叠
                // （此前 1/3 屏位移 + 淡入淡出会让新旧两页在半途叠在一起，看着像「叠上去」）。
                // 时长曲线与路由推入/退场同令牌：280ms FastOutSlowIn，附 180ms 淡入淡出柔化边缘。
                val dir = if (forward) 1 else -1
                (
                    slideInHorizontally(tween(Motion.ROUTE_ENTER_MS, easing = Motion.EaseInOut)) { dir * it } +
                        fadeIn(tween(Motion.OVERLAY_HINT_MS))
                    ) togetherWith (
                    slideOutHorizontally(tween(Motion.ROUTE_ENTER_MS, easing = Motion.EaseInOut)) { -dir * it } +
                        fadeOut(tween(Motion.OVERLAY_HINT_MS))
                    )
            },
            label = "settingsPageSwitch",
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            when (page) {
                null -> SettingsListPage(onBack = onBack, onOpen = ::push)
                "more" -> SettingsMorePage(
                    onBack = ::pop,
                    onOpenOss = { push("oss") },
                    onReplayOnboarding = onReplayOnboarding,
                )
                "usage" -> UsageHabitsPage(onBack = ::pop)
                "personalized" -> PersonalizedPage(onBack = ::pop, onOpenFont = { push("font") })
                "font" -> FontSizePage(onBack = ::pop)
                "shield" -> ShieldSettingsScreen(onBack = ::pop, onOpenBlacklist = onOpenBlacklist)
                "sign" -> AutoSignSettingsPage(onBack = ::pop)
                "sync" -> SyncSettingsScreen(onBack = ::pop)
                "account" -> AccountManagerScreen(
                    onBack = ::pop,
                    onOpenLogin = onOpenLogin,
                    onExitToTabs = onExitToTabs,
                )
                "meme" -> MemeManagerScreen(onBack = ::pop)
                "oss" -> OssLicensesScreen(onBack = ::pop)
                else -> SettingsPlaceholderPage("设置", "该页面尚未实现", onBack = ::pop)
            }
        }
    }
}

// ---------------------------------------------------------------- 骨架

/** 设置域二级页共用骨架（B9 同步页也用；本域内 public，勿自绘） */
@Composable
fun SettingsScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable (PaddingValues, LazyListState) -> Unit,
) {
    val colors = TpTheme.colors
    val listState = rememberLazyListState()
    val progress by rememberMaterialProgress(listState)

    PageShell(
        progress = progress,
        background = colors.bg,
        bottomBarHeight = 0.dp,
        bottomBarGap = 0.dp,
        topBar = { p, backdrop, materialHeight ->
            TpTopBar(
                progress = p,
                backdrop = backdrop,
                materialHeight = materialHeight,
                title = title,
                leadingIcon = TpIcons.Back,
                onLeading = onBack,
            )
        },
    ) { padding -> content(padding, listState) }
}

/** 设置域列表容器（同上 public；垂直间距 Spacing.md） */
@Composable
fun SettingsList(
    padding: PaddingValues,
    state: LazyListState,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.lg,
            end = Spacing.lg,
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        content()
    }
}

// ---------------------------------------------------------------- 一级页

@Composable
private fun SettingsListPage(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    var showLogout by remember { mutableStateOf(false) }

    SettingsScaffold("软件设置", onBack) { padding, state ->
        // 订阅账号广播（Compose state）：登录 / 切号 / 退出后账号卡即时刷新
        AccountSwitcher.epoch
        SettingsList(padding, state) {
            item {
                // 账号卡（M5 B1：真实头像 + 昵称，点击进账号管理）
                val loggedIn = AuthManager.isLoggedIn
                val name = if (loggedIn) AuthManager.userName.ifEmpty { "贴吧用户" } else "未登录"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgCard, RoundedCornerShape(Radius.card))
                        .tpClickable(RoundedCornerShape(Radius.card)) { onOpen("account") }
                        .padding(Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountAvatar(
                        url = if (loggedIn) AuthManager.avatar else "",
                        name = if (loggedIn) name else "",
                        size = 56.dp,
                    )
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(name, fontSize = fs(18), fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text(
                            if (loggedIn) "已登录账号" else "未登录 / 点击登录",
                            fontSize = fs(13),
                            color = colors.textTertiary,
                        )
                    }
                    androidx.compose.material3.Icon(
                        TpIcons.Chevron,
                        null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            item {
                SettingsCard {
                    SettingsNavRow(TpIcons.Folder, "数据同步", "WebDAV 云盘备份收藏分类与本地表情") { onOpen("sync") }
                    SettingsDivider()
                    SettingsNavRow(TpIcons.Shield, "屏蔽设置", "眼不见心不烦") { onOpen("shield") }
                    SettingsDivider()
                    SettingsNavRow(TpIcons.Gear, "个性化", "文字大小、UI 界面") { onOpen("personalized") }
                    SettingsDivider()
                    SettingsNavRow(TpIcons.Keyboard, "使用习惯", "万般功能不如自己顺手") { onOpen("usage") }
                    SettingsDivider()
                    SettingsNavRow(TpIcons.Bell, "一键签到", "一键签到功能设定") { onOpen("sign") }
                    SettingsDivider()
                    SettingsNavRow(TpIcons.Bookmark, "隐私政策", "我们如何收集与使用您的信息") {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL)))
                        }.onFailure { Toast.makeText(context, "打开失败，请稍后重试", Toast.LENGTH_SHORT).show() }
                    }
                    SettingsDivider()
                    SettingsNavRow(TpIcons.More, "更多", "其他杂项（含诊断日志：遇到卡顿或异常时开启后导出反馈）") { onOpen("more") }
                    SettingsDivider()
                    // 表情管理（A34 双入口的设置侧入口；主入口在 ReplySheet 表情面板齿轮）
                    SettingsNavRow(TpIcons.Face, "表情管理", "管理本地收藏的表情（拖拽排序 / 批量移除）") { onOpen("meme") }
                }
            }

            item {
                SettingsCard {
                    SettingsActionRow("退出登录", danger = true) { showLogout = true }
                }
            }

            item { Spacer(Modifier.height(Spacing.xl)) }
        }
    }

    if (showLogout) {
        ConfirmDialog(
            title = "退出登录",
            message = "退出后需重新登录才能查看关注、收藏等账号数据。\n本机保存的账号记录会保留，可随时在「账号管理」切回。",
            confirmText = "退出",
            onConfirm = {
                showLogout = false
                // 多账号语义（M5 B1）：logout 只回游客态，账号清单与各号 Cookie 保留
                AuthManager.logout()
                AccountSwitcher.notifyAccountChanged()
                SettingsStore.clearAccountScoped()
                Toast.makeText(context, "已退出登录", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showLogout = false },
        )
    }
}

// ---------------------------------------------------------------- 更多

@Composable
private fun SettingsMorePage(
    onBack: () -> Unit,
    /** 开源致谢 → 开源引用与致谢页（OssLicensesScreen，2026-12-18） */
    onOpenOss: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    var diagOn by remember { mutableStateOf(DiagBeacon.enabled) }
    var diagLevel by remember { mutableIntStateOf(if (DiagBeacon.level == DiagLevel.Detailed) 1 else 0) }
    var diagCount by remember { mutableIntStateOf(DiagBeacon.size()) }
    var diagBytes by remember { mutableLongStateOf(DiagBeacon.byteSize()) }
    var crashPending by remember { mutableStateOf("") }
    var diagMsg by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf("") }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun refreshDiag() {
        diagOn = DiagBeacon.enabled
        diagLevel = if (DiagBeacon.level == DiagLevel.Detailed) 1 else 0
        diagCount = DiagBeacon.size()
        diagBytes = DiagBeacon.byteSize()
    }

    fun bytesText(n: Long): String = when {
        n < 1024 -> "$n B"
        n < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f KB", n / 1024.0)
        else -> String.format(java.util.Locale.US, "%.2f MB", n / (1024.0 * 1024.0))
    }

    /** 打开问题反馈：跳 GitHub Issues 新建页，URL 预填设备/版本模板（用户不用手打环境信息），
     *  标题约束为「[Bug] 」开头提示用户补一句现象；正文预置复现步骤/期望/实际占位。
     *  打开前 Toast 提示报障三要素（版本 / 复现步骤 / 诊断日志），引导先开诊断日志复现再导出。
     *  不能直传系统信息给服务端——只把用户可公开的系统版本拼进 URL（不含账号/设备序列号）。 */
    fun openFeedback() {
        val ver = runCatching {
            "${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）"
        }.getOrDefault("未知")
        val model = runCatching { Build.MODEL?.trim().orEmpty() }.getOrDefault("").ifBlank { "未知" }
        val api = runCatching { Build.VERSION.RELEASE.orEmpty() }.getOrDefault("")
        val title = "【请简述问题】"
        val body = """
            ### 问题描述
            （发生了什么？哪一步出的问题？）

            ### 复现步骤
            1. 
            2. 
            3. 

            ### 期望结果 / 实际结果
            期望：
            实际：

            ### 环境信息（自动填充，无需修改）
            - 版本：v$ver
            - 设备：$model（Android $api / API ${Build.VERSION.SDK_INT}）

            ### 诊断日志
            建议先在「设置 → 更多 → 诊断日志」开启采集，复现问题后导出 JSONL，拖入本 Issue 附件。
        """.trimIndent()
        val url = "https://github.com/a307608689-afk/TiebaPura-Android/issues/new" +
            "?title=" + Uri.encode(title) + "&body=" + Uri.encode(body)
        toast("报障请附：①应用版本 ②复现步骤 ③诊断日志（设置→更多→诊断日志导出）")
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            toast("浏览器打开失败，请手动访问 GitHub Issues")
        }
    }

    LaunchedEffect(Unit) {
        refreshDiag()
        crashPending = runCatching { DiagBeacon.readCrashPending() }.getOrDefault("")
    }

    // SAF 导出（CreateDocument("application/json")）：先 peek 不清空，写入成功才 consume
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) {
            toast("已取消导出，日志仍保留")
            refreshDiag()
            return@rememberLauncherForActivityResult
        }
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(pendingExport.toByteArray(Charsets.UTF_8))
            } ?: error("无法写入目标文件")
        }.onSuccess {
            DiagBeacon.consume()
            crashPending = ""
            diagMsg = "已导出（缓冲已清空）：$uri"
            refreshDiag()
            toast("日志已保存，可直接发送给开发者")
        }.onFailure { e ->
            diagMsg = "写入失败（数据已保留）：${e.message.orEmpty()}"
            toast("写入失败，请换个位置重试")
        }
    }

    SettingsScaffold("更多", onBack) { padding, state ->
        SettingsList(padding, state) {
            item {
                // 新手指引 · 重看（B10）：全屏覆盖层重放四步指引（完成回退回设置页；不重置 PRIVACY_AGREED）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                        .tpClickable(RoundedCornerShape(Radius.lg)) { onReplayOnboarding() }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(TpIcons.Bookmark, null, tint = colors.brand, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text("新手指引", fontSize = fs(16), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        Text(
                            "重新播放首次启动的新手指引（含隐私须知与个性化设置）",
                            fontSize = fs(13),
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("重看", fontSize = fs(14), color = colors.textSecondary)
                    Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                }
            }
            item {
                // 开源致谢（2026-12-18）：开源引用与致谢页（随包依赖 + 参考项目 + 协议说明；清单同 NOTICE.md / README）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                        .tpClickable(RoundedCornerShape(Radius.lg)) { onOpenOss() }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(TpIcons.Link, null, tint = colors.brand, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text("开源致谢", fontSize = fs(16), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        Text(
                            "本应用的开源协议与所参考的开源项目清单，点击可在浏览器打开仓库",
                            fontSize = fs(13),
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                }
            }
            item {
                // 问题反馈（2026-12-19）：GitHub Issues 新建页（预填设备/版本/复现步骤模板）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                        .tpClickable(RoundedCornerShape(Radius.lg)) { openFeedback() }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(TpIcons.Send, null, tint = colors.brand, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text("问题反馈", fontSize = fs(16), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        Text(
                            "遇到问题或有建议，到 GitHub Issues 提交（自动填入版本与设备信息，可附诊断日志）",
                            fontSize = fs(13),
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                }
            }
            item {
                Text(
                    "诊断",
                    fontSize = fs(13),
                    color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(start = Spacing.sm, top = Spacing.sm),
                )
            }
            item {
                Column(Modifier.fillMaxWidth().background(colors.bgCard, RoundedCornerShape(Radius.lg))) {
                    // 诊断日志开关
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md, bottom = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        Icon(TpIcons.More, null, tint = colors.brand, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text("诊断日志", fontSize = fs(16), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text(
                                "开启后记录性能与异常数据，复现问题后导出给开发者；30 分钟自动关闭",
                                fontSize = fs(12),
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Switch(
                            checked = diagOn,
                            onCheckedChange = { v ->
                                diagOn = v
                                DiagBeacon.setEnabled(v)
                                refreshDiag()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.brand,
                            ),
                        )
                    }
                    // 采集级别：标准 / 详细（内联点选；保留已有数据只改后续上限）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Text("采集级别", fontSize = fs(14), color = colors.textPrimary, modifier = Modifier.weight(1f))
                        Text(
                            "标准",
                            fontSize = fs(13),
                            fontWeight = if (diagLevel == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (diagLevel == 0) colors.brand else colors.textSecondary,
                            modifier = Modifier
                                .tpClickable(RoundedCornerShape(8.dp)) {
                                    diagLevel = 0
                                    DiagBeacon.setLevel(DiagLevel.Standard)
                                    refreshDiag()
                                }
                                .padding(horizontal = Spacing.sm, vertical = 4.dp),
                        )
                        Text(
                            "详细",
                            fontSize = fs(13),
                            fontWeight = if (diagLevel == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (diagLevel == 1) colors.brand else colors.textSecondary,
                            modifier = Modifier
                                .tpClickable(RoundedCornerShape(8.dp)) {
                                    diagLevel = 1
                                    DiagBeacon.setLevel(DiagLevel.Detailed)
                                    refreshDiag()
                                }
                                .padding(horizontal = Spacing.sm, vertical = 4.dp),
                        )
                    }
                    // 状态行
                    Text(
                        "已记录 $diagCount 条 · ${bytesText(diagBytes)}${if (diagOn) "" else " · 未开启"}",
                        fontSize = fs(12),
                        color = colors.textTertiary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.xs),
                    )
                    // 上次异常退出提示
                    if (crashPending.isNotEmpty()) {
                        Text(
                            "⚠ 检测到上次异常退出（$crashPending），建议导出日志后反馈",
                            fontSize = fs(12),
                            color = colors.brand,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.xs),
                        )
                    }
                    // 操作：导出 / 清除
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .background(colors.brand, RoundedCornerShape(22.dp))
                                .tpClickable(RoundedCornerShape(22.dp)) {
                                    val content = DiagBeacon.peekJsonl()
                                    if (content.isEmpty()) {
                                        toast("暂无日志：请确认开关已开启，操作复现问题后再导出")
                                    } else {
                                        pendingExport = content
                                        runCatching { exportLauncher.launch(DiagBeacon.suggestFileName()) }
                                            .onFailure { toast("导出失败，请稍后重试") }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("导出日志", fontSize = fs(14), fontWeight = FontWeight.Medium, color = Color.White)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .background(colors.bgSurface, RoundedCornerShape(22.dp))
                                .tpClickable(RoundedCornerShape(22.dp)) { showClearConfirm = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("清除", fontSize = fs(14), fontWeight = FontWeight.Medium, color = colors.textSecondary)
                        }
                    }
                    if (diagMsg.isNotEmpty()) {
                        Text(
                            diagMsg,
                            fontSize = fs(11),
                            color = colors.textTertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(Spacing.xl)) }
        }
    }

    // 清除日志保留确认（B6）
    if (showClearConfirm) {
        ConfirmDialog(
            title = "清除日志",
            message = "确定清除已记录的全部诊断日志吗？",
            confirmText = "清除",
            danger = true,
            onConfirm = {
                showClearConfirm = false
                DiagBeacon.clear()
                DiagBeacon.clearCrashPending()
                crashPending = ""
                diagMsg = ""
                refreshDiag()
                toast("已清除诊断日志")
            },
            onDismiss = { showClearConfirm = false },
        )
    }
}

// ---------------------------------------------------------------- 使用习惯

@Composable
private fun UsageHabitsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val form = rememberFormFactor()
    val activity = context as? Activity
    var forumSort by remember { mutableStateOf(SettingsStore.forumDefaultSort()) }
    var onlyFollow by remember { mutableStateOf(SettingsStore.onlyFollowForums()) }
    var original by remember { mutableStateOf(SettingsStore.imageOriginal()) }
    var originalWifi by remember { mutableStateOf(SettingsStore.imageOriginalWifiOnly()) }
    var noticeOff by remember { mutableStateOf(SettingsStore.replyNoticeOff()) }
    var interval by remember { mutableIntStateOf(SettingsStore.replyIntervalSeconds()) }
    var autoRotate by remember { mutableStateOf(SettingsStore.autoRotate()) }
    var showSort by remember { mutableStateOf(false) }

    // 「关闭自动旋转」实际下发：仅阔直屏直板显示与生效（对齐上游 isWideBarFlatDevice 闸门）
    fun applyOrientation(enabled: Boolean) {
        if (!form.isWideBarFlatDevice) return
        activity?.requestedOrientation = if (enabled) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    LaunchedEffect(form.isWideBarFlatDevice) { applyOrientation(autoRotate) }

    SettingsScaffold("使用习惯", onBack) { padding, state ->
        SettingsList(padding, state) {
            item {
                SettingsCard {
                    SettingsSwitchRow(
                        title = "仅推荐关注的吧",
                        subtitle = "首页推荐仅显示关注吧的帖子",
                        checked = onlyFollow,
                        icon = TpIcons.Home,
                    ) { v ->
                        onlyFollow = v
                        SettingsStore.setOnlyFollowForums(v)
                    }
                    SettingsDivider()
                    SettingsValueRow(
                        title = "吧主页默认进入界面",
                        subtitle = "选择进入吧主页时默认显示的排序",
                        value = if (forumSort == 1) "最新" else "热门",
                        icon = TpIcons.Sort,
                    ) { showSort = true }
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "默认显示原图",
                        subtitle = "打开大图时加载未压缩原图，更清晰但更耗流量",
                        checked = original,
                        icon = TpIcons.Picture,
                    ) { v ->
                        original = v
                        SettingsStore.setImageOriginal(v)
                    }
                    if (original) {
                        SettingsDivider()
                        SettingsSwitchRow(
                            title = "仅 WiFi 下显示原图",
                            subtitle = "移动数据下自动回落省流档，避免流量消耗",
                            checked = originalWifi,
                            icon = TpIcons.Wifi,
                        ) { v ->
                            originalWifi = v
                            SettingsStore.setImageOriginalWifiOnly(v)
                        }
                    }
                }
            }
            item {
                SettingsCard {
                    SettingsSwitchRow(
                        title = "回复/发帖风险提醒",
                        subtitle = "每次点「回复」或「发帖」时先弹第三方协议封号风险提醒",
                        checked = !noticeOff,
                        icon = TpIcons.Shield,
                    ) { on ->
                        noticeOff = !on
                        SettingsStore.setReplyNoticeOff(!on)
                    }
                    SettingsDivider()
                    SettingsValueRow(
                        title = "回复发送间隔",
                        subtitle = "连续回帖的最小间隔，正常单条回复无感（防封建议）",
                        value = if (interval == 0) "关闭" else "$interval 秒",
                        icon = TpIcons.Clock,
                    ) {
                        interval = when (interval) {
                            8 -> 15
                            15 -> 0
                            else -> 8
                        }
                        SettingsStore.setReplyIntervalSeconds(interval)
                        // WriteGuard.intervalMs() 动态读 SettingsStore → 下一次发布立即生效
                        Toast.makeText(
                            context,
                            if (interval == 0) "已关闭发送间隔（仍保留风控冷却）" else "回复间隔已设为 $interval 秒",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                    if (form.isWideBarFlatDevice) {
                        SettingsDivider()
                        SettingsSwitchRow(
                            title = "关闭自动旋转",
                            subtitle = "开启后固定竖屏，不再自动转为横屏",
                            checked = !autoRotate,
                            icon = TpIcons.Refresh,
                        ) { fixed ->
                            autoRotate = !fixed
                            SettingsStore.setAutoRotate(!fixed)
                            applyOrientation(autoRotate)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(Spacing.xl)) }
        }
    }

    if (showSort) {
        OptionSheet(
            title = "吧主页默认进入界面",
            options = listOf(
                "热门" to "吧主页打开先显示热门排序",
                "最新" to "吧主页打开先显示最新排序",
            ),
            selectedIndex = forumSort,
            onSelect = { idx ->
                forumSort = if (idx == 1) 1 else 0
                SettingsStore.setForumDefaultSort(forumSort)
            },
            onDismiss = { showSort = false },
        )
    }
}

// ---------------------------------------------------------------- 个性化（例外几何 18 / 20）

@Composable
private fun PersonalizedPage(onBack: () -> Unit, onOpenFont: () -> Unit) {
    val colors = TpTheme.colors
    var dark by remember { mutableStateOf(SettingsStore.darkMode()) }
    var followSystem by remember { mutableStateOf(SettingsStore.followSystemDark()) }
    var columnMode by remember { mutableIntStateOf(SettingsStore.columnMode()) }
    var immersive by remember { mutableStateOf(SettingsStore.immersiveRead()) }
    var immersiveExtra by remember { mutableStateOf(SettingsStore.immersiveReadExtra()) }
    var tabletReplySingle by remember { mutableStateOf(SettingsStore.tabletReplySingleColumn()) }
    val form = rememberFormFactor()
    var showColumn by remember { mutableStateOf(false) }

    // 手动深色：触动即自动关闭「跟随系统」（双开关互斥）
    fun applyManualDark(v: Boolean) {
        dark = v
        followSystem = false
        DarkSwitch.apply(v)
    }

    // 跟随系统：开启立即跟随系统（手动档归零）；关闭后由手动档接管
    fun applyFollowSystem(v: Boolean) {
        followSystem = v
        if (v) dark = false
        DarkSwitch.applyFollowSystem(v)
    }

    SettingsScaffold("个性化", onBack) { padding, state ->
        SettingsList(padding, state) {
            // 1. 字体大小（A 方框图标）
            item {
                PersonalizedRow(
                    leading = {
                        Box(
                            Modifier.size(24.dp).border(2.dp, colors.textPrimary, RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("A", fontSize = fs(15), fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        }
                    },
                    title = "字体大小",
                    trailing = { Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp)) },
                    onClick = onOpenFont,
                )
            }
            // 2. 深色模式（手动开关）
            item {
                PersonalizedRow(
                    leading = { Icon(TpIcons.Moon, null, tint = colors.textPrimary, modifier = Modifier.size(22.dp)) },
                    title = "深色模式",
                    trailing = {
                        Switch(
                            checked = dark,
                            onCheckedChange = { v -> if (v != dark) applyManualDark(v) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.brand),
                        )
                    },
                    onClick = { applyManualDark(!dark) },
                )
            }
            // 3. 跟随系统深色模式
            item {
                PersonalizedRow(
                    leading = { Icon(TpIcons.Sun, null, tint = colors.textPrimary, modifier = Modifier.size(22.dp)) },
                    title = "跟随系统深色模式",
                    trailing = {
                        Switch(
                            checked = followSystem,
                            onCheckedChange = { v -> if (v != followSystem) applyFollowSystem(v) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.brand),
                        )
                    },
                    onClick = { applyFollowSystem(!followSystem) },
                )
            }
            // 4. 列数调整（0 自动 / 1 竖2横3 / 2 竖3横4）
            item {
                PersonalizedRow(
                    leading = { Icon(TpIcons.Grid, null, tint = colors.textPrimary, modifier = Modifier.size(22.dp)) },
                    title = "列数调整",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                when (columnMode) {
                                    1 -> "竖 2 · 横 3"
                                    2 -> "竖 3 · 横 4"
                                    else -> "自动"
                                },
                                fontSize = fs(14),
                                color = colors.textSecondary,
                            )
                            Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                        }
                    },
                    onClick = { showColumn = true },
                )
            }
            // 5. 帖子沉浸式阅读
            item {
                PersonalizedRow(
                    leading = { Icon(TpIcons.Bookmark, null, tint = colors.textPrimary, modifier = Modifier.size(22.dp)) },
                    title = "帖子沉浸式阅读",
                    subtitle = "向下滑动时自动隐藏帖子顶栏与底栏，向上滑动或回到顶部重新出现",
                    trailing = {
                        Switch(
                            checked = immersive,
                            onCheckedChange = { v ->
                                immersive = v
                                SettingsStore.setImmersiveRead(v)
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.brand),
                        )
                    },
                    onClick = {
                        immersive = !immersive
                        SettingsStore.setImmersiveRead(immersive)
                    },
                )
            }
            // 6. 沉浸式阅读补全
            item {
                PersonalizedRow(
                    leading = { Icon(TpIcons.Star, null, tint = colors.textPrimary, modifier = Modifier.size(22.dp)) },
                    title = "沉浸式阅读补全",
                    subtitle = "让更多地方会自动隐藏顶栏和底栏",
                    trailing = {
                        Switch(
                            checked = immersiveExtra,
                            onCheckedChange = { v ->
                                immersiveExtra = v
                                SettingsStore.setImmersiveReadExtra(v)
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.brand),
                        )
                    },
                    onClick = {
                        immersiveExtra = !immersiveExtra
                        SettingsStore.setImmersiveReadExtra(immersiveExtra)
                    },
                )
            }
            // 7. 平板帖子回复单列（仅平板 / 折叠屏显示；折叠展开态生效）
            if (form.isWideFormDevice) {
                item {
                    PersonalizedRow(
                        leading = { Icon(TpIcons.Sort, null, tint = colors.textPrimary, modifier = Modifier.size(22.dp)) },
                        title = "平板帖子回复单列",
                        subtitle = "打开后，平板与折叠屏展开时帖子回复区变为单列；横屏分栏时主楼与回复区各占一半",
                        trailing = {
                            Switch(
                                checked = tabletReplySingle,
                                onCheckedChange = { v ->
                                    tabletReplySingle = v
                                    ReplyLayoutSwitch.apply(v)
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.brand),
                            )
                        },
                        onClick = {
                            tabletReplySingle = !tabletReplySingle
                            ReplyLayoutSwitch.apply(tabletReplySingle)
                        },
                    )
                }
            }
            item { Spacer(Modifier.height(Spacing.xl)) }
        }
    }

    if (showColumn) {
        OptionSheet(
            title = "列数调整",
            options = listOf(
                "自动" to "按设备与横竖屏自动适配",
                "竖 2 · 横 3" to "竖屏 2 列 · 横屏 3 列",
                "竖 3 · 横 4" to "竖屏 3 列 · 横屏 4 列",
            ),
            selectedIndex = columnMode,
            onSelect = { idx ->
                columnMode = idx
                SettingsStore.setColumnMode(columnMode)
            },
            onDismiss = { showColumn = false },
        )
    }
}

/** 个性化页行（例外几何 18/20：图标 22 / 标题 18 Medium / 副标 12 / 独立卡片）；「回复不再提示」已移除（统一在使用习惯） */
@Composable
private fun PersonalizedRow(
    leading: @Composable () -> Unit,
    title: String,
    subtitle: String = "",
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = TpTheme.colors
    val base = Modifier
        .fillMaxWidth()
        .background(colors.bgCard, RoundedCornerShape(Radius.lg))
    val rowModifier = if (onClick != null) {
        base.tpClickable(RoundedCornerShape(Radius.lg)) { onClick() }
    } else {
        base
    }
    Row(
        modifier = rowModifier.padding(horizontal = Spacing.lg, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        leading()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                fontSize = fs(18),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
            )
            if (subtitle.isNotEmpty()) {
                Text(subtitle, fontSize = fs(12), color = colors.textSecondary)
            }
        }
        trailing?.invoke()
    }
}

// ---------------------------------------------------------------- 字号页

@Composable
private fun FontSizePage(onBack: () -> Unit) {
    val colors = TpTheme.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var level by remember { mutableIntStateOf(SettingsStore.fontSizeLevel()) }
    val dragX = remember { Animatable(0f) }
    val slopPx = with(density) { 10.dp.toPx() }
    val thresholdPx = with(density) { 40.dp.toPx() }
    val maxDragPx = with(density) { 140.dp.toPx() }
    val easeInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

    fun applyLevel(target: Int) {
        val lv = target.coerceIn(0, 5)
        // 无条件落盘（点击与整页手势切档同口径，对齐上游 FontSizeManager.setLevel）
        FontSizeSwitch.apply(lv)
        level = lv
    }

    val listState = rememberLazyListState()
    val progress by rememberMaterialProgress(listState)

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 整页左右滑切档：向右滑减小、向左滑增大；|dx| > 40dp 判定切档，圆点 Row 跟手平移后 300ms 回弹。
            // 纵向为主时立即让位给 LazyColumn 滚动（不消费事件）。
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var horiz = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val c = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!horiz) {
                            val dx = c.position.x - down.position.x
                            val dy = c.position.y - down.position.y
                            if (abs(dx) > slopPx && abs(dx) > abs(dy)) {
                                horiz = true
                            } else if (abs(dy) > slopPx) {
                                break
                            }
                        }
                        if (horiz) {
                            c.consume()
                            val clamped = (c.position.x - down.position.x).coerceIn(-maxDragPx, maxDragPx)
                            scope.launch { dragX.snapTo(clamped) }
                        }
                        if (!c.pressed) break
                    }
                    if (horiz) {
                        val dx = dragX.value
                        val target = when {
                            dx > thresholdPx -> level - 1
                            dx < -thresholdPx -> level + 1
                            else -> level
                        }.coerceIn(0, 5)
                        scope.launch { dragX.animateTo(0f, tween(300, easing = easeInOut)) }
                        applyLevel(target)
                    }
                }
            },
    ) {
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
                    title = "字体大小",
                    leadingIcon = TpIcons.Back,
                    onLeading = onBack,
                )
            },
        ) { padding ->
            val contentTop = padding.calculateTopPadding()
            Column(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = contentTop + Spacing.sm,
                        bottom = Spacing.xl,
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            // 蓝色提示气泡
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.85f)
                                    .background(colors.brand, RoundedCornerShape(Radius.lg))
                                    .padding(Spacing.lg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "怎么调节应用内的字体大小呢？",
                                    fontSize = fs(17),
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            Spacer(Modifier.height(Spacing.md))
                            Spacer(Modifier.height(Spacing.xl * 2))
                            Text(
                                "尝试着调节下方的控制条吧，可以在这里即时预览字体大小。",
                                fontSize = fs(16),
                                color = colors.textPrimary,
                                lineHeight = fs(26),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(Spacing.xl))
                            // 字体大小预览样本区（随档位实时缩放）
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                                    .border(0.5.dp, colors.divider, RoundedCornerShape(Radius.lg))
                                    .padding(Spacing.lg),
                                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                            ) {
                                Text("字体大小预览", fontSize = fs(13), fontWeight = FontWeight.Medium, color = colors.textTertiary)
                                Text("标题 · 这是一行一级标题文字", fontSize = fs(24), fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                Text(
                                    "副标题 · 这是一行二级标题文字",
                                    fontSize = fs(20),
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary,
                                    lineHeight = fs(28),
                                )
                                Text(
                                    "正文 · 调节下方控制条，这里的示例文字会随档位实时变化，方便对比不同字号下的阅读效果。",
                                    fontSize = fs(16),
                                    color = colors.textSecondary,
                                    lineHeight = fs(26),
                                )
                                Text("辅助文字 · 极小档位下的小字也能清晰阅读", fontSize = fs(13), color = colors.textTertiary)
                            }
                            Spacer(Modifier.height(Spacing.xl))
                        }
                    }
                }
                // 底部 6 档控制条（固定底部；6 档圆点等分，选中 22 / 未选 14）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md, bottom = Spacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(FONT_LABELS[level], fontSize = fs(18), fontWeight = FontWeight.Bold, color = colors.brand)
                    Spacer(Modifier.height(Spacing.lg))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset { IntOffset(dragX.value.roundToInt(), 0) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (i in FONT_LEVEL_SCALES.indices) {
                            val selected = i == level
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(if (selected) 22.dp else 14.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) colors.brand else colors.textTertiary)
                                        .tpClickable(CircleShape) { applyLevel(i) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 占位页

@Composable
private fun SettingsPlaceholderPage(title: String, hint: String, onBack: () -> Unit) {
    val colors = TpTheme.colors
    SettingsScaffold(title, onBack) { padding, state ->
        SettingsList(padding, state) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .background(colors.bgCard, RoundedCornerShape(Radius.card)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("施工中", fontSize = fs(16), fontWeight = FontWeight.Medium, color = colors.textSecondary)
                        Spacer(Modifier.height(4.dp))
                        Text(hint, fontSize = fs(13), color = colors.textTertiary)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 一键签到设置

@Composable
private fun AutoSignSettingsPage(onBack: () -> Unit) {
    var slowMode by remember { mutableStateOf(SettingsStore.autoSignSlowMode()) }
    var useOfficial by remember { mutableStateOf(SettingsStore.autoSignUseOfficial()) }

    SettingsScaffold("一键签到", onBack) { padding, state ->
        SettingsList(padding, state) {
            item {
                SettingsCard {
                    SettingsSwitchRow(
                        title = "慢速模式",
                        subtitle = "逐吧签到间隔随机 3.5~8 秒，降低被风控概率",
                        checked = slowMode,
                    ) { v ->
                        slowMode = v
                        SettingsStore.setAutoSignSlowMode(v)
                    }
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "使用官方一键签到",
                        subtitle = "先用官方批量签到，未完成的吧再逐吧签到兜底",
                        checked = useOfficial,
                    ) { v ->
                        useOfficial = v
                        SettingsStore.setAutoSignUseOfficial(v)
                    }
                }
            }
            item {
                SettingsStatusRow("入口：进吧页顶部一键签到钮；签到按北京时间 0 点重置")
            }
            item { Spacer(Modifier.height(Spacing.xl)) }
        }
    }
}


