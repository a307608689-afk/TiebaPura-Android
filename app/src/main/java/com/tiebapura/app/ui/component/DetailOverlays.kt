package com.tiebapura.app.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tiebapura.app.ui.theme.Motion
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable

@Composable
private fun OverlayScaffold(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = TpTheme.colors
    val density = LocalDensity.current
    val risePx = with(density) { 24.dp.roundToPx() }
    val sinkPx = with(density) { 12.dp.roundToPx() }
    val easeIn = FastOutLinearInEasing

    // 遮罩与卡片拆成两层独立动画：
    // - 遮罩只做 alpha（180ms EaseOut 入 / 160ms EaseIn 出），绝不参与缩放；
    // - 卡片 220ms EaseOut 入（淡入 160 + 0.92→1 + 上浮 24dp）/ 180ms EaseIn 出（1→0.96 + 下沉 12dp）。
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180, easing = Motion.EaseOut)),
            exit = fadeOut(tween(160, easing = easeIn)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onDismiss() },
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(160, easing = Motion.EaseOut)) +
                scaleIn(tween(220, easing = Motion.EaseOut), initialScale = 0.92f) +
                slideInVertically(tween(220, easing = Motion.EaseOut)) { risePx },
            exit = fadeOut(tween(180, easing = easeIn)) +
                scaleOut(tween(180, easing = easeIn), targetScale = 0.96f) +
                slideOutVertically(tween(180, easing = easeIn)) { sinkPx },
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.bgCard)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { },
            ) {
                content()
            }
        }
    }
}

@Composable
private fun OverlayActionRow(
    cancelLabel: String = "取消",
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    danger: Boolean = false,
    extra: (@Composable () -> Unit)? = null,
) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        val shape = RoundedCornerShape(22.dp)
        SolidSurface(
            modifier = Modifier.weight(1f).height(44.dp).tpClickable(shape) { onCancel() },
            shape = shape,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(cancelLabel, fontSize = fs(15), color = colors.textSecondary)
            }
        }
        extra?.invoke()
        Box(
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .clip(shape)
                .background(if (danger) colors.danger else colors.brand)
                .tpClickable(shape) { onConfirm() },
            contentAlignment = Alignment.Center,
        ) {
            Text(confirmLabel, fontSize = fs(15), fontWeight = FontWeight.Medium, color = Color.White)
        }
    }
}

/** 链接确认弹窗（F-120） */
@Composable
fun LinkConfirmOverlay(
    visible: Boolean,
    url: String,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    val colors = TpTheme.colors
    OverlayScaffold(visible, onDismiss) {
        Column(Modifier.padding(Spacing.xl)) {
            Text("是否跳转链接", fontSize = fs(17), fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text(
                url,
                fontSize = fs(13),
                color = colors.textSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Spacing.md),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                val shape = RoundedCornerShape(22.dp)
                SolidSurface(
                    modifier = Modifier.weight(1f).height(44.dp).tpClickable(shape) { onDismiss() },
                    shape = shape,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("取消", fontSize = fs(14), color = colors.textSecondary)
                    }
                }
                SolidSurface(
                    modifier = Modifier.weight(1f).height(44.dp).tpClickable(shape) { onCopy(url) },
                    shape = shape,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("复制链接", fontSize = fs(14), color = colors.textPrimary)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(shape)
                        .background(colors.brand)
                        .tpClickable(shape) { onOpen(url) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("打开", fontSize = fs(14), fontWeight = FontWeight.Medium, color = Color.White)
                }
            }
        }
    }
}

/** 收藏表情确认弹窗（F-132） */
@Composable
fun CollectMemeOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = TpTheme.colors
    OverlayScaffold(visible, onDismiss) {
        Column(Modifier.padding(Spacing.xl)) {
            Text("收藏该表情？", fontSize = fs(17), fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text(
                "收藏后可在回复面板「本地」中使用",
                fontSize = fs(13),
                color = colors.textSecondary,
                modifier = Modifier.padding(top = Spacing.sm),
            )
            OverlayActionRow(confirmLabel = "收藏", onCancel = onDismiss, onConfirm = onConfirm)
        }
    }
}

/**
 * 风险须知弹窗（F-133）：封号风险 + 不再提示 + 仍要发送。
 * 默认文案为回复须知；发帖等其它写入口可通过 title / message / confirmLabel 覆盖文案（同一套弹窗与开关）。
 */
@Composable
fun ReplyNoticeOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (dontShowAgain: Boolean) -> Unit,
    title: String = "回复须知",
    message: String = "回复内容由贴吧服务端校验。使用第三方客户端高频或异常回复可能触发风控、禁言甚至封号，请勿批量刷帖或发送违规内容。",
    confirmLabel: String = "仍要回复",
) {
    val colors = TpTheme.colors
    var dontShow by remember(visible) { mutableStateOf(false) }
    OverlayScaffold(visible, onDismiss) {
        Column(Modifier.padding(Spacing.xl)) {
            Text(title, fontSize = fs(17), fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text(
                message,
                fontSize = fs(13),
                color = colors.textSecondary,
                lineHeight = fs(20),
                modifier = Modifier.padding(top = Spacing.md),
            )
            Row(
                modifier = Modifier
                    .padding(top = Spacing.lg)
                    .tpClickable(RoundedCornerShape(8.dp)) { dontShow = !dontShow }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (dontShow) colors.brand else Color.Transparent)
                        .border(2.dp, if (dontShow) Color.Transparent else colors.textTertiary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (dontShow) Icon(TpIcons.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
                }
                Text("不再提示", fontSize = fs(13), color = colors.textSecondary)
            }
            OverlayActionRow(
                confirmLabel = confirmLabel,
                onCancel = onDismiss,
                onConfirm = { onConfirm(dontShow) },
            )
        }
    }
}

/** 楼层跳转弹窗（F-114） */
@Composable
fun JumpFloorOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val colors = TpTheme.colors
    var input by remember(visible) { mutableStateOf("") }
    OverlayScaffold(visible, onDismiss) {
        Column(Modifier.padding(Spacing.xl)) {
            Text("跳转楼层", fontSize = fs(17), fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text(
                "输入楼层号或楼层 pid",
                fontSize = fs(12),
                color = colors.textTertiary,
                modifier = Modifier.padding(top = Spacing.xs),
            )
            val shape = RoundedCornerShape(12.dp)
            SolidSurface(
                modifier = Modifier.fillMaxWidth().height(46.dp).padding(top = Spacing.md),
                shape = shape,
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = { v ->
                        input = v.filter { it.isDigit() }.take(20)
                    },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = fs(15), color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.brand),
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                            if (input.isEmpty()) {
                                Text("楼层号 / pid", fontSize = fs(14), color = colors.textTertiary)
                            }
                            inner()
                        }
                    },
                )
            }
            OverlayActionRow(
                confirmLabel = "定位",
                onCancel = onDismiss,
                onConfirm = { onConfirm(input.trim()) },
            )
        }
    }
}
