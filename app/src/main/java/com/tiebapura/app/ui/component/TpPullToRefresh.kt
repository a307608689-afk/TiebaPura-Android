package com.tiebapura.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tiebapura.app.ui.theme.TpTheme
import kotlin.math.min

/**
 * 下拉刷新统一外壳：替换 M3 默认指示器（药丸底 + Material 基线配色），
 * 改为 TpTheme 语义色的小圆底（bgCard + divider 细描边、无阴影）+ brand 蓝细弧。
 *
 * [indicatorTopPadding] 传页面正文起点（PageShell padding.calculateTopPadding() 等），
 * 让指示器落在顶栏下方居中，不压标题/按钮。
 *
 * 下拉过程中内容随手指一起下移（阻尼 ×0.7、封顶 56dp），松手刷新时停在位移处，
 * 刷新结束随 distanceFraction 回落到 0 自动回弹。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TpPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    indicatorTopPadding: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    val density = LocalDensity.current
    val thresholdPx = with(density) { PullToRefreshDefaults.PositionalThreshold.toPx() }
    val maxOffsetPx = with(density) { 56.dp.toPx() }
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            TpRefreshIndicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = indicatorTopPadding),
            )
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val f = state.distanceFraction.coerceIn(0f, 1f)
                    translationY = min(f * thresholdPx * 0.7f, maxOffsetPx)
                },
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TpRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = TpTheme.colors
    val fraction = state.distanceFraction.coerceIn(0f, 1f)
    val appear = if (isRefreshing) 1f else fraction
    if (appear <= 0.01f) return
    Box(
        modifier = modifier
            .graphicsLayer {
                alpha = appear
                val s = 0.8f + 0.2f * appear
                scaleX = s
                scaleY = s
            }
            .size(36.dp)
            .background(colors.bgCard, CircleShape)
            .border(0.5.dp, colors.divider, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (isRefreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = colors.brand,
                strokeWidth = 2.dp,
                trackColor = Color.Transparent,
                strokeCap = StrokeCap.Round,
            )
        } else {
            CircularProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = fraction * 270f },
                color = colors.brand,
                strokeWidth = 2.dp,
                trackColor = Color.Transparent,
                strokeCap = StrokeCap.Round,
            )
        }
    }
}
