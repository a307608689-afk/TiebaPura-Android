package com.tiebapura.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.animation.core.animateFloatAsState

/**
 * 动效层（规范 §6）：只允许这些时长与曲线，禁止页面内自造。
 */
object Motion {

    // ---- 时长梯度（§6.1）----
    const val PRESS_MS = 100
    const val FADE_MINOR_MS = 150
    const val CONTENT_SWAP_MS = 160
    const val OVERLAY_HINT_MS = 180
    const val SCRIM_MS = 200
    const val POPUP_MS = 220
    const val ENTER_MS = 240
    const val CHROME_SHOW_MS = 260
    const val ROUTE_ENTER_MS = 280
    const val PAGE_SHIFT_MS = 300
    const val TRANSLATE_SWAP_MS = 320
    const val TAB_SELECT_MS = 360
    const val SETTLE_MS = 420
    const val SKELETON_BREATH_MS = 900

    // ---- 曲线（§6.2，只允许 5 条）----
    /** 位移过场，可跟手、不过冲 */
    val SpringTranslate: Easing = CubicBezierEasing(0.72f, 0.86f, 0.24f, 1f)

    /** 快起缓收（chrome 唤出） */
    val SpringChrome: Easing = CubicBezierEasing(0.28f, 0.86f, 0.28f, 1f)

    /** 形变（morph 面板膨胀） */
    val SpringMorph: Easing = CubicBezierEasing(0.34f, 1f, 0.34f, 1f)

    /** 物理飞行（一镜到底） */
    val SpringFlyOpen: Easing = CubicBezierEasing(0.34f, 0.9f, 0.34f, 1f)
    val SpringFlyClose: Easing = CubicBezierEasing(0.42f, 0.9f, 0.42f, 1f)

    val EaseOut: Easing = LinearOutSlowInEasing
    val EaseInOut: Easing = FastOutSlowInEasing

    /** 顶栏材质进度补间（bdFun §4.7） */
    fun materialProgressSpec() = tween<Float>(durationMillis = 280, easing = FastOutSlowInEasing)
}

/**
 * 滚动 → 材质进度（bdFun §4.1）：
 * `smoothstep((distanceDp - 4) / 24)`，4dp 死区 + 24dp 上升区；首项已滚出则直接 1。
 *
 * 纪律：**用真实位置观察，绝不累计手势增量**（回弹/惯性会污染累计值）。
 */
fun materialProgressOf(distanceDp: Float): Float {
    val p = ((distanceDp - 4f) / 24f).coerceIn(0f, 1f)
    return p * p * (3f - 2f * p)
}

@Composable
fun rememberMaterialProgress(state: LazyListState): State<Float> {
    val density = LocalDensity.current
    val rawDp = remember(state, density) {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) {
                Float.MAX_VALUE
            } else {
                with(density) { state.firstVisibleItemScrollOffset.toDp().value }
            }
        }
    }
    val target = materialProgressOf(rawDp.value)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = Motion.materialProgressSpec(),
        label = "materialProgress",
    )
    return remember(animated) { derivedStateOf { animated } }
}

/** 瀑布流（首页 / 吧主页多列）用的同名重载 */
@Composable
fun rememberMaterialProgress(state: LazyStaggeredGridState): State<Float> {
    val density = LocalDensity.current
    val rawDp = remember(state, density) {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) {
                Float.MAX_VALUE
            } else {
                with(density) { state.firstVisibleItemScrollOffset.toDp().value }
            }
        }
    }
    val target = materialProgressOf(rawDp.value)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = Motion.materialProgressSpec(),
        label = "materialProgressGrid",
    )
    return remember(animated) { derivedStateOf { animated } }
}

/** 普通网格（进吧 / 收藏 LazyVerticalGrid）用的同名重载 */
@Composable
fun rememberMaterialProgress(state: LazyGridState): State<Float> {
    val density = LocalDensity.current
    val rawDp = remember(state, density) {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) {
                Float.MAX_VALUE
            } else {
                with(density) { state.firstVisibleItemScrollOffset.toDp().value }
            }
        }
    }
    val target = materialProgressOf(rawDp.value)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = Motion.materialProgressSpec(),
        label = "materialProgressLazyGrid",
    )
    return remember(animated) { derivedStateOf { animated } }
}
