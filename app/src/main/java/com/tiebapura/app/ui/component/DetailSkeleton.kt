package com.tiebapura.app.ui.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tiebapura.app.ui.theme.TpTheme

/**
 * 帖子详情骨架屏（对齐鸿蒙 `ThreadDetailSkeleton`）：整页「未上墨的纸」呼吸。
 * 主楼 380 / 短表头 / 楼层 220·150·260·180；单程 900ms EaseInOut 往返；不做扫光。
 */
@Composable
fun DetailSkeleton(modifier: Modifier = Modifier) {
    val colors = TpTheme.colors
    val transition = rememberInfiniteTransition(label = "detailSkeletonPulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "detailSkeletonPulseValue",
    )
    val sheet = colors.skeletonBase
    val pulseAlpha = pulse * (if (colors.isDark) 0.10f else 0.35f)

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Sheet(380.dp, sheet, pulseAlpha)
        Spacer(Modifier.height(2.dp))
        Sheet(220.dp, sheet, pulseAlpha)
        Sheet(150.dp, sheet, pulseAlpha)
        Sheet(260.dp, sheet, pulseAlpha)
        Sheet(180.dp, sheet, pulseAlpha)
    }
}

@Composable
private fun Sheet(height: Dp, sheet: Color, pulseAlpha: Float) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(sheet),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = pulseAlpha }
                .background(Color.White, shape),
        )
    }
}
