package com.tiebapura.app.ui.component

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 一镜到底飞行层（单节点）：位置/尺寸/圆角由 [PreviewMorphController] 的同一 progress 派生，
 * 遮罩与预览内容 alpha 由宿主同源派生，本层只画飞行图 + 触摸屏障。
 *
 * progress 语义：Opening 0→1（源格 → 预览目标），Closing 1→0（预览目标 → 源格）。
 */
@Composable
fun MorphLayer(
    bitmap: Bitmap?,
    cornerRadiusPx: Float,
    modifier: Modifier = Modifier,
) {
    val phase = PreviewMorphController.phase
    val source = PreviewMorphController.sourceRect
    val target = PreviewMorphController.targetRect
    val progress = PreviewMorphController.progress
    if (phase == MorphPhase.Idle || phase == MorphPhase.Visible || source == null || target == null) return
    // 注意：不能因为 progress >= 1 就提前撤飞行层 —— 最后一段动画帧 progress 已到 1 但 phase 仍是
    // Opening/Closing，提前撤会出现一帧「黑底无图」→ 交接闪一下。飞行层必须画到 phase 翻转为止。
    val p = progress.coerceIn(0f, 1f)

    val density = LocalDensity.current
    val rect = source.lerpTo(target, p)
    val wDp = with(density) { rect.width.toDp() }
    val hDp = with(density) { rect.height.toDp() }
    val radiusDp = with(density) { (cornerRadiusPx * (1f - p)).toDp() }

    Box(modifier = modifier.fillMaxSize()) {
        // 触摸屏障：飞行期间吞掉所有手势，防连点/穿透
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(phase) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
        )
        Box(
            Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(wDp, hDp)
                .clip(RoundedCornerShape(radiusDp))
                .background(Color.Black),
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
