package com.tiebapura.app.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.tiebapura.app.ui.theme.Motion
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable

/**
 * 设置页通用组件（全站唯一实现，禁止各页自绘）。
 *
 * 行几何（对齐鸿蒙）：**标题 16 Medium / 副标 13 / 上下 padding 12**；
 * 个性化页是存量例外（18 / 20），通过 [SettingsCard] 的 `large` 参数切换。
 */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    large: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = TpTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card)),
    ) {
        content()
    }
}

/** 行分隔线（列表内相邻行之间） */
@Composable
fun SettingsDivider() {
    val colors = TpTheme.colors
    Divider(
        modifier = Modifier.padding(start = Spacing.lg),
        thickness = 0.5.dp,
        color = colors.divider,
    )
}

/** 导航行：图标 + 标题 + 副标 + chevron */
@Composable
fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    large: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    SettingsRowBase(large = large, onClick = onClick) {
        Icon(icon, null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = fs(if (large) 18 else 16),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
            )
            if (subtitle.isNotEmpty()) {
                Text(subtitle, fontSize = fs(13), color = colors.textTertiary)
            }
        }
        Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
    }
}

/** 开关行（可选前置图标，使用习惯页行左侧图标对齐上游） */
@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String = "",
    checked: Boolean,
    large: Boolean = false,
    icon: ImageVector? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = TpTheme.colors
    SettingsRowBase(large = large, onClick = { onCheckedChange(!checked) }) {
        if (icon != null) {
            Icon(icon, null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(Spacing.md))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = fs(if (large) 18 else 16),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
            )
            if (subtitle.isNotEmpty()) {
                Text(subtitle, fontSize = fs(13), color = colors.textTertiary)
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.brand,
            ),
        )
    }
}

/** 值行：右侧显示当前值（点击弹出档位选择或输入）；可选前置图标 */
@Composable
fun SettingsValueRow(
    title: String,
    subtitle: String = "",
    value: String = "",
    large: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    SettingsRowBase(large = large, onClick = onClick) {
        if (icon != null) {
            Icon(icon, null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(Spacing.md))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = fs(if (large) 18 else 16),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
            )
            if (subtitle.isNotEmpty()) {
                Text(subtitle, fontSize = fs(13), color = colors.textTertiary)
            }
        }
        if (value.isNotEmpty()) {
            Text(
                value,
                fontSize = fs(14),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
        }
        Spacer(Modifier.width(Spacing.xs))
        Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
    }
}

/** 纯动作行（无 chevron，如「导出日志」） */
@Composable
fun SettingsActionRow(
    title: String,
    subtitle: String = "",
    large: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    SettingsRowBase(large = large, onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = fs(if (large) 18 else 16),
                fontWeight = FontWeight.Medium,
                color = if (danger) colors.danger else colors.textPrimary,
            )
            if (subtitle.isNotEmpty()) {
                Text(subtitle, fontSize = fs(13), color = colors.textTertiary)
            }
        }
    }
}

/** 状态行（只读小字，如诊断「· 未开启」） */
@Composable
fun SettingsStatusRow(text: String) {
    val colors = TpTheme.colors
    Box(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
        Text(text, fontSize = fs(12), color = colors.textTertiary)
    }
}

@Composable
private fun SettingsRowBase(
    large: Boolean,
    onClick: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tpClickable(RoundedCornerShape(Radius.card)) { onClick() }
            .padding(horizontal = Spacing.lg, vertical = if (large) 20.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

// ---------------------------------------------------------------- 页内覆盖层（M5 B0）

/**
 * 页内覆盖层外壳（全站弹窗统一走这里；**禁止用 Compose `Dialog`**——
 * 独立窗口的触摸 / 输入法映射在本机实测不可靠，M3 签到浮层踩过）。
 *
 * - 遮罩 `#06000000` 180ms EaseOut 淡入，点击关闭；
 * - 卡片居中：淡入 160ms + scale 0.92→1 + 上浮 24dp，220ms EaseOut（规范 F4）；
 * - `BackHandler` 先关浮层（后注册优先，优先于路由返回）；
 * - 必须作为页面根级兄弟节点调用（与 PageShell 同级），自带 `zIndex(100f)` 压在页面之上。
 */
@Composable
private fun InPageOverlay(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val risePx = with(density) { 24.dp.roundToPx() }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    BackHandler { onDismiss() }
    Box(Modifier.fillMaxSize().zIndex(100f)) {
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn(tween(Motion.OVERLAY_HINT_MS, easing = Motion.EaseOut)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.06f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onDismiss() },
            )
        }
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn(tween(Motion.CONTENT_SWAP_MS, easing = Motion.EaseOut)) +
                scaleIn(tween(Motion.POPUP_MS, easing = Motion.EaseOut), initialScale = 0.92f) +
                slideInVertically(tween(Motion.POPUP_MS, easing = Motion.EaseOut)) { risePx },
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { content() }
        }
    }
}

/** 卡片自身吞点击（防穿透到遮罩） */
@Composable
private fun Modifier.consumeTaps(): Modifier = this.clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
) { }

/**
 * 档位选择弹窗（页内覆盖层；对齐鸿蒙：圆角 32、宽 max(200, min(400, 屏宽-48))）。
 */
@Composable
fun OptionSheet(
    title: String,
    options: List<Pair<String, String>>, // 标题 to 副标
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TpTheme.colors
    InPageOverlay(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .background(colors.bgElevated, RoundedCornerShape(32.dp))
                .consumeTaps()
                .padding(vertical = Spacing.lg),
        ) {
            Text(
                title,
                fontSize = fs(16),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
            options.forEachIndexed { index, (label, sub) ->
                val selected = index == selectedIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.sm)
                        .background(
                            if (selected) colors.brand.copy(alpha = 0.10f) else Color.Transparent,
                            RoundedCornerShape(12.dp),
                        )
                        .tpClickable(RoundedCornerShape(12.dp)) {
                            onSelect(index)
                            onDismiss()
                        }
                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(label, fontSize = fs(15), color = colors.textPrimary)
                        if (sub.isNotEmpty()) {
                            Text(sub, fontSize = fs(11), color = colors.textTertiary)
                        }
                    }
                    if (selected) {
                        Icon(TpIcons.Check, null, tint = colors.brand, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.sm)
                    .height(44.dp)
                    .background(colors.bgSurface, RoundedCornerShape(12.dp))
                    .tpClickable(RoundedCornerShape(12.dp)) { onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Text("取消", fontSize = fs(15), color = colors.textSecondary)
            }
        }
    }
}

/** 二次确认（危险操作；页内覆盖层） */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "确定",
    danger: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TpTheme.colors
    InPageOverlay(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .background(colors.bgElevated, RoundedCornerShape(28.dp))
                .consumeTaps()
                .padding(Spacing.lg),
        ) {
            Text(title, fontSize = fs(17), fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Spacer(Modifier.height(Spacing.sm))
            Text(message, fontSize = fs(14), color = colors.textSecondary)
            Spacer(Modifier.height(Spacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(colors.bgSurface, RoundedCornerShape(12.dp))
                        .tpClickable(RoundedCornerShape(12.dp)) { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) { Text("取消", fontSize = fs(15), color = colors.textSecondary) }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(if (danger) colors.danger else colors.brand, RoundedCornerShape(12.dp))
                        .tpClickable(RoundedCornerShape(12.dp)) { onConfirm() },
                    contentAlignment = Alignment.Center,
                ) { Text(confirmText, fontSize = fs(15), color = Color.White) }
            }
        }
    }
}

/**
 * 单行输入弹窗（页内覆盖层；同步页填服务器 / 目录 / 账号用）。
 *
 * 顶部标题 + 可选说明 + 输入框（内嵌「粘贴」按钮）+ 取消 / 确认。
 * **组件自己不关闭**：`onConfirm` 拿到 trim 后的文本，由调用方校验并决定是否 `onDismiss()`。
 */
@Composable
fun TpInputDialog(
    title: String,
    subtitle: String = "",
    initialValue: String = "",
    placeholder: String = "",
    confirmText: String = "保存",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TpTheme.colors
    var value by remember { mutableStateOf(initialValue) }
    val clipboard = LocalClipboardManager.current
    InPageOverlay(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .background(colors.bgElevated, RoundedCornerShape(28.dp))
                .consumeTaps()
                .padding(Spacing.lg),
        ) {
            Text(title, fontSize = fs(17), fontWeight = FontWeight.Medium, color = colors.textPrimary)
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(subtitle, fontSize = fs(13), color = colors.textTertiary)
            }
            Spacer(Modifier.height(Spacing.md))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(colors.bgSurface, RoundedCornerShape(12.dp))
                    .padding(horizontal = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = fs(15), color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.brand),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty() && placeholder.isNotEmpty()) {
                                Text(placeholder, fontSize = fs(15), color = colors.textTertiary)
                            }
                            inner()
                        }
                    },
                )
                Spacer(Modifier.width(Spacing.sm))
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .background(colors.bgCard, RoundedCornerShape(15.dp))
                        .tpClickable(RoundedCornerShape(15.dp)) {
                            clipboard.getText()?.text?.let { value = it }
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(TpIcons.Copy, null, tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("粘贴", fontSize = fs(12), color = colors.textSecondary)
                }
            }
            Spacer(Modifier.height(Spacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(colors.bgSurface, RoundedCornerShape(12.dp))
                        .tpClickable(RoundedCornerShape(12.dp)) { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) { Text("取消", fontSize = fs(15), color = colors.textSecondary) }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(colors.brand, RoundedCornerShape(12.dp))
                        .tpClickable(RoundedCornerShape(12.dp)) { onConfirm(value.trim()) },
                    contentAlignment = Alignment.Center,
                ) { Text(confirmText, fontSize = fs(15), color = Color.White) }
            }
        }
    }
}

/**
 * 双行输入弹窗（页内覆盖层；同步页「云盘账户」账号+密码一次填写保存用）。
 * 密码框掩码显示（`password2=true` 且**不回显明文**：打开时第二框留空，重填即修改）。
 * **组件自己不关闭**：`onConfirm` 拿到 trim 后的两行文本，由调用方校验并决定是否 `onDismiss()`。
 */
@Composable
fun TpDoubleInputDialog(
    title: String,
    subtitle: String = "",
    label1: String = "",
    placeholder1: String = "",
    initialValue1: String = "",
    label2: String = "",
    placeholder2: String = "",
    initialValue2: String = "",
    password2: Boolean = false,
    confirmText: String = "保存",
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TpTheme.colors
    var value1 by remember { mutableStateOf(initialValue1) }
    var value2 by remember { mutableStateOf(initialValue2) }
    val clipboard = LocalClipboardManager.current
    InPageOverlay(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .background(colors.bgElevated, RoundedCornerShape(28.dp))
                .consumeTaps()
                .padding(Spacing.lg),
        ) {
            Text(title, fontSize = fs(17), fontWeight = FontWeight.Medium, color = colors.textPrimary)
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(subtitle, fontSize = fs(13), color = colors.textTertiary)
            }
            Spacer(Modifier.height(Spacing.md))
            if (label1.isNotEmpty()) {
                Text(label1, fontSize = fs(13), color = colors.textSecondary)
                Spacer(Modifier.height(4.dp))
            }
            SyncInputField(
                value = value1,
                onValueChange = { value1 = it },
                placeholder = placeholder1,
                mask = false,
            )
            if (label2.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.sm))
                Text(label2, fontSize = fs(13), color = colors.textSecondary)
                Spacer(Modifier.height(4.dp))
            }
            SyncInputField(
                value = value2,
                onValueChange = { value2 = it },
                placeholder = placeholder2,
                mask = password2,
            )
            Spacer(Modifier.height(Spacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(colors.bgSurface, RoundedCornerShape(12.dp))
                        .tpClickable(RoundedCornerShape(12.dp)) { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) { Text("取消", fontSize = fs(15), color = colors.textSecondary) }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(colors.brand, RoundedCornerShape(12.dp))
                        .tpClickable(RoundedCornerShape(12.dp)) { onConfirm(value1.trim(), value2.trim()) },
                    contentAlignment = Alignment.Center,
                ) { Text(confirmText, fontSize = fs(15), color = Color.White) }
            }
        }
    }
}

/** 输入框行（bgSurface 底 + 内嵌「粘贴」按钮；mask=true 密码掩码） */
@Composable
private fun SyncInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    mask: Boolean,
) {
    val colors = TpTheme.colors
    val clipboard = LocalClipboardManager.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(colors.bgSurface, RoundedCornerShape(12.dp))
            .padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = fs(15), color = colors.textPrimary),
            cursorBrush = SolidColor(colors.brand),
            visualTransformation = if (mask) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, fontSize = fs(15), color = colors.textTertiary)
                    }
                    inner()
                }
            },
        )
        Spacer(Modifier.width(Spacing.sm))
        Row(
            modifier = Modifier
                .height(30.dp)
                .background(colors.bgCard, RoundedCornerShape(15.dp))
                .tpClickable(RoundedCornerShape(15.dp)) {
                    clipboard.getText()?.text?.let { onValueChange(it) }
                }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(TpIcons.Copy, null, tint = colors.textSecondary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("粘贴", fontSize = fs(12), color = colors.textSecondary)
        }
    }
}
