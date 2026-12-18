package com.tiebapura.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.tiebapura.app.ui.theme.BottomBarGap
import com.tiebapura.app.ui.theme.TpTheme

/**
 * 页面壳（bdFun 录制—消费模型的唯一实现入口）。
 *
 * z 序（与 bdFun MainScaffold 同构）：
 * ```
 * Box(bg)
 * ├─ Box(layerBackdrop) { content }   ← 采集层
 * ├─ topBar                          ← 采集层之外（防一镜到底双重运动）
 * └─ bottomBar（内部自带 shade）      ← shade 不进采样树
 * ```
 *
 * ## 顶栏几何（三段分离，**别再混用一个 height**）
 *
 * | 量 | 含义 | 默认 |
 * |---|---|---|
 * | [topBarContentHeight] | 顶栏**内容行**高（44 圆钮那一行） | 44dp |
 * | [topBarGap] | 内容行底 → 正文首项的间距 | 8dp |
 * | [topBarMaterialExtra] | 材质带比正文起点**多伸出去**多少（渐隐区） | 40dp |
 *
 * 正文首项起点 = statusBars + 44 + 8；材质带高度 = 正文起点 + 40。
 * 静止时材质 alpha=0（透明），所以多伸的 40dp 看不见；滚动后材质淡入，内容从材质下**渐隐穿过**——
 * 这正是 bdFun 渐显带的效果。若把正文起点也设成材质带高度，就会出现「顶部一大片留白」。
 *
 * ## 纪律
 * - **页内控件不准接 backdrop**（hwui 递归闪退），一律 [com.tiebapura.app.ui.theme.SolidSurface]；
 * - 所有 chrome 都从这里取 backdrop，禁止页面各自 rememberLayerBackdrop（同屏多份录制）。
 */
@Composable
fun PageShell(
    progress: Float,
    modifier: Modifier = Modifier,
    background: Color = TpTheme.colors.bg,
    topBarContentHeight: Dp = 44.dp,
    topBarGap: Dp = 8.dp,
    topBarMaterialExtra: Dp = 40.dp,
    bottomBarHeight: Dp = 66.dp,
    bottomBarGap: Dp = BottomBarGap,
    /**
     * 把本页自建的采样层回传给宿主（`RootTabs` 的固定底栏要采同一份）。
     *
     * 关键：**页面内部只注册一次录制**（包 body，不含顶栏/底栏），
     * 顶栏与底栏都在录制子树之外采样 → 既不会自引用递归（native 栈溢出），
     * 也保持真玻璃观感。
     */
    onBackdropCreated: ((Backdrop) -> Unit)? = null,
    /**
     * 冻结的状态栏高度（预览/图墙一镜到底期间传入）：非 null 时正文起点与材质带用它，
     * 避免系统栏 inset 回归动画导致顶栏/内容位移（对齐 Inkvol frozenStatusBarTop）。
     */
    frozenStatusTop: Dp? = null,
    topBar: @Composable (progress: Float, backdrop: Backdrop, materialHeight: Dp) -> Unit,
    bottomBar: (@Composable (progress: Float, backdrop: Backdrop) -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val statusTop = frozenStatusTop ?: WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // 正文起点：紧贴顶栏内容行下方
    val contentTop = statusTop + topBarContentHeight + topBarGap
    // 材质带：比正文起点多伸出一段，供渐隐
    val materialHeight = contentTop + topBarMaterialExtra

    val backdrop = rememberLayerBackdrop(onDraw = {
        // 先铺底色再录内容：保证采样源不透明
        drawRect(background)
        drawContent()
    })
    // 回传给宿主：固定底栏要用同一份（底栏在录制子树之外，不会递归）
    LaunchedEffect(backdrop) { onBackdropCreated?.invoke(backdrop) }

    Box(modifier = modifier.fillMaxSize().background(background)) {

        val body: @Composable () -> Unit = {
            content(
                PaddingValues(
                    top = contentTop,
                    bottom = bottomBarHeight + bottomBarGap + navBottom + 12.dp,
                ),
            )
        }
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) { body() }

        // 顶栏 chrome：采集层之外
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
            topBar(progress, backdrop, materialHeight)
        }

        if (bottomBar != null) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                bottomBar(1f, backdrop)
            }
        }
    }
}
