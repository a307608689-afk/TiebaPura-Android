package com.tiebapura.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs

/**
 * 沉浸式阅读补全（设置「沉浸式阅读补全」immersiveReadExtra 开启后生效，全站共用）。
 *
 * 规则对齐上游 `ImmersiveReadSensor`：
 * - 向下滚动累计 24dp 藏顶栏/底栏；向上滚动累计 12dp 唤出；顶部 8dp 恒显示；单次跳变 > 240dp 丢弃；
 * - 藏 180ms EaseIn、唤 260ms 快起缓收（F3）；位移 = 自身高 × 0.6，不缩成 0。
 *
 * 用法：
 * ```
 * val immersive = rememberImmersiveRead(enabled, locked, resetKey, atTop = { ... }, onHiddenChanged = { ... })
 * // 内容滚动容器上层：Modifier.nestedScroll(immersive.connection)
 * // 顶栏/底栏容器：Modifier.immersiveChromeSink(immersive.sink, heightPx)
 * ```
 */
class ImmersiveReadSensor {
    private var hidden = false
    private var accum = 0f

    fun reset() {
        accum = 0f
    }

    fun forceShow(): Boolean {
        hidden = false
        accum = 0f
        return hidden
    }

    /** dyDp > 0 = 向下滚动（藏起）；返回最新 hidden 状态 */
    fun feed(dyDp: Float, atTop: Boolean): Boolean {
        if (atTop) {
            accum = 0f
            hidden = false
            return hidden
        }
        if (abs(dyDp) > 240f) {
            accum = 0f
            return hidden
        }
        if (!hidden) {
            accum += dyDp
            if (accum >= 24f) {
                hidden = true
                accum = 0f
            }
        } else {
            accum += dyDp
            if (accum <= -12f) {
                hidden = false
                accum = 0f
            }
        }
        return hidden
    }
}

data class ImmersiveReadUi(
    val hidden: Boolean,
    val sink: Float,
    val connection: NestedScrollConnection,
)

@Composable
fun rememberImmersiveRead(
    enabled: Boolean,
    locked: Boolean,
    resetKey: Any?,
    atTop: () -> Boolean,
    onHiddenChanged: (Boolean) -> Unit = {},
): ImmersiveReadUi {
    val sensor = remember { ImmersiveReadSensor() }
    var hidden by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val latestEnabled by rememberUpdatedState(enabled)
    val latestLocked by rememberUpdatedState(locked)
    val latestAtTop by rememberUpdatedState(atTop)
    val latestOnChanged by rememberUpdatedState(onHiddenChanged)
    val connection = remember(density) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!latestEnabled || latestLocked) return Offset.Zero
                val dyPx = consumed.y
                if (dyPx != 0f) {
                    // Compose 嵌套滚动：向下滚（内容上移）consumed.y 为负 → 取反后正值=向下滚
                    val now = sensor.feed(-dyPx / density.density, latestAtTop())
                    if (now != hidden) {
                        hidden = now
                        latestOnChanged(now)
                    }
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(enabled, locked, resetKey) {
        sensor.reset()
        sensor.forceShow()
        if (hidden) {
            hidden = false
            latestOnChanged(false)
        }
    }
    val sink by animateFloatAsState(
        targetValue = if (hidden) 1f else 0f,
        animationSpec = if (hidden) {
            tween(Motion.OVERLAY_HINT_MS, easing = Motion.EaseInOut)
        } else {
            tween(Motion.CHROME_SHOW_MS, easing = Motion.SpringChrome)
        },
        label = "immersiveSink",
    )
    return ImmersiveReadUi(hidden = hidden, sink = sink, connection = connection)
}

/** 顶栏/底栏沉浸位移：位移 = 自身高 × 0.6，同时淡出（底栏传正的位移方向自行处理：本修饰固定向上） */
fun Modifier.immersiveChromeSink(sink: Float, heightPx: Float, down: Boolean = false): Modifier =
    this.graphicsLayer {
        translationY = (if (down) 1f else -1f) * heightPx * 0.6f * sink
        alpha = 1f - sink
    }

/** 内容区挂载：把滚动容器的嵌套滚动交给沉浸传感器 */
fun Modifier.immersiveScrollConnection(ui: ImmersiveReadUi): Modifier =
    this.nestedScroll(ui.connection)

/** 顶栏/底栏隐藏时吞掉触摸，避免透明栏仍可点 */
fun Modifier.immersiveBlockWhenHidden(hidden: Boolean): Modifier =
    if (!hidden) {
        this
    } else {
        this.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
        }
    }
