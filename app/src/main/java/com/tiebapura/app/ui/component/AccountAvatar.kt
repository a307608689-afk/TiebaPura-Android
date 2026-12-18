package com.tiebapura.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import kotlin.math.max

/**
 * 账号头像（我的页 / 账号管理 / 设置账号卡共用）：
 * 底层永远是首字兜底，上层 `TpAsyncImage` 加载中/失败时透明透出（对齐鸿蒙 Avatar 口径）。
 *
 * - [filled] = true：品牌实底 + 白字（我的页大头像，对齐鸿蒙 `UserAvatar`）；
 * - [filled] = false：`brandBg` 底 + 品牌色字（账号管理 / 设置页，对齐鸿蒙 `AccountManager.Avatar`）。
 */
@Composable
fun AccountAvatar(
    url: String,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    val colors = TpTheme.colors
    val n = name.trim()
    val initial = when {
        n.isEmpty() -> if (filled) "我" else "?"
        else -> n.substring(0, 1).uppercase()
    }
    val bg = if (filled) colors.brand else colors.brandBg
    val fg = if (filled) Color.White else colors.brand
    val textSize = fs(max(11, (size.value * 0.44f).toInt()))
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(initial, fontSize = textSize, fontWeight = FontWeight.Bold, color = fg)
        if (url.isNotEmpty()) {
            TpAsyncImage(
                url = url,
                contentDescription = null,
                targetWidth = size,
                allowPlaceholder = true,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                // 加载中/失败都透出底层首字（不盖成灰块）
                fallback = {},
            )
        }
    }
}
