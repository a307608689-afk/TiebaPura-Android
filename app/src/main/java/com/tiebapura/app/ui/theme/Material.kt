package com.tiebapura.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangularShape

/**
 * 材质层（bdFun 录制—消费模型的 R1 实现）。
 *
 * 铁律（规范 §3）：
 * 1. chrome（顶栏/底栏/渐隐 shade）挂在**采集层之外**，通过 backdrop 采样；
 * 2. 页内控件**严禁**采样自己所在的录制层（hwui 递归闪退）→ 走 [SolidSurface]；
 * 3. 材质层只淡出不缩放；渐隐 shade 不进采样树；
 * 4. 阴影挂外框（本实现默认不画阴影，避免灰边）。
 */

enum class GlassTier { Full, Lite, None }

/**
 * 边缘装饰档位。
 *
 * - [Highlight]：柔光高光（胶囊 / 圆钮这类**有明确边界**的控件）；
 * - [Outline]：1dp `divider` 实线描边（面板 / 菜单）；
 * - [None]：**完全无边缘装饰** —— 用于「渐隐雾面」这类**没有边界**的 chrome
 *   （顶部渐显带）。它的左右边正好压在屏幕边缘，一旦有描边，
 *   图片滚过时就是一条白亮线。
 */
enum class GlassEdge { Highlight, Outline, None }

/** 平台能力：真模糊 = RenderEffect（API 31+），折射/色散 = RuntimeShader（API 33+） */
object GlassCapabilities {
    val blurSupported: Boolean by lazy {
        runCatching { isRenderEffectSupported() }.getOrDefault(false)
    }
    val refractionSupported: Boolean by lazy {
        runCatching { isRuntimeShaderSupported() }.getOrDefault(false)
    }
}

/** 连续曲率胶囊（iOS 26 观感来源；lens 只吃 RoundedRectangularShape / CornerBasedShape） */
val GlassCapsuleShape: Shape = Capsule()

object GlassDefaults {

    @Composable
    fun surfaceTint(): Color {
        val c = TpTheme.colors
        // 深色：黑 55% 压暗；浅色：白 52% 纱面（对齐 Inkvol 实证值）
        return if (c.isDark) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.52f)
    }

    @Composable
    fun outlineColor(): Color {
        val c = TpTheme.colors
        return if (c.isDark) c.divider.copy(alpha = 0.22f) else c.divider.copy(alpha = 0.35f)
    }

    @Composable
    fun fallbackBrush(tint: Color): Brush {
        val dark = TpTheme.colors.isDark
        val top = tint.copy(alpha = if (dark) 0.72f else 0.86f)
        val bottom = tint.copy(alpha = if (dark) 0.56f else 0.70f)
        return remember(tint, dark) { Brush.verticalGradient(listOf(top, bottom)) }
    }
}

/**
 * 玻璃表面（chrome 专用入口）。
 *
 * @param tier Full = vibrancy + blur + lens；Lite = vibrancy + blur；None = 渐变实底兜底
 */
@Composable
fun GlassSurface(
    backdrop: Backdrop?,
    shape: Shape,
    tier: GlassTier = GlassTier.Full,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    blurRadius: Dp = 6.dp,
    refractionHeight: Dp = 14.dp,
    refractionAmount: Dp = 10.dp,
    highlightAlpha: Float = 0.5f,
    innerGlowAlpha: Float = 0.08f,
    edge: GlassEdge = GlassEdge.Highlight,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val surfaceTint = if (tint == Color.Unspecified) GlassDefaults.surfaceTint() else tint
    val outline = GlassDefaults.outlineColor()

    val canRefract = GlassCapabilities.refractionSupported && shape.supportsLens()
    val useBackdrop = tier != GlassTier.None && backdrop != null && GlassCapabilities.blurSupported

    val isOutlined = edge == GlassEdge.Outline
    val isEdgeNone = edge == GlassEdge.None
    // None：无描边、无柔光、无内高光 —— 任何边缘效果在「无边界的渐隐带」上都会显形
    val effHighlight = when {
        isEdgeNone -> 0f
        isOutlined -> highlightAlpha * 0.12f
        else -> highlightAlpha
    }
    val effInnerGlow = when {
        isEdgeNone -> 0f
        isOutlined -> innerGlowAlpha * 0.35f
        else -> innerGlowAlpha
    }

    val highlight = if (effHighlight > 0.01f) {
        remember(effHighlight) { Highlight(width = 0.6.dp, blurRadius = 1.0.dp, alpha = effHighlight) }
    } else {
        null
    }
    val shapeProvider: () -> Shape = remember(shape) { { shape } }
    val highlightProvider: () -> Highlight? = remember(highlight) { { highlight } }

    val glassModifier = if (useBackdrop) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = shapeProvider,
            effects = {
                vibrancy()
                blur(blurRadius.toPx())
                if (tier == GlassTier.Full && canRefract) {
                    lens(
                        refractionHeight = refractionHeight.toPx(),
                        refractionAmount = refractionAmount.toPx(),
                        depthEffect = false,
                        chromaticAberration = false,
                    )
                }
            },
            highlight = highlightProvider,
            shadow = { null },
            layerBlock = layerBlock,
            onDrawSurface = {
                drawRect(surfaceTint)
                drawInnerGlow(effInnerGlow)
            },
        )
    } else {
        Modifier
            .clip(shape)
            .background(GlassDefaults.fallbackBrush(surfaceTint))
            .border(width = 0.5.dp, color = outline, shape = shape)
    }

    val finalModifier = if (isOutlined) {
        glassModifier.border(width = 0.5.dp, color = TpTheme.colors.divider, shape = shape)
    } else {
        glassModifier
    }

    Box(modifier = modifier.then(finalModifier), content = content)
}

/** 胶囊玻璃（底栏 / 评论岛 / 分段胶囊） */
@Composable
fun GlassCapsule(
    backdrop: Backdrop?,
    tier: GlassTier = GlassTier.Full,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    blurRadius: Dp = 6.dp,
    edge: GlassEdge = GlassEdge.Highlight,
    highlightAlpha: Float = 0.5f,
    content: @Composable BoxScope.() -> Unit = {},
) {
    GlassSurface(
        backdrop = backdrop,
        shape = GlassCapsuleShape,
        tier = tier,
        modifier = modifier,
        tint = tint,
        blurRadius = blurRadius,
        edge = edge,
        highlightAlpha = highlightAlpha,
        content = content,
    )
}

/** 圆角玻璃（弹窗 / 面板） */
@Composable
fun GlassRounded(
    backdrop: Backdrop?,
    radius: Dp,
    tier: GlassTier = GlassTier.Full,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    blurRadius: Dp = 6.dp,
    edge: GlassEdge = GlassEdge.Highlight,
    highlightAlpha: Float = 0.5f,
    content: @Composable BoxScope.() -> Unit = {},
) {
    GlassSurface(
        backdrop = backdrop,
        shape = remember(radius) { RoundedCornerShape(radius) },
        tier = tier,
        modifier = modifier,
        tint = tint,
        blurRadius = blurRadius,
        edge = edge,
        highlightAlpha = highlightAlpha,
        content = content,
    )
}

/**
 * 假玻璃（页内控件专用，永不采样）。
 * 渐变底 + 1dp 描边 + 顶部内高光；观感与 chrome 对齐。
 */
@Composable
fun SolidSurface(
    modifier: Modifier = Modifier,
    shape: Shape = GlassCapsuleShape,
    alpha: Float = 1f,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val tint = GlassDefaults.surfaceTint()
    Box(
        modifier = modifier
            .clip(shape)
            .background(GlassDefaults.fallbackBrush(tint.copy(alpha = tint.alpha * alpha)))
            .border(width = 0.5.dp, color = GlassDefaults.outlineColor(), shape = shape),
        content = content,
    )
}

/**
 * 顶部渐显带（bdFun §4.3 的 R1 等价）：整块模糊 × 垂直 alpha 遮罩。
 *
 * 结构：外层 alpha = 进度（只淡不缩放）→ Offscreen 合成 → DstIn 三色标渐变
 * （0f 白 → 0.62 白 → 1f 透明）把底部擦掉，与内容之间无接缝。
 *
 * **无边框（`GlassEdge.None`）**：这块矩形是整屏宽 + 直角，任何描边都会落在
 * 屏幕左右边缘 —— 图片滚过时就是一条白亮线。它本身也没有「边界」语义，
 * 所以描边、柔光、内高光、lens 折射全部关掉，只留 tint + blur 的雾面。
 */
@Composable
fun ProgressiveTopBarMaterial(
    progress: Float,
    backdrop: Backdrop?,
    height: Dp,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 16.dp,
    /**
     * 是否用玻璃采样。
     *
     * **必须为 false 的场景**：顶栏与底栏共用同一份根层 backdrop 时（底栏固定后），
     * 顶栏本身就在这份 backdrop 的渲染子树里，再去采样它 = **自引用递归**，
     * 实测直接 native 栈溢出（`SIGSEGV` / `RenderNode::prepareTreeImpl`）。
     * 关掉采样后改用底色渐隐，观感差异很小。
     */
    useBackdrop: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxWidth().height(height)) {
        if (progress > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = progress
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.White,
                                0.62f to Color.White,
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                if (useBackdrop && backdrop != null) {
                    GlassSurface(
                        backdrop = backdrop,
                        shape = RoundedCornerShape(0.dp),
                        // Lite：只要 vibrancy + blur。Full 的 lens 折射会在边缘留一圈亮边，
                        // 而这条带子要「无边界地渐隐」，任何边缘效果都会显形。
                        tier = GlassTier.Lite,
                        modifier = Modifier.fillMaxSize(),
                        blurRadius = blurRadius,
                        // None：去掉 1dp 描边 —— 这块矩形是整屏宽、直角，
                        // 左右两条竖边正好压在屏幕边缘，图片滚过时就是一条白亮线。
                        edge = GlassEdge.None,
                    )
                } else {
                    // 纯色渐隐（与 shade 同色系）：不采样，避免自引用递归
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(TpTheme.colors.bg.copy(alpha = 0.92f)),
                    )
                }
            }
        }
        content()
    }
}

/** 底栏渐隐 shade：透明 → 页面底色，与底栏共用 alpha，**不进采样树** */
@Composable
fun BottomShade(
    alpha: Float,
    height: Dp,
    color: Color = TpTheme.colors.bg,
    modifier: Modifier = Modifier,
) {
    if (alpha <= 0.01f) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { this.alpha = alpha }
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0f), color))),
    )
}

private fun DrawScope.drawInnerGlow(alpha: Float) {
    if (alpha <= 0f) return
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = alpha), Color.Transparent),
            startY = 0f,
            endY = size.height * 0.85f,
        ),
    )
}

private fun Shape.supportsLens(): Boolean =
    this is RoundedRectangularShape || this is CornerBasedShape
