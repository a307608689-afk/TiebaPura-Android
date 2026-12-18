package com.tiebapura.app.ui.theme

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * 统一点击反馈（全站唯一入口，禁止直接写 `Modifier.clickable`）。
 *
 * 两条铁律：
 * 1. **先 `clip(shape)` 再 `clickable`** —— 否则涟漪按矩形边界绘制，圆角卡上会出现直角方块
 *    （这就是「点击阴影是直角、不协调」的根因）；
 * 2. 涟漪色用**品牌色低透明度**（默认 0.12），不用 M3 默认灰 —— 灰波纹落在浅色卡上像脏污，
 *    深色下又发白。
 */
@Composable
fun Modifier.tpClickable(
    shape: Shape = RoundedCornerShape(0.dp),
    enabled: Boolean = true,
    rippleAlpha: Float = 0.12f,
    onClick: () -> Unit,
): Modifier {
    val colors = TpTheme.colors
    val interaction = remember { MutableInteractionSource() }
    return this
        .clip(shape)
        .clickable(
            interactionSource = interaction,
            indication = ripple(color = colors.brand.copy(alpha = rippleAlpha)),
            enabled = enabled,
            onClick = onClick,
        )
}

/** 卡片形状的快捷入口（26dp 连续圆角，与 ThreadCard / 楼层卡一致） */
@Composable
fun Modifier.tpClickableCard(onClick: () -> Unit): Modifier =
    tpClickable(shape = RoundedCornerShape(Radius.card), onClick = onClick)

/**
 * 统一点击 + 长按反馈（与 [tpClickable] 同口径：先 `clip` 再手势；品牌色低透明度涟漪）。
 *
 * 为什么要它：原生 `combinedClickable` 不传 `indication` 时吃平台默认 `LocalIndication`
 * （M3 默认近黑/深灰涟漪），落在浅色卡上就是一团「黑色阴影」。页面里禁止再直接写 `combinedClickable`。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tpCombinedClickable(
    shape: Shape = RoundedCornerShape(0.dp),
    enabled: Boolean = true,
    rippleAlpha: Float = 0.12f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val colors = TpTheme.colors
    val interaction = remember { MutableInteractionSource() }
    return this
        .clip(shape)
        .combinedClickable(
            interactionSource = interaction,
            indication = ripple(color = colors.brand.copy(alpha = rippleAlpha)),
            enabled = enabled,
            onLongClick = onLongClick,
            onClick = onClick,
        )
}
