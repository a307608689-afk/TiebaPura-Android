package com.tiebapura.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.tiebapura.app.data.auth.AccountSwitcher
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.diag.DiagBeacon
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.repository.FollowForum
import com.tiebapura.app.data.repository.FollowForumRepository
import com.tiebapura.app.data.repository.FollowPage
import com.tiebapura.app.data.repository.ForumItem
import com.tiebapura.app.data.repository.ForumSearchRepository
import com.tiebapura.app.data.repository.ForumSearchResult
import com.tiebapura.app.data.proto.FrsPageResponse
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.data.image.TiebaAvatars
import com.tiebapura.app.data.proto.PbContent
import com.tiebapura.app.data.proto.PbFloorResponse
import com.tiebapura.app.data.repository.FloorRepository
import com.tiebapura.app.data.proto.PbPageResponse
import com.tiebapura.app.data.proto.PbPost
import com.tiebapura.app.data.proto.PbSubPost
import com.tiebapura.app.data.proto.PbThread
import com.tiebapura.app.data.proto.PbUser
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.ui.component.AvatarPlaceholder
import com.tiebapura.app.ui.component.TiebaImageUrls
import com.tiebapura.app.ui.component.TpAsyncImage
import com.tiebapura.app.ui.component.FeedImagePreviewHost
import com.tiebapura.app.ui.component.TpBottomBar
import com.tiebapura.app.ui.component.TpTopBar
import com.tiebapura.app.ui.page.ForumsScreen
import com.tiebapura.app.ui.page.HomeScreen
import com.tiebapura.app.ui.page.MineScreen
import com.tiebapura.app.ui.page.GoodCategoryScreen
import com.tiebapura.app.ui.page.ThreadListScreen
import com.tiebapura.app.ui.page.ComposeTarget
import com.tiebapura.app.ui.page.ComposeThreadScreen
import com.tiebapura.app.ui.page.SubPostDetailScreen
import com.tiebapura.app.ui.page.SubPostDetailTarget
import com.tiebapura.app.ui.page.ThreadDetailScreen
import com.tiebapura.app.ui.page.ThreadOpenTarget
import com.tiebapura.app.ui.page.AccountManagerScreen
import com.tiebapura.app.ui.page.BlacklistManagerScreen
import com.tiebapura.app.ui.page.FollowListScreen
import com.tiebapura.app.ui.page.MessagesScreen
import com.tiebapura.app.ui.page.MemeManagerScreen
import com.tiebapura.app.ui.page.OnboardingScreen
import com.tiebapura.app.ui.page.PRIVACY_POLICY_VERSION
import com.tiebapura.app.ui.page.PrivacyGateScreen
import com.tiebapura.app.ui.page.PersonalContentScreen
import com.tiebapura.app.ui.page.SearchScreen
import com.tiebapura.app.ui.page.SettingsHomeScreen
import com.tiebapura.app.ui.page.UserProfileScreen
import com.tiebapura.app.ui.page.FavoriteScreen
import com.tiebapura.app.data.repository.FrsRepository
import com.tiebapura.app.ui.LoginScreen
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.theme.BottomShade
import com.tiebapura.app.ui.theme.GlassCapabilities
import com.tiebapura.app.ui.theme.GlassCapsule
import com.tiebapura.app.ui.theme.GlassEdge
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import com.tiebapura.app.ui.theme.tpClickableCard
import com.tiebapura.app.ui.theme.rememberAppDark
import kotlinx.coroutines.launch

/**
 * M1 探针：网络基座（游客态搜吧）+ 登录态（WebView 抓 Cookie）+ 需登录端点（我关注的吧）。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // 所有全局存储/仓库初始化已统一收口到 TiebaApp.onCreate（M5 B0）
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            TpTheme(dark = rememberAppDark()) {
                // M5 B10 首帧分流：未走完新手指引 → Onboarding；指引完成但隐私版本落后 → 隐私闸门；
                // 其余 → 主界面（重放入口以全屏覆盖层叠加在 RootTabs 之上，不销毁既有会话状态）。
                var onboardDone by remember { mutableStateOf(SettingsStore.onboardingDone()) }
                // key(onboardDone)：首启指引第 1 步已写入隐私版本，走完指引后需重读（否则闸门误拦）
                var privacyOk by remember(onboardDone) { mutableStateOf(SettingsStore.privacyAgreed() == PRIVACY_POLICY_VERSION) }
                when {
                    !onboardDone -> OnboardingScreen(onFinish = { onboardDone = true })
                    !privacyOk -> PrivacyGateScreen(
                        onAgree = {
                            SettingsStore.setPrivacyAgreed(PRIVACY_POLICY_VERSION)
                            privacyOk = true
                        },
                        onReject = { finishAffinity() },
                    )
                    else -> RootTabs()
                }
            }
        }
        // §DIAG：帧采样绑定窗口（开启诊断时启动，关闭时无开销）
        DiagBeacon.attachWindow(window)
    }

    override fun onDestroy() {
        DiagBeacon.detachWindow(window)
        super.onDestroy()
    }
}

/** 顶层路由（M5 B0 单一返回栈）：push 入栈，返回键只关栈顶 */
private sealed interface TopRoute {
    data class ThreadList(val forumName: String) : TopRoute
    data class GoodCategory(val forumName: String) : TopRoute
    data class Detail(val target: ThreadOpenTarget) : TopRoute
    data class SubPost(val target: SubPostDetailTarget) : TopRoute
    data class Compose(val target: ComposeTarget) : TopRoute
    data class Personal(val mode: String) : TopRoute
    data class UserProfile(val userId: String, val userName: String) : TopRoute
    data object FollowList : TopRoute
    data object Blacklist : TopRoute
    data object Search : TopRoute
    data object Settings : TopRoute
    data object AccountManager : TopRoute
    data object Probe : TopRoute
    data object Login : TopRoute
    /** 本地表情管理（B8）：ReplySheet 表情面板齿轮入口（盖在详情/楼中楼之上） */
    data object MemeManager : TopRoute
}

@Composable
private fun RootTabs() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var reloadKey by remember { mutableStateOf(0) }
    // 顶层路由栈（后进在上）：替代原先 8 个独立路由 state + 手排优先级的 BackHandler 链
    var routes by remember { mutableStateOf<List<TopRoute>>(emptyList()) }
    // 收藏页：编辑态/沉浸式阅读补全隐藏全局底栏（对齐上游 favEditing / mainBarImmersiveHidden）+ 无感刷新 tick
    var favEditing by remember { mutableStateOf(false) }
    var favImmersiveHidden by remember { mutableStateOf(false) }
    var favEnterTick by remember { mutableStateOf(0) }
    // 首页无感重载 tick（重复点底栏「首页」= 回顶 + 按当前 feed 刷新，对齐鸿蒙 homeRetapRequest）
    var homeRetapTick by remember { mutableStateOf(0) }
    // 账号变化广播（登录 / 登出 / 切号 / 移除）：Tab 页按 epoch 重建并重载（M5 B1）
    val accountEpoch = AccountSwitcher.epoch

    // B10 新手指引重放：设置更多页入口 → 全屏覆盖层（完成回退到设置栈原位，会话状态不销毁）
    var replayOnboarding by remember { mutableStateOf(false) }

    // §DIAG：Tab 场景进入/离开（当前激活 Tab 切换时成对记录）
    DisposableEffect(tab) {
        val page = when (tab) {
            0 -> "HomeTab"
            1 -> "ForumsTab"
            2 -> "FavoriteTab"
            3 -> "MessagesTab"
            else -> "MineTab"
        }
        DiagBeacon.scene("enter", "page=$page")
        onDispose { DiagBeacon.scene("leave", "page=$page") }
    }

    // 「关闭自动旋转」（仅阔直屏直板生效，M5 B6）：冷启动恢复 requestedOrientation
    val rootForm = com.tiebapura.app.ui.theme.rememberFormFactor()
    val rootActivity = ctx as? android.app.Activity
    LaunchedEffect(rootForm.isWideBarFlatDevice) {
        if (rootForm.isWideBarFlatDevice && rootActivity != null) {
            rootActivity.requestedOrientation = if (com.tiebapura.app.data.SettingsStore.autoRotate()) {
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }

    fun tip(msg: String) {
        android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun pushRoute(route: TopRoute) {
        routes = routes + route
    }

    /** 关闭第一个匹配的路由及其上方所有路由（如关详情会连带关掉其上的楼中楼） */
    fun closeRoute(predicate: (TopRoute) -> Boolean) {
        val idx = routes.indexOfLast(predicate)
        if (idx >= 0) routes = routes.take(idx)
    }

    fun closeTopRoute() {
        if (routes.isNotEmpty()) routes = routes.dropLast(1)
    }

    // 路由层 z 序：**必须严格按返回栈顺序单调递增**（后进永远在上）。
    // 各路由有静态基准 z（沿用历史层级），但「从详情/楼中楼等高层路由推入低基准路由」
    // （如详情作者 → 用户主页，静态基准 3f < 详情 4.5f）若直接用基准会被压在下面看不见，
    // 所以按栈顺序逐个 max(基准, 前一个 + 0.1f) 递推。
    fun staticZ(route: TopRoute): Float = when (route) {
        is TopRoute.ThreadList -> 3f
        is TopRoute.GoodCategory -> 4f
        is TopRoute.Detail -> 4.5f
        is TopRoute.SubPost -> 4.7f
        is TopRoute.Compose -> 4.8f
        is TopRoute.Personal -> 3f
        is TopRoute.UserProfile -> 3f
        TopRoute.FollowList -> 3f
        TopRoute.Blacklist -> 3f
        TopRoute.Search -> 3f
        TopRoute.Settings -> 3f
        TopRoute.AccountManager -> 3f
        TopRoute.Probe -> 3f
        TopRoute.Login -> 5f
        TopRoute.MemeManager -> 3.3f
    }

    fun routeZ(route: TopRoute): Float {
        var z = 0f
        var found = -1f
        for (r in routes) {
            z = maxOf(staticZ(r), z + 0.1f)
            // 同类路由取**最后一次**入栈的层级（各层只渲染 lastOrNull 那一实例）
            if (r::class == route::class) found = z
        }
        if (found >= 0f) return found
        // 路由已出栈（退场动画中）：压在剩余路由之上，避免退场页被剩余页盖掉
        return maxOf(staticZ(route), z + 0.1f)
    }

    // 统一系统返回键：只关栈顶；路由退场锁保留——第一次返回触发退场动画（280ms），
    // 动画期间再按返回**只吞不透**（否则路由 state 已清、BackHandler 全 disabled，系统返回直达桌面）。
    // 子级（详情预览/图墙/回复面板/楼中楼/发帖/设置子页/浮层）在后注册的 BackHandler 优先于这里。
    var routeLock by remember { mutableStateOf(false) }
    LaunchedEffect(routeLock) {
        if (routeLock) {
            kotlinx.coroutines.delay(400)
            routeLock = false
        }
    }
    fun guarded(close: () -> Unit) {
        if (!routeLock) {
            routeLock = true
            close()
        }
    }
    androidx.activity.compose.BackHandler(enabled = routes.isNotEmpty() || routeLock) {
        if (!routeLock) guarded { closeTopRoute() }
    }
    // 派生各路由当前值（稳定值供 RouteOverlay 渲染；出栈时 RouteOverlay 内部 frozen 保留退场内容）
    val threadListRoute = routes.lastOrNull { it is TopRoute.ThreadList } as? TopRoute.ThreadList
    val goodCategoryRoute =
        if (threadListRoute != null) routes.lastOrNull { it is TopRoute.GoodCategory } as? TopRoute.GoodCategory else null
    val detailRoute = routes.lastOrNull { it is TopRoute.Detail } as? TopRoute.Detail
    val subPostRoute = routes.lastOrNull { it is TopRoute.SubPost } as? TopRoute.SubPost
    val composeRoute = routes.lastOrNull { it is TopRoute.Compose } as? TopRoute.Compose
    val settingsOpen = routes.any { it is TopRoute.Settings }
    val accountManagerOpen = routes.any { it is TopRoute.AccountManager }
    val personalRoute = routes.lastOrNull { it is TopRoute.Personal } as? TopRoute.Personal
    val userProfileRoute = routes.lastOrNull { it is TopRoute.UserProfile } as? TopRoute.UserProfile
    val followListOpen = routes.any { it is TopRoute.FollowList }
    val blacklistOpen = routes.any { it is TopRoute.Blacklist }
    val searchOpen = routes.any { it is TopRoute.Search }
    val probeOpen = routes.any { it is TopRoute.Probe }
    val loginOpen = routes.any { it is TopRoute.Login }
    val memeOpen = routes.any { it is TopRoute.MemeManager }

    // ---- Tab 平移结构 + 底栏（常驻渲染：路由层全屏不透明背景盖住它们，转场期间底栏零闪现） ----

    // ---------------- F-198：底部 Tab 对向平移过场 ----------------
    // 鸿蒙 Index.switchTab：dir = index > selected ? 1 : -1；新页初始 ±100%，旧页 0；
    // animateTo(320, spring) 归位 in=0 / out=∓100%；420ms 后卸载退场页；animLock 防连点。
    val widthPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx()
    }
    var prevTab by remember { mutableStateOf(-1) }
    var animLock by remember { mutableStateOf(false) }
    var inOffset by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var outOffset by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val switchScope = rememberCoroutineScope()

    val switchTab: (Int) -> Unit = { index ->
        if (index == tab) {
            // 重复点当前 Tab：收藏 Tab 触发无感刷新；首页 Tab 触发回顶 + 整页刷新当前 feed
            // （对齐上游 Index.switchTab：homeRetapRequest / notifyFavoriteEnter）
            if (index == 2) favEnterTick++
            if (index == 0) homeRetapTick++
        } else if (!animLock) {
            if (index == 2) favEnterTick++
            // 切离收藏 Tab：复位编辑态（底栏恢复）；切 Tab 一律复位沉浸隐藏态
            if (index != 2) favEditing = false
            favImmersiveHidden = false
            val dir = if (index > tab) 1f else -1f
            animLock = true
            prevTab = tab
            tab = index
            inOffset = dir * 100f
            outOffset = 0f
            switchScope.launch {
                androidx.compose.animation.core.Animatable(0f).animateTo(
                    targetValue = 1f,
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 320,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                ) {
                    inOffset = dir * 100f * (1f - value)
                    outOffset = -dir * 100f * value
                }
                kotlinx.coroutines.delay(100) // 与鸿蒙一致：420ms 后收口
                prevTab = -1
                inOffset = 0f
                outOffset = 0f
                animLock = false
            }
        }
    }

    // 底栏固定层：**根层自建录制层**（录制 Tab 页面整棵子树；底栏在其外采样，不会自引用递归）。
    // 不再依赖各 Tab 页 PageShell 回传的 backdrop：重建型 Tab（进吧/收藏/消息/我的）切走销毁、
    // 切回重建时，入场平移动画期间其图层坐标漂移，导致底栏玻璃采样内容横向错位（进吧页实锤）。
    // 根层录制层始终稳定挂载在页面容器上，采样坐标永不漂移；页面顶栏仍采样各页自己的 PageShell 层。
    val rootBackdropBg = com.tiebapura.app.ui.theme.TpTheme.colors.bg
    val rootBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop(onDraw = {
        drawRect(rootBackdropBg)
        drawContent()
    })
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // 「我的」页入口回调（个人内容 / 关注列表 / 用户主页分别随 B2 / B3b / B3a 接入，先占位提示）
    val openAccountManager: () -> Unit = { pushRoute(TopRoute.AccountManager) }
    val openMyProfile: (String, String) -> Unit = { uid, name ->
        if (uid.isEmpty()) tip("用户信息暂不可用") else pushRoute(TopRoute.UserProfile(uid, name))
    }
    val openPersonal: (String) -> Unit = { mode -> pushRoute(TopRoute.Personal(mode)) }
    val openSearch: () -> Unit = { pushRoute(TopRoute.Search) }
    val openFollowList: () -> Unit = { pushRoute(TopRoute.FollowList) }

    val diagDensity = androidx.compose.ui.platform.LocalDensity.current
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                DiagBeacon.updateWindow(size.width / diagDensity.density, size.height / diagDensity.density)
            },
    ) {
        // 首页（Tab 0）常驻：切走时不从组合树移除，只平移出屏幕并停靠在左侧，
        // 完整保留 LazyStaggeredGridState / 已测量瀑布流 lane 信息，
        // 避免回来时用中段索引重建导致重排跳动（首次进入/切回位置完全连续）。
        // key 含 accountEpoch：账号变化时整页重建 → 以新账号的会话/缓存重新加载（M5 B1）。
        val homeSelected = tab == 0
        val homePct = when {
            homeSelected -> inOffset
            prevTab == 0 -> outOffset
            else -> -100f
        }
        // 页面容器：整体录进 rootBackdrop（底栏在其外采样）。
        Box(Modifier.fillMaxSize().layerBackdrop(rootBackdrop)) {
        androidx.compose.runtime.key(0, accountEpoch) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { androidx.compose.ui.unit.IntOffset((widthPx * homePct / 100f).roundToInt(), 0) }
                    .zIndex(if (homeSelected) 1f else 0f)
                    .graphicsLayer { alpha = if (homeSelected || prevTab == 0) 1f else 0f },
            ) {
                TabPage(
                    index = 0,
                    isActive = homeSelected,
                    onTab = switchTab,
                    onOpenSettings = { pushRoute(TopRoute.Settings) },
                    onOpenLogin = { pushRoute(TopRoute.Login) },
                    onOpenForum = { pushRoute(TopRoute.ThreadList(it)) },
                    onOpenThread = { pushRoute(TopRoute.Detail(it)) },
                    onOpenAccountManager = openAccountManager,
                    onOpenMyProfile = openMyProfile,
                    onOpenPersonal = openPersonal,
                    onOpenFollowList = openFollowList,
                    onOpenSearch = openSearch,
                    ctx = ctx,
                    favEnterTick = favEnterTick,
                    homeRetapTick = homeRetapTick,
                    onFavoriteEditingChanged = { favEditing = it },
                    onFavoriteImmersiveChanged = { hidden -> if (tab == 0) favImmersiveHidden = hidden },
                    authRevision = reloadKey,
                )
            }
        }

        // 其余 Tab：三态 visibility（选中进场 / 退场 prevTab / 其余不挂载）
        val mounted = buildList {
            if (tab != 0) add(tab)
            if (prevTab > 0 && prevTab != tab) add(prevTab)
        }
        mounted.forEach { index ->
            androidx.compose.runtime.key(index, accountEpoch) {
                val isSelected = index == tab
                val pct = if (isSelected) inOffset else outOffset
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { androidx.compose.ui.unit.IntOffset((widthPx * pct / 100f).roundToInt(), 0) }
                        .zIndex(if (isSelected) 1f else 0f),
                ) {
                    TabPage(
                        index = index,
                        isActive = isSelected,
                        onTab = switchTab,
                        onOpenSettings = { pushRoute(TopRoute.Settings) },
                        onOpenLogin = { pushRoute(TopRoute.Login) },
                        onOpenForum = { pushRoute(TopRoute.ThreadList(it)) },
                        onOpenThread = { pushRoute(TopRoute.Detail(it)) },
                        onOpenAccountManager = openAccountManager,
                        onOpenMyProfile = openMyProfile,
                        onOpenPersonal = openPersonal,
                        onOpenFollowList = openFollowList,
                        onOpenSearch = openSearch,
                        ctx = ctx,
                        favEnterTick = favEnterTick,
                        onFavoriteEditingChanged = { favEditing = it },
                        onFavoriteImmersiveChanged = { hidden -> if (index == tab) favImmersiveHidden = hidden },
                        authRevision = reloadKey,
                    )
                }
            }
        }
        }

        // 底栏：固定不动，只有页面平移；玻璃采样根层录制层（rootBackdrop，稳定挂载在页面容器上）。
        // **zIndex 必须高于页面**（页面是 1f），否则被盖住 → 底栏「消失」
        // 收藏编辑态隐藏全局底栏（对齐上游 favEditing）：藏 180ms EaseIn / 唤 260ms 快起缓收（规范 F3）
        val hideBottomBar = favImmersiveHidden || (favEditing && tab == 2)
        AnimatedVisibility(
            visible = !hideBottomBar,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().zIndex(2f),
            enter = fadeIn(tween(260, easing = CubicBezierEasing(0.28f, 0.86f, 0.28f, 1f))) +
                slideInVertically(tween(260, easing = CubicBezierEasing(0.28f, 0.86f, 0.28f, 1f))) { it },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it },
        ) {
            TpBottomBar(
                backdrop = rootBackdrop,
                selected = tab,
                onSelect = switchTab,
                navBottom = navBottom,
                alpha = 1f,
                useBackdrop = true,
            )
        }
    }

    // ---- 路由层（盖在 Tab+底栏之上）：按 routes 栈渲染；推入滑入 / 返回滑出，退场期间内容快照保持组合 ----
    RouteOverlay(visible = threadListRoute != null, key = threadListRoute, zIndex = routeZ(TopRoute.ThreadList("")), scenePage = "ThreadList") { r ->
        ThreadListScreen(
            forumName = r.forumName,
            onBack = { closeRoute { it is TopRoute.ThreadList } },
            onOpenThread = { pushRoute(TopRoute.Detail(it)) },
            onOpenGoodCategory = { pushRoute(TopRoute.GoodCategory(r.forumName)) },
            onCompose = { forumName, forumId -> pushRoute(TopRoute.Compose(ComposeTarget(forumName, forumId))) },
        )
    }
    // 精选分类页：自下而上滑入（上游 slide(Bottom) 口径）；分类清单从 ThreadListSession 取（吧主页精选档响应带回）
    RouteOverlay(visible = goodCategoryRoute != null, key = goodCategoryRoute, zIndex = routeZ(TopRoute.GoodCategory("")), fromBottom = true, scenePage = "GoodCategory") { r ->
        GoodCategoryScreen(
            forumName = r.forumName,
            classifies = com.tiebapura.app.ui.page.ThreadListSession.forumByName[r.forumName]?.goodClassify ?: emptyList(),
            onBack = { closeRoute { it is TopRoute.GoodCategory } },
            onOpenThread = { pushRoute(TopRoute.Detail(it)) },
        )
    }
    // 帖子外图片直开预览宿主（首页/吧主页卡片图 → 一镜到底预览）：
    // 必须压在吧主页(3f)/精选分类(4f)路由层之上、帖子详情(4.5f)之下，
    // 且组合顺序放在它们之后，保证预览开启时 BackHandler 优先于吧主页返回。
    FeedImagePreviewHost(Modifier.zIndex(4.2f))
    // 帖子详情（M4 批 2）：盖在吧主页 / 精选分类 / Tab 之上、登录页之下
    RouteOverlay(visible = detailRoute != null, key = detailRoute, zIndex = routeZ(TopRoute.Detail(ThreadOpenTarget(0L))), scenePage = "ThreadDetail") { r ->
        ThreadDetailScreen(
            target = r.target,
            onBack = { closeRoute { it is TopRoute.Detail } },
            onOpenForum = { name, _ ->
                // 跳到吧主页：清掉详情/楼中楼/精选分类，落到（或替换）栈内的吧主页
                val base = routes.takeWhile {
                    it !is TopRoute.Detail && it !is TopRoute.SubPost && it !is TopRoute.GoodCategory
                }
                routes = if (base.lastOrNull() is TopRoute.ThreadList) {
                    base.dropLast(1) + TopRoute.ThreadList(name)
                } else {
                    base + TopRoute.ThreadList(name)
                }
            },
            onOpenSubPostDetail = { pushRoute(TopRoute.SubPost(it)) },
            onOpenUserProfile = openMyProfile,
            onOpenMemeManager = { pushRoute(TopRoute.MemeManager) },
        )
    }
    // 楼中楼详情（M4 批 7）：盖在帖子详情之上
    RouteOverlay(visible = subPostRoute != null, key = subPostRoute, zIndex = routeZ(TopRoute.SubPost(SubPostDetailTarget(0L, "", 0, "", ""))), scenePage = "SubPostDetail") { r ->
        SubPostDetailScreen(
            target = r.target,
            onBack = { closeRoute { it is TopRoute.SubPost } },
            onOpenUserProfile = openMyProfile,
            onOpenMemeManager = { pushRoute(TopRoute.MemeManager) },
        )
    }
    // 本地表情管理（B8）：ReplySheet 表情面板齿轮入口（盖在详情/楼中楼之上，返回栈顶层）
    RouteOverlay(visible = memeOpen, key = true, zIndex = routeZ(TopRoute.MemeManager), scenePage = "MemeManager") { _ ->
        MemeManagerScreen(onBack = { closeRoute { it is TopRoute.MemeManager } })
    }
    // 发帖页（M4 批 8）：盖在吧主页/详情之上
    RouteOverlay(visible = composeRoute != null, key = composeRoute, zIndex = routeZ(TopRoute.Compose(ComposeTarget("", ""))), scenePage = "ComposeThread") { r ->
        ComposeThreadScreen(target = r.target, onBack = { closeRoute { it is TopRoute.Compose } })
    }
    RouteOverlay(visible = settingsOpen, key = true, zIndex = routeZ(TopRoute.Settings), scenePage = "SettingsHome") { _ ->
        SettingsHomeScreen(
            onBack = { closeRoute { it is TopRoute.Settings } },
            onOpenLogin = { pushRoute(TopRoute.Login) },
            onExitToTabs = { closeRoute { it is TopRoute.Settings } },
            onOpenBlacklist = { pushRoute(TopRoute.Blacklist) },
            onReplayOnboarding = { replayOnboarding = true },
        )
    }
    // 账号管理（M5 B1）：我的页入口的顶层路由（设置栈内的「账号管理」子页直接用同组件，不占路由层）
    RouteOverlay(visible = accountManagerOpen, key = true, zIndex = routeZ(TopRoute.AccountManager), scenePage = "AccountManager") { _ ->
        AccountManagerScreen(
            onBack = { closeRoute { it is TopRoute.AccountManager } },
            onOpenLogin = { pushRoute(TopRoute.Login) },
            onExitToTabs = { closeRoute { it is TopRoute.AccountManager } },
        )
    }
    // 个人内容（M5 B2）：我的帖子 / 我的点赞 / 浏览历史（我的页三入口）
    RouteOverlay(visible = personalRoute != null, key = personalRoute, zIndex = routeZ(TopRoute.Personal("")), scenePage = "PersonalContent") { r ->
        PersonalContentScreen(
            mode = r.mode,
            onBack = { closeRoute { it is TopRoute.Personal } },
            onOpenThread = { pushRoute(TopRoute.Detail(it)) },
        )
    }
    // 用户主页（M5 B3a）：我的页自己 / 详情·楼中楼作者 / 后续搜索与关注列表入口
    RouteOverlay(visible = userProfileRoute != null, key = userProfileRoute, zIndex = routeZ(TopRoute.UserProfile("", "")), scenePage = "UserProfile") { r ->
        UserProfileScreen(
            userId = r.userId,
            userName = r.userName,
            onBack = { closeRoute { it is TopRoute.UserProfile } },
            onOpenThread = { pushRoute(TopRoute.Detail(it)) },
            onOpenForum = { name, _ -> pushRoute(TopRoute.ThreadList(name)) },
        )
    }
    // 关注列表（M5 B3b）：我的页「关注用户」统计项入口
    RouteOverlay(visible = followListOpen, key = true, zIndex = routeZ(TopRoute.FollowList), scenePage = "FollowList") { _ ->
        FollowListScreen(
            onBack = { closeRoute { it is TopRoute.FollowList } },
            onOpenUserProfile = openMyProfile,
        )
    }
    // 黑名单管理（M5 B3b）：设置 → 屏蔽设置 → 黑名单管理
    RouteOverlay(visible = blacklistOpen, key = true, zIndex = routeZ(TopRoute.Blacklist), scenePage = "Blacklist") { _ ->
        BlacklistManagerScreen(onBack = { closeRoute { it is TopRoute.Blacklist } })
    }
    // 全站搜索（M5 B5）：首页搜索圆钮入口
    RouteOverlay(visible = searchOpen, key = true, zIndex = routeZ(TopRoute.Search), scenePage = "Search") { _ ->
        SearchScreen(
            onBack = { closeRoute { it is TopRoute.Search } },
            onOpenForum = { name, _ -> pushRoute(TopRoute.ThreadList(name)) },
            onOpenThread = { pushRoute(TopRoute.Detail(it)) },
            onOpenUser = openMyProfile,
        )
    }
    RouteOverlay(visible = probeOpen, key = true, zIndex = routeZ(TopRoute.Probe), scenePage = "Probe") { _ ->
        M1Probe(
            reloadKey = reloadKey,
            onOpenLogin = { pushRoute(TopRoute.Login) },
            onReload = { reloadKey++ },
            onTab = { tab = it },
        )
    }
    RouteOverlay(visible = loginOpen, key = true, zIndex = routeZ(TopRoute.Login), scenePage = "Login") { _ ->
        LoginScreen(
            onBack = { closeRoute { it is TopRoute.Login } },
            onLoggedIn = {
                closeRoute { it is TopRoute.Login }
                reloadKey++
            },
        )
    }

    // B10 新手指引重放：全屏覆盖层（zIndex 10 盖在所有路由 RouteOverlay 之上；完成回退设置栈原位）
    if (replayOnboarding) {
        Box(Modifier.fillMaxSize().zIndex(10f)) {
            OnboardingScreen(replay = true, onFinish = { replayOnboarding = false })
        }
    }
}

/**
 * 全屏路由层（推入/退场转场）：`AnimatedVisibility` 承担「退场期间内容保持组合」——
 * visible=false 后 exit 动画跑完才卸载，`frozen` 冻结最后一个非空 key 供退场渲染
 * （外部 state 已清 null，但内容仍需上一个值渲染完滑出）。
 * 动效：280ms FastOutSlowIn 水平滑入滑出 + 淡入淡出（与吧主页切档动画同令牌）。
 */
@Composable
private fun <K : Any> RouteOverlay(
    visible: Boolean,
    key: K?,
    zIndex: Float = 3f,
    /** true = 自下而上滑入 / 向下收回（精选分类页，上游 slide(Bottom) 口径）；false = 水平推入 */
    fromBottom: Boolean = false,
    /** §DIAG 场景标签：进入记录 `scene/enter`，退场记录 `scene/leave` */
    scenePage: String? = null,
    content: @Composable (K) -> Unit,
) {
    if (scenePage != null) {
        DisposableEffect(visible, scenePage) {
            if (visible) DiagBeacon.scene("enter", "page=$scenePage")
            onDispose {
                if (visible) DiagBeacon.scene("leave", "page=$scenePage")
            }
        }
    }
    var frozen by remember { mutableStateOf<K?>(null) }
    if (visible && key != null && frozen != key) frozen = key
    Box(Modifier.zIndex(zIndex)) {
        androidx.compose.animation.AnimatedVisibility(
            visible = visible,
            enter = (if (fromBottom) {
                androidx.compose.animation.slideInVertically(
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 280,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                ) { it }
            } else {
                androidx.compose.animation.slideInHorizontally(
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 280,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                ) { it }
            }) + androidx.compose.animation.fadeIn(
                animationSpec = androidx.compose.animation.core.tween(280),
            ),
            exit = (if (fromBottom) {
                androidx.compose.animation.slideOutVertically(
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 240,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                ) { it }
            } else {
                androidx.compose.animation.slideOutHorizontally(
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 280,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                ) { it }
            }) + androidx.compose.animation.fadeOut(
                animationSpec = androidx.compose.animation.core.tween(240),
            ),
        ) {
            frozen?.let { content(it) }
        }
    }
}

/** 单个 Tab 页内容（离开即卸载，状态由各页会话 holder 恢复） */
@Composable
private fun TabPage(
    index: Int,
    isActive: Boolean = true,
    onTab: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenForum: (String) -> Unit,
    onOpenThread: (ThreadOpenTarget) -> Unit,
    onOpenAccountManager: () -> Unit = {},
    onOpenMyProfile: (String, String) -> Unit = { _, _ -> },
    onOpenPersonal: (String) -> Unit = {},
    onOpenFollowList: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    ctx: android.content.Context,
    favEnterTick: Int = 0,
    homeRetapTick: Int = 0,
    onFavoriteEditingChanged: (Boolean) -> Unit = {},
    onFavoriteImmersiveChanged: (Boolean) -> Unit = {},
    authRevision: Int = 0,
    onBackdropCreated: ((com.kyant.backdrop.Backdrop) -> Unit)? = null,
) {
    when (index) {
        0 -> HomeScreen(
            onTab = onTab,
            isActive = isActive,
            onOpenThread = onOpenThread,
            onOpenSearch = onOpenSearch,
            onBackdropCreated = onBackdropCreated,
            onImmersiveHiddenChanged = onFavoriteImmersiveChanged,
            retapTick = homeRetapTick,
        )
        1 -> ForumsScreen(
            onTab = onTab,
            onOpenForum = onOpenForum,
            onOpenLogin = onOpenLogin,
            onBackdropCreated = onBackdropCreated,
            onImmersiveHiddenChanged = onFavoriteImmersiveChanged,
        )
        2 -> FavoriteScreen(
            onOpenLogin = onOpenLogin,
            onOpenThread = onOpenThread,
            onBackdropCreated = onBackdropCreated,
            onEditingChanged = onFavoriteEditingChanged,
            onImmersiveChanged = onFavoriteImmersiveChanged,
            authRevision = authRevision,
            enterTick = favEnterTick,
        )
        3 -> MessagesScreen(
            onTab = onTab,
            onOpenLogin = onOpenLogin,
            onOpenThread = onOpenThread,
            onBackdropCreated = onBackdropCreated,
        )
        else -> MineScreen(
            onTab = onTab,
            onOpenSettings = onOpenSettings,
            onOpenAccountManager = onOpenAccountManager,
            onOpenLogin = onOpenLogin,
            onOpenProfile = onOpenMyProfile,
            onOpenPersonal = onOpenPersonal,
            onOpenFollowList = onOpenFollowList,
            onBackdropCreated = onBackdropCreated,
        )
    }
}

@Composable
private fun PlaceholderScreen(
    title: String,
    hint: String,
    selected: Int,
    onTab: (Int) -> Unit,
    onBackdropCreated: ((com.kyant.backdrop.Backdrop) -> Unit)? = null,
) {
    val colors = TpTheme.colors
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    PageShell(
        progress = 0f,
        background = colors.bg,
        onBackdropCreated = onBackdropCreated,
        topBar = { _, bd, materialHeight ->
            TpTopBar(
                progress = 0f,
                backdrop = bd,
                materialHeight = materialHeight,
                title = title,
            )
        },
        // 底栏由 RootTabs 统一渲染（固定不随 Tab 平移）
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
            contentAlignment = Alignment.Center,
        ) {
            Text(hint, fontSize = fs(13), color = colors.textTertiary)
        }
    }
}

private sealed interface ProbeState {
    data object Idle : ProbeState
    data object Loading : ProbeState
    data class Done(val result: ForumSearchResult) : ProbeState
    data class Failed(val message: String) : ProbeState
}

private sealed interface FollowState {
    data object Idle : FollowState
    data object Loading : FollowState
    data class Done(val page: FollowPage) : FollowState
    data class Failed(val message: String) : FollowState
}

private sealed interface SignProbeState {
    data object Idle : SignProbeState
    data object Loading : SignProbeState
    data class Done(val message: String) : SignProbeState
    data class Failed(val message: String) : SignProbeState
}

private sealed interface FrsState {
    data object Idle : FrsState
    data object Loading : FrsState
    data class Done(val response: FrsPageResponse) : FrsState
    data class Failed(val message: String) : FrsState
}

private sealed interface DetailState {
    data object Idle : DetailState
    data object Loading : DetailState
    data class Done(val response: PbPageResponse) : DetailState
    data class Failed(val message: String) : DetailState
}

private sealed interface FloorState {
    data object Idle : FloorState
    data object Loading : FloorState
    data class Done(val response: PbFloorResponse) : FloorState
    data class Failed(val message: String) : FloorState
}

@Composable
private fun M1Probe(reloadKey: Int, onOpenLogin: () -> Unit, onReload: () -> Unit, onTab: (Int) -> Unit) {
    val colors = TpTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val listState = rememberLazyListState()
    val progress by rememberMaterialProgress(listState)

    val searchRepo = remember { ForumSearchRepository() }
    val followRepo = remember { FollowForumRepository() }
    val signRepo = remember { com.tiebapura.app.data.repository.ForumSignRepository() }
    val scope = rememberCoroutineScope()

    var keyword by remember { mutableStateOf("android") }
    var state by remember { mutableStateOf<ProbeState>(ProbeState.Idle) }
    var followState by remember { mutableStateOf<FollowState>(FollowState.Idle) }
    var signState by remember { mutableStateOf<SignProbeState>(SignProbeState.Idle) }

    val frsRepo = remember { FrsRepository() }
    var frsKw by remember { mutableStateOf("android") }
    var frsState by remember { mutableStateOf<FrsState>(FrsState.Idle) }

    val detailRepo = ThreadDetailRepository.shared
    var detailTid by remember { mutableStateOf(0L) }
    var detailState by remember { mutableStateOf<DetailState>(DetailState.Idle) }

    LaunchedEffect(Unit) {
        frsState = FrsState.Loading
        frsState = try {
            val resp = frsRepo.fetchThreads(frsKw)
            // 首帖自动进详情：验收可复现
            resp.data?.threads?.firstOrNull()?.let { t ->
                detailTid = if (t.threadId > 0) t.threadId else t.id
            }
            FrsState.Done(resp)
        } catch (e: Exception) {
            FrsState.Failed(e.message ?: e.toString())
        }
    }

    val floorRepo = remember { FloorRepository() }
    var floorPid by remember { mutableStateOf(0L) }
    var floorState by remember { mutableStateOf<FloorState>(FloorState.Idle) }

    LaunchedEffect(detailTid) {
        if (detailTid <= 0) return@LaunchedEffect
        detailState = DetailState.Loading
        detailState = try {
            val resp = detailRepo.fetchDetail(detailTid)
            // 自动打开第一条带楼中楼的楼层：验收可复现（等价于点「查看更多」）
            resp.data?.posts?.firstOrNull { it.subPostNumber > 0 }?.let { floorPid = it.id }
            DetailState.Done(resp)
        } catch (e: Exception) {
            DetailState.Failed(e.message ?: e.toString())
        }
    }

    LaunchedEffect(floorPid) {
        if (floorPid <= 0 || detailTid <= 0) return@LaunchedEffect
        floorState = FloorState.Loading
        floorState = try {
            FloorState.Done(floorRepo.fetchFloor(detailTid, floorPid, 1))
        } catch (e: Exception) {
            FloorState.Failed(e.message ?: e.toString())
        }
    }

    LaunchedEffect(Unit) {
        state = ProbeState.Loading
        state = try {
            ProbeState.Done(searchRepo.searchForum(keyword))
        } catch (e: Exception) {
            ProbeState.Failed(e.message ?: e.toString())
        }
    }

    LaunchedEffect(reloadKey) {
        if (!AuthManager.isLoggedIn) {
            followState = FollowState.Idle
            return@LaunchedEffect
        }
        followState = FollowState.Loading
        followState = try {
            FollowState.Done(followRepo.fetchPage(1))
        } catch (e: Exception) {
            FollowState.Failed(e.message ?: e.toString())
        }
    }

    PageShell(
        progress = progress,
        background = colors.bg,
        topBar = { p, backdrop, materialHeight ->
            TpTopBar(
                progress = p,
                backdrop = backdrop,
                materialHeight = materialHeight,
                title = "M1 · 网络与登录探针",
                leadingIcon = TpIcons.Back,
                trailingIcon = TpIcons.Search,
            )
        },
        bottomBar = { alpha, backdrop ->
            TpBottomBar(backdrop = backdrop, selected = 4, onSelect = onTab, navBottom = navBottom, alpha = alpha)
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = padding.calculateTopPadding() + Spacing.sm,
                bottom = padding.calculateBottomPadding() + Spacing.sm,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // ---- 登录态 ----
            item { LoginRow(onOpenLogin = onOpenLogin, onLogout = onReload) }

            // ---- protobuf：吧主页 frs/page ----
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = frsKw,
                        onValueChange = { frsKw = it },
                        label = { Text("吧主页（protobuf frs/page）") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Button(
                        onClick = {
                            scope.launch {
                                frsState = FrsState.Loading
                                frsState = try {
                                    FrsState.Done(frsRepo.fetchThreads(frsKw))
                                } catch (e: Exception) {
                                    FrsState.Failed(e.message ?: e.toString())
                                }
                            }
                        },
                    ) { Text("拉取") }
                }
            }
            item { FrsHeader(frsState) }

            // ---- protobuf：帖子详情 pb/page ----
            item { DetailHeader(detailState, detailTid) }
            when (val d = detailState) {
                is DetailState.Done -> items(d.response.data?.posts.orEmpty()) { post ->
                    PostRow(
                        post = post,
                        users = d.response.data?.users.orEmpty(),
                        onOpenFloor = { floorPid = post.id },
                    )
                }
                else -> Unit
            }

            // ---- protobuf：楼中楼详情 pb/floor ----
            item { FloorHeader(floorState, floorPid) }
            when (val f = floorState) {
                is FloorState.Done -> items(f.response.data?.subPosts.orEmpty()) { sub ->
                    FloorRow(sub)
                }
                else -> Unit
            }

            when (val f = frsState) {
                is FrsState.Done -> items(f.response.data?.threads.orEmpty()) { t ->
                    ThreadRow(
                        thread = t,
                        users = f.response.data?.users.orEmpty(),
                        onClick = { detailTid = if (t.threadId > 0) t.threadId else t.id },
                    )
                }
                else -> Unit
            }

            // ---- 需登录端点：我关注的吧 ----
            item { FollowHeader(followState) }
            when (val f = followState) {
                is FollowState.Done -> items(f.page.list) { FollowRow(it) }
                else -> Unit
            }

            // ---- 单吧签到探针（批 2 协议验收通道；正式入口随吧主页吧头 / 一键签到接入）----
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            scope.launch {
                                signState = SignProbeState.Loading
                                signState = try {
                                    val target = followRepo.fetchPage(1).list.firstOrNull()
                                    if (target == null) {
                                        SignProbeState.Failed("关注列表为空，没有可签到的吧")
                                    } else {
                                        val r = signRepo.sign(target.forumName, target.forumId)
                                        com.tiebapura.app.data.repository.ForumSignStore
                                            .saveSignDays(target.forumName, r.signDays)
                                        val st = signRepo.fetchState(target.forumName)
                                        SignProbeState.Done(
                                            "「${target.forumName}」签到 OK：连签 ${r.signDays} 天 · " +
                                                "+${r.bonusNum} 经验 · 服务端回查 signed=${st?.signed} days=${st?.days}",
                                        )
                                    }
                                } catch (e: Exception) {
                                    SignProbeState.Failed(e.message ?: e.toString())
                                }
                            }
                        },
                    ) { Text("单吧签到（第一个关注吧）") }
                    Spacer(Modifier.width(Spacing.md))
                    when (val s = signState) {
                        SignProbeState.Idle -> Text("未执行", fontSize = fs(12), color = colors.textTertiary)
                        SignProbeState.Loading -> Text("签到中…", fontSize = fs(12), color = colors.textSecondary)
                        is SignProbeState.Done -> Text(s.message, fontSize = fs(12), color = colors.success)
                        is SignProbeState.Failed -> Text(s.message, fontSize = fs(12), color = colors.danger)
                    }
                }
            }

            // ---- 游客态：全站搜吧 ----
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        label = { Text("搜索贴吧（游客态）") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Button(
                        onClick = {
                            scope.launch {
                                state = ProbeState.Loading
                                state = try {
                                    ProbeState.Done(searchRepo.searchForum(keyword))
                                } catch (e: Exception) {
                                    ProbeState.Failed(e.message ?: e.toString())
                                }
                            }
                        },
                    ) { Text("搜索") }
                }
            }

            item { ProbeStatus(state) }

            when (val s = state) {
                is ProbeState.Done -> {
                    s.result.exact?.let { item { ForumRow(it, exact = true) } }
                    items(s.result.list) { ForumRow(it, exact = false) }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun LoginRow(onOpenLogin: () -> Unit, onLogout: () -> Unit) {
    val colors = TpTheme.colors
    val loggedIn = AuthManager.isLoggedIn
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.md))
            .padding(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (loggedIn) "已登录" else "未登录",
                    fontSize = fs(15),
                    fontWeight = FontWeight.Medium,
                    color = if (loggedIn) colors.success else colors.textSecondary,
                )
                if (loggedIn) {
                    Text(
                        "cookieLen=${AuthManager.cookie.length} · BDUSS=${AuthManager.bduss?.length ?: 0} · " +
                            "STOKEN=${AuthManager.stoken?.length ?: 0}",
                        fontSize = fs(11),
                        color = colors.textTertiary,
                    )
                } else {
                    Text("登录后可验证 c/f/forum/like 等需登录端点", fontSize = fs(11), color = colors.textTertiary)
                }
            }
            if (loggedIn) {
                Button(onClick = {
                    AuthManager.logout()
                    AccountSwitcher.notifyAccountChanged()
                    onLogout()
                }) { Text("退出") }
            } else {
                Button(onClick = onOpenLogin) { Text("登录") }
            }
        }
    }
}

@Composable
private fun FollowHeader(state: FollowState) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.md))
            .padding(Spacing.md),
    ) {
        when (state) {
            FollowState.Idle -> Text("我关注的吧：未登录", fontSize = fs(12), color = colors.textTertiary)
            FollowState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(Spacing.sm))
                Text("正在拉取关注的吧…", fontSize = fs(13), color = colors.textSecondary)
            }

            is FollowState.Failed -> Text(
                "关注吧失败：${state.message}",
                fontSize = fs(13),
                color = colors.danger,
            )

            is FollowState.Done -> Column {
                val p = state.page
                Text(
                    "我关注的吧：${p.list.size} 个 · hasMore=${p.hasMore} · rawLen=${p.rawLength}",
                    fontSize = fs(12),
                    color = colors.textSecondary,
                )
                Text(p.rawHead, fontSize = fs(10), color = colors.textTertiary)
            }
        }
    }
}

@Composable
private fun FollowRow(item: FollowForum) {
    val colors = TpTheme.colors
    val forumAvatar = TiebaAvatars.forumAvatar(
        sources = listOf(item.avatar),
        fid = item.forumId.toLongOrNull() ?: 0L,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .padding(Spacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.skeletonBase),
                contentAlignment = Alignment.Center,
            ) {
                if (forumAvatar.isNotEmpty()) {
                    TpAsyncImage(
                        url = forumAvatar,
                        contentDescription = item.forumName,
                        targetWidth = 40.dp,
                        allowPlaceholder = true,
                        modifier = Modifier.fillMaxSize(),
                        fallback = { AvatarPlaceholder(40.dp) },
                    )
                } else {
                    AvatarPlaceholder(40.dp)
                }
            }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    item.forumName,
                    fontSize = fs(16),
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                )
                Text(
                    "Lv.${item.level} ${item.levelName} · ${item.hotValue}" +
                        if (item.isSign) " · 已签到" else "",
                    fontSize = fs(12),
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun FrsHeader(state: FrsState) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.md))
            .padding(Spacing.md),
    ) {
        when (state) {
            FrsState.Idle -> Text("吧主页：未请求", fontSize = fs(12), color = colors.textTertiary)
            FrsState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(Spacing.sm))
                Text("正在解码 frs/page…", fontSize = fs(13), color = colors.textSecondary)
            }

            is FrsState.Failed -> Text(
                "frs/page 失败：${state.message}",
                fontSize = fs(13),
                color = colors.danger,
            )

            is FrsState.Done -> {
                val d = state.response.data
                val forum = d?.forum
                val forumAvatar = TiebaAvatars.forumAvatar(
                    sources = listOf(forum?.avatar.orEmpty()),
                    fid = forum?.id ?: 0L,
                )
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(colors.skeletonBase),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (forumAvatar.isNotEmpty()) {
                                TpAsyncImage(
                                    url = forumAvatar,
                                    contentDescription = forum?.name,
                                    targetWidth = 28.dp,
                                    allowPlaceholder = true,
                                    modifier = Modifier.fillMaxSize(),
                                    fallback = { AvatarPlaceholder(28.dp) },
                                )
                            } else {
                                AvatarPlaceholder(28.dp)
                            }
                        }
                        Spacer(Modifier.width(Spacing.sm))
                        Text(
                            "吧：${forum?.name.orEmpty()} · 成员 ${forum?.memberNum ?: 0} · " +
                                "帖子 ${forum?.postNum ?: 0} · 关注态=${forum?.isLike ?: 0}",
                            fontSize = fs(12),
                            color = colors.textSecondary,
                        )
                    }
                    Text(
                        "threads=${d?.threads?.size ?: 0} · hasMore=${d?.page?.hasMore ?: 0} · " +
                            "totalPage=${d?.page?.totalPage ?: 0} · userList=${d?.users?.size ?: 0}",
                        fontSize = fs(12),
                        color = colors.textTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThreadRow(thread: PbThread, users: List<PbUser>, onClick: () -> Unit) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .tpClickableCard { onClick() }
            .padding(Spacing.lg),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (thread.isTop != 0) {
                    Text("置顶", fontSize = fs(10), color = colors.badgePin)
                    Spacer(Modifier.width(6.dp))
                }
                if (thread.isGood != 0) {
                    Text("精", fontSize = fs(10), color = colors.success)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    thread.title,
                    fontSize = fs(16),
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 2,
                )
            }
            Spacer(Modifier.height(4.dp))
            // 作者回退链（对齐鸿蒙 resolveAuthorInfo）：**user_list 优先**（比 thread 内嵌 author 完整），
            // 仅当 user_list 未匹配或全空时才回退内嵌 author。
            val fromList = users.firstOrNull { it.id == thread.authorId }
            val fromMsg = thread.author
            val listUseful = fromList != null && (
                fromList.name.isNotEmpty() || fromList.nameShow.isNotEmpty() ||
                    fromList.portrait.isNotEmpty() || fromList.portraith.isNotEmpty() ||
                    fromList.bimgUrl.isNotEmpty()
                )
            val author = if (listUseful) fromList else (fromMsg ?: fromList)
            val authorName = author?.nameShow?.takeIf { it.isNotEmpty() && !it.startsWith("贴吧用户_") }
                ?: author?.name?.takeIf { it.isNotEmpty() }
                ?: "贴吧用户"
            Text(
                "$authorName · 回复 ${thread.replyNum} · 浏览 ${thread.viewNum}" +
                    if (thread.medias.isNotEmpty()) " · 图 ${thread.medias.size}" else "",
                fontSize = fs(12),
                color = colors.textTertiary,
            )
            val summary = thread.abstracts.firstOrNull { it.text.isNotEmpty() }?.text
            if (!summary.isNullOrEmpty()) {
                Text(summary, fontSize = fs(13), color = colors.textSecondary, maxLines = 2)
            }
        }
    }
}

@Composable
private fun DetailHeader(state: DetailState, tid: Long) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.md))
            .padding(Spacing.md),
    ) {
        when (state) {
            DetailState.Idle -> Text("详情：点上方任一帖子进入", fontSize = fs(12), color = colors.textTertiary)
            DetailState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(Spacing.sm))
                Text("正在解码 pb/page（tid=$tid）…", fontSize = fs(13), color = colors.textSecondary)
            }

            is DetailState.Failed -> Text(
                "pb/page 失败：${state.message}",
                fontSize = fs(13),
                color = colors.danger,
            )

            is DetailState.Done -> {
                val d = state.response.data
                Column {
                    Text(
                        "tid=$tid · 楼层 ${d?.posts?.size ?: 0} · hasMore=${d?.page?.hasMore ?: 0} · " +
                            "totalPage=${d?.page?.totalPage ?: 0} · userList=${d?.users?.size ?: 0}",
                        fontSize = fs(12),
                        color = colors.textSecondary,
                    )
                    Text(
                        d?.thread?.title.orEmpty(),
                        fontSize = fs(15),
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
private fun PostRow(post: PbPost, users: List<PbUser>, onOpenFloor: () -> Unit) {
    val colors = TpTheme.colors

    // 作者回退链同列表：user_list 优先
    val fromList = users.firstOrNull { it.id == post.authorId }
    val author = fromList ?: post.author
    val name = author?.nameShow?.takeIf { it.isNotEmpty() && !it.startsWith("贴吧用户_") }
        ?: author?.name?.takeIf { it.isNotEmpty() }
        ?: "贴吧用户"
    val avatarUrl = TiebaAvatars.normalize(author)

    val text = post.content.filter { it.text.isNotEmpty() }.joinToString("") { it.text }
    val images = post.content
        .filter { it.type == 2 || it.src.isNotEmpty() || it.cdnSrc.isNotEmpty() }
        .mapNotNull { c ->
            TiebaImageUrls.fromContent(
                src = c.src,
                bigSrc = c.bigSrc,
                cdnSrc = c.cdnSrc,
                bigCdnSrc = c.bigCdnSrc,
                originSrc = c.originSrc,
                wantOriginal = false,
            )
        }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .padding(Spacing.lg),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 头像：真实图片（**头像档不做占位图识别**），URL 空/加载失败时退首字母色块
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.skeletonBase),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarUrl.isNotEmpty()) {
                        TpAsyncImage(
                            url = avatarUrl,
                            contentDescription = name,
                            targetWidth = 32.dp,
                            allowPlaceholder = true,
                            modifier = Modifier.fillMaxSize(),
                            fallback = { AvatarPlaceholder(32.dp) },
                        )
                    } else {
                        AvatarPlaceholder(32.dp)
                    }
                }
                Spacer(Modifier.width(Spacing.sm))
                Text(name, fontSize = fs(14), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                Spacer(Modifier.weight(1f))
                Text(
                    "${post.floor} 楼 · ${formatTs(post.time)}",
                    fontSize = fs(11),
                    color = colors.textTertiary,
                )
            }
            Spacer(Modifier.height(Spacing.sm))
            if (text.isNotEmpty()) {
                Text(text, fontSize = fs(15), color = colors.textPrimary)
            }
            if (images.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.sm))
                ImageGrid(images)
            }
            // 楼中楼内联预览（默认最多 3 条 + 「查看更多」）
            if (post.subPosts.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.sm))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgSurface, RoundedCornerShape(Radius.md))
                        .padding(Spacing.sm),
                ) {
                    post.subPosts.take(3).forEach { sub -> SubPostRow(sub) }
                    if (post.subPostNumber > 3) {
                        Text(
                            "查看更多 ${post.subPostNumber} 条楼中楼",
                            fontSize = fs(12),
                            color = colors.brand,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .tpClickable(shape = RoundedCornerShape(8.dp)) { onOpenFloor() },
                        )
                    }
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "赞 ${post.agreeNum}${if (post.hasAgree != 0) "（已赞）" else ""}" +
                    if (post.subPostNumber > 0) " · 楼中楼 ${post.subPostNumber}" else "",
                fontSize = fs(12),
                color = colors.textTertiary,
            )
        }
    }
}

/** 图片宫格：3 列 / 格高 120 / gap 6（行数 = ceil(n/3)，显式总高） */
@Composable
private fun ImageGrid(items: List<TiebaImageUrls.Resolved>) {
    val colors = TpTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { r ->
                    TpAsyncImage(
                        url = r.url,
                        contentDescription = null,
                        namespace = r.namespace,
                        targetWidth = 120.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(120.dp)
                            .clip(RoundedCornerShape(Radius.grid))
                            .background(colors.skeletonBase),
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SubPostRow(sub: PbSubPost) {
    val colors = TpTheme.colors
    val name = sub.author?.nameShow?.takeIf { it.isNotEmpty() && !it.startsWith("贴吧用户_") }
        ?: sub.author?.name?.takeIf { it.isNotEmpty() }
        ?: "贴吧用户"
    val text = stripQuoteColon(sub.content).filter { it.text.isNotEmpty() }.joinToString("") { it.text }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(name, fontSize = fs(12), color = colors.textSecondary)
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = fs(13), color = colors.textPrimary, modifier = Modifier.weight(1f))
    }
}

/**
 * 引用头去冒号（对齐鸿蒙 `stripQuoteColon` 两种形态）：
 * - 形态 A：首文本片段是「回复」/「回复 」→ 后续首个文本片段去掉前导 `:` / `：`
 * - 形态 B：首文本片段本身以冒号开头（22.x pb/page 直回复）→ 去掉首部冒号
 */
private fun stripQuoteColon(content: List<PbContent>): List<PbContent> {
    if (content.isEmpty()) return content
    val head = content[0]
    val colonRegex = Regex("^\\s*[:：]\\s*")
    if (head.type == 0 && (head.text == "回复" || head.text == "回复 ")) {
        for (i in 1 until content.size) {
            val f = content[i]
            if (f.type != 0) continue
            val stripped = f.text.replace(colonRegex, " ")
            if (stripped == f.text) return content
            return content.toMutableList().also { it[i] = f.copy(text = stripped) }
        }
        return content
    }
    if (head.type == 0) {
        val stripped = head.text.replace(colonRegex, " ")
        if (stripped == head.text) return content
        return content.toMutableList().also { it[0] = head.copy(text = stripped) }
    }
    return content
}

@Composable
private fun FloorHeader(state: FloorState, pid: Long) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.md))
            .padding(Spacing.md),
    ) {
        when (state) {
            FloorState.Idle -> Text(
                "楼中楼详情：点楼层里的「查看更多」进入",
                fontSize = fs(12),
                color = colors.textTertiary,
            )

            FloorState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(Spacing.sm))
                Text("正在解码 pb/floor（pid=$pid）…", fontSize = fs(13), color = colors.textSecondary)
            }

            is FloorState.Failed -> Text(
                "pb/floor 失败：${state.message}",
                fontSize = fs(13),
                color = colors.danger,
            )

            is FloorState.Done -> {
                val d = state.response.data
                Column {
                    Text(
                        "楼中楼 pid=$pid · ${d?.subPosts?.size ?: 0} 条 · hasMore=${d?.page?.hasMore ?: 0}",
                        fontSize = fs(12),
                        color = colors.textSecondary,
                    )
                    val parent = d?.post
                    if (parent != null) {
                        Text(
                            "父楼层 ${parent.floor} 楼：${parent.content.filter { it.text.isNotEmpty() }.joinToString("") { it.text }}",
                            fontSize = fs(12),
                            color = colors.textTertiary,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloorRow(sub: PbSubPost) {
    val colors = TpTheme.colors
    val name = sub.author?.nameShow?.takeIf { it.isNotEmpty() && !it.startsWith("贴吧用户_") }
        ?: sub.author?.name?.takeIf { it.isNotEmpty() }
        ?: "贴吧用户"
    val avatarUrl = TiebaAvatars.normalize(sub.author)
    val text = stripQuoteColon(sub.content).filter { it.text.isNotEmpty() }.joinToString("") { it.text }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.md))
            .padding(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colors.skeletonBase),
                contentAlignment = Alignment.Center,
            ) {
                if (avatarUrl.isNotEmpty()) {
                    TpAsyncImage(
                        url = avatarUrl,
                        contentDescription = name,
                        targetWidth = 28.dp,
                        allowPlaceholder = true,
                        modifier = Modifier.fillMaxSize(),
                        fallback = { AvatarPlaceholder(28.dp) },
                    )
                } else {
                    AvatarPlaceholder(28.dp)
                }
            }
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Row {
                    Text(name, fontSize = fs(13), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                    Spacer(Modifier.weight(1f))
                    Text(formatTs(sub.time), fontSize = fs(11), color = colors.textTertiary)
                }
                if (text.isNotEmpty()) {
                    Text(text, fontSize = fs(14), color = colors.textPrimary)
                }
                Text("赞 ${sub.agreeNum}", fontSize = fs(11), color = colors.textTertiary)
            }
        }
    }
}

private fun formatTs(ts: Long): String {
    if (ts <= 0) return ""
    val ms = if (ts < 100_000_000_000L) ts * 1000 else ts
    val diff = System.currentTimeMillis() - ms
    return when {
        diff < 60_000 -> "刚刚"
        diff < 3_600_000 -> "${diff / 60_000} 分钟前"
        diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
        diff < 30L * 86_400_000 -> "${diff / 86_400_000} 天前"
        else -> java.text.SimpleDateFormat("MM-dd", java.util.Locale.CHINA)
            .format(java.util.Date(ms))
    }
}

@Composable
private fun ProbeStatus(state: ProbeState) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.md))
            .padding(Spacing.md),
    ) {
        when (state) {
            ProbeState.Idle -> Text(
                "材质能力：blur=${GlassCapabilities.blurSupported} refraction=${GlassCapabilities.refractionSupported}",
                fontSize = fs(12),
                color = colors.textSecondary,
            )

            ProbeState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(Spacing.sm))
                Text("请求中…", fontSize = fs(13), color = colors.textSecondary)
            }

            is ProbeState.Failed -> Text("失败：${state.message}", fontSize = fs(13), color = colors.danger)

            is ProbeState.Done -> Column {
                val r = state.result
                Text("sign=${r.sign}", fontSize = fs(11), color = colors.textTertiary)
                Text(
                    "rawLen=${r.rawLength} · exact=${r.exact != null} · fuzzy=${r.list.size} · " +
                        "hasMore=${r.hasMore} · 风控空=${r.blankTypeRisk}",
                    fontSize = fs(12),
                    color = colors.textSecondary,
                )
                Text(r.rawHead, fontSize = fs(10), color = colors.textTertiary)
            }
        }
    }
}

@Composable
private fun ForumRow(item: ForumItem, exact: Boolean) {
    val colors = TpTheme.colors
    // 搜吧头像：来源 avatar / head_url / headPic / head_pic，缺失时按 forum_id 兜底
    val forumAvatar = TiebaAvatars.forumAvatar(
        sources = listOf(item.avatar),
        fid = item.forumId.toLongOrNull() ?: 0L,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .padding(Spacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.skeletonBase),
                contentAlignment = Alignment.Center,
            ) {
                if (forumAvatar.isNotEmpty()) {
                    TpAsyncImage(
                        url = forumAvatar,
                        contentDescription = item.forumName,
                        targetWidth = 48.dp,
                        allowPlaceholder = true,
                        modifier = Modifier.fillMaxSize(),
                        fallback = { AvatarPlaceholder(48.dp) },
                    )
                } else {
                    AvatarPlaceholder(48.dp)
                }
            }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.forumNameShow,
                        fontSize = fs(16),
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                    )
                    if (item.isOfficial) {
                        Spacer(Modifier.width(6.dp))
                        Text("官方", fontSize = fs(10), color = colors.brand)
                    }
                    if (exact) {
                        Spacer(Modifier.width(6.dp))
                        Text("精确", fontSize = fs(10), color = colors.success)
                    }
                }
                Text(
                    "关注 ${item.memberNumShow} · 帖子 ${item.postNumShow}",
                    fontSize = fs(12),
                    color = colors.textTertiary,
                )
                if (item.slogan.isNotEmpty()) {
                    Text(item.slogan, fontSize = fs(13), color = colors.textSecondary, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun ProbeTab(icon: ImageVector, label: String, selected: Boolean) {
    val colors = TpTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) colors.brand else colors.textSecondary,
            modifier = Modifier.size(22.dp).scale(if (selected) 1.05f else 1f),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            fontSize = fs(11),
            color = if (selected) colors.textPrimary else colors.textSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}
