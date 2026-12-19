package com.tiebapura.app.ui.page

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.repository.HomeCache
import com.tiebapura.app.ui.theme.Breakpoint
import com.tiebapura.app.ui.theme.DarkSwitch
import com.tiebapura.app.ui.theme.FontSizeSwitch
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.rememberFormFactor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 隐私政策版本（与鸿蒙 `PRIVACY_POLICY_VERSION` 同源；政策实质变更时同步递增） */
const val PRIVACY_POLICY_VERSION = "2.0.0"

/** 隐私政策在线地址（与鸿蒙 `PRIVACY_POLICY_URL` 同源；仓库 docs/05-release/PRIVACY.md 渲染页） */
const val PRIVACY_POLICY_URL =
    "https://github.com/a307608689-afk/TiebaPura/blob/main/docs/05-release/PRIVACY.md"

/** 步骤总数（隐私 / 产品介绍 / 个性化 / 内容与阅读） */
private const val ONB_STEP_COUNT = 4

/** F1 对向平移过场时长（规范 §6.1）与收口余量 */
private const val ONB_SLIDE_MS = 320
private const val ONB_SETTLE_MS = 420L

/** F1 曲线（与路由转场同令牌 CubicBezier(0.28, 0.86, 0.28, 1)） */
private val OnbSlideEasing = CubicBezierEasing(0.28f, 0.86f, 0.28f, 1f)

/** 收藏迷你卡「移入」胶囊呼吸触发延时 */
private const val ONB_BREATH_DELAY_MS = 700L

private val ONB_FONT_LABELS = arrayOf("极小", "小", "标准", "中", "大", "极大")

/** 深浅双端品牌 10% 选中底 / 品牌底徽（规范既有令牌字面量） */
private fun onbBrandSelBg(dark: Boolean) = if (dark) Color(0x333173FF) else Color(0x1A3173FF)
private fun onbBrandChipBg(dark: Boolean) = if (dark) Color(0x1A2B4A) else Color(0xEAF1FE)

/**
 * 新手指引（对齐鸿蒙 `Onboarding.ets`，B10）：冷启动首启分流入口页 + 设置「新手指引 · 重看」重放。
 *
 * 4 步流程：①隐私政策（必须同意，无跳过；老用户重放按钮「已同意，继续」）→ ②产品介绍（特点 +
 * 收藏整理与云同步）→ ③个性化设置（深色三档/沉浸阅读/吧主页默认排序，**选完停留不自动前进**）
 * → ④内容与阅读（仅推荐关注的吧/字号 6 档 + 预览）。第 2~4 页右上角「跳过」= 跳过剩余全部。
 *
 * 页间切换 = F1 对向平移（320ms + 420ms 收口 + 过场锁，Index.switchTab 同构）；
 * 页内错峰进场 = 浮层三件套（scale 0.92 + translateY 24 + opacity 0 → 220ms EaseOut，仅进场层播）；
 * 选项写入既有 SettingsStore 键（零新键），深色三档接 [DarkSwitch]（整页实时换肤）、
 * 字号接 [FontSizeSwitch]（fs() 全页即时缩放）；仅推荐关注的吧变化清首页缓存并广播重载。
 */
@Composable
fun OnboardingScreen(replay: Boolean = false, onFinish: () -> Unit) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    // ===== F1 双槽过场态（Index.switchTab 同构）=====
    var step by remember { mutableIntStateOf(0) }
    var prevStep by remember { mutableIntStateOf(-1) }
    var animLock by remember { mutableStateOf(false) }
    val inOff = remember { Animatable(0f) }
    val outOff = remember { Animatable(0f) }

    // ===== 内容态（口径 A：每步即时落盘既有键；步骤级状态在各自 Body 内 remember）=====
    var privacyAgreed by remember { mutableStateOf(SettingsStore.privacyAgreed() == PRIVACY_POLICY_VERSION) }

    // 收尾离场（浮层三件套反向：scale 1→0.97 + opacity 1→0，220ms EaseOut）；防连点
    var leaving by remember { mutableStateOf(false) }
    val leaveT by animateFloatAsState(if (leaving) 1f else 0f, tween(220, easing = EaseOut), label = "onbLeave")
    var showPrivacyFull by remember { mutableStateOf(false) }

    fun toast(msg: String) {
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun goTo(target: Int) {
        if (animLock || target == step || target < 0 || target >= ONB_STEP_COUNT) return
        val dir = if (target > step) 1f else -1f
        animLock = true
        prevStep = step
        step = target
        scope.launch {
            inOff.snapTo(dir * 100f)
            outOff.snapTo(0f)
            kotlinx.coroutines.coroutineScope {
                launch { inOff.animateTo(0f, tween(ONB_SLIDE_MS, easing = OnbSlideEasing)) }
                launch { outOff.animateTo(-dir * 100f, tween(ONB_SLIDE_MS, easing = OnbSlideEasing)) }
            }
        }
        scope.launch {
            delay(ONB_SETTLE_MS)
            prevStep = -1
            animLock = false
        }
    }

    /** 第 1 页「同意并继续」：写 PRIVACY_AGREED 版本号 → 进第 2 页 */
    fun onAgreeAndContinue() {
        privacyAgreed = true
        SettingsStore.setPrivacyAgreed(PRIVACY_POLICY_VERSION)
        goTo(1)
    }

    /** 第 1 页「不同意」：合规退出（沿用 Index.onPrivacyReject 语义） */
    fun onPrivacyReject() {
        (context as? android.app.Activity)?.finishAffinity()
    }

    /** 打开完整隐私政策（GitHub 渲染页；与鸿蒙 Want 同链接） */
    fun openPrivacyOnline() {
        runCatching {
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(PRIVACY_POLICY_URL)))
        }.onFailure { toast("打开失败，请稍后重试") }
    }

    /** 走完 / 跳过：先播离场（220ms）→ 写 ONBOARDING_DONE → 回调宿主（冷启动进主界面 / 重放回设置） */
    fun finishToMain() {
        if (leaving) return
        leaving = true
        scope.launch {
            delay(220)
            SettingsStore.setOnboardingDone(true)
            onFinish()
        }
    }

    // 大屏/横屏适配（对齐鸿蒙 Onboarding 2026-12-19 d72b5ea）：形态闸门 + 宽度 ≥ sm(600) + 宽 > 高。
    // 手机竖屏逐像素原值不变（isWideLandscape=false 走原分支）。Android 改 `config.screenWidthDp`
    // 直接读窗口尺寸，转屏/折叠展开 Compose 自动重组（Manifest 已声明 configChanges），无需手算。
    val form = rememberFormFactor()
    val widthDp = config.screenWidthDp
    val heightDp = config.screenHeightDp
    val isWideLandscape = form.isSplitMode()
    val isWideThreeCol = isWideLandscape && widthDp >= Breakpoint.MD
    val cardWidth = if (isWideLandscape) {
        minOf(1000.dp, maxOf((widthDp - 64).dp, 260.dp))
    } else {
        minOf(400.dp, maxOf((widthDp - 32).dp, 260.dp))
    }
    val barWidth = if (isWideLandscape) {
        minOf(480.dp, maxOf((widthDp - 64).dp, 260.dp))
    } else {
        cardWidth
    }
    // 装饰光斑：横屏按内容宽缩放并避让居中（对齐鸿蒙 blobMainSize/blobSubSize 与横屏 x/y）
    val blobMainSize = if (isWideLandscape) 420.dp else 300.dp
    val blobSubSize = if (isWideLandscape) 320.dp else 240.dp
    val blobMainX = if (isWideLandscape) (widthDp - 420 - 40).dp else ((widthDp - 300) / 2).dp
    val blobMainY = if (isWideLandscape) 70.dp else 110.dp
    val blobSubX = if (isWideLandscape) 48.dp else (-60).dp
    val blobSubY = if (isWideLandscape) (heightDp - 340).dp else 430.dp
    fun stepTitle(): String = when (step) {
        0 -> "欢迎使用 TiebaPura"
        1 -> "认识 TiebaPura"
        2 -> "个性化设置"
        else -> "内容与阅读"
    }

    fun stepSubtitle(): String = when (step) {
        0 -> "开始前，请先阅读隐私政策"
        1 -> "特点、收藏整理与多设备同步"
        else -> "先定个默认，随时可改"
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.bg)
            .graphicsLayer {
                alpha = 1f - leaveT
                scaleX = 1f - 0.03f * leaveT
                scaleY = 1f - 0.03f * leaveT
            },
    ) {
        // 装饰光斑层（垫出主体卡的磨砂观感；不拦截触摸）
        // 横屏：主光斑改到右侧避让居中卡片、副光斑移到左下；手机竖屏原位置不变。
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .offset(x = blobMainX, y = blobMainY)
                    .size(blobMainSize)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0x1F3173FF), Color(0x003173FF)))),
            )
            Box(
                Modifier
                    .offset(x = blobSubX, y = blobSubY)
                    .size(blobSubSize)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0x1A3173FF), Color(0x003173FF)))),
            )
        }

        // 内容层（双槽对向平移）
        Box(Modifier.fillMaxSize()) {
            if (prevStep >= 0) {
                OnbStepLayer(
                    step = prevStep,
                    anim = false,
                    cardWidth = cardWidth,
                    isWideLandscape = isWideLandscape,
                    isWideThreeCol = isWideThreeCol,
                    onOpenPrivacyFull = { showPrivacyFull = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationX = outOff.value / 100f * size.width },
                )
            }
            OnbStepLayer(
                step = step,
                anim = true,
                cardWidth = cardWidth,
                isWideLandscape = isWideLandscape,
                isWideThreeCol = isWideThreeCol,
                onOpenPrivacyFull = { showPrivacyFull = true },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = inOff.value / 100f * size.width },
            )
        }

        // 标题带（静态壳，内容随 step 刷新；第 2~4 页右上角「跳过」）
        // 横屏：外层居中容器 + 内层与主体卡同宽 → 标题左缘 / 跳过右缘与卡片左右缘对齐（对齐鸿蒙 onbTitleBar）；
        // 手机竖屏 cardWidth = 屏宽 − 32，与改动前左右 16dp 内距逐像素等价。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = Spacing.lg, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = if (isWideLandscape) Modifier.width(cardWidth) else Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stepTitle(), fontSize = fs(20), fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1)
                    Text(stepSubtitle(), fontSize = fs(13), color = colors.textSecondary, maxLines = 1)
                }
                if (step >= 1) {
                    OnbCapsuleButton(label = "跳过", primary = false, minW = 64.dp) { finishToMain() }
                }
            }
        }

        // 底栏浮层：圆点 + 操作行
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.lg, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(ONB_STEP_COUNT) { i ->
                    val active = step == i
                    val w by animateDpAsState(if (active) 18.dp else 6.dp, tween(220), label = "dot")
                    Box(
                        Modifier
                            .width(w)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (active) colors.brand else colors.textTertiary),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = barWidth),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step == 0) {
                    OnbCapsuleButton(label = "不同意", secondary = true, fill = true, modifier = Modifier.weight(1f)) { onPrivacyReject() }
                    Spacer(Modifier.width(Spacing.md))
                    OnbCapsuleButton(
                        label = if (privacyAgreed) "已同意，继续" else "同意并继续",
                        primary = true,
                        fill = true,
                        modifier = Modifier.weight(1f),
                    ) { onAgreeAndContinue() }
                } else {
                    OnbCapsuleButton(label = "上一步", primary = false) { goTo(step - 1) }
                    Spacer(Modifier.width(Spacing.md))
                    if (step == ONB_STEP_COUNT - 1) {
                        OnbCapsuleButton(label = "开始使用", primary = true) { finishToMain() }
                    } else {
                        OnbCapsuleButton(label = "下一步", primary = false) { goTo(step + 1) }
                    }
                }
            }
        }
    }

    // 收尾离场由根 Box 的 graphicsLayer(leaveT) 承担

    // 重放入口返回键：重放态先关指引（不退出应用）；首启态返回键不生效（合规：必须显式表态）
    // 链式顺序：弹窗打开时 OnbOverlay 内部的 BackHandler 后注册、优先消费返回 → 先关弹窗再退出引导。
    if (replay) {
        BackHandler { finishToMain() }
    }
    // 完整《隐私政策》弹窗挂根级（对齐「弹窗盖在所有内容之上」）：放在底栏/标题带之后绘制，
    // 不被底栏浮层（不同意 / 同意并继续）遮挡、不被滚动容器裁剪、不随步骤切换平移。
    if (showPrivacyFull) {
        OnbPrivacyFullDialog(
            onOpenOnline = {
                openPrivacyOnline()
            },
            onDismiss = { showPrivacyFull = false },
        )
    }
}

/** 单步内容层（滚动区；`anim=false` 为退场层，不播进场动画） */
@Composable
private fun OnbStepLayer(
    step: Int,
    anim: Boolean,
    cardWidth: androidx.compose.ui.unit.Dp,
    isWideLandscape: Boolean,
    isWideThreeCol: Boolean,
    onOpenPrivacyFull: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TpTheme.colors
    // 横竖档位切换时滚动位置回顶（防停在半截滚动位；对齐鸿蒙 `nowWide !== wasWide` 分支）。
    // 首帧 lastWide 初始化为当前档位 → 不触发；仅横↔竖切换才 scrollTo(0)，手机竖屏全程零行为变化。
    val scroll = rememberScrollState()
    var lastWide by remember { mutableStateOf(isWideLandscape) }
    LaunchedEffect(isWideLandscape) {
        if (lastWide != isWideLandscape) {
            lastWide = isWideLandscape
            scroll.scrollTo(0)
        }
    }
    Box(modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .statusBarsPadding()
                .padding(top = 72.dp, bottom = 140.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.width(cardWidth)) {
                when (step) {
                    0 -> OnbPrivacyBody(anim, isWideLandscape, onOpenPrivacyFull)
                    1 -> OnbIntroBody(anim, isWideLandscape)
                    2 -> OnbSettingsBody(anim, isWideThreeCol)
                    else -> OnbReadingBody(anim, isWideThreeCol)
                }
            }
        }
    }
}

/** 页内错峰进场（浮层三件套）：scale 0.92 + translateY 24 + opacity 0 → 220ms EaseOut */
@Composable
private fun OnbStagger(delayMs: Int, anim: Boolean, key: Any?, content: @Composable () -> Unit) {
    if (!anim) {
        Box { content() }
        return
    }
    var shown by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        delay(delayMs.toLong())
        shown = true
    }
    val t by animateFloatAsState(if (shown) 1f else 0f, tween(220, easing = EaseOut), label = "onbStagger")
    Box(
        Modifier.graphicsLayer {
            alpha = t
            translationY = 24.dp.toPx() * (1f - t)
            val s = 0.92f + 0.08f * t
            scaleX = s
            scaleY = s
        },
    ) { content() }
}

// ===== 第 1 页 · 隐私政策 =====

@Composable
private fun OnbPrivacyBody(anim: Boolean, wideLandscape: Boolean, onOpenFull: () -> Unit) {
    val colors = TpTheme.colors
    // 完整《隐私政策》弹窗改由根级 showPrivacyFull 承载（不再在步内局部开关，避免被底栏盖住 / 被滚动裁剪）
    // 横屏双栏：左 = intro + 脚注说明（窄栏控行宽），右 = 隐私要点白卡（5 条 + 链接整行）；
    // 手机竖屏 / 平板竖屏走原单列（原实现逐像素不变）。
    val intro: @Composable () -> Unit = {
        OnbStagger(55, anim, "p0") {
            Text(
                buildString {
                    append("本应用是第三方非官方百度贴吧客户端，由个人开发者 ")
                    append("a307608689-afk")
                    append(" 独立开发，与百度公司无任何关联。")
                },
                fontSize = fs(14),
                color = colors.textSecondary,
                lineHeight = fs(22),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    val points: @Composable () -> Unit = {
        OnbStagger(120, anim, "p1") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.bgCard, RoundedCornerShape(16.dp))
                    .border(0.5.dp, colors.divider, RoundedCornerShape(16.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("为向您提供服务，我们会：", fontSize = fs(14), color = colors.textSecondary, lineHeight = fs(22))
                OnbBullet("仅在您的设备本地保存登录态、收藏、浏览历史等数据，不上传至我们控制的服务器；")
                OnbBullet("为实现贴吧内容的浏览与检索，必要的请求参数会发送至百度贴吧官方接口；")
                OnbBullet("不申请通讯录、位置、相册、麦克风等与功能无关的任何权限；")
                OnbBullet("不含任何第三方广告、统计或推送 SDK；")
                OnbBullet("不进行用户画像与个性化推荐。")
                Spacer(Modifier.height(2.dp))
                androidx.compose.material3.HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onOpenFull() }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("查看完整《隐私政策》", fontSize = fs(14), color = colors.brand, modifier = Modifier.weight(1f))
                    Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
    val footnotes: @Composable () -> Unit = {
        Column {
            Spacer(Modifier.height(14.dp))
            OnbStagger(170, anim, "p2") {
                Text(
                    "点击「同意并继续」表示您已阅读并同意上述政策；若不同意，您将无法使用本应用。",
                    fontSize = fs(12),
                    color = colors.textTertiary,
                    lineHeight = fs(20),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(6.dp))
            OnbStagger(210, anim, "p3") {
                Text(
                    "生效日期 / 最后更新：2026 年 9 月 11 日 · 政策版本 v$PRIVACY_POLICY_VERSION",
                    fontSize = fs(11),
                    color = colors.textTertiary,
                    lineHeight = fs(18),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (wideLandscape) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                intro()
                footnotes()
            }
            Column(Modifier.weight(1f)) { points() }
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            intro()
            Spacer(Modifier.height(Spacing.md))
            points()
            footnotes()
        }
    }
}

@Composable
private fun OnbBullet(text: String) {
    val colors = TpTheme.colors
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Box(
            Modifier
                .padding(top = 8.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(colors.brand.copy(alpha = 0.55f)),
        )
        Text(text, fontSize = fs(14), color = colors.textSecondary, lineHeight = fs(22), modifier = Modifier.weight(1f))
    }
}

// ===== 第 2 页 · 产品介绍 =====

@Composable
private fun OnbIntroBody(anim: Boolean, wideLandscape: Boolean) {
    if (wideLandscape) {
        // 横屏 2 列网格（2 + 2 + 1）：单卡宽度收敛，整块一屏放下（对齐鸿蒙 introBody 横屏分支）
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    OnbFeatureRow(TpIcons.Sun, "沉浸光感界面", "官方级磨砂玻璃质感", kind = 0, delay = 100, anim = anim)
                }
                Column(Modifier.weight(1f)) {
                    OnbFeatureRow(TpIcons.Send, "看帖更快", "预取与图片加速", kind = 1, delay = 140, anim = anim)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    OnbFeatureRow(TpIcons.Grid, "全形态适配", "手机、平板、折叠屏", kind = 2, delay = 180, anim = anim)
                }
                Column(Modifier.weight(1f)) {
                    OnbFeatureRow(TpIcons.Folder, "收藏分类", "像文件夹一样整理收藏", kind = 4, delay = 420, anim = anim)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    OnbFeatureRow(TpIcons.Refresh, "云同步", "多设备备份与同步", kind = 3, delay = 500, anim = anim, hint = "设置 → 数据同步中开启")
                }
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OnbFeatureRow(TpIcons.Sun, "沉浸光感界面", "官方级磨砂玻璃质感", kind = 0, delay = 100, anim = anim)
            OnbFeatureRow(TpIcons.Send, "看帖更快", "预取与图片加速", kind = 1, delay = 140, anim = anim)
            OnbFeatureRow(TpIcons.Grid, "全形态适配", "手机、平板、折叠屏", kind = 2, delay = 180, anim = anim)
            OnbFeatureRow(TpIcons.Folder, "收藏分类", "像文件夹一样整理收藏", kind = 4, delay = 420, anim = anim)
            OnbFeatureRow(TpIcons.Refresh, "云同步", "多设备备份与同步", kind = 3, delay = 500, anim = anim, hint = "设置 → 数据同步中开启")
        }
    }
}

@Composable
private fun OnbFeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String,
    kind: Int,
    delay: Int,
    anim: Boolean,
    hint: String = "",
) {
    val colors = TpTheme.colors
    OnbStagger(delay, anim, "f$kind$delay") {
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.bgElevated, RoundedCornerShape(16.dp))
                .border(0.5.dp, colors.divider, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(onbBrandChipBg(androidx.compose.foundation.isSystemInDarkTheme())),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = colors.brand, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontSize = fs(16), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                Text(desc, fontSize = fs(13), color = colors.textSecondary)
                if (hint.isNotEmpty()) {
                    Text(hint, fontSize = fs(11), color = colors.textTertiary, maxLines = 1)
                }
            }
            when (kind) {
                0 -> OnbIllusGlass()
                1 -> OnbIllusFast()
                2 -> OnbIllusForms()
                3 -> OnbIllusSync()
                else -> OnbIllusCollect()
            }
        }
    }
}

@Composable
private fun OnbIllusGlass() {
    val colors = TpTheme.colors
    Box(
        Modifier
            .width(96.dp)
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.bg),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(width = 38.dp, height = 18.dp).clip(RoundedCornerShape(9.dp)).background(onbBrandSelBg(androidx.compose.foundation.isSystemInDarkTheme())))
                Box(
                    Modifier
                        .size(width = 38.dp, height = 18.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.bgCard)
                        .border(0.5.dp, colors.divider, RoundedCornerShape(9.dp)),
                )
            }
            Box(Modifier.size(width = 72.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(colors.divider))
        }
    }
}

@Composable
private fun OnbIllusFast() {
    val colors = TpTheme.colors
    Box(
        Modifier
            .width(96.dp)
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.bg),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                    Box(Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(onbBrandChipBg(androidx.compose.foundation.isSystemInDarkTheme())))
                }
            }
            Box(Modifier.size(width = 72.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(colors.brand))
        }
    }
}

@Composable
private fun OnbIllusForms() {
    val colors = TpTheme.colors
    val line = colors.textTertiary
    Box(
        Modifier
            .width(96.dp)
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.bg),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            Modifier.padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(
                Modifier.size(width = 16.dp, height = 30.dp).clip(RoundedCornerShape(4.dp)).border(1.5.dp, line, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(width = 8.dp, height = 3.dp).clip(RoundedCornerShape(1.5.dp)).background(line)) }
            Box(
                Modifier.size(width = 28.dp, height = 22.dp).clip(RoundedCornerShape(4.dp)).border(1.5.dp, line, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(width = 16.dp, height = 3.dp).clip(RoundedCornerShape(1.5.dp)).background(line)) }
            Box(
                Modifier.size(width = 30.dp, height = 26.dp).clip(RoundedCornerShape(4.dp)).border(1.5.dp, line, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(1.5.dp)).background(line)) }
        }
    }
}

@Composable
private fun OnbIllusSync() {
    val colors = TpTheme.colors
    val line = colors.textTertiary
    Box(
        Modifier
            .width(96.dp)
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.bg),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(width = 16.dp, height = 28.dp).clip(RoundedCornerShape(4.dp)).border(1.5.dp, line, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(width = 8.dp, height = 3.dp).clip(RoundedCornerShape(1.5.dp)).background(line)) }
            Icon(TpIcons.Refresh, null, tint = colors.brand, modifier = Modifier.size(16.dp))
            Box(
                Modifier.size(width = 16.dp, height = 28.dp).clip(RoundedCornerShape(4.dp)).border(1.5.dp, line, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(width = 8.dp, height = 3.dp).clip(RoundedCornerShape(1.5.dp)).background(line)) }
        }
    }
}

@Composable
private fun OnbIllusCollect() {
    val colors = TpTheme.colors
    val line = colors.textTertiary
    val chip = onbBrandChipBg(androidx.compose.foundation.isSystemInDarkTheme())
    val breath = rememberInfiniteTransition(label = "onbBreath")
    val breathScale by breath.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(900, easing = androidx.compose.animation.core.EaseInOut)),
        label = "onbBreathScale",
    )
    Box(
        Modifier
            .width(96.dp)
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.bg)
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 12.dp, height = 10.dp).clip(RoundedCornerShape(3.dp)).background(chip))
                Box(Modifier.height(4.dp).width(34.dp).clip(RoundedCornerShape(2.dp)).background(line))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 12.dp, height = 10.dp).clip(RoundedCornerShape(3.dp)).background(chip))
                Box(Modifier.height(4.dp).width(28.dp).clip(RoundedCornerShape(2.dp)).background(line))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(line.copy(alpha = 0.5f)))
                Box(Modifier.height(4.dp).weight(1f).clip(RoundedCornerShape(2.dp)).background(line))
                Box(
                    Modifier
                        .size(width = 16.dp, height = 8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.brand)
                        .scale(breathScale),
                )
            }
        }
    }
}

// ===== 第 3 页 · 个性化设置 =====

@Composable
private fun OnbSettingsBody(anim: Boolean, wideThreeCol: Boolean) {
    val colors = TpTheme.colors
    var selDark by remember { mutableIntStateOf(if (SettingsStore.followSystemDark()) 0 else if (SettingsStore.darkMode()) 2 else 1) }
    var selImmersive by remember { mutableStateOf(SettingsStore.immersiveRead()) }
    var selForumSort by remember { mutableIntStateOf(SettingsStore.forumDefaultSort()) }
    // 深色模式（三档；选中即写入既有键，整页换肤演示）
    val darkCard: @Composable () -> Unit = {
        OnbStagger(120, anim, "s0") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.bgElevated, RoundedCornerShape(Radius.md))
                    .padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OnbSectionHead(TpIcons.Moon, "深色模式")
                OnbOptionRow("跟随系统", selDark == 0, 180, anim, "sd0") {
                    DarkSwitch.applyFollowSystem(true)
                    selDark = 0
                }
                OnbOptionRow("浅色", selDark == 1, 235, anim, "sd1") {
                    DarkSwitch.apply(false)
                    selDark = 1
                }
                OnbOptionRow("深色", selDark == 2, 290, anim, "sd2") {
                    DarkSwitch.apply(true)
                    selDark = 2
                }
            }
        }
    }
    // 沉浸阅读（布尔开关映射；迷你对比示意）
    val immersiveCard: @Composable () -> Unit = {
        OnbStagger(170, anim, "s1") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.bgElevated, RoundedCornerShape(Radius.md))
                    .padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OnbSectionHead(TpIcons.Bookmark, "沉浸阅读")
                Text("看帖时自动隐藏顶栏与底栏，专注内容", fontSize = fs(12), color = colors.textTertiary, modifier = Modifier.fillMaxWidth())
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OnbContentBars(showChrome = false, Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(10.dp)).background(colors.bg).padding(horizontal = 10.dp))
                        Text("开启后", fontSize = fs(11), color = colors.textTertiary)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OnbContentBars(showChrome = true, Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(10.dp)).background(colors.bg).padding(horizontal = 10.dp))
                        Text("关闭时", fontSize = fs(11), color = colors.textTertiary)
                    }
                }
                OnbOptionRow("开启", selImmersive, 235, anim, "si0") {
                    SettingsStore.setImmersiveRead(true)
                    selImmersive = true
                }
                OnbOptionRow("关闭", !selImmersive, 290, anim, "si1") {
                    SettingsStore.setImmersiveRead(false)
                    selImmersive = false
                }
            }
        }
    }
    // 吧主页默认进入
    val forumSortCard: @Composable () -> Unit = {
        OnbStagger(220, anim, "s2") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.bgElevated, RoundedCornerShape(Radius.md))
                    .padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OnbSectionHead(TpIcons.Sort, "吧主页默认进入")
                OnbOptionRow("热门", selForumSort == 0, 235, anim, "sf0") {
                    SettingsStore.setForumDefaultSort(0)
                    selForumSort = 0
                }
                OnbOptionRow("最新", selForumSort == 1, 290, anim, "sf1") {
                    SettingsStore.setForumDefaultSort(1)
                    selForumSort = 1
                }
            }
        }
    }
    if (wideThreeCol) {
        // 横屏三栏（≥840）：三张设置卡并排，单卡约 315vp，整块一屏放下免滚（对齐鸿蒙横屏三栏分支）
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) { darkCard() }
            Column(Modifier.weight(1f)) { immersiveCard() }
            Column(Modifier.weight(1f)) { forumSortCard() }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            darkCard()
            immersiveCard()
            forumSortCard()
        }
    }
}

@Composable
private fun OnbSectionHead(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    val colors = TpTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(top = Spacing.xs, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(icon, null, tint = colors.brand, modifier = Modifier.size(16.dp))
        Text(title, fontSize = fs(15), fontWeight = FontWeight.Medium, color = colors.textPrimary)
    }
}

/** 迷你示意条（沉浸阅读对比）：showChrome = 关闭态（带顶栏 / 底栏细条） */
@Composable
private fun OnbContentBars(showChrome: Boolean, modifier: Modifier = Modifier) {
    val colors = TpTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (showChrome) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(1.5.dp)).background(colors.divider))
        }
        Box(Modifier.fillMaxWidth(0.92f).height(3.dp).clip(RoundedCornerShape(1.5.dp)).background(colors.divider))
        Box(Modifier.fillMaxWidth(0.72f).height(3.dp).clip(RoundedCornerShape(1.5.dp)).background(colors.divider))
        Box(Modifier.fillMaxWidth(0.84f).height(3.dp).clip(RoundedCornerShape(1.5.dp)).background(colors.divider))
        if (showChrome) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(1.5.dp)).background(colors.divider))
        }
    }
}

/**
 * 选项行（规范 §4.10 档位弹窗选中语言：品牌 10% 底 + 行尾勾 + 字重提升）。
 * `anim=false`（退场层）不播进场动画。
 */
@Composable
private fun OnbOptionRow(label: String, selected: Boolean, delay: Int, anim: Boolean, key: Any?, onPick: () -> Unit) {
    val colors = TpTheme.colors
    OnbStagger(delay, anim, key) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) onbBrandSelBg(androidx.compose.foundation.isSystemInDarkTheme()) else Color.Transparent)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onPick() }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                label,
                fontSize = fs(14),
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(TpIcons.Check, null, tint = colors.brand, modifier = Modifier.size(16.dp))
            }
        }
    }
}

// ===== 第 4 页 · 内容与阅读 =====

@Composable
private fun OnbReadingBody(anim: Boolean, wideThreeCol: Boolean) {
    val colors = TpTheme.colors
    var selOnlyFollow by remember { mutableStateOf(SettingsStore.onlyFollowForums()) }
    var fontLevel by remember { mutableIntStateOf(SettingsStore.fontSizeLevel().coerceIn(0, 5)) }
    // 仅推荐关注的吧
    val onlyFollowCard: @Composable () -> Unit = {
        OnbStagger(120, anim, "r0") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.bgCard, RoundedCornerShape(16.dp))
                    .border(0.5.dp, colors.divider, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OnbSectionHead(TpIcons.Person, "仅推荐关注的吧")
                Text(
                    "首页推荐流只显示你关注的吧（需登录）",
                    fontSize = fs(12),
                    color = colors.textTertiary,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Column(
                        Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(10.dp)).background(colors.bg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(colors.brand))
                            Box(Modifier.size(10.dp).clip(CircleShape).background(colors.textTertiary))
                            Box(Modifier.size(10.dp).clip(CircleShape).background(colors.divider))
                        }
                        Text("全站推荐", fontSize = fs(11), color = colors.textTertiary)
                    }
                    Column(
                        Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(10.dp)).background(colors.bg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(colors.brand))
                            Box(Modifier.size(10.dp).clip(CircleShape).background(colors.divider))
                            Box(Modifier.size(10.dp).clip(CircleShape).background(colors.divider))
                        }
                        Text("只看关注", fontSize = fs(11), color = colors.textTertiary)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OnbOptionRow("开启", selOnlyFollow, 235, anim, "ro0") {
                        SettingsStore.setOnlyFollowForums(true)
                        // 清首页推荐缓存 + 广播重载（对齐鸿蒙 UsageHabitsManager.setOnlyFollow）
                        HomeCache.clearFeed()
                        HomeSession.notifyPrefChanged()
                        selOnlyFollow = true
                    }
                    OnbOptionRow("关闭", !selOnlyFollow, 290, anim, "ro1") {
                        SettingsStore.setOnlyFollowForums(false)
                        HomeCache.clearFeed()
                        HomeSession.notifyPrefChanged()
                        selOnlyFollow = false
                    }
                }
            }
        }
    }
    // 字体大小：胶囊轨道 6 档 + 档位标签 + 真预览区（改档整页即时缩放）
    val fontSizeCard: @Composable () -> Unit = {
        OnbStagger(170, anim, "r1") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.bgCard, RoundedCornerShape(16.dp))
                    .border(0.5.dp, colors.divider, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Icon(TpIcons.Edit, null, tint = colors.brand, modifier = Modifier.size(16.dp))
                    Text("字体大小", fontSize = fs(15), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                    Spacer(Modifier.weight(1f))
                    Text(
                        ONB_FONT_LABELS[fontLevel],
                        fontSize = fs(12),
                        color = colors.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(onbBrandSelBg(androidx.compose.foundation.isSystemInDarkTheme()))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().height(32.dp)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(1.dp))
                                .background(colors.divider),
                        )
                        Row(Modifier.fillMaxWidth().height(32.dp)) {
                            repeat(6) { lv ->
                                val active = fontLevel == lv
                                val dot by animateDpAsState(if (active) 16.dp else 8.dp, tween(220), label = "fdot")
                                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                    Box(
                                        Modifier
                                            .size(dot)
                                            .clip(CircleShape)
                                            .background(if (active) colors.brand else colors.textTertiary)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) {
                                                fontLevel = lv
                                                FontSizeSwitch.apply(lv)
                                            },
                                    )
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        Text("极小", fontSize = fs(11), color = colors.textTertiary)
                        Spacer(Modifier.weight(1f))
                        Text("极大", fontSize = fs(11), color = colors.textTertiary)
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.bg)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("帖子正文预览", fontSize = fs(14), color = colors.textPrimary, modifier = Modifier.fillMaxWidth())
                    Text("吧名 · 楼主 · 3 分钟前", fontSize = fs(12), color = colors.textTertiary, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
    if (wideThreeCol) {
        // 横屏 ≥840：两张卡左右并排，单卡约 490vp，整块一屏放下（对齐鸿蒙 readingBody 横屏分支）
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) { onlyFollowCard() }
            Column(Modifier.weight(1f)) { fontSizeCard() }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            onlyFollowCard()
            fontSizeCard()
        }
    }
}

// ===== 胶囊操作钮 =====

/**
 * 玻璃胶囊操作钮（对齐鸿蒙 OnbCapsuleBtn）：主按钮品牌实底白字；secondary 实底灰字
 * （双胶囊排法的「不同意」用）；默认档 = bgCard + 0.5 描边（manualGlass 无官方材质，
 * Android 页面自绘以实底近似——登记偏差）。按压 scale 0.93→1，无波纹。
 */
@Composable
private fun OnbCapsuleButton(
    label: String,
    primary: Boolean = false,
    secondary: Boolean = false,
    fill: Boolean = false,
    minW: androidx.compose.ui.unit.Dp = 108.dp,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    val colors = TpTheme.colors
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(if (pressed) 0.93f else 1f, tween(100), label = "press")
    Box(
        modifier = modifier
            .widthIn(min = minW)
            .then(if (fill) Modifier.fillMaxWidth() else Modifier)
            .height(44.dp)
            .scale(pressScale)
            .clip(RoundedCornerShape(22.dp))
            .background(
                when {
                    primary -> colors.brand
                    secondary -> colors.bgElevated
                    else -> colors.bgCard
                },
            )
            .border(
                width = if (!primary && !secondary) 0.5.dp else 0.dp,
                color = if (!primary && !secondary) colors.divider else Color.Transparent,
                shape = RoundedCornerShape(22.dp),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                onAction()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = fs(15),
            fontWeight = FontWeight.Medium,
            color = when {
                primary -> Color.White
                secondary -> colors.textSecondary
                else -> colors.textPrimary
            },
        )
    }
}

// ===== 完整《隐私政策》弹窗（页内覆盖层；正文与 docs/PRIVACY.md 同源逐节收录）=====

@Composable
private fun OnbOverlay(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val colors = TpTheme.colors
    val cfg = LocalConfiguration.current
    val landscape = cfg.screenWidthDp > cfg.screenHeightDp
    // 遮罩：竖屏原值 0.06 不动（保持既有观感）；横屏加深到 0.34 —— 横屏背景为白色两栏卡，
    // 遮罩太淡时弹窗白卡与背景白卡肉眼连成一片（截图「像被裁一半」的观感根因）。
    val scrimAlpha = if (landscape) 0.34f else 0.06f
    // 横屏卡片宽度放宽到 560dp 封顶（大屏空间更大、行宽依然克制）；竖屏仍 400dp
    val cardMaxW = if (landscape) 560.dp else 400.dp
    BackHandler { onDismiss() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onDismiss() },
        )
        // 卡片居中层：横屏加系统栏避让（矮窗防卡片贴到状态栏 / 手势条）；竖屏保持原居中方式零变化
        Box(
            Modifier
                .fillMaxSize()
                .then(if (landscape) Modifier.systemBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp) else Modifier.padding(horizontal = 24.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .widthIn(max = cardMaxW)
                    .fillMaxWidth()
                    .background(colors.bgElevated, RoundedCornerShape(32.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { }
                    .padding(horizontal = 20.dp, vertical = 22.dp),
            ) { content() }
        }
    }
}

@Composable
private fun OnbPrivacyFullDialog(onOpenOnline: () -> Unit, onDismiss: () -> Unit) {
    val colors = TpTheme.colors
    // 正文滚动区高度：竖屏原值 420dp；横屏矮窗按「窗口高 − 系统栏 − 弹窗固定组件」收敛。
    // 对齐鸿蒙 max(160, min(420, h - 300))，再扣掉状态栏/手势条 inset（横屏矮窗不再顶出屏幕）。
    val cfg = LocalConfiguration.current
    val ins = WindowInsets.systemBars.asPaddingValues()
    val insetV = (ins.calculateTopPadding() + ins.calculateBottomPadding()).value
    val scrollH = if (cfg.screenWidthDp > cfg.screenHeightDp) {
        maxOf(120, minOf(420, (cfg.screenHeightDp - insetV - 300).toInt()))
    } else {
        420
    }
    OnbOverlay(onDismiss = onDismiss) {
        Text("隐私政策", fontSize = fs(17), fontWeight = FontWeight.Medium, color = colors.textPrimary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text(
            "生效日期 / 最后更新：2026 年 9 月 11 日 · 适用版本：TiebaPura v1.0.0 及以上",
            fontSize = fs(11),
            color = colors.textTertiary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .height(scrollH.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OnbSecBody("TiebaPura（\"本应用\"）由个人开发者 a307608689-afk（\"我们\"）独立开发与维护，是第三方非官方百度贴吧客户端。本应用与百度公司及其关联企业无任何关系，未获得百度任何形式的背书；\"百度\"\"百度贴吧\"及相关标识、数据、接口与服务的全部权利均归百度所有。")
            OnbSecBody("我们不会以「您使用本应用即视为同意」的方式取得您的授权：只有您主动点击「同意并继续」后，我们才开始处理相关信息；若点击「不同意」，应用将直接退出，不收集或处理您的任何信息。")
            OnbSecTitle("一、我们收集哪些信息")
            OnbSecBody("您主动提供：登录态 Cookie（BDUSS / STOKEN，网页登录流程由百度接口返回）；账号公开信息（用户名、头像 URL、UID、吧内等级）；发布内容（发帖时经官方接口提交）；搜索关键词（仅作请求参数，不在本地保存）。")
            OnbSecBody("使用中自动产生：网络请求公共参数（User-Agent / Referer / 客户端版本号）；本地缓存（帖子列表、详情、图片、头像，LRU 策略自动清理）；阅读历史（仅存本机）。")
            OnbSecBody("设备权限：仅申请网络访问（INTERNET）、网络状态（ACCESS_NETWORK_STATE）、前台服务（FOREGROUND_SERVICE / FOREGROUND_SERVICE_DATA_SYNC，仅用于你主动发起的一键签到后台任务）与通知（POST_NOTIFICATIONS，仅在你主动点按「一键签到 / 后台签到」时申请，可随时在系统设置中关闭）。不申请通讯录、位置、相机、麦克风、短信、电话等与功能无关的权限。保存图片到相册通过系统相册接口（MediaStore / Photo Picker）实现；Android 8~9 因系统限制另需旧版存储权限（WRITE_EXTERNAL_STORAGE，仅用于保存图片），Android 10 及以上无需。")
            OnbSecTitle("二、我们如何使用您的信息")
            OnbSecBody("仅用于：展示贴吧内容、维持登录态、保存本地数据；执行你主动发起的操作（点赞、收藏、签到、发帖、搜索等）；异常请求的必要提示与拦截。不会用于声明未载明的目的，不做用户画像、自动化决策或个性化广告，不集成任何第三方广告 / 统计 / 崩溃上报 / 推送 SDK。")
            OnbSecTitle("三、信息的存储与保护")
            OnbSecBody("所有用户数据均存储在设备本地应用沙箱，不上传到任何由我们控制的服务器。登录 Cookie 加密保存；网络请求统一 HTTPS；签到前台服务仅在任务执行期间保持进程活跃，结束后即停止。")
            OnbSecTitle("四、信息的共享与披露")
            OnbSecBody("除声明所列情形外，不向第三方共享、转让或出售任何个人信息。使用应用功能时，必要信息会经百度贴吧官方接口与百度服务器交互，相关处理请参阅《百度隐私权保护声明》（baidu.com/duty/yinsiquan.html）与贴吧用户协议（tieba.baidu.com/tb/eula.html）。法律要求情形（法律法规 / 司法程序 / 紧急情况）除外。")
            OnbSecTitle("五、您的权利")
            OnbSecBody("访问与查看：应用内可查看账号、收藏、签到记录、浏览历史、屏蔽列表。删除与清除：浏览历史（我的 → 浏览历史 → 管理）、收藏（收藏页编辑模式）、退出登录（清除登录态）、卸载应用（清除全部本地数据）。撤回授权：系统设置 → 应用 → TiebaPura → 权限。投诉与反馈：通过第九条渠道，15 个工作日内答复。")
            OnbSecTitle("六、第三方服务")
            OnbSecBody("本应用涉及的第三方服务仅为百度贴吧官方公开接口与用户自行配置的 WebDAV 网盘（收藏与表情同步，凭据加密保存在本机），不嵌入任何其它第三方 SDK。")
            OnbSecTitle("七、未成年人保护")
            OnbSecBody("本应用为通用型工具客户端，不针对未成年人专门设计；未成年人应在监护人指导下使用。")
            OnbSecTitle("八、本声明的变更")
            OnbSecBody("非重大变更随应用版本更新发布；重大变更（收集范围扩大、用途变更、第三方共享规则变化）将同步递增政策版本号，并在下次启动时重新展示同意弹窗。历史版本可在 GitHub 仓库查看。")
            OnbSecTitle("九、联系我们")
            OnbSecBody("电子邮箱：a307608689@gmail.com；GitHub Issue（推荐）与仓库：github.com/a307608689-afk/TiebaPura-Android（Android 端）/ github.com/a307608689-afk/TiebaPura（HarmonyOS 端）。")
            OnbSecTitle("十、法律适用与争议解决")
            OnbSecBody("本声明的解释、效力及争议解决均适用中华人民共和国法律。")
            OnbSecTitle("附录 · 个人信息收集清单")
            OnbSecBody("登录态 Cookie：本地沙箱加密存储，请求贴吧接口时发送；账号公开信息：缓存展示，发送至百度；收藏条目 / 分类 / 备注：本地持久化，不发送（WebDAV 同步开启时经用户配置的网盘加密传输）；签到状态：本地持久化，签到请求时发送；屏蔽列表：本地持久化，不发送；字号 / 暗色 / 沉浸光感偏好：本地持久化，不发送；阅读历史：本地持久化，不发送；搜索关键词：不留存，请求时发送；发帖内容：不留存原文，提交至百度接口。")
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.bgSurface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onOpenOnline() },
                contentAlignment = Alignment.Center,
            ) { Text("在线查看全文", fontSize = fs(15), color = colors.textPrimary) }
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.brand)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onDismiss() },
                contentAlignment = Alignment.Center,
            ) { Text("关闭", fontSize = fs(15), color = Color.White) }
        }
    }
}

@Composable
private fun OnbSecTitle(t: String) {
    val colors = TpTheme.colors
    Text(
        t,
        fontSize = fs(15),
        fontWeight = FontWeight.Bold,
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    )
}

@Composable
private fun OnbSecBody(t: String) {
    val colors = TpTheme.colors
    Text(t, fontSize = fs(13), color = colors.textSecondary, lineHeight = fs(19), modifier = Modifier.fillMaxWidth())
}

// ===== 首帧隐私闸门（PRIVACY_AGREED 落后当前版本时全屏拦截；对齐鸿蒙 Index.PrivacyCard）=====

@Composable
fun PrivacyGateScreen(onAgree: () -> Unit, onReject: () -> Unit) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    var showFull by remember { mutableStateOf(false) }
    // 正文滚动区高度：竖屏 / 手机原值 236dp；横屏矮窗按可用高度收敛（防卡片溢出屏幕顶部）
    val gateCfg = LocalConfiguration.current
    val gateScrollH = if (gateCfg.screenWidthDp > gateCfg.screenHeightDp) {
        maxOf(120, minOf(236, gateCfg.screenHeightDp - 250))
    } else {
        236
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.bg),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .background(colors.bgCard, RoundedCornerShape(24.dp))
                .border(0.5.dp, colors.divider, RoundedCornerShape(24.dp))
                .padding(20.dp),
        ) {
            Text("隐私政策", fontSize = fs(19), fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(gateScrollH.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "欢迎使用 TiebaPura。本应用是第三方非官方百度贴吧客户端，由个人开发者 a307608689-afk 独立开发，与百度公司无任何关联。",
                    fontSize = fs(14),
                    color = colors.textSecondary,
                    lineHeight = fs(21),
                )
                Text("为向您提供服务，我们会：", fontSize = fs(14), color = colors.textSecondary, lineHeight = fs(21))
                Text(
                    "· 仅在您的设备本地保存登录态、收藏、浏览历史等数据，不上传至我们控制的服务器；\n" +
                        "· 为实现贴吧内容的浏览与检索，必要的请求参数会发送至百度贴吧官方接口；\n" +
                        "· 不申请通讯录、位置、相册、麦克风等与功能无关的任何权限；\n" +
                        "· 不含任何第三方广告、统计或推送 SDK；\n" +
                        "· 不进行用户画像与个性化推荐。",
                    fontSize = fs(14),
                    color = colors.textSecondary,
                    lineHeight = fs(21),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "查看完整《隐私政策》",
                fontSize = fs(14),
                color = colors.brand,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { showFull = true },
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "点击「同意并继续」表示您已阅读并同意上述政策；若不同意，您将无法使用本应用。",
                fontSize = fs(12),
                color = colors.textTertiary,
                lineHeight = fs(18),
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.bgElevated)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onReject() },
                    contentAlignment = Alignment.Center,
                ) { Text("不同意", fontSize = fs(15), color = colors.textSecondary) }
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.brand)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onAgree() },
                    contentAlignment = Alignment.Center,
                ) { Text("同意并继续", fontSize = fs(15), fontWeight = FontWeight.Medium, color = Color.White) }
            }
        }
    }
    if (showFull) {
        OnbPrivacyFullDialog(
            onOpenOnline = {
                runCatching {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(PRIVACY_POLICY_URL)))
                }.onFailure {
                    android.widget.Toast.makeText(context, "打开失败，请稍后重试", android.widget.Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showFull = false },
        )
    }
    // 合规闸门：返回键不生效，不允许绕过隐私政策弹窗进入应用（必须显式选择同意或不同意）
    BackHandler(enabled = true) { }
}
