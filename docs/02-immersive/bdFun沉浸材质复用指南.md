# bdFun 沉浸材质体系复用指南（状态栏 / 顶栏 / 底栏 / 小白条）

> 研究对象：[QxTeak/bdFun](https://github.com/QxTeak/bdFun) @ `preview-7.0`（Compose Multiplatform 的 B 站第三方客户端）。
> 本文提炼其「高级材质 + 顶部模糊渐显带」的完整实现机制，整理为可迁移到自己 Compose 工程的方案。
> 源码取证方式：jsDelivr CDN（`cdn.jsdelivr.net/gh/QxTeak/bdFun@preview-7.0/...`），文末附完整源码索引。
> TeakUI 模块未声明独立开源协议，本文只记录机制与参数供学习参考，不要逐字拷贝其私有代码。

---

## 1. 依赖与引擎

```kotlin
// gradle/libs.versions.toml 实测值
miuix = "0.9.4"
implementation("top.yukonga.miuix.kmp:miuix-blur")   // backdrop 录制 + textureBlur / progressiveTextureBlur（RuntimeShader）
implementation("top.yukonga.miuix.kmp:miuix-glass")  // 官方玻璃物料原语（GlassMaterials / GlassStrokes）
implementation("top.yukonga.miuix.kmp:miuix-ui")     // Miuix 主题（MiuixTheme.colorScheme）
implementation("io.github.kyant0:shapes:1.2.0")      // Capsule 连续圆角形状
```

**引擎 API 面（miuix-blur，与 Kyant0 backdrop 同思路）：**

| API | 作用 |
|---|---|
| `rememberLayerBackdrop { drawRect(底色); drawContent() }` | 创建录制器；lambda 可先铺底色再录内容（保证采样源不透明） |
| `Modifier.layerBackdrop(backdrop)` | 挂在**内容层**上，实时录制该子树的画面 |
| `Modifier.textureBlur(backdrop, shape, blurRadius, noiseCoefficient, colors)` | 整块纹理模糊 |
| `Modifier.progressiveTextureBlur(backdrop, shape, blurRadius, gradient: ProgressiveBlur, colors)` | **渐进模糊**：blurRadius 全额 → 沿 gradient 渐弱到清晰 |
| `ProgressiveBlur.Top.copy(startFraction, endFraction, curve)` | 渐进区间：`startFraction` 以上全额模糊，到 `endFraction` 渐弱为零，`curve` 控制衰减曲线 |
| `BlurDefaults.blurColors(blendColors = [BlendColorEntry(色.copy(alpha))], brightness, contrast, saturation)` | 模糊结果的调色/染色 |
| `top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported()` | RuntimeShader 能力门控（AGSL，API 33+） |

**miuix-glass 官方物料**（bdFun 的 TeakUI 原样使用，不自造 shader）：

| 物料 | 用途 |
|---|---|
| `GlassMaterials.actionBarMask(isDark)` | 顶栏（TopBar 角色） |
| `GlassMaterials.puredThinGlass(isDark)` | 悬浮底栏（FloatingBar 角色） |
| `GlassMaterials.popupViewGlass(isDark)` | 弹层（Panel 角色） |
| `GlassStrokes.forTheme(isDark)` / `GlassDefaults.style(isDark)` / `glass(backdrop, shape, style, material, stroke, shading, tint)` | 描边 / 风格 / 总入口 |

---

## 2. 总体架构：录制—消费模型 + 进度模型

### 2.1 z 序（MainScaffold 实测结构，自底向上）

```
Box（根，fillMaxSize + background）
├─ Box（搜索底层 teakSearchUnderlay）
│   ├─ Box(Modifier.layerBackdrop(backdrop))     ← 底栏玻璃的采样源 = 整个页面内容
│   │   └─ MainTabPager（主内容 pager）
│   ├─ ScrollTopButton
│   └─ MainSearchLayer
│
├─ MainHomeChrome / MainMineChrome / MainFeedChrome   ← 顶栏挂采集层之外！
├─ Box(graphicsLayer{退场动画}) { MainShellNavigation } ← 底栏导航（悬浮胶囊/经典贴边）
└─ MainBottomSearchLayer（最顶：底栏搜索一镜到底层）
```

两条铁律（源码注释原文归纳）：

1. **顶栏刻意挂在 `layerBackdrop` 采集层之外**：底栏搜索「一镜到底」会把内容整体上移并模糊，顶栏只跟缩放和淡出——不额外位移，避免双重运动。
2. **底栏渐隐 shade 不进入玻璃采样树**（注释原话「不进入玻璃采样树」），避免玻璃把渐隐带照进去。

### 2.2 进度模型（滚动 → 材质强度）

```
列表滚动（snapshotFlow 采集 firstVisibleItemIndex + offset）
  → TeakPageScrollState.materialProgress（smoothstep 映射，见 §4.1）
  → CompositionLocal: LocalTopBarScrollProgress
  → ProgressiveTopBarMaterial 内 animateFloatAsState(tween(280ms, FastOutSlowInEasing))
  → 背景 alpha / 按钮材质进度 / 分段条 materialAlpha 全部吃同一个进度
```

要点：**进度只有一个来源、一处平滑**。所有消费方（材质 alpha、顶栏按钮玻璃 alpha、分段条 `LocalTopBarButtonMaterialProgress`）读同一个值，保证材质、按钮、分段条一起「长出来」，不会出现按钮先实、带后糊的错拍。

---

## 3. 状态栏沉浸

bdFun 的做法极简，全部围绕 `enableEdgeToEdge()`：

```kotlin
// MainActivity.onCreate
enableEdgeToEdge()   // 隐式完成 setDecorFitsSystemWindows(false) + 透明系统栏 + 图标色自适应
```

- **不手动设 `statusBarColor` / `WindowCompat`**，一切交给 activity-compose 的 edge-to-edge；
- 顶栏容器高度 = 内容高 + `WindowInsets.statusBars` 顶高，内部 `Column.statusBarsPadding()`：

```kotlin
// HomeTopBar.kt（实测原样）
val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
Box(modifier = modifier.fillMaxWidth().height(totalHeight + statusBarTop)) {
    HomeTopBarBackground(classic)                     // 材质层：铺满含状态栏区
    Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {  // 内容：从状态栏下开始
        ...
    }
}
```

即「**材质伸进状态栏、内容躲开状态栏**」——模糊渐显带覆盖到屏幕最顶端（状态栏图标浮在材质上），文字按钮只从 insets 下方排布。

- 全屏覆盖层（图片查看器 `PhotoViewerRoot`）挂在 `setContent` **窗口最外层**，才能盖住底栏、顶栏和状态栏（源码注释：和 Telegram 一致）。

---

## 4. 顶部模糊渐显带（核心章节）

效果定义：内容未滚动时顶栏完全透明；往下滚动一点点，顶栏从「底部清晰、顶部全糊」的渐变模糊带平滑长出来，与内容之间**没有接缝**。

### 4.1 进度来源与手感（TeakPageScrollState）

```kotlin
// TeakPageChrome.kt（实测原样）
internal fun resolveTeakMaterialProgress(distanceDp: Float): Float {
    val p = ((distanceDp - 4f) / 24f).coerceIn(0f, 1f)
    return p * p * (3f - 2f - 2f * p)   // 原文为 p*p*(3-2p) smoothstep
}
```

- **4dp 死区 + 24dp 上升区**：轻抖不触发、一滚就完整出现，smoothstep 保证首尾速度为零；
- `firstVisibleItemIndex > 0` 直接视为完全折叠（progress = 1）；
- 采集端用 `snapshotFlow { firstVisibleItemIndex to firstVisibleItemScrollOffset }`，注释强调「Smoothstep from Deadliner's actual-position observer; never integrates gesture deltas」——**用真实位置观察，绝不累计手势增量**（手势增量会漂移、回弹会污染）。

### 4.2 ProgressiveTopBarMaterial：双槽 SubcomposeLayout

```kotlin
SubcomposeLayout {
    // 槽 A（背景）：ProgressiveTopBarBackground —— 材质，画在下层
    // 槽 B（内容）：TopBarGlassShadowHost { Box { content() } } —— 真实顶栏内容
    // 两个槽都 place 在 (0,0)，材质永远在内容脚下
}
```

**材质高度的推导**（保证渐隐带的「透明端」伸到顶栏下方足够远，视觉上没有裁切硬边）：

```kotlin
occupiedHeight   = max(顶栏测量高, statusBarTop + 56dp 最小内容高)
materialHeight   = ceil(occupiedHeight / 0.75) - 18dp   // ContentEndFraction=0.75，Trim 6dp + Clearance 12dp
```

即模糊带比可见顶栏高 33%，渐变「归零端」藏在顶栏内容下方 12dp 之外。

### 4.3 路径一（高级材质）：官方玻璃 + DstIn 渐隐遮罩

```kotlin
// ProgressiveTopBarBackground（实测原样，简化保留结构）
if (useOfficialMiuixGlass && textureBlurEnabled && backdrop != null && isRuntimeShaderSupported()) {
    Box(
        modifier.then(samplingShift).graphicsLayer {
            alpha = materialProgress                      // 滚动进度 = 整体透明度
            compositingStrategy = CompositingStrategy.Offscreen  // 关键：离屏合成才能 DstIn
        }.drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.White,
                    ProgressiveTopBarBlurFadeStart to Color.White,  // 0.62
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,              // 只保留 alpha：顶部实、底部渐隐
            )
        }.officialMiuixGlassMaterial(                     // actionBarMask 玻璃，无自定义 shader 参数
            backdrop = backdrop, shape = RectangleShape,
            isDark = ..., role = GlassSurfaceRole.TopBar,
        )
    )
    return
}
```

渐显带的本质 = **模糊/玻璃材质 × 垂直 alpha 遮罩**。材质本身整块均匀，用 `Offscreen + DstIn` 的三色标垂直渐变（`0f 白 → 0.62 白 → 1f 透明`）把底部「擦掉」。

#### 4.3.1 无边界 chrome 必须关掉描边（安卓版实测踩坑）

渐显带是一块「**整屏宽 + 直角 + 从屏幕顶伸到正文下方**」的矩形。如果直接复用一个带边缘装饰的玻璃件，会出两个问题：

1. **左右两条竖边正好压在屏幕左右边缘** —— 玻璃件默认带 `1dp divider 描边`（安卓版 `GlassEdge.Outline`）。
   静止时材质 `alpha = 0` 看不见，一旦滚动、图片从底下经过，就是一条**贴着屏幕边的白亮线**；
   而且 `DstIn` 只擦底部 38%（`0.62 → 1f`），上半段的竖边完整保留，所以整段都可见。
2. **lens 折射在边缘留一圈亮边** —— `Full` 档的 `lens` 是按「有边界的玻璃」设计的，
   渐隐带没有边界语义，折射没有视觉意义，只会显形。

正确做法（安卓版 `ProgressiveTopBarMaterial` 已按此落地）：

- 边缘装饰档增加 **`None`**：无描边、无柔光（Highlight）、无内高光；
- 材质档降到 **`Lite`**：只保留 vibrancy + blur，不要 `Full` 的 lens；
- 最终只留 tint + blur 的雾面，边缘完全干净。

判据：**这条 chrome 有没有「边界」语义？**

| chrome | 有边界？ | 档位 |
|---|---|---|
| 胶囊 / 圆钮 / 分段条 / 底栏 | 有 | `Highlight` + `Full` |
| 面板 / 菜单 / 弹窗 | 有 | `Outline` + `Full` |
| 渐显带 / 渐隐 shade / 遮罩 | **没有** | `None` + `Lite` |

### 4.4 路径二（回退）：progressiveTextureBlur + 染色渐变

```kotlin
Box(modifier = modifier.graphicsLayer(alpha = materialProgress)) {
    // 模糊层：ProgressiveBlur.Top(start=0.62, end=1.0, curve=1.25)，radius=16
    Box(Modifier.matchParentSize().then(samplingShift)
        .progressiveTopBarBackdrop(backdrop, blurRadius = blurRadius))
    // 染色层：surface@0.66 → 0.80 处全透明（给顶栏文字压底色）
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(
        0f to surface.copy(alpha = 0.66f),
        0.80f to Color.Transparent,
        1f to Color.Transparent,
    )))
}
```

### 4.5 一镜到底采样补偿（「取景框」技法，源码注释精华）

底栏搜索展开时内容整体上移并模糊，顶栏画在变换之外，采样会错位。补偿方式：

```kotlin
// 布局下移、绘制上移，净位移为 0；被移动的只是"取景框"。
val samplingShift = Modifier
    .offset(y = shiftDp)                          // 布局下移内容上移量
    .graphicsLayer { translationY = -lift }       // 绘制上移抵消
// 同时把内容自身叠加的模糊量补进采样半径：
blurRadius = 16f + underlayBlurPx.toDp()
```

> 这是 backdrop 类方案通用的坑：**backdrop 录的是变换之前的画面，凡消费者与录制者不同步变换，就要做取景补偿**。位移用「offset + 反向 translationY」实现（画面不动、取景跟着走），模糊量直接加进 blurRadius。

### 4.6 动画纪律（MainTopBarChrome 源码注释，四条规则）

1. 材质层（渐进模糊+玻璃）**只做淡出，不缩放**；
2. 缩放/横移交给内容层——否则模糊采样矩形跟着缩到 0.9，动画里会切出一条清晰/模糊的硬边；
3. 一镜到底时顶栏采样要按内容同样的位移和模糊量补偿，接缝才不露（§4.5）;
4. 搜索页打开时采样源切到搜索页自己的 backdrop，进度也切到搜索页的滚动进度（`CompositionLocalProvider` 换 `LocalTeakBackdrop` + `LocalTopBarScrollProgress`）。

### 4.7 参数速查表（TeakChromeDefaults 实测值）

| 参数 | 值 | 含义 |
|---|---|---|
| `BarBlurRadius` | 16f | 渐显带模糊半径（textureBlur 域，px 系） |
| `BarTintAlpha` | 0.66f | 染色渐变顶部 alpha |
| `BarBlurStartFraction` | 0.62f | 渐进模糊全额模糊区下界（占比） |
| `BarBlurEndFraction` | 1f | 渐进模糊归零端 |
| `BarBlurCurve` | 1.25f | 衰减曲线指数 |
| `ProgressiveTopBarOverlayEndFraction` | 0.80f | tint 渐变透明端 |
| `ProgressiveTopBarContentEndFraction` | 0.75f | 材质高度推导除数 |
| `ProgressiveTopBarMinimumContentHeightDp` | 56f | 最小内容高（occupied 下限） |
| `MaterialHeightTrimDp + BottomClearanceDp` | 6 + 12dp | 材质高度裁切 |
| 进度动画 | tween(280ms, FastOutSlowInEasing) | 进度平滑 |
| 进度映射 | smoothstep((d−4)/24) | 4dp 死区 / 24dp 上升 |

---

## 5. 底栏

### 5.1 悬浮胶囊（HyperOS 风格）

外层职责链（MainFloatingNavigation 实测原样）：

```kotlin
Column(
    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        .graphicsLayer { alpha = tabBarAlpha; translationX = 让位量 }
        .blockTouches(tabBarCovered)      // 被盖住时先拦触摸
        .navigationBarsPadding()          // 小白条避让唯一入口
        .padding(start/end = 16dp(折叠 12dp), top = 12dp, bottom = 4dp + lift),
) { Row { TeakFloatingTabBar(...); 搜索钮 } }
```

几何常量（TeakFloatingTabBarDefaults 实测）：

| 常量 | 值 |
|---|---|
| Height / CollapsedHeight | 52dp / 40dp（滚动收起 lerp） |
| MaximumWidth / MaximumItemWidth | 320dp / 78dp |
| TabIconSize | 26dp |
| 内容 padding | 横 6dp / 纵 3dp |
| 容器形状 | `Capsule()`（kyant shapes 连续圆角胶囊） |

玻璃本体（TeakGlassSurface 调用）：

```kotlin
Box(Modifier.fillMaxSize()
    .teakFloatingNavigationShadow(shape = ContainerShape, isDark = isDark))  // 阴影挂外框，不挂玻璃裁剪内
{
    TeakGlassSurface(
        shape = ContainerShape,
        recipe = TeakGlassRecipes.floatingNavigation(fineTuning),
        interaction = GlassMaterialInteraction(
            refractionScale = if (pressed) 1.06f else 1f,   // 按压时折射增强
            highlightScale = if (pressed) 1.04f else 1f,
        ),
        backdrop = LocalTeakBackdrop.current,               // §2.2 的录制器
    ) { ...tabs... }
}
```

TeakGlassSurface 内部层级（实测）：

```
外层 Box：clip(shape) + flatBackground（alpha × (1−materialAlpha)，随材质出现而淡出）
玻璃层 Box：graphicsLayer(alpha=materialAlpha) → background(tint@0.90) → teakGlassMaterial(模糊/折射/描边)
高光层（可选强调态）：对角 linearGradient 光带（0f:0.12/0.18 → 0.34:0 → 0.78:0 → 1f:0.035/0.06）
content()
```

### 5.2 底栏渐隐 shade（内容在底栏后的「褪色带」）

**仅竖屏悬浮样式**提供；经典贴边栏不需要（它自身不透明）。实测原样：

```kotlin
// MainBottomNavigationShade.kt
val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
val height = navigationBottom + 4dp + lift + TeakFloatingTabBarDefaults.CurrentHeight + 24dp

Box(
    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(height)
        .graphicsLayer { alpha = barAlpha }     // 与底栏共用同一个显隐进度
        .background(Brush.verticalGradient(
            listOf(background.copy(alpha = 0f), background)   // 透明 → 页面底色
        )),
)
```

三个细节：
- 高度 = **小白条区 + 底栏几何 + 24dp 余量**，保证手势区颜色也被「洗」成页面底色；
- 与底栏**共用同一个 alpha 进度**（tabBarAlpha），一起淡入淡出；
- 不进入玻璃采样树（否则渐隐带会被玻璃照进去）。

### 5.3 显隐与遮挡

```kotlin
val tabBarCovered = searchVisible                        // 搜索/播放页盖住底栏
val tabBarAlpha = rememberManualProgress(if (covered) 0f else 1f, UiSwapDurationMs)
if (visual.tabBarAlpha > 0.01f) { Shade(...); 底栏本体(...) }   // 门控：低于 0.01 整块不绘制
```

- `blockTouches(tabBarCovered)`：底栏隐藏期间拦触摸，防误穿点击；
- 视频详情页隐藏底栏避免遮挡播放器控件；唱片（后台播放按钮）出现时底栏整体 `translationX` 让位而不是变宽。

### 5.4 经典贴边栏（对照方案）

```kotlin
ClassicTabBar(
    modifier = Modifier.align(BottomCenter).fillMaxWidth()
        .graphicsLayer { alpha = tabBarAlpha }
        .blockTouches(tabBarCovered)
        .navigationBarsPadding(),          // 贴边栏自己吃小白条 inset
)
```

贴边 = 不透明 + 分割线 + 无 shade；悬浮 = 半透明玻璃 + shade。**两套并存由样式开关分流，几何互不干扰。**

---

## 6. 小白条 / 手势条沉浸

- **避让唯一真源 = `Modifier.navigationBarsPadding()`**：悬浮胶囊外层、经典贴边栏、shade 高度三处全部用它（或直接读 `WindowInsets.navigationBars`），全工程没有第二套手势条几何；
- **悬浮底栏天然「浮在」小白条上方**：外层 `navigationBarsPadding()` 之后才放胶囊，胶囊不与手势区重叠，但 shade 的渐变覆盖到导航栏区，把内容透出的颜色在手势区洗成页面底色；
- **三键导航**：`navigationBarsPadding()` 自动吃掉导航栏高度，同一行代码自适应；
- **无系统导航条（隐藏手势条）**：`TeakChromeDefaults.RaisedBottomBarExtra = 16dp`——底栏/回复框额外抬高，`settings.bottomBarRaise` 开关控制，悬浮栏与 shade 的 lift 同步加这个值；
- bdFun 未做导航栏变色/隐藏小白条——**手势条永远由系统渲染，App 只负责让内容延伸到它下面 + 颜色洗底**。

---

## 7. 能力门控与降级链

每个材质消费点都是同一条判断链（实测归纳）：

```
1. TeakUiStyle.isClassic？          → 全平面：clip + background(surfaceContainer)，无玻璃无模糊
2. useOfficialMiuixGlass && textureBlurEnabled && backdrop != null
   && isRuntimeShaderSupported()    → 官方玻璃路径（GlassMaterials 原语）
3. enabled && blurEnabled && backdrop != null
                                    → 自研路径（textureBlur / progressiveTextureBlur）
4. 其余                              → background(纯色) 兜底
```

两个 CompositionLocal 控制全局开关：

```kotlin
LocalTeakMaterialSpec = staticCompositionLocalOf { TeakMaterialSpec() }  // enabled/blurEnabled/useOfficialMiuixGlass/fineTuning
LocalTeakBackdrop    = staticCompositionLocalOf<Backdrop?> { null }      // 页面壳提供
```

`TeakMaterialSpec` 关键默认值：`blurRadius=92f`（范围 28–256，超域按 `TeakMaterialLevel` 枚举线性插值饱和度）、`noiseCoefficient=0.095`、`saturation=radius 对应档位 × 1.05`、`navigationTintAlpha=0.90`、`topBarTintAlpha=0.85`。

---

## 8. 架构纪律与坑清单（全部来自 bdFun 源码注释/结构实证）

1. **页内控件严禁接入 `layerBackdrop` 采样自己所在的录制层**——RenderNode 互相引用 → hwui 无限递归闪退。页内玻璃控件（返回键/搜索条）刻意改画「半透明渐变底 + 1dp 上亮下暗描边 + 投影」假玻璃，观感与底栏一致但不采样。
2. **shade / 渐隐带不进玻璃采样树**。
3. **顶栏挂采集层外**（一镜到底双重运动）；采样错位用「offset 下移 + translationY 反向抵消」的取景框补偿 + blurRadius 补模糊量。
4. **材质层只淡出不缩放**，缩放/横移全给内容层，否则采样矩形缩小切出清晰/模糊硬边。
5. **描边必须与 background 挂同一条 modifier 链**——拆到子 Box 里 `fillMaxSize` 会把父 Box 撑到最大约束（TeakGlass.kt 注释实测）。
6. **阴影挂外框，不挂玻璃 clip 内**（TeakGlassIconButton 注释：elevation belongs to the outer frame, not the glass clip）。
7. **alpha ≤ 0.01 直接 return 不绘制**（顶栏 pageAlpha、底栏 tabBarAlpha 两处同款门控），隐藏态零绘制成本。
8. **滚动进度用真实位置观察**（snapshotFlow 读 firstVisibleItemIndex/offset），绝不累计手势增量——回弹/惯性会污染累计值。
9. **录制器 lambda 先铺底色再录内容**（`rememberLayerBackdrop { drawRect(backgroundColor); drawContent() }`），保证采样源不透明。
10. **进度单一来源**：所有消费方（材质、按钮、分段条）读同一个 CompositionLocal，一处平滑。
11. **无边界 chrome 不描边**：渐隐带 / shade / 遮罩是「整屏宽 + 直角」的材质，玻璃件默认的 1dp 描边会落在屏幕左右边缘，图片经过时就是一条白亮线；`lens` 折射同样会在边缘留亮边。这类 chrome 一律 `GlassEdge.None` + `GlassTier.Lite`（只留 tint + blur），详见 §4.3.1。

---

## 9. 落地 checklist（迁移到自己工程的最小路径）

1. 引依赖：`miuix-blur` + `miuix-glass` + `io.github.kyant0:shapes`（或用自己的 backdrop 库，机制同构）；
2. `MainActivity`：`enableEdgeToEdge()`，不碰 statusBarColor；
3. 建页面壳：`rememberLayerBackdrop { drawRect(bg); drawContent() }` → `CompositionLocalProvider(LocalTeakBackdrop provides it)`；
4. 内容层：`Box(Modifier.fillMaxSize().layerBackdrop(backdrop))`（顶栏、底栏、shade 都放这层外）；
5. 建滚动状态：snapshotFlow 采集 scroll 真实位置 → smoothstep((d−4)/24) → `LocalTopBarScrollProgress`；
6. 顶栏：容器 `height(内容高 + statusBarTop)`，内部 `statusBarsPadding()`；背景走 §4.3/§4.4 两路径 + DstIn 渐隐；材质高度 = occupied/0.75 − 18dp；
7. 底栏：外层 `blockTouches → navigationBarsPadding → padding(16/12dp)`；玻璃 = tint 底 + backdrop 模糊 + 外框阴影；选中指示器半透明色（暗色白@0.13 / 亮色黑@0.075）；
8. shade：`Brush.verticalGradient(transparent → background)`，高度 = navBars + 底栏几何 + 24dp，与底栏共用 alpha；
9. 能力门控：RuntimeShader 可用 → 官方玻璃；否则 textureBlur；否则纯色 background；`alpha<=0.01` return；
10. 回归项：一镜到底类全屏变换的采样补偿（§4.5）、页内控件不接 backdrop（坑 1）、暗/亮主题玻璃参数分流（`onSurface.luminance() > 0.5f` 判深色）。

---

## 10. 源码索引（jsDelivr @ preview-7.0 全部已读实证）

| 文件 | 内容 |
|---|---|
| `app/.../MainActivity.kt` | enableEdgeToEdge、PhotoViewerRoot 挂窗口根 |
| `app/.../shell/MainScaffold.kt` | z 序、layerBackdrop 采集层、顶栏挂采集层外 |
| `app/.../shell/MainTopBarChrome.kt` | 顶栏动画纪律四条、一镜到底 alpha 三层相乘 |
| `app/.../shell/MainHomeChrome.kt` | 首页顶栏组装、下拉指示器 statusBarsPadding |
| `app/.../shell/homebar/HomeTopBar.kt` | 顶栏几何（64dp + 状态栏）、statusBarsPadding、分段条折叠 |
| `app/.../shell/homebar/HomeTopBarBackground.kt` | classic/渐进两条背景路径选择 |
| `app/.../shell/MainBottomNavigation.kt` | 底栏三分支（悬浮/贴边/宽屏）、blockTouches、navigationBarsPadding |
| `app/.../shell/MainBottomNavigationShade.kt` | 底栏渐隐带（verticalGradient + navBars 高度） |
| `app/.../shell/MainBottomNavigationVisual.kt` | tabBarAlpha 显隐、唱片让位 |
| `app/.../shell/MainFloatingNavigation.kt` | 悬浮胶囊外层职责链 |
| `TeakUI/.../chrome/TeakPageScaffold.kt` | **TeakChromeDefaults 全部常量、teakProgressiveBarBlur/teakClassicBarGlass、TeakPageScaffold（录制器 + CompositionLocal 供给）、TeakTopBar/TeakLargeTitle** |
| `TeakUI/.../chrome/TeakPageChrome.kt` | TeakPageScrollState、smoothstep 进度映射、三类滚动容器采集 |
| `TeakUI/.../chrome/TeakProgressiveTopBar.kt` | **ProgressiveTopBarMaterial 双槽结构、高度推导、DstIn 渐隐、取景框补偿** |
| `TeakUI/.../chrome/TeakGlass.kt` | 页内假玻璃（坑 1 的实现） |
| `TeakUI/.../material/TeakMaterial.kt` | TeakMaterialSpec、LocalTeakBackdrop/LocalTeakMaterialSpec、advancedTextureBlur |
| `TeakUI/.../material/TeakMaterialFineTuning.kt` | 全套微调默认值（折射/色散/描边/高光/tint） |
| `TeakUI/.../material/TeakMaterialTuning.kt` | blur 半径范围 28/92/256 与饱和度插值 |
| `TeakUI/.../material/TeakGlassSurface.kt` | TeakGlassSurface 层级、TeakGlassIconButton（阴影挂外框） |
| `TeakUI/.../material/OfficialMiuixGlassMaterial.kt` | GlassSurfaceRole → GlassMaterials 物料映射 |
| `TeakUI/.../navigation/TeakFloatingTabBar.kt` | 悬浮底栏玻璃调用、手势（拖拽切 tab + 速度拉伸指示器） |
| `TeakUI/.../navigation/TeakFloatingTabBarDefaults.kt` | 底栏几何常量 |
| `gradle/libs.versions.toml` / `app/build.gradle.kts` / `settings.gradle.kts` | 依赖坐标、miuix 本地源码构建开关 |

> 未公开细节：`TeakGlassRecipes.floatingNavigation()`、`GlassMaterialModifier`（teakGlassMaterial 内部绘制链）、`TeakGlassShadow` profile 数值在 material 包其余文件中，本文按调用点行为归纳，未逐字展开。
